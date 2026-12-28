#!/usr/bin/env python3
# SPDX-License-Identifier: Apache-2.0
"""Run the emulator suite against a disposable Plainphone test server."""
import base64
from concurrent.futures import ThreadPoolExecutor
import json
import os
from pathlib import Path
import re
import shlex
import socket
import subprocess
import tempfile
from threading import Event
import time
from urllib.error import HTTPError
from urllib.request import Request, urlopen
from uuid import uuid4

ROOT = Path(__file__).resolve().parents[1]
ARTIFACTS = Path(os.environ.get("E2E_ARTIFACTS", ROOT / "android/build/emulator-e2e"))
PACKAGE = "org.plainphone.app"


def adb(*args, **kwargs):
    return subprocess.run(("adb", *args), timeout=kwargs.pop("timeout", 30), check=True, **kwargs)


def shell(*args):
    return adb("shell", *args, text=True, stdout=subprocess.PIPE).stdout


# adb's server probes these emulator ports (ADB_LOCAL_TRANSPORT_MAX_PORT moves the end)
# and sends its CNXN handshake to whatever answers, so the serial console must not use one.
ADB_SCAN_PORTS = range(5555, int(os.environ.get("ADB_LOCAL_TRANSPORT_MAX_PORT", "5585")) + 1)
DEFAULT_SERIAL_PORT = 5599


def serial_port(environment=os.environ):
    port = int(environment.get("E2E_SERIAL_PORT", DEFAULT_SERIAL_PORT))
    if port in ADB_SCAN_PORTS:
        raise RuntimeError(f"Serial console port {port} is in adb's emulator scan range "
                           f"{ADB_SCAN_PORTS.start}-{ADB_SCAN_PORTS.stop - 1}; adb would write into the root shell")
    return port


# With -feature ModemSimulator the modem loops an SMS back only when it is addressed to the SIM's
# own number, and answers "sent" for any other number without delivering it. That number is not
# derived from the console port: the simulator's default SIM profile holds +15551234567. The
# emulator is therefore started with `-phone-number` set to this number (docs/testing.md).
DEFAULT_MODEM_NUMBER = "15555215554"


def modem_number(environment=os.environ):
    number = environment.get("E2E_MODEM_NUMBER", DEFAULT_MODEM_NUMBER)
    # Eleven digits: the simulator reads the last four of such a number as a port, and only
    # 6520-6527 are sent on to another instance instead of being compared with the SIM's number.
    if not re.fullmatch(r"[0-9]{11}", number) or 6520 <= int(number[7:]) <= 6527:
        raise RuntimeError(f"E2E_MODEM_NUMBER must be the 11 digits given to -phone-number "
                           f"and must not end in 6520-6527: {number}")
    return number


def connect_console(port, attempts=30):
    # The emulator opens the serial socket while it boots.
    for attempt in range(attempts):
        try:
            return socket.create_connection(("127.0.0.1", port), timeout=10)
        except OSError:
            if attempt == attempts - 1:
                raise
            time.sleep(2)


def probe_console(console, attempts=12, timeout=10):
    # Prove that a shell answers on this socket before trusting it with the
    # suite. The console service may still be starting, so resend until it answers.
    for attempt in range(attempts):
        try:
            serial_shell(console, "true", timeout=timeout)
            return
        except TimeoutError:
            if attempt == attempts - 1:
                raise RuntimeError("No shell answered on the emulator serial console") from None


class SerialCommandError(RuntimeError):
    """A serial console command that exited non-zero; `output` is what it printed."""

    def __init__(self, name, status, output):
        super().__init__(f"Emulator serial command failed: {name} ({status})\n{output}")
        self.status = status
        self.output = output


class SerialTimeoutError(TimeoutError):
    """A serial console command that overran its deadline; `output` is all it printed until then."""

    def __init__(self, message, output):
        super().__init__(message)
        self.output = output


def serial_shell(console, *args, timeout=30, name=None):
    # The Device Owner disables adb as part of the real lock. The disposable
    # emulator's separate root console remains available to the test harness.
    # `name` is what errors call the command. A command behind the root prefix must have one:
    # named after args[0], DeviceOwnerFlow's am instrument overran as "su" (issue 237). The name is
    # not guessed from the arguments either, since a `sh -c` script's arguments may be secrets.
    if name is None:
        if args[:1] == ("su",):
            raise ValueError("Name a serial command that runs behind su; its errors would call it su")
        name = args[0]
    elif not name.strip():
        raise ValueError("Name a serial command with more than whitespace")
    marker = f"plainphone-{uuid4().hex}"
    command = shlex.join(args)
    # One deadline for the whole command: kernel messages share the console, so a timeout per
    # read never expires while a stuck command waits (run 45018411514 hung until the job limit).
    deadline = time.monotonic() + timeout
    # Android services cannot use a serial TTY passed through Binder.
    console.sendall(f"set -o pipefail; printf '\\n%s\\n' '{marker}-start'; "
                    f"{command} </dev/null 2>&1 | cat; printf '\\n%s %s\\n' '{marker}-end' \"$?\"\n".encode())
    output = bytearray()
    start = f"{marker}-start".encode()
    end = f"{marker}-end ".encode()
    started = False
    try:
        for line in console_lines(console, deadline, f"{name} did not finish within {timeout:g} s"):
            content = line.rstrip(b"\r\n")
            # Only the shell's own lines can carry adb's handshake. The command's
            # output (base64 screenshots, logcat) may contain "CNXN" by chance.
            at_end = started and content.startswith(end)
            if (not started or at_end) and b"CNXN" in line:
                raise RuntimeError("adb is connected to the serial console socket; "
                                   "move -shell-serial outside adb's emulator ports")
            if content == start:
                started = True
            elif at_end:
                result = output.decode(errors="replace").replace("\r\n", "\n")
                status = content[len(end):].decode(errors="replace")
                if not status.isdigit():
                    raise RuntimeError(f"Unexpected data on the emulator serial console: {status!r}")
                if status != "0":
                    raise SerialCommandError(name, status, result)
                return result
            elif started:
                output.extend(line)
    except TimeoutError as error:
        if started:
            # A last line the command had not finished yet (no newline before the deadline).
            output.extend(getattr(error, "unfinished_line", b""))
        raise SerialTimeoutError(f"{error}; {overrun_detail(started, output)}",
                                 output.decode(errors="replace").replace("\r\n", "\n")) from None
    raise RuntimeError("Emulator serial console disconnected")


def overrun_detail(started, output, lines=15):
    # Tells a console whose start marker was not seen from one whose shell took the command line.
    # A missing marker does not prove that no shell took it: anything but a kernel message on the
    # marker's own line hides it as well. The console's shell prints the start marker before it runs
    # the command line, so a command that blocks in su or nsenter is past the marker too: only its
    # output shows how far it got (am instrument prints each test's status).
    if not started:
        return "the command's start marker was not recognised on the console"
    tail = output.decode(errors="replace").replace("\r\n", "\n").splitlines()[-lines:]
    if not tail:
        return "the console's shell took the command line, which printed nothing"
    return "the console's shell took the command line; its last output:\n" + "\n".join(tail)


# Each flow takes two to four minutes. The light flow can first wait up to eleven minutes so that
# its day and month counts do not straddle a real midnight (LightModeFlow.awaitClearOfMidnight).
# Together these limits fit the limit of the CI step that runs both flows.
INSTRUMENT_TIMEOUTS = {"LightModeFlow": 960, "DeviceOwnerFlow": 420}
# The flow's own watchdog (FlowWatchdog) fails it this long before the limit above, with the step
# it was at and the stuck stack traces, instead of the limit ending `am instrument` with no output.
WATCHDOG_MARGIN = 60
# The light flow's longest legitimate run: the midnight wait (at most 11 minutes) and the flow.
LIGHT_FLOW_WORST_CASE = 11 * 60 + 4 * 60


# A kernel message as printk writes it to the console, from its timestamp to the end of the line.
KERNEL_MESSAGE = re.compile(rb"\[ *\d+\.\d{6}\] .*", re.DOTALL)


def console_lines(console, deadline, overrun):
    # The kernel logs to the same UART and cuts into a line at any byte; the rest of the line follows
    # after the message. Take the messages out and join what they cut. Android kills the app when its
    # instrumentation finishes, and the kernel can report that just as the shell prints the end marker:
    # with the marker cut in two, a finished flow waits out its limit. That is the likely cause of the
    # overruns in issue 237, whose marker bytes were not saved; a new overrun can be a real hang.
    # Each read waits only for what is left of the deadline.
    pending = cut = b""
    while True:
        while b"\n" not in pending:
            remaining = deadline - time.monotonic()
            try:
                if remaining <= 0:
                    raise TimeoutError
                console.settimeout(remaining)
                chunk = console.recv(65536)
            except TimeoutError:
                # Ctrl-C stops the overrunning command, so the diagnostics after it get a shell.
                try:
                    console.sendall(b"\x03")
                except OSError:
                    pass
                error = TimeoutError(f"Emulator serial command {overrun}")
                error.unfinished_line = KERNEL_MESSAGE.sub(b"", cut + pending)
                raise error from None
            if not chunk:
                return
            pending += chunk
        line, pending = pending.split(b"\n", 1)
        line = cut + line + b"\n"
        message = KERNEL_MESSAGE.search(line)
        if message:
            cut = line[:message.start()]
            continue
        cut = b""
        yield line


def instrument(flow, port, token, console=None, command_prefix=(), *, parent_number=None):
    command = (
        "am", "instrument", "-w", "-r", "-e", "class",
        f"{PACKAGE}.e2e.{flow}", "-e", "port", str(port), "-e", "parentToken",
        token, "-e", "watchdogSeconds", str(INSTRUMENT_TIMEOUTS[flow] - WATCHDOG_MARGIN),
    )
    if parent_number is not None:
        command += ("-e", "parentNumber", parent_number)
    command += (f"{PACKAGE}.test/androidx.test.runner.AndroidJUnitRunner",)
    exit_status, overrun = "0", None
    # What am instrument printed says why the test failed, also when it exited non-zero or
    # overran: read that, not only the exit status or the timeout.
    if console is None:
        try:
            result = adb("shell", *command, text=True, stdout=subprocess.PIPE,
                         stderr=subprocess.STDOUT, timeout=INSTRUMENT_TIMEOUTS[flow]).stdout
        except subprocess.CalledProcessError as error:
            result, exit_status = error.stdout or "", str(error.returncode)
        except subprocess.TimeoutExpired as error:
            output = error.stdout or ""
            result = output.decode(errors="replace") if isinstance(output, bytes) else output
            overrun = f"adb shell am instrument did not finish within {INSTRUMENT_TIMEOUTS[flow]} s"
    else:
        try:
            result = serial_shell(console, *command_prefix, *command, timeout=INSTRUMENT_TIMEOUTS[flow],
                                  name=f"{flow} (am instrument)")
        except SerialCommandError as error:
            result, exit_status = error.output, error.status
        except SerialTimeoutError as error:
            result, overrun = error.output, str(error)
    (ARTIFACTS / f"{flow}.txt").write_text(result, encoding="utf-8")
    print(result, flush=True)
    if overrun is not None:
        # A failure the test reported before the overrun is the reason, and the overrun's tail
        # of the output may no longer reach it.
        raise TimeoutError(f"{overrun}\n{flow}: {instrumentation_failure(result)}")
    # am instrument can exit zero even when a test fails or never ran.
    failure = instrumentation_failure(result)
    if failure is None and exit_status != "0":
        failure = f"am instrument exited with status {exit_status}"
    if failure is not None:
        # The reason belongs in the error itself: issue 237's job log ended with only the first line.
        raise RuntimeError(f"{flow} did not pass its one test: {failure}")
    print(f"ok: {flow}", flush=True)


# am instrument -r reports each test as INSTRUMENTATION_STATUS key=value lines closed by an
# INSTRUMENTATION_STATUS_CODE line, then the run as INSTRUMENTATION_RESULT lines closed by
# INSTRUMENTATION_CODE. A value (a stack trace, a stream) runs on until the next such line.
INSTRUMENTATION_LINE = re.compile(r"^INSTRUMENTATION_(STATUS|RESULT|STATUS_CODE|CODE|FAILED|ABORTED): ?(.*?)\r?$")
# AndroidJUnitRunner's status codes (androidx.test InstrumentationResultPrinter).
TEST_STARTED = "1"
TEST_FAILURES = {"-1": "error", "-2": "failure", "-4": "assumption failure"}
STACK_LINES = 40


def parse_instrumentation(output):
    """The tests' statuses (each a dict with its "code"), the run's result and any FAILED/ABORTED lines."""
    statuses, result, problems = [], {}, []
    block, value = {}, None
    for line in output.splitlines():
        match = INSTRUMENTATION_LINE.match(line)
        if not match:
            if value is not None:
                value.append(line)
            continue
        kind, rest = match.groups()
        value = None
        if kind in ("STATUS", "RESULT"):
            key, _, first = rest.partition("=")
            value = [first]
            (block if kind == "STATUS" else result)[key] = value
        elif kind == "STATUS_CODE":
            statuses.append({**block, "code": [rest.strip()]})
            block = {}
        elif kind == "CODE":
            result["code"] = [rest.strip()]
        else:
            problems.append(f"INSTRUMENTATION_{kind}: {rest.strip()}")

    def joined(fields):
        return {key: "\n".join(lines).strip() for key, lines in fields.items()}
    return [joined(status) for status in statuses], joined(result), problems


def instrumentation_failure(output):
    """None when the one test passed, otherwise why not, with the failing test's stack trace."""
    statuses, result, reasons = parse_instrumentation(output)
    name = lambda status: f"{status.get('class', '?')}#{status.get('test', '?')}"
    finished = {name(status) for status in statuses if status["code"] != TEST_STARTED}
    for status in statuses:
        if status["code"] in TEST_FAILURES:
            lines = (status.get("stack") or status.get("stream") or "(no stack trace reported)").splitlines()
            if len(lines) > STACK_LINES:
                lines = [*lines[:STACK_LINES], f"... {len(lines) - STACK_LINES} more lines in the flow's .txt artifact"]
            reasons.append(f"{name(status)} reported a {TEST_FAILURES[status['code']]}:\n" + "\n".join(lines))
    for test in dict.fromkeys(name(status) for status in statuses if status["code"] == TEST_STARTED):
        if test not in finished:
            # Only the missing result is known here: the process running the test may have been
            # killed or crashed natively (issue 237, API 34), or the output was cut off.
            reasons.append(f"{test} started (status code 1), and no result for it is in am instrument's "
                           "output. Any shortMsg follows; the app deaths from logcat follow the error")
    ended = ", ".join(f"{key}={result[key]}" for key in ("shortMsg", "longMsg") if result.get(key))
    if ended:
        reasons.append(f"am instrument ended with {ended}")
    passed = re.search(r"^OK \(1 test\)\s*$", output, re.MULTILINE)
    if passed and not reasons:
        return None
    if not reasons:
        reasons.append("no test started" if not statuses else 'no "OK (1 test)" line in the output')
        if result.get("stream"):
            reasons.append(result["stream"])
    return "\n".join(reasons)


def capture(console, label):
    try:
        with (ARTIFACTS / label).open("wb") as out:
            command = ("exec-out", "screencap", "-p") if label.endswith(".png") else ("logcat", "-d", "-v", "threadtime")
            try:
                adb(*command, stdout=out, stderr=subprocess.DEVNULL, timeout=10)
                return
            except (OSError, subprocess.SubprocessError):
                out.seek(0)
                out.truncate()
            if label.endswith(".png"):
                result = serial_shell(console, "sh", "-c", "screencap -p | base64", timeout=20)
                # Keep only the encoded lines: screencap can print a warning of its own.
                encoded = "".join(line for line in result.splitlines()
                                  if re.fullmatch(r"[A-Za-z0-9+/]+={0,2}", line))
                out.write(base64.b64decode(encoded, validate=True))
            else:
                out.write(serial_shell(console, "logcat", "-d", "-v", "threadtime", "-t", "5000", timeout=20).encode())
    except (EOFError, OSError, RuntimeError, ValueError, subprocess.SubprocessError) as exc:
        print(f"Unable to collect {label}: {exc}", flush=True)


# What decides whether a sync can run: the network's capabilities (VALIDATED, private DNS)
# and the app's jobs with their unsatisfied constraints and stop reasons.
DIAGNOSTICS = {
    "connectivity.txt": ("dumpsys", "connectivity"),
    "jobscheduler.txt": ("dumpsys", "jobscheduler", PACKAGE),
    # Outgoing and incoming SMS are logged only in the radio buffer.
    "radio.txt": ("logcat", "-b", "radio", "-d", "-v", "threadtime", "-t", "5000"),
}
# WorkManager's DiagnosticsReceiver logs every work request's state to logcat (WM-DiagnosticsWrkr).
# `cmd activity` is native, so it also works from the serial console without the ART classpaths.
# As root: the lock's DISALLOW_DEBUGGING_FEATURES makes Android refuse broadcasts from the shell
# user ("Shell does not have permission to access user 0"); the dumps above do not need it.
WORK_DIAGNOSTICS = ("su", "0", "cmd", "activity", "broadcast", "-a", "androidx.work.diagnostics.REQUEST_DIAGNOSTICS", "-p", PACKAGE)


def device_command(console, *command, timeout=20, name=None):
    # Device Owner policy disables adb; the serial console still answers.
    try:
        return adb("shell", *command, text=True, stdout=subprocess.PIPE,
                   stderr=subprocess.STDOUT, timeout=timeout).stdout
    except (OSError, subprocess.SubprocessError):
        return serial_shell(console, *command, timeout=timeout, name=name)


def collect_diagnostics(console, settle=3):
    for label, command in DIAGNOSTICS.items():
        try:
            (ARTIFACTS / label).write_text(device_command(console, *command), encoding="utf-8")
        except (EOFError, OSError, RuntimeError, ValueError, subprocess.SubprocessError) as exc:
            print(f"Unable to collect {label}: {exc}", flush=True)
    try:
        device_command(console, *WORK_DIAGNOSTICS, name="cmd activity broadcast (work diagnostics)")
        time.sleep(settle)  # The diagnostics worker logs asynchronously; logcat is captured next.
    except (EOFError, OSError, RuntimeError, ValueError, subprocess.SubprocessError) as exc:
        print(f"Unable to request WorkManager diagnostics: {exc}", flush=True)


def wait_until(description, probe, timeout, interval=0.5):
    # Polls a readiness signal. `probe` returns (ready, what it saw); the error names the last sighting.
    began = time.monotonic()
    seen = "nothing yet"
    while True:
        try:
            ready, seen = probe()
        except (OSError, ValueError, subprocess.SubprocessError) as exc:
            ready, seen = False, f"{type(exc).__name__}: {exc}"
        waited = time.monotonic() - began
        if ready:
            print(f"Ready after {waited:.1f} s: {description} ({seen})", flush=True)
            return seen
        if waited >= timeout:
            raise RuntimeError(f"Timed out after {timeout:g} s waiting for {description}; last seen: {seen}")
        time.sleep(interval)


def default_network(connectivity):
    # `dumpsys connectivity` names the default network's netId, or "none" while there is none.
    match = re.search(r"^\s*Active default network: (\S+)", connectivity, re.MULTILINE)
    if not match:
        return False, "no default network line in dumpsys connectivity"
    return match[1] != "none", match[0].strip()


def voice_service(registry):
    # The current state per SIM slot; the registry's event log below it also holds old states.
    states = re.findall(r"^\s*mServiceState=\{mVoiceRegState=(\d+)\((\w+)\)", registry, re.MULTILINE)
    if not states:
        return False, "no mServiceState in dumpsys telephony.registry"
    return ("0", "IN_SERVICE") in states, ", ".join(f"voice {code}({name})" for code, name in states)


def await_device_ready(timeout=120):
    # The emulator answers adb before its network and modem are ready. The
    # guest reaches the server through the default network, and an SMS sent while the modem
    # is out of service is dropped without a loopback.
    wait_until("the emulator's default network", lambda: default_network(shell("dumpsys", "connectivity")), timeout)
    wait_until("the emulator modem in service",
               lambda: voice_service(shell("dumpsys", "telephony.registry")), timeout)


def server_health(port):
    with urlopen(f"http://127.0.0.1:{port}/api/health", timeout=5) as response:
        body = json.load(response)
    return body.get("ok") is True, f"ok={body.get('ok')} db={body.get('db')}"


def ensure_server(server, port, timeout=30):
    # Before each flow: the server process is alive and answers its health check on the host.
    def probe():
        if server.poll() is not None:
            raise RuntimeError(f"Test server exited with code {server.returncode}; see server.log")
        return server_health(port)
    wait_until(f"the test server on port {port}", probe, timeout)


def run_flows(port, token, console, check_server=lambda: None):
    if shell("getprop", "ro.kernel.qemu").strip() != "1":
        raise RuntimeError("Select a disposable Android emulator")
    serial = adb("get-serialno", text=True, stdout=subprocess.PIPE).stdout.strip()
    match = re.fullmatch(r"emulator-(5[0-9]{3})", serial)
    if not match:
        raise RuntimeError("Select an emulator by its console-port serial")
    await_device_ready()
    # The parent's number is the emulator's own SIM number, so the child's SMS loops back.
    parent_number = f"+{modem_number()}"
    if shell("getprop", "init.svc.console").strip() != "running":
        # Android 10 labels the emulator UART as a generic serial device; init
        # needs the console label to open it. Keep SELinux enforcing.
        shell("su", "0", "chcon", "u:object_r:console_device:s0", "/dev/ttyS0")
        shell("su", "0", "start", "console")
    probe_console(console)
    android = ROOT / "android"
    adb("install", "-g", str(android / "app/build/outputs/apk/github/debug/app-github-debug.apk"))
    adb("install", str(android / "app/build/outputs/apk/androidTest/github/debug/app-github-debug-androidTest.apk"))
    adb("install", str(android / "e2e-fixture/build/outputs/apk/debug/e2e-fixture-debug.apk"))
    shell("input", "keyevent", "KEYCODE_WAKEUP")
    shell("wm", "dismiss-keyguard")
    shell("svc", "power", "stayon", "true")
    for setting in ("window_animation_scale", "transition_animation_scale", "animator_duration_scale"):
        shell("settings", "put", "global", setting, "0")
    shell("settings", "put", "global", "auto_time", "0")
    shell("settings", "put", "global", "private_dns_mode", "off")
    check_server()
    instrument("LightModeFlow", port, token)

    shell("settings", "delete", "secure", "enabled_accessibility_services")
    shell("settings", "put", "secure", "accessibility_enabled", "0")
    if "Success" not in shell("pm", "clear", PACKAGE):
        raise RuntimeError("Could not reset Plainphone before Device Owner enrollment")
    # Grant roles on the fresh test phone before Device Owner applies the restrictions.
    shell("cmd", "role", "add-role-holder", "android.app.role.SMS", PACKAGE)
    shell("cmd", "role", "add-role-holder", "android.app.role.DIALER", PACKAGE)
    system_pid = shell("su", "0", "pidof", "system_server").strip()
    if not re.fullmatch(r"[1-9][0-9]*", system_pid):
        raise RuntimeError("Could not locate Android's running system process")
    # The serial console starts before Android loads the ART classpaths and
    # switches mount namespaces. Match the runtime environment of the adb shell.
    classpaths = "/data/local/tmp/plainphone-art.env"
    with tempfile.NamedTemporaryFile(mode="w") as environment:
        for name in ("BOOTCLASSPATH", "DEX2OATBOOTCLASSPATH"):
            try:
                value = shell("printenv", name).strip()
            except subprocess.CalledProcessError:
                continue
            environment.write(f"export {name}={shlex.quote(value)}\n")
        environment.flush()
        adb("push", environment.name, classpaths)
    android_runtime = (
        "su", "0", "nsenter", f"--mount=/proc/{system_pid}/ns/mnt", "--",
        "sh", "-c", f'. {classpaths}; exec "$@"', "sh",
    )
    # am instrument force-stops the app this starts for its admin-enabled broadcast,
    # so DeviceOwnerFlow replays that broadcast before it opens the pairing screen.
    serial_shell(console, *android_runtime, "dpm", "set-device-owner", f"{PACKAGE}/.PlainphoneAdminReceiver",
                 name="dpm set-device-owner")
    stop = Event()
    with ThreadPoolExecutor(max_workers=1) as executor:
        commands = executor.submit(serve_console, port, token, stop, serial)
        try:
            check_server()
            instrument("DeviceOwnerFlow", port, token, console, android_runtime, parent_number=parent_number)
        finally:
            stop.set()
        # Raises what stopped the console runner, if anything did.
        commands.result(timeout=15)


CONSOLE_NUMBER = re.compile(r"\+?[0-9]{3,15}")


def console_command(args):
    # The device may ask for an SMS or an incoming call from a number, and nothing else
    # the emulator console can do (the test server checks the same).
    if (len(args) == 4 and args[:2] == ["sms", "send"] and CONSOLE_NUMBER.fullmatch(args[2])
            and re.fullmatch(r"[A-Za-z0-9 .,!?-]{1,140}", args[3])):
        return ("emu", *args)
    if len(args) == 3 and args[:2] == ["gsm", "call"] and CONSOLE_NUMBER.fullmatch(args[2]):
        return ("emu", *args)
    raise ValueError(f"Not an emulator console command the device may ask for: {args!r}")


def serve_console(port, token, stop, serial, poll=0.25):
    # Runs, in order, the emulator console commands the device queues on the test server, so an
    # SMS or a call from another number reaches the phone through the emulated modem.
    base = f"http://127.0.0.1:{port}/e2e/console"
    headers = {"Authorization": f"Bearer {token}"}
    while not stop.is_set():
        with urlopen(Request(f"{base}/next", headers=headers), timeout=5) as response:
            command = json.load(response) if response.status == 200 else None
        if command is None:
            stop.wait(poll)
            continue
        try:
            output = adb("-s", serial, *console_command(command["args"]),
                         text=True, stdout=subprocess.PIPE, stderr=subprocess.STDOUT).stdout
        except (OSError, ValueError, subprocess.SubprocessError) as error:
            # The device asserts on the output, so it fails with this message.
            output = f"harness error: {error}"
        body = json.dumps({"output": output}).encode()
        try:
            with urlopen(Request(f"{base}/{command['id']}", data=body, method="POST",
                                 headers={**headers, "Content-Type": "application/json"}), timeout=5):
                pass
        except HTTPError as error:
            if error.code != 404:
                raise
            # The device stopped waiting (its request already got a 504); keep serving the next ones.
            print(f"console command {command['id']} {command['args'][:2]} finished after the device gave up",
                  flush=True)


# `logcat -v threadtime`: date, time, pid, tid, level, tag: message.
LOGCAT_LINE = re.compile(r"^\S+ \S+\s+(\d+)\s+\d+ [VDIWEF] (.*?)\s*: (.*)$")
APP_PROCESS = re.compile(r"org\.plainphone\.")
DEATH = re.compile(r"died|kill|crash|ANR in|force stopping|signal|tombstone", re.IGNORECASE)


def app_deaths(logcat, report_lines=40, limit=120):
    """Logcat lines on how a Plainphone process ended: Java and native crash reports, kills, ANRs."""
    # Numbered lines, so reports that close late still come out in logcat order.
    found = []
    # The crash reports being read, by pid and tag: their lines, and whether they are Plainphone's
    # (None until a Java report's "Process:" line says which process crashed). Other processes
    # write between a report's lines, so only a new report from the same pid and tag ends one.
    reports = {}

    def close(key):
        report = reports.pop(key, None)
        if report and report["ours"]:
            found.extend(report["lines"])

    for number, line in enumerate(logcat.splitlines()):
        match = LOGCAT_LINE.match(line)
        if not match:
            continue
        pid, tag, message = match.groups()
        key = (pid, tag)
        if tag == "AndroidRuntime" and message.startswith("FATAL EXCEPTION"):
            close(key)
            reports[key] = {"lines": [(number, line)], "ours": None}
        elif tag == "DEBUG" and ">>>" in message:
            close(key)
            reports[key] = {"lines": [(number, line)], "ours": bool(APP_PROCESS.search(message))}
        elif key in reports:
            report = reports[key]
            if len(report["lines"]) <= report_lines:
                report["lines"].append((number, line))
            if report["ours"] is None and message.startswith("Process: "):
                report["ours"] = bool(APP_PROCESS.search(message))
        elif APP_PROCESS.search(message) and DEATH.search(message):
            found.append((number, line))
    for key in list(reports):
        close(key)
    return [line for _, line in sorted(found)][-limit:]


def report_app_deaths(path):
    # A test that started and never finished leaves its reason only in logcat; show it in the job log.
    try:
        deaths = app_deaths(path.read_text(encoding="utf-8", errors="replace"))
    except OSError:
        return
    if deaths:
        print(f"How Plainphone processes ended, from {path.name}:", *deaths, sep="\n", flush=True)
    else:
        print(f"No Plainphone crash, kill or ANR in {path.name}", flush=True)


def report_server(server, log, lines=30):
    # In the job log too, so a server that exited shows without downloading the artifact.
    log.flush()
    state = "still running" if server.poll() is None else f"exited with code {server.returncode}"
    tail = Path(log.name).read_text(encoding="utf-8", errors="replace").splitlines()[-lines:]
    print(f"Test server {state}. Last lines of server.log:", *tail, sep="\n", flush=True)


def main():
    ARTIFACTS.mkdir(parents=True, exist_ok=True)
    environment = dict(os.environ, PORT="0", PLAINPHONE_EMULATOR_E2E="1")
    with (
        connect_console(serial_port()) as console,
        tempfile.TemporaryDirectory() as temp,
        (ARTIFACTS / "server.log").open("w") as log,
    ):
        fixture = Path(temp) / "server.json"
        with subprocess.Popen(
            ["node", "--import", "tsx", "test/e2e/phone-sync-server.ts", str(fixture)],
            cwd=ROOT / "server", env=environment, stdout=log, stderr=subprocess.STDOUT,
        ) as server:
            try:
                for _ in range(120):
                    if fixture.exists() and fixture.stat().st_size:
                        break
                    if server.poll() is not None:
                        raise RuntimeError("Test server exited before writing the fixture")
                    time.sleep(1)
                else:
                    raise RuntimeError("Test server was not ready after 120 seconds")
                config = json.loads(fixture.read_text(encoding="utf-8"))
                port = int(config["url"].rsplit(":", 1)[1])
                run_flows(port, config["parentToken"], console, lambda: ensure_server(server, port))
            except Exception as error:
                print(error, flush=True)
                report_server(server, log)
                capture(console, "screen.png")
                collect_diagnostics(console)
                capture(console, "logcat.txt")
                report_app_deaths(ARTIFACTS / "logcat.txt")
                raise
            finally:
                server.terminate()
                try:
                    server.wait(timeout=15)
                except subprocess.TimeoutExpired:
                    server.kill()
                    server.wait()


if __name__ == "__main__":
    main()
