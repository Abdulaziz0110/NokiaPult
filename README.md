# NokiaPult va PultKoprik

Eski Nokia C2-01 (yoki boshqa tugmali telefon) bilan Android telefonni boshqarish: batareya, fonar, ovoz, ekran, xabarlar,
kamera, taksi, ob-havo, yangiliklar, AI va Nokia'da ishlaydigan oddiy internet.

```
Nokia (NokiaPult.jar)  --Bluetooth yoki SMS-->  Android (PultKoprik)  -->  buyruq bajariladi, javob Nokia'ga qaytadi
```

3.0 dan boshlab **Termux kerak emas**: hamma buyruqni PultKoprik o'zi bajaradi.

| Fayl | Nima |
|---|---|
| `PultKoprik-Full.apk` | To'liq versiya: ekran boshqaruvi, xabarlar, kamera, SMS va taksi ham bor. Android 9 va undan yangi |
| `PultKoprik.apk` | Faqat Bluetooth va oddiy buyruqlar. Play Protect to'smaydi |
| `NokiaPult.jar` | Nokia ilovasi. PultKoprik ichida ham bor: "Nokia ulash" sahifasidan yuboriladi |
| `NokiaPult-server.zip` | Kompyuter yoki Termux uchun qo'shimcha server (shart emas) |

Hammasi bitta sahifada: [Releases](https://github.com/Abdulaziz0110/NokiaPult/releases/tag/nokiapult-latest)

## 1. Ulash

1. Android telefonga `PultKoprik-Full.apk` ni o'rnating va oching.
2. **Ko'prikni yoqish** ni bosing, Bluetooth ruxsatini bering.
3. **Nokia ulash** sahifasidagi qadamlarni bajaring: Nokia'ga ilovani yuborish, telefonlarni bog'lash, **Ko'rinsin**.
4. Nokia'da NokiaPult > Sozlamalar > **Avto**, PIN'ni yozing (u PultKoprik'ning shu sahifasida turadi), Saqlash.
5. Ekranda **NOKIA ULANDI** chiqadi, Nokia'da buyruqlar ro'yxati ochiladi.

Nokia telefonni topmasa: shu sahifaning pastida Bluetooth manzilini qo'lda yozish yo'li bor.

**Ruxsatlar** sahifasi har ruxsat nima uchun kerakligini aytadi. Xiaomi/Redmi: Avtozapusk va "Fonda oyna ochish" ham yoqilsin.

## 2. SMS orqali

PultKoprik > **SMS** ni yoqing va Nokia raqamini qo'shing. Nokia: NokiaPult > Sozlamalar > SMS, Android telefonning raqami.
Internet ham, Bluetooth ham kerak emas. Har SMS imzolangan va raqamlangan, shuning uchun uni qayta yuborib bo'lmaydi.

## 3. Nokia'da nima bor

- **Buyruqlar** guruhlari va o'z rejimlaringiz (PultKoprik > Rejimlar). Keraksiz buyruqni PultKoprik'dan yashirish mumkin.
- **Internet**: sayt va qidiruv, faqat matn va havolalar. `0` qidirish, o'rta tugma havolani ochish, 2/8 varaqlash, 4/6 qismlar, `*` orqaga.
- **Jonli pult** (Android 11+): ekran rasmi, joystik bilan bosish, 2/8/4/6 varaqlash, 3 kattalashtirish, 7 orqaga, 0 bosh ekran.
- **Xabarlar**: Telegram, WhatsApp va SMS'ni o'qish va javob yozish. **Kuzatuv**: yangi xabar yoki eslatma kelsa Nokia tebranadi.
- **AI**: savol, tarjima, xabarlar xulosasi, ekran yoki kamerada nima borligi. Bepul Gemini kaliti PultKoprik > AI ga yoziladi.
- **Taksi**: PultKoprik > Taksi ga manzillarni qo'shing. Buyurtma faqat "Taksi tasdiqlash" dan keyin beriladi.
- **Eslatma**: `10 choy`, `18:30 dorixona`, `har kuni 8:00 dori`. Vaqti kelganda telefon aytadi.

## 4. Internet orqali uzoqdan

Bluetooth yetmaydigan joydan (SMS'siz) boshqarish uchun qo'shimcha server va ngrok kerak. Buni kompyuter yoki Termux bajaradi.

1. Kompyuter: Python 3, `server` papkasi, `pult.json` ga o'z PIN ingiz, `start_windows.bat`. Termux: `yangilash.sh`, keyin `start_termux.sh`.
2. ngrok.com dagi bepul domenni `server/ngrok_domen.txt` ga yozing.
3. Nokia: NokiaPult > Sozlamalar > Internet, server manzili = domen, PIN.

Kompyuterdagi buyruqlarni Bluetooth orqali ham ishlatish uchun PultKoprik > **Kompyuter** ga uning manzilini yozing.
O'z buyruqlaringiz `pult.json` da:

```json
"qulf":   {"title": "Ekranni qulflash", "run": ["rundll32.exe", "user32.dll,LockWorkStation"]},
"skript": {"title": "Mening skriptim", "run": ["cmd", "/c", "mening.bat"], "cwd": "skriptlar"}
```

`arg: true` - Nokia'da matn so'raladi va `{arg}` o'rniga qo'yiladi; `wait: false` - natijani kutmaydi; `timeout` - soniya.

## 5. Muammolar

| Nima ko'rinadi | Nima qilinadi |
|---|---|
| PIN BOSHQA | Nokia'dagi PIN PultKoprik'dagidan farq qiladi: "Nokia ulash" > 5-qadamdagi PIN'ni yozing |
| BLUETOOTH O'CHIQ | Yoqish'ni bosing, ko'prik o'zi davom etadi |
| QAYTA URINYAPMAN | Bluetooth javob bermadi, ilova o'zi qayta urinadi. Uzoq tursa, Bluetooth'ni o'chirib yoqing |
| Nokia har safar ruxsat so'raydi | Nokia: Ilovalar > NokiaPult > Variantlar > Ilova ruxsatlari > "Faqat birinchi marta so'rash" |
| SMS'da "eski SMS" | PultKoprik > SMS > Hisobni boshidan boshlash |

Boshqa muammo: PultKoprik > Sozlamalar > **Muammoni nusxalash**.

## 6. Xavfsizlik

- PIN hech qayerda ochiq yuborilmaydi: har so'rovga bir martalik kod va imzo qo'yiladi. 5 ta xato PIN dan keyin 10 daqiqa blok.
- AI taksi buyurtmasini tasdiqlay olmaydi va faqat xavfsiz deb belgilangan buyruqlarni bajaradi.
- Nokia brauzeri uy tarmog'i va telefonning ichki manzillarini ocha olmaydi.
- Zaxira faylida PIN va AI kaliti yo'q. Ular bulutga ham ko'chmaydi.

## Dasturchi uchun

| Papka | Nima |
|---|---|
| `android/` | PultKoprik (Kotlin, Compose). `core/engine` - server, brauzer va protokol, Android'siz |
| `nokia/` | NokiaPult (J2ME, MIDP 2.0 / CLDC 1.1) |
| `server/` | Python serveri, `pult-termux.json` - ikkala server uchun bitta buyruqlar ro'yxati |
| `.github/ci/` | Emulyatorda sinov: haqiqiy Android, soxta Nokia va ular orasida Bluetooth |
| `docs/STATUS.md` | Nima tekshirilgan, nima tekshirilmagan |

```sh
cd android && gradle :core:engine:test :app:testFullDebugUnitTest     # testlar
PICTURES=1 gradle :app:testFullDebugUnitTest --tests '*Pictures*'      # hamma ekranning rasmi
python3 android/tools/gen_strings.py                                   # matnlar shu faylda yoziladi
cd server && python3 -m unittest test_pult.py test_vositalar.py test_brauzer.py
sh nokia/test/run_tests.sh
```

Android ilovasini yig'ishdan oldin `NokiaPult.jar` ni `android/app/src/main/assets/` ga qo'ying (GitHub'da bu o'zi bo'ladi).

Ikonkalar: [Pixelarticons](https://pixelarticons.com) (MIT). Shriftlar: Handjet va Ubuntu Sans (ochiq litsenziya).
