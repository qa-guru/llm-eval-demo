package demo;

import java.util.List;

// Слой 1: eval своими руками, без единой зависимости.
// Запуск из IDE или: mvn compile && java -cp target/classes demo.SimpleEval
public class SimpleEval {

    // ===== GOLDEN DATASET: вход + эталонный ответ =====
    record GoldenCase(String question, String expected) {}

    static final List<GoldenCase> GOLDEN_DATASET = List.of(
            new GoldenCase("Столица Франции?", "Париж"),
            new GoldenCase("Столица Японии?", "Токио"),
            new GoldenCase("Столица Бразилии?", "Бразилиа"));

    // ===== SYSTEM UNDER TEST =====
    // В реальности здесь HTTP-вызов LLM. Для урока — заглушка.
    static String askModel(String question) {
        return switch (question) {
            case "Столица Франции?" -> "Париж";
            case "Столица Японии?" -> "Киото"; // модель ошиблась
            case "Столица Бразилии?" -> "Бразилиа — столица Бразилии"; // верно, но не дословно
            default -> "Не знаю";
        };
    }

    // ===== JUDGE: детерминированный, точное сравнение строк =====
    static boolean strictJudge(String expected, String actual) {
        return expected.equalsIgnoreCase(actual.trim());
    }

    // ===== EVAL RUNNER =====
    public static void main(String[] args) {
        int passed = 0;
        for (GoldenCase test : GOLDEN_DATASET) {
            String actual = askModel(test.question());
            boolean pass = strictJudge(test.expected(), actual);
            if (pass) {
                passed++;
            }
            System.out.printf("%-25s эталон: %-10s ответ: %-30s %s%n",
                    test.question(), test.expected(), actual, pass ? "PASS" : "FAIL");
        }
        System.out.printf("%nAccuracy: %d/%d (%.0f%%)%n",
                passed, GOLDEN_DATASET.size(), 100.0 * passed / GOLDEN_DATASET.size());

        // Обсуждение на занятии: третий ответ правилен по смыслу, но strict judge его завалил.
        // Поэтому для свободных формулировок судьёй выступает другая модель (LLM-as-judge) —
        // см. CapitalJudgeTest и CapitalEvalTest в src/test.
    }
}
