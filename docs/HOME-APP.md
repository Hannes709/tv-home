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

## Wenn sich der Original-Launcher wieder vordrängt

Der Original-Launcher hat eine höhere Priorität als normale Apps. Falls er nach einem Neustart
wieder Standard ist, zuerst `home set` wiederholen. Erst wenn das nicht hält, kann man ihn
als **eigene, ausdrücklich bestätigte und umkehrbare** Änderung deaktivieren
(`apply com.google.android.tvlauncher`, Kategorie 3). Das ist bewusst nicht der Standard.
