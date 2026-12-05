# NEXVARY Voice

**Professional Android voice-translation studio with an isolated Ubuntu translation service.**

> Android **0.6.1** connects to Python engine **0.6.2** for turn-based text and speech translation. The text path accepts typed text or a transcript from Android speech recognition. It shows the original and translated text and requests playback from Android Text-to-Speech. The engine needs separately installed Argos language packs. Direct microphone streaming uses segmented audio and additional models.

## Modules

| Module | Current implementation | Planned next |
| --- | --- | --- |
| Android interpreter | Compose UI with Arabic RTL, typed or speech-recognized turns, direction swap, HTTPS, desktop QR pairing and system TTS | Physical-device verification |
| Python translation engine | FastAPI text translation, Argos installed-model backend, explicit errors, optional token, text and segmented PCM16 audio WebSocket with optional Whisper ASR + Piper speech output | Latency optimization, model benchmarking |
| Live broadcast | Android microphone PCM16 transport, desktop microphone client and half-duplex translated TTS | Faster streaming, OBS virtual-mic adapter and low latency |
| Recorded video | Android SRT import/export; offline Whisper/Argos/Piper (or opt-in Edge online) auto-dubbing to MP4+SRT | Speaker diarization, voice cloning with consent, quality alignment |
| Windows | Working Tkinter Voice Studio GUI and microphone client source | Installer and OBS virtual-mic driver integration |

## Quick start (engine)

Requires Python 3.11+.

```sh
cd engine
python -m venv .venv
. .venv/bin/activate
pip install -e ".[dev]"
python -m voice_engine.server --host 127.0.0.1 --port 8000
```

On Windows activate with `.venv\Scripts\activate` instead.

Models are *not bundled* and never downloaded automatically:

```sh
pip install argostranslate
python -m voice_engine.install_models --source ar --target en --accept-download
python -m voice_engine.install_models --source en --target hi --accept-download
```

Some language pairs require a pivot through English and installed models in **both directions** for a full bilingual conversation. Availability depends on Argos catalog coverage.

```sh
curl http://127.0.0.1:8000/health
curl -X POST http://127.0.0.1:8000/v1/translate -H "Content-Type: application/json" -d '{"text":"مرحبا","source_language":"ar","target_language":"en"}'
```

An unavailable pair responds with HTTP 503 and `model_unavailable` rather than fabricated text. When `NEXVARY_API_TOKEN` is set, add `Authorization: Bearer <token>` to API requests; enable HTTPS and authentication **before any network exposure**. Never expose a development HTTP server publicly.

## Lightweight control-plane gateway for resource-constrained Ubuntu

For existing Ubuntu systems with about 1 GiB RAM, **do not run the full speech-model container**. A separate, non-inference gateway is now available with its own Dockerfile and Compose project, at a localhost-only port (default 18782). It forwards requests to a separate authenticated HTTPS inference worker **only after you configure that worker**; otherwise translation correctly returns HTTP 503. No model files are downloaded and existing FG MTM/Outline/Nginx services are not modified.

See [lightweight gateway deployment](docs/GATEWAY_DEPLOYMENT.md). No deployment on the user's Ubuntu host has been performed.

## Ubuntu Docker deployment

Read [deploy/ubuntu/README.md](deploy/ubuntu/README.md). **No remote server installation has been performed**. Run the read-only preflight before deploying into any existing Ubuntu production machine.

## Android

Open `android/` in Android Studio with JDK 17, Android SDK 35, Build Tools 35.0.0 and Gradle 8.9.

```sh
cd android
gradle :app:assembleDebug :app:testDebugUnitTest :app:assembleRelease
gradle :app:connectedDebugAndroidTest  # Run with an API 35 emulator or connected test device
```

For a debug install, run `adb install -r app/build/outputs/apk/debug/app-debug.apk`. The emulator can use `http://10.0.2.2:8000` to reach the default loopback engine. The conversation client limits debug HTTP to local addresses. On a physical phone, scan the computer’s QR code on the same Wi-Fi or enter a reachable HTTPS endpoint and its bearer token. The release build requires HTTPS and the release APK needs the owner’s signing key before distribution.

Open **Conversation**, choose distinct languages, then type or record a sentence. Android speech recognition may send audio to its provider. Review the transcript and select **Translate and speak**. Playback uses the installed Android TTS voice and the current Android audio output. The connection check verifies API access. Translation itself requires the selected Argos language packs.

**بالعربية:** ابنِ التطبيق بالأوامر أعلاه وثبّت نسخة الاختبار بأمر `adb install`. على هاتف فعلي، امسح QR من الكمبيوتر على شبكة Wi‑Fi نفسها أو أدخل رابط HTTPS ورمز المصادقة في الإعدادات. افتح المحادثة واختر لغتين مختلفتين، ثم اكتب الجملة أو سجّلها وراجع النص واضغط **ترجم وانطق**. قد ترسل خدمة Android للتعرّف على الكلام الصوت إلى مزوّدها. يعتمد النطق على صوت Android المثبّت، وتعتمد الترجمة على حزم Argos للغتين. يحتاج توزيع نسخة الإصدار إلى توقيع المالك.

See [Android pairing and transport](docs/SECURITY.md), [0.6.1 acceptance evidence](docs/ANDROID_0_6_1_ACCEPTANCE.md), the [physical-device test protocol in Arabic](docs/ANDROID_FIELD_TEST_AR.md), and [audio workflows](docs/AUDIO_WORKFLOWS.md).

## Other commands

```sh
cd engine
python -m pytest -q
python -m voice_engine.subtitles input.ar.srt output.en.srt --source ar --target en
python -m voice_engine.video_mux video.mp4 translated_audio.wav output.mp4
```

The last command **only** combines audio already produced elsewhere. It does not claim to synthesize translated speech.

## Architecture, security and product roadmap

See [docs/ARCHITECTURE.md](docs/ARCHITECTURE.md), [docs/ROADMAP.md](docs/ROADMAP.md), and [docs/SECURITY.md](docs/SECURITY.md).

## Current scope

Segmented speech translation and automatic dubbed MP4 generation are implemented but need model setup and real-content validation; simultaneous zero-delay conversation and Windows virtual microphone injection are **not** implemented. A successful APK build does not establish low-latency translation quality or Bluetooth headset compatibility. The backend needs language packs and HTTPS when accessed across the internet.

## License

No license grant has been selected yet. Third-party models and software have their own licenses; verify their compatibility before distributing. Do not interpret the repository's public visibility as an open-source license grant.

## Six-language Windows model setup (0.4.1)

Arabic, English, Italian, Russian, Spanish and Bengali are now exposed throughout the backend, Android and Windows clients. See [tools/windows/README-LANGUAGES.md](tools/windows/README-LANGUAGES.md) for opt-in model downloads, voice licenses and localhost engine startup. Code support does not mean the AI model files are included or already installed on your computer.
