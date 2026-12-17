# Bekannte Einschränkungen

Ehrlich aufgeschrieben, was nicht geht oder nur eingeschränkt geht – und warum.

## Empfehlungen und Inhalte

- **Kanäle anderer Apps** (die „Programme“ von YouTube, Prime usw. im Original-Launcher) kann
  TV Home nicht lesen: Dafür braucht es die Berechtigung `ACCESS_ALL_EPG_DATA`, die nur
  System-Apps bekommen. Stattdessen nutzt TV Home die offiziellen Schnittstellen der Anbieter.
- **YouTube**: keine personalisierte Startseite (die API bietet sie nicht), nur neue Videos der
  Abos und beliebte Videos. Eigenes Google-Cloud-Projekt nötig; im Test-Status 7 Tage Anmeldung.
- **Prime Video**: keine öffentliche API, deshalb nur eine Kachel zum Öffnen.
- **Netflix, Google TV**: bewusst nicht eingebunden.
- **Twitch, Plex**: auf der Box nicht installiert; die Reihen funktionieren, das Abspielen braucht
  die jeweilige App.
- Es wird nichts von Webseiten ausgelesen (kein Scraping).
- Die Android-TV-Systemreihe „Weiterschauen“ anderer Apps ist nicht lesbar (Systemberechtigung);
  „Fortsetzen“ und „Für dich empfohlen“ kommen aus den in TV Home eingerichteten Anbietern.
- `http://` ist nur zu Heimnetz-Adressen erlaubt; das prüft TV Home selbst, weil Android
  unverschlüsseltes HTTP nicht auf Adressbereiche beschränken kann.

## Hintergründe

- Keine Video-Hintergründe (Absicht). Aerial Views bleibt der Bildschirmschoner und wird vom
  Launcher nicht verändert. Aktiver Bildschirmschoner der Box ist zurzeit der von Jellyfin.
- „Luftaufnahmen“: Aerial Views liefert keine Standbilder, und Apples Aerial-Videos sind
  urheberrechtlich geschützt. Der Ordner `assets/wallpapers/aerial` ist deshalb leer; die Quelle
  erscheint erst in der Auswahl, wenn dort frei lizenzierte Bilder liegen.
- Eigene Bilder müssen in `/sdcard/Pictures/TvHome` liegen und brauchen die Bildberechtigung.

## Fernbedienung

- Umbelegen der Sondertasten geht nur mit dem Bedienungshilfen-Dienst (siehe REMOTE.md). Ohne ihn
  verarbeitet die Firmware die Netflix-/YouTube-/Prime-/Play-Taste, bevor eine App sie sieht.
- Langes Drücken von Home öffnet ohne Dienst den App-Bereich des Original-Launchers.
- Power, Lautstärke, Stumm, Zurück und Assistant werden nie umbelegt.
- Nach einem Firmware-Update können sich Keycodes ändern.
- Home Assistant: Über `http://` wird das Token unverschlüsselt im Heimnetz übertragen; selbst
  signierte `https`-Zertifikate funktionieren nicht. Aufschließen, Tore öffnen und Alarmanlagen
  werden absichtlich nicht angeboten (siehe [REMOTE.md](REMOTE.md#home-assistant)).
- Im echten Standby kommen keine Tasten bei Apps an. Der Bereitschaftsmodus umgeht das, kostet aber
  mehr Strom und hängt davon ab, wie der Fernseher auf HDMI-CEC reagiert.

## Schnelleinstellungen

- Keine Helligkeitsregelung: Die Box gibt HDMI aus, die Helligkeit regelt der Fernseher.
- Lautstärke wird nur angezeigt, wenn das System sie nicht fest vorgibt (bei HDMI-CEC/Passthrough
  regelt oft der Fernseher).
- WLAN und Bluetooth öffnen die Android-Einstellungen (Apps dürfen sie seit Android 10 nicht
  selbst umschalten).

## Home-App

- Android-TV-Firmwares haben oft keinen Menüpunkt für die Standard-Home-App; dafür gibt es
  `tvdebloat home set`.
- Der Original-Launcher bleibt aktiv. Ob er sich nach einem Neustart wieder als Home durchsetzt,
  ist in TEST-REPORT.md vermerkt.

## Debloating

- Nur Deaktivieren für Nutzer 0, kein Deinstallieren. Ein Werksreset aktiviert alles wieder.
- Die Einstufung gilt für diese Firmware (BOTECH/SEI600BT4/HND, Android 14, Build 7620).
  Bei anderen Versionen gelten unbekannte Pakete automatisch als Kategorie 3.
- System-Updates können deaktivierte Pakete wieder aktivieren.

## Sonstiges

- Ein Profil, keine Nutzerverwaltung.
- Keine automatische Update-Suche; neue Versionen werden von Hand gebaut und installiert.
- Wetter braucht Internet (Open-Meteo, ohne API-Schlüssel); offline zeigt es den zuletzt
  geladenen Stand oder gar nichts.
- Hardware: 32-Bit-ARM mit wenig freiem RAM. Bilder werden auf Bildschirmgröße und in 16 Bit
  geladen; mehr als etwa 6 Quellen-Reihen gleichzeitig sind nicht sinnvoll.
