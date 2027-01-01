# -*- coding: utf-8 -*-
"""Asl server (Python) sinov uchun: soxta saytlar, soxta telefon va soxta AI bilan.

Buyruqlar stdin dan JSON qatorlar bilan keladi, javob ham shunday chiqadi. Kotlin dagi server aynan shu
javoblarni berishi kerak. Ishga tushirish: python3 asl.py <server papkasi>
"""
import hashlib
import json
import os
import random
import sys
import tempfile
import threading
from http.server import ThreadingHTTPServer
from urllib.parse import parse_qs, urlparse

sys.path.insert(0, sys.argv[1])
import brauzer  # noqa: E402
import pult  # noqa: E402
import test_brauzer as tb  # noqa: E402
import test_vositalar as tv  # noqa: E402
import vositalar  # noqa: E402
from vositalar import ToolError  # noqa: E402

PIECES = [
    "<p>", "</p>", "<div>", "</div>", "<div hidden>", "<h1>", "</h1>", "<h3>", "</h3>", "<br>", "<br/>", "<ul><li>", "</li>", "</ul>",
    "<nav>", "</nav>", "<header>", "</header>", "<main>", "</main>", "<article>", "</article>", "<footer>", "</footer>",
    "<table><tr><td>", "</td><td>", "</td></tr></table>", "<pre>", "</pre>", "<span>", "</span>", "<b>", "</b>", "<i class=x>",
    "</i>", "<a href='/h1'>", "<a href=\"/h2?a=1&amp;b=2\">", "<a href=../x/y.html>", "<a href='?q=1'>", "<a href='#top'>", "</a>",
    "<a href='https://b.uz/z?x=1#k'>", "<a href='javascript:x()'>", "<a href='//c.uz/p'>", "<a href='./././m/../n/'>", "<a href='mailto:a@b'>",
    "<img alt='Rasm nomi' src=x>", "<img src=y>", "<script>var a = '<p>x</p>';</script>", "<style>p{}</style>", "<!-- izoh <p> -->",
    "<button>tugma</button>", "<div style='display : none'>", "<div aria-hidden=true>", "<div role=navigation>", "<hr>", "<dl><dt>", "</dt><dd>",
    "</dd></dl>", "<svg><title>s</title><path d=x/></svg>", "<noscript>yoq</noscript>", "<template>t</template>", "<select><option>1</select>",
    "salom ", "dunyo", " ", "\n", "  ko'p   bo'sh  ", "O\u2018zbek \u2014 matn\u2026", "&lt;teg&gt;", "&amp;", "&nbsp;", "&#8217;", "&#x41;",
    "&laquo;iqtibos&raquo;", "&copy 2026", "&hellip;", "\u00ad", "\u200b", "1 < 2 > 0", "a & b", "&notanentity;", "-", "|", "\u00b7",
    "\U0001F600", "uzun " * 30, "So'zlar " * 120, "Sport", "Fan", "Iqtisod", "20:15", "\u041f\u0440\u0438\u0432\u0435\u0442 \u043c\u0438\u0440",
    "<a href=/s1>Sport</a>", "<a href=/s2>Fan</a>", "<div><a href=/s3>Madaniyat</a></div>", "<li><a href=/s4>Jahon</a>",
    "<a href=/uz><img alt='Katta sarlavha rasmi'></a>", "<h2><a href=/uz>Katta sarlavha matni</a></h2>", "<p><a href=/uz>12:40</a></p>",
]


def page(n):
    r = random.Random(n)
    body = "".join(r.choice(PIECES) for _ in range(r.randint(1, 220)))
    title = r.choice(["", "<title>Sahifa %d</title>" % n, "<title> Bosh &amp; sahifa\n</title>", "<title>&laquo;A&raquo; \u2013 b</title>"])
    return ("<html><head>%s</head><body>%s</body></html>" % (title, body)).encode("utf-8")


class Site(tb.Site):
    def do_GET(self):
        u = urlparse(self.path)
        q = {k: x[0] for k, x in parse_qs(u.query, keep_blank_values=True).items()}
        if u.path.startswith("/r/"):
            return self.reply(page(int(u.path[3:])))
        if u.path == "/act":
            return self.reply(phone(q.get("a", ""), q.get("v", "")).encode(), "text/plain; charset=utf-8")
        if u.path == "/weather":
            n = float(q["latitude"])
            w = json.loads(json.dumps(tv.WEATHER))
            w["current"]["temperature_2m"] = round(n - 40, 1)
            w["daily"]["temperature_2m_max"][1] = n / 7
            return self.reply(json.dumps(w).encode())
        if u.path == "/geocode":
            r = {} if q["name"] == "Yo'qshahar" else {"results": [{"name": q["name"].title(), "latitude": 41.5, "longitude": 60.25}]}
            return self.reply(json.dumps(r).encode())
        if u.path == "/currency":
            return self.reply(json.dumps(tv.RATES).encode())
        if u.path == "/news":
            return self.reply(tv.RSS.encode())
        if u.path == "/wiki":
            if q["gsrsearch"] == "yoq":
                return self.reply(b'{"batchcomplete":""}')
            text = "Qisqa matn." if q["gsrsearch"] == "qisqa" else "Uzun  maqola matni\n" * 90
            return self.reply(json.dumps({"query": {"pages": {"7": {"title": q["gsrsearch"].title(), "extract": text}}}}).encode())
        if u.path == "/reverse":
            return self.reply(json.dumps({"display_name": "Ko'cha 5, Farg'ona (%s,%s)" % (q["lat"], q["lon"])}).encode())
        return super().do_GET()

    def do_POST(self):
        raw = self.rfile.read(int(self.headers["Content-Length"])).decode("utf-8")
        body = json.loads(raw)
        mark = hashlib.sha1(json.dumps(body, sort_keys=True).encode()).hexdigest()
        last = str(body["messages"][-1]["content"])
        if body["model"] == "yoq-model":
            return self.reply(b"{}", code=404)
        if "band" in last:
            return self.reply(b"{}", code=503)
        if "kalit xato" in last:
            return self.reply(b"{}", code=401)
        if "Buyruqlar:\n" in str(body["messages"][0]["content"]):
            if "gap yoq" in last:
                answer = "Mos buyruq *yo'q*"
            else:
                answer = "```json\n" + json.dumps({"buyruqlar": [{"id": "fonar_on", "arg": "x"}, {"id": "taksi_tasdiq"}, {"id": "ovoz_foiz", "arg": 30},
                                                                  {"id": "gapir"}, {"id": "hisob", "arg": "2+2"}, 5, {"id": "rejim_uyqu", "arg": None}],
                                                    "javob": mark}) + "\n```"
        elif "3 xil qisqa javob" in last:
            answer = "1. Ha, boraman\n2) Yo'q\n- \"%s\"\n4. ortiqcha" % mark
        else:
            answer = "**%s**\n\n\n\n`%s`" % (mark, last[:900])
        self.reply(json.dumps({"choices": [{"message": {"content": answer}}]}).encode())


def phone(action, value):
    if action == "location":
        return "OK\n40.3864,71.7864,25,%d" % (30 if value == "" else 600)
    if action in ("live", "camera"):
        return "OK\nSCR 1080 2400\nIMG " + hashlib.sha1((action + value).encode()).hexdigest() * 100
    if action == "taxi_places":
        return "OK\nuy\nish|joy\n\ndo'kon\tx"
    if action == "notif_new":
        return "OK\nSEQ 77\n[Telegram] Ali: salom"
    if action == "notif_list":
        return "OK\nXabarlar (1):\n1. [Telegram] Ali: salom (21:40)"
    if action == "notif_get":
        return "OK\n[Telegram] Ali\nErtaga kelasizmi? " + value
    if action == "lock":
        return "ERR Ekran boshqaruvi yoqilmagan"
    if action == "apps":
        return "OK\n" + "\n".join("Ilova %d" % i for i in range(600))
    if action == "torch_on":
        return "OK"
    return "OK\n%s [%s]" % (action, value)


def guard(url):
    if "ichki" in url:
        raise ToolError("ichki manzil ochilmaydi")


srv = ThreadingHTTPServer(("127.0.0.1", 0), Site)
threading.Thread(target=srv.serve_forever, daemon=True).start()
base = "http://127.0.0.1:%d" % srv.server_address[1]
for k in vositalar.URLS:
    vositalar.URLS[k] = base + "/" + k
brauzer.CHECK = guard
ENGINES = {"ddg": ["/bosh?q=%s", "/ddg?q=%s"], "bing": ["/404?q=%s", "/bing?q=%s"], "mbing": ["/mbing?q=%s"], "start": ["/start?q=%s"]}

with open(os.path.join(sys.argv[1], "pult-termux.json"), encoding="utf-8") as f:
    conf = json.load(f)
conf.update(pin="k7m29q", koprik_url=base, ai={"api_key": "kalit", "base_url": base, "models": ["yoq-model", "bor-model"]})
path = os.path.join(tempfile.mkdtemp(), "pult.json")
with open(path, "w", encoding="utf-8") as f:
    json.dump(conf, f)
cfg = pult.load_config(path)
print(json.dumps({"base": base}), flush=True)

for line in sys.stdin:
    x = json.loads(line)
    if "engines" in x:
        brauzer.SEARCH = [base + e for e in ENGINES[x["engines"]]]
        out = ""
    elif "list" in x:
        out = pult.list_text(cfg)
    elif "sign" in x:
        out = pult.sign(*x["sign"])
    else:
        out = pult.execute(cfg, x["id"], x["arg"])
    print(json.dumps({"body": out}), flush=True)
