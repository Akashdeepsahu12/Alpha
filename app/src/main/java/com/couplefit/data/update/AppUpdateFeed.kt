package com.couplefit.data.update

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import java.net.URI
import java.net.URISyntaxException

/** Where Alpha's releases are published (REL-GH-01): one GitHub Release per tag, APK attached. */
internal const val LATEST_RELEASE_URL = "https://api.github.com/repos/Akashdeepsahu12/Alpha/releases/latest"
internal const val RELEASES_PAGE_URL = "https://github.com/Akashdeepsahu12/Alpha/releases"

/** Only assets attached to this repository's releases are ever downloaded. */
private const val DOWNLOAD_PATH = "/Akashdeepsahu12/Alpha/releases/download/"

/** A newer Alpha release than the running build. */
data class AppUpdateInfo(
    /** The release tag as published, for display: "v2.0.4". */
    val versionName: String,
    /** Up to three bullet points from the release notes, markdown stripped. */
    val highlights: List<String>,
    val releaseNotesUrl: String,
    /** True while this build is below the Remote Config floor: no "Remind me later". */
    val isMandatory: Boolean,
    val apkUrl: String,
    val apkSizeBytes: Long,
    /** Lower-case hex SHA-256 GitHub reports for the asset, when it reports one. */
    val apkSha256: String?
)

@Serializable
internal data class GitHubRelease(
    @SerialName("tag_name") val tagName: String,
    @SerialName("html_url") val htmlUrl: String = "",
    val body: String? = null,
    val draft: Boolean = false,
    val prerelease: Boolean = false,
    val assets: List<GitHubAsset> = emptyList()
)

@Serializable
internal data class GitHubAsset(
    val name: String,
    @SerialName("browser_download_url") val downloadUrl: String,
    val size: Long = 0L,
    /** "sha256:<hex>" on assets uploaded since GitHub started computing digests. */
    val digest: String? = null
)

/** The update [release] offers over [currentVersionName], or null when it offers nothing installable. */
internal fun GitHubRelease.toUpdateInfo(currentVersionName: String, mandatory: Boolean): AppUpdateInfo? {
    if (draft || prerelease) return null
    val latest = parseVersion(tagName) ?: return null
    val current = parseVersion(currentVersionName) ?: return null
    if (compareVersions(latest, current) <= 0) return null
    val apk = assets.firstOrNull { it.name.endsWith(".apk", ignoreCase = true) && it.size > 0 && isReleaseAsset(it.downloadUrl) }
        ?: return null
    return AppUpdateInfo(
        versionName = tagName.trim(),
        highlights = parseHighlights(body),
        releaseNotesUrl = htmlUrl.takeIf { it == RELEASES_PAGE_URL || it.startsWith("$RELEASES_PAGE_URL/") } ?: RELEASES_PAGE_URL,
        isMandatory = mandatory,
        apkUrl = apk.downloadUrl,
        apkSizeBytes = apk.size,
        apkSha256 = apk.digest?.removePrefix("sha256:")?.lowercase()?.takeIf { SHA256_HEX.matches(it) }
    )
}

/** https://github.com, this repository's release downloads, nothing a path trick or a query could bend. */
internal fun isReleaseAsset(url: String): Boolean {
    val uri = try {
        URI(url)
    } catch (e: URISyntaxException) {
        return false
    }
    val path = uri.rawPath ?: return false
    return uri.scheme == "https" && uri.rawAuthority == "github.com" &&
        uri.rawQuery == null && uri.rawFragment == null &&
        path.startsWith(DOWNLOAD_PATH) && ".." !in path && "%" !in path && "//" !in path
}

private val SHA256_HEX = Regex("^[0-9a-f]{64}$")
private val VERSION = Regex("^v?(\\d+)\\.(\\d+)(?:\\.(\\d+))?")

/** "v2.0.4" and "2.0.4-rc1" both give [2, 0, 4]; anything else is null. */
internal fun parseVersion(raw: String): List<Int>? =
    VERSION.find(raw.trim())?.groupValues?.drop(1)?.map { it.ifEmpty { "0" }.toInt() }

internal fun compareVersions(a: List<Int>, b: List<Int>): Int =
    a.zip(b).firstOrNull { (x, y) -> x != y }?.let { (x, y) -> x.compareTo(y) } ?: a.size.compareTo(b.size)

private val LINK = Regex("\\[([^\\]]*)]\\([^)]*\\)")
/** Bold, code ticks, and a lone `*` or `_` at a word's edge. An underscore inside a word stays. */
private val EMPHASIS = Regex("\\*\\*|__|`|(?<!\\w)[*_]|[*_](?!\\w)")

/** The first three "- " or "* " bullets of [body], with links reduced to their text and emphasis removed. */
internal fun parseHighlights(body: String?): List<String> =
    body.orEmpty().lineSequence()
        .map { it.trim() }
        .filter { it.startsWith("- ") || it.startsWith("* ") }
        .map { it.drop(2).replace(LINK, "$1").replace(EMPHASIS, "").trim() }
        .filter { it.isNotEmpty() }
        .take(3)
        .toList()
