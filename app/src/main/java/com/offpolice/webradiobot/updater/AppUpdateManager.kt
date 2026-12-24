package com.offpolice.webradiobot.updater

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.util.Log
import androidx.core.content.FileProvider
import com.offpolice.webradiobot.BuildConfig
import com.offpolice.webradiobot.shared.UpdateDownloadEngine
import com.offpolice.webradiobot.shared.UpdateDownloadPhase
import com.offpolice.webradiobot.shared.UpdateKind
import com.offpolice.webradiobot.shared.UpdateUtils
import com.squareup.moshi.Moshi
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
import retrofit2.Response
import retrofit2.Retrofit
import retrofit2.converter.moshi.MoshiConverterFactory
import retrofit2.http.GET
import java.io.File
import java.net.HttpURLConnection
import java.net.UnknownHostException
import java.util.concurrent.TimeUnit

interface GitHubDataService {
    @GET("repos/OFFpolice/Radio-Apps/releases/latest")
    suspend fun getLatestRelease(): Response<GithubRelease>
}

sealed interface UpdateState {
    data object Idle : UpdateState
    data object Checking : UpdateState
    data class UpdateAvailable(
        val release: GithubRelease,
        val apkAsset: GithubAsset?,
        val expectedSha256: String?,
        val updateKind: UpdateKind,
        val currentVersion: String,
        val newVersion: String,
        val isManualCheck: Boolean = false
    ) : UpdateState
    data class UpToDate(
        val currentVersion: String,
        val isManualCheck: Boolean = false
    ) : UpdateState
    data class Downloading(
        val phase: UpdateDownloadPhase,
        val percentage: Float, // 0.0f .. 1.0f
        val downloadedBytes: Long,
        val totalBytes: Long,
        val speedBytesPerSec: Long,
        val etaSeconds: Long,
        val version: String,
        val updateKind: UpdateKind
    ) : UpdateState
    data class ReadyToInstall(
        val apkFile: File,
        val version: String,
        val updateKind: UpdateKind,
        val sha256Verified: Boolean
    ) : UpdateState
    data class Error(
        val message: String,
        val isManualCheck: Boolean = false,
        val retryRelease: GithubRelease? = null,
        val retryAsset: GithubAsset? = null,
        val retrySha256: String? = null
    ) : UpdateState
}

class AppUpdateManager(private val context: Context) {

    private val moshi = Moshi.Builder().build()

    private val okHttpClient = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .followRedirects(true)
        .followSslRedirects(true)
        .build()

    private val gitHubDataService: GitHubDataService = Retrofit.Builder()
        .baseUrl("https://api.github.com/")
        .client(okHttpClient)
        .addConverterFactory(MoshiConverterFactory.create(moshi))
        .build()
        .create(GitHubDataService::class.java)

    private val _updateState = MutableStateFlow<UpdateState>(UpdateState.Idle)
    val updateState: StateFlow<UpdateState> = _updateState.asStateFlow()

    private val _percentageFlow = MutableStateFlow(0f)
    val percentageFlow: StateFlow<Float> = _percentageFlow.asStateFlow()

    private val _isUpdateInProcessFlow = MutableStateFlow(false)
    val isUpdateInProcessFlow: StateFlow<Boolean> = _isUpdateInProcessFlow.asStateFlow()

    @Volatile
    private var cancelRequested = false
    @Volatile
    private var activeConnection: HttpURLConnection? = null
    private var downloadJob: Job? = null

    val currentVersionName: String
        get() = try {
            val pInfo = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                context.packageManager.getPackageInfo(
                    context.packageName,
                    android.content.pm.PackageManager.PackageInfoFlags.of(0)
                )
            } else {
                @Suppress("DEPRECATION")
                context.packageManager.getPackageInfo(context.packageName, 0)
            }
            pInfo.versionName?.takeIf { it.isNotBlank() } ?: BuildConfig.VERSION_NAME
        } catch (_: Exception) {
            BuildConfig.VERSION_NAME
        }

    suspend fun checkForUpdates(isManualCheck: Boolean = false) = withContext(Dispatchers.IO) {
        if (_isUpdateInProcessFlow.value) return@withContext

        _updateState.value = UpdateState.Checking
        try {
            val response = gitHubDataService.getLatestRelease()
            if (response.isSuccessful && response.body() != null) {
                val release = response.body()!!
                if (isNewerVersion(release.tagName, currentVersionName)) {
                    val apkAsset = release.assets.firstOrNull { it.name.endsWith(".apk", ignoreCase = true) }
                    val kind = UpdateUtils.classifyUpdate(release.tagName, currentVersionName)
                    val expectedSha = apkAsset?.let { resolveExpectedSha256(release, it.name) }

                    _updateState.value = UpdateState.UpdateAvailable(
                        release = release,
                        apkAsset = apkAsset,
                        expectedSha256 = expectedSha,
                        updateKind = kind,
                        currentVersion = currentVersionName,
                        newVersion = release.tagName,
                        isManualCheck = isManualCheck
                    )
                } else {
                    _updateState.value = UpdateState.UpToDate(
                        currentVersion = currentVersionName,
                        isManualCheck = isManualCheck
                    )
                }
            } else {
                _updateState.value = UpdateState.Error(
                    message = "HTTP ${response.code()}",
                    isManualCheck = isManualCheck
                )
            }
        } catch (_: UnknownHostException) {
            _updateState.value = UpdateState.Error(
                message = "No internet connection",
                isManualCheck = isManualCheck
            )
        } catch (e: Exception) {
            Log.e("AppUpdateManager", "Check update error", e)
            _updateState.value = UpdateState.Error(
                message = UpdateUtils.stripLinksFromText(e.localizedMessage ?: "Update check failed"),
                isManualCheck = isManualCheck
            )
        }
    }

    private fun resolveExpectedSha256(release: GithubRelease, assetName: String): String? {
        val fromBody = UpdateUtils.extractSha256(release.body.orEmpty(), assetName)
        if (fromBody != null) return fromBody

        val checksumAsset = release.assets.firstOrNull {
            it.name.contains("sha256", ignoreCase = true) && it.name.contains("android", ignoreCase = true)
        } ?: release.assets.firstOrNull {
            it.name.contains("sha256", ignoreCase = true) || it.name.contains("checksum", ignoreCase = true)
        } ?: return null

        val url = checksumAsset.browserDownloadUrl.takeIf { it.startsWith("https://", ignoreCase = true) }
            ?: return null
        val text = UpdateDownloadEngine.fetchTextUtf8(
            url = url,
            userAgent = "WebRadioBot-Android/$currentVersionName"
        ) ?: return null
        return UpdateUtils.extractSha256(text, assetName)
    }

    fun startDownload(
        coroutineScope: CoroutineScope,
        release: GithubRelease,
        asset: GithubAsset,
        expectedSha256: String? = null
    ) {
        if (_isUpdateInProcessFlow.value) return

        cancelRequested = false
        downloadJob?.cancel()
        downloadJob = coroutineScope.launch(Dispatchers.IO) {
            val downloadUrl = asset.browserDownloadUrl.ifBlank {
                "https://github.com/OFFpolice/Radio-Apps/releases/download/${release.tagName}/${asset.name}"
            }
            val safeFileName = asset.name.ifBlank { "webradiobot-update.apk" }
                .replace(Regex("[^a-zA-Z0-9._-]"), "_")
            val destinationFile = File(context.externalCacheDir ?: context.cacheDir, safeFileName)
            val kind = UpdateUtils.classifyUpdate(release.tagName, currentVersionName)

            try {
                _isUpdateInProcessFlow.value = true
                _percentageFlow.value = 0f

                val resolvedSha = expectedSha256 ?: resolveExpectedSha256(release, asset.name)
                val shaVerified = UpdateDownloadEngine.downloadWithResumeAndVerify(
                    url = downloadUrl,
                    destinationFile = destinationFile,
                    expectedSize = asset.size,
                    expectedSha256 = resolvedSha,
                    expectedFormat = UpdateDownloadEngine.ExpectedFormat.APK,
                    userAgent = "WebRadioBot-Android/$currentVersionName",
                    maxRetries = 3,
                    isCancelled = { cancelRequested },
                    onConnectionCreated = { activeConnection = it },
                    onProgress = { progress ->
                        _percentageFlow.value = progress.percentage
                        _updateState.value = UpdateState.Downloading(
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

                _isUpdateInProcessFlow.value = false
                _percentageFlow.value = 1f
                _updateState.value = UpdateState.ReadyToInstall(
                    apkFile = destinationFile,
                    version = release.tagName,
                    updateKind = kind,
                    sha256Verified = shaVerified
                )

                withContext(Dispatchers.Main) {
                    installApk(destinationFile)
                }
            } catch (_: InterruptedException) {
                _isUpdateInProcessFlow.value = false
                _percentageFlow.value = 0f
                _updateState.value = UpdateState.Idle
            } catch (_: CancellationException) {
                _isUpdateInProcessFlow.value = false
                _percentageFlow.value = 0f
                _updateState.value = UpdateState.Idle
            } catch (e: Exception) {
                Log.e("AppUpdateManager", "Download error", e)
                _isUpdateInProcessFlow.value = false
                _percentageFlow.value = 0f
                _updateState.value = UpdateState.Error(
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
        _isUpdateInProcessFlow.value = false
        _percentageFlow.value = 0f
        _updateState.value = UpdateState.Idle
    }

    fun installApk(apkFile: File): Boolean {
        if (!apkFile.exists()) {
            Log.e("AppUpdateManager", "APK file does not exist: ${apkFile.absolutePath}")
            return false
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            if (!context.packageManager.canRequestPackageInstalls()) {
                try {
                    val settingsIntent = Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES).apply {
                        data = Uri.parse("package:${context.packageName}")
                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    }
                    context.startActivity(settingsIntent)
                } catch (e: Exception) {
                    Log.e("AppUpdateManager", "Cannot open unknown sources settings", e)
                }
                return false
            }
        }

        return try {
            val authority = "${context.packageName}.provider"
            val apkUri = FileProvider.getUriForFile(context, authority, apkFile)

            val installIntent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(apkUri, "application/vnd.android.package-archive")
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(installIntent)
            true
        } catch (e: Exception) {
            Log.e("AppUpdateManager", "Failed to launch installer", e)
            false
        }
    }

    fun dismissUpdate() {
        if (!_isUpdateInProcessFlow.value) {
            _updateState.value = UpdateState.Idle
        }
    }

    companion object {
        @Volatile
        private var instance: AppUpdateManager? = null

        fun getInstance(context: Context): AppUpdateManager {
            return instance ?: synchronized(this) {
                instance ?: AppUpdateManager(context.applicationContext).also { instance = it }
            }
        }

        fun isNewerVersion(remoteVersion: String, currentVersion: String): Boolean =
            UpdateUtils.isNewerVersion(remoteVersion, currentVersion)
    }
}
