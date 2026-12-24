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
import kotlinx.coroutines.isActive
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
import java.util.Locale
import java.util.concurrent.TimeUnit

data class DesktopGithubRelease(
    val id: Long = 0L,
    val name: String? = null,
    @param:Json(name = "tag_name") val tagName: String = "",
    val body: String? = null,
    val draft: Boolean = false,
    val prerelease: Boolean = false,
    @param:Json(name = "published_at") val publishedAt: String? = null,
    val assets: List<DesktopGithubAsset> = emptyList()
)

data class DesktopGithubAsset(
    val id: Long = 0L,
    val name: String = "",
    val size: Long = 0L,
    @param:Json(name = "content_type") val contentType: String? = null,
    @param:Json(name = "browser_download_url") val browserDownloadUrl: String = ""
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
 * Simple GitHub Releases updater for WebRadioBot Desktop (OFFpolice/Radio-Apps).
 * Downloads the Windows installer (.exe / .msi) over HTTPS and launches it
 * detached after a brief delay so the running app releases file locks cleanly.
 */
class DesktopUpdateManager(
    val currentVersionName: String = DesktopBuildInfo.VERSION_NAME
) {
    companion object {
        private const val LATEST_RELEASE_URL =
            "https://api.github.com/repos/OFFpolice/Radio-Apps/releases/latest"
        private const val DOWNLOAD_BASE =
            "https://github.com/OFFpolice/Radio-Apps/releases/download"

        private val MARKDOWN_LINK_REGEX = Regex("\\[([^\\]]+)]\\([^)]+\\)")
        private val URL_REGEX = Regex("(https?://|www\\.)\\S+", RegexOption.IGNORE_CASE)
        private val FULL_CHANGELOG_LINE_REGEX =
            Regex("(?i).*full\\s+changelog.*", RegexOption.MULTILINE)
        private val MULTI_BLANK_LINE_REGEX = Regex("\\n{3,}")

        fun stripLinksFromText(raw: String): String {
            if (raw.isBlank()) return ""
            val cleaned = raw
                .replace("\r\n", "\n")
                .replace(FULL_CHANGELOG_LINE_REGEX, "")
                .replace(MARKDOWN_LINK_REGEX, "$1")
                .replace(URL_REGEX, "")
                .lines()
                .map { it.trimEnd() }
                .joinToString("\n")
                .replace(MULTI_BLANK_LINE_REGEX, "\n\n")
                .trim()
            return cleaned
        }

        fun isNewerVersion(remoteVersion: String, currentVersion: String): Boolean {
            val remoteParts = parseVersionParts(remoteVersion)
            val currentParts = parseVersionParts(currentVersion)
            val maxLen = maxOf(remoteParts.size, currentParts.size)
            for (i in 0 until maxLen) {
                val r = remoteParts.getOrElse(i) { 0 }
                val c = currentParts.getOrElse(i) { 0 }
                if (r > c) return true
                if (r < c) return false
            }
            return false
        }

        private fun parseVersionParts(raw: String): List<Int> {
            val clean = raw.trim().trimStart('v', 'V').substringBefore('-').substringBefore('+')
            if (clean.isEmpty()) return emptyList()
            return clean.split('.').mapNotNull { it.trim().toIntOrNull() }
        }

        fun formatBytes(bytes: Long): String {
            if (bytes <= 0L) return "0 B"
            return when {
                bytes >= 1024L * 1024L * 1024L ->
                    String.format(Locale.US, "%.2f GB", bytes / (1024.0 * 1024.0 * 1024.0))
                bytes >= 1024L * 1024L ->
                    String.format(Locale.US, "%.1f MB", bytes / (1024.0 * 1024.0))
                bytes >= 1024L ->
                    String.format(Locale.US, "%.0f KB", bytes / 1024.0)
                else -> "$bytes B"
            }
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
    private var cancelRequested = false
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
        cancelRequested = false
        downloadJob?.cancel()

        downloadJob = scope.launch(Dispatchers.IO) {
            val url = asset.browserDownloadUrl.ifBlank {
                "$DOWNLOAD_BASE/${release.tagName}/${asset.name}"
            }
            if (!url.startsWith("https://", ignoreCase = true)) {
                _updateState.value = DesktopUpdateState.Error(
                    message = "Invalid download URL",
                    isManualCheck = true
                )
                return@launch
            }

            val dir = File(System.getProperty("java.io.tmpdir"), "WebRadioBot-Update")
            if (!dir.exists()) dir.mkdirs()
            val safeFileName = asset.name.ifBlank { "webradiobot-setup.exe" }
                .replace(Regex("[^a-zA-Z0-9._-]"), "_")
            val destFile = File(dir, safeFileName)
            if (destFile.exists()) destFile.delete()

            _updateState.value = DesktopUpdateState.Downloading(
                percentage = 0f,
                downloadedBytes = 0L,
                totalBytes = asset.size.coerceAtLeast(0L),
                version = release.tagName
            )

            try {
                val request = Request.Builder()
                    .url(url)
                    .header("User-Agent", "WebRadioBot-Desktop/$currentVersionName")
                    .header("Accept", "application/octet-stream")
                    .build()

                val call = client.newCall(request)
                activeCall = call

                call.execute().use { response ->
                    if (!response.isSuccessful) {
                        throw IOException("HTTP ${response.code}")
                    }
                    val body = response.body ?: throw IOException("Empty response body")
                    val totalBytes = when {
                        body.contentLength() > 0L -> body.contentLength()
                        asset.size > 0L -> asset.size
                        else -> 0L
                    }

                    var downloadedBytes = 0L
                    var lastEmitMs = 0L
                    val buffer = ByteArray(16 * 1024)

                    body.byteStream().use { input ->
                        FileOutputStream(destFile).use { output ->
                            while (true) {
                                if (cancelRequested || !isActive) {
                                    throw CancellationException("Download cancelled")
                                }
                                val read = input.read(buffer)
                                if (read == -1) break
                                output.write(buffer, 0, read)
                                downloadedBytes += read

                                val now = System.currentTimeMillis()
                                if (now - lastEmitMs >= 80L || (totalBytes > 0L && downloadedBytes >= totalBytes)) {
                                    lastEmitMs = now
                                    val progress = if (totalBytes > 0L) {
                                        (downloadedBytes.toFloat() / totalBytes.toFloat()).coerceIn(0f, 1f)
                                    } else {
                                        0f
                                    }
                                    _updateState.value = DesktopUpdateState.Downloading(
                                        percentage = progress,
                                        downloadedBytes = downloadedBytes,
                                        totalBytes = totalBytes,
                                        version = release.tagName
                                    )
                                }
                            }
                            output.flush()
                        }
                    }
                }

                if (cancelRequested || !isActive) {
                    if (destFile.exists()) destFile.delete()
                    _updateState.value = DesktopUpdateState.Idle
                    return@launch
                }

                if (!destFile.exists() || destFile.length() <= 0L) {
                    throw IOException("Downloaded file is empty")
                }

                _updateState.value = DesktopUpdateState.ReadyToInstall(
                    installerFile = destFile,
                    version = release.tagName
                )
            } catch (_: CancellationException) {
                if (destFile.exists()) destFile.delete()
                _updateState.value = DesktopUpdateState.Idle
            } catch (_: UnknownHostException) {
                if (destFile.exists()) destFile.delete()
                if (!cancelRequested) {
                    _updateState.value = DesktopUpdateState.Error(
                        message = "No internet connection",
                        isManualCheck = true
                    )
                }
            } catch (e: Exception) {
                if (destFile.exists()) destFile.delete()
                if (cancelRequested) {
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
        cancelRequested = true
        try {
            activeCall?.cancel()
        } catch (_: Exception) {
        }
        downloadJob?.cancel()
        _updateState.value = DesktopUpdateState.Idle
    }

    fun launchInstaller(installerFile: File): Boolean {
        if (!installerFile.exists() || installerFile.length() <= 0L) return false
        return try {
            val os = System.getProperty("os.name").orEmpty().lowercase()
            when {
                os.contains("win") &&
                    (installerFile.name.endsWith(".exe", ignoreCase = true) ||
                        installerFile.name.endsWith(".msi", ignoreCase = true)) -> {
                    launchWindowsInstallerDetached(installerFile)
                }
                Desktop.isDesktopSupported() && Desktop.getDesktop().isSupported(Desktop.Action.OPEN) -> {
                    Desktop.getDesktop().open(installerFile)
                }
                os.contains("mac") -> {
                    ProcessBuilder("open", installerFile.absolutePath)
                        .redirectOutput(ProcessBuilder.Redirect.DISCARD)
                        .redirectError(ProcessBuilder.Redirect.DISCARD)
                        .start()
                }
                os.contains("linux") -> {
                    ProcessBuilder("xdg-open", installerFile.absolutePath)
                        .redirectOutput(ProcessBuilder.Redirect.DISCARD)
                        .redirectError(ProcessBuilder.Redirect.DISCARD)
                        .start()
                }
                else -> {
                    ProcessBuilder(installerFile.absolutePath)
                        .redirectOutput(ProcessBuilder.Redirect.DISCARD)
                        .redirectError(ProcessBuilder.Redirect.DISCARD)
                        .start()
                }
            }
            true
        } catch (_: Exception) {
            false
        }
    }

    /**
     * Launches the Windows installer via a small .cmd helper in the same folder
     * using `ping -n 3 127.0.0.1 >nul` (works with redirected stdin, unlike `timeout`)
     * so WebRadioBot.exe exits and releases file locks before overwriting files.
     */
    private fun launchWindowsInstallerDetached(installerFile: File) {
        val parentDir = installerFile.parentFile ?: throw IOException("Missing installer directory")
        val launchLine = if (installerFile.name.endsWith(".msi", ignoreCase = true)) {
            "start \"\" msiexec.exe /i \"%~dp0${installerFile.name}\""
        } else {
            "start \"\" \"%~dp0${installerFile.name}\""
        }
        val scriptFile = File(parentDir, "launch_update.cmd")
        scriptFile.writeText(
            "@echo off\r\n" +
                "ping -n 3 127.0.0.1 >nul\r\n" +
                "$launchLine\r\n",
            Charsets.US_ASCII
        )

        ProcessBuilder("cmd.exe", "/c", "call", scriptFile.name)
            .directory(parentDir)
            .redirectInput(ProcessBuilder.Redirect.from(File("NUL")))
            .redirectOutput(ProcessBuilder.Redirect.DISCARD)
            .redirectError(ProcessBuilder.Redirect.DISCARD)
            .start()
    }

    fun reportError(message: String) {
        _updateState.value = DesktopUpdateState.Error(
            message = stripLinksFromText(message),
            isManualCheck = true
        )
    }

    fun dismiss() {
        if (_updateState.value !is DesktopUpdateState.Downloading) {
            _updateState.value = DesktopUpdateState.Idle
        }
    }

    fun close() {
        cancelRequested = true
        try {
            activeCall?.cancel()
        } catch (_: Exception) {
        }
        downloadJob?.cancel()
        client.dispatcher.executorService.shutdown()
        client.connectionPool.evictAll()
    }

    private fun findPlatformAsset(assets: List<DesktopGithubAsset>): DesktopGithubAsset? {
        val os = System.getProperty("os.name").orEmpty().lowercase()
        return when {
            os.contains("win") ->
                assets.firstOrNull {
                    it.name.contains("setup", ignoreCase = true) && it.name.endsWith(".exe", ignoreCase = true)
                }
                    ?: assets.firstOrNull { it.name.endsWith(".exe", ignoreCase = true) }
                    ?: assets.firstOrNull { it.name.endsWith(".msi", ignoreCase = true) }
            os.contains("mac") ->
                assets.firstOrNull { it.name.endsWith(".dmg", ignoreCase = true) }
            else ->
                assets.firstOrNull { it.name.endsWith(".deb", ignoreCase = true) }
                    ?: assets.firstOrNull { it.name.endsWith(".AppImage", ignoreCase = true) }
                    ?: assets.firstOrNull { it.name.endsWith(".exe", ignoreCase = true) }
        }
    }
}
