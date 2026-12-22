#!/usr/bin/env python3
# v2.0 testlari: vositalar, AI agent / ko'z / javob taklifi, eslatmalar, kuzatuv, rejimlar
import http.server as hs
import json
import os
import sys
import tempfile
import threading
import time
import unittest
import urllib.parse
import urllib.request

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import pult  # noqa: E402
import vositalar as v  # noqa: E402


class Site:
    """Bitta soxta server: tashqi saytlar + PultKoprik + AI."""

    def __init__(self):
        outer = self
        self.pages = {}        # yo'l -> matn
        self.phone = {}        # amal -> javob
        self.seen = []         # (amal, qiymat)
        self.ai = []           # AI ga borgan so'rovlar
        self.answer = "ok"

        class H(hs.BaseHTTPRequestHandler):
            def log_message(self, *a):
                pass

            def out(self, text):
                b = text.encode("utf-8")
                self.send_response(200)
                self.send_header("Content-Length", str(len(b)))
                self.end_headers()
                self.wfile.write(b)

            def do_GET(self):
                u = urllib.parse.urlparse(self.path)
                q = {k: x[0] for k, x in urllib.parse.parse_qs(u.query, keep_blank_values=True).items()}
                if u.path == "/act":
                    outer.seen.append((q["a"], q["v"]))
                    r = outer.phone.get(q["a"], "ERR noma'lum amal")
                    return self.out(r(q["v"]) if callable(r) else r)
                if u.path not in outer.pages:
                    self.send_response(404)
                    self.end_headers()
                    return None
                r = outer.pages[u.path]
                return self.out(r(q) if callable(r) else r)

            def do_POST(self):
                body = json.loads(self.rfile.read(int(self.headers["Content-Length"])).decode("utf-8"))
                outer.ai.append(body)
                self.out(json.dumps({"choices": [{"message": {"content": outer.answer}}]}))

        self.srv = hs.ThreadingHTTPServer(("127.0.0.1", 0), H)
        self.url = "http://127.0.0.1:%d" % self.srv.server_address[1]
        threading.Thread(target=self.srv.serve_forever, daemon=True).start()

    def stop(self):
        self.srv.shutdown()
        self.srv.server_close()


WEATHER = {"current": {"temperature_2m": -1.6, "apparent_temperature": -4.2, "relative_humidity_2m": 81,
                       "wind_speed_10m": 2.6, "weather_code": 71},
           "daily": {"weather_code": [71, 3, 0], "temperature_2m_max": [1.2, 4.0, 6.7],
                     "temperature_2m_min": [-5.5, -3.1, 0.3], "precipitation_probability_max": [80, 0, None]}}
RATES = [{"Ccy": "USD", "Nominal": "1", "Rate": "12000.00", "Diff": "-47.53", "Date": "22.12.2026"},
         {"Ccy": "EUR", "Nominal": "1", "Rate": "13000.50", "Diff": "59.37", "Date": "22.12.2026"},
         {"Ccy": "IDR", "Nominal": "10", "Rate": "7.5", "Diff": "0", "Date": "22.12.2026"}]
RSS = "<?xml version='1.0'?><rss><channel><title>G</title>%s</channel></rss>" % "".join(
    "<item><title><![CDATA[Yangilik  %d]]></title><description>x</description></item>" % i for i in range(12))


class Base(unittest.TestCase):
    def setUp(self):
        self.site = Site()
        self.old = dict(v.URLS)
        for k in v.URLS:
            v.URLS[k] = self.site.url + "/" + k
        self.dir = tempfile.mkdtemp()
        self.cfg = self.load(self.commands())

    def tearDown(self):
        v.URLS.update(self.old)
        self.site.stop()

    def load(self, commands, key="K"):
        p = os.path.join(self.dir, "c.json")
        with open(p, "w", encoding="utf-8") as f:
            json.dump({"pin": "5829", "koprik_url": self.site.url, "commands": commands,
                       "ai": {"base_url": self.site.url, "api_key": key, "models": ["m"]}}, f)
        return pult.load_config(p)

    def commands(self):
        c = {t: {"tool": t, "title": t, "arg": True} for t in pult.TOOL_KINDS}
        c.update({k: {"ai": k, "title": k, "arg": True} for k in pult.AI_KINDS if k != "prompt"})
        c["tarjima"] = {"ai": "prompt", "prompt": "Tarjima qil: {arg}", "arg": True}
        c["fonar"] = {"koprik": "torch_on", "title": "Fonar yoq", "agent": True}
        c["ovoz"] = {"koprik": "volume_set", "title": "Ovoz", "arg": True, "agent": True, "variants": ["0", "50"]}
        c["tasdiq"] = {"koprik": "taxi_confirm", "title": "Taksi tasdiq"}
        c["tun"] = {"steps": [["ovoz", "0"], ["fonar", ""], ["yomon", ""]], "title": "Tun"}
        c["yomon"] = {"koprik": "nimadir", "title": "Yomon"}
        return c

    def run_ok(self, cid, arg=""):
        r = pult.execute(self.cfg, cid, arg)
        self.assertTrue(r.startswith("OK\nkod=0\n"), r)
        return r[len("OK\nkod=0\n"):]

    def run_err(self, cid, arg=""):
        r = pult.execute(self.cfg, cid, arg)
        self.assertTrue(r.startswith("ERR "), r)
        return r[4:]


class ToolsTest(Base):
    def test_weather(self):
        q = []
        self.site.pages["/weather"] = lambda x: (q.append(x), json.dumps(WEATHER))[1]
        t = self.run_ok("weather", "Farg\u2018ona").split("\n")
        self.assertEqual(q[0]["latitude"], "40.384")
        self.assertEqual(t[0], "Farg'ona: -2, yengil qor")
        self.assertEqual(t[1], "Seziladi: -4, namlik 81%, shamol 3 m/s")
        self.assertEqual(t[2], "Bugun: -6..+1, yengil qor, yog'in 80%")
        self.assertEqual(t[4], "Indinga: 0..+7, ochiq")

    def test_weather_geocode(self):
        self.site.pages["/weather"] = json.dumps(WEATHER)
        self.site.pages["/geocode"] = lambda x: json.dumps(
            {"results": [{"name": "Oslo", "latitude": 59.9, "longitude": 10.7}]} if x["name"] == "Oslo" else {})
        self.assertTrue(self.run_ok("weather", "Oslo").startswith("Oslo: -2"))
        self.assertIn("topilmadi", self.run_err("weather", "Yoqshahar"))

    def test_currency(self):
        self.site.pages["/currency"] = json.dumps(RATES)
        t = self.run_ok("currency")
        self.assertIn("22.12.2026", t)
        self.assertIn("USD: 12 000 so'm (-47.53)", t)
        self.assertIn("EUR: 13 000.50 so'm (+59.37)", t)
        self.assertTrue(self.run_ok("currency", "100 usd").startswith("100 USD = 1 200 000 so'm"))
        self.assertTrue(self.run_ok("currency", "1 200 000 so'm usd").startswith("1 200 000 so'm = 100 USD"))
        self.assertTrue(self.run_ok("currency", "600000 som").startswith("600 000 so'm = 50 USD"))
        self.assertTrue(self.run_ok("currency", "100 idr").startswith("100 IDR = 75 so'm"))
        self.assertIn("topilmadi", self.run_err("currency", "5 xyz"))
        self.assertIn("masalan", self.run_err("currency", "???"))

    def test_news_and_wiki(self):
        self.site.pages["/news"] = RSS
        t = self.run_ok("news").split("\n")
        self.assertEqual((len(t), t[0]), (8, "- Yangilik 0"))
        self.site.pages["/wiki"] = json.dumps({"query": {"pages": {"7": {"title": "Temur", "extract": "so'z " * 400}}}})
        w = self.run_ok("wiki", "Amir Temur")
        self.assertTrue(w.startswith("Temur\nso'z") and w.endswith("...") and len(w) < 920)
        self.site.pages["/wiki"] = "{}"
        self.assertIn("topilmadi", self.run_err("wiki", "qqq"))

    def test_site_down(self):
        self.assertIn("HTTP 404", self.run_err("news"))
        v.URLS["news"] = "http://127.0.0.1:1/"
        self.assertIn("ulanib bo'lmadi", self.run_err("news"))

    def test_calc(self):
        for q, a in [("2+2*5", "12"), ("1500000/12", "125 000"), ("200+15%", "230"), ("200-15%", "170"),
                     ("15% * 200", "30"), ("0,1+0,2", "0.3"), ("sqrt(81)", "9"), ("2^10", "1 024"), ("3x4", "12"),
                     ("100:8", "12.5"), ("-(5-5)", "0"), ("10/3", "3.333333")]:
            self.assertEqual(self.run_ok("calc", q), "%s = %s" % (q, a))
        self.assertIn("nolga", self.run_err("calc", "5/0"))
        for bad in ("__import__('os')", "a+1", "9^9^9^9", "2+", "().__class__", "[1]*9", "9^101"):
            self.run_err("calc", bad)

    def test_notes(self):
        self.assertEqual(self.run_ok("note_list"), "Yozuv yo'q")
        self.assertEqual(self.run_ok("note_add", "Non olish"), "Yozildi (#1): Non olish")
        self.run_ok("note_add", "Mayiz 5 kg")
        self.assertEqual(self.run_ok("note_list"), "1) Non olish\n2) Mayiz 5 kg")
        self.assertEqual(self.run_ok("note_del", "1"), "O'chirildi: Non olish")
        self.assertEqual(self.run_ok("note_list"), "1) Mayiz 5 kg")
        self.run_err("note_del", "5")
        self.run_err("note_add", " ")

    def test_where(self):
        self.site.phone["location"] = "OK\n40.3841,71.7843,25,130"
        self.site.pages["/reverse"] = json.dumps({"display_name": "Mustaqillik ko'chasi, Farg'ona"})
        t = self.run_ok("where").split("\n")
        self.assertEqual(t[0], "Mustaqillik ko'chasi, Farg'ona")
        self.assertIn("40.3841, 71.7843", t[1])
        self.assertIn("25 m, 2 daqiqa oldingi", t[2])
        del self.site.pages["/reverse"]
        self.assertTrue(self.run_ok("where").startswith("Koordinata"))


class ReminderTest(Base):
    def test_parse(self):
        now = time.mktime((2026, 12, 22, 18, 0, 0, 0, 0, -1))
        self.assertEqual(v.parse_when("10 choy", now), (now + 600, "choy"))
        self.assertEqual(v.parse_when("10", now), (now + 600, "Vaqt bo'ldi"))
        self.assertEqual(v.parse_when("2 soat dars", now), (now + 7200, "dars"))
        self.assertEqual(v.parse_when("5 daqiqa non", now), (now + 300, "non"))
        self.assertEqual(v.parse_when("18:30 dorixona", now), (now + 1800, "dorixona"))
        self.assertEqual(time.localtime(v.parse_when("07:15 tur", now)[0])[:5], (2026, 12, 23, 7, 15))
        for bad in ("choy", "0 x", "25:00 x", ""):
            with self.assertRaises(v.ToolError):
                v.parse_when(bad, now)

    def test_fire_persist_and_watch(self):
        for a in ("vibrate", "notify", "say"):
            self.site.phone[a] = "OK"
        self.site.phone["notif_new"] = lambda x: "OK\nSEQ 70" + ("\n[Telegram] Ali: salom" if x == "50" else "")
        rt = pult.runtime(self.cfg)
        self.assertIs(rt, pult.runtime(self.cfg))
        first = self.run_ok("watch")
        self.assertEqual(first, "SEQ 70.0")  # birinchi so'rov: eski xabarlar ko'rsatilmaydi
        self.run_ok("remind_add", "10 choy")
        self.assertIn("1) ", self.run_ok("remind_list"))
        self.assertEqual(rt.reminders.tick(), 0)
        # server qayta yondi: eslatma faylda qolgan
        cfg2 = self.load(self.commands())
        rt2 = pult.runtime(cfg2)
        rt2.reminders.clock = lambda: time.time() + 601
        self.assertEqual(rt2.reminders.tick(), 1)
        self.assertEqual(rt2.reminders.tick(), 0)
        self.assertEqual([x for x in self.site.seen if x[0] in ("vibrate", "notify", "say")],
                         [("vibrate", ""), ("notify", "choy"), ("say", "choy")])
        r = pult.execute(cfg2, "watch", "50.0")[9:].split("\n")
        self.assertRegex(r[0], r"^SEQ 70\.\d{13}$")
        self.assertEqual(r[1:], ["[Telegram] Ali: salom", "[Eslatma] choy"])
        self.assertEqual(pult.execute(cfg2, "watch", r[0][4:]), "OK\nkod=0\n" + r[0])  # takrorlanmaydi

    def test_watch_without_phone(self):
        pult.runtime(self.cfg).add_event("[Eslatma] x")
        self.assertIn("[Eslatma] x", self.run_ok("watch", "0.0"))


class AiTest(Base):
    def test_agent(self):
        self.site.phone.update({"torch_on": "OK\nFonar yoqildi", "volume_set": "OK\nOvoz 30%"})
        self.site.answer = '```json\n{"buyruqlar":[{"id":"ovoz","arg":30},{"id":"fonar"},{"id":"tasdiq","arg":""},' \
                           '{"id":"note_add","arg":"x"},{"id":"ovoz","arg":""}],"javob":"ok"}\n```'
        t = self.run_ok("agent", "ovozni 30 qil va fonarni yoq")
        self.assertEqual(t, "+ Ovoz (30): Ovoz 30%\n+ Fonar yoq: Fonar yoqildi")
        # ruxsatsiz (tasdiq, note_add) va argumentsiz buyruqlar bajarilmadi
        self.assertEqual(self.site.seen, [("volume_set", "30"), ("torch_on", "")])
        system = self.site.ai[0]["messages"][0]["content"]
        self.assertIn("ovoz - Ovoz (arg kerak, masalan: 0; 50)", system)
        self.assertNotIn("tasdiq", system)

    def test_agent_no_match(self):
        self.site.answer = '{"buyruqlar":[],"javob":"Buni qila olmayman"}'
        self.assertEqual(self.run_ok("agent", "oyga uch"), "Buni qila olmayman")
        self.site.answer = "shunchaki matn"
        self.assertEqual(self.run_ok("agent", "salom"), "shunchaki matn")

    def test_agent_cannot_confirm_taxi(self):
        for c in ({"t": {"koprik": "taxi_confirm", "agent": True}},
                  {"t": {"koprik": "taxi_confirm"}, "s": {"steps": [["t", ""]]}}):
            with self.assertRaises(pult.ConfigError):
                self.load(c)

    def test_eye(self):
        self.site.phone["live"] = "OK\nSCR 1080 2400\nIMG QUJD"
        self.site.phone["camera"] = "OK\nIMG REVG"
        self.site.answer = "Ekranda **Telegram**"
        self.assertEqual(self.run_ok("eye_screen"), "Ekranda Telegram")
        self.assertEqual(self.site.ai[-1]["messages"][1]["content"][1]["image_url"]["url"],
                         "data:image/jpeg;base64,QUJD")
        self.run_ok("eye_camera", "Nechta odam bor?")
        c = self.site.ai[-1]["messages"][1]["content"]
        self.assertEqual((c[0]["text"], c[1]["image_url"]["url"]), ("Nechta odam bor?", "data:image/jpeg;base64,REVG"))
        self.site.phone["camera"] = "ERR ruxsat yo'q"
        self.assertEqual(self.run_err("eye_camera"), "ruxsat yo'q")

    def test_no_key_does_not_touch_phone(self):
        self.cfg = self.load(self.commands(), key="")
        self.assertIn("kalit.sh", self.run_err("eye_camera"))
        self.assertEqual(self.site.seen, [])

    def test_replies(self):
        self.site.phone["notif_get"] = lambda x: "OK\nAli: ertaga kelasanmi? (%s)" % x
        self.site.answer = '1. Ha, albatta\n\n2) "Yo\'q, bandman"\n- Hali bilmayman\n4. ortiqcha'
        self.assertEqual(self.run_ok("replies", "2"), "1. Ha, albatta\n2. Yo'q, bandman\n3. Hali bilmayman")
        self.assertIn("ertaga kelasanmi? (2)", self.site.ai[0]["messages"][1]["content"])

    def test_inbox_peek_and_prompt(self):
        self.site.phone["notif_list"] = "OK\nXabarlar (1):\n1. [SMS] kod"
        self.site.answer = "Muhim xabar yo'q"
        self.assertEqual(self.run_ok("inbox"), "Muhim xabar yo'q")
        self.assertEqual(self.site.seen, [("notif_list", "peek")])  # Nokia dagi raqamlash buzilmaydi
        self.run_ok("tarjima", "salom")
        self.assertEqual(self.site.ai[-1]["messages"][1]["content"], "Tarjima qil: salom")


class StepsAndProtocolTest(Base):
    def test_steps(self):
        self.site.phone.update({"torch_on": "OK\nFonar", "volume_set": "OK\nOvoz"})
        self.assertEqual(self.run_ok("tun"), "+ Ovoz\n+ Fonar yoq\nX Yomon: noma'lum amal")

    def test_bad_config(self):
        for c in ({"a": {"steps": [["yoq", ""]]}}, {"a": {"steps": []}}, {"a": {"tool": "rm"}}, {"a": {"ai": "x"}},
                  {"a": {"ai": "prompt", "prompt": "argsiz"}},
                  {"a": {"steps": [["b", ""]]}, "b": {"steps": [["a", ""]]}}):
            with self.assertRaises(pult.ConfigError):
                self.load(c)

    def test_nonce_chain(self):
        srv = pult.make_server(self.cfg, "127.0.0.1", 0)
        threading.Thread(target=srv.serve_forever, daemon=True).start()
        base = "http://127.0.0.1:%d" % srv.server_address[1]
        get = lambda p: urllib.request.urlopen(base + p, timeout=5).read().decode("utf-8")
        try:
            def run(nonce, arg):
                return get("/api/run?" + urllib.parse.urlencode({
                    "c": "calc", "a": arg, "n": nonce, "s": pult.sign("5829", nonce, "calc", arg), "r": "1"}))
            n = get("/api/nonce")[3:]
            for i in range(3):
                head, body = run(n, "%d+1" % i).split("\n", 1)
                self.assertTrue(head.startswith("N "))
                self.assertEqual(body, "OK\nkod=0\n%d+1 = %d" % (i, i + 1))
                n = head[2:]
            self.assertTrue(run("eski", "1+1").startswith("ERR PIN"))  # xato imzoda yangi nonce berilmaydi
        finally:
            srv.shutdown()
            srv.server_close()

    def test_web_image(self):
        self.assertIn('src="data:image/jpeg;base64,QUJD"', pult.web_page(self.cfg, "OK\nkod=0\nIMG QUJD"))

    def test_shipped_configs(self):
        here = os.path.dirname(os.path.abspath(pult.__file__))
        for name in ("pult.json", "pult-termux.json"):
            with open(os.path.join(here, name), encoding="utf-8") as f:
                d = json.load(f)
            self.assertEqual(d["pin"], "ALMASHTIRING")
            self.assertEqual(d["ai"]["api_key"], "")
            d["pin"] = "test77"
            p = os.path.join(self.dir, name)
            with open(p, "w", encoding="utf-8") as f:
                json.dump(d, f)
            cfg = pult.load_config(p)
            for risky in ("bos", "bos_xy", "yozish", "xabar_javob", "taksi_tasdiq", "jonli"):
                self.assertFalse(cfg["commands"].get(risky, {}).get("agent"), risky)


if __name__ == "__main__":
    unittest.main()
