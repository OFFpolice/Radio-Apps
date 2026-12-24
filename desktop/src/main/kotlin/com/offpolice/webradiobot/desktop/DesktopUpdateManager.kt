package com.offpolice.webradiobot.desktop

import com.squareup.moshi.Json
import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.Call
import okhttp3.OkHttpClient
import okhttp3.Request
import java.awt.Desktop
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.net.UnknownHostException
import java.util.concurrent.TimeUnit

data class DesktopGithubRelease(
    val id: Long = 0L,
    val name: String? = null,
    @Json(name = "tag_name") val tagName: String = "",
    val body: String? = null,
    val draft: Boolean = false,
    val prerelease: Boolean = false,
    @Json(name = "published_at") val publishedAt: String? = null,
    val assets: List<DesktopGithubAsset> = emptyList()
)

data class DesktopGithubAsset(
    val id: Long = 0L,
    val name: String = "",
    val size: Long = 0L,
    @Json(name = "content_type") val contentType: String? = null,
    @Json(name = "browser_download_url") val browserDownloadUrl: String = ""
)

sealed interface DesktopUpdateState {
    data object Idle : DesktopUpdateState
    data object Checking : DesktopUpdateState
    data class UpdateAvailable(
        val release: DesktopGithubRelease,
        val installerAsset: DesktopGithubAsset?,
        val currentVersion: String,
        val newVersion: String,
        val isManualCheck: Boolean = false
    ) : DesktopUpdateState
    data class UpToDate(
        val currentVersion: String,
        val isManualCheck: Boolean = false
    ) : DesktopUpdateState
    data class Downloading(
        val percentage: Float,
        val downloadedBytes: Long,
        val totalBytes: Long,
        val version: String
    ) : DesktopUpdateState
    data class ReadyToInstall(
        val installerFile: File,
        val version: String
    ) : DesktopUpdateState
    data class Error(
        val message: String,
        val isManualCheck: Boolean = false
    ) : DesktopUpdateState
}

/**
 * Checks OFFpolice/Radio-Apps GitHub Releases for newer Desktop versions,
 * downloads the Windows .exe (or OS-matching installer) with live progress,
 * and launches it while exiting cleanly.
 */
class DesktopUpdateManager(
    val currentVersionName: String = DesktopBuildInfo.VERSION_NAME
) {
    companion object {
        private const val LATEST_RELEASE_URL =
            "https://api.github.com/repos/OFFpolice/Radio-Apps/releases/latest"
        private const val DOWNLOAD_BASE =
            "https://github.com/OFFpolice/Radio-Apps/releases/download"

        private val FULL_CHANGELOG_LINE_REGEX = Regex("(?im)^.*full changelog.*$")
        private val MARKDOWN_LINK_REGEX = Regex("""\[([^\]]+)\]\([^)]+\)""")
        private val BARE_URL_REGEX = Regex("""(?i)\bhttps?://\S+""")
        private val EXTRA_BLANK_LINES_REGEX = Regex("""\n{3,}""")

        fun stripLinksFromText(raw: String): String {
            if (raw.isBlank()) return ""
            return raw
                .replace(FULL_CHANGELOG_LINE_REGEX, "")
                .replace(MARKDOWN_LINK_REGEX, "$1")
                .replace(BARE_URL_REGEX, "")
                .replace(Regex(" {2,}"), " ")
                .lines()
                .joinToString("\n") { it.trimEnd() }
                .replace(EXTRA_BLANK_LINES_REGEX, "\n\n")
                .trim()
        }

        fun isNewerVersion(remoteVersion: String, currentVersion: String): Boolean {
            val cleanRemote = remoteVersion.trim().trimStart('v', 'V')
            val cleanCurrent = currentVersion.trim().trimStart('v', 'V')
            if (cleanRemote.isBlank() || cleanCurrent.isBlank()) return false
            if (cleanRemote == cleanCurrent) return false

            val remoteParts = cleanRemote.split(".").mapNotNull { it.toIntOrNull() }
            val currentParts = cleanCurrent.split(".").mapNotNull { it.toIntOrNull() }

            val maxLen = maxOf(remoteParts.size, currentParts.size)
            for (i in 0 until maxLen) {
                val r = remoteParts.getOrElse(i) { 0 }
                val c = currentParts.getOrElse(i) { 0 }
                if (r > c) return true
                if (r < c) return false
            }
            return cleanRemote != cleanCurrent
        }

        fun formatBytes(bytes: Long): String {
            if (bytes <= 0L) return "0 MB"
            val mb = bytes.toDouble() / (1024.0 * 1024.0)
            return if (mb >= 1.0) String.format("%.1f MB", mb) else String.format("%.0f KB", bytes / 1024.0)
        }
    }

    private val moshi = Moshi.Builder()
        .addLast(KotlinJsonAdapterFactory())
        .build()

    private val releaseAdapter = moshi.adapter(DesktopGithubRelease::class.java)

    private val client = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .followRedirects(true)
        .followSslRedirects(true)
        .build()

    private val _updateState = MutableStateFlow<DesktopUpdateState>(DesktopUpdateState.Idle)
    val updateState: StateFlow<DesktopUpdateState> = _updateState.asStateFlow()

    @Volatile
    private var activeCall: Call? = null
    private var downloadJob: Job? = null

    suspend fun checkForUpdates(isManualCheck: Boolean = false) = withContext(Dispatchers.IO) {
        if (_updateState.value is DesktopUpdateState.Downloading) return@withContext
        _updateState.value = DesktopUpdateState.Checking
        try {
            val req = Request.Builder()
                .url(LATEST_RELEASE_URL)
                .header("Accept", "application/vnd.github+json")
                .header("User-Agent", "WebRadioBot-Desktop/$currentVersionName")
                .build()

            client.newCall(req).execute().use { response ->
                if (!response.isSuccessful) {
                    _updateState.value = DesktopUpdateState.Error(
                        message = "HTTP ${response.code}",
                        isManualCheck = isManualCheck
                    )
                    return@withContext
                }
                val body = response.body?.string().orEmpty()
                val release = releaseAdapter.fromJson(body)
                if (release == null) {
                    _updateState.value = DesktopUpdateState.Error(
                        message = "Invalid release response",
                        isManualCheck = isManualCheck
                    )
                    return@withContext
                }

                if (isNewerVersion(release.tagName, currentVersionName)) {
                    val installerAsset = findPlatformAsset(release.assets)
                    _updateState.value = DesktopUpdateState.UpdateAvailable(
                        release = release,
                        installerAsset = installerAsset,
                        currentVersion = currentVersionName,
                        newVersion = release.tagName,
                        isManualCheck = isManualCheck
                    )
                } else {
                    _updateState.value = DesktopUpdateState.UpToDate(
                        currentVersion = currentVersionName,
                        isManualCheck = isManualCheck
                    )
                }
            }
        } catch (_: UnknownHostException) {
            _updateState.value = DesktopUpdateState.Error(
                message = "No internet connection",
                isManualCheck = isManualCheck
            )
        } catch (e: Exception) {
            _updateState.value = DesktopUpdateState.Error(
                message = stripLinksFromText(e.localizedMessage ?: "Update check failed"),
                isManualCheck = isManualCheck
            )
        }
    }

    fun startDownload(
        scope: CoroutineScope,
        release: DesktopGithubRelease,
        asset: DesktopGithubAsset
    ) {
        if (_updateState.value is DesktopUpdateState.Downloading) return
        downloadJob?.cancel()
        downloadJob = scope.launch(Dispatchers.IO) {
            val url = asset.browserDownloadUrl.ifBlank {
                "$DOWNLOAD_BASE/${release.tagName}/${asset.name}"
            }
            val dir = File(System.getProperty("java.io.tmpdir"), "WebRadioBot-Update")
            if (!dir.exists()) dir.mkdirs()
            val destFile = File(dir, asset.name.ifBlank { "webradiobot-setup.exe" })
            if (destFile.exists()) destFile.delete()

            try {
                _updateState.value = DesktopUpdateState.Downloading(
                    percentage = 0f,
                    downloadedBytes = 0L,
                    totalBytes = asset.size,
                    version = release.tagName
                )

                val req = Request.Builder()
                    .url(url)
                    .header("User-Agent", "WebRadioBot-Desktop/$currentVersionName")
                    .build()

                val call = client.newCall(req)
                activeCall = call
                call.execute().use { response ->
                    val body = response.body
                    if (!response.isSuccessful || body == null) {
                        throw IOException("HTTP ${response.code}")
                    }
                    val total = if (body.contentLength() > 0L) body.contentLength() else asset.size
                    val buffer = ByteArray(16 * 1024)
                    var read: Int
                    var downloaded = 0L
                    var lastPct = -1

                    body.byteStream().use { input ->
                        FileOutputStream(destFile).use { output ->
                            while (input.read(buffer).also { read = it } != -1) {
                                output.write(buffer, 0, read)
                                downloaded += read
                                val pct = if (total > 0L) ((downloaded * 100L) / total).toInt().coerceIn(0, 100) else 0
                                if (pct != lastPct) {
                                    lastPct = pct
                                    _updateState.value = DesktopUpdateState.Downloading(
                                        percentage = pct / 100f,
                                        downloadedBytes = downloaded,
                                        totalBytes = total,
                                        version = release.tagName
                                    )
                                }
                            }
                            output.flush()
                        }
                    }

                    _updateState.value = DesktopUpdateState.ReadyToInstall(
                        installerFile = destFile,
                        version = release.tagName
                    )
                }
            } catch (_: CancellationException) {
                if (destFile.exists()) destFile.delete()
                _updateState.value = DesktopUpdateState.Idle
            } catch (e: Exception) {
                if (activeCall?.isCanceled() == true) {
                    if (destFile.exists()) destFile.delete()
                    _updateState.value = DesktopUpdateState.Idle
                } else {
                    _updateState.value = DesktopUpdateState.Error(
                        message = stripLinksFromText(e.localizedMessage ?: "Download failed"),
                        isManualCheck = true
                    )
                }
            } finally {
                activeCall = null
            }
        }
    }

    fun cancelDownload() {
        activeCall?.cancel()
        downloadJob?.cancel()
        _updateState.value = DesktopUpdateState.Idle
    }

    fun launchInstaller(installerFile: File): Boolean {
        if (!installerFile.exists()) return false
        return try {
            val os = System.getProperty("os.name").orEmpty().lowercase()
            if (os.contains("win")) {
                ProcessBuilder(installerFile.absolutePath).start()
            } else if (Desktop.isDesktopSupported() && Desktop.getDesktop().isSupported(Desktop.Action.OPEN)) {
                Desktop.getDesktop().open(installerFile)
            } else {
                ProcessBuilder(installerFile.absolutePath).start()
            }
            true
        } catch (_: Exception) {
            false
        }
    }

    fun dismiss() {
        if (_updateState.value !is DesktopUpdateState.Downloading) {
            _updateState.value = DesktopUpdateState.Idle
        }
    }

    fun close() {
        activeCall?.cancel()
        downloadJob?.cancel()
        client.dispatcher.executorService.shutdown()
        client.connectionPool.evictAll()
    }

    private fun findPlatformAsset(assets: List<DesktopGithubAsset>): DesktopGithubAsset? {
        val os = System.getProperty("os.name").orEmpty().lowercase()
        return when {
            os.contains("win") -> assets.firstOrNull { it.name.endsWith(".exe", ignoreCase = true) }
                ?: assets.firstOrNull { it.name.endsWith(".msi", ignoreCase = true) }
            os.contains("mac") -> assets.firstOrNull { it.name.endsWith(".dmg", ignoreCase = true) }
            else -> assets.firstOrNull { it.name.endsWith(".deb", ignoreCase = true) }
                ?: assets.firstOrNull { it.name.endsWith(".AppImage", ignoreCase = true) }
                ?: assets.firstOrNull { it.name.endsWith(".exe", ignoreCase = true) }
        }
    }
}
