package uz.pult;

import javax.microedition.lcdui.Canvas;
import javax.microedition.lcdui.Font;
import javax.microedition.lcdui.Graphics;
import javax.microedition.lcdui.Image;

/**
 * Jonli pult: Redmi ekrani rasm bo'lib ko'rinadi, kursor joystik bilan yuradi.
 * O'rta tugma/5 - bosish, 2/4/6/8 - varaqlash, 3 - zoom, 7 - orqaga, 9 - uzoq bosish, 0 - bosh ekran,
 * 1 - ekranni yoqish, * - avto yangilash, # - yangilash.
 */
public final class LiveCanvas extends Canvas {

    /** Amalni fon oqimida yuboradi. */
    public interface Sender {
        void live(String op, int a, int b);
    }

    private static final int STEP = 10;

    private final Sender sender;
    private Image image;
    /** So'raladigan ko'rinish, yuborilgani va hozir ekranda turgani (javob kechikishi mumkin). */
    private int[] view = {0, 0, 1000, 1000};
    private int[] sent = view;
    private int[] shown = view;
    private int zoom;
    private int scrW;
    private int scrH;
    private int curX;
    private int curY;
    private int repeats;
    private boolean auto;
    private boolean busy;
    private String message = "";

    public LiveCanvas(Sender s) {
        sender = s;
        setTitle("Jonli pult");
    }

    public boolean isAuto() {
        return auto;
    }

    public void setAuto(boolean on) {
        auto = on;
        repaint();
    }

    public void setBusy(boolean b) {
        busy = b;
        repaint();
    }

    public void setMessage(String m) {
        message = m == null ? "" : m;
        repaint();
    }

    private int barHeight() {
        return Font.getFont(Font.FACE_SYSTEM, Font.STYLE_PLAIN, Font.SIZE_SMALL).getHeight() + 2;
    }

    public int areaWidth() {
        return Math.max(32, getWidth());
    }

    public int areaHeight() {
        return Math.max(32, getHeight() - barHeight());
    }

    /** So'rov argumenti: amal + so'raladigan ko'rinish. So'rovlar ketma-ket ketadi. */
    public String request(String op, int a, int b) {
        sent = view;
        return PultCore.liveArg(op, a, b, view, areaWidth(), areaHeight());
    }

    /** Oxirgi so'rovga kelgan rasm. Kursor Redmi ekranidagi o'sha nuqtada qoladi. */
    public void setImage(Image img, int[] dims) {
        int px = pointX();
        int py = pointY();
        image = img;
        shown = sent;
        curX = PultCore.toPixel(px, img.getWidth(), shown[0], shown[2]);
        curY = PultCore.toPixel(py, img.getHeight(), shown[1], shown[3]);
        keepInside();
        message = "";
        if (dims != null) {
            boolean rotated = scrW > 0 && (dims[0] != scrW || dims[1] != scrH);
            scrW = dims[0];
            scrH = dims[1];
            if (rotated && zoom > 0) { // Redmi burildi - avval butun ekranni ko'rsatamiz
                zoom = 0;
                view = new int[] {0, 0, 1000, 1000};
                sender.live("look", 0, 0);
            }
        }
        repaint();
    }

    private void keepInside() {
        curX = Math.max(0, Math.min(image.getWidth() - 1, curX));
        curY = Math.max(0, Math.min(image.getHeight() - 1, curY));
    }

    /** Kursor turgan joy Redmi ekranining ulushida. */
    private int pointX() {
        return image == null ? 500 : PultCore.toPermille(curX, image.getWidth(), shown[0], shown[2]);
    }

    private int pointY() {
        return image == null ? 500 : PultCore.toPermille(curY, image.getHeight(), shown[1], shown[3]);
    }

    private void setView(int cx, int cy) {
        view = PultCore.viewRect(zoom, cx, cy, areaWidth(), areaHeight(), scrW, scrH);
    }

    private void nextZoom() {
        zoom = (zoom + 1) % 4;
        setView(pointX(), pointY());
        sender.live("look", 0, 0);
    }

    /** Kursorni surish; zoom da chetga yetsa ko'rinish suriladi. */
    private void move(int dx, int dy) {
        if (image == null) {
            return;
        }
        int step = STEP + Math.min(repeats, 6) * 4;
        int nx = curX + dx * step;
        int ny = curY + dy * step;
        boolean settled = view == shown; // surilgan ko'rinish hali kelmagan bo'lsa yana surilmaydi
        boolean outX = nx < 0 && shown[0] > 0 || nx >= image.getWidth() && shown[0] + shown[2] < 1000;
        boolean outY = ny < 0 && shown[1] > 0 || ny >= image.getHeight() && shown[1] + shown[3] < 1000;
        curX = nx;
        curY = ny;
        keepInside();
        if (settled && (outX || outY)) {
            setView(shown[0] + shown[2] / 2 + (outX ? dx * shown[2] / 2 : 0),
                    shown[1] + shown[3] / 2 + (outY ? dy * shown[3] / 2 : 0));
            sender.live("look", 0, 0);
        }
        repaint();
    }

    protected void keyPressed(int key) {
        repeats = 0;
        switch (key) {
            case Canvas.KEY_NUM1:
                sender.live("wake", 0, 0);
                return;
            case Canvas.KEY_NUM2: // tepadagini ko'rish: barmoq pastga suriladi
                sender.live("swipe", 2, 0);
                return;
            case Canvas.KEY_NUM8:
                sender.live("swipe", 1, 0);
                return;
            case Canvas.KEY_NUM4:
                sender.live("swipe", 4, 0);
                return;
            case Canvas.KEY_NUM6:
                sender.live("swipe", 3, 0);
                return;
            case Canvas.KEY_NUM3:
                nextZoom();
                return;
            case Canvas.KEY_NUM5:
                sender.live("tap", pointX(), pointY());
                return;
            case Canvas.KEY_NUM7:
                sender.live("back", 0, 0);
                return;
            case Canvas.KEY_NUM9:
                sender.live("long", pointX(), pointY());
                return;
            case Canvas.KEY_NUM0:
                sender.live("home", 0, 0);
                return;
            case Canvas.KEY_STAR:
                setAuto(!auto);
                sender.live("look", 0, 0);
                return;
            case Canvas.KEY_POUND:
                sender.live("look", 0, 0);
                return;
            default:
                arrows(key);
        }
    }

    protected void keyRepeated(int key) {
        if (key >= Canvas.KEY_NUM0 && key <= Canvas.KEY_NUM9 || key == Canvas.KEY_STAR || key == Canvas.KEY_POUND) {
            return; // raqamli tugma bosib turilsa amal takrorlanmaydi
        }
        repeats++;
        int g = getGameAction(key);
        if (g != Canvas.FIRE) {
            arrows(key);
        }
    }

    private void arrows(int key) {
        int g;
        try {
            g = getGameAction(key);
        } catch (IllegalArgumentException e) {
            return;
        }
        if (g == Canvas.UP) {
            move(0, -1);
        } else if (g == Canvas.DOWN) {
            move(0, 1);
        } else if (g == Canvas.LEFT) {
            move(-1, 0);
        } else if (g == Canvas.RIGHT) {
            move(1, 0);
        } else if (g == Canvas.FIRE) {
            sender.live("tap", pointX(), pointY());
        }
    }

    protected void paint(Graphics g) {
        int w = getWidth();
        int h = getHeight();
        int ah = areaHeight();
        g.setColor(0x101820);
        g.fillRect(0, 0, w, h);
        if (image != null) {
            int ox = (w - image.getWidth()) / 2;
            int oy = (ah - image.getHeight()) / 2;
            g.drawImage(image, ox, oy, Graphics.LEFT | Graphics.TOP);
            drawCursor(g, ox + curX, oy + curY);
        }
        Font f = Font.getFont(Font.FACE_SYSTEM, Font.STYLE_PLAIN, Font.SIZE_SMALL);
        g.setFont(f);
        g.setColor(message.length() > 0 ? 0xB3261E : 0x1B2A4E);
        g.fillRect(0, ah, w, h - ah);
        g.setColor(busy ? 0xFFC107 : 0x3CDC78);
        g.fillRect(3, ah + 4, 7, 7);
        g.setColor(0xFFFFFF);
        String t;
        if (message.length() > 0) {
            t = message;
        } else {
            StringBuffer sb = new StringBuffer(busy ? "Kuting..." : "5 bosish, 3 zoom");
            if (zoom > 0) {
                sb.append(" [").append(zoom).append("/3]");
            }
            if (auto) {
                sb.append(" AVTO");
            }
            t = sb.toString();
        }
        g.drawString(t, 14, ah + 1, Graphics.LEFT | Graphics.TOP);
    }

    private static void drawCursor(Graphics g, int x, int y) {
        g.setColor(0x000000);
        g.fillRect(x - 9, y - 2, 19, 5);
        g.fillRect(x - 2, y - 9, 5, 19);
        g.setColor(0xFFEB3B);
        g.fillRect(x - 8, y - 1, 17, 3);
        g.fillRect(x - 1, y - 8, 3, 17);
        g.setColor(0xFF1744);
        g.fillRect(x - 1, y - 1, 3, 3);
    }
}
