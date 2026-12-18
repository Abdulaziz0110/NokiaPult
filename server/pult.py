#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""
NokiaPult server - Nokia (J2ME) yoki brauzer orqali kompyuter/telefonni
faqat oldindan ruxsat berilgan buyruqlar bilan boshqarish.

Faqat Python standart kutubxonasi. Python 3.8+ (Windows, Linux, Termux).

Ishga tushirish:
    python pult.py                 -> pult.json bilan
    python pult.py boshqa.json     -> boshqa sozlama fayli bilan

Protokol (Nokia ilovasi uchun, oddiy matn, UTF-8):
    GET /api/ping                         -> "OK NokiaPult <versiya>"
    GET /api/nonce                        -> "OK <nonce>"
    GET /api/list?n=<nonce>&s=<imzo>      -> "OK\n" + qatorlar: id<TAB>nomi<TAB>arg(0/1)
    GET /api/run?c=<id>&a=<arg>&n=<nonce>&s=<imzo>
                                          -> "OK\n<natija>" yoki "ERR <sabab>"
    imzo = sha1_hex(PIN + "|" + nonce + "|" + c + "|" + a)   (list uchun c="list", a="")
"""

import hashlib
import hmac
import html
import json
import os
import re
import secrets
import subprocess
import sys
import threading
import time
import urllib.error
import urllib.request
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer
from urllib.parse import parse_qs, urlencode, urlparse

VERSION = "1.1"
NONCE_TTL = 120          # soniya
MAX_NONCES = 200
LOCK_AFTER = 5           # shuncha xato PIN dan keyin
LOCK_SECONDS = 600       # blok muddati
ARG_RE = re.compile(r"^[A-Za-z0-9 _.,:+'\-]{0,100}$")
ID_RE = re.compile(r"^[A-Za-z0-9_\-]{1,32}$")
KOPRIK_URL = "http://127.0.0.1:8081"


def sha1_hex(text):
    return hashlib.sha1(text.encode("utf-8")).hexdigest()


def sign(pin, nonce, cmd, arg):
    return sha1_hex(pin + "|" + nonce + "|" + cmd + "|" + arg)


class ConfigError(Exception):
    pass


def load_config(path):
    with open(path, "r", encoding="utf-8") as f:
        cfg = json.load(f)
    base = os.path.dirname(os.path.abspath(path))
    pin = str(cfg.get("pin", ""))
    if pin == "ALMASHTIRING":
        raise ConfigError("pult.json dagi \"pin\" ni o'zingizning maxfiy PIN ingizga almashtiring")
    if len(pin) < 4:
        raise ConfigError("pin kamida 4 belgi bo'lishi kerak")
    if pin in ("1234", "0000"):
        print("[OGOHLANTIRISH] pin juda oddiy - pult.json da almashtiring!")
    cmds = cfg.get("commands", {})
    if not isinstance(cmds, dict) or not cmds:
        raise ConfigError("commands bo'sh")
    clean = {}
    for cid, c in cmds.items():
        if not ID_RE.match(cid):
            raise ConfigError("noto'g'ri buyruq id: %r (faqat harf, raqam, _ -)" % cid)
        koprik = c.get("koprik")
        run = c.get("run")
        if isinstance(run, str):
            run = [run]
        if koprik is not None:
            if not isinstance(koprik, str) or not ID_RE.match(koprik):
                raise ConfigError("%s: 'koprik' amal nomi noto'g'ri" % cid)
            run = []
        elif not run or not all(isinstance(x, str) for x in run):
            raise ConfigError("%s: 'run' ro'yxat bo'lishi kerak" % cid)
        clean[cid] = {
            "koprik": koprik,
            "title": str(c.get("title", cid))[:40],
            "run": run,
            "shell": bool(c.get("shell", False)),
            "arg": bool(c.get("arg", False)),
            "timeout": int(c.get("timeout", 30)),
            "cwd": os.path.join(base, c["cwd"]) if c.get("cwd") else base,
            "wait": bool(c.get("wait", True)),
        }
    return {
        "pin": pin,
        "host": cfg.get("host", "0.0.0.0"),
        "port": int(cfg.get("port", 8080)),
        "web_ui": bool(cfg.get("web_ui", True)),
        "max_output": int(cfg.get("max_output", 3000)),
        "koprik_url": str(cfg.get("koprik_url", KOPRIK_URL)).rstrip("/"),
        "commands": clean,
    }


class Guard:
    """Nonce va noto'g'ri urinishlarni boshqaradi (thread-safe)."""

    def __init__(self, clock=time.monotonic):
        self.clock = clock
        self.lock = threading.Lock()
        self.nonces = {}
        self.fails = 0
        self.locked_until = 0.0

    def new_nonce(self):
        with self.lock:
            now = self.clock()
            for k in [k for k, t in self.nonces.items() if now - t > NONCE_TTL]:
                del self.nonces[k]
            while len(self.nonces) >= MAX_NONCES:
                oldest = min(self.nonces, key=self.nonces.get)
                del self.nonces[oldest]
            n = secrets.token_hex(8)
            self.nonces[n] = now
            return n

    def is_locked(self):
        with self.lock:
            return self.clock() < self.locked_until

    def check(self, pin, nonce, cmd, arg, sig):
        """True - imzo to'g'ri. Nonce har holda yo'q qilinadi (bir martalik)."""
        with self.lock:
            now = self.clock()
            if now < self.locked_until:
                return False
            t = self.nonces.pop(nonce, None)
            ok = t is not None and now - t <= NONCE_TTL and \
                hmac.compare_digest(sign(pin, nonce, cmd, arg), (sig or "").lower())
            if ok:
                self.fails = 0
            else:
                self.fails += 1
                if self.fails >= LOCK_AFTER:
                    self.locked_until = now + LOCK_SECONDS
                    self.fails = 0
            return ok

    def check_plain(self, pin, given):
        """Brauzer sahifasi uchun (JS yo'q) - PIN to'g'ridan-to'g'ri."""
        with self.lock:
            now = self.clock()
            if now < self.locked_until:
                return False
            ok = hmac.compare_digest(pin.encode("utf-8"), (given or "").encode("utf-8"))
            if ok:
                self.fails = 0
            else:
                self.fails += 1
                if self.fails >= LOCK_AFTER:
                    self.locked_until = now + LOCK_SECONDS
                    self.fails = 0
            return ok


def build_argv(cmd, arg):
    if cmd["arg"]:
        if not ARG_RE.match(arg):
            raise ValueError("argumentda ruxsat etilmagan belgi bor")
        arg = arg.replace("'", "\u2019")  # o' -> o’ (qo'shtirnoq xavfsiz)
    else:
        arg = ""
    return [part.replace("{arg}", arg) for part in cmd["run"]]


def run_command(cmd, arg, max_output):
    argv = build_argv(cmd, arg)
    kwargs = {
        "stdout": subprocess.PIPE,
        "stderr": subprocess.STDOUT,
        "stdin": subprocess.DEVNULL,
        "timeout": cmd["timeout"],
        "cwd": cmd["cwd"],
    }
    if os.name == "nt":
        kwargs["creationflags"] = 0x08000000  # CREATE_NO_WINDOW
    if not cmd["wait"]:
        for k in ("stdout", "stderr", "timeout"):
            kwargs.pop(k)
        kwargs["stdout"] = subprocess.DEVNULL
        kwargs["stderr"] = subprocess.DEVNULL
        subprocess.Popen(" ".join(argv) if cmd["shell"] else argv,
                         shell=cmd["shell"], **kwargs)
        return "ishga tushirildi"
    if cmd["shell"]:
        proc = subprocess.run(" ".join(argv), shell=True, **kwargs)
    else:
        proc = subprocess.run(argv, shell=False, **kwargs)
    raw = proc.stdout or b""
    text = None
    for enc in ("utf-8", "cp866", "cp1251", "latin-1"):
        try:
            text = raw.decode(enc)
            break
        except UnicodeDecodeError:
            continue
    text = text.replace("\r\n", "\n").strip()
    if len(text) > max_output:
        text = text[:max_output] + "\n...(qisqartirildi)"
    head = "kod=%d" % proc.returncode
    return head + ("\n" + text if text else "")


def run_koprik(cfg, cmd, arg):
    """Telefon amali: PultKoprik ilovasining lokal API siga (faqat 127.0.0.1) so'rov."""
    if cmd["arg"]:
        if not ARG_RE.match(arg):
            return "ERR argumentda ruxsat etilmagan belgi bor"
    else:
        arg = ""
    url = cfg["koprik_url"] + "/act?" + urlencode({"k": cfg["pin"], "a": cmd["koprik"], "v": arg})
    opener = urllib.request.build_opener(urllib.request.ProxyHandler({}))
    try:
        with opener.open(url, timeout=cmd["timeout"]) as r:
            body = r.read(64 * 1024).decode("utf-8", "replace")
    except urllib.error.HTTPError as e:
        return "ERR PultKoprik HTTP %d" % e.code
    except (urllib.error.URLError, OSError):
        return "ERR PultKoprik javob bermadi. Redmi da PultKoprik ochib, 'Ko'prik xizmati' ni yoqing."
    body = body.strip()
    if body == "OK" or body.startswith("OK\n"):
        text = body[3:].strip()
        if len(text) > cfg["max_output"]:
            text = text[:cfg["max_output"]] + "\n...(qisqartirildi)"
        return "OK\nkod=0" + ("\n" + text if text else "")
    if body.startswith("ERR "):
        return body
    return "ERR PultKoprik noma'lum javob"


def execute(cfg, cid, arg):
    cmd = cfg["commands"].get(cid)
    if cmd is None:
        return "ERR buyruq topilmadi"
    if cmd["koprik"]:
        return run_koprik(cfg, cmd, arg)
    try:
        return "OK\n" + run_command(cmd, arg, cfg["max_output"])
    except subprocess.TimeoutExpired:
        return "ERR vaqt tugadi (%d s)" % cmd["timeout"]
    except ValueError as e:
        return "ERR " + str(e)
    except FileNotFoundError:
        return "ERR dastur topilmadi: " + cmd["run"][0]
    except OSError as e:
        return "ERR " + str(e)


def list_text(cfg):
    lines = ["OK"]
    for cid, c in cfg["commands"].items():
        lines.append("%s\t%s\t%d" % (cid, c["title"].replace("\t", " "), 1 if c["arg"] else 0))
    return "\n".join(lines)


PAGE_HEAD = ('<?xml version="1.0" encoding="UTF-8"?>\n'
             '<!DOCTYPE html PUBLIC "-//WAPFORUM//DTD XHTML Mobile 1.0//EN" '
             '"http://www.wapforum.org/DTD/xhtml-mobile10.dtd">\n'
             '<html xmlns="http://www.w3.org/1999/xhtml"><head>'
             '<meta http-equiv="Content-Type" content="text/html; charset=UTF-8"/>'
             '<title>NokiaPult</title></head><body>')
PAGE_TAIL = '</body></html>'


def web_page(cfg, result=None, pin_value=""):
    out = [PAGE_HEAD, "<p><b>NokiaPult</b></p>"]
    if result is not None:
        out.append("<p><b>Natija:</b><br/>%s</p><hr/>" %
                   html.escape(result).replace("\n", "<br/>"))
    out.append('<form action="/w" method="post"><p>PIN:<br/>'
               '<input type="password" name="k" size="8" value="%s"/><br/>'
               'Buyruq:<br/><select name="c">' % html.escape(pin_value))
    for cid, c in cfg["commands"].items():
        mark = " (+arg)" if c["arg"] else ""
        out.append('<option value="%s">%s%s</option>' %
                   (html.escape(cid), html.escape(c["title"]), mark))
    out.append('</select><br/>Argument:<br/><input type="text" name="a" size="12"/><br/>'
               '<input type="submit" value="Bajar"/></p></form>')
    out.append(PAGE_TAIL)
    return "".join(out)


class Handler(BaseHTTPRequestHandler):
    server_version = "NokiaPult/" + VERSION
    cfg = None
    guard = None

    def log_message(self, fmt, *args):
        sys.stdout.write("[%s] %s %s\n" % (time.strftime("%H:%M:%S"),
                                            self.client_address[0], fmt % args))
        sys.stdout.flush()

    def send_text(self, text, status=200, ctype="text/plain; charset=utf-8"):
        body = text.encode("utf-8")
        self.send_response(status)
        self.send_header("Content-Type", ctype)
        self.send_header("Content-Length", str(len(body)))
        self.send_header("Cache-Control", "no-cache")
        self.send_header("Connection", "close")
        self.end_headers()
        self.wfile.write(body)

    def do_GET(self):
        u = urlparse(self.path)
        q = {k: v[0] for k, v in parse_qs(u.query, keep_blank_values=True).items()}
        p = u.path
        cfg, guard = self.cfg, self.guard
        if p == "/api/ping":
            return self.send_text("OK NokiaPult " + VERSION)
        if p == "/api/nonce":
            if guard.is_locked():
                return self.send_text("ERR blok: ko'p noto'g'ri PIN, keyinroq urining")
            return self.send_text("OK " + guard.new_nonce())
        if p == "/api/list":
            if not guard.check(cfg["pin"], q.get("n", ""), "list", "", q.get("s", "")):
                return self.send_text("ERR PIN noto'g'ri yoki kod eskirgan")
            return self.send_text(list_text(cfg))
        if p == "/api/run":
            cid, arg = q.get("c", ""), q.get("a", "")
            if not guard.check(cfg["pin"], q.get("n", ""), cid, arg, q.get("s", "")):
                return self.send_text("ERR PIN noto'g'ri yoki kod eskirgan")
            self.log_message("RUN %s %r", cid, arg)
            return self.send_text(execute(cfg, cid, arg))
        if p in ("/", "/w") and cfg["web_ui"]:
            return self.send_text(web_page(cfg), ctype="text/html; charset=utf-8")
        return self.send_text("ERR topilmadi", status=404)

    def do_POST(self):
        u = urlparse(self.path)
        if u.path != "/w" or not self.cfg["web_ui"]:
            return self.send_text("ERR topilmadi", status=404)
        try:
            n = min(int(self.headers.get("Content-Length", "0")), 4096)
        except ValueError:
            n = 0
        raw = self.rfile.read(n).decode("utf-8", "replace")
        q = {k: v[0] for k, v in parse_qs(raw, keep_blank_values=True).items()}
        given = q.get("k", "")
        if not self.guard.check_plain(self.cfg["pin"], given):
            res = "ERR PIN noto'g'ri yoki blok"
            given = ""
        else:
            cid, arg = q.get("c", ""), q.get("a", "")
            self.log_message("RUN(web) %s %r", cid, arg)
            res = execute(self.cfg, cid, arg)
        return self.send_text(web_page(self.cfg, res, given), ctype="text/html; charset=utf-8")


def make_server(cfg, host=None, port=None):
    guard = Guard()
    handler = type("H", (Handler,), {"cfg": cfg, "guard": guard})
    srv = ThreadingHTTPServer((host or cfg["host"], cfg["port"] if port is None else port), handler)
    srv.daemon_threads = True
    return srv


def main():
    here = os.path.dirname(os.path.abspath(__file__))
    path = sys.argv[1] if len(sys.argv) > 1 else os.path.join(here, "pult.json")
    try:
        cfg = load_config(path)
    except (OSError, ValueError, ConfigError) as e:
        print("Sozlama xatosi (%s): %s" % (path, e))
        sys.exit(1)
    srv = make_server(cfg)
    print("NokiaPult %s ishlayapti: http://%s:%d  (buyruqlar: %d)" %
          (VERSION, cfg["host"], cfg["port"], len(cfg["commands"])))
    print("To'xtatish: Ctrl+C")
    try:
        srv.serve_forever()
    except KeyboardInterrupt:
        print("\nTo'xtatildi.")


if __name__ == "__main__":
    main()
