---
title: Install and set up
permalink: /install/
---

# Install and set up

## 1. Install on every device
1. On the device, open <https://github.com/AnasRiz911/Weby/releases/latest> and download `Weby-vX.Y.Z.apk`.
2. Open the file. Android asks to allow *Install unknown apps* for your browser or file manager: allow it for this install.
3. Tap **Install**. Requires Android 10 or newer.

## 2. Set up the SIM phone
1. Open Weby and choose **This phone has the SIM**. Grant the Phone, SMS and Notifications permissions.
2. Open **Settings → Apps → Weby → Battery** and choose **Unrestricted**.
3. Go to **Devices → Show pairing code**. An 8-digit code appears for 2 minutes.

## 3. Set up each other device
1. Open Weby and choose **I'll use another phone's SIM**. Allow notifications.
2. Connect to the **same Wi-Fi** as the SIM phone.
3. Go to **Devices**, pick the SIM phone from the list (or type its address), enter the code and tap **Pair**.
4. Set battery use to **Unrestricted** here too.

Done. Use the **Calls** and **Messages** tabs. The devices reconnect automatically.

## Add Bluetooth as a backup link (optional)
1. On both phones open Android **Settings → Bluetooth** and pair them with each other.
2. In Weby on the other device go to **Devices → Bluetooth backup** and choose the SIM phone (or pick it in the Bluetooth list when first pairing).
3. Weby uses Wi-Fi whenever it can and switches to Bluetooth automatically when it can't. The banner shows which one is active.

Bluetooth carries the same encrypted link: call control, messages, OTPs, history and, if set up, call audio.

## Hearing calls
By default Android keeps a SIM call's voice on the SIM phone, so the simplest hands-free option is Bluetooth earbuds paired to the **SIM phone**. Weby can also carry the voice to your other device's speaker and microphone, using the SIM phone's own *Wireless debugging* (the approach the open-source [Tether](https://github.com/amirwmr/tether) project pioneered).

### Call audio on your other device (optional, one time)
On the **SIM phone**, Android 11 or newer, connected to Wi-Fi:
1. Settings → About phone → tap *Build number* 7 times to unlock **Developer options**, then turn on **Wireless debugging**.
2. In Weby open the *Status* tab → *Call audio* → **Show the code field**.
3. In Developer options tap **Wireless debugging → Pair device with pairing code**, then type the 6 digits into the Weby notification.
4. Tap **Test call audio**. It tells you what your phone allows.

Then dial or answer a call from your other device: its speaker and microphone carry the voice (tap *Use this device for audio* if you answered on the SIM phone). Allow the microphone for Weby on that device.

What to expect:
- Android 13 and newer work best; 11-12 are limited; 10 is not supported. Some phones' firmware blocks it; Weby then says so and the voice stays on the SIM phone.
- **Banking apps:** after pairing, tap *Switch debugging on only during calls* on the SIM phone (needs Wireless debugging on once). Weby then switches debugging on when a call rings or is placed and off when it ends, so a banking app normally sees it off. Keep banking apps closed during a call.
- Wireless debugging switches off when Wi-Fi drops. Keep the SIM phone on Wi-Fi (turning on USB debugging helps it survive).
- Weby never sends call audio anywhere except over its encrypted link to your own device. The pairing key stays in Weby's private storage; *Forget pairing* removes it.
- If the caller hears the SIM phone's room, try *Also mute this phone's microphone*.

## Troubleshooting
| Problem | Fix |
|---|---|
| SIM phone not listed | Same Wi-Fi? Some guest/office networks block device-to-device traffic ("client isolation"). Type the address shown on the SIM phone instead. |
| "That code isn't right" | Codes expire after 2 minutes and 5 wrong tries; tap *Show pairing code* again. |
| Connection drops after a while | Set battery to *Unrestricted* on both devices; disable VPN or private DNS tricks that change local routing. |
| Codes arrive late on Android 16/17 | Android protects some OTP texts from apps. See [Compatibility](../compatibility/). |
| No voice on the call | Set up *Call audio* on the SIM phone (see *Hearing calls*), or pair Bluetooth earbuds with the SIM phone. |
| Update says "can't install" | Allow *Install unknown apps* for Weby when prompted. The update only installs if signed with the same key. |
