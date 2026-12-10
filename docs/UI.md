# Gem AI UI

## Current implementation — 16 November 2026

The Android app now implements this visual direction in Jetpack Compose. This is a functional app implementation; a separate Figma file has not been created.

| Screen | Purpose |
| --- | --- |
| Drive | Greeting, copper shader orb, assistant state, latest response, manual reference and shortcuts |
| My car | Rotatable generic 3D car, tappable simulated windows, climate controls and vehicle state |
| Manual | Installed Nano manual, typed questions, symptom shortcuts and PDF source references |
| Messages | Prepare a contact message, review the current draft, explicitly send or cancel |
| Calls | Call a saved contact through the existing assistant, or start voice input |
| Conversation | Current-session exchanges and typed input |
| Settings | Appearance, assistant tones, driver preferences, voice, wake word and activity |

Wide displays have a side navigation rail. Phones have Drive / My car / Manual / More navigation; More opens the remaining screens. Back returns to Drive. The focus button hides navigation and secondary cards; it is a manually selected view, not an automatic vehicle-speed lockout. Long replies are shortened visually there; the full response remains available outside focus view.

### Sizes used in code

| Element | Phone | Display at least 840 dp wide |
| --- | --- | --- |
| Primary control target | At least 64 dp | At least 76 dp |
| Main body text | 20 sp | 22 sp |
| Supporting text | 16 sp | 16 sp |
| Headings | 30–34 sp | 30–34 sp |
| Card corner radius | 28 dp | 28 dp |
| Screen transition | 240 ms in / 180 ms out | Same |

These are implementation values, not a claim of automotive certification. Text scaling, readability and frame times still need checks on the target IVI in daylight and at night.

### Rendering and appearance

- One Android AGSL `RuntimeShader` orb renderer is shared by the app and floating overlay. It changes with assistant state and voice level, with glyphs as well as colour. A copper gradient is available if shader compilation or hardware rendering is unavailable. Hidden views stop their animator; system-disabled animations are respected.
- The car is a small procedural 3D mesh projected onto Canvas, with cached paths and depth ordering. It rotates on drag and animates the four simulated glass panes. It is a generic illustration, not a vehicle-accurate Nano model. No Filament dependency or downloaded 3D asset is required.
- No CAN, headlight, speed, physical window or climate connection has been added. Existing commands still operate the simulation.
- Night / Day / Auto are saved preferences. Auto uses the light sensor while the app is resumed, with 200/600 lux hysteresis and a 2.5-second delay. If no sensor is present, Auto follows Android's theme. The overlay follows the last resolved appearance. Headlight switching requires a future vehicle adapter.
- Noto Sans and Noto Sans Devanagari are bundled under the SIL Open Font License; licenses are in `docs/licenses`. Devanagari display support does not add Hindi recognition or translated screens.
- Optional short local tones announce listening, completion and errors. No network audio is used.

### Validation

Build, lint and existing command/manual regression tests are run during implementation. Device screenshots and interaction checks are recorded in the daily log. Real head-unit glare, distraction, microphone accuracy and whole-device 4 GB RAM behaviour are not established by an emulator run.

## Original visual direction

## Visual system

- **Colour:** charcoal `#121416` base, copper orb, amber for actions, green for done, red only for errors and reject.
- **Type:** one clean sans family (for example Inter or Manrope); Devanagari companion (Noto Sans Devanagari) for Hindi.
- **Shape:** 28 dp rounded cards, pill buttons, thin copper outline for the focused item.
- **Motion:** 200–300 ms, spring easing, nothing loops except the orb.
- **Sound:** short tones for wake, done and error, so the driver need not look.
- **Day mode:** lighter theme that switches by ambient light or headlight signal.

## Build order

1. **Design in Figma:** the seven screens, colour and type tokens, component sheet.
2. **Design system in code:** tokens, buttons, cards, tiles at car sizes; replace the current setup screen pieces.
3. **Shader orb:** replaces the current 2D orb in the app and the overlay.
4. **Driving mode and the message / call cards.**
5. **3D car, view only:** model on the home screen, rotatable.
6. **3D car, interactive:** tap parts, animate from voice commands (first on the simulated car, then real CAN data).
7. **Polish:** transitions, sounds, day mode, Hindi layout checks.

The original plan suggested Filament and estimated 10–15 MB without a measurement. The current generic car uses the procedural renderer described above, so that estimate does not apply.

## Checks before calling it done

- Frame time measured on the real head unit, in sunlight and at night.
- Every touch target and text size checked against the table above.
- Each screen usable with a two-second glance.
- All flows work by voice alone, with the screen as confirmation.

## Decisions used

- Generic car illustration first; vehicle-specific models can be added later.
- Gem AI remains its own app with a floating overlay over other apps. It does not replace the vendor launcher.
- Day mode is included, with manual selection and ambient-light Auto mode.

## Sources

- Google, Design for Driving: sizing, visual principles, design principles — docs.partner.android.com/drivingux and developers.google.com/cars/design
- SceneView (Compose 3D on Filament): sceneview.github.io
- Android AGSL shaders: developer.android.com/guide/topics/graphics/agsl/using-agsl
- Haze blur for Compose: github.com/chrisbanes/haze
- 2026 HMI trends: star.global/posts/automotive-hmi-trends, car.harman.com/insights/blog/automotive-hmi-trends-from-buttons-to-behavior
