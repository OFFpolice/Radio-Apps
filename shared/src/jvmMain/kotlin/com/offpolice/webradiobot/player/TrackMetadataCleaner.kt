package com.offpolice.webradiobot.player

import java.util.regex.Pattern

data class CleanedTrackInfo(
    val artist: String?,
    val title: String
)

/**
 * Cleans noisy radio stream metadata (ICY StreamTitle, ExoPlayer MediaMetadata)
 * by stripping wrappers, URLs, promo phrases, bitrate/format badges, video upload
 * tags, station echoes, file extensions, and stray punctuation while preserving
 * legitimate song descriptors such as (Remix), (feat. ...), (Acoustic), and (Live).
 */
object TrackMetadataCleaner {

    private fun ciRegex(pattern: String): Regex =
        Pattern.compile(pattern, Pattern.CASE_INSENSITIVE or Pattern.UNICODE_CASE).toRegex()

    private val CONTROL_CHARS_REGEX =
        Regex("[\\u0000-\\u001F\\u007F-\\u009F\\u200B-\\u200F\\uFEFF\\uFFFD]")
    private val HTML_TAG_REGEX = Regex("<[^>]{1,120}>")
    private val NUMERIC_ENTITY_REGEX = Regex("&#(\\d{1,7});")
    private val HEX_ENTITY_REGEX = Regex("&#[xX]([0-9a-fA-F]{1,6});")

    // Wrapper/telemetry attributes appended by Shoutcast, TuneIn, iHeart, Icecast servers
    private val STREAM_TITLE_WRAPPER_REGEX = ciRegex(
        """\bStreamTitle\s*=\s*(['"])(.*?)\1"""
    )
    private val KEY_VALUE_TAIL_REGEX = ciRegex(
        """[\s\-–—|•·/]*\b(?:song_spot|mediabaseid|itunestrackid|amgtrackid|amgartistid|taid|tpid|cartcutid|played_at|duration|length|url|ad|spot|type)\s*=\s*(?:"[^"]*"|'[^']*'|[^\s;,]+)"""
    )
    private val TEXT_ATTR_REGEX = ciRegex(
        """\btext\s*=\s*(['"])(.*?)\1"""
    )
    private val LEADING_TEXT_ATTR_REMOVAL_REGEX = ciRegex(
        """[\s\-–—|•·/]+\btext\s*=\s*(?:"[^"]*"|'[^']*')"""
    )

    // Leading labels injected by radio automation software
    private val LEADING_LABEL_REGEX = ciRegex(
        """^(?:now\s+(?:playing|on\s+air)|on\s+air|currently\s+playing|playing\s+now|playing|track|song|artist|title|сейчас\s+(?:играет|в\s+эфире)|в\s+эфире|играет|трек|песня|зараз\s+(?:грає|в\s+ефірі)|в\s+ефірі|грає|曲名|再生中|현재\s*재생|正在播放|現正播放)\s*[:：\-–—|]+\s*"""
    )

    // URLs, email addresses, and bare domain names
    private val URL_REGEX = ciRegex("""\b(?:https?://|www\.)\S+""")
    private val EMAIL_REGEX = ciRegex("""\b[\w.+\-]+@[\w\-]+\.[\w.\-]+\b""")
    private val DOMAIN_ONLY_REGEX = ciRegex(
        """^(?:https?://)?(?:www\.)?[a-z0-9\-]+(?:\.[a-z0-9\-]+)*\.(?:com|net|org|ru|ua|by|kz|fm|am|io|tv|de|fr|uk|eu|info|online|radio|live|music|site|club|me|co|cc|app)(?:/\S*)?$"""
    )
    private val INLINE_DOMAIN_REGEX = ciRegex(
        """\s+(?:at\s+|on\s+|на\s+)?(?:www\.)?[a-z0-9\-]+\.(?:com|net|org|ru|ua|by|kz|fm|am|io|tv|de|fr|uk|eu|info|online|radio|live|music|site|club)(?:/\S*)?(?=\s|$)"""
    )

    // Trailing promo / broadcast slogans
    private val TRAILING_PROMO_REGEX = ciRegex(
        """[\s\-–—|•·/]+(?:listen\s+(?:at|on|live\s+at|online)|powered\s+by|streaming\s+(?:from|at|on)|broadcasting\s+(?:from|at|on)|follow\s+us|visit(?:\s+us)?|download\s+(?:at|now|free)|free\s+download|buy\s+(?:now|on|it)|available\s+on|слушайте\s+(?:на|в|онлайн)|слухайте\s+(?:на|в|онлайн)|прямой\s+эфир\s+на|сайт\s+радио|больше\s+(?:музыки\s+)?на)\b.*$"""
    )

    // Bracketed / parenthesized noise tags: (), [], {} (escaped for Android ICU4C regex engine)
    private val BRACKET_GROUP_REGEX = Regex("""\(([^()]*)\)|\[([^\[\]]*)\]|\{([^\{\}]*)\}""")

    private val BRACKET_JUNK_CONTENT_REGEX = ciRegex(
        """^(?:\s*(?:""" +
            // URLs and domains
            """https?://\S+|www\.\S+|[a-z0-9\-]+(?:\.[a-z0-9\-]+)*\.(?:com|net|org|ru|ua|by|kz|fm|am|io|tv|de|fr|uk|eu|info|online|radio|live|music|site|club)(?:/\S*)?|""" +
            // Bitrate, sample rate, codecs, audio badges
            """\d{2,4}\s*(?:kbps|kbit/s|kb/s|k|khz|hz|bit)|(?:44\.1|48|96)\s*khz|mp3|aac\+?|flac|ogg|opus|wav|wma|m4a|stereo|mono|hq|hd|uhd|fhd|4k|8d|hi\-?fi|lossless|web(?:\s*stream)?|""" +
            // Durations like 03:45 or 1:02:03
            """\d{1,2}:\d{2}(?::\d{2})?|""" +
            // Radio / broadcast / station tags
            """on\s*air|now\s*playing|live\s*stream|radio\s*stream|stream(?:ing)?|broadcast(?:ing)?|live\s+on\s+air|direct\s+live|прямой\s+эфир|прямий\s+ефір|в\s+эфире|в\s+ефірі|онлайн|реклама|джингл|без\s+рекламы|ad|ads|commercial|jingle|promo|station\s*id|sweeper|bumper|id|""" +
            // Video / upload / platform tags
            """official(?:\s+(?:music\s+)?(?:video|audio|lyric(?:s)?\s+video|visualizer|hd(?:\s+video)?|4k(?:\s+video)?|mv|m/v|pv|clip|stream|premiere|клип|видео|аудио))?|""" +
            """music\s+video|lyric(?:s)?(?:\s+video)?|visualizer|audio\s+only|full\s+(?:video|audio|track|song|version)|hd\s+video|4k\s+video|video|audio|mv|m/v|pv|clip|""" +
            """explicit|clean|dirty|free\s+download|download|buy\s+on\s+.*|available\s+on\s+.*|listen\s+(?:on|at)\s+.*|powered\s+by\s+.*|follow\s+us.*|premiere|exclusive|new(?:\s+track|\s+song)?|""" +
            """официальн(?:ое|ый|ая)\s+(?:видео|клип|аудио|лирик\-?видео)|офіційне\s+(?:відео|аудіо)|офіційний\s+кліп|клип|кліп|видео|відео|текст\s+песни|премьера(?:\s+(?:клипа|трека|песни))?|прем'єра(?:\s+(?:кліпу|треку|пісні))?|новинка|скачать|бесплатно|слушайте\s+на\s+.*|слухайте\s+на\s+.*""" +
            """)\s*(?:[,|/•·\-]\s*)?)+$"""
    )

    // Trailing audio file extensions accidentally left in Shoutcast/Icecast filenames
    private val FILE_EXTENSION_REGEX = ciRegex("""\.(?:mp3|aac|flac|ogg|m4a|wav|wma|opus|m3u8?)\s*$""")

    // Trailing standalone bitrate/format badges like " - 128 kbps" or " 320kbps"
    private val TRAILING_TECH_REGEX = ciRegex(
        """[\s\-–—|•·]+\b(?:\d{2,4}\s*(?:kbps|kbit/s|kb/s)|mp3|aac\+?|flac|hq|hd)\s*$"""
    )

    // Radio frequency identifiers like "104.5 FM" or "98,2 fm"
    private val FREQUENCY_ONLY_REGEX = ciRegex("""^\s*\d{2,3}(?:[.,]\d{1,2})?\s*(?:fm|am|мгц|mhz)\s*$""")

    // Decorative symbols and emojis injected by stations (alternation avoids surrogate pairs in [...])
    private val DECORATIVE_SYMBOLS_REGEX = Regex(
        """(?:🎵|🎶|🎧|📻|🔥|🔴|⭐|[♪♫♬♩▶►●★☆✦✧❖◄▸◂▪▫■□◆◇•¦])+"""
    )

    private val MULTI_SEGMENT_SPLIT_REGEX = Regex("""\s+(?:\||::|•|¦|~)\s+|\s*//\s*|\s*::\s*""")
    private val MULTI_SPACE_REGEX = Regex("""\s{2,}""")
    private val DUPLICATE_DASH_REGEX = Regex("""\s*[\-–—]{2,}\s*""")
    private val EDGE_PUNCTUATION_REGEX = Regex("""^[\s\-–—_|:;,.~·•¦/»«"“”„`]+|[\s\-–—_|:;,.~·•¦/»«"“”„`]+$""")
    private val UNDERSCORE_SEPARATOR_REGEX = Regex("""_+""")
    private val DASH_SEGMENT_SPLIT_REGEX = Regex("""\s+[\-–—―]\s+""")

    private val ARTIST_TITLE_SEPARATORS = listOf(" — ", " – ", " - ", " ― ", " -", "- ")

    private val JUNK_ONLY_VALUES = setOf(
        "unknown",
        "unknown artist",
        "unknown title",
        "unknown track",
        "no artist",
        "no title",
        "no metadata",
        "no track",
        "untitled",
        "various",
        "various artists",
        "n/a",
        "na",
        "none",
        "null",
        "undefined",
        "default",
        "web radio",
        "webradio",
        "radio",
        "stream",
        "live",
        "live stream",
        "on air",
        "now playing",
        "ad",
        "ads",
        "advert",
        "advertising",
        "commercial",
        "commercial break",
        "jingle",
        "promo",
        "station id",
        "sweeper",
        "bumper",
        "reklama",
        "реклама",
        "джингл",
        "промо",
        "эфир",
        "прямой эфир",
        "в эфире",
        "прямий ефір",
        "в ефірі",
        "неизвестно",
        "неизвестный исполнитель",
        "неизвестный трек",
        "без названия"
    )

    fun clean(
        rawTitle: String?,
        explicitArtist: String? = null,
        stationName: String? = null
    ): CleanedTrackInfo? {
        val normalizedStation = stationName?.let { basicNormalize(it) }?.takeIf { it.length >= 3 }

        val cleanedRaw = rawTitle?.let { preprocessString(it, normalizedStation) }.orEmpty()
        val cleanedExplicitArtist = explicitArtist
            ?.let { preprocessString(it, normalizedStation) }
            ?.takeIf { it.isNotBlank() && !isJunkValue(it, normalizedStation) }

        if (cleanedRaw.isBlank()) {
            return null
        }

        // If explicit artist is already provided separately and rawTitle doesn't echo it, use directly
        if (cleanedExplicitArtist != null) {
            val titleWithoutEcho = stripArtistEcho(cleanedRaw, cleanedExplicitArtist)
                .let { stripEdges(it) }
            if (isJunkValue(titleWithoutEcho, normalizedStation)) {
                return null
            }
            return CleanedTrackInfo(
                artist = cleanedExplicitArtist,
                title = titleWithoutEcho
            )
        }

        // Split Artist - Title, while stripping leading/trailing station name chunks if multiple dashes exist
        val splitParts = splitArtistAndTitle(cleanedRaw, normalizedStation)
        if (splitParts != null) {
            var (artist, title) = splitParts
            artist = postCleanPart(artist, normalizedStation)
            title = postCleanPart(title, normalizedStation)

            val artistIsJunk = artist.isBlank() || isJunkValue(artist, normalizedStation)
            val titleIsJunk = title.isBlank() || isJunkValue(title, normalizedStation)

            return when {
                !artistIsJunk && !titleIsJunk -> {
                    if (artist.equals(title, ignoreCase = true)) {
                        CleanedTrackInfo(artist = null, title = title)
                    } else {
                        CleanedTrackInfo(artist = artist, title = title)
                    }
                }
                artistIsJunk && !titleIsJunk -> CleanedTrackInfo(artist = null, title = title)
                !artistIsJunk && titleIsJunk -> CleanedTrackInfo(artist = null, title = artist)
                else -> null
            }
        }

        val finalTitle = postCleanPart(cleanedRaw, normalizedStation)
        if (finalTitle.isBlank() || isJunkValue(finalTitle, normalizedStation)) {
            return null
        }
        return CleanedTrackInfo(artist = null, title = finalTitle)
    }

    private fun preprocessString(input: String, stationName: String?): String {
        var s = input

        // 1. Strip control characters and decode HTML entities
        s = CONTROL_CHARS_REGEX.replace(s, " ")
        s = decodeHtmlEntities(s)
        s = HTML_TAG_REGEX.replace(s, " ")

        // 2. Handle Shoutcast / TuneIn / iHeart wrapper attributes
        val streamTitleMatch = STREAM_TITLE_WRAPPER_REGEX.find(s)
        if (streamTitleMatch != null) {
            s = streamTitleMatch.groupValues[2]
        }

        // Remove telemetry attributes such as song_spot="M", MediaBaseId="123", etc.
        s = KEY_VALUE_TAIL_REGEX.replace(s, " ")

        val textAttrMatch = TEXT_ATTR_REGEX.find(s)
        if (textAttrMatch != null) {
            val beforeAttr = s.substring(0, textAttrMatch.range.first)
                .trim()
                .trimEnd('-', '–', '—', '|', ';', ',')
                .trim()
            val insideText = textAttrMatch.groupValues[2].trim()
            s = when {
                beforeAttr.isNotBlank() && insideText.isBlank() -> beforeAttr
                beforeAttr.isNotBlank() && insideText.isNotBlank() &&
                    beforeAttr.equals(insideText, ignoreCase = true) -> beforeAttr
                beforeAttr.isNotBlank() && insideText.isNotBlank() &&
                    ARTIST_TITLE_SEPARATORS.none { beforeAttr.contains(it) } &&
                    ARTIST_TITLE_SEPARATORS.none { insideText.contains(it) } -> {
                    "$beforeAttr - $insideText"
                }
                beforeAttr.isNotBlank() && insideText.isNotBlank() -> beforeAttr
                insideText.isNotBlank() -> insideText
                else -> LEADING_TEXT_ATTR_REMOVAL_REGEX.replace(s, " ")
            }
        }

        // 3. Remove trailing semicolons leftover from StreamTitle format
        s = s.trim().trimEnd(';').trim()

        // 4. Replace underscores if they act as word separators (e.g., "Daft_Punk_-_Get_Lucky")
        if (s.contains('_')) {
            val spaceCount = s.count { it == ' ' }
            val underscoreCount = s.count { it == '_' }
            if (spaceCount == 0 || underscoreCount >= 2 || s.contains("_-_")) {
                s = UNDERSCORE_SEPARATOR_REGEX.replace(s, " ")
            }
        }

        // 5. Remove decorative emojis / musical symbols
        s = DECORATIVE_SYMBOLS_REGEX.replace(s, " ")

        // 6. Collapse whitespace and unwrap matching outer quotes
        s = MULTI_SPACE_REGEX.replace(s, " ").trim()
        s = unwrapOuterQuotes(s)

        // 7. Strip leading radio automation labels ("Now Playing:", "В эфире:", etc.)
        s = LEADING_LABEL_REGEX.replace(s, "").trim()

        // 8. Strip URLs, emails, and promo clauses
        s = URL_REGEX.replace(s, " ")
        s = EMAIL_REGEX.replace(s, " ")
        s = TRAILING_PROMO_REGEX.replace(s, "")

        // 9. Remove noisy bracketed/parenthesized segments (run iteratively for adjacent groups)
        s = removeJunkBrackets(s, stationName)

        // 10. Split multi-segment tags separated by " | ", " :: ", " • ", " // " and drop junk segments
        s = filterMultiSegments(s, stationName)

        // 11. Strip inline bare domain names, file extensions, and trailing bitrate/format tokens
        s = INLINE_DOMAIN_REGEX.replace(s, " ")
        s = FILE_EXTENSION_REGEX.replace(s, "")
        s = TRAILING_TECH_REGEX.replace(s, "")

        // 12. Strip station name prefix/suffix if present
        if (stationName != null) {
            s = stripStationEcho(s, stationName)
        }

        // 13. Normalize repeated dashes and spaces
        s = DUPLICATE_DASH_REGEX.replace(s, " - ")
        s = MULTI_SPACE_REGEX.replace(s, " ").trim()
        s = unwrapOuterQuotes(s)
        s = stripEdges(s)

        return s
    }

    private fun postCleanPart(part: String, stationName: String?): String {
        var s = part.trim()
        s = removeJunkBrackets(s, stationName)
        s = FILE_EXTENSION_REGEX.replace(s, "")
        s = TRAILING_TECH_REGEX.replace(s, "")
        s = URL_REGEX.replace(s, " ")
        s = EMAIL_REGEX.replace(s, " ")
        s = MULTI_SPACE_REGEX.replace(s, " ").trim()
        s = unwrapOuterQuotes(s)
        s = stripEdges(s)
        return s
    }

    private fun splitArtistAndTitle(text: String, stationName: String?): Pair<String, String>? {
        // Handle 3+ dash-separated segments like "StationName - Artist - Title" or "Artist - Title - Promo"
        val dashSegments = text.split(DASH_SEGMENT_SPLIT_REGEX).map { it.trim() }.filter { it.isNotBlank() }
        if (dashSegments.size >= 3) {
            val filtered = dashSegments.filterIndexed { index, seg ->
                val isEdge = index == 0 || index == dashSegments.lastIndex
                if (!isEdge) true else !isJunkSegment(seg, stationName)
            }
            if (filtered.size == 2) {
                return filtered[0] to filtered[1]
            }
            if (filtered.size >= 3) {
                return filtered[0] to filtered.drop(1).joinToString(" - ")
            }
        }

        val separator = ARTIST_TITLE_SEPARATORS.find { text.contains(it) } ?: return null
        val parts = text.split(separator, limit = 2)
        if (parts.size != 2) return null
        val first = parts[0].trim()
        val second = parts[1].trim()
        if (first.isBlank() || second.isBlank()) return null
        return first to second
    }

    private fun filterMultiSegments(text: String, stationName: String?): String {
        val segments = text.split(MULTI_SEGMENT_SPLIT_REGEX).map { it.trim() }.filter { it.isNotBlank() }
        if (segments.size <= 1) return text

        val kept = segments.filter { !isJunkSegment(it, stationName) }
        if (kept.isEmpty()) return ""
        if (kept.size == 1) return kept.first()

        // If the first segment already contains an artist/title pair, trailing segments are usually station slogans
        val firstHasPair = ARTIST_TITLE_SEPARATORS.any { kept[0].contains(it) }
        return if (firstHasPair) {
            kept[0]
        } else {
            kept.joinToString(" - ")
        }
    }

    private fun isJunkSegment(segment: String, stationName: String?): Boolean {
        val cleaned = stripEdges(segment)
        if (cleaned.isBlank()) return true
        if (DOMAIN_ONLY_REGEX.matches(cleaned)) return true
        if (FREQUENCY_ONLY_REGEX.matches(cleaned)) return true
        if (BRACKET_JUNK_CONTENT_REGEX.matches(cleaned)) return true
        if (isJunkValue(cleaned, stationName)) return true
        return false
    }

    private fun removeJunkBrackets(input: String, stationName: String?): String {
        return BRACKET_GROUP_REGEX.replace(input) { match ->
            val inner = (match.groupValues[1].ifEmpty {
                match.groupValues[2].ifEmpty { match.groupValues[3] }
            }).trim()
            when {
                inner.isEmpty() -> " "
                BRACKET_JUNK_CONTENT_REGEX.matches(inner) -> " "
                DOMAIN_ONLY_REGEX.matches(inner) -> " "
                FREQUENCY_ONLY_REGEX.matches(inner) -> " "
                stationName != null && inner.equals(stationName, ignoreCase = true) -> " "
                else -> match.value
            }
        }
    }

    private fun stripStationEcho(text: String, stationName: String): String {
        val escaped = Regex.escape(stationName)
        var s = text
        val prefixRegex = ciRegex("""^$escaped\s*[\-–—|•·/:]+\s*""")
        val suffixRegex = ciRegex("""\s*[\-–—|•·/:]+\s*$escaped$""")
        s = prefixRegex.replace(s, "")
        s = suffixRegex.replace(s, "")
        return s.trim()
    }

    private fun stripArtistEcho(title: String, artist: String): String {
        val escaped = Regex.escape(artist)
        val prefixRegex = ciRegex("""^$escaped\s*[\-–—―]+\s*""")
        val replaced = prefixRegex.replace(title, "").trim()
        return replaced.ifBlank { title }
    }

    private fun unwrapOuterQuotes(text: String): String {
        var s = text.trim()
        while (s.length >= 2) {
            val first = s.first()
            val last = s.last()
            val matchingPair = (first == '"' && last == '"') ||
                (first == '\'' && last == '\'') ||
                (first == '«' && last == '»') ||
                (first == '„' && last == '“') ||
                (first == '“' && last == '”') ||
                (first == '‘' && last == '’')
            if (matchingPair) {
                s = s.substring(1, s.length - 1).trim()
            } else {
                break
            }
        }
        return s
    }

    private fun stripEdges(text: String): String {
        var s = text.trim()
        // Only strip trailing closing brackets if unmatched, keep legitimate closing ')' like "(Remix)"
        s = EDGE_PUNCTUATION_REGEX.replace(s, "").trim()
        return s
    }

    private fun isJunkValue(value: String, stationName: String?): Boolean {
        val normalized = value.trim().lowercase()
        if (normalized.isEmpty()) return true
        if (normalized in JUNK_ONLY_VALUES) return true
        if (DOMAIN_ONLY_REGEX.matches(value.trim())) return true
        if (FREQUENCY_ONLY_REGEX.matches(value.trim())) return true
        if (stationName != null && normalized == stationName.lowercase()) return true
        if (normalized.none { it.isLetterOrDigit() }) return true
        return false
    }

    private fun basicNormalize(value: String): String {
        return MULTI_SPACE_REGEX.replace(
            CONTROL_CHARS_REGEX.replace(decodeHtmlEntities(value), " "),
            " "
        ).trim()
    }

    private fun decodeHtmlEntities(input: String): String {
        if (!input.contains('&')) return input
        var s = input
            .replace("&amp;", "&", ignoreCase = true)
            .replace("&quot;", "\"", ignoreCase = true)
            .replace("&apos;", "'", ignoreCase = true)
            .replace("&#039;", "'")
            .replace("&#39;", "'")
            .replace("&lt;", "<", ignoreCase = true)
            .replace("&gt;", ">", ignoreCase = true)
            .replace("&nbsp;", " ", ignoreCase = true)
            .replace("&ndash;", "–", ignoreCase = true)
            .replace("&mdash;", "—", ignoreCase = true)
            .replace("&laquo;", "«", ignoreCase = true)
            .replace("&raquo;", "»", ignoreCase = true)

        s = NUMERIC_ENTITY_REGEX.replace(s) { match ->
            val code = match.groupValues[1].toIntOrNull()
            if (code != null && code in 32..0x10FFFF) {
                String(Character.toChars(code))
            } else {
                ""
            }
        }
        s = HEX_ENTITY_REGEX.replace(s) { match ->
            val code = match.groupValues[1].toIntOrNull(16)
            if (code != null && code in 32..0x10FFFF) {
                String(Character.toChars(code))
            } else {
                ""
            }
        }
        return s
    }
}
