---
title: Signing key
permalink: /signing/
---

# Signing key

Android installs an update only if it is signed with the **same key** as the installed app, so all releases must use one key forever.

Add these repository secrets (*Settings → Secrets and variables → Actions*):

| Secret | Value |
|---|---|
| `WEBY_KEYSTORE_BASE64` | the keystore file, base64-encoded (`base64 -w0 weby-release.jks`) |
| `WEBY_KEYSTORE_PASSWORD` | keystore password |
| `WEBY_KEY_ALIAS` | key alias (`weby`) |
| `WEBY_KEY_PASSWORD` | key password |

Keep a backup of the keystore and its passwords in a password manager. **Never commit them.** If the key is lost, users must uninstall and reinstall to get new versions.
