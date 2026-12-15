---
title: Releasing a new version
permalink: /releasing/
---

# Releasing a new version

Releases are automatic. To publish a new build:

1. Edit `version.properties` and raise `VERSION_NAME` (for example `0.1.0` to `0.2.0`). The Android `versionCode` is derived from it: `MAJOR*10000 + MINOR*100 + PATCH`.
2. Add a section `## [0.2.0] - YYYY-MM-DD` to `CHANGELOG.md`. It becomes the release notes and the text in the in-app prompt.
3. Commit and push to `main`.

The **Release** workflow tests, builds and signs the APK, creates the GitHub Release `v0.2.0` with `Weby-v0.2.0.apk` and `SHA256SUMS.txt`. Every installed Weby checks GitHub Releases when opened and every ~6 hours, then prompts the user to update.

Rules: versions only go up (`0.2.0` is newer than `0.1.9`); every release must be signed with the same key ([signing](../signing/)), otherwise Android refuses to install it over the old one.

One-time repository setup: add the 4 signing secrets and set *Settings → Pages → Source* to *GitHub Actions*.
