# Vega — New Features and Technologies

Technologies for each proposed feature, chosen for the target head unit.

## Target head unit

| Item | Value | What it means for Vega |
|---|---|---|
| OS | Android 14 | Standard Android APIs; no Google Automotive (AAOS) car APIs |
| Chip | Qualcomm SM6225, 4×A73 + 4×A53, Adreno 610, 1.5 TOPS | Enough for on-device speech; too weak for a large LLM |
| Memory | 8 GB RAM, 256 GB storage | Room for speech models and a small LLM (about 1–2 GB) |
| Screen | 2000×1200 | Landscape layout, already supported |
| Network | LTE, Bluetooth | Online features possible; phone link over Bluetooth |
| MCU | V0.30.9 (vendor firmware) | Vehicle data and steering buttons come through the vendor MCU / CAN box |

**Three limits to design around**

1. **The driver's messages and contacts are on their phone, not the head unit.** Anything involving WhatsApp, SMS or contacts needs a Bluetooth link or a phone companion app.
2. **Vehicle control depends on the vendor's MCU / CAN-box SDK.** Nothing here works until the vendor supplies it and the car model's CAN decoder is supported.
3. **1.5 TOPS is small.** Keep speech and commands on the device; keep chat and long answers on the server.

## Biggest impact

| Feature | Technology | Runs on | Notes |
|---|---|---|---|
| Hindi, Hinglish, regional language | sherpa-onnx streaming Zipformer or Whisper-small speech-to-text; AI4Bharat IndicConformer models; Piper or AI4Bharat Indic-TTS voices; Hindi/Marathi rule sets beside `PatternLlm` | Device | sherpa-onnx is already in the app. Code-mixed Hinglish accuracy must be measured on real driver recordings |
| On-device command model | llama.cpp with Qwen 0.5B–1.5B, 4-bit, fine-tuned on Vega's command format | Device | Replaces the regex patterns for free phrasing. Expect roughly 1 s per command on this chip; measure before committing |
| Real vehicle control and status | Vendor MCU / CAN-box SDK (AIDL service or serial protocol); a `CarActions` class replacing `CarSimActions` | Device | The command names (`win.set`, `hvac.temp`) stay the same. Coverage differs per car model |
| Read messages, announce calls | Bluetooth MAP client for SMS; Bluetooth HFP client and PBAP for calls and contacts; a phone companion app with `NotificationListenerService` for WhatsApp, Telegram, Instagram | Device + phone | Bluetooth client profiles usually need system privileges: ask the vendor to sign Vega as a system app or expose an API. OTP filter: regex on 4–8 digit codes and bank sender IDs |
| Proactive suggestions | WorkManager and a rules engine over time, location and vehicle signals; Room database for learned habits; Fused Location geofences | Device | Start with fixed rules (low fuel, usual destination), add learned ones later |
| Warning-light explainer | CAN warning codes from the vendor SDK mapped to manual sections; existing manual search on the server; an offline table for critical lights | Device + server | Critical warnings (brake, oil, temperature) must work with no network |

## Strong additions

| Feature | Technology | Runs on | Notes |
|---|---|---|---|
| Emergency mode | `ACTION_CALL` to 112; Fused Location; `SmsManager` to saved contacts; accelerometer for crash detection | Device | Works offline. Needs a voice SIM in the head unit, or the paired phone over HFP |
| Trip assistant | Google Maps Directions and Distance Matrix APIs, or Mappls (MapmyIndia) APIs; Maps intents for waypoints | Server + device | Paid APIs: keep the key on the Vega server, as with the LLM key |
| One-phrase routines | Room database of named routines; each routine is a list of existing Vega commands | Device | Reuses the current compound-command executor |
| Driver profiles by voice | sherpa-onnx speaker identification (3D-Speaker or WeSpeaker embedding models); per-profile settings in DataStore | Device | Also fixes "a passenger's yes sends the driver's message" |
| Speed-aware safety | Speed from the CAN box, or GPS `Location.getSpeed()` as fallback; feeds the existing `speedKmh` field | Device | The field exists but is never set today |
| Weather, news, cricket, reminders | Open-Meteo or OpenWeatherMap; a news and cricket API through the Vega server; AlarmManager and geofences for reminders | Server + device | Time and date need no network: answer on the device |
| Service reminders, fuel log | Room database; odometer and fuel level from the CAN box; WorkManager notifications | Device | Manual entry as fallback if the CAN box lacks these signals |

## Nice touches

| Feature | Technology | Runs on | Notes |
|---|---|---|---|
| On-screen control by voice | `AccessibilityService` reading the view tree, numbered badges in the existing overlay, `performAction` / `dispatchGesture` | Device | Also delivers pick-by-number for YouTube and Maps |
| What's playing | `MediaSessionManager` through a `NotificationListenerService` | Device | Small job; already on the planned list |
| Stop navigation | Accessibility tap on the Maps exit button | Device | No public intent exists for this |
| Parking memory | Fused Location saved on ignition-off (vendor ACC broadcast) | Device | The same broadcast drives welcome and goodbye |
| Smart home hand-off | Google Home APIs, or Alexa Smart Home / Tuya cloud APIs through the server | Server | Only useful to drivers with connected devices |
| Voices and tone | Several Piper voices; reply templates per tone in `Replies.kt` | Device | About 60 MB per voice |
| Companion phone app | Kotlin Android app (Flutter if iOS is needed); Firebase Cloud Messaging; Vega server as relay | Phone + server | The same app carries WhatsApp notifications to the head unit |

## Platform pieces to add once

- **System-app signing or vendor permissions**: unlocks Bluetooth client profiles, ACC broadcasts, steering-button keys and closing other apps.
- **Room database**: habits, routines, profiles, fuel log, reminders.
- **Vega server additions**: API gateway for maps, weather and news with keys kept server-side; rate limiting and request size limits.
- **Over-the-air updates**: models and rule sets downloadable without reinstalling the app.
- **Regression test set**: the 340 test phrases as a permanent unit test, extended per language.

## Suggested order

1. Fix the three high-severity bugs (emergency numbers, wrong-person calls, "ok" not sending).
2. Hinglish and Hindi speech and rules.
3. Emergency mode.
4. Message reading and call announcements (needs vendor permissions or the companion app).
5. Vehicle control, speed-aware safety and the warning-light explainer (needs the CAN-box SDK).
6. Proactive suggestions, trip assistant, routines, profiles.
7. Nice touches.

## Questions for the head-unit vendor

- Is there an SDK or AIDL service for CAN data and controls, and which car models and signals does it cover?
- Can Vega be signed with the platform key or granted privileged permissions?
- Which broadcasts are sent for ACC on/off and steering-wheel buttons?
- Does the unit expose Bluetooth HFP client, PBAP and MAP to third-party apps?
- Does the LTE SIM support voice calls and SMS, or data only?
