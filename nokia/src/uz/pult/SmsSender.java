package uz.pult;

import java.io.IOException;

import javax.microedition.io.Connector;
import javax.wireless.messaging.MessageConnection;
import javax.wireless.messaging.TextMessage;

/** JSR-120 orqali oddiy matnli SMS yuborish. */
public final class SmsSender implements SmsApi {

    public SmsSender() {
    }

    public void send(String number, String text) throws IOException {
        MessageConnection mc = null;
        try {
            String addr = new StringBuffer("sms://").append(number).toString();
            mc = (MessageConnection) Connector.open(addr);
            TextMessage m = (TextMessage) mc.newMessage(MessageConnection.TEXT_MESSAGE);
            m.setAddress(addr);
            m.setPayloadText(text);
            mc.send(m);
        } finally {
            if (mc != null) {
                try {
                    mc.close();
                } catch (IOException ignored) {
                    // muhim emas
                }
            }
        }
    }
}
