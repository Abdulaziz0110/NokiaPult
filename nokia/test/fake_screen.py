# MidletFlowTest uchun: PultKoprik ekran javoblarining o'rnini bosadi (format bir xil)
import sys
cmd = sys.argv[1]
arg = sys.argv[2] if len(sys.argv) > 2 else ""
out = {
    "ekran": "Ekran: Test\n1. Salom *\n2. Dunyo",
    "bos": "Bosildi: %s\nEkran: Keyingi\n1. Yangi element (arg=%s)" % (arg, arg),
    "surish": "Surildi: %s\nEkran: Surish\n1. Surildi %s" % (arg, arg),
    "yozish": "Yozildi\nEkran: Yozish\n1. Yozildi %s" % arg,
    "orqaga": "Orqaga bosildi\nEkran: Bosh\n1. A\n2. B\n3. C",
    "uy": "Bosh ekran\nEkran: Launcher",
    "ekran_rasm": "IMG /9j/4AAQSkZJRgABAQ==",
    "ai": "Javob: %s" % arg,
    "ai_yangi": "Yangi suhbat boshlandi.",
    "xabarlar": "Xabarlar (2):\n1. [Telegram] Ali: salom (21:40) \u21a9\n2. [SMS] Kod 1234 (21:41)",
    "xabar_och": "Redmi da ochildi: Telegram\nEkran: Telegram\n1. Ali\n2. Xabar yozish",
    "xabar_javob": "Javob yuborildi: %s" % arg,
}[cmd]
print(out)
