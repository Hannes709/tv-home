# ADB-Verbindung per WLAN

Die Box spricht nur im eigenen Heimnetz mit dem PC. Es wird **kein** dauerhafter, ungeschützter
ADB-Zugang eingerichtet (kein `adb tcpip 5555`).

## 1. Entwickleroptionen einschalten

Einstellungen → Geräteeinstellungen → Info → **Build** sieben Mal mit OK bestätigen.

## 2. Kabelloses Debugging

Einstellungen → Geräteeinstellungen → Entwickleroptionen → **Kabelloses Debugging** einschalten →
„Gerät mit Kopplungscode koppeln“. Die Box zeigt Adresse, Kopplungsport und sechsstelligen Code.

```powershell
python -I tools\tvdebloat.py pair 192.168.178.51:<kopplungsport> <code>
```

Danach steht auf derselben Seite der **Verbindungsport** (er ist ein anderer als der Kopplungsport
und ändert sich nach jedem Neustart der Box):

```powershell
python -I tools\tvdebloat.py connect 192.168.178.51:<port>
```

Das Werkzeug merkt sich das Gerät in `state/device-serial.txt` (nicht eingecheckt). Für direkte
adb-Befehle immer `-s` angeben, weil Windows die Box oft doppelt sieht (einmal per IP, einmal per
mDNS-Name):

```powershell
adb devices -l
```

```powershell
adb -s 192.168.178.51:<port> shell getprop ro.product.model
```

## Nach einem Neustart der Box

Kabelloses Debugging bleibt meist an, aber der Port wechselt: neuen Port auf der Box ablesen und
`connect` erneut ausführen. Die Kopplung bleibt bestehen.

## Sicherheit

- Kabelloses Debugging nur bei Bedarf einschalten und danach wieder aus.
- Gekoppelte PCs lassen sich unter „Kabelloses Debugging“ → gekoppelte Geräte entfernen.
- Die Werkzeuge speichern weder IP-Adressen noch Bluetooth-Adressen im Repository; der
  Gerätebericht wird vor dem Speichern bereinigt.

## Git Bash statt PowerShell

Gerätepfade wie `/sdcard/...` werden von Git Bash umgebogen. Davor `export MSYS_NO_PATHCONV=1`.
