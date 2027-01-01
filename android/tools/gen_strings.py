#!/usr/bin/env python3
"""Ilova ekranlaridagi hamma yozuv. Ishga tushirish: python3 gen_strings.py (values/strings_ui.xml ni yozadi)."""
import os

S = """
app_name = PultKoprik
back = Orqaga
close = Yopish
cancel = Bekor qilish
undo = Qaytarish
save = Saqlash
saved = Saqlandi
add = Qo'shish
remove = Olib tashlash
remove_named = Olib tashlash: %1$s
removed = Olib tashlandi: %1$s
clear = Tozalash
clear_ok = Tushunarli
copy = Nusxalash
copied = Nusxalandi
paste = Qo'yish
show = Ko'rsatish
hide = Yashirish
again = Qayta urinish
open_it = Ochish
allow = Ruxsat berish
denied = Ruxsat berilmadi
no_bluetooth = Bluetooth topilmadi
nokia = Nokia
nothing_found = Hech narsa topilmadi
checking = Tekshirilmoqda
searching = Aniqlanmoqda
save_and_check = Saqlash va tekshirish

# Bosh ekran
lcd_off = O'CHIQ
lcd_off_note = Nokia ulana olmaydi
lcd_permission = RUXSAT KERAK
lcd_permission_note = Bluetooth ruxsati berilmagan
lcd_no_bluetooth = BLUETOOTH YO'Q
lcd_no_bluetooth_note = Bu telefonda Nokia ulanmaydi
lcd_bluetooth_off = BLUETOOTH O'CHIQ
lcd_bluetooth_off_note = Yoqilsa, o'zi davom etadi
lcd_failed = QAYTA URINYAPMAN
lcd_failed_note = Bluetooth javob bermadi
lcd_wrong_pin = PIN BOSHQA
lcd_wrong_pin_note = Nokia'da shu yerdagi PIN'ni yozing
lcd_connected = NOKIA ULANDI
lcd_visible = KO'RINAMAN %1$s
lcd_visible_note = Nokia'da qidirishni boshlang
lcd_ready = TAYYOR
lcd_never = Nokia hali ulanmagan
lcd_last = Nokia oxirgi: %1$s
turn_on = Ko'prikni yoqish
stop = To'xtatish
give_permission = Ruxsat berish
enable_bluetooth = Yoqish
be_visible = Ko'rinsin
show_pin = Ko'rish
connect_nokia = Nokia ulash

# Klavishlar
commands = Buyruqlar
nokia_link = Nokia ulash
grants = Ruxsatlar
notes = Yozuvlar
reminders = Eslatmalar
modes = Rejimlar
sms = SMS
ai = AI
taxi = Taksi
log = Jurnal
settings = Sozlamalar
computer = Kompyuter
sites = Saytlar

# Buyruqlar
search_command = Buyruq qidirish
write_text = Matn yoki son
run = Bajarish
running = Bajarilmoqda
done = Bajarildi
failed = Bajarilmadi
picture = Rasm
show_on_nokia = Nokia ro'yxatida ko'rinsin
need_screen = Buning uchun "Ekran boshqaruvi" ruxsati kerak
need_messages = Buning uchun "Xabarlarni o'qish" ruxsati kerak
need_probe = Buning uchun kamera, joylashuv va ekran ruxsati kerak
need_key = Buning uchun AI kaliti kerak (bepul)
taxi_order = Taksi chaqirilsinmi?
taxi_order_note = Yandex Go'dagi buyurtma tugmasi bosiladi. Mashina keladi va pul to'lanadi.
taxi_order_yes = Taksi chaqirish

# Nokia ni ulash
link_now = %1$s hozir ulangan
link_last = %1$s ulangan edi: %2$s
link_wrong_pin = Nokia ulandi, lekin undagi PIN boshqa. Nokia'da 5-qadamdagi PIN'ni yozing.
step_bridge = Ko'prikni yoqing
step_jar = Nokia'ga ilova o'rnating
step_jar_note = NokiaPult.jar fayli. Nokia'da NokiaPult ochilayotgan bo'lsa, bu qadam kerak emas.
step_jar_send = Nokia'ga yuborish
step_pair = Telefonlarni bog'lang
step_pair_note = Redmi'ning Bluetooth oynasida Nokia'ni tanlang, ikkala telefonda ham tasdiqlang
open_bluetooth = Bluetooth oynasi
step_visible = Redmi'ni ko'rinadigan qiling
step_visible_note = Faqat birinchi marta. Nokia uni "%1$s" nomi bilan ko'radi.
step_nokia = Nokia'da PIN'ni yozing
step_nokia_note = NokiaPult > Sozlamalar > Avto, PIN, Saqlash. Redmi'ni o'zi topadi.
pin = PIN
pin_note = Nokia'da ham shu PIN turishi kerak. O'zgartirsangiz, Nokia'da ham yangilang.
pin_hint = Kamida 4 ta belgi
pin_random = Tasodifiy PIN
pin_saved = PIN saqlandi, Nokia'da ham yozing
change_pin = PIN'ni o'zgartirish
not_found_title = Nokia Redmi'ni topmayaptimi?
not_found_note = Bluetooth manzilini qo'lda yozsa ham bo'ladi
address_title = Bluetooth manzili
address_how = 1. "Telefon haqida" oynasida Bluetooth manzilini toping ("Holat" yoki "Статус" ichida).\\n2. Pastga yozib qo'ying.\\n3. Nokia'da: Sozlamalar > Bluetooth qurilma > Manzilni yozish.
address_open = Telefon haqida
address_hint = 5C:40:71:4A:B2:F0
address_type = Nokia'ga shuni yozing:

# Ruxsatlar
grants_given = Berilganlari
grant_bluetooth = Bluetooth
grant_bluetooth_note = Nokia ulanishi uchun. Usiz hech narsa ishlamaydi.
grant_notify = Bildirishnomalar
grant_notify_note = Eslatmalar va ko'prik holati ko'rinadi
grant_battery = Fonda ishlash
grant_battery_note = Telefon ko'prikni uxlatib qo'ymaydi
grant_autostart = Avtozapusk (Xiaomi)
grant_autostart_note = Telefon yonganda ko'prik ham yonadi. PultKoprik'ni yoqing.
grant_screen = Ekran boshqaruvi
grant_screen_note = Nokia'dan ekranni ko'rish, bosish, ilova ochish va qulflash. Ro'yxatda PultKoprik'ni yoqing.
grant_messages = Xabarlarni o'qish
grant_messages_note = Telegram, WhatsApp va SMS'ni Nokia'da o'qish va javob yozish
grant_probe = Kamera va joylashuv
grant_probe_note = Nokia'dan rasm olish va telefon qayerdaligini bilish
grant_popup = Fonda oyna ochish (Xiaomi)
grant_popup_note = Kamera va joylashuv uchun: "Fonda oyna ochish" va "Qulf ekranida ko'rsatish"ni yoqing
grant_restricted = Yoqib bo'lmasa: Ilova oynasi > yuqoridagi uch nuqta > Cheklangan sozlamalarga ruxsat. Keyin qayta urining.
grant_app_page = Ilova oynasi
grant_miui = Xiaomi oxirgi ikkitasining holatini aytmaydi, shuning uchun ularni o'zingiz tekshiring.

# Yozuv va eslatma
new_note = Yangi yozuv
edit_note = Yozuvni tahrirlash
notes_empty = Hozircha yozuv yo'q. Nokia'dan yozganlaringiz ham shu yerda turadi.
remind_what = Nimani eslatay?
in_10 = 10 daqiqadan keyin
in_30 = 30 daqiqadan keyin
in_hour = 1 soatdan keyin
at_clock = Soat bo'yicha
hour = Soat
minute = Daqiqa
more_of = %1$s: oshirish
less_of = %1$s: kamaytirish
every_day = Har kuni
remind = Eslatma qo'yish
time_is_up = Vaqt bo'ldi
reminders_empty = Eslatma yo'q. Vaqti kelganda telefon o'zi aytadi, Nokia'dan ham qo'ysa bo'ladi.
remind_channel = Eslatmalar
remind_title = Eslatma
remind_event = [Eslatma] %1$s

# Rejimlar
new_mode = Yangi rejim
mode = Rejim
mode_name = Nomi, masalan: Uyqu
mode_steps = Qadamlar
add_step = Qadam qo'shish
move_up = Yuqoriga
remove_mode = Rejimni olib tashlash
modes_note = Rejim Nokia'da bitta buyruq bo'lib ko'rinadi.

# SMS
sms_switch = SMS buyruqlarini qabul qilish
sms_cost = Internet va Bluetooth bo'lmasa ham ishlaydi. Har bir SMS operator narxida.
sms_numbers = Kimdan qabul qilinadi
sms_anyone = Raqam yozilmagan: PIN'ni bilgan har kim buyruq bera oladi. Nokia raqamini qo'shing.
sms_number = Nokia raqami: +998 90 123 45 67
sms_last = Oxirgi SMS
sms_reset = Hisobni boshidan boshlash
sms_reset_note = Nokia ilovasi qayta o'rnatilsa, "eski SMS" javobi kelishi mumkin. Shunda bosing.
sms_was_reset = Hisob boshidan boshlandi

# AI
ai_on = AI yordamchi yoqilgan
ai_off = AI ishlashi uchun bepul kalit kerak
ai_key_title = Google Gemini kaliti
ai_key_how = Saytda Google akkauntingiz bilan kiring, "Create API key"ni bosing va kalitni nusxalang.
ai_get_key = Bepul kalit olish
ai_key = Kalit
ai_probe = Bitta qisqa gap bilan salom ber.
ai_answered = Ishladi: %1$s
ai_privacy = Savol, ekran yoki kamera rasmi va xabarlar xulosasi Google Gemini'ga yuboriladi. AI taksi buyurtmasini tasdiqlay olmaydi.

# Taksi
taxi_empty = Manzil qo'shing: Nokia'dan tanlansa, Yandex Go shu joyga ochiladi
taxi_add = Yangi manzil
taxi_name = Nomi: uy, ish, bozor
taxi_spot = Koordinata yoki xarita havolasi
taxi_here = Hozirgi joyim
taxi_note = Koordinata: Yandex Kartada joyni bosib turing va nusxalang. Taksi faqat "Taksi tasdiqlash" buyrug'idan keyin chaqiriladi.

# Kompyuter
extra_note = Kompyuterda pult.py ochiq bo'lsa, uning buyruqlari ham Nokia ro'yxatiga qo'shiladi.
extra_added = Buyruqlari ro'yxatga qo'shiladi
extra_termux = Shu telefondagi Termux. Ochiq bo'lsa, o'z buyruqlari ham qo'shiladi.
extra_url = Manzili: 192.168.1.5:8080
extra_pin = PIN (bo'sh bo'lsa shu yerdagi)
extra_ok = Ulandi, buyruqlar: %1$d
termux_note = Bluetooth va SMS uchun endi kerak emas. Faqat internet orqali uzoqdan (ngrok) boshqarish uchun qoldiring.
termux_auto = Termux o'zi ochilsin
termux_open = Termux'ni ochish

# Jurnal
log_empty = Hozircha bo'sh. Nokia'dan kelgan buyruqlar shu yerda ko'rinadi.
clear_log = Jurnalni tozalash
log_cleared = Jurnal tozalandi
log_wrong_pin = Nokia'dagi PIN boshqa
log_bt_connected = Ulandi: %1$s
log_bt_error = Bluetooth xatosi: %1$s
log_termux_ok = Termux ochildi, server ishlayapti
log_termux_down = Termux ochildi, lekin server javob bermadi

# Saytlar
sites_note = Nokia'dagi Internet oynasining bosh sahifasida turadi.
site_hint = Sayt: kun.uz

# Sozlamalar
pin_row_note = Nokia'da ham shu turadi
auto_start = Telefon yonganda o'zi yoqilsin
say_reminders = Eslatmani ovoz bilan aytsin
news = Nima yangi
version = Versiya %1$s
update_check = Yangilanishni tekshirish
update_checking = Yangi versiya qidirilmoqda
update_none = Eng yangi versiya turibdi
update_ready = Yangi versiya tayyor: %1$s
update = Yangilash
update_loading = Yuklanmoqda
update_installing = O'rnatilmoqda
update_allow = Ochilgan oynada PultKoprik'ga ruxsat bering, keyin qaytib yana bosing
update_no_network = Internet yo'q yoki sekin
update_damaged = Fayl buzilib keldi
update_not_installed = O'rnatilmadi
backup_save = Zaxira saqlash
backup_open = Zaxiradan tiklash
backup_note = Yozuvlar, eslatmalar, rejimlar va manzillar. PIN va AI kaliti yozilmaydi.
backup_saved = Zaxira saqlandi
backup_failed = Zaxira saqlanmadi
backup_read = Zaxira tiklandi
backup_wrong = Bu PultKoprik zaxirasi emas
copy_report = Muammoni nusxalash
copy_report_note = Oxirgi xato va versiya. Shaxsiy ma'lumot yo'q.

# Xizmat
notif_channel = Nokia ko'prigi
notif_title = Nokia ko'prigi yoqilgan
notif_text = Nokia Bluetooth orqali ulana oladi
tile_name = Nokia ko'prigi
tile_on = Yoqilgan
tile_off = O'chiq
err_bad_request = noto'g'ri so'rov
"""

NEWS = [
    "Termux endi kerak emas: hamma buyruq ilovaning o'zida ishlaydi",
    "Yangi ko'rinish: LCD ekranda holat, oxirgi buyruqlar va raqamli klavishlar",
    "Nokia'ni ulash qadamlari: nima yetishmayotgani va PIN xatosi darhol ko'rinadi",
    "Buyruqni telefonning o'zida sinab ko'rish, keraksizini Nokia'dan yashirish",
    "O'z rejimlaringiz, har kungi eslatmalar va zaxira",
    "Bluetooth o'chib yonsa, ko'prik o'zi tiklanadi",
    "Ilova o'zi yangilanadi",
]


def esc(s):
    return s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;").replace("'", "\\'").replace('"', '\\"')


def main():
    here = os.path.dirname(os.path.abspath(__file__))
    out = ['<?xml version="1.0" encoding="utf-8"?>', "<!-- tools/gen_strings.py yasaydi: o'sha yerda o'zgartiring -->", "<resources>"]
    seen = set()
    for line in S.strip().split("\n"):
        if not line.strip() or line.startswith("#"):
            continue
        k, v = line.split(" = ", 1)
        assert k not in seen, k
        seen.add(k)
        out.append('    <string name="%s">%s</string>' % (k, esc(v).replace("\\\\n", "\\n")))
    out.append('    <string-array name="news">')
    out += ["        <item>%s</item>" % esc(x) for x in NEWS]
    out += ["    </string-array>", "</resources>", ""]
    with open(os.path.join(here, "..", "app", "src", "main", "res", "values", "strings_ui.xml"), "w", encoding="utf-8") as f:
        f.write("\n".join(out))


main()
