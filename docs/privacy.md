---
title: Privacy Policy
permalink: /privacy/
---


**Weby** · Developer: Anas Rizwan · Contact: anasrizz@proton.me
**Last updated:** 16 December 2026 (version 0.2.0)

Weby is built so that your calls and messages never pass through anyone's servers. This policy explains exactly what the app does.

## The short version
- Weby has **no servers, no accounts, no ads and no analytics**.
- Your calls, texts and one-time codes travel **only between your own devices**, directly over your local network, encrypted.
- The only internet request Weby makes is to **GitHub**, to check whether a new version exists and to download it when you choose to.
- The developer cannot see your data, because it never reaches the developer.

## What Weby accesses, and why
| Access | Used for | Where it applies |
|---|---|---|
| Phone (call, answer/end calls, phone state, call log) | Place, answer and end calls on the SIM phone when you ask from a paired device; show ringing and in-call status; show the caller's number | SIM phone |
| SMS (receive, read, send) | Forward incoming texts and one-time codes to your paired devices; copy your recent message history (up to 1,000 messages) to them; send a text when you ask from a paired device | SIM phone |
| Contacts (read) | Copy contact names and numbers to your paired devices so they can be searched and shown instead of bare numbers | SIM phone |
| Device status | Battery level and charging, mobile network name and signal, Wi-Fi and Bluetooth on/off, airplane and battery-saver mode. Shared between your own paired devices over the encrypted link so you can see them; never sent anywhere else, and no Wi-Fi network names or Bluetooth device names | All devices |
| Microphone | Only on your other device, only during a call you chose to hear there: your voice is sent over the encrypted link to your own SIM phone and into the call. Never recorded or stored | Remote devices |
| Wireless debugging (SIM phone, optional) | Pairs Weby with the phone's own debugging service on this phone only, to read the call's voice and inject yours. The key stays in private storage; removable with *Forget pairing* | SIM phone |
| Bluetooth (nearby devices / connect) | Connect to your own paired phone over Bluetooth as a backup to Wi-Fi, using the same encrypted link; Weby only talks to the device you choose | All devices |
| Local network and Wi-Fi state | Find and talk to your own devices (mDNS discovery plus an encrypted connection) | All devices |
| Notifications | Show incoming calls, messages, codes and update notices | All devices |
| Foreground service, boot completed | Keep the link running in the background | All devices |
| Install packages | Install an update you approved | All devices |

Weby asks for each permission only on the role that needs it.

## What is stored, and where
- **On the SIM phone:** a random device ID, a device name you choose, and one secret key for each device you paired. The keys are encrypted with a hardware-backed Android Keystore key.
- **On other devices:** the same, plus a local copy of data shared by the SIM phone, kept in the app's private storage: contacts, the latest 300 call-log entries and the latest 2,000 messages. Choosing *Reset* deletes it.
- Nothing is uploaded. Backups and device-to-device transfer of this data are disabled.
- Choosing *Reset* in the app, or uninstalling it, deletes this data from that device.

## How data travels
Devices pair using a one-time 8-digit code that is shown on the SIM phone and expires after two minutes. After pairing, every message between devices is encrypted with AES-256-GCM using a key only your devices hold. Weby does not send call audio: calls stay on the SIM phone.

## Internet requests
When you open Weby, and about every 6 hours in the background, Weby asks `api.github.com` for the latest release of this project. GitHub receives your IP address and the app's user agent (`Weby/<version>`), as with any web request, and handles it under [GitHub's privacy statement](https://docs.github.com/site-policy/privacy-policies/github-general-privacy-statement). Update files are downloaded from GitHub only after you tap *Update*.

## Crash reports
If Weby crashes it saves a short report on the device and shows a notification. The next time you open the app it shows you the report and lets you email it to the developer, open a GitHub issue, copy it or discard it. **Nothing is sent unless you choose.** The report contains the app version, device make and model, Android version, the app's role and connection type, and the technical stack trace. It does not contain messages, contacts, call history, phone numbers or exception message text.

## Sharing
The developer does not sell, share or receive your data. There are no third-party SDKs in the app.

## Children
Weby is not directed at children under 13 and does not knowingly collect information from anyone.

## Your choices and rights
Because the developer holds none of your data, there is nothing to request or delete on a server. You control everything on your devices: unpair devices, pause sharing, reset the app, revoke permissions in Android settings, or uninstall. If you have questions or a privacy request, email **anasrizz@proton.me**.

## Changes
Changes to this policy are published here with a new date, and noted in the [changelog](https://github.com/AnasRiz911/Weby/blob/main/CHANGELOG.md).
