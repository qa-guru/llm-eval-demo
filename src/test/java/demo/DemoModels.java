package demo;

import dev.langchain4j.model.anthropic.AnthropicChatModel;
import dev.langchain4j.model.chat.ChatModel;
import dev.langchain4j.model.googleai.GoogleAiGeminiChatModel;
import dev.langchain4j.model.openai.OpenAiChatModel;

import java.time.Duration;
import java.util.Map;

// Вся конфигурация — снаружи, провайдер — просто строка-параметр:
//   EVAL_PROVIDER    gemini | openai | anthropic (дефолт gemini — бесплатный старт)
//   EVAL_API_KEY     ключ к API провайдера — единственная ключевая переменная,
//                    провайдер-специфичных имён в контракте нет
//   EVAL_APP_MODEL / EVAL_JUDGE_MODEL — перекрытие запиненных дефолтов ниже
//   EVAL_BASE_URL    openai-compatible endpoint: groq, openrouter, корпоративный
//                    прокси — например Groq с щедрым free tier:
//                    EVAL_PROVIDER=openai EVAL_BASE_URL=https://api.groq.com/openai/v1
// Eval'у безразличен провайдер: и приложение, и судья — просто ChatModel.
final class DemoModels {

    private static final String PROVIDER = envOr("EVAL_PROVIDER", "gemini");

    // Дефолты запинены (не alias) — прогон воспроизводим из коробки;
    // перекрываются через EVAL_APP_MODEL / EVAL_JUDGE_MODEL без правок кода
    private static final Map<String, String> APP_DEFAULTS = Map.of(
            "gemini", "gemini-3.5-flash-lite",
            "openai", "gpt-5-mini",
            "anthropic", "claude-haiku-5-5");

    // Судья — быстрая модель, а не «сильная по номеру версии»: измерено,
    // что flash-модели gemini выше lite (3.5-flash, 3.6+, 3.8) — reasoning,
    // думают 60-90+ секунд и не укладываются в дефолтный read timeout
    // клиента (60с): судья на них падает по таймауту, а не по качеству.
    // gemini-3.1-flash-lite отвечает за ~2с и корректно различает верные
    // и неверные ответы — для демо-датасета это то, что нужно.
    // В проде судью часто берут из другого семейства — у разных семейств
    // разные слепые пятна
    private static final Map<String, String> JUDGE_DEFAULTS = Map.of(
            "gemini", "gemini-3.1-flash-lite",
            "openai", "gpt-6.1-terra",
            "anthropic", "claude-sonnet-5-5");

    private DemoModels() {}

    static boolean available() {
        if (!APP_DEFAULTS.containsKey(PROVIDER)) {
            // fail-fast: опечатка в провайдере не должна молча скипать тесты
            throw new IllegalStateException("неизвестный EVAL_PROVIDER '" + PROVIDER
                    + "', допустимые: gemini, openai, anthropic");
        }
        return apiKey() != null;
    }

    private static String apiKey() {
        String key = System.getenv("EVAL_API_KEY");
        // != null недостаточно: переменная может быть пустой строкой,
        // и тогда вместо чистого skip тесты упадут с auth-ошибкой
        return key != null && !key.isBlank() ? key : null;
    }

    private static String envOr(String name, String pinnedDefault) {
        String value = System.getenv(name);
        return value == null || value.isBlank() ? pinnedDefault : value;
    }

    // Модель приложения — быстрая и дешёвая.
    static ChatModel appModel() {
        return build("APP");
    }

    // Судья — сильнее, но не флагман (см. JUDGE_DEFAULTS).
    static ChatModel judgeModel() {
        return build("JUDGE");
    }

    private static ChatModel build(String role) {
        String model = envOr("EVAL_" + role + "_MODEL",
                ("APP".equals(role) ? APP_DEFAULTS : JUDGE_DEFAULTS).get(PROVIDER));
        String key = apiKey();
        return switch (PROVIDER) {
            case "gemini" -> GoogleAiGeminiChatModel.builder()
                    .apiKey(key)
                    .modelName(model)
                    // дефолт клиента — 60с, а reasoning-модели думают дольше:
                    // override на них через EVAL_*_MODEL не должен гарантированно
                    // падать по таймауту. На быстрых моделях потолок ничего не стоит
                    .timeout(Duration.ofMinutes(3))
                    // gemini 3.x — thinking-модели: при вызове тулов API требует
                    // вернуть thought_signature в следующем запросе, иначе 400.
                    // Нужны оба флага: returnThinking захватывает сигнатуру из ответа,
                    // sendThinking возвращает её — дефолт клиента ломает тулы на gemini
                    .returnThinking(true)
                    .sendThinking(true)
                    .build();
            case "openai" -> {
                var builder = OpenAiChatModel.builder().apiKey(key).modelName(model)
                        .timeout(Duration.ofMinutes(3));
                String baseUrl = System.getenv("EVAL_BASE_URL");
                if (baseUrl != null && !baseUrl.isBlank()) {
                    // groq, openrouter, прокси — любой openai-compatible endpoint
                    builder.baseUrl(baseUrl);
                }
                if ("JUDGE".equals(role)) {
                    // вердикт — структурой, а не свободным текстом с contains("PASS")
                    builder.strictJsonSchema(true);
                }
                yield builder.build();
            }
            case "anthropic" -> AnthropicChatModel.builder()
                    .apiKey(key)
                    .modelName(model)
                    .timeout(Duration.ofMinutes(3))
                    .build();
            default -> throw new IllegalStateException("неизвестный EVAL_PROVIDER '" + PROVIDER + "'");
        };
    }
}
