# NokiaPult — STATUS

> **PultKoprik 3.0 (2027-01-01): yangi qiyofa, Termux'siz ishlash, o'zi yangilanish**
>
> Nokia ilovasi (`NokiaPult.jar`) o'zgarmagan: 2.1.1. Eski `pult.py` ham ishlayveradi.
>
> VERIFIED (ishga tushirib tekshirilgan):
> - Ilova ichidagi server `pult.py` bilan bir xil javob beradi: `SameAsPythonTest` ikkalasiga bir xil so'rovlar yuborib solishtiradi.
> - Yadro 68 test, ilova testlari (buyruqlar, eslatma, rejimlar, zaxira, yangilanish, SMS imzosi, sekin ekranni kutish), lint 0 xato.
> - Emulyator, Android 14: chiqarilgan 2.x ustiga yangilash (PIN va raqam saqlandi), ko'prikni yoqish, ovoz, musiqa, fonar, tebranish,
>   ekranni o'qish va bosish, ekran rasmi, kamera, joylashuv, kelgan xabar, SMS buyruq va javob, eski SMS qayta bajarilmasligi,
>   telefon uxlaganda eslatma, panel tugmasi, tizim ilovani o'ldirgandan keyin o'zi tiklanishi, qulash yo'q.
> - Emulyator, Android 9: toza o'rnatish va shu ro'yxatning Android 9 da bor qismi (tizim yopgan ko'prik u yerda ham o'zi qaytadi).
> - Bluetooth emulyator radiosida, soxta Nokia bilan (`.github/ci/nokia_air.py`): telefonni topish, xizmatni topish, shifrlangan ulanish,
>   buyruqlar ro'yxati, boshqa PIN rad etilishi va to'g'rilangach yozuv ketishi, 72 ta buyruqdan 8 tasi, ob-havo, kurs, yangilik,
>   Vikipediya, brauzer, ekran rasmi.
> - Ko'rinish: yorug', qorong'i, katta yozuv, 320 dp, klaviatura ochiq, bo'sh va xato holatlari rasmda ko'rilgan; ranglar farqi skript bilan.
>
> IMPLEMENTED-UNVERIFIED (haqiqiy qurilmada sinalmagan):
> - Redmi va Nokia C2-01 orasidagi haqiqiy Bluetooth.
> - MIUI ning fon cheklovlari, Samsung va boshqa telefonlarning batareya tejagichlari.
> - Haqiqiy Gemini va Groq javoblari (testda soxta AI), Yandex Go buyurtmasi.
>
> NOT-IMPLEMENTED:
> - Uydan uzoqda internet orqali boshqarish ilovaning o'zida yo'q: buning uchun eski yo'l (Termux + ngrok) yoki SMS qoladi.
> - Nokia ilovasi yopiq turganda unga xabar yuborish (S40 Java fonda ishlamaydi).

> **v2.1.1 (2026-12-24):** haqiqiy Nokia C2-01 da sinovdan topildi: JSR-82 bor va ishlaydi, lekin bog'langan Redmi ro'yxatda chiqmadi va
> yashirin Redmi qidiruvda topilmadi. Qo'shildi: Saqlash bosilganda atrofni o'zi qidirish, Bluetooth manzilini qo'lda yozish, aniq
> ko'rsatmalar. VERIFIED: soxta "ko'rsatmaydigan" telefon bilan oqim testi (217 qadam), PultCore 123 test.
> IMPLEMENTED-UNVERIFIED: shu yo'llarning haqiqiy C2-01 va Redmi orasida ulanishi.

> **v2.1 (2026-12-24): Avto rejim va Bluetooth orqali internet**
>
> VERIFIED (avtomatik test): server 72 test (15 tasi brauzer: sahifa, havola, qismlar, kodirovka, gzip, yo'naltirish, qidiruv, RSS,
> ichki manzillarni to'sish, buzuq HTML); Nokia oqimi 205 qadam (Redmi ni o'zi topish, Bluetooth orqali brauzer, Bluetooth uzilganda
> Internet ga va qaytib o'tish, buyruq bir marta bajarilishi, eski sozlamadan yangilanish); Internet oynasi 3000 tasodifiy sahifada.
> Kun.uz, Gazeta.uz, Daryo.uz va qidiruv haqiqiy internetda server qismi bilan ochib ko'rildi.
>
> IMPLEMENTED-UNVERIFIED (haqiqiy qurilmada sinalmagan): Nokia C2-01 va Redmi orasida haqiqiy Bluetooth orqali sahifa ochish, tezligi,
> 90 soniya ochiq turgan ulanishning batareyaga ta'siri, Nokia da WebCanvas ko'rinishi va tugma kodlari.
>
> NOT-IMPLEMENTED: rasm, video, saytga kirish (login), forma to'ldirish, fayl yuklab olish; Opera Mini va boshqa ilovalarga Bluetooth
> orqali internet (S40 da imkonsiz).

> **v2.0 (2026-12-22)**
>
> VERIFIED (avtomatik test): server 57 test (ob-havo, kurs, yangilik, wiki, kalkulyator, yozuv, eslatma, kuzatuv, AI agent
> chegaralari, AI ko'z, javob takliflari, rejimlar, zanjir nonce) - soxta saytlar va soxta AI ga qarshi; Nokia 108 birlik +
> 159 qadam oqim (jonli pult, zoom, kursor, musiqa, kamera, kuzatuv, AI takliflari, BT, SMS); Android engine testlari, lint 0 xato.
>
> IMPLEMENTED-UNVERIFIED (haqiqiy qurilmada sinalmagan): PultKoprik jonli pult (takeScreenshot + gesture), kamera
> (Camera2, burilish), joylashuv, media sessiya, to'liq xabar matni, kuzatuv signali; haqiqiy Gemini javoblari;
> Nokia C2-01 da LiveCanvas tugma kodlari, JPEG xotira sarfi, tebranish.
>
> NOT-IMPLEMENTED: ilova yopiq turganda Nokia da xabar (S40 Java fonda ishlamaydi), telefon qo'ng'irog'i.

> v1.3 (2026-12-20): server 34 test (AI suhbat soxta OpenAI serverga qarshi, guruh/variantlar, avtostart skripti),
> Nokia 80 birlik + 98 qadam oqim testi (kirish ekrani, guruhli menyu, variantlar, oxirgi argument, Ekran, ekran rasmi,
> AI, xabarlar, Internet/BT/SMS), Android engine testlari CI da. Haqiqiy qurilmada sinalmagan: AI (Gemini kaliti bilan),
> bildirishnomalarga javob (Telegram RemoteInput), ekran rasmi (Android 11+ takeScreenshot), Termux avtomatik ochilishi,
> Nokia da Canvas/ikonkalar ko'rinishi.

Sana: 2026-12-07 · Nokia ilovasi 1.1.0 · PultKoprik (Android) 1.0.0 · Server 1.0

## VERIFIED (ishga tushirib tekshirilgan)

- **Server `pult.py`**: 23 ta unit/HTTP test (nonce, imzo, blok, argument filtri, timeout, fon rejimi, brauzer sahifasi).
  Termux konfiguratsiyasi haqiqiy Redmi'da ishga tushdi (foydalanuvchi skrinshoti).
- **Nokia `PultCore`**: 50/50 test. SHA-1 vektorlari, URL kodlash, Bluetooth ramka, SMS matni va imzo Python bilan baytma-bayt mos.
- **Nokia ilovasi oqimi**: haqiqiy `PultMIDlet` kodi soxta lcdui/rms/bluetooth/sms ustida, haqiqiy `pult.py` ga qarshi, 48 qadam:
  - Internet: sozlash, xato PIN, ping, ro'yxat, buyruq, Qayta, argument, Bekor, qo'lda buyruq;
  - Bluetooth: juftlangan qurilmalar, qidiruv, tanlash, xizmat qidiruvi (keshlanadi), ko'prik simulyatori orqali ping/ro'yxat/buyruq, ko'prik o'chiq xatosi;
  - SMS: noto'g'ri raqam, keshdan ro'yxat, SMS matni (Python bilan mos), argument, ping, yuborilmasa hisoblagich oshmaydi, qayta ochilganda hisoblagich davom etadi;
  - PIN hech bir URL yoki SMS da ochiq ketmaydi.
- **Yakuniy `NokiaPult.jar` (Release)**: GitHub Actions'da ProGuard bilan preverify qilindi; `check_classes.py --final`:
  12 klass, class v47, StackMap bor, faqat CLDC 1.1 / MIDP 2.0 / JSR-82 / JSR-120 API, 0 xato.
  JSR-82 va JSR-120 faqat `BtLink`/`SmsSender` ichida (Class.forName bilan yuklanadi) — bu API'lar yo'q telefonda ham ilova ochiladi.
- **PultKoprik APK (Release)**: GitHub Actions'da yig'ildi, o'z kaliti bilan imzolangan (APK Signature v2, kalit `signing/` da).
  `core:engine` 16/16 test (imzo, Bluetooth so'rov filtri va ramka, SMS tahlili/tekshiruvi, raqam taqqoslash, javob qisqartirish) —
  Nokia va Python bilan bir xil vektorlar. Lint: 0 xato.

## IMPLEMENTED-UNVERIFIED (yozilgan, real qurilmada sinalmagan)

- **Nokia C2-01 da**: Bluetooth (JSR-82) va SMS (JSR-120) — C2-01 hujjatida JSR ro'yxati topilmadi
  (bir avloddagi C2-00 da ikkalasi bor). Ruxsat so'rovlari (Ulanish / Xabarlar) qurilmada ko'riladi.
- **PultKoprik Redmi'da**: Bluetooth RFCOMM server (insecure, SDP UUID), SMS qabul qilish/yuborish, MIUI fon cheklovlari.
- **Nokia ↔ Android Bluetooth juftligi**: protokol testlarda simulyator bilan sinalgan, haqiqiy radio aloqasi sinalmagan.
- **ngrok HTTP rejimi** bepul domenda (`--url http://...`) — Nokia'da internet bo'lganda tekshiriladi.
- **Windows buyruqlari** va `start_windows.bat`.

## NOT-IMPLEMENTED

- Kompyuterga Nokia'dan to'g'ridan-to'g'ri Bluetooth (kompyuterga PultKoprik orqali Wi-Fi'da uzatiladi).
- Wi-Fi (C2-01 da yo'q), USB va qo'ng'iroq orqali boshqarish — bu telefonda imkonsiz.
- SMS rejimida buyruqlar ro'yxatini SMS orqali olish (oxirgi Internet/Bluetooth ro'yxati ishlatiladi).
- HTTPS (Nokia TLS'i eski) — PIN imzo bilan himoyalangan, natija matni ochiq.
