import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.Proxy;
import java.net.ServerSocket;
import java.net.Socket;
import java.net.URL;
import java.util.Vector;

/**
 * PultKoprik Bluetooth protokolining test simulyatori (TCP ustida):
 * so'rov "GET /api/...\n" -> pult.py ga HTTP GET -> javob "<uzunlik>\n" + baytlar.
 * Android dagi haqiqiy ko'prik (core:engine BtProtocol) bilan bir xil qoidalar.
 */
public class BtBridgeSim implements Runnable {
    final ServerSocket ss;
    final String target;
    final Vector seen = new Vector();
    final Vector socks = new Vector();
    volatile boolean alive = true;

    BtBridgeSim(String target) throws Exception {
        this.ss = new ServerSocket(0);
        this.target = target;
        Thread t = new Thread(this);
        t.setDaemon(true);
        t.start();
    }

    int port() { return ss.getLocalPort(); }

    /** Redmi uzoqlashdi: ochiq ulanishlar ham uziladi. */
    void stop() throws Exception {
        alive = false;
        ss.close();
        for (int i = 0; i < socks.size(); i++) ((Socket) socks.elementAt(i)).close();
    }

    public void run() {
        while (alive) {
            try {
                final Socket s = ss.accept();
                socks.addElement(s);
                new Thread(() -> serve(s)).start();
            } catch (Exception e) {
                return;
            }
        }
    }

    void serve(Socket s) {
        try (Socket sock = s) {
            InputStream in = sock.getInputStream();
            OutputStream out = sock.getOutputStream();
            while (true) {
                String line = readLine(in);
                if (line == null) return;
                seen.addElement(line);
                String body;
                if (!line.startsWith("GET /api/")) {
                    body = "ERR noto'g'ri so'rov";
                } else {
                    body = httpGet(target + line.substring(4));
                }
                byte[] b = body.getBytes("UTF-8");
                out.write((b.length + "\n").getBytes("US-ASCII"));
                out.write(b);
                out.flush();
            }
        } catch (Exception e) {
            // ulanish yopildi
        }
    }

    static String readLine(InputStream in) throws Exception {
        ByteArrayOutputStream b = new ByteArrayOutputStream();
        while (true) {
            int c = in.read();
            if (c < 0) return b.size() == 0 ? null : b.toString("UTF-8");
            if (c == '\n') return b.toString("UTF-8");
            b.write(c);
        }
    }

    static String httpGet(String url) throws Exception {
        HttpURLConnection h = (HttpURLConnection) new URL(url).openConnection(Proxy.NO_PROXY);
        try (InputStream in = h.getResponseCode() >= 400 ? h.getErrorStream() : h.getInputStream()) {
            return new String(in.readAllBytes(), "UTF-8");
        }
    }
}
