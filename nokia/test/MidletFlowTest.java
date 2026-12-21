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

    public static void main(String[] a) throws Exception {
        final String port = a[0];
        final String pin = a[1];
        final String expectSms1 = a[2];
        final String base = "127.0.0.1:" + port + "/";

        System.out.println("-- Kirish ekrani va sozlash");
        MIDlet.url = "standart.example.uz";
        PultMIDlet m = new PultMIDlet();
        m._start();
        check("avval kirish ekrani (Canvas)", D.current instanceof Canvas);
        ((Canvas) D.current)._paint();
        check("kirish ekrani chizildi (logo res/logo.png)", true);
        waitFor("keyin Sozlamalar", () -> "Sozlamalar".equals(title(D.current)));
        Form s = (Form) D.current;
        check("JAR dagi standart manzil oldindan yozilgan", "standart.example.uz".equals(url(s).getString()));
        url(s).setString("");
        check("3 ta rejim", mode(s).size() == 3 && mode(s).getSelectedIndex() == 0);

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
        check("tezkor oynalar tepada", menu.items.elementAt(0).toString().indexOf("Xabarlar") > 0
                && menu.items.elementAt(1).toString().indexOf("AI suhbat") > 0
                && menu.items.elementAt(2).toString().indexOf("Redmi ekrani") > 0
                && menu.items.elementAt(3).toString().indexOf("Ekran rasmi") > 0);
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
        menu.select(2);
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

        System.out.println("-- AI suhbati");
        menu.select(1);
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
        menu.select(0);
        waitFor("xabarlar ro'yxati", () -> D.current instanceof List && "Xabarlar (2):".equals(title(D.current))
                && ((List) D.current).size() == 2);
        final List nl = (List) D.current;
        check("xabar matni: " + nl.items.elementAt(0), nl.items.elementAt(0).toString().startsWith("[Telegram] Ali: salom"));
        nl.select(0);
        waitFor("xabar menyusi", () -> D.current instanceof List && "Xabar 1".equals(title(D.current)));
        final List nm = (List) D.current;
        nm.select(0);
        waitFor("javob oynasi", () -> D.current instanceof TextBox && "Javob".equals(title(D.current)));
        ((TextBox) D.current).setString("Hozir kelaman");
        ((TextBox) D.current).fire("Yuborish");
        waitFor("javob yuborildi (raqam + matn)", () -> "Javob".equals(title(D.current))
                && resultText().indexOf("Javob yuborildi: 1 Hozir kelaman") >= 0);
        back();
        waitFor("natijadan -> xabarlar", () -> D.current == nl);
        nl.select(0);
        waitFor("xabar menyusi 2", () -> D.current == nm);
        nm.select(1);
        waitFor("Redmi da ochildi -> ekran rejimi", () -> D.current instanceof List && "Ekran: Telegram".equals(title(D.current))
                && ((List) D.current).size() == 2);
        ((List) D.current).fire("Pult");
        waitFor("-> menyu", () -> D.current == menu);

        System.out.println("-- Bluetooth rejimi");
        BtBridgeSim sim = new BtBridgeSim("http://127.0.0.1:" + port);
        Connector.btPort = sim.port();
        s = openSettings();
        final Form sf = s;
        s.fire("Bluetooth qurilma");
        waitFor("juftlangan qurilmalar", () -> D.current instanceof List
                && "Bluetooth qurilmalar".equals(title(D.current)) && ((List) D.current).size() == 1);
        final List bl = (List) D.current;
        bl.fire("Qidirish");
        waitFor("qidiruvdan keyin 2 ta", () -> D.current == bl && bl.size() == 2);
        bl.select(indexOf(bl, "Redmi Note"));
        waitFor("tanlandi, rejim BT", () -> D.current == sf && mode(sf).getSelectedIndex() == 1
                && "Redmi Note".equals(bt(sf).getText()));
        D.lastAlert = null;
        sf.fire("Tekshirish");
        waitFor("BT ping", () -> D.lastAlert != null && D.lastAlert.text.startsWith("Ulanish bor"));
        waitFor("BT orqali menyu", () -> D.current == menu && menu.getTitle().indexOf("[BT]") > 0);
        List gb = group("Sinov");
        gb.select(indexOf(gb, "Salom"));
        waitFor("BT orqali natija", () -> "Salom".equals(title(D.current)) && resultText().indexOf("salom dunyo") >= 0);
        back();
        check("ko'prik so'rovlari: " + sim.seen.size(), sim.seen.contains("GET /api/ping") && sim.seen.contains("GET /api/nonce"));
        check("xizmat qidiruvi keshlandi (" + DiscoveryAgent.searches + ")", DiscoveryAgent.searches == 1);
        sim.stop();
        Connector.btPort = -1;
        D.lastAlert = null;
        gb.select(indexOf(gb, "Salom"));
        waitFor("ko'prik o'chiq -> xato", () -> D.lastAlert != null && D.lastAlert.text.startsWith("Ulanib")
                && D.lastAlert.text.indexOf("PultKoprik") > 0);

        System.out.println("-- SMS rejimi");
        D.current = menu;
        s = openSettings();
        mode(s).setSelectedIndex(2, true);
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
        menu.select(1);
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
