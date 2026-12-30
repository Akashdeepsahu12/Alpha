# Security

> Local source review on 2026-12-28 for Alpha 2.2.0 (code 7) and pending branch changes. Firebase plan, rules deployment, App Check enforcement and registered signing keys were not inspected remotely.
> Related: [ARCHITECTURE.md](ARCHITECTURE.md) (data model, pairing), [TASKS.md](TASKS.md) (open fixes), [EVALS.md](EVALS.md) (the tests that guard this).

## 1. Principles

1. **Health access is read-only.** There is no `WRITE_*` health permission and there never will be (ADR-002 in [MEMORY.md](MEMORY.md)).
2. **Each metric should respect its own switch.** Defaults enable steps, workouts and calories. Heart rate and SpO₂ default off. See §4 for exceptions.
3. **Keep raw health samples local.** Alpha reads daily totals and averages for sync. Profiles and diagnostics also leave the phone.
4. **A client can only do what the rules allow.** The Firestore rules are the real security boundary, because the app runs on a phone the user controls.
5. **Keep secrets out of Git.** Signing material, live Firebase configuration and service accounts belong outside version control.

## 2. What data exists and where

| Data | Where it lives | Who can read it |
| :-- | :-- | :-- |
| Raw heart rate and SpO₂ samples, sensor readings | Health Connect and local device storage including Room | No raw sample upload in `SyncRepositoryImpl`. Alpha requests no GPS access. |
| Daily steps, estimated active minutes, total calories and average heart rate and SpO₂ | Room and `couples/{id}/daily/{uid}_{date}` | Linked members. The client filters fields before upload. See §4 for exceptions. |
| Legacy daily view | `users/{uid}/sharedView/{date}` | Owner or partner. The current uploader targets the couple's daily documents. The deletion path still checks this collection. |
| Profile, birthday, partner pointers, sharing preferences, diagnostics and FCM token | `users/{uid}` | Owner and reciprocal partner. Access covers the entire document. |
| Couple record with members, names, birthdays and sync diagnostics | `couples/{id}` | Members, including former partners still listed after direct unlink. |
| Challenges, nudges, milestones | `couples/{id}/…` | Linked members only |
| Invite code | `invites/{code}` | A signed-in user can fetch an exact code. A creator can also query their own invites. |
| Sign-in | Google or anonymous Firebase Auth. Guest mode can fall back to a local session. | Firebase for authenticated sessions. A local demo does not establish a Firebase identity. |
| Usage, crash and performance data | `CoupleFitApplication` enables Firebase Analytics including `app_open_init` and version name. It disables Crashlytics collection in debug builds. The app also includes Firebase Performance. | Firebase project operators with the relevant access |
| Update check (release builds) | One anonymous GET per launch to `api.github.com` for the latest release, and the APK download from `github.com` after the user holds to update. The request carries only `Alpha-Android/<version>` as its User-Agent: no account, no health data. | GitHub sees the phone's IP address and the app version |
| Downloaded update | `cacheDir/updates/alpha-update.apk`, private to the app, deleted on the next launch | Alpha, and the system installer through a read-only FileProvider grant |

No advertising, no third-party analytics SDK other than Firebase's, and no location permission.

## 3. Firestore rules (`firestore.rules`)

The repository documents Spark as the baseline. `CoupleLinkManager` tries the server callable unless it has already detected missing functions. The direct Firestore fallback batches related pairing writes. Rules use `getAfter` and `existsAfter` to check related records. A control inside a callable applies only to calls reaching that function.

| Path | Read | Write |
| :-- | :-- | :-- |
| `users/{uid}` | Owner or reciprocal partner through a linked couple | Owners may clear their pointers or set pointers backed by couple membership. A non-null partner requires a linked couple. `redeemerLinksCreator` permits a limited profile update during redemption. `partnerClearsLink` permits clearing a pointer back to the caller. An owner may delete their profile. |
| `users/{uid}/sharedView/{date}` | Owner or partner | Owner only. `steps` must be a number from 0 to under 250,000. |
| `invites/{code}` | `get`: any signed-in user. `list`: only your own invites. | Create: a 6-digit code (`^[1-9][0-9]{5}$`), status `PENDING`, expiry within 25 h, and a matching couple created in the same write. Update: redeem a pending, unexpired invite you did not create (only together with the LINKED couple), or retire your own pending invite. Delete: creator. |
| `couples/{id}` | Members in any state | An unpaired creator opens an `INVITING` couple with only themselves. A redeemer can join through a pending invite. Members can merge metadata, including after unlink while still listed. Either member can close a link. Only the creator cancels an invitation. Clients cannot delete the couple. |
| `couples/{id}/daily/{uid}_{date}` | Linked members | A linked member writes documents with their UID prefix. If present, `userId` must match and steps must be between 0 and 249,999 for integer counts. Updates cannot change `notifiedMilestones`. Owners can delete their documents after unlink. |
| `couples/{id}/challenges/{id}` | Linked members | Create by a linked member: status `ACTIVE`, type one of `STEPS_RACE`, `TOTAL_STEPS`, `ACTIVE_MINUTES_STREAK`, goal from 1 to 10,000,000, no winner. **Update: never.** Delete by the creator. |
| `couples/{id}/milestones/{id}` | Linked members | **Never** (server only) |
| `couples/{id}/nudges/{id}` | Linked members | Create: sender is you, recipient is the other member, status `PENDING`, message at most 280 characters. The recipient may only change `PENDING` to `SEEN`. Sender may delete. |
| `rateLimits/{key}` and everything else | No | No (denied by default; only the Admin SDK in Cloud Functions touches it) |

Consequences to remember:

- A couple has at most 2 members and can never be deleted by a client.
- Any signed-in user can look up an individual code. Only creators can list their own invites (`SPK-01` in §9).
- `unpaired` checks for an absent partner pointer. Do not infer a database-wide single-couple guarantee from this profile check. Verify both pointers and couple state together.
- Challenge progress and winners are computed from both people's daily documents, never written by a client.

**Changing the rules.** Edit `firestore.rules` and the Kotlin transaction in `CoupleLinkManager` together, then run `SecurityContractTest` (app) and `npm run test:rules` (functions, under the Firestore emulator). Deploy with the Firebase CLI. Rules do nothing until deployed.

## 4. Authentication and sessions

- Google sign-in uses Credential Manager. `FirebaseAuthManager` reads `default_web_client_id` and falls back to `DEFAULT_WEB_CLIENT_ID`. Firebase Auth exchanges the resulting Google token.
- Start as guest attempts anonymous Firebase authentication. If that fails, `signInAsGuestOrDemo` provides a local fallback. The guest dashboard can contain seeded sample data.
- Sign-out clears `couplefit_session_cache` and signs out of Firebase. It leaves Room and DataStore, including installation-wide sharing choices, in place. Check consent again when switching accounts.
- Direct unlink clears the current profile pointers and conditionally clears the partner's pointers and closes the couple. It leaves members on the couple record. Removing cached link fields does not purge past partner data from Room (`PAIR-BH-06`).
- **App Check** with the Play Integrity provider is registered at startup. Whether enforcement is switched on in the Firebase console is not recorded in this repository. Check the console before relying on it.

### Sharing and deletion gaps

| Observed behavior | Required correction |
| :-- | :-- |
| `HealthConnectViewModel` sends `effectiveSteps` and `stepSource` through `mirrorSyncDiagnosticsToFirestore` even when step sharing is off. These maps land in the profile and couple documents. | Remove the values from both destinations, including previously merged keys. Verify a disabled metric cannot appear in diagnostics. |
| The dashboard's **Step Sharing Paused** action now uses the individual step toggle. | Verify that resuming steps leaves the other four choices unchanged, especially heart rate and SpO₂. |
| `SyncRepositoryImpl` sends calories when either Calories or Workouts is on. `PrivacyTransparencyScreen` reports only the Calories flag. | Make the visible consent and the actual upload and historical deletion rules agree. |
| `revokeSharedMetric` attempts to delete past fields. Failure is logged without a durable retry. Older cached partner values may remain. | Retry until confirmed and reconcile the displayed history (`SHARE-BH-02`, `SHARE-BH-03`). |
| `CoupleLinkManager.deleteUserDataDirect` attempts cleanup only in the current couple. It catches daily, nudge and unlink failures and continues to profile deletion. `AuthViewModel` can then announce complete erasure. | Keep recovery information until cleanup is confirmed. Report partial results. Test failed cleanup, previous couples and local data separately. |

The optional `deleteUserData` function queries daily and nudge documents across couples and recursively deletes the profile. Neither path deletes the Firebase Auth identity or clears the local Room database. Signing out cannot certify erasure.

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
| `health.READ_HEALTH_DATA_IN_BACKGROUND` | Background reads | Declared in the manifest, absent from `HealthConnectManager.permissions`. Scheduling a worker does not grant access. |
| `REQUEST_INSTALL_PACKAGES` | The in-app updater hands a downloaded, signature-checked Alpha APK to the system installer (§7). Android still asks the user to allow installs from Alpha, then shows its own install confirmation. Google Play restricts this permission; Alpha is distributed outside Play. | Needed while Alpha updates itself |
| `REQUEST_IGNORE_BATTERY_OPTIMIZATIONS` | Settings and `HealthSyncIntentHelper` launch the exemption request for background sync. | Used. Review before changing distribution (`MAN-PERM-01`). |
| Samsung Health package visibility | `HealthSyncIntentHelper` detects and opens the phone feeder app through `com.sec.android.app.shealth`. | Keep the phone query. No Samsung SDK is needed. |

No camera permission is requested: QR scanning uses Google Code Scanner, and the torch pulse uses the camera flash feature without the `CAMERA` permission. No location permission.

**Exposed components.** `MainActivity` (launcher, an App Link for `https://couplefit.app/invite`, and the `couplefit://invite` scheme), `PrivacyPolicyActivity` (required by Health Connect for the rationale and permission-usage screens), the widget receiver, and `PairingApduService` (NFC, protected by `BIND_NFC_SERVICE`). The FCM service is not exported. Invite links only prefill the code field; they never pair on their own.

## 6. Pairing security

- **Capability code.** A 6-digit code is a short-lived capability: valid for 24 hours, single use, replaced when a new one is made.
- **Validation.** `InviteCodes.parse` handles links, QR and gallery payloads. `NfcInvite.parseCodeResponse` checks for six ASCII digits and a success status. `AuthViewModel.redeemCode` normalizes manual entry separately.
- **Confirmation depends on entry.** Deep links prefill and require a tap. The NFC reader calls `redeemFromNfc` directly during Tap to pair. The celebration follows link confirmation.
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

The table records historical fingerprints. Compare both SHA-1 and SHA-256 against the actual signing report and Firebase registration for the build in question.

| What you see | Meaning | Fix |
| :-- | :-- | :-- |
| "Google couldn't finish signing you in…", `GetCredentialCancellationException: [16] Account reauth failed.` | Possible signing key mismatch | Check the signing report, account state and Firebase registration |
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
| `SPK-01` / `PAIR-SEC-01` | Direct invite reads and redemption lack a per-user attempt limit. | Unwanted pairing could expose shared health records. | Documented risk on Spark. An enforced server limit requires restricting direct access in the rules and migrating clients, in addition to deploying the callable. |
| R-02 | A partner can read the other's profile document, including the FCM push token | Low | Accepted. Tokens are not usable without the server key. |
| R-03 | A modified client can write false daily totals. Only `steps` is range-checked. Challenges score from those totals. | Low (couples, not strangers) | Accepted. A cheater cheats their partner. |
| R-04 | Nudge spam on Spark: no cooldown (messages are limited to 280 characters). The functions path has a per-sender cooldown. | Low | Accepted. Unlink is always available. |
| R-05 | The `couplefit://invite` scheme can be claimed by another app, and App Link verification depends on `assetlinks.json` hosted at `couplefit.app`, which is not in this repository | Low. A link only prefills, and the user must confirm. | Accepted. Verify the domain setup before relying on App Links. |
| R-06 | An NFC reader within centimetres can read the code while the invite screen is open | Low | Accepted. Short-lived, single-use code; unlock required. |
| R-07 | `allowBackup` is true. Both backup XML files include the entire shared preferences domain, including session and SDK preferences. The newer rules define cloud backup but omit a device-transfer policy. | Restored partner identity may outlive a session. | Open `BACKUP-01`. Verify cloud and device-transfer behavior separately. |
| R-08 | Six Health Connect read types lack consumers. The background read permission is declared but missing from the runtime request. | Broader consent prompts and unreliable background reads. | Open `HC-PERM-01`. Review battery exemption separately under `MAN-PERM-01`. |
| R-09 | Ex-partner data stays in Room after unlink | Medium (privacy) | Open: `PAIR-BH-06` |
| R-10 | A revoked metric is not retried if the revoke fails, and past days are not reconciled on the partner's phone | Medium (privacy) | Open: `SHARE-BH-03`, `SHARE-BH-02` |
| R-11 | Diagnostic logs can contain sensitive information, including values embedded in exception messages. | Debug output may be captured in support reports. | Keep emails, invite codes, push tokens and metrics out of logs. Check release output separately. |
| R-12 | App Check enforcement status unknown | Unknown | Verify in the Firebase console |
| R-13 | The release key is a single point of failure | High if lost, but never a leak | Back it up (§7) |
| R-14 | Credential Manager, `googleid` and Firebase BoM need a compatibility review before upgrades. | Dependency drift | Track with `DEP-AUTH-01`. |
| R-15 | A source-text contract test can verify exported handler names while missing runtime failures. | False assurance about deployment and access checks. | Check the TypeScript entry point configured by `firebase.json`, compile it and run emulator tests. |
| R-16 | The installer intent is an implicit `ACTION_VIEW` with a read-only grant, so whichever app resolves it could read the APK (which is public anyway). The file is not re-verified at install time, but it sits in app-private storage, so swapping it needs root. | Low | Accepted. Android's installer re-checks the signature. |
| R-17 | Sync diagnostics and the Workouts switch can share additional metrics (§4). | High privacy impact. | Verify all consent paths against actual writes and old values. |
| R-18 | Data deletion reports completion despite partial cleanup (§4). | High impact for users relying on erasure. | Verify local, Firestore and Auth outcomes independently. |

## 10. AI-specific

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
