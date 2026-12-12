"""Backups and the change journal. Both live outside git (state/ and backups/)."""
from __future__ import annotations

import json
import time
from pathlib import Path

from .adb import Adb
from .analyze import SECURE_SETTINGS, GLOBAL_SETTINGS, parse_package_list

ROOT = Path(__file__).resolve().parents[2]


class Store:
    def __init__(self, root: Path = ROOT):
        self.state_dir = root / "state"
        self.backup_dir = root / "backups"
        self.journal_path = self.state_dir / "journal.jsonl"

    # ---- backups -------------------------------------------------------------------------
    def snapshot(self, adb: Adb, reason: str) -> str:
        """Record the package and settings state before a change. Returns the backup id."""
        bid = time.strftime("%Y%m%d-%H%M%S")
        d = self.backup_dir / bid
        n = 1
        while d.exists():
            n += 1
            d = self.backup_dir / f"{bid}-{n}"
        d.mkdir(parents=True)
        pk = parse_package_list(adb.out("pm list packages -f -U --show-versioncode"))
        disabled = adb.packages("-d")
        system = adb.packages("-s")
        for name, p in pk.items():
            p["enabled"] = name not in disabled
            p["system"] = name in system
        home = adb.out("cmd package resolve-activity --brief -a android.intent.action.MAIN "
                       "-c android.intent.category.HOME").strip().splitlines()[-1:]
        data = {
            "id": d.name, "createdAt": time.strftime("%Y-%m-%dT%H:%M:%S"), "reason": reason,
            "serial": adb.serial, "fingerprint": adb.getprop("ro.build.fingerprint"),
            "home": home[0] if home else None,
            "packages": pk,
            "settings": {"secure": {k: adb.out(f"settings get secure {k}").strip() for k in SECURE_SETTINGS},
                         "global": {k: adb.out(f"settings get global {k}").strip() for k in GLOBAL_SETTINGS}},
        }
        (d / "snapshot.json").write_text(json.dumps(data, indent=1, ensure_ascii=False), encoding="utf-8")
        return d.name

    def load_snapshot(self, bid: str) -> dict:
        return json.loads((self.backup_dir / bid / "snapshot.json").read_text(encoding="utf-8"))

    def list_snapshots(self) -> list[str]:
        if not self.backup_dir.exists():
            return []
        return sorted(p.name for p in self.backup_dir.iterdir() if (p / "snapshot.json").exists())

    # ---- journal -------------------------------------------------------------------------
    def log(self, **entry) -> None:
        self.state_dir.mkdir(parents=True, exist_ok=True)
        entry.setdefault("at", time.strftime("%Y-%m-%dT%H:%M:%S"))
        with self.journal_path.open("a", encoding="utf-8") as f:
            f.write(json.dumps(entry, ensure_ascii=False) + "\n")

    def journal(self) -> list[dict]:
        if not self.journal_path.exists():
            return []
        return [json.loads(l) for l in self.journal_path.read_text(encoding="utf-8").splitlines() if l.strip()]

    def changed_by_tool(self) -> dict[str, dict]:
        """Packages whose latest journal action left them disabled by this tool.

        Returns package -> last 'disable' entry.
        """
        state: dict[str, dict] = {}
        for e in self.journal():
            if e.get("result") != "ok":
                continue
            if e.get("action") == "disable":
                state[e["package"]] = e
            elif e.get("action") == "enable":
                state.pop(e["package"], None)
        return state

    def home_changes(self) -> list[dict]:
        return [e for e in self.journal() if e.get("action") == "set-home" and e.get("result") == "ok"]
