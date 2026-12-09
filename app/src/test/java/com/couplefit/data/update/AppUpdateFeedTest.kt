package com.couplefit.data.update

import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** What a GitHub release must look like before Alpha offers it as an update. */
class AppUpdateFeedTest {

    private val apkUrl = "https://github.com/Akashdeepsahu12/Alpha/releases/download/v2.0.4/Alpha-v2.0.4.apk"
    private val sha = "ab".repeat(32)

    private fun release(
        tag: String = "v2.0.4",
        draft: Boolean = false,
        prerelease: Boolean = false,
        assets: List<GitHubAsset> = listOf(GitHubAsset("Alpha-v2.0.4.apk", apkUrl, 30_000_000L, "sha256:$sha")),
        body: String? = null,
        htmlUrl: String = "https://github.com/Akashdeepsahu12/Alpha/releases/tag/v2.0.4"
    ) = GitHubRelease(tag, htmlUrl, body, draft, prerelease, assets)

    @Test
    fun `decodes the fields it needs from a GitHub release`() {
        val raw = """
            {"id":1,"tag_name":"v2.0.4","html_url":"https://github.com/Akashdeepsahu12/Alpha/releases/tag/v2.0.4",
             "body":"- Faster sync","draft":false,"prerelease":false,
             "assets":[{"id":2,"name":"Alpha-v2.0.4.apk","browser_download_url":"$apkUrl","size":123,
                        "digest":"sha256:$sha","content_type":"application/vnd.android.package-archive"}]}
        """.trimIndent()
        val info = Json { ignoreUnknownKeys = true }.decodeFromString<GitHubRelease>(raw).toUpdateInfo("2.0.3", mandatory = false)

        assertNotNull(info)
        assertEquals("v2.0.4", info!!.versionName)
        assertEquals(apkUrl, info.apkUrl)
        assertEquals(123L, info.apkSizeBytes)
        assertEquals(sha, info.apkSha256)
        assertEquals(listOf("Faster sync"), info.highlights)
        assertEquals("https://github.com/Akashdeepsahu12/Alpha/releases/tag/v2.0.4", info.releaseNotesUrl)
    }

    @Test
    fun `only a newer version is offered`() {
        assertNotNull(release().toUpdateInfo("2.0.3", false))
        assertNull(release(tag = "v2.0.3").toUpdateInfo("2.0.3", false))
        assertNull(release(tag = "v2.0.2").toUpdateInfo("2.0.3", false))
    }

    @Test
    fun `versions compare by number, not as text`() {
        assertNotNull(release(tag = "v2.0.10").toUpdateInfo("2.0.9", false))
        assertTrue(compareVersions(parseVersion("v2.1")!!, parseVersion("2.0.9")!!) > 0)
        assertEquals(listOf(2, 0, 4), parseVersion("2.0.4-rc1"))
        assertNull(parseVersion("latest"))
        assertNull(release(tag = "nightly").toUpdateInfo("2.0.3", false))
    }

    @Test
    fun `drafts and pre-releases are never offered`() {
        assertNull(release(draft = true).toUpdateInfo("2.0.3", false))
        assertNull(release(prerelease = true).toUpdateInfo("2.0.3", false))
    }

    @Test
    fun `only an APK attached to this repository's release is downloaded`() {
        fun offered(asset: GitHubAsset) = release(assets = listOf(asset)).toUpdateInfo("2.0.3", false) != null

        assertNull(release(assets = emptyList()).toUpdateInfo("2.0.3", false))
        assertTrue(offered(GitHubAsset("Alpha.apk", apkUrl, 1L)))
        assertFalse(offered(GitHubAsset("Alpha.apk", "https://example.com/Alpha.apk", 1L)))
        assertFalse(offered(GitHubAsset("Alpha.apk", "https://github.com/someone/Alpha/releases/download/v2.0.4/Alpha.apk", 1L)))
        assertFalse(offered(GitHubAsset("notes.txt", apkUrl.replace(".apk", ".txt"), 1L)))
        assertFalse("GitHub always sends a size; without one the meter can't move", offered(GitHubAsset("Alpha.apk", apkUrl, 0L)))
    }

    @Test
    fun `a download URL cannot step out of this repository's releases`() {
        val base = "https://github.com/Akashdeepsahu12/Alpha/releases/download/"
        assertTrue(isReleaseAsset("${base}v2.0.4/Alpha-v2.0.4.apk"))
        assertFalse(isReleaseAsset("${base}../../../someone/x/raw/main/a.apk"))
        assertFalse(isReleaseAsset("${base}%2e%2e/%2e%2e/someone/a.apk"))
        assertFalse(isReleaseAsset("${base}v2.0.4//a.apk"))
        assertFalse(isReleaseAsset("${base}v2.0.4/a.apk?redirect=https://example.com/a.apk"))
        assertFalse(isReleaseAsset("${base}v2.0.4/a.apk#x"))
        assertFalse(isReleaseAsset("https://evil.example@github.com/Akashdeepsahu12/Alpha/releases/download/v2.0.4/a.apk"))
        assertFalse(isReleaseAsset("https://github.com:8443/Akashdeepsahu12/Alpha/releases/download/v2.0.4/a.apk"))
        assertFalse(isReleaseAsset("http://github.com/Akashdeepsahu12/Alpha/releases/download/v2.0.4/a.apk"))
        assertFalse(isReleaseAsset("not a url"))
    }

    @Test
    fun `a malformed digest is dropped, not trusted`() {
        val info = release(assets = listOf(GitHubAsset("Alpha.apk", apkUrl, 1L, "sha256:not-hex"))).toUpdateInfo("2.0.3", false)
        assertNull(info!!.apkSha256)
    }

    @Test
    fun `release notes link stays on this repository`() {
        assertEquals(RELEASES_PAGE_URL, release(htmlUrl = "https://example.com/phish").toUpdateInfo("2.0.3", false)!!.releaseNotesUrl)
        assertEquals(
            RELEASES_PAGE_URL,
            release(htmlUrl = "$RELEASES_PAGE_URL.example.com/x").toUpdateInfo("2.0.3", false)!!.releaseNotesUrl
        )
    }

    @Test
    fun `the mandatory flag passes through`() {
        assertTrue(release().toUpdateInfo("2.0.3", mandatory = true)!!.isMandatory)
    }

    @Test
    fun `highlights are the first three bullets with markdown removed`() {
        val body = """
            ## What's new
            A short intro line.
            - **Faster** sync with your partner
            * Fixed the [widget](https://example.com) on Android 15
            - `Hold` to update
            - A fourth item
        """.trimIndent()

        assertEquals(
            listOf("Faster sync with your partner", "Fixed the widget on Android 15", "Hold to update"),
            parseHighlights(body)
        )
        assertEquals(listOf("Fixed sync_state after a restart"), parseHighlights("- Fixed *sync_state* after a restart"))
        assertEquals(emptyList<String>(), parseHighlights(null))
        assertEquals(emptyList<String>(), parseHighlights("No bullets here."))
    }
}
