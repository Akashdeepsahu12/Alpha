# Alpha — Release v2.0.2

**Release Tag:** `v2.0.2`
**Version Code:** `4`
**Version Name:** `2.0.2`
**Release Date:** December 2, 2026
**Min SDK:** 29 (Android 10) · **Target SDK:** 35 (Android 15)

## Download

| | |
| :-- | :-- |
| **File** | [`release/Alpha-v2.0.2.apk`](../release/Alpha-v2.0.2.apk) (R8 minified, resource-shrunk) |
| **Size** | 37,754,369 bytes (36 MB) |
| **SHA-256** | `82527d6821e1c2fe50a5f3134401f7ec1d1c0da58589ecfaa0e745bffb2c0dd3` |
| **Signing certificate SHA-1** | `A1:0D:A0:9C:A4:94:C1:1A:77:C9:B1:9C:F0:DC:0B:3D:41:40:5F:C0` |

## Upgrading from v2.0.1: uninstall first

v2.0.1 was signed with a development machine's debug key. v2.0.2 is the first build signed with Alpha's own release key, and Android will not update an app across signing keys. Uninstall v2.0.1, install v2.0.2, then sign in again. Later releases signed with the same key will update in place.

## What's fixed

- **Google sign-in works again** (`AUTH-SHA-01`). Google refused to sign in builds whose signing key wasn't registered for the app, which affected v2.0.1 after the development key changed on November 19. Every key that signs Alpha is now registered.
- **Releases no longer depend on the build machine** (`AUTH-SHA-02`). Release builds are signed with a dedicated key kept outside the repository, so a new or rebuilt development machine can't silently break sign-in again.
- **A clear message when Google refuses sign-in** (`AUTH-SHA-03`). Instead of "[16] Account reauth failed.", the sign-in screen says Google couldn't finish signing you in and offers guest mode. Backing out of the account picker is still treated as a cancel.

## Verification

- On emulator-5554, this exact APK was installed fresh, and "Continue with Google" → account picker → signed in to the Today dashboard.
- `testDebugUnitTest` 234/234; `compileDebugAndroidTestKotlin` green.
- `apksigner` confirms the release key; `aapt2` confirms `versionCode 4`, `versionName 2.0.2`.
- **Not verified**: a physical phone.

Details: [GOOGLE_SIGN_IN.md](GOOGLE_SIGN_IN.md) · [Fixinglist.md](Fixinglist.md) section "Google sign-in".
