import javax.bluetooth.DiscoveryAgent;
import javax.microedition.io.Connector;
import javax.microedition.lcdui.ChoiceGroup;
import javax.microedition.lcdui.Display;
import javax.microedition.lcdui.Displayable;
import javax.microedition.lcdui.Form;
import javax.microedition.lcdui.List;
import javax.microedition.lcdui.StringItem;
import javax.microedition.lcdui.TextBox;
import javax.microedition.lcdui.TextField;
import javax.microedition.midlet.MIDlet;

import uz.pult.PultMIDlet;

/**
 * PultMIDlet ning haqiqiy kodini soxta lcdui/io/rms/bluetooth/sms ustida, haqiqiy pult.py serverga qarshi
 * boshdan-oxir sinaydi: Internet, Bluetooth (ko'prik simulyatori orqali) va SMS rejimlari.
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

    static Form openSettings(List l) throws Exception {
        l.fire("Sozlamalar");
        waitFor("Sozlamalar ochildi", () -> "Sozlamalar".equals(title(D.current)));
        return (Form) D.current;
    }

    public static void main(String[] a) throws Exception {
        final String port = a[0];
        final String pin = a[1];
        final String expectSms1 = a[2];
        final String base = "127.0.0.1:" + port + "/";

        System.out.println("-- Internet rejimi");
        PultMIDlet m = new PultMIDlet();
        m._start();
        waitFor("birinchi ishga tushishda Sozlamalar", () -> "Sozlamalar".equals(title(D.current)));
        Form s = (Form) D.current;
        check("3 ta rejim: " + mode(s).items, mode(s).size() == 3 && mode(s).getSelectedIndex() == 0);

        D.lastAlert = null;
        pinF(s).setString(pin);
        s.fire("Saqlash");
        waitFor("bo'sh manzil -> xato", () -> D.lastAlert != null && D.lastAlert.text.startsWith("Server manzilini"));

        url(s).setString(base);
        pinF(s).setString("0000");
        D.lastAlert = null;
        s.fire("Saqlash");
        waitFor("noto'g'ri PIN -> xato alert", () -> D.lastAlert != null && D.lastAlert.text.indexOf("PIN") >= 0);

        D.current = s;
        pinF(s).setString(pin);
        D.lastAlert = null;
        s.fire("Tekshirish");
        waitFor("ping -> 'Ulanish bor'", () -> D.lastAlert != null && D.lastAlert.text.startsWith("Ulanish bor"));
        waitFor("ping dan keyin ro'yxat yuklandi", () -> D.current instanceof List && ((List) D.current).size() >= 3);
        final List list = (List) D.current;
        check("sarlavhada [NET]: " + list.getTitle(), list.getTitle().indexOf("[NET]") > 0);

        list.select(indexOf(list, "Salom"));
        waitFor("'Salom' natijasi", () -> "Salom".equals(title(D.current)) && resultText().indexOf("salom dunyo") >= 0);
        Form res = (Form) D.current;
        ((StringItem) res.items.elementAt(0)).setText("");
        res.fire("Qayta");
        waitFor("'Qayta' yana bajardi", () -> D.current == res && resultText().indexOf("salom dunyo") >= 0);
        res.fire("Orqaga");

        list.select(indexOf(list, "Echo"));
        waitFor("argument oynasi", () -> D.current instanceof TextBox);
        TextBox tb = (TextBox) D.current;
        tb.setString("a;b");
        D.lastAlert = null;
        tb.fire("Yuborish");
        waitFor("taqiqlangan belgi -> xato", () -> D.lastAlert != null && D.lastAlert.text.startsWith("Faqat lotin"));
        tb.setString("Salom o'rtoq + 5");
        tb.fire("Yuborish");
        waitFor("argumentli natija", () -> "Echo".equals(title(D.current))
                && resultText().indexOf("Salom o’rtoq + 5") >= 0);
        ((Form) D.current).fire("Orqaga");

        list.select(indexOf(list, "Kod3"));
        waitFor("chiqish kodi 3", () -> "Kod3".equals(title(D.current)) && resultText().startsWith("kod=3"));
        ((Form) D.current).fire("Orqaga");

        list.select(indexOf(list, "Sekin"));
        waitFor("kutish oynasi", () -> "Kuting...".equals(title(D.current)));
        ((Form) D.current).fire("Bekor");
        waitFor("Bekor -> ro'yxat", () -> D.current == list);
        Thread.sleep(2500);
        check("bekor qilingan javob e'tiborsiz qoldi", D.current == list);

        // qo'lda buyruq
        list.fire("Qo'lda buyruq");
        waitFor("qo'lda buyruq oynasi", () -> D.current instanceof TextBox && "Buyruq [argument]".equals(title(D.current)));
        TextBox mb = (TextBox) D.current;
        mb.setString("echo Qo'lda 7");
        mb.fire("Yuborish");
        waitFor("qo'lda buyruq natijasi", () -> "echo".equals(title(D.current)) && resultText().indexOf("Qo’lda 7") >= 0);
        ((Form) D.current).fire("Orqaga");

        System.out.println("-- Ekran (Redmi) rejimi");
        list.fire("Ekran (Redmi)");
        waitFor("ekran ro'yxati", () -> D.current instanceof List && "Ekran: Test".equals(title(D.current))
                && ((List) D.current).size() == 2);
        final List scr = (List) D.current;
        check("elementlar: " + scr.items, "Salom *".equals(scr.items.elementAt(0)) && "Dunyo".equals(scr.items.elementAt(1)));
        scr.select(1);
        waitFor("2-element bosildi -> yangi ekran", () -> D.current == scr && "Ekran: Keyingi".equals(scr.getTitle())
                && scr.size() == 1 && "Yangi element (arg=2)".equals(scr.items.elementAt(0)));
        scr.fire("Surish pastga");
        waitFor("surish pastga", () -> "Ekran: Surish".equals(scr.getTitle()) && "Surildi past".equals(scr.items.elementAt(0)));
        scr.fire("Matn yozish");
        waitFor("yozish oynasi", () -> D.current instanceof TextBox && "Matn yozish".equals(title(D.current)));
        TextBox tbx = (TextBox) D.current;
        tbx.setString("a;b");
        D.lastAlert = null;
        tbx.fire("Yuborish");
        waitFor("yozishda taqiqlangan belgi", () -> D.lastAlert != null && D.lastAlert.text.startsWith("Faqat lotin"));
        tbx.setString("Salom 1");
        tbx.fire("Yuborish");
        waitFor("yozildi", () -> D.current == scr && "Yozildi Salom 1".equals(scr.items.elementAt(0)));
        scr.fire("Orqaga (telefon)");
        waitFor("orqaga -> 3 element", () -> "Ekran: Bosh".equals(scr.getTitle()) && scr.size() == 3);
        D.lastAlert = null;
        scr.fire("Bosh ekran");
        waitFor("elementsiz ekran -> ma'lumot", () -> D.lastAlert != null && D.lastAlert.text.indexOf("Ekran: Launcher") >= 0
                && D.current == scr && scr.size() == 0);
        scr.fire("Pult");
        waitFor("Pult -> asosiy ro'yxat", () -> D.current == list);

        System.out.println("-- Bluetooth rejimi");
        BtBridgeSim sim = new BtBridgeSim("http://127.0.0.1:" + port);
        Connector.btPort = sim.port();
        s = openSettings(list);
        final Form sf = s;
        s.fire("Bluetooth qurilma");
        waitFor("juftlangan qurilmalar ro'yxati", () -> D.current instanceof List
                && "Bluetooth qurilmalar".equals(title(D.current)) && ((List) D.current).size() == 1);
        final List bl = (List) D.current;
        check("nomi o'qildi: " + bl.items, "Redmi Note".equals(bl.items.elementAt(0)));
        bl.fire("Qidirish");
        waitFor("qidiruvdan keyin 2 ta qurilma (takrorsiz)", () -> D.current == bl && bl.size() == 2);
        bl.select(indexOf(bl, "Redmi Note"));
        waitFor("tanlandi -> Sozlamalar, rejim BT", () -> D.current == sf && mode(sf).getSelectedIndex() == 1
                && "Redmi Note".equals(bt(sf).getText()));
        D.lastAlert = null;
        sf.fire("Tekshirish");
        waitFor("BT ping -> 'Ulanish bor'", () -> D.lastAlert != null && D.lastAlert.text.startsWith("Ulanish bor"));
        waitFor("BT orqali ro'yxat", () -> D.current == list && list.getTitle().indexOf("[BT]") > 0 && list.size() >= 3);
        list.select(indexOf(list, "Salom"));
        waitFor("BT orqali 'Salom' natijasi", () -> "Salom".equals(title(D.current)) && resultText().indexOf("salom dunyo") >= 0);
        ((Form) D.current).fire("Orqaga");
        list.select(indexOf(list, "Echo"));
        waitFor("BT argument oynasi", () -> D.current instanceof TextBox);
        ((TextBox) D.current).setString("BT ishlayapti");
        ((TextBox) D.current).fire("Yuborish");
        waitFor("BT argumentli natija", () -> "Echo".equals(title(D.current)) && resultText().indexOf("BT ishlayapti") >= 0);
        ((Form) D.current).fire("Orqaga");
        check("ko'prik so'rovlari: " + sim.seen.size() + ", birinchisi " + sim.seen.elementAt(0),
                sim.seen.contains("GET /api/ping") && sim.seen.contains("GET /api/nonce"));
        check("xizmat qidiruvi keshlandi (qidiruvlar=" + DiscoveryAgent.searches + ")", DiscoveryAgent.searches == 1);
        sim.stop();
        Connector.btPort = -1;
        D.lastAlert = null;
        list.select(indexOf(list, "Salom"));
        waitFor("ko'prik o'chiq -> xato", () -> D.lastAlert != null && D.lastAlert.text.startsWith("Ulanib")
                && D.lastAlert.text.indexOf("PultKoprik") > 0);

        System.out.println("-- SMS rejimi");
        s = openSettings(list);
        mode(s).setSelectedIndex(2, true);
        smsF(s).setString("998");
        D.lastAlert = null;
        s.fire("Saqlash");
        waitFor("noto'g'ri raqam -> xato", () -> D.lastAlert != null && D.lastAlert.text.startsWith("Telefon raqamini"));
        smsF(s).setString("+998901234567");
        s.fire("Saqlash");
        waitFor("SMS rejimida ro'yxat keshdan", () -> D.current == list && list.getTitle().indexOf("[SMS]") > 0
                && list.size() >= 3);
        list.select(indexOf(list, "Salom"));
        waitFor("SMS yuborildi #1", () -> "Salom".equals(title(D.current)) && resultText().indexOf("SMS yuborildi (#1)") >= 0);
        check("SMS matni Python bilan mos: " + Connector.smsSent.elementAt(0),
                ("sms://+998901234567|" + expectSms1).equals(Connector.smsSent.elementAt(0)));
        ((Form) D.current).fire("Orqaga");
        list.select(indexOf(list, "Echo"));
        waitFor("SMS argument oynasi", () -> D.current instanceof TextBox);
        ((TextBox) D.current).setString("Salom o'rtoq");
        ((TextBox) D.current).fire("Yuborish");
        waitFor("SMS #2", () -> resultText().indexOf("(#2)") >= 0);
        String sms2 = (String) Connector.smsSent.elementAt(1);
        check("arg oxirida: " + sms2, sms2.startsWith("sms://+998901234567|NP1 2 echo ") && sms2.endsWith(" Salom o'rtoq"));
        ((Form) D.current).fire("Orqaga");
        D.lastAlert = null;
        list.fire("Ekran (Redmi)");
        waitFor("SMS da ekran rejimi yo'q", () -> D.lastAlert != null && D.lastAlert.text.startsWith("Ekran rejimi faqat"));
        D.lastAlert = null;
        list.fire("Yangilash");
        waitFor("SMS da ro'yxat yangilanmaydi -> tushuntirish", () -> D.lastAlert != null
                && D.lastAlert.text.startsWith("SMS rejimida"));
        s = openSettings(list);
        D.lastAlert = null;
        s.fire("Tekshirish");
        waitFor("SMS ping yuborildi", () -> D.lastAlert != null && D.lastAlert.text.startsWith("Ulanish bor")
                && D.lastAlert.text.indexOf("#3") > 0);
        check("ping SMS: " + Connector.smsSent.elementAt(2), ((String) Connector.smsSent.elementAt(2)).indexOf("|NP1 3 ping ") > 0);
        Connector.smsFail = true;
        D.current = list;
        D.lastAlert = null;
        list.select(indexOf(list, "Salom"));
        waitFor("SMS yuborilmadi -> xato, hisoblagich oshmaydi", () -> D.lastAlert != null && D.lastAlert.text.startsWith("Ulanib"));
        Connector.smsFail = false;

        // qayta ochilganda hisoblagich RMS da saqlangan
        PultMIDlet m2 = new PultMIDlet();
        D.current = null;
        m2._start();
        waitFor("qayta ochildi: SMS rejimi, ro'yxat keshdan", () -> D.current instanceof List
                && ((List) D.current).getTitle().indexOf("[SMS]") > 0);
        List l2 = (List) D.current;
        l2.select(indexOf(l2, "Salom"));
        waitFor("hisoblagich davom etdi #4", () -> D.current instanceof Form && resultText().indexOf("(#4)") >= 0);

        ((Form) D.current).fire("Orqaga");
        l2.fire("Chiqish");
        check("Chiqish", MIDlet.destroyed);

        for (int i = 0; i < Connector.log.size(); i++) {
            String u = (String) Connector.log.elementAt(i);
            if (u.indexOf(pin) >= 0) throw new AssertionError("PIN ochiq ketdi: " + u);
        }
        for (int i = 0; i < Connector.smsSent.size(); i++) {
            if (((String) Connector.smsSent.elementAt(i)).indexOf(pin) >= 0) throw new AssertionError("PIN SMS da ochiq");
        }
        check("PIN hech bir URL/SMS da ochiq yuborilmadi (" + Connector.log.size() + " ulanish)", true);
        System.out.println("HAMMASI O'TDI: " + step + " qadam");
        System.exit(0);
    }
}
