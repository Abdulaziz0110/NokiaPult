# -*- coding: utf-8 -*-
"""
NokiaPult brauzeri: saytni Redmi (yoki kompyuter) internetidan oladi va Nokia uchun oddiy matn + havolalarga aylantiradi.
Nokia da internet bo'lmasa ham ishlaydi: sahifa Bluetooth orqali keladi. Faqat Python standart kutubxonasi.

So'rov (buyruq matni):
  ""            bosh sahifa
  "kun.uz"      saytni ochish (yoki to'liq manzil)
  "ob havo"     qidiruv
  "@7 3"        7-hujjatdagi 3-havola
  "@7 p2"       7-hujjatning 2-qismi

Javob:
  W <hujjat> <qism> <jami qism> TAB <sarlavha> TAB <manzil yoki qidiruv>
  matn qatorlari; havola: \\x01<raqam>\\x02<yozuv>\\x03, sarlavha qatori \\x04 bilan boshlanadi
"""

import base64
import html
import ipaddress
import re
import socket
import threading
import urllib.error
import urllib.request
import zlib
from collections import OrderedDict
from html.parser import HTMLParser
from urllib.parse import parse_qs, quote, quote_plus, urljoin, urlsplit, urlunsplit

from vositalar import ToolError

UA = "Mozilla/5.0 (Linux; Android 10; Mobile) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0 Mobile Safari/537.36"
MAX_BYTES = 3 * 1024 * 1024
PART_CHARS = 3000      # bitta qismdagi matn (Nokia xotirasi va Bluetooth tezligi uchun)
PART_LINKS = 60
KEEP_DOCS = 20
SEARCH = ["https://html.duckduckgo.com/html/?q=%s", "https://www.startpage.com/do/search?q=%s",
          "https://lite.duckduckgo.com/lite/?q=%s", "https://www.bing.com/search?q=%s"]
SITES = ["kun.uz", "gazeta.uz", "daryo.uz", "uz.wikipedia.org"]

L_ON, L_SEP, L_OFF, HEAD = "\x01", "\x02", "\x03", "\x04"

BLOCK = {"p", "div", "section", "article", "main", "header", "footer", "aside", "nav", "ul", "ol", "li", "table", "tr", "form",
         "blockquote", "pre", "figure", "figcaption", "address", "dl", "dt", "dd", "hr", "fieldset", "details", "summary", "center",
         "h1", "h2", "h3", "h4", "h5", "h6"}
SKIP = {"script", "style", "noscript", "template", "svg", "iframe", "object", "video", "audio", "canvas", "select", "button", "textarea"}
SIDE = {"nav", "header", "footer", "aside"}
VOID = {"br", "img", "hr", "input", "meta", "link", "source", "wbr", "area", "base", "col", "embed", "track", "param"}


class NoSuchSite(ToolError):
    pass


class NoAnswer(ToolError):
    pass


# ---------------- manzil va yuklash ----------------

def looks_like_url(s):
    if re.match(r"^https?://\S+$", s, re.I):
        return True
    return re.match(r"^[\w\-]+(\.[\w\-]+)*\.[^\W\d_]{2,}(:\d{1,5})?([/?#]\S*)?$", s, re.UNICODE) is not None


def clean_url(u):
    """To'liq, faqat ASCII manzil: kirill/o'zbek harfli yo'l va domenlar ham."""
    if not re.match(r"^[a-z][a-z0-9+.\-]*:", u, re.I) or re.match(r"^[\w.\-]+:\d+", u):
        u = "http://" + u
    p = urlsplit(u)
    if p.scheme.lower() not in ("http", "https") or not p.hostname:
        raise ToolError("bunday manzilni ochib bo'lmaydi")
    try:
        host = p.hostname.encode("idna").decode("ascii")
        port = p.port
    except (UnicodeError, ValueError):
        raise ToolError("manzil noto'g'ri")
    if port:
        host += ":%d" % port
    keep = "/%:=&?~#+!$,;'@()*[]"
    return urlunsplit((p.scheme.lower(), host, quote(p.path or "/", safe=keep), quote(p.query, safe=keep), ""))


def check_host(url):
    """Uy tarmog'i va telefonning ichki xizmatlari brauzerdan ochilmaydi (begona sahifadagi havola orqali ham)."""
    p = urlsplit(url)
    try:
        infos = socket.getaddrinfo(p.hostname, p.port or (443 if p.scheme == "https" else 80), type=socket.SOCK_STREAM)
    except (OSError, UnicodeError):
        raise NoSuchSite("sayt topilmadi: %s (Redmi da internet bormi?)" % p.hostname)
    for i in infos:
        if not ipaddress.ip_address(i[4][0].split("%")[0]).is_global:
            raise ToolError("ichki manzil ochilmaydi")


class Redirect(urllib.request.HTTPRedirectHandler):
    def redirect_request(self, req, fp, code, msg, headers, newurl):
        newurl = clean_url(newurl)
        CHECK(newurl)
        return super().redirect_request(req, fp, code, msg, headers, newurl)


CHECK = check_host   # testlarda almashtiriladi


def unpack(data, enc):
    enc = (enc or "").lower()
    try:
        if enc == "gzip" or data[:2] == b"\x1f\x8b":
            return zlib.decompressobj(31).decompress(data, MAX_BYTES * 2)
        if enc == "deflate":
            try:
                return zlib.decompressobj().decompress(data, MAX_BYTES * 2)
            except zlib.error:
                return zlib.decompressobj(-15).decompress(data, MAX_BYTES * 2)
    except zlib.error:
        raise ToolError("sahifa buzilib keldi")
    return data


def decode(data, ctype):
    names = []
    m = re.search(r"charset=[\"']?([\w\-]+)", ctype or "", re.I)
    if m:
        names.append(m.group(1))
    m = re.search(rb"<meta[^>]+charset=[\"']?([\w\-]+)", data[:4096], re.I)
    if m:
        names.append(m.group(1).decode("ascii"))
    for n in names + ["utf-8"]:
        try:
            return data.decode(n)
        except (LookupError, UnicodeDecodeError):
            continue
    if names:
        try:
            return data.decode(names[0], "replace")
        except LookupError:
            pass
    return data.decode("cp1251", "replace")


def load(url):
    """(oxirgi manzil, tur, matn)"""
    CHECK(url)
    req = urllib.request.Request(url, headers={
        "User-Agent": UA, "Accept": "text/html,application/xhtml+xml,text/plain;q=0.9,*/*;q=0.5",
        "Accept-Language": "uz,ru;q=0.8,en;q=0.6", "Accept-Encoding": "gzip, deflate"})
    try:
        with urllib.request.build_opener(Redirect).open(req, timeout=20) as r:
            ctype = r.headers.get("Content-Type", "")
            kind = ctype.split(";")[0].strip().lower()
            if kind and not (kind.startswith("text/") or "html" in kind or "xml" in kind or "json" in kind):
                size = r.headers.get("Content-Length", "")
                raise ToolError("bu sahifa emas, fayl (%s%s)" % (kind, ", %d KB" % (int(size) // 1024) if size.isdigit() else ""))
            data = unpack(r.read(MAX_BYTES), r.headers.get("Content-Encoding"))
            return r.geturl(), kind, decode(data, ctype)
    except urllib.error.HTTPError as e:
        raise ToolError({404: "bunday sahifa yo'q (404)", 403: "sayt kirishga ruxsat bermadi (403)"}.get(e.code, "sayt xatosi HTTP %d" % e.code))
    except (urllib.error.URLError, OSError, ValueError) as e:
        if isinstance(getattr(e, "reason", e), (socket.timeout, TimeoutError)):
            raise NoAnswer("sayt javob bermadi (vaqt tugadi)")
        raise NoAnswer("saytga ulanib bo'lmadi (Redmi da internet bormi?)")


# ---------------- HTML -> matn va havolalar ----------------

class Reader(HTMLParser):
    """Sahifaning o'qiladigan qismi: bloklar ro'yxati, har biri [(matn, havola raqami yoki 0), ...]."""

    def __init__(self, base):
        super().__init__(convert_charrefs=True)
        self.base = base
        self.title = ""
        self.links = []
        self.body, self.side = [], []
        self.stack = []
        self.cur = []
        self.head = False
        self.link = 0
        self.in_title = False
        self.pre = 0
        self.alt, self.linked = "", False   # rasmli havola: matni bo'lmasa, rasm nomi ko'rsatiladi

    # --- holat
    def skipping(self):
        return any(s[1] for s in self.stack)

    def on_side(self):
        return any(s[2] for s in self.stack)

    def flush(self):
        parts = self.cur
        self.cur = []
        text = "".join(t for t, _ in parts).strip()
        if text:
            (self.side if self.on_side() else self.body).append((self.head, parts))

    def handle_starttag(self, tag, attrs):
        a = dict(attrs)
        if tag == "title" and not self.title:
            self.in_title = True
            return
        if tag == "base" and a.get("href"):
            self.base = urljoin(self.base, a["href"])
        if tag in BLOCK:
            self.flush()
        # "S:0" - sayt matni keyinroq yuborilgan qism (React): brauzerda skript uni joyiga qo'yadi, ko'rinadigan matn
        hidden = ("hidden" in a and not re.match(r"S:\w+$", a.get("id") or "")) or (a.get("aria-hidden") or "").lower() == "true" or \
            re.search(r"display\s*:\s*none", a.get("style") or "", re.I) is not None
        if tag not in VOID:
            role = (a.get("role") or "").lower()
            side = tag in SIDE or role in ("navigation", "banner", "contentinfo")
            if tag == "header" and any(s[0] in ("article", "main") for s in self.stack):
                side = False   # maqolaning o'z sarlavhasi
            self.stack.append((tag, tag in SKIP or hidden, side))
        if self.skipping():
            return
        if tag == "br":
            self.flush()
        elif tag in ("h1", "h2", "h3", "h4"):
            self.head = True
        elif tag == "pre":
            self.pre += 1
        elif tag == "li":
            self.cur.append(("- ", 0))
        elif tag in ("td", "th") and self.cur:
            self.cur.append((" | ", 0))
        elif tag == "a":
            self.link = self.add_link(a.get("href"))
            self.alt, self.linked = "", False
        elif tag == "img" and self.link and not self.alt:
            self.alt = (a.get("alt") or "").strip()

    def handle_startendtag(self, tag, attrs):
        self.handle_starttag(tag, attrs)
        if tag not in VOID:
            self.handle_endtag(tag)

    def handle_endtag(self, tag):
        if tag == "title":
            self.in_title = False
            return
        if tag in VOID:
            return
        if tag in BLOCK:
            self.flush()
        if tag in ("h1", "h2", "h3", "h4"):
            self.head = False
        elif tag == "pre":
            self.pre = max(0, self.pre - 1)
        elif tag == "a":
            if self.link and self.alt and not self.linked and not self.skipping():
                self.cur.append((self.alt, self.link))
            self.link = 0
        # yopilmagan teglarga chidamli: eng yaqin mos tegning ustidagilari ham yopiladi
        for i in range(len(self.stack) - 1, -1, -1):
            if self.stack[i][0] == tag:
                del self.stack[i:]
                break

    def handle_data(self, data):
        if self.in_title:
            self.title += data
            return
        if self.skipping():
            return
        if self.link and data.strip():
            self.linked = True
        if self.pre:
            for k, line in enumerate(data.split("\n")):
                if k:
                    self.flush()
                self.cur.append((line, self.link))
        else:
            self.cur.append((data, self.link))

    def close(self):
        super().close()
        self.flush()

    def add_link(self, href):
        href = (href or "").strip()
        if not href or href.startswith("#"):
            return 0
        try:
            u = urljoin(self.base, href)
            p = urlsplit(u)
        except ValueError:
            return 0
        if p.scheme.lower() not in ("http", "https"):
            return 0
        u = unwrap(u)
        if u in self.links:
            return self.links.index(u) + 1
        self.links.append(u)
        return len(self.links)


def unwrap(u):
    """Qidiruv tizimining oraliq havolasidan haqiqiy manzilni oladi."""
    p = urlsplit(u)
    if p.hostname and p.hostname.endswith("duckduckgo.com") and p.path.startswith("/l/"):
        t = parse_qs(p.query).get("uddg", [""])[0]
        if t.startswith("http"):
            return t
    if p.hostname and p.hostname.endswith("bing.com") and p.path.startswith("/ck/"):
        t = parse_qs(p.query).get("u", [""])[0][2:]
        try:
            t = base64.urlsafe_b64decode(t + "=" * (-len(t) % 4)).decode("utf-8")
        except ValueError:
            return u
        if t.startswith("http"):
            return t
    return u


# boshqaruv belgilari, ko'rinmas belgilar va Nokia shriftida yo'q rasmchalar (emoji)
CTRL = re.compile("[\x00-\x08\x0b-\x1f\x7f\u00ad\u200b-\u200f\u2028-\u202e\u2060\u2300-\u23ff\u2460-\u24ff\u25a0-\u27bf"
                  "\u2b00-\u2bff\ue000-\uf8ff\ufe00-\ufe0f\ufeff\U00010000-\U0010ffff]")
SIMPLE = str.maketrans({"\u2018": "'", "\u2019": "'", "\u02bb": "'", "\u02bc": "'", "\u201b": "'", "\u201c": '"', "\u201d": '"', "\u201e": '"',
                        "\u2010": "-", "\u2011": "-", "\u2012": "-", "\u2013": "-", "\u2014": "-", "\u2212": "-", "\u2022": "-", "\u2026": "...",
                        "\xa0": " ", "\u2009": " ", "\u202f": " ", "\u203a": ">", "\u2039": "<", "\u2192": "->", "\u2190": "<-"})


def plain(s):
    return CTRL.sub("", s.translate(SIMPLE))


def squash(parts):
    """Bo'laklarni bitta qatorga yig'adi: ortiqcha bo'shliqsiz, havolalar belgilangan."""
    out, last_space = [], True
    k = 0
    while k < len(parts):
        n = parts[k][1]
        text = ""
        while k < len(parts) and parts[k][1] == n:   # bitta havolaning bo'laklari birga
            text += parts[k][0]
            k += 1
        text = re.sub(r"\s+", " ", plain(text))
        if last_space:
            text = text.lstrip()
        if not text:
            continue
        last_space = text.endswith(" ")
        if n and text.strip():
            lead = " " if text.startswith(" ") else ""
            tail = " " if text.endswith(" ") else ""
            out.append("%s%s%d%s%s%s%s" % (lead, L_ON, n, L_SEP, text.strip(), L_OFF, tail))
        else:
            out.append(text)
    return "".join(out).strip()


def visible(line):
    """Ko'rinadigan matn uzunligi uchun: belgilar olib tashlanadi."""
    return re.sub("\x01\\d+\x02|[\x03\x04]", "", line)


ONE_LINK = re.compile("^(\x04?(?:- )?)\x01(\\d+)\x02([^\x03]*)\x03$")


def lines_of(blocks):
    out = []
    for head, parts in blocks:
        s = squash(parts)
        v = visible(s).strip()
        if not v or v in ("-", "|", "·", "•"):
            continue
        line = (HEAD if head else "") + s
        if out and out[-1].lstrip(HEAD) == s:
            continue
        # sarlavha, rasm va vaqt bir xil havola bo'lsa, faqat eng uzuni bosiladigan qoladi (joystik ortiqcha bosilmasin)
        m, k = ONE_LINK.match(line), ONE_LINK.match(out[-1]) if out else None
        if m and k and m.group(2) == k.group(2):
            if len(k.group(3)) < len(m.group(3)):
                out[-1] = k.group(1) + k.group(3)
            else:
                line = m.group(1) + m.group(3)
        out.append(line)
    return out


def split_long(line, limit):
    """Juda uzun abzasni bo'ladi (havola belgilari orasidan emas)."""
    if len(line) <= limit:
        return [line]
    out, cur, depth = [], "", False
    for word in re.split(r"( )", line):
        if len(cur) >= limit and not depth and word == " ":
            out.append(cur)
            cur = ""
            continue
        cur += word
        on, off = cur.rfind(L_ON), cur.rfind(L_OFF)
        depth = on > off
    if cur.strip():
        out.append(cur)
    return out


def paginate(lines):
    parts, cur, size, links = [], [], 0, 0
    for raw in lines:
        for line in split_long(raw, PART_CHARS):
            n, k = len(visible(line)), line.count(L_ON)
            if cur and (size + n > PART_CHARS or links + k > PART_LINKS):
                parts.append(cur)
                cur, size, links = [], 0, 0
            cur.append(line)
            size += n + 1
            links += k
    if cur:
        parts.append(cur)
    return parts or [["(bo'sh sahifa)"]]


class Doc:
    def __init__(self, title, lines, links, url=""):
        self.title = " ".join(plain(title).split())[:80] or "Sahifa"
        self.parts = paginate(lines)
        self.links = links
        url = " ".join(url.split())
        self.url = url if len(url) <= 300 else ""   # Nokia shu matn bilan sahifani qaytadan so'ray oladi


def menu_first(lines):
    """Sahifa boshida turgan menyu (ketma-ket qisqa havolalar) necha qator."""
    n = links = 0
    for line in lines:
        rest = re.sub("\x01[^\x03]*\x03", "", line)
        if line.startswith(HEAD) or len(rest.strip(" -|\u00b7,")) > 30 or any(len(x) > 28 for x in re.findall("\x02([^\x03]*)\x03", line)):
            break
        n += 1
        links += L_ON in line
    return n if links >= 5 and links * 10 >= n * 6 and n < len(lines) else 0


def read_html(url, text):
    r = Reader(url)
    try:
        r.feed(text)
        r.close()
    except (ValueError, AssertionError):   # juda buzuq HTML: shu yergacha o'qilgani ko'rsatiladi
        r.flush()
    body, side = lines_of(r.body), lines_of(r.side)
    if not body and not side:
        body.append("Bu sayt faqat zamonaviy brauzerda ochiladi, matni yo'q.")
    n = menu_first(body)
    body, side = body[n:], body[:n] + side
    if side:
        body += [HEAD + "Sayt menyusi"] + side
    return Doc(r.title or urlsplit(url).hostname or url, body, r.links, url)


def read_feed(url, text):
    """RSS/Atom yangiliklar tasmasi: sarlavha (havola) va qisqa izoh."""
    def field(xml, names):
        m = re.search(r"<(?:%s)(?:\s[^>]*)?>(.*?)</(?:%s)>" % (names, names), xml, re.S)
        if not m:
            return ""
        v = re.sub(r"<!\[CDATA\[(.*?)\]\]>", lambda c: c.group(1), m.group(1), flags=re.S)
        for _ in range(2):   # matn ichida HTML ham bo'lishi mumkin
            v = html.unescape(re.sub(r"<[^>]*>", " ", v))
        return " ".join(plain(v).split())

    lines, links = [], []
    items = re.findall(r"<(item|entry)[\s>](.*?)</\1>", text, re.S)
    for _, xml in items[:60]:
        title, link = field(xml, "title"), field(xml, "link")
        if not link:
            m = re.search(r"<link[^>]*href=[\"']([^\"']+)", xml)
            link = html.unescape(m.group(1)) if m else ""
        link = urljoin(url, link)
        if not title or not link.startswith("http"):
            continue
        links.append(link)
        lines.append("%s%d%s%s%s" % (L_ON, len(links), L_SEP, title, L_OFF))
        about = field(xml, "description|summary")
        if about and about != title:
            lines.append(about[:200])
    head = re.split(r"<(?:item|entry)[\s>]", text, maxsplit=1)[0]
    return Doc(field(head, "title") or urlsplit(url).hostname, lines or ["(yangiliklar yo'q)"], links, url)


def open_url(url):
    url = clean_url(url)
    try:
        final, kind, text = load(url)
    except NoAnswer as e:
        # "http://" yozilmagan manzil: ba'zi saytlar faqat https da ishlaydi
        if not url.startswith("http://"):
            raise
        try:
            final, kind, text = load("https://" + url[7:])
        except NoAnswer:
            raise e
    if "html" in kind or re.match(r"\s*(<!doctype html|<html)", text[:200], re.I):
        return read_html(final, text)
    if re.search(r"<(rss|feed|rdf:RDF)[\s>]", text[:2000]):
        return read_feed(final, text)
    return Doc(urlsplit(final).path.rsplit("/", 1)[-1] or final, [plain(x.replace("\t", " ")).rstrip() for x in text.split("\n") if x.strip()], [], final)


class Results(HTMLParser):
    """Qidiruv natijalari: sarlavha + manzil + izoh (DuckDuckGo html/lite, Startpage, Bing)."""

    TITLE = re.compile(r"(^|\s)(result__a|result-link)(\s|$)")
    TEXT = re.compile(r"(^|\s)(result__snippet|result-snippet|b_caption|b_lineclamp\d)(\s|$)")

    def __init__(self, base):
        super().__init__(convert_charrefs=True)
        self.base = base
        self.items = []
        self.mode = None
        self.depth = 0
        self.bing = 0
        self.quiet = False
        self.href = ""

    def handle_starttag(self, tag, attrs):
        a = dict(attrs)
        cls = a.get("class") or ""
        if tag in ("style", "script"):
            self.quiet = True
        if tag == "li":
            self.bing = 1 if "b_algo" in cls else 0
            self.href = ""
        if tag == "a":
            self.href = a.get("href") or ""
        # Bing: <h2><a> (kompyuter) yoki <a><h2> (telefon)
        if tag == "h2" and self.bing == 1 and not self.href:
            self.bing = 2
        elif (tag == "a" and (self.TITLE.search(cls) or self.bing == 2) or tag == "h2" and self.bing == 1) and self.href:
            if self.add(self.href):
                self.bing = 3 if self.bing else 0
                return
        if self.mode is None and self.items and (tag == "p" or self.TEXT.search(cls)) and not self.items[-1][2]:
            self.mode, self.depth = 2, 0
        elif self.mode and tag not in VOID:
            self.depth += 1

    def add(self, href):
        try:
            u = unwrap(urljoin(self.base, href))
            host = urlsplit(u).hostname or ""
        except ValueError:
            return False
        if not u.startswith("http") or host == urlsplit(self.base).hostname or re.search(r"(^|\.)(duckduckgo|startpage|bing)\.com$", host):
            return False   # reklama va qidiruv tizimining o'z havolalari
        self.items.append([u, "", ""])
        self.mode, self.depth = 1, 0
        return True

    def handle_endtag(self, tag):
        if tag == "a":
            self.href = ""
        if tag in ("style", "script"):
            self.quiet = False
        if self.mode and tag not in VOID:
            if self.depth == 0:
                self.mode = None
            else:
                self.depth -= 1

    def handle_data(self, data):
        if self.mode and self.items and not self.quiet:
            self.items[-1][self.mode] += data


def search(q):
    err = None
    for engine in SEARCH:
        try:
            final, _, text = load(engine % quote_plus(q))
        except ToolError as e:
            err = e
            continue
        r = Results(final)
        r.feed(text)
        items, seen = [], set()
        for u, t, s in r.items:
            t, s = (" ".join(plain(x).split()) for x in (t, s))
            if t and u not in seen:
                seen.add(u)
                items.append((u, t, s))
        if items:
            lines, links = [], []
            for u, t, s in items[:12]:
                links.append(u)
                lines.append("%s%d%s%s%s" % (L_ON, len(links), L_SEP, t, L_OFF))
                lines.append(short_url(u) + (": " + s[:180] if s else ""))
            return Doc(q, lines, links, q)
    if err is not None:
        raise err
    raise ToolError("hech narsa topilmadi: " + q)


def short_url(u):
    p = urlsplit(u)
    host = (p.hostname or "")
    return host[4:] if host.startswith("www.") else host


# ---------------- Nokia bilan suhbat ----------------

class Browser:
    """Oxirgi ochilgan sahifalarni eslab turadi: havola va qismlar raqam bilan so'raladi."""

    def __init__(self):
        self.docs = OrderedDict()
        self.last = 0
        self.lock = threading.Lock()

    def keep(self, doc):
        with self.lock:
            self.last += 1
            self.docs[self.last] = doc
            while len(self.docs) > KEEP_DOCS:
                self.docs.popitem(last=False)
            return self.last

    def show(self, n, part):
        with self.lock:
            doc = self.docs.get(n)
            if doc is not None:
                self.docs.move_to_end(n)
        if doc is None:
            raise ToolError("sahifa eskirgan, qaytadan oching")
        part = max(1, min(part, len(doc.parts)))
        return "W %d %d %d\t%s\t%s\n%s" % (n, part, len(doc.parts), doc.title, doc.url, "\n".join(doc.parts[part - 1]))

    def home(self, sites):
        sites = [s for s in sites if looks_like_url(s)] or SITES
        lines = ["Qidirish yoki manzil yozish: 0 tugmasi.", HEAD + "Saytlar"]
        lines += ["%s%d%s%s%s" % (L_ON, i + 1, L_SEP, s, L_OFF) for i, s in enumerate(sites)]
        return Doc("Internet", lines, list(sites))

    def run(self, arg, sites=()):
        arg = arg.strip()
        if not arg:
            return self.show(self.keep(self.home(sites)), 1)
        m = re.match(r"^@(\d{1,9}) (p?)(\d{1,5})$", arg)
        if m:
            n, k = int(m.group(1)), int(m.group(3))
            if m.group(2):
                return self.show(n, k)
            with self.lock:
                doc = self.docs.get(n)
            if doc is None or not 1 <= k <= len(doc.links):
                raise ToolError("sahifa eskirgan, qaytadan oching")
            return self.show(self.keep(open_url(doc.links[k - 1])), 1)
        if not looks_like_url(arg):
            doc = search(arg)
        else:
            try:
                doc = open_url(arg)
            except NoSuchSite:
                if "://" in arg:
                    raise
                doc = search(arg)   # nuqtali oddiy so'z bo'lishi mumkin
        return self.show(self.keep(doc), 1)
