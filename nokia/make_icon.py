# 24x24 ikonka (power belgisi) - faqat standart kutubxona
import math, struct, sys, zlib
S = 24
def px(x, y):
    cx = cy = (S - 1) / 2.0
    # yumaloq burchakli fon
    r = 5
    dx = max(abs(x - cx) - (cx - r), 0); dy = max(abs(y - cy) - (cy - r), 0)
    if dx * dx + dy * dy > r * r:
        return (0, 0, 0, 0)
    bg = (24, 38, 72, 255)
    d = math.hypot(x - cx, y - cy + 0.5)
    ang = math.degrees(math.atan2(x - cx, -(y - cy)))
    if 5.0 <= d <= 7.4 and abs(ang) > 38:
        return (60, 220, 120, 255)
    if abs(x - cx) <= 1.1 and 3 <= y <= 11:
        return (60, 220, 120, 255)
    return bg
raw = b"".join(b"\x00" + b"".join(bytes(px(x, y)) for x in range(S)) for y in range(S))
def chunk(t, d):
    return struct.pack(">I", len(d)) + t + d + struct.pack(">I", zlib.crc32(t + d) & 0xffffffff)
png = b"\x89PNG\r\n\x1a\n" + chunk(b"IHDR", struct.pack(">IIBBBBB", S, S, 8, 6, 0, 0, 0)) + \
      chunk(b"IDAT", zlib.compress(raw, 9)) + chunk(b"IEND", b"")
open(sys.argv[1], "wb").write(png)
