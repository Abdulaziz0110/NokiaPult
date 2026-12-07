package uz.pult;

import java.io.IOException;

/** Internet orqali (oddiy HTTP). */
public final class HttpTransport implements Transport {
    private final String base;

    public HttpTransport(String base) {
        this.base = base;
    }

    public String get(String path) throws IOException {
        return Net.get(new StringBuffer(base).append(path).toString());
    }

    public void close() {
    }
}
