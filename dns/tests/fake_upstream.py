# SPDX-License-Identifier: Apache-2.0
# Copyright 2026 The Plainphone authors
"""A local stand-in for the DNS servers on the internet. Standard library only.

In dns/tests/run-stack.sh it answers DNS-over-HTTPS under the names of the real upstreams, so AdGuard
Home runs with the upstreams from ppdns/config.py and never leaves the machine for an answer. The unit
tests use the DNS-over-TLS half to check ppdns/dot.py.

Each name can be told to misbehave: "stall" takes the query and never answers, "badcert" presents a
certificate nobody trusts. The control port sets that and lists the queries that arrived.
"""

from __future__ import annotations

import base64
import hashlib
import json
import os
import re
import socket
import socketserver
import ssl
import struct
import subprocess
import sys
import threading
import urllib.parse
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer

from ppdns import config, dot, lists

MAIN = ["dns10.quad9.net"]
FALLBACK = ["cloudflare-dns.com"]
RETIRED = ["dns.mullvad.net"]  # closed: takes a query and never answers
HOSTS = MAIN + FALLBACK
MODES = ("ok", "stall", "badcert")

# AdGuard downloads its lists by name through these upstreams, so these get their real addresses.
LIST_HOSTS = {urllib.parse.urlsplit(source.url).hostname for source in lists.SOURCES}


def make_cert(directory: str, name: str, hosts: list[str]) -> tuple[str, str]:
    """A self-signed certificate for the hosts. Trusted only by whoever is given the .crt."""
    crt, key = os.path.join(directory, f"{name}.crt"), os.path.join(directory, f"{name}.key")
    subprocess.run(
        ["openssl", "req", "-x509", "-newkey", "ec", "-pkeyopt", "ec_paramgen_curve:P-256", "-nodes", "-days", "30",
         "-subj", f"/CN={name}", "-addext", "subjectAltName=" + ",".join(f"DNS:{h}" for h in hosts),
         "-keyout", key, "-out", crt],
        check=True, capture_output=True,
    )
    return crt, key


def address_for(name: str) -> str:
    """The made-up address of a name: always the same, and in a range nobody uses (RFC 2544)."""
    digest = hashlib.sha256(name.lower().encode()).digest()
    return f"198.18.{digest[0]}.{digest[1]}"


def respond(query: bytes) -> bytes:
    """An A record for every name, except that `nxdomain.` names do not exist and `zero.` names are blocked."""
    name, end = dot._read_name(query, 12)
    name = name.lower()
    qtype = struct.unpack(">H", query[end:end + 2])[0]
    addresses: list[str] = []
    rcode = 3 if name.startswith("nxdomain.") else 0
    if rcode == 0 and qtype == dot.TYPE_A:
        if name in LIST_HOSTS:
            addresses = sorted({info[4][0] for info in socket.getaddrinfo(name, 443, socket.AF_INET, socket.SOCK_STREAM)})
        else:
            addresses = ["0.0.0.0" if name.startswith("zero.") else address_for(name)]
    header = query[:2] + struct.pack(">HHHHH", 0x8180 | rcode, 1, len(addresses), 0, 0)
    records = b"".join(b"\xc0\x0c" + struct.pack(">HHIH", dot.TYPE_A, 1, 60, 4) + socket.inet_aton(a) for a in addresses)
    return header + query[12:end + 4] + records


class State:
    def __init__(self, good: tuple[str, str], bad: tuple[str, str], hosts: list[str]):
        self.lock = threading.Lock()
        self.modes = {host: "stall" if host in RETIRED else "ok" for host in hosts}
        self.queries: list[dict] = []  # {"host", "name"} for each query that got through TLS
        self.refused: list[str] = []  # hosts whose certificate the other side turned down
        self.changed = threading.Event()  # replaced on every change of mode
        self.connections: set[socket.socket] = set()
        self._bad = self._context(bad)
        self.context = self._context(good)
        self.context.sni_callback = self._choose_certificate

    @staticmethod
    def _context(pair: tuple[str, str]) -> ssl.SSLContext:
        context = ssl.SSLContext(ssl.PROTOCOL_TLS_SERVER)
        context.load_cert_chain(*pair)
        # A resumed session would go on without looking at the certificate again.
        context.options |= ssl.OP_NO_TICKET
        context.num_tickets = 0
        return context

    def _choose_certificate(self, conn, host, _context):
        conn.wanted_host = host or ""
        if self.modes.get(host) == "badcert":
            conn.context = self._bad

    def set_modes(self, modes: dict[str, str]) -> None:
        for host, mode in modes.items():
            if host not in self.modes or mode not in MODES:
                raise ValueError(f"{host}: {mode}")
        with self.lock:
            self.modes.update(modes)
            self.changed.set()
            self.changed = threading.Event()
            open_now, self.connections = self.connections, set()
        # A connection from before would go on under the old certificate.
        for conn in open_now:
            try:
                conn.shutdown(socket.SHUT_RDWR)
            except OSError:
                pass

    def answer(self, host: str, query: bytes) -> bytes | None:
        """None: say nothing and hang up, after the stall."""
        with self.lock:
            self.queries.append({"host": host, "name": dot._read_name(query, 12)[0].lower()})
            stalled, changed = self.modes.get(host) == "stall", self.changed
        if stalled:
            changed.wait(120)
            return None
        return respond(query)


class TlsServer(socketserver.ThreadingTCPServer):
    allow_reuse_address = True
    daemon_threads = True

    def __init__(self, address, handler, state: State):
        self.state = state
        super().__init__(address, handler)

    def finish_request(self, request, client_address):
        # In the connection's own thread: a slow handshake must not hold up the others.
        request.settimeout(150)
        conn = self.state.context.wrap_socket(request, server_side=True, do_handshake_on_connect=False)
        try:
            conn.do_handshake()
            with self.state.lock:
                self.state.connections.add(conn)
            self.RequestHandlerClass(conn, client_address, self)
        except ssl.SSLError as exc:
            if "ALERT" in str(exc).upper():
                with self.state.lock:
                    self.state.refused.append(getattr(conn, "wanted_host", ""))
        except OSError:
            pass
        finally:
            with self.state.lock:
                self.state.connections.discard(conn)
            conn.close()


class Doh(BaseHTTPRequestHandler):
    """RFC 8484, GET and POST."""

    protocol_version = "HTTP/1.1"

    def _reply(self, query: bytes) -> None:
        body = self.server.state.answer(self.headers.get("Host", "").split(":")[0], query)
        if body is None:
            self.close_connection = True
            return
        self.send_response(200)
        self.send_header("Content-Type", "application/dns-message")
        self.send_header("Content-Length", str(len(body)))
        self.end_headers()
        self.wfile.write(body)

    def do_GET(self):
        url = urllib.parse.urlsplit(self.path)
        encoded = urllib.parse.parse_qs(url.query).get("dns", [""])[0]
        if url.path != "/dns-query" or not encoded:
            self.send_error(400)
            return
        self._reply(base64.urlsafe_b64decode(encoded + "=" * (-len(encoded) % 4)))

    def do_POST(self):
        self._reply(self.rfile.read(int(self.headers.get("Content-Length") or 0)))

    def log_message(self, *args):
        pass


class Dot(socketserver.BaseRequestHandler):
    """RFC 7858: each message has its length in front."""

    def handle(self):
        while True:
            try:
                length = struct.unpack(">H", dot._recv_exact(self.request, 2))[0]
                query = dot._recv_exact(self.request, length)
            except ConnectionError:
                return
            body = self.server.state.answer(getattr(self.request, "wanted_host", ""), query)
            if body is None:
                return
            self.request.sendall(struct.pack(">H", len(body)) + body)


class Control(BaseHTTPRequestHandler):
    """GET / shows the state. PUT / takes {"host": "mode"} and forgets the queries so far."""

    def _show(self) -> None:
        state = self.server.state
        with state.lock:
            body = json.dumps({"modes": state.modes, "queries": state.queries, "refused": state.refused}).encode()
        self.send_response(200)
        self.send_header("Content-Length", str(len(body)))
        self.end_headers()
        self.wfile.write(body)

    do_GET = _show

    def do_PUT(self):
        state = self.server.state
        try:
            state.set_modes(json.loads(self.rfile.read(int(self.headers["Content-Length"]))))
        except ValueError as exc:
            self.send_error(400, str(exc))
            return
        with state.lock:
            state.queries.clear()
            state.refused.clear()
        self._show()

    def log_message(self, *args):
        pass


def use_local_bootstrap(path: str) -> None:
    """Point AdGuard's bootstrap at Docker's DNS, which knows this container by the upstreams' names.

    The retired upstreams and the old wait are put back in, so the stack starts as an install from before
    they closed and ppdns has to change both. Everything else in the first AdGuardHome.yaml is what ppdns writes for a
    real server.
    """
    with open(path, encoding="utf-8") as fh:
        text = fh.read()
    if "- 127.0.0.11\n" in text:
        return
    head, rest = text.split("  bootstrap_dns:\n", 1)
    block, tail = rest.split("  fallback_dns:\n", 1)
    head = head.replace("  upstream_dns:\n", "  upstream_dns:\n" + "".join(f"    - https://{h}/dns-query\n" for h in RETIRED), 1)
    if not all(line.startswith("    - ") for line in block.splitlines()):
        raise SystemExit(f"unexpected bootstrap_dns in {path}: {block!r}")
    tail = re.sub(r"(?m)^  upstream_timeout: \w+$", f"  upstream_timeout: {config.OLD_UPSTREAM_TIMEOUT}s", tail)
    with open(path, "w", encoding="utf-8") as fh:
        fh.write(f"{head}  bootstrap_dns:\n    - 127.0.0.11\n  fallback_dns:\n{tail}")


def main() -> None:
    if sys.argv[1] == "certs":
        os.makedirs(sys.argv[2], exist_ok=True)
        for name in ("good", "bad"):
            make_cert(sys.argv[2], name, HOSTS + RETIRED)
    elif sys.argv[1] == "bootstrap":
        use_local_bootstrap(sys.argv[2])
    else:
        certs = sys.argv[2]
        good, bad = ((f"{certs}/{name}.crt", f"{certs}/{name}.key") for name in ("good", "bad"))
        state = State(good, bad, HOSTS + RETIRED)
        doh = TlsServer(("0.0.0.0", 443), Doh, state)
        threading.Thread(target=doh.serve_forever, daemon=True).start()
        control = ThreadingHTTPServer(("0.0.0.0", 8080), Control)
        control.state = state
        control.serve_forever()


if __name__ == "__main__":
    main()
