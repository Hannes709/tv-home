# Wiederherstellung

Alles, was das Projekt am System ändert, steht im Journal `state/journal.jsonl` und hat vorher
ein Backup in `backups/<zeit>/`. Beide Ordner liegen nur auf deinem PC (nicht im Repository).
Jede Wiederherstellung fragt vorher nach `ja`.

## Einzelne Pakete

```powershell
python -I tools\tvdebloat.py restore com.google.android.feedback com.android.printspooler
```

## Alles, was das Werkzeug deaktiviert hat

```powershell
python -I tools\tvdebloat.py restore --all
```

Geht das Journal rückwärts durch und aktiviert jedes Paket wieder, das dieses Werkzeug
deaktiviert hat. Pakete, die schon vorher deaktiviert waren (auf der WZONE-Box z. B.
`com.nes.seilivetv`), bleiben so, wie sie vorher waren.

## Zustand eines Backups

```powershell
python -I tools\tvdebloat.py restore --snapshot 20261212-194000
```

Aktiviert die vom Werkzeug deaktivierten Pakete wieder, die zum Zeitpunkt dieses Backups aktiv
waren. Die Backup-IDs sind die Ordnernamen unter `backups/`.

## Home-App zurück zum Original

```powershell
python -I tools\tvdebloat.py home reset
```

## Ohne das Werkzeug

Ein deaktiviertes Paket lässt sich immer direkt per ADB einschalten:

```powershell
adb -s 192.168.178.51:<port> shell pm enable <paket>
```

Liste aller deaktivierten Pakete:

```powershell
adb -s 192.168.178.51:<port> shell pm list packages -d
```

Ohne PC: Einstellungen → Apps → „Alle Apps anzeigen“ → deaktivierte App → **Aktivieren**
(bei manchen Systemkomponenten blendet Android diese Schaltfläche aus; dann per ADB).

## Notfall: Box startet in einen leeren Bildschirm

Kann eigentlich nicht passieren, weil der Original-Launcher nie deaktiviert wird und Android
sonst `FallbackHome` der Einstellungen nutzt. Falls doch: ADB verbinden und

```powershell
adb -s 192.168.178.51:<port> shell cmd package set-home-activity com.google.android.tvlauncher/.MainActivity
```

Als letzter Ausweg setzt ein Zurücksetzen auf Werkseinstellungen alle Deaktivierungen zurück
(dabei gehen aber auch alle Apps und Anmeldungen verloren).
