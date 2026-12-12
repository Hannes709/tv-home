# Bauen und installieren

## Voraussetzungen (Windows)

- **JDK 17**, z. B. Microsoft Build of OpenJDK 17. `JAVA_HOME` muss darauf zeigen.
- **Android SDK** mit Platform 35 und Build-Tools (am einfachsten über Android Studio). Den Pfad
  trägt `launcher/local.properties` ein (`sdk.dir=C\:\\Users\\<name>\\AppData\\Local\\Android\\Sdk`);
  die Datei wird nicht eingecheckt.
- **adb** aus den Platform-Tools (`%LOCALAPPDATA%\Android\Sdk\platform-tools`). Das Debloat-Werkzeug
  findet es dort automatisch; sonst Umgebungsvariable `ADB` setzen.
- **Python 3.11+** nur für das Debloat-Werkzeug.

Verbindung zur Box: siehe [ADB.md](ADB.md).

## Debug-Build (zum Ausprobieren)

```powershell
.\launcher\gradlew.bat -p launcher assembleDebug
```

```powershell
adb -s 192.168.178.51:<port> install -r launcher\app\build\outputs\apk\debug\app-debug.apk
```

Der Debug-Build heißt `de.hannes.tvhome.debug` und kann neben dem Release-Build installiert sein.

## Release-Build

Gradle-, Plugin- und Bibliotheksversionen sind fest eingetragen, der Gradle-Wrapper prüft die
SHA-256-Prüfsumme der Distribution. Zwei saubere Builds liefern ein bitgleiches unsigniertes APK
(geprüft, siehe [TEST-REPORT.md](TEST-REPORT.md)).

### Einmalig: eigenen Signaturschlüssel anlegen

Der Schlüssel gehört dir und kommt nie ins Repository (`*.jks` und `keystore.properties` sind
in `.gitignore`). Bewahre ihn gut auf: Updates lassen sich nur mit demselben Schlüssel installieren.

```powershell
& "$env:JAVA_HOME\bin\keytool.exe" -genkeypair -v -keystore launcher\tvhome-release.jks -alias tvhome -keyalg RSA -keysize 4096 -validity 10000
```

Dann `launcher\keystore.properties` anlegen:

```properties
storeFile=tvhome-release.jks
storePassword=<dein Passwort>
keyAlias=tvhome
keyPassword=<dein Passwort>
```

### Bauen, testen, installieren

```powershell
.\launcher\gradlew.bat -p launcher clean assembleRelease testReleaseUnitTest
```

```powershell
adb -s 192.168.178.51:<port> install -r launcher\app\build\outputs\apk\release\app-release.apk
```

Ohne `keystore.properties` entsteht `app-release-unsigned.apk`, das Android nicht installiert.

## Python-Tests des Debloat-Werkzeugs

```powershell
python -I tools\tests\test_tvdebloat.py
```

## Nach der Installation

1. Launcher einmal öffnen (Debug: `adb shell am start -n de.hannes.tvhome.debug/de.hannes.tvhome.home.HomeActivity`).
2. Als Home-App einrichten: [HOME-APP.md](HOME-APP.md).
3. Optional: Content-Anbieter ([CONTENT-SOURCES.md](CONTENT-SOURCES.md)) und Tasten ([REMOTE.md](REMOTE.md)).
4. Eigene Hintergrundbilder: `python -I tools\tvdebloat.py wallpapers <ordner>` kopiert JPG/PNG/WebP
   nach `/sdcard/Pictures/TvHome`; im Launcher unter Hintergrund → Quelle „Eigene Bilder“ den
   Bildzugriff erlauben.

## Deinstallieren

```powershell
python -I tools\tvdebloat.py home reset
```

```powershell
adb -s 192.168.178.51:<port> uninstall de.hannes.tvhome
```

Zuerst `home reset`, damit der Original-Launcher wieder Standard ist.
