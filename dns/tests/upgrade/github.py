# SPDX-License-Identifier: Apache-2.0
"""Stand-ins for the upgrade test. Standard library only.

  github.py files   raw.githubusercontent.com as it was: serves the lists in /files, until /state/gone exists (404)
  github.py proxy   in front of AdGuard's admin API: refuses to remove a list while /state/refuse exists
"""
import http.client
import os
import ssl
import sys
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer


class Files(BaseHTTPRequestHandler):
    def do_GET(self):
        path = "/files/" + os.path.basename(self.path.split("?")[0])
        if os.path.exists("/state/gone") or not os.path.isfile(path):
            self.send_error(404)
            return
        self.send_response(200)
        self.send_header("Content-Type", "text/plain; charset=utf-8")
        self.send_header("Content-Length", str(os.path.getsize(path)))
        self.end_headers()
        with open(path, "rb") as fh:
            while chunk := fh.read(1 << 16):
                self.wfile.write(chunk)

    def log_message(self, fmt, *args):
        print("github", fmt % args, flush=True)


class Proxy(BaseHTTPRequestHandler):
    def _pass(self):
        body = self.rfile.read(int(self.headers.get("Content-Length") or 0))
        if self.path.startswith("/control/filtering/remove_url") and os.path.exists("/state/refuse"):
            print("proxy: refused to remove a list", flush=True)
            self.send_error(500, "refused by the test")
            return
        conn = http.client.HTTPConnection("adguard", 3000, timeout=120)
        headers = {k: v for k, v in self.headers.items() if k.lower() not in ("host", "connection", "content-length")}
        try:
            conn.request(self.command, self.path, body or None, headers)
            answer = conn.getresponse()
            data = answer.read()
        except OSError as exc:
            self.send_error(502, str(exc))
            return
        self.send_response(answer.status)
        self.send_header("Content-Type", answer.getheader("Content-Type") or "text/plain")
        self.send_header("Content-Length", str(len(data)))
        self.end_headers()
        self.wfile.write(data)

    do_GET = do_POST = do_PUT = do_DELETE = _pass

    def log_message(self, *args):
        pass


if sys.argv[1] == "files":
    server = ThreadingHTTPServer(("0.0.0.0", 443), Files)
    context = ssl.SSLContext(ssl.PROTOCOL_TLS_SERVER)
    context.load_cert_chain("/certs/github.crt", "/certs/github.key")
    server.socket = context.wrap_socket(server.socket, server_side=True)
else:
    server = ThreadingHTTPServer(("0.0.0.0", 3000), Proxy)
server.serve_forever()
