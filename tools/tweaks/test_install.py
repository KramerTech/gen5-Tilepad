#!/usr/bin/env python3
"""Run the actual install/uninstall hooks against temporary filesystem fixtures."""
from pathlib import Path
import configparser
import os
import subprocess
import tempfile
import unittest

ROOT = Path(__file__).resolve().parents[2]


class PackageDescriptor(unittest.TestCase):
    def test_nemesis_installs_both_apks_without_taking_over_launch_or_uninstall(self):
        ini = configparser.ConfigParser(interpolation=None)
        ini.read(ROOT / "nemesis-package/NEMESIS.data", encoding="utf-8")
        apps = [dict(ini[section]) for section in ini.sections() if section.startswith("app.")]
        self.assertEqual([
            {"kind": "sh", "path": "bin/open.sh", "uid": "root"},
            {"kind": "apk", "path": "app/Tilepad.apk"},
            {"kind": "apk", "path": "app/Tweaks.apk"},
        ], apps)


class CarShell(unittest.TestCase):
    # The head unit runs these with mksh and the Android 4.4 toolbox, which lack these commands (#87).
    # The hook tests run them with the host's sh and PATH, where they exist, so they're checked here.
    MISSING = ("printf", "head", "tail", "wc", "cut", "sed", "awk")

    def test_scripts_run_on_the_car_use_only_commands_it_has(self):
        import re
        command = re.compile(r"(?:^|[|;&(`]|\$\(|\b(?:then|do|else|if|while|!)\s)\s*(" + "|".join(self.MISSING) + r")\b")
        scripts = [p for d in ("nemesis-package", "usb", "livepatch") for p in (ROOT / d).rglob("*.sh")]
        self.assertTrue(scripts)
        for script in scripts:
            for number, line in enumerate(script.read_text().splitlines(), 1):
                found = command.search(line.split("#", 1)[0])
                self.assertIsNone(found, f"{script.relative_to(ROOT)}:{number} runs {found and found.group(1)}")


class InstallHooks(unittest.TestCase):
    def setUp(self):
        self.tmp = tempfile.TemporaryDirectory(prefix="tilepad-hooks-")
        self.addCleanup(self.tmp.cleanup)
        self.base = Path(self.tmp.name)
        for folder in ("system/app", "system/etc/permissions", "package/app", "package/bin", "work", "stage", "state", "backup", "apps/tilepad"):
            (self.base / folder).mkdir(parents=True, exist_ok=True)
        self.common = self.base / "common.sh"
        self.common.write_text('''
HERE="$FIXTURE/package"
DEX="$HERE/app/Tilepad.apk"
TWEAKSDEX="$HERE/app/Tweaks.apk"
SYSAPK="$FIXTURE/system/app/Tilepad.apk"
TWEAKS_SYSAPK="$FIXTURE/system/app/TilepadTweaks.apk"
WORK="$FIXTURE/work"
STAGE="$FIXTURE/stage"
TWEAKS_STATE="$FIXTURE/state"
BACKUP="$FIXTURE/backup"
ADB_MARK="$BACKUP/adb.on"
OLD_WIFI_RECORD="$BACKUP/wifi-client"
WIFI_XML="$FIXTURE/system/etc/permissions/android.hardware.wifi.xml"
wifi_client_xml() {
    echo '<permissions>'
    echo '    <feature name="android.hardware.wifi" />'
    echo '</permissions>'
}
setprop() { echo "$1=$2" >> "$FIXTURE/props"; }
service() { echo "$*" >> "$FIXTURE/service-calls"; echo "${SERVICE_REPLY-Result: Parcel(00000000    '....')}"; }
DEXCACHE="$FIXTURE/dexcache"
APP_PACKAGE=com.tilepad
NEMESIS="$FIXTURE/nemesis"
pkg_registered() { false; }
getprop() { :; }
log() { echo "$*"; }
toast() { echo "$*"; }
same_file() { cmp -s "$1" "$2"; }
# Really in /system, as `nemesis livepatch stock` says: a <file>.lp marker stands for a LivePatch copy.
in_stock() { [ -f "$1" ] && [ ! -f "$1.lp" ]; }
# The apps, installed with pm (common.sh): each call is recorded, and APPS_FAIL=1 makes the install fail.
install_apps() { echo install >> "$FIXTURE/app-calls"; [ "$APPS_FAIL" != 1 ]; }
uninstall_apps() { echo uninstall >> "$FIXTURE/app-calls"; }
file_size() { wc -c < "$1"; }
system_free() { echo 100000000; }
system_rw() { echo rw >> "$FIXTURE/mounts"; [ "$REMOUNT_FAIL" != 1 ]; }
system_restore() { echo ro >> "$FIXTURE/mounts"; }
stop_app() { :; }
chown() { :; }
mv() {
    case "$2" in
      *TilepadTweaks.apk)
        if [ "$FAIL_SECOND" = 1 ] && [ ! -f "$FIXTURE/failed" ]; then
            touch "$FIXTURE/failed"; return 1
        fi ;;
    esac
    command mv "$@"
}
''')
        self.write("package/app/Tilepad.apk", b"new launcher")
        self.write("package/app/Tweaks.apk", b"new tweaks")
        self.write("system/app/Tilepad.apk", b"old launcher")
        self.write("system/app/TilepadTweaks.apk", b"old tweaks")
        # The runtime: `wireless install` answers WIRELESS_REPLY (queued unless set) and fails with WIRELESS_FAIL=1.
        self.write("package/bin/tweaks.sh", b'if [ "$1" = wireless ]; then echo "$*" >> "$FIXTURE/wireless-calls"; echo "${WIRELESS_REPLY-queued}"; [ "$WIRELESS_FAIL" != 1 ]; exit; fi\n'
                   b'echo "$*" > "$FIXTURE/restored"\n[ "$RESTORE_FAIL" != 1 ]\n')

    def write(self, name, content):
        path = self.base / name
        path.parent.mkdir(parents=True, exist_ok=True)
        path.write_bytes(content)

    def remove_script(self):
        """The real remove.sh with /system under the fixture."""
        source = (ROOT / "nemesis-package/scripts/remove.sh").read_text()
        return source.replace("/system/", str(self.base / "system") + "/")

    def run_hook(self, name, parent=None, **extra):
        """Runs a hook, directly or (parent) as a child of a stand-in `nemesis <parent...>` process."""
        source = (ROOT / "nemesis-package/scripts" / name).read_text()
        source = source.replace(". /data/nemesis/apps/tilepad/scripts/common.sh", '. "$FIXTURE/common.sh"')
        source = source.replace(". /data/nemesis/apps/tilepad/scripts/remove.sh", '. "$FIXTURE/remove.sh"')
        source = source.replace("/system/app/", str(self.base / "system/app") + "/")
        source = source.replace("/data/nemesis/backup/tilepad", str(self.base / "unused-backup"))
        (self.base / "remove.sh").write_text(self.remove_script())
        script = self.base / name
        script.write_text(source)
        env = dict(os.environ, FIXTURE=str(self.base), **extra)
        if parent is None:
            return subprocess.run(["sh", str(script)], env=env, capture_output=True, text=True)
        nemesis = self.base / "nemesis"
        nemesis.write_text(f'sh "{script}"\n')
        return subprocess.run(["sh", str(nemesis), *parent], env=env, capture_output=True, text=True)

    def preinstall(self, registered="", files=(), runtime=None):
        """The real preinstall and common.sh, with car paths under the fixture and a stand-in NEMESIS."""
        stage = self.base / "pre"
        (stage / "scripts").mkdir(parents=True, exist_ok=True)
        common = (ROOT / "nemesis-package/scripts/common.sh").read_text()
        for car in ("/data/hmgapi/", "/system/bin/", "/system/app/", "/system/etc/", "/data/nemesis/apps/", "/data/nemesis/backup/"):
            common = common.replace(car, str(self.base) + car)
        common += '\nexport PATH="$HOST_PATH"\nNEMESIS="$FIXTURE/nemesis"\n'
        if runtime:  # The staged runtime's output, in place of app_process.
            common += f'tweaks_runtime() {{ {runtime}; }}\ndex_cache() {{ echo "$FIXTURE/no-cache"; }}\n'
        (stage / "scripts/common.sh").write_text(common)
        (stage / "scripts/preinstall.sh").write_text((ROOT / "nemesis-package/scripts/preinstall.sh").read_text())
        nemesis = self.base / "nemesis"
        # pkg-list, and livepatch stock: a file is in stock /system unless a <file>.lp marker says LivePatch shows it.
        nemesis.write_text('#!/bin/sh\n[ "$1" = pkg-list ] && for id in $REGISTERED; do echo "$id|Name|0|application|1.0|x"; done\n'
                           '[ "$1 $2" = "livepatch stock" ] && { [ -f "$3" ] && [ ! -f "$3.lp" ] && exit 0; exit 2; }\n'
                           'echo "$*" >> "$FIXTURE/nemesis-calls"\nexit 0\n')
        nemesis.chmod(0o755)
        for name in files:
            self.write(name, b"x")
        env = dict(os.environ, FIXTURE=str(self.base), HOST_PATH=os.environ["PATH"], REGISTERED=registered)
        return subprocess.run(["sh", "scripts/preinstall.sh"], cwd=stage, env=env, capture_output=True, text=True)

    def test_preinstall_refuses_hmgapi_installed_with_or_without_nemesis(self):
        for registered, files in (("hmgapi", ()), ("", ("data/hmgapi/installed.txt",)), ("", ("system/bin/hmgapid",))):
            with self.subTest(registered=registered, files=files):
                result = self.preinstall(registered, files)
                self.assertEqual(1, result.returncode, result.stdout + result.stderr)
                self.assertIn("Uninstall HMG-API (hmgapi) first", result.stderr)
                for name in files:
                    (self.base / name).unlink()

    def test_preinstall_only_warns_about_hmgapi_during_an_update(self):
        # NEMESIS has already removed the old Tilepad by then; refusing would leave neither.
        result = self.preinstall("tilepad", ("data/hmgapi/installed.txt",))
        self.assertEqual(0, result.returncode, result.stdout + result.stderr)
        self.assertIn("WARN: HMG-API (hmgapi) is still installed", result.stdout)

    def test_preinstall_allows_a_car_without_launchpad_or_hmgapi(self):
        result = self.preinstall()
        self.assertEqual(0, result.returncode, result.stdout + result.stderr)

    def test_preinstall_leaves_13s_wifi_client_for_postinstall(self):
        xml = "system/etc/permissions/android.hardware.wifi.xml"
        record = "data/nemesis/backup/tilepad/wifi-client"
        self.write(xml, self.WIFI_XML)
        self.write(record, b"date=x\nadded_xml=1\nold_wifi_state=1\n")
        result = self.preinstall("tilepad")
        self.assertEqual(0, result.returncode, result.stdout + result.stderr)
        self.assertTrue((self.base / record).exists())
        self.assertEqual(self.WIFI_XML, (self.base / xml).read_bytes())

    def test_preinstall_logs_each_line_of_the_13_migration(self):
        (self.base / "data/nemesis/backup/tilepad-tweaks/files").mkdir(parents=True)
        result = self.preinstall("tilepad", runtime='echo "/system/app/RightScreenHome.odex: put back the original"; '
                                                    'echo "LEFT: /system/priv-app/SystemUI.odex"; return 1')
        self.assertEqual(0, result.returncode, result.stdout + result.stderr)
        self.assertIn("preinstall: from 1.3: /system/app/RightScreenHome.odex: put back the original", result.stdout)
        self.assertIn("preinstall: from 1.3: LEFT: /system/priv-app/SystemUI.odex", result.stdout)
        self.assertIn("WARN: Tilepad 1.3 restoration is incomplete", result.stdout)

    def apps(self):
        path = self.base / "app-calls"
        return path.read_text() if path.exists() else ""

    def test_postinstall_installs_the_apps_and_writes_nothing_under_system(self):
        for name in ("system/app/Tilepad.apk", "system/app/TilepadTweaks.apk"):
            (self.base / name).unlink()
        self.assertEqual(0, self.run_hook("postinstall.sh").returncode)
        self.assertEqual("install\n", self.apps())
        self.assertFalse((self.base / "mounts").exists())
        self.assertEqual([], [p for p in (self.base / "system").rglob("*") if p.is_file()])

    def test_postinstall_needs_both_apks_in_the_package(self):
        (self.base / "package/app/Tweaks.apk").unlink()
        self.assertNotEqual(0, self.run_hook("postinstall.sh").returncode)

    def test_postinstall_removes_tilepad_13s_apk_copies_once_the_apps_are_installed(self):
        # Moving from 1.3: its copies are real files in /system/app, and go once pm has installed the
        # apps over them. Something only a LivePatch package shows there isn't touched.
        self.write("system/app/TilepadTweaks.apk.lp", b"")
        result = self.run_hook("postinstall.sh")
        self.assertEqual(0, result.returncode, result.stdout + result.stderr)
        self.assertFalse((self.base / "system/app/Tilepad.apk").exists())
        self.assertTrue((self.base / "system/app/TilepadTweaks.apk").exists())

    def test_postinstall_keeps_13s_copies_while_the_apps_couldnt_be_installed(self):
        result = self.run_hook("postinstall.sh", APPS_FAIL="1")
        self.assertEqual(0, result.returncode, result.stdout + result.stderr)
        self.assertIn("WARN: the apps aren't installed yet", result.stdout)
        self.assertNotIn("Tilepad and Tweaks installed.", result.stdout)
        self.assertTrue((self.base / "system/app/Tilepad.apk").exists())

    def test_update_does_not_restore_tweaks_or_remove_either_apk(self):
        self.write("stage/NEMESIS.data", b"update")
        self.write("state/config.properties", b"ota=true\n")
        self.write("state/ota-client.disabled", b"com.hkmc.system.app.OTAClient")
        self.assertEqual(0, self.run_hook("preuninstall.sh").returncode)
        self.assertFalse((self.base / "restored").exists())
        self.assertEqual(b"ota=true\n", (self.base / "state/config.properties").read_bytes())
        self.assertTrue((self.base / "state/ota-client.disabled").exists())
        self.assertTrue((self.base / "system/app/Tilepad.apk").exists())
        self.assertTrue((self.base / "system/app/TilepadTweaks.apk").exists())

    def test_a_stage_left_by_an_interrupted_install_doesnt_turn_an_uninstall_into_an_update(self):
        self.write("stage/NEMESIS.data", b"left behind")
        self.write("state/config.properties", b"consent=true\n")
        result = self.run_hook("preuninstall.sh", parent=("uninstall", "tilepad"))
        self.assertEqual(0, result.returncode, result.stdout + result.stderr)
        self.assertEqual("restore\n", (self.base / "restored").read_text())
        self.assertFalse((self.base / "state").exists())
        self.assertFalse((self.base / "system/app/Tilepad.apk").exists())

    def test_nemesis_install_update_with_a_stage_is_an_update(self):
        self.write("stage/NEMESIS.data", b"update")
        self.write("state/config.properties", b"consent=true\n")
        result = self.run_hook("preuninstall.sh", parent=("install", "--update", "/mnt/usb/packages/tilepad.zip"))
        self.assertEqual(0, result.returncode, result.stdout + result.stderr)
        self.assertFalse((self.base / "restored").exists())
        self.assertTrue((self.base / "state/config.properties").exists())
        self.assertTrue((self.base / "system/app/Tilepad.apk").exists())

    def test_uninstall_clears_what_interrupted_installs_and_writes_left(self):
        # A failed rollback's copies (postinstall refuses to run again while they're there), temp files
        # from writes killed before their rename, and the dex cache the restore recreates.
        self.write("work/rollback.failed", b"")
        self.write("work/Tilepad.previous", b"old")
        (self.base / "system/app/Tilepad.apk").unlink()
        for name in ("system/app/Tilepad.apk.tilepad-new", "system/priv-app/SystemUI.odex.tilepad-new",
                     "system/app/RightScreenHome.odex.tilepad-new", "system/usr/keylayout/daudio_x_base.kl.tilepad-new"):
            self.write(name, b"partial")
        self.write("package/bin/tweaks.sh", b'echo "$*" > "$FIXTURE/restored"; touch "$FIXTURE/dexcache"\n')
        result = self.run_hook("preuninstall.sh")
        self.assertEqual(0, result.returncode, result.stdout + result.stderr)
        self.assertEqual("restore\n", (self.base / "restored").read_text())
        self.assertFalse((self.base / "work").exists())
        self.assertFalse((self.base / "dexcache").exists())
        self.assertEqual([], sorted(str(p.relative_to(self.base)) for p in (self.base / "system").rglob("*") if p.is_file()))

    def test_postinstall_reconciles_owned_tweak_files_without_failing_the_install(self):
        result = self.run_hook("postinstall.sh")
        self.assertEqual(0, result.returncode, result.stdout + result.stderr)
        self.assertEqual("reconcile\n", (self.base / "restored").read_text())
        (self.base / "restored").unlink()
        result = self.run_hook("postinstall.sh", RESTORE_FAIL="1")
        self.assertEqual(0, result.returncode, result.stdout + result.stderr)
        self.assertIn("WARN: tweak packages not queued", result.stdout)
        (self.base / "state").rmdir()
        (self.base / "restored").unlink()
        self.assertEqual(0, self.run_hook("postinstall.sh").returncode)
        self.assertFalse((self.base / "restored").exists())

    def usb_uninstall(self, **extra):
        """The real USB uninstall, lib.sh and remove.sh, with fixture paths and a drive-side runtime stand-in."""
        usb = self.base / "usb/tilepad"
        usb.mkdir(parents=True)
        (usb / "common.sh").write_text(self.common.read_text())
        (usb / "lib.sh").write_text((ROOT / "usb/tilepad/lib.sh").read_text())
        (usb / "uninstall.sh").write_text((ROOT / "usb/tilepad/uninstall.sh").read_text())
        (usb / "remove.sh").write_text(self.remove_script())
        (usb / "restore-tweaks.sh").write_text('echo restore > "$FIXTURE/restored"\n[ "$RESTORE_FAIL" != 1 ]\n')
        env = dict(os.environ, FIXTURE=str(self.base), **extra)
        return subprocess.run(["sh", str(usb / "uninstall.sh")], env=env, capture_output=True, text=True)

    def usb_cleanup(self, registered="", version="2.0.0", migrate=None, **extra):
        """The real USB cleanup, lib.sh and remove.sh, with fixture paths, a NEMESIS stand-in and a drive-side runtime stand-in."""
        usb = self.base / "usb/tilepad"
        (usb / "recovery").mkdir(parents=True, exist_ok=True)
        (usb / "common.sh").write_text(self.common.read_text() + '\npkg_registered() { [ -n "$REGISTERED" ]; }\nandroid_env() { :; }\n'
                                       'APPS="com.tilepad:$DEX com.tilepad.tweaks:$TWEAKSDEX"\napp_current() { [ "$APPS_CURRENT" = 1 ]; }\n')
        (usb / "lib.sh").write_text((ROOT / "usb/tilepad/lib.sh").read_text())
        (usb / "cleanup.sh").write_text((ROOT / "usb/tilepad/cleanup.sh").read_text())
        (usb / "remove.sh").write_text(self.remove_script())
        (usb / "recovery/Tilepad.apk").write_bytes(b"runtime")
        self.write("package/NEMESIS.data", f"[nemesis]\nid=tilepad\npackage-version={version}\n".encode())
        # Stepping LivePatch's overlays aside makes the fixture's read-only folders writable again.
        nemesis = self.base / "nemesis"
        nemesis.write_text('#!/bin/sh\necho "$*" >> "$FIXTURE/nemesis-calls"\n'
                           '[ "$*" = "remount rw --bypass-livepatch" ] && chmod -R u+w "$FIXTURE/system"\nexit 0\n')
        nemesis.chmod(0o755)
        # The runtime on the drive reports whether it verified each file. Backups stay on disk.
        bin = self.base / "bin"
        bin.mkdir(exist_ok=True)
        migrate = migrate or 'echo "/system/app/RightScreenHome.odex: put back the original"'
        (bin / "app_process").write_text('#!/bin/sh\necho "$*" >> "$FIXTURE/runtime-calls"\n'
                                          f'case "$*" in *migrate) {migrate} ;; esac\n')
        (bin / "app_process").chmod(0o755)
        env = dict(os.environ, FIXTURE=str(self.base), REGISTERED=registered, PATH=f"{bin}:{os.environ['PATH']}", **extra)
        return subprocess.run(["sh", str(usb / "cleanup.sh")], env=env, capture_output=True, text=True)

    def calls(self, name):
        path = self.base / name
        return path.read_text() if path.exists() else ""

    def test_cleanup_changes_nothing_while_tilepad_1_is_installed(self):
        result = self.usb_cleanup("tilepad", "1.3.11")
        self.assertEqual(1, result.returncode, result.stdout + result.stderr)
        self.assertIn("Tilepad 1.3.11 is installed", result.stdout)
        self.assertTrue((self.base / "system/app/Tilepad.apk").exists())
        self.assertEqual("", self.calls("nemesis-calls") + self.calls("runtime-calls"))

    def test_cleanup_removes_13s_copies_from_under_an_overlay_once_tilepad_2s_apps_are_in(self):
        # Another package added a file to /system/app: a plain remount leaves the folder read-only.
        (self.base / "system/app").chmod(0o555)
        self.addCleanup((self.base / "system/app").chmod, 0o755)
        result = self.usb_cleanup("tilepad", APPS_CURRENT="1")
        self.assertEqual(0, result.returncode, result.stdout + result.stderr)
        self.assertFalse((self.base / "system/app/Tilepad.apk").exists())
        self.assertFalse((self.base / "system/app/TilepadTweaks.apk").exists())
        self.assertEqual("remount rw --bypass-livepatch\nremount ro\nqueue list\n", self.calls("nemesis-calls"))
        self.assertIn("nothing of Tilepad 1.3 is left", result.stdout)

    def test_cleanup_keeps_13s_copies_while_they_are_the_only_apps(self):
        result = self.usb_cleanup("tilepad")
        self.assertEqual(1, result.returncode, result.stdout + result.stderr)
        self.assertTrue((self.base / "system/app/Tilepad.apk").exists())
        self.assertIn("Restart the head unit, then run this again", result.stdout)
        result = self.usb_cleanup("")
        self.assertIn("Install Tilepad 2 (Tilepad-update-usb.zip)", result.stdout)
        self.assertTrue((self.base / "system/app/Tilepad.apk").exists())

    def test_cleanup_puts_back_13s_patched_files_with_the_drive_runtime_overlays_aside(self):
        self.write("state/files/RightScreenHome.odex/journal.properties", b"path=/system/app/RightScreenHome.odex\n")
        result = self.usb_cleanup("tilepad", APPS_CURRENT="1")
        self.assertEqual(0, result.returncode, result.stdout + result.stderr)
        self.assertIn("TweaksCommand migrate", self.calls("runtime-calls"))
        self.assertIn("RightScreenHome.odex: put back the original", result.stdout)
        self.assertTrue((self.base / "state/files/RightScreenHome.odex/journal.properties").exists())
        self.assertTrue(self.calls("nemesis-calls").startswith("remount rw --bypass-livepatch\nremount ro\n"))
        self.assertIn("tilepad-cleanup.log", "".join(p.name for p in (self.base / "usb").iterdir()))

    def test_cleanup_reports_a_backup_it_couldnt_put_back(self):
        self.write("state/files/SystemUI.odex/journal.properties", b"path=/system/priv-app/SystemUI.odex\n")
        result = self.usb_cleanup("tilepad", migrate='echo "LEFT: /system/priv-app/SystemUI.odex"; exit 1', APPS_CURRENT="1")
        self.assertEqual(1, result.returncode, result.stdout + result.stderr)
        self.assertIn("LEFT: /system/priv-app/SystemUI.odex", result.stdout)
        self.assertIn("Open an issue on GitHub", result.stdout)

    def test_usb_uninstall_removes_everything_when_the_package_is_missing(self):
        # An update interrupted after NEMESIS removed the old version: no package, everything else left.
        self.write("state/config.properties", b"consent=true\n")
        self.write("backup/adb.on", b"")
        self.write("work/rollback.failed", b"")
        result = self.usb_uninstall()
        self.assertEqual(0, result.returncode, result.stdout + result.stderr)
        self.assertEqual("restore\n", (self.base / "restored").read_text())
        for gone in ("state", "backup", "work", "system/app/Tilepad.apk", "system/app/TilepadTweaks.apk"):
            self.assertFalse((self.base / gone).exists(), gone)
        self.assertIn("ctl.stop=adbd", self.props())

    def test_usb_uninstall_after_everything_is_gone_changes_nothing(self):
        for name in ("system/app/Tilepad.apk", "system/app/TilepadTweaks.apk"):
            (self.base / name).unlink()
        (self.base / "state").rmdir()
        result = self.usb_uninstall()
        self.assertEqual(0, result.returncode, result.stdout + result.stderr)
        self.assertFalse((self.base / "restored").exists())
        self.assertFalse((self.base / "mounts").exists())

    def test_real_uninstall_restores_tweaks_before_removing_apks(self):
        self.assertEqual(0, self.run_hook("preuninstall.sh").returncode)
        self.assertEqual("restore\n", (self.base / "restored").read_text())
        self.assertEqual("uninstall\n", self.apps())
        self.assertFalse((self.base / "system/app/Tilepad.apk").exists())
        self.assertFalse((self.base / "system/app/TilepadTweaks.apk").exists())

    WIFI_XML = b'<permissions>\n    <feature name="android.hardware.wifi" />\n</permissions>\n'

    def props(self):
        path = self.base / "props"
        return path.read_text() if path.exists() else ""

    def test_real_uninstall_removes_tweak_state_and_records(self):
        self.write("state/config.properties", b"chargeaway=true\nhomeLat=1\nhomeLon=2\n")
        self.write("state/files/SystemUI.odex/stock", b"original")
        self.write("backup/adb.on", b"")
        self.assertEqual(0, self.run_hook("preuninstall.sh").returncode)
        self.assertFalse((self.base / "state").exists())
        self.assertFalse((self.base / "backup").exists())

    def test_uninstall_keeps_backups_when_apk_cleanup_fails_after_restore(self):
        stock = "state/files/SystemUI.odex/stock"
        self.write(stock, b"original")
        result = self.run_hook("preuninstall.sh", REMOUNT_FAIL="1")
        self.assertNotEqual(0, result.returncode)
        self.assertEqual("restore\n", self.calls("restored"))
        self.assertEqual(b"original", (self.base / stock).read_bytes())
        self.assertTrue((self.base / "system/app/Tilepad.apk").exists())

    def test_uninstall_turns_off_adb_the_tile_turned_on(self):
        self.write("backup/adb.on", b"")
        self.assertEqual(0, self.run_hook("preuninstall.sh").returncode)
        self.assertIn("persist.service.adb.tcp.enable=0", self.props())
        self.assertIn("ctl.stop=adbd", self.props())

    STAR_UNBLOCK = "call com.hkmc.micom.mode 45 i32 5\n"

    def service_calls(self):
        path = self.base / "service-calls"
        return path.read_text() if path.exists() else ""

    def test_uninstall_allows_the_star_action_a_stopped_daemon_left_blocked(self):
        self.write("backup/star.blocked", b"45 5\n")
        result = self.run_hook("preuninstall.sh")
        self.assertEqual(0, result.returncode, result.stdout + result.stderr)
        self.assertEqual(self.STAR_UNBLOCK, self.service_calls())
        self.assertIn("star block: the car's star action is allowed again", result.stdout)
        self.assertFalse((self.base / "backup").exists())

    def test_update_allows_the_star_action_and_changes_nothing_else(self):
        self.write("stage/NEMESIS.data", b"update")
        self.write("backup/star.blocked", b"45 5\n")
        self.write("backup/adb.on", b"")
        result = self.run_hook("preuninstall.sh")
        self.assertEqual(0, result.returncode, result.stdout + result.stderr)
        self.assertEqual(self.STAR_UNBLOCK, self.service_calls())
        self.assertNotIn("remove:", result.stdout)
        self.assertFalse((self.base / "backup/star.blocked").exists())
        self.assertTrue((self.base / "backup/adb.on").exists())
        self.assertTrue((self.base / "system/app/Tilepad.apk").exists())

    def test_a_star_unblock_that_threw_says_so(self):
        self.write("stage/NEMESIS.data", b"update")
        self.write("backup/star.blocked", b"45 5\n")
        result = self.run_hook("preuninstall.sh", SERVICE_REPLY="Result: Parcel(ffffffb5 00000000 '........')")
        self.assertEqual(0, result.returncode, result.stdout + result.stderr)
        self.assertIn("star block: couldn't allow the car's star action again: Result: Parcel(ffffffb5", result.stdout)
        self.assertNotIn("is allowed again", result.stdout)
        self.assertFalse((self.base / "backup/star.blocked").exists())

    def test_usb_uninstall_allows_the_star_action_a_stopped_daemon_left_blocked(self):
        self.write("backup/star.blocked", b"45 5\n")
        result = self.usb_uninstall()
        self.assertEqual(0, result.returncode, result.stdout + result.stderr)
        self.assertEqual(self.STAR_UNBLOCK, self.service_calls())
        self.assertFalse((self.base / "backup").exists())

    def test_usb_uninstall_allows_the_star_action_even_when_the_restore_fails(self):
        self.write("backup/star.blocked", b"45 5\n")
        self.write("state/config.properties", b"ota=true\n")
        result = self.usb_uninstall(RESTORE_FAIL="1")
        self.assertNotEqual(0, result.returncode, result.stdout + result.stderr)
        self.assertEqual(self.STAR_UNBLOCK, self.service_calls())
        self.assertFalse((self.base / "backup/star.blocked").exists())
        self.assertTrue((self.base / "state").exists(), "the recovery files stay")

    def test_the_unblock_uses_the_code_and_key_type_the_daemon_recorded(self):
        # V012's enableKeyAction is 0x2c (44), and a Sonata's custom key is key type 3.
        for mark, call in ((b"44 5\n", "call com.hkmc.micom.mode 44 i32 5\n"), (b"45 3\n", "call com.hkmc.micom.mode 45 i32 3\n")):
            with self.subTest(mark=mark):
                (self.base / "service-calls").unlink(missing_ok=True)
                self.write("stage/NEMESIS.data", b"update")
                self.write("backup/star.blocked", mark)
                result = self.run_hook("preuninstall.sh")
                self.assertEqual(0, result.returncode, result.stdout + result.stderr)
                self.assertEqual(call, self.service_calls())
                self.assertFalse((self.base / "backup/star.blocked").exists())

    def test_an_unreadable_star_mark_calls_nothing(self):
        for mark in (b"", b"45\n", b"x 5\n"):
            with self.subTest(mark=mark):
                self.write("stage/NEMESIS.data", b"update")
                self.write("backup/star.blocked", mark)
                result = self.run_hook("preuninstall.sh")
                self.assertEqual(0, result.returncode, result.stdout + result.stderr)
                self.assertEqual("", self.service_calls())
                self.assertIn("star block: unreadable mark", result.stdout)
                self.assertFalse((self.base / "backup/star.blocked").exists())

    def test_uninstall_leaves_the_star_action_alone_without_a_block(self):
        self.assertEqual(0, self.run_hook("preuninstall.sh").returncode)
        self.assertEqual("", self.service_calls())

    def test_uninstall_leaves_adb_it_did_not_turn_on(self):
        self.assertEqual(0, self.run_hook("preuninstall.sh").returncode)
        self.assertNotIn("adb", self.props())

    def wifi_from_13(self, record=b"date=x\nadded_xml=1\nold_wifi_state=1\n", xml=None, **extra):
        """postinstall on a car whose Tilepad 1.3 turned its Wi-Fi client on."""
        self.write("system/etc/permissions/android.hardware.wifi.xml", xml or self.WIFI_XML)
        self.write("backup/wifi-client", record)
        result = self.run_hook("postinstall.sh", **extra)
        self.assertEqual(0, result.returncode, result.stdout + result.stderr)
        # Kept while it's only queued, for Tilepad's next start to finish if a restart cuts the queue short.
        queued = extra.get("WIRELESS_REPLY", "queued") == "queued" and extra.get("WIRELESS_FAIL") != "1"
        self.assertEqual(queued, (self.base / "backup/wifi-client").exists())
        self.assertFalse((self.base / "backup/expected-wifi.xml").exists())
        return result

    def test_postinstall_hands_13s_wifi_client_to_enable_wireless_features(self):
        # Queued, then 1.3's file goes, so LivePatch builds the feature file as a new one.
        result = self.wifi_from_13()
        self.assertEqual("wireless install\n", (self.base / "wireless-calls").read_text())
        self.assertIn("Enable Wireless Features queued", result.stdout)
        self.assertFalse((self.base / "system/etc/permissions/android.hardware.wifi.xml").exists())

    def test_postinstall_keeps_13s_wifi_file_when_enable_wireless_features_cant_go_on(self):
        result = self.wifi_from_13(WIRELESS_FAIL="1", WIRELESS_REPLY="Tweaks: Korea Projection can't be installed alongside Enable Wireless Features.")
        self.assertIn("WARN: Tilepad 1.3's Wi-Fi client stays as it was: Korea Projection can't", result.stdout)
        self.assertTrue((self.base / "system/etc/permissions/android.hardware.wifi.xml").exists())

    def test_postinstall_keeps_a_wifi_file_13_didnt_write_or_enable_wireless_features_is_built_over(self):
        # Installed already: its copy was built over 1.3's file, which has to stay.
        self.wifi_from_13(WIRELESS_REPLY="installed")
        self.assertTrue((self.base / "system/etc/permissions/android.hardware.wifi.xml").exists())
        self.wifi_from_13(record=b"added_xml=0\nold_wifi_state=3\n")
        self.assertTrue((self.base / "system/etc/permissions/android.hardware.wifi.xml").exists())
        self.wifi_from_13(xml=b"<permissions>someone else's</permissions>\n")
        self.assertTrue((self.base / "system/etc/permissions/android.hardware.wifi.xml").exists())

    def test_postinstall_leaves_wifi_alone_without_13s_record(self):
        self.write("system/etc/permissions/android.hardware.wifi.xml", self.WIFI_XML)
        self.assertEqual(0, self.run_hook("postinstall.sh").returncode)
        self.assertFalse((self.base / "wireless-calls").exists())
        self.assertTrue((self.base / "system/etc/permissions/android.hardware.wifi.xml").exists())

    def test_uninstall_leaves_the_wifi_client_to_enable_wireless_features(self):
        self.write("system/etc/permissions/android.hardware.wifi.xml", self.WIFI_XML)
        self.write("backup/wifi-client", b"date=x\nadded_xml=1\nold_wifi_state=1\n")
        self.assertEqual(0, self.run_hook("preuninstall.sh").returncode)
        self.assertTrue((self.base / "system/etc/permissions/android.hardware.wifi.xml").exists())
        self.assertNotIn("wifi", self.props())

    def test_failed_restore_preserves_recovery_runtime(self):
        self.write("state/config.properties", b"consent=true\nota=true\n")
        self.write("state/ota-client.disabled", b"com.hkmc.system.app.OTAClient")
        self.write("state/files/SystemUI.odex/stock", b"original")
        self.assertNotEqual(0, self.run_hook("preuninstall.sh", RESTORE_FAIL="1").returncode)
        self.assertTrue((self.base / "state/config.properties").exists())
        self.assertTrue((self.base / "state/ota-client.disabled").exists())
        self.assertEqual(b"original", (self.base / "state/files/SystemUI.odex/stock").read_bytes())
        self.assertTrue((self.base / "system/app/Tilepad.apk").exists())
        self.assertTrue((self.base / "system/app/TilepadTweaks.apk").exists())



class ForeignApps(unittest.TestCase):
    """The real install_apps (common.sh) against a stand-in pm: another build of Tilepad signed with a
    different key, as forks and builds from source are."""
    def setUp(self):
        self.tmp = tempfile.TemporaryDirectory(prefix="tilepad-apps-")
        self.addCleanup(self.tmp.cleanup)
        self.base = Path(self.tmp.name)
        for folder in ("system/app", "data/app", "pm", "package/app"):
            (self.base / folder).mkdir(parents=True, exist_ok=True)
        (self.base / "package/app/Tilepad.apk").write_bytes(b"ours")
        (self.base / "package/app/Tweaks.apk").write_bytes(b"ours tweaks")

    def registered(self, name, signer, code):
        (self.base / "pm" / name).write_text(f"{signer} {code}\n")

    def run_apps(self, reject_new="", allowlist=""):
        common = (ROOT / "nemesis-package/scripts/common.sh").read_text()
        self.assertIn("        /system/*)\n", common)
        common = common.replace("        /system/*)\n", '        "$FIXTURE"/system/*)\n')
        remove = (ROOT / "nemesis-package/scripts/remove.sh").read_text()
        script = self.base / "apps.sh"
        # pm/<name> holds "<signer> <codePath>"; Android keeps a /system app registered until boot.
        script.write_text(common + "\n" + remove + r"""
export PATH="$HOST_PATH"
HERE="$FIXTURE/package"; DEX="$HERE/app/Tilepad.apk"; TWEAKSDEX="$HERE/app/Tweaks.apk"
APPS="com.tilepad:$DEX com.tilepad.tweaks:$TWEAKSDEX"
log() { echo "$*"; }
toast() { echo "TOAST $*"; }
android_up() { true; }
android_env() { :; }
# sys.boot_completed, and each change to it.
getprop() { cat "$FIXTURE/booted" 2>/dev/null || echo 1; }
setprop() { echo "$2" > "$FIXTURE/booted"; echo "$1=$2" >> "$FIXTURE/props"; }
stop_app() { :; }
same_file() { cmp -s "$1" "$2"; }
in_stock() { [ -f "$1" ] && [ ! -f "$1.lp" ]; }
system_rw() { :; }
system_restore() { :; }
name_of() { case "$1" in *Tweaks.apk) echo com.tilepad.tweaks ;; *) echo com.tilepad ;; esac; }
dumpsys() { [ -f "$FIXTURE/pm/$2" ] || return 0; read S C < "$FIXTURE/pm/$2"; echo "  Package [$2] (41a2):"; echo "    userId=10050"; echo "    codePath=$C"; }
pm() {
    case "$1" in
        path) [ -f "$FIXTURE/pm/$2" ] && { read S C < "$FIXTURE/pm/$2"; echo "package:$C"; } ;;
        install)
            N=$(name_of "$3")
            # The OEM allowlist: any signer not on it is refused while Android is up.
            [ "$ALLOWLIST" = 1 ] && [ "$(getprop)" = 1 ] && { echo "Failure [INSTALL_PARSE_FAILED_INCONSISTENT_CERTIFICATES]"; return; }
            if [ "$N" = "$REJECT_NEW" ] && [ ! -f "$FIXTURE/pm/$N" ]; then
                echo "Failure [INSTALL_PARSE_FAILED_INCONSISTENT_CERTIFICATES]"
                return
            fi
            if [ -f "$FIXTURE/pm/$N" ]; then read S C < "$FIXTURE/pm/$N"; [ "$S" = ours ] || { echo "Failure [INSTALL_PARSE_FAILED_INCONSISTENT_CERTIFICATES]"; return; }; fi
            echo "ours $3" > "$FIXTURE/pm/$N"; echo Success ;;
        uninstall)
            echo "$2" >> "$FIXTURE/uninstalls"
            read S C < "$FIXTURE/pm/$2"
            case "$C" in /system/*|"$FIXTURE"/system/*) echo "Failure [DELETE_FAILED_INTERNAL_ERROR]"; return ;; esac
            rm -f "$FIXTURE/pm/$2" "$C"; echo Success ;;
    esac
}
install_apps
""")
        env = dict(os.environ, FIXTURE=str(self.base), HOST_PATH=os.environ["PATH"],
                   REJECT_NEW=reject_new, ALLOWLIST=allowlist)
        return subprocess.run(["sh", str(script)], env=env, capture_output=True, text=True)

    def test_the_oem_allowlist_is_passed_and_our_own_older_app_updated_not_removed(self):
        # Ours is installed but older: pm refuses any update while sys.boot_completed is 1, which
        # mustn't be taken for another build's key.
        older = self.base / "data/app/com.tilepad-1.apk"
        older.write_bytes(b"older")
        self.registered("com.tilepad", "ours", older)
        result = self.run_apps(allowlist="1")
        self.assertEqual(0, result.returncode, result.stdout + result.stderr)
        self.assertNotIn("another build", result.stdout)
        self.assertFalse((self.base / "uninstalls").exists())
        self.assertTrue((self.base / "pm/com.tilepad").read_text().startswith("ours "))
        self.assertEqual("1\n", (self.base / "booted").read_text())
        self.assertEqual("sys.boot_completed=0\nsys.boot_completed=1\n" * 2, (self.base / "props").read_text())

    def test_first_install_certificate_error_does_not_trigger_fork_removal(self):
        result = self.run_apps(reject_new="com.tilepad")
        self.assertEqual(1, result.returncode, result.stdout + result.stderr)
        self.assertIn("FAILED to install com.tilepad: Failure [INSTALL_PARSE_FAILED_INCONSISTENT_CERTIFICATES]", result.stdout)
        self.assertNotIn("another build", result.stdout)
        self.assertFalse((self.base / "uninstalls").exists())

    def test_another_build_in_data_app_is_uninstalled_and_ours_installed(self):
        fork = self.base / "data/app/com.tilepad-1.apk"
        fork.write_bytes(b"fork")
        self.registered("com.tilepad", "fork", fork)
        result = self.run_apps()
        self.assertEqual(0, result.returncode, result.stdout + result.stderr)
        self.assertIn("uninstalled the other build of com.tilepad", result.stdout)
        self.assertNotIn("TOAST", result.stdout)
        self.assertTrue((self.base / "pm/com.tilepad").read_text().startswith("ours "))
        self.assertTrue((self.base / "pm/com.tilepad.tweaks").read_text().startswith("ours "))

    def test_another_builds_system_copy_is_removed_and_a_restart_asked_for(self):
        fork = self.base / "system/app/Tilepad.apk"
        fork.write_bytes(b"fork")
        self.registered("com.tilepad", "fork", fork)
        result = self.run_apps()
        self.assertEqual(1, result.returncode, result.stdout + result.stderr)
        self.assertFalse(fork.exists())
        self.assertIn("TOAST Tilepad removed another build of Tilepad", result.stdout)
        # Tweaks isn't held up by the launcher.
        self.assertTrue((self.base / "pm/com.tilepad.tweaks").read_text().startswith("ours "))

    def test_a_system_copy_already_gone_still_asks_for_a_restart(self):
        # pm path may not list it, but Android holds it until boot.
        self.registered("com.tilepad", "fork", self.base / "system/app/Tilepad.apk")
        result = self.run_apps()
        self.assertEqual(1, result.returncode)
        self.assertIn("Restart the head unit to finish installing", result.stdout)

    def test_a_copy_only_livepatch_shows_isnt_touched_and_says_so(self):
        fork = self.base / "system/app/Tilepad.apk"
        fork.write_bytes(b"fork")
        (self.base / "system/app/Tilepad.apk.lp").write_bytes(b"")
        self.registered("com.tilepad", "fork", fork)
        result = self.run_apps()
        self.assertEqual(1, result.returncode)
        self.assertTrue(fork.exists())
        self.assertIn("TOAST Another build of Tilepad, signed by someone else, is on this car", result.stdout)

    def test_ours_already_installed_is_left_alone(self):
        self.registered("com.tilepad", "ours", self.base / "package/app/Tilepad.apk")
        self.registered("com.tilepad.tweaks", "ours", self.base / "package/app/Tweaks.apk")
        result = self.run_apps()
        self.assertEqual(0, result.returncode)
        self.assertNotIn("installed", result.stdout)

if __name__ == "__main__":
    unittest.main()
