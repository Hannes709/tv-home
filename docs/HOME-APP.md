# Als Standard-Home-App einrichten

Der Original-Launcher `com.google.android.tvlauncher` bleibt **installiert und aktiviert**. Er ist
die Rückfallebene, falls mit TV Home etwas nicht stimmt.

## Mit dem Werkzeug (empfohlen)

```powershell
python -I tools\tvdebloat.py home set
```

Das Werkzeug zeigt die aktuelle und die neue Home-App, fragt nach `ja`, legt ein Backup an,
setzt die Home-App mit `cmd package set-home-activity` und schreibt die Änderung ins Journal.
Für den Debug-Build: `home set --debug`.

Zurück zum Original:

```powershell
python -I tools\tvdebloat.py home reset
```

## Ohne PC

Viele Android-TV-Firmwares haben keine Auswahl für die Home-App in den Einstellungen. Wenn die
Box beim Drücken von Home fragt, welche App verwendet werden soll, „TV Home“ und „Immer“ wählen.
In den Launcher-Einstellungen unter **Standard-Home-App** zeigt TV Home an, ob es Standard ist,
und bietet „Original-Launcher einmal öffnen“ an.

## Was zu erwarten ist

- **Home-Taste**: öffnet TV Home, auch aus jeder App heraus.
- **Zurück auf dem Startbildschirm**: tut nichts (bzw. springt aus den Empfehlungen nach oben).
- **Home lang drücken**: öffnet ab Werk den App-Bereich des Original-Launchers. Mit aktivem
  Tasten-Dienst kann es stattdessen das App-Menü von TV Home öffnen ([REMOTE.md](REMOTE.md)).
- **TV-Taste (GUIDE)**: öffnet ab Werk den Original-Launcher. Auf Wunsch umbelegen.

## WZONE-Box: der Original-Launcher gewinnt immer

Auf der Box geprüft: `home set` macht TV Home zum Inhaber der Home-Rolle, die Home-Taste öffnet
aber trotzdem `com.google.android.tvlauncher`. Der Original-Launcher meldet sich mit Priorität 2,
TV Home mit 0. Android wertet die gewählte Standard-App nur unter den Kandidaten mit der
höchsten Priorität aus, und eine App ohne Systemrechte kann keine höhere Priorität bekommen.

TV Home wird auf dieser Box also nur dann Startbildschirm, wenn der Original-Launcher
**deaktiviert** wird. **Auf der WZONE-Firmware (Build 7620) ist das gesperrt:** `pm disable-user
com.google.android.tvlauncher` antwortet mit „Warning! This command is illegal!“ und ändert nichts
(geprüft am 12.12.2026). Die folgenden Abschnitte gelten für Firmwares ohne diese Sperre. Das ist eine eigene, ausdrücklich bestätigte und umkehrbare Änderung
(Kategorie 3, Bestätigung mit dem vollen Paketnamen):

```powershell
python -I tools\tvdebloat.py apply com.google.android.tvlauncher
```

Was dann wegfällt, solange er deaktiviert ist:

- die Werbe- und Empfehlungszeilen des Original-Launchers (gewollt),
- sein App-Bereich beim langen Drücken von Home (TV Home kann das mit dem Tasten-Dienst ersetzen),
- die TV-Taste (GUIDE) hat ohne Umbelegung keine Funktion mehr,
- seine Eingangsauswahl und Startbildschirm-Einstellungen.

Assistant, Sprachsuche, Play Store, Einstellungen und alle Apps bleiben unberührt. Fällt TV Home
aus, springt Android auf `FallbackHome` der TV-Einstellungen; über ADB ist der Launcher jederzeit
wieder da:

```powershell
python -I tools\tvdebloat.py restore com.google.android.tvlauncher
```
