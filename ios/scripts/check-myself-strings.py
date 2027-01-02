#!/usr/bin/env python3
# SPDX-License-Identifier: Apache-2.0
"""Check all literal lookups and all six translations, including extension code."""
import json
import re
from pathlib import Path

root = Path(__file__).resolve().parents[1] / "Myself"
strings = json.loads((root / "Shared/Localizable.xcstrings").read_text())["strings"]
keys = set()
for path in root.glob("*/*.swift"):
    keys.update(re.findall(r'words\("([^"]+)"', path.read_text()))

if keys != strings.keys():
    raise SystemExit(f"Catalog and source differ: {keys ^ strings.keys()}")

for key, item in strings.items():
    translations = item["localizations"]
    base = translations["en"]["stringUnit"]["value"]
    for language in ("en", "da", "sv", "nb", "de", "fr"):
        unit = translations[language]["stringUnit"]
        value = unit["value"]
        if not value.strip() or unit["state"] != "translated":
            raise SystemExit(f"Missing translation for {key} in {language}")
        pattern = r"%(?:ld|d|@|.)"
        if re.findall(pattern, value) != re.findall(pattern, base):
            raise SystemExit(f"Placeholder mismatch for {key} in {language}")

print(f"Verified {len(keys)} strings in six languages")
