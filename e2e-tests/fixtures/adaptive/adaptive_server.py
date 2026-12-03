#!/usr/bin/env python3
"""Static server plus the demo invoice API and a stub compiler endpoint speaking CompilerWire."""

import argparse
import http.server
import json
import time
from urllib.parse import urlsplit

INVOICES = [
    {"id": "INV-1042", "customer": "Northwind Traders", "amount": 1280, "daysOverdue": 12},
    {"id": "INV-1043", "customer": "Contoso Ltd", "amount": 430, "daysOverdue": 3},
    {"id": "INV-1044", "customer": "Fabrikam Inc", "amount": 2650, "daysOverdue": 0},
    {"id": "INV-1045", "customer": "Adventure Works", "amount": 760, "daysOverdue": 27},
    {"id": "INV-1046", "customer": "Tailspin Toys", "amount": 95, "daysOverdue": 0},
]


class Handler(http.server.SimpleHTTPRequestHandler):
    protocol_version = "HTTP/1.1"
    compile_calls = 0

    def log_message(self, *args):
        pass

    def _json(self, status, payload):
        body = json.dumps(payload).encode()
        self.send_response(status)
        self.send_header("Content-Type", "application/json")
        self.send_header("Content-Length", str(len(body)))
        self.send_header("Cache-Control", "no-store")
        self.end_headers()
        self.wfile.write(body)

    def do_GET(self):
        path = urlsplit(self.path).path
        if path == "/api/invoices":
            return self._json(200, INVOICES)
        if path == "/api/aging":
            time.sleep(0.4)
            return self._json(200, "3 invoices over 10 days")
        if path == "/api/stats":
            return self._json(200, {"compileCalls": Handler.compile_calls})
        return super().do_GET()

    def do_POST(self):
        path = urlsplit(self.path).path
        if path != "/api/adaptive/compile":
            return self._json(404, {})
        Handler.compile_calls += 1
        length = int(self.headers.get("Content-Length", "0"))
        wire = json.loads(self.rfile.read(length) or b"{}")
        request = wire.get("request", {})
        if request.get("type") == "routine":
            return self._json(200, {"type": "compiled", "draft": {"label": "Overdue export", "steps": request["steps"]}})
        text = request.get("text", "").lower()
        if "slack" in text:
            return self._json(200, {"type": "unsupported", "userMessage": "Slack isn't connected yet — request logged.", "missingCapability": "slack"})
        if "remind" in text and "500" in text:
            return self._json(200, {"type": "compiled", "draft": {"label": "Remind Overdue >$500", "steps": [
                {"actionId": "filter.overdue", "params": {}},
                {"actionId": "remind.overdue", "params": {"minAmount": 500}},
            ]}})
        return self._json(200, {"type": "unsupported", "userMessage": "That isn't something this app can do yet."})


if __name__ == "__main__":
    parser = argparse.ArgumentParser()
    parser.add_argument("--port", type=int, required=True)
    parser.add_argument("--directory", required=True)
    args = parser.parse_args()
    handler = lambda *a, **k: Handler(*a, directory=args.directory, **k)
    http.server.ThreadingHTTPServer(("127.0.0.1", args.port), handler).serve_forever()
