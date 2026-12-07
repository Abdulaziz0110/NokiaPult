package uz.pult;

import java.io.IOException;

/** Server bilan aloqa: Internet (HTTP) yoki Bluetooth. Yo'l: "/api/nonce" kabi. */
public interface Transport {
    String get(String path) throws IOException;

    void close();
}
