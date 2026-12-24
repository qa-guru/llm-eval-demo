package demo;

import static dev.langchain4j.test.LangChain4jAssertions.assertThat;
import static dev.langchain4j.test.service.AiServiceCapture.capture;
import static dev.langchain4j.test.service.AiServiceCapture.captureExpectingFailure;

import dev.langchain4j.agent.tool.Tool;
import dev.langchain4j.service.AiServices;
import dev.langchain4j.service.tool.ToolArgumentsErrorHandler;
import dev.langchain4j.service.tool.ToolExecutionErrorHandler;
import dev.langchain4j.test.mock.MockChatModel;
import dev.langchain4j.test.service.AiServiceCapture;
import org.junit.jupiter.api.Test;

import java.util.Map;

// Моки: тестируем НАШ код вокруг модели, а не саму модель.
// Ни ключа, ни сети, ни денег; детерминированно — зелёное на каждой сборке.
// Никаких @EnabledIfEnvironmentVariable здесь не нужно.
class CapitalAssistantMockTest {

    @Test
    void answersWithScriptedResponse() {
        // arrange: мок отвечает тем, что прописал тест, — не настоящей моделью
        MockChatModel model = MockChatModel.thatResponds("Столица Франции — Париж.");

        CapitalAssistant assistant = CapitalAssistant.create(model);

        // act
        String answer = assistant.chat("Столица Франции?");

        // assert: ответ дошёл через наш сервис
        assertThat(answer).isEqualTo("Столица Франции — Париж.");

        // и проверяем, ЧТО наш код отправил в модель — например, системный промпт на месте
        assertThat(model.request())
                .hasSystemMessageContaining("географический справочник")
                .hasLastUserMessageContaining("Столица Франции?");
    }

    @Test
    void usesToolToAnswer() {
        // arrange: скрипт из двух шагов — сначала модель "просит" вызвать тул, потом отвечает текстом
        MockChatModel model = MockChatModel
                .thatCallsTool("lookupCapital", Map.of("country", "Франция"))
                .thenResponds("Столица Франции — Париж.");

        CapitalAssistant assistant = CapitalAssistant.create(model);

        // act: capture записывает всё, что сервис делал по пути
        AiServiceCapture capture = capture(() -> assistant.chat("Столица Франции?"));

        // assert: итоговый текст, вызов тула с нужными аргументами, число обращений к модели
        assertThat(capture.outputText()).isEqualTo("Столица Франции — Париж.");
        assertThat(capture)
                .hasToolExecutedWith("lookupCapital", Map.of("country", "Франция"))
                .hasNoFailedToolExecutions()
                .hasOwnChatModelCallCount(2);
    }

    static class BrokenTools {

        @Tool("Имитация непредвиденного падения, как в проде")
        String broken(String input) {
            // внутренние детали — то, что ни в коем случае нельзя показывать модели
            throw new RuntimeException("jdbc://internal-db:5432 connection refused");
        }
    }

    @Test
    void unexpectedToolErrorFailsInvocationInsteadOfLeakingToModel() {
        MockChatModel model = MockChatModel
                .thatCallsTool("broken", Map.of("input", "x"))
                .thenResponds("этого ответа быть не должно");

        // особый стенд: не штатный ассистент, а версия с битым тулом —
        // штатный wiring здесь не подходит, он и есть объект проверки
        CapitalAssistant assistant = AiServices.builder(CapitalAssistant.class)
                .chatModel(model)
                .tools(new BrokenTools())
                .toolArgumentsErrorHandler(ToolArgumentsErrorHandler.sendExceptionMessageToLlm())
                .toolExecutionErrorHandler(ToolExecutionErrorHandler.failInvocationUnlessVisibleToLlm())
                .build();

        AiServiceCapture capture = captureExpectingFailure(() -> assistant.chat("вызови broken"));

        // вызов падает, а не «отрабатывает с ошибкой в контексте»,
        // и до модели доходит ровно одно обращение: текст исключения со внутренностями
        // (jdbc://internal-db...) ей никогда не отправлялся — иначе было бы два
        assertThat(capture)
                .hasFailedWithMessageContaining("internal-db")
                .hasOwnChatModelCallCount(1);
    }

    @Test
    void unknownCountryDoesNotCrashService() {
        // negative path: модель запрашивает страну, которой нет в справочнике
        MockChatModel model = MockChatModel
                .thatCallsTool("lookupCapital", Map.of("country", "Атлантида"))
                .thenResponds("К сожалению, я не знаю такую страну.");

        CapitalAssistant assistant = CapitalAssistant.create(model);

        AiServiceCapture capture = capture(() -> assistant.chat("Столица Атлантиды?"));

        // сервис не упал: ошибка тула ушла модели, и та ответила gracefully
        assertThat(capture)
                .hasSucceeded()
                .hasToolExecutionFailed("lookupCapital");
    }
}
