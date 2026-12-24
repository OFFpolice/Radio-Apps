package com.offpolice.webradiobot.desktop

import com.offpolice.webradiobot.shared.UpdateDownloadEngine
import com.offpolice.webradiobot.shared.UpdateDownloadPhase
import com.offpolice.webradiobot.shared.UpdateKind
import com.offpolice.webradiobot.shared.UpdateUtils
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
import okhttp3.OkHttpClient
import okhttp3.Request
import java.awt.Desktop
import java.io.File
import java.net.HttpURLConnection
import java.net.UnknownHostException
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
        val expectedSha256: String?,
        val updateKind: UpdateKind,
        val currentVersion: String,
        val newVersion: String,
        val isManualCheck: Boolean = false
    ) : DesktopUpdateState
    data class UpToDate(
        val currentVersion: String,
        val isManualCheck: Boolean = false
    ) : DesktopUpdateState
    data class Downloading(
        val phase: UpdateDownloadPhase,
        val percentage: Float,
        val downloadedBytes: Long,
        val totalBytes: Long,
        val speedBytesPerSec: Long,
        val etaSeconds: Long,
        val version: String,
        val updateKind: UpdateKind
    ) : DesktopUpdateState
    data class ReadyToInstall(
        val installerFile: File,
        val version: String,
        val updateKind: UpdateKind,
        val sha256Verified: Boolean
    ) : DesktopUpdateState
    data class Error(
        val message: String,
        val isManualCheck: Boolean = false,
        val retryRelease: DesktopGithubRelease? = null,
        val retryAsset: DesktopGithubAsset? = null,
        val retrySha256: String? = null
    ) : DesktopUpdateState
}

/**
 * Checks OFFpolice/Radio-Apps GitHub Releases for newer Desktop versions
 * (including major, minor, patch, and 4-part micro-patch/hotfix releases),
 * downloads the installer with HTTP resume, retries, speed/ETA telemetry,
 * and SHA-256 + magic-header integrity checks before launching it.
 */
class DesktopUpdateManager(
    val currentVersionName: String = DesktopBuildInfo.VERSION_NAME
) {
    companion object {
        private const val LATEST_RELEASE_URL =
            "https://api.github.com/repos/OFFpolice/Radio-Apps/releases/latest"
        private const val DOWNLOAD_BASE =
            "https://github.com/OFFpolice/Radio-Apps/releases/download"

        fun stripLinksFromText(raw: String): String = UpdateUtils.stripLinksFromText(raw)
        fun isNewerVersion(remoteVersion: String, currentVersion: String): Boolean =
            UpdateUtils.isNewerVersion(remoteVersion, currentVersion)
        fun formatBytes(bytes: Long): String = UpdateUtils.formatBytes(bytes)
    }

    private val moshi = Moshi.Builder()
        .addLast(KotlinJsonAdapterFactory())
        .build()

    private val releaseAdapter = moshi.adapter(DesktopGithubRelease::class.java)

    private val client = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .followRedirects(true)
        .followSslRedirects(true)
        .build()

    private val _updateState = MutableStateFlow<DesktopUpdateState>(DesktopUpdateState.Idle)
    val updateState: StateFlow<DesktopUpdateState> = _updateState.asStateFlow()

    @Volatile
    private var cancelRequested = false
    @Volatile
    private var activeConnection: HttpURLConnection? = null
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

                if (UpdateUtils.isNewerVersion(release.tagName, currentVersionName)) {
                    val installerAsset = findPlatformAsset(release.assets)
                    val kind = UpdateUtils.classifyUpdate(release.tagName, currentVersionName)
                    val expectedSha = installerAsset?.let { resolveExpectedSha256(release, it.name) }
                    _updateState.value = DesktopUpdateState.UpdateAvailable(
                        release = release,
                        installerAsset = installerAsset,
                        expectedSha256 = expectedSha,
                        updateKind = kind,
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
                message = UpdateUtils.stripLinksFromText(e.localizedMessage ?: "Update check failed"),
                isManualCheck = isManualCheck
            )
        }
    }

    private fun resolveExpectedSha256(release: DesktopGithubRelease, assetName: String): String? {
        val fromBody = UpdateUtils.extractSha256(release.body.orEmpty(), assetName)
        if (fromBody != null) return fromBody

        val checksumAsset = release.assets.firstOrNull {
            it.name.contains("sha256", ignoreCase = true) && it.name.contains("windows", ignoreCase = true)
        } ?: release.assets.firstOrNull {
            it.name.contains("sha256", ignoreCase = true) || it.name.contains("checksum", ignoreCase = true)
        } ?: return null

        val url = checksumAsset.browserDownloadUrl.takeIf { it.startsWith("https://", ignoreCase = true) }
            ?: return null
        val text = UpdateDownloadEngine.fetchTextUtf8(
            url = url,
            userAgent = "WebRadioBot-Desktop/$currentVersionName"
        ) ?: return null
        return UpdateUtils.extractSha256(text, assetName)
    }

    fun startDownload(
        scope: CoroutineScope,
        release: DesktopGithubRelease,
        asset: DesktopGithubAsset,
        expectedSha256: String? = null
    ) {
        if (_updateState.value is DesktopUpdateState.Downloading) return
        cancelRequested = false
        downloadJob?.cancel()
        downloadJob = scope.launch(Dispatchers.IO) {
            val url = asset.browserDownloadUrl.ifBlank {
                "$DOWNLOAD_BASE/${release.tagName}/${asset.name}"
            }
            val dir = File(System.getProperty("java.io.tmpdir"), "WebRadioBot-Update")
            if (!dir.exists()) dir.mkdirs()
            val safeFileName = asset.name.ifBlank { "webradiobot-setup.exe" }
                .replace(Regex("[^a-zA-Z0-9._-]"), "_")
            val destFile = File(dir, safeFileName)
            val kind = UpdateUtils.classifyUpdate(release.tagName, currentVersionName)
            val expectedFormat = when {
                safeFileName.endsWith(".exe", ignoreCase = true) -> UpdateDownloadEngine.ExpectedFormat.WINDOWS_EXE
                safeFileName.endsWith(".zip", ignoreCase = true) -> UpdateDownloadEngine.ExpectedFormat.ZIP
                else -> UpdateDownloadEngine.ExpectedFormat.ANY
            }

            try {
                val resolvedSha = expectedSha256 ?: resolveExpectedSha256(release, asset.name)
                val shaVerified = UpdateDownloadEngine.downloadWithResumeAndVerify(
                    url = url,
                    destinationFile = destFile,
                    expectedSize = asset.size,
                    expectedSha256 = resolvedSha,
                    expectedFormat = expectedFormat,
                    userAgent = "WebRadioBot-Desktop/$currentVersionName",
                    maxRetries = 3,
                    isCancelled = { cancelRequested },
                    onConnectionCreated = { activeConnection = it },
                    onProgress = { progress ->
                        _updateState.value = DesktopUpdateState.Downloading(
                            phase = progress.phase,
                            percentage = progress.percentage,
                            downloadedBytes = progress.downloadedBytes,
                            totalBytes = progress.totalBytes,
                            speedBytesPerSec = progress.speedBytesPerSec,
                            etaSeconds = progress.etaSeconds,
                            version = release.tagName,
                            updateKind = kind
                        )
                    }
                )

                _updateState.value = DesktopUpdateState.ReadyToInstall(
                    installerFile = destFile,
                    version = release.tagName,
                    updateKind = kind,
                    sha256Verified = shaVerified
                )
            } catch (_: InterruptedException) {
                _updateState.value = DesktopUpdateState.Idle
            } catch (_: CancellationException) {
                _updateState.value = DesktopUpdateState.Idle
            } catch (e: Exception) {
                _updateState.value = DesktopUpdateState.Error(
                    message = UpdateUtils.stripLinksFromText(e.localizedMessage ?: "Download failed"),
                    isManualCheck = true,
                    retryRelease = release,
                    retryAsset = asset,
                    retrySha256 = expectedSha256
                )
            } finally {
                activeConnection = null
            }
        }
    }

    fun cancelDownload() {
        cancelRequested = true
        try {
            activeConnection?.disconnect()
        } catch (_: Exception) {
        }
        downloadJob?.cancel()
        _updateState.value = DesktopUpdateState.Idle
    }

    fun launchInstaller(installerFile: File): Boolean {
        if (!installerFile.exists()) return false
        return try {
            val os = System.getProperty("os.name").orEmpty().lowercase()
            when {
                os.contains("win") && installerFile.name.endsWith(".exe", ignoreCase = true) -> {
                    ProcessBuilder(installerFile.absolutePath).start()
                }
                os.contains("win") && installerFile.name.endsWith(".msi", ignoreCase = true) -> {
                    ProcessBuilder("msiexec", "/i", installerFile.absolutePath).start()
                }
                Desktop.isDesktopSupported() && Desktop.getDesktop().isSupported(Desktop.Action.OPEN) -> {
                    Desktop.getDesktop().open(installerFile)
                }
                else -> {
                    ProcessBuilder(installerFile.absolutePath).start()
                }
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
        cancelRequested = true
        try {
            activeConnection?.disconnect()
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
