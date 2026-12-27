# SPDX-License-Identifier: Apache-2.0
# Copyright 2026 The Plainphone authors
"""Ask each real upstream in ppdns/config.py for example.com over DNS-over-HTTPS.

The stack test uses a local stand-in, so this is what notices when a provider moves, closes or changes
its service. Run once a day by .github/workflows/dns-upstreams.yml; it blocks nothing. Needs curl.
"""

from __future__ import annotations

import base64
import os
import re
import subprocess
import sys

sys.path.insert(0, os.path.join(os.path.dirname(__file__), ".."))

from ppdns import config, dot  # noqa: E402


def check(url: str) -> str | None:
    """None when it answers, else what went wrong."""
    query = base64.urlsafe_b64encode(dot.encode_query("example.com", dot.TYPE_A, 0)).rstrip(b"=").decode()
    done = subprocess.run(
        ["curl", "--silent", "--show-error", "--fail", "--http2", "--max-time", "15", "--retry", "4", "--retry-delay", "20",
         "--retry-all-errors", "--header", "Accept: application/dns-message", f"{url}?dns={query}"],
        capture_output=True, check=False,
    )
    if done.returncode:
        return done.stderr.decode("utf-8", "replace").strip().splitlines()[-1]
    try:
        answer = dot.decode_response(done.stdout)
    except (ValueError, IndexError, OSError) as exc:
        return f"not a DNS answer: {exc!r}"
    return None if answer.rcode == "NOERROR" and answer.a and not answer.blocked else f"unexpected answer: {answer}"


def main() -> int:
    env = {"PPDNS_DOMAIN": "dns.test", "PPDNS_ADGUARD_PASSWORD": "x", "PPDNS_API_TOKEN": "x",
           "PPDNS_ADGUARD_PASSWORD_HASH": "$2y$10$x"}
    text = config.render_adguard_yaml(config.Settings.from_env(env))
    urls = re.findall(r"- (https://\S+/dns-query)$", text, re.MULTILINE)
    problems = {url: check(url) for url in urls}
    for url, problem in problems.items():
        print(f"{url}: {problem or 'ok'}")
    return 1 if not urls or any(problems.values()) else 0


if __name__ == "__main__":
    sys.exit(main())
