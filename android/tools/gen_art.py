#!/usr/bin/env python3
"""Ikonka, ilova belgisi va shriftlarni bitta joydan yasaydi.

    python3 gen_art.py <pixelarticons papkasi> <shriftlar papkasi>

Ikonkalar: Pixelarticons (MIT, Gerrit Halfmann). Shriftlar: Handjet va Ubuntu Sans (ochiq litsenziya).
Bluetooth belgisi, telefon rasmi va ilova belgisi shu faylning o'zida piksellab chizilgan.
"""
import os
import re
import shutil
import sys

from fontTools.pens.svgPathPen import SVGPathPen
from fontTools.svgLib.path import parse_path

HERE = os.path.dirname(os.path.abspath(__file__))
RES = os.path.join(HERE, "..", "app", "src", "main", "res")

ICONS = {
    "back": "arrow-left", "close": "close", "check": "check", "plus": "plus", "trash": "trash", "edit": "pencil",
    "copy": "copy", "send": "send", "next": "chevron-right", "up": "arrow-up", "down": "arrow-down", "search": "search",
    "play": "play", "power": "power", "eye": "eye", "eye_off": "eye-off", "refresh": "refresh", "download": "download", "upload": "upload",
    "warning": "warning-diamond", "info": "info-box", "external": "external-link", "gift": "gift", "bug": "bug", "archive": "archive",
    "commands": "smartphone", "shield": "shield", "notes": "notes", "alarm": "alarm-clock", "zap": "zap", "mail": "mail", "robot": "robot",
    "car": "car", "list": "list-box", "gear": "gear", "computer": "computer", "key": "key", "link": "link",
    "battery_full": "battery-full", "battery_medium": "battery-medium", "battery_low": "battery-low", "battery": "battery",
    "light": "lightbulb", "light_off": "lightbulb-off", "bell": "bell", "bell_ring": "bell-ring", "vibrate": "vibrate", "sun": "sun", "lock": "lock",
    "image": "image", "volume": "volume-3", "volume_down": "volume-1", "volume_off": "volume-x", "music": "music", "pause": "pause",
    "mic": "mic", "screen": "text-align-left-box", "hand": "pointer", "move": "move", "keyboard": "keyboard", "home": "home", "grid": "grid-3x3",
    "panel": "window-frame", "message": "message-text", "reply": "message-reply-glyph", "camera": "camera", "pin": "map-pin", "cloud": "cloud-sun",
    "coins": "coins", "article": "article", "book": "book-open", "calculator": "calculator", "globe": "globe", "clock": "clock",
    "languages": "languages", "sparkles": "sparkles", "terminal": "terminal", "phone": "phone",
}

BLUETOOTH = """
........................
........................
...........##...........
...........###..........
...........####.........
...........##.##........
......#....##..##.......
......##...##...##......
.......##..##..##.......
........##.##.##........
.........######.........
..........####..........
..........####..........
.........######.........
........##.##.##........
.......##..##..##.......
......##...##...##......
......#....##..##.......
...........##.##........
...........####.........
...........###..........
...........##...........
........................
........................
"""

# Tugmali telefon va uning to'lqini: ilova belgisi, bildirishnoma va ekrandagi rasm
PHONE = """
...########.............
..##########............
..##......##............
..##......##....#.......
..##......##..#..#......
..##......##...#..#.....
..##......##...#..#.....
..##......##...#..#.....
..##......##..#..#......
..##......##....#.......
..##########............
..##########............
..#..#..#..#............
..##########............
..#..#..#..#............
..##########............
..#..#..#..#............
..##########............
..##########............
...########.............
"""


def rects(art):
    """Piksellar -> gorizontal bo'laklar (x, y, en)."""
    out = []
    for y, row in enumerate(art.strip("\n").split("\n")):
        for m in re.finditer("#+", row):
            out.append((m.start(), y, len(m.group())))
    return out


def joined(art):
    """Bir xil enli ustma-ust bo'laklarni bitta to'rtburchakka qo'shadi: orasida chiziq ko'rinmaydi."""
    done = []
    for x, y, w in rects(art):
        for r in done:
            if r[0] == x and r[2] == w and r[1] + r[3] == y:
                r[3] += 1
                break
        else:
            done.append([x, y, w, 1])
    return done


def path(art, size=1.0, dx=0.0, dy=0.0):
    f = lambda v: ("%.3f" % v).rstrip("0").rstrip(".")
    return "".join("M%s,%sh%sv%sh-%sz" % (f(dx + x * size), f(dy + y * size), f(w * size), f(h * size), f(w * size)) for x, y, w, h in joined(art))


def vector(name, data, view=24, size=24, color="#FF000000", extra="", folder="drawable"):
    os.makedirs(os.path.join(RES, folder), exist_ok=True)
    with open(os.path.join(RES, folder, name + ".xml"), "w", encoding="utf-8") as f:
        f.write('<vector xmlns:android="http://schemas.android.com/apk/res/android" android:width="%gdp" android:height="%gdp" '
                'android:viewportWidth="%g" android:viewportHeight="%g">\n%s    <path android:fillColor="%s" android:pathData="%s" />\n</vector>\n'
                % (size, size, view, view, extra, color, data))


def absolute(d):
    """Nisbiy "zm7 2" buyruqlarini Android boshqacha o'qiydi (yopilgan shakldan keyin), shuning uchun hammasi mutlaq qilinadi."""
    pen = SVGPathPen(None)
    parse_path(d, pen)
    return pen.getCommands()


def icons(folder):
    for name, source in ICONS.items():
        for variant in ("-sharp", ""):
            p = os.path.join(folder, "svg", source + variant + ".svg")
            if os.path.exists(p):
                break
        svg = open(p, encoding="utf-8").read()
        vector("ic_" + name, absolute(" ".join(re.findall(r'<path[^>]* d="([^"]+)"', svg))))
    vector("ic_bluetooth", path(BLUETOOTH))
    vector("ic_nokia", path(PHONE, dx=2, dy=2))
    vector("ic_stat_bridge", path(PHONE, dx=2, dy=2), color="#FFFFFFFF")


def launcher():
    # 108 dp lik belgi, ko'rinadigan o'rtasi 66 dp
    cell = 2.7
    w, h = 20 * cell, 20 * cell
    data = path(PHONE, cell, (108 - 18 * cell) / 2, (108 - h) / 2)
    vector("ic_launcher_foreground", data, 108, 108, "#FF1B2510")
    vector("ic_launcher_mono", data, 108, 108, "#FFFFFFFF")
    with open(os.path.join(RES, "mipmap-anydpi", "ic_launcher.xml"), "w", encoding="utf-8") as f:
        f.write('<?xml version="1.0" encoding="utf-8"?>\n<adaptive-icon xmlns:android="http://schemas.android.com/apk/res/android">\n'
                '    <background android:drawable="@color/lcd" />\n    <foreground android:drawable="@drawable/ic_launcher_foreground" />\n'
                '    <monochrome android:drawable="@drawable/ic_launcher_mono" />\n</adaptive-icon>\n')


def fonts(folder):
    os.makedirs(os.path.join(RES, "font"), exist_ok=True)
    for source, name in (("h600.ttf", "handjet"), ("ubuntu400.ttf", "ubuntu_400"), ("ubuntu700.ttf", "ubuntu_700")):
        shutil.copy(os.path.join(folder, source), os.path.join(RES, "font", name + ".ttf"))


if __name__ == "__main__":
    icons(sys.argv[1])
    launcher()
    if len(sys.argv) > 2:
        fonts(sys.argv[2])
