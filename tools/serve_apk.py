"""Temporary single-APK download endpoint, bound only to a Tailscale IPv4 address.

Run on the user's server for an explicitly requested APK delivery. Not needed to
build or use Navify. Does not serve a directory, music, credentials or source.
"""
import argparse
import hashlib
import html
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer
import ipaddress
from pathlib import Path
import re
import time
from urllib.parse import unquote, urlsplit

parser = argparse.ArgumentParser()
parser.add_argument('--apk', required=True)
parser.add_argument('--bind', required=True)
parser.add_argument('--port', type=int, default=8877)
parser.add_argument('--hours', type=int, default=24)
args = parser.parse_args()
address = ipaddress.ip_address(args.bind)
if address not in ipaddress.ip_network('100.64.0.0/10'):
    raise SystemExit('Bind must be the server\'s Tailscale IPv4 address, not all interfaces')
apk = Path(args.apk).resolve()
if not apk.is_file() or not re.fullmatch(r'[A-Za-z0-9_.-]+\.apk', apk.name):
    raise SystemExit('Provide one existing APK with a safe filename')
digest = hashlib.sha256(apk.read_bytes()).hexdigest()
page = ('<!doctype html><html><meta name="viewport" content="width=device-width,initial-scale=1">'
        '<title>Navify download</title><body style="background:#0b0f12;color:white;font-family:system-ui;padding:32px">'
        '<h1>Navify</h1><p>Personal Android test build. Requires your own Navidrome login.</p>'
        '<p><a style="color:#2be3a7" href="/' + html.escape(apk.name) + '">Download Android APK</a></p>'
        '<p>Private Tailscale delivery. This endpoint expires automatically.</p><p>SHA-256:</p>'
        '<code style="overflow-wrap:anywhere">' + digest + '</code></body></html>').encode()


class DownloadHandler(BaseHTTPRequestHandler):
    def setup(self):
        super().setup()
        self.connection.settimeout(30)

    def do_HEAD(self):
        self.send_download(headers_only=True)

    def do_GET(self):
        self.send_download(headers_only=False)

    def send_download(self, headers_only):
        path = unquote(urlsplit(self.path).path)
        if path not in ('/', '/' + apk.name):
            self.send_error(404)
            return
        self.send_response(200)
        self.send_header('X-Content-Type-Options', 'nosniff')
        self.send_header('Cache-Control', 'private, no-store')
        if path == '/':
            self.send_header('Content-Type', 'text/html; charset=utf-8')
            self.send_header('Content-Length', str(len(page)))
            self.send_header('Content-Security-Policy', "default-src 'none'; style-src 'unsafe-inline'")
            self.end_headers()
            if not headers_only:
                self.wfile.write(page)
        else:
            self.send_header('Content-Type', 'application/vnd.android.package-archive')
            self.send_header('Content-Disposition', 'attachment; filename="' + apk.name + '"')
            self.send_header('Content-Length', str(apk.stat().st_size))
            self.end_headers()
            if not headers_only:
                try:
                    with apk.open('rb') as source:
                        for chunk in iter(lambda: source.read(1024 * 1024), b''):
                            self.wfile.write(chunk)
                except (BrokenPipeError, ConnectionResetError, TimeoutError):
                    pass


server = ThreadingHTTPServer((args.bind, args.port), DownloadHandler)
server.daemon_threads = True
server.timeout = 1
deadline = time.monotonic() + min(max(args.hours, 1), 168) * 3600
print('NAVIFY_PRIVATE_DOWNLOAD_READY', args.bind, args.port, apk.name, digest, flush=True)
try:
    while time.monotonic() < deadline:
        server.handle_request()
finally:
    server.server_close()
