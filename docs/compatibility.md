---
title: Compatibility
permalink: /compatibility/
---

# Compatibility: Android 10 to 17

Weby uses `minSdk 29` (Android 10) and `targetSdk 36` (compiled against API 37), and is designed to run on Android 10 through 17.

| Area | What Weby does |
|---|---|
| Background link | Foreground service of type *connected device*, restarted after reboot. Needs notification permission on Android 13+ and *Unrestricted* battery use on aggressive OEM skins. |
| Calls | `TelecomManager.placeCall`, `acceptRingingCall`, `endCall` (permissions `CALL_PHONE`, `ANSWER_PHONE_CALLS`). |
| Colour | Dynamic colour on Android 12+, built-in teal palette on 10 and 11. |
| Network | mDNS (`_weby._tcp`) discovery with a manual address fallback. |
| Updates | Android's package installer; requires the user to allow installs from Weby once. |

## One-time-code (OTP) protection on newer Android
Recent Android releases hold back some SMS from apps for up to three hours when they look like one-time codes and the app is not the intended recipient, the default SMS app or a verified companion.
- Android 17 extends this to WebOTP-format messages for every app, and to ordinary SMS for apps that **target** Android 17. Weby targets API 36 so ordinary OTP texts are not delayed by that second rule, but this may change as Android evolves.
- If a code reaches your other devices late, that is Android's protection. Read it on the SIM phone, or set Weby as the default SMS app on the SIM phone in a future version.

Source: [Android 17 behavior changes: all apps](https://developer.android.com/about/versions/17/behavior-changes-all).

## What Android does not allow
Apps cannot capture or inject call audio on Android 10 and newer, so Weby controls calls but audio stays on the SIM phone (or its Bluetooth headset).
