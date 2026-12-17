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

class LocalNetTest {
    @org.junit.Test fun homeNetworkAllowsHttp() {
        val local = listOf("192.168.178.10", "10.0.0.5", "172.16.1.1", "172.31.255.1", "127.0.0.1", "localhost",
            "nas", "jellyfin.local", "server.fritz.box", "fd12::1", "[fe80::1]", "100.101.1.2")
        local.forEach { org.junit.Assert.assertEquals(it, true, de.hannes.tvhome.net.LocalNet.isLocalName(it)) }
        listOf("8.8.8.8", "172.32.0.1", "192.169.1.1", "2001:db8::1").forEach {
            org.junit.Assert.assertEquals(it, false, de.hannes.tvhome.net.LocalNet.isLocalName(it))
        }
        // public names need a DNS check
        org.junit.Assert.assertNull(de.hannes.tvhome.net.LocalNet.isLocalName("example.com"))
    }
}

class RowMixerTest {
    private fun item(id: String) = de.hannes.tvhome.content.ContentItem(id, id, launch = de.hannes.tvhome.content.LaunchSpec.app("x"))
    private fun row(key: String, vararg ids: String) = de.hannes.tvhome.content.ContentRow(key, key, ids.map { item(it) })
    private val M = de.hannes.tvhome.content.RowMixer

    @org.junit.Test fun continueMergesResumeAcrossSourcesRoundRobin() {
        val rows = listOf(row("jellyfin:resume", "j1", "j2", "j3"), row("jellyfin:latest", "jl"), row("plex:ondeck", "p1"))
        val out = M.arrange(rows, continueRow = true, forYouRow = true, providerRows = false)
        org.junit.Assert.assertEquals(listOf("mix:continue", "mix:foryou"), out.map { it.key })
        org.junit.Assert.assertEquals(listOf("j1", "p1", "j2", "j3"), out[0].items.map { it.id })
        org.junit.Assert.assertEquals(listOf("jl"), out[1].items.map { it.id })
    }

    @org.junit.Test fun duplicatesRemovedAndLimitKept() {
        val rows = listOf(row("jellyfin:resume", "a", "b"), row("jellyfin:nextup", "b", "c"))
        org.junit.Assert.assertEquals(listOf("a", "b", "c"), M.mix(rows, listOf("resume", "nextup"), 10).map { it.id })
        org.junit.Assert.assertEquals(2, M.mix(rows, listOf("resume", "nextup"), 2).size)
    }

    @org.junit.Test fun emptyMixedRowsAreLeftOutProviderRowsKept() {
        val rows = listOf(row("prime:app", "open"))
        val out = M.arrange(rows, true, true, true)
        org.junit.Assert.assertEquals(listOf("prime:app"), out.map { it.key })
    }
}

class DurationTest {
    @Test fun isoDurations() {
        val d = { s: String -> de.hannes.tvhome.content.isoDurationSeconds(s) }
        assertEquals(59L, d("PT59S"))
        assertEquals(180L, d("PT3M"))
        assertEquals(3723L, d("PT1H2M3S"))
        assertEquals(93600L, d("P1DT2H"))
        assertEquals(0L, d("P0D"))
        assertNull(d("garbage"))
    }
}

class HaActionTest {
    private val A = de.hannes.tvhome.ha.HaAction

    @Test fun roundTripAndInvalid() {
        val a = A.parse("ha:toggle:light.wohnzimmer_decke")!!
        assertEquals("light", a.domain)
        assertEquals("ha:toggle:light.wohnzimmer_decke", a.toString())
        for (bad in listOf("app:x", "ha:toggle", "ha::light.x", "ha:toggle:light", "ha:toggle:light.x/../y")) assertNull(bad, A.parse(bad))
    }

    @Test fun everyDomainHasCommands() = A.domains.keys.forEach { assertTrue(it, A.commands(it).isNotEmpty()) }

    @Test fun riskyCommandsAreNotOffered() {
        assertEquals(listOf("lock"), A.commands("lock").map { it.id })
        for (c in listOf("garage", "gate", "door")) assertEquals(listOf("close", "stop"), A.commands("cover", c).map { it.id })
        assertTrue(A.commands("cover", "shutter").any { it.id == "open" })
        assertTrue(A.commands("alarm_control_panel").isEmpty())
    }
}

class ImmichPlanTest {
    private val P = de.hannes.tvhome.immich.ImmichPlan
    private fun a(n: Int, date: String) = de.hannes.tvhome.immich.ImmichAsset("00000000-0000-4000-8000-00000000000$n", "b$n", date)

    @Test fun newestFirstWithoutDuplicatesAndLimited() {
        val r = P.wanted(listOf(listOf(a(1, "2024"), a(2, "2026")), listOf(a(2, "2026"), a(3, "2025"))), 2)
        assertEquals(listOf("b2", "b3"), r.map { it.name })
    }

    @Test fun idsMustBeUuids() {
        assertTrue(P.validId(a(1, "").id))
        for (bad in listOf("", "../index", "00000000-0000-4000-8000-000000000001/..", "abc")) assertFalse(bad, P.validId(bad))
    }

    @Test fun sizeFillsScreenWithoutEnlarging() {
        assertEquals(1920 to 1080, P.targetSize(2560, 1440, 1920, 1080))
        assertEquals(1920 to 1440, P.targetSize(1920, 1440, 1920, 1080))
        assertEquals(1440 to 1920, P.targetSize(1440, 1920, 1920, 1080))
        assertEquals(800 to 600, P.targetSize(800, 600, 1920, 1080))
        assertEquals(3840, P.targetSize(10000, 1440, 1920, 1080).first)
    }
}

class WallpaperSourceMigrationTest {
    @Test fun oldSingleSourceBecomesSelection() {
        val f = de.hannes.tvhome.settings.Prefs.Companion::sourcesFromOld
        assertEquals(setOf("landscape", "aerial", "own", "immich"), f("mix"))
        assertEquals(emptySet<String>(), f("solid"))
        assertEquals(setOf("immich"), f("immich"))
    }
}
