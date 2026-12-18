package demo;

import dev.langchain4j.model.chat.ChatModel;
import dev.langchain4j.model.openai.OpenAiChatModel;
import dev.langchain4j.test.judge.Judge;
import dev.langchain4j.test.judge.JudgeContext;
import dev.langchain4j.test.judge.JudgeCriterion;
import dev.langchain4j.test.judge.JudgeRequest;
import dev.langchain4j.test.judge.JudgeResponse;
import dev.langchain4j.test.judge.JudgeVerdict;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;

import java.util.List;

// Не pass/fail на один кейс, а метрика по всему датасету — это и есть eval.
@EnabledIfEnvironmentVariable(named = "OPENAI_API_KEY", matches = ".+")
class CapitalEvalTest {

    record GoldenCase(String question, String expectedCapital) {}

    static final List<GoldenCase> GOLDEN_DATASET = List.of(
            new GoldenCase("Столица Франции?", "Париж"),
            new GoldenCase("Столица Японии?", "Токио"),
            new GoldenCase("Столица Бразилии?", "Бразилиа"));

    static final ChatModel appModel = OpenAiChatModel.builder()
            .apiKey(System.getenv("OPENAI_API_KEY"))
            .modelName("gpt-5-mini")
            .build();

    static final Judge judge = Judge.from(OpenAiChatModel.builder()
            .apiKey(System.getenv("OPENAI_API_KEY"))
            .modelName("gpt-6.1-terra")
            .strictJsonSchema(true)
            .build());

    @Test
    void measuresPassRateOverGoldenDataset() {
        int passed = 0;

        for (GoldenCase test : GOLDEN_DATASET) {
            String answer = appModel.chat(test.question());

            // evaluate() — тот же судья, но вердикт возвращается значением, а не падением теста
            JudgeResponse response = judge.evaluate(JudgeRequest.builder()
                    .text(answer)
                    .context(JudgeContext.from(test.question()))
                    .criteria(JudgeCriterion.from("называет столицей " + test.expectedCapital()))
                    .build());

            JudgeVerdict verdict = response.verdicts().get(0);
            if (verdict.isSatisfied()) {
                passed++;
            }
            System.out.printf("%-22s ответ: %-35s %s — %s%n",
                    test.question(), answer,
                    verdict.isSatisfied() ? "PASS" : "FAIL",
                    verdict.explanation());
        }

        System.out.printf("%nPass rate: %d/%d (%.0f%%)%n",
                passed, GOLDEN_DATASET.size(), 100.0 * passed / GOLDEN_DATASET.size());
    }
}
