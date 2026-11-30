# Phase 81 — QR, Link & NFC Tap Partner Pairing (`PAIR-QR-01`, `PAIR-NFC-01`, `PAIR-FX-01`)

**Owner request (2026-11-24):** pairing is code-only today. Add four ways to pair:
- connect by scanning a QR code;
- share the QR as an image plus a link;
- upload a QR from the gallery;
- NFC tap when the phones are near.

On a successful NFC pair, blink the torch once on both phones and play a connection animation. When pairing fails, flash the screen red with an animation.

The NFC screen follows the Veri sensor screen ("Move camera closer to a sensor", Behance *Veri Health App*). Reference crops are in `.reanimate/nfc-sensor/ref/`. In every Veri reel that screen is static, so its **layout** is cloned and its motion reuses the existing Veri radar sweep.

**Status:** plan reviewed by code-architect, security-reviewer and a11y-architect. Their amendments are folded in below.

## 0. What already exists (reuse, do not rebuild)

| Need | Already in the code | Where |
|---|---|---|
| Redeem a 6-digit code (Functions or Spark in-app transaction) | `CoupleLinkManager.redeemInvite` | `data/remote/CoupleLinkManager.kt` |
| Invite link | `InviteResult.inviteUrl` = `https://couplefit.app/invite/{code}` | `CoupleLinkManager.createInvite*` |
| Open the app from a link | intent filters `https://couplefit.app/invite/*`, `couplefit://invite/*` → `MainActivity.handleDeepLink` | `AndroidManifest.xml`, `MainActivity.kt` |
| Inviter learns the partner joined | Firestore listeners → `handlePartnerLinked`; session collector in `init` | `ui/auth/AuthViewModel.kt` |
| Veri sensor dial (ticks, radar sweep, lime fill, white disc) | `SyncDial` | `ui/veri/VeriComponents.kt` |
| Veri phone outline with camera ping | `PhoneOutline` (private) | `ui/veri/CouplePulseGrid.kt` |
| Haptics | `CoupleFitHaptics.performCelebration / performThud / performSubtleTick` | `ui/theme/CoupleFitHaptics.kt` |

## 1. Decisions

1. **QR content = the existing invite link.** One payload serves the in-app scanner, gallery upload, the phone's own camera app (via the existing deep link) and a pasted link.
2. **Live scanning = Google Code Scanner** (`play-services-code-scanner:16.1.0`). No CAMERA permission and no CameraX; the viewfinder is Play services' UI, not Veri-styled.
3. **QR generation and gallery decoding = ZXing core 3.5.4.** It is pure Java, so it can be unit-tested on the JVM.
4. **NFC = Host Card Emulation + reader mode**, with explicit roles because one phone can't be card and reader at once. Android Beam is gone.
   - **Inviter:** the invite screen shows a code and acts as a card. `PairingApduService` answers `SELECT AID F0 43 4F 55 50 4C 45 46 49 54` with 6 ASCII digits + `90 00`. It does this only while the invite screen is started; otherwise it returns `6A 82`.
   - **Joiner:** taps *Tap phones* on the enter-code screen. Reader mode reads the code and redeems it. While the phones still touch, it sends a best-effort result APDU `80 10 00 00 01 {00 ok | 01 fail}`.
5. **Torch:** one 180 ms pulse, no permission, skipped when there is no flash or the camera is busy. It fires only on NFC pairings, on both phones, after Firestore confirms the link:
   - joiner: the redeem came from reader mode;
   - inviter: the code was served over NFC within the last 60 s.
6. **One feedback overlay for every pairing path:** `AuthUiState.pairingFeedback`, drawn once above everything in `MainActivity`.
   - Success: jade reveal and "Connected".
   - Failure: red double flash, then the existing `PairingErrorCard`.

## 2. Contracts (builders code against these exactly)

```kotlin
// ---- data/model/AuthModels.kt  (Build B adds)
sealed interface PairingFeedback {
    data class Success(val viaNfc: Boolean) : PairingFeedback
    data class Failure(val message: String) : PairingFeedback
}

// ---- data/pairing/InviteCodes.kt  (Build A)
object InviteCodes {
    /** Strict. Accepts only:
     *  - bare ^\d{6}$ (trimmed)
     *  - https://couplefit.app/invite/{6}[/]
     *  - couplefit://invite/{6}[/]
     *  - either of those two with ?code={6}
     *  Returns null for anything else, including free text that merely contains digits. */
    fun parse(raw: String?): String?
}

// ---- data/pairing/QrCodes.kt  (Build A, ZXing)
object QrCodes {
    fun encode(text: String, sizePx: Int): com.google.zxing.common.BitMatrix   // EC level M, margin 4 modules
    fun decode(argb: IntArray, width: Int, height: Int): String?               // QR only, TRY_HARDER, ALSO_INVERTED; null when none
    fun bitmap(text: String, sizePx: Int): android.graphics.Bitmap             // Ink 0xFF08080E on white
    /** ImageDecoder: reject header > 50 MP, setTargetSize longest side ≤ 1600, ALLOCATOR_SOFTWARE,
     *  Dispatchers.Default, catch Exception + OutOfMemoryError → null. */
    suspend fun decodeUri(context: android.content.Context, uri: android.net.Uri): String?
}

// ---- data/pairing/NfcInvite.kt  (Build A)
sealed interface NfcInviteEvent { data object Served : NfcInviteEvent; data class Result(val ok: Boolean) : NfcInviteEvent }
object NfcInvite {
    val AID: ByteArray                                           // F0 43 4F 55 50 4C 45 46 49 54
    fun selectApdu(): ByteArray                                  // 00 A4 04 00 0A <AID> 00
    fun resultApdu(ok: Boolean): ByteArray                       // 80 10 00 00 01 00|01
    fun parseCodeResponse(response: ByteArray): String?          // exactly 6 ASCII digits + 90 00, else null
    /** Pure HCE logic (no state): SELECT+code → code+9000 & Served; SELECT, no code → 6A82;
     *  result APDU → 9000 & Result; malformed/unknown → 6D00. Never throws. */
    fun respond(apdu: ByteArray, code: String?): Pair<ByteArray, NfcInviteEvent?>
    @Volatile var activeCode: String?                            // process state
    fun servedRecently(now: Long = System.currentTimeMillis()): Boolean   // Served within 60 s
    val events: kotlinx.coroutines.flow.SharedFlow<NfcInviteEvent>       // MutableSharedFlow(extraBufferCapacity = 4, DROP_OLDEST)
    /** respond(apdu, activeCode); on Served record time; emit Served, and emit Result only if servedRecently(). */
    fun handle(apdu: ByteArray): ByteArray
}

// ---- service/PairingApduService.kt  (Build A)
class PairingApduService : android.nfc.cardemulation.HostApduService()  // processCommandApdu = NfcInvite.handle(apdu); never logs the code

// ---- data/pairing/PairingDevice.kt  (Build A, platform helpers)
enum class NfcStatus { Unsupported, Off, Ready }
fun nfcStatus(context: Context): NfcStatus
fun shareInviteQr(context: Context, code: String, url: String)     // QrCodes.bitmap(url, 1024) → cache/shared/couplefit-invite.png → FileProvider → chooser (EXTRA_STREAM + EXTRA_TEXT, ClipData, READ grant)
suspend fun scanInviteQr(context: Context): Result<String?>         // Code Scanner, QR only; success(null) = cancelled; failure = scanner unavailable
suspend fun blinkTorch(context: Context)                             // one 180 ms pulse on the first back camera with a flash; never throws

// ---- ui/veri/VeriComponents.kt  (Build B)
internal fun DrawScope.drawSensorDial(angle: Float, progress: Float, discScale: Float, glow: Color)
// SyncDial's Canvas body becomes a call to this; SyncDial renders pixel-identically to before.
// ui/veri/CouplePulseGrid.kt: PhoneOutline becomes internal.

// ---- ui/auth/PairingVisuals.kt  (Build B)
enum class NfcDialState { Searching, Connecting, Done, Failed }
@Composable fun NfcDial(state: NfcDialState, reduceMotion: Boolean, modifier: Modifier = Modifier)
@Composable fun NfcTapPanel(title: String, status: String, state: NfcDialState, reduceMotion: Boolean, modifier: Modifier = Modifier, footer: @Composable () -> Unit = {})
@Composable fun PairingFeedbackOverlay(feedback: PairingFeedback?, reduceMotion: Boolean, onFinished: (PairingFeedback) -> Unit)

// ---- ui/auth/AuthViewModel.kt  (Build C)
// AuthUiState.pairingFeedback: PairingFeedback? = null
fun redeemCode(code: String)                                   // unchanged signature
fun redeemFromNfc(code: String, ack: (Boolean) -> Unit)        // ignored while an NFC redeem is in flight; ack(ok) after redeem
fun reportPairingFailure(message: String)
fun consumePairingFeedback(shown: PairingFeedback)             // clears only if `shown === pairingFeedback`
```

### State rules (Build C, from the architecture review)

- **One place completes a link:** `private fun completeLink(coupleId, partnerId, viaNfc)`. It is called by:
  - redeem success;
  - `handlePartnerLinked`;
  - the session collector's linked branch.

  It runs as a single `copy(...)` that sets `currentStep = Dashboard`, `isLoading = false` and `errorMessage = null`, and it cancels `partnerLinkJob`. It sets `pairingFeedback = Success(viaNfc)` **only when** the previous step was `InvitePartner` or `EnterCode` and the current feedback is not already a `Success`. This makes it idempotent: app-start restores never animate.
- **What `viaNfc` means on each path:**
  - redeem from NFC: `true`;
  - `handlePartnerLinked` and the collector: `NfcInvite.servedRecently() || nfcRedeemInFlight`.
- **Failures:** redeem failures and `reportPairingFailure` set `Failure(message)` only when `pairingFeedback == null`, so there are never more than 2 flashes per second. The `errorMessage` card still shows.
- **The NFC result APDU is a UI hint only:**
  - `Result(true)` → `checkManualPartnerLinkStatus()`;
  - `Result(false)` → `reportPairingFailure("Your partner's phone couldn't connect. Try again.")`.
- **Torch:** fired by `MainActivity` from `LaunchedEffect(feedback)` when `feedback is Success && feedback.viaNfc`. Once per instance.

## 3. Screens (Build C)

- **InvitePartnerScreen:**
  - The pairing card gets a **Code / QR** toggle (`VeriSegmented`). The QR is Ink on white, ≥ 240dp, with the digits still visible as text.
  - Buttons: **Share QR code**, **Share invite link** (existing), **Copy code** (existing).
  - When NFC is Ready, a hint reads "Or hold your phones back to back". The partner taps *Tap phones* on their side.
  - `activeCode` follows the lifecycle: set on `ON_START` while `inviteCode != null`, cleared on `ON_STOP` and on dispose.
  - Collect `NfcInvite.events`:
    - `Served` shows `NfcTapPanel` (Connecting) over the card;
    - `Result(...)` follows the state rules;
    - after 35 s with no link, the panel hides silently.
- **EnterCodeScreen:**
  - Adds **Scan QR code**, **Upload QR from gallery** (`PickVisualMedia` ImageOnly) and **Tap phones**. Tap phones is hidden when NFC is Unsupported; when NFC is Off it reads "Turn on NFC to tap phones" and opens `Settings.ACTION_NFC_SETTINGS`.
  - A decoded payload goes through `InviteCodes.parse`. A valid code fills the slots and calls `redeemCode`. An invalid one calls `reportPairingFailure("That QR isn't an Alpha invite.")`. If no QR is found in the image, it calls `reportPairingFailure("No QR code found in that image.")`.
  - Tap phones sets a local `showTap` flag that replaces the form with `TapToPairScreen`. There is no new `AuthFlowStep`.
- **TapToPairScreen** (`ui/auth/TapToPairScreen.kt`):
  - `NfcTapPanel` with the title "Hold your phones\nback to back" and a status line. A visible **Cancel** action, and Back, return to the form.
  - Reader mode (NFC_A | NFC_B | SKIP_NDEF_CHECK | NO_PLATFORM_SOUNDS) is enabled on `ON_RESUME` and disabled on `ON_PAUSE` and on dispose.
  - The tag callback runs on a binder thread:
    1. `IsoDep.connect`, timeout 3000 ms, send `selectApdu`, then `parseCodeResponse`.
    2. If there is no code, report a failure ("Open Invite on your partner's phone first.").
    3. If there is a code, set state Connecting and call `redeemFromNfc(code) { ok -> runCatching { isoDep.transceive(resultApdu(ok)) }; runCatching { isoDep.close() } }`, with the transceive on `Dispatchers.IO`.
  - Done and Failed states follow `pairingFeedback`.
- **MainActivity:**
  - `handleDeepLink` uses `InviteCodes.parse` on `data.toString()`.
  - Passes `effectiveReduceMotion` to the Invite and EnterCode screens through a new `reduceMotion` parameter.
  - Draws `PairingFeedbackOverlay(...)` as the last child of the root `Box`, outside `ThemeCircularRevealContainer`.
  - Runs the torch `LaunchedEffect`.

## 4. Manifest / build (Build A)

- `gradle/libs.versions.toml` + `app/build.gradle.kts`: `zxing-core 3.5.4`, `play-services-code-scanner 16.1.0`.
- Permissions and features: `NFC` permission. `uses-feature` `android.hardware.nfc`, `android.hardware.nfc.hce` and `android.hardware.camera.flash`, all `required="false"`.
- `PairingApduService`:
  - `exported="true"`, `android:permission="android.permission.BIND_NFC_SERVICE"`;
  - intent filter `android.nfc.cardemulation.action.HOST_APDU_SERVICE`;
  - meta-data `android.nfc.cardemulation.host_apdu_service` → `@xml/apduservice`.
- `apduservice.xml`: `requireDeviceUnlock="true"`, aid-group `category="other"`, aid `F0434F55504C45464954`.
- `FileProvider`: `${applicationId}.fileprovider`, `exported="false"`, `grantUriPermissions="true"`, `@xml/file_paths` = `<cache-path name="shared" path="shared/"/>` only.
- Meta-data `com.google.mlkit.vision.DEPENDENCIES` = `barcode_ui`.
- String `nfc_pairing_service` = "Alpha partner pairing".

## 5. Acceptance criteria and test bar

| ID | Criterion | Proof |
|---|---|---|
| AC-1 | `InviteCodes.parse` accepts the 4 forms; rejects 5/7 digits, other hosts, free text with digits, null | `InviteCodesTest` |
| AC-2 | QR encode → decode round-trips the invite URL; blank pixels → null | `QrCodesTest` (JVM, BitMatrix → ARGB) |
| AC-3 | HCE: SELECT + code → digits+9000 & Served; no code → 6A82; result → 9000 & Result; garbage/short → 6D00, no throw; `parseCodeResponse` rejects malformed; Result dropped when not served recently | `NfcInviteTest` |
| AC-4 | Redeem success → `Success`, failure → `Failure` (only if none showing); `completeLink` idempotent and silent on app start; `consumePairingFeedback` identity-checked | `AuthFlowStateTest` / `AuthViewModelPairingTest` |
| AC-5 | Invite screen shows a scannable QR; Share QR opens the chooser with image + link | emulator screenshot |
| AC-6 | Enter-code screen shows Scan, Gallery and Tap phones as labelled buttons ≥ 48dp | emulator hierarchy dump |
| AC-7 | Tap-to-pair renders the Veri sensor layout with a moving sweep; reduce-motion freezes it | emulator screenshots vs `.reanimate/nfc-sensor/ref` |
| AC-8 | Wrong code → red flash, then error card; success → reveal, then Dashboard | emulator recording frames |
| AC-9 | `testDebugUnitTest` 100 % green; `compileDebugAndroidTestKotlin` compiles | Gradle output |

**Not provable on the emulator:** the real NFC tap and the torch, because the emulator has neither NFC nor a flash. AC-3 covers the NFC protocol; the end-to-end tap needs a two-phone hardware check.

## 5a. Review amendments, by source

- **Security:**
  - strict parse (S1);
  - HCE serves only while the invite screen is started, with `requireDeviceUnlock` (S2);
  - the result APDU is a hint only, and the torch fires only after Firestore confirms (S3);
  - bounded gallery decode (S4);
  - narrow FileProvider (S5).
- **Accessibility:**
  - red `0xFFC62828`, 2 pulses, peak alpha 0.45, 150 ms rise and fall, ≤ 900 ms in total; reduce-motion shows one 0.25 tint fade with no shake;
  - the overlay layer uses `clearAndSetSemantics {}` and announces once through a polite live region;
  - the success wash uses Ink text and an Ink check on the white disc, with a single ≥ 450 ms expansion;
  - the NFC dial uses `clearAndSetSemantics {}`, the title is a `heading()`, and the status is a live region (Assertive on Failed);
  - sweep: 5 s/rev Searching, 2 s/rev Connecting, frozen under reduce-motion;
  - visible Cancel;
  - QR ≥ 240dp with a content description;
  - buttons are `VeriPillButton` with explicit icons (`QrCodeScanner`, `PhotoLibrary`, `Nfc`, `QrCode2`).
- **Architecture:**
  - a single idempotent `completeLink`;
  - atomic step + feedback writes;
  - overlay outside the reveal container, consumed by identity;
  - buffered `SharedFlow`;
  - reader mode bound to resume/pause, with in-flight dedupe;
  - local `showTap` instead of a new `AuthFlowStep`;
  - platform helpers in `data/pairing`.
- **Deferred (pre-existing, logged in `triage.md`):**
  - the Spark redeem path has no per-uid attempt limit (invite enumeration);
  - `couplefit://invite/*` deep links from any app auto-redeem without a confirm step.

## 6. Teams and order

| Step | Team | Depends on |
|---|---|---|
| Plan review ✅ | code-architect, security-reviewer, a11y-architect, docs-lookup | — |
| Build A: core | builder in the main tree: §4, `data/pairing/*`, `PairingApduService`, `handleDeepLink` parse, AC-1..3 tests | plan |
| Build B: motion | builder in an isolated worktree: `PairingFeedback`, `drawSensorDial`, `PhoneOutline` internal, `PairingVisuals.kt` | plan (parallel with A) |
| Build C: wiring | builder: `AuthViewModel`, the screens, `TapToPairScreen`, `MainActivity`, AC-4 test | A + B merged |
| Review | kotlin-reviewer, code-reviewer, security-reviewer, a11y-architect, performance-optimizer | C |
| Verify | unit tests + androidTest compile; emulator AC-5..8 | review fixes |
| Docs | doc-updater (Fixinglist, triage, INDEX, phases) + graphify update | verify |

## 7. Verification results

**Date:** 2026-11-24 · **Device:** `emulator-5554` (API 35)

- **Unit:** `testDebugUnitTest` 190/190 pass. This run includes `InviteCodesTest`, `QrCodesTest`, `NfcInviteTest` and `AuthViewModelPairingTest`.
- **Compile:** `compileDebugAndroidTestKotlin` compiles.
- **Enter-code screen (AC-6):** Scan QR code and Upload QR from gallery are labelled buttons at 56dp. Tap phones is hidden because the emulator has no NFC.
- **Wrong code (AC-8, failure half):** red failure flash, then the persistent `PairingErrorCard`. Frame: `.reanimate/nfc-sensor/clone-1/05-fail-1.png`.
- **Instrumented visuals test (`PairingVisualsComposeUiTest`):** **6/6 pass on emulator-5554 (API 35)** — NFC panel heading + polite live status + moving radar sweep; Connecting lime fill; failure flash peak red share 0.2–0.45 (≤ 0.45 alpha, 2 pulses ≤ 900 ms) then onFinished; reduce-motion tint < 0.25; success reveal announces “Connected with your partner” then onFinished; on-screen QR (1 px/module, scaled without smoothing) decodes back to the invite link. Frames: `.reanimate/nfc-sensor/clone-3/` (sheets `sheet-nfc-vs-ref.png`, `sheet-success.png`, `sheet-fail.png`). Device measurement found the panel title at 2.5:1 on jade; vignette raised, now ≥ 6.6:1.
- **Not verified:**
  - the real two-phone NFC tap and the torch (no NFC or flash on the emulator), tracked as `PAIR-VER-01` in `triage.md`;
  - the live invite QR card (AC-5) and the success path on device: anonymous Firebase auth is disabled, so guest mode cannot create invites, and Google sign-in was not performed;
  - the Tap-to-pair layout (AC-7), which is not reachable on the emulator, and the success half of AC-8.
- **Dependencies added:** `zxing-core` 3.5.4, `play-services-code-scanner` 16.1.0.
- **Pre-existing fix:** `Phase70TelemetryConvergenceTest` used a hard-coded pairing date; it is now relative to now.
- **Teams:** plan review (code-architect, security-reviewer, a11y-architect, docs-lookup); builds Build A core, Build B motion (isolated worktree), Build C wiring; review (kotlin-reviewer, code-reviewer, security-reviewer, a11y-architect, performance-optimizer).
- **Review fixes applied:** NFC result send and tag close moved off the composition scope; duplicate NFC reads close their tag; served window cleared when the screen stops; live regions no longer announce twice; QR rendered at module resolution; invite code no longer logged; success wash blocks taps.
- **Deferred:** logged in `triage.md` (`PAIR-SEC-01`, `PAIR-SEC-02`, `PAIR-VER-01`, `PAIR-LOG-01`, `PAIR-A11Y-01`…`05`, `PAIR-PERF-01`, `PAIR-LINK-01`).
