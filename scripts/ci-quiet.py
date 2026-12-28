#!/usr/bin/env python3
# SPDX-License-Identifier: Apache-2.0
# Copyright 2026 The Plainphone authors
"""Run an emulator check in CI and show of its output only which steps passed, and whether it failed.

    python3 scripts/ci-quiet.py python3 scripts/e2e-android-emulator.py

Anyone can read the job log of a public repository, and an emulator's output says a lot about a phone.
So this lets the check's own `ok: ...` lines through and nothing else. Run the check without it, on an
emulator of your own, for the details (docs/testing.md).
"""
import re
import subprocess
import sys

PASSED = re.compile(r"ok: [A-Za-z0-9 ,.:'-]{1,160}")


def main(command):
    name = next((part.rsplit("/", 1)[-1] for part in command if part.endswith(".py")), "the check")
    try:
        process = subprocess.Popen(command, stdin=subprocess.DEVNULL, stdout=subprocess.PIPE, stderr=subprocess.STDOUT)
    except OSError:
        print(f"{name}: could not start", flush=True)
        return 1
    with process:
        for raw in process.stdout:
            line = raw.decode("utf-8", errors="replace").rstrip("\r\n")
            if PASSED.fullmatch(line):
                print(line, flush=True)
    if process.returncode == 0:
        print(f"{name}: passed", flush=True)
        return 0
    print(f"{name}: failed after the steps above. Run it on an emulator of your own for the details.", flush=True)
    return 1


if __name__ == "__main__":
    sys.exit(main(sys.argv[1:]))
