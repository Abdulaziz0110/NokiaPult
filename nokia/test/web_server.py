# -*- coding: utf-8 -*-
"""Test serveri: haqiqiy pult.py + soxta saytlar (brauzer internetga chiqmasdan sinaladi)."""
import os
import sys
import threading
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer

sys.path.insert(0, os.path.join(os.path.dirname(os.path.abspath(__file__)), "..", "..", "server"))
import brauzer  # noqa: E402
import pult  # noqa: E402

PAGES = {
    "/": "<title>Sinov sayti</title><h1><a href='/xabar'>Bosh xabar: O'zbekiston terma jamoasi g'alaba qozondi</a></h1><p>Qisqa izoh matni.</p>"
         "<p><a href='/uzun'>Uzun maqola</a> va <a href='/yoq'>yo'q sahifa</a></p>",
    "/xabar": "<title>Bosh xabar</title><h1>O'zbekiston terma jamoasi g'alaba qozondi</h1><p>Maqola matni shu yerda. <a href='/'>Bosh sahifa</a></p>",
    "/uzun": "<title>Uzun maqola</title><h1>Uzun maqola</h1>" + "".join(
        "<p>%d-abzas. %s <a href='/xabar?%d'>havola %d</a></p>" % (i, "Matn so'zlari ketma-ket keladi. " * 6, i, i) for i in range(1, 31)),
}
SEARCH = ("<a class='result__a' href='%s/xabar'>Topilgan xabar</a><a class='result__snippet'>Izoh</a>"
          "<a class='result__a' href='%s/uzun'>Uzun maqola</a><a class='result__snippet'>Boshqa izoh</a>")


class Site(BaseHTTPRequestHandler):
    def log_message(self, *a):
        pass

    def do_GET(self):
        path = self.path.split("?")[0]
        page = PAGES.get(path)
        if path == "/q":
            base = "http://sinov.localhost:%d" % self.server.server_address[1]
            page = SEARCH % (base, base)
        body = (page or "yo'q").encode("utf-8")
        self.send_response(200 if page else 404)
        self.send_header("Content-Type", "text/html; charset=utf-8")
        self.send_header("Content-Length", str(len(body)))
        self.end_headers()
        self.wfile.write(body)


site = ThreadingHTTPServer(("127.0.0.1", 0), Site)
threading.Thread(target=site.serve_forever, daemon=True).start()
base = "http://127.0.0.1:%d" % site.server_address[1]
brauzer.CHECK = lambda url: None
brauzer.SEARCH = [base + "/q?q=%s"]
real_load = brauzer.load
# "sinov.uz" va "sinov.localhost" - soxta sayt
brauzer.load = lambda url: real_load(url.replace("http://sinov.uz", base).replace("http://sinov.localhost:%d" % site.server_address[1], base))
pult.main()
