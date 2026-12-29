"""Loopback-only WebView test site. Forward tcp:18731 with adb reverse."""

from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer
from time import sleep


class Fixture(BaseHTTPRequestHandler):
    def log_message(self, *_):
        pass

    def do_GET(self):
        if self.path == "/" and "application/atom+xml" in self.headers.get("Accept", ""):
            # Exercise the wizard's "Open browser" action with a simulated challenge.
            self.send_response(403)
            self.send_header("cf-mitigated", "challenge")
            body = b""
        elif self.path == "/slow.svg":
            sleep(1.2)
            self.send_response(200)
            self.send_header("Content-Type", "image/svg+xml")
            body = b'<svg xmlns="http://www.w3.org/2000/svg" width="96" height="32"><rect width="96" height="32" fill="green"/></svg>'
        elif self.path in ("/go", "/hop"):
            self.send_response(302)
            self.send_header("Location", "/hop" if self.path == "/go" else "/chapter")
            body = b""
        elif self.path in ("/", "/chapter"):
            chapter = self.path == "/chapter"
            self.send_response(200)
            self.send_header("Content-Type", "text/html; charset=utf-8")
            heading = "Chapter" if chapter else "Catalog"
            rows = "".join(f"<p>{i:03d} &middot; {heading}</p>" for i in range(500))
            body = f"""<!doctype html><meta name="viewport" content="width=device-width">
            <title>{heading}</title><style>
            body {{margin:0;background:#eee;font:20px sans-serif}}
            nav {{position:sticky;top:0;height:174px;background:#ffc83d}}
            a {{display:block;padding-top:120px;height:54px}}
            p {{margin:0;height:79px;border-top:1px solid #137}}
            </style><nav><a href="/go">Open chapter</a>
            <img style="position:absolute;right:0;top:0" width="96" height="32" src="/slow.svg"></nav>
            <input placeholder="Keyboard test">{rows}
            <script>setTimeout(()=>document.title+=' (ready)',600)</script>""".encode()
        elif self.path == "/failure":
            self.send_error(503)
            return
        else:
            self.send_error(404)
            return
        self.send_header("Cache-Control", "no-store")
        self.send_header("Content-Length", str(len(body)))
        self.end_headers()
        self.wfile.write(body)


if __name__ == "__main__":
    ThreadingHTTPServer(("127.0.0.1", 18731), Fixture).serve_forever()
