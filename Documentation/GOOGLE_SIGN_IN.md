# Google Sign-In: signing keys and troubleshooting

How "Continue with Google" works in this app, which signing keys Google accepts, and what to do when sign-in breaks. Fix history: [`Fixinglist.md`](Fixinglist.md) section "Google sign-in" (`AUTH-SHA-01`…`03`).

## How it works

1. `FirebaseAuthManager.signInWithGoogle` asks Credential Manager for a Google ID token, using the **web client ID** `574898513514-3p2kef3mqbr6qmcgefb4dfmtfsd8ce0o.apps.googleusercontent.com` (`default_web_client_id`).
2. Google issues the token only if the calling app's **package name plus signing-certificate SHA-1** matches an Android OAuth client in Firebase project `couplefit-6053a`. The web client ID alone is not enough.
3. The token is exchanged with Firebase Auth (`signInWithCredential`).

So **every key that signs an APK must be registered in Firebase**. A build signed with an unregistered key cannot sign in, however correct the code is.

## Registered keys (Firebase app `1:574898513514:android:db6b25bf40f04594138c13`)

Fingerprints are public (they are inside every APK); passwords are not listed here.

| Key | Used for | SHA-1 |
| :--- | :--- | :--- |
| Release key, `~/.couplefit/couplefit-release.jks` (alias `couplefit`) | `assembleRelease`, v2.0.2 and later | `A1:0D:A0:9C:A4:94:C1:1A:77:C9:B1:9C:F0:DC:0B:3D:41:40:5F:C0` |
| Dev PC debug key, `~/.android/debug.keystore` (created 2026-11-19) | debug builds, and the v2.0.1 APK | `20:8A:B7:7F:5C:88:42:1D:7F:B4:75:0B:CA:C1:01:6C:10:28:A7:50` |
| Previous debug key (replaced 2026-11-19) | old builds only | `45:FD:02:52:07:62:8D:F0:14:F5:DC:F2:87:FE:17:67:2E:38:8D:7E` |

Each key's SHA-256 is registered too. List them with `firebase apps:android:sha:list` (below).

## Release signing

- `app/build.gradle.kts` reads the release key from **`keystore.properties`** in the repo root. That file is gitignored and holds `storeFile`, `storePassword`, `keyAlias` and `keyPassword`.
- With no `keystore.properties` (CI, a fresh clone), `assembleRelease` produces an **unsigned** `app-release-unsigned.apk`. It never falls back to a machine's debug key, which is what broke sign-in before.
- **Back up `~/.couplefit/couplefit-release.jks` and `keystore.properties` together** (password manager or encrypted storage). If the key is lost, installed copies can never be updated, and a new key has to be registered from scratch.
- Upgrade note: v2.0.1 was signed with the dev PC debug key, so anyone who installed it has to uninstall once before installing v2.0.2 ([release notes](RELEASE_NOTES_v2.0.2.md)). Later releases update in place.
- If the app is ever published on Google Play with Play App Signing, also register Play's **app signing key** SHA-1 (Play Console › App integrity). Play re-signs the APK users download.

## When sign-in breaks

| What you see | Meaning | Fix |
| :--- | :--- | :--- |
| "Google couldn't finish signing you in…". In logcat: `GetCredentialCancellationException: [16] Account reauth failed.` and `Auth: … not registered to use OAuth2.0` | The APK's signing key is not registered | Register it (below). Debug builds print the SHA-1 to register in the on-screen message. |
| `[28444] Developer console is not set up correctly` | Package, SHA-1 or web client ID mismatch | Same as above; check `applicationId` is `com.couplefit`. |
| `[16] Cancelled by user.` | The user backed out of the account picker | Nothing to fix. |
| "No Google credentials available on this device" | No Google account on the device or emulator | Add one in Settings › Accounts. |

Registering a new key (new PC, regenerated debug keystore, new release key):

```powershell
# 1. Get the fingerprint of the key that signs the build
./gradlew signingReport

# 2. Register SHA-1 and SHA-256 (hex, no colons); repeat for each hash
npx firebase-tools@13.35.1 apps:android:sha:create 1:574898513514:android:db6b25bf40f04594138c13 <hash> --project couplefit-6053a

# 3. Check, then refresh the local (gitignored) config so it lists the new Android OAuth client
npx firebase-tools@13.35.1 apps:android:sha:list 1:574898513514:android:db6b25bf40f04594138c13 --project couplefit-6053a
npx firebase-tools@13.35.1 apps:sdkconfig ANDROID 1:574898513514:android:db6b25bf40f04594138c13 --project couplefit-6053a --out app/google-services.json
```

New fingerprints were accepted within minutes on 2026-12-01; Google says changes can take up to a few hours.
