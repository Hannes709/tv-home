"""Package classification for one device (devices/<device>/packages.toml)."""
from __future__ import annotations

import tomllib
from dataclasses import dataclass, field
from pathlib import Path

ROOT = Path(__file__).resolve().parents[2]
DEFAULT_DEVICE_DIR = ROOT / "devices" / "wzone-hnd"

CATEGORY_LABEL = {
    1: "unkritisch, wahrscheinlich unnötig",
    2: "optional, abhängig von deiner Nutzung",
    3: "wichtig für Android-TV-Funktionen",
    4: "systemkritisch, wird nie deaktiviert",
}
RISK_ORDER = {"gering": 0, "mittel": 1, "hoch": 2}


@dataclass
class Entry:
    id: str
    name: str
    function: str
    category: int
    reason: str
    risk: str
    effects: str
    restore: str = ""
    source: str = "katalog"
    blocked_by: list[str] = field(default_factory=list)

    @property
    def restore_text(self) -> str:
        return self.restore or f"Jederzeit: tvdebloat restore {self.id}  (führt 'pm enable {self.id}' aus)"

    @property
    def can_disable(self) -> bool:
        return self.category < 4 and not self.blocked_by


class Catalog:
    def __init__(self, path: Path | None = None):
        self.path = path or DEFAULT_DEVICE_DIR / "packages.toml"
        data = tomllib.loads(self.path.read_text(encoding="utf-8"))
        self.packages: dict[str, dict] = {p["id"]: p for p in data.get("package", [])}
        self.rules: list[dict] = data.get("rule", [])

    def entry(self, pkg: str) -> Entry | None:
        """Explicit entry or matching rule; None if unknown."""
        if pkg in self.packages:
            p = self.packages[pkg]
            return Entry(id=pkg, name=p.get("name", pkg), function=p.get("function", ""),
                         category=int(p["category"]), reason=p.get("reason", ""),
                         risk=p.get("risk", "mittel"), effects=p.get("effects", ""),
                         restore=p.get("restore", ""))
        for r in self.rules:
            if ("prefix" in r and pkg.startswith(r["prefix"])) or ("suffix" in r and pkg.endswith(r["suffix"])):
                return Entry(id=pkg, name=pkg, function=r.get("function", ""), category=int(r["category"]),
                             reason=r.get("reason", ""), risk=r.get("risk", "hoch"),
                             effects=r.get("effects", ""), source="regel")
        return None

    def classify(self, pkg: str, report: dict | None = None, protected: dict[str, str] | None = None) -> Entry:
        """Entry with runtime protection applied. Unknown packages are category 3."""
        e = self.entry(pkg)
        if e is None:
            info = (report or {}).get("packages", {}).get(pkg, {})
            if info and not info.get("system", True):
                e = Entry(id=pkg, name=pkg, function="Vom Nutzer installierte App", category=2,
                          reason="Eigene App; normal über Einstellungen > Apps deinstallierbar",
                          risk="gering", effects="App ist nicht mehr nutzbar.", source="nutzer-app")
            else:
                e = Entry(id=pkg, name=pkg, function="unbekannt", category=3,
                          reason="Nicht bewertet; im Zweifel behalten", risk="hoch",
                          effects="Unbekannt.", source="unbekannt")
        info = (report or {}).get("packages", {}).get(pkg, {})
        if info.get("sharedUser") == "android.uid.system" and RISK_ORDER.get(e.risk, 1) < 1:
            e.risk = "mittel"
        if protected and pkg in protected:
            e.blocked_by.append(protected[pkg])
        return e
