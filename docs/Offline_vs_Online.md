# Gem AI — Offline and Online

What works without internet, what needs it, and what switches by itself.

## Works offline on the device
- Car-manual lookup: searchable text from the supplied 136-page Nano PDF is bundled inside the app. Answers quote matching passages and identify the PDF page. No PC server, LLM or internet is needed for this lookup.
- Weak manual matches are declined. An unspecified warning light prompts a question about its name or symbol.
- Wake word "Hey Gem" and interrupting Gem AI by speaking. Both run on the phone.
- Gem AI's voice, when an offline system voice is installed. Engine and voice-pack availability depend on the device.
- Rules and commands:
  - Car controls (still simulated).
  - Opening apps.
  - Volume, brightness and privacy mode.
  - Message drafting and contact choice.
- Greetings and small talk, using canned replies.
- Understanding speech, if the English (India) speech pack is installed. The app asks the offline recognizer first. Not tested offline.

## Needs internet or a network
- General conversation beyond local canned replies can use the Gem AI server.
- Actual web search is not connected yet. The current offline-first phase keeps car questions on the installed manual, including when internet is available. A chat model is not a substitute for web retrieval.
- Speech recognition, if the speech pack is missing. The phone's normal recognizer is used, and it usually needs internet.
- Actions that use other apps:
  - Navigation needs data for routing in Google Maps.
  - Music needs Spotify's internet.
  - WhatsApp, Telegram and Instagram messages need internet.
  - Calls and SMS need mobile signal.

## Switches automatically when the phone goes offline
- Questions and chat:
  - Local commands run first. Car questions search the installed manual before any chat server.
  - General chat may try the server when Android reports validated internet connectivity. Canned small talk remains available offline.
  - Missing car facts are not filled in by general model knowledge. Gem AI asks for more detail or directs the driver to the manual/service centre.
- Speech recognition:
  - It tries the offline recognizer first, then the normal one.
  - If both fail, Gem AI shows "No internet for speech recognition".
- Offline lookup is text retrieval, not a trained mechanical diagnosis system. It does not interpret manual diagrams or image-only pages. The PDF must match the vehicle's exact configuration.
- Verified in the emulator with Wi-Fi and mobile data disabled: tyre-pressure lookup cited PDF page 89, engine-overheating lookup cited PDF page 22, and an unsupported repair question was declined. These checks used typed commands; offline microphone accuracy needs separate device testing.
                                                                                     
