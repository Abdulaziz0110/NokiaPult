package uz.pult;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;

import javax.microedition.io.Connector;
import javax.microedition.io.HttpConnection;

/** Oddiy HTTP GET (MIDP HttpConnection). */
public final class Net {

    private static final int MAX_BODY = 32 * 1024;

    private Net() {
    }

    public static String get(String url) throws IOException {
        HttpConnection c = null;
        InputStream in = null;
        try {
            c = (HttpConnection) Connector.open(url, Connector.READ, true);
            c.setRequestMethod(HttpConnection.GET);
            c.setRequestProperty("User-Agent", "NokiaPult/1.0");
            c.setRequestProperty("ngrok-skip-browser-warning", "1");
            c.setRequestProperty("Connection", "close");
            int code = c.getResponseCode();
            in = c.openInputStream();
            ByteArrayOutputStream bos = new ByteArrayOutputStream(1024);
            byte[] buf = new byte[512];
            int total = 0;
            int n;
            while ((n = in.read(buf, 0, buf.length)) > 0) {
                total += n;
                if (total > MAX_BODY) {
                    break;
                }
                bos.write(buf, 0, n);
            }
            byte[] body = bos.toByteArray();
            String text = PultCore.fromUtf8(body, body.length);
            if (code == 301 || code == 302 || code == 307 || code == 308) {
                StringBuffer sb = new StringBuffer("ERR HTTP ");
                sb.append(code).append(": server HTTPS ga yo'naltiryapti. Tunnelni HTTP rejimida ishga tushiring (README).");
                return sb.toString();
            }
            if (code != HttpConnection.HTTP_OK) {
                StringBuffer sb = new StringBuffer("ERR HTTP ");
                sb.append(code);
                if (text.length() > 0 && text.length() < 120 && text.indexOf('<') < 0) {
                    sb.append(": ").append(text);
                }
                return sb.toString();
            }
            return text;
        } finally {
            if (in != null) {
                try {
                    in.close();
                } catch (IOException ignored) {
                    // yopishdagi xato muhim emas
                }
            }
            if (c != null) {
                try {
                    c.close();
                } catch (IOException ignored) {
                    // yopishdagi xato muhim emas
                }
            }
        }
    }
}
