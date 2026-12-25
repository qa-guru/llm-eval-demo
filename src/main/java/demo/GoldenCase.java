package demo;

import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.util.List;

import static java.nio.charset.StandardCharsets.UTF_8;

// Golden dataset живёт вне кода — golden-dataset.txt в resources.
// Данные меняются без перекомпиляции логики: тот же принцип, что YAML у Promptfoo,
// только на чистом JDK, без единой зависимости.
//
// Запись эталона — не «идеальный ответ», а ключ: что в ответе обязано быть
// (question + expectedCapital) и, опционально, чего быть не должно
// (extraCriterion, обычно must-not вроде «не называет Стамбул столицей»).
// null у extraCriterion — дополнительных требований нет.
public record GoldenCase(String question, String expectedCapital, String extraCriterion) {

    public static List<GoldenCase> load() {
        InputStream resource = GoldenCase.class.getResourceAsStream("/golden-dataset.txt");
        if (resource == null) {
            throw new IllegalStateException("golden-dataset.txt не найден в resources");
        }
        return new BufferedReader(new InputStreamReader(resource, UTF_8)).lines()
                .map(String::trim)
                .filter(line -> !line.isEmpty() && !line.startsWith("#"))
                .map(GoldenCase::parse)
                .toList();
    }

    private static GoldenCase parse(String line) {
        String[] parts = line.split("\\|", -1);
        if (parts.length < 2 || parts.length > 3 || parts[0].isBlank() || parts[1].isBlank()) {
            throw new IllegalStateException(
                    "кривая строка датасета, нужен формат «вопрос|столица» " +
                    "(+ необязательная третья колонка с дополнительным критерием): " + line);
        }
        String extra = parts.length == 3 && !parts[2].isBlank() ? parts[2].trim() : null;
        return new GoldenCase(parts[0].trim(), parts[1].trim(), extra);
    }
}
