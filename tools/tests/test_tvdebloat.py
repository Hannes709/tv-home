"""Unit tests for tvdebloat. Run: python -I -m unittest discover -s tools/tests -t tools"""
import io
import json
import sys
import tempfile
import unittest
from contextlib import redirect_stdout
from pathlib import Path
from types import SimpleNamespace
from unittest import mock

sys.path.insert(0, str(Path(__file__).resolve().parents[1]))

from tvdebloat import analyze, cli  # noqa: E402
from tvdebloat.adb import ShellResult  # noqa: E402
from tvdebloat.catalog import Catalog  # noqa: E402
from tvdebloat.state import Store  # noqa: E402

CATALOG = Path(__file__).resolve().parents[2] / "devices" / "wzone-hnd" / "packages.toml"


class FakeAdb:
    """Simulates pm enable/disable on a tiny package set."""

    serial = "fake:5555"

    def __init__(self):
        self.pkgs = {"android": True, "com.google.android.katniss": True, "com.google.android.feedback": True,
                     "com.android.tv.settings": True, "com.standard.irtvcontrol": True,
                     "com.nes.leanbacklauncher.partnercustomizer": True, "com.google.android.tvlauncher": True}
        self.commands = []

    def require_online(self):
        pass

    def getprop(self, key):
        return "fp" if key == "ro.build.fingerprint" else "x"

    def packages(self, flag=""):
        if flag == "-d":
            return {p for p, en in self.pkgs.items() if not en}
        return set(self.pkgs)

    def disabled_packages(self):
        return self.packages("-d")

    def shell(self, cmd, timeout=60, check=False):
        self.commands.append(cmd)
        parts = cmd.split()
        if parts[:2] == ["pm", "disable-user"]:
            self.pkgs[parts[-1]] = False
            return ShellResult(cmd, f"Package {parts[-1]} new state: disabled-user", "", 0)
        if parts[:2] == ["pm", "enable"]:
            self.pkgs[parts[-1]] = True
            return ShellResult(cmd, f"Package {parts[-1]} new state: enabled", "", 0)
        return ShellResult(cmd, self.out(cmd), "", 0)

    def out(self, cmd, timeout=60):
        if cmd.startswith("pm list packages -f"):
            return "\n".join(f"package:/system/app/{p}.apk={p} versionCode:1 uid:1000" for p in self.pkgs)
        if cmd.startswith("pm list packages"):
            return "\n".join(f"package:{p}" for p in self.packages(cmd.split()[-1] if "-" in cmd else ""))
        if "query-activities" in cmd and "ASSIST" in cmd:
            return "    com.google.android.katniss/.Assist\n"
        if "resolve-activity" in cmd:
            return "com.google.android.tvlauncher/.MainActivity"
        if cmd == "dumpsys role":
            return "  Role:\n    name=android.app.role.ASSISTANT\n    holders=com.google.android.katniss\n"
        return ""


class ParseTests(unittest.TestCase):
    def test_package_list(self):
        r = analyze.parse_package_list(
            "package:/system/priv-app/A/A.apk=com.a versionCode:42 uid:1000\n"
            "package:/data/app/~~x==/b-1/base.apk=com.b versionCode:7 uid:10077\n")
        self.assertEqual(r["com.a"]["versionCode"], 42)
        self.assertEqual(r["com.b"]["path"], "/data/app/~~x==/b-1/base.apk")
        self.assertEqual(r["com.b"]["uid"], 10077)

    def test_input_devices(self):
        text = ("Event Hub State:\n  Devices:\n    10: B21 Keyboard\n      Classes: KEYBOARD\n"
                "      Identifier: bus=0x0005, vendor=0x0957\n      KeyLayoutFile: /vendor/x.kl\n"
                "Input Reader State:\n")
        d = analyze.parse_input_devices(text)
        self.assertEqual(d, [{"name": "B21 Keyboard", "identifier": "bus=0x0005, vendor=0x0957", "keyLayout": "/vendor/x.kl"}])

    def test_protection_from_roles_and_settings(self):
        rep = {"roles": {"android.app.role.ASSISTANT": ["com.google.android.katniss"]},
               "resolvers": {"ime": ["com.google.android.inputmethod.latin/.Ime"]},
               "settings": {"secure": {"screensaver_components": "com.neilturner.aerialviews/.Dream"}},
               "packages": {"x.persist": {"persistent": True}}}
        prot = analyze.protected_from_report(rep)
        for p in ("com.google.android.katniss", "com.google.android.inputmethod.latin",
                  "com.neilturner.aerialviews", "x.persist"):
            self.assertIn(p, prot)

    def test_stock_home_protected_until_another_app_holds_home_role(self):
        res = {"home": ["com.google.android.tvlauncher/.MainActivity", "com.android.tv.settings/.system.FallbackHome"]}
        pkgs = {"com.google.android.tvlauncher": {"enabled": True}, "de.hannes.tvhome": {"enabled": True},
                "com.android.tv.settings": {"enabled": True}}
        stock = {"roles": {"android.app.role.HOME": ["com.google.android.tvlauncher"]}, "resolvers": res, "packages": pkgs}
        self.assertIn("com.google.android.tvlauncher", analyze.protected_from_report(stock))
        ours = {"roles": {"android.app.role.HOME": ["de.hannes.tvhome"]}, "resolvers": res, "packages": pkgs}
        prot = analyze.protected_from_report(ours)
        self.assertNotIn("com.google.android.tvlauncher", prot)
        self.assertIn("de.hannes.tvhome", prot)
        # a disabled role holder does not count as a replacement
        pkgs_off = dict(pkgs, **{"de.hannes.tvhome": {"enabled": False}})
        off = {"roles": {"android.app.role.HOME": ["de.hannes.tvhome"]}, "resolvers": res, "packages": pkgs_off}
        self.assertIn("com.google.android.tvlauncher", analyze.protected_from_report(off))


class CatalogTests(unittest.TestCase):
    def setUp(self):
        self.cat = Catalog(CATALOG)

    def test_essentials_are_category_4(self):
        for p in ("com.google.android.katniss", "com.google.android.gms", "com.android.vending",
                  "com.nes.blerc", "com.nes.tvglobalkeyhandler", "com.droidlogic.tvinput",
                  "com.android.providers.tv", "com.neilturner.aerialviews"):
            e = self.cat.classify(p)
            self.assertEqual(e.category, 4, p)
            self.assertFalse(e.can_disable, p)

    def test_unknown_is_category_3(self):
        self.assertEqual(self.cat.classify("com.vendor.mystery").category, 3)

    def test_runtime_block_overrides_catalog(self):
        e = self.cat.classify("com.google.android.feedback", {}, {"com.google.android.feedback": "Testsperre"})
        self.assertFalse(e.can_disable)

    def test_stock_launcher_not_cat1(self):
        self.assertGreaterEqual(self.cat.classify("com.google.android.tvlauncher").category, 3)


class FlowTests(unittest.TestCase):
    def setUp(self):
        self.tmp = tempfile.TemporaryDirectory()
        self.root = Path(self.tmp.name)
        self.store = Store(self.root)
        self.adb = FakeAdb()
        self.cat = Catalog(CATALOG)
        self.dev = self.root / "dev"
        self.dev.mkdir()

    def tearDown(self):
        self.tmp.cleanup()

    def run_apply(self, packages, answers):
        a = SimpleNamespace(packages=packages)
        buf = io.StringIO()
        with mock.patch("builtins.input", side_effect=answers), redirect_stdout(buf):
            cli.cmd_apply(a, adb=self.adb, device_dir=self.dev, catalog=self.cat, store=self.store)
        return buf.getvalue()

    def test_nothing_happens_without_yes(self):
        self.run_apply(["com.google.android.feedback"], [""])
        self.assertTrue(self.adb.pkgs["com.google.android.feedback"])
        self.assertFalse(any("disable" in c for c in self.adb.commands))

    def test_final_confirmation_required(self):
        self.run_apply(["com.google.android.feedback"], ["ja", "nein"])
        self.assertTrue(self.adb.pkgs["com.google.android.feedback"])
        self.assertEqual(self.store.journal(), [])

    def test_disable_then_restore_all(self):
        out = self.run_apply(["com.google.android.feedback", "com.nes.leanbacklauncher.partnercustomizer"],
                             ["ja", "ja", "ja"])
        self.assertIn("Zusammenfassung", out)
        self.assertFalse(self.adb.pkgs["com.google.android.feedback"])
        self.assertFalse(self.adb.pkgs["com.nes.leanbacklauncher.partnercustomizer"])
        self.assertEqual(len(self.store.list_snapshots()), 1)
        self.assertEqual(set(self.store.changed_by_tool()),
                         {"com.google.android.feedback", "com.nes.leanbacklauncher.partnercustomizer"})
        with mock.patch("builtins.input", side_effect=["ja"]), redirect_stdout(io.StringIO()):
            cli.cmd_restore(SimpleNamespace(packages=[], all=True, snapshot=None), adb=self.adb, store=self.store)
        self.assertTrue(all(self.adb.pkgs.values()))
        self.assertEqual(self.store.changed_by_tool(), {})

    def test_category_4_and_runtime_protected_never_disabled(self):
        out = self.run_apply(["com.google.android.katniss", "android"], [])
        self.assertIn("Wird nicht deaktiviert", out)
        self.assertTrue(self.adb.pkgs["com.google.android.katniss"])

    def test_category_3_needs_package_name(self):
        self.run_apply(["com.standard.irtvcontrol"], ["ja"])  # 'ja' is not enough
        self.assertTrue(self.adb.pkgs["com.standard.irtvcontrol"])
        self.run_apply(["com.standard.irtvcontrol"], ["com.standard.irtvcontrol", "ja"])
        self.assertFalse(self.adb.pkgs["com.standard.irtvcontrol"])

    def test_snapshot_contents(self):
        bid = self.store.snapshot(self.adb, "test")
        snap = self.store.load_snapshot(bid)
        self.assertEqual(snap["home"], "com.google.android.tvlauncher/.MainActivity")
        self.assertIn("com.google.android.feedback", snap["packages"])
        json.dumps(snap)


if __name__ == "__main__":
    unittest.main()
