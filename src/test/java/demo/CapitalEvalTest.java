package demo;

import dev.langchain4j.model.chat.ChatModel;
import dev.langchain4j.test.judge.Judge;
import dev.langchain4j.test.judge.JudgeContext;
import dev.langchain4j.test.judge.JudgeCriterion;
import dev.langchain4j.test.judge.JudgeRequest;
import dev.langchain4j.test.judge.JudgeResponse;
import dev.langchain4j.test.judge.JudgeVerdict;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.List;

// Не pass/fail на один кейс, а метрика по всему датасету — это и есть eval.
class CapitalEvalTest {

    record GoldenCase(String question, String expectedCapital) {}

    static final List<GoldenCase> GOLDEN_DATASET = List.of(
            new GoldenCase("Столица Франции?", "Париж"),
            new GoldenCase("Столица Японии?", "Токио"),
            new GoldenCase("Столица Бразилии?", "Бразилиа"));

    static ChatModel appModel;
    static Judge judge;

    @BeforeAll
    static void setUp() {
        Assumptions.assumeTrue(DemoModels.available(),
                "Нет ни GEMINI_API_KEY, ни OPENAI_API_KEY — eval с реальной моделью пропускается");
        appModel = DemoModels.appModel();
        judge = Judge.from(DemoModels.judgeModel());
    }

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
