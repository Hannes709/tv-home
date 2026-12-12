"""Read-only device analysis. Nothing here changes the device."""
from __future__ import annotations

import json
import re
import time
from pathlib import Path

from .adb import Adb

PROPS = [
    "ro.build.version.release", "ro.build.version.sdk", "ro.build.version.security_patch",
    "ro.product.manufacturer", "ro.product.brand", "ro.product.model", "ro.product.device",
    "ro.product.name", "ro.build.fingerprint", "ro.build.id", "ro.board.platform",
    "ro.hardware", "ro.product.cpu.abi", "ro.product.cpu.abilist", "ro.build.characteristics",
    "ro.boot.hardware.sku", "ro.soc.model", "ro.soc.manufacturer",
]

# Intents whose handlers are part of a working TV. Their resolvers count as protected.
RESOLVE_ACTIVITIES = {
    "home": "-a android.intent.action.MAIN -c android.intent.category.HOME",
    "assist": "-a android.intent.action.ASSIST",
    "web_search": "-a android.speech.action.WEB_SEARCH",
    "voice_command": "-a android.intent.action.VOICE_COMMAND",
    "recognize_speech": "-a android.speech.action.RECOGNIZE_SPEECH",
    "search_long_press": "-a android.intent.action.SEARCH_LONG_PRESS",
    "settings": "-a android.settings.SETTINGS",
    "wifi_settings": "-a android.settings.WIFI_SETTINGS",
    "bluetooth_settings": "-a android.settings.BLUETOOTH_SETTINGS",
    "dream_settings": "-a android.settings.DREAM_SETTINGS",
    "display_settings": "-a android.settings.DISPLAY_SETTINGS",
    "sound_settings": "-a android.settings.SOUND_SETTINGS",
    "app_details": "-a android.settings.APPLICATION_DETAILS_SETTINGS -d package:android",
    "install_package": "-a android.intent.action.INSTALL_PACKAGE -d file:///x.apk -t application/vnd.android.package-archive",
}
RESOLVE_SERVICES = {
    "dream": "-a android.service.dreams.DreamService",
    "voice_interaction": "-a android.service.voice.VoiceInteractionService",
    "recognition": "-a android.speech.RecognitionService",
    "ime": "-a android.view.InputMethod",
    "tv_input": "-a android.media.tv.TvInputService",
    "accessibility": "-a android.accessibilityservice.AccessibilityService",
    "tts": "-a android.intent.action.TTS_SERVICE",
    "notification_listener": "-a android.service.notification.NotificationListenerService",
}
SECURE_SETTINGS = [
    "screensaver_enabled", "screensaver_components", "screensaver_activate_on_sleep",
    "voice_interaction_service", "voice_recognition_service", "assistant",
    "default_input_method", "enabled_input_methods", "enabled_accessibility_services",
    "accessibility_enabled",
]
GLOBAL_SETTINGS = ["hdmi_control_enabled", "hdmi_control_auto_wakeup_enabled",
                   "hdmi_control_auto_device_off_enabled", "adb_wifi_enabled", "package_verifier_enable"]

_COMPONENT_RE = re.compile(r"^\s+([A-Za-z0-9_.]+)/([A-Za-z0-9_.$]+)\s*$")


def _components(text: str) -> list[str]:
    out = []
    for line in text.splitlines():
        m = _COMPONENT_RE.match(line)
        if m:
            out.append(f"{m.group(1)}/{m.group(2)}")
    return out


def parse_package_list(text: str) -> dict[str, dict]:
    """Parse `pm list packages -f -U --show-versioncode` lines.

    Example: package:/system/app/Foo/Foo.apk=com.foo versionCode:12 uid:10012
    """
    result = {}
    for line in text.splitlines():
        line = line.strip()
        if not line.startswith("package:"):
            continue
        body = line[len("package:"):]
        uid = vc = None
        m = re.search(r"\s+uid:(\d+)", body)
        if m:
            uid = int(m.group(1))
            body = body[:m.start()] + body[m.end():]
        m = re.search(r"\s+versionCode:(\d+)", body)
        if m:
            vc = int(m.group(1))
            body = body[:m.start()] + body[m.end():]
        path, _, name = body.rpartition("=")
        result[name.strip()] = {"path": path.strip(), "versionCode": vc, "uid": uid}
    return result


def parse_dumpsys_package(text: str, pkg: str) -> dict:
    """Pick the facts we use from `dumpsys package <pkg>`."""
    info: dict = {}
    m = re.search(r"versionName=(\S+)", text)
    info["versionName"] = m.group(1) if m else None
    m = re.search(r"sharedUser=SharedUserSetting\{\S+ ([^/}]+)", text)
    info["sharedUser"] = m.group(1) if m else None
    m = re.search(r"pkgFlags=\[([^\]]*)\]", text)
    info["pkgFlags"] = m.group(1).split() if m else []
    m = re.search(r"privateFlags=\[([^\]]*)\]", text)
    info["privateFlags"] = m.group(1).split() if m else []
    info["persistent"] = "PERSISTENT" in info["pkgFlags"]
    info["privileged"] = "PRIVILEGED" in info["privateFlags"]
    # usesLibraries / usesOptionalLibraries / usesStaticLibraries
    libs = re.findall(r"uses(?:Optional|Static)?Libraries:\n((?:\s{6,}\S.*\n)+)", text)
    info["usesLibraries"] = sorted({l.strip() for block in libs for l in block.splitlines() if l.strip()})
    # declared permissions this package defines (other apps may rely on them)
    decl = re.search(r"declared permissions:\n((?:\s{6,}\S.*\n)+)", text)
    info["declaresPermissions"] = sorted(
        {l.strip().split(":")[0] for l in decl.group(1).splitlines()} if decl else set())
    # content provider authorities (other apps may read them)
    auth =re.findall(r"^\s+\[([A-Za-z0-9_.;]+)\]:\s*$", text.split("ContentProvider Authorities:")[-1], re.M) \
        if "ContentProvider Authorities:" in text else []
    info["providers"] = sorted(set(auth))
    m = re.search(r"User 0: .*?enabled=(\d)", text)
    info["enabledState"] = int(m.group(1)) if m else None
    return info


def collect(adb: Adb, deep: bool = True, progress=print) -> dict:
    adb.require_online()
    report: dict = {"collectedAt": time.strftime("%Y-%m-%dT%H:%M:%S"), "serial": adb.serial}
    progress("Systemeigenschaften …")
    report["props"] = {k: adb.getprop(k) for k in PROPS}
    cpu = adb.out("cat /proc/cpuinfo")
    report["cpu"] = {
        "cores": len(re.findall(r"^processor\s*:", cpu, re.M)),
        "hardware": (re.search(r"^Hardware\s*:\s*(.+)$", cpu, re.M) or [None, None])[1],
        "parts": sorted(set(re.findall(r"^CPU part\s*:\s*(\S+)", cpu, re.M))),
    }
    mem = adb.out("cat /proc/meminfo")
    report["memory_kB"] = {k: int(v) for k, v in re.findall(r"^(MemTotal|MemFree|MemAvailable|SwapTotal):\s+(\d+)", mem, re.M)}
    report["display"] = {"size": adb.out("wm size").strip(), "density": adb.out("wm density").strip()}
    report["features"] = sorted(l.split(":", 1)[1] for l in adb.out("pm list features").split() if l.startswith("feature:"))

    progress("Paketlisten …")
    allp = parse_package_list(adb.out("pm list packages -f -U --show-versioncode"))
    system = adb.packages("-s")
    disabled = adb.packages("-d")
    for name, p in allp.items():
        p["system"] = name in system
        p["enabled"] = name not in disabled
    report["packages"] = allp

    progress("Rollen und zuständige Komponenten …")
    report["roles"] = _roles(adb)
    report["resolvers"] = {}
    for key, args in RESOLVE_ACTIVITIES.items():
        report["resolvers"][key] = _components(adb.out(f"pm query-activities --brief {args}"))
    for key, args in RESOLVE_SERVICES.items():
        report["resolvers"][key] = _components(adb.out(f"pm query-services --brief {args}"))
    report["resolvers"]["leanback_launcher_apps"] = _components(
        adb.out("pm query-activities --brief -a android.intent.action.MAIN -c android.intent.category.LEANBACK_LAUNCHER"))
    report["home_activity"] = adb.out(
        "cmd package resolve-activity --brief -a android.intent.action.MAIN -c android.intent.category.HOME").strip().splitlines()[-1:]
    report["settings"] = {
        "secure": {k: adb.out(f"settings get secure {k}").strip() for k in SECURE_SETTINGS},
        "global": {k: adb.out(f"settings get global {k}").strip() for k in GLOBAL_SETTINGS},
    }
    report["input_devices"] = _input_devices(adb)
    report["running_services"] = sorted(set(re.findall(r"ServiceRecord\{\S+ u0 ([A-Za-z0-9_.]+)/", adb.out("dumpsys activity services"))))

    if deep:
        progress(f"Paketdetails ({len(allp)} Pakete, dauert etwa eine Minute) …")
        for i, name in enumerate(sorted(allp)):
            allp[name].update(parse_dumpsys_package(adb.out(f"dumpsys package {name}", timeout=60), name))
    return report


def _roles(adb: Adb) -> dict[str, list[str]]:
    text = adb.out("dumpsys role")
    roles: dict[str, list[str]] = {}
    current = None
    for line in text.splitlines():
        m = re.match(r"\s+name=(android\.app\.role\.\S+)", line)
        if m:
            current = m.group(1)
            continue
        m = re.match(r"\s+holders=(.*)", line)
        if m and current:
            holders = [h.strip() for h in m.group(1).split(",") if h.strip()]
            if holders:
                roles[current] = holders
    return roles


def parse_input_devices(text: str) -> list[dict]:
    """Devices from the 'Event Hub State' part of `dumpsys input`."""
    section = text.split("Input Reader State")[0]
    devices, cur = [], None
    for line in section.splitlines():
        m = re.match(r"^\s{4}(-?\d+): (.+)$", line)
        if m:
            cur = {"name": m.group(2).strip(), "identifier": "", "keyLayout": ""}
            devices.append(cur)
            continue
        if cur is None:
            continue
        m = re.match(r"^\s+Identifier: (.*)$", line)
        if m:
            cur["identifier"] = m.group(1).strip()
        m = re.match(r"^\s+KeyLayoutFile: (.*)$", line)
        if m:
            cur["keyLayout"] = m.group(1).strip()
    return [d for d in devices if d["identifier"]]


def _input_devices(adb: Adb) -> list[dict]:
    return parse_input_devices(adb.out("dumpsys input"))


def home_replaced(report: dict, pkg: str) -> bool:
    """True if `pkg` only resolves as Home because of its priority while another, enabled app holds
    the HOME role. Then `pkg` (e.g. a stock launcher that outranks every user launcher) may be
    offered for disabling; the role holder and the settings' FallbackHome stay protected."""
    holders = report.get("roles", {}).get("android.app.role.HOME", [])
    pkgs = report.get("packages", {})
    return bool(holders) and pkg not in holders and all(pkgs.get(h, {}).get("enabled") for h in holders)


def protected_from_report(report: dict) -> dict[str, str]:
    """Packages that must never be disabled because the device uses them right now.

    Returns package -> reason. Derived from roles, resolvers and settings, not from a static list.
    """
    prot: dict[str, str] = {}

    def add(pkg: str, why: str):
        if pkg and pkg not in prot:
            prot[pkg] = why

    for role, holders in report.get("roles", {}).items():
        for h in holders:
            add(h, f"hält die Systemrolle {role.rsplit('.', 1)[-1]}")
    r = report.get("resolvers", {})
    for key, why in [("assist", "verarbeitet die Assistant-Taste"),
                     ("web_search", "verarbeitet die Sprach-/Websuche"),
                     ("voice_interaction", "Sprachassistent-Dienst"),
                     ("recognition", "Spracherkennung"),
                     ("ime", "Bildschirmtastatur"),
                     ("tts", "Sprachausgabe"),
                     ("tv_input", "TV-/HDMI-Eingangsquelle"),
                     ("settings", "Android-Einstellungen"),
                     ("wifi_settings", "WLAN-Einstellungen"),
                     ("bluetooth_settings", "Bluetooth-Einstellungen"),
                     ("install_package", "App-Installation"),
                     ("home", "Home-App oder Rückfall-Home")]:
        for comp in r.get(key, []):
            pkg = comp.split("/")[0]
            if key == "home" and home_replaced(report, pkg):
                continue
            add(pkg, why)
    s = report.get("settings", {}).get("secure", {})
    for key in ("screensaver_components", "voice_interaction_service", "voice_recognition_service",
                "assistant", "default_input_method", "enabled_accessibility_services"):
        val = s.get(key) or ""
        for comp in val.replace(":", ",").split(","):
            comp = comp.strip()
            if comp and comp != "null" and "/" in comp:
                add(comp.split("/")[0], f"in Einstellung {key} eingetragen")
    for pkg in report.get("running_services", []):
        if report.get("packages", {}).get(pkg, {}).get("persistent"):
            add(pkg, "persistenter Systemdienst")
    for name, p in report.get("packages", {}).items():
        if p.get("persistent"):
            add(name, "persistente Systemkomponente")
        # android.uid.system alone is not a block (vendor promo apps use it too); it raises the
        # risk rating in Catalog.classify instead.
        if p.get("sharedUser") in ("android.uid.bluetooth", "android.uid.phone", "android.uid.nfc",
                                   "android.uid.networkstack", "android.media"):
            add(name, f"läuft mit {p['sharedUser']}")
    return prot


def redact(report: dict) -> dict:
    """Drop what identifies this household (LAN address, Bluetooth addresses) before saving to git."""
    r = dict(report)
    r.pop("serial", None)
    r["input_devices"] = [
        {**d, "identifier": re.sub(r"bluetoothAddress=[0-9A-Fa-f:]+", "bluetoothAddress=<entfernt>", d["identifier"])}
        for d in report.get("input_devices", [])]
    return r


def save(report: dict, out_dir: Path) -> Path:
    out_dir.mkdir(parents=True, exist_ok=True)
    path = out_dir / "device-report.json"
    path.write_text(json.dumps(redact(report), indent=1, ensure_ascii=False, sort_keys=True), encoding="utf-8")
    return path


def markdown(report: dict, catalog=None) -> str:
    p = report["props"]
    mem = report.get("memory_kB", {})
    pk = report["packages"]
    lines = [
        f"# Geräteanalyse: {p.get('ro.product.manufacturer')} {p.get('ro.product.model')}",
        "",
        f"Erstellt: {report['collectedAt']} (nur lesend, per ADB)",
        "",
        "| Eigenschaft | Wert |", "|---|---|",
        f"| Android | {p.get('ro.build.version.release')} (SDK {p.get('ro.build.version.sdk')}, Patch {p.get('ro.build.version.security_patch')}) |",
        f"| Gerät | {p.get('ro.product.device')} / {p.get('ro.product.name')} |",
        f"| Fingerprint | `{p.get('ro.build.fingerprint')}` |",
        f"| SoC | {p.get('ro.board.platform')} ({p.get('ro.hardware')}), {report['cpu']['cores']} Kerne, Teile {', '.join(report['cpu']['parts'])} |",
        f"| ABI | {p.get('ro.product.cpu.abilist') or p.get('ro.product.cpu.abi')} |",
        f"| RAM | {mem.get('MemTotal', 0)//1024} MB gesamt, {mem.get('MemAvailable', 0)//1024} MB verfügbar beim Auslesen |",
        f"| Anzeige | {report['display']['size']}, {report['display']['density']} |",
        f"| Pakete | {len(pk)} gesamt, {sum(1 for x in pk.values() if x['system'])} System, {sum(1 for x in pk.values() if not x['system'])} Nutzer, {sum(1 for x in pk.values() if not x['enabled'])} deaktiviert |",
        "", "## Aktive Rollen und zuständige Komponenten", "",
    ]
    for role, holders in sorted(report.get("roles", {}).items()):
        lines.append(f"- `{role}`: {', '.join(holders)}")
    lines += ["", "| Zweck | Komponenten |", "|---|---|"]
    for key, comps in sorted(report.get("resolvers", {}).items()):
        if key == "leanback_launcher_apps":
            continue
        lines.append(f"| {key} | {'<br>'.join(f'`{c}`' for c in comps) or '–'} |")
    lines += ["", "## Relevante Einstellungen", ""]
    for scope, vals in report.get("settings", {}).items():
        for k, v in vals.items():
            lines.append(f"- `{scope}/{k}` = `{v}`")
    lines += ["", "## Eingabegeräte", ""]
    for d in report.get("input_devices", []):
        lines.append(f"- {d["name"]} ({re.sub(r"bluetoothAddress=[0-9A-Fa-f:]+", "bluetoothAddress=<entfernt>", d["identifier"])}) → `{d['keyLayout']}`")
    lines += ["", "## Features", "", ", ".join(f"`{f}`" for f in report.get("features", [])), "",
              "## Pakete", "", "| Paket | Version | Typ | Status | Kategorie |", "|---|---|---|---|---|"]
    for name in sorted(pk):
        x = pk[name]
        cat = ""
        if catalog is not None:
            e = catalog.entry(name)
            cat = f"{e.category} – {e.function}" if e else "unbekannt (3)"
        lines.append(f"| `{name}` | {x.get('versionName') or x.get('versionCode') or ''} | "
                     f"{'System' if x['system'] else 'Nutzer'}{' / priv' if x.get('privileged') else ''} | "
                     f"{'aktiv' if x['enabled'] else 'deaktiviert'} | {cat} |")
    lines.append("")
    return "\n".join(lines)
