#!/usr/bin/env python3
"""Proxy de desarrollo entre el teléfono y el backend de Saldito.

Escucha en loopback y reenvía a `SALDITO_UPSTREAM`, guardando una línea por petición con el cuerpo
completo del cable y la respuesta de `propose`/`chat`. Es lo que permitió ver el bug del ×100: el
`weeklyBalanceCents` del hecho y el importe del resumen.
"""
import http.server
import os
import time
import urllib.error
import urllib.request

PORT = int(os.environ.get("SALDITO_PORT", "8081"))
UPSTREAM = os.environ.get("SALDITO_UPSTREAM", "http://127.0.0.1:8080")
LOG = os.environ.get("SALDITO_LOG", "/tmp/saldito-wire.log")
RESP = os.environ.get("SALDITO_RESP", "/tmp/saldito-wire-resp.log")


class H(http.server.BaseHTTPRequestHandler):
    def log_message(self, *a):
        pass

    def _fwd(self, method):
        n = int(self.headers.get("Content-Length", 0) or 0)
        body = self.rfile.read(n) if n else None
        if body:
            with open(LOG, "ab") as f:
                f.write(time.strftime("%H:%M:%S ").encode() + self.path.encode() + b" " + body + b"\n")
        headers = {k: v for k, v in self.headers.items() if k.lower() not in ("host", "content-length")}
        req = urllib.request.Request(UPSTREAM + self.path, data=body, headers=headers, method=method)
        try:
            with urllib.request.urlopen(req, timeout=180) as r:
                data, code = r.read(), r.status
        except urllib.error.HTTPError as e:
            data, code = e.read(), e.code
        if any(p in self.path for p in ("propose", "chat")):
            with open(RESP, "ab") as f:
                f.write(time.strftime("%H:%M:%S ").encode() + self.path.encode() + b" " + data + b"\n")
        self.send_response(code)
        self.send_header("Content-Type", "application/json")
        self.send_header("Content-Length", str(len(data)))
        self.end_headers()
        self.wfile.write(data)

    def do_POST(self):
        self._fwd("POST")

    def do_GET(self):
        self._fwd("GET")


if __name__ == "__main__":
    http.server.ThreadingHTTPServer(("127.0.0.1", PORT), H).serve_forever()
