# QA Report — 8 Dec 2026

Full test pass of every feature, offline and online, plus a code review. Tested on the laptop with the app's real code (no device connected).

## Results

**Offline (no internet)**
- 809 command lines in 5 lists, all pass: every feature, English, Hinglish, chat spellings, two-step and tricky cases.
- Feature matrix: 127/127 (AC, temperature, fan, windows, lights, volume, music, navigation, calls, messages, apps, settings, privacy, car status, weather, manual, small talk, "needs internet" answers, "don't do it" cases).
- Manual answer cards: 92% right on fresh questions.

**Online (real NVIDIA Nemotron Super, app's own code)**
- 60 turns in 20 conversations: 0 problems in the final run.
- Typical reply 0.6 s; 90% under 1.6 s; slowest 6.2 s.
- Follow-ups connect ("who is he", "is it dangerous", "ab kya karun").
- Honest about what it can't do (reminders, alarms, cabs, live prices).
- Safety answers correct (drink-driving, speeding, brake failure).

**Unit tests**
- 124/124 app tests, 13/13 server tests.

## Bugs found and fixed today

- "phone rakh do" (hang up) tried to call someone named "rakh do".
- "open the left window" opened an app called "left window".
- "gaadi garam ho rahi hai" turned the AC cooler; now gives the overheating safety answer.
- Gem read a command name out loud ("/nav.nearby").
- Same sentence spoken twice.
- "thoda aur garam karo" blocked by the safety filter.
- "koi achha gaana bajao" searched YouTube for "koi achha"; now plays popular Hindi songs.
- "where can I fill air" command blocked by the filter.
- NVIDIA sometimes stalls for 8 s: now waits 4.5 s and asks once more (2 failures in 60 turns → 0).
- "make it 26", "a bit cooler please", "change light colour to blue" not understood.
- 60 of 97 messy wordings ("ac band kro", "thand lg rhi h") not understood offline; now all.

## Flagged for discussion (nothing deleted)

**Privacy**
- Test builds keep the last minute of microphone audio in a file on the device (wake-word debug recorder, `WakeWord.kt` DebugTap). All our test APKs are test builds, so it runs on the IVI now.
- Gem writes every reply and turn details into the Android log, in all builds (`Assistant.kt`, `TraceLog.kt`).
- The default driver name is "Niharika", hard-coded (`DialogContext.kt`, `VegaSettings.kt`). New drivers are greeted as Niharika.
- The NVIDIA key is inside test APKs (agreed for our own IVI). Never share a test APK outside the team.

**Unused**
- `assets/kws` (5.8 MB): an old keyword wake-word model, not used by any code.
- `WakeWord.isRunning`: not used.
- UI: icons CopperEdge, Focus, Keyboard, Mono, Sparkle and the QuickTile component, not used.
- Theme: 14 style constants not used (ButtonMinWidth, CardMs, CardTitle, Greeting, MinTouch, OrbCompanion, OrbIdle, SuccessFlashMs, ThinkingTurnMs, Toast, ToastVisibleMs, VegaShape, WakeMs, and one more).

**Size**
- APK 156 MB. Biggest parts: manual search model 34 MB, sherpa-onnx library 24 MB, ONNX Runtime 18 MB.
- sherpa-onnx is used only to notice the driver talking over Gem. The ONNX Runtime the app already has could do it: about 24 MB less.
- Test APKs also carry emulator (x86_64) libraries, about 48 MB the IVI never uses.

**Not finished or not real yet**
- AC, windows, lights and car status are simulated: nothing in the car moves until the CAN box is connected.
- "What song is this" is not built (replies "not ready").
- The server (`server/`) is not used by test builds; it is the plan for release builds. Decide: keep or drop.
- Offline fallback still reads raw manual PDF text when no card fits (`ManualSearch.kt`); the cards cover the manual now.
- Old comments mention plans that changed ("stand-in for Qwen until llama.cpp", "sherpa-onnx speech later").
- `server/.env.example` and `server/README.md` name an internal PC ("desktop-adr28n2").
- `VegaService` accepts test commands (typed text, simulated car) from the PC over USB; protected (system or adb only), but worth removing in release.

**Reliability**
- NVIDIA's free trial sometimes answers slowly (up to 6 s even with the retry). A paid plan or other provider is needed for the product.

## Still needs a real device

- Wake word, mic and speaking on the IVI.
- Opening Maps, YouTube, Spotify; real calls and SMS; brightness; volume.
- Speed of the manual search model on the IVI's chip.
