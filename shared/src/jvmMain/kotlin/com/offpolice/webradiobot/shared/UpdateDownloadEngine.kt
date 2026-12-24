package com.offpolice.webradiobot.shared

import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.IOException
import java.io.RandomAccessFile
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest
import kotlin.math.max

/**
 * Callback payload reported during download, retry, and integrity verification.
 */
data class DownloadProgress(
    val phase: UpdateDownloadPhase,
    val percentage: Float,
    val downloadedBytes: Long,
    val totalBytes: Long,
    val speedBytesPerSec: Long,
    val etaSeconds: Long
)

/**
 * Shared JVM download & verification engine used by both Android and Desktop updaters
 * (and by the branded Desktop installer).
 *
 * Features:
 * - Resumable HTTP downloads via `Range: bytes=<offset>-` with `.part` temp file
 * - Automatic retry with exponential backoff on transient failures
 * - Smoothed download speed (B/s) and ETA calculation
 * - SHA-256 checksum verification + binary magic-header validation (APK/ZIP/EXE)
 * - Atomic move from `.part` to final destination file
 */
object UpdateDownloadEngine {

    enum class ExpectedFormat {
        APK,
        WINDOWS_EXE,
        ZIP,
        ANY
    }

    fun sha256Of(file: File): String {
        val digest = MessageDigest.getInstance("SHA-256")
        val buffer = ByteArray(32 * 1024)
        FileInputStream(file).use { input ->
            var read: Int
            while (input.read(buffer).also { read = it } != -1) {
                digest.update(buffer, 0, read)
            }
        }
        return digest.digest().joinToString("") { "%02x".format(it) }
    }

    fun hasValidMagicHeader(file: File, format: ExpectedFormat): Boolean {
        if (!file.exists() || file.length() < 4L) return false
        if (format == ExpectedFormat.ANY) return true
        val header = ByteArray(2)
        val read = RandomAccessFile(file, "r").use { it.read(header) }
        if (read < 2) return false
        return when (format) {
            ExpectedFormat.APK, ExpectedFormat.ZIP ->
                header[0] == 0x50.toByte() && header[1] == 0x4B.toByte() // "PK"
            ExpectedFormat.WINDOWS_EXE ->
                header[0] == 0x4D.toByte() && header[1] == 0x5A.toByte() // "MZ"
            ExpectedFormat.ANY -> true
        }
    }

    fun fetchTextUtf8(url: String, userAgent: String, timeoutMs: Int = 12_000): String? {
        if (!url.startsWith("https://", ignoreCase = true)) return null
        return try {
            val conn = (URL(url).openConnection() as HttpURLConnection).apply {
                instanceFollowRedirects = true
                connectTimeout = timeoutMs
                readTimeout = timeoutMs
                setRequestProperty("User-Agent", userAgent)
                setRequestProperty("Accept", "text/plain, */*")
            }
            try {
                if (conn.responseCode in 200..299) {
                    conn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
                } else {
                    null
                }
            } finally {
                conn.disconnect()
            }
        } catch (_: Exception) {
            null
        }
    }

    /**
     * Downloads [url] to [destinationFile] with HTTP resume support, retries, live speed/ETA,
     * and SHA-256 + magic-header integrity checks.
     *
     * Throws [InterruptedException] if [isCancelled] becomes true.
     * Throws [IOException] on unrecoverable download or verification errors.
     */
    fun downloadWithResumeAndVerify(
        url: String,
        destinationFile: File,
        expectedSize: Long = 0L,
        expectedSha256: String? = null,
        expectedFormat: ExpectedFormat = ExpectedFormat.ANY,
        userAgent: String,
        maxRetries: Int = 3,
        isCancelled: () -> Boolean,
        onConnectionCreated: ((HttpURLConnection) -> Unit)? = null,
        onProgress: (DownloadProgress) -> Unit
    ): Boolean {
        if (!url.startsWith("https://", ignoreCase = true)) {
            throw IOException("Insecure download URL rejected")
        }

        destinationFile.parentFile?.let { if (!it.exists()) it.mkdirs() }
        val partFile = File(destinationFile.parentFile, "${destinationFile.name}.part")

        var attempt = 0
        var lastError: Exception? = null

        while (attempt <= maxRetries) {
            if (isCancelled()) throw InterruptedException("Cancelled")
            attempt++

            var conn: HttpURLConnection? = null
            try {
                val existingBytes = if (partFile.exists()) partFile.length() else 0L
                val resumeOffset = if (expectedSize > 0L && existingBytes >= expectedSize) {
                    partFile.delete()
                    0L
                } else {
                    existingBytes
                }

                onProgress(
                    DownloadProgress(
                        phase = UpdateDownloadPhase.CONNECTING,
                        percentage = if (expectedSize > 0L && resumeOffset > 0L) {
                            (resumeOffset.toFloat() / expectedSize.toFloat()).coerceIn(0f, 0.99f)
                        } else 0f,
                        downloadedBytes = resumeOffset,
                        totalBytes = expectedSize,
                        speedBytesPerSec = 0L,
                        etaSeconds = 0L
                    )
                )

                conn = openFollowingRedirects(url, userAgent, resumeOffset)
                onConnectionCreated?.invoke(conn)

                val code = conn.responseCode
                val isPartial = code == HttpURLConnection.HTTP_PARTIAL && resumeOffset > 0L
                if (code !in 200..299 && code != HttpURLConnection.HTTP_PARTIAL) {
                    if (code == 416 && partFile.exists()) {
                        // Range not satisfiable -> restart cleanly
                        partFile.delete()
                        throw IOException("HTTP 416")
                    }
                    throw IOException("HTTP $code")
                }

                val bodyLen = conn.contentLengthLong
                val totalBytes = when {
                    isPartial && bodyLen > 0L -> resumeOffset + bodyLen
                    bodyLen > 0L -> bodyLen
                    expectedSize > 0L -> expectedSize
                    else -> 0L
                }

                var downloaded = if (isPartial) resumeOffset else 0L
                val append = isPartial
                val buffer = ByteArray(16 * 1024)
                var read: Int

                var lastReportTimeMs = System.currentTimeMillis()
                var lastReportBytes = downloaded
                var smoothedSpeed = 0.0

                conn.inputStream.use { input ->
                    FileOutputStream(partFile, append).use { output ->
                        while (input.read(buffer).also { read = it } != -1) {
                            if (isCancelled()) throw InterruptedException("Cancelled")
                            output.write(buffer, 0, read)
                            downloaded += read

                            val now = System.currentTimeMillis()
                            val elapsedMs = now - lastReportTimeMs
                            if (elapsedMs >= 200L || (totalBytes > 0L && downloaded >= totalBytes)) {
                                val deltaBytes = max(0L, downloaded - lastReportBytes)
                                val instantSpeed = if (elapsedMs > 0L) {
                                    (deltaBytes * 1000.0) / elapsedMs.toDouble()
                                } else {
                                    smoothedSpeed
                                }
                                smoothedSpeed = if (smoothedSpeed <= 0.0) {
                                    instantSpeed
                                } else {
                                    smoothedSpeed * 0.65 + instantSpeed * 0.35
                                }
                                val speedLong = smoothedSpeed.toLong()
                                val etaSec = if (totalBytes > downloaded && speedLong > 0L) {
                                    (totalBytes - downloaded) / speedLong
                                } else {
                                    0L
                                }
                                val pct = if (totalBytes > 0L) {
                                    (downloaded.toFloat() / totalBytes.toFloat()).coerceIn(0f, 1f)
                                } else 0f

                                lastReportTimeMs = now
                                lastReportBytes = downloaded
                                onProgress(
                                    DownloadProgress(
                                        phase = UpdateDownloadPhase.DOWNLOADING,
                                        percentage = pct,
                                        downloadedBytes = downloaded,
                                        totalBytes = totalBytes,
                                        speedBytesPerSec = speedLong,
                                        etaSeconds = etaSec
                                    )
                                )
                            }
                        }
                        output.flush()
                    }
                }

                // Verification phase
                onProgress(
                    DownloadProgress(
                        phase = UpdateDownloadPhase.VERIFYING,
                        percentage = 1f,
                        downloadedBytes = downloaded,
                        totalBytes = max(totalBytes, downloaded),
                        speedBytesPerSec = 0L,
                        etaSeconds = 0L
                    )
                )

                if (expectedSize > 0L && partFile.length() != expectedSize) {
                    partFile.delete()
                    throw IOException("Downloaded file size mismatch (${partFile.length()} != $expectedSize)")
                }

                if (!hasValidMagicHeader(partFile, expectedFormat)) {
                    partFile.delete()
                    throw IOException("Corrupted installer package")
                }

                var shaVerified = false
                if (!expectedSha256.isNullOrBlank()) {
                    val actualHash = sha256Of(partFile)
                    if (!actualHash.equals(expectedSha256.trim(), ignoreCase = true)) {
                        partFile.delete()
                        throw IOException("Checksum verification failed (SHA-256 mismatch)")
                    }
                    shaVerified = true
                }

                if (destinationFile.exists()) {
                    destinationFile.delete()
                }
                if (!partFile.renameTo(destinationFile)) {
                    partFile.copyTo(destinationFile, overwrite = true)
                    partFile.delete()
                }

                onProgress(
                    DownloadProgress(
                        phase = UpdateDownloadPhase.READY,
                        percentage = 1f,
                        downloadedBytes = destinationFile.length(),
                        totalBytes = destinationFile.length(),
                        speedBytesPerSec = 0L,
                        etaSeconds = 0L
                    )
                )
                return shaVerified
            } catch (ie: InterruptedException) {
                if (partFile.exists()) partFile.delete()
                throw ie
            } catch (e: Exception) {
                if (isCancelled()) {
                    if (partFile.exists()) partFile.delete()
                    throw InterruptedException("Cancelled")
                }
                lastError = e
                val isFatalIntegrity = e.message?.contains("Checksum", true) == true ||
                    e.message?.contains("Corrupted", true) == true ||
                    e.message?.contains("Insecure", true) == true
                if (isFatalIntegrity || attempt > maxRetries) {
                    throw if (e is IOException) e else IOException(e.message ?: "Download failed", e)
                }
                // Brief exponential backoff before resuming from .part file
                Thread.sleep(600L * attempt)
            } finally {
                conn?.disconnect()
            }
        }
        throw lastError ?: IOException("Download failed")
    }

    private fun openFollowingRedirects(
        startUrl: String,
        userAgent: String,
        rangeStart: Long,
        maxRedirects: Int = 8
    ): HttpURLConnection {
        var currentUrl = startUrl
        repeat(maxRedirects) {
            if (!currentUrl.startsWith("https://", ignoreCase = true)) {
                throw IOException("Redirect to insecure URL rejected")
            }
            val conn = (URL(currentUrl).openConnection() as HttpURLConnection).apply {
                instanceFollowRedirects = false
                connectTimeout = 15_000
                readTimeout = 30_000
                setRequestProperty("User-Agent", userAgent)
                if (rangeStart > 0L) {
                    setRequestProperty("Range", "bytes=$rangeStart-")
                }
            }
            val code = conn.responseCode
            if (code in 300..399) {
                val location = conn.getHeaderField("Location")
                conn.disconnect()
                if (location.isNullOrBlank()) {
                    throw IOException("Invalid redirect response")
                }
                currentUrl = URL(URL(currentUrl), location).toString()
            } else {
                return conn
            }
        }
        throw IOException("Too many redirects")
    }
}
