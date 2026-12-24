import javax.bluetooth.DiscoveryAgent;
import javax.microedition.io.Connector;
import javax.microedition.lcdui.Canvas;
import javax.microedition.lcdui.ChoiceGroup;
import javax.microedition.lcdui.Display;
import javax.microedition.lcdui.Displayable;
import javax.microedition.lcdui.Form;
import javax.microedition.lcdui.Image;
import javax.microedition.lcdui.List;
import javax.microedition.lcdui.StringItem;
import javax.microedition.lcdui.TextBox;
import javax.microedition.lcdui.TextField;
import javax.microedition.midlet.MIDlet;

import uz.pult.PultMIDlet;

/**
 * PultMIDlet ning haqiqiy kodini soxta lcdui/io/rms/bluetooth/sms ustida, haqiqiy pult.py serverga qarshi
 * boshdan-oxir sinaydi: kirish ekrani, guruhli menyu va ikonkalar, variantlar, oxirgi argument,
 * Ekran rejimi, ekran rasmi, AI suhbati, xabarlar, Internet, Bluetooth va SMS.
 * Argumentlar: server porti, server PIN, Python hisoblagan kutilgan SMS ("NP1 1 salom <imzo>").
 */
public class MidletFlowTest {
    static final Display D = Display.I;
    static int step = 0;

    interface Cond { boolean ok(); }

    static void waitFor(String what, Cond c) throws Exception {
        long end = System.currentTimeMillis() + 15000;
        while (System.currentTimeMillis() < end) {
            if (c.ok()) { System.out.println("  OK " + (++step) + ": " + what); return; }
            Thread.sleep(50);
        }
        throw new AssertionError("Kutilgan holat bo'lmadi: " + what + " | ekran=" + title(D.current)
                + " | alert=" + (D.lastAlert == null ? null : D.lastAlert.title + ": " + D.lastAlert.text));
    }

    static void check(String what, boolean ok) {
        if (!ok) throw new AssertionError(what);
        System.out.println("  OK " + (++step) + ": " + what);
    }

    static String title(Displayable d) { return d == null ? null : d.getTitle(); }

    static String resultText() {
        Form f = (Form) D.current;
        return ((StringItem) f.items.elementAt(0)).getText();
    }

    static int indexOf(List l, String s) {
        for (int i = 0; i < l.size(); i++) if (((String) l.items.elementAt(i)).startsWith(s)) return i;
        throw new AssertionError("ro'yxatda yo'q: " + s + " " + l.items);
    }

    /** Sozlamalardagi tartib. */
    static final int AVTO = 0, BT = 1, NET = 2, SMS = 3;

    static ChoiceGroup mode(Form s) { return (ChoiceGroup) s.items.elementAt(0); }
    static TextField url(Form s) { return (TextField) s.items.elementAt(1); }
    static TextField pinF(Form s) { return (TextField) s.items.elementAt(2); }
    static StringItem bt(Form s) { return (StringItem) s.items.elementAt(3); }
    static TextField smsF(Form s) { return (TextField) s.items.elementAt(4); }

    static List menu;

    static Form openSettings() throws Exception {
        menu.fire("Sozlamalar");
        waitFor("Sozlamalar ochildi", () -> "Sozlamalar".equals(title(D.current)));
        return (Form) D.current;
    }

    /** Bosh menyudan guruhni ochadi. */
    static List group(String name) throws Exception {
        D.current = menu;
        menu.select(indexOf(menu, name));
        waitFor("guruh: " + name, () -> D.current instanceof List && name.equals(title(D.current)));
        return (List) D.current;
    }

    static void back() { ((Displayable) D.current).fire("Orqaga"); }

    // ---------------- v2.0 yordamchilari ----------------

    static PultMIDlet app;

    static Object get(Object o, String f) {
        try {
            java.lang.reflect.Field x = o.getClass().getDeclaredField(f);
            x.setAccessible(true);
            return x.get(o);
        } catch (Exception e) {
            throw new RuntimeException(e);
        }
    }

    static void set(Class c, String f, int v) throws Exception {
        java.lang.reflect.Field x = c.getDeclaredField(f);
        x.setAccessible(true);
        x.setInt(null, v);
    }

    static String live(String f) { return String.valueOf(get(get(app, "liveCanvas"), f)); }

    static String view() { return java.util.Arrays.toString((int[]) get(get(app, "liveCanvas"), "shown")); }

    static int btCount(BtBridgeSim sim, String part) {
        int n = 0;
        for (int i = 0; i < sim.seen.size(); i++) if (sim.seen.elementAt(i).toString().indexOf(part) >= 0) n++;
        return n;
    }

    static String nth(String cmd, int k) {
        for (int i = 0; i < Connector.log.size(); i++) {
            String u = (String) Connector.log.elementAt(i);
            if (u.indexOf("c=" + cmd + "&") >= 0 && k-- == 0) return u;
        }
        return "";
    }

    static int hits(String cmd) {
        int n = 0;
        while (nth(cmd, n).length() > 0) n++;
        return n;
    }

    /** Oxirgi so'rov argumenti (ochilgan). */
    static String lastArg(String cmd) {
        String u = nth(cmd, hits(cmd) - 1);
        String x = u.substring(u.indexOf("&a=") + 3);
        return java.net.URLDecoder.decode(x.substring(0, x.indexOf('&')));
    }

    static int nonces() {
        int n = 0;
        for (int i = 0; i < Connector.log.size(); i++) if (Connector.log.elementAt(i).toString().endsWith("/api/nonce")) n++;
        return n;
    }

    static void key(int k, String what, String expect) throws Exception {
        int before = hits("jonli");
        ((Canvas) D.current)._key(k);
        waitFor(what, () -> hits("jonli") == before + 1 && live("busy").equals("false"));
        String got = lastArg("jonli");
        if (!got.startsWith(expect)) throw new AssertionError(what + ": " + got);
    }

    static void jonli(String pin) throws Exception {
        System.out.println("-- Jonli pult");
        D.current = menu;
        tez("Jonli");
        waitFor("jonli pult ochildi, rasm keldi", () -> D.current instanceof Canvas && "Jonli pult".equals(title(D.current))
                && hits("jonli") == 1 && live("busy").equals("false") && live("scrW").equals("1080"));
        check("avval ekran yoqiladi, butun ekran: " + lastArg("jonli"), "wake 0 0 0 0 1000 1000 240 302".equals(lastArg("jonli")));
        int n0 = nonces();
        Canvas c = (Canvas) D.current;
        key(Canvas.KEY_NUM5, "5 - markazga bosish", "tap 502 502 ");
        for (int i = 0; i < 3; i++) c._key(-4);
        for (int i = 0; i < 2; i++) c._key(-2);
        check("joystik kursorni suradi, so'rov ketmaydi", hits("jonli") == 2);
        key(-5, "o'rta tugma - kursor joyiga bosish", "tap 628 569 0 0 1000 1000");
        key(Canvas.KEY_NUM9, "9 - uzoq bosish", "long 628 569");
        key(Canvas.KEY_NUM8, "8 - pastga varaqlash (barmoq tepaga)", "swipe 1 ");
        key(Canvas.KEY_NUM2, "2 - tepaga varaqlash", "swipe 2 ");
        key(Canvas.KEY_NUM6, "6 - keyingi sahifa", "swipe 3 ");
        key(Canvas.KEY_NUM4, "4 - oldingi sahifa", "swipe 4 ");
        key(Canvas.KEY_NUM7, "7 - orqaga", "back ");
        key(Canvas.KEY_NUM0, "0 - bosh ekran", "home ");
        key(Canvas.KEY_NUM3, "3 - zoom x2", "look 0 0 0 286 1000 566 240 302");
        key(Canvas.KEY_NUM5, "zoom da ham o'sha nuqta bosiladi", "tap 62");
        String t = lastArg("jonli");
        int ty = Integer.parseInt(t.split(" ")[2]);
        check("kursor Redmi dagi o'sha joyda qoldi (y=" + ty + ")", Math.abs(ty - 569) <= 4);
        int before = hits("jonli");
        for (int i = 0; i < 40 && hits("jonli") == before; i++) { c._key(-2); Thread.sleep(5); }
        waitFor("pastki chetda ko'rinish suriladi", () -> live("busy").equals("false") && view().equals("[0, 434, 1000, 566]"));
        c.fire("Matn yozish");
        ((TextBox) D.current).setString("salom");
        ((TextBox) D.current).fire("Yuborish");
        waitFor("matn yozildi va rasm yangilandi", () -> D.current == c && hits("yozish") == 2 && lastArg("yozish").equals("salom")
                && live("busy").equals("false"));
        c.fire("Tugmalar");
        waitFor("yordam oynasi", () -> "Tugmalar".equals(title(D.current)));
        back();
        waitFor("-> jonli pult", () -> D.current == c);
        check("bitta nonce bilan zanjir: qo'shimcha so'rovsiz", nonces() == n0);
        int h = hits("jonli");
        c._key(Canvas.KEY_STAR);
        waitFor("avto yangilash", () -> hits("jonli") >= h + 3);
        c.fire("Pult");
        waitFor("Pult -> menyu", () -> D.current == menu);
        Thread.sleep(500);
        int h2 = hits("jonli");
        Thread.sleep(2200);
        check("oyna yopilgach so'rov to'xtadi", hits("jonli") == h2 && live("auto").equals("false"));
        // nonce buzilsa (server qayta yongan) o'zi tiklanadi
        java.lang.reflect.Field f = PultMIDlet.class.getDeclaredField("readyNonce");
        f.setAccessible(true);
        f.set(app, "eskirgan");
        tez("Jonli");
        waitFor("eskirgan nonce dan tiklandi", () -> hits("jonli") == h2 + 2 && live("busy").equals("false") && live("message").equals(""));
        c.fire("Pult");
    }

    /** Bosh menyudagi tezkor oyna. */
    static void tez(String name) { menu.select(indexOf(menu, "\u25b6 " + name)); }

    // ---------------- Avto rejim va Internet oynasi (v2.1) ----------------

    static Canvas web() { return (Canvas) get(app, "webCanvas"); }

    static String webText() {
        web()._paint();
        StringBuilder b = new StringBuilder();
        for (int i = 0; i < web().last.texts.size(); i++) b.append(web().last.texts.elementAt(i)).append(' ');
        return b.toString();
    }

    static int num(String f) { return ((Integer) get(web(), f)).intValue(); }

    static boolean page(String title) {
        web()._paint();
        return title.equals(web().getTitle()) && !((Boolean) get(web(), "busy")).booleanValue();
    }

    static void shot(String name) throws Exception {
        String dir = System.getProperty("rasmlar", "");
        if (dir.length() == 0) return;
        javax.microedition.lcdui.Font.real = true;
        relayout();
        java.awt.image.BufferedImage b = web()._shot();
        javax.imageio.ImageIO.write(b, "png", new java.io.File(dir, name + ".png"));
        javax.microedition.lcdui.Font.real = false;
        relayout();
        web()._paint();
    }

    static void relayout() throws Exception {
        java.lang.reflect.Field f = web().getClass().getDeclaredField("laidWidth");
        f.setAccessible(true);
        f.setInt(web(), -1);
    }

    static void setField(String f, Object v) throws Exception {
        java.lang.reflect.Field x = PultMIDlet.class.getDeclaredField(f);
        x.setAccessible(true);
        x.set(app, v);
    }

    /** "Matn" buyrug'i necha marta yuborilgani (Internet va Bluetooth birga). */
    static int sent(BtBridgeSim sim, String cmd) { return hits(cmd) + btCount(sim, "c=" + cmd + "&"); }

    static void avto(String port, String pin) throws Exception {
        korinmaydi(port);
        System.out.println("-- Avto rejim: Nokia da internet yo'q, faqat Bluetooth");
        BtBridgeSim sim = new BtBridgeSim("http://127.0.0.1:" + port);
        Connector.btPort = sim.port();
        Connector.netDown = true;
        setField("btAddr", "");
        setField("btName", "");
        D.current = menu;
        Form s = openSettings();
        check("qurilma tanlash shart emas: " + bt(s).getText(), "o'zi topadi".equals(bt(s).getText()));
        mode(s).setSelectedIndex(AVTO, true);
        D.lastAlert = null;
        int web0 = Connector.log.size();
        s.fire("Saqlash");
        waitFor("Redmi o'zi topildi, ro'yxat Bluetooth orqali", () -> D.current == menu && menu.getTitle().equals("NokiaPult [BT]")
                && "Redmi Note".equals(get(app, "btName")) && btCount(sim, "/api/list") == 1);
        check("internetga umuman chiqilmadi", httpFrom(web0) == 0);

        System.out.println("-- Internet oynasi Bluetooth orqali");
        Canvas.H = 270;
        tez("Internet");
        waitFor("bosh sahifa", () -> D.current == web() && page("Internet") && webText().indexOf("sinov.uz") >= 0);
        shot("1-bosh");
        check("birinchi sayt tanlangan", num("sel") == 0);
        web()._key(-5);
        waitFor("sayt ochildi", () -> page("Sinov sayti") && webText().indexOf("Bosh xabar: O'zbekiston") >= 0);
        shot("2-sayt");
        web()._key(-2);
        check("pastga - keyingi havola", num("sel") == 1);
        web()._key(-2);
        web()._key(-2);
        check("oxirgi havolada qoladi", num("sel") == 2);
        D.lastAlert = null;
        web()._key(Canvas.KEY_NUM5);
        waitFor("yo'q sahifa -> xato, sahifa joyida qoladi", () -> D.lastAlert != null && D.lastAlert.text.indexOf("404") > 0
                && page("Sinov sayti") && num("sel") == 2);
        web()._key(-1);
        web()._key(-5);
        waitFor("uzun maqola", () -> page("Uzun maqola") && webText().indexOf("1-abzas.") >= 0);
        shot("3-maqola");
        int parts = num("parts");
        check("maqola qismlarga bo'lingan: " + parts, parts >= 2);
        // pastga bosib boraverilsa, hamma matn ketma-ket o'qiladi va keyingi qismga o'tadi
        int n = 0;
        while (num("part") == 1 && n < 200) {
            int top = num("top"), sel = num("sel");
            web()._key(-2);
            if (((Boolean) get(web(), "busy")).booleanValue()) break;
            check1("har bosishda oldinga (" + n + ")", num("top") > top || num("sel") > sel);
            n++;
        }
        waitFor("oxiridan keyingi qismga o'tdi (" + n + " bosish)", () -> page("Uzun maqola") && num("part") == 2 && num("top") == 0);
        shot("4-qism2");
        web()._key(-1);
        waitFor("tepaga - oldingi qismning oxiri", () -> page("Uzun maqola") && num("part") == 1 && num("top") > 100);
        web()._key(Canvas.KEY_NUM1);
        check("1 - sahifa boshi", num("top") == 0);
        web()._key(Canvas.KEY_NUM8);
        check("8 - bir ekran pastga", num("top") > 200);
        web()._key(Canvas.KEY_NUM6);
        waitFor("6 - keyingi qism", () -> page("Uzun maqola") && num("part") == 2);
        web()._key(Canvas.KEY_NUM3);
        check("3 - yozuv kattalashdi", ((Boolean) get(web(), "big")).booleanValue() && num("rowH") == 21);
        shot("5-katta");
        web()._key(Canvas.KEY_NUM3);
        int asked = btCount(sim, "c=brauzer");
        web()._key(Canvas.KEY_STAR);
        check("* - orqaga, o'sha joyga, so'rovsiz", num("part") == 1 && num("top") > 200 && btCount(sim, "c=brauzer") == asked);
        web()._key(Canvas.KEY_STAR);
        check("yana orqaga - sayt, tanlangan havola bilan", page("Sinov sayti") && num("sel") == 1);
        web()._key(Canvas.KEY_NUM0);
        waitFor("0 - manzil oynasi", () -> D.current instanceof TextBox && "Sayt yoki qidiruv".equals(title(D.current)));
        ((TextBox) D.current).setString("terma jamoa");
        ((TextBox) D.current).fire("Ochish");
        waitFor("qidiruv natijalari", () -> D.current == web() && page("terma jamoa") && webText().indexOf("Topilgan xabar") >= 0);
        shot("6-qidiruv");
        web()._key(-5);
        waitFor("natija ochildi", () -> page("Bosh xabar"));
        ((Displayable) web()).fire("Yangilash");
        waitFor("yangilash - o'sha manzil", () -> page("Bosh xabar") && btCount(sim, "a=http%3A%2F%2F") >= 1);
        String[] head = (String[]) get(app, "webHead");
        head[0] = "999"; // server qayta yongan: eski sahifa raqami yo'qolgan
        web()._key(-5);
        waitFor("eskirgan sahifa o'zi qayta ochildi", () -> page("Bosh xabar") && !((String[]) get(app, "webHead"))[0].equals("999"));
        web()._key(Canvas.KEY_POUND);
        waitFor("# - bosh sahifa", () -> page("Internet"));
        ((Displayable) web()).fire("Tugmalar");
        waitFor("tugmalar yordami", () -> "Tugmalar".equals(title(D.current)));
        back();
        check("yordamdan qaytdi", D.current == web());
        for (int i = 0; i < 12 && D.current == web(); i++) web()._key(Canvas.KEY_STAR);
        check("orqaga oxirida menyu", D.current == menu);
        tez("Internet");
        check("qayta ochilganda sahifa joyida", D.current == web() && web().getTitle() != null);
        ((Displayable) web()).fire("Pult");
        check("hammasi Bluetooth orqali: " + btCount(sim, "c=brauzer") + " so'rov, bitta ulanish",
                hits("brauzer") == 0 && httpFrom(web0) == 0 && sim.socks.size() == 1);
        Canvas.H = 320;

        System.out.println("-- Avto rejim: Redmi uzoqlashdi -> Internet");
        Connector.netDown = false;
        sim.stop();
        Connector.btPort = -1;
        List g = group("Sinov");
        int before = sent(sim, "salom");
        g.select(indexOf(g, "Salom"));
        waitFor("natija Internet orqali", () -> "Salom".equals(title(D.current)) && resultText().indexOf("salom dunyo") >= 0
                && menu.getTitle().equals("NokiaPult [NET]"));
        check("buyruq faqat bir marta yuborildi", sent(sim, "salom") == before + 1);
        back();

        System.out.println("-- Avto rejim: Redmi yana yaqinda -> Bluetooth");
        BtBridgeSim sim2 = new BtBridgeSim("http://127.0.0.1:" + port);
        Connector.btPort = sim2.port();
        D.current = menu;
        menu.fire("Yangilash");
        waitFor("o'zi Bluetooth ga qaytdi", () -> D.current == menu && menu.getTitle().equals("NokiaPult [BT]"));
        g = group("Sinov");
        g.select(indexOf(g, "Salom"));
        waitFor("natija yana Bluetooth orqali", () -> "Salom".equals(title(D.current)) && resultText().indexOf("salom dunyo") >= 0
                && btCount(sim2, "c=salom&") == 1);
        back();
        // uzoq turib qolgan ulanish yopiladi, keyingi so'rov o'zi qayta ulanadi
        set(PultMIDlet.class, "btIdleMs", 300);
        waitFor("bo'sh turgan Bluetooth yopildi", () -> get(get(app, "bt"), "conn") == null);
        set(PultMIDlet.class, "btIdleMs", 90000);
        List g3 = g;
        g.select(indexOf(g, "Salom"));
        waitFor("qayta ulandi", () -> "Salom".equals(title(D.current)) && btCount(sim2, "c=salom&") == 2);
        back();

        System.out.println("-- Avto rejim: ikkalasi ham yo'q");
        Connector.netDown = true;
        sim2.stop();
        Connector.btPort = -1;
        D.lastAlert = null;
        g3.select(indexOf(g3, "Salom"));
        waitFor("xatoda ikkala sabab", () -> D.lastAlert != null && D.lastAlert.text.indexOf("Bluetooth: ") > 0
                && D.lastAlert.text.indexOf("Internet: tarmoq yo'q") > 0 && D.lastAlert.text.indexOf("PultKoprik") > 0);
        System.out.println("     " + D.lastAlert.text.replace('\n', '|'));
        D.current = menu;
        D.lastAlert = null;
        tez("Internet");
        web()._key(Canvas.KEY_POUND);
        waitFor("brauzerda ham sabab ko'rinadi", () -> D.lastAlert != null && D.lastAlert.text.indexOf("Ulanib bo'lmadi") >= 0);
        ((Displayable) web()).fire("Pult");
        // serverda brauzer yo'q (eski server)
        java.util.Vector all = (java.util.Vector) get(app, "commands");
        java.util.Vector old = new java.util.Vector();
        for (int i = 0; i < all.size(); i++) if (!((String[]) all.elementAt(i))[0].equals("brauzer")) old.addElement(all.elementAt(i));
        setField("commands", old);
        D.lastAlert = null;
        tez("Internet");
        waitFor("eski server -> yangilash kerakligi aytiladi", () -> D.lastAlert != null && D.lastAlert.text.indexOf("yangilang") > 0);
        setField("commands", all);
        Connector.netDown = false;
        D.current = menu;
    }

    /** Haqiqiy C2-01 dagi holat (2026-12-24): bog'langan telefonlar Java ga berilmaydi, Redmi esa yashirin. */
    static void korinmaydi(String port) throws Exception {
        System.out.println("-- Nokia bog'langan Redmi ni ko'rsatmaydi");
        BtBridgeSim sim = new BtBridgeSim("http://127.0.0.1:" + port);
        Connector.btPort = sim.port();
        Connector.netDown = true;
        DiscoveryAgent.blind = true;
        DiscoveryAgent.hidden = true;
        setField("btAddr", "");
        setField("btName", "");
        D.current = menu;
        Form s = openSettings();
        mode(s).setSelectedIndex(AVTO, true);
        D.lastAlert = null;
        s.fire("Saqlash");
        waitFor("yashirin Redmi -> nima qilish aytiladi", () -> D.lastAlert != null
                && D.lastAlert.text.indexOf("Ko'rinadigan qilish") > 0 && D.lastAlert.text.indexOf("Manzilni yozish") > 0);
        D.current = menu;
        openSettings().fire("Bluetooth qurilma");
        waitFor("bo'sh ro'yxatda ikkita yo'l", () -> "Bluetooth qurilmalar".equals(title(D.current)) && ((List) D.current).size() == 2);
        final List bl = (List) D.current;
        D.lastAlert = null;
        bl.select(indexOf(bl, "+ Qidirish"));
        waitFor("topilmadi -> ko'rsatma", () -> D.lastAlert != null && D.lastAlert.text.startsWith("Redmi ko'rinmadi") && bl.size() == 2);
        DiscoveryAgent.inquiryCode = 7;
        D.lastAlert = null;
        bl.select(indexOf(bl, "+ Qidirish"));
        waitFor("Nokia qidira olmasa sababi aytiladi", () -> D.lastAlert != null && D.lastAlert.text.indexOf("o'chirib yoqing") > 0);
        DiscoveryAgent.inquiryCode = 0;

        D.current = bl;
        bl.select(indexOf(bl, "+ Manzilni yozish"));
        waitFor("manzil oynasi", () -> D.current instanceof TextBox && "Redmi Bluetooth manzili".equals(title(D.current)));
        TextBox tb = (TextBox) D.current;
        tb.setString("00:11:22:33:44");
        D.lastAlert = null;
        tb.fire("Saqlash");
        waitFor("noto'g'ri manzil", () -> D.lastAlert != null && D.lastAlert.text.indexOf("12 ta belgi") > 0);
        D.current = tb;
        tb.setString("00:11:22:33:44:55");
        tb.fire("Saqlash");
        waitFor("manzil bilan qidiruvsiz ulandi", () -> D.current == menu && menu.getTitle().equals("NokiaPult [BT]")
                && "001122334455".equals(get(app, "btAddr")) && btCount(sim, "/api/list") == 1);

        setField("btAddr", "");
        DiscoveryAgent.hidden = false;
        D.current = menu;
        s = openSettings();
        s.fire("Saqlash");
        waitFor("Redmi ko'rinadigan bo'lsa Saqlash ning o'zi topadi", () -> D.current == menu && "Redmi Note".equals(get(app, "btName"))
                && "001122334455".equals(get(app, "btAddr")) && btCount(sim, "/api/list") == 2);
        DiscoveryAgent.blind = false;
        sim.stop();
        ((uz.pult.BtApi) get(app, "bt")).close();
    }

    static void check1(String what, boolean ok) { if (!ok) throw new AssertionError(what); }

    static int httpFrom(int start) {
        int n = 0;
        for (int i = start; i < Connector.log.size(); i++) if (Connector.log.elementAt(i).toString().startsWith("http")) n++;
        return n;
    }

    /** v2.0 sozlamalari: tanlangan yo'l saqlanadi, ikkinchisi zaxira bo'ladi. */
    static void eskiSozlama(String pin) throws Exception {
        System.out.println("-- Eski versiyadan yangilanish");
        int[] modes = {0, 1, 2};
        int[] want = {3, 3, 2};
        for (int i = 0; i < modes.length; i++) {
            java.io.ByteArrayOutputStream b = new java.io.ByteArrayOutputStream();
            java.io.DataOutputStream o = new java.io.DataOutputStream(b);
            o.writeUTF("http://a.uz");
            o.writeUTF(pin);
            o.writeInt(modes[i]);
            o.writeUTF("001122334455");
            o.writeUTF("Redmi Note");
            o.writeUTF("+998901234567");
            javax.microedition.rms.RecordStore.openRecordStore("pult", true).setRecord(1, b.toByteArray(), 0, b.size());
            app = new PultMIDlet();
            Connector.netDown = true;
            app._start();
            check("eski rejim " + modes[i] + " -> " + get(app, "mode") + ", yo'l " + get(app, "link"),
                    get(app, "mode").equals(Integer.valueOf(want[i])) && (modes[i] == 2 || get(app, "link").equals(Integer.valueOf(modes[i])))
                    && "001122334455".equals(get(app, "btAddr")) && "+998901234567".equals(get(app, "smsNumber")));
        }
    }

    static void musiqa() throws Exception {
        System.out.println("-- Musiqa pulti");
        tez("Musiqa");
        waitFor("qo'shiq nomi", () -> D.current instanceof Canvas && "Musiqa pulti".equals(title(D.current))
                && ((String[]) get(get(app, "musicCanvas"), "info"))[2].equals("Qo'shiq (info)"));
        Canvas c = (Canvas) D.current;
        int[] keys = {Canvas.KEY_NUM5, Canvas.KEY_NUM6, -3, -1, Canvas.KEY_NUM8};
        String[] ops = {"toggle", "next", "prev", "up", "down"};
        for (int i = 0; i < keys.length; i++) {
            c._key(keys[i]);
            final String op = ops[i];
            waitFor("musiqa: " + op, () -> ((String[]) get(get(app, "musicCanvas"), "info"))[2].equals("Qo'shiq (" + op + ")"));
            c._paint();
        }
        c.fire("Pult");
        waitFor("-> menyu", () -> D.current == menu);
    }

    static void kamera() throws Exception {
        System.out.println("-- Kamera va aqlli buyruq");
        List g = group("Kamera va joy");
        g.select(0);
        waitFor("kamera tanlovi", () -> D.current instanceof List && "Kamera".equals(title(D.current)));
        ((List) D.current).select(1);
        waitFor("rasm ko'rindi", () -> D.current instanceof Canvas && "Kamera".equals(title(D.current)));
        int n = hits("kamera");
        ((Displayable) D.current).fire("Yangilash");
        waitFor("qayta rasm", () -> hits("kamera") == n + 1 && D.current instanceof Canvas && lastArg("kamera").equals("old"));
        ((Displayable) D.current).fire("Pult");
        waitFor("-> guruh", () -> D.current == g);
        D.current = menu;
        tez("Aqlli");
        waitFor("aqlli buyruq tanlovi", () -> D.current instanceof List && "Aqlli buyruq".equals(title(D.current)));
        ((List) D.current).select(0);
        waitFor("aqlli natija", () -> "Aqlli buyruq".equals(title(D.current)) && resultText().equals("+ Fonar yoq: Fonar yoqildi"));
        back();
        waitFor("-> menyu", () -> D.current == menu);
    }

    public static void main(String[] a) {
        try {
            sinov(a);
        } catch (Throwable e) {
            e.printStackTrace(System.out);
            System.exit(1); // ilovaning fon oqimlari testni osiltirib qo'ymasin
        }
    }

    static void sinov(String[] a) throws Exception {
        final String port = a[0];
        final String pin = a[1];
        final String expectSms1 = a[2];
        final String base = "127.0.0.1:" + port + "/";

        System.out.println("-- Kirish ekrani va sozlash");
        MIDlet.url = "standart.example.uz";
        PultMIDlet m = new PultMIDlet();
        app = m;
        m._start();
        check("avval kirish ekrani (Canvas)", D.current instanceof Canvas);
        ((Canvas) D.current)._paint();
        check("kirish ekrani chizildi (logo res/logo.png)", true);
        waitFor("keyin Sozlamalar", () -> "Sozlamalar".equals(title(D.current)));
        Form s = (Form) D.current;
        check("JAR dagi standart manzil oldindan yozilgan", "standart.example.uz".equals(url(s).getString()));
        url(s).setString("");
        check("4 ta rejim, boshida Avto", mode(s).size() == 4 && mode(s).getSelectedIndex() == AVTO);
        mode(s).setSelectedIndex(NET, true);

        D.lastAlert = null;
        pinF(s).setString(pin);
        s.fire("Saqlash");
        waitFor("bo'sh manzil -> xato", () -> D.lastAlert != null && D.lastAlert.text.startsWith("Server manzilini"));

        url(s).setString(base);
        pinF(s).setString("0000");
        D.lastAlert = null;
        s.fire("Saqlash");
        waitFor("noto'g'ri PIN -> xato", () -> D.lastAlert != null && D.lastAlert.text.indexOf("PIN") >= 0);

        D.current = s;
        pinF(s).setString(pin);
        D.lastAlert = null;
        s.fire("Tekshirish");
        waitFor("ping -> 'Ulanish bor'", () -> D.lastAlert != null && D.lastAlert.text.startsWith("Ulanish bor"));
        waitFor("bosh menyu yuklandi", () -> D.current instanceof List
                && title(D.current).startsWith("NokiaPult [NET]") && ((List) D.current).size() >= 5);
        menu = (List) D.current;
        System.out.println("     menyu: " + menu.items);
        String[] top = {"Internet", "Xabarlar", "Jonli pult", "AI suhbat", "Aqlli buyruq", "Musiqa pulti", "Kuzatuv: o'chiq"};
        for (int i = 0; i < top.length; i++) {
            check("tezkor: " + top[i], menu.items.elementAt(i).toString().endsWith(" " + top[i]));
        }
        check("ichki guruh (~) ko'rinmaydi", !menu.items.contains("~"));
        check("guruhlar: Sinov, Ekran, AI, Xabarlar", menu.items.contains("Sinov") && menu.items.contains("Ekran")
                && menu.items.contains("AI yordamchi") && menu.items.contains("Xabarlar"));
        check("har bir menyu elementida ikonka", !menu.icons.contains("-"));

        System.out.println("-- Guruh, variantlar, oxirgi argument");
        List g = group("Sinov");
        check("guruh buyruqlari: " + g.items, g.size() == 5 && "Echo ...".equals(g.items.elementAt(1)));
        g.select(indexOf(g, "Salom"));
        waitFor("'Salom' natijasi", () -> "Salom".equals(title(D.current)) && resultText().indexOf("salom dunyo") >= 0);
        Form res = (Form) D.current;
        ((StringItem) res.items.elementAt(0)).setText("");
        res.fire("Qayta");
        waitFor("'Qayta'", () -> D.current == res && resultText().indexOf("salom dunyo") >= 0);
        back();
        waitFor("Orqaga -> guruh", () -> D.current == g);

        g.select(indexOf(g, "Echo"));
        waitFor("variantlar ro'yxati", () -> D.current instanceof List && "Echo".equals(title(D.current)));
        final List vl = (List) D.current;
        check("variantlar + Boshqa: " + vl.items, vl.size() == 3 && vl.items.elementAt(2).toString().indexOf("Boshqa") > 0);
        vl.select(1);
        waitFor("variant tanlandi -> natija", () -> "Echo".equals(title(D.current)) && resultText().indexOf("Tanlangan 2") >= 0);
        back();
        g.select(indexOf(g, "Echo"));
        waitFor("variantlar yana", () -> D.current == vl);
        vl.select(2);
        waitFor("Boshqa -> matn oynasi (oxirgi qiymat bilan)", () -> D.current instanceof TextBox
                && "Tanlangan 2".equals(((TextBox) D.current).getString()));
        TextBox tb = (TextBox) D.current;
        tb.setString("Salom o'rtoq + 5");
        tb.fire("Yuborish");
        waitFor("o'z matni bilan natija", () -> "Echo".equals(title(D.current))
                && resultText().indexOf("Salom o\u2019rtoq + 5") >= 0);
        back();

        g.select(indexOf(g, "Matn"));
        waitFor("variantsiz -> matn oynasi bo'sh", () -> D.current instanceof TextBox && "".equals(((TextBox) D.current).getString()));
        TextBox mt = (TextBox) D.current;
        mt.setString("a\u0001b");
        D.lastAlert = null;
        mt.fire("Yuborish");
        waitFor("boshqaruv belgisi -> xato", () -> D.lastAlert != null && D.lastAlert.text.indexOf("300") >= 0);
        mt.setString("a;b");
        mt.fire("Yuborish");
        waitFor("server shell buyrug'ida ';' ni rad etadi", () -> "Matn".equals(title(D.current))
                && resultText().startsWith("XATO: argumentda"));
        back();
        g.select(indexOf(g, "Matn"));
        waitFor("oxirgi matn eslab qolindi", () -> D.current instanceof TextBox && "a;b".equals(((TextBox) D.current).getString()));
        back();

        g.select(indexOf(g, "Kod3"));
        waitFor("chiqish kodi 3", () -> "Kod3".equals(title(D.current)) && resultText().startsWith("kod=3"));
        back();
        g.select(indexOf(g, "Sekin"));
        waitFor("kutish oynasi", () -> "Kuting...".equals(title(D.current)));
        ((Form) D.current).fire("Bekor");
        waitFor("Bekor -> guruh", () -> D.current == g);
        Thread.sleep(2500);
        check("bekor qilingan javob e'tiborsiz", D.current == g);
        back();
        waitFor("guruhdan Orqaga -> menyu", () -> D.current == menu);

        menu.fire("Qo'lda buyruq");
        waitFor("qo'lda buyruq", () -> D.current instanceof TextBox && "Buyruq [argument]".equals(title(D.current)));
        TextBox mb = (TextBox) D.current;
        mb.setString("echo Qo'lda 7");
        mb.fire("Yuborish");
        waitFor("qo'lda natija", () -> "echo".equals(title(D.current)) && resultText().indexOf("Qo\u2019lda 7") >= 0);
        back();
        waitFor("qo'lda -> menyu", () -> D.current == menu);

        System.out.println("-- Ekran rejimi");
        List ge = group("Ekran");
        ge.select(indexOf(ge, "Ekranni o'qish"));
        waitFor("ekran ro'yxati", () -> D.current instanceof List && "Ekran: Test".equals(title(D.current))
                && ((List) D.current).size() == 2);
        final List scr = (List) D.current;
        scr.select(1);
        waitFor("bosildi -> yangi ekran", () -> D.current == scr && "Ekran: Keyingi".equals(scr.getTitle())
                && "Yangi element (arg=2)".equals(scr.items.elementAt(0)));
        scr.fire("Surish pastga");
        waitFor("surish", () -> "Surildi past".equals(scr.items.elementAt(0)));
        scr.fire("Matn yozish");
        waitFor("yozish oynasi", () -> D.current instanceof TextBox && "Matn yozish".equals(title(D.current)));
        TextBox tbx = (TextBox) D.current;
        tbx.setString("Salom 1");
        tbx.fire("Yuborish");
        waitFor("yozildi", () -> D.current == scr && "Yozildi Salom 1".equals(scr.items.elementAt(0)));
        scr.fire("Orqaga (telefon)");
        waitFor("orqaga -> 3 element", () -> "Ekran: Bosh".equals(scr.getTitle()) && scr.size() == 3);
        D.lastAlert = null;
        scr.fire("Bosh ekran");
        waitFor("elementsiz ekran -> ma'lumot", () -> D.lastAlert != null && D.lastAlert.text.indexOf("Launcher") >= 0);

        System.out.println("-- Ekran rasmi");
        scr.fire("Ekran rasmi");
        waitFor("rasm oynasi (JPEG)", () -> D.current instanceof Canvas && "Ekran rasmi".equals(title(D.current)));
        Canvas ic = (Canvas) D.current;
        ic._paint();
        ic.fire("Yangilash");
        waitFor("rasm yangilandi", () -> D.current == ic);
        ic.fire("Ekran ro'yxati");
        waitFor("rasmdan ekran ro'yxatiga", () -> D.current instanceof List && "Ekran: Test".equals(title(D.current)));
        ((List) D.current).fire("Pult");
        waitFor("Pult -> menyu", () -> D.current == menu);

        jonli(pin);
        musiqa();
        kamera();
        System.out.println("-- AI suhbati");
        menu.select(indexOf(menu, "\u25b6 AI suhbat"));
        waitFor("AI oynasi", () -> D.current instanceof Form && "AI suhbat".equals(title(D.current)));
        final Form ai = (Form) D.current;
        ai.fire("Savol");
        waitFor("savol oynasi", () -> D.current instanceof TextBox && "AI ga savol".equals(title(D.current)));
        ((TextBox) D.current).setString("Toshkentda havo qanday");
        ((TextBox) D.current).fire("Yuborish");
        waitFor("AI javobi suhbatda", () -> D.current == ai && ai.size() == 3
                && "Javob: Toshkentda havo qanday".equals(((StringItem) ai.items.elementAt(2)).getText())
                && "AI:".equals(((StringItem) ai.items.elementAt(2)).label)
                && "Siz:".equals(((StringItem) ai.items.elementAt(1)).label));
        check("oxirgi javobga fokus", D.currentItem == ai.items.elementAt(2));
        for (int i = 0; i < 8; i++) {
            ai.fire("Savol");
            ((TextBox) D.current).setString("Savol " + i);
            ((TextBox) D.current).fire("Yuborish");
            final int k = i;
            waitFor("savol " + i, () -> D.current == ai
                    && ("Javob: Savol " + k).equals(((StringItem) ai.items.elementAt(ai.size() - 1)).getText()));
        }
        check("suhbat 12 qator bilan cheklangan (xotira): " + ai.size(), ai.size() == 13);
        ai.fire("Yangi suhbat");
        waitFor("yangi suhbat", () -> D.current == ai
                && "Yangi suhbat boshlandi.".equals(((StringItem) ai.items.elementAt(ai.size() - 1)).getText()));
        ai.fire("Pult");
        waitFor("AI -> menyu", () -> D.current == menu);

        System.out.println("-- Xabarlar");
        tez("Xabarlar");
        waitFor("xabarlar ro'yxati", () -> D.current instanceof List && "Xabarlar (2):".equals(title(D.current))
                && ((List) D.current).size() == 2);
        final List nl = (List) D.current;
        check("xabar matni: " + nl.items.elementAt(0), nl.items.elementAt(0).toString().startsWith("[Telegram] Ali: salom"));
        nl.select(0);
        waitFor("xabar menyusi", () -> D.current instanceof List && "Xabar 1".equals(title(D.current)));
        final List nm = (List) D.current;
        check("xabar amallari: " + nm.items, nm.size() == 4);
        nm.select(indexOf(nm, "To'liq"));
        waitFor("to'liq matn", () -> "Xabar".equals(title(D.current)) && resultText().startsWith("[Telegram] Ali (21:40)\nUzun xabar")
                && resultText().endsWith("1-raqam"));
        back();
        waitFor("-> xabar menyusi", () -> D.current == nm);
        nm.select(indexOf(nm, "AI javob"));
        waitFor("AI takliflari", () -> D.current instanceof List && "AI taklifi".equals(title(D.current)) && ((List) D.current).size() == 3);
        ((List) D.current).select(1);
        waitFor("taklif javob oynasiga tushdi", () -> D.current instanceof TextBox && "Yo'q, bandman".equals(((TextBox) D.current).getString()));
        back();
        waitFor("-> xabar menyusi yana", () -> D.current == nm);
        nm.select(indexOf(nm, "Javob yozish"));
        waitFor("javob oynasi", () -> D.current instanceof TextBox && "Javob".equals(title(D.current)));
        ((TextBox) D.current).setString("Hozir kelaman");
        ((TextBox) D.current).fire("Yuborish");
        waitFor("javob yuborildi (raqam + matn)", () -> "Javob".equals(title(D.current))
                && resultText().indexOf("Javob yuborildi: 1 Hozir kelaman") >= 0);
        back();
        waitFor("natijadan -> xabarlar", () -> D.current == nl);
        nl.select(0);
        waitFor("xabar menyusi 2", () -> D.current == nm);
        nm.select(indexOf(nm, "Redmi da"));
        waitFor("Redmi da ochildi -> ekran rejimi", () -> D.current instanceof List && "Ekran: Telegram".equals(title(D.current))
                && ((List) D.current).size() == 2);
        ((List) D.current).fire("Pult");
        waitFor("-> menyu", () -> D.current == menu);

        System.out.println("-- Kuzatuv");
        set(PultMIDlet.class, "watchMs", 500);
        int sounds = javax.microedition.lcdui.AlertType.sounds;
        menu.select(indexOf(menu, "\u25b6 Kuzatuv"));
        waitFor("kuzatuv yoqildi", () -> menu.items.elementAt(6).toString().endsWith("Kuzatuv: yoqilgan"));
        waitFor("yangi xabar Nokia da", () -> D.lastAlert != null && D.lastAlert.title.startsWith("Redmi: yangi xabar")
                && "[Telegram] Ali: yangi xabar".equals(D.lastAlert.text));
        check("bir marta tebrandi va ovoz chiqdi", D.vibrations == 1 && javax.microedition.lcdui.AlertType.sounds == sounds + 1);
        check("birinchi so'rov bo'sh belgi bilan", hits("kuzat") >= 2 && nth("kuzat", 0).indexOf("&a=&") > 0
                && nth("kuzat", 1).indexOf("&a=5.0&") > 0);
        Thread.sleep(1500);
        check("takror signal yo'q", D.vibrations == 1);
        D.current = menu;

        System.out.println("-- Bluetooth rejimi");
        BtBridgeSim sim = new BtBridgeSim("http://127.0.0.1:" + port);
        Connector.btPort = sim.port();
        s = openSettings();
        final Form sf = s;
        s.fire("Bluetooth qurilma");
        waitFor("juftlangan qurilmalar", () -> D.current instanceof List
                && "Bluetooth qurilmalar".equals(title(D.current)) && ((List) D.current).size() == 3);
        final List bl = (List) D.current;
        bl.fire("Qidirish");
        waitFor("qidiruvdan keyin 2 ta", () -> D.current == bl && bl.size() == 4);
        bl.select(indexOf(bl, "Redmi Note"));
        waitFor("tanlandi, o'zi saqlab ulandi, rejim Avto", () -> D.current == menu && mode(sf).getSelectedIndex() == AVTO
                && "Redmi Note".equals(bt(sf).getText()) && menu.getTitle().equals("NokiaPult [BT]"));
        openSettings();
        mode(sf).setSelectedIndex(BT, true);
        D.lastAlert = null;
        sf.fire("Tekshirish");
        waitFor("BT ping", () -> D.lastAlert != null && D.lastAlert.text.startsWith("Ulanish bor (Bluetooth)"));
        waitFor("BT orqali menyu", () -> D.current == menu && menu.getTitle().indexOf("[BT]") > 0);
        List gb = group("Sinov");
        gb.select(indexOf(gb, "Salom"));
        waitFor("BT orqali natija", () -> "Salom".equals(title(D.current)) && resultText().indexOf("salom dunyo") >= 0);
        back();
        check("ko'prik so'rovlari: " + sim.seen.size(), sim.seen.contains("GET /api/ping") && sim.seen.contains("GET /api/nonce"));
        check("xizmat qidiruvi keshlandi (" + DiscoveryAgent.searches + ")", DiscoveryAgent.searches == 1);
        D.current = menu;
        tez("Jonli");
        waitFor("BT orqali jonli pult", () -> D.current instanceof Canvas && live("busy").equals("false") && live("message").equals("")
                && btCount(sim, "c=jonli") >= 1);
        ((Canvas) D.current)._key(Canvas.KEY_NUM8);
        waitFor("BT orqali varaqlash", () -> btCount(sim, "a=swipe%201%20") == 1 && live("busy").equals("false"));
        ((Displayable) D.current).fire("Pult");
        check("PIN BT da ham ochiq ketmadi", btCount(sim, pin) == 0);
        D.current = gb;
        sim.stop();
        Connector.btPort = -1;
        D.lastAlert = null;
        gb.select(indexOf(gb, "Salom"));
        waitFor("ko'prik o'chiq -> xato", () -> D.lastAlert != null && D.lastAlert.text.startsWith("Ulanib")
                && D.lastAlert.text.indexOf("PultKoprik") > 0);

        avto(port, pin);

        System.out.println("-- SMS rejimi");
        D.current = menu;
        s = openSettings();
        mode(s).setSelectedIndex(SMS, true);
        smsF(s).setString("998");
        D.lastAlert = null;
        s.fire("Saqlash");
        waitFor("noto'g'ri raqam", () -> D.lastAlert != null && D.lastAlert.text.startsWith("Telefon raqamini"));
        smsF(s).setString("+998901234567");
        s.fire("Saqlash");
        waitFor("SMS menyu keshdan", () -> D.current == menu && menu.getTitle().indexOf("[SMS]") > 0 && menu.size() >= 5);
        List gs = group("Sinov");
        gs.select(indexOf(gs, "Salom"));
        waitFor("SMS #1", () -> "Salom".equals(title(D.current)) && resultText().indexOf("SMS yuborildi (#1)") >= 0);
        check("SMS matni Python bilan mos", ("sms://+998901234567|" + expectSms1).equals(Connector.smsSent.elementAt(0)));
        back();
        gs.select(indexOf(gs, "Matn"));
        waitFor("SMS matn oynasi", () -> D.current instanceof TextBox);
        ((TextBox) D.current).setString("Привет");
        D.lastAlert = null;
        ((TextBox) D.current).fire("Yuborish");
        waitFor("SMS da kirill rad etiladi (qat'iy qoida)", () -> D.lastAlert != null && D.lastAlert.text.startsWith("SMS da faqat"));
        ((TextBox) D.current).setString("Salom o'rtoq");
        ((TextBox) D.current).fire("Yuborish");
        waitFor("SMS #2", () -> resultText().indexOf("(#2)") >= 0);
        check("arg oxirida", ((String) Connector.smsSent.elementAt(1)).endsWith(" Salom o'rtoq"));
        back();
        D.current = menu;
        D.lastAlert = null;
        tez("AI suhbat");
        waitFor("SMS da AI oynasi yo'q", () -> D.lastAlert != null && D.lastAlert.text.startsWith("Bu oyna faqat"));
        D.current = menu;
        D.lastAlert = null;
        menu.fire("Yangilash");
        waitFor("SMS da ro'yxat yangilanmaydi", () -> D.lastAlert != null && D.lastAlert.text.startsWith("SMS rejimida"));

        PultMIDlet m2 = new PultMIDlet();
        D.current = null;
        m2._start();
        waitFor("qayta ochildi: menyu keshdan, SMS", () -> D.current instanceof List
                && title(D.current).indexOf("[SMS]") > 0);
        menu = (List) D.current;
        List g2 = group("Sinov");
        g2.select(indexOf(g2, "Matn"));
        waitFor("oxirgi argument RMS dan tiklandi", () -> D.current instanceof TextBox
                && "Salom o'rtoq".equals(((TextBox) D.current).getString()));
        back();
        g2.select(indexOf(g2, "Salom"));
        waitFor("hisoblagich davom etdi #3", () -> D.current instanceof Form && resultText().indexOf("(#3)") >= 0);
        back();
        back();
        menu.fire("Chiqish");
        eskiSozlama(pin);
        check("Chiqish", MIDlet.destroyed);

        for (int i = 0; i < Connector.log.size(); i++) {
            String u = (String) Connector.log.elementAt(i);
            if (u.indexOf(pin) >= 0) throw new AssertionError("PIN ochiq ketdi: " + u);
        }
        check("PIN hech bir URL/SMS da ochiq yuborilmadi (" + Connector.log.size() + " ulanish)", true);
        System.out.println("HAMMASI O'TDI: " + step + " qadam");
        System.exit(0);
    }
}
