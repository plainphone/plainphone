#!/usr/bin/env python3
# SPDX-License-Identifier: Apache-2.0
"""The Play edition's guard follows the answer to its disclosure, also across real restarts.

On a new installation it stays off without a yes, also when it is switched on in Android.

Runs on a disposable AOSP emulator with a root-capable image (docs/testing.md). On a phone set up with
the first text the guard goes off by itself, because that yes does not count for the new text. After
Not now it stays off, also after a restart and when it is switched on without a yes. After a yes it can
be switched on again and stays on.
"""
import pathlib
import re
import subprocess
import sys
import time
import xml.etree.ElementTree as ET

ROOT = pathlib.Path(__file__).resolve().parent.parent
OUTPUTS = ROOT / "android/app/build/outputs/apk"
OUT = ROOT / "android/build/play-guard-answer"
APP = "org.plainphone.app"
GUARD = f"{APP}/{APP}.light.GuardService"
STRINGS = {
    node.get("name"): (node.text or "").replace("\\'", "'").split("\\n")[0]
    for node in ET.parse(ROOT / "android/app/src/play/res/values/strings_play.xml").getroot().iter("string")
}


def adb(*args, check=True, timeout=120):
    result = subprocess.run(["adb", *args], capture_output=True, text=True, timeout=timeout)
    if check and result.returncode:
        raise SystemExit(f"adb {' '.join(args)} failed: {result.stdout}{result.stderr}")
    return result.stdout


def shell(command, **kwargs):
    return adb("shell", command, **kwargs)


def wait_until(description, probe, timeout=60):
    deadline = time.monotonic() + timeout
    while time.monotonic() < deadline:
        if probe():
            return
        time.sleep(1)
    capture("failure")
    raise SystemExit(f"Timed out: {description}\nenabled: {enabled()}\n{services()}")


def enabled():
    return "GuardService" in shell("settings get secure enabled_accessibility_services")


def services():
    return shell(f"dumpsys activity services {APP}/.light.GuardService", check=False)


def running():
    text = services()
    return "ServiceRecord{" in text and "ConnectionRecord{" in text


def enable_guard():
    shell(f"settings put secure enabled_accessibility_services {GUARD}")
    shell("settings put secure accessibility_enabled 1")


def assert_stays(description, probe, seconds=15):
    for _ in range(seconds):
        if not probe():
            capture("failure")
            raise SystemExit(f"Did not hold: {description}\nenabled: {enabled()}\n{services()}")
        time.sleep(1)


def capture(name):
    OUT.mkdir(parents=True, exist_ok=True)
    png = subprocess.run(["adb", "exec-out", "screencap", "-p"], capture_output=True, timeout=60).stdout
    (OUT / f"{name}.png").write_bytes(png)


def nodes():
    shell("uiautomator dump /data/local/tmp/ui.xml", check=False)
    text = shell("cat /data/local/tmp/ui.xml", check=False)
    try:
        return list(ET.fromstring(text).iter("node"))
    except ET.ParseError:
        return []


def find(name, scroll=True):
    """The centre of the text on screen, scrolling down to it."""
    wanted = STRINGS[name]
    for _ in range(12):
        for node in nodes():
            if node.get("text", "").startswith(wanted):
                x1, y1, x2, y2 = map(int, re.findall(r"\d+", node.get("bounds")))
                return (x1 + x2) // 2, (y1 + y2) // 2
        if scroll:
            shell("input swipe 500 1300 500 700 400")
        time.sleep(1)
    capture("failure")
    seen = [node.get("text") for node in nodes() if node.get("text")]
    raise SystemExit(f"Not on screen: {name}: {wanted!r}\nseen: {seen}")


def tap(name):
    x, y = find(name)
    shell(f"input tap {x} {y}")


def open_screen(name):
    shell(f"am start -W -f 0x10008000 -n {APP}/.light.{name}")
    time.sleep(2)


def as_root():
    # Right after a restart adb can still lose the connection, so this is asked again.
    try:
        adb("root", check=False, timeout=20)
        time.sleep(3)
        adb("wait-for-device", timeout=20)
        return shell("id -u", check=False, timeout=20).strip() == "0"
    except subprocess.TimeoutExpired:
        return False


def connect():
    adb("wait-for-device", timeout=300)
    wait_until("boot", lambda: shell("getprop sys.boot_completed", check=False).strip() == "1", 300)
    wait_until("adb as root", as_root, 120)
    shell("settings put global stay_on_while_plugged_in 7; input keyevent 224; wm dismiss-keyguard; input keyevent 82")


def boot_id():
    return shell("cat /proc/sys/kernel/random/boot_id", check=False).strip()


def restart():
    before = boot_id()
    # Settings are written with a delay; a phone in use has had the time.
    time.sleep(5)
    adb("reboot")
    wait_until("restart", lambda: boot_id() not in ("", before), 300)
    connect()
    # Granted from adb, the VPN permission does not outlive a restart.
    grant_earlier_steps()
    time.sleep(20)


def grant_earlier_steps():
    """What the parent switched on before the guard, so setup is at the guard."""
    for role in ("DIALER", "SMS"):
        shell(f"cmd role add-role-holder android.app.role.{role} {APP}")
    for op in ("GET_USAGE_STATS", "ACTIVATE_VPN"):
        shell(f"appops set {APP} {op} allow")


def step(text):
    print(f"ok: {text}", flush=True)


def main():
    connect()
    # The seeded pairing is not real, so the phone must reach no server.
    shell("cmd connectivity airplane-mode enable")
    adb("install", "-r", str(OUTPUTS / "play/debug/app-play-debug.apk"), timeout=300)
    adb("install", "-r", "-t", str(OUTPUTS / "androidTest/play/debug/app-play-debug-androidTest.apk"), timeout=300)
    # Android starts no part of a freshly installed app before it has been opened once.
    shell(f"monkey -p {APP} -c android.intent.category.LAUNCHER 1")
    time.sleep(5)
    if enabled():
        raise SystemExit("The guard is on in a new installation")
    enable_guard()
    wait_until("a new installation's guard switches itself off without a yes", lambda: not enabled() and not running())
    step("on a new installation the guard is off without a yes, also when it is switched on in Android")

    grant_earlier_steps()
    seeded = shell(f"am instrument -w -e class {APP}.distribution.PlayGuardAnswerSeed "
                   f"{APP}.test/androidx.test.runner.AndroidJUnitRunner")
    if "OK (1 test)" not in seeded:
        raise SystemExit(seeded)

    enable_guard()
    wait_until("a yes to the first text does not start the guard", lambda: not enabled() and not running())
    assert_stays("the guard is off until the new text is answered", lambda: not enabled() and not running(), 5)
    open_screen("HomeActivity")
    find("disclosure_guard_updated")
    capture("1-today-new-text")
    step("a phone in use is asked about the new text, and the guard is off until there is a yes to it")

    tap("disclosure_guard_updated_read")
    time.sleep(2)
    tap("disclosure_not_now")
    find("disclosure_guard_declined_off", scroll=False)
    capture("2-not-now")
    assert_stays("the guard is off after Not now", lambda: not enabled() and not running(), 5)
    step("after Not now the guard is off")

    restart()
    assert_stays("the guard is off after a restart", lambda: not enabled() and not running())
    open_screen("HomeActivity")
    find("disclosure_guard_off")
    capture("3-today-after-restart")
    step("the guard is still off after a restart, and Today says so")

    enable_guard()
    wait_until("the guard switches itself off without a yes", lambda: not enabled() and not running())
    step("switched on without a yes, the guard switches itself off")

    open_screen("HomeActivity")
    tap("disclosure_guard_updated_read")
    time.sleep(2)
    tap("disclosure_guard_agree")
    wait_until("Android's settings open", lambda: "com.android.settings" in "".join(
        line for line in shell("dumpsys window").splitlines() if "mCurrentFocus" in line))
    capture("4-after-yes")
    if enabled():
        raise SystemExit("The guard went on without the user switching it on in Android")
    step("a later yes opens Android's settings")

    enable_guard()
    wait_until("the guard starts after a yes", running)
    assert_stays("the guard stays on after a yes", lambda: enabled() and running())
    restart()
    wait_until("the guard starts after a restart", running)
    assert_stays("the guard is on after a restart", lambda: enabled() and running())
    open_screen("HomeActivity")
    texts = [node.get("text", "") for node in nodes()]
    if not any(texts) or any(t.startswith(STRINGS[n]) for t in texts for n in ("disclosure_guard_off", "disclosure_guard_updated")):
        raise SystemExit(f"Today still asks after a yes: {texts}")
    capture("5-today-after-yes")
    step("after the yes the guard stays on, also after a restart")


if __name__ == "__main__":
    sys.exit(main())
