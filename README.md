# llm-eval-demo

Минимальный пример eval'ов для LLM-приложений на Java — учебный материал курса «AI-First QA Engineer».

Три слоя, от простого к production-подходу:

| Слой | Файл | Что показывает | Цена прогона |
|---|---|---|---|
| 1. Eval своими руками | `src/main/java/demo/SimpleEval.java` | eval — это цикл по golden dataset'у с подсчётом accuracy. Никакой магии и зависимостей | 0 |
| 2. Моки | `src/test/java/demo/CapitalAssistantMockTest.java` | тестируем **свой код** вокруг модели: системный промпт, вызовы тулов, негативные пути. Детерминированно, в каждой сборке | 0 |
| 3. Judge + eval | `src/test/java/demo/CapitalJudgeTest.java`, `CapitalEvalTest.java` | тестируем **качество реальной модели**: LLM-as-judge с критериями, verdicts с объяснениями, pass rate по датасету | деньги + время |

## Ключевые понятия

- **Golden dataset** — пары «вход → эталон». В файлах это `GoldenCase(question, expectedCapital)`.
- **Judge** — кто решает, засчитан ли ответ. Для точных проверок — сравнение строк; для свободных формулировок — другая модель (LLM-as-a-judge).
- **Eval** — прогон по всему датасету с метрикой (pass rate), которую сравнивают между версиями промпта/модели.

## Запуск

```bash
# слои 1-2 — без ключа, бесплатно:
mvn test                                    # моки зелёные, judge-тесты пропустятся
mvn compile && java -cp target/classes demo.SimpleEval

# слой 3 — нужен любой из ключей:
GEMINI_API_KEY=... mvn test                 # бесплатный: https://ai.google.dev/gemini-api/docs/api-key
OPENAI_API_KEY=sk-... mvn test              # или OpenAI
```

Провайдер выбирается автоматически в `DemoModels`: Gemini, если есть `GEMINI_API_KEY`, иначе OpenAI.
Ключи — только в переменных окружения, никогда в коде. Если есть оба ключа, приложение и судья
оказываются из разных семейств — так рекомендует документация.

Без ключей тесты с реальной моделью gracefully пропускаются — сборка не падает.

## Квоты free-тарифа Gemini — тоже учебный материал

- Лимит порядка **20 запросов/день на модель**. Полный `mvn test` тратит ~6 запросов пула судьи
  (3 кейса × judge) + столько же пула приложения — итерируйтесь точечно: `mvn test -Dtest=CapitalEvalTest`.
- Модели 2.x для новых ключей выведены из обращения (`ModelNotFound` с рекомендацией внутри ошибки) —
  хороший живой пример, почему версии пинуют и следят за deprecation-страницами провайдера.
- Pro-модели на free-ключе отвечают 429. Поэтому судья — `gemini-3.8-flash`: сильнейший из бесплатных.

## Два гвоздя

1. **`-parameters` флаг компилятора** — без `<maven.compiler.parameters>true</maven.compiler.parameters>` тулы получают `null` вместо аргументов (Java стирает имена параметров). Уже включён в `pom.xml`; уберите — и `usesToolToAnswer` покажет, зачем он.
2. **Дефолтный error handler** — без явного `ToolExecutionErrorHandler` сообщение *любого* исключения уходит модели, включая внутренние детали. В проде обработчик конфигурируют явно.

## Что почитать дальше

- [LangChain4j: Testing](https://docs.langchain4j.dev/tutorials/testing/) — моки, `AiServiceCapture`, judge
- [LangChain4j: Evaluation](https://docs.langchain4j.dev/tutorials/evaluation/) — repeated runs, почему один прогон — не вердикт
- Фреймворки побогаче: DeepEval (pytest-style), Promptfoo (YAML + CI), Ragas (RAG-метрики)

`langchain4j-test` — experimental-модуль: API может меняться между версиями.
