package com.offpolice.webradiobot.desktop.installer

import com.offpolice.webradiobot.desktop.DesktopBuildInfo
import com.offpolice.webradiobot.desktop.DesktopGithubRelease
import com.offpolice.webradiobot.desktop.DesktopRepository
import com.offpolice.webradiobot.shared.InstallerStation
import com.offpolice.webradiobot.shared.SharedStation
import com.offpolice.webradiobot.shared.UpdateDownloadEngine
import com.offpolice.webradiobot.shared.UpdateDownloadPhase
import com.offpolice.webradiobot.shared.UpdateUtils
import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.io.InputStream
import java.util.concurrent.TimeUnit
import java.util.zip.ZipInputStream

data class InstallerProgress(
    val phaseKey: String,
    val percentage: Float,
    val detail: String = ""
)

/**
 * Handles real installation & in-place patching/updating of WebRadioBot Desktop:
 * - Prefers an embedded offline payload (`webradiobot-payload.zip` next to the installer or in resources)
 * - Falls back to downloading the latest release payload from GitHub Releases with SHA-256 verification
 * - Cleanly closes any running WebRadioBot process before overwriting files
 * - Preserves user data in ~/.webradiobot (favorites, equalizer, theme, language)
 * - Creates Windows Desktop/Start Menu shortcuts and uninstall registry entry (or Linux .desktop entry)
 */
object DesktopInstallerLogic {

    private const val PAYLOAD_FILE_NAME = "webradiobot-payload.zip"
    private const val LATEST_RELEASE_URL =
        "https://api.github.com/repos/OFFpolice/Radio-Apps/releases/latest"

    private val moshi = Moshi.Builder().addLast(KotlinJsonAdapterFactory()).build()
    private val releaseAdapter = moshi.adapter(DesktopGithubRelease::class.java)
    private val client = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .followRedirects(true)
        .build()

    fun isWindows(): Boolean = System.getProperty("os.name").orEmpty().lowercase().contains("win")
    fun isMac(): Boolean = System.getProperty("os.name").orEmpty().lowercase().contains("mac")

    fun defaultInstallDir(): File {
        val home = System.getProperty("user.home")
        return when {
            isWindows() -> {
                val localAppData = System.getenv("LOCALAPPDATA")?.takeIf { it.isNotBlank() }
                    ?: "$home\\AppData\\Local"
                File(localAppData, "WebRadioBot")
            }
            isMac() -> File(home, "Applications/WebRadioBot")
            else -> File(home, ".local/share/WebRadioBot")
        }
    }

    fun hasBundledPayload(): Boolean = findBundledPayloadFile() != null ||
        Thread.currentThread().contextClassLoader.getResource(PAYLOAD_FILE_NAME) != null

    private fun findBundledPayloadFile(): File? {
        val candidates = listOf(
            File(PAYLOAD_FILE_NAME),
            File("app", PAYLOAD_FILE_NAME),
            File(System.getProperty("user.dir"), PAYLOAD_FILE_NAME)
        )
        return candidates.firstOrNull { it.exists() && it.isFile && it.length() > 1024L }
    }

    /**
     * Resolves MANGORADIO live metadata/favicon from Radio Browser API while always keeping
     * the single verified fallback stream https://mangoradio.stream.laut.fm/mangoradio.
     */
    suspend fun resolveMangoRadio(repository: DesktopRepository): SharedStation = withContext(Dispatchers.IO) {
        try {
            repository.discoverServer()
            val results = repository.fetchStations(InstallerStation.NAME, 0, 5)
            val match = results.firstOrNull { it.name.equals(InstallerStation.NAME, ignoreCase = true) }
                ?: results.firstOrNull { it.name.contains(InstallerStation.NAME, ignoreCase = true) }
            if (match != null && match.urlResolved.startsWith("http", ignoreCase = true)) {
                match
            } else {
                InstallerStation.defaultStation
            }
        } catch (_: Exception) {
            InstallerStation.defaultStation
        }
    }

    suspend fun performInstall(
        installDir: File,
        createDesktopShortcut: Boolean,
        createStartMenuShortcut: Boolean,
        isCancelled: () -> Boolean,
        onProgress: (InstallerProgress) -> Unit
    ): Result<File> = withContext(Dispatchers.IO) {
        try {
            onProgress(InstallerProgress("installer_preparing", 0.04f))
            if (!installDir.exists() && !installDir.mkdirs()) {
                return@withContext Result.failure(IOException("Cannot create folder: ${installDir.absolutePath}"))
            }

            // Step 1: Close running WebRadioBot before replacing files during patch/update
            if (isWindows()) {
                onProgress(InstallerProgress("installer_closing_app", 0.08f))
                try {
                    ProcessBuilder("taskkill", "/F", "/IM", "WebRadioBot.exe")
                        .redirectErrorStream(true)
                        .start()
                        .waitFor(5, TimeUnit.SECONDS)
                    Thread.sleep(350L)
                } catch (_: Exception) {
                }
            }

            if (isCancelled()) return@withContext Result.failure(InterruptedException("Cancelled"))

            // Step 2: Locate bundled payload or download latest release package from GitHub
            val bundledFile = findBundledPayloadFile()
            val bundledStream: InputStream? = if (bundledFile == null) {
                Thread.currentThread().contextClassLoader.getResourceAsStream(PAYLOAD_FILE_NAME)
            } else {
                null
            }

            var downloadedTempFile: File? = null
            var installerExeFallback: File? = null

            val payloadZipFile: File? = when {
                bundledFile != null -> bundledFile
                bundledStream != null -> {
                    val tempZip = File(System.getProperty("java.io.tmpdir"), "webradiobot-bundled-payload.zip")
                    onProgress(InstallerProgress("installer_preparing", 0.14f))
                    bundledStream.use { input ->
                        FileOutputStream(tempZip).use { output -> input.copyTo(output) }
                    }
                    downloadedTempFile = tempZip
                    tempZip
                }
                else -> {
                    // Online fallback: fetch latest release from GitHub Releases
                    onProgress(InstallerProgress("installer_downloading_payload", 0.12f))
                    val downloaded = downloadLatestPayload(isCancelled) { pct, detail ->
                        onProgress(InstallerProgress("installer_downloading_payload", 0.12f + pct * 0.48f, detail))
                    }
                    downloadedTempFile = downloaded
                    if (downloaded.name.endsWith(".zip", ignoreCase = true)) {
                        downloaded
                    } else {
                        installerExeFallback = downloaded
                        null
                    }
                }
            }

            if (isCancelled()) {
                downloadedTempFile?.delete()
                return@withContext Result.failure(InterruptedException("Cancelled"))
            }

            // Step 3: Extract ZIP payload (with Zip Slip path-traversal guard) or delegate to downloaded .exe
            val launchedExecutable: File = if (payloadZipFile != null) {
                extractZipSafely(payloadZipFile, installDir, isCancelled) { pct, entryName ->
                    val base = if (bundledFile != null || bundledStream != null) 0.15f else 0.62f
                    val span = if (bundledFile != null || bundledStream != null) 0.72f else 0.25f
                    onProgress(InstallerProgress("installer_extracting", base + pct * span, entryName))
                }
                findExecutable(installDir) ?: File(installDir, if (isWindows()) "WebRadioBot.exe" else "bin/WebRadioBot")
            } else if (installerExeFallback != null) {
                onProgress(InstallerProgress("installer_extracting", 0.85f, installerExeFallback.name))
                if (isWindows()) {
                    val proc = ProcessBuilder(installerExeFallback.absolutePath, "/S").start()
                    proc.waitFor()
                }
                findExecutable(installDir) ?: installerExeFallback
            } else {
                return@withContext Result.failure(IOException("No installer payload available"))
            }

            // Step 4: Shortcuts & registration
            onProgress(InstallerProgress("installer_shortcuts", 0.92f))
            if (isWindows() && launchedExecutable.exists()) {
                if (createDesktopShortcut) {
                    val desktopDir = File(System.getProperty("user.home"), "Desktop")
                    createWindowsShortcut(
                        target = launchedExecutable,
                        shortcutPath = File(desktopDir, "WebRadioBot.lnk"),
                        workingDir = installDir
                    )
                }
                if (createStartMenuShortcut) {
                    val appData = System.getenv("APPDATA")?.takeIf { it.isNotBlank() }
                        ?: "${System.getProperty("user.home")}\\AppData\\Roaming"
                    val menuDir = File(appData, "Microsoft\\Windows\\Start Menu\\Programs\\WebRadioBot")
                    menuDir.mkdirs()
                    createWindowsShortcut(
                        target = launchedExecutable,
                        shortcutPath = File(menuDir, "WebRadioBot.lnk"),
                        workingDir = installDir
                    )
                }
                registerWindowsUninstallEntry(installDir, launchedExecutable, DesktopBuildInfo.VERSION_NAME)
            } else if (!isWindows() && !isMac() && launchedExecutable.exists()) {
                launchedExecutable.setExecutable(true)
                if (createDesktopShortcut) {
                    createLinuxDesktopShortcut(launchedExecutable, installDir)
                }
            }

            downloadedTempFile?.takeIf { it != launchedExecutable }?.delete()
            onProgress(InstallerProgress("installer_complete_title", 1f))
            Result.success(launchedExecutable)
        } catch (ie: InterruptedException) {
            Result.failure(ie)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    private fun downloadLatestPayload(
        isCancelled: () -> Boolean,
        onProgress: (Float, String) -> Unit
    ): File {
        val req = Request.Builder()
            .url(LATEST_RELEASE_URL)
            .header("Accept", "application/vnd.github+json")
            .header("User-Agent", "WebRadioBot-Installer/${DesktopBuildInfo.VERSION_NAME}")
            .build()

        val release = client.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) throw IOException("HTTP ${resp.code}")
            releaseAdapter.fromJson(resp.body?.string().orEmpty())
                ?: throw IOException("Invalid release response")
        }

        val asset = release.assets.firstOrNull {
            it.name.contains("portable", ignoreCase = true) && it.name.endsWith(".zip", ignoreCase = true)
        } ?: release.assets.firstOrNull {
            it.name.endsWith(".zip", ignoreCase = true) && it.name.contains("windows", ignoreCase = true)
        } ?: release.assets.firstOrNull {
            it.name.endsWith(".exe", ignoreCase = true)
        } ?: throw IOException("No Desktop package found in release ${release.tagName}")

        val checksumAsset = release.assets.firstOrNull {
            it.name.contains("sha256", ignoreCase = true) && it.name.contains("windows", ignoreCase = true)
        } ?: release.assets.firstOrNull {
            it.name.contains("sha256", ignoreCase = true) || it.name.contains("checksum", ignoreCase = true)
        }
        val expectedSha = UpdateUtils.extractSha256(release.body.orEmpty(), asset.name)
            ?: checksumAsset?.browserDownloadUrl?.let { url ->
                UpdateDownloadEngine.fetchTextUtf8(url, "WebRadioBot-Installer/${DesktopBuildInfo.VERSION_NAME}")
                    ?.let { UpdateUtils.extractSha256(it, asset.name) }
            }

        val destDir = File(System.getProperty("java.io.tmpdir"), "WebRadioBot-Setup")
        destDir.mkdirs()
        val safeName = asset.name.replace(Regex("[^a-zA-Z0-9._-]"), "_")
        val destFile = File(destDir, safeName)
        val format = if (safeName.endsWith(".zip", ignoreCase = true)) {
            UpdateDownloadEngine.ExpectedFormat.ZIP
        } else {
            UpdateDownloadEngine.ExpectedFormat.WINDOWS_EXE
        }

        UpdateDownloadEngine.downloadWithResumeAndVerify(
            url = asset.browserDownloadUrl,
            destinationFile = destFile,
            expectedSize = asset.size,
            expectedSha256 = expectedSha,
            expectedFormat = format,
            userAgent = "WebRadioBot-Installer/${DesktopBuildInfo.VERSION_NAME}",
            maxRetries = 3,
            isCancelled = isCancelled,
            onProgress = { p ->
                val info = buildList {
                    if (p.totalBytes > 0L) {
                        add("${UpdateUtils.formatBytes(p.downloadedBytes)} / ${UpdateUtils.formatBytes(p.totalBytes)}")
                    }
                    val speed = UpdateUtils.formatSpeed(p.speedBytesPerSec)
                    if (speed.isNotEmpty()) add(speed)
                    val eta = UpdateUtils.formatEta(p.etaSeconds)
                    if (eta.isNotEmpty()) add(eta)
                    if (p.phase == UpdateDownloadPhase.VERIFYING) add("SHA-256...")
                }.joinToString(" • ")
                onProgress(p.percentage, info)
            }
        )
        return destFile
    }

    private fun extractZipSafely(
        zipFile: File,
        destDir: File,
        isCancelled: () -> Boolean,
        onProgress: (Float, String) -> Unit
    ) {
        val canonicalDest = destDir.canonicalFile
        val totalSize = zipFile.length().coerceAtLeast(1L)
        var processed = 0L

        ZipInputStream(zipFile.inputStream().buffered()).use { zis ->
            var entry = zis.nextEntry
            val buffer = ByteArray(16 * 1024)
            while (entry != null) {
                if (isCancelled()) throw InterruptedException("Cancelled")

                val outFile = File(canonicalDest, entry.name)
                val canonicalOut = outFile.canonicalFile
                if (!canonicalOut.path.startsWith(canonicalDest.path + File.separator) &&
                    canonicalOut != canonicalDest
                ) {
                    throw IOException("Blocked unsafe archive entry: ${entry.name}")
                }

                if (entry.isDirectory) {
                    canonicalOut.mkdirs()
                } else {
                    canonicalOut.parentFile?.mkdirs()
                    FileOutputStream(canonicalOut).use { out ->
                        var read: Int
                        while (zis.read(buffer).also { read = it } != -1) {
                            out.write(buffer, 0, read)
                            processed += read
                        }
                    }
                    if (!isWindows() && (entry.name.endsWith("/WebRadioBot") || entry.name.endsWith(".sh"))) {
                        canonicalOut.setExecutable(true)
                    }
                }
                val pct = (processed.toFloat() / (totalSize * 2.2f)).coerceIn(0f, 0.99f)
                onProgress(pct, entry.name.substringAfterLast('/'))
                zis.closeEntry()
                entry = zis.nextEntry
            }
        }
        onProgress(1f, "")
    }

    private fun findExecutable(installDir: File): File? {
        val directCandidates = listOf(
            File(installDir, "WebRadioBot.exe"),
            File(installDir, "WebRadioBot/WebRadioBot.exe"),
            File(installDir, "bin/WebRadioBot"),
            File(installDir, "WebRadioBot/bin/WebRadioBot")
        )
        return directCandidates.firstOrNull { it.exists() && it.isFile }
            ?: installDir.walkTopDown().maxDepth(3).firstOrNull {
                it.isFile && it.name.equals(if (isWindows()) "WebRadioBot.exe" else "WebRadioBot", ignoreCase = true)
            }
    }

    private fun createWindowsShortcut(target: File, shortcutPath: File, workingDir: File) {
        try {
            val esc = { s: String -> s.replace("'", "''") }
            val script = """
                ${'$'}ws = New-Object -ComObject WScript.Shell
                ${'$'}s = ${'$'}ws.CreateShortcut('${esc(shortcutPath.absolutePath)}')
                ${'$'}s.TargetPath = '${esc(target.absolutePath)}'
                ${'$'}s.WorkingDirectory = '${esc(workingDir.absolutePath)}'
                ${'$'}s.IconLocation = '${esc(target.absolutePath)},0'
                ${'$'}s.Save()
            """.trimIndent()
            ProcessBuilder("powershell", "-NoProfile", "-ExecutionPolicy", "Bypass", "-Command", script)
                .redirectErrorStream(true)
                .start()
                .waitFor(10, TimeUnit.SECONDS)
        } catch (_: Exception) {
        }
    }

    private fun registerWindowsUninstallEntry(installDir: File, executable: File, version: String) {
        try {
            val key = "HKCU\\Software\\Microsoft\\Windows\\CurrentVersion\\Uninstall\\WebRadioBot"
            val commands = listOf(
                listOf("reg", "add", key, "/v", "DisplayName", "/t", "REG_SZ", "/d", "WebRadioBot", "/f"),
                listOf("reg", "add", key, "/v", "DisplayVersion", "/t", "REG_SZ", "/d", version, "/f"),
                listOf("reg", "add", key, "/v", "Publisher", "/t", "REG_SZ", "/d", "OFFpolice", "/f"),
                listOf("reg", "add", key, "/v", "InstallLocation", "/t", "REG_SZ", "/d", installDir.absolutePath, "/f"),
                listOf("reg", "add", key, "/v", "DisplayIcon", "/t", "REG_SZ", "/d", executable.absolutePath, "/f"),
                listOf("reg", "add", key, "/v", "NoModify", "/t", "REG_DWORD", "/d", "1", "/f"),
                listOf("reg", "add", key, "/v", "NoRepair", "/t", "REG_DWORD", "/d", "1", "/f")
            )
            commands.forEach { cmd ->
                ProcessBuilder(cmd).redirectErrorStream(true).start().waitFor(5, TimeUnit.SECONDS)
            }
        } catch (_: Exception) {
        }
    }

    private fun createLinuxDesktopShortcut(executable: File, installDir: File) {
        try {
            val appsDir = File(System.getProperty("user.home"), ".local/share/applications")
            appsDir.mkdirs()
            val desktopFile = File(appsDir, "webradiobot.desktop")
            desktopFile.writeText(
                """
                [Desktop Entry]
                Type=Application
                Name=WebRadioBot
                Comment=Internet Radio Player
                Exec="${executable.absolutePath}"
                Path=${installDir.absolutePath}
                Terminal=false
                Categories=AudioVideo;Audio;Music;
                """.trimIndent() + "\n"
            )
        } catch (_: Exception) {
        }
    }

    fun launchApp(executable: File) {
        try {
            if (executable.exists()) {
                ProcessBuilder(executable.absolutePath)
                    .directory(executable.parentFile)
                    .start()
            }
        } catch (_: Exception) {
        }
    }

    fun close() {
        client.dispatcher.executorService.shutdown()
        client.connectionPool.evictAll()
    }
}
