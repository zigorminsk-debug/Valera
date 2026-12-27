# Valera — agent handoff

Это файл для следующего агента, который продолжит работу в репозитории
`zigorminsk-debug/Valera`. Документ описывает состояние на 2026-12-27 и не содержит
секретов, паролей, приватных ключей или токенов.

## 1. Репозиторий и ограничения сессии

- Рабочий каталог: `/home/user/Valera`.
- Текущая ветка: `arena/45a3c90d-valera` (status `active` в Arena).
- Базовый коммит из заметки сессии: `bb42bc77cc6e196194cf5dd6bd0376d4249af535`.
- Не переключать, не переименовывать и не создавать другие ветки для этой сессии.
  Все изменения, коммиты и push должны относиться к текущей ветке.
- Перед изменениями выполняйте `git status --short --branch` и `git diff --check`.
- Последняя проверенная кодовая сборка: commit `290e261` (`Sign validation APKs with
  temporary CI keys`). Документационный коммит после него не меняет приложение.
- В песочнице нет локального Android SDK и Gradle wrapper. Локальная компиляция Android
  не выполнялась; проверки Kotlin/XML были статическими. Источник компиляции — GitHub
  Actions, а не локальный Gradle.
- Исходные решения пользователя: hybrid LLM (Gemini + локальный fallback), cloud TTS
  как предпочтительный вариант, API-ключи добавляются позже; ключи не hardcode.
- Не выводите секреты в чат, логи, документацию, commit или pull request. Не запрашивайте
  у пользователя GitHub password, PAT, OAuth token или 2FA. Для GitHub Secrets используйте
  защищённый интерфейс/settings; значения не должны попадать в этот файл.

## 2. Что уже реализовано

### Android-приложение

- `applicationId = com.valera`, `namespace = com.valera`, `minSdk = 24`,
  `targetSdk = 34`, `compileSdk = 34`.
- AGP `8.7.3`, Kotlin `2.0.21`, Java/Kotlin target `17`.
- `multiDexEnabled = true`; ABI `arm64-v8a` и `x86_64` для MediaPipe native libraries.
- `MainActivity` обеспечивает экран состояния/лога, запуск/остановку сервиса, настройки
  ключей, ручную проверку обновлений и переход в Accessibility settings.
- `AssistantService` — foreground service с типом `microphone`. Цикл:
  Vosk wake-word `валера` → захват команды → `SkillRegistry` или `LlmManager` → TTS →
  повторное arming wake-word.
- `ValeraAccessibilityService` экспортирован для системного binding с permission
  `android.permission.BIND_ACCESSIBILITY_SERVICE`.
- `FileProvider` и system installer используются для обновления APK.

### Речь и LLM

- Vosk Russian model `vosk-model-small-ru-0.22`, sample rate `16000`, wake word `валера`.
  URL: `https://alphacephei.com/vosk/models/vosk-model-small-ru-0.22.zip`.
  Модель скачивается один раз в `filesDir/vosk-model-small-ru-0.22`; ZIP extraction
  проверяет canonical path и защищён от Zip Slip.
- `GeminiProvider` обращается к `gemini-2.0-flash` через REST, ключ передаётся header
  `x-goog-api-key`, а не query parameter. При `useSearch` добавляется Gemini tool
  `google_search`.
- `LlmManager` использует mutex, историю и heuristic triggers для поиска. При отсутствии
  ключа/сети или exception облачного вызова пытается локальную модель. HTTP error JSON
  сейчас может быть возвращён как текст ответа; это отдельный runtime edge case.
- `LocalLlmProvider` — MediaPipe Tasks GenAI `LlmInference`, CPU backend, model path
  `filesDir/gemma3-1b-it-int4.task`, max tokens `1024`; умеет `close()`.
- `LocalModelManager` скачивает необязательную Gemma INT4 `.task` (~555 MB) из
  `litert-community/Gemma3-1B-IT`; URL:
  `https://huggingface.co/litert-community/Gemma3-1B-IT/resolve/main/gemma3-1b-it-int4.task?download=true`.
  Для gated repository используется runtime `HUGGINGFACE_TOKEN`. Скачивание идёт во `.part`,
  затем rename в `filesDir`.
- `ConversationMemory` хранит последние turns как JSON в `filesDir/conversation.json`,
  максимум 20 turns (40 сообщений). Это persistent context, но **не векторный RAG**:
  embeddings/index/retraining не реализованы. Google Search grounding — отдельный tool.
- `TtsManager`: выбор Google Cloud TTS при наличии ключа, затем ElevenLabs при отсутствии
  Google ключа, затем Android TTS. При ошибке облачного fetch текущий код в общем случае
  fallback-ит на Android TTS; chain Google → ElevenLabs → Android требует отдельной
  проверки/исправления.

### Device и skills

- `SkillRegistry` выбирает первый подходящий skill.
- Реализованы skills для звонков, SMS, запуска приложений, ссылок, Wi-Fi, Bluetooth,
  громкости, фонарика, будильников/таймеров, Accessibility actions и веб-поиска.
- `DeviceController` оборачивает Android API и возвращает русские строки подтверждения/
  ошибки. Wi-Fi/Bluetooth/torch и другие device operations зависят от API level,
  permissions и производителя; runtime-проверка на физическом устройстве ещё нужна.
- Manifest содержит microphone, contacts, SMS, phone, camera, Bluetooth, notifications,
  foreground microphone service, install-packages и Accessibility-related permissions.

### GitHub и обновления

- `github/GitHubClient.kt` — небольшой REST client для
  `zigorminsk-debug/Valera`; public reads работают без token, writes требуют
  `Config.githubApiToken`.
- Поддерживаемые голосовые операции:
  - список открытых Issues, PR и Releases;
  - создать Issue;
  - закрыть Issue по номеру;
  - создать PR из **уже существующего** `head` в `base`.
- Примеры: `покажи задачи`, `покажи пр`, `покажи релизы`, `создай задачу проверить
  сборку`, `закрой issue 12`, `создай пр из feature/auth в main с заголовком ...`.
- В приложении пока нет commit/push, создания branch, редактирования файлов, merge PR
  или close PR. Это неполная реализация общей фразы «работать с GitHub»; не считайте её
  завершённой без explicit scope.
- `AutoUpdater` читает latest GitHub Release, сравнивает numeric version, скачивает APK
  в cache и открывает system installer через FileProvider. При работающем service проверка
  выполняется через 60 секунд, затем каждые 6 часов.

## 3. Конфигурация и секреты (только имена)

### Local / runtime

- `local.properties.example` содержит пустые placeholders; скопируйте в `local.properties`.
- Runtime UI поля: `GEMINI_API_KEY`, `GOOGLE_TTS_API_KEY`, `ELEVENLABS_API_KEY`,
  `GITHUB_API_TOKEN`, `HUGGINGFACE_TOKEN`.
- Runtime values хранятся в private `SharedPreferences` `valera_keys`; это **не encrypted
  storage**. `Config` также загружает compile-time значения из `BuildConfig`.
- Compile-time values попадают в APK через `BuildConfig`; для production это небезопасно
  для секретов. Предпочтительнее backend proxy или runtime/encrypted configuration.
- `GOOGLE_SEARCH_API_KEY` и `GOOGLE_SEARCH_ENGINE_ID` присутствуют в конфигурации, но
  текущий `GeminiProvider` использует Gemini `google_search`, а не отдельный Custom Search
  JSON API.

### GitHub Actions Secrets

Постоянная подпись:

- `SIGNING_KEYSTORE` — base64 PKCS12 keystore;
- `KEY_ALIAS`;
- `KEY_STORE_PASSWORD`;
- `KEY_PASSWORD`.

Опциональные API values:

- `GEMINI_API_KEY`;
- `GOOGLE_TTS_API_KEY`;
- `ELEVENLABS_API_KEY`;
- `GOOGLE_SEARCH_API_KEY`;
- `GOOGLE_SEARCH_ENGINE_ID`;
- `GITHUB_API_TOKEN` — fine-grained PAT или GitHub App token с минимально необходимыми
  правами Issues/Pull requests/Contents. Автоматический `github.token` Actions намеренно
  не встраивается в APK.

Текущее состояние доступа в песочнице: `gh secret list` и попытка записи возвращали
HTTP 403 `Resource not accessible by integration`. `gh auth status` показывал авторизацию
как `zigorminsk-debug`, но текущий integration token не имеет права на Actions Secrets.
Не пытайтесь обойти это публикацией secret в репозитории или чате.

## 4. CI, signing и artifact

Workflow: `.github/workflows/build.yml`.

- Triggers: push в любую branch и `workflow_dispatch` с input `publish_release`.
- JDK 17, Android SDK 34, `android-actions/setup-android@v4`,
  `actions/setup-java@v5`, Gradle `8.9` через `gradle/gradle-build-action@v3` с
  `cache-disabled: true`.
- Build: `gradle :app:assembleRelease --console=plain`.
- `versionCode = github.run_number`, `versionName = 1.0.<run_number>`.
- Если все четыре persistent signing secrets присутствуют, CI декодирует base64 PKCS12 в
  `${{ runner.temp }}/valera-release.p12` и передаёт Gradle через временный env file.
- Если постоянных secrets нет, CI генерирует ephemeral RSA-2048 self-signed PKCS12 key
  для этой run (valid 2 days, alias `valera-temp`, random password). Это validation
  signing, не постоянная identity. Private PEM files удаляются сразу после создания
  PKCS12; runner temp remains ephemeral.
- После сборки обязательный шаг `Verify APK signature` запускает
  `$ANDROID_HOME/build-tools/34.0.0/apksigner verify --verbose` для каждого release APK.
- Artifact: `actions/upload-artifact@v4`, name `valera-apk-${{ github.run_number }}`,
  path `app/build/outputs/apk/release/*.apk`, `compression-level: '0'`.
  Это отключает compression внутри artifact ZIP, но GitHub по-прежнему скачивает artifact
  как ZIP container. Для raw `.apk` без ZIP нужен отдельный release asset/direct download.
- GitHub Release публикуется только при `success()`, `github.ref == refs/heads/main`,
  `steps.signing.outputs.persistent == 'true'` и разрешённом dispatch. Tag:
  `v1.0.<run_number>`. Release с temporary key никогда не публикуется.

### Последняя подтверждённая сборка

- Run: `52151171908` — success:
  `https://github.com/zigorminsk-debug/Valera/actions/runs/52151171908`.
- Job: `161262201488` — success, включая `Prepare signing key`, `Build release APK`,
  `Verify APK signature` и `Upload APK artifact`.
- SHA: `290e261e47a6d10cdd42851750737a3311799aaf`.
- Artifact: `valera-apk-10`, artifact ID `17992703264`, size `84,075,474` bytes:
  `https://github.com/zigorminsk-debug/Valera/actions/artifacts/17992703264`.
- Release не публиковался: branch не `main` и signing был temporary.
- Runtime installation на физическом Android не проверялась. Предыдущий screenshot
  показывал `app-release-unsigned.apk` и ошибку package installer; это была unsigned
  validation build, не доказательство повреждения APK.

## 5. История изменений, ошибок и уже применённых исправлений

Основные кодовые коммиты:

- `551005e` — исправлен ConstraintLayout namespace.
- `3a8f7c9` — cleanup LLM/Vosk, canonical-path ZIP protection, escaping BuildConfig strings.
- `f8825c8` — GitHub voice integration, PKCS12 signing support.
- `f5159ed` — artifact compression disabled (`compression-level: '0'`).
- `290e261` — temporary CI signing and APK signature verification.

Не повторяйте эти изменения без новой причины:

- Gradle cache restore HTTP 400: отключён Gradle cache (`cache-disabled: true`).
- Kotlin DSL `java.util.util` / unresolved `Properties`: добавлен явный
  `import java.util.Properties` в `app/build.gradle.kts`.
- ConstraintLayout `xmlns:app` указывал на `res/android`: исправлен на
  `http://schemas.android.com/apk/res-auto`.
- BuildConfig string escaping добавлен для кавычек/backslash/newline в secret values.
- Vosk ZIP extraction hardened canonical-path check.
- LLM/Vosk/TTS native resources получили cleanup; `AssistantService.onDestroy` закрывает
  `llm` и `tts`.
- `DeviceController.openApp` обрабатывает missing launch intent.

Полезные старые run IDs для контекста: `52147396137` (cache), `52147609568`
(Kotlin DSL), `52147820268` (missing Properties import), `52148056792` (namespace),
`52148242612` (successful earlier validation build at `551005e`).

## 6. Инструменты и известные dead ends

- `gh artifact` недоступна в этой версии CLI; используйте GitHub API для artifact list/
  download URL.
- `gh run view --log` и job `/logs` иногда давали EOF/signed-log errors. Job-page
  annotations и `gh run view --json ...` были более полезны.
- Manual workflow dispatch возвращал HTTP 403; push в текущую branch запускал CI.
- Попытка скачать artifact через `gh api .../zip` в песочнице завершилась EOF на редиректе
  на Azure blob storage. Это limitation песочницы, а не обязательно broken artifact.
- Локальные ignored files в `keystore/` могут существовать из ранних генераций. Они не
  tracked и не используются CI; не читайте, не печатайте и не коммитьте их содержимое.

## 7. Что делать следующим агенту

1. Сначала проверьте `git status`, `git log` и фактический SHA через git/GitHub API.
2. Для production signing настройте persistent secrets в GitHub через защищённый интерфейс;
   не используйте temporary key для updates или Releases.
3. Проверьте приложение на физическом Android: wake word, микрофон, TTS, cloud/local LLM,
   Vosk download, Gemma download, Accessibility, Device skills и AutoUpdater.
4. Решите scope неполных функций: полноценный RAG, fallback chain TTS, дополнительные
   GitHub операции (branch/file/commit/PR merge/close), raw APK download без ZIP.
5. После code changes запускайте CI и проверяйте именно новый run/SHA. Успешная сборка
   предыдущего commit не доказывает корректность новых правок.
6. Для продолжения работы в этой сессии используйте только текущую ветку и push в неё.

## 8. Полезные команды

```bash
git status --short --branch
git log -5 --oneline
gh run list --repo zigorminsk-debug/Valera --limit 5
gh run view <run_id> --repo zigorminsk-debug/Valera --json status,conclusion,headSha,url
gh api repos/zigorminsk-debug/Valera/actions/artifacts
```

После изменений:

```bash
git add <paths>
git diff --cached --check
git commit -m "<description>"
git push origin arena/45a3c90d-valera
```
