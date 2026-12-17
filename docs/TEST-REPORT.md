# Testbericht

Gerät: WZONE (SEI Robotics, `HND`), Android 14, Firmware `BOTECH/SEI600BT4/HND:14/UKG3.240613.001/7620`.
Stand: 12.12.2026. Getestet mit dem **Debug-Build** `de.hannes.tvhome.debug`, per ADB über WLAN
gesteuert (`input keyevent`) und mit Bildschirmfotos (`screencap`) geprüft. Tasten der echten
Fernbedienung wurden von Hand gedrückt.

`home set --debug` wurde mit Zustimmung ausgeführt: TV Home hält jetzt die Home-Rolle, **die
Home-Taste öffnet aber weiter den Original-Launcher**, weil dieser mit Priorität 2 jede gewählte
Home-App schlägt (siehe HOME-APP.md). Die Home-Taste übernimmt deshalb der Tasten-Dienst.

Legende: ✅ verifiziert · ⚠️ teilweise · ❌ nicht verifiziert

## Build und Tests

| Prüfung | Ergebnis |
|---|---|
| `assembleDebug`, `assembleRelease` | ✅ ohne Fehler |
| Reproduzierbar: 2× `clean assembleRelease`, SHA-256 des unsignierten APK | ✅ identisch (`bf944be0…7e50`) |
| Kotlin-Unit-Tests (Suche, Sprachsuche, Tasten, Wetter, Heimnetz-Prüfung, Sammelreihen, Home-Assistant-Aktionen, Immich-Abgleich, Bildquellen) | ✅ 16/16 |
| Python-Tests Debloat-Werkzeug (Parser, Schutzregeln, Bestätigungen, Journal, Restore) | ✅ 14/14 |
| Signierter Release-Build | ❌ braucht deinen eigenen Schlüssel (INSTALL.md) |

## Launcher auf der Box

| Funktion | Ergebnis | Nachweis |
|---|---|---|
| Startbildschirm: Hintergrund, Uhrzeit 24 h, Datum, WLAN-Symbol mit Balken, Favoritenreihe | ✅ | Bildschirmfoto |
| Fokus-Effekt (Vergrößerung + Rahmen), Startfokus auf erstem Favorit | ✅ | Bildschirmfoto |
| D-Pad: Favoriten ↔ App-Menü-Knopf ↔ Zahnrad | ✅ | `input keyevent` |
| Zurück auf dem Startbildschirm: keine Aktion | ✅ | oberste Activity bleibt TV Home |
| Favorit starten (SmartTube) | ✅ | oberste Activity = SmartTube |
| App-Menü: alle Apps alphabetisch, Favoriten markiert | ✅ | Bildschirmfoto |
| Suche mit Bildschirmtastatur, Live-Filter („you“ → YouTube, YouTube Music) | ✅ | Bildschirmfoto |
| Sprachsuche: Mikrofon öffnet die Google-Spracheingabe direkt (kein Auswahldialog) | ✅ | oberste Activity = Katniss VoiceInputActivity |
| Sprachsuche mit gesprochenem Text bis zum Ergebnis | ⚠️ Logik per Unit-Test, echtes Sprechen nicht getestet |
| Favorit hinzufügen (App-Menü → Menütaste), überlebt Beenden des Prozesses, wieder entfernen | ✅ | Bildschirmfotos |
| Favoriten verschieben | ❌ |
| Schnelleinstellungen (WLAN, Lautstärke, Stumm, Bild & Ton, Bildschirmschoner, Hintergrund, Android-Einstellungen) | ✅ angezeigt; einzelne Einträge nicht ausgelöst |
| Launcher-Einstellungen (Zahnrad lang drücken), Hauptliste | ✅ | Bildschirmfoto |
| Unterseiten der Einstellungen einzeln | ❌ |
| Empfehlungsbereich nach unten ohne Quelle: Kachel „Anbieter einrichten“ öffnet die Anbieter-Einstellungen | ✅ Bildschirmfoto |
| Sammelreihen „Fortsetzen“/„Für dich empfohlen“ | ⚠️ Logik per Unit-Test, mit echten Daten nicht getestet |
| Jellyfin über `http://` im Heimnetz | ⚠️ Netzwerk-Konfiguration im APK geprüft, Adressprüfung per Unit-Test; echter Server nicht getestet |
| Favoritenreihe tiefer (66 %, einstellbar 40–75 %) | ✅ Bildschirmfoto |
| Kachelinhalt mit denselben runden Ecken wie der Fokusrahmen | ✅ Bildschirmfoto |
| Jellyfin, Twitch, YouTube, Plex | ❌ noch keine Zugangsdaten/Server eingetragen |
| Wetter | ❌ noch kein Ort gewählt |
| Immich: Albumauswahl, Abgleich, entferntes Bild wird gelöscht, neues kommt dazu | ✅ gegen einen nachgebauten Testserver |
| Immich: erster Abgleich mit dem echten Server | ✅ 11 Bilder auf der Box |
| Hintergrund: mehrere Bildquellen einzeln ein- und ausschalten | ✅ |
| Immich: Server aus → Bilder bleiben und werden angezeigt, auch nach App-Neustart | ✅ Bildschirmfoto |
| Immich: automatischer Abgleich über die Zeit, große Alben | ❌ noch nicht getestet |
| Automatischer Hintergrundwechsel | ❌ |
| Eigene Bilder | ❌ |
| Arbeitsspeicher (PSS) | ✅ TV Home 66 MB (Debug) gegenüber Original-Launcher 152 MB |

## Fernbedienung

| Prüfung | Ergebnis |
|---|---|
| Alle Sondertasten erreichen einen Bedienungshilfen-Dienst vor der Firmware | ✅ (Test-Dienst, danach wieder ausgeschaltet und Einstellungen auf den alten Wert zurückgesetzt) |
| Keycodes Netflix 5117, YouTube 5118, Prime 5116, Play 5122, TV = GUIDE | ✅ |
| Langes Home sichtbar für den Dienst | ✅ |
| Umbelegung der Sondertasten mit dem fertigen Dienst | ❌ noch keine Taste belegt |
| Dienst per ADB eingeschaltet (vorher: keine Bedienungshilfen, `accessibility_enabled=0`) | ✅ |
| Home aus Jellyfin → TV Home | ✅ mit der echten Fernbedienung direkt, ohne Zwischenbild (vom Nutzer bestätigt); per ADB simulierte Tasten erreichen den Dienst nicht, dort greift „Original-Startbildschirm ersetzen“ |
| Home Assistant: Verbindung, falsches Token, Geräteauswahl, Belegung, „Jetzt testen“ mit Rückmeldung | ✅ gegen einen nachgebauten Testserver (Aufruf kam dort an, Bildschirmfoto) |
| Home Assistant: echter Server und echte Fernbedienungstaste | ✅ vom Nutzer bestätigt |
| Garage: „Öffnen“ wird nicht angeboten | ✅ |
| Bereitschaftsmodus: Power aus → Box wach, Fernseher meldet Standby; Power an → beide an, HDMI-Einstellungen zurückgestellt | ✅ ein Durchlauf mit simulierter Power-Taste, 30 s (Protokoll) |
| Bereitschaftsmodus: Box lässt sich nicht wecken → echter Standby, Einstellungen zurückgestellt | ✅ (Protokoll) |
| Bereitschaftsmodus mit der echten Fernbedienung | ✅ vom Nutzer bestätigt |
| Bereitschaftsmodus über mehrere Stunden | ❌ noch nicht getestet |
| Einstellungen → Home → Einstellungen: Einstellungen kommen wieder nach vorn | ✅ (vorher erschien nur der Startbildschirm) |
| TV-Taste → TV Home („Original-Startbildschirm ersetzen“) | ✅ |
| Home-Aufruf einer App (`am start -c HOME`) → TV Home | ✅ |
| Assistant-Taste und Suche-Taste öffnen den Google Assistant | ✅ Bildschirmfoto |
| Apps-Übersicht `com.nes.recents` (Close All) per Intent erreichbar | ✅ Bildschirmfoto |
| Home zweimal mit der echten Fernbedienung → Apps-Übersicht | ✅ vom Nutzer bestätigt |
| YouTube: Anmeldung per Code, Reihe „Neu von deinen Abos“ | ✅ Bildschirmfoto |
| YouTube: getrennte Reihen „Live von deinen Abos“, „Neue Videos deiner Abos“, „Empfohlen“ | ✅ Bildschirmfoto |
| YouTube: „Empfohlen“ und „Empfohlene Shorts“ getrennt | ✅ Bildschirmfoto |
| Taste rechts gedrückt halten / schnell durch Reihen gehen (auch beim Nachladen): Fokus bleibt in der Reihe | ✅ per schnell gesendeten ADB-Tasten, 7 Reihen ohne Fokusverlust (vorher mit echter Fernbedienung nachgestellt und protokolliert); mit echter Fernbedienung vom Nutzer bestätigt |
| Neue Unterreihen werden bei bestehender Einrichtung automatisch eingeschaltet | ✅ (Einstellung danach `live, subs, recommended`) |
| Twitch: Anmeldung per Code, Reihe „Gefolgt & live“ | ✅ Bildschirmfoto |
| Twitch-Kacheln: Streamtitel oben, darunter Streamer · Spiel · Zuschauer | ✅ Bildschirmfoto |
| Langer Titel der ausgewählten Kachel läuft durch (alle Anbieter) | ✅ zwei Bildschirmfotos im Abstand von 2 s |
| Twitch-Kachel startet den Live-Stream in der Twitch-App (`twitch://stream/…`) | ✅ Bildschirmfoto |
| Nach einem Update von TV Home werden zwischengespeicherte Reihen sofort neu geladen | ✅ (Cache enthielt danach die neuen Links) |
| Neustart (mit Zustimmung): Dienst startet automatisch, TV Home nach ca. 3,5 s im Vordergrund; davor ist der Original-Launcher zu sehen | ✅ logcat |
| Einstellungen (Favoriten, Tasten-Optionen) nach Neustart erhalten | ✅ |

## Debloat-Werkzeug auf der Box

| Prüfung | Ergebnis |
|---|---|
| `analyze` (nur lesend), Bericht ohne Seriennummer/BT-Adressen | ✅ |
| `review`: alle Pakete eingestuft, keines „unbekannt“ | ✅ |
| `apply com.google.android.tvlauncher` (mit Zustimmung) | ⚠️ Backup angelegt, Firmware lehnt ab („This command is illegal!“), Paket unverändert aktiv, Fehler im Journal |
| `restore` an einem echten Paket | ❌ |
| `home set` | ⚠️ Rolle gesetzt und im Journal, Home-Taste bleibt beim Original-Launcher (Priorität) |
| `home reset` | ❌ |

## Noch offen (braucht dich)

1. Optional ein Probe-Paket aus Kategorie 1 deaktivieren und mit `restore --all` zurückholen.
2. Jellyfin-Server-Adresse (und bei Bedarf Twitch-/YouTube-Zugangsdaten), Wetter-Ort.
3. Eigenen Release-Schlüssel anlegen.
