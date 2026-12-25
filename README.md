# llm-eval-demo

Примеры eval'ов для LLM-приложений на Java. Курс «AI-First QA Engineer».
Структура занятия по этому материалу — `LESSON.md`.

Требования: Java 21 (Gradle — через wrapper, установка не нужна).

## Запуск

```bash
./gradlew test
./gradlew runSimpleEval
```

На Windows в cmd/PowerShell — `gradlew.bat test` вместо `./gradlew test`.

Моки проходят без ключей. Тесты с реальной моделью пропускаются, если нет ключа, —
сборка зелёная. Конфигурация провайдер-нейтральная:

```bash
EVAL_PROVIDER=gemini        # gemini | openai | anthropic, дефолт gemini (бесплатный
                            # ключ: https://ai.google.dev/gemini-api/docs/api-key)
EVAL_API_KEY=...            # ключ к API провайдера — единственная ключевая переменная
EVAL_APP_MODEL=...          # перекрытие запиненных дефолтов — eval и существует,
EVAL_JUDGE_MODEL=...        # чтобы сравнивать версии моделей без правок кода
EVAL_REPEATS=10             # повторов на вопрос в eval; меньше — только smoke
                            # внутри жёсткой квоты, не измерение
EVAL_PACE_MS=15000          # пауза между итерациями против поминутных лимитов;
                            # на платном тира можно 0
```

Прогон на другом провайдере: `EVAL_PROVIDER=anthropic EVAL_API_KEY=... ./gradlew test`.
На другой версии модели: `EVAL_APP_MODEL=gemini-3.5-flash ./gradlew test`.
Учтите: flash-модели Gemini выше lite (3.5-flash, 3.6+, 3.8) — reasoning, думают
60-90+ секунд на вызов; таймаут клиента увеличен до 3 минут, но прогон станет
заметно медленнее, а под нагрузкой такие модели ещё и отвечают 500.

OpenAI-совместимые endpoint'ы — через `EVAL_BASE_URL`. Groq даёт free tier
~1000 запросов/день на модель без карты (против ~20 у Gemini — удобно для домашки):

```bash
EVAL_PROVIDER=openai EVAL_BASE_URL=https://api.groq.com/openai/v1 \
EVAL_API_KEY=... EVAL_APP_MODEL=openai/gpt-oss-20b EVAL_JUDGE_MODEL=openai/gpt-oss-120b \
./gradlew test
```

У Groq free tier — поминутный лимит ~10 RPM на модель. Eval x10 повторов
естественно требует 20-30 RPM, поэтому итерации разнесены паузами (`EVAL_PACE_MS`,
дефолт 15с — отсюда прогон в минуты, а не секунды; на платном тира можно
`EVAL_PACE_MS=0`). Без пауз статистика умирает по 429 раньше, чем доходит
до ответов модели — бюджет квоты это входной параметр дизайна eval, а не мелочь.

## CI

Два workflow, по доктрине урока: `ci.yml` — детерминированная проверка на каждый
push (моки, зелёная без секретов); `eval.yml` — live eval не в каждой сборке, а
по событию: изменение промпта, модели или датасета, плюс ручной запуск.
Чтобы eval бегал live, добавьте секрет `EVAL_API_KEY` в настройках репозитория —
без него тесты чисто скипаются, workflow всё равно зелёный.

## Файлы

- `src/main/resources/golden-dataset.txt` — golden dataset: вопрос|эталон, плюс необязательная третья колонка — must-not критерий («чего в ответе быть не должно»), комментарии `#`
- `src/main/java/demo/GoldenCase.java` — загрузка датасета из файла, чистый JDK
- `src/main/java/demo/SimpleEval.java` — eval без зависимостей: цикл по golden dataset, сравнение строк, accuracy
- `src/main/java/demo/CapitalAssistant.java` — приложение, которое тестируем: AI-сервис с системным промптом и тулом. В main, как в реальном проекте: приложение в main, eval'ы в test
- `src/test/java/demo/CapitalAssistantMockTest.java` — `MockChatModel`: тесты кода вокруг модели — промпт, тулы, ошибки. Без ключа и сети
- `src/test/java/demo/CapitalJudgeTest.java` — `judge.assertThat`: ответы приложения против критериев + дискриминация судьи: ловит заведомо неверный ответ и различает must/must-not
- `src/test/java/demo/CapitalEvalTest.java` — `judge.evaluate()`: pass rate по датасету, 10 повторов каждого вопроса, порог в процентах
- `src/test/java/demo/DemoModels.java` — провайдер-нейтральная конфигурация: провайдер — строка-параметр, дефолты моделей с перекрытием через env

## Ограничения

- Полный прогон — порядка 100 вызовов API: eval — 30 итераций (3 кейса x 10 повторов)
  по 2 вызова приложения (раундтрип тула) + 1 вызов судьи, плюс одиночные кейсы judge-теста.
  Дневной лимит free Gemini такой прогон не вмещает — он для smoke-проверок
  (`./gradlew test --tests 'demo.CapitalJudgeTest'` — 4 теста, считанные вызовы);
  полный eval x10 — это groq free (~1000/день) или платный ключ. Это не дефект демо,
  а измеряемая реальность: статистика по повторам стоит денег, и выбор провайдера
  под бюджет — часть инженерии eval.
- Модели Gemini 2.x для новых ключей недоступны (`ModelNotFound`), pro-модели — 429. Приложение — `gemini-3.5-flash-lite`, судья — `gemini-3.1-flash-lite`: обе быстрые (~2с на вызов), весь прогон — секунды, а не минуты. «Сильные» reasoning-модели в роли судьи не нужны демо-датасету: измерено, что lite-судья корректно различает верные и неверные ответы.
- Флаг `-parameters` в `build.gradle` обязателен: без него `@Tool`-методы получают `null` вместо аргументов.
- Error handler'ы тулов заданы явно: дефолт передаёт модели текст любого исключения, включая внутренние детали приложения.
- Gemini 3.x — thinking-модели: при вызове тулов API требует возвращать thought_signature в следующем запросе. В langchain4j за это отвечают флаги `returnThinking`+`sendThinking` (оба дефолтно выключены) — без них любое приложение с тулами на Gemini падает 400. Выставлены в `DemoModels`, не удаляйте.
- `langchain4j-test` — experimental, API может меняться.

## Документация

- https://docs.langchain4j.dev/tutorials/testing/ — моки, `AiServiceCapture`, judge
- https://docs.langchain4j.dev/tutorials/evaluation/ — repeated runs, pass rate
- Альтернативы: DeepEval, Promptfoo, Ragas
