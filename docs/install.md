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

## Troubleshooting
| Problem | Fix |
|---|---|
| SIM phone not listed | Same Wi-Fi? Some guest/office networks block device-to-device traffic ("client isolation"). Type the address shown on the SIM phone instead. |
| "That code isn't right" | Codes expire after 2 minutes and 5 wrong tries; tap *Show pairing code* again. |
| Connection drops after a while | Set battery to *Unrestricted* on both devices; disable VPN or private DNS tricks that change local routing. |
| Codes arrive late on Android 16/17 | Android protects some OTP texts from apps. See [Compatibility](../compatibility/). |
| Update says "can't install" | Allow *Install unknown apps* for Weby when prompted. The update only installs if signed with the same key. |
