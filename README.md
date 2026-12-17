# tv-home für die WZONE-Box

Ein schlanker Android-TV-Launcher im klassischen Android-TV-Stil und ein PC-Werkzeug für
**einzeln bestätigtes, umkehrbares** Debloating per ADB. Entwickelt und getestet auf der
WZONE-Box (SEI Robotics, Gerät `HND`, Android 14, Amlogic, 32 Bit, 2 GB RAM).

Fork von [mihirgupta0900/tv-home](https://github.com/mihirgupta0900/tv-home). Der ursprüngliche
Apple-TV-artige Java-Launcher und die Bash-Skripte sind ersetzt (sie liegen in der Git-Historie);
`examples/tcl-google-tv-g07` und `PROMPT.md` stammen aus dem Originalprojekt.

## Was es kann

**Launcher** (`launcher/`, Kotlin, klassische Views, keine Hintergrunddienste)

- Startbildschirm nur mit Favoriten (eine Reihe großer Kacheln, frei sortierbar), App-Menü-Knopf
  und Zahnrad. Kopfzeile mit Uhrzeit (12/24 h), Wochentag, Datum, Wetter (Ort frei wählbar,
  Open-Meteo, kein Standortzugriff) und WLAN-Status mit Signalstärke.
- Empfehlungsreihen erst nach **Nach unten**: Jellyfin, Twitch, YouTube (Abos, Wiedergabe in
  SmartTube), Plex, Prime Video (nur App-Kachel). Jede Quelle einzeln schalt-, sortier- und
  begrenzbar. Ohne Netz bleiben zwischengespeicherte Inhalte bzw. die Reihen verschwinden sauber.
- App-Menü: alle nicht ausgeblendeten Apps alphabetisch, Suche mit Bildschirmtastatur und
  Live-Filter, Sprachsuche über die vorhandene Google-Spracheingabe.
- Hintergründe: Landschaften, „Luftaufnahmen“, eigene Bilder und
  Immich-Alben (offline gespeichert), frei kombinierbar, oder einfarbig; Wechsel
  automatisch/manuell, Intervall, Bildauswahl, Helligkeit, Abdunklung, Füllen/Einpassen.
  **Keine Video-Hintergründe** – Aerial Views bleibt der eigenständige Bildschirmschoner.
- Schnelleinstellungen (Zahnrad) und vollständige Launcher-Einstellungen (Zahnrad lang drücken
  oder im Schnellpanel „Launcher-Einstellungen“ wählen).
- Optionale Tastenumbelegung (Netflix-, YouTube-, Prime-, Play-, TV-Taste u. a.) über einen
  Bedienungshilfen-Dienst, standardmäßig aus. Nicht belegte Tasten behalten ihre Funktion.
- Tasten können auch Geräte, Szenen und Skripte in **Home Assistant** steuern (direkt über deinen
  Server, Token verschlüsselt gespeichert).

**Debloat-Werkzeug** (`tools/tvdebloat`, Python 3.11+, nur Standardbibliothek)

- `analyze` liest das Gerät nur aus, `review` zeigt jedes Paket mit Kategorie 1–4.
- `apply` deaktiviert nur einzeln bestätigte Pakete (`pm disable-user`), mit Backup vorher und
  Journal; Kategorie 4 (systemkritisch) wird nie angefasst.
- `restore` macht einzelne, mehrere oder alle Änderungen rückgängig.

## Schnellstart (Windows, PowerShell)

Voraussetzungen: Android SDK Platform-Tools (adb), JDK 17, Python 3.11 oder neuer.

```powershell
python -I tools/tvdebloat.py pair <box-ip>:<kopplungsport> <kopplungscode>
python -I tools/tvdebloat.py connect <box-ip>:<port>
.\launcher\gradlew.bat -p launcher assembleRelease
```

Danach weiter in [docs/INSTALL.md](docs/INSTALL.md).

## Dokumentation

| Thema | Datei |
|---|---|
| Bauen und installieren | [docs/INSTALL.md](docs/INSTALL.md) |
| ADB-Verbindung per WLAN | [docs/ADB.md](docs/ADB.md) |
| Als Standard-Home-App einrichten | [docs/HOME-APP.md](docs/HOME-APP.md) |
| Immich-Alben als Hintergrund | [docs/IMMICH.md](docs/IMMICH.md) |
| Fernbedienung und Tastenumbelegung | [docs/REMOTE.md](docs/REMOTE.md) |
| Content-Anbieter einrichten | [docs/CONTENT-SOURCES.md](docs/CONTENT-SOURCES.md) |
| Debloating | [docs/DEBLOAT.md](docs/DEBLOAT.md) |
| Wiederherstellung | [docs/RESTORE.md](docs/RESTORE.md) |
| Bekannte Einschränkungen | [docs/LIMITATIONS.md](docs/LIMITATIONS.md) |
| Was auf der Box geprüft wurde | [docs/TEST-REPORT.md](docs/TEST-REPORT.md) |

## Grundsätze

- Google Assistant, Sprachsteuerung und alle normalen Android-TV-Funktionen bleiben erhalten.
- Keine Systemänderung ohne ausdrückliche Zustimmung; jede Deaktivierung ist umkehrbar.
  Ausblenden (im Launcher) und Deaktivieren (im System) sind getrennte Funktionen.
- Kein Root, keine Deinstallation von Systempaketen, keine Firmware-Änderungen.
- Keine Telemetrie, keine automatische Update-Suche, keine Klartext-Passwörter.
- Sicherheit und Stabilität gehen vor Funktionsumfang.

## Lizenz

MIT, siehe [LICENSE](LICENSE). Bildnachweise der Hintergründe:
`launcher/app/src/main/assets/wallpapers/landscape/CREDITS.md`.
