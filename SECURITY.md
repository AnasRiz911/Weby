# Security Policy

## Supported versions
Only the latest release receives security fixes. The app tells you when a new one is available (About → Updates).

## Reporting a vulnerability
Please **do not open a public issue**. Report privately using either:
- GitHub's [private vulnerability reporting](https://github.com/AnasRiz911/Weby/security/advisories/new), or
- Email **anasrizz@proton.me** with the subject `Weby security`.

Include the affected version, what you found and how to reproduce it. You will get an acknowledgement within 7 days, and a fix or a mitigation plan as soon as possible after. Please give a reasonable period to fix an issue before disclosing it.

## Security design in brief
- Pairing: one-time 8-digit code, valid for 2 minutes and 5 wrong attempts, stretched with PBKDF2-HMAC-SHA256 (100,000 rounds) and a fresh salt per attempt, used to deliver a random 256-bit session key.
- Transport: every frame is AES-256-GCM encrypted with a per-frame random nonce and a strictly increasing sequence number (replay protection).
- Storage: pairing keys are wrapped with a non-exportable Android Keystore key; cloud backup and device transfer are disabled.
- Updates: only from this repository's GitHub releases, verified by SHA-256 when GitHub provides it, and installed by Android only if signed with the same key as the installed app.
- Emergency numbers cannot be dialled remotely.
