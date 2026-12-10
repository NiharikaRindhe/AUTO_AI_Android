# Gem AI

Offline voice assistant for an Android 14 car head unit. See `Gem AI Implementation Guide.md` and `docs/AutoAI_Features.md`.

## Build

1. Android Studio → **Open** → this folder. Let it sync (it downloads Gradle 8.11.1 and SDK 35 if missing).
2. Run the `app` configuration on the head unit or a phone (Android 14+).
3. Unit tests: right-click `app/src/test` → **Run tests**.

## First run on the device

1. Open Gem AI → **Permissions** → allow all.
2. **Allow overlay** → enable Gem AI.
3. **Start Gem AI**. The orb appears bottom-right. Tap it and speak, or type a command on the setup screen.

## Test from a PC

```
adb shell am start-foreground-service -n com.vega/.service.VegaService -a com.vega.action.TEXT --es text "take me to pune railway station"
adb shell am start-foreground-service -n com.vega/.service.VegaService -a com.vega.action.TALK
adb pull /sdcard/Android/data/com.vega/files/vega-trace.log
adb logcat -s Vega   # log tag is still "Vega" inside the code
```

## Code map

- `llm/`: command format, parser, fixed-phrase rules, `PatternLlm` (stand-in for Qwen)
- `brain/`: `Assistant` state machine, `Brain` (rules → LLM), contact matching, reply templates
- `actions/`: apps, system, media, navigation, calls, messages, simulated car
- `speech/`: speech-to-text and text-to-speech interfaces with Android implementations
- `service/`: foreground service, boot receiver
- `ui/`: driving dashboard, car, manual, messages, calls, conversation, settings and orb overlay

## Driving interface

The app follows [docs/UI.md](docs/UI.md): charcoal and copper styling, 28 dp cards, large pill controls, a shared shader orb, and a focus view. Wide displays use side navigation; phones use a bottom bar and More menu. Night, Day and ambient-light Auto modes are available under Settings.

My car includes a rotatable generic 3D illustration and controls for the existing window/climate simulation. Messages and Calls use the existing assistant actions; the manual keeps its offline source references. Vehicle hardware is not connected. Noto Sans and its Devanagari companion are bundled with licenses in `docs/licenses`.

Build validation covers compilation, lint and command/manual regression tests. The redesigned APK has now been installed in the emulator and its checksum verified against the built file. The Drive dashboard and My car screens were visually inspected; screenshots are under `app/build/ui-review`. Target-IVI frame times, glare, voice accuracy and whole-device 4 GB RAM behaviour still need hardware testing.

## Offline car-manual answers

The app includes searchable text from the supplied 136-page Nano PDF. Car questions use this local manual before any chat server, with PDF page references and an **OFFLINE MANUAL** source label. No LLM, embedding model, PC server or internet is required for this lookup. Weak matches are declined; unspecified warning lights prompt a request for the light's name.

Try: **"What tyre pressure should I keep?"**, **"The engine is overheating"**, or **"My engine will not start"**. Replies quote related manual text; they do not establish the exact fault. Text lookup is English. Offline voice still requires an installed offline speech pack and voice on the device. Scanned pages and figures require separate OCR/interpretation.

Offline, the app answers car questions from this local manual. Online, car questions go to the Gem AI server (manual search plus conversation), general questions get a Wikipedia summary (through DuckDuckGo) and news gets Google News headlines, and the app fetches the weather itself from Open-Meteo. None of these need an API key.

To prepare another PDF on Windows, use the configured Python environment and rebuild the app:

```powershell
python scripts/prepare_offline_manual.py path/to/manual.pdf --car YOUR_CONFIGURED_CAR_ID --title "Your car manual"
```

The car ID must equal `vega.car` in `local.properties` (default: `sample`). Preparation does not upload the PDF. The generated package is at `app/src/main/assets/manuals/offline-manual.json`; it contains extracted text and PDF page numbers, not the original PDF or its diagrams. Check the manual matches the vehicle's year and variant before deployment.

## Window follow-up corrections

Gem AI remembers the recent window request locally for up to two minutes, until another topic starts:

- Say **"open the windows"**, then **"not all"**. Gem AI asks which windows you mean.
- Answer **"only mine"**, **"the passenger window"**, **"the front ones"**, or a specific rear window.
- Say **"open the windows but not all"** to ask for a selection before any window changes.
- Say **"cancel"** to stop the clarification without further changes.

Corrections preserve the previous opening amount and restore other simulated windows to their positions before that request. They work without the server. Negative or unclear answers do not select a window automatically. These controls still change the on-screen simulation, not real car hardware.

## Still to come

- sherpa-onnx: wake word, VAD, Zipformer speech-to-text, Piper voices (swap in behind `SpeechToText` / `TextToSpeechEngine`)
- llama.cpp + Qwen (swap in behind `LlmEngine`)
- AccessibilityService for "number two" on YouTube / Maps results
- NotificationListenerService for message announcements and WhatsApp
- Incoming call announcements
