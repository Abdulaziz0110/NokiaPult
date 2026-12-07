package uz.pult;

import java.io.IOException;

/** SMS (JSR-120) - SmsSender Class.forName bilan yuklanadi. */
public interface SmsApi {
    void send(String number, String text) throws IOException;
}
