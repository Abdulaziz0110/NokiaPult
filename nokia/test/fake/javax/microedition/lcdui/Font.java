package javax.microedition.lcdui;

/** Soxta shrift: odatda har harf 7 piksel; real=true bo'lsa kompyuter shrifti bilan o'lchanadi (rasm olish uchun). */
public class Font {
    public static final int FACE_SYSTEM=0, FACE_PROPORTIONAL=64, STYLE_PLAIN=0, STYLE_BOLD=1, SIZE_SMALL=8, SIZE_MEDIUM=0, SIZE_LARGE=16;
    public static boolean real;
    static final java.awt.Graphics2D M = new java.awt.image.BufferedImage(1,1,1).createGraphics();
    int style, size = SIZE_SMALL;

    public static Font getFont(int f,int s,int z){ Font x=new Font(); x.style=s; x.size=z; return x; }
    public static Font getDefaultFont(){ return new Font(); }
    java.awt.Font awt(){ return new java.awt.Font("DejaVu Sans Condensed", style==STYLE_BOLD ? 1 : 0, size==SIZE_SMALL ? 13 : 17); }
    public int getHeight(){ return real ? M.getFontMetrics(awt()).getHeight() : size==SIZE_SMALL ? 16 : 20; }
    public int stringWidth(String s){ return real ? M.getFontMetrics(awt()).stringWidth(s) : s.length()*(size==SIZE_SMALL ? 7 : 9); }
}
