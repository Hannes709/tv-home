package de.hannes.tvhome

import de.hannes.tvhome.apps.AppSearch
import de.hannes.tvhome.keys.RemapKeys
import de.hannes.tvhome.weather.Weather
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LogicTest {
    @Test fun searchIgnoresCaseAndAccents() {
        assertTrue(AppSearch.matches("Mediathek Österreich", "x", "osterr"))
        assertTrue(AppSearch.matches("YouTube", "com.google.android.youtube.tv", "YOU"))
        assertTrue(AppSearch.matches("SmartTube", "com.liskovsoft.smarttubetv.beta", "liskov"))
        assertFalse(AppSearch.matches("Jellyfin", "org.jellyfin.androidtv", "plex"))
        assertTrue(AppSearch.matches("Jellyfin", "org.jellyfin.androidtv", "   "))
    }

    @Test fun speechFindsAppInsideLongerPhrase() {
        val labels = listOf("Jellyfin", "YouTube", "YouTube Music", "Prime Video")
        assertEquals("YouTube", AppSearch.fromSpeech(listOf("YouTube öffnen"), labels))
        assertEquals("Prime Video", AppSearch.fromSpeech(listOf("starte prime video"), labels))
        assertEquals("Jellyfin", AppSearch.fromSpeech(listOf("gelee fin", "Jellyfin"), labels))
        assertEquals("Wetter", AppSearch.fromSpeech(listOf(" Wetter "), labels))
        assertNull(AppSearch.fromSpeech(emptyList(), labels))
    }

    @Test fun remapKeysAreUniqueAndMeasured() {
        val codes = RemapKeys.keys.map { it.code }
        assertEquals(codes.size, codes.toSet().size)
        // codes measured on the WZONE remote (docs/REMOTE.md)
        assertTrue(codes.containsAll(listOf(5116, 5117, 5118, 5122)))
        // Home, Back, volume, mute, power and the Assistant key are never offered for remapping
        assertTrue(codes.none { it in listOf(3, 4, 24, 25, 164, 26, 219, 231) })
        assertEquals("5117", RemapKeys.id(5117))
    }

    @Test fun weatherSymbolsCoverAllWmoGroups() {
        assertEquals("☀", Weather.symbol(0, true))
        assertEquals("☾", Weather.symbol(0, false))
        assertEquals("❄", Weather.symbol(75, true))
        assertEquals("•", Weather.symbol(12345, true))
    }
}
