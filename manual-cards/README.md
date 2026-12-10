# Manual answer cards

Short spoken answers covering a car's whole manual, used by Gem offline (and first, even online).

**What is here**
- `<car>/0*.txt`: the cards. Each card is `## id | page`, then `Q:` lines (ways a driver asks, English or Hinglish), `A:` the English answer, `AH:` the Hinglish answer. Answers stay under 260 characters.
- `<car>/absent.txt`: features the manual never mentions (sunroof, cruise control). Gem says the manual doesn't mention them.
- `<car>/tests.txt`: test questions used to choose the threshold.
- `<car>/tests2.txt`: fresh test questions, never used to change the cards. This is the honest score.
- `<car>/tests_quick.txt`: the old quick-answer tests.
- `gloss.json`: Hinglish to English words, so the English model understands Roman Hindi.
- `tools/build_cards.py`: builds the app files and prints the accuracy.

**How matching works**
- A small sentence model (bge-small-en-v1.5, MIT licence, 33 MB) turns each question into numbers that mean the same for similar wording.
- The best card answers only above a threshold. Below it, Gem asks the online AI, or uses the manual's own text when offline.

**To change a card or add a car**
- Edit or add cards. Write test questions for them in different words.
- Run on D: `D:/VegaTest/manual/venv/Scripts/python.exe -I manual-cards/tools/build_cards.py sample`
- Check the printed scores, then run the app tests. ManualCardsTest fails if the app and the build script disagree.

**Score (7 Dec, sample = Tata Nano)**
- Fresh questions: 92% right answers, 8 of 145 wrong card, 1 of 25 non-manual questions answered.
- Old quick-answer questions: 41 of 41 right.
