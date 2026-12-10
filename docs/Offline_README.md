# Gem AI — What Works Fully Offline

- Checked against the app code on 25 Nov 2026.
- "Offline" means no internet, no Gem AI server and no cloud service.
- Every row runs on the device itself.

## Works completely offline

| # | Feature | What Gem AI does | English examples | Hinglish examples | Notes |
|---|---|---|---|---|---|
| 1 | Wake word | Starts listening on "Hey Gem" | "Hey Gem" | — | sherpa-onnx keyword spotter, on the device |
| 2 | Interrupt Gem AI | Stops talking when the driver speaks | Speak while Gem AI is talking | Speak while Gem AI is talking | Voice detection on the device |
| 3 | Greetings and small talk | Fixed replies, no LLM | "hi", "hello", "how are you", "who are you", "what's your name", "good morning", "tell me a joke", "thank you" | "namaste", "suprabhat", "shubh ratri", "aap kaise ho", "kya haal hai", "aap kaun ho", "shukriya", "dhanyavaad" | Replies are fixed lines |
| 4 | Tiredness | Suggests a break | — | "main thak gaya hoon", "neend aa rahi hai" | Reply: "Thoda break le lijiye, safety pehle." |
| 5 | Help | Lists what Gem AI can do | "help", "what can you do", "what can I say" | "aap kya kar sakti ho" | — |
| 6 | Stop / cancel | Ends the current request | "stop", "cancel", "never mind", "forget it" | "ruko", "rehne do", "chhodo", "kuch nahi" | — |
| 7 | AC on / off | Turns the AC on or off | "turn on the AC", "AC off", "switch off the AC" | "AC chalu karo", "AC band kar do" | Car controls are simulated until the CAN-box SDK |
| 8 | AC temperature | Sets or changes the temperature | "set the AC to 22", "temperature 24 degrees", "make it cooler", "warm up the car" | "AC 22 par kar do", "temperature 24 karo", "AC thoda kam karo", "car ko thanda karo" | Simulated |
| 9 | Feeling hot / cold | Sets 22 °C or 26 °C | "it's too hot in here", "I'm feeling cold" | "bahut garmi lag rahi hai", "thand lag rahi hai" | Simulated |
| 10 | Fan speed | Sets the fan level or changes it | "increase the fan", "fan down", "set fan to 3" | "fan tez karo", "fan dheema karo", "fan 3 par rakho" | Simulated |
| 11 | Ambient light | Changes the light colour | "set ambient light to blue", "change mood light to red" | "light laal kar do", "ambient light neela karo" | Simulated |
| 12 | Windows | Opens or closes the windows, fully, by half, a little or to a percentage | "open the driver window", "close all windows", "open the rear left window halfway", "lower the window a little", "open the window 30 percent" | "khidki khol do", "saari khidkiyan band karo", "driver ki khidki thodi khol do", "peeche ki khidki aadhi kholo" | Simulated |
| 13 | Window follow-ups | Corrects the last window command | "open the windows but not all", "close the windows but not all" | — | Asks "Which windows did you mean?" instead of moving all of them |
| 14 | Car status | Reads fuel, range, doors and AC state | "how much fuel is left", "what's my range", "are the doors closed", "is the AC on" | "kitna petrol hai", "kitni range hai", "koi darwaza khula hai kya", "AC chalu hai kya" | Simulated values |
| 15 | Volume | Up, down, mute, unmute, max or a set level | "volume up", "turn it down", "mute", "unmute", "max volume", "set volume to 60" | "awaaz badhao", "awaaz kam karo", "mute karo", "volume badha do" | Phone/IVI system volume |
| 16 | Brightness | Changes the screen brightness | "brightness up", "dim the screen", "set brightness to 50" | — | Needs the "change system settings" permission once |
| 17 | Settings pages | Opens a system settings page | "open Wi-Fi settings", "Bluetooth", "display settings", "hotspot" | — | — |
| 18 | Home screen | Goes to the home screen | "home screen", "go to the home screen" | — | — |
| 19 | Open / close apps | Opens or closes any installed app | "open WhatsApp", "launch Spotify", "close YouTube" | "WhatsApp kholo", "YouTube open karo" | The app itself may need internet after opening |
| 20 | Music controls | Pause, play, next, previous on the player that's already playing | "pause", "resume", "next song", "skip this", "previous track" | "gaana band karo", "gaana chalao", "agla gaana", "pichla gaana", "gaana badlo" | Offline songs only if the player has them downloaded |
| 21 | Message drafting | Writes the message, asks for the app, edits it, reads it back, cancels it | "message Testperson I'll be late", "add that I'm on the way", "change it to see you at 6", "read it back", "cancel" | "Testperson ko message bhejo ki main late hoon", "bhej do", "mat bhejo" | Sending: see the next table |
| 22 | Choosing a contact | Picks one when names match | "the first one", "number two", or the full name | "pehla wala", "dusra" | Uses the phone's contact list |
| 23 | Privacy mode | Sets whether messages may be read aloud | "privacy on", "privacy off", "ask before reading messages" | — | — |
| 24 | Several commands at once | Splits one sentence into commands | "open the window halfway and switch off the AC" | "khidki kholo aur AC band karo" | Every part must be understood |
| 25 | Car manual questions | Searches the bundled Nano manual and reads the page | "what tyre pressure should I keep" (p89), "which petrol should I use" (p94), "how do I open the bonnet" (p42), "how do I change a blown fuse" (p74), "the engine is overheating" (p22) | — | Text search only; see limits below |
| 26 | Gem AI's voice | Speaks the reply | Every reply | Every reply | Only if an offline voice is installed on the device |
| 27 | Speech recognition | Turns speech into text | Every command | Every command | Only if the on-device English (India) pack is installed; not yet tested with internet off |

## Works without internet but needs mobile signal

| # | Feature | English examples | Hinglish examples | Notes |
|---|---|---|---|---|
| 1 | Phone calls | "call Testperson", "dial 9876543210", "give Testperson a call" | "Testperson ko call karo", "Testperson ko phone lagao" | Needs a SIM and signal |
| 2 | Answer / reject / end calls | "answer", "pick up", "reject the call", "hang up" | — | Needs a SIM and signal |
| 3 | Send an SMS | "send an SMS to Testperson saying I'm late", then "send it" | "Testperson ko SMS pe message bhejo ki main late hoon", "haan bhej do" | Sent directly by Gem AI |

## Understood offline, but the action needs internet

- Navigation: "take me to Hadapsar station", "ghar le chalo", "nearest petrol pump". Gem AI opens Google Maps; routing needs data unless the area is downloaded in Maps.
- Traffic: "how is the traffic to office". Needs Maps data.
- Song search: "play Kesariya on YouTube", "Spotify pe Arijit ke gaane chalao". YouTube and Spotify need internet.
- WhatsApp, Telegram and Instagram messages: the draft is made offline; delivery needs internet.
- Weather: "weather in Mumbai tomorrow", "kal Pune ka mausam". Uses Open-Meteo online.

## Needs internet (not offline)

- General questions and conversation: "who is the CM of Maharashtra", "tell me about the Eiffel Tower". Offline, Gem AI says it needs the internet.
- News: "what is the latest news", "aaj ki khabar sunao".
- Car-help conversations with follow-up questions (for example the oil-check flow). These run on the Gem AI server.

## Offline limits to know

- The car manual answer is a text search, not an AI answer. It sometimes reads the right page but not the exact sentence.
- No offline manual match yet for: service interval, sunroof, wheel noise, AC not cooling, ABS light, and questions asked in Hinglish.
- The bundled manual must match the exact car model.
- Car controls are simulated until the CAN-box SDK is connected.
- Not built yet, even online: reading incoming messages, choosing a song or map result by number, stopping navigation by voice.
