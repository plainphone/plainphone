# SPDX-License-Identifier: Apache-2.0
"""Turn one blocklist off or on through AdGuard's admin API, from another machine. Prints no phones and no secrets.

    list_switch.py <env file> <the list's name in AdGuard> on|off
The env file needs PPDNS_ADMIN_BIND, PPDNS_ADGUARD_USER and PPDNS_ADGUARD_PASSWORD, and may have PPDNS_ADMIN_PORT.
"""
import base64
import json
import pathlib
import sys
import urllib.request

path, name, state = sys.argv[1:4]
if state not in ("on", "off"):
    sys.exit("use on or off")
env = {}
for line in pathlib.Path(path).read_text().splitlines():
    key, _, value = line.partition("=")
    if key in ("PPDNS_ADMIN_BIND", "PPDNS_ADMIN_PORT", "PPDNS_ADGUARD_USER", "PPDNS_ADGUARD_PASSWORD"):
        env[key] = value.strip().strip("'\"")
AUTH = "Basic " + base64.b64encode(f"{env['PPDNS_ADGUARD_USER']}:{env['PPDNS_ADGUARD_PASSWORD']}".encode()).decode()


def call(where, body=None):
    request = urllib.request.Request(
        f"http://{env['PPDNS_ADMIN_BIND']}:{env.get('PPDNS_ADMIN_PORT', '3000')}/control/filtering/{where}",
        data=None if body is None else json.dumps(body).encode(),
        headers={"Authorization": AUTH, "Content-Type": "application/json"},
    )
    try:
        with urllib.request.urlopen(request, timeout=120) as answer:
            return answer.read()
    except OSError as exc:
        sys.exit(f"STOP: {where}: {type(exc).__name__} {getattr(exc, 'code', '')}")


def found():
    return [f for f in json.loads(call("status")).get("filters") or [] if f["name"] == name]


hits = found()
if not hits:
    sys.exit("STOP: no list has that name")
for f in hits:  # the same list can be there twice, from an old and a new address
    call("set_url", {"url": f["url"], "whitelist": False, "data": {"name": name, "url": f["url"], "enabled": state == "on"}})
wrong = [f for f in found() if f["enabled"] != (state == "on")]
print(f"{name}: {state}, {len(hits)} changed" if not wrong else f"FAILED: {name} did not change")
sys.exit(1 if wrong else 0)
