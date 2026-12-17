package de.hannes.tvhome.settings

import android.content.ComponentName
import android.content.Intent
import android.provider.Settings
import android.widget.Toast
import de.hannes.tvhome.BuildConfig
import de.hannes.tvhome.TvHomeApp
import de.hannes.tvhome.content.AuthActivity
import de.hannes.tvhome.content.ContentSource
import de.hannes.tvhome.content.DeviceAuth
import de.hannes.tvhome.content.JellyfinSource
import de.hannes.tvhome.content.PlexSource
import de.hannes.tvhome.content.PrimeSource
import de.hannes.tvhome.content.TwitchSource
import de.hannes.tvhome.content.YouTubeSource
import de.hannes.tvhome.ha.HaAction
import de.hannes.tvhome.ha.HaEntity
import de.hannes.tvhome.immich.ImmichAlbum
import de.hannes.tvhome.keys.Actions
import de.hannes.tvhome.keys.KeyLog
import de.hannes.tvhome.keys.KeyRemapService
import de.hannes.tvhome.keys.RemapKeys
import de.hannes.tvhome.keys.StandbyMode
import de.hannes.tvhome.wallpaper.WallpaperSources
import de.hannes.tvhome.weather.Weather
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.launch

/** All screens of the launcher settings. */
class SettingsScreens(private val a: SettingsActivity) {
    private val app = TvHomeApp.of(a)
    private val p = app.prefs
    private val scope = MainScope()
    private val ha = app.homeAssistant
    private val im = app.immich

    fun byId(id: String): Screen? = when (id) {
        "keys" -> keys()
        "content" -> content()
        "ha" -> homeAssistant()
        "immich" -> immich()
        "wallpaper" -> wallpaper()
        else -> null
    }

    fun main() = Screen("Launcher-Einstellungen") {
        listOf(
            Item.Header("Startbildschirm"),
            Item.Nav("Erscheinungsbild", { "${if (p.themeMode == "light") "Hell" else "Dunkel"}, Farben ${if (p.colorMode == "dynamic") "dynamisch" else "fest"}" }) { appearance() },
            Item.Nav("Hintergrund", { wallpaperSummary() }) { wallpaper() },
            Item.Nav("Favoriten", { "${app.apps.favorites().size} Apps auf dem Startbildschirm" }) { favorites() },
            Item.Nav("App-Menü", { "${p.appMenuColumns} Spalten, ${p.hidden.size} ausgeblendet" }) { appMenu() },
            Item.Nav("Uhrzeit", { if (p.clock24h) "24-Stunden-Format" else "12-Stunden-Format" }) { clock() },
            Item.Nav("Wetter", { if (p.weatherEnabled && p.weatherPlace.isNotEmpty()) p.weatherPlace else "Aus" }) { weather() },
            Item.Nav("Animationen", { if (p.animEnabled) "An, Tempo ${p.animSpeed} %" else "Aus" }) { animations() },
            Item.Header("Empfehlungen"),
            Item.Nav("Content-Anbieter", { app.content.sources.filter { it.config.enabled && it.isConfigured() }.joinToString { it.name }.ifEmpty { "keine aktiv" } }) { content() },
            Item.Nav("Reihen und Reihenfolge", { app.content.ordered().joinToString(" › ") { it.name } }) { order() },
            Item.Header("Fernbedienung"),
            Item.Nav("Fernbedienungstasten", { "${p.keyBindings.size} umbelegt" + if (KeyRemapService.isEnabled(a)) ", Dienst aktiv" else ", Dienst aus" }) { keys() },
            Item.Nav("Home Assistant", { if (ha.isConfigured()) "Eingerichtet" else "Lampen, Szenen & Co. auf Tasten legen" }) { homeAssistant() },
            Item.Header("System"),
            Item.Nav("Debloating-Verwaltung", { "${app.apps.disabledPackages().size} deaktivierte Pakete" }) { debloat() },
            Item.Nav("Standard-Home-App", { if (isDefaultHome()) "Dieser Launcher ist Standard" else "Nicht Standard" }) { homeApp() },
            Item.Action("Android-Einstellungen öffnen", { "Originale Systemeinstellungen" }) {
                Actions.start(a, Intent(Settings.ACTION_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            },
            Item.Nav("Über", { "Version ${BuildConfig.VERSION_NAME}" }) { about() },
        )
    }

    // ------------------------------------------------------------------ appearance ------------
    private val accents = listOf(
        "${0xFF8AB4F8.toInt()}" to "Blau", "${0xFF4DD0E1.toInt()}" to "Türkis", "${0xFF81C995.toInt()}" to "Grün",
        "${0xFFFDD663.toInt()}" to "Gelb", "${0xFFF6AE65.toInt()}" to "Orange", "${0xFFF28B82.toInt()}" to "Rot",
        "${0xFFC58AF9.toInt()}" to "Lila", "${0xFFFFFFFF.toInt()}" to "Weiß")
    private val bgColors = listOf(
        "${0xFF101418.toInt()}" to "Anthrazit", "${0xFF0B1A2E.toInt()}" to "Nachtblau", "${0xFF0E2018.toInt()}" to "Dunkelgrün",
        "${0xFF1E1024.toInt()}" to "Aubergine", "${0xFF000000.toInt()}" to "Schwarz", "${0xFFE8EAED.toInt()}" to "Hellgrau")

    private fun appearance() = Screen("Erscheinungsbild") {
        listOf(
            Item.Choice("Erscheinungsbild", { listOf("dark" to "Dunkel", "light" to "Hell") }, { p.themeMode }, { p.themeMode = it },
                "Hell betrifft Menüs und Einstellungen. Text auf dem Hintergrundbild bleibt hell, damit er lesbar ist."),
            Item.Choice("Farben", { listOf("dynamic" to "Dynamisch (aus dem Hintergrundbild)", "fixed" to "Feste Akzentfarbe") },
                { p.colorMode }, { p.colorMode = it }),
            Item.Choice("Akzentfarbe", { accents }, { "${p.accentColor}" }, { p.accentColor = it.toInt() },
                "Wird im dynamischen Modus verwendet, wenn kein Bild aktiv ist."),
            Item.Choice("Hintergrundfarbe (einfarbig)", { bgColors }, { "${p.fixedBgColor}" }, { p.fixedBgColor = it.toInt() }),
            Item.Slider("Fokus-Vergrößerung", 100, 120, 2, { p.focusScale }, { p.focusScale = it }) { "$it %" },
            Item.Slider("Höhe der Favoritenreihe", 40, 75, 2, { p.favoritesPosition }, { p.favoritesPosition = it }) { "$it % von oben" },
        )
    }

    // ------------------------------------------------------------------ wallpaper -------------
    private fun wallpaperSummary(): String = p.wallpaperSources.let { sel ->
        WallpaperSources.available(a).filter { it.first in sel }.joinToString { it.second }.ifEmpty { if (sel.isEmpty()) "Einfarbig" else "Landschaften" }
    }

    private fun wallpaper(): Screen = Screen("Hintergrund", "Standbilder. Videos gibt es bewusst nicht: Aerial Views bleibt der eigenständige Bildschirmschoner.") {
        val needsPerm = "own" in p.wallpaperSources && !WallpaperSources.hasOwnPermission(a)
        buildList {
            add(Item.Header("Bildquellen"))
            for ((id, label) in WallpaperSources.available(a)) {
                val n = WallpaperSources.of(a, id).size
                val info = if (n > 0) "$n Bilder" else if (id == "own" && !WallpaperSources.hasOwnPermission(a)) "Zugriff noch nicht erlaubt" else "Noch keine Bilder"
                add(Item.Toggle(label, info, { id in p.wallpaperSources }) { on ->
                    p.wallpaperSources = if (on) p.wallpaperSources + id else p.wallpaperSources - id
                })
            }
            if (p.wallpaperSources.isEmpty()) add(Item.Info("", "Keine Quelle ausgewählt: Der Hintergrund ist einfarbig."))
            if (needsPerm) add(Item.Action("Zugriff auf eigene Bilder erlauben", { "Nötig für /sdcard/Pictures/TvHome" }) {
                a.requestPermissions(arrayOf(WallpaperSources.ownPermission()), 1)
            })
            if ("own" in p.wallpaperSources) add(Item.Info("Eigene Bilder",
                "Bilder (JPG/PNG/WEBP) nach ${WallpaperSources.ownDir.absolutePath} kopieren, z. B. vom PC:\npython -I tools/tvdebloat.py wallpapers <ordner>"))
            add(Item.Nav("Immich einrichten", { if (im.isConfigured()) "${im.selected.size} Alben, ${im.local().size} Bilder auf der Box" else "Eigene Fotos vom Immich-Server, offline gespeichert" }) { immich() })
            if (p.wallpaperSources.isNotEmpty()) {
                add(Item.Header("Anzeige"))
                add(Item.Toggle("Automatisch wechseln", "", { p.wallpaperAuto }, { p.wallpaperAuto = it }))
                add(Item.Choice("Wechselintervall", { listOf(1, 5, 10, 15, 30, 60, 120, 360).map { "$it" to "$it Minuten" } },
                    { "${p.wallpaperIntervalMin}" }, { p.wallpaperIntervalMin = it.toInt() }))
                add(Item.Nav("Bilder auswählen", { val all = WallpaperSources.all(a, p); "${all.count { it !in p.wallpaperExcluded }} von ${all.size} aktiv" }) { pickImages() })
                add(Item.Slider("Helligkeit", 30, 100, 5, { p.wallpaperBrightness }, { p.wallpaperBrightness = it }) { "$it %" })
                add(Item.Choice("Darstellung", { listOf("crop" to "Bildschirm füllen (zuschneiden)", "fit" to "Ganzes Bild (mit Rand)") },
                    { p.wallpaperFit }, { p.wallpaperFit = it }))
            }
            add(Item.Slider("Abdunklung für Lesbarkeit", 0, 80, 5, { p.wallpaperDim }, { p.wallpaperDim = it }) { "$it %" })
        }
    }

    private fun pickImages() = Screen("Bilder auswählen", "Ausgeschaltete Bilder werden übersprungen.") {
        WallpaperSources.all(a, p).map { id ->
            Item.Toggle(WallpaperSources.displayName(a, id), if (id.startsWith("file:")) "eigenes Bild" else if (id.startsWith(WallpaperSources.IMMICH)) "Immich" else "", { id !in p.wallpaperExcluded }) { on ->
                p.wallpaperExcluded = if (on) p.wallpaperExcluded - id else p.wallpaperExcluded + id
            }
        }.ifEmpty { listOf(Item.Info("", "Keine Bilder in den ausgewählten Quellen gefunden.")) }
    }

    private fun immich(): Screen {
        lateinit var screen: Screen
        var shown = 0L
        screen = Screen("Immich-Alben", "Die Bilder werden in Bildschirmgröße auf der Box gespeichert und auch ohne Server angezeigt. Abgeglichen wird, wenn der Startbildschirm offen und der Server erreichbar ist.") {
            // Progress arrives once per picture; redraw at most once a second.
            val progress = {
                val now = android.os.SystemClock.elapsedRealtime()
                if (!im.status.startsWith("Bild ") || now - shown > 1000) { shown = now; a.refreshIfShown(screen) }
            }
            im.onProgress = progress
            a.onClose = { if (im.onProgress === progress) im.onProgress = null }
            buildList {
                val last = im.lastSync
                add(Item.Info("Status", listOfNotNull(
                    if (im.isConfigured()) im.status.ifEmpty { null } else "Adresse und API-Schlüssel eintragen",
                    "${im.local().size} Bilder auf der Box (${im.sizeBytes() / 1_000_000} MB)",
                    if (last > 0) "Letzter vollständiger Abgleich: " + android.text.format.DateFormat.format("dd.MM.yyyy HH:mm", last) else null).joinToString("\n")))
                add(Item.TextInput("Server-Adresse", "http://192.168.178.20:2283", { im.server }, { im.server = it },
                    note = "http:// geht nur im Heimnetz. Eine neue Adresse löscht den gespeicherten API-Schlüssel."))
                add(Item.TextInput("API-Schlüssel", "API-Schlüssel", { if (im.hasKey) "gesetzt" else "" }, { im.setKey(it) }, secret = true,
                    note = "Immich > Kontoeinstellungen > API-Schlüssel. Nötige Rechte: album.read, asset.read, asset.view."))
                if (im.isConfigured()) {
                    add(Item.Nav("Alben auswählen", { im.selected.values.joinToString().ifEmpty { "Noch keins ausgewählt" } }) { immichAlbums() })
                    if (im.selected.isNotEmpty()) {
                        if ("immich" !in p.wallpaperSources) add(Item.Action("Als Hintergrund verwenden") { p.wallpaperSources = p.wallpaperSources + "immich" })
                        add(Item.Action("Jetzt abgleichen") { im.sync() })
                    }
                    add(Item.Choice("Höchstzahl Bilder", { listOf(100, 250, 500, 1000, 2000).map { "$it" to "$it (neueste zuerst)" } }, { "${im.limit}" }, { im.limit = it.toInt() }))
                    add(Item.Action("Verbindung löschen", { "Entfernt Adresse, Schlüssel und alle Immich-Bilder von dieser Box" }) {
                        a.confirm("Verbindung löschen?", "Die lokalen Kopien werden von der Box gelöscht. Auf dem Immich-Server ändert sich nichts. Den API-Schlüssel zusätzlich in Immich löschen.") { im.disconnect() }
                    })
                }
            }
        }
        return screen
    }

    private fun immichAlbums(): Screen {
        var albums: List<ImmichAlbum>? = null
        var error = ""
        lateinit var screen: Screen
        fun load() {
            albums = null; error = ""
            scope.launch {
                try { albums = im.albums() } catch (e: CancellationException) { throw e } catch (e: Exception) { error = im.errorText(e) }
                a.refreshIfShown(screen)
            }
        }
        screen = Screen("Alben auswählen", "Abgewählte Alben werden von der Box entfernt, nicht vom Server.") {
            val list = albums
            buildList {
                if (error.isNotEmpty()) {
                    add(Item.Info("Server nicht abrufbar", error))
                    add(Item.Action("Erneut versuchen") { load(); a.refreshIfShown(screen) })
                } else if (list == null) add(Item.Info("", "Alben werden geladen …"))
                else if (list.isEmpty()) add(Item.Info("", "Keine Alben gefunden."))
                // Selected albums stay listed while the server is off, so they can be removed.
                val known = list.orEmpty()
                val gone = im.selected.filterKeys { id -> known.none { it.id == id } }.map { (id, n) -> ImmichAlbum(id, n, -1) }
                (known + if (list != null || error.isNotEmpty()) gone else emptyList()).forEach { al ->
                    add(Item.Toggle(al.name, if (al.count >= 0) "${al.count} Elemente" else "Gerade nicht auf dem Server abrufbar", { al.id in im.selected }) { on -> im.select(al, on) })
                }
            }
        }
        load()
        return screen
    }

    // ------------------------------------------------------------------ favourites / menu -----
    private fun favorites(): Screen = Screen("Favoriten", "Reihenfolge = Reihenfolge auf dem Startbildschirm. Auf dem Startbildschirm: OK lange drücken oder Menü-Taste.") {
        val favs = app.apps.favorites()
        buildList {
            add(Item.Nav("Favorit hinzufügen", { "" }) { addFavorite() })
            favs.forEachIndexed { i, e ->
                add(Item.Nav("${i + 1}. ${e.label}", { "" }) { Screen(e.label) { listOf(
                    Item.Action("Nach links") { p.moveFavorite(e.pkg, -1); a.pop() },
                    Item.Action("Nach rechts") { p.moveFavorite(e.pkg, 1); a.pop() },
                    Item.Action("Ganz an den Anfang") { p.moveFavorite(e.pkg, -100); a.pop() },
                    Item.Action("Aus Favoriten entfernen") { p.removeFavorite(e.pkg); a.pop() },
                ) } })
            }
        }
    }

    private fun addFavorite() = Screen("Favorit hinzufügen") {
        app.apps.all().filter { !p.isFavorite(it.pkg) }.map { e -> Item.Action(e.label) { p.addFavorite(e.pkg); a.pop() } }
            .ifEmpty { listOf(Item.Info("", "Alle Apps sind bereits Favoriten.")) }
    }

    private fun appMenu() = Screen("App-Menü", "Öffnen: App-Menü-Taste auf dem Startbildschirm oder eine umbelegte Fernbedienungstaste.") {
        listOf(
            Item.Slider("Spalten", 3, 7, 1, { p.appMenuColumns }, { p.appMenuColumns = it }),
            Item.Toggle("App-Namen anzeigen", "", { p.appMenuShowNames }, { p.appMenuShowNames = it }),
            Item.Nav("Ausgeblendete Apps", { "${p.hidden.size} ausgeblendet" }) { hiddenApps() },
        )
    }

    private fun hiddenApps() = Screen("Ausgeblendete Apps", "Ausblenden entfernt eine App nur aus den Listen des Launchers. Sie bleibt installiert und funktioniert weiter. Deaktivieren ist etwas anderes und geht nur über das PC-Tool.") {
        app.apps.all().map { e -> Item.Toggle(e.label, e.pkg, { e.pkg in p.hidden }) { p.setHidden(e.pkg, it) } }
    }

    // ------------------------------------------------------------------ clock / weather -------
    private fun clock() = Screen("Uhrzeit") {
        listOf(Item.Choice("Format", { listOf("24" to "24 Stunden (14:30)", "12" to "12 Stunden (2:30 PM)") },
            { if (p.clock24h) "24" else "12" }, { p.clock24h = it == "24" }),
            Item.Action("Datum, Uhrzeit und Zeitzone (Android)") { Actions.start(a, Intent(Settings.ACTION_DATE_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) })
    }

    private fun weather(): Screen = Screen("Wetter", "Daten von Open-Meteo (ohne Konto). Es werden nur die Koordinaten des gewählten Orts übertragen; der Gerätestandort wird nie verwendet.") {
        listOf(
            Item.Toggle("Wetter anzeigen", "", { p.weatherEnabled }, { p.weatherEnabled = it }),
            Item.TextInput("Ort suchen", "z. B. Hamburg", { p.weatherPlace }, { q -> searchPlace(q) }),
            Item.Choice("Einheit", { listOf("c" to "°C", "f" to "°F") }, { if (p.weatherFahrenheit) "f" else "c" }, { p.weatherFahrenheit = it == "f" }),
        )
    }

    private fun searchPlace(q: String) {
        if (q.isBlank()) return
        scope.launch {
            val res = runCatching { Weather.search(q) }.getOrElse {
                Toast.makeText(a, "Suche fehlgeschlagen (Internet?)", Toast.LENGTH_SHORT).show(); return@launch
            }
            if (res.isEmpty()) { Toast.makeText(a, "Kein Ort gefunden.", Toast.LENGTH_SHORT).show(); return@launch }
            a.push(Screen("Ort wählen") {
                res.map { pl -> Item.Action(pl.name, { pl.detail }) {
                    p.weatherPlace = pl.name; p.weatherLat = "%.4f".format(java.util.Locale.ROOT, pl.lat)
                    p.weatherLon = "%.4f".format(java.util.Locale.ROOT, pl.lon); p.weatherEnabled = true
                    p.remove("weather.cache"); a.pop()
                } }
            })
        }
    }

    // ------------------------------------------------------------------ animations ------------
    private fun animations() = Screen("Animationen", "Animationen laufen parallel zur Bedienung; der Fokus springt immer sofort.") {
        listOf(
            Item.Toggle("Animationen", "", { p.animEnabled }, { p.animEnabled = it }),
            Item.Slider("Geschwindigkeit", 50, 200, 10, { p.animSpeed }, { p.animSpeed = it }) { "$it %" },
            Item.Toggle("Fokus", "Vergrößern und Rahmen", { p.animFocus }, { p.animFocus = it }),
            Item.Toggle("Bereichswechsel", "Startbildschirm ↔ Empfehlungen, Hintergrundwechsel", { p.animSections }, { p.animSections = it }),
            Item.Toggle("App-Menü und Einstellungen", "Öffnen und Schließen", { p.animMenu }, { p.animMenu = it }),
            Item.Toggle("Empfehlungsreihen", "Einblenden und Scrollen", { p.animRows }, { p.animRows = it }),
        )
    }

    // ------------------------------------------------------------------ content ---------------
    private fun content(): Screen = Screen("Content-Anbieter", "Jeder Anbieter bekommt eigene Reihen unter den Favoriten. Daten werden nur geladen, während der Startbildschirm sichtbar ist.") {
        app.content.ordered().map { s ->
            Item.Nav(s.name, { (if (s.config.enabled) "An" else "Aus") + " · " + s.status() }) { source(s) }
        } + listOf(
            Item.Header("Reihen"),
            Item.Toggle("Fortsetzen", "Weiterschauen aus allen Anbietern (Jellyfin, Plex) in einer Reihe", { p.contentContinueRow }, { p.contentContinueRow = it }),
            Item.Toggle("Für dich empfohlen", "Empfehlungen, Neues und Live aus allen Anbietern gemischt", { p.contentForYouRow }, { p.contentForYouRow = it }),
            Item.Toggle("Eigene Reihe je Anbieter", "Zusätzlich darunter, z. B. \"Jellyfin · Zuletzt hinzugefügt\"", { p.contentProviderRows }, { p.contentProviderRows = it }),
            Item.Toggle("Fehler in den Reihen anzeigen", "z. B. \"Jellyfin: nicht erreichbar\"", { p.contentShowErrors }, { p.contentShowErrors = it }))
    }

    private fun setCfg(s: ContentSource, f: (SourceConfig) -> SourceConfig) { p.setSourceConfig(s.id, f(s.config)) }

    private fun source(s: ContentSource): Screen = Screen(s.name, notes(s)) {
        val c = s.config
        buildList {
            add(Item.Info("Status", s.status()))
            add(Item.Toggle("Quelle aktiv", "", { s.config.enabled }, { v -> setCfg(s) { it.copy(enabled = v) } }))
            add(Item.Toggle("Reihen auf dem Startbildschirm", "", { s.config.visible }, { v -> setCfg(s) { it.copy(visible = v) } }))
            if (s !is PrimeSource) {
                add(Item.Slider("Inhalte pro Reihe", 4, 30, 1, { s.config.limit }, { v -> setCfg(s) { it.copy(limit = v) } }))
                add(Item.Choice("Aktualisieren alle", { listOf(5, 15, 30, 60, 180, 720, 1440).map { "$it" to if (it < 60) "$it Minuten" else "${it / 60} Stunden" } },
                    { "${s.config.intervalMin}" }, { v -> setCfg(s) { it.copy(intervalMin = v.toInt()) } }))
                for (r in s.subRows) add(Item.Toggle("Reihe: ${r.label}", "", { r.key in s.config.rows }, { on ->
                    setCfg(s) { it.copy(rows = if (on) it.rows + r.key else it.rows - r.key) } }))
            }
            when (s) {
                is JellyfinSource -> add(Item.TextInput("Server-Adresse", "http://192.168.178.10:8096", { s.server }, { s.server = it }))
                is TwitchSource -> {
                    add(Item.TextInput("Client-ID", "aus dev.twitch.tv/console", { s.clientId }, { s.clientId = it },
                        note = "Eigene Anwendung (Typ \"Öffentlich\") auf dev.twitch.tv anlegen, Device Code Flow erlauben."))
                    add(Item.TextInput("Sprache für \"Beliebt\"", "de (leer = alle)", { s.language }, { s.language = it }))
                }
                is YouTubeSource -> {
                    add(Item.TextInput("OAuth-Client-ID", "…apps.googleusercontent.com", { s.clientId }, { s.clientId = it },
                        note = "Google-Cloud-Projekt, YouTube Data API v3 aktivieren, OAuth-Client Typ \"TVs und Geräte mit begrenzter Eingabe\"."))
                    add(Item.TextInput("OAuth-Client-Secret", "", { s.clientSecret }, { s.clientSecret = it }, secret = true))
                    add(Item.TextInput("Region für \"Beliebt\"", "DE", { s.region }, { s.region = it }))
                }
                else -> Unit
            }
            if (s is DeviceAuth) {
                if (!s.isConfigured()) add(Item.Action("Anmelden", { s.authBlocker() ?: "Code am Handy bestätigen" }) {
                    val b = s.authBlocker()
                    if (b != null) Toast.makeText(a, b, Toast.LENGTH_LONG).show()
                    else a.startActivity(Intent(a, AuthActivity::class.java).putExtra(AuthActivity.EXTRA_SOURCE, s.id))
                }) else add(Item.Action("Abmelden", { "Gespeicherte Tokens löschen" }) {
                    a.confirm("Abmelden?", "Die gespeicherten Zugangstokens für ${s.name} werden gelöscht.") { s.signOut(); app.content.clear(s.id) }
                })
            }
            if (s.isConfigured() && c.enabled) add(Item.Action("Jetzt aktualisieren") {
                app.content.refreshStale(force = true); Toast.makeText(a, "Wird geladen …", Toast.LENGTH_SHORT).show()
            })
            if (!isInstalled(s.appPackage)) add(Item.Info("Hinweis", "Die passende App (${s.appPackage}) ist nicht installiert. Inhalte öffnen sich dann nicht oder im Browser."))
        }
    }

    private fun notes(s: ContentSource) = when (s) {
        is JellyfinSource -> "Offizielle Jellyfin-API. Anmeldung per Quick Connect (kein Passwort auf dem TV)."
        is YouTubeSource -> "YouTube bietet keine API für persönliche Empfehlungen. Möglich sind: neue Videos deiner Abos und \"Beliebt\". Wiedergabe in SmartTube."
        is TwitchSource -> "Offizielle Twitch-API: live gefolgte Kanäle und beliebte Streams."
        is PlexSource -> "Offizielle plex.tv-PIN-Anmeldung. Öffnet die Plex-App (keine dokumentierten Direktlinks)."
        is PrimeSource -> "Amazon bietet keine öffentliche Schnittstelle für Empfehlungen. Deshalb nur eine Verknüpfung zur App."
        else -> ""
    }

    private fun isInstalled(pkg: String?) = pkg == null || app.apps.isInstalled(pkg)

    private fun order(): Screen = Screen("Reihen und Reihenfolge", "Reihenfolge der Anbieter-Reihen unter den Favoriten.") {
        app.content.ordered().mapIndexed { i, s ->
            Item.Nav("${i + 1}. ${s.name}", { if (s.config.visible && s.config.enabled) "sichtbar" else "ausgeblendet" }) {
                Screen(s.name) { listOf(
                    Item.Action("Nach oben") { app.content.move(s.id, -1); a.pop() },
                    Item.Action("Nach unten") { app.content.move(s.id, 1); a.pop() },
                    Item.Toggle("Sichtbar", "", { s.config.visible }, { v -> setCfg(s) { it.copy(visible = v) } }),
                ) }
            }
        }
    }

    // ------------------------------------------------------------------ keys ------------------
    private fun keys(): Screen = Screen("Fernbedienungstasten",
        "Umbelegte Tasten wirken überall, wenn der Dienst \"TV Home – Tastenbelegung\" in den Bedienungshilfen aktiv ist; ohne Dienst nur auf dem Startbildschirm. Nicht umbelegte Tasten behalten ihre Funktion.") {
        val enabled = KeyRemapService.isEnabled(a)
        buildList {
            add(Item.Info("Dienst", if (enabled) "Aktiv" else "Aus. Einschalten: Android-Einstellungen > Bedienungshilfen > TV Home – Tastenbelegung."))
            add(Item.Action("Bedienungshilfen öffnen") { Actions.start(a, Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) })
            add(Item.Header("Tasten"))
            for (k in RemapKeys.keys) {
                val id = RemapKeys.id(k.code)
                add(Item.Nav(k.label, { Actions.label(a, p.keyBindings[id]) }) { keyTarget(k) })
            }
            add(Item.Header("Home-Taste"))
            add(Item.Toggle("Home öffnet TV Home", "Nur mit aktivem Dienst. Für Boxen, auf denen sich der Original-Launcher nicht ersetzen lässt.",
                { p.homeOpensTvHome }, { p.homeOpensTvHome = it }))
            add(Item.Toggle("Original-Startbildschirm ersetzen", "Erscheint er trotzdem (nach dem Einschalten, wenn eine App \"nach Hause\" springt, TV-Taste), wechselt der Dienst zu TV Home.",
                { p.replaceStockHome }, { p.replaceStockHome = it }))
            add(Item.Toggle("Home zweimal drücken: Apps schließen", "Öffnet die Übersicht der zuletzt verwendeten Apps (dort einzeln oder \"Close All\"). Einfaches Home reagiert dann ca. 0,35 s später.",
                { p.homeDoubleRecents }, { p.homeDoubleRecents = it }))
            add(Item.Toggle("Home lang drücken öffnet das App-Menü", "Nur mit aktivem Dienst. Sonst öffnet langes Home den App-Bereich des Original-Launchers.",
                { p.homeLongPressAppMenu }, { p.homeLongPressAppMenu = it }))
            add(Item.Header("Standby"))
            if (StandbyMode.canUse(a)) add(Item.Toggle("Home-Assistant-Tasten im Standby",
                "Power schaltet nur den Fernseher aus, die Box bleibt mit schwarzem Bild wach (mehr Stromverbrauch). Power oder eine andere Taste schaltet wieder ein. Nur mit aktivem Dienst.",
                { p.standbyKeys }, { p.standbyKeys = it }))
            else add(Item.Info("Home-Assistant-Tasten im Standby", "Braucht eine einmalige Freigabe per ADB, siehe docs/REMOTE.md."))
            add(Item.Nav("Tastentest", { "Zeigt, welche Tasten beim Launcher bzw. Dienst ankommen" }) { keyTest() })
        }
    }

    private fun bind(k: RemapKeys.Key, action: String) {
        val id = RemapKeys.id(k.code)
        p.keyBindings = if (action.isEmpty()) p.keyBindings - id else p.keyBindings + (id to action)
    }

    /** What a key does: default, launcher function, Home Assistant device or app. */
    private fun keyTarget(k: RemapKeys.Key): Screen {
        lateinit var screen: Screen
        screen = Screen(k.label, k.note) {
            val cur = p.keyBindings[RemapKeys.id(k.code)] ?: ""
            fun option(value: String, label: String) =
                Item.Action(if (value == cur) "●  $label" else "○  $label") { bind(k, value); a.pop() }
            buildList {
                add(option("", "Standard (nicht umbelegt)"))
                add(Item.Header("Home Assistant"))
                if (cur.startsWith(HaAction.PREFIX)) {
                    add(Item.Info("Aktuell", Actions.label(a, cur)))
                    add(Item.Action("Jetzt testen", { "Führt die Aktion einmal aus, wie ein Tastendruck" }) { Actions.run(a, cur) })
                }
                if (ha.isConfigured()) add(Item.Nav("Gerät, Szene oder Skript wählen") { haDomains(k, screen) })
                else add(Item.Nav("Home Assistant einrichten") { homeAssistant() })
                add(Item.Header("TV Home"))
                Actions.launcherActions.forEach { (v, l) -> add(option(v, l)) }
                add(Item.Header("Apps"))
                app.apps.all().forEach { add(option("app:${it.pkg}", it.label)) }
            }
        }
        return screen
    }

    // ------------------------------------------------------------------ Home Assistant --------
    private fun homeAssistant(): Screen {
        var status = if (ha.isConfigured()) "Eingerichtet, noch nicht geprüft" else "Adresse und Zugangstoken eintragen"
        lateinit var screen: Screen
        fun test() {
            status = "Wird geprüft …"; a.refreshIfShown(screen)
            scope.launch {
                status = try { "Verbunden mit ${ha.check()}" } catch (e: CancellationException) { throw e } catch (e: Exception) { "Fehler: ${ha.errorText(e)}" }
                a.refreshIfShown(screen)
            }
        }
        screen = Screen("Home Assistant", "Fernbedienungstasten steuern Geräte, Szenen und Skripte. Anfragen gehen nur beim Tastendruck und hier in den Einstellungen direkt an deinen Server.") {
            buildList {
                add(Item.Info("Status", status))
                add(Item.TextInput("Server-Adresse", "http://192.168.178.20:8123", { ha.server }, { ha.server = it; if (ha.isConfigured()) test() },
                    note = "http:// geht nur im Heimnetz. Eine neue Adresse löscht das gespeicherte Token."))
                add(Item.TextInput("Zugangstoken", "Langlebiges Zugriffstoken", { if (ha.hasToken) "gesetzt" else "" }, { ha.setToken(it); if (ha.isConfigured()) test() },
                    secret = true, note = "Home Assistant > Profil > Sicherheit > Langlebige Zugriffstokens. Am besten für einen eigenen Benutzer ohne Adminrechte."))
                if (ha.isConfigured()) {
                    add(Item.Action("Verbindung testen") { test() })
                    add(Item.Toggle("Rückmeldung anzeigen", "Kurze Meldung nach dem Tastendruck, z. B. \"Wohnzimmer: an\". Fehler werden immer gemeldet.",
                        { ha.showResult }, { ha.showResult = it }))
                    add(Item.Nav("Tasten belegen", { "Taste auswählen, dann \"Home Assistant\"" }) { keys() })
                    add(Item.Action("Verbindung löschen", { "Adresse und Token von diesem Gerät entfernen" }) {
                        a.confirm("Verbindung löschen?", "Tastenbelegungen bleiben erhalten, wirken aber erst nach erneutem Einrichten. Das Token zusätzlich in Home Assistant widerrufen.") {
                            ha.disconnect(); status = "Adresse und Zugangstoken eintragen"
                        }
                    })
                }
            }
        }
        return screen
    }

    private fun haDomains(k: RemapKeys.Key, target: Screen): Screen {
        var entities: List<HaEntity>? = null
        var error = ""
        var query = ""
        lateinit var screen: Screen
        fun load() {
            entities = null; error = ""
            scope.launch {
                try { entities = ha.entities() } catch (e: CancellationException) { throw e } catch (e: Exception) { error = ha.errorText(e) }
                a.refreshIfShown(screen)
            }
        }
        screen = Screen("Home Assistant", "Ziel für: ${k.label}") {
            val all = entities
            buildList {
                when {
                    error.isNotEmpty() -> {
                        add(Item.Info("Fehler", error))
                        add(Item.Action("Erneut versuchen") { load(); a.refreshIfShown(screen) })
                    }
                    all == null -> add(Item.Info("", "Geräte werden geladen …"))
                    all.isEmpty() -> add(Item.Info("", "Keine steuerbaren Geräte gefunden. Darf der Benutzer des Tokens sie sehen?"))
                    else -> {
                        add(Item.TextInput("Suchen", "Name oder Entity-ID", { query }, { query = it.trim() }, empty = "Alle Geräte durchsuchen"))
                        if (query.isNotEmpty()) {
                            val hits = all.filter { it.name.contains(query, true) || it.id.contains(query, true) }.take(60)
                            if (hits.isEmpty()) add(Item.Info("", "Nichts gefunden"))
                            hits.forEach { add(haEntityItem(it, k, target)) }
                        } else for ((d, label) in HaAction.domains) {
                            val list = all.filter { it.domain == d }
                            if (list.isNotEmpty()) add(Item.Nav(label, { "${list.size}" }) { Screen(label, "Ziel für: ${k.label}") { list.map { haEntityItem(it, k, target) } } })
                        }
                    }
                }
            }
        }
        load()
        return screen
    }

    private fun haEntityItem(e: HaEntity, k: RemapKeys.Key, target: Screen) = Item.Nav(e.name, { e.id }) {
        Screen(e.name, "Was soll die ${k.label} tun?") {
            HaAction.commands(e.domain, e.deviceClass).map { c ->
                Item.Action(c.label) { ha.rememberName(e); bind(k, HaAction(c.id, e.id).toString()); a.popTo(target) }
            }
        }
    }

    private fun keyTest(): Screen {
        KeyLog.listener = { a.refresh() }
        return Screen("Tastentest", "Taste auf der Fernbedienung drücken. \"Launcher\" = kommt in dieser App an, \"Dienst\" = kommt im Bedienungshilfen-Dienst an. Steht nichts da, verarbeitet die Firmware die Taste vorher.") {
            listOf(
                Item.Toggle("Tasten protokollieren", "Nur zum Testen einschalten", { p.keyDiagnostics }, { p.keyDiagnostics = it; if (!it) KeyLog.clear() }),
            ) + KeyLog.lines().map { Item.Info("", it) }
        }
    }

    // ------------------------------------------------------------------ system ----------------
    private fun debloat() = Screen("Debloating-Verwaltung",
        "Deaktivieren geht nur über das PC-Tool (ADB), mit Einzelbestätigung, Backup und Wiederherstellung:\n" +
            "python -I tools/tvdebloat.py review / apply / restore --all\nDie App selbst ändert keine Systempakete.") {
        val dis = app.apps.disabledPackages()
        listOf(Item.Header("Deaktivierte Pakete (${dis.size})")) +
            dis.map { Item.Info(it, "") }.ifEmpty { listOf(Item.Info("", "Keine.")) }
    }

    private fun isDefaultHome(): Boolean {
        val r = a.packageManager.resolveActivity(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME), 0)
        return r?.activityInfo?.packageName == a.packageName
    }

    private fun homeApp() = Screen("Standard-Home-App") {
        buildList {
            add(Item.Info("Status", if (isDefaultHome()) "TV Home ist die Standard-Home-App." else "Eine andere App ist Standard."))
            add(Item.Info("Einrichten", "Vom PC aus: python -I tools/tvdebloat.py home set\nZurück zum Original: python -I tools/tvdebloat.py home reset\nDer Original-Launcher bleibt installiert."))
            val homeSettings = Intent(Settings.ACTION_HOME_SETTINGS)
            if (a.packageManager.resolveActivity(homeSettings, 0) != null)
                add(Item.Action("Android: Standard-Home wählen") { Actions.start(a, homeSettings.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) })
            val stock = Intent(Intent.ACTION_MAIN).setComponent(ComponentName("com.google.android.tvlauncher", "com.google.android.tvlauncher.MainActivity"))
            if (a.packageManager.resolveActivity(stock, 0) != null)
                add(Item.Action("Original-Launcher einmal öffnen") { Actions.stockAllowed = true; Actions.start(a, stock.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) })
        }
    }

    private fun about() = Screen("Über TV Home") {
        listOf(
            Item.Info("Version", "${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})"),
            Item.Info("Updates", "Keine automatische Update-Suche. Neue Versionen werden manuell per ADB installiert."),
            Item.Info("Datenschutz", "Keine Telemetrie. Netzwerkzugriffe nur zu den Diensten, die du einschaltest (Wetter: Open-Meteo; Anbieter: deren offizielle APIs). Tokens liegen verschlüsselt im Android Keystore."),
            Item.Info("Hintergrundbilder", "Wikimedia Commons, freie Lizenzen (siehe CREDITS im Repository)."),
        )
    }
}
