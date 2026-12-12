# ADB-Verbindung per WLAN

Die Box spricht nur im eigenen Heimnetz mit dem PC. Es wird **kein** dauerhafter, ungeschützter
ADB-Zugang eingerichtet (kein `adb tcpip 5555`).

## 1. Entwickleroptionen einschalten

Einstellungen → Geräteeinstellungen → Info → **Build** sieben Mal mit OK bestätigen.

## 2. Kabelloses Debugging

Einstellungen → Geräteeinstellungen → Entwickleroptionen → **Kabelloses Debugging** einschalten →
„Gerät mit Kopplungscode koppeln“. Die Box zeigt Adresse, Kopplungsport und sechsstelligen Code.

```powershell
python -I tools\tvdebloat.py pair <box-ip>:<kopplungsport> <code>
```

Danach steht auf derselben Seite der **Verbindungsport** (er ist ein anderer als der Kopplungsport
und ändert sich nach jedem Neustart der Box):

```powershell
python -I tools\tvdebloat.py connect <box-ip>:<port>
```

Das Werkzeug merkt sich das Gerät in `state/device-serial.txt` (nicht eingecheckt). Für direkte
adb-Befehle immer `-s` angeben, weil Windows die Box oft doppelt sieht (einmal per IP, einmal per
mDNS-Name):

```powershell
adb devices -l
```

```powershell
adb -s <box-ip>:<port> shell getprop ro.product.model
```

## Nach einem Neustart der Box

Auf der WZONE-Box (geprüft am 12.12.2026) ist „Kabelloses Debugging“ nach dem Neustart **aus**.
Solange die Entwickleroption **USB-Debugging** an ist, lauscht die Firmware aber von selbst auf
Port **5555** im Heimnetz (`service.adb.tcp.port=5555`, ohne dass dieses Projekt etwas eingestellt
hat). Ein bereits gekoppelter PC kommt so wieder hinein:

```powershell
python -I tools\tvdebloat.py connect <box-ip>:5555
```

Fremde PCs brauchen trotzdem eine Bestätigung am Fernseher (`ro.adb.secure=1`, Schlüsselprüfung).
Wer das nicht will: USB-Debugging in den Entwickleroptionen ausschalten, wenn es nicht gebraucht
wird. Alternativ „Kabelloses Debugging“ wieder einschalten und den neuen Port verwenden.

## Sicherheit

- Kabelloses Debugging nur bei Bedarf einschalten und danach wieder aus.
- Gekoppelte PCs lassen sich unter „Kabelloses Debugging“ → gekoppelte Geräte entfernen.
- Die Werkzeuge speichern weder IP-Adressen noch Bluetooth-Adressen im Repository; der
  Gerätebericht wird vor dem Speichern bereinigt.

## Git Bash statt PowerShell

Gerätepfade wie `/sdcard/...` werden von Git Bash umgebogen. Davor `export MSYS_NO_PATHCONV=1`.
