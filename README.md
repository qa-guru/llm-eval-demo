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
EVAL_API_KEY=...            # или стандартная переменная провайдера: GEMINI_API_KEY /
                            # OPENAI_API_KEY / ANTHROPIC_API_KEY
EVAL_APP_MODEL=...          # перекрытие запиненных дефолтов — eval и существует,
EVAL_JUDGE_MODEL=...        # чтобы сравнивать версии моделей без правок кода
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

У Groq free tier — поминутный лимит ~10 RPM на модель. Сьют делает 6 вызовов
на модель, поэтому повторный прогон сразу после первого пересекает минутное
окно и ловит 429. Это инфраструктурный шум, а не регрессия — перезапуск через
минуту, а не правка кода.

## CI

Два workflow, по доктрине урока: `ci.yml` — детерминированная проверка на каждый
push (моки, зелёная без секретов); `eval.yml` — live eval не в каждой сборке, а
по событию: изменение промпта, модели или датасета, плюс ручной запуск.
Чтобы eval бегал live, добавьте секрет `EVAL_API_KEY` в настройках репозитория —
без него тесты чисто скипаются, workflow всё равно зелёный.

## Файлы

- `src/main/resources/golden-dataset.txt` — golden dataset: вопрос|эталон, комментарии `#`
- `src/main/java/demo/GoldenCase.java` — загрузка датасета из файла, чистый JDK
- `src/main/java/demo/SimpleEval.java` — eval без зависимостей: цикл по golden dataset, сравнение строк, accuracy
- `src/test/java/demo/CapitalAssistantMockTest.java` — `MockChatModel`: тесты кода вокруг модели — промпт, тулы, ошибки. Без ключа и сети
- `src/test/java/demo/CapitalJudgeTest.java` — `judge.assertThat`: ответы реальной модели против критериев
- `src/test/java/demo/CapitalEvalTest.java` — `judge.evaluate()`: pass rate по датасету + порог с запасом
- `src/test/java/demo/DemoModels.java` — выбор провайдера по ключу в окружении

## Ограничения

- Полный прогон — 12 вызовов API (6 к приложению, 6 к судье). Free-тариф Gemini — порядка 20 запросов/день на модель плюс поминутный лимит:
  один прогон может упасть 429, а через минуту пройти. Это инфраструктурный шум,
  а не регрессия — точечные перезапуски и паузы, не смена кода. Точечный запуск: `./gradlew test --tests 'demo.CapitalEvalTest'`.
- Модели Gemini 2.x для новых ключей недоступны (`ModelNotFound`), pro-модели — 429. Приложение — `gemini-3.5-flash-lite`, судья — `gemini-3.1-flash-lite`: обе быстрые (~2с на вызов), весь прогон — секунды, а не минуты. «Сильные» reasoning-модели в роли судьи не нужны демо-датасету: измерено, что lite-судья корректно различает верные и неверные ответы.
- Флаг `-parameters` в `build.gradle` обязателен: без него `@Tool`-методы получают `null` вместо аргументов.
- Error handler'ы тулов заданы явно: дефолт передаёт модели текст любого исключения, включая внутренние детали приложения.
- Версии зависимостей залочены в `gradle.lockfile`: бамп — осознанный шаг
  `./gradlew dependencies --write-locks`, иначе разрешится залоченная версия.
- `langchain4j-test` — experimental, API может меняться.

## Документация

- https://docs.langchain4j.dev/tutorials/testing/ — моки, `AiServiceCapture`, judge
- https://docs.langchain4j.dev/tutorials/evaluation/ — repeated runs, pass rate
- Альтернативы: DeepEval, Promptfoo, Ragas
