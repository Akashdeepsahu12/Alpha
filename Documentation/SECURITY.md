# Security

> Trust model, rules, permissions, signing and known risks for Alpha. Verified against the code on 2026-12-04 (HEAD `f438170`, v2.0.3).
> Related: [ARCHITECTURE.md](ARCHITECTURE.md) (data model, pairing), [TASKS.md](TASKS.md) (open fixes), [EVALS.md](EVALS.md) (the tests that guard this).

## 1. Principles

1. **Health access is read-only.** There is no `WRITE_*` health permission and there never will be (ADR-002 in [MEMORY.md](MEMORY.md)).
2. **The user decides what the partner sees.** Steps, workouts and calories are shared by default. Heart rate and SpO₂ are off until switched on. Turning a metric off also removes its past values.
3. **Only daily totals leave the phone.** Raw samples, GPS routes and sensor events stay in the local database.
4. **A client can only do what the rules allow.** The Firestore rules are the real security boundary, because the app runs on a phone the user controls.
5. **Nothing secret is in the repository.** Signing keys, passwords and the live Firebase config are outside Git.

## 2. What data exists and where

| Data | Where it lives | Who can read it |
| :-- | :-- | :-- |
| Raw health samples, GPS, sensor events | Health Connect and the phone only | Nobody else |
| Daily totals (steps, active minutes, calories, heart rate, SpO₂) | Room on the phone, and `couples/{id}/daily/{uid}_{date}` in Firestore | You, and your linked partner. Heart rate and SpO₂ only if you share them. |
| Privacy-filtered daily view | `users/{uid}/sharedView/{date}` | You and your partner |
| Profile (name, birthday, partner and couple pointers, push token) | `users/{uid}` | You and your partner |
| Couple record (members, names, birthdays, sync diagnostics) | `couples/{id}` | Members only |
| Challenges, nudges, milestones | `couples/{id}/…` | Linked members only |
| Invite code | `invites/{code}` | Anyone signed in who knows the exact code. Nobody can list codes. |
| Sign-in | Firebase Auth (Google or guest) | Firebase |
| Crash and performance data | Crashlytics (collection is off in debug builds) and Firebase Performance | The owner |
| Update check (release builds) | One anonymous GET per launch to `api.github.com` for the latest release, and the APK download from `github.com` after the user holds to update. The request carries only `Alpha-Android/<version>` as its User-Agent: no account, no health data. | GitHub sees the phone's IP address and the app version |
| Downloaded update | `cacheDir/updates/alpha-update.apk`, private to the app, deleted on the next launch | Alpha, and the system installer through a read-only FileProvider grant |

No advertising, no third-party analytics SDK other than Firebase's, and no location permission.

## 3. Firestore rules (`firestore.rules`)

The rules assume the Spark plan, where no function runs. Pairing is therefore done in the app inside one transaction, and each write is valid only together with the others (`getAfter` and `existsAfter`).

| Path | Read | Write |
| :-- | :-- | :-- |
| `users/{uid}` | Owner, or a partner whose profile points back at you through a LINKED couple | Owner may write; link fields (`coupleId`, `partnerId`, `status`) may only be set to values the couple backs after the write. A redeemer may point the invite creator at themselves, and a partner may clear their own pointer on unlink. Owner may delete. |
| `users/{uid}/sharedView/{date}` | Owner or partner | Owner only. `steps` must be a number from 0 to under 250,000. |
| `invites/{code}` | `get`: any signed-in user. `list`: only your own invites. | Create: a 6-digit code (`^[1-9][0-9]{5}$`), status `PENDING`, expiry within 25 h, and a matching couple created in the same write. Update: redeem a pending, unexpired invite you did not create (only together with the LINKED couple), or retire your own pending invite. Delete: creator. |
| `couples/{id}` | Members | Create: exactly `[me]`, status `INVITING`, and only if you are unpaired. Update: members merge display metadata (names, birthdays, sync diagnostics); the redeemer joins `[creator]` to `[creator, me]` and `INVITING` to `LINKED` (only if unpaired); either member unlinks; the creator cancels an unredeemed couple. **Delete: never.** |
| `couples/{id}/daily/{uid}_{date}` | Linked members | Linked member writes only their own document (id must start with their uid). `notifiedMilestones` cannot be reset. Owner may always delete their own. |
| `couples/{id}/challenges/{id}` | Linked members | Create by a linked member: status `ACTIVE`, type one of `STEPS_RACE`, `TOTAL_STEPS`, `ACTIVE_MINUTES_STREAK`, goal from 1 to 10,000,000, no winner. **Update: never.** Delete by the creator. |
| `couples/{id}/milestones/{id}` | Linked members | **Never** (server only) |
| `couples/{id}/nudges/{id}` | Linked members | Create: sender is you, recipient is the other member, status `PENDING`, message at most 280 characters. The recipient may only change `PENDING` to `SEEN`. Sender may delete. |
| `rateLimits/{key}` and everything else | No | No (denied by default; only the Admin SDK in Cloud Functions touches it) |

Consequences to remember:

- A couple has at most 2 members and can never be deleted by a client.
- A stranger cannot list invite codes, but any signed-in user can try a code (see `SPK-01` in §8).
- A second pairing is impossible while either person is already paired.
- Challenge progress and winners are computed from both people's daily documents, never written by a client.

**Changing the rules.** Edit `firestore.rules` and the Kotlin transaction in `CoupleLinkManager` together, then run `SecurityContractTest` (app) and `npm run test:rules` (functions, under the Firestore emulator). Deploy with the Firebase CLI. Rules do nothing until deployed.

## 4. Authentication and sessions

- Google sign-in uses Credential Manager and the web client ID `574898513514-3p2kef3mqbr6qmcgefb4dfmtfsd8ce0o.apps.googleusercontent.com` (a public identifier, not a secret). The token is exchanged with Firebase Auth.
- A guest/demo mode exists for trying the app without an account.
- Sign-out clears the whole `couplefit_session_cache` file and signs out of Firebase. Clearing the couple link removes the cached couple id, partner id, partner name and partner birthday. Unlinking does **not** yet purge the ex-partner's cached data from Room (`PAIR-BH-06`).
- **App Check** with the Play Integrity provider is registered at startup. Whether enforcement is switched on in the Firebase console is not recorded in this repository. Check the console before relying on it.

## 5. Permissions

From `app/src/main/AndroidManifest.xml`:

| Permission | Purpose | Status |
| :-- | :-- | :-- |
| `INTERNET`, `ACCESS_NETWORK_STATE` | Sync and connectivity banner | Needed |
| `POST_NOTIFICATIONS` | Nudge and milestone notifications | Needed |
| `VIBRATE` | Heartbeat haptic | Needed |
| `ACTIVITY_RECOGNITION` | Step-counter fallback | Needed |
| `NFC` (feature optional) | Tap-to-pair | Needed |
| `health.READ_STEPS`, `READ_HEART_RATE`, `READ_TOTAL_CALORIES_BURNED`, `READ_OXYGEN_SATURATION` | The four metrics the app reads | Needed |
| `health.READ_ACTIVE_CALORIES_BURNED`, `READ_DISTANCE`, `READ_EXERCISE`, `READ_POWER`, `READ_SPEED`, `READ_SLEEP` | Requested but never read | **Remove or use** (`HC-PERM-01`) |
| `health.READ_HEALTH_DATA_IN_BACKGROUND` | Background sync | Needed |
| `REQUEST_INSTALL_PACKAGES` | The in-app updater hands a downloaded, signature-checked Alpha APK to the system installer (§7). Android still asks the user to allow installs from Alpha, then shows its own install confirmation. Google Play restricts this permission; Alpha is distributed outside Play. | Needed while Alpha updates itself |
| `REQUEST_IGNORE_BATTERY_OPTIMIZATIONS` | No code requests it. Play restricts it. | **Remove** (`MAN-PERM-01`) |
| `com.samsung…WRITE_USE_APP_FEATURE_SURVEY` | Left from the removed Samsung integration | **Remove** (`MAN-PERM-01`) |

No camera permission is requested: QR scanning uses Google Code Scanner, and the torch pulse uses the camera flash feature without the `CAMERA` permission. No location permission.

**Exposed components.** `MainActivity` (launcher, an App Link for `https://couplefit.app/invite`, and the `couplefit://invite` scheme), `PrivacyPolicyActivity` (required by Health Connect for the rationale and permission-usage screens), the widget receiver, and `PairingApduService` (NFC, protected by `BIND_NFC_SERVICE`). The FCM service is not exported. Invite links only prefill the code field; they never pair on their own.

## 6. Pairing security

- **Capability code.** A 6-digit code is a short-lived capability: valid for 24 hours, single use, replaced when a new one is made.
- **Strict parsing.** `InviteCodes.parse` accepts only the documented forms, and every input path uses it.
- **Confirm before pairing.** A deep link prefills; the user taps to pair. The success animation and torch fire only after Firestore confirms the link.
- **NFC.** The inviter's phone answers only while the invite screen is started and the device is unlocked (`requireDeviceUnlock`). An attacker within NFC range while that screen is open can read the code, which is why the code is short-lived and single-use.
- **QR sharing.** The QR image is written to `cache/shared/` and exposed only through the app's FileProvider, which serves that folder and `cache/updates/` (the update APK) and nothing else.
- **Server limiter** (functions only): `redeemInvite` allows 10 attempts per hour per user (`rateLimits/redeem_{uid}`). The Spark path has none (`SPK-01`).

## 7. Signing, release and secrets

- Release builds are signed with Alpha's own key, `~/.couplefit/couplefit-release.jks` (alias `couplefit`), outside the repository. `app/build.gradle.kts` reads `keystore.properties` (gitignored) from the repo root. Without it, `assembleRelease` makes an **unsigned** APK. It never falls back to a debug key.
- **Back up `couplefit-release.jks` and `keystore.properties` together** in a password manager or encrypted storage. If the key is lost, installed copies can never be updated.
- Release certificate SHA-1: `A1:0D:A0:9C:A4:94:C1:1A:77:C9:B1:9C:F0:DC:0B:3D:41:40:5F:C0`. Check any APK with `apksigner verify --print-certs`.
- If Alpha is ever published on Google Play with Play App Signing, also register Play's app-signing key SHA-1 (Play Console, App integrity).
- Never commit: `keystore.properties`, `*.jks`, `app/google-services.json` (the live config), service-account files, `.env` files. CI uses the placeholder `.github/ci/google-services.placeholder.json`, or the `GOOGLE_SERVICES_JSON` secret if set.
- Before pushing, scan the diff for keys and tokens. `AUTH-SHA-04` and `CI-SECRET-01` in [TASKS.md](TASKS.md) cover making CI release builds signed and working.

**In-app updates** (`data/update`, release builds only):

- **The signing certificate is the gate.** A downloaded APK installs only if `PackageManager.getPackageArchiveInfo` shows package `com.couplefit`, a `versionCode` above the running build, and exactly the installed app's signing certificates (SHA-256 of `apkContentsSigners`, compared as sets; an empty set fails). Anything else is deleted and the user sees "wasn't a genuine Alpha update". The system installer checks the signature again.
- **The rest only narrows the input.** The release must not be a draft or pre-release. The APK URL must parse as `https://github.com/Akashdeepsahu12/Alpha/releases/download/…`, with no port, user info, query, fragment, `..`, `%` or `//`. The download is capped at the announced size and 200 MB, and the release JSON at 1 MB. GitHub's `sha256` digest, when present, is a corruption check, not a trust anchor: whoever can edit the release can edit the digest.
- **Who can push an update:** only someone holding the release key. Control of the GitHub repository alone can offer a download, but no APK that would install.
- **Mandatory updates.** Remote Config `update_min_version_code` can only hide "Remind me later". It cannot install anything, and the release notes link stays available as a way out.
- **Key rotation.** The check compares the current signer set, not `signingCertificateHistory`. A rotated key (APK signature scheme v3 lineage) would be refused, a safe failure. Make the check lineage-aware before rotating the key.

## 8. Google sign-in runbook

**How it works.** Google issues an ID token only if the app's package name (`com.couplefit`) **plus the signing certificate's SHA-1** match an Android OAuth client in Firebase project `couplefit-6053a`. The web client ID alone is not enough. So **every key that signs an APK must be registered**.

Firebase app: `1:574898513514:android:db6b25bf40f04594138c13`.

| Key | Used for | SHA-1 |
| :-- | :-- | :-- |
| Release key (`~/.couplefit/couplefit-release.jks`) | `assembleRelease`, v2.0.2 and later | `A1:0D:A0:9C:A4:94:C1:1A:77:C9:B1:9C:F0:DC:0B:3D:41:40:5F:C0` |
| Dev PC debug key (`~/.android/debug.keystore`, created 2026-11-19) | Debug builds and the v2.0.1 APK | `20:8A:B7:7F:5C:88:42:1D:7F:B4:75:0B:CA:C1:01:6C:10:28:A7:50` |
| Previous debug key (replaced 2026-11-19) | Old builds only | `45:FD:02:52:07:62:8D:F0:14:F5:DC:F2:87:FE:17:67:2E:38:8D:7E` |

Each key's SHA-256 is registered too. Fingerprints are public (they are inside every APK).

| What you see | Meaning | Fix |
| :-- | :-- | :-- |
| "Google couldn't finish signing you in…", `GetCredentialCancellationException: [16] Account reauth failed.` | The signing key is not registered | Register it (below) |
| `[28444] Developer console is not set up correctly` | Package, SHA-1 or web client ID mismatch | Same, and check `applicationId` is `com.couplefit` |
| `[16] Cancelled by user.` | The user backed out | Nothing to fix (but see `AUTH-UX-01`) |
| "No Google credentials available on this device" | No Google account on the device or emulator | Add one in Settings, Accounts |

Registering a new key (new PC, regenerated keystore, new release key):

```powershell
# 1. Get the fingerprint of the key that signs the build
.\gradlew.bat signingReport

# 2. Register the SHA-1 and SHA-256 (hex, no colons); repeat for each hash
npx firebase-tools@13.35.1 apps:android:sha:create 1:574898513514:android:db6b25bf40f04594138c13 <hash> --project couplefit-6053a

# 3. Check, then refresh the local (gitignored) config so it lists the new Android OAuth client
npx firebase-tools@13.35.1 apps:android:sha:list 1:574898513514:android:db6b25bf40f04594138c13 --project couplefit-6053a
npx firebase-tools@13.35.1 apps:sdkconfig ANDROID 1:574898513514:android:db6b25bf40f04594138c13 --project couplefit-6053a --out app/google-services.json
```

## 9. Threats and residual risks

| ID | Risk | Likelihood and impact | Status |
| :-- | :-- | :-- | :-- |
| `SPK-01` / `PAIR-SEC-01` | A signed-in attacker can try 6-digit codes one lookup at a time during their 24 h life (about 900,000 codes, no per-user limit on the Spark path). A hit would pair the attacker with the inviter. | Medium likelihood against a determined attacker, high impact. Mitigations: 24 h life, single use, the inviter sees who joined, one-tap unlink. | **Accepted on Spark.** Close by moving to Blaze and deploying `functions/`. |
| R-02 | A partner can read the other's profile document, including the FCM push token | Low | Accepted. Tokens are not usable without the server key. |
| R-03 | A modified client can write false daily totals. Only `steps` is range-checked. Challenges score from those totals. | Low (couples, not strangers) | Accepted. A cheater cheats their partner. |
| R-04 | Nudge spam on Spark: no cooldown (messages are limited to 280 characters). The functions path has a per-sender cooldown. | Low | Accepted. Unlink is always available. |
| R-05 | The `couplefit://invite` scheme can be claimed by another app, and App Link verification depends on `assetlinks.json` hosted at `couplefit.app`, which is not in this repository | Low. A link only prefills, and the user must confirm. | Accepted. Verify the domain setup before relying on App Links. |
| R-06 | An NFC reader within centimetres can read the code while the invite screen is open | Low | Accepted. Short-lived, single-use code; unlock required. |
| R-07 | `allowBackup="true"` with rules that include the whole `sharedpref` domain, so the cached couple and partner identity and SDK preference files are backed up (Room and DataStore are not) | Low to medium (privacy) | Open: `BACKUP-01` |
| R-08 | Unused permissions (Samsung, battery exemption, six health types) | Low, but they widen what must be justified in review | Open: `MAN-PERM-01`, `HC-PERM-01` |
| R-09 | Ex-partner data stays in Room after unlink | Medium (privacy) | Open: `PAIR-BH-06` |
| R-10 | A revoked metric is not retried if the revoke fails, and past days are not reconciled on the partner's phone | Medium (privacy) | Open: `SHARE-BH-03`, `SHARE-BH-02` |
| R-11 | Debug logs include the signed-in email and the invite path | Low (debug builds only) | Open: `AUTH-LOG-01`, `PAIR-LOG-01` |
| R-12 | App Check enforcement status unknown | Unknown | Verify in the Firebase console |
| R-13 | The release key is a single point of failure | High if lost, but never a leak | Back it up (§7) |
| R-14 | Dependencies behind current (Credential Manager, `googleid`, Firebase BoM) | Low | Open: `DEP-AUTH-01` |
| R-15 | A legacy copy of the functions in `firebase/functions/` is not deployed, but `SecurityContractTest` checks it instead of `functions/src/index.ts` | Medium (false assurance) | Open: `TEST-CONTRACT-01` |
| R-16 | The installer intent is an implicit `ACTION_VIEW` with a read-only grant, so whichever app resolves it could read the APK (which is public anyway). The file is not re-verified at install time, but it sits in app-private storage, so swapping it needs root. | Low | Accepted. Android's installer re-checks the signature. |

## 10. AI-specific considerations

Alpha has **no LLM or model call at runtime**. There is no prompt-injection surface, no model output rendered to users, and no model-held credentials. If an AI feature is ever added, add here: what data goes to the model, a provider data-handling note, output filtering, and tests for injection through partner-supplied text (names, nudge messages).

Development agents (Claude Code, Gemini, Cursor, Copilot) read this repository. They must never be given `keystore.properties`, the keystore, the live `google-services.json` or service-account files. See [PROMPTS.md](PROMPTS.md).

## 11. Reporting a vulnerability

Do not open a public issue with exploit details. Use GitHub's private vulnerability reporting on `Akashdeepsahu12/Alpha` (Security tab) if it is enabled, or contact the repository owner through their GitHub profile. Include the version, steps to reproduce and the impact. Expect an acknowledgement; there is no formal service level.

## 12. Review checklist for any change

- [ ] No new health write permission. No new permission without a use and an entry in §5.
- [ ] A new Firestore field or path has a matching rule, a rules test, and a row in §3.
- [ ] No secret, key or live config added. `git diff` scanned.
- [ ] A new exported component has a reason, and `android:permission` where one exists.
- [ ] Logs contain no email, invite code, token or health value.
- [ ] A suspend `catch` rethrows `CancellationException`.
- [ ] New data leaving the phone appears on the privacy screen and in §2.
- [ ] `testDebugUnitTest` passes, including `SecurityContractTest` and `Phase6PrivacyAndReadinessTest`.
