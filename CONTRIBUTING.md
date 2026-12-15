# Contributing

Thanks for helping improve Weby.

1. Open an [issue](https://github.com/AnasRiz911/Weby/issues/new/choose) first for anything bigger than a small fix.
2. Fork, create a branch, make your change, and run `./gradlew testDebugUnitTest assembleDebug`.
3. Add a line under **Unreleased** in `CHANGELOG.md`.
4. Open a pull request. CI must pass.

Code layout: `core/` (state, crypto, storage), `net/` (encrypted link, host server, discovery, remote client), `phone/` (calls, SMS, receivers), `service/` (foreground service, notifications), `update/` (release checker and installer), `ui/` (Compose screens).

Never include phone numbers, message contents, keystores or tokens in issues, commits or pull requests. See [docs/releasing.md](docs/releasing.md) for how releases are published.
