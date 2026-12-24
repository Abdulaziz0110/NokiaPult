package uz.pult;

import java.io.IOException;
import java.util.Vector;

/**
 * Bluetooth (JSR-82) - faqat shu interfeys orqali ishlatiladi. Haqiqiy klass (BtLink)
 * Class.forName bilan yuklanadi, shuning uchun JSR-82 yo'q telefonda ham ilova ochiladi.
 */
public interface BtApi extends Transport {
    /** Ulanadigan qurilma manzili (12 ta hex). */
    void setTarget(String address);

    /** Qurilmalar: har biri String[2] {nomi, manzil}. inquiry=true - atrofni qidirish (~10 s). */
    Vector devices(boolean inquiry) throws IOException;

    /** Bog'langan (juftlangan) telefonlar ichidan PultKoprik ishlayotganini topadi: {nomi, manzil}. */
    String[] locate() throws IOException;
}
