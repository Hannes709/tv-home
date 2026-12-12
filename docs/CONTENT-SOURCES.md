# Content-Anbieter einrichten

Empfehlungsreihen erscheinen erst, wenn du auf dem Startbildschirm von den Favoriten **nach
unten** drückst. Ist noch keine Quelle eingerichtet, steht dort die Kachel „Anbieter einrichten“.

Wie beim klassischen Android TV gibt es oben zwei Sammelreihen (einzeln abschaltbar):

- **Fortsetzen** – Weiterschauen und nächste Folgen aus Jellyfin und Plex, abwechselnd gemischt.
- **Für dich empfohlen** – Empfehlungen und Neues aus Jellyfin, deine Twitch-Kanäle live, neue
  Videos deiner YouTube-Abos, zuletzt hinzugefügt in Plex.

Darunter folgt optional je Anbieter eine eigene Reihe. Die systemweite Android-TV-Reihe
„Weiterschauen“ anderer Apps (z. B. von Netflix oder SmartTube) kann ein normaler Launcher nicht
lesen – dafür ist eine Systemberechtigung nötig. Deshalb stammen beide Reihen aus den hier
eingerichteten Anbietern.

Alle Quellen nutzen nur **offizielle Schnittstellen** mit Anmeldung direkt am Fernseher
(Code am Handy bestätigen). Es werden **keine Passwörter** gespeichert, nur die Zugangs-Tokens –
verschlüsselt mit einem Schlüssel aus dem Android-Keystore. Daten werden nur geladen, solange
der Startbildschirm sichtbar ist, und für den Offline-Fall zwischengespeichert.

Einstellungen → Content-Anbieter → Quelle wählen. Pro Quelle: aktiv, auf dem Startbildschirm
sichtbar, Unterreihen, Inhalte pro Reihe (4–30), Aktualisierungsintervall, Anmelden/Abmelden,
„Jetzt aktualisieren“. Reihenfolge unter „Reihen und Reihenfolge“. Mit „Fehler in den Reihen
anzeigen“ entscheidest du, ob eine nicht erreichbare Quelle einen dezenten Hinweis zeigt oder
einfach verschwindet.

| Quelle | Schnittstelle | Reihen | Öffnet | Ab Werk |
|---|---|---|---|---|
| Jellyfin | Jellyfin-Server-API, Quick Connect | Weiterschauen, Nächste Folgen, Zuletzt hinzugefügt, Empfehlungen | das Element direkt in der Jellyfin-App | an (ohne Server leer) |
| Twitch | Twitch Helix, Device Code Flow | Gefolgt & live, Beliebt (live) | Twitch-App, falls installiert | aus |
| YouTube | YouTube Data API v3, OAuth für TV-Geräte | Neu von deinen Abos, Beliebt in Deutschland | Video in SmartTube | aus |
| Plex | plex.tv-PIN, Plex-Server-API | Weiterschauen, Zuletzt hinzugefügt | Plex-App | aus |
| Prime Video | keine öffentliche API | nur Kachel „Prime Video öffnen“ | Prime-Video-App | aus |

Netflix und Google TV werden bewusst nicht eingebunden.

## Jellyfin

1. Server-Adresse eintragen, z. B. `http://192.168.178.10:8096` (ohne `http://` ergänzt TV Home es).
   Unverschlüsseltes `http://` ist nur zu Adressen im Heimnetz erlaubt (192.168.x.x, 10.x.x.x,
   172.16–31.x.x, Namen wie `nas` oder `*.local`/`*.fritz.box`); ins Internet nur `https://`.
2. **Anmelden** → der Fernseher zeigt einen Quick-Connect-Code.
3. In der Jellyfin-App am Handy oder im Browser: Benutzer → Quick Connect → Code eingeben.
   (Quick Connect muss im Server-Dashboard unter Allgemein aktiviert sein.)

## Twitch (eigene Client-ID nötig, kostenlos)

1. Auf <https://dev.twitch.tv/console> anmelden → Anwendung registrieren.
2. Kategorie beliebig, Client-Typ **Öffentlich**, OAuth-Redirect `http://localhost`.
3. Die **Client-ID** in TV Home eintragen (ein Secret ist nicht nötig).
4. **Anmelden** → auf dem Handy `twitch.tv/activate` öffnen und den Code eingeben.

Die Twitch-App ist auf der Box nicht installiert. Ohne sie gibt TV Home den twitch.tv-Link an
eine andere App, die ihn öffnen kann; gibt es keine, erscheint ein kurzer Hinweis.

## YouTube (eigenes Google-Cloud-Projekt nötig, kostenlos)

1. <https://console.cloud.google.com> → neues Projekt.
2. „APIs & Dienste“ → Bibliothek → **YouTube Data API v3** aktivieren.
3. OAuth-Zustimmungsbildschirm: Typ „Extern“, Status „Test“, dein Google-Konto als Testnutzer.
4. Anmeldedaten → OAuth-Client-ID → Typ **„Fernseher und Geräte mit begrenzter Eingabe“**.
5. Client-ID und Client-Secret in TV Home eintragen (das Secret wird verschlüsselt gespeichert).
6. **Anmelden** → auf dem Handy `google.com/device` öffnen und den Code eingeben.

Ehrliche Grenzen: Die API liefert **keinen** persönlichen YouTube-Startseiten-Feed. TV Home zeigt
deshalb neue Videos deiner Abos (bis zu 30 Kanäle) und optional die beliebten Videos der Region.
Apps im Status „Test“ verlieren die Anmeldung nach 7 Tagen (Google-Regel); dann erneut anmelden.
Das Kontingent der API (10.000 Einheiten pro Tag) reicht bei Intervallen ab 60 Minuten.

## Plex

Plex ist auf der Box nicht installiert. Wer es nutzt: Quelle aktivieren → **Anmelden** →
`plex.tv/link` am Handy öffnen und den Code eingeben. TV Home nimmt den ersten Server des
Kontos und bevorzugt dessen Adresse im Heimnetz.

## Prime Video

Amazon bietet keine öffentliche Schnittstelle für Empfehlungen. Die Quelle zeigt deshalb nur
eine Kachel, die die App öffnet. Sie ist standardmäßig aus.

## Offline

Ohne Netz zeigt jede Quelle ihre zuletzt geladenen Inhalte (falls vorhanden). Gibt es keine,
verschwindet die Reihe bzw. zeigt „nicht erreichbar“. Der Launcher selbst funktioniert ohne Netz
vollständig, nur das Wetter fehlt dann.
