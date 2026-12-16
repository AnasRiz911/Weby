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

Bluetooth carries the same encrypted link: calls control, messages, OTPs and history. It does not carry call audio.

## Hearing calls
Android does not let an app carry a SIM call's audio to another device, so the voice always goes through the SIM phone. The practical way to talk hands-free:
1. Pair Bluetooth earbuds, a headset or a car kit with the **SIM phone**, as you normally would.
2. Dial or answer from any device with Weby. Android sends the call audio to the connected Bluetooth device automatically.
3. Keep the SIM phone within Bluetooth range (about 10 m) of you. It can stay in a bag or another room and be used for other things meanwhile, except for other calls.

No headset? The call plays on the SIM phone's earpiece or speaker.

## Troubleshooting
| Problem | Fix |
|---|---|
| SIM phone not listed | Same Wi-Fi? Some guest/office networks block device-to-device traffic ("client isolation"). Type the address shown on the SIM phone instead. |
| "That code isn't right" | Codes expire after 2 minutes and 5 wrong tries; tap *Show pairing code* again. |
| Connection drops after a while | Set battery to *Unrestricted* on both devices; disable VPN or private DNS tricks that change local routing. |
| Codes arrive late on Android 16/17 | Android protects some OTP texts from apps. See [Compatibility](../compatibility/). |
| No voice on the call | Call audio plays on the SIM phone or its Bluetooth headset, not on the device you dialled from. See *Hearing calls* above. |
| Update says "can't install" | Allow *Install unknown apps* for Weby when prompted. The update only installs if signed with the same key. |
