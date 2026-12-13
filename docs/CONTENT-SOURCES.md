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

Jede Kachel zeigt den Streamtitel, darunter Streamer, Spiel und Zuschauerzahl. Ein Klick öffnet den Stream direkt in der Twitch-App (auf der Box installiert) über `twitch://stream/<kanal>` –
die TV-App kennt keine `https://www.twitch.tv/`-Links. Ohne sie gibt TV Home den twitch.tv-Link an
eine andere App, die ihn öffnen kann; gibt es keine, erscheint ein kurzer Hinweis.

## YouTube (eigenes Google-Cloud-Projekt nötig, kostenlos)

1. <https://console.cloud.google.com> öffnen, oben **Neues Projekt** anlegen (Name z. B. „TV Home“).
2. „APIs & Dienste“ → **Bibliothek** → „YouTube Data API v3“ → **Aktivieren**.
3. **Google Auth Platform** (früher „OAuth-Zustimmungsbildschirm“) → **Jetzt starten**:
   App-Name „TV Home“, deine E-Mail als Support-Adresse, Zielgruppe **Extern**, Kontakt-E-Mail,
   zustimmen, erstellen.
4. Unter **Zielgruppe** (Audience) dein Google-Konto als **Testnutzer** hinzufügen.
   Optional stattdessen **App veröffentlichen**: Dann läuft die Anmeldung nicht nach 7 Tagen ab;
   Google zeigt bei der Anmeldung den Hinweis „App nicht überprüft“, den du mit „Erweitert →
   Weiter zu TV Home“ bestätigst (für den Eigengebrauch ausreichend, keine Prüfung nötig).
5. **Clients** → **Client erstellen** → Anwendungstyp **„Fernseher und Geräte mit begrenzter
   Eingabe“** (TVs and Limited Input devices) → Name „WZONE“ → erstellen. Client-ID und
   Client-Secret anzeigen lassen.
6. Am Fernseher: TV Home → Launcher-Einstellungen → Content-Anbieter → YouTube / SmartTube →
   **OAuth-Client-ID** und **OAuth-Client-Secret** eintragen.

   Tipp statt Bildschirmtastatur: Eingabefeld am Fernseher öffnen, dann am PC (ADB verbunden)
   den Wert eintippen lassen und am Fernseher bestätigen:

   ```powershell
   adb -s <box-ip>:<port> shell input text "<wert>"
   ```

7. **Anmelden** → auf dem Handy `google.com/device` öffnen, den angezeigten Code eingeben, dein
   Konto wählen und „YouTube-Konto ansehen“ erlauben. Nach wenigen Sekunden steht dort „Angemeldet“.

Danach gibt es diese YouTube-Reihen (einzeln abschaltbar unter Content-Anbieter → YouTube):

| Reihe | Inhalt | Standard |
|---|---|---|
| Live von deinen Abos | Kanäle, die du abonniert hast und die gerade live sind | an |
| Neue Videos deiner Abos | neueste Uploads deiner Abos, ohne Livestreams und angekündigte Premieren | an |
| Empfohlen | **Annäherung:** die beliebtesten Videos in Deutschland aus den (bis zu drei) Kategorien, in denen deine Abos am meisten posten – ohne Kanäle, die du schon abonniert hast; ohne Shorts | an |
| Empfohlene Shorts | dieselbe Auswahl, nur die Shorts | an |
| Beliebt in Deutschland | die allgemeinen YouTube-Trends | aus |

Ehrlich zu „Empfohlen“: YouTube gibt den persönlichen Startseiten-Feed und den Wiedergabeverlauf
über die offizielle Schnittstelle nicht heraus. Die Reihe ist deshalb nicht dieselbe wie die
Startseite in der YouTube-App, sondern nur aus deinen Abos abgeleitet.

Auch Shorts kennzeichnet die Schnittstelle nicht. TV Home zählt ein Video als Short, wenn es
höchstens 3 Minuten lang ist (die Höchstlänge von Shorts) oder „#shorts“ im Titel bzw. in der
Beschreibung steht. Ein normales Video von bis zu 3 Minuten kann deshalb bei den Shorts landen.

Alle Reihen erscheinen zusätzlich gemischt unter „Für dich empfohlen“. Ein Klick spielt das Video in
SmartTube ab. Kontingent: etwa 35 bis 40 von 10.000 kostenlosen Einheiten pro Aktualisierung
(standardmäßig stündlich).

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
