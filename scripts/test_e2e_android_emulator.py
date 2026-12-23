# SPDX-License-Identifier: Apache-2.0
# Copyright 2026 The Plainphone authors
"""Checks the emulator harness's serial-console and device console-command protocols without an emulator."""
from http.server import BaseHTTPRequestHandler, HTTPServer
import importlib.util
import json
import re
import socket
import subprocess
import tempfile
import threading
import time
import unittest
from pathlib import Path
from unittest import mock

import yaml

spec = importlib.util.spec_from_file_location("harness", Path(__file__).with_name("e2e-android-emulator.py"))
harness = importlib.util.module_from_spec(spec)
spec.loader.exec_module(harness)

# What adb's server writes when it mistakes a socket for an emulator (run 45001557220).
ADB_CNXN = b"CNXN\x00\x00\x00\x01\x00\x10\x00\x00host::features=shell_v2,cmd,fixed_push_mkdir,apex,abb\n"

# What the kernel wrote to the console when Android killed the app after its flow (run 45008421127).
KERNEL_BURST = (b"[  108.987655] binder_debug: 1 callbacks suppressed\r\n"
                b"[  108.987659] binder: undelivered TRANSACTION_COMPLETE\r\n")

# `am instrument -r` as AndroidJUnitRunner prints it.
TEST_STARTED = """INSTRUMENTATION_STATUS: class=org.plainphone.app.e2e.DeviceOwnerFlow
INSTRUMENTATION_STATUS: current=1
INSTRUMENTATION_STATUS: id=AndroidJUnitRunner
INSTRUMENTATION_STATUS: numtests=1
INSTRUMENTATION_STATUS: stream=
org.plainphone.app.e2e.DeviceOwnerFlow:
INSTRUMENTATION_STATUS: test=enrollApplyRulesAndSendSos
INSTRUMENTATION_STATUS_CODE: 1
"""
PASSED_RUN = TEST_STARTED + """INSTRUMENTATION_STATUS: class=org.plainphone.app.e2e.DeviceOwnerFlow
INSTRUMENTATION_STATUS: current=1
INSTRUMENTATION_STATUS: id=AndroidJUnitRunner
INSTRUMENTATION_STATUS: numtests=1
INSTRUMENTATION_STATUS: stream=.
INSTRUMENTATION_STATUS: test=enrollApplyRulesAndSendSos
INSTRUMENTATION_STATUS_CODE: 0
INSTRUMENTATION_RESULT: stream=

Time: 182.4

OK (1 test)


INSTRUMENTATION_CODE: -1
"""
FAILED_RUN = TEST_STARTED + """INSTRUMENTATION_STATUS: class=org.plainphone.app.e2e.DeviceOwnerFlow
INSTRUMENTATION_STATUS: current=1
INSTRUMENTATION_STATUS: id=AndroidJUnitRunner
INSTRUMENTATION_STATUS: numtests=1
INSTRUMENTATION_STATUS: stack=java.lang.AssertionError: revoked app must be hidden again
\tat org.junit.Assert.fail(Assert.java:89)
\tat org.plainphone.app.e2e.DeviceOwnerFlow.enrollApplyRulesAndSendSos(EmulatorFlows.kt:452)

INSTRUMENTATION_STATUS: stream=
Error in enrollApplyRulesAndSendSos(org.plainphone.app.e2e.DeviceOwnerFlow):
java.lang.AssertionError: revoked app must be hidden again

INSTRUMENTATION_STATUS: test=enrollApplyRulesAndSendSos
INSTRUMENTATION_STATUS_CODE: -2
INSTRUMENTATION_RESULT: stream=

Time: 97.1
There was 1 failure:

FAILURES!!!
Tests run: 1,  Failures: 1


INSTRUMENTATION_CODE: -1
"""
# The process running the test went away: the run's last status is the test's start (issue 237).
STARTED_ONLY_RUN = TEST_STARTED + """INSTRUMENTATION_RESULT: shortMsg=Process crashed.
INSTRUMENTATION_CODE: 0
"""


class FakeConsole:
    """The guest end of the serial socket: echoes input like a TTY and answers with `reply`."""

    def __init__(self, reply, ignore=0):
        self.harness, self.guest = socket.socketpair()
        self.reply = reply
        self.ignore = ignore
        self.commands = []
        self.thread = threading.Thread(target=self.serve, daemon=True)
        self.thread.start()

    def serve(self):
        with self.guest, self.guest.makefile("rb") as stream:
            for line in stream:
                self.commands.append(line)
                if len(self.commands) <= self.ignore:
                    continue  # The console service has not started yet.
                marker = re.search(rb"'(plainphone-[0-9a-f]+)-start'", line)[1]
                self.guest.sendall(line.replace(b"\n", b"\r\n") + self.reply(marker))

    def close(self):
        self.harness.close()
        self.thread.join(timeout=5)


def answer(output, status=b"0"):
    return lambda marker: b"\r\n" + marker + b"-start\r\n" + output + b"\r\n" + marker + b"-end " + status + b"\r\n"


class SerialPortTest(unittest.TestCase):
    def test_default_port_is_outside_adb_scan_range(self):
        self.assertEqual(harness.serial_port({}), harness.DEFAULT_SERIAL_PORT)
        self.assertNotIn(harness.DEFAULT_SERIAL_PORT, harness.ADB_SCAN_PORTS)

    def test_rejects_adb_emulator_ports(self):
        for port in ("5555", "5557", "5585"):
            with self.subTest(port=port), self.assertRaisesRegex(RuntimeError, "adb's emulator scan range"):
                harness.serial_port({"E2E_SERIAL_PORT": port})


class ModemNumberTest(unittest.TestCase):
    def test_default_matches_the_number_ci_gives_the_emulator(self):
        # The modem simulator delivers an SMS to itself only for the SIM's own number.
        workflow = (Path(__file__).parents[1] / ".github/workflows/ci.yml").read_text(encoding="utf-8")
        self.assertEqual(harness.modem_number({}), harness.DEFAULT_MODEM_NUMBER)
        self.assertEqual(workflow.count("-feature ModemSimulator"), 2)
        self.assertEqual(workflow.count(f"-feature ModemSimulator -phone-number {harness.DEFAULT_MODEM_NUMBER} "), 2)

    def test_rejects_numbers_the_simulator_would_not_loop_back(self):
        for number in ("+15555215554", "5554", "1555521555", "15555216520", "15555216527"):
            with self.subTest(number=number), self.assertRaisesRegex(RuntimeError, "E2E_MODEM_NUMBER"):
                harness.modem_number({"E2E_MODEM_NUMBER": number})


class SerialShellTest(unittest.TestCase):
    def run_command(self, console, *args, timeout=5, **kwargs):
        self.addCleanup(console.close)
        return harness.serial_shell(console.harness, *args, timeout=timeout, **kwargs)

    def test_returns_output_between_markers(self):
        console = FakeConsole(answer(b"Success: Device owner set"))
        self.assertEqual(self.run_command(console, "dpm", "set-device-owner", "x/.Y"),
                         "Success: Device owner set\n")
        self.assertIn(b"dpm set-device-owner x/.Y </dev/null", console.commands[0])

    def test_joins_lines_split_across_reads(self):
        # A serial console delivers a few bytes at a time; markers must still match whole lines.
        ours, guest = socket.socketpair()
        self.addCleanup(ours.close)

        def trickle():
            with guest:
                marker = re.search(rb"'(plainphone-[0-9a-f]+)-start'", guest.makefile("rb").readline())[1]
                reply = answer(b"Success")(marker)
                for offset in range(0, len(reply), 5):
                    guest.sendall(reply[offset:offset + 5])
                    time.sleep(0.001)

        threading.Thread(target=trickle, daemon=True).start()
        self.assertEqual(harness.serial_shell(ours, "dpm", timeout=5), "Success\n")

    def test_raises_on_nonzero_status(self):
        with self.assertRaisesRegex(RuntimeError, r"failed: dpm \(1\)\nnot allowed"):
            self.run_command(FakeConsole(answer(b"not allowed", b"1")), "dpm", "set-device-owner")

    def test_rejects_adb_handshake_on_the_console(self):
        # The CI failure: adb's CNXN bytes were echoed into the end marker's line.
        reply = lambda marker: answer(b"", b"0" + ADB_CNXN.rstrip(b"\n"))(marker)
        with self.assertRaisesRegex(RuntimeError, "adb is connected to the serial console"):
            self.run_command(FakeConsole(reply), "true")

    def test_accepts_cnxn_inside_command_output(self):
        # A base64 screenshot or an adbd logcat line can contain "CNXN" by chance.
        output = b"iVBORw0KGgoCNXNAAAA\r\nadbd: CNXN from host"
        self.assertEqual(self.run_command(FakeConsole(answer(output)), "logcat", "-d"),
                         "iVBORw0KGgoCNXNAAAA\nadbd: CNXN from host\n")

    def test_rejects_non_numeric_status(self):
        with self.assertRaisesRegex(RuntimeError, "Unexpected data"):
            self.run_command(FakeConsole(answer(b"", b"0push_mkdir")), "true")

    def test_gives_up_at_the_deadline_while_the_console_keeps_talking(self):
        # Run 45018411514: kernel messages kept a stuck command's console busy until the job limit.
        ours, guest = socket.socketpair()
        self.addCleanup(ours.close)
        stop = threading.Event()

        def chatter():
            with guest:
                line = guest.makefile("rb").readline()
                marker = re.search(rb"'(plainphone-[0-9a-f]+)-start'", line)[1]
                guest.sendall(b"\r\n" + marker + b"-start\r\n")
                while not stop.wait(0.05):
                    guest.sendall(b"[  142.012345] binder: still waiting\r\n")
                guest.settimeout(1)
                self.received = guest.recv(64)

        thread = threading.Thread(target=chatter, daemon=True)
        thread.start()
        began = time.monotonic()
        with self.assertRaisesRegex(TimeoutError, r"am did not finish within 0.5 s"):
            harness.serial_shell(ours, "am", "instrument", timeout=0.5)
        self.assertLess(time.monotonic() - began, 2)
        stop.set()
        thread.join(timeout=5)
        self.assertEqual(self.received, b"\x03", "the overrunning command must be interrupted")

    def overrun(self, reply, *args, **kwargs):
        # The guest answers `reply(marker)` and then leaves the command running past its deadline.
        ours, guest = socket.socketpair()
        self.addCleanup(ours.close)

        def stall():
            with guest:
                marker = re.search(rb"'(plainphone-[0-9a-f]+)-start'", guest.makefile("rb").readline())[1]
                guest.sendall(reply(marker))
                guest.settimeout(2)
                guest.recv(64)

        thread = threading.Thread(target=stall, daemon=True)
        thread.start()
        self.addCleanup(thread.join, 5)
        with self.assertRaises(TimeoutError) as raised:
            harness.serial_shell(ours, *args, timeout=0.3, **kwargs)
        self.overrun_output = raised.exception.output
        return str(raised.exception)

    def test_a_kernel_message_inside_a_marker_does_not_hide_it(self):
        # Issue 237: the kernel writes to the same UART and cuts into a line at any byte. Android kills
        # the app when its instrumentation finishes, and the kernel reports that just as the shell prints
        # the end marker. With the marker cut, a flow that was done waited out its limit as an overrun.
        for kind in (b"-start", b"-end 0"):
            for cut in (0, 1, 20, -1):
                def reply(marker, kind=kind, cut=cut):
                    whole = answer(PASSED_RUN.encode().replace(b"\n", b"\r\n"))(marker)
                    at = whole.index(marker + kind) + cut % len(marker + kind)
                    return whole[:at] + KERNEL_BURST + whole[at:]

                with self.subTest(kind=kind, cut=cut):
                    output = self.run_command(FakeConsole(reply), "am", "instrument", timeout=1)
                    self.assertIsNone(harness.instrumentation_failure(output))
                    self.assertNotIn("binder", output)

    def test_kernel_messages_do_not_cut_the_commands_output(self):
        # Verbatim from the console of runs 45008421127 and 45004290764 (API 34).
        captured = (b"INSTRUMENTATION_[  108.987655] binder_debug: 1 callbacks suppressed\r\n"
                    b"[  108.987659] binder: undelivered TRANSACTION_COMPLETE\r\n"
                    b"CODE: -1[  108.991077] binder: undelivered transaction 196574, process died.\r\n\r\n"
                    b"Tests run: 1,  F[   89.885514] binder: undelivered transaction 136611, process died.\r\n"
                    b"ailures: 1[   89.887112] binder: undelivered transaction 136633, process died.\r\n")
        self.assertEqual(self.run_command(FakeConsole(answer(captured)), "am", "instrument"),
                         "INSTRUMENTATION_CODE: -1\nTests run: 1,  Failures: 1\n")

    def test_brackets_that_are_not_a_kernel_timestamp_stay_in_the_output(self):
        output = b"CAM_Profiler: [ 19.883ms][ui] took [ 0.224ms]\r\nlist [1.5] [12]"
        self.assertEqual(self.run_command(FakeConsole(answer(output)), "logcat", "-d"),
                         output.decode().replace("\r\n", "\n") + "\n")

    def test_an_overrun_leaves_out_an_unfinished_kernel_message(self):
        message = self.overrun(lambda marker: b"\r\n" + marker + b"-start\r\n"
                               b"INSTRUMENTATION_" + KERNEL_BURST + b"COD[  108.991077] binder: undel",
                               "am", "instrument")
        self.assertTrue(message.endswith("its last output:\nINSTRUMENTATION_COD"), message)

    def test_an_overrun_names_the_command_behind_a_root_prefix(self):
        # Issue 237: "su did not finish" was DeviceOwnerFlow's am instrument run as root in Android's namespace.
        message = self.overrun(lambda marker: b"", "su", "0", "nsenter", "--", "am", "instrument",
                               name="DeviceOwnerFlow (am instrument)")
        self.assertIn("DeviceOwnerFlow (am instrument) did not finish within 0.3 s", message)
        self.assertNotIn("su did not", message)

    def test_a_command_behind_su_without_a_name_is_refused_before_it_runs(self):
        # Issue 237 again: unnamed, its overrun would read "su did not finish". Guessing a name from
        # the arguments could log a secret, as with this script, which shifts its first one away.
        console = FakeConsole(answer(b""))
        with self.assertRaisesRegex(ValueError, "Name a serial command") as raised:
            self.run_command(console, "su", "0", "sh", "-c", 'secret=$1; shift; exec "$@"', "sh",
                             "private-argument", "sleep", "60")
        self.assertNotIn("private-argument", str(raised.exception))
        self.assertEqual(console.commands, [], "nothing reaches the console")

    def test_an_empty_name_is_refused_before_it_runs(self):
        # An empty name would fall back to args[0] and read "su did not finish" again.
        for name in ("", "  "):
            console = FakeConsole(answer(b""))
            with self.subTest(name=name), self.assertRaisesRegex(ValueError, "Name a serial command"):
                self.run_command(console, "su", "0", "true", name=name)
            self.assertEqual(console.commands, [], "nothing reaches the console")

    def test_an_overrun_shows_an_unfinished_last_line(self):
        message = self.overrun(lambda marker: b"\r\n" + marker + b"-start\r\nINSTRUMENTATION_STATUS: cla",
                               "am", "instrument")
        self.assertIn("its last output:\nINSTRUMENTATION_STATUS: cla", message)
        self.assertIn("INSTRUMENTATION_STATUS: cla", self.overrun_output)

    def test_an_overrun_with_no_output_after_the_marker_does_not_claim_the_command_started(self):
        # The console's shell prints the start marker before su and nsenter run, so either
        # could be what blocks (issue 237 review).
        message = self.overrun(lambda marker: b"\r\n" + marker + b"-start\r\n", "su", "0", "true", name="probe")
        self.assertIn("the console's shell took the command line, which printed nothing", message)
        self.assertNotIn("started", message)

    def test_an_overrun_before_the_start_marker_says_only_that_it_was_not_recognised(self):
        # Other noise on the marker's own line hides it as well, so the command may still have run.
        message = self.overrun(lambda marker: b"noise " + marker + b"-start\r\n"
                               b"INSTRUMENTATION_STATUS: test=x\r\n", "true")
        self.assertIn("the command's start marker was not recognised", message)
        self.assertNotIn("never ran", message)

    def test_an_overrun_shows_the_last_output_of_the_started_command(self):
        lines = b"".join(b"INSTRUMENTATION_STATUS: step=%d\r\n" % step for step in range(40))
        message = self.overrun(lambda marker: b"\r\n" + marker + b"-start\r\n" + lines, "am", "instrument")
        self.assertIn("step=39", message)
        self.assertNotIn("step=19\n", message, "only the last lines")
        # The error carries all of it, so the harness can still find a failure reported early on.
        self.assertIn("step=0\nINSTRUMENTATION_STATUS: step=1\n", self.overrun_output)

    def test_reports_a_closed_console(self):
        ours, guest = socket.socketpair()
        self.addCleanup(ours.close)
        self.addCleanup(guest.close)
        guest.shutdown(socket.SHUT_WR)
        with self.assertRaisesRegex(RuntimeError, "disconnected"):
            harness.serial_shell(ours, "true", timeout=5)


class ProbeConsoleTest(unittest.TestCase):
    def test_resends_until_the_shell_answers(self):
        console = FakeConsole(answer(b""), ignore=2)
        self.addCleanup(console.close)
        harness.probe_console(console.harness, attempts=3, timeout=0.2)
        self.assertEqual(len(console.commands), 3)

    def test_gives_up_when_nothing_answers(self):
        console = FakeConsole(answer(b""), ignore=10)
        self.addCleanup(console.close)
        with self.assertRaisesRegex(RuntimeError, "No shell answered"):
            harness.probe_console(console.harness, attempts=2, timeout=0.2)


class ReadinessTest(unittest.TestCase):
    def test_default_network(self):
        self.assertEqual(harness.default_network("NetworkFactories:\n  Active default network: 100\n"),
                         (True, "Active default network: 100"))
        self.assertFalse(harness.default_network("Active default network: none\n")[0])
        self.assertFalse(harness.default_network("dumpsys: service not ready\n")[0])

    def test_voice_service_reads_the_current_state_not_the_event_log(self):
        registry = ("Phone Id=0\n  mServiceState={mVoiceRegState=1(OUT_OF_SERVICE), mDataRegState=1(OUT_OF_SERVICE)}\n"
                    "local logs:\n  notifyServiceStateForSubscriber: state={mVoiceRegState=0(IN_SERVICE), ...}\n")
        self.assertEqual(harness.voice_service(registry), (False, "voice 1(OUT_OF_SERVICE)"))
        self.assertTrue(harness.voice_service(registry.replace("=1(OUT_OF_SERVICE), mData", "=0(IN_SERVICE), mData"))[0])
        self.assertFalse(harness.voice_service("")[0])

    def test_wait_until_returns_once_ready(self):
        answers = iter([(False, "booting"), OSError("refused"), (True, "up")])
        self.assertEqual(harness.wait_until("thing", lambda: self.answer(answers), timeout=5, interval=0), "up")

    @staticmethod
    def answer(answers):
        value = next(answers)
        if isinstance(value, Exception):
            raise value
        return value

    def test_wait_until_names_the_last_sighting(self):
        with self.assertRaisesRegex(RuntimeError, r"waiting for the modem; last seen: ConnectionRefusedError: down"):
            harness.wait_until("the modem", lambda: self.answer(iter([ConnectionRefusedError("down")])),
                               timeout=0, interval=0)

    def test_ensure_server_reports_an_exited_server(self):
        server = mock.Mock(returncode=1, **{"poll.return_value": 1})
        with self.assertRaisesRegex(RuntimeError, "Test server exited with code 1"):
            harness.ensure_server(server, 1, timeout=5)


class WorkflowTest(unittest.TestCase):
    # Parsed, not grepped: a raw-text check stayed green while a missing space after `uses:`
    # made GitHub reject the whole file and run no jobs at all.
    WORKFLOWS = Path(__file__).parents[1] / ".github/workflows"

    def test_every_workflow_is_valid_yaml_with_well_formed_steps(self):
        for path in sorted(self.WORKFLOWS.glob("*.yml")):
            with self.subTest(workflow=path.name):
                workflow = yaml.safe_load(path.read_text(encoding="utf-8"))
                self.assertIsInstance(workflow.get("jobs"), dict)
                for name, job in workflow["jobs"].items():
                    for step in job.get("steps", []):
                        self.assertIsInstance(step, dict, f"{name}: {step!r}")
                        self.assertTrue({"uses", "run"} & step.keys(), f"{name}: {step!r}")

    def test_snapshot_is_cached_before_the_flows_and_a_hang_still_uploads(self):
        workflow = yaml.safe_load((self.WORKFLOWS / "ci.yml").read_text(encoding="utf-8"))
        steps = workflow["jobs"]["android-e2e"]["steps"]
        uses = [step.get("uses", "") for step in steps]
        self.assertFalse([use for use in uses if use.startswith("actions/cache@")])
        flows = [step.get("name") for step in steps].index("Run the device flows once")
        save = next(i for i, use in enumerate(uses) if use.startswith("actions/cache/save@"))
        upload = next(i for i, use in enumerate(uses) if use.startswith("actions/upload-artifact@"))
        self.assertLess(save, flows)
        self.assertLess(flows, upload)
        self.assertTrue(uses[flows].startswith("reactivecircus/android-emulator-runner@"))
        self.assertIsInstance(steps[flows].get("timeout-minutes"), int)

    def test_both_flows_fit_the_flows_step_and_the_step_fits_the_job(self):
        workflow = yaml.safe_load((self.WORKFLOWS / "ci.yml").read_text(encoding="utf-8"))
        job = workflow["jobs"]["android-e2e"]
        steps = {step.get("name"): step for step in job["steps"]}
        flows = steps["Run the device flows once"]["timeout-minutes"]
        boot = steps["Boot and save a clean snapshot"]["timeout-minutes"]
        # Light mode, then Device Owner: a flow that overruns fails in the harness, not by the step limit.
        self.assertLess(sum(harness.INSTRUMENT_TIMEOUTS.values()), flows * 60)
        # A step that overruns fails before the job is cancelled, so the artifact is still uploaded.
        self.assertLess(boot + flows, job["timeout-minutes"])

    def test_api_29_cold_boots_and_a_hung_emulator_is_killed(self):
        job = yaml.safe_load((self.WORKFLOWS / "ci.yml").read_text(encoding="utf-8"))["jobs"]["android-e2e"]
        legs = {leg["api"]: leg["snapshot"] for leg in job["strategy"]["matrix"]["include"]}
        self.assertEqual(legs, {34: True, 29: False})
        steps = {step.get("name"): step for step in job["steps"]}
        # Snapshot steps must not run on a cold-boot leg, whatever the cache says.
        for name in ("Restore clean emulator snapshot", "Boot and save a clean snapshot", "Cache clean emulator snapshot"):
            self.assertIn("matrix.snapshot", steps[name]["if"], name)
        flows = steps["Run the device flows once"]
        self.assertIn("'-no-snapshot'", flows["with"]["emulator-options"])
        self.assertIn("ANDROID_EMULATOR_WAIT_TIME_BEFORE_KILL", flows["env"])
        names = [step.get("name") for step in job["steps"]]
        cleanup = steps["Stop any emulator left running"]
        self.assertEqual(cleanup["if"], "always()")
        self.assertLess(names.index("Run the device flows once"), names.index("Stop any emulator left running"))


class InstrumentTest(unittest.TestCase):
    def setUp(self):
        temp = tempfile.TemporaryDirectory()
        self.addCleanup(temp.cleanup)
        patch = mock.patch.object(harness, "ARTIFACTS", Path(temp.name))
        patch.start()
        self.addCleanup(patch.stop)

    def test_each_flow_gets_a_watchdog_that_fires_before_the_harness_limit(self):
        # A hung flow must fail with its own stack trace, not end silently at the harness limit (run 45036374085).
        passed = subprocess.CompletedProcess(("adb",), 0, stdout="OK (1 test)\n")
        for flow, limit in harness.INSTRUMENT_TIMEOUTS.items():
            with mock.patch.object(harness, "adb", return_value=passed) as adb:
                harness.instrument(flow, 8080, "token")
            args = list(adb.call_args.args)
            watchdog = int(args[args.index("watchdogSeconds") + 1])
            self.assertEqual(args[args.index("watchdogSeconds") - 1], "-e", flow)
            self.assertLess(watchdog, limit, flow)
            self.assertGreaterEqual(limit - watchdog, 30, f"{flow}: room for the failure report")
            self.assertEqual(adb.call_args.kwargs["timeout"], limit, flow)

    def test_a_flow_on_the_serial_console_is_named_by_the_flow_not_its_root_prefix(self):
        # Issue 237: the Device Owner flow runs behind `su 0 nsenter`, and its overrun read "su did not finish".
        with mock.patch.object(harness, "serial_shell", return_value="OK (1 test)\n") as serial:
            harness.instrument("DeviceOwnerFlow", 8080, "token", console=object(), command_prefix=("su", "0"))
        self.assertEqual(serial.call_args.args[1:3], ("su", "0"))
        self.assertEqual(serial.call_args.kwargs["name"], "DeviceOwnerFlow (am instrument)")
        self.assertEqual(serial.call_args.kwargs["timeout"], harness.INSTRUMENT_TIMEOUTS["DeviceOwnerFlow"])

    def run_on_console(self, output=None, error=None):
        serial = mock.patch.object(harness, "serial_shell", return_value=output, side_effect=error)
        with serial, self.assertRaises(RuntimeError) as raised:
            harness.instrument("DeviceOwnerFlow", 8080, "token", console=object())
        return str(raised.exception)

    def test_a_failed_assertion_on_the_serial_console_ends_the_error_with_its_stack(self):
        # Issue 237: the job log said only "DeviceOwnerFlow did not pass its one test".
        message = self.run_on_console(FAILED_RUN)
        self.assertTrue(message.startswith("DeviceOwnerFlow did not pass its one test: "), message)
        self.assertIn("DeviceOwnerFlow#enrollApplyRulesAndSendSos reported a failure:", message)
        self.assertIn("java.lang.AssertionError: revoked app must be hidden again", message)
        self.assertIn("\tat org.plainphone.app.e2e.DeviceOwnerFlow.enrollApplyRulesAndSendSos(EmulatorFlows.kt:452)", message)

    def test_a_non_zero_exit_on_the_serial_console_still_reports_the_stack(self):
        error = harness.SerialCommandError("DeviceOwnerFlow (am instrument)", "1", FAILED_RUN)
        message = self.run_on_console(error=error)
        self.assertIn("java.lang.AssertionError: revoked app must be hidden again", message)
        self.assertEqual((harness.ARTIFACTS / "DeviceOwnerFlow.txt").read_text(), FAILED_RUN)

    def test_a_non_zero_exit_fails_a_run_that_reported_ok(self):
        error = harness.SerialCommandError("DeviceOwnerFlow (am instrument)", "137", "OK (1 test)\n")
        self.assertIn("am instrument exited with status 137", self.run_on_console(error=error))

    def test_a_non_zero_adb_exit_still_reports_the_stack(self):
        error = subprocess.CalledProcessError(1, ("adb",), output=FAILED_RUN)
        with mock.patch.object(harness, "adb", side_effect=error), self.assertRaises(RuntimeError) as raised:
            harness.instrument("LightModeFlow", 8080, "token")
        self.assertIn("java.lang.AssertionError: revoked app must be hidden again", str(raised.exception))
        self.assertEqual((harness.ARTIFACTS / "LightModeFlow.txt").read_text(), FAILED_RUN)

    def test_an_overrun_after_a_reported_failure_still_quotes_it(self):
        # The overrun's tail shows only the last lines; the stack came long before them.
        output = FAILED_RUN + "".join(f"[  {n}.0] binder: still waiting\n" for n in range(100))
        error = harness.SerialTimeoutError("Emulator serial command DeviceOwnerFlow did not finish", output)
        with mock.patch.object(harness, "serial_shell", side_effect=error), \
                self.assertRaises(TimeoutError) as raised:
            harness.instrument("DeviceOwnerFlow", 8080, "token", console=object())
        message = str(raised.exception)
        self.assertTrue(message.startswith("Emulator serial command DeviceOwnerFlow did not finish\n"), message)
        self.assertIn("java.lang.AssertionError: revoked app must be hidden again", message)
        self.assertEqual((harness.ARTIFACTS / "DeviceOwnerFlow.txt").read_text(), output)

    def test_an_adb_overrun_keeps_what_was_printed(self):
        error = subprocess.TimeoutExpired(("adb",), 960, output=FAILED_RUN.encode())
        with mock.patch.object(harness, "adb", side_effect=error), self.assertRaises(TimeoutError) as raised:
            harness.instrument("LightModeFlow", 8080, "token")
        self.assertIn("revoked app must be hidden again", str(raised.exception))
        self.assertEqual((harness.ARTIFACTS / "LightModeFlow.txt").read_text(), FAILED_RUN)

    def test_a_test_that_started_and_never_finished_says_its_result_is_missing(self):
        message = self.run_on_console(STARTED_ONLY_RUN)
        self.assertIn("DeviceOwnerFlow#enrollApplyRulesAndSendSos started (status code 1), and no result", message)
        self.assertNotIn("went away", message)
        self.assertIn("am instrument ended with shortMsg=Process crashed.", message)

    def test_an_instrumentation_that_could_not_start_is_named(self):
        output = "INSTRUMENTATION_FAILED: org.plainphone.app.test/androidx.test.runner.AndroidJUnitRunner\n"
        self.assertIn("INSTRUMENTATION_FAILED: org.plainphone.app.test/", self.run_on_console(output))

    def test_a_run_without_any_test_says_so(self):
        self.assertIn("no test started", self.run_on_console("INSTRUMENTATION_CODE: 0\n"))

    def test_a_passing_run_is_not_a_failure(self):
        self.assertIsNone(harness.instrumentation_failure(PASSED_RUN))
        self.assertIsNone(harness.instrumentation_failure(PASSED_RUN.replace("\n", "\r\n")))

    def test_a_long_stack_is_cut_with_a_pointer_to_the_artifact(self):
        frames = "".join(f"\tat frame{n}(F.kt:{n})\n" for n in range(100))
        output = FAILED_RUN.replace("\tat org.plainphone", frames + "\tat org.plainphone", 1)
        failure = harness.instrumentation_failure(output)
        self.assertIn("more lines in the flow's .txt artifact", failure)
        self.assertNotIn("frame60(", failure)

    def test_the_light_watchdog_waits_out_a_run_that_starts_just_before_midnight(self):
        # Up to 11 minutes of midnight wait plus a four-minute flow is a pass, not a hang.
        watchdog = harness.INSTRUMENT_TIMEOUTS["LightModeFlow"] - harness.WATCHDOG_MARGIN
        self.assertGreaterEqual(watchdog, harness.LIGHT_FLOW_WORST_CASE)


class DiagnosticsTest(unittest.TestCase):
    def setUp(self):
        temp = tempfile.TemporaryDirectory()
        self.addCleanup(temp.cleanup)
        self.artifacts = Path(temp.name)
        patch = mock.patch.object(harness, "ARTIFACTS", self.artifacts)
        patch.start()
        self.addCleanup(patch.stop)

    def test_falls_back_to_the_serial_console_when_adb_is_disabled(self):
        # The Device Owner lock turns off adb, which is when a failed sync needs these dumps.
        console = FakeConsole(answer(b"NetworkAgentInfo{... VALIDATED ...}"))
        self.addCleanup(console.close)
        refused = subprocess.CalledProcessError(1, "adb")
        with mock.patch.object(harness, "adb", side_effect=refused):
            harness.collect_diagnostics(console.harness, settle=0)
        self.assertEqual((self.artifacts / "connectivity.txt").read_text(), "NetworkAgentInfo{... VALIDATED ...}\n")
        self.assertTrue((self.artifacts / "jobscheduler.txt").exists())
        sent = b"".join(console.commands)
        self.assertIn(b"dumpsys connectivity", sent)
        self.assertIn(b"dumpsys jobscheduler org.plainphone.app", sent)
        self.assertIn(b"su 0 cmd activity broadcast -a androidx.work.diagnostics.REQUEST_DIAGNOSTICS -p org.plainphone.app", sent)

    def test_uses_adb_while_it_works(self):
        result = subprocess.CompletedProcess(("adb",), 0, stdout="jobs\n")
        with mock.patch.object(harness, "adb", return_value=result) as adb:
            harness.collect_diagnostics(None, settle=0)
        self.assertEqual((self.artifacts / "jobscheduler.txt").read_text(), "jobs\n")
        self.assertEqual([call.args[1:] for call in adb.call_args_list],
                         [*harness.DIAGNOSTICS.values(), harness.WORK_DIAGNOSTICS])

    def test_a_dead_console_does_not_hide_the_original_failure(self):
        ours, guest = socket.socketpair()
        self.addCleanup(ours.close)
        guest.close()
        with mock.patch.object(harness, "adb", side_effect=subprocess.CalledProcessError(1, "adb")):
            harness.collect_diagnostics(ours, settle=0)
        self.assertFalse((self.artifacts / "connectivity.txt").exists())


class AppDeathsTest(unittest.TestCase):
    LOGCAT = """--------- beginning of main
11-23 10:00:01.000   512   530 I ActivityManager: Force stopping org.plainphone.app appid=10123 user=0: start instr
11-23 10:00:02.000   900   900 I PlainphoneE2E: step: enroll
11-23 10:00:30.000   800   820 E AndroidRuntime: FATAL EXCEPTION: main
11-23 10:00:30.000   800   820 E AndroidRuntime: Process: com.android.phone, PID: 800
11-23 10:00:30.000   800   820 E AndroidRuntime: java.lang.NullPointerException: not ours
11-23 10:01:00.000  1234  1250 E AndroidRuntime: FATAL EXCEPTION: WM.task-1
11-23 10:01:00.000  1234  1250 E AndroidRuntime: Process: org.plainphone.app, PID: 1234
11-23 10:01:00.000  1234  1250 E AndroidRuntime: java.lang.IllegalStateException: boom
11-23 10:01:00.001  1234  1251 I chatty  : uid=10123 org.plainphone.app identical 4 lines
11-23 10:01:00.002   300   300 F DEBUG   : pid: 1300, tid: 1300, name: plainphone  >>> org.plainphone.app <<<
11-23 10:01:00.003   300   300 F DEBUG   : signal 11 (SIGSEGV), code 1 (SEGV_MAPERR)
11-23 10:01:01.000   512   600 I ActivityManager: Process org.plainphone.app (pid 1234) has died: fg TOP
11-23 10:01:01.000   512   600 I ActivityManager: Process com.android.phone (pid 800) has died: pers
"""

    def test_keeps_crash_reports_and_deaths_of_plainphone_processes_only(self):
        lines = harness.app_deaths(self.LOGCAT)
        self.assertEqual([line.split(": ", 1)[1] for line in lines], [
            "Force stopping org.plainphone.app appid=10123 user=0: start instr",
            "FATAL EXCEPTION: WM.task-1",
            "Process: org.plainphone.app, PID: 1234",
            "java.lang.IllegalStateException: boom",
            "pid: 1300, tid: 1300, name: plainphone  >>> org.plainphone.app <<<",
            "signal 11 (SIGSEGV), code 1 (SEGV_MAPERR)",
            "Process org.plainphone.app (pid 1234) has died: fg TOP",
        ])

    def test_keeps_a_crash_report_that_other_processes_write_into(self):
        logcat = """11-23 10:01:00.000  1234  1250 E AndroidRuntime: FATAL EXCEPTION: main
11-23 10:01:00.000   512   600 W ActivityManager: Process org.plainphone.app has crashed too many times
11-23 10:01:00.001  1234  1250 E AndroidRuntime: Process: org.plainphone.app, PID: 1234
11-23 10:01:00.001   300   300 I DEBUG   : unrelated
11-23 10:01:00.002  1234  1250 E AndroidRuntime: java.lang.IllegalStateException: boom
"""
        self.assertEqual([line.split(": ", 1)[1] for line in harness.app_deaths(logcat)], [
            "FATAL EXCEPTION: main",
            "Process org.plainphone.app has crashed too many times",
            "Process: org.plainphone.app, PID: 1234",
            "java.lang.IllegalStateException: boom",
        ])

    def test_reports_them_in_the_job_log(self):
        with tempfile.TemporaryDirectory() as temp:
            path = Path(temp) / "logcat.txt"
            path.write_text(self.LOGCAT, encoding="utf-8")
            with mock.patch("builtins.print") as printed:
                harness.report_app_deaths(path)
                harness.report_app_deaths(Path(temp) / "missing.txt")
        self.assertEqual(printed.call_count, 1)
        self.assertIn("java.lang.IllegalStateException: boom", "\n".join(printed.call_args.args))


class ConsoleCommandTest(unittest.TestCase):
    def test_allows_an_sms_or_a_call_from_a_number(self):
        self.assertEqual(harness.console_command(["sms", "send", "+12025550188", "Emulator stranger text"]),
                         ("emu", "sms", "send", "+12025550188", "Emulator stranger text"))
        self.assertEqual(harness.console_command(["gsm", "call", "2025550177"]), ("emu", "gsm", "call", "2025550177"))

    def test_rejects_every_other_console_command(self):
        for args in (["kill"], ["gsm", "cancel", "2025550177"], ["sms", "send", "+1; kill", "x"],
                     ["sms", "send", "+12025550188", "a\nkill"], ["gsm", "call", "2025550177", "extra"]):
            with self.subTest(args=args), self.assertRaises(ValueError):
                harness.console_command(args)


class ServeConsoleTest(unittest.TestCase):
    def start_server(self, queue, gone=()):
        results = {}
        stop = threading.Event()

        class Handler(BaseHTTPRequestHandler):
            def log_message(self, *args):
                pass

            def do_GET(self):
                assert self.headers["Authorization"] == "Bearer token"
                if not queue:
                    self.send_response(204)
                    self.end_headers()
                    return
                body = json.dumps(queue.pop(0)).encode()
                self.send_response(200)
                self.send_header("Content-Length", str(len(body)))
                self.end_headers()
                self.wfile.write(body)

            def do_POST(self):
                length = int(self.headers["Content-Length"])
                results[self.path] = json.loads(self.rfile.read(length))["output"]
                self.send_response(404 if self.path in gone else 204)
                self.end_headers()
                if len(results) == 2:
                    stop.set()

        server = HTTPServer(("127.0.0.1", 0), Handler)
        threading.Thread(target=server.serve_forever, daemon=True).start()
        self.addCleanup(server.server_close)
        self.addCleanup(server.shutdown)
        return server.server_address[1], stop, results

    def test_runs_queued_commands_and_reports_their_output(self):
        port, stop, results = self.start_server([
            {"id": 1, "args": ["sms", "send", "+15555215554", "Emulator parent reply"]},
            {"id": 2, "args": ["avd", "stop"]},
        ])
        done = subprocess.CompletedProcess(("adb",), 0, stdout="OK\n")
        with mock.patch.object(harness, "adb", return_value=done) as adb:
            harness.serve_console(port, "token", stop, "emulator-5554", poll=0.01)
        adb.assert_called_once()
        self.assertEqual(adb.call_args.args, ("-s", "emulator-5554", "emu", "sms", "send", "+15555215554", "Emulator parent reply"))
        self.assertEqual(results["/e2e/console/1"], "OK\n")
        # Refused on the host as well: the device sees why and fails.
        self.assertIn("harness error", results["/e2e/console/2"])

    def test_keeps_serving_after_the_device_gave_up_on_a_command(self):
        port, stop, results = self.start_server([
            {"id": 1, "args": ["sms", "send", "+15555215554", "late"]},
            {"id": 2, "args": ["gsm", "call", "2025550177"]},
        ], gone={"/e2e/console/1"})
        done = subprocess.CompletedProcess(("adb",), 0, stdout="OK\n")
        with mock.patch.object(harness, "adb", return_value=done) as adb:
            harness.serve_console(port, "token", stop, "emulator-5554", poll=0.01)
        self.assertEqual(adb.call_count, 2)
        self.assertEqual(results["/e2e/console/2"], "OK\n")


if __name__ == "__main__":
    unittest.main()
