package com.offpolice.webradiobot.shared

import java.net.URLEncoder
import java.nio.charset.StandardCharsets

fun extractTopThreeTags(tags: String?): Triple<String?, String?, String?> {
    if (tags.isNullOrBlank()) return Triple(null, null, null)
    var t1: String? = null
    var t2: String? = null
    var t3: String? = null
    var start = 0
    var count = 0
    val len = tags.length
    for (i in 0..len) {
        if (i == len || tags[i] == ',') {
            if (i > start) {
                val part = tags.substring(start, i).trim()
                if (part.isNotEmpty()) {
                    if (count == 0) {
                        t1 = part
                        count = 1
                    } else if (count == 1 && part != t1) {
                        t2 = part
                        count = 2
                    } else if (count == 2 && part != t1 && part != t2) {
                        t3 = part
                        count = 3
                        break
                    }
                }
            }
            start = i + 1
        }
    }
    return Triple(t1, t2, t3)
}

fun isValidFaviconUrl(url: String?): Boolean {
    if (url.isNullOrBlank()) return false
    val trimmed = url.trim()
    if (!trimmed.startsWith("http://", ignoreCase = true) &&
        !trimmed.startsWith("https://", ignoreCase = true)
    ) {
        return false
    }
    val host = trimmed.substringAfter("://")
    return host.length >= 4 && host.contains('.')
}

data class SharedRadioServer(
    val name: String,
    val ip: String? = null
)

data class SharedStation(
    val changeid: String? = null,
    val stationuuid: String? = null,
    val name: String,
    val url: String? = null,
    val urlResolved: String,
    val homepage: String? = null,
    val favicon: String? = null,
    val tags: String? = null,
    val country: String? = null,
    val language: String? = null,
    val votes: Int? = null,
    val codec: String? = null,
    val bitrate: Int? = null
) {
    val stableKey: String
        get() = stationuuid?.takeIf { it.isNotBlank() } ?: urlResolved

    val topTags: Triple<String?, String?, String?> by lazy(LazyThreadSafetyMode.NONE) {
        extractTopThreeTags(tags)
    }

    val streamSpec: String?
        get() {
            val cleanCodec = codec?.trim()?.uppercase()?.takeIf { it.isNotEmpty() }
            val cleanBitrate = bitrate?.takeIf { it > 0 }?.let { "$it kbps" }
            return listOfNotNull(cleanCodec, cleanBitrate).joinToString(" • ").ifEmpty { null }
        }
}

enum class SharedPlaybackState {
    IDLE,
    BUFFERING,
    PLAYING,
    PAUSED,
    ERROR
}

enum class SharedLanguageSetting {
    AUTO,
    EN,
    RU,
    UK,
    JA,
    KO,
    ZH_CN,
    ZH_TW
}

enum class SharedThemeSetting {
    SYSTEM,
    LIGHT,
    DARK
}

object RadioBrowserEndpoints {
    const val SERVERS_URL = "https://all.api.radio-browser.info/json/servers"
    const val FALLBACK_SERVER = "https://de1.api.radio-browser.info"
    const val PAGE_SIZE = 25

    fun searchUrl(baseServer: String): String =
        "${baseServer.trimEnd('/')}/json/stations/search"
}

object WebRadioLinks {
    const val TELEGRAM = "https://t.me/OFFpolice"
    const val X_TWITTER = "https://x.com/OFFpolice2077"
    const val INSTAGRAM = "https://www.instagram.com/offpolice2077"
    const val TELEGRAM_APP = "https://t.me/Web_radio_bot/app"
    const val RADIO_BROWSER_API = "https://api.radio-browser.info/"

    fun googleSearch(query: String): String =
        "https://www.google.com/search?q=${encodeQuery(query)}"

    fun youtubeSearch(query: String): String =
        "https://www.youtube.com/results?search_query=${encodeQuery(query)}"

    fun youtubeMusicSearch(query: String): String =
        "https://music.youtube.com/search?q=${encodeQuery(query)}"

    private fun encodeQuery(query: String): String =
        URLEncoder.encode(query.trim(), StandardCharsets.UTF_8.name())
}
