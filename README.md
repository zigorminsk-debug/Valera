# Валера

Android voice assistant with a hybrid AI architecture:

- **Cloud:** Gemini (`gemini-2.0-flash`) with Google Search grounding for fresh information.
- **On device:** Gemma through MediaPipe Tasks GenAI as an offline fallback.
- **Speech:** Vosk Russian wake-word recognition (`валера`) and command capture.
- **Voice:** Google WaveNet TTS, then ElevenLabs, then Android TTS as fallbacks.
- **Memory:** a bounded conversation history is stored on the device. Web grounding is RAG, not model retraining.
- **Device control:** voice skills for calls, SMS, apps, links, Wi‑Fi/Bluetooth, volume, flashlight, alarms/timers and Accessibility actions.
- **Updates:** GitHub Releases are polled while the assistant service is running; a new APK is downloaded and the system installer is opened.

## Build locally

Open the project in Android Studio with JDK 17 and Android SDK 34, or run:

```bash
gradle :app:assembleDebug
```

For a local release build, copy `local.properties.example` to `local.properties` and add your keys. `local.properties`, keystores and API keys are ignored by Git. The app can also accept keys in **Настройки → Ключи API** at runtime.

## GitHub Actions

The workflow builds every pushed branch. A GitHub Release is published only from `main`, and only when all signing secrets are present:

- `SIGNING_KEYSTORE` — base64-encoded persistent JKS keystore;
- `KEY_ALIAS`, `KEY_STORE_PASSWORD`, `KEY_PASSWORD`;
- optional cloud keys: `GEMINI_API_KEY`, `GOOGLE_TTS_API_KEY`, `ELEVENLABS_API_KEY`, `GOOGLE_SEARCH_API_KEY`, `GOOGLE_SEARCH_ENGINE_ID`.

Each workflow run uses `github.run_number` for `versionCode` and `versionName=1.0.<number>`. The release tag is `v1.0.<number>`. Without signing secrets CI still performs an unsigned validation build, but deliberately does not publish a release.

## Local Gemma model

Model weights are large and are not bundled in the APK. In the app open **Ключи API → Скачать локальную Gemma**. The downloader uses the official LiteRT Community Gemma 3 1B INT4 `.task` file (about 555 MB). If the repository is gated, accept the Gemma terms on Hugging Face and enter a read token as `HUGGINGFACE_TOKEN` in the same settings dialog. The token is used only for that download and is not committed to the repository.

The downloaded file is cached as `filesDir/gemma3-1b-it-int4.task`. Without a downloaded model, the app reports that local inference is unavailable and uses the cloud provider when configured.

## Android limitations

Calls, SMS, contacts, microphone and notifications require the corresponding runtime permissions. Accessibility actions require enabling **Valera** in Android Accessibility settings. Some Wi‑Fi/Bluetooth/torch operations are restricted by the Android version or device manufacturer; the app reports failures instead of claiming success. The foreground microphone service must be allowed by the system on newer Android versions.
