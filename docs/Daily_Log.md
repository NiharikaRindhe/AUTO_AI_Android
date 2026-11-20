# Vega — Daily Log

Newest first.

---

## 20 Nov 2026

**Phone test (English first)**
- English now comes through word for word in English letters ("I want to go to Leela Super Speciality Hospital today…").
- Fixed: "I want to call Yash" / "before that…" lead-ins, "heading towards X", destination with the rest of the sentence attached.
- Fixed: "aaj ki khabar sunao" opened YouTube; "kal Mumbai ka mausam" lost the city; offline questions now say "needs the internet".
- After Vega asks something, a silent first try listens once more (Google's recognizer stops after ~1.5 s).

**Car help as a conversation**
- Online, car questions go to the server (manual + conversation history); the phone's manual only offline or if the server fails.
- Server instructions: mechanic-friend style, safety first, one question when a fact is missing, then 1–2 practical steps.
- Manual first; general car-care advice when the manual doesn't cover it; never invented buttons or specs for this car.
- When the server asks a question, the mic opens again for the answer.
- Server advice next to a command is kept ("lower the temperature to cool it"); plain narration is still dropped.
- Offline manual answers cut to two sentences; offline, only real car questions use the manual.
- Phone test: oil (asks last change, then dipstick), wheel noise (stop safely first), AC mix-up corrected, engine light.

**Other**
- Traffic: "traffic near Hinjewadi road" opens Maps with the traffic layer there (no free service speaks traffic).
- Weather: 6 s timeout and one retry (weak Wi-Fi lost half the packets); better location lookup.
- Server over USB counts as reachable without phone internet.
- Cloud models in Ollama are retired or paid; staying on qwen3.5:4b.
- Server runs on port 8788 for now (old one on 8787 could not be stopped); phone forward points 8787 → 8788.
- 80/80 app tests, 12/12 server tests, lint 0 errors.

**Full test: every feature, every language**
- New `MatrixTest`: ~250 phrases in English, Roman Hindi, Devanagari and mixed, plus follow-ups; 0 mismatches.
- Fixed from it: Hindi app order with a message, "Rohan ko message bhejo hello", "Rohan ko whatsapp pe bolo…",
  "nearby restaurants", "skip this song", "resume the music", "temperature 24 karo", "fan speed badhao",
  "mood light", "light blue kar do", "gaana" left in song names, "bhej do", "pehla/dusra wala", a surname alone.
- Server conversations (16, English/Hindi/mixed): car problems, chat, facts, news.
- Fixed from them: "stop the car" only for real dangers; short common-causes list (battery, AC, overheating,
  tyres, brakes, wheel noises, engine light); no AC command for an overheating engine; facts only from web results.
- Phone end to end, 35 sentences (safe names for calls/messages): all correct. Weather worked on good Wi-Fi.
- 82/82 app tests, 13/13 server tests, lint 0 errors.

**Voice**
- Was the phone's default engine (Samsung, British English voice): Hindi sounded foreign.
- Now Google's engine when installed, best-quality Indian voice: en-in-x-ena-network and hi-in-x-hia-network
  (neural, online); best offline voice when there is no internet.

**"Can't reach my online brain" in the evening**
- Cause: the PC server had stopped (it ran inside Claude's session) and the USB link had reset; not the phone's internet.
- New `D:\VegaTest\Start-Vega.cmd`: starts the server in its own window and links the phone over USB (not yet tried by double-click).
- Fixed from the evening test: "vedar" = weather, "theek hai / chalo / great" before a command, "<title> on YouTube" with a misheard first word.

**Open**
- 4b model: thin follow-up answers, sometimes invents details ("left knob"), weak jokes; facts slow (~4 s).
- Some fixed replies stay English in a Hindi turn ("Paused", "Opening the passenger window fully").
- Instagram/WhatsApp name with surname ("Yash Badgujar") goes into the message.
- Picking a YouTube result, WhatsApp groups.

---

## 19 Nov 2026

**Android 12 test phone**
- App now installs on Android 12 and newer (`minSdk` 31, was 34). The head unit is still Android 14.
- Android 12 gets: the plain copper orb (no animated shader), no automatic Hindi speech pack download, no notification permission request.
- Replaced three Android 13-only calls (app lookup, installed-app check, manual file read).
- Lint: 0 errors. 71/71 tests pass.
- Installed on a Samsung Galaxy A31 (Android 12). Runs without crashes. Server reached over USB (`adb reverse tcp:8787`, app URL `http://127.0.0.1:8787`).

**Phone voice test: what failed and the fixes**
- Hindi speech was heard well (online Hindi; no offline Hindi pack on the phone).
- Main bug: anything no rule understood went to the offline manual, whose "no confident match" reply blocked the server. 8 of 15 tries got that reply. Now only real car questions get the manual; the rest go to the server.
- Rules added: "aur" / "phir" between commands, "play kariye" forms, "Yutub" spelling, "navigate me to", "find me nearby", "hai" before a command.
- A short reply right after "Which one?" for YouTube ("Lamha Lamha") is now a new search; chat stays chat.
- Opening apps took ~4 s on the phone; the app list is now kept for a minute and loaded at start.
- New `PhoneTestTest`; 74/74 tests pass. All failed sentences replayed on the phone and now work.
- Still open: picking a result from "Which one?" (needs an accessibility service), long manual answers, no "Rohan" contact on the phone, Hindi needs internet on this phone.

**"Speech recognition failed (11)"**
- Cause: Google's speech service updated itself on the phone at 12:26 and was stopped; Vega kept reusing its dead connection, so every turn failed before the mic opened.
- Fix (`speech/AndroidSpeechToText.kt`): on a lost connection, reconnect fresh; if that fails, switch to the Google app's recognizer. A broken connection is never reused.
- 74/74 tests pass, lint 0 errors. Not yet installed: the phone came off USB.

**English shown in Hindi script**
- The Hindi recognizer writes English words in Devanagari ("ओपन व्हाट्सएप"). The words were right; only the caption looked wrong.
- Caption now shows the Roman text Vega acts on ("open whatsapp aur message Yash good morning").
- The three sentences from the screenshots added to `PhoneTestTest`; 75/75 tests pass.
- Installed on the phone: mic opens again (hi-IN), the three sentences give YouTube search, nearby gas stations and a WhatsApp draft to Yash.

**Second phone test (15:26–15:37): fixes**
- "and" (एंड), "towards", "side", "junction", "chalaiye", "kholiye", "call kariye", "bye" added to the Hindi-to-Roman words.
- Contact choice: a name inside a longer reply picks it ("message Baba on whatsapp"); "heart" matches ❤️ in names.
- Navigation: no longer adds the driver's area to city names ("Nagpur, Hinjewadi" went to a local shop).
- "okay no, navigate to …" understood; a command's reply is no longer spoken twice.
- Apps: Yutub/Ubar spellings found (consonant match, one app only).
- Offline manual only for car questions when online ("U-B-E-R open" read a CD page).
- Hindi word order: "WhatsApp open kariye aur …", "<song> gaana chalaiye", "<name> ko call kariye".
- "thandi lag rahi hai, kuch kariye" warms to 26° (server had cooled it); "left side window" is the passenger window.
- Server prompt: female Hindi forms, can play on YouTube, cold means warmer, full feature list, left = passenger.
- 76/76 tests, 10/10 server tests, lint 0 errors.

**Listening: English first**
- Recognizer now listens in English (India) with Hindi alongside, online when there is internet; on-device only offline.
- English comes out in English letters; Hindi words in Roman letters.
- Not yet verified on the phone (USB disconnected).
- Still open: WhatsApp groups, joining spelled-out letters ("U-B-E-R").

**Online: weather, facts, news**
- Weather in the app (`actions/WeatherActions.kt`): Open-Meteo, free, no key, works without the Vega server.
- Understands today/tomorrow ("kal") and a city ("weather in Mumbai", "Pune ka mausam"); answers in English or Hinglish.
- Server (`vega_server/web.py`): general questions get the Wikipedia summary (through DuckDuckGo), news gets Google News headlines; the model answers from them in 1–2 sentences.
- No lookup for car questions or chat. Only the search words leave the server.
- Wikipedia's own API refuses clients without contact details, so DuckDuckGo is used instead.
- 78/78 app tests, 12/12 server tests. Server restart still needed for the web lookup.

---

## 18 Nov 2026

**Reverted to the old conversation logic**
- Removed: Hinglish commands and replies, `lang=` in the server prompt, fuel / door / break alerts, "yes / no" to Vega's offers.
- Removed the 17 Nov test-run additions: "noisy outside" closes windows, "a little more", "nahi" to "Which one?", "stop changing windows", extra AC-status phrases.
- Kept: new UI, window conversation, offline car manual, vehicle layer (fuel / range / door / AC status questions), the "open all the windows" fix.
- Backup of the removed code: `D:/VegaTest/backup/before-revert-20261118-1054`.
- 54/54 unit tests pass; checked on the emulator (AC, feeling hot, fuel, windows, call, server chat).

**Voice pipeline**
- Emulator started with the PC microphone on; the wake word listener now receives mic audio. Waiting for a real voice test.

**Home screen**
- Home shows only the header, the greeting and the orb, with the last words and reply under it. No side rail, bottom bar, car panel or tiles on home.
- Removed the "Assistant on" pill and the focus button. Two quiet ring buttons: menu (opens the other pages) and power.
- The orb has a face with moods (`ui/overlay/Mood.kt`): neutral with blinking, listening, thinking, talking, happy, curious, sad, concerned, sleepy. The mood comes from Vega's state and the words of the reply (sorry → sad, a question → curious, thanks → happy).
- Motion: the orb breathes when idle, swells with the mic level and sends out ripples while listening, and bobs with a moving mouth while speaking. The floating overlay uses the same face.
- The Dribbble reference could not be opened from here; the faces are our own design in the copper orb style.
- Thinking, sad and concerned redrawn to look different: thinking squints with "…" dots, sad has droopy eyes and a frown, concerned has worried brows and an "o" mouth (`docs/Vega_Moods.png`).
- Fixed: "Open: the rear left door." never showed concerned. New `MoodTest` (56 tests pass).
- Listening now shows three wavy lines around the orb that grow with the voice level, plus soft ripples (`docs/Vega_Listening.png`).
- Orb restyled: matte copper (light top-left, dark bottom-right), no glow or ring outside it; it slowly drifts left, right, up and down, and the eyes glance the way it moves.

**Hindi**
- Problem: speech was heard only in English, so Hindi turned into random English words ("stop talking", "video help").
- Speech now listens in Hindi (hi-IN) first. Without the offline Hindi pack it downloads it and uses online Hindi meanwhile; with no internet it falls back to offline English.
- New `speech/Devanagari.kt`: turns the Devanagari the Hindi recognizer writes into Roman Hinglish ("एसी ऑन कर दो" → "ac on kar do"), and swaps Hindi words back to Devanagari for the Hindi voice.
- Hinglish commands and replies restored from the backup (no car alerts or offers). Server prompt has `lang=` again.
- Hinglish replies are spoken with the Hindi (hi-IN) voice; English replies keep the English (India) voice.
- New `DevanagariTest`; 69/69 tests pass. Typed Hindi checked on the emulator (AC, window, petrol pump, fuel, call).
- Emulator has no offline Hindi speech pack; online Hindi is used.
- Voice test: Hindi was heard correctly, but chat ("सुप्रभात", "आज का तापमान बताइए") got "I couldn't find that in the car manual". The 0.8b model copied that line from its prompt.
- Server: the "not in the manual" instruction is now only given for car questions. Added: no live weather or news, never claim a car change without a command, suggest a break when tired.
- Server model switched to qwen3.5:4b (0.5–2 s, much better Hinglish).
- App: Hindi weather / temperature questions get an honest "Abhi main mausam nahi dekh sakti"; "chutkula sunao" no longer searches YouTube; "AC ka tapmaan 24 par kar do" sets the AC; one Hindi word is enough for a Hinglish reply when the Hindi recognizer heard it; names spelled by sound get a capital letter.
- 71/71 app tests, 10/10 server tests. 13 Hindi sentences checked end to end on the emulator.

**Docs**
- New `docs/Hardware_Dependencies.md`: features that depend on the car, mic, phone, GPS and head unit, and are not fully tested.

---

## 17 Nov 2026

**Vehicle layer (production step 1)**
- New `vehicle` package: one `Vehicle` interface for all car access. `SimulatedVehicle` behind it today; the head unit's CAN-box adapter goes behind the same interface later.
- Car state now has fuel, range, speed and open doors, besides windows, AC, fan and ambient light.
- Each car reports what it supports. Vega refuses an unsupported control instead of pretending.
- `CarSimActions` renamed `CarActions`; it now drives the `Vehicle` instead of its own state.

**Proactive alerts (offline)**
- Low fuel (15%) and very low fuel (5%): "Fuel is low, about 70 kilometres left. Shall I find the nearest petrol pump?" Fires once; warns again only after refuelling above 20%.
- Door open while moving, and a break reminder after 2 hours of driving (a 10-minute stop resets it).
- Alerts wait until Vega is idle and no message draft is open. "Yes" / "haan" runs the offer, "no" / "not now" declines; the offer expires after 2 minutes.
- New offline questions: fuel, range, doors, AC status.
- Test hook: `adb shell am start-foreground-service -n com.vega/.service.VegaService -a com.vega.action.SIMULATE --ei fuel 12 --ei speed 60`

**Hinglish**
- Offline Hinglish commands (`HinglishRules`): AC, temperature, fan, windows, navigation, nearby places, music, volume, calls, messages, fuel and door questions. Examples: "AC 22 par kar do", "saari khidkiyan band karo", "Hadapsar station le chalo", "Rohan ko whatsapp pe message bhejo ki main late hoon".
- Vega replies in the driver's language (`Hinglish`): detects Hinglish per turn and rewrites the fixed English replies, e.g. "AC 22 degree par set kar diya." Alerts follow the last language used.
- Replies are Roman Hinglish, not Devanagari, so the Indian English voice can read them.
- The app now sends `lang=english` / `lang=hinglish` to the server; the server prompt answers in that language.
- Server test: language now correct both ways. `qwen3.5:0.8b` answers poorly (grammar, wrongly says "not in the manual" for food and jokes). `qwen3.5:4b` answers well in about 0.5–1 s, and suggests a break when the driver is sleepy.
- Fixed: "open all the windows" was read as opening an app.

**Checks**
- 68/68 unit tests pass (9 for the vehicle layer, 8 for Hinglish).
- Emulator (typed commands): "AC 22 par kar do" → "AC chalu kar diya, 22 degree par."; "saari khidkiyan band karo", "kitna petrol bacha hai" answered in Hinglish; "turn off the AC" answered in English.
- Emulator: low-fuel alert spoken, then "haan" opened nearby petrol pumps in Maps with a Hinglish reply.
- Fixed: "AC 22 par kar do" was detected as English ("kar" was missing from the Hindi word list).
- Not tested: Hinglish through real speech recognition (no mic audio on the emulator).

**Full feature test on the emulator (typed commands)**
- Works: AC, temperature, fan, windows, ambient light (English and Hinglish); fuel, range, doors, AC status; navigation, saved places, nearby places; media and volume; calls and messages with two "Rohan" contacts; help, thanks; fuel low, fuel critical and door-open alerts, accepted with "haan" and declined with "no" / "abhi nahi"; no door alert when parked.
- Fixed:
  - "AC ka status kya hai" went to the server.
  - "nahi" to "Which one?" went to the manual (6 s, wrong answer).
  - "stop changing windows" read out a manual page.
  - "a little more" after a window nudge did nothing.
  - The open-door reply was not in Hinglish.
- New: "it's noisy / dusty outside", "bahar shor / dhool hai" close all the windows.
- 69/69 unit tests pass.
- Still weak:
  - Manual answers read a whole PDF page aloud; they need a short spoken summary.
  - The `qwen3.5:0.8b` server model gives poor chat replies ("tell me a joke" → "not in the manual"; English reply to "mujhe neend aa rahi hai").

**Open**
- Head unit vendor and CAN-box SDK, needed for the real car adapter.
- On-device speech recognition, production wake word, intent model.

---

## 16 Nov 2026

**Driving UI from UI.md**
- Replaced the single setup/details layout with Drive, My car, Manual, Messages, Calls, Conversation and Settings. Phones use bottom navigation and More; wide displays use a side rail. Added a manually selected focus view.
- Applied charcoal `#121416`, copper/amber accents, 28 dp cards, pill controls, 64 dp phone / 76 dp wide primary targets and short page transitions.
- Added a shared AGSL copper orb for the app and overlay, with state glyphs, voice-level response, a gradient fallback and animation lifecycle handling.
- Added a rotatable procedural generic 3D car with tappable, animated simulated window panes and accessible window buttons; climate controls use existing commands. No CAN or physical vehicle control was added.
- Added saved Night / Day / Auto appearance. Auto uses the light sensor while the app is resumed; the overlay follows the resolved palette. Headlight integration remains unavailable.
- Bundled licensed Noto Sans and Noto Sans Devanagari with explicit glyph fallback, and optional short listening/done/error tones. This does not add Hindi speech or translated screens.
- Debug build, existing 51 Android regression tests and lint pass. Initial delivery was APK-only while USB debugging approval was pending.
- Follow-up: the user reported seeing no difference. Compared installed and built APK checksums and confirmed the emulator still had the old build (last updated 14:18). Once debugging access was available, installed the redesigned APK with app data preserved, reopened it and verified matching checksums. Visually inspected Drive and My car, confirmed the shader orb and generic 3D car render, and left My car open. Before/after screenshots are under `app/build/ui-review`; real-IVI performance and 4 GB testing remain outstanding.

**On-device Nano manual**
- User selected the existing Nano PDF and requested offline manual answers first; web search is deferred until a service is configured.
- Prepared 136 PDF pages as 304 page-linked passages in a roughly 235 KB app asset. The document is bound to the configured car ID. Preparation uses local pypdf only.
- Added small local text retrieval with source/page labels. No on-device LLM, embedding model, PC server or internet is needed for this lookup. Uncertain matches are declined and vague warning lights are clarified.
- Car questions use the manual even while connected; general chat retains the existing optional server path. This does not implement online web search.
- Verified offline with emulator Wi-Fi and data disabled: tyre pressures from PDF 89, overheating driving warning from PDF 22, unsupported repair declined. Restored the original network settings afterwards.
- Updated the old server test to use its own fictional fixture instead of the removed sample manual; added PDF preparation checks for page identity, invalid car IDs, blank/scanned and encrypted PDFs.

**Window conversation context**
- Confirmed the reported voice trace: "open the windows" opened all simulated windows, then "not all" fell through to the unavailable server.
- Added a local, two-minute window context and clarification: "not all" asks which windows; "only mine", "front ones" and specific rear-window answers correct the earlier request.
- Corrections keep the original percentage or relative adjustment, restore other affected windows to their earlier positions, and preserve pre-existing open windows.
- "Open windows but not all" asks before acting. Cancellation, stale context and unrelated topics cannot replay an old request. Negative or ambiguous targets are clarified rather than guessed.
- Added regression coverage for multi-turn opening/closing, partial opening, repeated corrections, compound requests, context expiry and untrusted model output.
- Vehicle actions remain simulated; real microphone recognition and physical window control are separate concerns.

---

## 5 Nov 2026

**Navigation went to the wrong station**
- "Navigate to Hadapsar railway station" ended at Nashik Phata, Kasarwadi. Vega sent the right name; Maps picked a different match because it had no city.
- Fix: Vega now adds the driver's city (from the last known location) to the destination, e.g. "hadapsar railway station, Pune". Checked in Maps: the route now ends at Hadapsar.
- If there is no location or no network for the city lookup, it sends the name as before.

**Wake word check**
- Mic confirmed on and not silenced while idle.
- "Hello Vega" played from the PC speakers into the emulator mic woke Vega 6 times out of 8. First time it has fired from sound through the air.
- Not yet shown on a real person's voice.
- Found once: the emulator's mic audio ran at about 4x speed in a long-running session, which would stop the wake word. Cause unknown. Normal after an app restart.
- Bug fixed: Android refuses the mic service at boot, so the wake word stayed off and the screen said "Tap the orb and speak". The app now starts the service when it is opened, unless stopped with Power. 27/27 unit tests pass.
- Later run: 2 of 4 wakes, so about 8 of 12 in total. Too unreliable.

**Open**
- Wake phrase comparison and the reboot test did not finish. Run them again.
- Wake word on a real voice is still untested.
- After a boot, the wake word stays off until the app is opened. Decide whether Vega opens its screen at boot.

---

## 4 Nov 2026

**Full check**
- Restarted the emulator and the server. Re-ran everything: 27/27 unit tests, 13/13 messaging, 39/39 features. Server answers in about 0.9 s.
- Voice parts (wake word, speech recognition, interrupting by voice) are still untested with a real voice.

**Pushed to GitHub**
- Commit `7472502` on `main`: all code, the sherpa-onnx library and the wake-word and voice-detection models. Screen recordings and secrets left out.

**Notes written**
- `docs/Offline_vs_Online.md`: what works offline, what needs internet, what switches by itself.
- Checked Android versions: the app needs Android 14 or newer, so Android 11 and 12 phones cannot install it. Android 16 should work, untested.
- The emulator's WhatsApp, Telegram and Instagram are test stand-ins, so the messaging tests need no sign-in.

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
