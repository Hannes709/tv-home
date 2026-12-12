# Hintergrundbilder

- `landscape/` – 12 Landschaftsfotos von Wikimedia Commons, Lizenzen in `landscape/CREDITS.md`.
- `aerial/` – optionaler Ordner für Luftaufnahmen im Aerial-Stil. Er ist absichtlich leer:
  Apples Aerial-Videos sind urheberrechtlich geschützt, und Aerial Views liefert keine
  Standbilder. Wer eigene, frei lizenzierte Luftaufnahmen (JPG/WebP, 1920×1080) hier ablegt,
  muss Quelle und Lizenz in `aerial/CREDITS.md` eintragen. Solange der Ordner leer ist,
  zeigt die Quelle „Luftaufnahmen“ die Landschaftsbilder.

Eigene Bilder ohne Neubau: `python -I tools/tvdebloat.py wallpapers <ordner>` kopiert sie nach
`/sdcard/Pictures/TvHome` auf der Box (Quelle „Eigene Bilder“ oder „Mischung“).
