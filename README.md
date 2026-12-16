<div align="center">

# Weby

**One SIM. All your devices.**
Make calls, read texts and receive OTPs on any of your Android devices, using the SIM in one phone, over your own Wi-Fi.

[![CI](https://github.com/AnasRiz911/Weby/actions/workflows/ci.yml/badge.svg)](https://github.com/AnasRiz911/Weby/actions/workflows/ci.yml)
[![Latest release](https://img.shields.io/github/v/release/AnasRiz911/Weby?label=release)](https://github.com/AnasRiz911/Weby/releases/latest)
[![License: MIT](https://img.shields.io/badge/license-MIT-blue.svg)](LICENSE)
![Android 10–17](https://img.shields.io/badge/Android-10%20to%2017-3DDC84)

[**Download**](https://github.com/AnasRiz911/Weby/releases/latest) · [Install guide](docs/install.md) · [Privacy](PRIVACY.md) · [Terms](TERMS.md) · [Changelog](CHANGELOG.md)

</div>

---

## What it does
- **Calls** – dial, answer and hang up from any paired device. The SIM phone places the call.
- **Messages and OTPs** – every SMS the SIM phone receives appears on your other devices, with a one-tap *Copy code* for one-time codes. Send texts from any device.
- **History and contacts** – browse the SIM phone's call history, contacts and message threads on your other devices, with search.
- **Seamless link** – devices find each other automatically on Wi-Fi and reconnect on their own. Add Bluetooth as a backup link that takes over when Wi-Fi drops or you are on different networks.
- **Private by design** – no servers, no accounts, no analytics. Traffic goes device to device, encrypted (AES-256-GCM).
- **Self-updating** – Weby tells you when a new release is out and installs it after you approve.
- **Material 3 Expressive** – springy animations, dynamic colour, light and dark themes. Android 10 to 17.

## How it works
```
 Tablet / 2nd phone (Remote)  ◀── encrypted, same Wi-Fi ──▶  Phone with the SIM (Host)
   dialer · messages · OTPs                                  places calls · receives SMS
```
Install Weby on every device. Mark the phone that holds your SIM as **"This phone has the SIM"** and the others as **"I'll use another phone's SIM"**. Pair each remote with the 8-digit code shown on the SIM phone. After that, they connect by themselves whenever they share a network.

## Install
1. Open the [latest release](https://github.com/AnasRiz911/Weby/releases/latest) on your Android device and download `Weby-vX.Y.Z.apk`.
2. Open the file and allow *Install unknown apps* for your browser/files app when Android asks.
3. Follow the [setup guide](docs/install.md) (2 minutes).

Later versions are offered inside the app (**About → Updates**).

## Important limits (please read)
- **Call audio plays on the SIM phone or its Bluetooth headset.** Android does not allow apps to capture or inject call audio, and only the system (Android Automotive) can act as the hands-free side of a Bluetooth call, so Weby cannot turn your tablet into the microphone and speaker of a SIM call. Weby controls the call (dial, answer, end, caller ID) from any device; **pair Bluetooth earbuds or a headset with the SIM phone and the conversation plays in them**, wherever you dial from. See [Hearing calls](docs/install.md#hearing-calls).
- **The SIM phone must be on, charged and on the network.** Remotes work only while they can reach it (same Wi-Fi, or a network that allows device-to-device traffic: some guest or office Wi-Fi blocks this).
- **Newer Android may delay OTP texts to apps.** Android 16 and 17 withhold some one-time-code SMS from apps for up to three hours unless the app is the default SMS app or a verified companion. See [Compatibility](docs/compatibility.md).
- **Emergency numbers cannot be dialled remotely**; use the SIM phone.
- Battery savers can pause background apps. Set Weby to *Unrestricted* battery use on every device.

## Permissions
Phone, SMS and notifications are requested only on the SIM phone (notifications only on remotes). Local network access is used to find and reach your own devices. Details are in the [privacy policy](PRIVACY.md).

## Build from source
Requires JDK 17 and the Android SDK (compileSdk 36).
```bash
git clone https://github.com/AnasRiz911/Weby.git
cd Weby
./gradlew testDebugUnitTest assembleDebug
```
Releases are built and signed by GitHub Actions. See [docs/releasing.md](docs/releasing.md).

## Project links
| | |
|---|---|
| Releases and downloads | <https://github.com/AnasRiz911/Weby/releases> |
| Project site | <https://anasriz911.github.io/Weby/> |
| Report a bug / request a feature | [Issues](https://github.com/AnasRiz911/Weby/issues/new/choose) |
| Security reports | [SECURITY.md](SECURITY.md) |
| Crash reports | [docs/crash-reports.md](docs/crash-reports.md) |
| Contributing | [CONTRIBUTING.md](CONTRIBUTING.md) |
| Privacy · Terms · License | [PRIVACY.md](PRIVACY.md) · [TERMS.md](TERMS.md) · [LICENSE](LICENSE) |

## Developer
Designed and built by **[Anas Rizwan](https://github.com/AnasRiz911)** · [anasrizz@proton.me](mailto:anasrizz@proton.me)

Released under the [MIT License](LICENSE). © 2026 Anas Rizwan.
