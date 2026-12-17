# Changelog

All notable changes to Weby are documented here. The format follows [Keep a Changelog](https://keepachangelog.com/en/1.1.0/) and versions follow [Semantic Versioning](https://semver.org/). The text under each version is used as the release notes and shown in the in-app update prompt.

## [Unreleased]

## [0.9.2] - 2026-12-17
### Added
- **Share audio report** (Call audio card): after a test or a failed call, shares the phone model, Android version and the exact reason call audio could not open, so unsupported firmware can be diagnosed.

## [0.9.1] - 2026-12-17
### Changed
- Wireless debugging now stays on by default, which is the most reliable way to bridge call audio to a phone without a SIM. Switching it on only during calls is optional (Call audio card).

## [0.9.0] - 2026-12-17
### Added
- **Several SIM phones.** Pair as many SIM phones as you like (Devices > Add another SIM phone). Weby stays connected to all of them at once.
- **Choose which phone to call from.** A "Call from" picker on the keypad shows each phone with its connection and battery. Pick one and calls, contacts, history and replies use that phone. An incoming call or message on any phone switches to it automatically; messages show which phone they came from.

## [0.8.0] - 2026-12-17
### Added
- **Battery and connections from both sides.** The Devices tab now shows, for this device and the one it is linked to (the SIM phone, or each connected device on the SIM phone): battery percentage and charging (with plug type), mobile network name, generation (2G-5G) and signal, roaming and data-off, Wi-Fi on/connected with signal, Bluetooth on and whether an audio device is connected, airplane mode and battery saver. Low battery is highlighted. Refreshed every 20 seconds; the keypad banner also shows the SIM phone's battery and network.
- This status travels only over the encrypted link between your own paired devices.

## [0.7.1] - 2026-12-17
### Fixed
- Call audio on Android 12 and newer was refused with "Cannot create AudioRecord": the helper now records with the shell's identity. Also tries the call's telephony input as another capture route, and retries for a few seconds while the call's audio devices appear.
- Call screen: the caller's name and the audio status were dark on a dark background (unreadable). Fixed, and the mute/speaker buttons only show once audio is on this device.
- When call audio is refused, the screen now explains it in plain words (with the technical detail below) and says the call itself still works.

## [0.7.0] - 2026-12-16
### Added
- **Debugging only during calls.** After pairing, Weby can switch Wireless debugging (and Developer options, if it turned them on) on when a call rings or is placed and off when it ends, so banking apps that refuse to run with debugging enabled normally see it off. One-time step: *Call audio → Switch debugging on only during calls* on the SIM phone.

## [0.6.2] - 2026-12-16
### Changed
- Incoming messages on your other device now pop up like Google Messages: one conversation notification per contact with the recent messages stacked in it, an inline **Reply** box, **Mark as read** and **Call**. One-time codes keep their **Copy code** button and stay hidden on the lock screen.

## [0.6.1] - 2026-12-16
### Added
- Full-screen call screen on your other device for incoming and outgoing calls (shown over the lock screen, like a phone's dialer): caller name or number, call timer, Answer / Decline / Hang up, mute and speaker, and a shortcut to message the caller.
- Plain call-audio status on that screen: whether the voice is on this device, live "hearing the caller" and "sending your voice" level meters, and the exact reason when audio is not available (SIM phone not set up, Android 10, helper not running, or Weby on the SIM phone is out of date).
- The SIM phone now reports its call-audio state to your other devices.
- Android 14+: a button to allow full-screen incoming-call screens.

## [0.6.0] - 2026-12-16
### Added
- **Call audio on your other device.** After a one-time pairing with the SIM phone's own Wireless debugging, a call placed or answered from another device plays through that device's speaker and microphone, while the SIM phone stays free. Speaker and mute buttons on the call card, a *Use this device for audio* button, and a *Test call audio* check on the SIM phone. Adapted from the open-source Tether project (MIT); see NOTICE.md.
- Android 13 and newer work best, 11-12 are limited, 10 is not supported; where a phone's firmware blocks it Weby says so and the voice stays on the SIM phone.

## [0.5.1] - 2026-12-16
### Fixed
- Crash when tapping Answer, Decline, Reply or Call on a notification while Weby was in the background (Android refused to start the link service). The buttons now start it the way Android allows, and a refusal no longer crashes the app.

## [0.5.0] - 2026-12-16
### Added
- Call and message prompts on your other devices: when a call arrives on the SIM phone, a notification offers Answer, Decline, or Reply by text (declines and sends a text). Messages offer inline Reply and Call, and tapping one opens that conversation. During a call a Hang up notification stays visible.
- Contact names are shown in these notifications. The SIM phone is not touched or interrupted by any of it.

## [0.4.3] - 2026-12-16
### Fixed
- Build fix so the startup-crash fix and crash reporting from 0.4.0–0.4.2 can ship. Contains everything in 0.4.2.

## [0.4.2] - 2026-12-16
### Fixed
- App crashed immediately on launch on some phones (`NoSuchMethodException: WorkDatabase_Impl`) because the release optimizer removed a class WorkManager needs. Added keep rules. Affected 0.2.x–0.4.1.

## [0.4.1] - 2026-12-16
### Fixed
- Release build for the crash-reporting update (0.4.0 was never published because of a packaging error). It contains everything listed under 0.4.0.

## [0.4.0] - 2026-12-16
### Added
- Crash reports: if Weby crashes it saves a sanitized report (no messages, contacts, numbers or error text) and, on the next launch, lets you email it to the developer or open a pre-filled GitHub issue. Nothing is sent unless you choose.
- Each release now includes a `mapping` file so crash traces can be decoded.

## [0.3.0] - 2026-12-16
### Added
- Bluetooth link between your devices as a backup to Wi-Fi. Weby tries Wi-Fi first and falls back to Bluetooth automatically, so it keeps working on different networks or when Wi-Fi drops. The banner shows which one is active.
- Pair over Bluetooth, or add Bluetooth backup to an existing pairing from Devices.
- Dead-link detection: a stalled connection is dropped and re-established within about a minute.

### Notes
- Bluetooth carries calls control, messages, OTPs and history, not call audio.

## [0.2.2] - 2026-12-16
### Changed
- In-call screens now say where the call audio plays and how to use Bluetooth earbuds or a headset paired with the SIM phone.
- Added a "Hearing calls" guide to the install docs.

## [0.2.1] - 2026-12-16
### Changed
- Now uses the real Material 3 Expressive theme and motion scheme, plus the expressive loading indicator.
- Built against Android 17 (API 37); still runs on Android 10 to 17.

## [0.2.0] - 2026-12-16
### Added
- Call history, contacts and message history from your SIM phone, shown on your other devices.
- Search in recents, contacts and messages (by name, number or message text).
- Conversations view with chat threads; start a message from a contact in one tap.
- "Search again" button to rescan the network for your SIM phone.
- Call history refreshes automatically after each call.

### Changed
- The SIM phone now asks for Contacts and SMS-read permission (needed to share history). Grant them from the Status screen.
- Calls tab now has Keypad, Recents and Contacts.

### Notes
- Call audio still plays on the SIM phone: Android does not let apps capture or inject call audio.

## [0.1.0] - 2026-12-16
First release.

### Added
- Use one phone's SIM from your other devices on the same network: place, answer and end calls from a paired device.
- Incoming SMS and one-time codes are forwarded to your paired devices, with a one-tap *Copy code* action.
- Send SMS from a paired device through the SIM phone.
- Pair with a one-time 8-digit code; all traffic is end-to-end encrypted between your devices.
- Material 3 Expressive design with spring animations, dynamic colour on Android 12+, light and dark themes.
- In-app *About* page with developer details, links and legal pages.
- Update check: Weby prompts you when a new release is published, downloads it, verifies it and hands it to the Android installer.
- Supports Android 10 to Android 17.
