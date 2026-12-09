package com.couplefit.data.update

import android.content.Context
import android.content.Intent
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import androidx.core.content.FileProvider
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import com.couplefit.BuildConfig
import com.couplefit.data.local.coupleFitDataStore
import com.couplefit.util.RemoteConfigManager
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest
import javax.inject.Inject
import javax.inject.Singleton

/** The download is not the Alpha build it claims to be. It has already been deleted. */
class UpdateVerificationException(message: String) : Exception(message)

/**
 * Finds, downloads and checks Alpha updates published as GitHub Releases. Installing is Android's
 * job: [installIntent] hands the checked APK to the system installer, which asks the user and itself
 * refuses an APK signed with a different key.
 */
@Singleton
class AppUpdateRepository @Inject constructor(
    @ApplicationContext private val context: Context,
    private val remoteConfig: RemoteConfigManager
) {
    private val json = Json { ignoreUnknownKeys = true }
    private val updateDir: File get() = File(context.cacheDir, UPDATE_DIR)

    /**
     * The latest published release when it is newer than this build, else null (also when nothing is
     * published yet). Debug builds never look: they carry the debug key, so no release APK can install over them.
     */
    suspend fun checkForUpdate(): AppUpdateInfo? {
        if (BuildConfig.DEBUG) return null
        return withContext(Dispatchers.IO) {
            // An APK left by an earlier session is either installed by now or stale.
            updateDir.deleteRecursively()
            val conn = open(LATEST_RELEASE_URL).apply {
                setRequestProperty("Accept", "application/vnd.github+json")
                setRequestProperty("X-GitHub-Api-Version", "2022-11-28")
            }
            try {
                if (conn.responseCode != HttpURLConnection.HTTP_OK) return@withContext null
                val body = conn.inputStream.use { it.readAtMost(MAX_FEED_BYTES) }.decodeToString()
                val release = json.decodeFromString<GitHubRelease>(body)
                release.toUpdateInfo(
                    currentVersionName = BuildConfig.VERSION_NAME,
                    mandatory = BuildConfig.VERSION_CODE < remoteConfig.updateMinVersionCode
                )
            } finally {
                conn.disconnect()
            }
        }
    }

    /**
     * Streams the APK into the cache, reporting each whole percent to [onProgress], and returns it once it
     * matches GitHub's checksum (when given) and [verify] passes. Any failure deletes the partial file.
     */
    suspend fun download(info: AppUpdateInfo, onProgress: (Float) -> Unit): File = withContext(Dispatchers.IO) {
        val apk = File(updateDir.apply { deleteRecursively(); mkdirs() }, APK_NAME)
        val conn = open(info.apkUrl)
        // A blocked read never sees cancellation; closing the connection makes it throw at once.
        val closeOnCancel = launch {
            try {
                awaitCancellation()
            } finally {
                conn.disconnect()
            }
        }
        try {
            if (conn.responseCode != HttpURLConnection.HTTP_OK) throw IOException("HTTP ${conn.responseCode}")
            val total = info.apkSizeBytes.takeIf { it > 0 } ?: conn.contentLengthLong
            val sha = MessageDigest.getInstance("SHA-256")
            var read = 0L
            var shown = -1
            conn.inputStream.use { input ->
                apk.outputStream().use { output ->
                    val buffer = ByteArray(64 * 1024)
                    while (true) {
                        ensureActive()
                        val n = input.read(buffer)
                        if (n < 0) break
                        read += n
                        if (read > MAX_APK_BYTES || (total > 0 && read > total)) throw IOException("Larger than announced")
                        sha.update(buffer, 0, n)
                        output.write(buffer, 0, n)
                        val percent = if (total > 0) (read * 100 / total).toInt() else 0
                        if (percent != shown) {
                            shown = percent
                            onProgress(percent / 100f)
                        }
                    }
                }
            }
            if (total > 0 && read != total) throw IOException("Ended early")
            info.apkSha256?.let { expected ->
                if (sha.digest().toHex() != expected) throw UpdateVerificationException("Checksum does not match")
            }
            verify(apk)
            apk
        } catch (e: Throwable) {
            apk.delete()
            throw e
        } finally {
            closeOnCancel.cancel()
            conn.disconnect()
        }
    }

    /** Hands a checked APK to Android's package installer, which shows its own confirmation. */
    fun installIntent(apk: File): Intent =
        Intent(Intent.ACTION_VIEW)
            .setDataAndType(FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", apk), APK_MIME)
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)

    suspend fun isSnoozed(versionName: String, now: Long = System.currentTimeMillis()): Boolean {
        val prefs = context.coupleFitDataStore.data.first()
        return prefs[KEY_SNOOZED_VERSION] == versionName && now < (prefs[KEY_SNOOZED_UNTIL] ?: 0L)
    }

    /** "Remind me later": hide [versionName] for a day. A newer release shows straight away. */
    suspend fun snooze(versionName: String, now: Long = System.currentTimeMillis()) {
        context.coupleFitDataStore.edit {
            it[KEY_SNOOZED_VERSION] = versionName
            it[KEY_SNOOZED_UNTIL] = now + SNOOZE_MS
        }
    }

    /** Same package, a higher versionCode, and signed by the key this install was signed with. */
    @Suppress("DEPRECATION") // The Int-flag overloads are the only ones below API 33.
    private fun verify(apk: File) {
        val pm = context.packageManager
        val archive = pm.getPackageArchiveInfo(apk.path, SIGNING_FLAGS)
            ?: throw UpdateVerificationException("Not an APK")
        if (archive.packageName != context.packageName) throw UpdateVerificationException("Different package")
        if (archive.longVersionCode <= BuildConfig.VERSION_CODE) throw UpdateVerificationException("Not newer")
        val installed = signers(pm.getPackageInfo(context.packageName, SIGNING_FLAGS))
        if (installed.isEmpty() || signers(archive) != installed) throw UpdateVerificationException("Different signing key")
    }

    /**
     * SHA-256 of each signing certificate. Archive info has left `signingInfo` empty on some releases,
     * so the legacy `signatures` field is the fallback; an APK with neither fails [verify].
     */
    @Suppress("DEPRECATION")
    private fun signers(info: PackageInfo): Set<String> =
        (info.signingInfo?.apkContentsSigners ?: info.signatures ?: emptyArray())
            .map { MessageDigest.getInstance("SHA-256").digest(it.toByteArray()).toHex() }
            .toSet()

    private fun open(url: String): HttpURLConnection =
        (URL(url).openConnection() as HttpURLConnection).apply {
            connectTimeout = 15_000
            readTimeout = 30_000
            setRequestProperty("User-Agent", "Alpha-Android/${BuildConfig.VERSION_NAME}")
        }

    private fun ByteArray.toHex(): String = joinToString("") { "%02x".format(it) }

    private fun InputStream.readAtMost(limit: Int): ByteArray {
        val out = ByteArrayOutputStream()
        val buffer = ByteArray(8 * 1024)
        while (true) {
            val n = read(buffer)
            if (n < 0) return out.toByteArray()
            if (out.size() + n > limit) throw IOException("Release feed larger than $limit bytes")
            out.write(buffer, 0, n)
        }
    }

    private companion object {
        const val UPDATE_DIR = "updates"
        const val APK_NAME = "alpha-update.apk"
        const val APK_MIME = "application/vnd.android.package-archive"
        const val MAX_APK_BYTES = 200L * 1024 * 1024
        /** A release's JSON is a few kilobytes; anything near this is not GitHub's answer. */
        const val MAX_FEED_BYTES = 1024 * 1024
        const val SNOOZE_MS = 24L * 60 * 60 * 1000

        @Suppress("DEPRECATION")
        const val SIGNING_FLAGS = PackageManager.GET_SIGNING_CERTIFICATES or PackageManager.GET_SIGNATURES

        val KEY_SNOOZED_VERSION = stringPreferencesKey("update_snoozed_version")
        val KEY_SNOOZED_UNTIL = longPreferencesKey("update_snoozed_until")
    }
}
