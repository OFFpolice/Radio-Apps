package com.offpolice.webradiobot.shared

import java.util.Locale

/**
 * Classification of release significance, including 4-part micro-patches / hotfixes.
 */
enum class UpdateKind {
    MAJOR,
    MINOR,
    PATCH,
    MICRO_PATCH
}

/**
 * Multi-stage lifecycle shown during professional update download & verification.
 */
enum class UpdateDownloadPhase {
    CONNECTING,
    DOWNLOADING,
    VERIFYING,
    READY
}

/**
 * Parses versions such as:
 * - v1.0.0
 * - 1.2.3
 * - 1.2.3.4 (micro-patch)
 * - v1.2.3-hotfix.1 (micro-patch)
 * - v2.0.0-beta.2
 */
data class SemanticVersion(
    val major: Int,
    val minor: Int,
    val patch: Int,
    val micro: Int = 0,
    val preRelease: String? = null,
    val raw: String = ""
) : Comparable<SemanticVersion> {

    val isHotfixLabel: Boolean
        get() {
            val p = preRelease?.lowercase(Locale.ROOT).orEmpty()
            return p.contains("hotfix") || p.contains("micro") || p.contains("hf") || p.contains("fix")
        }

    val normalizedDisplay: String
        get() = raw.trim().trimStart('v', 'V').ifBlank {
            if (micro > 0) "$major.$minor.$patch.$micro" else "$major.$minor.$patch"
        }

    override fun compareTo(other: SemanticVersion): Int {
        if (major != other.major) return major.compareTo(other.major)
        if (minor != other.minor) return minor.compareTo(other.minor)
        if (patch != other.patch) return patch.compareTo(other.patch)
        if (micro != other.micro) return micro.compareTo(other.micro)

        val aPre = preRelease?.lowercase(Locale.ROOT).orEmpty()
        val bPre = other.preRelease?.lowercase(Locale.ROOT).orEmpty()
        if (aPre == bPre) return 0
        if (aPre.isEmpty() && bPre.isNotEmpty()) {
            // A hotfix tag on the same numeric base (e.g. 1.0.1-hotfix.1) is newer than 1.0.1
            return if (other.isHotfixLabel) -1 else 1
        }
        if (aPre.isNotEmpty() && bPre.isEmpty()) {
            return if (this.isHotfixLabel) 1 else -1
        }
        return comparePreRelease(aPre, bPre)
    }

    private fun comparePreRelease(a: String, b: String): Int {
        val aParts = a.split('.', '-', '_')
        val bParts = b.split('.', '-', '_')
        val max = maxOf(aParts.size, bParts.size)
        for (i in 0 until max) {
            val ap = aParts.getOrNull(i) ?: return -1
            val bp = bParts.getOrNull(i) ?: return 1
            val ai = ap.toIntOrNull()
            val bi = bp.toIntOrNull()
            val cmp = when {
                ai != null && bi != null -> ai.compareTo(bi)
                else -> ap.compareTo(bp)
            }
            if (cmp != 0) return cmp
        }
        return 0
    }

    companion object {
        fun parse(version: String): SemanticVersion? {
            val cleaned = version.trim().trimStart('v', 'V')
            if (cleaned.isBlank()) return null

            val splitIdx = cleaned.indexOfFirst { it == '-' || it == '+' }
            val corePart = if (splitIdx >= 0) cleaned.substring(0, splitIdx) else cleaned
            val suffix = if (splitIdx >= 0 && cleaned[splitIdx] == '-') {
                cleaned.substring(splitIdx + 1).substringBefore('+').ifBlank { null }
            } else {
                null
            }

            val nums = corePart.split('.').map { it.trim().toIntOrNull() }
            if (nums.isEmpty() || nums.first() == null) return null

            return SemanticVersion(
                major = nums.getOrNull(0) ?: 0,
                minor = nums.getOrNull(1) ?: 0,
                patch = nums.getOrNull(2) ?: 0,
                micro = nums.getOrNull(3) ?: 0,
                preRelease = suffix,
                raw = version.trim()
            )
        }
    }
}

object UpdateUtils {
    private val FullChangelogLineRegex = Regex("(?im)^\\s*\\*{0,2}Full Changelog\\*{0,2}:.*$")
    private val ChecksumLineRegex = Regex("(?im)^\\s*sha[-_]?256\\s*[:=].*$")
    private val MarkdownLinkRegex = Regex("\\[([^\\]]+)]\\(https?://[^)]+\\)")
    private val BareUrlRegex = Regex("https?://\\S+|www\\.\\S+", RegexOption.IGNORE_CASE)
    private val ExtraBlankLinesRegex = Regex("\\n{3,}")
    private val Hex64Regex = Regex("\\b([a-fA-F0-9]{64})\\b")

    /**
     * Compares remote vs current version including 4-part micro-patches and hotfix labels.
     */
    fun isNewerVersion(remoteVersion: String, currentVersion: String): Boolean {
        val remote = SemanticVersion.parse(remoteVersion)
        val current = SemanticVersion.parse(currentVersion)
        if (remote != null && current != null) {
            return remote > current
        }
        val cleanRemote = remoteVersion.trim().trimStart('v', 'V')
        val cleanCurrent = currentVersion.trim().trimStart('v', 'V')
        return cleanRemote.isNotBlank() && cleanCurrent.isNotBlank() && cleanRemote != cleanCurrent
    }

    /**
     * Determines whether an update is a Major, Minor, Patch, or Micro-patch (hotfix).
     */
    fun classifyUpdate(remoteVersion: String, currentVersion: String): UpdateKind {
        val remote = SemanticVersion.parse(remoteVersion) ?: return UpdateKind.PATCH
        val current = SemanticVersion.parse(currentVersion) ?: return UpdateKind.PATCH
        return when {
            remote.major > current.major -> UpdateKind.MAJOR
            remote.minor > current.minor -> UpdateKind.MINOR
            remote.micro > current.micro &&
                remote.major == current.major &&
                remote.minor == current.minor &&
                remote.patch == current.patch -> UpdateKind.MICRO_PATCH
            remote.isHotfixLabel &&
                remote.major == current.major &&
                remote.minor == current.minor &&
                remote.patch == current.patch -> UpdateKind.MICRO_PATCH
            remote.patch > current.patch -> UpdateKind.PATCH
            else -> UpdateKind.MICRO_PATCH
        }
    }

    /**
     * Localization key for displaying the update classification badge.
     */
    fun kindLabelKey(kind: UpdateKind): String = when (kind) {
        UpdateKind.MAJOR -> "update_type_major"
        UpdateKind.MINOR -> "update_type_minor"
        UpdateKind.PATCH -> "update_type_patch"
        UpdateKind.MICRO_PATCH -> "update_type_micro_patch"
    }

    /**
     * Returns a clean changelog free of GitHub URLs, markdown links, Full Changelog rows, and checksum lines.
     */
    fun stripLinksFromText(raw: String): String {
        if (raw.isBlank()) return ""
        return raw
            .replace(FullChangelogLineRegex, "")
            .replace(ChecksumLineRegex, "")
            .replace(MarkdownLinkRegex, "$1")
            .replace(BareUrlRegex, "")
            .replace(Regex(" {2,}"), " ")
            .lines()
            .joinToString("\n") { it.trimEnd() }
            .replace(ExtraBlankLinesRegex, "\n\n")
            .trim()
    }

    /**
     * Extracts a SHA-256 hex digest matching [assetName] from a checksums text file or release body.
     */
    fun extractSha256(text: String, assetName: String): String? {
        if (text.isBlank()) return null
        val target = assetName.trim()
        // First look for lines explicitly mentioning the target asset name (e.g. "<hash>  file.apk")
        val matchingLine = text.lines().firstOrNull { line ->
            target.isNotBlank() && line.contains(target, ignoreCase = true) && Hex64Regex.containsMatchIn(line)
        }
        if (matchingLine != null) {
            return Hex64Regex.find(matchingLine)?.groupValues?.get(1)?.lowercase(Locale.ROOT)
        }
        // Fallback: single checksum line explicitly tagged sha256: <hex>
        val taggedLine = text.lines().firstOrNull { line ->
            line.contains("sha256", ignoreCase = true) && Hex64Regex.containsMatchIn(line)
        }
        return taggedLine?.let { Hex64Regex.find(it)?.groupValues?.get(1)?.lowercase(Locale.ROOT) }
    }

    fun formatBytes(bytes: Long): String {
        if (bytes <= 0L) return "0 MB"
        val mb = bytes.toDouble() / (1024.0 * 1024.0)
        return if (mb >= 1.0) {
            String.format(Locale.US, "%.1f MB", mb)
        } else {
            String.format(Locale.US, "%.0f KB", bytes / 1024.0)
        }
    }

    fun formatSpeed(bytesPerSec: Long): String {
        if (bytesPerSec <= 0L) return ""
        val mb = bytesPerSec.toDouble() / (1024.0 * 1024.0)
        return if (mb >= 1.0) {
            String.format(Locale.US, "%.1f MB/s", mb)
        } else {
            String.format(Locale.US, "%.0f KB/s", bytesPerSec / 1024.0)
        }
    }

    fun formatEta(etaSeconds: Long): String {
        if (etaSeconds <= 0L) return ""
        return when {
            etaSeconds < 60L -> "~${etaSeconds}s"
            etaSeconds < 3600L -> {
                val m = etaSeconds / 60L
                val s = etaSeconds % 60L
                "~${m}m ${s.toString().padStart(2, '0')}s"
            }
            else -> "~${etaSeconds / 3600L}h"
        }
    }
}

/**
 * Single verified fallback station bundled inside the Desktop Installer so users
 * can listen to live radio while installing or updating WebRadioBot.
 */
object InstallerStation {
    const val STREAM_URL = "https://mangoradio.stream.laut.fm/mangoradio"
    const val NAME = "MANGORADIO"
    const val HOMEPAGE = "https://mangoradio.de"

    val defaultStation = SharedStation(
        stationuuid = "mangoradio-installer-default",
        name = NAME,
        url = STREAM_URL,
        urlResolved = STREAM_URL,
        homepage = HOMEPAGE,
        tags = "pop, dance, hits",
        country = "Germany",
        codec = "MP3",
        bitrate = 128
    )
}
