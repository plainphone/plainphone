# SPDX-License-Identifier: Apache-2.0
"""Which HaGeZi lists AdGuard has, from where, and how many rules. Read-only. Run inside the api container.

    python - new     all four from gitlab.com with rules, none left from GitHub
    python - both    as new, but the old addresses may still be there
    python - old     all four from the old address, with rules
"""
import hashlib
import os
import sys

sys.path.insert(0, "/app")
from ppdns import config, lists
from ppdns.adguard import AdGuard

want = sys.argv[1]
base = {"old": "https://raw.githubusercontent.com/hagezi/dns-blocklists/main/adblock"}.get(want, "https://gitlab.com/hagezi/mirror/-/raw/main/dns-blocklists/adblock")
s = config.Settings.from_env()
filters = {f.get("url"): f for f in AdGuard(s.adguard_url, s.adguard_user, s.adguard_password).filters()}
bad = []
for source in (x for x in lists.SOURCES if x.key.startswith("hagezi-")):
    url = f"{base}/{source.url.rsplit('/', 1)[1]}"
    loaded = filters.get(url if source.tag is None else lists.local_path(s.lists_dir, source)) or {}
    rules = loaded.get("rules_count") or 0
    ok = rules > 100 and loaded.get("enabled")
    if source.tag is not None:
        with open(lists.local_path(s.lists_dir, source), encoding="utf-8") as fh:
            fh.readline()
            ok = ok and hashlib.sha256(url.encode()).hexdigest() in fh.readline()
    print(f"{source.key}: {rules} rules, from {base.split('/')[2] if ok else 'SOMEWHERE ELSE OR EMPTY'}")
    if not ok:
        bad.append(source.key)
left = sum(1 for url in filters if url and url.startswith("https://raw.githubusercontent.com/hagezi/"))
print(f"lists left on the old address: {left}")
total = AdGuard(s.adguard_url, s.adguard_user, s.adguard_password).filters()
empty = [f.get("name") for f in total if not f.get("rules_count")]
print(f"lists: {len(total)}, empty: {len(empty)}, addresses there twice: {len(total) - len(filters)}")
if empty or len(total) != len(filters):
    bad.append("empty or double lists")
if len(sys.argv) > 2 and len(total) != int(sys.argv[2]):
    bad.append(f"not {sys.argv[2]} lists")
if want == "new" and left:
    bad.append("old addresses")
print("CHECK", want, "FAILED: " + ", ".join(bad) if bad else "OK")
sys.exit(1 if bad else 0)
