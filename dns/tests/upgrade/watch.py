# SPDX-License-Identifier: Apache-2.0
"""Asks the running DNS the same three questions as a child's phone, about twice a second, until told to stop.

    watch.py <client id> <DoT port> <stop file>
Prints how long it was away and whether a blocked name ever got an address.
"""
import os
import sys
import time

from ppdns import dot

client, port, stop = sys.argv[1], int(sys.argv[2]), sys.argv[3]
QUESTIONS = (("nordvpn.com", True), ("bet365.com", True), ("example.net", False))
asked = failed = opened = longest = 0
down_since = None
while not os.path.exists(stop):
    ok = True
    for name, blocked in QUESTIONS:
        asked += 1
        try:
            answer = dot.query(name, server="127.0.0.1", port=port, tls_name=f"{client}.dns.test", qtype=dot.TYPE_A, verify=False)
            if blocked and not answer.blocked:
                opened += 1
        except (OSError, ValueError):
            failed += 1
            ok = False
    now = time.monotonic()
    if ok:
        if down_since is not None:
            longest = max(longest, now - down_since)
        down_since = None
    elif down_since is None:
        down_since = now
    time.sleep(0.4)
if down_since is not None:
    longest = max(longest, time.monotonic() - down_since)
print(f"WATCH asked={asked} failed={failed} blocked-name-answered={opened} longest-gap={longest:.1f}s", flush=True)
