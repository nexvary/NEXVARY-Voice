# Delivery roadmap

## Android 0.6.1 release candidate

- **The API 35 emulator verified** typed turns, draft restoration, language swap, original and translated text, missing-model feedback, connection rechecking after credential edits, and the pairing control in five interface languages. A TLS fixture covers fingerprint matching, session recovery and clearing local pairing state. See [acceptance evidence](ANDROID_0_6_1_ACCEPTANCE.md).
- **Partial evidence** covers Android permission handlers, `SpeechRecognizer` integration, editable transcript review, TTS routing, QR camera flow, and the joint Android/desktop session lifecycle through source review and component tests. The field protocol covers the remaining device and provider behavior. [Physical-device protocol](ANDROID_FIELD_TEST_AR.md)
- **Physical hardware and external providers are required** to run the field protocol with a phone, a trusted desktop bridge, approved Argos language packs in both directions, the configured Android recognition and TTS providers, and a paired Bluetooth headset where applicable.
- **Release signing requires owner approval.** Confirm the distribution key and channel, sign the release artifact, verify its identity and upgrade path, and repeat acceptance on the approved signed package.
- **Public distribution is NO-GO.** The physical-device record and approved release signature are pending. [Distribution gates](ANDROID_0_6_1_ACCEPTANCE.md)

## Other milestones

- Engine and Ubuntu milestones include the FastAPI translation API, isolated engine and lightweight gateway Compose projects, and local deployment preflight. An actual external inference worker and real-device latency and quality measurements remain separate work.
- Subtitle and recorded-video milestones include SRT import and export, synthetic FFmpeg validation, and the separate translated-audio mux tool.
- The segmented PCM16 speech path uses 3.2-second turns with ASR, translation and synthesis. Follow-up work covers continuous low-latency speech and overlapping speakers.
- Windows includes a desktop microphone client. Follow-up work covers virtual microphone and OBS routing and signed installer validation. See [Windows setup](DEVICE_SETUP.md).
- Video follow-up covers timeline alignment, background audio, multiple speakers and consent for voice identity use.
