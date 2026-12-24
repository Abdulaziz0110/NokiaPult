package uz.pult;

import java.io.UnsupportedEncodingException;
import java.util.Vector;

/**
 * Sof mantiq (UI va tarmoqsiz): SHA-1, URL kodlash, javoblarni tahlil qilish.
 * Faqat CLDC 1.1 API. Kompyuterda ham testlanadi (PultCoreTest).
 */
public final class PultCore {

    private PultCore() {
    }

    private static final char[] HEX = "0123456789abcdef".toCharArray();

    public static byte[] utf8(String s) {
        try {
            return s.getBytes("UTF-8");
        } catch (UnsupportedEncodingException e) {
            return s.getBytes();
        }
    }

    public static String fromUtf8(byte[] b, int len) {
        try {
            return new String(b, 0, len, "UTF-8");
        } catch (UnsupportedEncodingException e) {
            return new String(b, 0, len);
        }
    }

    // ---------------- SHA-1 ----------------

    private static int rol(int x, int n) {
        return (x << n) | (x >>> (32 - n));
    }

    public static byte[] sha1(byte[] msg) {
        int h0 = 0x67452301;
        int h1 = 0xEFCDAB89;
        int h2 = 0x98BADCFE;
        int h3 = 0x10325476;
        int h4 = 0xC3D2E1F0;

        int ml = msg.length;
        int padLen = ((ml + 8) / 64 + 1) * 64;
        byte[] p = new byte[padLen];
        System.arraycopy(msg, 0, p, 0, ml);
        p[ml] = (byte) 0x80;
        long bits = ((long) ml) * 8L;
        for (int i = 0; i < 8; i++) {
            p[padLen - 1 - i] = (byte) (bits >>> (8 * i));
        }

        int[] w = new int[80];
        for (int off = 0; off < padLen; off += 64) {
            for (int i = 0; i < 16; i++) {
                int j = off + i * 4;
                w[i] = ((p[j] & 0xff) << 24) | ((p[j + 1] & 0xff) << 16)
                        | ((p[j + 2] & 0xff) << 8) | (p[j + 3] & 0xff);
            }
            for (int i = 16; i < 80; i++) {
                w[i] = rol(w[i - 3] ^ w[i - 8] ^ w[i - 14] ^ w[i - 16], 1);
            }
            int a = h0;
            int b = h1;
            int c = h2;
            int d = h3;
            int e = h4;
            for (int i = 0; i < 80; i++) {
                int f;
                int k;
                if (i < 20) {
                    f = (b & c) | ((~b) & d);
                    k = 0x5A827999;
                } else if (i < 40) {
                    f = b ^ c ^ d;
                    k = 0x6ED9EBA1;
                } else if (i < 60) {
                    f = (b & c) | (b & d) | (c & d);
                    k = 0x8F1BBCDC;
                } else {
                    f = b ^ c ^ d;
                    k = 0xCA62C1D6;
                }
                int t = rol(a, 5) + f + e + k + w[i];
                e = d;
                d = c;
                c = rol(b, 30);
                b = a;
                a = t;
            }
            h0 += a;
            h1 += b;
            h2 += c;
            h3 += d;
            h4 += e;
        }
        int[] h = new int[] {h0, h1, h2, h3, h4};
        byte[] out = new byte[20];
        for (int i = 0; i < 5; i++) {
            out[i * 4] = (byte) (h[i] >>> 24);
            out[i * 4 + 1] = (byte) (h[i] >>> 16);
            out[i * 4 + 2] = (byte) (h[i] >>> 8);
            out[i * 4 + 3] = (byte) h[i];
        }
        return out;
    }

    public static String hex(byte[] b) {
        char[] c = new char[b.length * 2];
        for (int i = 0; i < b.length; i++) {
            c[i * 2] = HEX[(b[i] >> 4) & 0x0f];
            c[i * 2 + 1] = HEX[b[i] & 0x0f];
        }
        return new String(c);
    }

    public static String sha1Hex(String s) {
        return hex(sha1(utf8(s)));
    }

    /** imzo = sha1_hex(PIN|nonce|buyruq|arg) - serverdagi sign() bilan bir xil. */
    public static String sign(String pin, String nonce, String cmd, String arg) {
        StringBuffer sb = new StringBuffer();
        sb.append(pin).append('|').append(nonce).append('|').append(cmd).append('|').append(arg);
        return sha1Hex(sb.toString());
    }

    // ---------------- URL ----------------

    public static String urlEncode(String s) {
        byte[] b = utf8(s);
        StringBuffer sb = new StringBuffer(b.length * 3);
        for (int i = 0; i < b.length; i++) {
            int c = b[i] & 0xff;
            boolean plain = (c >= 'a' && c <= 'z') || (c >= 'A' && c <= 'Z') || (c >= '0' && c <= '9')
                    || c == '-' || c == '_' || c == '.' || c == '~';
            if (plain) {
                sb.append((char) c);
            } else {
                sb.append('%');
                sb.append(Character.toUpperCase(HEX[c >> 4]));
                sb.append(Character.toUpperCase(HEX[c & 0x0f]));
            }
        }
        return sb.toString();
    }

    /** "abc.ngrok-free.app/" -> "http://abc.ngrok-free.app". Bo'sh bo'lsa null. */
    public static String normalizeBase(String raw) {
        if (raw == null) {
            return null;
        }
        String s = raw.trim();
        String low = s.toLowerCase();
        // Nokia eski TLS - HTTPS ishlamaydi, shuning uchun har doim oddiy HTTP
        if (low.startsWith("https://")) {
            s = s.substring(8);
        } else if (low.startsWith("http://")) {
            s = s.substring(7);
        }
        while (s.endsWith("/")) {
            s = s.substring(0, s.length() - 1);
        }
        if (s.length() == 0 || s.indexOf(' ') >= 0) {
            return null;
        }
        return new StringBuffer("http://").append(s).toString();
    }

    public static String runUrl(String base, String cmd, String arg, String nonce, String sig) {
        StringBuffer sb = new StringBuffer(base);
        sb.append("/api/run?c=").append(urlEncode(cmd));
        sb.append("&a=").append(urlEncode(arg));
        sb.append("&n=").append(urlEncode(nonce));
        sb.append("&s=").append(sig);
        return sb.toString();
    }

    public static String listUrl(String base, String nonce, String sig) {
        StringBuffer sb = new StringBuffer(base);
        sb.append("/api/list?n=").append(urlEncode(nonce)).append("&s=").append(sig);
        return sb.toString();
    }

    // ---------------- Bluetooth protokoli ----------------

    /** Bluetooth so'rov qatori: "GET /api/nonce\n". */
    public static String btRequest(String path) {
        return new StringBuffer("GET ").append(path).append('\n').toString();
    }

    /** Javob sarlavhasi "123" -> 123. Noto'g'ri bo'lsa -1. */
    public static int parseFrameLength(String s) {
        if (s == null || s.length() == 0 || s.length() > 9) {
            return -1;
        }
        int v = 0;
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (c < '0' || c > '9') {
                return -1;
            }
            v = v * 10 + (c - '0');
        }
        return v;
    }

    // ---------------- SMS protokoli ----------------

    /**
     * SMS matni: "NP1 <ctr> <buyruq> <imzo>[ <arg>]".
     * imzo = sha1_hex(PIN|sms|ctr|buyruq|arg) ning birinchi 12 belgisi.
     */
    public static String smsText(String pin, int ctr, String cmd, String arg) {
        String c = String.valueOf(ctr);
        StringBuffer src = new StringBuffer();
        src.append(pin).append("|sms|").append(c).append('|').append(cmd).append('|').append(arg);
        String sig = sha1Hex(src.toString()).substring(0, 12);
        StringBuffer sb = new StringBuffer("NP1 ");
        sb.append(c).append(' ').append(cmd).append(' ').append(sig);
        if (arg.length() > 0) {
            sb.append(' ').append(arg);
        }
        return sb.toString();
    }

    /** Telefon raqami: ixtiyoriy "+" va 5-15 raqam. */
    public static boolean isPhoneValid(String p) {
        if (p == null) {
            return false;
        }
        int start = p.startsWith("+") ? 1 : 0;
        int digits = p.length() - start;
        if (digits < 5 || digits > 15) {
            return false;
        }
        for (int i = start; i < p.length(); i++) {
            char c = p.charAt(i);
            if (c < '0' || c > '9') {
                return false;
            }
        }
        return true;
    }

    /** Buyruq id serverdagi ID_RE ga mosmi: harf, raqam, _ - (1-32). */
    public static boolean isIdValid(String id) {
        if (id == null || id.length() == 0 || id.length() > 32) {
            return false;
        }
        for (int i = 0; i < id.length(); i++) {
            char c = id.charAt(i);
            boolean ok = (c >= 'a' && c <= 'z') || (c >= 'A' && c <= 'Z') || (c >= '0' && c <= '9')
                    || c == '_' || c == '-';
            if (!ok) {
                return false;
            }
        }
        return true;
    }

    // ---------------- Ekran rejimi ----------------

    /** "12. Matn *" -> true (ekran elementi qatori). */
    public static boolean isScreenItem(String line) {
        int dot = line.indexOf(". ");
        if (dot <= 0 || dot > 3) {
            return false;
        }
        for (int i = 0; i < dot; i++) {
            char c = line.charAt(i);
            if (c < '0' || c > '9') {
                return false;
            }
        }
        return true;
    }

    private static Vector lines(String payload) {
        Vector out = new Vector();
        int start = 0;
        while (start <= payload.length()) {
            int nl = payload.indexOf('\n', start);
            String line = nl < 0 ? payload.substring(start) : payload.substring(start, nl);
            if (line.endsWith("\r")) {
                line = line.substring(0, line.length() - 1);
            }
            out.addElement(line);
            if (nl < 0) {
                break;
            }
            start = nl + 1;
        }
        return out;
    }

    /** Ekran javobidagi elementlar matni (raqamsiz), tartib bilan. */
    public static Vector screenItems(String payload) {
        Vector out = new Vector();
        Vector ls = lines(payload);
        for (int i = 0; i < ls.size(); i++) {
            String line = (String) ls.elementAt(i);
            if (isScreenItem(line)) {
                out.addElement(line.substring(line.indexOf(". ") + 2));
            }
        }
        return out;
    }

    /** Element bo'lmagan qatorlar (holat, sarlavha), "kod=" qatori tashlanadi. */
    public static Vector screenInfo(String payload) {
        Vector out = new Vector();
        Vector ls = lines(payload);
        for (int i = 0; i < ls.size(); i++) {
            String line = ((String) ls.elementAt(i)).trim();
            if (line.length() > 0 && !line.startsWith("kod=") && !isScreenItem(line)) {
                out.addElement(line);
            }
        }
        return out;
    }

    // ---------------- javoblar ----------------

    /** Argument serverdagi ARG_RE bilan bir xil qoidaga mosmi. */
    public static boolean isArgValid(String a) {
        if (a.length() > 100) {
            return false;
        }
        for (int i = 0; i < a.length(); i++) {
            char c = a.charAt(i);
            boolean ok = (c >= 'a' && c <= 'z') || (c >= 'A' && c <= 'Z') || (c >= '0' && c <= '9')
                    || c == ' ' || c == '_' || c == '.' || c == ',' || c == ':' || c == '+'
                    || c == '\'' || c == '-';
            if (!ok) {
                return false;
            }
        }
        return true;
    }

    /** "OK abc" -> "abc"; "ERR ..." yoki boshqa -> null. */
    public static String parseNonce(String body) {
        if (body == null) {
            return null;
        }
        String t = body.trim();
        if (t.startsWith("OK ") && t.length() > 3) {
            return t.substring(3).trim();
        }
        return null;
    }

    public static boolean isOk(String body) {
        return body != null && (body.equals("OK") || body.startsWith("OK\n") || body.startsWith("OK "));
    }

    /** Xato matni: "ERR sabab" -> "sabab". */
    public static String errorText(String body) {
        if (body == null || body.length() == 0) {
            return "Bo'sh javob";
        }
        if (body.startsWith("ERR ")) {
            return body.substring(4);
        }
        if (body.length() > 200) {
            return body.substring(0, 200);
        }
        return body;
    }

    /** "OK\n<matn>" -> "<matn>". */
    public static String okPayload(String body) {
        int i = body.indexOf('\n');
        if (i < 0) {
            return "";
        }
        return body.substring(i + 1);
    }

    /** Satrni belgi bo'yicha bo'lish (bo'sh qismlar ham qoladi). */
    public static Vector split(String s, char sep) {
        Vector out = new Vector();
        int start = 0;
        while (true) {
            int i = s.indexOf(sep, start);
            if (i < 0) {
                out.addElement(s.substring(start));
                return out;
            }
            out.addElement(s.substring(start, i));
            start = i + 1;
        }
    }

    public static final String DEFAULT_GROUP = "Boshqa";

    /**
     * Ro'yxat javobini ajratadi. Qator: id TAB nomi TAB arg(0/1) [TAB guruh [TAB v1|v2]].
     * Natija: har biri String[5] {id, nomi, "0"/"1", guruh, variantlar("|" bilan)}. Xato bo'lsa null.
     */
    public static Vector parseList(String body) {
        if (!isOk(body)) {
            return null;
        }
        Vector out = new Vector();
        Vector ls = split(okPayload(body), '\n');
        for (int i = 0; i < ls.size(); i++) {
            String line = (String) ls.elementAt(i);
            if (line.endsWith("\r")) {
                line = line.substring(0, line.length() - 1);
            }
            Vector f = split(line, '\t');
            if (f.size() < 2 || ((String) f.elementAt(0)).length() == 0) {
                continue;
            }
            String arg = f.size() > 2 ? ((String) f.elementAt(2)).trim() : "0";
            String group = f.size() > 3 ? ((String) f.elementAt(3)).trim() : "";
            String variants = f.size() > 4 ? ((String) f.elementAt(4)).trim() : "";
            out.addElement(new String[] {(String) f.elementAt(0), (String) f.elementAt(1),
                "1".equals(arg) ? "1" : "0", group.length() == 0 ? DEFAULT_GROUP : group, variants});
        }
        return out;
    }

    /** Guruhlar ro'yxatdagi tartibda, takrorsiz. */
    public static Vector groups(Vector commands) {
        Vector out = new Vector();
        for (int i = 0; i < commands.size(); i++) {
            String g = ((String[]) commands.elementAt(i))[3];
            if (out.indexOf(g) < 0) {
                out.addElement(g);
            }
        }
        return out;
    }

    /** Variantlar: "uy|ish" -> {uy, ish}; bo'sh -> bo'sh vektor. */
    public static Vector variants(String v) {
        Vector out = new Vector();
        if (v == null || v.length() == 0) {
            return out;
        }
        Vector parts = split(v, '|');
        for (int i = 0; i < parts.size(); i++) {
            String p = ((String) parts.elementAt(i)).trim();
            if (p.length() > 0) {
                out.addElement(p);
            }
        }
        return out;
    }

    /**
     * Internet/Bluetooth uchun matn: istalgan bosiladigan belgi (kirill ham), 300 tagacha.
     * Buyruqqa qarab aniq tekshiruvni server qiladi.
     */
    public static boolean isTextValid(String a) {
        if (a.length() > 300) {
            return false;
        }
        for (int i = 0; i < a.length(); i++) {
            char c = a.charAt(i);
            if (c < 32 || c == 127) {
                return false;
            }
        }
        return true;
    }

    // ---------------- Base64 (ekran rasmi) ----------------

    private static int b64(char c) {
        if (c >= 'A' && c <= 'Z') {
            return c - 'A';
        }
        if (c >= 'a' && c <= 'z') {
            return c - 'a' + 26;
        }
        if (c >= '0' && c <= '9') {
            return c - '0' + 52;
        }
        if (c == '+' || c == '-') {
            return 62;
        }
        if (c == '/' || c == '_') {
            return 63;
        }
        return -1;
    }

    /** Base64 -> baytlar (bo'sh joy va "=" e'tiborsiz). Noto'g'ri belgi bo'lsa null. */
    public static byte[] base64Decode(String s) {
        int n = 0;
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (b64(c) >= 0) {
                n++;
            } else if (c != '=' && c != '\n' && c != '\r' && c != ' ') {
                return null;
            }
        }
        byte[] out = new byte[n * 3 / 4];
        int acc = 0;
        int bits = 0;
        int o = 0;
        for (int i = 0; i < s.length(); i++) {
            int v = b64(s.charAt(i));
            if (v < 0) {
                continue;
            }
            acc = (acc << 6) | v;
            bits += 6;
            if (bits >= 8) {
                bits -= 8;
                if (o < out.length) {
                    out[o++] = (byte) (acc >> bits);
                }
            }
        }
        return out;
    }

    /** "kod=0\nIMG <base64>" -> rasm baytlari; rasm bo'lmasa null. */
    public static byte[] imageFromPayload(String payload) {
        int i = payload.indexOf("IMG ");
        if (i < 0) {
            return null;
        }
        return base64Decode(payload.substring(i + 4).trim());
    }

    /** Javob rasmmi: "IMG ..." yoki "SCR en bo'y\nIMG ..." (oldida "kod=0" bo'lishi mumkin). */
    public static boolean hasImage(String payload) {
        int i = payload.indexOf("IMG ");
        return i >= 0 && i < 40;
    }

    /** "kod=0" qatorini olib tashlaydi (muvaffaqiyatda foydalanuvchiga keraksiz). */
    public static String stripCode(String payload) {
        if (payload.equals("kod=0")) {
            return "";
        }
        return payload.startsWith("kod=0\n") ? payload.substring(6) : payload;
    }

    /** "aa:bb:cc:dd:ee:ff" (ajratgichsiz, bo'sh joy yoki chiziqcha bilan ham) -> "AABBCCDDEEFF"; noto'g'ri bo'lsa null. */
    public static String btAddress(String s) {
        StringBuffer b = new StringBuffer();
        for (int i = 0; s != null && i < s.length(); i++) {
            char c = Character.toUpperCase(s.charAt(i));
            if (c == 'O') {
                c = '0'; // Nokia klaviaturasida ko'p adashtiriladi, manzilda O harfi bo'lmaydi
            }
            if (c >= '0' && c <= '9' || c >= 'A' && c <= 'F') {
                b.append(c);
            } else if (c != ':' && c != ' ' && c != '-' && c != '.') {
                return null;
            }
        }
        String a = b.toString();
        return a.length() == 12 && !a.equals("000000000000") && !a.equals("020000000000") ? a : null;
    }

    // ---------------- brauzer ----------------

    /** "W hujjat qism jami TAB sarlavha TAB manzil" -> {hujjat, qism, jami, sarlavha, manzil}; boshqa javob - null. */
    public static String[] webHead(String payload) {
        if (payload == null || !payload.startsWith("W ")) {
            return null;
        }
        int nl = payload.indexOf('\n');
        Vector f = split(nl < 0 ? payload : payload.substring(0, nl), '\t');
        Vector n = split((String) f.elementAt(0), ' ');
        if (n.size() != 4 || parseInt((String) n.elementAt(1), 0) < 1 || parseInt((String) n.elementAt(2), 0) < 1
                || parseInt((String) n.elementAt(3), 0) < 1) {
            return null;
        }
        return new String[] {(String) n.elementAt(1), (String) n.elementAt(2), (String) n.elementAt(3),
                f.size() > 1 ? (String) f.elementAt(1) : "Internet", f.size() > 2 ? (String) f.elementAt(2) : ""};
    }

    public static String webBody(String payload) {
        int nl = payload.indexOf('\n');
        return nl < 0 ? "" : payload.substring(nl + 1);
    }

    // ---------------- zanjir nonce (r=1) ----------------

    /** "N <nonce>\n<javob>" -> nonce; bo'lmasa null. */
    public static String chainNonce(String body) {
        if (body == null || !body.startsWith("N ")) {
            return null;
        }
        int nl = body.indexOf('\n');
        return nl > 2 ? body.substring(2, nl).trim() : null;
    }

    /** Javobning o'zi (nonce qatorisiz). */
    public static String chainBody(String body) {
        return chainNonce(body) == null ? body : body.substring(body.indexOf('\n') + 1);
    }

    // ---------------- jonli pult ----------------

    private static int clamp(int v, int min, int max) {
        return v < min ? min : (v > max ? max : v);
    }

    /**
     * Ko'rinadigan qism {x, y, w, h} mingdan bir ulushda.
     * zoom: 0 - butun ekran, 1 - to'liq en, 2 - yarim en, 3 - uchdan bir en. cx, cy - markaz.
     * cw, ch - Nokia maydoni; sw, sh - Redmi ekrani (noma'lum bo'lsa 0 - butun ekran).
     */
    public static int[] viewRect(int zoom, int cx, int cy, int cw, int ch, int sw, int sh) {
        if (zoom <= 0 || sw <= 0 || sh <= 0 || cw <= 0 || ch <= 0) {
            return new int[] {0, 0, 1000, 1000};
        }
        int w = zoom == 1 ? 1000 : (zoom == 2 ? 500 : 333);
        long hh = (long) w * ch * sw / ((long) cw * sh);
        int h = clamp((int) Math.min(hh, 1000L), 50, 1000);
        return new int[] {clamp(cx - w / 2, 0, 1000 - w), clamp(cy - h / 2, 0, 1000 - h), w, h};
    }

    /** Rasm pikseli -> Redmi ekranidagi ulush (0..1000). */
    public static int toPermille(int px, int imgLen, int start, int len) {
        if (imgLen <= 1) {
            return start;
        }
        return clamp(start + (px * len + (imgLen - 1) / 2) / (imgLen - 1), 0, 1000);
    }

    /** Teskarisi: Redmi ekranidagi ulush -> rasm pikseli (chegaradan chiqishi mumkin). */
    public static int toPixel(int permille, int imgLen, int start, int len) {
        int v = (permille - start) * (imgLen - 1);
        return (v + (v >= 0 ? len / 2 : -len / 2)) / len;
    }

    /** "<amal> a b x y w h maxW maxH" (PultKoprik LiveView.parse shuni o'qiydi). */
    public static String liveArg(String op, int a, int b, int[] v, int maxW, int maxH) {
        StringBuffer sb = new StringBuffer(op);
        int[] n = {a, b, v[0], v[1], v[2], v[3], maxW, maxH};
        for (int i = 0; i < n.length; i++) {
            sb.append(' ').append(n[i]);
        }
        return sb.toString();
    }

    private static int parseInt(String s, int def) {
        try {
            return Integer.parseInt(s.trim());
        } catch (NumberFormatException e) {
            return def;
        }
    }

    /** "SCR 1080 2400" qatoridan {1080, 2400}; bo'lmasa null. */
    public static int[] screenDims(String payload) {
        int i = payload.indexOf("SCR ");
        if (i < 0 || i > 20) {
            return null;
        }
        int nl = payload.indexOf('\n', i);
        Vector f = split(nl < 0 ? payload.substring(i) : payload.substring(i, nl), ' ');
        if (f.size() != 3) {
            return null;
        }
        int w = parseInt((String) f.elementAt(1), 0);
        int h = parseInt((String) f.elementAt(2), 0);
        return w > 0 && h > 0 ? new int[] {w, h} : null;
    }

    // ---------------- kuzatuv va musiqa ----------------

    /** "SEQ a.b" -> "a.b"; bo'lmasa null. */
    public static String watchToken(String payload) {
        String p = stripCode(payload);
        if (!p.startsWith("SEQ ")) {
            return null;
        }
        int nl = p.indexOf('\n');
        return (nl < 0 ? p.substring(4) : p.substring(4, nl)).trim();
    }

    /** Yangi xabarlar matni ("SEQ" qatorisiz); yo'q bo'lsa bo'sh satr. */
    public static String watchText(String payload) {
        String p = stripCode(payload);
        int nl = p.indexOf('\n');
        return nl < 0 ? "" : p.substring(nl + 1).trim();
    }

    /** "ST 1 45\nnom\nijrochi\nilova" -> {holat "1"/"0"/"-", ovoz, nom, ijrochi, ilova}; xato bo'lsa null. */
    public static String[] musicInfo(String payload) {
        Vector ls = split(stripCode(payload), '\n');
        Vector st = split((String) ls.elementAt(0), ' ');
        if (st.size() != 3 || !"ST".equals(st.elementAt(0))) {
            return null;
        }
        String[] out = new String[] {(String) st.elementAt(1), (String) st.elementAt(2), "", "", ""};
        for (int i = 1; i < ls.size() && i < 4; i++) {
            out[i + 1] = ((String) ls.elementAt(i)).trim();
        }
        return out;
    }

    // ---------------- oxirgi argumentlar (RMS uchun) ----------------

    /** Hashtable{id -> arg} -> "id TAB arg" qatorlari. */
    public static String encodeArgs(java.util.Hashtable t) {
        StringBuffer sb = new StringBuffer();
        java.util.Enumeration e = t.keys();
        while (e.hasMoreElements()) {
            String k = (String) e.nextElement();
            String v = (String) t.get(k);
            if (sb.length() > 0) {
                sb.append('\n');
            }
            sb.append(k).append('\t').append(v.replace('\n', ' ').replace('\t', ' '));
        }
        return sb.toString();
    }

    public static java.util.Hashtable decodeArgs(String s) {
        java.util.Hashtable t = new java.util.Hashtable();
        Vector ls = split(s, '\n');
        for (int i = 0; i < ls.size(); i++) {
            String line = (String) ls.elementAt(i);
            int tab = line.indexOf('\t');
            if (tab > 0) {
                t.put(line.substring(0, tab), line.substring(tab + 1));
            }
        }
        return t;
    }
}
