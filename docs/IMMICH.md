# Immich-Alben als Hintergrund

TV Home kann Fotos aus Alben deines Immich-Servers als Hintergrund zeigen. Angezeigt werden immer
lokale Kopien auf der Box, der Server darf also die meiste Zeit ausgeschaltet sein.

## Einrichten

1. In Immich: Kontoeinstellungen → **API-Schlüssel** → neuen Schlüssel anlegen. Nötige Rechte:
   `album.read`, `asset.read`, `asset.view`. Mehr braucht TV Home nicht, es ändert nichts in Immich.
2. Am Fernseher: Launcher-Einstellungen → Hintergrund → **Immich einrichten**. Server-Adresse
   (z. B. `http://192.168.178.20:2283`) und API-Schlüssel eintragen.
3. **Alben auswählen**. Der erste Abgleich startet sofort.
4. Unter Hintergrund → **Bildquellen** „Immich-Alben“ einschalten. Für nur Immich-Bilder die anderen
   Quellen ausschalten.

Den Schlüssel kannst du aus der Windows-Zwischenablage senden, während das Feld am Fernseher offen ist:

```powershell
adb -s <box-ip>:<port> shell input text "$(Get-Clipboard)"
```

## So läuft der Abgleich

- TV Home lädt Immichs Vorschaubild, verkleinert es auf Bildschirmgröße und speichert es im
  privaten Speicher der App. Originale werden nicht geladen, Videos werden übersprungen.
- Automatisch, solange der Startbildschirm offen ist: nach einem vollständigen Abgleich alle
  6 Stunden, bei nicht erreichbarem Server etwa alle 10 Minuten. Es gibt keinen Hintergrunddienst.
  „Jetzt abgleichen“ startet ihn sofort. Ein unterbrochener Abgleich macht dort weiter, wo er war.
- Neue Bilder kommen dazu, aus dem Album entfernte werden auf der Box gelöscht. Gelöscht wird nur,
  wenn der Server den neuen Inhalt des Albums geliefert hat, nie wegen eines Ausfalls.
- Höchstzahl: 500 Bilder (einstellbar 100–2000), neueste zuerst. Unter 500 MB freiem Speicher wird
  nicht weiter geladen.

## Grenzen

- In Immich nachträglich bearbeitete Bilder werden nicht neu geladen. Abhilfe: Album ab- und
  wieder anwählen.
- Über `http://` läuft der Schlüssel unverschlüsselt durchs Heimnetz. `https://` braucht ein gültiges
  Zertifikat. Gespeichert wird der Schlüssel verschlüsselt (Android Keystore).
- Die Bilder sind für jeden sichtbar, der den Fernseher benutzt. Einzelne Bilder lassen sich unter
  Hintergrund → „Bilder auswählen“ ausschalten.
- „Verbindung löschen“ entfernt Adresse, Schlüssel und alle lokalen Kopien.
