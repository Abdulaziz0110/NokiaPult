package uz.pult;

import javax.microedition.lcdui.Canvas;
import javax.microedition.lcdui.Font;
import javax.microedition.lcdui.Graphics;
import javax.microedition.lcdui.Image;

/** Redmi ekran rasmini ko'rsatish. */
public final class ImageCanvas extends Canvas {

    private Image image;
    private String caption = "";

    public ImageCanvas() {
        setTitle("Ekran rasmi");
    }

    public void setImage(Image img, String text) {
        image = img;
        caption = text;
        repaint();
    }

    protected void paint(Graphics g) {
        int w = getWidth();
        int h = getHeight();
        g.setColor(0x000000);
        g.fillRect(0, 0, w, h);
        if (image != null) {
            g.drawImage(image, w / 2, h / 2, Graphics.HCENTER | Graphics.VCENTER);
        } else {
            g.setColor(0xFFFFFF);
            g.setFont(Font.getDefaultFont());
            g.drawString(caption, w / 2, h / 2, Graphics.HCENTER | Graphics.BASELINE);
        }
    }
}
