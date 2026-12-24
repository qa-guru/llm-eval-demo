package demo;

import dev.langchain4j.agent.tool.Tool;
import dev.langchain4j.exception.ToolErrorVisibleToLlm;
import dev.langchain4j.model.chat.ChatModel;
import dev.langchain4j.service.AiServices;
import dev.langchain4j.service.SystemMessage;
import dev.langchain4j.service.tool.ToolArgumentsErrorHandler;
import dev.langchain4j.service.tool.ToolExecutionErrorHandler;

import java.util.Map;

// Приложение, которое мы тестируем: AI-сервис с системным промптом и тулом.
interface CapitalAssistant {

    @SystemMessage("Ты — географический справочник. Отвечай кратко и по-русски.")
    String chat(String userMessage);

    class CapitalTools {

        // Модель вызывает тул с английскими названиями («France»), даже когда
        // вопрос по-русски, — измерено на живом трафике. Без второго ключа справочник
        // молча не работает: модель отвечает из своей памяти, и по правильным
        // ответам никто не замечает, что тул мёртв
        private final Map<String, String> capitals = Map.of(
                "Франция", "Париж", "France", "Париж",
                "Япония", "Токио", "Japan", "Токио",
                "Бразилия", "Бразилиа", "Brazil", "Бразилиа");

        // Справочник и golden dataset связаны: eval может спрашивать только то,
        // чему приложение обучено. Добавляете страну в датасет — добавьте её и сюда,
        // иначе приложение честно ответит «не знаю» (или модель выдаст столицу
        // из собственной памяти вопреки справочнику — уже недетерминированно),
        // и eval зафиксирует не то, что вы хотели измерить
        @Tool("Возвращает столицу указанной страны")
        String lookupCapital(String country) {
            // capitals.get(null) бросил бы NPE раньше проверки — Map.of не терпит null-ключей
            String capital = country == null ? null : capitals.get(country);
            if (capital == null) {
                throw ToolErrorVisibleToLlm.from("Не знаю столицу страны: " + country);
            }
            return capital;
        }
    }

    // Единственная точка сборки на всех — и моки, и live eval ходят через одного
    // и того же ассистента: иначе eval проверяет голую модель, а не приложение,
    // а моки и live расходятся между собой
    static CapitalAssistant create(ChatModel model) {
        return AiServices.builder(CapitalAssistant.class)
                .chatModel(model)
                .tools(new CapitalTools())
                // обработчик ошибок — всегда явно: дефолт отправляет модели сообщение
                // ЛЮБОГО исключения, включая внутренние детали приложения.
                // С явным handler'ом модели достаётся только то, что написано для неё
                // (ToolErrorVisibleToLlm), остальное роняет вызов — и заметно в тестах.
                .toolArgumentsErrorHandler(ToolArgumentsErrorHandler.sendExceptionMessageToLlm())
                .toolExecutionErrorHandler(ToolExecutionErrorHandler.failInvocationUnlessVisibleToLlm())
                .build();
    }
}
