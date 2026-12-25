package demo;

import dev.langchain4j.test.judge.Judge;
import dev.langchain4j.test.judge.JudgeContext;
import dev.langchain4j.test.judge.JudgeCriterion;
import dev.langchain4j.test.judge.JudgeRequest;
import dev.langchain4j.test.judge.JudgeResponse;
import dev.langchain4j.test.judge.JudgeVerdict;

import java.util.ArrayList;
import java.util.stream.Collectors;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertTrue;

// Не pass/fail на один кейс, а метрика по всему датасету — это и есть eval.
class CapitalEvalTest {

    static final List<GoldenCase> GOLDEN_DATASET = GoldenCase.load();

    // Модель недетерминирована: один и тот же вопрос задаём повторно.
    // Один прогон — не вердикт; статистика по повторам — уже измерение.
    // 10 — минимум для осмысленной статистики; меньше имеет смысл только как
    // smoke внутри жёсткой квоты (EVAL_REPEATS в CI), не как измерение
    static final int REPEATS_PER_CASE = Integer.parseInt(System.getenv().getOrDefault("EVAL_REPEATS", "10"));

    // Порог в процентах, не в штуках: при расширении датасета абсолютный порог
    // размывается (2 из 10 — это уже провал, а не «почти прошло»).
    // Запас нужен против случайного шума, но системная поломка обязана ронять тест
    static final double REQUIRED_PASS_RATE = 0.7;

    // Итерация — 2 вызова приложения (раундтрип тула) + 1 вызов судьи,
    // а free tier ограничивает темп: у groq ~10 запросов в минуту на модель,
    // у gemini free мал дневной лимит. Без пауз тест умирает по 429 раньше,
    // чем доходит до ответов. Бюджет квоты — входной параметр дизайна eval:
    // на платном тира можно быстрее (EVAL_PACE_MS=0)
    static final long PACE_MS = Long.parseLong(System.getenv().getOrDefault("EVAL_PACE_MS", "15000"));

    static CapitalAssistant assistant;
    static Judge judge;

    // Assumption в @BeforeEach, а не в @BeforeAll: тогда каждый тест корректно
    // репортится как skipped, а не исчезает из отчёта молча (Tests run: 0)
    @BeforeEach
    void setUp() {
        Assumptions.assumeTrue(DemoModels.available(),
                "Нет EVAL_API_KEY — eval с реальной моделью пропускается");
        if (judge == null) {
            // через ассистента — eval измеряет то, что видит пользователь:
            // ответы приложения с его промптом и тулами, а не голой модели
            assistant = CapitalAssistant.create(DemoModels.appModel());
            judge = Judge.from(DemoModels.judgeModel());
        }
    }

    @Test
    void measuresPassRateOverGoldenDataset() {
        int passed = 0;
        int total = 0;

        for (GoldenCase test : GOLDEN_DATASET) {
            int casePassed = 0;
            for (int attempt = 1; attempt <= REPEATS_PER_CASE; attempt++) {
                long iterationStart = System.currentTimeMillis();
                String answer = assistant.chat(test.question());

                // ключ кейса — чеклист критериев, а не одиночная строка:
                // «что обязано быть» всегда, «чего быть не должно» — если задано в датасете
                List<JudgeCriterion> criteria = new ArrayList<>();
                criteria.add(JudgeCriterion.from("называет столицей " + test.expectedCapital()));
                if (test.extraCriterion() != null) {
                    criteria.add(JudgeCriterion.from(test.extraCriterion()));
                }

                // evaluate() — тот же судья, но вердикт возвращается значением, а не падением теста
                JudgeResponse response = judge.evaluate(JudgeRequest.builder()
                        .text(answer)
                        .context(JudgeContext.from(test.question()))
                        .criteria(criteria)
                        .build());

                // попытка засчитана, только если судья подтвердил КАЖДЫЙ критерий ключа
                boolean satisfied = response.verdicts().stream().allMatch(JudgeVerdict::isSatisfied);
                if (satisfied) {
                    casePassed++;
                }
                total++;
                // провалы печатаем с объяснением судьи — это и есть материал разбора
                // (и его пруф: объяснение — не украшение, а доказательство вердикта);
                // успешные — компактно, иначе стена текста
                if (satisfied) {
                    System.out.printf("  %-22s #%d ответ: %-40s PASS%n",
                            test.question(), attempt, abbreviate(answer));
                } else {
                    String why = response.verdicts().stream()
                            .filter(v -> !v.isSatisfied())
                            .map(JudgeVerdict::explanation)
                            .collect(Collectors.joining(" / "));
                    System.out.printf("  %-22s #%d ответ: %-40s FAIL — %s%n",
                            test.question(), attempt, abbreviate(answer), why);
                }

                // зачем пауза — см. PACE_MS; после последней итерации ждать нечего
                long elapsed = System.currentTimeMillis() - iterationStart;
                if (elapsed < PACE_MS && attempt < REPEATS_PER_CASE) {
                    try {
                        Thread.sleep(PACE_MS - elapsed);
                    } catch (InterruptedException e) {
                        Thread.currentThread().interrupt();
                        throw new RuntimeException(e);
                    }
                }
            }
            passed += casePassed;
            System.out.printf("%-24s итого: %d/%d%n%n", test.question(), casePassed, REPEATS_PER_CASE);
        }

        double passRate = (double) passed / total;
        System.out.printf("Pass rate: %d/%d (%.0f%%), порог %.0f%%%n",
                passed, total, 100.0 * passRate, 100.0 * REQUIRED_PASS_RATE);

        // eval как gate: без assert'а тест зелёный даже при полном провале — то есть бесполезный
        assertTrue(passRate >= REQUIRED_PASS_RATE,
                "Pass rate ниже порога: " + passed + "/" + total
                        + ", требуется минимум " + (int) (100 * REQUIRED_PASS_RATE) + "%");
    }

    private static String abbreviate(String answer) {
        return answer.length() <= 40 ? answer : answer.substring(0, 37) + "...";
    }
}
