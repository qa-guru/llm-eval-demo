# llm-eval-demo

Примеры eval'ов для LLM-приложений на Java. Курс «AI-First QA Engineer».

Требования: Java 21, Maven.

## Запуск

```bash
mvn test
mvn compile && java -cp target/classes demo.SimpleEval
```

Моки проходят без ключей. Тесты с реальной моделью требуют `GEMINI_API_KEY`
(бесплатно: https://ai.google.dev/gemini-api/docs/api-key) или `OPENAI_API_KEY`;
без ключей они пропускаются, сборка зелёная.

## Состав

| Файл | Что делает |
|---|---|
| `src/main/java/demo/SimpleEval.java` | eval без зависимостей: цикл по golden dataset, сравнение строк, accuracy |
| `src/test/java/demo/CapitalAssistantMockTest.java` | `MockChatModel`: тесты кода вокруг модели — системный промпт, вызовы тулов, ошибки тула. Без ключа и сети |
| `src/test/java/demo/CapitalJudgeTest.java` | LLM-as-judge: `judge.assertThat` проверяет ответы реальной модели по критериям |
| `src/test/java/demo/CapitalEvalTest.java` | `judge.evaluate()`: pass rate по датасету с объяснениями вердиктов |
| `src/test/java/demo/DemoModels.java` | выбор провайдера: Gemini, если есть `GEMINI_API_KEY`, иначе OpenAI |

Термины: **golden dataset** — пары «вход → эталон»; **judge** — проверка ответа,
кодом или другой моделью; **eval** — прогон по датасету с метрикой (pass rate).

## Ограничения и особенности

- Полный прогон — 12 вызовов API: 6 к модели приложения, 6 к судье.
  Free-тариф Gemini — порядка 20 запросов/день на модель.
  Точечный запуск: `mvn test -Dtest=CapitalEvalTest`.
- Модели Gemini 2.x для новых ключей недоступны (`ModelNotFound`), pro-модели — 429.
  Поэтому приложение — `gemini-3.5-flash-lite`, судья — `gemini-3.8-flash`.
- `<maven.compiler.parameters>true</maven.compiler.parameters>` обязателен:
  без него `@Tool`-методы получают `null` вместо аргументов.
- Error handler'ы тулов заданы явно: дефолт передаёт модели текст любого исключения,
  включая внутренние детали приложения.
- `langchain4j-test` — experimental-модуль, API может меняться.

## Документация

- https://docs.langchain4j.dev/tutorials/testing/ — моки, `AiServiceCapture`, judge
- https://docs.langchain4j.dev/tutorials/evaluation/ — repeated runs, pass rate
- Альтернативы: DeepEval, Promptfoo, Ragas
