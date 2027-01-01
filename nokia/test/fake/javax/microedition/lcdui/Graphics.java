package javax.microedition.lcdui;

/** Soxta Graphics: amallarni sanaydi, g berilsa haqiqiy rasmga ham chizadi (ekran ko'rinishini tekshirish uchun). */
public class Graphics {
    public static final int HCENTER=1, VCENTER=2, LEFT=4, RIGHT=8, TOP=16, BOTTOM=32, BASELINE=64;
    public int ops;
    /** Chizilgan matnlar (testlar tekshiradi). */
    public java.util.Vector texts = new java.util.Vector();
    java.awt.Graphics2D g;
    Font font = new Font();

    public void setColor(int c){ ops++; if(g!=null) g.setColor(new java.awt.Color(c)); }
    public void fillRect(int x,int y,int w,int h){ ops++; if(g!=null) g.fillRect(x,y,w,h); }
    public void drawLine(int a,int b,int c,int d){ ops++; if(g!=null) g.drawLine(a,b,c,d); }
    public void fillArc(int x,int y,int w,int h,int s,int a){ ops++; if(g!=null) g.fillArc(x,y,w,h,s,a); }
    public void drawArc(int x,int y,int w,int h,int s,int a){ ops++; if(g!=null) g.drawArc(x,y,w,h,s,a); }
    public void drawImage(Image i,int x,int y,int a){ if(i==null) throw new NullPointerException(); ops++; }
    public void drawString(String s,int x,int y,int a){
        if(s==null) throw new NullPointerException();
        ops++;
        texts.addElement(s);
        if(x + font.stringWidth(s) > 240 + 1 && (a & LEFT) != 0) throw new RuntimeException("matn ekrandan chiqib ketdi: " + s);
        if(g!=null){
            g.setFont(font.awt());
            int w=font.stringWidth(s);
            if((a&HCENTER)!=0) x-=w/2;
            if((a&RIGHT)!=0) x-=w;
            g.drawString(s,x,y+g.getFontMetrics().getAscent());
        }
    }
    public void setFont(Font f){ ops++; font=f; }
}
