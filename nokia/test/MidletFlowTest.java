import javax.microedition.io.Connector;
import javax.microedition.lcdui.Alert;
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
 * PultMIDlet ning haqiqiy kodini soxta lcdui/io/rms ustida, haqiqiy pult.py serverga qarshi
 * boshdan-oxir sinaydi. Argument: server porti, server PIN.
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

    static String title(Displayable d) { return d == null ? null : d.getTitle(); }

    static String resultText() {
        Form f = (Form) D.current;
        return ((StringItem) f.items.elementAt(0)).getText();
    }

    static int indexOf(List l, String s) {
        for (int i = 0; i < l.size(); i++) if (((String) l.items.elementAt(i)).startsWith(s)) return i;
        throw new AssertionError("ro'yxatda yo'q: " + s + " " + l.items);
    }

    public static void main(String[] a) throws Exception {
        final String port = a[0];
        final String pin = a[1];
        final String base = "127.0.0.1:" + port + "/";

        PultMIDlet m = new PultMIDlet();
        m._start();
        waitFor("birinchi ishga tushishda Sozlamalar", () -> "Sozlamalar".equals(title(D.current)));
        Form s = (Form) D.current;
        TextField url = (TextField) s.items.elementAt(0);
        TextField pinF = (TextField) s.items.elementAt(1);

        // bo'sh manzil
        D.lastAlert = null;
        s.fire("Saqlash");
        waitFor("bo'sh manzil -> xato", () -> D.lastAlert != null && D.lastAlert.text.startsWith("Server manzilini"));

        // noto'g'ri PIN
        url.setString(base);
        pinF.setString("0000");
        D.lastAlert = null;
        s.fire("Saqlash");
        waitFor("noto'g'ri PIN -> xato alert", () -> D.lastAlert != null && D.lastAlert.text.indexOf("PIN") >= 0);

        // to'g'ri PIN + Tekshirish (ping)
        D.current = s;
        pinF.setString(pin);
        D.lastAlert = null;
        s.fire("Tekshirish");
        waitFor("ping -> 'Server topildi'", () -> D.lastAlert != null && D.lastAlert.text.startsWith("Server topildi"));
        waitFor("ping dan keyin ro'yxat yuklandi", () -> D.current instanceof List && ((List) D.current).size() >= 3);
        final List list = (List) D.current;
        System.out.println("     ro'yxat: " + list.items);

        // oddiy buyruq
        list.select(indexOf(list, "Salom"));
        waitFor("'Salom' natijasi", () -> "Salom".equals(title(D.current)) && resultText().indexOf("salom dunyo") >= 0);
        System.out.println("     natija: " + resultText().replace('\n', '|'));

        // Qayta
        Form res = (Form) D.current;
        ((StringItem) res.items.elementAt(0)).setText("");
        res.fire("Qayta");
        waitFor("'Qayta' yana bajardi", () -> D.current == res && resultText().indexOf("salom dunyo") >= 0);
        res.fire("Orqaga");
        waitFor("Orqaga -> ro'yxat", () -> D.current == list);

        // argumentli buyruq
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

        // server xatosi (ERR) natija oynasida
        ((Form) D.current).fire("Orqaga");
        list.select(indexOf(list, "Kod3"));
        waitFor("chiqish kodi 3 ko'rsatildi", () -> "Kod3".equals(title(D.current)) && resultText().startsWith("kod=3"));
        ((Form) D.current).fire("Orqaga");

        // Bekor qilish: sekin buyruq, javob kelsa ham ro'yxatda qolish kerak
        list.select(indexOf(list, "Sekin"));
        waitFor("kutish oynasi", () -> "Kuting...".equals(title(D.current)));
        ((Form) D.current).fire("Bekor");
        waitFor("Bekor -> ro'yxat", () -> D.current == list);
        Thread.sleep(2500);
        if (D.current != list) throw new AssertionError("bekor qilingan javob ekranni almashtirdi");
        System.out.println("  OK " + (++step) + ": bekor qilingan javob e'tiborsiz qoldi");

        // Qayta ishga tushirish: sozlama va ro'yxat RMS da saqlangan
        PultMIDlet m2 = new PultMIDlet();
        D.current = null;
        m2._start();
        waitFor("qayta ochilganda darhol ro'yxat (RMS)", () -> D.current instanceof List
                && ((List) D.current).size() >= 3);

        // Server o'chiq
        List l2 = (List) D.current;
        l2.fire("Sozlamalar");
        Form s2 = (Form) D.current;
        ((TextField) s2.items.elementAt(0)).setString("127.0.0.1:1");
        D.lastAlert = null;
        s2.fire("Tekshirish");
        waitFor("server o'chiq -> 'Ulanib bo'lmadi'", () -> D.lastAlert != null && D.lastAlert.text.startsWith("Ulanib"));

        // Chiqish
        s2.fire("Chiqish");
        if (!MIDlet.destroyed) throw new AssertionError("Chiqish ishlamadi");
        System.out.println("  OK " + (++step) + ": Chiqish");

        for (int i = 0; i < Connector.log.size(); i++) {
            String u = (String) Connector.log.elementAt(i);
            if (u.indexOf("k=") >= 0 || u.indexOf(pin) >= 0) throw new AssertionError("PIN URL da ochiq ketdi: " + u);
        }
        System.out.println("  OK " + (++step) + ": PIN hech bir URL da ochiq yuborilmadi (" + Connector.log.size() + " so'rov)");
        System.out.println("HAMMASI O'TDI: " + step + " qadam");
        System.exit(0);
    }
}
