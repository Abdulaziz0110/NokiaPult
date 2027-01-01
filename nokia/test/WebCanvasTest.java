import java.util.Random;
import javax.microedition.lcdui.Canvas;
import javax.microedition.lcdui.Font;

import uz.pult.WebCanvas;

/** Internet oynasi: tasodifiy sahifalar va tasodifiy tugmalar - xato, ekrandan chiqqan matn va yo'qolgan so'z bo'lmasin. */
public class WebCanvasTest implements WebCanvas.Sender {
    int link = -1, part, other;
    WebCanvas c = new WebCanvas(this);

    public void webLink(int n) { link = n; }
    public void webPart(int d) { part += d; }
    public void webAddress() { other++; }
    public void webBack() { other++; }
    public void webHome() { other++; }
    public void webFont(boolean b) { }

    static String word(Random r) {
        StringBuilder b = new StringBuilder();
        int n = r.nextInt(12) == 0 ? 30 + r.nextInt(80) : 1 + r.nextInt(9);
        for (int i = 0; i < n; i++) b.append((char) (r.nextInt(5) == 0 ? 0x430 + r.nextInt(32) : 'a' + r.nextInt(26)));
        return b.toString();
    }

    static String page(Random r, int maxLines) {
        StringBuilder b = new StringBuilder();
        int lines = r.nextInt(maxLines);
        int link = 1;
        for (int i = 0; i < lines; i++) {
            if (i > 0) b.append('\n');
            if (r.nextInt(6) == 0) b.append('\u0004');
            int parts = r.nextInt(5);
            for (int k = 0; k < parts; k++) {
                boolean l = r.nextInt(3) == 0;
                if (l) b.append('\u0001').append(link++).append('\u0002');
                int words = 1 + r.nextInt(l ? 8 : 25);
                for (int w = 0; w < words; w++) b.append(w > 0 ? " " : "").append(word(r));
                if (l) b.append('\u0003');
                if (r.nextBoolean()) b.append(' ');
            }
        }
        return b.toString();
    }

    static String plain(String s) { return s.replaceAll("\u0001\\d+\u0002|[\u0003\u0004\\s]", ""); }

    /** Sahifani boshidan oxirigacha varaqlab, chizilgan hamma harflarni yig'adi. */
    String readAll() {
        StringBuilder all = new StringBuilder();
        java.util.TreeMap<Integer, String> rows = new java.util.TreeMap<Integer, String>();
        java.util.Vector v = (java.util.Vector) MidletFlowTest.get(c, "rows");
        for (int i = 0; i < v.size(); i++) {
            java.util.Vector row = (java.util.Vector) v.elementAt(i);
            for (int k = 0; k < row.size(); k++) all.append(MidletFlowTest.get(row.elementAt(k), "text"));
        }
        return all.toString().replaceAll("\\s", "");
    }

    void run(long seed) {
        Random r = new Random(seed);
        String p = page(r, 60);
        int[] keys = {-1, -2, -2, -2, -3, -4, -5, 48, 49, 50, 51, 52, 53, 54, 55, 56, 57, 42, 35, 0, -7, 13};
        c.setPage(p, 1 + r.nextInt(3), 3, r.nextInt(4) == 0 ? new int[] {r.nextInt(5000), r.nextInt(40) - 1} : null, r.nextInt(4) == 0);
        c._paint();
        if (!readAll().equals(plain(p))) throw new AssertionError("matn yo'qoldi, seed=" + seed);
        for (int i = 0; i < 60; i++) {
            link = -1;
            int k = keys[r.nextInt(keys.length)];
            if (r.nextInt(5) == 0) c._rep(k); else c._key(k);
            if (link == 0) throw new AssertionError("havola raqami noto'g'ri, seed=" + seed);
            int top = c.position()[0];
            if (top < 0) throw new AssertionError("surilish xato, seed=" + seed);
        }
        // pastga bosib hamma havolalarga yetib boriladi
        c.setPage(p, 1, 1, null, false);
        c._paint();
        int total = ((int[]) MidletFlowTest.get(c, "linkNo")).length;
        java.util.HashSet<Integer> seen = new java.util.HashSet<Integer>();
        for (int i = 0; i < 2000; i++) {
            int[] before = c.position();
            if (before[1] >= 0) seen.add(Integer.valueOf(before[1]));
            c._key(-2);
            int[] now = c.position();
            if (now[0] == before[0] && now[1] == before[1]) break;
            if (now[0] < before[0]) throw new AssertionError("orqaga ketdi, seed=" + seed);
        }
        if (seen.size() != total) throw new AssertionError("yetib bo'lmagan havola: " + seen.size() + "/" + total + " seed=" + seed);
    }

    public static void main(String[] a) throws Exception {
        WebCanvasTest t = new WebCanvasTest();
        Canvas.H = 270;
        if (a.length > 0) { // haqiqiy sahifani rasmga chizish: fayl natija.png tugmalar
            Font.real = true;
            String text = new String(java.nio.file.Files.readAllBytes(java.nio.file.Paths.get(a[0])), "UTF-8");
            t.c.setPage(text.substring(text.indexOf('\n') + 1), 1, 5, null, false);
            t.c._paint();
            for (int i = 2; i < a.length; i++) t.c._key(Integer.parseInt(a[i]));
            javax.imageio.ImageIO.write(t.c._shot(), "png", new java.io.File(a[1]));
            return;
        }
        int n = 3000;
        for (int i = 0; i < n; i++) t.run(i);
        System.out.println("  OK Internet oynasi: " + n + " tasodifiy sahifa");
    }
}
