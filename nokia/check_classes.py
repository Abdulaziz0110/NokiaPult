#!/usr/bin/env python3
"""
J2ME class fayllarini tekshirish (faqat standart kutubxona).
  python3 check_classes.py <stubs.jar> <classes_dir_yoki_jar> [--final]

Tekshiradi:
  * har bir murojaat qilingan klass / metod / maydon CLDC 1.1 + MIDP 2.0 stub'larida bor
    (yoki ilovaning o'z klassi) - Nokia'da NoClassDefFoundError / NoSuchMethodError bo'lmaydi
  * invokedynamic, MethodHandle va boshqa Java 7+ konstantalar yo'q
  * --final: class versiyasi <= 47 (Java 1.3) va tarmoqlanuvchi har bir metodda StackMap bor,
    StackMapTable yo'q (CLDC preverify bajarilgan)
"""
import struct
import sys
import zipfile
import os

# javac uchun kerak, lekin CLDC da yo'q - bytecode da bo'lmasligi shart
JAVAC_ONLY = {"java/lang/Cloneable", "java/io/Serializable"}

BRANCH_OPS = set(range(0x99, 0xA9)) | {0xC6, 0xC7, 0xC8, 0xC9, 0xAA, 0xAB}


def _op_len(code, i):
    """JVM buyrug'ining uzunligi (operandlari bilan)."""
    op = code[i]
    if op <= 0x0F or 0x1A <= op <= 0x35 or 0x3B <= op <= 0x83 or 0x85 <= op <= 0x98 \
            or 0xAC <= op <= 0xB1 or op in (0xBE, 0xBF, 0xC2, 0xC3):
        return 1
    if op in (0x10, 0x12, 0xA9, 0xBC) or 0x15 <= op <= 0x19 or 0x36 <= op <= 0x3A:
        return 2
    if op in (0x11, 0x13, 0x14, 0x84, 0xBB, 0xBD, 0xC0, 0xC1, 0xC6, 0xC7) \
            or 0x99 <= op <= 0xA8 or 0xB2 <= op <= 0xB8:
        return 3
    if op == 0xC5:
        return 4
    if op in (0xB9, 0xBA, 0xC8, 0xC9):
        return 5
    if op == 0xC4:  # wide
        return 6 if code[i + 1] == 0x84 else 4
    if op in (0xAA, 0xAB):
        p = (i + 4) & ~3
        if op == 0xAA:
            lo, hi = struct.unpack_from(">ii", code, p + 4)
            return p + 12 + 4 * (hi - lo + 1) - i
        npairs = struct.unpack_from(">i", code, p + 4)[0]
        return p + 8 + 8 * npairs - i
    raise ValueError("noma'lum opcode 0x%02x" % op)


def has_branch(code):
    i = 0
    while i < len(code):
        if code[i] in BRANCH_OPS:
            return True
        i += _op_len(code, i)
    return False


class ClassFile:
    def __init__(self, data):
        self.d = data
        p = 0
        magic, self.minor, self.major, n = struct.unpack_from(">IHHH", data, p)
        if magic != 0xCAFEBABE:
            raise ValueError("class emas")
        p += 10
        self.cp = [None] * n
        i = 1
        while i < n:
            tag = data[p]
            p += 1
            if tag == 1:
                ln = struct.unpack_from(">H", data, p)[0]
                self.cp[i] = (1, data[p + 2:p + 2 + ln].decode("utf-8", "replace"))
                p += 2 + ln
            elif tag in (3, 4):
                self.cp[i] = (tag, None)
                p += 4
            elif tag in (5, 6):
                self.cp[i] = (tag, None)
                p += 8
                i += 1
            elif tag in (7, 8, 16, 19, 20):
                self.cp[i] = (tag, struct.unpack_from(">H", data, p)[0])
                p += 2
            elif tag in (9, 10, 11, 12, 18, 17):
                self.cp[i] = (tag, struct.unpack_from(">HH", data, p))
                p += 4
            elif tag == 15:
                self.cp[i] = (tag, None)
                p += 3
            else:
                raise ValueError("noma'lum cp tag %d" % tag)
            i += 1
        self.access, this_i, super_i, ni = struct.unpack_from(">HHHH", data, p)
        p += 8
        self.name = self.cls(this_i)
        self.super = self.cls(super_i) if super_i else None
        self.interfaces = [self.cls(struct.unpack_from(">H", data, p + 2 * k)[0]) for k in range(ni)]
        p += 2 * ni
        self.fields, p = self._members(p)
        self.methods, p = self._members(p)

    def utf(self, i):
        return self.cp[i][1]

    def cls(self, i):
        return self.utf(self.cp[i][1])

    def _members(self, p):
        n = struct.unpack_from(">H", self.d, p)[0]
        p += 2
        out = []
        for _ in range(n):
            acc, ni, di, na = struct.unpack_from(">HHHH", self.d, p)
            p += 8
            attrs = {}
            for _ in range(na):
                an, al = struct.unpack_from(">HI", self.d, p)
                attrs[self.utf(an)] = self.d[p + 6:p + 6 + al]
                p += 6 + al
            out.append((self.utf(ni), self.utf(di), acc, attrs))
        return out, p

    def refs(self):
        classes, members = set(), set()
        for e in self.cp:
            if e is None:
                continue
            tag, v = e
            if tag == 7:
                classes.add(self.utf(v))
            elif tag in (9, 10, 11):
                ci, nti = v
                nt = self.cp[nti][1]
                members.add((tag, self.cls(ci), self.utf(nt[0]), self.utf(nt[1])))
        return classes, members

    def bad_tags(self):
        return sorted({e[0] for e in self.cp if e and e[0] in (15, 16, 17, 18, 19, 20)})


def load_dir_or_jar(path):
    out = {}
    if os.path.isdir(path):
        for root, _, files in os.walk(path):
            for f in files:
                if f.endswith(".class"):
                    with open(os.path.join(root, f), "rb") as fh:
                        c = ClassFile(fh.read())
                    out[c.name] = c
    else:
        with zipfile.ZipFile(path) as z:
            for n in z.namelist():
                if n.endswith(".class"):
                    c = ClassFile(z.read(n))
                    out[c.name] = c
    return out


def lookup(lib, app, cname, name, desc, is_field):
    """Klass va uning ota-klasslari/interfeyslarida a'zo bormi."""
    seen = set()
    stack = [cname]
    while stack:
        cn = stack.pop()
        if cn in seen or cn is None:
            continue
        seen.add(cn)
        c = app.get(cn) or lib.get(cn)
        if c is None:
            continue
        for (n, d, _a, _at) in (c.fields if is_field else c.methods):
            if n == name and d == desc:
                return True
        stack.append(c.super)
        stack.extend(c.interfaces)
    return False


def main():
    if len(sys.argv) < 3:
        print(__doc__)
        return 2
    lib = load_dir_or_jar(sys.argv[1])
    for k in JAVAC_ONLY:
        lib.pop(k, None)
    app = load_dir_or_jar(sys.argv[2])
    final = "--final" in sys.argv
    errors = []
    for cn, c in sorted(app.items()):
        if c.bad_tags():
            errors.append("%s: Java 7+ konstanta (invokedynamic/MethodHandle) %s" % (cn, c.bad_tags()))
        classes, members = c.refs()
        for r in classes:
            base = r.lstrip("[")
            if base.startswith("L"):
                base = base[1:-1]
            elif r.startswith("["):
                continue
            if base not in lib and base not in app:
                errors.append("%s: CLDC/MIDP da yo'q klass: %s" % (cn, base))
        for (tag, owner, name, desc) in members:
            if owner.startswith("["):
                continue  # massiv metodlari (clone) - CLDC da bor
            if not lookup(lib, app, owner, name, desc, tag == 9):
                errors.append("%s: yo'q a'zo %s.%s %s" % (cn, owner, name, desc))
        if final:
            if c.major > 47:
                errors.append("%s: class versiyasi %d.%d (<=47 kerak)" % (cn, c.major, c.minor))
            for (n, d, _a, attrs) in c.methods:
                code = attrs.get("Code")
                if code is None:
                    continue
                clen = struct.unpack_from(">I", code, 4)[0]
                body = code[8:8 + clen]
                q = 8 + clen
                nh = struct.unpack_from(">H", code, q)[0]
                q += 2 + 8 * nh
                sub = set()
                for _ in range(struct.unpack_from(">H", code, q)[0]):
                    ani, al = struct.unpack_from(">HI", code, q + 2)
                    sub.add(c.utf(ani))
                    q += 6 + al
                if "StackMapTable" in sub:
                    errors.append("%s.%s: StackMapTable (Java SE) bor" % (cn, n))
                if (nh > 0 or has_branch(body)) and "StackMap" not in sub:
                    errors.append("%s.%s: StackMap yo'q (preverify qilinmagan)" % (cn, n))
    for e in errors:
        print("XATO:", e)
    print("%s: %d klass tekshirildi, %d xato" % ("OK" if not errors else "MUVAFFAQIYATSIZ", len(app), len(errors)))
    return 1 if errors else 0


if __name__ == "__main__":
    sys.exit(main())
