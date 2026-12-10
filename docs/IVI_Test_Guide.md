# Gem AI — IVI Test Guide

For the Android team testing Gem AI on the head unit.

## The APK
- File: `Vega-0.1.0-ivi-test.apk` (debug build, signed with the debug key).
- Package: `com.vega`. Android 12 and newer; built for Android 14.
- CPU: arm64-v8a (head unit) and x86_64 (emulator).
- No server: this build runs fully on the device. Online chat, news and general questions are not in this build.

## Install
- `adb install -r Vega-0.1.0-ivi-test.apk`
- Open Gem AI once from the launcher.
- Allow every permission it asks: microphone, notifications, contacts, phone calls, answer calls, SMS, location.
- Also allow by hand in Settings:
  - "Display over other apps" (the Gem AI orb).
  - "Modify system settings" (brightness).
- In the Gem AI app set: driver name, home and office addresses, default music app (YouTube or Spotify).
- Speech: install the offline English (India) speech pack in the Google speech settings, if the unit has Google speech services.

## How to talk to it
- Say "Hey Gem", or tap the orb, then speak.
- Text commands over adb (no mic needed):
  - `adb shell am start-foreground-service -n com.vega/.service.VegaService -a com.vega.action.TEXT --es text "'open youtube'"`
- Gem AI's decisions and replies are in logcat: `adb logcat -s Vega:D`

## What to test
- Opening apps: "open WhatsApp", "open Spotify", "YouTube open karo", "close YouTube".
- Music:
  - "play Kesariya on YouTube" (opens YouTube search results).
  - "play Arijit songs on Spotify" (plays directly).
  - "pause", "next song", "previous track".
- Navigation: "take me to Hadapsar station", "ghar le chalo", "nearest petrol pump" (opens Google Maps).
- Calls: "call <contact name>", "answer", "reject the call", "hang up". Use a test contact.
- Messages:
  - "message <contact> on WhatsApp I'll be late", then "send it".
  - "send an SMS to <contact> saying I'm late", then "send it".
- Phone controls: "volume up", "set volume to 60", "brightness up", "open Wi-Fi settings", "go to the home screen".
- Car questions: "what tyre pressure should I keep", "how do I change a blown fuse" (answers from the bundled Nano manual).
- Small talk: "hi", "how are you", "namaste", "aap kaise ho".
- Weather (needs internet): "weather in Mumbai tomorrow".
- Full list with all examples: `docs/Offline_README.md`.

## Simulated, not connected to the car
- AC, temperature, fan, ambient light, windows, fuel, range, doors.
- Gem AI replies as if done, but nothing in the car changes. These need the CAN-box SDK.

## Known issues
- YouTube: search opens, but "play the first one" does not play yet.
- "stop navigation" by voice is not built yet.
- Reading incoming messages is not built yet.
- Offline car questions with "petrol", "bonnet" or "ABS" do not search the manual yet.
- Auto-start after reboot may be blocked by Android 14 (microphone service from boot). Please report if Gem AI is not listening after a reboot.

## Please report
- Android version and build of the head unit.
- For each failure: what was said or typed, what Gem AI replied, and the `adb logcat -s Vega:D` lines.
- Whether the mic, wake word and Gem AI's voice work on the unit's audio hardware.
- Whether apps open full screen and the Gem AI orb shows on top.
