# Debloating

Das Werkzeug `tools/tvdebloat.py` läuft auf dem PC und spricht per ADB mit der Box. Es
**deaktiviert** Pakete für den Hauptnutzer (`pm disable-user --user 0`). Es deinstalliert nichts,
braucht kein Root und ändert keine Firmware. Jede Deaktivierung lässt sich mit `pm enable`
rückgängig machen ([RESTORE.md](RESTORE.md)).

**Ausblenden ≠ Deaktivieren.** Ausblenden passiert im Launcher (App-Menü → Option „Im App-Menü
ausblenden“) und ändert am System nichts. Deaktivieren macht nur dieses Werkzeug, nur mit deiner
Zustimmung.

## Kategorien

Die Einstufung steht in `devices/wzone-hnd/packages.toml` – mit Name, Funktion, Begründung,
Risiko, Auswirkungen und Wiederherstellung je Paket.

| Kat. | Bedeutung | Deaktivieren |
|---|---|---|
| 1 | unkritisch, wahrscheinlich unnötig (z. B. Partner-Werbung, Feedback, Druckdienst) | nach Bestätigung mit `ja` |
| 2 | optional, je nach Nutzung (z. B. Netflix, YouTube, Cast, Hersteller-OTA) | nach Bestätigung mit `ja` |
| 3 | wichtig für Android-TV-Funktionen; **unbekannte Systempakete landen immer hier** | nur nach Eintippen des vollen Paketnamens |
| 4 | systemkritisch | **nie**, auch nicht mit Zustimmung |

Kategorie 4 umfasst u. a.: Android-System, System-UI, TV-Einstellungen, Google Assistant und
Sprachsteuerung (Katniss), Sprachausgabe, Gboard, Google Play-Dienste, Play Store,
Google-Dienste-Framework, Empfehlungsdienst (hält eine Systemrolle), Fernbedienungsdienste
(`tv.remote.service`, `com.nes.blerc`, `com.nes.tvglobalkeyhandler`), Hersteller-Kerndienste,
alle `com.droidlogic.*`-Pakete (HDMI, CEC, Video, Audio), Bluetooth, WebView, Netzwerk-Stack,
Paketinstallation, Berechtigungen, alle Provider und Aerial Views.

Zusätzlich sperrt das Werkzeug bei jedem Lauf automatisch alles, was auf der Box gerade eine
Rolle innehat (Home, Assistant, Sprachsuche, Tastatur, Bildschirmschoner, TV-Eingänge,
Bedienungshilfen) oder als „persistent“ läuft – unabhängig von der Liste.

## Ablauf

```powershell
python -I tools\tvdebloat.py analyze
```

Liest die Box nur aus und schreibt `devices/wzone-hnd/device-report.md` und `.json`
(ohne Seriennummer und Bluetooth-Adressen).

```powershell
python -I tools\tvdebloat.py review
```

Zeigt alle Pakete nach Kategorie; `--all` auch Kategorie 4. Ändert nichts.

```powershell
python -I tools\tvdebloat.py apply com.google.android.feedback
```

1. Neue Analyse der Box.
2. Pro Paket eine Karte: Name, Funktion, Kategorie, Begründung, Risiko, Auswirkungen,
   Wiederherstellung. Du bestätigst jedes Paket einzeln (Kategorie 3: vollen Paketnamen tippen).
3. Bei mehreren Paketen: Zusammenfassung und eine abschließende Bestätigung.
4. Backup (`backups/<zeit>/snapshot.json`: alle Pakete mit Version und Zustand, Home-App,
   relevante Einstellungen).
5. Deaktivierung **einzeln**, jeweils geprüft mit `pm list packages -d` und im Journal
   `state/journal.jsonl` vermerkt.
6. Kontrolle, dass Assistant, Sprachsuche, Tastatur, Einstellungen und Home noch auflösen.

Es gibt keine Option, Rückfragen zu überspringen, und keine Massendeaktivierung.

```powershell
python -I tools\tvdebloat.py status
```

Zeigt, was das Werkzeug geändert hat und ob der aktuelle Zustand dazu passt.

## Empfehlung für die WZONE-Box

Sinnvoll ist meist nur Kategorie 1, vor allem `com.nes.leanbacklauncher.partnercustomizer`
(Werbe- und Partnerreihen) – und das auch nur, wenn der Original-Launcher überhaupt noch
benutzt wird. Mit TV Home als Startbildschirm ist die Werbung ohnehin weg; dann bringt
Debloating vor allem etwas weniger Speicher- und Netzlast.

Vorsicht bei Kategorie 2 „Hersteller-OTA“ (`com.nes.remoteota.*`): ohne sie kommen keine
Firmware-Updates des Herstellers mehr.

## Andere Geräte

Für ein anderes Gerät einen Ordner unter `devices/` mit eigener `packages.toml` anlegen und
`--device-dir` angeben. Alles, was dort nicht steht, gilt als Kategorie 3.
