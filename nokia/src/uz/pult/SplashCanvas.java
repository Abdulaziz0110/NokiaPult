package uz.pult;

import javax.microedition.lcdui.Canvas;
import javax.microedition.lcdui.Font;
import javax.microedition.lcdui.Graphics;
import javax.microedition.lcdui.Image;

/** Kirish ekrani: logotip, nom va holat yozuvi. */
public final class SplashCanvas extends Canvas {

    private final Image logo;
    private String status = "";

    public SplashCanvas(Image logo) {
        this.logo = logo;
        setFullScreenMode(true);
    }

    public void setStatus(String s) {
        status = s;
        repaint();
    }

    protected void paint(Graphics g) {
        int w = getWidth();
        int h = getHeight();
        g.setColor(0x10182E);
        g.fillRect(0, 0, w, h);
        g.setColor(0x1B2A4E);
        g.fillRect(0, h - h / 3, w, h / 3);
        int cy = h / 2 - 30;
        if (logo != null) {
            g.drawImage(logo, w / 2, cy, Graphics.HCENTER | Graphics.VCENTER);
        } else {
            g.setColor(0x3CDC78);
            g.drawArc(w / 2 - 24, cy - 24, 48, 48, 120, 300);
            g.fillRect(w / 2 - 2, cy - 30, 4, 26);
        }
        Font big = Font.getFont(Font.FACE_PROPORTIONAL, Font.STYLE_BOLD, Font.SIZE_LARGE);
        Font small = Font.getFont(Font.FACE_PROPORTIONAL, Font.STYLE_PLAIN, Font.SIZE_SMALL);
        g.setFont(big);
        g.setColor(0xFFFFFF);
        g.drawString("NokiaPult", w / 2, cy + 40, Graphics.HCENTER | Graphics.TOP);
        g.setFont(small);
        g.setColor(0x7BDA9A);
        g.drawString("Redmi va kompyuter pulti", w / 2, cy + 40 + big.getHeight() + 2, Graphics.HCENTER | Graphics.TOP);
        g.setColor(0xA9C8E8);
        g.drawString(status, w / 2, h - 12, Graphics.HCENTER | Graphics.BOTTOM);
    }
}
