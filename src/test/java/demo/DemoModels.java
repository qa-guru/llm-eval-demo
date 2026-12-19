package demo;

import dev.langchain4j.model.chat.ChatModel;
import dev.langchain4j.model.googleai.GoogleAiGeminiChatModel;
import dev.langchain4j.model.openai.OpenAiChatModel;

// Провайдер выбирается по тому, какой ключ есть в окружении.
// Eval'у всё равно: и приложение, и судья — просто ChatModel.
// Ключи живут только в переменных окружения — никогда не в коде.
final class DemoModels {

    private static final String GEMINI_KEY = System.getenv("GEMINI_API_KEY");
    private static final String OPENAI_KEY = System.getenv("OPENAI_API_KEY");

    private DemoModels() {}

    static boolean available() {
        return hasGemini() || hasOpenAi();
    }

    // != null недостаточно: переменная может быть выставлена в пустую строку,
    // и тогда вместо чистого skip тесты упадут с auth-ошибкой
    private static boolean hasGemini() {
        return GEMINI_KEY != null && !GEMINI_KEY.isBlank();
    }

    private static boolean hasOpenAi() {
        return OPENAI_KEY != null && !OPENAI_KEY.isBlank();
    }

    // Версии запинены дефолтами (не alias) — прогон воспроизводим из коробки.
    // Но перекрываются через env, потому что eval и существует, чтобы сравнивать
    // версии моделей: с зашитым в код именем новую версию не прогнать без правок.
    // GEMINI_APP_MODEL=gemini-3.8-flash ./gradlew test — и весь датасет против неё.
    private static String envOr(String name, String pinnedDefault) {
        String value = System.getenv(name);
        return value == null || value.isBlank() ? pinnedDefault : value;
    }

    // Модель приложения — быстрая и дешёвая.
    static ChatModel appModel() {
        if (hasGemini()) {
            return GoogleAiGeminiChatModel.builder()
                    .apiKey(GEMINI_KEY)
                    .modelName(envOr("GEMINI_APP_MODEL", "gemini-3.5-flash-lite"))
                    .build();
        }
        return OpenAiChatModel.builder()
                .apiKey(OPENAI_KEY)
                .modelName(envOr("OPENAI_APP_MODEL", "gpt-5-mini"))
                .build();
    }

    // Судья — заметно сильнее модели приложения, но не флагман: для eval'а
    // демо-датасета этого достаточно, а стоит он в разы дешевле.
    // Когда есть оба ключа, приложение и судья оказываются из разных семейств —
    // так рекомендует документация: у разных семейств разные слепые пятна.
    static ChatModel judgeModel() {
        if (hasOpenAi()) {
            return OpenAiChatModel.builder()
                    .apiKey(OPENAI_KEY)
                    .modelName(envOr("OPENAI_JUDGE_MODEL", "gpt-6.1-terra"))
                    .strictJsonSchema(true)
                    .build();
        }
        // На free-ключе pro-модели недоступны (429 quota) — судьёй flash, самая сильная
        // из доступных бесплатно. Компромисс тарифа: в проде судью берут сильнее модели
        // приложения и желательно другого семейства.
        return GoogleAiGeminiChatModel.builder()
                .apiKey(GEMINI_KEY)
                .modelName(envOr("GEMINI_JUDGE_MODEL", "gemini-3.8-flash"))
                .build();
    }
}
