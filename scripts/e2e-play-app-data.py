#!/usr/bin/env python3
# SPDX-License-Identifier: Apache-2.0
"""What the Play edition sends about apps and minutes, measured on the wire for every answer.

Runs on a disposable AOSP emulator with a root-capable image (docs/testing.md). The phone is paired, on
paper, with a server in this script, which writes down every request. Without a yes to the question
about the list of apps and the minutes none of them may hold either: after pairing without an answer,
after Not now, after a yes was taken back, after a restart and on a phone updated from 0.1.22. A yes
sends both, which also proves that the measurement would see them. Asking for more time names an app, so
the same is measured for that: on the stop screen, from what is saved on the phone and after a restart.
"""
import http.server
import importlib
import json
import sys
import threading
import time
import xml.etree.ElementTree as ET

guard = importlib.import_module("e2e-play-guard-answer")

shell, adb, step, find, tap = guard.shell, guard.adb, guard.step, guard.find, guard.tap
APP, PORT = guard.APP, 8099
SHARING = ".safety.SharingActivity"
# The stop screen's own words are the same in both editions.
guard.STRINGS.update((n.get("name"), n.text) for n in ET.parse(
    guard.ROOT / "android/app/src/main/res/values/strings_more_time.xml").getroot().iter("string"))
requests = []
MADE_UP, MORE_TIME = "org.example.madeup", "/device/more-time-requests"

RULES = {
    "phoneId": "7f1c2b9e-0000-4000-8000-000000000001", "profile": "child", "mode": "light", "timezone": "Europe/Copenhagen",
    "apps": {"allowed": [], "hidden": []}, "contacts": [], "schedules": [],
    "dns": {"host": "abcdefghijklmnopqrst.dns.plainphone.org", "ready": False, "blockedCategories": []},
    "location": {"enabled": False, "intervalMinutes": 5, "requestedAt": None},
    # Without a time limit the phone has no minutes to send.
    "timeLimits": {"total": {"minutes": 600}, "apps": [{"packageName": "org.example.madeup", "minutes": 0}], "bonuses": []},
    "pendingChanges": [], "pollSeconds": 60,
}


def made_up_answer(ask):
    now = time.gmtime()
    return {"id": "8b0c7c1e-0000-4000-8000-000000000001", "packageName": ask["packageName"], "reason": ask.get("reason"),
            "day": time.strftime("%Y-%m-%d", now), "status": "pending", "createdAt": time.strftime("%Y-%m-%dT%H:%M:%SZ", now)}


class Server(http.server.BaseHTTPRequestHandler):
    protocol_version = "HTTP/1.1"

    def answer(self):
        body = self.rfile.read(int(self.headers.get("Content-Length") or 0)).decode()
        path = self.path.split("?")[0].removeprefix("/api")
        requests.append((self.command, path, body))
        payload = json.dumps(RULES).encode() if path == "/device/rules" else b""
        if path == MORE_TIME and self.command == "POST":
            payload = json.dumps(made_up_answer(json.loads(body))).encode()
        # The long poll for "Update now" would otherwise be asked again at once.
        if path == "/device/update-request":
            time.sleep(20)
        self.send_response(200 if payload else 204)
        if payload:
            self.send_header("Content-Type", "application/json")
            self.send_header("ETag", '"made-up"')
            self.send_header("Content-Length", str(len(payload)))
        self.end_headers()
        self.wfile.write(payload)

    do_GET = do_POST = do_PUT = do_DELETE = answer

    def log_message(self, *args):
        pass


def connect():
    guard.connect()
    adb("reverse", f"tcp:{PORT}", f"tcp:{PORT}")


def seed(name):
    out = shell(f"am instrument -w -e class {APP}.distribution.PlayAppDataSeed#{name} "
                f"{APP}.test/androidx.test.runner.AndroidJUnitRunner")
    if "OK (1 test)" not in out:
        raise SystemExit(out)


def purchase_icon():
    """Plainphone's icon during a purchase, in Android's real tasks (PurchaseReturnFlow)."""
    out = shell(f"am instrument -w -e class {APP}.billing.PurchaseReturnFlow {APP}.test/androidx.test.runner.AndroidJUnitRunner",
                timeout=400)
    if "OK (1 test)" not in out:
        guard.capture("purchase-icon-failure")
        raise SystemExit(out)
    step("the icon returns to a purchase sheet in front, and opens Home in every other case")


def open_screen(name, extra=""):
    shell(f"am start -W -f 0x10008000 -n {APP}/{name} {extra}")
    time.sleep(2)


def wait_for(what, start, probe, timeout=180):
    deadline = time.monotonic() + timeout
    while time.monotonic() < deadline:
        if any(probe(*r) for r in requests[start:]):
            return
        time.sleep(1)
    guard.capture("app-data-failure")
    raise SystemExit(f"Never received: {what}. Received: {[(m, p) for m, p, _ in requests[start:]]}")


def is_status(shared):
    return lambda m, p, b: p == "/device/status" and json.loads(b).get("appDataShared") is shared


quiet = []


def nothing_shared(what, start, seconds=25):
    """A sync has run since [start] and said that nothing is shared; whatever else was sent holds no app data."""
    wait_for(f"{what}: the rules request of a sync", start, lambda m, p, b: p == "/device/rules")
    wait_for(f"{what}: a status saying nothing is shared", start, is_status(False))
    time.sleep(seconds)
    window = requests[start:]
    bad = [(m, p) for m, p, b in window if p == "/device/apps" or "timeUsed" in b or MADE_UP in b]
    if bad:
        raise SystemExit(f"Sent without a yes ({what}): {bad}")
    quiet.extend(window)
    step(f"{what}: {len(window)} requests, none with the list of apps or minutes")


def shared(what, start):
    wait_for(f"{what}: the list of apps", start, lambda m, p, b: p == "/device/apps" and json.loads(b)["apps"])
    wait_for(f"{what}: the minutes", start, lambda m, p, b: is_status(True)(m, p, b) and "timeUsed" in json.loads(b))
    step(f"{what}: the list of apps and the minutes arrive")


def asked(start):
    return [json.loads(b) for m, p, b in requests[start:] if p == MORE_TIME and m == "POST"]


def stop_screen():
    open_screen(".light.BlockedActivity", f"--es package {MADE_UP} --es reason TIME_USED_UP")


def more_time_without_a_yes():
    """Not now for app data. An ask that waits, and the stop screen, name no app before a yes to that ask."""
    start = len(requests)
    seed("askWaiting")
    nothing_shared("an ask from before the question, waiting on the phone", sync_with_news())
    if asked(start):
        raise SystemExit(f"A waiting ask was sent without a yes: {asked(start)}")
    start = len(requests)
    stop_screen()
    tap("more_time_ask")
    find("app_data_more_time_body")
    guard.capture("app-data-5-more-time")
    tap("disclosure_not_now")
    find("more_time_ask")
    nothing_shared("the stop screen, read and answered Not now", sync_with_news())
    if asked(start):
        raise SystemExit(f"Asked without a yes: {asked(start)}")

    # Agreed without a connection: it waits, and the app's own background work sends it after a restart.
    shell("cmd connectivity airplane-mode enable")
    adb("reverse", "--remove", f"tcp:{PORT}")
    # A connection that is already open outlives both. Not force-stop, which also cancels background work.
    shell(f"kill $(pidof {APP})", check=False)
    time.sleep(3)
    start = len(requests)
    stop_screen()
    tap("more_time_ask")
    tap("app_data_more_time_agree")
    find("more_time_saved_title")
    guard.capture("app-data-6-more-time-saved")
    if asked(start):
        raise SystemExit("Sent without a connection")
    shell("cmd connectivity airplane-mode disable")
    restart()
    sync_with_news()
    wait_for("the ask the child agreed to", start, lambda m, p, b: p == MORE_TIME and m == "POST" and MADE_UP in b)
    time.sleep(25)
    asks = asked(start)
    if [sorted(a) for a in asks] != [["packageName"]] or asks[0]["packageName"] != MADE_UP:
        raise SystemExit(f"Not exactly the one ask the child agreed to: {asks}")
    others = [(m, p) for m, p, b in requests[start:] if p == "/device/apps" or "timeUsed" in b or (MADE_UP in b and p != MORE_TIME)]
    if others:
        raise SystemExit(f"The yes to one ask sent more than that ask: {others}")
    step("a yes to one ask sends that app's name once, after a restart, and nothing else about apps or minutes")


def sync_with_news():
    """The app's own background work, started by opening it, with changed apps and a status due."""
    seed("somethingToReport")
    start = len(requests)
    open_screen(".light.HomeActivity")
    shell("input keyevent 223; sleep 1; input keyevent 224; wm dismiss-keyguard; input keyevent 82")
    return start


def restart():
    guard.restart()
    adb("reverse", f"tcp:{PORT}", f"tcp:{PORT}")


def main():
    server = http.server.ThreadingHTTPServer(("127.0.0.1", PORT), Server)
    threading.Thread(target=server.serve_forever, daemon=True).start()
    connect()
    shell("cmd connectivity airplane-mode disable")
    adb("install", "-r", str(guard.OUTPUTS / "play/debug/app-play-debug.apk"), timeout=300)
    adb("install", "-r", "-t", str(guard.OUTPUTS / "androidTest/play/debug/app-play-debug-androidTest.apk"), timeout=300)
    shell(f"pm clear {APP}")

    # A new installation: asked before pairing.
    guard.grant_earlier_steps()
    seed("newPhone")
    open_screen(".light.LightSetupActivity")
    find("app_data_title", scroll=False)
    guard.capture("app-data-1-setup")
    if requests:
        raise SystemExit(f"Sent before pairing: {[(m, p) for m, p, _ in requests]}")
    step("a new phone is asked before it is paired, and has sent nothing")

    start = len(requests)
    seed("pair")
    nothing_shared("paired without an answer", start)

    start = len(requests)
    open_screen(".light.LightSetupActivity")
    tap("disclosure_not_now")
    seed("finishSetup")
    nothing_shared("Not now during setup", sync_with_news())
    if any(p == "/device/apps" for _, p, _ in requests[start:]):
        raise SystemExit("The list of apps was sent around the answer")

    start = len(requests)
    open_screen(SHARING)
    tap("app_data_read")
    time.sleep(1)
    tap("app_data_agree")
    shared("a later yes, sent by the app's own background work", start)
    find("app_data_on")
    guard.capture("app-data-2-on")

    # A sync that was already on its way when the answer changed is not what is measured.
    time.sleep(15)
    x, y = find("app_data_stop")
    start = len(requests)
    shell(f"input tap {x} {y}")
    find("app_data_off")
    guard.capture("app-data-3-off")
    nothing_shared("taken back", start)
    nothing_shared("taken back, with changed apps to report", sync_with_news())

    restart()
    nothing_shared("after a restart", sync_with_news())

    start = len(requests)
    open_screen(SHARING)
    tap("app_data_read")
    time.sleep(1)
    tap("app_data_agree")
    shared("a yes after a restart", start)
    restart()
    shared("still yes after another restart", sync_with_news())

    # Not now, and then asking for more time for one app.
    open_screen(SHARING)
    tap("app_data_stop")
    find("app_data_off")
    time.sleep(15)
    more_time_without_a_yes()

    # Updated from 0.1.22: paired, complete, a yes to the first guard text and no question answered.
    shell(f"pm clear {APP}")
    guard.grant_earlier_steps()
    seed("phoneInUse")
    nothing_shared("updated, not answered", sync_with_news())
    open_screen(".light.HomeActivity")
    find("app_data_notice")
    guard.capture("app-data-4-today-after-update")
    start = len(requests)
    tap("app_data_read")
    time.sleep(1)
    tap("app_data_agree")
    shared("updated, then yes", start)

    # Nothing sent without a yes named any app the phone reported after one.
    names = {a["packageName"] for _, p, b in requests if p == "/device/apps" for a in json.loads(b)["apps"]}
    leaks = [(m, p, n) for m, p, b in quiet for n in names if n != APP and n in b]
    if leaks:
        raise SystemExit(f"An app was named without a yes: {leaks}")
    purchase_icon()
    step(f"none of {len(quiet)} requests without a yes names any of the {len(names)} apps")
    (guard.OUT / "requests.json").write_text(json.dumps([(m, p) for m, p, _ in requests], indent=1))


if __name__ == "__main__":
    sys.exit(main())
