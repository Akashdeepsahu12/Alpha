package com.couplefit.ui.settings

import com.couplefit.data.local.MetricSharingPreferences
import com.couplefit.ui.healthconnect.partnerSyncNote
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.sign

/** The four Settings hubs (IA-03), in tab order. Labels are short so all four fit on one row. */
enum class SettingsHub(val label: String) {
    PARTNERSHIP("Couple"),
    HEALTH_SYNC("Sync"),
    EXPERIENCE("Display"),
    PRIVACY("Privacy")
}

/** Which way tab content slides: 1 when [to] sits right of [from], -1 when left, 0 when it is the same tab. */
fun hubSlideDirection(from: SettingsHub, to: SettingsHub): Int = (to.ordinal - from.ordinal).sign

/** The five partner-sharing switches, in the order Settings lists them: steps, workouts, calories, HR, SpO₂. */
fun MetricSharingPreferences.sharedFlags(): List<Boolean> =
    listOf(shareSteps, shareWorkouts, shareCalories, shareHr, shareSpo2)

/**
 * Hero status line. Never invents a time: no sync yet says so, a sync from today gives its time, and an older one
 * gives its day the way the partner tile does ("Last synced yesterday", "Last synced Nov 20"; DESIGN §1).
 */
fun settingsSyncLabel(
    isSyncing: Boolean,
    lastSyncedAt: Instant?,
    formatter: DateTimeFormatter,
    now: Instant = Instant.now(),
    zone: ZoneId = ZoneId.systemDefault(),
    locale: Locale = Locale.getDefault()
): String {
    if (isSyncing) return "Syncing…"
    if (lastSyncedAt == null) return "Not synced yet"
    val day = lastSyncedAt.atZone(zone).toLocalDate()
    val today = now.atZone(zone).toLocalDate()
    return if (day.isBefore(today)) partnerSyncNote(day.toString(), today.toString(), locale)
    else "Synced ${formatter.format(lastSyncedAt)}"
}

/** First letter or digit of [name], uppercased, for an avatar without a photo; "?" when there is none. */
fun avatarInitial(name: String?): String =
    name?.firstOrNull { it.isLetterOrDigit() }?.uppercase() ?: "?"

/**
 * The hero's heartbeat line: a normalised polyline (x 0..1 left to right, y 0..1 top to bottom, baseline 0.5)
 * with a small P wave, one QRS spike and a T wave.
 */
val HeartbeatPoints: List<Pair<Float, Float>> = listOf(
    0f to 0.5f, 0.36f to 0.5f, 0.40f to 0.42f, 0.44f to 0.5f, 0.47f to 0.5f, 0.50f to 0.08f,
    0.53f to 0.88f, 0.56f to 0.5f, 0.61f to 0.5f, 0.65f to 0.38f, 0.69f to 0.5f, 1f to 0.5f
)

/**
 * Where the couple hero's dark core sits (AuraCard `coreBounds`: left, top, right, bottom as card fractions),
 * given [textTop], the card fraction where the hero's text starts. The core is a wide, flat ellipse whose solid
 * middle rises to the text, so Paper text keeps at least half ink beneath it (≥ 4.5:1 on Jade) while the avatar
 * row and heartbeat line above it stay on the colour field.
 */
fun heroCoreBounds(textTop: Float): FloatArray {
    val centre = textTop + 0.36f
    return floatArrayOf(-1f, centre - 0.6f, 2f, centre + 0.6f)
}

/**
 * Rows the tab bar needs: 1 when every label plus its padding fits an equal share of [availableWidth],
 * otherwise 2 (two tabs per row), so labels never clip at large font sizes.
 */
fun hubBarRowCount(availableWidth: Float, labelWidths: List<Float>, segmentPadding: Float): Int {
    if (labelWidths.isEmpty()) return 1
    val slot = availableWidth / labelWidths.size
    return if (labelWidths.all { it + 2 * segmentPadding <= slot }) 1 else 2
}
