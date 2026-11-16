# Vega — UI Plan

A modern, voice-first interface with 3D, designed for the 2000×1200 head unit (Android 14, Adreno 610).

## Direction

**"A living orb and your car, on a dark stage."**

- Keep the brand: charcoal background, copper orb, amber accents, the four-point star.
- Two hero elements: the **3D orb** (Vega's presence) and a **3D model of the car** (what Vega controls).
- Everything else is quiet: large text, few items, glass cards that appear only when needed.
- The screen changes with context (parked, driving, talking), the main trend in 2026 car interfaces.

## Rules for a car screen

From Google's design-for-driving guidance. These override looks whenever they conflict.

| Rule | Value |
|---|---|
| Touch target | at least 76 × 76 dp |
| Primary text | 32 dp |
| Secondary text | 24 dp |
| Contrast | at least 4.5 : 1 |
| Loading | show progress after 2 seconds |
| While moving | no typing, no long text, simple one-hand gestures |
| Night | light text on dark (Vega's default look) |

## Screens

### 1. Home (parked)

- Left 60%: the 3D car on a soft reflective floor, slowly turnable by finger.
- Right 40%: greeting, time, weather, and three glass cards (music, next destination, last message).
- Bottom centre: the orb, small, breathing. Tap or say "Hello Vega".
- Top right: settings and power icons only.

### 2. Listening and talking

- The orb grows to the centre and the car slides back and dims.
- Live caption in 32 dp under the orb; Vega's reply replaces it.
- The orb reacts to voice level: ripples while listening, pulsing glow while speaking, slow swirl while thinking.
- Result cards rise from the bottom (a contact choice, a message draft, a route) with at most three large buttons.

### 3. Car control

- The 3D car is the control surface: tap a window, the roof, a door or the cabin.
- Voice commands animate the model: windows slide, AC shows flowing air, ambient light recolours the cabin.
- Side rail of large tiles: temperature, fan, windows, lights, each with a dial or slider.
- Status chips on the model: tyre pressure at each wheel, open doors in amber, fuel or range under the car.

### 4. Driving mode

- Starts automatically above a set speed.
- Only four things: orb, caption, now-playing strip, next turn.
- No 3D rotation, no lists longer than three, no keyboard.
- Messages and choices are spoken; the screen shows one big confirm and one cancel.

### 5. Message and call cards

- Draft card: recipient photo or initial, app badge, message text, **Send** and **Cancel** at 96 dp height.
- Incoming call: full-width card with name, **Answer** and **Reject**.
- Contact choice: up to three large rows numbered 1, 2, 3 to match "the second one".

### 6. Floating orb (over other apps)

- Small 3D-look orb, draggable, same states as the main orb.
- Expands into a caption pill at the bottom edge while Vega is talking, so Maps or YouTube stay visible.

### 7. Settings and first-run

- First-run: three steps (permissions, name and voice, home and office), each one screen with one action.
- Settings as large cards: voice, wake word, privacy, addresses, car, about.

## 3D plan

| Element | What it does | Technology |
|---|---|---|
| Orb | Glowing sphere with depth, liquid surface, reacts to voice level and state | AGSL shader (`RuntimeShader`) drawn in Compose; works on Android 13+, so fine on this unit |
| Car model | Rotatable car with animated windows, doors, lights, cabin colour | SceneView (Compose library on Google Filament) with a glTF / GLB model |
| Car floor and lighting | Soft reflection, one key light, colour follows ambient light setting | Filament image-based lighting, baked shadow texture |
| Depth on cards | Blurred glass over the 3D scene, slight parallax on tilt or drag | Haze blur library; Compose `graphicsLayer` for parallax |
| Transitions | Orb morphs between corner and centre; cards rise with spring motion | Compose shared-element and spring animations |
| Micro-animations | Icons, state badges, success ticks | Rive or Lottie |

### Keeping 3D smooth on the Adreno 610

- Car model under about 100,000 triangles, with compressed (KTX2) textures; no WebP textures (not supported by the Android loader).
- Render the car only while it is visible and changing; freeze it to a still image otherwise.
- Target 60 fps for the orb, 30 fps is acceptable for the car.
- Three quality levels (full, reduced, 2D fallback) chosen by measured frame time on the device.
- The floating orb over other apps uses the shader only, never the 3D engine.
- Pause all animation when the screen is off or Vega is hidden.

### The car model

- Start with one neutral generic model in Vega's copper and charcoal.
- Later: one model per supported car, downloaded by car setting, not shipped in the app.
- Parts must be separate named pieces (each window, door, roof, lights) so they can animate.
- Buy a licensed model or commission one; do not use a carmaker's model without permission.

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

Steps 1–4 need no 3D engine and already give a modern look. Steps 5–6 add about 10–15 MB to the app (Filament plus one model).

## Checks before calling it done

- Frame time measured on the real head unit, in sunlight and at night.
- Every touch target and text size checked against the table above.
- Each screen usable with a two-second glance.
- All flows work by voice alone, with the screen as confirmation.

## Open decisions

- Which car model to show first: generic, or the first customer's car.
- Whether the home screen is Vega's own or it stays an app over the vendor launcher.
- Day mode: needed at launch or later.

## Sources

- Google, Design for Driving: sizing, visual principles, design principles — docs.partner.android.com/drivingux and developers.google.com/cars/design
- SceneView (Compose 3D on Filament): sceneview.github.io
- Android AGSL shaders: developer.android.com/guide/topics/graphics/agsl/using-agsl
- Haze blur for Compose: github.com/chrisbanes/haze
- 2026 HMI trends: star.global/posts/automotive-hmi-trends, car.harman.com/insights/blog/automotive-hmi-trends-from-buttons-to-behavior
