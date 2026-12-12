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
(geprüft am 12.12.2026). Dasselbe gilt für das Deaktivieren nur der Activity
`com.google.android.tvlauncher/.MainActivity`.

### Lösung auf der WZONE-Box: Home über den Tasten-Dienst

Ohne weitere Systemänderung übernimmt der Bedienungshilfen-Dienst „TV Home – Tastenbelegung“
([REMOTE.md](REMOTE.md)) die Home-Funktion. In den Launcher-Einstellungen → Fernbedienungstasten:

- **Home öffnet TV Home**: der Dienst fängt die Home-Taste ab und öffnet TV Home.
- **Original-Startbildschirm ersetzen**: erscheint der Startbildschirm des Original-Launchers
  trotzdem (nach dem Einschalten, wenn eine App „nach Hause“ springt, TV-Taste), wechselt der
  Dienst sofort zu TV Home. Dafür sieht er nur Paket- und Klassennamen neuer Fenster, keine Inhalte.
  „Original-Launcher einmal öffnen“ in den Einstellungen bleibt möglich.

Auf der Box geprüft: Home aus Jellyfin, TV-Taste und der Home-Aufruf einer App öffnen TV Home;
Assistant-Taste und Suche funktionieren unverändert.

Grenzen: Ist der Dienst aus (oder hat Android ihn nach einem Absturz beendet), verhält sich alles
wieder wie ab Werk. Nach dem Einschalten der Box ist etwa 3–4 Sekunden der Original-Launcher zu
sehen, bis der Dienst läuft (nach einem Neustart geprüft). Direkt nach einem Update von TV Home
kann der Original-Launcher vorn bleiben, bis du einmal Home drückst – der Dienst startet dann neu. Langes Home öffnet bei aktivem „Home öffnet TV Home“ ebenfalls TV Home (oder das
App-Menü, wenn diese Option an ist), nicht mehr den App-Bereich des Original-Launchers.

### Firmwares ohne diese Sperre

Auf Firmwares ohne diese Sperre ist das Deaktivieren eine eigene, ausdrücklich bestätigte und
umkehrbare Änderung (Kategorie 3, Bestätigung mit dem vollen Paketnamen):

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
