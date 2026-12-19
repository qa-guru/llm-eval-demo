package demo;

import dev.langchain4j.model.chat.ChatModel;
import dev.langchain4j.test.judge.Judge;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;

import java.util.stream.Stream;

// Тесты с реальной моделью пропускаются, если нет ни одного ключа, — сборка не падает.
class CapitalJudgeTest {

    // ===== GOLDEN DATASET =====
    record GoldenCase(String question, String expectedCapital) {}

    static Stream<GoldenCase> goldenDataset() {
        return Stream.of(
                new GoldenCase("Столица Франции?", "Париж"),
                new GoldenCase("Столица Японии?", "Токио"),
                new GoldenCase("Столица Бразилии?", "Бразилиа"));
    }

    static ChatModel appModel;
    static Judge judge;

    @BeforeEach
    void setUp() {
        Assumptions.assumeTrue(DemoModels.available(),
                "Нет ни GEMINI_API_KEY, ни OPENAI_API_KEY — тесты с реальной моделью пропускаются");
        if (judge == null) {
            appModel = DemoModels.appModel();
            judge = Judge.from(DemoModels.judgeModel());
        }
    }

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
