"""tvdebloat: analyse, review, disable (one confirmed package at a time) and restore.

Run from the repository root:
    python -I tools/tvdebloat.py <command> ...
"""
from __future__ import annotations

import argparse
import json
import sys
import time
from pathlib import Path

from . import analyze
from .adb import Adb, AdbError
from .catalog import CATEGORY_LABEL, DEFAULT_DEVICE_DIR, Catalog, Entry
from .state import ROOT, Store

LAUNCHER_COMPONENT = "de.hannes.tvhome/.home.HomeActivity"
LAUNCHER_DEBUG_COMPONENT = "de.hannes.tvhome.debug/de.hannes.tvhome.home.HomeActivity"
STOCK_HOME = "com.google.android.tvlauncher/.MainActivity"
REPORT_MAX_AGE_S = 6 * 3600


# ---------------------------------------------------------------- helpers ----------------------
def ask(prompt: str, expected: str = "ja") -> bool:
    """True only if the user types `expected` exactly. Empty input or EOF means no."""
    try:
        answer = input(prompt).strip()
    except EOFError:
        return False
    return answer.lower() == expected.lower()


def card(e: Entry, info: dict) -> str:
    version = info.get("versionName") or info.get("versionCode") or "?"
    lines = [
        "─" * 72,
        f"Paket:        {e.id}  (Version {version})",
        f"Anzeigename:  {e.name}",
        f"Funktion:     {e.function}",
        f"Kategorie:    {e.category} – {CATEGORY_LABEL[e.category]}",
        f"Empfehlung:   {e.reason}",
        f"Risiko:       {e.risk}",
        f"Auswirkungen: {e.effects}",
        f"Wiederherst.: {e.restore_text}",
    ]
    if info.get("sharedUser"):
        lines.append(f"Hinweis:      läuft unter {info['sharedUser']}")
    if e.blocked_by:
        lines.append(f"GESPERRT:     {'; '.join(e.blocked_by)}")
    return "\n".join(lines)


def load_report(adb: Adb, device_dir: Path, fresh: bool = False) -> dict:
    """Saved deep report if recent and from this device, else a new one."""
    path = device_dir / "device-report.json"
    if path.exists() and not fresh:
        rep = json.loads(path.read_text(encoding="utf-8"))
        age = time.time() - time.mktime(time.strptime(rep["collectedAt"], "%Y-%m-%dT%H:%M:%S"))
        if age < REPORT_MAX_AGE_S and rep.get("props", {}).get("ro.build.fingerprint") == adb.getprop("ro.build.fingerprint"):
            # roles/settings can change quickly: refresh the cheap parts
            quick = analyze.collect(adb, deep=False, progress=lambda *_: None)
            for name, p in quick["packages"].items():
                p.update({k: v for k, v in rep["packages"].get(name, {}).items() if k not in p})
            return quick
    print("Analysiere das Gerät (nur lesend) …")
    rep = analyze.collect(adb)
    analyze.save(rep, device_dir)
    return rep


# ---------------------------------------------------------------- commands ---------------------
def cmd_pair(a, adb: Adb, **_):
    print(adb.pair(a.address, a.code))


def cmd_connect(a, adb: Adb, **_):
    print(adb.connect(a.address))
    Adb.save_serial(a.address)
    print(f"Gespeichert: {a.address} (state/device-serial.txt)")


def cmd_analyze(a, adb: Adb, device_dir: Path, catalog: Catalog, **_):
    rep = analyze.collect(adb)
    p = analyze.save(rep, device_dir)
    md = device_dir / "device-report.md"
    md.write_text(analyze.markdown(rep, catalog), encoding="utf-8")
    print(f"Bericht: {p}\n         {md}")


def cmd_review(a, adb: Adb, device_dir: Path, catalog: Catalog, **_):
    rep = load_report(adb, device_dir)
    prot = analyze.protected_from_report(rep)
    by_cat: dict[int, list[Entry]] = {1: [], 2: [], 3: [], 4: []}
    for name, info in sorted(rep["packages"].items()):
        if a.system_only and not info.get("system"):
            continue
        e = catalog.classify(name, rep, prot)
        if e.blocked_by and e.category < 4:
            e.category = 4
        by_cat[e.category].append(e)
    for cat in (1, 2, 3, 4):
        if cat == 4 and not a.all:
            print(f"\n== Kategorie 4 – {CATEGORY_LABEL[4]}: {len(by_cat[4])} Pakete (mit --all anzeigen)")
            continue
        print(f"\n== Kategorie {cat} – {CATEGORY_LABEL[cat]} ({len(by_cat[cat])})")
        for e in by_cat[cat]:
            state = "deaktiviert" if not rep["packages"][e.id]["enabled"] else "aktiv"
            note = f"  [gesperrt: {e.blocked_by[0]}]" if e.blocked_by else ""
            print(f"  {e.id:<48} {state:<11} Risiko {e.risk:<7} {e.function[:60]}{note}")
    print("\nNichts wurde geändert. Einzelne Pakete mit 'apply <paket>' bearbeiten.")


def cmd_apply(a, adb: Adb, device_dir: Path, catalog: Catalog, store: Store, **_):
    rep = load_report(adb, device_dir, fresh=True)
    prot = analyze.protected_from_report(rep)
    chosen: list[Entry] = []
    for pkg in dict.fromkeys(a.packages):
        info = rep["packages"].get(pkg)
        if info is None:
            print(f"\n{pkg}: nicht installiert, übersprungen.")
            continue
        e = catalog.classify(pkg, rep, prot)
        print("\n" + card(e, info))
        if not info["enabled"]:
            print("→ Bereits deaktiviert, nichts zu tun.")
            continue
        if not e.can_disable:
            print("→ Wird nicht deaktiviert (systemkritisch oder vom Gerät aktiv benötigt).")
            continue
        if e.category == 3:
            print("→ Kategorie 3: Zur Bestätigung den vollständigen Paketnamen eintippen.")
            ok = ask(f"Paketname zum Deaktivieren von {pkg}: ", expected=pkg)
        else:
            ok = ask(f"{pkg} deaktivieren? 'ja' eintippen, sonst Enter: ")
        if ok:
            chosen.append(e)
            print("→ vorgemerkt.")
        else:
            print("→ abgelehnt, bleibt unverändert.")
    if not chosen:
        print("\nKeine Änderung vorgemerkt. Nichts wurde geändert.")
        return
    print("\n" + "═" * 72 + "\nZusammenfassung – diese Pakete werden für Benutzer 0 deaktiviert (nicht deinstalliert):")
    for e in chosen:
        print(f"  • {e.id:<48} Kat. {e.category}, Risiko {e.risk}")
    print("Vorher wird ein Backup des Paket- und Einstellungszustands angelegt.")
    if not ask(f"Alle {len(chosen)} Änderungen jetzt ausführen? 'ja' eintippen: "):
        print("Abgebrochen. Nichts wurde geändert.")
        return
    bid = store.snapshot(adb, reason="vor apply " + " ".join(e.id for e in chosen))
    print(f"Backup: backups/{bid}")
    before_home = rep.get("home_activity")
    for e in chosen:
        res = adb.shell(f"pm disable-user --user 0 {e.id}")
        now_disabled = e.id in adb.disabled_packages()
        result = "ok" if now_disabled else "fehler"
        store.log(action="disable", package=e.id, result=result, backup=bid, category=e.category,
                  output=(res.out + res.err).strip(), serial=adb.serial)
        print(f"  {e.id}: {'deaktiviert' if now_disabled else 'FEHLER: ' + (res.out + res.err).strip()}")
    after = analyze.collect(adb, deep=False, progress=lambda *_: None)
    for key in ("assist", "web_search", "voice_interaction", "ime", "settings"):
        if rep["resolvers"].get(key) != after["resolvers"].get(key):
            print(f"WARNUNG: Zuständigkeit für '{key}' hat sich geändert: {rep['resolvers'].get(key)} → "
                  f"{after['resolvers'].get(key)}. Rückgängig mit: tvdebloat restore --all")
    if before_home != after.get("home_activity"):
        print(f"Hinweis: Home-App vorher {before_home}, jetzt {after.get('home_activity')}.")
    print("Fertig. Rückgängig: tvdebloat restore <paket> oder tvdebloat restore --all")


def cmd_restore(a, adb: Adb, store: Store, **_):
    changed = store.changed_by_tool()
    if a.snapshot:
        snap = store.load_snapshot(a.snapshot)
        targets = [p for p in changed if snap["packages"].get(p, {}).get("enabled", False)]
        print(f"Zustand aus Backup {a.snapshot} ({snap['createdAt']}): diese vom Tool deaktivierten Pakete waren dort aktiv.")
    elif a.all:
        targets = list(reversed(list(changed)))
    else:
        targets = list(dict.fromkeys(a.packages))
    if not targets:
        print("Nichts wiederherzustellen (laut Journal ist kein Paket durch dieses Tool deaktiviert).")
        return
    disabled = adb.disabled_packages()
    print("Diese Pakete werden wieder aktiviert (pm enable):")
    for p in targets:
        mark = "" if p in changed else "  (nicht vom Tool deaktiviert)"
        state = "deaktiviert" if p in disabled else "bereits aktiv"
        print(f"  • {p:<48} {state}{mark}")
    if not ask(f"{len(targets)} Paket(e) wieder aktivieren? 'ja' eintippen: "):
        print("Abgebrochen. Nichts wurde geändert.")
        return
    for p in targets:
        res = adb.shell(f"pm enable {p}")
        ok = p not in adb.disabled_packages()
        store.log(action="enable", package=p, result="ok" if ok else "fehler",
                  output=(res.out + res.err).strip(), serial=adb.serial)
        print(f"  {p}: {'aktiv' if ok else 'FEHLER: ' + (res.out + res.err).strip()}")


def cmd_status(a, adb: Adb, store: Store, **_):
    changed = store.changed_by_tool()
    disabled = adb.disabled_packages()
    print(f"Gerät: {adb.serial}")
    print(f"Deaktiviert auf dem Gerät: {len(disabled)}   davon durch dieses Tool: {len(changed)}")
    for p in sorted(disabled):
        who = f"Tool, {changed[p]['at']}, Backup {changed[p].get('backup')}" if p in changed else "nicht durch dieses Tool"
        print(f"  {p:<48} {who}")
    for p in changed:
        if p not in disabled:
            print(f"  {p:<48} laut Journal deaktiviert, ist aber aktiv (z. B. durch Update)")
    home = adb.out("cmd package resolve-activity --brief -a android.intent.action.MAIN -c android.intent.category.HOME").strip().splitlines()
    print(f"Home-App: {home[-1] if home else '?'}")
    snaps = store.list_snapshots()
    print(f"Backups: {', '.join(snaps[-5:]) or 'keine'}")


def cmd_backup(a, adb: Adb, store: Store, **_):
    print(f"Backup angelegt: backups/{store.snapshot(adb, reason=a.reason or 'manuell')}")


def cmd_home(a, adb: Adb, store: Store, **_):
    launcher = LAUNCHER_DEBUG_COMPONENT if getattr(a, "debug", False) else LAUNCHER_COMPONENT
    target = launcher if a.which == "set" else STOCK_HOME
    pkg = target.split("/")[0]
    if pkg not in adb.packages():
        print(f"{pkg} ist nicht installiert.")
        return
    cur = adb.out("cmd package resolve-activity --brief -a android.intent.action.MAIN -c android.intent.category.HOME").strip().splitlines()
    print(f"Aktuelle Home-App: {cur[-1] if cur else '?'}\nNeue Home-App:     {target}")
    print("Der Stock-Launcher bleibt installiert und aktiviert. Zurück mit: tvdebloat home reset")
    if not ask("Home-App ändern? 'ja' eintippen: "):
        print("Abgebrochen. Nichts wurde geändert.")
        return
    bid = store.snapshot(adb, reason=f"vor home {a.which}")
    res = adb.shell(f"cmd package set-home-activity --user 0 {target}")
    now = adb.out("cmd package resolve-activity --brief -a android.intent.action.MAIN -c android.intent.category.HOME").strip().splitlines()
    ok = bool(now) and now[-1].strip() in (target, target.replace("/.", "/" + pkg + "."))
    store.log(action="set-home", target=target, previous=cur[-1] if cur else None, result="ok" if ok else "fehler",
              backup=bid, output=(res.out + res.err).strip(), serial=adb.serial)
    print(("Home-App gesetzt: " if ok else "FEHLER, Home-App ist jetzt: ") + (now[-1] if now else "?"))
    if not ok and a.which == "set" and any(l.strip().startswith("com.google.android.tvlauncher/") for l in now[-1:]):
        print("Ursache: Der Original-Launcher hat eine höhere Priorität (2) als andere Home-Apps. Android\n"
              "wertet die gewählte Standard-App nur unter den Kandidaten mit der höchsten Priorität aus.\n"
              "Abhilfe nur mit deiner Zustimmung: tvdebloat apply com.google.android.tvlauncher\n"
              "(umkehrbar mit: tvdebloat restore com.google.android.tvlauncher). Siehe docs/HOME-APP.md.")
    if ok:
        # A stale home task can keep the old launcher in front (README "Gotchas").
        adb.shell("input keyevent KEYCODE_HOME")


def cmd_wallpapers(a, adb: Adb, **_):
    src = Path(a.folder)
    files = [p for p in sorted(src.iterdir()) if p.suffix.lower() in (".jpg", ".jpeg", ".png", ".webp")]
    if not files:
        print("Keine Bilder (jpg/png/webp) gefunden.")
        return
    adb.shell("mkdir -p /sdcard/Pictures/TvHome")
    for f in files:
        r = adb.run("push", str(f), f"/sdcard/Pictures/TvHome/{f.name}", timeout=300)
        print(f"  {f.name}: {'ok' if r.ok else r.err.strip()}")
    adb.shell("am broadcast -a android.intent.action.MEDIA_SCANNER_SCAN_FILE -d file:///sdcard/Pictures/TvHome")
    print("Bilder liegen in /sdcard/Pictures/TvHome. Im Launcher: Einstellungen > Hintergrund > Eigene Bilder.")


def build_parser() -> argparse.ArgumentParser:
    p = argparse.ArgumentParser(prog="tvdebloat", description="Sicheres, reversibles Debloating per ADB.")
    p.add_argument("-s", "--serial", help="ADB-Gerät (ip:port). Standard: zuletzt mit connect gewählt.")
    p.add_argument("--device-dir", default=str(DEFAULT_DEVICE_DIR), help="Ordner mit packages.toml")
    sub = p.add_subparsers(dest="cmd", required=True)
    s = sub.add_parser("pair", help="Mit Kopplungscode koppeln (Wireless-Debugging)")
    s.add_argument("address"); s.add_argument("code"); s.set_defaults(fn=cmd_pair, offline=True)
    s = sub.add_parser("connect", help="Verbinden und Gerät merken")
    s.add_argument("address"); s.set_defaults(fn=cmd_connect, offline=True)
    sub.add_parser("analyze", help="Gerät analysieren (nur lesend)").set_defaults(fn=cmd_analyze)
    s = sub.add_parser("review", help="Pakete nach Kategorie anzeigen (nur lesend)")
    s.add_argument("--all", action="store_true", help="auch Kategorie 4 zeigen")
    s.add_argument("--system-only", action="store_true")
    s.set_defaults(fn=cmd_review)
    s = sub.add_parser("apply", help="Pakete einzeln bestätigt deaktivieren")
    s.add_argument("packages", nargs="+"); s.set_defaults(fn=cmd_apply)
    s = sub.add_parser("restore", help="Vom Tool deaktivierte Pakete wieder aktivieren")
    g = s.add_mutually_exclusive_group()
    g.add_argument("packages", nargs="*", default=[])
    g.add_argument("--all", action="store_true", help="alle Änderungen dieses Tools rückgängig machen")
    g.add_argument("--snapshot", help="Zustand eines Backups wiederherstellen (nur Pakete dieses Tools)")
    s.set_defaults(fn=cmd_restore)
    sub.add_parser("status", help="Abweichungen und Journal").set_defaults(fn=cmd_status)
    s = sub.add_parser("backup", help="Nur Backup anlegen")
    s.add_argument("--reason"); s.set_defaults(fn=cmd_backup)
    s = sub.add_parser("home", help="Eigenen Launcher als Home setzen bzw. zurücksetzen")
    s.add_argument("which", choices=["set", "reset"])
    s.add_argument("--debug", action="store_true", help="Debug-Build (de.hannes.tvhome.debug) statt Release setzen")
    s.set_defaults(fn=cmd_home)
    s = sub.add_parser("wallpapers", help="Eigene Hintergrundbilder auf die Box kopieren")
    s.add_argument("folder"); s.set_defaults(fn=cmd_wallpapers)
    return p


def main(argv: list[str] | None = None) -> int:
    for stream in (sys.stdout, sys.stderr):
        try:
            stream.reconfigure(encoding="utf-8")
        except Exception:
            pass
    a = build_parser().parse_args(argv)
    if a.cmd == "restore" and not (a.packages or a.all or a.snapshot):
        print("restore: Paketnamen, --all oder --snapshot angeben.")
        return 2
    try:
        adb = Adb(a.serial)
        if not getattr(a, "offline", False):
            adb.require_online()
        device_dir = Path(a.device_dir)
        a.fn(a, adb=adb, device_dir=device_dir, catalog=Catalog(device_dir / "packages.toml"), store=Store(ROOT))
    except AdbError as e:
        print(f"Fehler: {e}")
        return 1
    except KeyboardInterrupt:
        print("\nAbgebrochen.")
        return 130
    return 0
