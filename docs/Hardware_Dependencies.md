# Gem AI — Hardware Dependencies

Features that depend on the head unit, the car or the phone, and are not fully tested.
So far everything has run on a phone emulator, with a simulated car, fake messaging apps and typed commands.

Target: Android 14 head unit, SM6225 (arm64), 4 GB RAM, 2000x1200 screen, LTE and Bluetooth.

---

## 1. Car signals (CAN box)

Not tested on a real car.

- Windows, AC, temperature, fan, ambient light: only `SimulatedVehicle` changes. Nothing reaches the car until the vendor's CAN-box adapter is written.
- Fuel, range, speed, doors: fake values sent with the `SIMULATE` test hook. Real units, update rate and noise are unknown.
- Supported features per car: Gem AI must refuse controls the car does not have. Covered only by unit tests.
- Not read yet: ignition, gear, parking brake, headlights, reverse, warning lights.
- Needed: head unit vendor name, CAN-box SDK or protocol document.

## 2. Microphone and voice

Partly tested.

- Car microphone: never used. Position, distance to the driver, mic count and audio input type are unknown.
- Wake word "Hey Gem": tried only with the PC mic on the emulator. Not tested with road noise, AC fan, music, open windows or passengers talking.
- Barge-in (talking over Gem AI): needs the head unit's echo canceller to remove Gem AI's voice from the car speakers. Not tested.
- Speech recognition: needs the Hindi (India) offline speech pack on the head unit, with English (India) as the fallback. Without the Hindi pack, Hindi works only with internet. Not confirmed.
- Hindi voice: needs a Hindi (India) TTS voice on the head unit. Without it, Hindi replies use the English (India) voice. Not confirmed.
- Text to speech: en-IN voice and its volume through the car amplifier and speakers not checked.
- Audio focus (music ducks while Gem AI speaks): tested only on the phone emulator. Head units often handle focus differently.
- Load: wake word and VAD run all the time. CPU, heat and memory use on the SM6225 not measured.

## 3. Phone and Bluetooth

Not tested in a car.

- Calls: in a car they go through the paired phone (Bluetooth HFP). Place, answer, reject and end tested only on the emulator's fake modem.
- Contacts: in a car they come from the phone over Bluetooth (PBAP). Tested only with emulator contacts.
- SMS: depends on whether the head unit has its own SIM or uses the phone. LTE modem not tested.
- WhatsApp, Telegram, Instagram: tested only against fake stand-in apps. Real apps not tested; not confirmed they install on the head unit.
- Media: tested only with YouTube. Not tested with the car's FM, USB or Bluetooth audio, or steering-wheel buttons.

## 4. Location and network

Partly tested.

- GPS: fake location (Hinjewadi) on the emulator. Real antenna, time to first fix and tunnels not tested.
- Navigation: depends on the maps app on the head unit. Many head units have no Google Maps.
- Network: server chat and the offline fallback tested on PC Wi-Fi. Weak 4G, network switching and drop in the middle of a reply not tested.

## 5. Head unit system

Not tested.

- Start on boot: `BootReceiver` not checked on the head unit. Many head units block boot-start or need a system app.
- Background limits: the vendor's battery or task killer may stop `VegaService`.
- Permissions: overlay (orb over other apps), write settings and app list may be blocked.
- Display: real 2000x1200 screen, touch, glare in daylight, and the light sensor used for Auto day/night not tested.

---

## How to close the gaps

- Now: Android Automotive emulator with its Car data panel, to test car signals the way a head unit provides them.
- Next: the real head unit on a desk, with a phone paired over Bluetooth and a CAN simulator.
- Last: a test drive for road noise, wake word, barge-in and GPS.
