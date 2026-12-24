package uz.pult;

import java.util.Vector;

import javax.microedition.lcdui.Canvas;
import javax.microedition.lcdui.Font;
import javax.microedition.lcdui.Graphics;

/**
 * Internet oynasi: Redmi olib bergan sahifa matni va havolalari.
 * Joystik - havola tanlash va surish, 5 - ochish, 2/8 - varaqlash, 4/6 - oldingi/keyingi qism,
 * 0 - qidirish, * - orqaga, # - bosh sahifa, 1 - sahifa boshi, 3 - yozuv kattaligi.
 */
public final class WebCanvas extends Canvas {

    public interface Sender {
        /** Tanlangan havola. */
        void webLink(int number);

        /** Keyingi (+1) yoki oldingi (-1) qism. */
        void webPart(int dir);

        void webAddress();

        void webBack();

        void webHome();

        void webFont(boolean big);
    }

    /** Qatorning bir xil ko'rinishdagi bo'lagi. */
    static final class Seg {
        final StringBuffer text = new StringBuffer();
        int x;
        /** Havola tartibi + 1; oddiy matnda 0. */
        int link;
    }

    private static final int PAD = 4;
    private static final int GAP = 5;

    private static final int DO_NOTHING = 0;
    private static final int DO_LINK = 1;
    private static final int DO_NEXT = 2;
    private static final int DO_PREV = 3;
    private static final int DO_ADDRESS = 4;
    private static final int DO_BACK = 5;
    private static final int DO_HOME = 6;
    private static final int DO_FONT = 7;

    private final Sender sender;
    private String body = "";
    private int part = 1;
    private int parts = 1;
    private boolean busy;
    private boolean big;

    // joylashtirilgan sahifa
    private int laidWidth = -1;
    private Vector rows = new Vector();
    private int[] rowY = new int[0];
    private boolean[] rowHead = new boolean[0];
    private int rowH = 1;
    private int contentH;
    private int[] linkNo = new int[0];
    private int[] linkRow = new int[0];

    private int top;
    private int sel = -1;
    private boolean toBottom;

    public WebCanvas(Sender s) {
        sender = s;
        setTitle("Internet");
    }

    /** Yangi sahifa. at: {surilish, tanlangan havola}; null - sahifa boshi. */
    public synchronized void setPage(String text, int p, int n, int[] at, boolean bottom) {
        body = text;
        part = p;
        parts = n;
        busy = false;
        laidWidth = -1;
        top = at == null ? 0 : at[0];
        sel = at == null ? -1 : at[1];
        toBottom = bottom;
        repaint();
    }

    public synchronized int[] position() {
        return new int[] {top, sel};
    }

    public synchronized void setBusy(boolean b) {
        busy = b;
        repaint();
    }

    public synchronized boolean isBusy() {
        return busy;
    }

    public synchronized void setBig(boolean b) {
        big = b;
        laidWidth = -1;
        repaint();
    }

    // ---------------- joylashtirish ----------------

    private Font font(boolean head) {
        return Font.getFont(Font.FACE_SYSTEM, head ? Font.STYLE_BOLD : Font.STYLE_PLAIN, big ? Font.SIZE_MEDIUM : Font.SIZE_SMALL);
    }

    private static int footer() {
        return Font.getFont(Font.FACE_SYSTEM, Font.STYLE_PLAIN, Font.SIZE_SMALL).getHeight() + 2;
    }

    private int viewH() {
        return getHeight() - footer();
    }

    private int maxTop() {
        return Math.max(0, contentH - viewH());
    }

    /** Matnni qatorlarga bo'ladi: so'zlar butun qoladi, sig'magan uzun so'z harflab bo'linadi. */
    private void layout(int width) {
        laidWidth = width;
        int maxW = width - 2 * PAD - 4;
        rows = new Vector();
        Vector meta = new Vector(); // har qator: int[] {y, sarlavhami}
        Vector links = new Vector(); // int[] {raqam, qator}
        rowH = Math.max(font(false).getHeight(), font(true).getHeight()) + 1;
        int y = 2;
        int start = 0;
        int len = body.length();
        while (start <= len) {
            int end = body.indexOf('\n', start);
            if (end < 0) {
                end = len;
            }
            boolean head = start < end && body.charAt(start) == '\u0004';
            Font f = font(head);
            int space = f.stringWidth(" ");
            if (head && rows.size() > 0) {
                y += GAP;
            }
            Vector row = new Vector();
            int first = rows.size();
            int x = 0;
            int link = 0;
            boolean gap = false;
            int i = head ? start + 1 : start;
            while (i < end) {
                char c = body.charAt(i);
                if (c == '\u0001') {
                    int s = body.indexOf('\u0002', i);
                    if (s < 0 || s > end) {
                        break;
                    }
                    links.addElement(new int[] {number(body.substring(i + 1, s)), -1});
                    link = links.size();
                    i = s + 1;
                    continue;
                }
                if (c == '\u0003') {
                    link = 0;
                    i++;
                    continue;
                }
                if (c == ' ') {
                    gap = true;
                    i++;
                    continue;
                }
                int e = i + 1;
                while (e < end && body.charAt(e) > ' ') {
                    e++;
                }
                String word = body.substring(i, e);
                i = e;
                int w = f.stringWidth(word);
                int g = gap && x > 0 ? space : 0;
                gap = false;
                while (x + g + w > maxW) {
                    if (x > 0) {
                        rows.addElement(row);
                        row = new Vector();
                        x = 0;
                        g = 0;
                        continue;
                    }
                    int n = word.length() - 1; // bitta so'z butun qatordan uzun
                    while (n > 1 && f.stringWidth(word.substring(0, n)) > maxW) {
                        n--;
                    }
                    if (n < 1) {
                        break;
                    }
                    put(row, 0, 0, word.substring(0, n), link, links, rows.size());
                    rows.addElement(row);
                    row = new Vector();
                    word = word.substring(n);
                    w = f.stringWidth(word);
                }
                put(row, x, g, word, link, links, rows.size());
                x += g + w;
            }
            if (row.size() > 0) {
                rows.addElement(row);
            }
            for (int k = first; k < rows.size(); k++) {
                meta.addElement(new int[] {y, head ? 1 : 0});
                y += rowH;
            }
            y += rows.size() > first ? GAP : 0;
            start = end + 1;
        }
        contentH = y;
        rowY = new int[meta.size()];
        rowHead = new boolean[meta.size()];
        for (int k = 0; k < rowY.length; k++) {
            int[] m = (int[]) meta.elementAt(k);
            rowY[k] = m[0];
            rowHead[k] = m[1] == 1;
        }
        linkNo = new int[links.size()];
        linkRow = new int[links.size()];
        for (int k = 0; k < linkNo.length; k++) {
            int[] m = (int[]) links.elementAt(k);
            linkNo[k] = m[0];
            linkRow[k] = m[1];
        }
        if (toBottom) {
            top = maxTop();
            toBottom = false;
            sel = visibleLink(false);
        }
        top = Math.max(0, Math.min(top, maxTop()));
        if (sel >= linkNo.length || sel < 0) {
            sel = visibleLink(true);
        }
    }

    private static int number(String s) {
        try {
            return Integer.parseInt(s);
        } catch (NumberFormatException e) {
            return 0;
        }
    }

    private static void put(Vector row, int x, int gap, String word, int link, Vector links, int rowIndex) {
        Seg last = row.size() > 0 ? (Seg) row.lastElement() : null;
        if (link > 0) {
            int[] m = (int[]) links.elementAt(link - 1);
            if (m[1] < 0) {
                m[1] = rowIndex;
            }
        }
        if (last != null && last.link == link) {
            if (gap > 0) {
                last.text.append(' ');
            }
            last.text.append(word);
            return;
        }
        Seg s = new Seg();
        s.x = x + gap;
        s.link = link;
        s.text.append(word);
        row.addElement(s);
    }

    // ---------------- harakat ----------------

    private boolean seen(int link) {
        if (link < 0 || link >= linkRow.length || linkRow[link] < 0) {
            return false;
        }
        int y = rowY[linkRow[link]];
        return y >= top && y + rowH <= top + viewH();
    }

    /** Ekranda ko'rinib turgan birinchi (yoki oxirgi) havola, bo'lmasa -1. */
    private int visibleLink(boolean first) {
        int n = linkRow.length;
        for (int i = 0; i < n; i++) {
            int k = first ? i : n - 1 - i;
            if (seen(k)) {
                return k;
            }
        }
        return -1;
    }

    private int down() {
        int next = seen(sel) ? sel + 1 : visibleLink(true);
        if (seen(next)) {
            sel = next;
            return DO_NOTHING;
        }
        if (top >= maxTop()) {
            return part < parts ? DO_NEXT : DO_NOTHING;
        }
        top = Math.min(maxTop(), top + viewH() / 2);
        if (seen(next)) {
            sel = next;
        } else if (!seen(sel)) {
            sel = visibleLink(true);
        }
        return DO_NOTHING;
    }

    private int up() {
        int next = seen(sel) ? sel - 1 : visibleLink(false);
        if (seen(next)) {
            sel = next;
            return DO_NOTHING;
        }
        if (top <= 0) {
            return part > 1 ? DO_PREV : DO_NOTHING;
        }
        top = Math.max(0, top - viewH() / 2);
        if (seen(next)) {
            sel = next;
        } else if (!seen(sel)) {
            sel = visibleLink(false);
        }
        return DO_NOTHING;
    }

    /** Bir ekran pastga (1) yoki tepaga (-1). */
    private int page(int dir) {
        int next = Math.max(0, Math.min(maxTop(), top + dir * (viewH() - rowH)));
        if (next == top) {
            if (dir > 0) {
                return part < parts ? DO_NEXT : DO_NOTHING;
            }
            return part > 1 ? DO_PREV : DO_NOTHING;
        }
        top = next;
        sel = visibleLink(true);
        return DO_NOTHING;
    }

    private synchronized int action(int key) {
        if (laidWidth != getWidth()) {
            layout(getWidth());
        }
        if (key == Canvas.KEY_NUM0) {
            return DO_ADDRESS;
        } else if (key == Canvas.KEY_STAR) {
            return DO_BACK;
        } else if (key == Canvas.KEY_POUND) {
            return DO_HOME;
        } else if (key == Canvas.KEY_NUM1) {
            top = 0;
            sel = visibleLink(true);
            return DO_NOTHING;
        } else if (key == Canvas.KEY_NUM2) {
            return page(-1);
        } else if (key == Canvas.KEY_NUM8) {
            return page(1);
        } else if (key == Canvas.KEY_NUM3) {
            // o'qilayotgan joy yo'qolmasin: shu balandlikdagi matn ulushi saqlanadi
            int before = Math.max(1, contentH);
            int at = top;
            big = !big;
            layout(getWidth());
            top = Math.min(maxTop(), at * contentH / before);
            sel = visibleLink(true);
            return DO_FONT;
        } else if (key == Canvas.KEY_NUM4) {
            return part > 1 ? DO_PREV : DO_NOTHING;
        } else if (key == Canvas.KEY_NUM6) {
            return part < parts ? DO_NEXT : DO_NOTHING;
        }
        int g = 0;
        if (key == Canvas.KEY_NUM5) {
            g = Canvas.FIRE;
        } else if (key < Canvas.KEY_NUM0 || key > Canvas.KEY_NUM9) {
            try {
                g = getGameAction(key);
            } catch (IllegalArgumentException e) {
                return DO_NOTHING;
            }
        }
        if (g == Canvas.UP) {
            return up();
        } else if (g == Canvas.DOWN) {
            return down();
        } else if (g == Canvas.LEFT) {
            return page(-1);
        } else if (g == Canvas.RIGHT) {
            return page(1);
        } else if (g == Canvas.FIRE && seen(sel)) {
            return DO_LINK;
        }
        return DO_NOTHING;
    }

    protected void keyPressed(int key) {
        int a = action(key);
        repaint();
        if (a == DO_ADDRESS) {
            sender.webAddress();
        } else if (a == DO_BACK) {
            sender.webBack();
        } else if (a == DO_FONT) {
            sender.webFont(big);
        } else if (isBusy()) {
            return; // sahifa kelyapti: ikkinchi marta so'ralmaydi
        } else if (a == DO_LINK) {
            sender.webLink(linkNo[sel]);
        } else if (a == DO_NEXT) {
            sender.webPart(1);
        } else if (a == DO_PREV) {
            sender.webPart(-1);
        } else if (a == DO_HOME) {
            sender.webHome();
        }
    }

    protected void keyRepeated(int key) {
        int g = 0;
        try {
            g = getGameAction(key);
        } catch (IllegalArgumentException e) {
            return;
        }
        if (g != Canvas.UP && g != Canvas.DOWN) {
            return;
        }
        synchronized (this) {
            if (g == Canvas.DOWN ? top >= maxTop() && !seen(sel + 1) : top <= 0 && !seen(sel - 1)) {
                return; // bosib turganda qismdan qismga o'tib ketmasin
            }
            action(key);
        }
        repaint();
    }

    // ---------------- chizish ----------------

    protected synchronized void paint(Graphics g) {
        int w = getWidth();
        int h = getHeight();
        if (laidWidth != w) {
            layout(w);
        }
        int lt = Graphics.LEFT | Graphics.TOP;
        int view = viewH();
        g.setColor(0xFFFFFF);
        g.fillRect(0, 0, w, h);
        for (int i = 0; i < rowY.length; i++) {
            int y = rowY[i] - top;
            if (y + rowH <= 0) {
                continue;
            }
            if (y >= view) {
                break;
            }
            Font f = font(rowHead[i]);
            g.setFont(f);
            Vector row = (Vector) rows.elementAt(i);
            for (int k = 0; k < row.size(); k++) {
                Seg s = (Seg) row.elementAt(k);
                String t = s.text.toString();
                int x = PAD + s.x;
                if (s.link > 0) {
                    int tw = f.stringWidth(t);
                    if (s.link - 1 == sel) {
                        g.setColor(0x1565C0);
                        g.fillRect(x - 2, y, tw + 4, rowH);
                        g.setColor(0xFFFFFF);
                    } else {
                        g.setColor(0x0D47A1);
                        g.drawLine(x, y + rowH - 2, x + tw - 1, y + rowH - 2);
                    }
                } else {
                    g.setColor(rowHead[i] ? 0x000000 : 0x212121);
                }
                g.drawString(t, x, y, lt);
            }
        }
        // surilish belgisi
        if (contentH > view) {
            int bar = Math.max(10, view * view / contentH);
            g.setColor(0xDDE3EA);
            g.fillRect(w - 3, 0, 3, view);
            g.setColor(0x78909C);
            g.fillRect(w - 3, (view - bar) * top / Math.max(1, maxTop()), 3, bar);
        }
        // pastki qator
        Font small = Font.getFont(Font.FACE_SYSTEM, Font.STYLE_PLAIN, Font.SIZE_SMALL);
        g.setColor(busy ? 0xFFC107 : 0x1B2A4E);
        g.fillRect(0, view, w, h - view);
        g.setFont(small);
        g.setColor(busy ? 0x1B2A4E : 0xFFFFFF);
        if (busy) {
            g.drawString("Yuklanmoqda...  * bekor", PAD, view + 1, lt);
        } else {
            g.drawString("0 qidirish   * orqaga", PAD, view + 1, lt);
            if (parts > 1) {
                String p = new StringBuffer().append(part).append('/').append(parts).toString();
                g.drawString(p, w - PAD - small.stringWidth(p), view + 1, lt);
            }
        }
    }
}
