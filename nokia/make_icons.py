# Nokia menyusi uchun 16x16 ikonkalar va 64x64 logotip (PIL, 4x katta chizib kichraytiriladi)
import sys
from PIL import Image, ImageDraw

OUT = sys.argv[1]
S = 64  # ish o'lchami (16 * 4)
W = (255, 255, 255, 255)

def base(color):
    im = Image.new("RGBA", (S, S), (0, 0, 0, 0))
    d = ImageDraw.Draw(im)
    d.rounded_rectangle([0, 0, S - 1, S - 1], radius=14, fill=color)
    return im, d

def save(im, name, size=16):
    im.resize((size, size), Image.LANCZOS).save("%s/%s" % (OUT, name))

def phone():
    im, d = base((47, 128, 237, 255))
    d.rounded_rectangle([20, 8, 44, 56], radius=5, outline=W, width=5)
    d.ellipse([29, 46, 35, 52], fill=W)
    return im

def note():
    im, d = base((156, 77, 204, 255))
    d.ellipse([12, 38, 30, 54], fill=W)
    d.rectangle([25, 12, 31, 46], fill=W)
    d.polygon([(25, 12), (50, 8), (50, 18), (31, 22)], fill=W)
    return im

def screen(color=(0, 150, 136, 255)):
    im, d = base(color)
    d.rounded_rectangle([8, 12, 56, 44], radius=4, outline=W, width=5)
    d.rectangle([28, 44, 36, 52], fill=W)
    d.rectangle([18, 50, 46, 55], fill=W)
    return im

def envelope():
    im, d = base((233, 30, 99, 255))
    d.rectangle([8, 16, 56, 48], outline=W, width=5)
    d.line([(9, 17), (32, 36), (55, 17)], fill=W, width=5)
    return im

def car():
    im, d = base((255, 179, 0, 255))
    d.polygon([(16, 30), (22, 16), (42, 16), (48, 30)], fill=W)
    d.rounded_rectangle([8, 28, 56, 44], radius=6, fill=W)
    d.ellipse([14, 40, 26, 52], fill=(40, 40, 40, 255))
    d.ellipse([38, 40, 50, 52], fill=(40, 40, 40, 255))
    return im

def chat():
    im, d = base((0, 172, 193, 255))
    d.rounded_rectangle([8, 10, 56, 42], radius=10, fill=W)
    d.polygon([(18, 40), (16, 54), (30, 40)], fill=W)
    for x in (20, 32, 44):
        d.ellipse([x - 4, 22, x + 4, 30], fill=(0, 172, 193, 255))
    return im

def terminal():
    im, d = base((55, 71, 79, 255))
    d.line([(14, 20), (28, 32), (14, 44)], fill=(60, 220, 120, 255), width=6)
    d.rectangle([32, 42, 50, 47], fill=W)
    return im

def bolt():
    im, d = base((244, 81, 30, 255))
    d.polygon([(36, 6), (14, 36), (30, 36), (24, 58), (50, 26), (34, 26)], fill=W)
    return im

def gear():
    im, d = base((96, 125, 139, 255))
    d.ellipse([14, 14, 50, 50], outline=W, width=8)
    for (x, y) in ((32, 8), (32, 56), (8, 32), (56, 32)):
        d.rectangle([x - 5, y - 5, x + 5, y + 5], fill=W)
    return im

def camera():
    im, d = base((94, 53, 177, 255))
    d.rounded_rectangle([7, 18, 57, 50], radius=6, fill=W)
    d.rectangle([22, 12, 42, 20], fill=W)
    d.ellipse([21, 22, 43, 44], fill=(94, 53, 177, 255))
    d.ellipse([27, 28, 37, 38], fill=W)
    return im

def globe():
    im, d = base((2, 119, 189, 255))
    d.ellipse([9, 9, 55, 55], outline=W, width=5)
    d.ellipse([22, 9, 42, 55], outline=W, width=4)
    d.line([(10, 32), (54, 32)], fill=W, width=4)
    return im

def clock():
    im, d = base((0, 137, 123, 255))
    d.ellipse([9, 9, 55, 55], fill=W)
    d.line([(32, 32), (32, 17)], fill=(0, 137, 123, 255), width=6)
    d.line([(32, 32), (44, 38)], fill=(0, 137, 123, 255), width=6)
    return im

def star():
    import math
    im, d = base((251, 140, 0, 255))
    pts = []
    for i in range(10):
        r = 25 if i % 2 == 0 else 11
        a = math.radians(-90 + i * 36)
        pts.append((32 + r * math.cos(a), 34 + r * math.sin(a)))
    d.polygon(pts, fill=W)
    return im

def pointer():
    im, d = base((198, 40, 40, 255))
    d.polygon([(18, 8), (18, 50), (28, 41), (36, 57), (44, 53), (36, 38), (50, 38)], fill=W)
    return im

def bell():
    im, d = base((46, 125, 50, 255))
    d.pieslice([16, 10, 48, 46], 180, 360, fill=W)
    d.rectangle([16, 27, 48, 42], fill=W)
    d.rectangle([10, 41, 54, 47], fill=W)
    d.ellipse([26, 47, 38, 57], fill=W)
    return im

icons = [phone(), note(), screen(), envelope(), car(), chat(), terminal(), screen((121, 85, 72, 255)), bolt(), gear(),
         camera(), globe(), clock(), star(), pointer(), bell()]
for i, im in enumerate(icons):
    save(im, "i%d.png" % i)

# logotip 64x64: quvvat belgisi
L = 256
im = Image.new("RGBA", (L, L), (0, 0, 0, 0))
d = ImageDraw.Draw(im)
d.rounded_rectangle([0, 0, L - 1, L - 1], radius=56, fill=(27, 42, 78, 255))
g = (60, 220, 120, 255)
d.arc([48, 56, 208, 216], start=-60, end=240, fill=g, width=22)
d.rounded_rectangle([117, 30, 139, 128], radius=10, fill=g)
im.resize((64, 64), Image.LANCZOS).save("%s/logo.png" % OUT)
print("ok")
