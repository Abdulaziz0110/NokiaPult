# NokiaPult — Nokia C2-01 dan kompyuter va telefonni boshqarish

**Ulanish turlari:** **Avto** (o'zi tanlaydi: Redmi yaqin bo'lsa Bluetooth, bo'lmasa Internet), Internet (ngrok), **Bluetooth** (internetsiz, ~10 m), **SMS** (internetsiz, istalgan masofa).
Bluetooth va SMS uchun Redmi'da **PultKoprik** ilovasi kerak — u buyruqni Termux'dagi (yoki uy Wi-Fi'dagi kompyuterdagi) `pult.py` ga uzatadi.

```
Nokia C2-01 (NokiaPult.jar)  --HTTP-->  ngrok tunnel  -->  Kompyuter: pult.py  -->  pult.json dagi buyruq
       ro'yxatdan tanlaysiz                (internet)          (yoki Termux: Android)     (qulf, o'chirish, .bat ...)
```

Nokia brauzeri zamonaviy HTTPS (TLS 1.2/1.3) ni bilmaydi, shuning uchun saytlar ochilmay qoldi.
NokiaPult brauzersiz, **oddiy HTTP** orqali ishlaydi. PIN tarmoqda ochiq ketmaydi: har bir so'rovga
bir martalik kod (nonce) va SHA-1 imzo qo'yiladi. Kompyuter faqat siz `pult.json` ga yozgan buyruqlarni bajaradi.

## Papkalar

| Papka | Nima |
|---|---|
| `server/` | Kompyuter (Windows/Linux) va Termux uchun server — faqat Python, qo'shimcha kutubxonasiz |
| `nokia/` | Nokia ilovasi (J2ME, MIDP 2.0 / CLDC 1.1) manbasi, build va testlar |
| `docs/STATUS.md` | Nima tekshirilgan, nima tekshirilmagan |

---

## 1. Nokia ilovasini olish (GitHub Actions, telefondan)

1. GitHub'da yangi repo oching (masalan `NokiaPult`).
2. Repo ildiziga `NokiaPult-project.zip` ni yuklang.
3. `nokia-build.yml` ni `.github/workflows/nokia-build.yml` qilib yuklang.
4. Actions → **NokiaPult build** → yashil bo'lishini kuting → pastdagi **Artifacts** dan `NokiaPult-jar` ni yuklab oling.
   Ichida `NokiaPult.jar` va `NokiaPult.jad` bor.
5. `NokiaPult.jar` ni Nokia xotira kartasiga (yoki Bluetooth orqali) yuboring, Nokia'da faylni ochib **o'rnating**.

**Muhim — ilova ruxsatlari (Nokia'da):** Ilovalar → NokiaPult → Variantlar → *Ilova ruxsatlari* (App access) →
*Tarmoqqa kirish* = **"Faqat birinchi marta so'rash"** yoki **"Har doim ruxsat"**. Aks holda har buyruqda 2 marta so'raydi.
Agar internet ishlamasa: Sozlamalar → Konfiguratsiya → Java uchun kirish nuqtasi (APN, odatda `internet`) to'g'riligini tekshiring.

## 2. Kompyuterda server

1. Python 3 o'rnating (python.org, **Add python.exe to PATH** belgisini qo'ying).
2. `server` papkasini kompyuterga ko'chiring.
3. `pult.json` ni oching va `"pin": "ALMASHTIRING"` ni o'z PIN ingizga almashtiring (kamida 4 belgi,
   masalan `"pin": "k7m29q"`). Almashtirilmasa server ishga tushmaydi.
4. `start_windows.bat` ni ikki marta bosing. "NokiaPult 1.0 ishlayapti" yozuvi chiqadi.

### O'z buyruqlaringizni qo'shish (`pult.json`)

```json
"commands": {
  "qulf":   {"title": "Ekranni qulflash", "run": ["rundll32.exe", "user32.dll,LockWorkStation"]},
  "xabar":  {"title": "Ekranga xabar", "arg": true, "wait": false,
             "run": ["powershell", "-Command", "[System.Windows.MessageBox]::Show('{arg}')"]},
  "skript": {"title": "Mening skriptim", "run": ["cmd", "/c", "mening.bat"], "cwd": "skriptlar"}
}
```

| Kalit | Ma'nosi |
|---|---|
| `title` | Nokia ro'yxatida ko'rinadigan nom |
| `run` | Bajariladigan dastur va argumentlari (ro'yxat) |
| `arg` | `true` bo'lsa Nokia'da matn so'raladi va `{arg}` o'rniga qo'yiladi. Ruxsat etilgan belgilar: lotin harf, raqam, bo'sh joy, `. , : + ' - _` |
| `wait` | `false` — natijani kutmaydi (oyna ochadigan dasturlar uchun) |
| `timeout` | Soniya (standart 30) |
| `cwd` | Ishchi papka (`pult.json` ga nisbatan) |
| `shell` | `true` — `cmd`/`sh` orqali ishga tushirish (kerak bo'lmasa qo'ymang) |

Tayyor buyruqlar: holat, ekranni qulflash, o'chirish/qayta yoqish (60 s), bekor qilish, uyqu, ovoz ±, ovozsiz,
ko'p RAM yeyuvchi dasturlar, ekranga xabar, dasturni yopish, bloknot, `skriptlar/salom.bat`.
`.bat` / `.ps1` skriptlaringizni `skriptlar` papkasiga qo'yib, xuddi `skript` kabi qo'shing.

## 3. Internetga chiqarish (ngrok)

Nokia C2-01 da Wi-Fi yo'q, shuning uchun kompyuterga mobil internet orqali ulanish uchun tunnel kerak.

1. ngrok.com da bepul ro'yxatdan o'ting, `ngrok.exe` ni yuklab `server` papkasiga qo'ying.
2. Bir marta: `ngrok config add-authtoken <TOKEN>` (token — ngrok dashboard'da).
3. Dashboard → **Domains** dagi bepul domeningizni (masalan `abc-def-123.ngrok-free.app`) nusxalang.
4. `server/ngrok_domen.txt` faylini yarating va ichiga faqat domenni yozing (namuna: `ngrok_domen.txt.namuna`).
5. `start_windows.bat` endi server bilan birga ngrok'ni ham **HTTP rejimida** ochadi:
   `ngrok http 8080 --url http://<domen>`.

## 4. Nokia'da ishlatish

1. NokiaPult'ni oching → **Sozlamalar**: Server manzili = `abc-def-123.ngrok-free.app` (`http://` shart emas), PIN.
2. **Tekshirish** → "Server topildi" → buyruqlar ro'yxati keladi.
3. Buyruqni tanlang → natija ekranda (`kod=0` — muvaffaqiyatli). **Qayta** — shu buyruqni yana yuborish.
4. Ro'yxatni yangilash: Variantlar → **Yangilash** (`pult.json` ni o'zgartirib serverni qayta yoqqaningizdan keyin).

## 5. Android telefonni boshqarish (Termux)

```sh
pkg install python termux-api      # + Play/F-Droid dan "Termux:API" ilovasi
# ngrok: ngrok.com dan Linux ARM64 versiyasini yuklab, PATH ga qo'ying
cd server && sh start_termux.sh     # pult-termux.json ishlatiladi (PIN ni almashtiring!)
```
Tayyor buyruqlar: holat, batareya, fonar yoq/o'chir, tebranish, bildirishnoma, ovoz bilan o'qish, `salom.sh`.

## 6. Muammolar

| Nokia'da | Sabab / yechim |
|---|---|
| `Ulanib bo'lmadi` | Kompyuter, server oynasi yoki ngrok yopiq; Nokia'da internet (APN) yo'q |
| `HTTP 301/302 ... HTTPS` | Tunnel HTTPS'ga yo'naltiryapti — ngrok'ni `--url http://...` bilan ishga tushiring. ngrok bepul tarifda HTTP'ga ruxsat bermasa — `docs/STATUS.md` dagi muqobil yo'lga qarang |
| `HTML sahifa keldi` | Manzil noto'g'ri yoki ngrok ogohlantirish sahifasi |
| `PIN noto'g'ri yoki kod eskirgan` | PIN ni tekshiring; telefon soati muhim emas |
| `blok: ko'p noto'g'ri PIN` | 5 ta xato PIN → 10 daqiqa blok. Kuting yoki serverni qayta yoqing |
| `Internetga ruxsat berilmadi` | 1-bo'limdagi ilova ruxsatlarini sozlang |

## 6f. v2.1: Bluetooth orqali internet

Nokia C2-01 (S40) internetni boshqa telefondan Bluetooth orqali ololmaydi: menyusida bunday kirish nuqtasi yo'q, Redmi dagi
"Bluetooth-modem" ham yordam bermaydi. Shuning uchun internetni **ilovaning o'zi** olib beradi: Nokia so'raydi, Redmi sahifani
o'z interneti bilan ochib, matn va havolalarni Bluetooth orqali yuboradi. Nokia da SIM internet kerak emas.

1. Redmi: Bluetooth ni yoqing, Nokia bilan bir marta bog'lang (juftlang), PultKoprik da **Ko'prik xizmati** ni yoqing.
2. Redmi, Termux: server yangi bo'lsin (`yangilash.sh`, 5-bo'lim).
3. Birinchi marta: Redmi, PultKoprik > **Ko'rinadigan qilish (5 daqiqa)** (Nokia C2-01 bog'langan telefonlarni Java ga bermaydi).
   Nokia: NokiaPult > Sozlamalar > **Avto**, PIN > Saqlash. Redmi topiladi va manzili eslab qolinadi, keyin ko'rinishi shart emas.
   Topilmasa: Bluetooth qurilma > **+ Manzilni yozish** (Redmi: Sozlamalar > Telefon haqida > Bluetooth manzili, 12 belgi).
4. Nokia: bosh menyu > **Internet**. `0` - qidirish yoki sayt nomi (`kun.uz`).

| Tugma | Ish |
|---|---|
| Joystik tepa/past | havola tanlash, surish; oxirida keyingi qism o'zi keladi |
| O'rta tugma / 5 | havolani ochish |
| 2/8, 4/6 | varaqlash, oldingi/keyingi qism |
| 0, `*`, `#`, 1, 3 | qidirish, orqaga, bosh sahifa, sahifa boshi, yozuv kattaligi |

- Faqat matn va havolalar: rasm, video, kirish (login) va forma yo'q. Opera Mini va Nokia brauzeri bu internetdan foydalana olmaydi.
- Bosh sahifadagi saytlar: `pult-termux.json` > `brauzer` > `variants`.
- **Avto** rejim yo'lni faqat buyruq yuborilishidan oldin almashtiradi, shuning uchun buyruq ikki marta bajarilmaydi.
- Uy tarmog'i va telefonning ichki manzillari (127.0.0.1, 192.168...) brauzerdan ochilmaydi.
- Sinov branch'idagi serverni o'rnatish: `curl -fsSL .../yangilash.sh | NP_BRANCH=branch-nomi sh`.

## 6e. v2.0: jonli pult, kuzatuv, AI va foydali vositalar

- **Jonli pult** (Full, Android 11+): Redmi ekrani rasm bo'lib ko'rinadi. Joystik - kursor, 5/o'rta tugma - bosish,
  9 - uzoq bosish, 2/8/4/6 - varaqlash, 3 - zoom, 7 - orqaga, 0 - bosh ekran, 1 - ekranni yoqish, * - avto yangilash.
- **Kuzatuv**: ilova ochiq tursa har 25 soniyada tekshiradi, Redmi ga yangi xabar kelsa yoki eslatma vaqti bo'lsa
  Nokia tebranadi va matnni ko'rsatadi. Yopiq ilova xabar bera olmaydi (Nokia Java cheklovi).
- **Aqlli buyruq**: oddiy gap ("ovozni 30 qil va fonarni yoq") -> AI buyruqlarga aylantiradi. Faqat sozlamada
  `"agent": true` bo'lgan buyruqlar bajariladi; taksi buyurtmasini AI hech qachon tasdiqlay olmaydi.
- **AI ko'z** (ekran/kamera), **AI javob taklifi** (Xabarlar > xabar > AI javob taklifi), **xabarlar xulosasi**, **tarjima**.
  Bunda rasm yoki xabar matni AI xizmatiga (Google Gemini) yuboriladi.
- **Kamera / Telefon qayerda** (Full): PultKoprik > Kamera va joylashuv > Ruxsat berish. Redmi da ko'rinadigan qisqa
  oyna ochiladi. Xiaomi: Boshqa ruxsatlar > Fonda oyna ochish, Qulf ekranida ko'rsatish.
- **Musiqa pulti**: qo'shiq nomi, 5 pauza, 4/6 qo'shiq, 2/8 ovoz.
- **Internet**: ob-havo (Open-Meteo), kurs (Markaziy bank), yangiliklar (Gazeta.uz), Vikipediya, kalkulyator.
- **Eslatma va yozuv**: `10 choy`, `2 soat dars`, `18:30 dorixona` - vaqti kelganda Redmi gapiradi, Nokia tebranadi.
- **Rejimlar**: bitta tugma - bir nechta amal. `pult-termux.json` da o'zingizniki: `"steps": [["ovoz_foiz","0"],["qulflash",""]]`.
- Matnli vositalar **SMS rejimida** ham ishlaydi (Nokia da internet bo'lmasa ham ob-havo, kurs, AI).

## 6d. v1.3: avtostart, AI, xabarlar, ekran rasmi

- **Avtostart:** `yangilash.sh` `~/.bashrc` ga yozadi — Termux ni ochishning o'zi serverni yoqadi.
  PultKoprik telefon yonganda o'zi yonadi; Full versiya server o'chiq bo'lsa Termux ni o'zi ochadi
  (Xiaomi: PultKoprik uchun **Avtozapusk** va **Batareya: cheklovsiz**).
- **AI suhbat:** bepul Gemini kaliti (aistudio.google.com → Get API key) → Termux: `sh ~/pult/kalit.sh KALIT` →
  `sh ~/pult/start_termux.sh`. Nokia: bosh menyu → **▶ AI suhbat** → Savol.
- **Xabarlar (Full):** PultKoprik → **Bildirishnomalarga ruxsat**. Nokia: **▶ Xabarlar** → xabarni tanlang →
  **Javob yozish** yoki **Redmi da ochish**.
- **Ekran rasmi (Full, Android 11+):** Nokia: **▶ Ekran rasmi** — Redmi ekrani Nokia da rasm bo'lib ko'rinadi.
- **Nokia:** kirish ekrani, bo'limlar va ikonkalar, tanlash ro'yxatlari (taksi manzillari, ovoz foizi, surish),
  har buyruq oxirgi yozilgan matnni eslaydi, Internet/Bluetooth da kirill va ? ! belgilar ham yoziladi.

## 6c. Redmi ekranini boshqarish va Yandex taksi (PultKoprik-Full)

`PultKoprik-Full.apk` (Play Protect ni vaqtincha o'chirib o'rnatiladi) → PultKoprik → **Maxsus imkoniyatlarni ochish** → PultKoprik → yoqish.
"Cheklangan sozlama" chiqsa: **Ilova haqida** → ⋮ → **Cheklangan sozlamalarga ruxsat berish**.

- Nokia: Variantlar → **Ekran (Redmi)** — Redmi ekranidagi yozuvlar ro'yxati; tanlasangiz o'sha joy bosiladi.
  Variantlar: Yangilash, Orqaga (telefon), Bosh ekran, Surish yuqoriga/pastga, Matn yozish (faqat lotin).
- Buyruqlar ro'yxatida: Bosish (raqam), Bosish (x y), Surish, Ilova ochish, Ilovalar ro'yxati, Ekranni yoqish/qulflash, Skrinshot...
- **Taksi:** PultKoprik → Taksi manzillari: `uy=40.3864,71.7864` (har qatorda bitta). Nokia: **Taksi chaqirish** → `uy`
  (yoki `uy business`) → Yandex Go manzil bilan ochiladi va narx ko'rsatiladi → **Taksi tasdiqlash (BUYURTMA!)** — faqat shunda
  "Заказать" bosiladi (5 daqiqa ichida). **Taksi holati** — Yandex Go ekranini o'qiydi.
  Redmi ekrani yoniq va qulfsiz bo'lishi kerak (qulf ekranida bosish ishlamaydi).

## 6b. Telefon buyruqlari (fonar, ovoz, musiqa...) — Termux:API kerak emas

Fonar, batareya, ovoz, musiqa, telefonni topish (jiring), tebranish, bildirishnoma va ovoz bilan o'qishni **PultKoprik** bajaradi
(`pult-termux.json` dagi `"koprik": "torch_on"` kabi buyruqlar). Shart: PultKoprik'da **Ko'prik xizmati** yoqiq, PIN ikkala joyda bir xil.

Serverni yangilash (PIN va ngrok domeni saqlanadi):
```sh
curl -sL https://github.com/Abdulaziz0110/NokiaPult/releases/download/nokiapult-latest/yangilash.sh | sh
cd ~/pult && sh start_termux.sh
```

## 6a. Bluetooth va SMS (PultKoprik)

1. Redmi'ga `PultKoprik.apk` ni o'rnating (Release sahifasidan) — bu faqat Bluetooth versiyasi, Google Play Protect uni bloklamaydi.
   SMS ham kerak bo'lsa `PultKoprik-SMS.apk` ni o'rnating (SMS ruxsati tufayli Play Protect bloklashi mumkin — Play Protect tekshiruvini vaqtincha o'chirib o'rnating). Termux'da `pult.py` ishlab tursin.
2. PultKoprik → **Server**: manzil `http://127.0.0.1:8080` (Termux) yoki `http://192.168.x.x:8080` (uy kompyuteri), PIN — `pult.json` dagi PIN, **Saqlash** → **Serverni tekshirish**.
3. **Bluetooth:** Redmi va Nokia'ni telefon sozlamalarida juftlang → PultKoprik'da **Bluetooth ko'prik** ni yoqing →
   Nokia NokiaPult → Sozlamalar → Variantlar → **Bluetooth qurilma** → Redmi → **Tekshirish**.
4. **SMS:** PultKoprik'da **SMS buyruqlarini qabul qilish** ni yoqing, "Ruxsat etilgan raqamlar" ga Nokia raqamini yozing →
   Nokia NokiaPult → Sozlamalar → Ulanish turi **SMS**, Telefon raqami = Redmi raqami → **Saqlash**.
   SMS rejimida ro'yxat Internet/Bluetooth orqali olingan oxirgi ro'yxatdan olinadi; yoki **Qo'lda buyruq** (masalan `holat`).
   Javob Nokia'ga oddiy SMS bo'lib keladi. Har bir SMS imzolangan va raqamlangan (qayta yuborib bo'lmaydi).

## 7. Xavfsizlik

- Faqat `pult.json` dagi buyruqlar bajariladi; ixtiyoriy buyruq yozish imkoni yo'q.
- PIN tarmoqda yuborilmaydi (bir martalik nonce + SHA-1 imzo, imzo buyruq va argumentga bog'langan, qayta ishlatib bo'lmaydi).
- HTTP shifrlanmagan: buyruq nomi va natijasi yo'lda ko'rinishi mumkin. Maxfiy ma'lumot chiqaradigan buyruq qo'shmang.
- Brauzer sahifasi (`http://<domen>/`) ham bor, lekin u PIN ni ochiq yuboradi. Kerak bo'lmasa `pult.json` da `"web_ui": false` qiling.

## Dasturchi uchun

```sh
cd server && python3 -m unittest -v test_pult.py      # server testlari
sh nokia/test/run_tests.sh                             # PultCore + MIDlet oqimi (haqiqiy serverga qarshi)
PROGUARD_JAR=/yo'l/proguard.jar sh nokia/build.sh      # JAR/JAD
python3 nokia/check_classes.py nokia/build/stubs.jar nokia/dist/NokiaPult.jar --final
```
