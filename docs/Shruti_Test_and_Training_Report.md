# Shruti: Test and Training Report — 10 Dec 2026

How to test Shruti (Udgam Labs) for Gem's offline voice, what data is needed, and every step to train and accept it.

## 1. What Shruti is

- Offline speech to text for Hindi, English and Hinglish in one model.
- 55M parameters, 29.5 MB (.cact, Cactus engine) or 53 MB (sherpa-onnx pack).
- Writes Hindi in Devanagari, English words in lowercase Latin, numbers as words, no punctuation.
- Licence: Apache-2.0 (code and weights). Keep the NOTICE file and credit the training datasets.
- Built by fine-tuning Cactus Whistle. Cactus ships the official tool to fine-tune it further.

## 2. Where we are (IVI test, 10 Dec, internet off)

- Speed: text 0.4 to 1.1 s after speaking stops. Memory about 460 MB (whole test app).
- Hinglish: 10 of 10 right or nearly right.
- Hindi: 3 of 4 ("awaaz thodi kam karo" heard as "paas thodi kam karo").
- English: 4 of 6 ("set" heard as "sent"; "take me home" written as Hindi "टेक भी हो").
- Through Gem's offline rules: 12 of 16 commands correct; 2 lost to Shruti, 2 to Gem's rules.
- Main weakness: Indian-accented English is sometimes taken as Hindi.

## 3. Goals (pass marks)

- Commands, quiet car: at least 98 in 100 acted on correctly by Gem.
- Commands, AC fan, music or road noise: at least 95 in 100.
- Numbers (temperature, fan speed): at least 99 in 100 exact.
- On/off and "mat karo" (don't): no opposite action in the whole test set.
- English, Hindi and Hinglish each meet the marks on their own, not only on average.
- Speed on the IVI: text within 1.5 s after speaking stops for 95 in 100 commands.
- Memory: no more than today; no slowdown of maps or music.
- General speech (not commands) must not get worse than today's Shruti.
- Gem asks again when unsure; it never calls or messages without confirming.

## 4. What is needed

**Hardware**
- Laptop with the NVIDIA RTX 3060 (12 GB) for training.
- The IVI (GT6, Snapdragon 665) for speed and final tests; USB or wireless debugging for logs.
- Phones of the people who record (any Android 8 or newer).

**Software**
- Ubuntu inside Windows (WSL2) with NVIDIA CUDA: the training tool (JAX) uses the graphics card only on Linux.
- Cactus training tool: `pip install "cactus-compute[train]"`.
- Shruti weights: `shruti.safetensors` (222 MB, for training) from huggingface.co/udgamlabs/Shruti.
- Shruti repo (`onnx/export`) to make the sherpa-onnx pack for Android.
- Shruti Test app (built 10 Dec) for IVI checks.
- A recording app for phones and the IVI (to be built).

**People**
- 25 to 30 speakers, each giving about 15 minutes.
- One person to listen to flagged recordings (about 1 to 2 hours in total).

## 5. Datasets

**A. Our own recordings (the main dataset)**
- About 600 sentences (section 6), read by 25 to 30 people.
- Each person reads about 150 sentences picked so every sentence is read by at least 6 people.
- Total about 4,000 clips, about 4 hours of speech.
- Where recorded:
  - Half in a quiet room on a phone.
  - A quarter in a parked car with the AC fan on (medium and full).
  - A quarter in the car with music or road noise (engine on, windows half open).
  - At least 5 speakers also record 50 sentences on the IVI's own microphone.
- Speakers:
  - Men and women, ages 18 to 65.
  - Different regions: Hindi belt, Maharashtra, South India, Bengal, Punjab.
  - At least 8 who speak English with a strong Indian accent.
  - Fast and slow speakers; at least 3 who mix Hindi and English a lot.

**B. Public data mixed in (so general speech does not get worse)**
- About as many hours as our own data, taken from what Shruti was trained on:
  - Google FLEURS Hindi, train split (CC-BY-4.0).
  - AI4Bharat IndicVoices Hindi (CC-BY-4.0).
  - Mozilla Common Voice English, Indian accent (CC0).
  - AI4Bharat NPTEL Indian-English (CC-BY-4.0).
  - MUCS 2021 Hindi-English (CC-BY-SA-4.0 for the original corpus; check before commercial use).
- Credit every dataset in the app's licence notices.

**C. Test sets (never used for training)**
- Our test: 5 speakers kept fully out of training (about 750 clips), covering quiet and noisy, all three languages, plus the IVI microphone.
- New sentences test: 60 sentences written after training starts, read by the 5 test speakers (checks that it learned the language, not the list).
- General test: FLEURS Hindi test split and Common Voice English Indian test clips (checks no loss on general speech).
- Silence and noise test: 50 clips of only fan, music or road noise (must give no text or no action).

## 6. Sentence list (about 600)

- Each command in Hindi, English and Hinglish, with 3 to 6 wordings each.
- Groups and rough counts:
  - AC on/off, cooler/warmer, feelings ("thand lag rahi hai", "I'm sweating"): 70
  - Temperature with numbers 16 to 30, fan speed 1 to 7, "full", "half": 80
  - Windows and sunroof (driver, passenger, rear left/right, all, a little, half): 60
  - Lights and colours: 30
  - Music, songs, artists, volume, next/previous: 70
  - Navigation (home, office, Indian cities and places, nearest petrol pump, ATM, hospital): 70
  - Calls and messages with common Indian names: 60
  - Negatives and corrections ("AC mat chalao", "nahi, sirf driver ki", "don't call"): 40
  - Car manual questions (tyre pressure, jack, stepney, warning lights, oil, coolant): 80
  - Time, date, simple maths, weather (offline answer), small talk: 40
- Spelling rule for every sentence (Shruti's own style):
  - Hindi words in Devanagari: "एसी चालू करो" → "ac चालू करो".
  - English words in lowercase Latin: "ac", "driver", "window", "tyre".
  - Numbers as words: "twenty two", "बाईस" (whichever was said).
  - No punctuation, one spelling per word everywhere (e.g. always "khidki" as "खिड़की").
- The person must read exactly the sentence shown; if they say something else, the clip is re-recorded or its text is fixed.

## 7. Recording rules

- Format: WAV, 16 kHz, mono, 16-bit.
- Half a second of silence before and after speech; no clip over 30 s.
- Phone held at about arm's length or placed on the dashboard (like a car mic), not at the mouth.
- No editing, no noise removal.
- Consent: each speaker agrees in the app that their voice is used to train Gem; keep the consent record.
- Store only an ID per speaker (S01, S02…), gender, age group and region; no names.
- Recordings stay on the team's machines, not shared outside.

## 8. Files and format

- One folder per speaker: `clips/S01/0001.wav`, `clips/S01/0002.wav`…
- Three list files (one line per clip), as the Cactus tool expects:
  - `train.jsonl`, `validation.jsonl`, `test.jsonl`
  - Each line: `{"audio": "clips/S01/0001.wav", "text": "driver की खिड़की थोड़ी खोल दो", "language": "hi"}`
  - Use "hi" for Hindi and Hinglish lines (Shruti's own tag), "en" for English-only lines.
- Split by speaker, never by clip: a person's voice is in only one of the three files.
  - Train: 20 to 25 speakers plus public data.
  - Validation: 2 to 3 speakers.
  - Test: 5 speakers.

## 9. Steps

**Step 1. Dry run (1 to 2 days)**
- Install WSL2 Ubuntu, NVIDIA CUDA for WSL, and the Cactus training tool.
- Download `shruti.safetensors`.
- Record about 50 clips (any 2 people) and train for 1 epoch.
- Build the model, convert it to the sherpa-onnx pack, run it in the Shruti Test app on the IVI.
- Pass: the trained model loads and runs on the IVI with the same speed. If the tool can't load Shruti's weights (made with an older version), solve it here before anyone records.

**Step 2. Baseline (1 day)**
- Run today's Shruti on the 50 dry-run clips and on the FLEURS and Common Voice test clips.
- Save the numbers; every later model is compared to these.

**Step 3. Sentence list (1 to 2 days)**
- Write the 600 sentences (section 6), reviewed by the team.
- Write the 60 "new sentences" test list separately and keep it aside.

**Step 4. Recording app (2 days)**
- Shows one sentence, Record/Stop/Play/Next, saves 16 kHz WAV and the line for the list file.
- Runs on phones and on the IVI; consent screen first; works without internet.

**Step 5. Recording (1 to 2 weeks, depends on people)**
- Each speaker: about 15 minutes for 150 sentences.
- Track who recorded what, so every sentence gets at least 6 voices and every condition is covered.

**Step 6. Checking the recordings (2 to 3 days)**
- Run today's Shruti on every clip; flag clips where its text is very different from the sentence.
- A person listens to flagged clips: keep, fix the text, or drop.
- Drop clips that are cut off, silent, clipped or have someone else talking.

**Step 7. Training (2 to 3 days)**
- `cactus whistle finetune train.jsonl validation.jsonl test.jsonl --checkpoint shruti.safetensors --language hi --epochs 3 --lora-rank 16 --lr 1e-4`
- `cactus whistle build shruti.safetensors --lora <adapter>.safetensors --out gem-shruti.cact`
- Make the sherpa-onnx pack with the Shruti repo's `onnx/export` scripts.
- Try 2 to 3 settings (epochs, learning rate, how much public data); keep the best on the validation speakers.

**Step 8. Measuring on the laptop (1 day)**
- On the 5 test speakers, separately for Hindi, English, Hinglish, quiet and noisy:
  - Word error rate, old Shruti versus new.
  - Gem command accuracy: run the text through Gem's offline rules and compare with the expected action and numbers.
  - Count of opposite actions (on/off, "mat karo") — must be 0.
- On the "new sentences" list: commands never seen in training.
- On FLEURS and Common Voice test clips: must not be worse than the baseline.
- On noise-only clips: no text or no action.

**Step 9. IVI test (1 day)**
- New model in the Shruti Test app: speed, memory, and the 20 test sentences read live by 3 people, quiet and noisy.
- Pass: all marks in section 3.

**Step 10. Into Gem (after it passes)**
- Gem uses Shruti only offline; Google stays online.
- Gem asks again when unsure; confirms before calls and messages.

## 10. Fixes in Gem at the same time

- "sent the temperature to…" and other look-alike words Shruti writes.
- "navigation to the nearest petrol pump" must search nearby, not set a place.
- Devanagari words Shruti writes ("टायर", "जैक", "स्टेपनी") turned back into Gem's spellings.

## 11. Risks

- The training tool may not load Shruti's weights (older version): checked in step 1.
- The sherpa-onnx Hindi pack is a little weaker than Shruti's own engine; the engine needs extra Android work if we want it.
- Too little variety in speakers or noise: good scores on paper, mistakes in real cars. Covered by section 5 rules and the IVI test.
- Training only on commands can make general speech worse: covered by the public data mix and the general test.
- Wrong text in recordings teaches wrong results: covered by step 6.

## 12. Timeline (rough)

- Week 1: steps 1 to 4 (dry run, baseline, sentence list, recording app).
- Weeks 2 and 3: step 5 and 6 (recording and checking).
- Week 4: steps 7 to 9 (training, measuring, IVI test).
