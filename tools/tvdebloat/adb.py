"""Thin wrapper around the real `adb` binary.

Every shell command runs in its own `adb shell` call: chaining several `pm` calls in one shell
can stop silently after the first (see README, "Gotchas").
"""
from __future__ import annotations

import os
import shutil
import subprocess
from dataclasses import dataclass
from pathlib import Path

STATE_DIR = Path(__file__).resolve().parents[2] / "state"
SERIAL_FILE = STATE_DIR / "device-serial.txt"


class AdbError(RuntimeError):
    pass


def find_adb() -> str:
    """Locate adb: $ADB, PATH, then the usual Android SDK locations."""
    if os.environ.get("ADB"):
        return os.environ["ADB"]
    found = shutil.which("adb")
    if found:
        return found
    candidates = []
    for var in ("ANDROID_HOME", "ANDROID_SDK_ROOT"):
        if os.environ.get(var):
            candidates.append(Path(os.environ[var]))
    if os.environ.get("LOCALAPPDATA"):
        candidates.append(Path(os.environ["LOCALAPPDATA"]) / "Android" / "Sdk")
    candidates.append(Path.home() / "Library" / "Android" / "sdk")
    candidates.append(Path.home() / "Android" / "Sdk")
    for sdk in candidates:
        for name in ("adb.exe", "adb"):
            p = sdk / "platform-tools" / name
            if p.exists():
                return str(p)
    raise AdbError("adb nicht gefunden. Android SDK platform-tools installieren oder ADB=<Pfad> setzen.")


@dataclass
class ShellResult:
    cmd: str
    out: str
    err: str
    code: int

    @property
    def ok(self) -> bool:
        return self.code == 0


class Adb:
    """Talks to exactly one device, chosen by serial (e.g. <box-ip>:<port>)."""

    def __init__(self, serial: str | None = None, adb_path: str | None = None):
        self.adb = adb_path or find_adb()
        self.serial = serial or self.saved_serial()

    # ---- device selection -------------------------------------------------------------
    @staticmethod
    def saved_serial() -> str | None:
        if os.environ.get("TV_SERIAL"):
            return os.environ["TV_SERIAL"]
        if SERIAL_FILE.exists():
            return SERIAL_FILE.read_text(encoding="utf-8").strip() or None
        return None

    @staticmethod
    def save_serial(serial: str) -> None:
        STATE_DIR.mkdir(parents=True, exist_ok=True)
        SERIAL_FILE.write_text(serial + "\n", encoding="utf-8")

    def _base(self) -> list[str]:
        base = [self.adb]
        if self.serial:
            base += ["-s", self.serial]
        return base

    def run(self, *args: str, timeout: int = 60, check: bool = False) -> ShellResult:
        cmd = self._base() + list(args)
        p = subprocess.run(cmd, stdin=subprocess.DEVNULL, capture_output=True, timeout=timeout)
        res = ShellResult(" ".join(args), p.stdout.decode("utf-8", "replace"),
                          p.stderr.decode("utf-8", "replace"), p.returncode)
        if check and not res.ok:
            raise AdbError(f"adb {' '.join(args)} fehlgeschlagen ({res.code}): {res.err or res.out}")
        return res

    def shell(self, command: str, timeout: int = 60, check: bool = False) -> ShellResult:
        res = self.run("shell", command, timeout=timeout)
        if check and not res.ok:
            raise AdbError(f"'{command}' fehlgeschlagen ({res.code}): {res.err or res.out}")
        return res

    def out(self, command: str, timeout: int = 60) -> str:
        return self.shell(command, timeout=timeout).out

    def connect(self, address: str) -> str:
        p = subprocess.run([self.adb, "connect", address], stdin=subprocess.DEVNULL, capture_output=True, timeout=30)
        text = p.stdout.decode("utf-8", "replace").strip()
        if "connected" not in text:
            raise AdbError(text or p.stderr.decode("utf-8", "replace"))
        self.serial = address
        return text

    def pair(self, address: str, code: str) -> str:
        p = subprocess.run([self.adb, "pair", address, code], stdin=subprocess.DEVNULL, capture_output=True, timeout=30)
        return (p.stdout + p.stderr).decode("utf-8", "replace").strip()

    def is_online(self) -> bool:
        return self.run("get-state", timeout=10).out.strip() == "device"

    def require_online(self) -> None:
        if not self.serial:
            raise AdbError("Kein Gerät gewählt. Zuerst: tvdebloat connect <ip:port>")
        if not self.is_online():
            raise AdbError(f"Gerät {self.serial} nicht erreichbar. 'tvdebloat connect <ip:port>' erneut ausführen.")

    # ---- package helpers -----------------------------------------------------------------
    def packages(self, flag: str = "") -> set[str]:
        """`pm list packages <flag>` as a set of package names."""
        out = self.out(f"pm list packages {flag}".strip())
        return {line.split(":", 1)[1].strip() for line in out.splitlines() if line.startswith("package:")}

    def disabled_packages(self) -> set[str]:
        return self.packages("-d")

    def getprop(self, key: str) -> str:
        return self.out(f"getprop {key}").strip()
