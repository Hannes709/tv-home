# Fernbedienung und Tastenumbelegung

Fernbedienung der WZONE-Box: „B21 Keyboard“ (Bluetooth). Messung auf der Box mit `getevent`,
logcat und einem Test-Bedienungshilfen-Dienst; jede Taste wurde von Hand gedrückt.

## Messergebnis

| Taste | Keycode | Ab Werk | Im Launcher | Umbelegbar |
|---|---|---|---|---|
| Home | 3 `HOME` | Home-App | Startbildschirm | nein (bleibt Home) |
| Home zweimal | 3, 3 | – | – | ja, optional → Apps-Übersicht (Standard an) |
| Home lang | 3 lang | App-Bereich des Original-Launchers | – | ja, optional → App-Menü |
| Zurück | 4 `BACK` | zurück | auf Start: keine Aktion | nein |
| D-Pad, OK | 19–23 | Navigation | Navigation | nein |
| Lauter/Leiser/Stumm | 24/25/164 | Systemlautstärke | unverändert | nein |
| Power | 26 | Standby | unverändert | nein |
| Assistant/Mikrofon | `ASSIST`/`VOICE_ASSIST` | Google Assistant | unverändert | nein |
| Netflix | 5117 (herstellereigen) | startet Netflix | – | **ja** |
| YouTube | 5118 (herstellereigen) | startet YouTube | – | **ja** |
| Prime Video | 5116 (herstellereigen) | startet Prime Video | – | **ja** |
| Google Play | 5122 (herstellereigen) | startet Play Store | – | **ja** |
| TV | 172 `GUIDE` | öffnet den Original-Launcher | – | **ja** |
| Lesezeichen | 174 `BOOKMARK` | ohne Funktion | – | **ja** |
| Einstellungen | 176 `SETTINGS` | Android-Einstellungen | – | **ja** |
| CH+/CH− | 166/167 | – | – | nein (nicht angeboten) |

Die App-Tasten (5116–5122) verarbeitet die Firmware-App `com.nes.tvglobalkeyhandler`. Ein
Bedienungshilfen-Dienst mit Tastenfilter bekommt **jede** dieser Tasten, bevor die Firmware
reagiert. Das funktioniert ohne Root.

## So funktioniert die Umbelegung

- Dienst „TV Home – Tastenbelegung“, **standardmäßig aus**.
- Er reagiert nur auf Tasten, die du in den Launcher-Einstellungen belegt hast. Alle anderen
  Tasten gehen unverändert an das System, auch die nicht belegten Sondertasten.
- Belegte Tasten lösen ihre Aktion beim Loslassen aus.
- Mögliche Ziele: beliebige App, App-Menü, Startbildschirm, Empfehlungen, Schnelleinstellungen,
  Launcher-Einstellungen, Android-Einstellungen, Bildschirmschoner, Sprachsuche, Geräte, Szenen und Skripte aus
  [Home Assistant](#home-assistant).
- Der Dienst liest keine Bildschirminhalte (`canRetrieveWindowContent=false`) und keine Eingaben;
  er sieht nur, welche App ein neues Fenster öffnet (für „Original-Startbildschirm ersetzen“).
  Das Tastenprotokoll für den Tastentest ist standardmäßig aus und nur im Arbeitsspeicher.

### Einschalten

1. Launcher-Einstellungen → Fernbedienungstasten → **Bedienungshilfen öffnen**.
2. „TV Home – Tastenbelegung“ auswählen und einschalten, Android-Hinweis bestätigen.
3. Zurück im Launcher die gewünschten Tasten belegen.

Alternativ per ADB (nur wenn du das willst; vorher den alten Wert notieren):

```powershell
adb -s <box-ip>:<port> shell settings get secure enabled_accessibility_services
```

```powershell
adb -s <box-ip>:<port> shell settings put secure enabled_accessibility_services de.hannes.tvhome/de.hannes.tvhome.keys.KeyRemapService
```

(Debug-Build: `de.hannes.tvhome.debug/de.hannes.tvhome.keys.KeyRemapService`)

```powershell
adb -s <box-ip>:<port> shell settings put secure accessibility_enabled 1
```

Achtung: der zweite Befehl **ersetzt** die Liste. Waren schon andere Dienste aktiv, sie mit `:`
getrennt anhängen. Ausschalten: in den Bedienungshilfen oder
`settings delete secure enabled_accessibility_services` und `accessibility_enabled 0`.

### Home öffnet TV Home / Original-Startbildschirm ersetzen

Für die WZONE-Box, auf der sich der Original-Launcher nicht als Home ablösen lässt
(siehe [HOME-APP.md](HOME-APP.md)). „Home öffnet TV Home“ fängt die Home-Taste ab; „Original-
Startbildschirm ersetzen“ wechselt zu TV Home, sobald `com.google.android.tvlauncher.MainActivity`
erscheint. Dafür empfängt der Dienst Fensterwechsel-Ereignisse (nur Paket- und Klassenname).

### Home zweimal drücken: Apps schließen

Standardmäßig an (bei aktivem Dienst). Zweimal schnell Home öffnet die Übersicht der zuletzt
verwendeten Apps der Box (`com.nes.recents`), wo man Apps einzeln oder mit „Close All“ schließt.
Ein einfaches Home reagiert dadurch etwa 0,35 Sekunden später, weil der Dienst auf einen zweiten
Druck wartet. Abschaltbar unter Fernbedienungstasten. Die Übersicht ist auch als Ziel für jede
umbelegbare Taste wählbar („Zuletzt verwendete Apps“).

### Home lang drücken

Optional („Home lang drücken öffnet das App-Menü“). Dann fängt der Dienst die Home-Taste ab:
kurz gedrückt löst er normales Home aus (`GLOBAL_ACTION_HOME`), ab 600 ms das App-Menü.
Wenn der Dienst abstürzt oder aus ist, funktioniert Home wie ab Werk.

### Ohne Dienst

Ist der Dienst aus, gelten Belegungen nur, solange TV Home im Vordergrund ist und das System die
Taste an die App weitergibt. Für die herstellereigenen App-Tasten ist das nicht der Fall – dafür
ist der Dienst nötig.

## Home Assistant

Jede umbelegbare Taste kann etwas in Home Assistant auslösen, z. B. eine Lampe umschalten oder eine
Szene starten. TV Home nutzt dafür die offizielle REST-API deines Servers, ohne Cloud-Umweg.

### Einrichten

1. Empfohlen: in Home Assistant einen eigenen Benutzer **ohne Adminrechte** für den Fernseher
   anlegen und damit anmelden.
2. Dort Profil → Sicherheit → **Langlebige Zugriffstokens** → Token erstellen und kopieren.
3. Am Fernseher Launcher-Einstellungen → **Home Assistant**: Server-Adresse eintragen
   (z. B. `http://192.168.178.20:8123`), danach das Zugangstoken. Der Status zeigt
   „Verbunden mit …“.
4. Launcher-Einstellungen → Fernbedienungstasten → Taste → „Gerät, Szene oder Skript wählen“.
   „Jetzt testen“ führt die Aktion einmal aus.

Das Token ist lang. Statt es mit der Fernbedienung zu tippen, am Fernseher das Token-Feld öffnen und
es aus der Windows-Zwischenablage senden (so steht es nicht im Befehlsverlauf):

```powershell
adb -s <box-ip>:<port> shell input text "$(Get-Clipboard)"
```

### Was geht und was nicht

- Lampen, Schalter, Szenen, Skripte, Automationen, Rollläden, Mediaplayer, Ventilatoren u. a.
- Absichtlich nicht angeboten, weil jeder mit der Fernbedienung es auslösen könnte: Schlösser
  aufschließen, Garagen, Tore und Türen öffnen, Alarmanlagen. Das ist nur eine Auswahl in TV Home,
  kein Schutz: Ein Skript in Home Assistant kann so etwas trotzdem tun, und das Token selbst darf
  alles, was sein Benutzer darf.
- Das Token wird mit einem Schlüssel aus dem Android Keystore verschlüsselt gespeichert. Über
  `http://` läuft es unverschlüsselt durchs Heimnetz; `http://` zu Internet-Adressen ist gesperrt.
- `https://` braucht ein gültiges Zertifikat, selbst signierte funktionieren nicht.
- Anfragen gehen nur beim Tastendruck und in den Einstellungen raus, es gibt keine Dauerverbindung.
- „Verbindung löschen“ entfernt Adresse und Token von der Box. Das Token zusätzlich in Home
  Assistant widerrufen.

### Home-Assistant-Tasten im Standby

Im echten Standby schläft die Box, und Android gibt Tasten nicht an Apps weiter. Die Option
„Home-Assistant-Tasten im Standby“ (Fernbedienungstasten → Standby, **standardmäßig aus**) ersetzt
ihn durch einen Bereitschaftsmodus:

- Power schaltet den Fernseher wie gewohnt über HDMI-CEC aus. TV Home weckt die Box danach sofort
  wieder und zeigt ein schwarzes Bild.
- Tasten mit Home-Assistant-Aktion wirken weiter, der Fernseher bleibt aus. Die Lautstärketasten
  werden ignoriert. Power oder jede andere Taste schaltet Box und Fernseher wieder ein, etwa
  1–2 Sekunden langsamer als sonst.
- Die Box schläft in dieser Zeit nicht und verbraucht mehr Strom.

Solange der Modus aktiv ist, stehen `hdmi_control_one_touch_play_enabled` und
`hdmi_control_auto_device_off_enabled` auf 0. Die alten Werte werden vorher gespeichert und beim
Einschalten zurückgestellt, nach einem Absturz oder Neustart beim nächsten Start des Dienstes.
Dafür ist eine einmalige Freigabe per ADB nötig. Sie erlaubt technisch auch das Ändern anderer
geschützter Einstellungen; TV Home ändert nur diese zwei. (Debug-Build: `de.hannes.tvhome.debug`)

```powershell
adb -s <box-ip>:<port> shell pm grant de.hannes.tvhome android.permission.WRITE_SECURE_SETTINGS
```

Zurücknehmen (vorher die Option ausschalten, während der Fernseher an ist):

```powershell
adb -s <box-ip>:<port> shell pm revoke de.hannes.tvhome android.permission.WRITE_SECURE_SETTINGS
```

## Tastentest

Hinweis: Per ADB simulierte Tasten (`adb shell input keyevent`) erreichen den Dienst nicht,
nur echte Tasten der Fernbedienung.


Launcher-Einstellungen → Fernbedienungstasten → Tastentest: „Tasten protokollieren“ einschalten,
Tasten drücken, Liste ansehen, danach wieder ausschalten.

## Grenzen

- Power, Lautstärke, Stumm, Assistant und Zurück werden bewusst nie umbelegt.
- Ein Firmware-Update kann die Keycodes ändern; dann den Tastentest wiederholen.
- Eine andere Fernbedienung (z. B. per HDMI-CEC vom Fernseher) sendet andere Codes.
