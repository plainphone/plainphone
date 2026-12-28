# SPDX-License-Identifier: Apache-2.0
# Copyright 2026 The Plainphone authors
"""What the stack does with its upstreams: answers, blocks, waits and refuses a wrong certificate.

Needs the stack from dns/tests/run-stack.sh, where fake_upstream.py stands in for the real servers.
Skipped without PPDNS_TEST_UPSTREAM, its control URL.
"""

from __future__ import annotations

import json
import os
import re
import secrets
import sys
import time
import unittest
import urllib.request

sys.path.insert(0, os.path.join(os.path.dirname(__file__), ".."))

from ppdns import config, dot  # noqa: E402
from ppdns.adguard import AdGuard  # noqa: E402
from tests.fake_upstream import FALLBACK, HOSTS, MAIN, RETIRED, address_for  # noqa: E402
from tests.test_e2e import ADGUARD, DOMAIN, PORT, SERVER, api, ask, eventually, resolves  # noqa: E402

CONTROL = os.environ.get("PPDNS_TEST_UPSTREAM", "")


def fresh(prefix: str = "a") -> str:
    """A name AdGuard cannot have in its cache."""
    return f"{prefix}.{secrets.token_hex(6)}.example.net"


def state() -> dict:
    with urllib.request.urlopen(CONTROL, timeout=10) as response:
        return json.load(response)


def modes(**by_group: str) -> None:
    """modes(main="stall"): the main upstream stalls, the fallback works. Forgets the queries so far."""
    wanted = {h: by_group.get("main", "ok") for h in MAIN} | {h: by_group.get("fallback", "ok") for h in FALLBACK}
    set_modes(wanted)


def set_modes(wanted: dict[str, str]) -> None:
    request = urllib.request.Request(CONTROL, data=json.dumps(wanted).encode(), method="PUT")
    urllib.request.urlopen(request, timeout=10).close()


def asked(name: str) -> set[str]:
    """The upstreams that were asked about the name."""
    return {q["host"] for q in state()["queries"] if q["name"] == name}


@unittest.skipUnless(CONTROL, "set PPDNS_TEST_UPSTREAM to run against the local stack")
class UpstreamTest(unittest.TestCase):
    @classmethod
    def setUpClass(cls):
        cls.phone = api("POST", "/v1/clients", {"profile": "self"})[1]["client_id"]

    @classmethod
    def tearDownClass(cls):
        modes()
        api("DELETE", f"/v1/clients/{cls.phone}")

    def setUp(self):
        modes()

    def _patient(self, name: str) -> dot.Answer | None:
        """One query with time for every upstream to run into its timeout. None: no answer at all."""
        try:
            return dot.query(name, server=SERVER, port=PORT, tls_name=f"{self.phone}.{DOMAIN}", verify=False, timeout=90)
        except (TimeoutError, ConnectionError, OSError):
            return None

    def test_a_normal_answer_comes_from_a_main_upstream(self):
        for _ in range(6):
            name = fresh()
            self.assertEqual(ask(self.phone, name).a, [address_for(name)])
            self.assertTrue(asked(name) and asked(name) <= set(MAIN), asked(name))

    def test_a_name_that_does_not_exist_stays_that_way(self):
        self.assertEqual(ask(self.phone, fresh("nxdomain")).rcode, "NXDOMAIN")

    def test_a_blocked_name_never_reaches_an_upstream(self):
        name = f"{secrets.token_hex(6)}.googlesyndication.com"
        self.assertTrue(ask(self.phone, name).blocked)
        self.assertEqual(asked(name), set())

    @unittest.skipUnless(ADGUARD, "requires admin access to the disposable test stack")
    def test_an_old_install_has_lost_its_closed_upstream(self):
        """run-stack.sh starts it with Mullvad in the config, as an install from before November 2026."""
        admin = AdGuard(ADGUARD, "admin", os.environ["PPDNS_ADGUARD_PASSWORD"])
        current = admin.dns_config()
        self.assertEqual(current["upstream_dns"], [f"https://{host}/dns-query" for host in MAIN])
        self.assertEqual(current["fallback_dns"], [f"https://{host}/dns-query" for host in FALLBACK])
        self.assertEqual(current["upstream_mode"], "load_balance")
        self.assertEqual(current["upstream_timeout"], config.UPSTREAM_TIMEOUT)
        for _ in range(10):
            started = time.monotonic()
            self.assertTrue(resolves(ask(self.phone, fresh())))
            self.assertLess(time.monotonic() - started, 5)
        self.assertEqual([q for q in state()["queries"] if q["host"] in RETIRED], [])

    def test_health_says_that_an_old_install_is_up_to_date(self):
        """What someone without access to AdGuard Home sees. run-stack.sh switches the periodic self-test off."""
        self.assertEqual(api("GET", "/healthz"), (200, {
            "adguard": True, "config_version": config.CONFIG_VERSION, "upstreams_expected": True, "selftest": None}))

    def test_the_fallback_answers_when_the_main_upstream_is_silent(self):
        modes(main="stall")
        name = fresh()
        started = time.monotonic()
        answer = self._patient(name)
        waited = time.monotonic() - started
        print(f"answered after {waited:.1f} s ... ", end="", file=sys.stderr, flush=True)
        self.assertTrue(answer is not None and resolves(answer), answer)
        self.assertLess(waited, 10, "the fallback came too late")
        self.assertIn(FALLBACK[0], asked(name))

    def test_without_any_upstream_there_is_no_made_up_answer(self):
        modes(main="stall", fallback="stall")
        name = fresh()
        answer = self._patient(name)
        self.assertFalse(answer is not None and resolves(answer), answer)
        self.assertEqual(asked(name), set(HOSTS))
        modes()
        self.assertTrue(eventually(lambda: resolves(ask(self.phone, fresh())), 60))

    def test_an_upstream_with_a_wrong_certificate_is_not_asked(self):
        modes(main="badcert", fallback="badcert")
        name = fresh()
        answer = self._patient(name)
        self.assertFalse(answer is not None and resolves(answer), answer)
        seen = state()
        self.assertEqual(seen["queries"], [], "a query was sent in spite of the certificate")
        self.assertEqual(set(seen["refused"]), set(HOSTS))
        modes()
        self.assertTrue(eventually(lambda: resolves(ask(self.phone, fresh())), 60))


class ConfigTest(unittest.TestCase):
    def test_the_stand_in_covers_every_upstream_in_the_config(self):
        """A new upstream without a stand-in would quietly be asked over the internet."""
        env = {"PPDNS_DOMAIN": "dns.test", "PPDNS_ADGUARD_PASSWORD": "x", "PPDNS_API_TOKEN": "x",
               "PPDNS_ADGUARD_PASSWORD_HASH": "$2y$10$x"}
        text = config.render_adguard_yaml(config.Settings.from_env(env))
        servers = text.split("  upstream_dns:\n", 1)[1].split("  upstream_mode:", 1)[0]
        self.assertIn(f"\n  upstream_timeout: {config.UPSTREAM_TIMEOUT}s\n", text)
        self.assertEqual(re.findall(r"- (\w+://\S+)", servers), [f"https://{host}/dns-query" for host in HOSTS])


if __name__ == "__main__":
    unittest.main()
