package com.offpolice.webradiobot

import com.offpolice.webradiobot.player.TrackMetadataCleaner
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class TrackMetadataCleanerTest {

    @Test
    fun stripsVideoAndAudioNoiseTags() {
        val result = TrackMetadataCleaner.clean(
            "Daft Punk - Get Lucky (Official Video) [320 kbps] (HQ)"
        )
        assertEquals("Daft Punk", result?.artist)
        assertEquals("Get Lucky", result?.title)
    }

    @Test
    fun preservesLegitimateSongDescriptors() {
        val result = TrackMetadataCleaner.clean(
            "Queen - Bohemian Rhapsody (feat. Elton John) (Remix) [Official Music Video]"
        )
        assertEquals("Queen", result?.artist)
        assertEquals("Bohemian Rhapsody (feat. Elton John) (Remix)", result?.title)
    }

    @Test
    fun preservesOfficialRemixAndLive() {
        val remix = TrackMetadataCleaner.clean("Dua Lipa - Levitating (Official Remix)")
        assertEquals("Dua Lipa", remix?.artist)
        assertEquals("Levitating (Official Remix)", remix?.title)

        val live = TrackMetadataCleaner.clean("Nirvana - Smells Like Teen Spirit (Live) [LIVE STREAM]")
        assertEquals("Nirvana", live?.artist)
        assertEquals("Smells Like Teen Spirit (Live)", live?.title)
    }

    @Test
    fun stripsUrlsPromoLabelsAndStationEchoes() {
        val result = TrackMetadataCleaner.clean(
            rawTitle = "Now Playing: Linkin Park - Numb | www.rockradio.fm • 128 kbps - Rock Radio",
            stationName = "Rock Radio"
        )
        assertEquals("Linkin Park", result?.artist)
        assertEquals("Numb", result?.title)
    }

    @Test
    fun stripsStationPrefixInMultiDashTitle() {
        val result = TrackMetadataCleaner.clean(
            rawTitle = "Europa Plus - Stromae - Alors On Danse - 106.2 FM",
            stationName = "Europa Plus"
        )
        assertEquals("Stromae", result?.artist)
        assertEquals("Alors On Danse", result?.title)
    }

    @Test
    fun cleansRussianLabelsAndEntities() {
        val result = TrackMetadataCleaner.clean(
            rawTitle = "Сейчас играет: Кино &amp; Цой - Группа крови (Официальный клип) [Премьера].mp3"
        )
        assertEquals("Кино & Цой", result?.artist)
        assertEquals("Группа крови", result?.title)
    }

    @Test
    fun unwrapsShoutcastAndIHeartTelemetry() {
        val wrapped = TrackMetadataCleaner.clean(
            """StreamTitle='The Weeknd - Blinding Lights (Official Audio)';"""
        )
        assertEquals("The Weeknd", wrapped?.artist)
        assertEquals("Blinding Lights", wrapped?.title)

        val iHeart = TrackMetadataCleaner.clean(
            """Coldplay - Viva La Vida - text="Viva La Vida" song_spot="M" MediaBaseId="12345" itunesTrackId="6789""""
        )
        assertEquals("Coldplay", iHeart?.artist)
        assertEquals("Viva La Vida", iHeart?.title)

        val artistPlusText = TrackMetadataCleaner.clean(
            """Daft Punk - text="One More Time" song_spot="M""""
        )
        assertEquals("Daft Punk", artistPlusText?.artist)
        assertEquals("One More Time", artistPlusText?.title)
    }

    @Test
    fun cleansUnderscoresAndEmojisAndDurations() {
        val result = TrackMetadataCleaner.clean(
            "🎵 Daft_Punk_-_Instant_Crush_(05:37) 🔥"
        )
        assertEquals("Daft Punk", result?.artist)
        assertEquals("Instant Crush", result?.title)
    }

    @Test
    fun preservesApostrophesAndSpecialBandNames() {
        val acdc = TrackMetadataCleaner.clean("AC/DC - Back in Black")
        assertEquals("AC/DC", acdc?.artist)
        assertEquals("Back in Black", acdc?.title)

        val guns = TrackMetadataCleaner.clean("Guns N' Roses - Sweet Child O' Mine")
        assertEquals("Guns N' Roses", guns?.artist)
        assertEquals("Sweet Child O' Mine", guns?.title)

        val jump = TrackMetadataCleaner.clean("Aretha Franklin - Jumpin'")
        assertEquals("Aretha Franklin", jump?.artist)
        assertEquals("Jumpin'", jump?.title)
    }

    @Test
    fun rejectsJunkOnlyMetadata() {
        assertNull(TrackMetadataCleaner.clean("Unknown - Unknown"))
        assertNull(TrackMetadataCleaner.clean("www.example.fm"))
        assertNull(TrackMetadataCleaner.clean("Реклама", stationName = "My Radio"))
        assertNull(TrackMetadataCleaner.clean("My Radio", stationName = "My Radio"))
    }

    @Test
    fun handlesExplicitArtistWithoutLosingItOrEchoingStation() {
        val kept = TrackMetadataCleaner.clean(
            rawTitle = "Bad Guy (Official Video) [HD]",
            explicitArtist = "Billie Eilish",
            stationName = "Pop FM"
        )
        assertEquals("Billie Eilish", kept?.artist)
        assertEquals("Bad Guy", kept?.title)

        val stationIgnored = TrackMetadataCleaner.clean(
            rawTitle = "Midnight City (Official Audio)",
            explicitArtist = "Pop FM",
            stationName = "Pop FM"
        )
        assertNull(stationIgnored?.artist)
        assertEquals("Midnight City", stationIgnored?.title)
    }
}
