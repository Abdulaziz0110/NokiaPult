# NokiaPult — STATUS

Sana: 2026-12-07 · Versiya: 1.0.0

## VERIFIED (shu muhitda ishga tushirib tekshirilgan)

- **Server `pult.py`** — 23 ta unit/HTTP test o'tdi: nonce bir martalik va 120 s da eskiradi; imzo buyruq+argumentga bog'langan;
  5 ta xato PIN → 10 daqiqa blok; argumentda `; & | $ ( ) ` " %` va yangi qator rad etiladi; timeout, chiqish kodi, topilmagan dastur,
  `cwd`, fon rejimi (`wait:false`); brauzer sahifasi (`/`, `/w`); standart `"pin": "ALMASHTIRING"` bilan server ishga tushmaydi.
- **Termux konfiguratsiyasi** — Linux'da haqiqiy HTTP orqali `holat` va `skript` buyruqlari bajarildi.
- **`PultCore` (Nokia mantiqi)** — 35/35 test: SHA-1 standart vektorlari (bo'sh, "abc", 56/55/63/64/1000 bayt, UTF-8),
  URL kodlash, manzilni normallashtirish (`https://` → `http://`), ro'yxat tahlili, imzo Python server bilan baytma-bayt mos.
- **MIDlet oqimi `PultMIDlet`** — haqiqiy kod soxta lcdui/io/rms ustida, **haqiqiy `pult.py` serverga qarshi** 19 qadamda o'tdi:
  birinchi ochilishda Sozlamalar → bo'sh manzil xatosi → noto'g'ri PIN xatosi → Tekshirish (ping) → ro'yxat → buyruq natijasi →
  Qayta → argumentli buyruq (taqiqlangan belgi rad etiladi) → chiqish kodi → Bekor (kech javob e'tiborsiz) →
  qayta ochilganda RMS dan sozlama+ro'yxat → server o'chiq xatosi → Chiqish; PIN hech bir URL da ochiq ketmagani tekshirildi.
- **API mosligi** — barcha class'lar faqat CLDC 1.1 + MIDP 2.0 stub API'siga qarshi kompilyatsiya qilinadi;
  `check_classes.py` har bir klass/metod/maydon murojaatini stub bilan solishtiradi (0 xato). Ilova chaqiradigan barcha
  95 ta API murojaati qo'lda MIDP 2.0 spetsifikatsiyasi bilan solishtirildi. Tekshiruvchining o'zi ham salbiy testdan o'tdi
  (`StringBuilder`, `ArrayList`, StackMapTable ni topadi).
- **Workflow YAML** — sintaksis to'g'ri, faqat ASCII; ProGuard arxivining SHA-256 si mahkamlangan.

## IMPLEMENTED-UNVERIFIED (yozilgan, lekin bu yerda ishga tushirilmagan)

- **Yakuniy `NokiaPult.jar` / `.jad`** — ProGuard preverify (`-microedition -target 1.3`) bosqichini bu muhitda ishga tushirishga
  ruxsat berilmadi. JAR GitHub Actions'da yig'iladi va o'sha yerda `check_classes.py --final` (class v<=47, har bir
  tarmoqlanuvchi metodda StackMap, StackMapTable yo'q) bilan avtomatik tekshiriladi. Birinchi Actions run natijasini ko'ring.
- **Haqiqiy Nokia C2-01 da ishlashi** — qurilmada sinalmagan (ekran ko'rinishi, ruxsat so'rovlari, operator tarmog'i).
- **ngrok HTTP rejimi (`--url http://...`) bepul tarifda** — ngrok hujjatlarida `http://` endpoint ko'rsatilgan, lekin bepul
  `ngrok-free.app` domenida HTTP'ga ruxsat sinalmagan. Agar 301/302 qaytsa, muqobil: HTTP beradigan boshqa tunnel
  (masalan pinggy.io) yoki ochiq IP + router port-forward; Nokia ilovasida manzilni almashtirish kifoya.
- **Windows buyruqlari** (`qulf`, `ochir`, `uxla`, ovoz, `xabar`, `top`, ...) — Linux muhitida Windows yo'q, ishga tushirilmagan.
- **`start_windows.bat` / `start_termux.sh`** — ishga tushirilmagan.

## NOT-IMPLEMENTED

- Skrinshot yoki fayl yuborish (Nokia ekraniga rasm) — yo'q.
- Bluetooth orqali internetsiz boshqarish (JSR-82) — yo'q.
- HTTPS / shifrlash — Nokia TLS'i eski bo'lgani uchun ataylab yo'q; PIN imzo bilan himoyalangan, natija matni ochiq.
- Nokia'dan ixtiyoriy buyruq yozish — ataylab yo'q (faqat `pult.json` dagi ro'yxat).
