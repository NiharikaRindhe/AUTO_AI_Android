# Vega — Daily Log

Newest first.

---

## 10 Dec 2026

**Review of the proposed offline stack (report: Bilingual_Offline_Automotive_Voice_Assistant_Report.pdf)**
- Shruti (Udgam Labs) for speech to text: one 29.5 MB model for Hindi, English and Hinglish; Apache-2.0; writes Hindi in Devanagari and English words in Latin. Best fit on paper. Risks: 2 months old, its Android route is not yet proven by its authors, and it is weak on Hinglish (35% word errors). Must be measured on the IVI first.
- Multilingual MiniLM for understanding: useful as a backup behind Gem's existing command rules, not as a replacement; train it from Gem's 809 test sentences. 118 MB.
- Kitten TTS 2 Pico for voice: 8 MB per language, Hindi voices Priya and Arjun, Apache-2.0. Python only, no Android version, Hinglish not mentioned. Test on the laptop first.
- The report's design (mic, speech detection, speech to text, understanding, checked action, voice) matches Gem's current design; only the speech-to-text and voice parts would change.

**Shruti test app for the IVI (separate from Gem)**
- Built from Shruti's own Android sample with the Hindi pack (53 MB); adds one line per sentence with the text, time taken and memory. APK: ShrutiTest-10Dec.apk (86 MB). No internet permission.
- Laptop preview on our test clips: English commands almost all right (one model for both languages); Hinglish mixed, best on clear Hindi words ("Rohan ko call karo", "agla gaana chalao"); 0.1 s per command on the PC.
- Next: user runs it on the IVI with internet off and sends screenshots.

**Shruti on the IVI (user test, internet off)**
- Speed: text 0.4 to 1.1 s after speaking stops, for 1 to 4 s commands. Good for a car. Memory about 460 MB for the whole test app.
- Hinglish: 10 of 10 right or nearly right. Hindi: 3 of 4 ("awaaz thodi kam karo" became "paas thodi kam karo"). A long free Hindi sentence came out almost perfect.
- English: 4 of 6 right; "set" became "sent"; "take me home" became Hindi "टेक भी हो". Indian-accented English is sometimes taken as Hindi (a known Shruti weakness).
- Shruti's text run through Gem's offline rules: 12 of 16 commands acted on correctly; 4 manual questions go to the manual cards.
- Gem misses found: "sent the temperature to…" and "navigation to the nearest petrol pump" (a place instead of a nearby search). Both fixable in Gem's rules.

**How to train Shruti (checked)**
- Shruti is a fine-tune of Cactus Whistle. Cactus ships an official Whistle fine-tuning tool (cactus whistle finetune / build): LoRA, 4-bit aware, input is WAV clips with text in JSONL, output a .cact model.
- Shruti's repo has scripts to turn a model into the sherpa-onnx pack the test app uses.
- Not yet proven: that the tool loads Shruti's checkpoint (made with an older version), and GPU training needs Linux (WSL2 Ubuntu) on the laptop's RTX 3060.
- Plan shared: dry run first with ~50 clips end to end on the IVI, then sentence list, recordings from 20 to 30 people (including in the car and on the IVI mic), train, test on unseen speakers.
- Full report written: docs/Shruti_Test_and_Training_Report.md (goals, datasets, recording rules, file format, 10 steps, risks, timeline).
- Decision: app stays as it is (Google speech + cloud online, rules + manual cards offline). Nothing new added; Shruti is only a report for now.
- Moved the unused 9 Dec speech models (assets/asr, asr-en, ~258 MB) out of the app to D:/VegaTest/leftovers-9Dec so they are not packed into the APK.
- Fresh APK from the current (rolled-back) code: D:/VegaTest/apk-share/GemAI-10Dec-stable.apk (153 MB), all tests pass.
- Pushed all work since 20 Nov to GitHub (commit bb476f5, 105 files); key scan clean; screenshots and PDF left out.
- Renamed Vega → Gem AI in all docs, README, comments, messages and the guide file name ("Gem AI Implementation Guide.md"); old wake word mentions now say "Hey Gem". Code names (com.vega, VegaService, vega_server, log tag "Vega") kept so the app does not need a reinstall. Past log entries left as history. Tests pass; APK rebuilt.

---

## 9 Dec 2026

- Tried Gem's own offline speech (AI4Bharat IndicConformer for Hindi, NVIDIA Parakeet for English). User: not working properly; went back to the old version (Google speech).
- Model folders assets/asr and assets/asr-en (about 267 MB) are still on disk, not used by the code.
- IVI specs from the user: GT6 head unit, Snapdragon 665 (SM6125), 4 GB RAM, 64 GB, Android 13, 1280×720.
- Question: would whisper.cpp be better? Answer: not on this chip. Small Whisper models are weak at Hindi and Hinglish; the bigger ones that are good would take many seconds per command here.

---

## 8 Dec 2026

**Goal: conversation that connects, warm and very friendly tone**
- Found: Gem only remembered cloud turns. After "play Arijit Singh" (a command) or a manual answer, "who is he?" had no context.
- New shared conversation memory: last 6 exchanges of the drive, from commands, manual answers and the cloud. Forgotten after 10 quiet minutes.
- Calls and messages are never remembered, so contacts and message text never reach the cloud.
- Gem's instructions: warm, cool, very friendly friend; matches the driver's mood; uses earlier turns for "he", "that", "and the rear ones?"; no re-greeting.
- Online, manual cards now answer only fresh car questions. Follow-ups ("where can I fill air?") and everyday talk go to the cloud.
- The cloud gets this car's closest manual facts with car questions, so it answers from the real manual (oil 2.2 litres, coolant tank behind the rear seat).
- Follow-up web searches include the earlier question ("how old is he" searches for Virat Kohli).
- Cards: everyday talk without car words needs a clearer match ("mood kharab" no longer gets a suspension card).
- New card: "what kind of noise?" asks the driver like a mechanic. Coolant card now says where the tank is.
- 12 test conversations on NVIDIA Super (English and Hinglish): all follow-ups connected; median reply 0.6 s.
- Manual cards on fresh questions: 92% right, 9 of 145 wrong card, 1 of 25 non-manual answered.
- 118/118 tests pass. APK: GemAI-test-8Dec-chat.apk. Not yet tried on a device.

**IVI wake word**
- Explained how the IVI mic stays on: open Gem after boot (or "Appear on top"), battery unrestricted, other voice assistants off; system app is the long-term fix.
- User: "Hey Gem" now works properly on the IVI.

**Offline commands in messy wordings ("thodi thandi lag rhi hai", "ac band kro")**
- Wrote 97 everyday wordings with chat spellings and casual English: only 37 understood offline at first.
- Spelling clean-up as a second try: kro → karo, rhi → rahi, lg → lag, h → hai, bnd → band, im → i am (dictated message text is kept as said).
- Feelings: cold, chilly, freezing, thand → warmer; hot, sweating, boiling, garmi → cooler. "garam karo" = warmer, "garam ho gayi" = hotter.
- Added: fan "full", "AC nahi chahiye", numbers as words (twenty two, bais), "gaana dheere karo" = volume, light colours in Hindi and English ("purple light lagao", "ambient green kro").
- Windows: "baju wali", "meri", "peeche left", "window half", "passenger side ka sheesha".
- Places: "petrol pump kahan hai", "koi atm paas mein", "paas mein koi hospital".
- Fixed a dangerous one: "phone rakh do" (hang up) tried to call someone named "rakh do". Verbs can no longer be taken as a name.
- Two-step window commands in Hinglish: "window khol do" → "sirf driver ki", "nahi sirf meri", "sirf peeche wali".
- Results: 97/97 messy wordings; a fresh set written afterwards 51/59 before its general fixes, now 59/59; all 526 older lines still pass.
- 121/121 tests pass. APK: GemAI-test-8Dec-offline.apk.

**Full QA pass (report: docs/QA_Report_8Dec.md)**
- Offline: 809 command lines, all pass; new 127-line feature matrix covering every feature.
- Online: new live test runs the app's real code against NVIDIA (only when switched on); 60 turns, 0 problems, typical 0.6 s.
- Fixed: "open the left window" opened an app; "gaadi garam" cooled the AC; command names spoken aloud; repeated sentences; "garam" and "where can I" blocked by the filter; generic song requests; NVIDIA stalls (now one retry).
- Flagged, not deleted: mic debug recording in test builds, replies in the Android log, hard-coded driver name, unused kws assets and UI code, sherpa-onnx size, emulator libraries in test APKs, simulated car controls, unbuilt "what song is this".
- 124/124 app tests, 13/13 server tests. APK: GemAI-test-8Dec-qa.apk.

**User test on the A31, offline (7 Dec build), logs watched live**
- Every car answer came from the manual; non-car questions said "needs internet"; nothing made up.
- Right from cards: engine, tyre pressure, fuse box, find my car, sunroof, cruise control, airbags, reverse camera.
- Old build read raw PDF text for "change a tyre" and "bonnet" (new build uses cards).
- Main problem: offline speech recognition. The A31 (Android 12) has no Hindi or English (India) offline pack, so it falls back to English (UK): "kaise" → "kaase", "meri car" → "Mary Kar", "AC on karo" → "Ac1 Gur", Hindi not heard at all.
- Fixed in cards: "fuel kaise bharu" and "meri car nahi mil rahi" wordings; Hinglish words "mil", "bharu", "kaase".
- Small bugs seen: "needs internet" reply half English, half Hinglish; "may not have it" for airbags should be "them".
- Next: test offline on the IVI (Android 13 can download the packs); if still poor, research an offline speech model for Hinglish.

**IVI offline: stuck on "Listening", orb tap did nothing (major)**
- Cause: offline, the IVI's speech recognizer sometimes never answers; Gem waited forever, and an orb tap only asked it to stop.
- Fix: watchdog ends a listen with no mic activity or words for 7 s, or any listen over 20 s; says "couldn't hear that" and goes back to idle so "Hey Gem" works.
- Fix: orb tap forces a stop if the recognizer hasn't stopped within 1.5 s; a second tap stops at once. A hung recognizer is replaced.
- Also fixed: offline "needs internet" reply now fully Hinglish; "may not have them" for plurals.
- 125/125 tests. APK: GemAI-test-8Dec-fix.apk. Not yet tried on a device.

---

## 7 Dec 2026

**Wake word: near-miss phrases woke Gem ("Arre Gem", "Ae Gem", "Hi Gem", "Hey James", "Hey Gemma")**
- New test: 1,200 computer-voice near misses, voices never used in training.
- Old model (v4) woke on most of them: Hi Gem 146/200, Ae Gem 131/200, Arre Gem 47/200.
- Raising the threshold did not help; the model itself had to learn them.
- Made 9,000 near-miss clips (commercial-use Piper voices) and trained them in as "don't wake".
- New model v7b (now in the app), same rule as 5 Dec:
  - Hi Gem 0/200, Arre Gem 0/200, Ae Gem 25/200, Hey Gemma 15/200, Hey James 1/200.
  - Real "Hey Gem": team 182/227 (v4 197), phone clips 22/26 (v4 20).
  - Music false wakes 2 in 3 h, talk 0, noise 1.
- Tried "wait a moment after Gem" (to stop "Hey Gem-ma"): lost most real wakes, not used.
- Found: voices never trained on are caught much less often. More voices would fix it; not possible for now.
- Speaker test on the A31 failed: the phone did not hear the laptop's sound.
- Recording guide: added Recording 5 (near misses), for whenever more people can record.
- APK: GemAI-test-7Dec-wake.apk on the Tailscale link; also on the A31. 94/94 tests pass.

**IVI test (Android 13): wake word never works; tap and typed commands work**
- First tap heard nothing at first, later worked.
- Likely cause: Gem's service starts at boot in the background, and Android gives it a silent mic.
- Fixes:
  - Wake word notices a silent mic, tries other mic modes, and keeps retrying instead of stopping.
  - With "Appear on top" allowed, boot opens Gem's screen, starts the service with a working mic, then goes back to home.
  - Opening Gem restarts a service that was started in the background.
  - Wake word waits up to 1.5 s (was 0.7 s) for the mic to free up before speech starts.
  - Settings → Preferences now shows the wake word status: mic level and best score, or "mic is silent".
- Not tested on a device yet (none connected). APK: GemAI-test-7Dec-ivi.apk. 94/94 tests pass.

**Plan agreed: 1) online AI, 2) offline manual, 3) wake word later**
- Online AI: provider and model not chosen yet (cheap, right-sized, with web search). Waiting for that decision.
- Found: the app points the server at 127.0.0.1, which only works over USB. On the IVI every online question fails.
- Gem's style for the AI prompt: friendly and warm, replies in the driver's language.

**Offline manual: answer cards**
- Read the whole Nano manual and wrote 196 answer cards. Each has many ways of asking (English and Hinglish), a short English answer and a Hinglish answer.
- Matching by meaning: a small sentence model (bge-small-en-v1.5, MIT licence, 33 MB) runs on the head unit, no internet.
- Added a Hinglish to English word list, a keyword bonus, and a list of features the manual never mentions (sunroof, cruise control, airbags).
- Tested four models; bge-small was best.
- Score on fresh questions never used for tuning: 92% right, 8 of 145 wrong card, 1 of 25 non-manual answered. Old quick-answer tests 41/41.
- Below the safe score Gem doesn't guess: it asks the online AI, or offline uses the manual's own text.
- Cards answer first, online or offline. The 30 old quick answers are replaced (backup in D:/VegaTest/retired).
- Cards and tools live in `manual-cards/`; `build_cards.py` makes the app files.
- APK grows to 154 MB (model). 98/98 tests pass; phrasebook 526/526.
- Not tested on a device yet. APK: GemAI-test-7Dec-manual.apk.

**Online AI: NVIDIA Nemotron**
- Key moved from `.env.example` (tracked by git, not committed) into the git-ignored `server/.env`.
- Server: NVIDIA address; no keep-warm pings (they cost credits); "thinking" switch now optional.
- Driver's name no longer sent to the cloud (app and server both send "Driver").
- Gem's personality: warm, cheerful friend; short answers (max about 45 words); never names the AI company; never promises reminders or made-up places or prices.
- Hinglish words added to the command checks (khidki, gaana, garmi, thand).
- 92 test questions (chat, facts, news, car, commands, safety, Hinglish):
  - Lightning 30B: English good (about 0.8 s); Hinglish weak (wrong facts, made-up petrol price, rude "tu").
  - Super 120B: 92/92, half under 0.7 s, 90% under 1.4 s; English and Hinglish both good, nothing made up.
  - Bolt (small): fast but Hinglish thin and some commands wrong. MiniMax: slow, 9 of 36 failed. Gemma and GLM: not usable on this key.
- Server tests 13/13. Not yet reachable from the IVI (needs Tailscale or a cloud server).
- NVIDIA's free key is a trial for testing; check its terms before launch.
- Model switched to Nemotron 3.5 Super (`nvidia/nemotron-3.5-super-vl-120b-a12b`).

**Test builds call NVIDIA directly (no server, no Tailscale)**
- Decided: for testing on our own IVI only, the debug APK holds the key and calls NVIDIA itself.
- Key comes from `local.properties` (git-ignored) into debug builds only; release builds get no key.
- Gem's instructions now in one shared file: `server/vega_server/gem_prompt.txt` (copy in app assets; a test checks they match).
- Ported to the app: reply safety filter, facts and news lookups, driver name removal.
- 111/111 tests pass (13 new, including the server's filter tests and a fake NVIDIA server).
- Key added by the user. APK: GemAI-test-7Dec-cloud.apk (includes the manual cards).

**A31 test over USB (typed questions)**
- 20 of 30 questions done before the phone disconnected; all answered sensibly.
- Cloud answers: chat about 0.5-0.8 s, facts and news 1.5-2.5 s (web lookup included). Manual cards under 0.1 s.
- Fixed: a crash when a second start reached Gem's service during set-up (now confirms foreground on every start).
- Fixed: "price of petrol today" got the "which petrol" card. Prices, news, weather and scores now skip the cards (`manual-cards/sample/skip.txt`); offline they say "needs internet".
- Card threshold kept cautious (wrong card costs 5 right ones), since the online assistant handles unsure questions.
- 112/112 tests pass. APK replaced on the share link. Hinglish part of the phone test still to run.

## 5 Dec 2026

**Wake word: still many false wakes at home (talk and music)**
- Stricter rule: 3 of the last 5 slices at score 0.6 (was 2 of 3 at 0.5); 0.7 while music plays.
  - PC test: real "Hey Gem" 197/227 (was 215); false wakes in 3 h of music 4 (was 34), talk 0, noise 2.
  - Test audio is English talk and Western music, so Indian homes still give more.
- After a false wake (woke, nobody spoke): 0.8 for the next 10 minutes.
- A false wake now goes back quietly: no error tone, no "didn't catch that".
- Real fix: retrain on the phone's own false-wake recordings, Hindi talk and Bollywood songs.
- APK: GemAI-test-5Dec.apk on the Tailscale link; also on the A31. 94/94 tests pass.

## 4 Dec 2026

**False wakes at home (songs playing; screen off)**
- Cause: one 80 ms slice scoring 0.5 was enough to wake; songs and room noise give short spikes.
- PC test with v4 (old rule): 112 false wakes in 3 h of music, 6 in 1.5 h of talk, 8 in 0.8 h of noise.
- Pure silence and quiet hiss never woke it (score 0.00).
- New rule:
  - Normal: 2 of the last 3 slices must be high. Real "Hey Gem" 215/227 (was 222); false wakes music 34, talk 1, noise 2.
  - While a song plays on the phone: 3 of the last 5. Music false wakes 5 in 3 h; real "Hey Gem" 203/227.
- Debug builds now save the 3 s before each wake (files/wakes, newest 40), to hear what woke it and train on it.
- New APK built; all tests pass. To check on the phone.

**Wrong stop in Maps**
- "…and adding a stop near Comfort Stay PG": reply was right, but Maps showed "Elite Living PG".
- Cause: the stop went to Maps as text; Maps guessed a similar place.
- Now: the phone looks up the stop near the driver (about 30 km); if the name matches, Maps gets its exact position.
- No exact match: Maps still gets the name, and Gem adds "Please check the stop in Maps."
- "adding a stop" / "add a stop" now understood offline.
- 90/90 tests pass. To check on the phone.

**"I can't reach my online brain" for a message**
- Means: offline rules didn't understand, and the server wasn't reachable (at home).
- Cause: speech-to-text wrote the same request differently ("Messages Yash", "Message. Yash,", "Hey Jim message…").
- Now understood offline too:
  - "messages / massage Yash …", "message for Yash …", "Hey Jim / Jem / Gym …"
  - "drop a message to", "write to", "inform Yash that", "let Yash know (on WhatsApp) that"
  - "send message on WhatsApp to Yash …", "… on what's app / what's up"
  - Hindi: "Yash ko WhatsApp karo ki …", "WhatsApp pe Yash ko bolo …"
- "let me know the weather" stays the weather.
- The phone keeps what it heard in vega-trace.log; to read from the new phone for any other misses.
- 91/91 tests pass.

**Floating orb not showing on the new phone**
- Cause: the orb needs "Appear on top"; the welcome asks only Android dialog permissions, so it was never asked.
- Fix: Gem opens the "Appear on top" page once (after the welcome, or on next app open for existing installs).
- Orb is hidden while Gem's own screen is open (by design); it shows on the home screen and over other apps.
- Moving: drag the orb; it remembers the spot (built 2 Dec).
- APK built. To check on the phone.

**"Internet nahi mil raha" with the internet on**
- Same reply as "I can't reach my online brain": rules didn't understand, and the PC server was not reachable.
- The app's server address is the USB link, so away from the laptop the server is never reachable.
- Hindi wording blamed the internet; now: "Maaf kijiye, yeh samajh nahi aaya, aur abhi online server se connect nahi ho pa raha."
- Real fix: a server the phone can reach over the internet (Tailscale or cloud); waiting for the team's choice.
- Need vega-trace.log from the new phone to see which commands the rules miss.
- 92/92 tests pass.

**APK to the new phone (remote testing)**
- Old phone (A31) stays at the office on the laptop; new phone (S24) for home tests and remote chat.
- Tailscale on the laptop and the S24; the laptop shares D:\VegaTest\apk-share only inside Tailscale.
- Link on the phone: http://100.73.227.42:8000/ (the APK is 121 MB, too big for the chat).
- GemAI-test-4Dec.apk downloaded on the S24.

**Offline commands in any wording**
- New phrasebook test: 399 everyday ways of saying offline commands (English, Hinglish, speech-to-text slips).
- Before: 304/399 understood offline; some did the wrong thing ("start AC" opened an app, "AC laga do" searched YouTube, "phone uthao" called "uthao").
- New CarIntents: finds the thing (AC, temperature, fan, volume, screen, music, call, navigation, fuel, range, doors) and the action (on, off, up, down, a number) in any order; acts only when it knows every word.
- Also: "drive me to", "navigation to", "shut the windows", "I need a petrol pump", "Yash ko call karna hai", "send Yash a message", "mere messages padho", "Spotify band karo", Hindi jokes, "thank you so much", "Kesariya on Spotify", "hello Gem".
- After: 399/399; fresh wordings never tuned against: 120/127 first try, 127/127 after fixes.
- Checked on the old phone (A31), offline, 18 new wordings: all right.
- 94/94 tests pass. APK: GemAI-test-4Dec-b.apk on the Tailscale link.

## 3 Dec 2026

**Message fix (from the new-phone test)**
- "send message to yash I am coming late today on whatsapp" sent "I am coming late today on whatsapp".
- Now an app named at the end ("on WhatsApp", "via Telegram", "WhatsApp pe", "SMS se bhejo") picks the app and is left out of the message.
- "call me on WhatsApp" stays in the message.
- Works for offline rules, Hindi rules and the server.
- New APK built; 85/85 tests pass.

## 2 Dec 2026

**Wake word: more data**
- Team talk recordings (Recording 3) not available, so used 1 Dec phone test audio instead.
  - 99 "must not wake" phrases (office talk, sound-alikes); every "Hey Gem"-like phrase left out.
- 4 more people recorded (Ashwini, Bajrang, Rohit, Suresh): now 9 people, 238 "Hey Gem" and 182 "must not wake" clips.
- New trick: extra "voices" made by changing pitch and speed of team clips.

**Results on 2 voices never trained on (Pradum, Ashwini)**
- v2 (on the phone): caught 4 of 49. Ashwini 0 of 22. Works mostly for Niharika's voice only.
- v3 models: caught 20–25 of 49; normal talk woke 7–12 of 137 (v2: 3).
- Best balance: v3f (21/49, fewest sound-alike wakes).
- Next: final model (v4) on all 9 voices; phone test with several people.
- Needed: more voices (aim 15–20), especially women and older or younger people.

**v4 on the phone (all 9 voices, threshold 0.5)**
- Phone test with 8–9 people: "Hey Gem" works for almost every voice.
- Still wakes on "Hey James" (score about 0.6; real "Hey Gem" 0.8–1.0).
- Tried v5 (James-like "Hey Gem" clips removed, real "Hey James" x3, "Hey Gem + s" as don't-wake):
  - Fewer false wakes (James 1/6, talk 4/137), but missed 1 in 3 more new-voice "Hey Gem".
  - Lighter version (v5i) gave the same results as v4's settings.
- Decision for now: keep v4. Real fix needs more "Hey James" / "James" recordings and more voices.
- Also seen: speech-to-text running in en-GB instead of English (India) + Hindi; to fix.

**Navigation fixes (offline rules)**
- "bas Hinjewadi metro station tak" now goes to "Hinjewadi metro station" ("bus" and "Tak" were left in).
- "Hinjewadi metro station and also I just stop near Wakad" now means a stop at Wakad on the way.
  - Also "via Wakad", "stopping at Wakad", "Wakad hote hue … le chalo".
  - Maps gets Wakad as a waypoint; reply: "… with a stop at Wakad".
- "bus stand tak", "the bus stop near Wakad" stay as one place.
- All 84 tests pass.

**Offline test on the phone (no server, no LLM): 133 phrases, English + Hinglish**
- New script D:\VegaTest\offline-test.sh: typed commands over adb; no calls or SMS; volume put back.
- All pass now except "who is the CM", which correctly says it needs the internet.
- Fixed today:
  - Car questions right after a song search went to YouTube ("what tyre pressure should I keep" was taken as a song title).
  - "which petrol should I use", "how do I open the bonnet", "where is the jack" not seen as car questions (added petrol, bonnet, jack, spare, bulb, gaadi…).
  - Manual answers read the start of the passage, not the answer: tyre pressure now says "Front 26-28 psi, Rear 28-30 psi"; petrol "91 RON".
  - "where is the jack" read the radio AUX jack page; now p63 "Jack is located below co-driver seat".
  - PDF clutter removed when reading aloud (page numbers, CAPS headings, half sentences, repeated units).
  - Safety advice first: overheating now starts with "Avoid driving in this situation…".
  - "Wakad hote hue … le chalo" now replied in Hindi.
  - Speech-to-text stuck on en-GB after the phone was offline; now goes back to English (India) + Hindi when online.
  - Brightness permission allowed on the test phone (one-time setting).
- Server check (with LLM): its tyre pressure answer (33/32 psi) was made up; the manual says 26-28 / 28-30. To fix on the server later.
- 85/85 app tests pass.

**Speech engines review (hearing and voice)**
- Hearing: Android's recognizer (Google online; on-device pack offline). Voice: Google's speech engine, else the phone's default.
- Only wake word and talk-over detection are inside the app (sherpa-onnx).
- Risks found:
  - Head unit without Google speech apps: Gem can't hear.
  - No speech engine: Gem stays silent with no warning.
  - Online voice may go silent if internet drops mid-drive (not tested).
  - No offline Hindi pack: offline Hindi not understood.
- Long-term fix: sherpa-onnx speech-to-text + Piper voices built into the app.

**APK for a new phone**
- APK: D:\VegaTest\project\app\build\outputs\apk\debug\app-debug.apk (about 121 MB).
- Install by copying the file (allow unknown apps) or over USB with adb.

**Found on 1 Dec phone test**
- Most "no internet" replies were because the PC server was not running (phone had internet).

**App renamed Vega → Gem AI (what users see and hear)**
- App name under the icon: "Gem AI"; notification channel: "Gem AI assistant".
- Header "GEM AI"; screen text and buttons say Gem ("Type to Gem", "Start Gem", "Make Gem yours.").
- Spoken replies: "I'm Gem, your driving assistant." / "Main Gem hoon…"; permission messages say Gem.
- "thanks gem" / "shukriya gem" understood; "Vega" still works in typed text.
- Not changed: package com.vega, class names, log tags, settings file (so saved settings stay).
- Build passes; 84/84 tests pass.

**Permissions moved off the home screen**
- "Finish setup" card removed from home and all other pages.
- First launch: one-time welcome screen ("Welcome to Gem AI"), lists what Gem asks for and why; Continue → Android dialogs, or Not now.
  - Skipped if the microphone is already allowed (people updating from an older build).
- Settings → Permissions: microphone, contacts, phone calls, SMS, location, notifications, show over other apps; each "Allowed" or "Allow".
  - After Android stops showing its dialog, "Allow" opens the app's Android settings page.
- Home: only a small amber dot on the menu (and Settings) when the microphone is missing; tapping the orb then asks for it.
- Location now asks fine + coarse together; "approximate" counts as allowed.
- Spoken reply for a missing permission: "You can allow it in Gem's Settings."
- New file ui/Permissions.kt. Build passes; 85/85 tests; lint 0 errors. Not yet checked on a phone.

**Floating orb can be moved**
- Drag the orb anywhere on screen; it stays inside the status/navigation bars.
- Tap still talks, long-press still opens the app; a drag never triggers either.
- Spot is remembered (also after rotation and restart); starts bottom-right as before.
- Caption opens towards the middle: left of the orb on the right half, right of it on the left half.
- Build passes; 85/85 tests; lint 0 errors. Not yet checked on a phone.

**Floating orb moves on its own**
- While idle it glides slowly to a new random spot every few seconds (about 48 dp/s, 4–18 s per move, smooth start and stop).
- Holds still while touched, while Gem listens, thinks or speaks, and while a caption is showing.
- Dragging still works; it carries on from where it was left.
- Build passes; 85/85 tests; lint 0 errors. Not yet checked on a phone.

**Floating orb missing after turning on "Appear on top"**
- Cause: the orb is drawn only when the Gem service starts; turning on the permission while Gem was already running never redrew it.
- Fix: coming back to the Gem app now tells the running service to draw the orb.
- Build passes; 85/85 tests; lint 0 errors. Not yet checked on a phone (not connected).

**Car manual answers: short and direct**
- Before: "From Nano owner manual, PDF page 57: Engine. D. If the engine does not start … Check that page for the full instructions." Some answers were wrong pages (wipers → paint care, brake light → parking).
- New quick answers (assets/manuals/quick-answers.json): 30 common questions with short spoken answers written from the Nano manual.
  - Starting, cranking, jump start, overheating, warning lights (oil, battery, brake, engine, steering, fuel), tyre pressure, petrol, oil grade, oil and coolant check, bonnet, jack, spare wheel, tools, flat tyre, fuses, wipers, demisting, headlights, seat, fuel tank, service schedule, weak brakes, AC not cooling.
  - English and common Hinglish phrasings ("gaadi start nahi ho rahi", "engine garam ho raha hai").
  - Used online and offline, before the server; instant.
- Other manual questions: answer only, no "From … PDF page …"; list letters and scraps removed.
- Screen: "From your car manual", no page number.
- Server: excerpts sent without page numbers; told to answer directly; any "page 57" left in a reply is removed. Prompt now says Gem instead of Vega. Needs a server restart.
- 90/90 app tests, 4/4 server tests, lint 0 errors. Not yet checked on a phone.

---

## 1 Dec 2026

**Own "Hey Gem" wake model (openWakeWord) — setup on D:**
- PC: RTX 3060 12 GB, 64 GB RAM, 118 GB free on D:. Nothing on C:.
- Training tools installed in D:\VegaTest\oww (PyTorch with GPU, openWakeWord 0.6.0, Piper voices).
- Downloaded about 19 GB to D: (parallel download, about 12 MB/s):
  - LibriSpeech train-clean-100 and dev-clean (English speech, CC BY 4.0).
  - MUSAN (music, noise, speech; CC BY 4.0).
  - OpenSLR 28 room echoes and noises (Apache 2.0).
- Computer voices, commercial-use only: LibriTTS-R (904 voices), VCTK (109, incl. 3 Indian-accent), CMU ARCTIC original 7 (incl. ksp, Indian).
  - Not used (non-commercial or restricted): Hindi pratham/priyamvada/rohan, Telugu, L2-ARCTIC. Nepali (share-alike) skipped to be safe.
- Licence to confirm with lawyer: openWakeWord's base "speech features" model comes from Google speech_embedding (Apache 2.0), but the openWakeWord README calls its bundled models non-commercial.
- Made 8,000 "Hey Gem" and 8,000 sound-alike clips (Gemma, Gemini, gems, jam, James, Jimmy, Hey Siri...).
  - Whisper check kept 5,227 good "Hey Gem" clips; 2,773 mumbles ("Hm") removed.
- Test set from real phone recordings (never trained on): 26 "Hey Gem", 17 sound-alikes, 221 normal talk phrases.
- Phone plan: openWakeWord's TFLite sound models + our small model written in Kotlin (avoids clashing with sherpa-onnx).
- Asked for team recordings: folder D:\VegaTest\oww\team\<person>\, guide in docs/Wake_Word_Recording_Guide.md.

**First trained models (computer voices only, about 2 min training on the GPU)**
- Test: real phone audio never trained on: 26 "Hey Gem", 17 sound-alikes, 137 normal talk (28 Nov + 30 Nov recordings), plus 2 h of English speech.
- v1: caught 25/26, sound-alikes 5/17, but normal talk woke 19/137 and 8 false wakes in 2 h.
  - Cause: it woke on "Hey" / "Hello" alone and on short phrases in a real Indian voice.
- v2 fixes: 4,000 "Hey" / "Hello" / short-phrase clips, a phone-mic sound effect on all training audio, 27 Nov real talk as "don't wake" examples, gentler training.
- v2 (threshold 0.5): caught 22/26, sound-alikes 4/17, normal talk 3/137, 0 false wakes in 2 h.
- Same test, current general model: caught 21/26, sound-alikes 6/17, normal talk 1/137, 0 false wakes in 2 h.
- So v2 is about equal to the tuned general model; slightly better on sound-alikes. The real gain should come from team recordings (Indian voices).
- Still waking v2: jam / jama / "10"-like sounds.

**App: own model wired in (not yet tested on the phone)**
- New HeyGemModel.kt: openWakeWord steps in Kotlin with ONNX Runtime for Android 1.20.0; checked on the PC to give the same scores as openWakeWord.
- WakeWord.kt now uses it (80 ms chunks, threshold 0.5); debug log shows the best score every 2 s.
- Assets: assets/wake (melspectrogram, embedding, hey_gem = v2). Old general-model files in assets/kws are still in the APK (6 MB), unused.
- Build: 32-bit native libraries left out (sherpa-onnx and ONNX Runtime both carry one and clash); we ship 64-bit only.

**Team recordings (5 people: Audumbar, Dipali, Niharika, Pradum, Yash)**
- 10 files ("Hey Gem" + sound-alikes each), about 8 min; copied to D:\VegaTest\oww\team.
- Cut into 139 "Hey Gem" and 105 "must not wake" clips.
- "Hey Jim" left out of "must not wake": in our accent it sounds the same as "Hey Gem".
- wakeword/ folder added to .gitignore (people's voices stay out of git).
- v2 caught only 4 of 27 of Pradum's "Hey Gem".

**v3 models (Pradum kept out of training as the "new voice" test)**
- v3a: Pradum 21/27, but normal talk woke 18/137 and sound-alikes 11/17.
- v3b (fewer team wake clips + cut-off "Hey…" clips as don't-wake): Pradum 15/27, talk 8/137, sound-alikes 9/17, 1 false wake in 2 h.
- v3c (middle setting): worse than v3b.
- All v3 models hear new voices far better than v2, but wake more on "Hey…", "Hey James", "Hello Vega".
- Missing piece: real normal talk from the team (Recording 3). Asked for it.
- Phone keeps v2 until a v3 clearly beats it.

**Website image: Gem AI on the head unit**
- docs/website/GemAI_IVI.png: app shown inside a head unit, branded "Gem AI": orb listening, live caption, 3 status tiles (cabin, windows, weather); no chat panel (transparent background, 2300×1460).
- docs/website/GemAI_IVI_light_bg.png: same image on a light grey background.
- docs/website/GemAI_IVI_mockup.html: source; edit it and re-render with Chrome to change the text.

---

## 30 Nov 2026

**Short name ideas (team shortlist: Rex, Sage, Nino, Leo, Sif, Tia, Mylo)**
- Similar short names suggested: Enzo, Arlo, Kiro, Zuri, Ezra, Zeno, Axel, Remy, Bodhi, Ollie, Lumi, Dex.
- Risks found in the shortlist:
  - Leo: Brave browser's AI assistant is "Leo"; Hindi "le lo" may wake it.
  - Mylo: Hindi "milo" (meet) and Nestlé Milo may wake it.
  - Sage: Sage Group (big software company).
  - Sif, Tia, Leo, Rex: one syllable; less accurate for a wake word.
- Domains: exact and hey-name .com taken for almost all short names. Free .com seen: ninoauto, zuriauto, ezraauto, bodhiauto, quinnauto, heysif, asksif.
- Phone not connected; no test run.

**Name finalised: "Gem"**
- Wake word can be trained for it (openWakeWord trains any phrase).
- Use a 2-word phrase ("Hey Gem" or "Hello Gem"); "Gem" alone is one syllable and too short.
- Sound-alikes to train against: "jam" (traffic jam), "gym", "Jim", "James", "Gemini", "hey, jump".
- Note: GeM is also India's Government e-Marketplace, and Google Gemini calls its custom bots "Gems". Lawyer check still needed.
- Final wake phrase: "Hey Gem" (not "Hello Gem": everyone says "Hello" on Bluetooth calls; not "Hi Gem": sounds like Hindi "hai").

**App switched to "Hey Gem" (stopgap, current general model)**
- PC test with computer voices: 10 of 24 "Hey Gem" caught; "Hey, jam is bad" woke it; 0 false wakes on 163 real phrases from 27–28 Nov.
- keywords.txt: "Hey Gem" and "Hey Jem" only (more spellings caught fewer). Threshold 0.1.
- Screen text and settings now say "Hey Gem". Commands starting "Hey Gem, ..." are cleaned like "Hey Vega, ...".
- Added docs/Wake_Word_Recording_Guide.md for team recordings.
- First phone test: did not wake at all; phone still had the old "Hello Vega" build. Installed the new one.
- Second phone test: woke 1 of 10–15.
  - Whisper heard every real "Hey Gem" as "Hey Jim": an Indian voice says "Gem" close to "Jim".
  - Added a "Hey Jim" spelling. PC replay: real voice 6 of 8 (was 2 of 8), computer voices 24 of 24, 0 false wakes on 171 real talk phrases.
  - Cost: "Hey Jim" and "Hey, jam..." also wake it. Threshold 0.2.
  - For the trained model: "Gem" vs "Jim" can't be told apart by sound for many Indian speakers; expect "Hey Jim" to wake it.
- Third phone test (with "Jim" spelling): most "Hey Gem" tries woke, but false wakes on gems, Gemini, Gemma, jam, jum.
  - Cause: it woke as soon as it heard "Hey Gem...", without waiting for the word to end.
  - Fix: wait for ~0.25 s of silence after "Gem" (trailing blanks 1 → 6).
  - PC replay of 26 real "Hey Gem" tries and 17 sound-alikes: still 21 of 26 caught (81%); Gemini and Gemma stopped waking it.
  - Still waking: "Hey jam", "Hey jama", "Hey James". Only our trained model can fix these.
- Fourth phone test (wait-for-silence build):
  - "Hey Gem": caught every time.
  - "Hey Gem... mini" (with a pause) wakes; "Gemini" said in one go does not. Expected: the pause makes it "Hey Gem".
  - Still waking: "Hey Gemma" (every time), gems, jam.
  - Tried "ignore words" (Gemma, Gemini, jam, James, gems) on the PC: only James stopped; not worth it.
  - Conclusion: the general model has reached its limit for "Hey Gem". The trained model is needed for Gemma, jam and gems.
- Next: our own trained "Hey Gem" model (needs OK for 10–20 GB downloads to D: and team recordings).

---

## 28 Nov 2026

**Wake word test of the 13-spelling build (Galaxy A31, real voice)**
- "Hello Vega": 9 of 20 woke. "Hello Vegas": 1 of 3 woke. "Hello, we got it": woke. Final "Hello Vega" after talking: woke.
- Not better than before on the phone (PC replay yesterday said 15 of 19).
- Replayed today's 13 recordings on the PC with 16 settings (int8/fp32, sensitivity, score, search paths):
  - Best catch 14–15 of 27, but then 6–7 false wakes ("Hello Vegas", "Hello weather", "Hello hello").
  - Fewest false wakes: only 5–8 of 27 caught.
- The same "Hello Vega" from the same person comes out differently every time ("Vaga", "Vika", "we go", "welcome").
- Conclusion: the general keyword model has hit its limit; more spellings or settings will not reach car quality.
- Next: train our own "Hello Vega" model (openWakeWord) with team recordings and commercial-use data.

**Product name check (before training the wake word)**
- "Vega" is already used: Amazon Vega OS (Fire TV and Echo), Vega Minds AI assistant app, VEGA AI, Vega helmets (India), Vayve Eva "Vega" car variant.
- Amazon's use is the main risk (same field: voice, smart devices). Needs a lawyer's trademark search before final.
- Wake model must wait for the final name; recordings are for one exact phrase.
- Shortlisted 10 new Hindi/Sanskrit-meaning names, with .com, .in and .ai all unregistered on 28 Nov and no product found online:
  - Mitrayaan, Sarathika, Yatrisakha, Raahsakha, Rathmitra, Kaarsaathi, Tarayaan, Dhruvaan, Yaansakha, Saathiyaan.
- Easy single words (Sakha, Mitra, Saathi, Dhruva, Nova, Orion, Atlas, Pilot...): exact .com, .in, .ai all taken.
  - Easy options with a free .com variant: Sakha (heysakha.com, sakhaauto.com), Dhvani (heydhvani.com), Sanjaya (getsanjaya.com, sanjayaai.com), Dhruva (heydhruva.com).
  - Roadsakha: all three exact domains free.
  - Avoid: Saarthi (govt Sarathi Parivahan licence site), Garuda (airline, drone company), Nova/Orion/Atlas (used by many tech products).
- English person-like names (real names like Carys, Stella, Otto, Jeeves): exact domains all taken.
  - Made-up English names from help words, with .com, .in and .ai all free and nothing found online:
  - Guidalyn, Caredra, Drivalyn, Ottelyn, Carwena, Helpwyn, Steerwyn, Aidrina, Helpalyn, Milodra.
  - More, same check: Navalie, Kindalyn, Ridelyn, Lanelyn.
- Next: manager picks 2–3 names, lawyer trademark check, buy domains, then record and train.

---

## 27 Nov 2026

**Open-source Hinglish speech-to-text search** (to replace Google)
- Shortlist for testing:
  - Oriserve Whisper-Hindi2Hinglish-Swift: whisper-base size, Apache-2.0, Roman Hinglish output.
  - Qwen3-ASR-0.6B Hinglish fine-tune (Srota): best reported accuracy, Apache-2.0, heavier (0.6B).
  - Streaming Hindi Zipformer for sherpa-onnx (indic-lekhan, 25.8M) or IndicConformer Hindi ONNX (MIT): fast, Hindi strong, English weaker.
- Not allowed for a product: lipi-hn and Whistle Hinglish (non-commercial licences).
- Added Udgam Labs Shruti (Hindi/Hinglish): 55M, 29.5 MB engine file or 53 MB sherpa-onnx pack, Apache-2.0, ready Android Kotlin sample.
  - Vendor reports lowest Hinglish WER of open models tested (MUCS 35.2 vs IndicConformer 64.5, Whisper large-v3 79.9), RAM 80–190 MB.
  - Caveats: Hindi sherpa-onnx pack makes more errors than its own engine; bundled-in-app not tested by vendor; no car-noise or SM6225 tests; needs sherpa-onnx 2.0.1 (we use 1.13.8); check MUCS data licence (CC-BY-SA).
  - Now top candidate for testing.
- All accuracy numbers are self-reported on different test sets; must test on our own Hinglish recordings.
- Next: record 200–300 Hinglish commands, run the shortlist plus Google as baseline, compare accuracy, speed, RAM.

**Android built-in speech-to-text**
- Android has only the SpeechRecognizer API; the model behind it is Google's (or the phone maker's).
- Plain Android head units without Google have no recognizer at all.
- ML Kit GenAI speech (new, alpha) also depends on Google; advanced mode only on Pixel and select chips.
- Does not solve offline Hindi/Hinglish; own bundled model stays the plan.

**Production-grade open-source STT search**
- English production-grade: NVIDIA Parakeet / Nemotron streaming, Moonshine, Whisper. No Hindi in Parakeet/Moonshine.
- Hindi: Whisper (heavy, weak Hinglish, not streaming), Vosk small Hindi (production-used, older accuracy), IndicConformer (MIT, AI4Bharat).
- Hinglish: Shruti best reported numbers but young.
- No open model yet is both proven in production and strong at Hinglish on a low-end chip.
- Plan unchanged: sherpa-onnx engine, test Shruti vs IndicConformer vs Whisper-small Hindi on our own recordings.

**HackerNoon article: Android on-device Hindi-English switching**
- Android 14+ can switch Hindi/English mid-sentence on device: needs EXTRA_ENABLE_LANGUAGE_SWITCH = HIGH_PRECISION.
- Our code sets only the allowed-languages list, not the enable flag, so switching is likely off on the IVI.
- Not available on the A31 (Android 12); still needs Google speech and a Hindi on-device pack.
- Worth one test on the IVI before building our own STT.
- Android 13: no language switching (added in 14); one offline language per turn; can check installed packs and ask for downloads.

**Wake word "Hello Vega" on a real voice (Galaxy A31)**
- First real-voice test: wakes only sometimes; "Hello Vegas" also wakes it.
- Recorded the wake mic audio on each wake and replayed it on the PC (84 phrases, 19 "Hello Vega" tries).
- Real voice comes through as "Vigah", "Vigga", "Viga", "Vika", "We go"; the model only knew vega / we-ga / vay-ga.
- Old spellings: 8 of 19 caught. With 9 more spellings (viga, vigga, veega, vegga, vaga, bega, vika, wiga, we go): 15 of 19, and "Hello Vegas" no longer wakes it.
- Sensitivity hardly matters; set to 0.25.
- Still wakes on some plain "Hello" phrases (or soft "Hello Vega" cut short); needs checking.
- New debug APK building with the change.

---

## 26 Nov 2026

**Android 16 / 17 support**
- App runs on 16 and 17 as is (built for Android 14, supports 12+).
- Risks: microphone service start at boot, full-screen layout on large screens, edge-to-edge UI, local network permission for a LAN server.
- To build for 16: AGP 8.9+, newer Compose, retest.
- Next: run the 52-command test on an Android 16 emulator; ask the IVI maker about future Android versions and system-app status.

**APK for the IVI team**
- Built `Vega-0.1.0-ivi-test.apk` (debug, 84 MB, arm64 + x86_64) with no server URL, so it runs fully on the device.
- Checked: no server address or token inside the APK.
- Handoff folder `D:\VegaTest\ivi-handoff`: APK, `IVI_Test_Guide.md`, `Offline_README.md`.
- New `docs/IVI_Test_Guide.md`: install, permissions, what to test, simulated features, known issues, what to report.

**Pre-handoff check**
- Unit tests: 83/83 pass. Lint: 0 errors, 7 warnings, none blocking.
- Lint note: `BootReceiver` doesn't check the intent action (small fix, already open).
- No-server APK answers general questions with "Sorry, I can't do that yet" (add to the guide).
- Waiting: phone test of the handoff APK (online and airplane), voice test by hand, decision on 2 small fixes.

**Hindi speech not working (voice test on A31)**
- Cause: Google's offline English (India) pack was mid-update ("not downloaded yet"), so Vega fell back to English (UK) and stayed stuck there until restart.
- Google offers no offline Hindi pack on this phone; offline Hinglish only worked through the English (India) pack.
- Bug: Vega stays on the fallback language for the whole session; log says "(online)" even when offline.
- Plan: fix the stuck fallback now; next, Vega's own offline Hinglish speech-to-text (sherpa-onnx: Whisper, IndicConformer or Vosk) so Google packs are not needed.

---

## 25 Nov 2026

**Offline features list** (`docs/Offline_README.md`)
- Table of everything that works fully offline, with English and Hinglish examples, checked against the code.
- Separate lists: needs mobile signal only (calls, SMS), understood offline but needs internet (Maps, YouTube/Spotify, WhatsApp, weather), online only (general questions, news, car-help conversations).
- Offline limits listed: manual is text search only, missing topics, car controls simulated.

**Offline test** (typed commands, network off)
- PC unit test of every README example: 148/150 right, nothing sent to the server.
- Phone in airplane mode: 46/52 right, all decisions under 100 ms.
- Offline voices work: en-IN and hi-IN picked automatically.
- Bug: "petrol", "bonnet", "ABS" missing from the offline car-word list, so no manual search.
- Manual gaps: service interval, oil check, Hinglish tyre question get no match.
- Spoken manual text is messy: tyre answer misses the psi numbers, page 57 starts with "5555", bullets read out.
- Brightness needs the "change system settings" permission on the phone.
- Debug build counts the USB server as online, so offline replies say "can't reach my online brain".
- Not tested: offline speech recognition and wake word (needs real voice).

**Offline LLM check**
- No LLM runs offline; "llm" in logs is the PatternLlm rules slot. Real LLM only on the server.

**YouTube "play the first one"** (Android team feedback)
- Vega opens YouTube search but `media.select` is still a placeholder, so nothing plays.
- Options: Accessibility Service taps the Nth result; direct play by video ID via SearXNG; YouTube Music play-from-search.
- Suggested: direct play for "play X", Accessibility for picking from a shown list; check if the IVI allows YouTube while driving.

**Planned today**
- Finalise the server model, whether to deploy the server, and the on-device model (plan and criteria agreed, tests not started).

---

## 24 Nov 2026

**On-device model review** (Yash's research: fine-tuned LFM2.5-350M on every device)
- Verdict: yes for commands, follow-ups and short chat offline; no as the only source of car facts or live info.
- Earlier tests: Qwen 0.8B invented facts ("Pune, City of Pearls, pearl mining") and missed "battery dead" and "call Rohan"; even 4B got about 6 in 10.
- Concerns: research targets the A21s, our head unit is SM6225 4 GB; LFM doesn't list Hindi; compare Instruct versions, not Base; LFM licence has a US$10M revenue limit.
- Next: benchmark LFM2.5-350M and Qwen3.5-0.8B (4-bit, llama.cpp) on the phone with our 250-phrase test set before any fine-tuning.
- LFM2.5-350M model card languages: en, ar, zh, fr, de, ja, ko, es (no Hindi).
- Downloaded to D:\VegaTest\llm: llama.cpp b12674 (CPU) and LFM2.5-350M Q4_K_M (219 MB). Test not run yet: starting its server needs approval.

**Planning**
- Implementation steps for the offline model (benchmark, data, fine-tune, app, delivery, testing): about 6-8 weeks.
- Head-unit space: about 0.6 GB (lightest) to 1.6 GB (fully offline); reserve 2 GB. RAM 0.8-1.6 GB.
- Local model gets English/Hinglish quality from the server model's replies, an answer bank and scripted car-help flows.
- Offline speech: ship our own sherpa-onnx model; Google online when available.
- Running cost local-first: about $0.35-0.45 per car per month (weather + search).
- A6000 server: about 500-600 cars driving at once with 4B, 200-300 with 9B (estimates); use vLLM, not Ollama.
- SearXNG can replace DuckDuckGo and Google News, with caching and engine monitoring.

---

## 23 Nov 2026

**Answer quality review** (27 questions through the real server, plus the phone's offline manual search)
- Script kept at `D:\VegaTest\rag\eval_answers.py` (`python eval_answers.py nano out.json`).
- Speed is good: 0.4 to 1.2 s per answer on the PC's RTX 3060.
- About 6 in 10 answers fully right with the real Nano manual.

**Found**
- The app asks the server for car `sample`, which is a made-up test manual (33/32 psi). The phone's offline pack is the real Nano manual (26-28/28-30 psi).
- Hindi car questions find no manual page (English-only embedding model): generic 30-35 psi, unsafe radiator-cap advice.
- Weak manual matches still count as found: "open the sunroof" got invented steps (Nano has no sunroof).
- The model ignores web results: all headlines said "CM Fadnavis", it answered "Eknath Shinde".
- "Petrol price in Pune" never searches ("petrol" counts as a car word).
- "AC temperature not cooling" turned the AC on instead of correcting the mix-up.
- Oil-check conversation runs in the wrong order (steps first, question after).
- Offline: right page often, but the spoken first 260 characters often miss the answer; many car questions (petrol, bonnet, ABS, gaadi garam) aren't treated as car questions.

**Production risks**
- LLM, server and web lookups only run on this PC over USB.
- DuckDuckGo instant answers and Google News RSS have no SLA or commercial licence; Open-Meteo free tier is non-commercial.
- Device tokens are a fixed list in an env file.

**Android version review**
- Today: minSdk 31 (Android 12), targetSdk 34 (Android 14), compileSdk 35.
- sherpa-onnx native library is 16 KB page-aligned (fine for Android 15+).
- Raising target to 35/36 breaks start at boot (mic service from BOOT_COMPLETED is blocked) and forces edge-to-edge and resizable layouts.
- Android Automotive OS would need a rework: no overlay orb, driving rules, real car controls through the Car API.
- Voice needs the Google app and Google TTS on the head unit.
- Release build: no signing, HTTPS only (can't reach the PC server), no crash reporting.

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
