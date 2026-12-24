# -*- coding: utf-8 -*-
import gzip
import threading
import unittest
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer
from urllib.parse import quote

import brauzer
import pult
from vositalar import ToolError

HOME = """<!DOCTYPE html><html><head><title> Sinov &amp; sayt </title><base href="/yangilik/"><style>p{}</style></head><body>
<header><a href="/">Logo</a><nav><ul><li><a href="/a">Sport</a><li><a href="/b">Fan</a></ul></nav></header>
<main><h1>Bosh  xabar</h1><p>Salom <b>dunyo</b>, <a href="1.html"><span>birinchi</span> <i>xabar</i></a>. Davomi&nbsp;bor.</p>
<p style="display: none">yashirin</p><script>var x = "<p>yo'q</p>";</script><div hidden>bu ham</div>
<ul><li>bir<li>ikki <a href="https://boshqa.uz/x?a=1&amp;b=2">tashqi</a></ul>
<table><tr><td>A</td><td>B</td></tr></table><pre>qator 1
qator 2</pre><a href="#yuqori">yuqoriga</a> <a href="javascript:x()">js</a> <a href="mailto:a@b.uz">pochta</a></main>
<footer>(c) 2026</footer></body></html>"""

DDG = """<html><body><div class="result results_links web-result"><h2 class="result__title">
<a rel="nofollow" class="result__a" href="//duckduckgo.com/l/?uddg=https%3A%2F%2Fkun.uz%2Fnews%2F1&amp;rut=abc">Ob-<b>havo</b> bugun</a></h2>
<a class="result__url" href="//duckduckgo.com/l/?uddg=https%3A%2F%2Fkun.uz%2Fnews%2F1">kun.uz</a>
<a class="result__snippet" href="//duckduckgo.com/l/?uddg=https%3A%2F%2Fkun.uz%2Fnews%2F1">Bugun <b>havo</b> ochiq.</a></div>
<div class="result"><a class="result__a" href="https://www.gazeta.uz/oz/">Gazeta</a><a class="result__snippet">Yangiliklar</a></div>
<div class="result--ad"><a class="result__a" href="https://duckduckgo.com/y.js?ad=1">Reklama</a></div></body></html>"""

BING = """<html><body><ol id="b_results"><li class="b_algo"><div class="t"><a href="https://x.uz/">rasm</a></div><h2><a href="https://daryo.uz/a">Daryo
 maqola</a></h2><div class="b_caption"><p>Izoh matni</p></div></li><li class="b_ad"><h2><a href="https://ad.uz">reklama</a></h2></li></ol></body></html>"""


MBING = """<ol id="b_results"><li class="b_algo"><div class="b_tpcn"><a class="tilk" href="https://a.uz/"><div>a.uz</div></a></div>
<div class="b_algoheader"><a href="https://www.bing.com/ck/a?!&amp;p=1&amp;u=a1aHR0cHM6Ly9hLnV6L3g&amp;ntb=1"><h2>Birinchi <strong>sahifa</strong></h2></a></div>
<div class="b_caption"><p class="b_lineclamp3">Izoh 🌡 bor</p></div></li><li class="b_algo"><h2><a href="/search?q=1">All</a></h2></li></ol>"""

START = """<div class="result"><a class="result-title result-link css-1" href="https://b.uz/"><style>.css-1{margin:0}</style><h2>Ob\u2013havo \u2018bugun\u2019</h2></a>
<style>.css-2{}</style><p class="css-2">Izoh <b>matni</b></p><p>boshqa</p></div><a class="result-title result-link" href="/clev?x=1"><h2>Reklama</h2></a>"""

RSS = """<?xml version="1.0"?><rss version="2.0"><channel><title>Yangiliklar &amp; xabarlar</title><link>https://a.uz/</link>
<item><title><![CDATA[Birinchi <b>xabar</b>]]></title><link>https://a.uz/1</link><description>&lt;p&gt;Qisqa &amp;amp; aniq&lt;/p&gt;</description></item>
<item><title>Ikkinchi</title><link>/2</link></item></channel></rss>"""


class Site(BaseHTTPRequestHandler):
    def log_message(self, *a):
        pass

    def reply(self, body, ctype="text/html; charset=utf-8", code=200, **head):
        self.send_response(code)
        self.send_header("Content-Type", ctype)
        for k, v in head.items():
            self.send_header(k.replace("_", "-"), v)
        self.send_header("Content-Length", str(len(body)))
        self.end_headers()
        self.wfile.write(body)

    def do_GET(self):
        p = self.path
        if p == "/":
            self.reply(HOME.encode())
        elif p == "/yangilik/1.html":
            self.reply(gzip.compress("<title>Bir</title><p>Birinchi maqola".encode()), Content_Encoding="gzip")
        elif p == "/uzun":
            self.reply(("<title>Uzun</title>" + "".join("<p>%d %s <a href='/h%d'>h%d</a></p>" % (i, "so'z " * 40, i, i) for i in range(60))).encode())
        elif p == "/kirill":
            self.reply("<html><head><meta charset=windows-1251><title>Привет</title></head><p>Текст страницы, который можно прочитать".encode("cp1251"), "text/html")
        elif p == "/ketish":
            self.reply(b"", code=302, Location="/yangilik/1.html")
        elif p == "/ichkariga":
            self.reply(b"", code=302, Location="http://ichki.local/")
        elif p == "/js":
            self.reply(b"<html><title>JS</title><div id=root></div><script>app()</script></html>")
        elif p == "/a.jar":
            self.reply(b"PK", "application/java-archive")
        elif p == "/r.txt":
            self.reply("bir\n\nikki\tuch".encode(), "text/plain")
        elif p == "/" + quote("o'zbek", safe="'") or p.startswith("/%D1%8F"):
            self.reply("<p>kirillcha yo'l ochildi va matni shu yerda turibdi".encode())
        elif p.startswith("/ddg"):
            self.reply(DDG.encode())
        elif p.startswith("/bing"):
            self.reply(BING.encode())
        elif p.startswith("/mbing"):
            self.reply(MBING.encode())
        elif p.startswith("/start"):
            self.reply(START.encode())
        elif p == "/react":
            self.reply(b"<title>R</title><div><template id=B:0></template>Kuting</div><div hidden id=\"S:0\"><p>Asosiy maqola matni</p></div><div hidden id=x>yo'q</div>")
        elif p == "/menyu":
            self.reply(("<title>M</title>" + "".join("<div><a href=/m%d>Bo'lim %d</a></div>" % (i, i) for i in range(7)) + "<h1><a href=/x>Asosiy xabar</a></h1><p>Asosiy xabar</p><p>Matn</p>").encode())
        elif p == "/royxat":
            self.reply("<div><a href=/1>Sport</a></div><h3><a href=/1>Katta sarlavha bir</a></h3><h3><a href=/2>Katta sarlavha ikki</a></h3><p><a href=/2>20:15</a></p>".encode())
        elif p == "/rss":
            self.reply(RSS.encode(), "application/rss+xml")
        elif p.startswith("/bosh"):
            self.reply(b"<html>captcha</html>")
        else:
            self.reply(b"yo'q", code=404)


class BrauzerTest(unittest.TestCase):
    @classmethod
    def setUpClass(cls):
        cls.srv = ThreadingHTTPServer(("127.0.0.1", 0), Site)
        threading.Thread(target=cls.srv.serve_forever, daemon=True).start()
        cls.base = "http://127.0.0.1:%d" % cls.srv.server_address[1]

    @classmethod
    def tearDownClass(cls):
        cls.srv.shutdown()
        cls.srv.server_close()

    def setUp(self):
        self.b = brauzer.Browser()
        self.old = brauzer.CHECK, brauzer.SEARCH
        brauzer.CHECK = self.guard

    def tearDown(self):
        brauzer.CHECK, brauzer.SEARCH = self.old

    @staticmethod
    def guard(url):
        if "ichki" in url:
            raise ToolError("ichki manzil ochilmaydi")

    def head(self, out):
        first, _, rest = out.partition("\n")
        w, title, self.url = first.split("\t")
        n = [int(x) for x in w.split()[1:]]
        return n, title, rest

    def test_page(self):
        n, title, text = self.head(self.b.run(self.base + "/"))
        self.assertEqual((n, title, self.url), ([1, 1, 1], "Sinov & sayt", self.base + "/"))
        lines = text.split("\n")
        self.assertEqual(lines[0], "\x04Bosh xabar")
        self.assertRegex(lines[1], "^Salom dunyo, \x01\\d+\x02birinchi xabar\x03\\. Davomi bor\\.$")
        self.assertIn("- bir", lines)
        self.assertIn("A | B", lines)
        self.assertEqual(lines[lines.index("qator 1") + 1], "qator 2")
        self.assertNotIn("yashirin", text)
        self.assertNotIn("bu ham", text)
        self.assertNotIn("var x", text)
        self.assertIn("yuqoriga js pochta", lines)
        # sayt menyusi matndan keyin turadi
        self.assertGreater(lines.index("\x04Sayt menyusi"), lines.index("qator 2"))
        self.assertTrue(any("Sport" in x for x in lines[lines.index("\x04Sayt menyusi"):]))
        links = self.b.docs[1].links
        self.assertIn(self.base + "/yangilik/1.html", links)
        self.assertIn("https://boshqa.uz/x?a=1&b=2", links)
        self.assertEqual(len(links), 5)

    def test_follow_link_and_gzip(self):
        self.b.run(self.base + "/")
        k = self.b.docs[1].links.index(self.base + "/yangilik/1.html") + 1
        n, title, text = self.head(self.b.run("@1 %d" % k))
        self.assertEqual((n, title, text), ([2, 1, 1], "Bir", "Birinchi maqola"))
        for bad in ("@1 99", "@9 1", "@1 0", "@9 p1"):
            with self.assertRaises(ToolError):
                self.b.run(bad)

    def test_parts(self):
        n, _, text = self.head(self.b.run(self.base + "/uzun"))
        self.assertGreater(n[2], 3)
        all_lines = []
        for p in range(1, n[2] + 1):
            m, _, text = self.head(self.b.run("@1 p%d" % p))
            self.assertEqual(m, [1, p, n[2]])
            self.assertLessEqual(len(brauzer.visible(text)), brauzer.PART_CHARS + 60)
            self.assertLessEqual(text.count("\x01"), brauzer.PART_LINKS)
            all_lines += text.split("\n")
        self.assertEqual(len(all_lines), 60)
        self.assertEqual(self.head(self.b.run("@1 p999"))[0][1], n[2])

    def test_long_paragraph(self):
        line = ("so'z " * 500) + "\x015\x02uzun havola yozuvi\x03 " + "yana " * 900
        parts = brauzer.paginate([line])
        self.assertGreater(len(parts), 2)
        self.assertEqual(" ".join(" ".join(x.split()) for p in parts for x in p), " ".join(line.split()))
        for p in parts:
            for x in p:
                self.assertEqual(x.count("\x01"), x.count("\x03"))

    def test_encoding_redirect_types(self):
        _, title, text = self.head(self.b.run(self.base + "/kirill"))
        self.assertEqual((title, text), ("Привет", "Текст страницы, который можно прочитать"))
        self.assertEqual(self.head(self.b.run(self.base + "/ketish"))[1], "Bir")
        self.assertEqual(self.head(self.b.run(self.base + "/r.txt"))[2], "bir\nikki uch")
        self.assertIn("kirillcha", self.b.run(self.base + "/я"))
        self.assertIn("zamonaviy brauzerda", self.b.run(self.base + "/js"))
        for path, msg in (("/yoq", "404"), ("/a.jar", "java-archive"), ("/ichkariga", "ichki manzil")):
            with self.assertRaises(ToolError) as e:
                self.b.run(self.base + path)
            self.assertIn(msg, str(e.exception))

    def test_private_addresses(self):
        for u in ("http://127.0.0.1:8080/api/ping", "http://192.168.1.1/", "http://10.0.0.1/", "http://localhost/", "http://[::1]/", "http://169.254.1.1/"):
            with self.assertRaises(ToolError, msg=u):
                brauzer.check_host(u)
        for u in ("file:///etc/passwd", "ftp://a.uz/", "javascript:alert(1)"):
            with self.assertRaises(ToolError, msg=u):
                brauzer.clean_url(u)

    def test_search(self):
        brauzer.SEARCH = [self.base + "/yoq?q=%s", self.base + "/bosh?q=%s", self.base + "/ddg?q=%s"]
        n, title, text = self.head(self.b.run("ob havo"))
        self.assertEqual((title, self.url), ("ob havo", "ob havo"))
        self.assertEqual(text.split("\n"), ["\x011\x02Ob-havo bugun\x03", "kun.uz: Bugun havo ochiq.", "\x012\x02Gazeta\x03", "gazeta.uz: Yangiliklar"])
        self.assertEqual(self.b.docs[1].links, ["https://kun.uz/news/1", "https://www.gazeta.uz/oz/"])
        brauzer.SEARCH = [self.base + "/bing?q=%s"]
        n, title, text = self.head(self.b.run("daryo"))
        self.assertEqual(text.split("\n"), ["\x011\x02Daryo maqola\x03", "daryo.uz: Izoh matni"])
        brauzer.SEARCH = [self.base + "/bosh?q=%s"]
        with self.assertRaises(ToolError) as e:
            self.b.run("yo'q narsa")
        self.assertIn("topilmadi", str(e.exception))

    def test_search_other_engines(self):
        brauzer.SEARCH = [self.base + "/mbing?q=%s"]
        self.assertEqual(self.head(self.b.run("a b"))[2].split("\n"), ["\x011\x02Birinchi sahifa\x03", "a.uz: Izoh bor"])
        self.assertEqual(self.b.docs[1].links, ["https://a.uz/x"])
        brauzer.SEARCH = [self.base + "/start?q=%s"]
        self.assertEqual(self.head(self.b.run("a b"))[2].split("\n"), ["\x011\x02Ob-havo 'bugun'\x03", "b.uz: Izoh matni"])

    def test_modern_sites(self):
        text = self.head(self.b.run(self.base + "/react"))[2]
        self.assertIn("Asosiy maqola matni", text)
        self.assertNotIn("yo'q", text)
        lines = self.head(self.b.run(self.base + "/menyu"))[2].split("\n")
        self.assertEqual(lines[:3], ["\x04\x018\x02Asosiy xabar\x03", "Asosiy xabar", "Matn"])
        self.assertEqual(lines[3], "\x04Sayt menyusi")
        self.assertEqual(len(lines), 11)

    def test_same_link_twice(self):
        lines = self.head(self.b.run(self.base + "/royxat"))[2].split("\n")
        self.assertEqual(lines, ["Sport", "\x04\x011\x02Katta sarlavha bir\x03", "\x04\x012\x02Katta sarlavha ikki\x03", "20:15"])

    def test_feed(self):
        n, title, text = self.head(self.b.run(self.base + "/rss"))
        self.assertEqual(title, "Yangiliklar & xabarlar")
        self.assertEqual(text.split("\n"), ["\x011\x02Birinchi xabar\x03", "Qisqa & aniq", "\x012\x02Ikkinchi\x03"])
        self.assertEqual(self.b.docs[1].links, ["https://a.uz/1", self.base + "/2"])

    def test_url_or_words(self):
        for u in ("kun.uz", "www.gazeta.uz/oz/", "https://a.b", "uz.wikipedia.org/wiki/Nokia", "site.uz:8080", "президент.рф"):
            self.assertTrue(brauzer.looks_like_url(u), u)
        for q in ("ob havo", "nokia", "2.5", "narxi 5.000 so'm", "salom."):
            self.assertFalse(brauzer.looks_like_url(q), q)
        self.assertEqual(brauzer.clean_url("президент.рф/новости?а=б"), "http://xn--d1abbgf6aiiy.xn--p1ai/%D0%BD%D0%BE%D0%B2%D0%BE%D1%81%D1%82%D0%B8?%D0%B0=%D0%B1")

    def test_home_and_memory(self):
        n, title, text = self.head(self.b.run("", ["kun.uz", "xato", "my.gov.uz"]))
        self.assertEqual(self.b.docs[1].links, ["kun.uz", "my.gov.uz"])
        self.assertIn("\x012\x02my.gov.uz\x03", text)
        for _ in range(brauzer.KEEP_DOCS + 5):
            self.b.run("")
        self.assertEqual(len(self.b.docs), brauzer.KEEP_DOCS)

    def test_broken_html(self):
        import random
        r = random.Random(3)
        bits = ["<p>", "</p>", "<a href='x'>", "</a>", "<div", ">", "<", "&", "&#", "&#99999999;", "matn ", "</", "<!--", "-->", "<![CDATA[", "<h1>", "</h1>",
                "<script>", "</script>", "<nav>", "</nav>", "\x01", "\x03", "<td>", "<img alt='a'>", "\"", "'", "=", "<li/>", "<a href='http://[x'>"]
        for _ in range(3000):
            d = brauzer.read_html("http://a.uz/", "".join(r.choice(bits) for _ in range(r.randint(0, 40))))
            for part in d.parts:
                for line in part:
                    self.assertEqual(line.count("\x01"), line.count("\x03"))
                    for k in brauzer.re.findall("\x01(\\d+)\x02", line):
                        self.assertLessEqual(int(k), len(d.links))

    def test_through_server_command(self):
        import json
        import os
        import tempfile
        with tempfile.TemporaryDirectory() as d:
            p = os.path.join(d, "x.json")
            with open(p, "w", encoding="utf-8") as f:
                json.dump({"pin": "k7m29q", "commands": {"brauzer": {"title": "Internet", "tool": "web", "arg": True, "variants": ["kun.uz"]}}}, f)
            cfg = pult.load_config(p)
            self.assertTrue(pult.execute(cfg, "brauzer", "").startswith("OK\nkod=0\nW 1 1 1\tInternet\t\n"))
            self.assertIn("/yangilik/1.html\nBirinchi maqola", pult.execute(cfg, "brauzer", self.base + "/yangilik/1.html"))
            self.assertTrue(pult.execute(cfg, "brauzer", "@77 1").startswith("ERR sahifa eskirgan"))


if __name__ == "__main__":
    unittest.main()
