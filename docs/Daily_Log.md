# Vega — Daily Log

Newest first.

---

## 3 Nov 2026

**Voice fixes**
- "Listening but never hears you": the wake-word loop still held the mic when speech recognition started. Recognition now waits for it to let go. Recognizer errors are logged.
- Interrupt Vega by speaking (VAD): Silero VAD (`assets/vad/silero_vad.onnx`) watches the mic while Vega speaks and stops Vega after 0.35 s of speech. New `speech/BargeIn.kt`.
- Vega's own voice leaked into the mic and interrupted it. Speech must now be clearly louder than that echo.
- Tested on the emulator with the PC mic: Vega no longer interrupts itself. Interrupting with a real voice is not tested yet.

**Open**
- Wake word still unreliable with the PC mic (loud, distorted audio). Needs a clean recording of "Hello Vega" to tune.
- The first word spoken over Vega can be lost, because recognition starts about 0.5 s later.
- Test interrupting on a phone and on the head unit, where echo is different.

---

## 2 Nov 2026

**Website copy**
- Wrote the Vega product text for the company website, checked against the feature list and code.
- Left out car controls (simulated) and car manual answers (sample data, server not running).

**Full check of what works**
- Re-ran everything on the emulator: 27/27 unit tests, 13/13 messaging, 39/39 features, server chat 0.6 s per answer.
- Bug found and fixed (`server/vega_server/app.py`): the chat model never stayed loaded. The keep-warm request gave up after 8 s but a cold load takes about 26 s, so after idle every answer fell back to "can't reach my online brain".
- The small-talk check in `feature-test.sh` passed on the offline fallback, so it cannot tell server from fallback.
- Not testable on the emulator: wake word, steering button, live speech, voice and music ducking.

---

## 30 Oct 2026

**Home screen** (`ui/SetupScreen.kt`)
- Orb always in the centre; smaller on short screens so the conversation fits below.
- Top bar buttons are icons only: settings (back arrow on the details page) and power.

**Brand** (`ui/VegaComponents.kt` `BrandMark`)
- Copper four-point star logo (Vega is a bright star), "VEGA" in spaced capitals.
- Tagline changed to "THE VOICE OF YOUR CAR".

**Navigation screenshot** (`D:\VegaTest\nav-split.sh`)
- `07-voice-navigation.png`: Vega takes the command on the left, Google Maps navigates on the right.
- Emulator stops drawing the blue route line once Maps' traffic pop-up closes.

**Open**
- Phone home-screen icon still the old orb.
- Vega server not running (manual questions and chat say offline until started).

---

## 29 Oct 2026

**Messaging test**
- New automatic test script `D:\VegaTest\msg-test.sh`: 13 scenarios, each marked PASS / FAIL (run: `bash D:/VegaTest/msg-test.sh`).
- Covers WhatsApp, Telegram, Instagram, SMS, polite phrasing, two Rohans (by number and by name), number with leading 0, read back, change, add a line, cancel, and the two safety checks.
- Result: 13/13 pass; 23/23 unit tests pass.

**Feature test** (`D:\VegaTest\feature-test.sh`, run: `bash D:/VegaTest/feature-test.sh`)
- 39 checks on real results: phone state + call log, app on screen, system volume / brightness, Maps link, saved settings, spoken reply.
- Calls: call by name, two Rohans, dial a number, answer, end, reject — all work.
- Apps / system: open, close, home screen, Wi-Fi settings, volume level / up / mute, brightness (asks for permission first) — all work.
- Media: YouTube search, Spotify (new fake Spotify app), pause — work.
- Navigation: home, office, place, nearby — work. Privacy on / ask saved. Welcome, goodbye, small talk, help, compound — work.
- Not built yet (pick by number, stop navigation, what's playing): Vega says so politely, no crash.
- Result: 39/39 pass; test restores volume, brightness, privacy afterwards.

**Bugs found and fixed**
- Maps ignored a new destination while already navigating. Fixed: Maps restarts with each destination (`NavActions.kt`).
- Spotify ignored a second search while already open. Fixed (`MediaActions.kt`).
- Vega's spoken replies now written to the log (for tests and the action log).

**LLM + RAG server** (new `server/`)
- Decision: online LLM + RAG on a server; key and manual index stay on the server, app size unchanged.
- Gateway (from `ACCESS_GUIDE.md`): LiteLLM on `desktop-adr28n2:4000`, models fast / main / embed, needs Tailscale. Not installed on this PC yet.
- For now: local Ollama, `qwen3.5:0.8b` pulled (1.3 GB, on C: as agreed); embed `mxbai-embed-large`.
- Thinking must be off (`reasoning_effort: none`): 0.07 s to first word vs 5–16 s with thinking.
- Server: manual split by section, embedded once, top matches sent to the LLM; device token required.
- Safety: LLM can't call or message; a command is kept only if the driver's words are about it.
- Sample manual (test data, 24 sections): search found the right section for 10/10 questions.
- 0.8b vs 4b on 11 questions: 4b much better (dead-battery answer, AC action, call redirect, no made-up facts); 0.5–0.95 s vs 0.2–0.5 s.
- 9 server tests pass.

**App connected to the server** (`llm/HybridLlm.kt`, `llm/RemoteLlm.kt`)
- Commands stay on the phone; questions and chat go to the server (`qwen3.5:4b`).
- Server address, token and car come from `local.properties`, not the code.
- No network: Vega says it can't reach its online brain but still controls the car.
- About 1.2 s per answer in the app; 4 new unit tests pass.

**New look** (`ui/theme/VegaTheme.kt`, `ui/VegaComponents.kt`, `ui/SetupScreen.kt`)
- Charcoal background, copper orb, amber buttons and accents.
- Big greeting, centred orb, activity list shows time and what was done.
- New app icon; the small floating orb hides while Vega's own screen is open.

**Product screenshots** (`D:\VegaTest\shots\product`, run: `bash D:/VegaTest/product-shots.sh`)
- 2000x1200 landscape like the head unit; each also as `-clean.png` without the Android bars.
- 01 car controls, 02 car manual, 03 messaging, 04 conversation, 05 music and navigation.
- 06 car hardware: designed image (`D:\VegaTest\mockup\car-hardware.html`); tyres, doors, range etc. are not in the app.

**Voice-first home screen** (`ui/SetupScreen.kt`, `ui/VegaComponents.kt`)
- Opens on a big copper orb with the greeting and the whole conversation below it.
- Orb always moves: breathes, floats, glow blinks, ring ripples; reacts to voice when listening / speaking.
- Car panel, activity, settings and typing moved behind "Car & settings"; Back returns.
- Short landscape screens: orb on the left, conversation on the right.
- Screenshot: `00-voice-home.png`.

**Open**
- Install Tailscale and join the gateway's tailnet; then switch to `fast` / `embed` and re-index.
- Real car manual needed.
- `feature-test.sh`: small-talk check still expects the old reply.

---

## 28 Oct 2026

**Emulator lag**
- Cause: emulator storage is on D:, a hard disk (C: is the SSD), plus too little RAM, so it swapped.
- Freezes hit the launcher and system UI too; Vega's own drawing was idle.
- Emulator RAM raised to 6 GB (`config.ini`, backup in `config.ini.bak`).
- Switched from quick boot to cold boot, so the 4.1 GB snapshot isn't loaded from the hard disk.
- After restart: boots in 28 s, 4.4 GB RAM free, no swap, Vega scrolls smoothly.

**Setup screen redesign** (`ui/SetupScreen.kt`, new `ui/VegaComponents.kt`)
- Two columns on the head unit, one column on a phone.
- Animated orb (tap to talk); animates only while Vega is busy.
- Chat bubbles, pill command bar with send and mic buttons.
- Sample commands as tappable chips.
- Setup checklist; hides once everything is granted.
- Car tiles (climate, fan, ambient) and window bars.
- Activity feed with timing badges (green / amber / red).
- Settings with segmented toggles.

**Command variations** (`llm/TextNorm.kt`, `llm/PatternLlm.kt`, `llm/SimpleRules.kt`)
- Ignores filler: hey / Vega / can you / could you / please / I want to / for me / now.
- More phrasings: listen to, put on, search YouTube for, open YouTube and play, how do I get to, give X a call, make it cooler.
- Some Hinglish: "YouTube pe … chalao", "Rohan ko call karo", "bahut garmi hai".
- Several sentences in one go ("it's so hot, can you cool down the car").
- 7 new tests, ~55 phrasings; 20/20 tests pass.

**Navigation destination** (`actions/NavActions.kt`, new `actions/PlaceName.kt`)
- "the railway station of Pune" → "Pune railway station" (generic places only; "Gateway of India" unchanged).
- Maps opened with the Maps URLs directions link (place search) instead of `google.navigation:q=` (address lookup, fell back to the city).
- Emulator GPS was in California, so Maps couldn't route to India; set to Pune with `adb emu geo fix 73.8478 18.5308` (resets on emulator restart).
- 21/21 tests pass.

**Wake word "Hey Vega"** (new `speech/WakeWord.kt`, `brain/Assistant.kt`, `service/VegaService.kt`)
- sherpa-onnx 1.13.8 keyword spotter added (`app/libs/sherpa-onnx-1.13.8.aar`).
- Model: gigaspeech KWS 3.3M (6 MB) in `assets/kws/`; the "mobile" version crashes with this library, so the standard one is used.
- Wakes on "hey vega", "hi vega", "ok vega", "okay vega".
- Listens only while Vega is idle and the service is running; pauses while listening or speaking.
- PC test (Windows voices): 8/10 detected, 0 false wakes on "hey Siri", "Las Vegas", "vegetables", "Hey Omega".
- On the emulator: model loads, mic recording runs, ~0% CPU.
- Setup screen: "Waiting for 'Hey Vega'" status and an on/off switch in Preferences.
- APK now ~98 MB (speech engine for 3 CPU types).

**Wake word changed to "Hello Vega"**
- "Hey Vega" failed on the user's real voice: speech recognition heard it as "hey, we go" / "here we go"; mic audio also clipped.
- "Hello Vega" + "we-ga" / "vay-ga" sounds: 10/10 detected, 0 false wakes ("hello everyone", "Hello Las Vegas", "hello, we got the tickets").
- Sensitivity 0.25 → 0.2.
- Debug builds save the last 60 s of wake-mic audio (`wake-debug.pcm`) and log mic level, for tuning.

**Messaging apps** (`llm/PatternLlm.kt`, `actions/MessageActions.kt`, `actions/AppActions.kt`)
- "open WhatsApp / Telegram / Insta / SMS and message Rohan …" → one message on that app (was: open app + SMS).
- "message Rohan on WhatsApp …" → app no longer ends up inside the message.
- Telegram and Instagram added: app opens with the message typed, user picks the chat and taps send.
- "X isn't installed" said right away, before dictating the message.
- "open insta / telegram / messages / sms" find the right apps.
- Emulator: test contact "Rohan Patil" (9876543210) added.
- Tested: SMS draft → "add that…" → "send it" sent; WhatsApp/Telegram/Instagram correctly say not installed.
- 22/22 tests pass.

**App only when the user names it** (`PatternLlm.kt`, `SimpleRules.kt`, `MessageActions.kt`)
- No app named ("message Rohan …", "text Rohan …", "tell Rohan …") → Vega asks "WhatsApp, SMS, Telegram or Instagram?"; no SMS by default.
- Answers: "WhatsApp", "on SMS", "normal message", "insta", "telegram please"; "cancel" works.
- "send it" before an app is chosen asks for the app; never sends.
- Status pill shows "Which app should I use?".
- Tested on emulator: question asked, "send it" didn't send, "sms" then "send it" sent.
- 23/23 tests pass.

**Fake messaging apps for testing** (`D:\VegaTest\fakeapps`, not in the repo)
- One small test app built 3 ways: WhatsApp (test), Telegram (test), Instagram (test), using the real package names.
- Each only shows and logs what Vega handed over (tag `FakeApp`). Emulator only.
- WhatsApp: received number 919876543210 + "I will come in 5 min" ✅
- Telegram: received "I am stuck in traffic" ✅
- Instagram: received "See you at the party" ✅
- No app named → "whatsapp" answer → sent to WhatsApp ✅; "open insta" opened it ✅

**Messaging check: bugs found and fixed**
- Full names: "message Rohan Patil I'm late" was read as to "Rohan", message "Patil I'm late". Fixed: names up to 3 words before "on <app>"; otherwise body words that complete a contact's name join the name.
- WhatsApp number: contacts saved as "098…" lost the 91 country code. Fixed.
- Safety: an open draft stayed alive after an unrelated command, so a later "yes" could send it. Now dropped.
- Telegram / Instagram already open: Android dropped the second message. Fixed (CLEAR_TOP).
- Test contact "Rohan Shah" (09812345678) added to the emulator.
- Tested with fake apps: two Rohans → "the second one"; full names; no app → ask → Telegram → read back → change → send; cancel; stale draft not sent; SMS; WhatsApp with words given later; same app twice in a row. All pass.
- 23/23 tests pass.

**Target IVI**
- Android 14, Qualcomm SM6225 (64-bit ARM), 8 GB RAM, 256 GB, 2000×1200, LTE + Bluetooth, built-in mic.
- Release build now 64-bit ARM only: 45 MB (was ~98 MB). Debug keeps the emulator build: 77 MB.

**Open**
- Test "Hello Vega" with a real voice.
- Test WhatsApp / Telegram / Instagram on a phone that has them (not on the emulator).
- Speak the command after a short pause; "Hey Vega, play music" in one breath can lose the first word.

---

## 27 Oct 2026

**Setup**
- Build tools, Gradle cache, SDK and emulator moved to `D:\VegaTest` (C: full).
- Android Studio: Gradle JDK set to Java 17, Gradle set to the local copy on D:.
- Build passes; 13/13 unit tests pass.

**Setup screen** (`ui/SetupScreen.kt`)
- Conversation moved to the right column so replies are visible.
- Right column scrolls; Trace log no longer squashed.
- Car panel text made readable.

**Voice** (`speech/AndroidSpeechToText.kt`)
- Language fallback: en-IN → en-GB → en-US.
- Returns to the on-device recognizer after a missing-pack error.
- Clear error message when no English speech pack is installed.
- Removed the silence setting that closed the mic after 0.5 s.
- Emulator: English (India) speech pack installed.

**GitHub**
- Code pushed to `AUTO_AI_Android`, branch `main` (54 files).

**Open**
- Voice gets no audio: plug in a mic and turn on the emulator's host mic setting, or test on a phone.
- Add a "Rohan" contact to test calls and messages.
- Install the English (India) speech pack on the head unit.
- `BootReceiver`: check the boot action.
- "send it" with no draft: give a better reply.
