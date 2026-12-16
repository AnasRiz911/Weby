---
title: Crash reports
permalink: /crash-reports/
---

# Crash reports

## For users
If Weby crashes, it saves a short report on your device and shows a notification. The next time you open Weby it shows the report and lets you **Email** it to the developer, open a pre-filled **GitHub** issue, **Copy** it, or **Discard** it. **Nothing is sent unless you choose.**

A report contains only: Weby version, device make and model, Android version, whether this device was the SIM phone or a remote and how it was connected, and the technical stack trace (class and method names). It never contains your messages, contacts, call history, phone numbers or the text of error messages.

## For the developer
- Reports arrive by email at anasrizz@proton.me or as GitHub issues with the `crash` label.
- Release builds are shrunk by R8, so stack traces are obfuscated. Each release publishes a `mapping-vX.Y.Z.txt` file next to the APK. Decode a trace with the matching file:
  ```bash
  retrace mapping-v0.4.0.txt trace.txt      # retrace is part of the Android SDK command-line tools (cmdline-tools/latest/bin)
  ```
- The report header shows the version and build, so pick the mapping file for that version.
