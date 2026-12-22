# -*- coding: utf-8 -*-
"""
NokiaPult vositalari: ob-havo, valyuta, yangilik, Vikipediya, kalkulyator, yozuvlar, eslatmalar.
Faqat Python standart kutubxonasi. Har bir vosita oddiy matn qaytaradi yoki ToolError ko'taradi.
"""

import ast
import json
import os
import re
import threading
import time
import urllib.error
import urllib.request
import xml.etree.ElementTree as ET
from decimal import Decimal, DivisionByZero, InvalidOperation, Overflow, localcontext
from urllib.parse import urlencode

UA = "NokiaPult/2.0 (https://github.com/Abdulaziz0110/NokiaPult)"
MAX_FETCH = 1024 * 1024

URLS = {
    "weather": "https://api.open-meteo.com/v1/forecast",
    "geocode": "https://geocoding-api.open-meteo.com/v1/search",
    "currency": "https://cbu.uz/uz/arkhiv-kursov-valyut/json/",
    "news": "https://www.gazeta.uz/oz/rss/",
    "wiki": "https://uz.wikipedia.org/w/api.php",
    "reverse": "https://nominatim.openstreetmap.org/reverse",
}


class ToolError(Exception):
    """Foydalanuvchiga ko'rsatiladigan xato."""


def fetch(url, params=None, timeout=15):
    if params:
        url = url + ("&" if "?" in url else "?") + urlencode(params)
    req = urllib.request.Request(url, headers={"User-Agent": UA, "Accept-Language": "uz,en"})
    try:
        with urllib.request.urlopen(req, timeout=timeout) as r:
            return r.read(MAX_FETCH)
    except urllib.error.HTTPError as e:
        raise ToolError("sayt xatosi HTTP %d" % e.code)
    except (urllib.error.URLError, OSError):
        raise ToolError("saytga ulanib bo'lmadi (Redmi da internet bormi?)")


def fetch_json(url, params=None):
    try:
        return json.loads(fetch(url, params).decode("utf-8", "replace"))
    except ValueError:
        raise ToolError("sayt javobini o'qib bo'lmadi")


def norm(s):
    """Apostroflarsiz kichik harf: Farg'ona, Farg`ona -> fargona."""
    return re.sub(r"['\u2018\u2019\u02bb\u02bc`]", "", s).strip().lower()


# ---------------- ob-havo ----------------

CITIES = {
    "fargona": ("Farg'ona", 40.384, 71.784), "toshkent": ("Toshkent", 41.311, 69.280),
    "andijon": ("Andijon", 40.783, 72.344), "namangan": ("Namangan", 40.998, 71.673),
    "samarqand": ("Samarqand", 39.654, 66.960), "buxoro": ("Buxoro", 39.775, 64.428),
    "navoiy": ("Navoiy", 40.084, 65.379), "qarshi": ("Qarshi", 38.861, 65.785),
    "termiz": ("Termiz", 37.224, 67.278), "urganch": ("Urganch", 41.550, 60.633),
    "nukus": ("Nukus", 42.461, 59.617), "jizzax": ("Jizzax", 40.116, 67.842),
    "guliston": ("Guliston", 40.490, 68.784), "qoqon": ("Qo'qon", 40.529, 70.943),
    "margilon": ("Marg'ilon", 40.471, 71.725),
}

WMO = {
    0: "ochiq", 1: "asosan ochiq", 2: "biroz bulutli", 3: "bulutli", 45: "tuman", 48: "qirovli tuman",
    51: "mayda yomg'ir", 53: "mayda yomg'ir", 55: "mayda yomg'ir", 56: "muzli yomg'ir", 57: "muzli yomg'ir",
    61: "yengil yomg'ir", 63: "yomg'ir", 65: "kuchli yomg'ir", 66: "muzli yomg'ir", 67: "muzli yomg'ir",
    71: "yengil qor", 73: "qor", 75: "kuchli qor", 77: "qor donalari", 80: "jala", 81: "jala", 82: "kuchli jala",
    85: "qor yog'ishi", 86: "kuchli qor", 95: "momaqaldiroq", 96: "do'l, momaqaldiroq", 99: "do'l, momaqaldiroq",
}


def deg(v):
    return "%+d" % round(v) if round(v) else "0"


def weather(arg):
    q = arg.strip() or "Toshkent"
    city = CITIES.get(norm(q))
    if city is None:
        g = fetch_json(URLS["geocode"], {"name": q, "count": 1, "language": "en", "format": "json"})
        res = g.get("results") or []
        if not res:
            raise ToolError("shahar topilmadi: " + q)
        city = (res[0]["name"], res[0]["latitude"], res[0]["longitude"])
    d = fetch_json(URLS["weather"], {
        "latitude": city[1], "longitude": city[2], "timezone": "auto", "forecast_days": 3,
        "wind_speed_unit": "ms",
        "current": "temperature_2m,apparent_temperature,relative_humidity_2m,wind_speed_10m,weather_code",
        "daily": "weather_code,temperature_2m_max,temperature_2m_min,precipitation_probability_max",
    })
    try:
        c, day = d["current"], d["daily"]
        out = ["%s: %s, %s" % (city[0], deg(c["temperature_2m"]), WMO.get(c["weather_code"], "?")),
               "Seziladi: %s, namlik %d%%, shamol %d m/s" % (
                   deg(c["apparent_temperature"]), c["relative_humidity_2m"], round(c["wind_speed_10m"]))]
        for i, name in enumerate(("Bugun", "Ertaga", "Indinga")):
            line = "%s: %s..%s, %s" % (name, deg(day["temperature_2m_min"][i]), deg(day["temperature_2m_max"][i]),
                                       WMO.get(day["weather_code"][i], "?"))
            p = day["precipitation_probability_max"][i]
            if p:
                line += ", yog'in %d%%" % p
            out.append(line)
    except (KeyError, IndexError, TypeError):
        raise ToolError("ob-havo javobini o'qib bo'lmadi")
    return "\n".join(out)


# ---------------- valyuta (Markaziy bank) ----------------

def money(d):
    """1234567.8 -> "1 234 567.80" (Decimal)."""
    s = "{:,.2f}".format(d).replace(",", " ")
    return s[:-3] if s.endswith(".00") else s


SOM = ("som", "uzs", "sum")


def currency(arg):
    data = fetch_json(URLS["currency"])
    try:
        rates = {x["Ccy"]: (Decimal(str(x["Rate"])) / Decimal(str(x.get("Nominal") or 1)), str(x.get("Diff", "")))
                 for x in data}
        date = data[0]["Date"]
    except (KeyError, IndexError, TypeError, InvalidOperation):
        raise ToolError("kurs javobini o'qib bo'lmadi")
    q = norm(arg)
    if not q:
        out = ["Markaziy bank, %s:" % date]
        for k in ("USD", "EUR", "RUB", "KZT"):
            if k in rates:
                diff = rates[k][1]
                out.append("%s: %s so'm (%s)" % (k, money(rates[k][0]), diff if diff.startswith("-") else "+" + diff))
        return "\n".join(out)
    m = re.match(r"^([\d\s.,]*)\s*([a-z]+)(?:\s+([a-z]+))?$", q)
    if not m:
        raise ToolError("masalan: 100 usd yoki 500000 som usd")
    try:
        amount = Decimal(m.group(1).replace(" ", "").replace(",", ".") or "1")
    except InvalidOperation:
        raise ToolError("son noto'g'ri")
    src, dst = m.group(2), m.group(3) or ("usd" if m.group(2) in SOM else "som")

    def rate(code):
        if code in SOM:
            return Decimal(1)
        if code.upper() not in rates:
            raise ToolError("valyuta topilmadi: " + code.upper())
        return rates[code.upper()][0]

    total = amount * rate(src) / rate(dst)
    name = lambda c: "so'm" if c in SOM else c.upper()
    return "%s %s = %s %s\n(Markaziy bank kursi, %s)" % (money(amount), name(src), money(total), name(dst), date)


# ---------------- yangiliklar va Vikipediya ----------------

def news(arg, url=None):
    try:
        root = ET.fromstring(fetch(url or URLS["news"]))
    except ET.ParseError:
        raise ToolError("yangiliklarni o'qib bo'lmadi")
    titles = []
    for it in root.iter("item"):
        t = " ".join((it.findtext("title") or "").split())
        if t:
            titles.append(t)
        if len(titles) >= 8:
            break
    if not titles:
        raise ToolError("yangilik topilmadi")
    return "\n".join("- " + t for t in titles)


def wiki(arg):
    if not arg.strip():
        raise ToolError("nima qidiraylik?")
    d = fetch_json(URLS["wiki"], {
        "action": "query", "generator": "search", "gsrsearch": arg.strip(), "gsrlimit": 1, "prop": "extracts",
        "exintro": 1, "explaintext": 1, "exlimit": 1, "format": "json",
    })
    pages = list(((d.get("query") or {}).get("pages") or {}).values())
    if not pages:
        raise ToolError("Vikipediyada topilmadi: " + arg.strip())
    text = " ".join((pages[0].get("extract") or "").split())
    if len(text) > 900:
        text = text[:900].rsplit(" ", 1)[0] + "..."
    return pages[0].get("title", "") + "\n" + (text or "(matn yo'q)")


def address(lat, lon):
    """Koordinata -> o'qiladigan manzil. Topilmasa bo'sh satr."""
    try:
        d = fetch_json(URLS["reverse"], {"lat": lat, "lon": lon, "format": "json", "zoom": 18})
    except ToolError:
        return ""
    return str(d.get("display_name") or "") if isinstance(d, dict) else ""


# ---------------- kalkulyator ----------------

def _calc(n):
    if isinstance(n, ast.Expression):
        return _calc(n.body)
    if isinstance(n, ast.Constant) and isinstance(n.value, (int, float)) and not isinstance(n.value, bool):
        return Decimal(str(n.value))
    if isinstance(n, ast.UnaryOp) and isinstance(n.op, (ast.USub, ast.UAdd)):
        v = _calc(n.operand)
        return -v if isinstance(n.op, ast.USub) else v
    if isinstance(n, ast.BinOp):
        a, b = _calc(n.left), _calc(n.right)
        if isinstance(n.op, ast.Add):
            return a + b
        if isinstance(n.op, ast.Sub):
            return a - b
        if isinstance(n.op, ast.Mult):
            return a * b
        if isinstance(n.op, ast.Div):
            return a / b
        if isinstance(n.op, ast.Pow):
            if abs(b) > 100:
                raise ToolError("daraja juda katta")
            return a ** b
    if isinstance(n, ast.Call) and isinstance(n.func, ast.Name) and n.func.id == "sqrt" and len(n.args) == 1:
        return _calc(n.args[0]).sqrt()
    raise ToolError("tushunmadim. Masalan: 2+2*5, 1500000/12, 200+15%, sqrt(81)")


def calc(arg):
    s = arg.strip().lower().replace(" ", "").replace(",", ".").replace("\u00d7", "*").replace(":", "/")
    s = s.replace("^", "**").replace("ildiz", "sqrt")
    s = re.sub(r"(?<=[\d)])x(?=[\d(])", "*", s)
    if not s or len(s) > 120:
        raise ToolError("misol yozing, masalan: 200+15%")
    m = re.match(r"^(.*[\d)])([+-])(\d+(?:\.\d+)?)%$", s)
    if m:  # 200+15% -> 200 ning ustiga 15 foiz
        s = "(%s)*(1%s%s/100)" % (m.group(1), m.group(2), m.group(3))
    else:
        s = re.sub(r"(\d+(?:\.\d+)?)%", r"(\1/100)", s)
    try:
        with localcontext() as c:
            c.prec = 28
            v = _calc(ast.parse(s, mode="eval"))
            v = round(v, 6)
    except (SyntaxError, ValueError, RecursionError, MemoryError):
        raise ToolError("misol noto'g'ri yozilgan")
    except DivisionByZero:
        raise ToolError("nolga bo'lib bo'lmaydi")
    except (InvalidOperation, Overflow):
        raise ToolError("hisoblab bo'lmadi (nolga bo'lish yoki juda katta son)")
    t = "{:,f}".format(v).replace(",", " ")
    if "." in t:
        t = t.rstrip("0").rstrip(".")
    return "%s = %s" % (arg.strip(), "0" if t == "-0" else t)


# ---------------- yozuvlar va eslatmalar ----------------

class Store:
    """Kichik JSON fayl (atomar yozish, thread-safe)."""

    def __init__(self, path):
        self.path = path
        self.lock = threading.Lock()

    def load(self):
        try:
            with open(self.path, "r", encoding="utf-8") as f:
                d = json.load(f)
            return d if isinstance(d, list) else []
        except (OSError, ValueError):
            return []

    def save(self, items):
        tmp = self.path + ".tmp"
        with open(tmp, "w", encoding="utf-8") as f:
            json.dump(items, f, ensure_ascii=False)
        os.replace(tmp, self.path)


def parse_number(arg, size):
    a = arg.strip()
    if not a.isdigit() or not 1 <= int(a) <= size:
        raise ToolError("raqam yozing: 1 dan %d gacha" % size if size else "ro'yxat bo'sh")
    return int(a)


class Notes:
    MAX = 100

    def __init__(self, path):
        self.store = Store(path)

    def add(self, arg):
        t = arg.strip()
        if not t:
            raise ToolError("yozuv bo'sh")
        with self.store.lock:
            items = self.store.load()
            if len(items) >= self.MAX:
                raise ToolError("yozuvlar %d ta bo'ldi, eskilarini o'chiring" % self.MAX)
            items.append(t)
            self.store.save(items)
            return "Yozildi (#%d): %s" % (len(items), t)

    def list(self, arg=""):
        items = self.store.load()
        if not items:
            return "Yozuv yo'q"
        return "\n".join("%d) %s" % (i + 1, t) for i, t in enumerate(items))

    def delete(self, arg):
        with self.store.lock:
            items = self.store.load()
            n = parse_number(arg, len(items))
            t = items.pop(n - 1)
            self.store.save(items)
            return "O'chirildi: " + t


def parse_when(arg, now):
    """"10 choy" -> 10 daqiqadan keyin; "2 soat dars"; "18:30 dorixona". Qaytaradi (vaqt, matn)."""
    a = arg.strip()
    m = re.match(r"^(\d{1,2}):(\d{2})\b\s*(.*)$", a)
    if m and int(m.group(1)) < 24 and int(m.group(2)) < 60:
        lt = time.localtime(now)
        at = time.mktime((lt.tm_year, lt.tm_mon, lt.tm_mday, int(m.group(1)), int(m.group(2)), 0, 0, 0, -1))
        if at <= now:
            at = time.mktime((lt.tm_year, lt.tm_mon, lt.tm_mday + 1, int(m.group(1)), int(m.group(2)), 0, 0, 0, -1))
        return at, m.group(3).strip() or "Vaqt bo'ldi"
    m = re.match(r"^(\d{1,4})\s*(soat|daqiqa|daq|minut|min)?(?:\s+(.*))?$", a, re.I)
    if m and int(m.group(1)) > 0:
        minutes = int(m.group(1)) * (60 if (m.group(2) or "").lower() == "soat" else 1)
        if minutes <= 7 * 24 * 60:
            return now + minutes * 60, (m.group(3) or "").strip() or "Vaqt bo'ldi"
    raise ToolError("masalan: 10 choy, 2 soat dars, 18:30 dorixona")


class Reminders:
    """Vaqti kelganda fire(matn) chaqiriladi. Fayl orqali server qayta yonganda ham saqlanadi."""
    MAX = 30

    def __init__(self, path, fire, clock=time.time):
        self.store = Store(path)
        self.fire = fire
        self.clock = clock

    def add(self, arg):
        at, text = parse_when(arg, self.clock())
        with self.store.lock:
            items = self.store.load()
            if len(items) >= self.MAX:
                raise ToolError("eslatmalar ko'p (%d ta)" % self.MAX)
            items.append({"at": at, "text": text})
            items.sort(key=lambda x: x["at"])
            self.store.save(items)
        return "%s da eslataman: %s" % (time.strftime("%d.%m %H:%M", time.localtime(at)), text)

    def list(self, arg=""):
        items = self.store.load()
        if not items:
            return "Eslatma yo'q"
        return "\n".join("%d) %s %s" % (i + 1, time.strftime("%d.%m %H:%M", time.localtime(x["at"])), x["text"])
                         for i, x in enumerate(items))

    def delete(self, arg):
        with self.store.lock:
            items = self.store.load()
            n = parse_number(arg, len(items))
            t = items.pop(n - 1)
            self.store.save(items)
            return "O'chirildi: " + t["text"]

    def tick(self):
        now = self.clock()
        with self.store.lock:
            items = self.store.load()
            due = [x for x in items if x["at"] <= now]
            if due:
                self.store.save([x for x in items if x["at"] > now])
        for x in due:
            self.fire(x["text"])
        return len(due)

    def start(self):
        def loop():
            while True:
                try:
                    self.tick()
                except OSError as e:
                    print("[eslatma] fayl xatosi: %s" % e)
                time.sleep(2)
        threading.Thread(target=loop, name="eslatma", daemon=True).start()
