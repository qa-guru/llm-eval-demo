package demo;

import dev.langchain4j.model.chat.ChatModel;
import dev.langchain4j.model.openai.OpenAiChatModel;
import dev.langchain4j.test.judge.Judge;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;

import java.util.stream.Stream;

// Тесты с реальной моделью пропускаются, если нет ключа — сборка не падает.
@EnabledIfEnvironmentVariable(named = "OPENAI_API_KEY", matches = ".+")
class CapitalJudgeTest {

    // ===== GOLDEN DATASET =====
    record GoldenCase(String question, String expectedCapital) {}

    static Stream<GoldenCase> goldenDataset() {
        return Stream.of(
                new GoldenCase("Столица Франции?", "Париж"),
                new GoldenCase("Столица Японии?", "Токио"),
                new GoldenCase("Столица Бразилии?", "Бразилиа"));
    }

    // ===== SYSTEM UNDER TEST: модель приложения =====
    static final ChatModel appModel = OpenAiChatModel.builder()
            .apiKey(System.getenv("OPENAI_API_KEY"))
            .modelName("gpt-5-mini") // версия запинена, не alias
            .build();

    // ===== JUDGE: отдельная, более сильная модель =====
    static final Judge judge = Judge.from(OpenAiChatModel.builder()
            .apiKey(System.getenv("OPENAI_API_KEY"))
            .modelName("gpt-6.1-terra") // в идеале — другого семейства, чем appModel
            .strictJsonSchema(true)     // никакого contains("PASS"): вердикт — строгий JSON
            .build());

    // ===== EVAL: каждый кейс golden dataset — параметр теста =====
    @ParameterizedTest
    @MethodSource("goldenDataset")
    void answersCorrectCapital(GoldenCase test) {
        String answer = appModel.chat(test.question());

        judge.assertThat(answer)
                .given(test.question())
                .satisfies("называет столицей " + test.expectedCapital());
    }
}
