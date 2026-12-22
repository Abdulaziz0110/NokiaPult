package uz.pult;

import javax.microedition.lcdui.Canvas;
import javax.microedition.lcdui.Font;
import javax.microedition.lcdui.Graphics;

/** Musiqa pulti: qo'shiq nomi, ovoz, 5 - pauza, 4/6 - oldingi/keyingi, 2/8 - ovoz, 0 - yangilash. */
public final class MusicCanvas extends Canvas {

    public interface Sender {
        void music(String op);
    }

    private final Sender sender;
    private String[] info = {"-", "0", "", "", ""};
    private String message = "";
    private boolean busy;

    public MusicCanvas(Sender s) {
        sender = s;
        setTitle("Musiqa pulti");
    }

    public void setInfo(String[] i) {
        info = i;
        message = "";
        repaint();
    }

    public void setMessage(String m) {
        message = m == null ? "" : m;
        repaint();
    }

    public void setBusy(boolean b) {
        busy = b;
        repaint();
    }

    protected void keyPressed(int key) {
        if (key == Canvas.KEY_NUM0) {
            sender.music("info");
            return;
        }
        int g;
        if (key == Canvas.KEY_NUM2) {
            g = Canvas.UP;
        } else if (key == Canvas.KEY_NUM8) {
            g = Canvas.DOWN;
        } else if (key == Canvas.KEY_NUM4) {
            g = Canvas.LEFT;
        } else if (key == Canvas.KEY_NUM6) {
            g = Canvas.RIGHT;
        } else if (key == Canvas.KEY_NUM5) {
            g = Canvas.FIRE;
        } else {
            try {
                g = getGameAction(key);
            } catch (IllegalArgumentException e) {
                return;
            }
        }
        if (g == Canvas.UP) {
            sender.music("up");
        } else if (g == Canvas.DOWN) {
            sender.music("down");
        } else if (g == Canvas.LEFT) {
            sender.music("prev");
        } else if (g == Canvas.RIGHT) {
            sender.music("next");
        } else if (g == Canvas.FIRE) {
            sender.music("toggle");
        }
    }

    /** Matnni kenglikka sig'diradi. */
    private static String fit(Font f, String s, int w) {
        if (f.stringWidth(s) <= w) {
            return s;
        }
        int n = s.length();
        while (n > 1 && f.stringWidth(new StringBuffer(s.substring(0, n)).append("..").toString()) > w) {
            n--;
        }
        return new StringBuffer(s.substring(0, n)).append("..").toString();
    }

    protected void paint(Graphics g) {
        int w = getWidth();
        int h = getHeight();
        int c = Graphics.HCENTER | Graphics.TOP;
        g.setColor(0x1B2A4E);
        g.fillRect(0, 0, w, h);
        Font big = Font.getFont(Font.FACE_SYSTEM, Font.STYLE_BOLD, Font.SIZE_MEDIUM);
        Font small = Font.getFont(Font.FACE_SYSTEM, Font.STYLE_PLAIN, Font.SIZE_SMALL);
        int y = h / 14;
        g.setFont(big);
        g.setColor(0xFFFFFF);
        String title = info[2].length() > 0 ? info[2] : ("-".equals(info[0]) ? "Musiqa yo'q" : "(nomsiz)");
        g.drawString(fit(big, title, w - 8), w / 2, y, c);
        y += big.getHeight() + 2;
        g.setFont(small);
        g.setColor(0xB0BEC5);
        g.drawString(fit(small, info[3], w - 8), w / 2, y, c);
        y += small.getHeight() + 1;
        g.drawString(fit(small, info[4], w - 8), w / 2, y, c);
        y += small.getHeight() + h / 14;

        // o'rtadagi katta tugma: ijro - pauza belgisi, pauza - uchburchak
        int r = Math.max(20, h / 9);
        int cx = w / 2;
        int cy = y + r;
        g.setColor(busy ? 0xFFC107 : 0x3CDC78);
        g.fillArc(cx - r, cy - r, 2 * r, 2 * r, 0, 360);
        g.setColor(0x1B2A4E);
        if ("1".equals(info[0])) {
            g.fillRect(cx - r / 3 - 2, cy - r / 2, r / 4 + 1, r);
            g.fillRect(cx + r / 8, cy - r / 2, r / 4 + 1, r);
        } else {
            triangle(g, cx - r / 4, cy, r / 2 + 3, 1);
        }
        g.setColor(0xFFFFFF);
        triangle(g, cx + r + 18, cy, 11, 1);
        g.fillRect(cx + r + 30, cy - 11, 3, 23);
        triangle(g, cx - r - 18, cy, 11, -1);
        g.fillRect(cx - r - 33, cy - 11, 3, 23);
        y = cy + r + h / 14;

        // ovoz
        int vol = 0;
        try {
            vol = Math.max(0, Math.min(100, Integer.parseInt(info[1])));
        } catch (NumberFormatException e) {
            vol = 0;
        }
        int bw = w - 40;
        g.setColor(0x37474F);
        g.fillRect(20, y, bw, 8);
        g.setColor(0x3CDC78);
        g.fillRect(20, y, bw * vol / 100, 8);
        y += 12;
        g.setColor(0xFFFFFF);
        g.drawString(new StringBuffer("Ovoz ").append(vol).append('%').toString(), w / 2, y, c);

        int by = h - 2 * small.getHeight() - 4;
        g.setColor(message.length() > 0 ? 0xFF8A80 : 0xB0BEC5);
        if (message.length() > 0) {
            g.drawString(fit(small, message, w - 8), w / 2, by, c);
        } else {
            g.drawString("5 pauza   4/6 qo'shiq", w / 2, by, c);
        }
        g.drawString("2/8 ovoz   0 yangilash", w / 2, by + small.getHeight() + 1, c);
    }

    /** dir=1 o'ngga, -1 chapga qaragan uchburchak (MIDP 2.0 fillTriangle o'rniga chiziqlar). */
    private static void triangle(Graphics g, int x, int cy, int size, int dir) {
        for (int i = 0; i <= size; i++) {
            int half = size - i;
            g.drawLine(x + dir * i, cy - half, x + dir * i, cy + half);
        }
    }
}
