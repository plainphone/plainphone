# SPDX-License-Identifier: Apache-2.0
# Copyright 2026 The Plainphone authors
"""python3 -m unittest scripts/test_ci_quiet.py"""
import re
import subprocess
import sys
import tempfile
import unittest
from pathlib import Path

import yaml

ROOT = Path(__file__).resolve().parents[1]
MADE_UP = "MADE-UP-DETAIL"


class QuietTest(unittest.TestCase):
    def run_check(self, body):
        with tempfile.TemporaryDirectory() as temp:
            check = Path(temp) / "made-up-check.py"
            check.write_text(body, encoding="utf-8")
            return subprocess.run([sys.executable, str(ROOT / "scripts/ci-quiet.py"), sys.executable, str(check)],
                                  capture_output=True, text=True, timeout=60)

    def test_a_passed_check_shows_its_steps(self):
        done = self.run_check(f"print('ok: first step'); print('{MADE_UP}'); print('ok: 5 requests, none with a name')")
        self.assertEqual(done.returncode, 0)
        self.assertEqual(done.stdout.splitlines(),
                         ["ok: first step", "ok: 5 requests, none with a name", "made-up-check.py: passed"])
        self.assertEqual(done.stderr, "")

    def test_a_failure_shows_only_that_it_failed(self):
        failures = {
            "an exception": f"raise RuntimeError('{MADE_UP}')",
            "an exit message": f"raise SystemExit('{MADE_UP}')",
            "error output": f"import sys; print('{MADE_UP}', file=sys.stderr); sys.exit(3)",
            "a child's output": f"import subprocess, sys; subprocess.run(['echo', '{MADE_UP}']); sys.exit(1)",
            "a thread": f"import sys, threading\ndef f(): raise ValueError('{MADE_UP}')\n"
                        "t = threading.Thread(target=f); t.start(); t.join(); sys.exit(1)",
            "not text": f"import sys; sys.stdout.buffer.write(b'\\xff\\xfe{MADE_UP}\\n'); sys.exit(1)",
            "killed": f"import os, signal; print('{MADE_UP}', flush=True); os.kill(os.getpid(), signal.SIGKILL)",
            "a step cut into": f"import sys; print('ok: half {{{MADE_UP}}} []'); sys.exit(1)",
            "a runner command": f"import sys; print('::error::{MADE_UP}'); sys.exit(1)",
        }
        for name, body in failures.items():
            with self.subTest(name):
                done = self.run_check("print('ok: first step', flush=True)\n" + body)
                self.assertEqual(done.returncode, 1)
                self.assertNotIn(MADE_UP, done.stdout + done.stderr)
                self.assertEqual(done.stderr, "")
                lines = done.stdout.splitlines()
                self.assertEqual(lines[0], "ok: first step")
                self.assertEqual(len(lines), 2)
                self.assertTrue(lines[1].startswith("made-up-check.py: failed"), lines)

    def test_a_check_that_cannot_start_fails(self):
        done = subprocess.run([sys.executable, str(ROOT / "scripts/ci-quiet.py"), "/no/such/check.py"],
                              capture_output=True, text=True, timeout=60)
        self.assertEqual((done.returncode, done.stdout, done.stderr), (1, "check.py: could not start\n", ""))


class WorkflowTest(unittest.TestCase):
    """Every emulator check in ci.yml goes through ci-quiet.py, and a failed one uploads nothing."""

    def setUp(self):
        self.jobs = yaml.safe_load((ROOT / ".github/workflows/ci.yml").read_text(encoding="utf-8"))["jobs"]

    def test_emulator_checks_run_quietly(self):
        found = 0
        for name in ("android-e2e", "play-guard-answer"):
            for step in self.jobs[name]["steps"]:
                for line in str(step.get("with", {}).get("script", "")).splitlines():
                    if line.strip():
                        found += 1
                        self.assertRegex(line, r"^python3 scripts/ci-quiet\.py python3 scripts/e2e-[a-z-]+\.py$")
        self.assertEqual(found, 3)

    def test_a_failed_emulator_check_uploads_nothing(self):
        for name in ("android-e2e", "play-guard-answer"):
            for step in self.jobs[name]["steps"]:
                if step.get("uses", "").startswith("actions/upload-artifact@"):
                    self.assertEqual(step.get("if", "success()"), "success()", f"{name}: {step}")

    def test_steps_fit_the_filter(self):
        passed = re.compile(r"ok: [A-Za-z0-9 ,.:'-]{1,160}")
        for script in ("e2e-play-guard-answer.py", "e2e-play-app-data.py"):
            source = (ROOT / "scripts" / script).read_text(encoding="utf-8")
            steps = re.findall(r"\bstep\(f?\"([^\"]*)\"\)", source)
            self.assertTrue(steps, script)
            for text in steps:
                self.assertTrue(passed.fullmatch("ok: " + re.sub(r"\{[^}]*\}", "5", text)), f"{script}: {text}")


if __name__ == "__main__":
    unittest.main()
