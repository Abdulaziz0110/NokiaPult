#!/usr/bin/env python3
# NokiaPult server testlari: python -m unittest test_pult.py
import json
import os
import sys
import tempfile
import threading
import unittest
import urllib.parse
import urllib.request

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import pult  # noqa: E402

PY = sys.executable


def make_cfg(tmp):
    cfg = {
        "pin": "5829",
        "port": 0,
        "commands": {
            "salom": {"title": "Salom", "run": [PY, "-c", "print('salom dunyo')"]},
            "echo": {"title": "Echo", "arg": True, "run": [PY, "-c", "import sys;print(sys.argv[1])", "{arg}"]},
            "noarg": {"title": "NoArg", "run": [PY, "-c", "import sys;print(len(sys.argv))", "{arg}"]},
            "sekin": {"title": "Sekin", "timeout": 1, "run": [PY, "-c", "import time;time.sleep(5)"]},
            "kod3": {"title": "Kod3", "run": [PY, "-c", "import sys;sys.exit(3)"]},
            "yoq": {"title": "Yo'q", "run": ["bunday_dastur_yoq_123"]},
            "cwd": {"title": "Cwd", "cwd": "sub", "run": [PY, "-c", "import os;print(os.path.basename(os.getcwd()))"]},
            "fon": {"title": "Fon", "wait": False, "run": [PY, "-c", "pass"]},
        },
    }
    os.makedirs(os.path.join(tmp, "sub"), exist_ok=True)
    p = os.path.join(tmp, "c.json")
    with open(p, "w", encoding="utf-8") as f:
        json.dump(cfg, f)
    return pult.load_config(p)


class FakeClock:
    def __init__(self):
        self.t = 1000.0

    def __call__(self):
        return self.t


class GuardTest(unittest.TestCase):
    def test_sign_known_vector(self):
        # Java (PultCore.sha1Hex) bilan bir xil bo'lishi kerak
        self.assertEqual(pult.sha1_hex("abc"), "a9993e364706816aba3e25717850c26c9cd0d89d")
        self.assertEqual(pult.sign("1111", "ab", "list", ""), pult.sha1_hex("1111|ab|list|"))

    def test_nonce_single_use(self):
        g = pult.Guard(FakeClock())
        n = g.new_nonce()
        s = pult.sign("5829", n, "x", "")
        self.assertTrue(g.check("5829", n, "x", "", s))
        self.assertFalse(g.check("5829", n, "x", "", s))  # qayta ishlatib bo'lmaydi

    def test_nonce_expires(self):
        clk = FakeClock()
        g = pult.Guard(clk)
        n = g.new_nonce()
        clk.t += pult.NONCE_TTL + 1
        self.assertFalse(g.check("5829", n, "x", "", pult.sign("5829", n, "x", "")))

    def test_lockout(self):
        clk = FakeClock()
        g = pult.Guard(clk)
        for _ in range(pult.LOCK_AFTER):
            n = g.new_nonce()
            self.assertFalse(g.check("5829", n, "x", "", "bad"))
        self.assertTrue(g.is_locked())
        n = g.new_nonce()
        self.assertFalse(g.check("5829", n, "x", "", pult.sign("5829", n, "x", "")))
        clk.t += pult.LOCK_SECONDS + 1
        self.assertFalse(g.is_locked())
        n = g.new_nonce()
        self.assertTrue(g.check("5829", n, "x", "", pult.sign("5829", n, "x", "")))

    def test_signature_bound_to_command(self):
        g = pult.Guard(FakeClock())
        n = g.new_nonce()
        self.assertFalse(g.check("5829", n, "ochir", "", pult.sign("5829", n, "qulf", "")))


class ExecTest(unittest.TestCase):
    @classmethod
    def setUpClass(cls):
        cls.tmp = tempfile.mkdtemp()
        cls.cfg = make_cfg(cls.tmp)

    def test_ok(self):
        r = pult.execute(self.cfg, "salom", "")
        self.assertTrue(r.startswith("OK\nkod=0"), r)
        self.assertIn("salom dunyo", r)

    def test_arg(self):
        r = pult.execute(self.cfg, "echo", "Salom o'rtoq 12")
        self.assertIn("Salom o’rtoq 12", r)

    def test_arg_rejected(self):
        for bad in ["a;rm", "a&b", "a|b", "$(x)", "a`b", 'a"b', "a%PATH%", "x" * 101, "a\nb"]:
            r = pult.execute(self.cfg, "echo", bad)
            self.assertTrue(r.startswith("ERR"), (bad, r))

    def test_arg_ignored_when_not_allowed(self):
        r = pult.execute(self.cfg, "noarg", "zararli")
        self.assertIn("kod=0\n2", r)  # argv: -c ishlatilganda [ '-c', '' ] -> len 2

    def test_unknown(self):
        self.assertEqual(pult.execute(self.cfg, "yoqbuyruq", ""), "ERR buyruq topilmadi")

    def test_timeout(self):
        self.assertTrue(pult.execute(self.cfg, "sekin", "").startswith("ERR vaqt tugadi"))

    def test_exit_code(self):
        self.assertTrue(pult.execute(self.cfg, "kod3", "").startswith("OK\nkod=3"))

    def test_missing_program(self):
        self.assertTrue(pult.execute(self.cfg, "yoq", "").startswith("ERR dastur topilmadi"))

    def test_cwd(self):
        self.assertIn("sub", pult.execute(self.cfg, "cwd", ""))

    def test_background(self):
        self.assertEqual(pult.execute(self.cfg, "fon", ""), "OK\nishga tushirildi")

    def test_list_text(self):
        lines = pult.list_text(self.cfg).split("\n")
        self.assertEqual(lines[0], "OK")
        self.assertIn("echo\tEcho\t1\tBoshqa\t", lines)
        self.assertIn("salom\tSalom\t0\tBoshqa\t", lines)


class FakeKoprik:
    """PultKoprik lokal API sining test o'rinbosari."""

    def __init__(self):
        import http.server
        outer = self
        self.seen = []

        class H(http.server.BaseHTTPRequestHandler):
            def log_message(self, *a):
                pass

            def do_GET(self):
                q = {k: v[0] for k, v in urllib.parse.parse_qs(urllib.parse.urlparse(self.path).query,
                                                               keep_blank_values=True).items()}
                outer.seen.append(q)
                if q.get("k") != "5829":
                    body = "ERR PIN"
                elif q.get("a") == "torch_on":
                    body = "OK\nFonar yoqildi"
                elif q.get("a") == "say":
                    body = "OK\n" + q.get("v", "")
                elif q.get("a") == "taxi_places":
                    body = "OK\nuy\nish|x\n"
                elif q.get("a") == "screen_image":
                    body = "OK\nIMG " + "A" * 5000
                else:
                    body = "ERR noma'lum amal"
                b = body.encode("utf-8")
                self.send_response(200)
                self.send_header("Content-Length", str(len(b)))
                self.end_headers()
                self.wfile.write(b)

        import http.server as hs
        self.srv = hs.ThreadingHTTPServer(("127.0.0.1", 0), H)
        self.url = "http://127.0.0.1:%d" % self.srv.server_address[1]
        threading.Thread(target=self.srv.serve_forever, daemon=True).start()

    def stop(self):
        self.srv.shutdown()
        self.srv.server_close()


class KoprikTest(unittest.TestCase):
    @classmethod
    def setUpClass(cls):
        cls.fake = FakeKoprik()
        d = tempfile.mkdtemp()
        p = os.path.join(d, "c.json")
        with open(p, "w", encoding="utf-8") as f:
            json.dump({"pin": "5829", "koprik_url": cls.fake.url + "/", "commands": {
                "fonar": {"title": "Fonar", "koprik": "torch_on", "group": "Telefon"},
                "rasm": {"title": "Rasm", "koprik": "screen_image"},
                "taksi": {"title": "Taksi", "koprik": "taxi", "arg": True, "group": "Taksi",
                          "variants_from": "taxi_places", "variants": ["ofis"]},
                "gapir": {"title": "Gapir", "koprik": "say", "arg": True},
                "yoq": {"title": "Yo'q", "koprik": "nimadir"},
            }}, f)
        cls.cfg = pult.load_config(p)

    @classmethod
    def tearDownClass(cls):
        cls.fake.stop()

    def test_ok(self):
        self.assertEqual(pult.execute(self.cfg, "fonar", "zararli"), "OK\nkod=0\nFonar yoqildi")
        self.assertEqual(self.fake.seen[-1], {"k": "5829", "a": "torch_on", "v": ""})

    def test_arg(self):
        self.assertEqual(pult.execute(self.cfg, "gapir", "Salom o'rtoq + 2"), "OK\nkod=0\nSalom o'rtoq + 2")

    def test_arg_rejected(self):
        # koprik buyruqlari uchun keng matn (shell yo'q): ; ? ! va kirill ruxsat, boshqaruv belgilari va 300+ yo'q
        self.assertEqual(pult.execute(self.cfg, "gapir", "Привет; qalaysan?!"), "OK\nkod=0\nПривет; qalaysan?!")
        self.assertTrue(pult.execute(self.cfg, "gapir", "a\nb").startswith("ERR"))
        self.assertTrue(pult.execute(self.cfg, "gapir", "x" * 301).startswith("ERR"))

    def test_image_not_truncated(self):
        r = pult.execute(self.cfg, "rasm", "")
        self.assertTrue(r.startswith("OK\nkod=0\nIMG AAAA"))
        self.assertEqual(len(r), len("OK\nkod=0\nIMG ") + 5000)

    def test_list_groups_and_dynamic_variants(self):
        lines = pult.list_text(self.cfg).split("\n")
        self.assertIn("taksi\tTaksi\t1\tTaksi\tuy|ish x|ofis", lines)
        self.assertIn("fonar\tFonar\t0\tTelefon\t", lines)

    def test_err_passthrough(self):
        self.assertEqual(pult.execute(self.cfg, "yoq", ""), "ERR noma'lum amal")

    def test_unreachable(self):
        cfg = dict(self.cfg)
        cfg["koprik_url"] = "http://127.0.0.1:1"
        self.assertTrue(pult.execute(cfg, "fonar", "").startswith("ERR PultKoprik javob bermadi"))

    def test_bad_action_name(self):
        d = tempfile.mkdtemp()
        p = os.path.join(d, "c.json")
        with open(p, "w", encoding="utf-8") as f:
            json.dump({"pin": "5829", "commands": {"x": {"koprik": "a b"}}}, f)
        with self.assertRaises(pult.ConfigError):
            pult.load_config(p)


class FakeAI:
    """OpenAI-mos /chat/completions o'rinbosari."""

    def __init__(self, mode="ok"):
        import http.server as hs
        outer = self
        self.mode = mode
        self.requests = []

        class H(hs.BaseHTTPRequestHandler):
            def log_message(self, *a):
                pass

            def do_POST(self):
                n = int(self.headers.get("Content-Length", "0"))
                body = json.loads(self.rfile.read(n).decode("utf-8"))
                outer.requests.append((self.path, self.headers.get("Authorization"), body))
                if outer.mode == "404first" and body["model"] == "m1":
                    self.send_response(404)
                    self.end_headers()
                    return
                if outer.mode == "401":
                    self.send_response(401)
                    self.end_headers()
                    return
                last = body["messages"][-1]["content"]
                out = json.dumps({"choices": [{"message": {"content": "**Javob:** " + last}}]}).encode()
                self.send_response(200)
                self.send_header("Content-Length", str(len(out)))
                self.end_headers()
                self.wfile.write(out)

        self.srv = hs.ThreadingHTTPServer(("127.0.0.1", 0), H)
        self.url = "http://127.0.0.1:%d/v1" % self.srv.server_address[1]
        threading.Thread(target=self.srv.serve_forever, daemon=True).start()

    def stop(self):
        self.srv.shutdown()
        self.srv.server_close()


class AITest(unittest.TestCase):
    def make(self, fake, key="KEY1", models=None):
        d = tempfile.mkdtemp()
        p = os.path.join(d, "c.json")
        ai = {"base_url": fake.url, "api_key": key, "max_history": 2}
        if models:
            ai["models"] = models
        with open(p, "w", encoding="utf-8") as f:
            json.dump({"pin": "5829", "ai": ai, "commands": {
                "ai": {"title": "AI", "ai": "ask", "arg": True},
                "ai_yangi": {"title": "Yangi", "ai": "reset"}}}, f)
        pult.AI_HISTORY.clear()
        return pult.load_config(p)

    def test_chat_with_history(self):
        fake = FakeAI()
        try:
            cfg = self.make(fake)
            self.assertEqual(pult.execute(cfg, "ai", "Salom?"), "OK\nkod=0\nJavob: Salom?")
            pult.execute(cfg, "ai", "Ikkinchi")
            pult.execute(cfg, "ai", "Uchinchi")
            path, auth, body = fake.requests[-1]
            self.assertEqual(path, "/v1/chat/completions")
            self.assertEqual(auth, "Bearer KEY1")
            self.assertEqual(body["messages"][0]["role"], "system")
            # max_history=2 -> oxirgi 2 juftlik + yangi savol
            self.assertEqual([m["content"] for m in body["messages"][1:]],
                             ["Salom?", "Javob: Salom?", "Ikkinchi", "Javob: Ikkinchi", "Uchinchi"])
            self.assertEqual(pult.execute(cfg, "ai_yangi", ""), "OK\nkod=0\nYangi suhbat boshlandi.")
            pult.execute(cfg, "ai", "Toza")
            self.assertEqual(len(fake.requests[-1][2]["messages"]), 2)
        finally:
            fake.stop()

    def test_model_fallback_and_errors(self):
        fake = FakeAI("404first")
        try:
            cfg = self.make(fake, models=["m1", "m2"])
            self.assertEqual(pult.execute(cfg, "ai", "Q"), "OK\nkod=0\nJavob: Q")
            self.assertEqual([r[2]["model"] for r in fake.requests], ["m1", "m2"])
            fake.mode = "401"
            self.assertIn("kaliti noto'g'ri", pult.execute(cfg, "ai", "Q"))
            self.assertTrue(pult.execute(cfg, "ai", "").startswith("ERR savol"))
        finally:
            fake.stop()

    def test_no_key_and_unreachable(self):
        fake = FakeAI()
        fake.stop()
        cfg = self.make(fake, key="")
        self.assertIn("kalit.sh", pult.execute(cfg, "ai", "Q"))
        cfg = self.make(fake)
        self.assertIn("ulanib bo'lmadi", pult.execute(cfg, "ai", "Q"))


class ConfigTest(unittest.TestCase):
    def _load(self, data):
        d = tempfile.mkdtemp()
        p = os.path.join(d, "c.json")
        with open(p, "w", encoding="utf-8") as f:
            json.dump(data, f)
        return pult.load_config(p)

    def test_short_pin(self):
        with self.assertRaises(pult.ConfigError):
            self._load({"pin": "12", "commands": {"a": {"run": ["x"]}}})

    def test_bad_id(self):
        with self.assertRaises(pult.ConfigError):
            self._load({"pin": "5829", "commands": {"a b": {"run": ["x"]}}})

    def test_shipped_configs_load(self):
        here = os.path.dirname(os.path.abspath(__file__))
        for name in ("pult.json", "pult-termux.json"):
            path = os.path.join(here, name)
            # standart PIN bilan ishga tushmasligi kerak
            with self.assertRaises(pult.ConfigError):
                pult.load_config(path)
            with open(path, encoding="utf-8") as f:
                data = json.load(f)
            data["pin"] = "9z8x7c"
            cfg = self._load(data)
            self.assertGreater(len(cfg["commands"]), 3)


class HttpTest(unittest.TestCase):
    @classmethod
    def setUpClass(cls):
        cls.tmp = tempfile.mkdtemp()
        cfg = make_cfg(cls.tmp)
        cls.srv = pult.make_server(cfg, host="127.0.0.1", port=0)
        cls.base = "http://127.0.0.1:%d" % cls.srv.server_address[1]
        threading.Thread(target=cls.srv.serve_forever, daemon=True).start()

    @classmethod
    def tearDownClass(cls):
        cls.srv.shutdown()

    def get(self, path):
        with urllib.request.urlopen(self.base + path, timeout=10) as r:
            return r.read().decode("utf-8")

    def nonce(self):
        t = self.get("/api/nonce")
        self.assertTrue(t.startswith("OK "))
        return t[3:]

    def test_ping(self):
        self.assertTrue(self.get("/api/ping").startswith("OK NokiaPult"))

    def test_list_and_run(self):
        n = self.nonce()
        t = self.get("/api/list?n=%s&s=%s" % (n, pult.sign("5829", n, "list", "")))
        self.assertTrue(t.startswith("OK\n"), t)
        n = self.nonce()
        arg = "Ha + yo'q"
        q = urllib.parse.urlencode({"c": "echo", "a": arg, "n": n, "s": pult.sign("5829", n, "echo", arg)})
        t = self.get("/api/run?" + q)
        self.assertIn("Ha + yo’q", t)

    def test_wrong_pin(self):
        n = self.nonce()
        t = self.get("/api/run?c=salom&a=&n=%s&s=%s" % (n, pult.sign("0000", n, "salom", "")))
        self.assertTrue(t.startswith("ERR"))

    def test_web_page(self):
        t = self.get("/")
        self.assertIn("<select name=\"c\">", t)
        data = urllib.parse.urlencode({"k": "5829", "c": "salom", "a": ""}).encode()
        with urllib.request.urlopen(self.base + "/w", data=data, timeout=10) as r:
            body = r.read().decode("utf-8")
        self.assertIn("salom dunyo", body)


if __name__ == "__main__":
    unittest.main()
