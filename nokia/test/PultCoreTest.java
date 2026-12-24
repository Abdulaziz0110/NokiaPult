import java.util.Vector;

import uz.pult.PultCore;

/**
 * PultCore testlari (oddiy JDK da ishlaydi, kutubxonasiz).
 * Kutilgan qiymatlar Python hashlib / server.sign() dan olingan.
 * Argumentlar: <pin> <nonce> <cmd> <arg> <python_imzo>  (ixtiyoriy, o'zaro tekshiruv)
 */
public class PultCoreTest {
    static int fails = 0;
    static int count = 0;

    static void eq(String name, Object exp, Object got) {
        count++;
        if (exp == null ? got != null : !exp.equals(got)) {
            fails++;
            System.out.println("FAIL " + name + "\n  kutilgan: " + exp + "\n  olindi:   " + got);
        }
    }

    public static void main(String[] a) throws Exception {
        // SHA-1 standart vektorlari
        eq("sha1 empty", "da39a3ee5e6b4b0d3255bfef95601890afd80709", PultCore.sha1Hex(""));
        eq("sha1 abc", "a9993e364706816aba3e25717850c26c9cd0d89d", PultCore.sha1Hex("abc"));
        eq("sha1 448bit", "84983e441c3bd26ebaae4aa1f95129e5e54670f1",
                PultCore.sha1Hex("abcdbcdecdefdefgefghfghighijhijkijkljklmklmnlmnomnopnopq"));
        StringBuilder m = new StringBuilder();
        for (int i = 0; i < 1000; i++) m.append('a');
        eq("sha1 1000a", "291e9a6c66994949b57ba5e650361e98fc36b1ba", PultCore.sha1Hex(m.toString()));
        // 55, 56, 63, 64 bayt chegaralari
        eq("sha1 55", "c1c8bbdc22796e28c0e15163d20899b65621d65a", PultCore.sha1Hex(rep('a', 55)));
        eq("sha1 56", "c2db330f6083854c99d4b5bfb6e8f29f201be699", PultCore.sha1Hex(rep('a', 56)));
        eq("sha1 64", "0098ba824b5c16427bd7a1122a5a442a25ec644d", PultCore.sha1Hex(rep('a', 64)));
        eq("sha1 63", "03f09f5b158a7a8cdad920bddc29b81c18a551f5", PultCore.sha1Hex(rep('a', 63)));
        eq("sha1 utf8", "e4628f81f6bd0a7f80c16bc7e32afee4ddb1b182", PultCore.sha1Hex("o‘zbek я"));

        // URL kodlash
        eq("url1", "Ha%20%2B%20yo%27q", PultCore.urlEncode("Ha + yo'q"));
        eq("url2", "a-b_c.d~", PultCore.urlEncode("a-b_c.d~"));
        eq("url3", "%D1%8F", PultCore.urlEncode("я"));

        // manzil
        eq("base1", "http://abc.ngrok-free.app", PultCore.normalizeBase(" abc.ngrok-free.app/ "));
        eq("base2", "http://1.2.3.4:8080", PultCore.normalizeBase("http://1.2.3.4:8080"));
        eq("base3", "http://x.dev", PultCore.normalizeBase("HTTPS://x.dev//"));
        eq("base4", null, PultCore.normalizeBase("   "));
        eq("base5", null, PultCore.normalizeBase("http://"));

        // argument
        eq("arg ok", Boolean.TRUE, Boolean.valueOf(PultCore.isArgValid("Salom o'rtoq, 12:30 +5 -1 a_b.")));
        eq("arg ;", Boolean.FALSE, Boolean.valueOf(PultCore.isArgValid("a;b")));
        eq("arg &", Boolean.FALSE, Boolean.valueOf(PultCore.isArgValid("a&b")));
        eq("arg uzun", Boolean.FALSE, Boolean.valueOf(PultCore.isArgValid(rep('x', 101))));

        // javoblar
        eq("nonce", "abc123", PultCore.parseNonce("OK abc123\n"));
        eq("nonce err", null, PultCore.parseNonce("ERR blok"));
        eq("isOk", Boolean.TRUE, Boolean.valueOf(PultCore.isOk("OK\nkod=0")));
        eq("isOk err", Boolean.FALSE, Boolean.valueOf(PultCore.isOk("ERR x")));
        eq("payload", "kod=0\nsalom", PultCore.okPayload("OK\nkod=0\nsalom"));
        eq("errtext", "PIN noto'g'ri", PultCore.errorText("ERR PIN noto'g'ri"));
        Vector v = PultCore.parseList("OK\nholat\tKompyuter holati\t0\r\nxabar\tEkranga xabar\t1\n\nbuzuq\n");
        eq("list size", Integer.valueOf(2), Integer.valueOf(v.size()));
        String[] r0 = (String[]) v.elementAt(0);
        String[] r1 = (String[]) v.elementAt(1);
        eq("list0", "holat|Kompyuter holati|0", r0[0] + "|" + r0[1] + "|" + r0[2]);
        eq("list1", "xabar|Ekranga xabar|1", r1[0] + "|" + r1[1] + "|" + r1[2]);
        eq("list err", null, PultCore.parseList("ERR PIN"));
        eq("list empty", Integer.valueOf(0), Integer.valueOf(PultCore.parseList("OK").size()));

        // imzo = sha1(pin|nonce|cmd|arg)
        eq("sign", PultCore.sha1Hex("5829|ab|list|"), PultCore.sign("5829", "ab", "list", ""));
        eq("runUrl", "http://h/api/run?c=xabar&a=Ha%20o%27q&n=n1&s=SIG",
                PultCore.runUrl("http://h", "xabar", "Ha o'q", "n1", "SIG"));

        // Bluetooth ramka
        eq("btRequest", "GET /api/nonce\n", PultCore.btRequest("/api/nonce"));
        eq("frame 0", Integer.valueOf(0), Integer.valueOf(PultCore.parseFrameLength("0")));
        eq("frame 1234", Integer.valueOf(1234), Integer.valueOf(PultCore.parseFrameLength("1234")));
        eq("frame bad", Integer.valueOf(-1), Integer.valueOf(PultCore.parseFrameLength("12a")));
        eq("frame empty", Integer.valueOf(-1), Integer.valueOf(PultCore.parseFrameLength("")));
        eq("frame big", Integer.valueOf(-1), Integer.valueOf(PultCore.parseFrameLength("1234567890")));

        // SMS (Python: sha1("qwerty77|sms|7|xabar|Salom o'rtoq")[:12] = 702894eb64f2)
        eq("sms arg", "NP1 7 xabar 702894eb64f2 Salom o'rtoq", PultCore.smsText("qwerty77", 7, "xabar", "Salom o'rtoq"));
        eq("sms ping", "NP1 1 ping dd29df102d9f", PultCore.smsText("qwerty77", 1, "ping", ""));
        eq("phone ok", Boolean.TRUE, Boolean.valueOf(PultCore.isPhoneValid("+998901234567")));
        eq("phone ok2", Boolean.TRUE, Boolean.valueOf(PultCore.isPhoneValid("901234567")));
        eq("phone bad", Boolean.FALSE, Boolean.valueOf(PultCore.isPhoneValid("+99 89")));
        eq("phone short", Boolean.FALSE, Boolean.valueOf(PultCore.isPhoneValid("123")));
        eq("id ok", Boolean.TRUE, Boolean.valueOf(PultCore.isIdValid("ovoz_up-2")));
        eq("id bad", Boolean.FALSE, Boolean.valueOf(PultCore.isIdValid("a b")));
        eq("id empty", Boolean.FALSE, Boolean.valueOf(PultCore.isIdValid("")));

        // Ekran rejimi
        String scr = "kod=0\nBosildi: Salom\nEkran: Yandex Go\n1. Куда? \u270e\n2. Заказать *\n12. 15 000 сум\n3x. emas";
        Vector si = PultCore.screenItems(scr);
        eq("screen items", Integer.valueOf(3), Integer.valueOf(si.size()));
        eq("screen item 2", "Заказать *", si.elementAt(1));
        eq("screen item 3", "15 000 сум", si.elementAt(2));
        Vector sinfo = PultCore.screenInfo(scr);
        eq("screen info", "[Bosildi: Salom, Ekran: Yandex Go, 3x. emas]", sinfo.toString());
        eq("isScreenItem", Boolean.TRUE, Boolean.valueOf(PultCore.isScreenItem("40. x")));
        eq("isScreenItem 4 raqam", Boolean.FALSE, Boolean.valueOf(PultCore.isScreenItem("1234. x")));
        eq("isScreenItem yo'q", Boolean.FALSE, Boolean.valueOf(PultCore.isScreenItem("Ekran: 1. x")));

        // v1.3 ro'yxat: guruh va variantlar
        Vector v2 = PultCore.parseList("OK\nfonar\tFonar\t0\tTelefon\t\ntaksi\tTaksi\t1\tTaksi\tuy|ish\neski\tEski\t1");
        eq("v2 size", Integer.valueOf(3), Integer.valueOf(v2.size()));
        String[] f0 = (String[]) v2.elementAt(0);
        String[] f1 = (String[]) v2.elementAt(1);
        String[] f2 = (String[]) v2.elementAt(2);
        eq("v2 fonar", "fonar|Fonar|0|Telefon|", f0[0] + "|" + f0[1] + "|" + f0[2] + "|" + f0[3] + "|" + f0[4]);
        eq("v2 taksi variants", "uy|ish", f1[4]);
        eq("v2 eski format -> Boshqa", "Boshqa", f2[3]);
        eq("groups", "[Telefon, Taksi, Boshqa]", PultCore.groups(v2).toString());
        eq("variants", "[uy, ish]", PultCore.variants(" uy | ish |").toString());
        eq("variants bo'sh", Integer.valueOf(0), Integer.valueOf(PultCore.variants("").size()));
        eq("split", "[a, , b]", PultCore.split("a\t\tb", '\t').toString());

        // keng matn (Internet/BT)
        eq("text kirill", Boolean.TRUE, Boolean.valueOf(PultCore.isTextValid("\u041f\u0440\u0438\u0432\u0435\u0442, qalaysan? (ok!)")));
        eq("text control", Boolean.FALSE, Boolean.valueOf(PultCore.isTextValid("a\nb")));
        eq("text 301", Boolean.FALSE, Boolean.valueOf(PultCore.isTextValid(rep('x', 301))));

        // base64 (java.util.Base64 bilan solishtirish)
        byte[] raw = new byte[256];
        for (int i = 0; i < 256; i++) raw[i] = (byte) i;
        for (int n = 0; n <= 256; n += 37) {
            byte[] part = new byte[n];
            System.arraycopy(raw, 0, part, 0, n);
            String enc = java.util.Base64.getEncoder().encodeToString(part);
            eq("base64 " + n, java.util.Arrays.toString(part), java.util.Arrays.toString(PultCore.base64Decode(enc)));
        }
        eq("base64 noto'g'ri", null, PultCore.base64Decode("ab$c"));
        eq("img payload", "[-1, -40, -1]", java.util.Arrays.toString(PultCore.imageFromPayload("kod=0\nIMG /9j/")));
        eq("img yo'q", null, PultCore.imageFromPayload("kod=0\nmatn"));

        // v2.0: zanjir nonce, jonli pult, kuzatuv, musiqa
        eq("chain nonce", "ab12", PultCore.chainNonce("N ab12\nOK\nkod=0"));
        eq("chain body", "OK\nkod=0", PultCore.chainBody("N ab12\nOK\nkod=0"));
        eq("chain yo'q", null, PultCore.chainNonce("ERR PIN noto'g'ri"));
        eq("chain eski server", "OK\nN x", PultCore.chainBody("OK\nN x"));
        eq("strip", "salom", PultCore.stripCode("kod=0\nsalom"));
        eq("strip bo'sh", "", PultCore.stripCode("kod=0"));
        eq("strip xato kod", "kod=3\nx", PultCore.stripCode("kod=3\nx"));
        eq("hasImage", Boolean.TRUE, Boolean.valueOf(PultCore.hasImage("kod=0\nSCR 1080 2400\nIMG /9j/")));
        eq("hasImage matn", Boolean.FALSE, Boolean.valueOf(PultCore.hasImage("kod=0\nBu oddiy matn, ichida esa keyinroq IMG so'zi bor")));
        eq("view butun", "[0, 0, 1000, 1000]", java.util.Arrays.toString(PultCore.viewRect(0, 500, 500, 240, 300, 1080, 2400)));
        eq("view noma'lum", "[0, 0, 1000, 1000]", java.util.Arrays.toString(PultCore.viewRect(2, 500, 500, 240, 300, 0, 0)));
        eq("view x2 markaz", "[0, 219, 1000, 562]", java.util.Arrays.toString(PultCore.viewRect(1, 500, 500, 240, 300, 1080, 2400)));
        eq("view x3 burchak", "[500, 719, 500, 281]", java.util.Arrays.toString(PultCore.viewRect(2, 1000, 1000, 240, 300, 1080, 2400)));
        eq("view landshaft", "[0, 0, 1000, 1000]", java.util.Arrays.toString(PultCore.viewRect(1, 300, 0, 240, 300, 2400, 1080)));
        eq("permille", Integer.valueOf(1000), Integer.valueOf(PultCore.toPermille(239, 240, 500, 500)));
        eq("permille 0", Integer.valueOf(219), Integer.valueOf(PultCore.toPermille(0, 300, 219, 562)));
        boolean stable = true;
        for (int z = 0; z < 4; z++) {
            int[] vr = PultCore.viewRect(z, 420, 610, 240, 300, 1080, 2400);
            for (int px = 0; px < 240; px++) {
                stable &= PultCore.toPixel(PultCore.toPermille(px, 240, vr[0], vr[2]), 240, vr[0], vr[2]) == px;
                int back2 = PultCore.toPixel(PultCore.toPermille(px, 240, vr[0], vr[2]), 240, vr[0], vr[2]);
                int again = PultCore.toPixel(PultCore.toPermille(back2, 240, vr[0], vr[2]), 240, vr[0], vr[2]);
                stable &= back2 == again && Math.abs(back2 - px) <= 1; // yangilanishda kursor siljib ketmaydi
            }
        }
        eq("kursor siljimaydi", Boolean.TRUE, Boolean.valueOf(stable));
        eq("liveArg", "tap 512 733 0 250 1000 500 240 300",
                PultCore.liveArg("tap", 512, 733, new int[] {0, 250, 1000, 500}, 240, 300));
        eq("dims", "[1080, 2400]", java.util.Arrays.toString(PultCore.screenDims("kod=0\nSCR 1080 2400\nIMG x")));
        eq("dims yo'q", null, PultCore.screenDims("kod=0\nIMG x"));
        eq("dims xato", null, PultCore.screenDims("SCR a b"));
        eq("watch token", "70.12", PultCore.watchToken("kod=0\nSEQ 70.12\n[SMS] a\n[SMS] b"));
        eq("watch text", "[SMS] a\n[SMS] b", PultCore.watchText("kod=0\nSEQ 70.12\n[SMS] a\n[SMS] b"));
        eq("watch bo'sh", "", PultCore.watchText("kod=0\nSEQ 70.12"));
        eq("watch xato", null, PultCore.watchToken("kod=0\nboshqa"));
        eq("music", "[1, 45, Nom, Kim, YouTube]",
                java.util.Arrays.toString(PultCore.musicInfo("kod=0\nST 1 45\nNom\nKim\nYouTube")));
        eq("music sessiyasiz", "[-, 30, , , ]", java.util.Arrays.toString(PultCore.musicInfo("ST - 30")));
        eq("music xato", null, PultCore.musicInfo("kod=0\nxato"));

        // Bluetooth manzili
        eq("bt 1", "5C40714AB2F0", PultCore.btAddress(" 5c:40:71:4a:b2:f0 "));
        eq("bt 2", "5C40714AB2F0", PultCore.btAddress("5C40714AB2FO")); // O harfi -> 0
        eq("bt 3", "5C40714AB2F0", PultCore.btAddress("5c-40-71-4a-b2-f0"));
        eq("bt qisqa", null, PultCore.btAddress("5C40714AB2F"));
        eq("bt uzun", null, PultCore.btAddress("5C40714AB2F01"));
        eq("bt harf", null, PultCore.btAddress("5C40714AB2G0"));
        eq("bt soxta", null, PultCore.btAddress("02:00:00:00:00:00")); // Android yashirgan manzil
        eq("bt bo'sh", null, PultCore.btAddress(""));
        eq("bt null", null, PultCore.btAddress(null));

        // brauzer
        eq("web bosh", "[7, 2, 5, Kun.uz - xabar, http://kun.uz/a b]",
                java.util.Arrays.toString(PultCore.webHead("W 7 2 5\tKun.uz - xabar\thttp://kun.uz/a b\nmatn\nW 1")));
        eq("web matn", "matn\nW 1", PultCore.webBody("W 7 2 5\tSarlavha\t\nmatn\nW 1"));
        eq("web manzilsiz", "[7, 1, 1, S, ]", java.util.Arrays.toString(PultCore.webHead("W 7 1 1\tS\t\n")));
        eq("web boshqa javob", null, PultCore.webHead("Ob-havo: 5"));
        eq("web buzuq", null, PultCore.webHead("W 7 0 1\tS\t\nx"));
        eq("web bo'sh", null, PultCore.webHead(""));

        // oxirgi argumentlar
        java.util.Hashtable ht = new java.util.Hashtable();
        ht.put("taksi", "uy business");
        ht.put("ai", "ko'p\tqator\nmatn");
        java.util.Hashtable back = PultCore.decodeArgs(PultCore.encodeArgs(ht));
        eq("args taksi", "uy business", back.get("taksi"));
        eq("args tozalangan", "ko'p qator matn", back.get("ai"));

        if (a.length == 5) {
            eq("python bilan mos", a[4], PultCore.sign(a[0], a[1], a[2], a[3]));
        }

        System.out.println((fails == 0 ? "OK " : "XATO ") + (count - fails) + "/" + count + " test o'tdi");
        if (fails != 0) System.exit(1);
    }

    static String rep(char c, int n) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < n; i++) sb.append(c);
        return sb.toString();
    }
}
