| Proactive suggestions | WorkManager and a rules engine over time, location and vehicle signals; Room database for learned habits; Fused Location geofences | Device | Start with fixed rules (low fuel, usual destination), add learned ones later |
| Warning-light explainer | CAN warning codes from the vendor SDK mapped to manual sections; existing manual search on the server; an offline table for critical lights | Device + server | Critical warnings (brake, oil, temperature) must work with no network |

## Strong additions

| Feature | Technology | Runs on | Notes |
|---|---|---|---|
| Emergency mode | `ACTION_CALL` to 112; Fused Location; `SmsManager` to saved contacts; accelerometer for crash detection | Device | Works offline. Needs a voice SIM in the head unit, or the paired phone over HFP |
| Trip assistant | Google Maps Directions and Distance Matrix APIs, or Mappls (MapmyIndia) APIs; Maps intents for waypoints | Server + device | Paid APIs: keep the key on the Gem AI server, as with the LLM key |
| One-phrase routines | Room database of named routines; each routine is a list of existing Gem AI commands | Device | Reuses the current compound-command executor |
| Driver profiles by voice | sherpa-onnx speaker identification (3D-Speaker or WeSpeaker embedding models); per-profile settings in DataStore | Device | Also fixes "a passenger's yes sends the driver's message" |
| Speed-aware safety | Speed from the CAN box, or GPS `Location.getSpeed()` as fallback; feeds the existing `speedKmh` field | Device | The field exists but is never set today |
| Weather, news, cricket, reminders | Open-Meteo or OpenWeatherMap; a news and cricket API through the Gem AI server; AlarmManager and geofences for reminders | Server + device | Time and date need no network: answer on the device |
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
| Companion phone app | Kotlin Android app (Flutter if iOS is needed); Firebase Cloud Messaging; Gem AI server as relay | Phone + server | The same app carries WhatsApp notifications to the head unit |

## Platform pieces to add once

- **System-app signing or vendor permissions**: unlocks Bluetooth client profiles, ACC broadcasts, steering-button keys and closing other apps.
- **Room database**: habits, routines, profiles, fuel log, reminders.
- **Gem AI server additions**: API gateway for maps, weather and news with keys kept server-side; rate limiting and request size limits.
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
- Can Gem AI be signed with the platform key or granted privileged permissions?
- Which broadcasts are sent for ACC on/off and steering-wheel buttons?
- Does the unit expose Bluetooth HFP client, PBAP and MAP to third-party apps?
- Does the LTE SIM support voice calls and SMS, or data only?