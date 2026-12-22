package uz.pult.koprik.control

import android.graphics.Bitmap
import android.graphics.Matrix
import uz.pult.engine.Crop
import uz.pult.engine.LiveView
import java.io.ByteArrayOutputStream
import java.util.Base64

/** Rasmni qirqish, kichraytirish, burish va base64 JPEG ga aylantirish. */
object Jpeg {
    fun base64(src: Bitmap, crop: Crop, maxW: Int, maxH: Int, rotate: Int = 0): String {
        val sideways = rotate % 180 != 0
        val (fw, fh) = if (sideways) {
            LiveView.fit(crop.height, crop.width, maxW, maxH).let { it.second to it.first }
        } else {
            LiveView.fit(crop.width, crop.height, maxW, maxH)
        }
        val m = Matrix()
        m.postScale(fw.toFloat() / crop.width, fh.toFloat() / crop.height)
        if (rotate != 0) m.postRotate(rotate.toFloat())
        val out = Bitmap.createBitmap(src, crop.left, crop.top, crop.width, crop.height, m, true)
        val bytes = ByteArrayOutputStream()
        // Nokia uchun kichik (tez yuklanadi), AI uchun sifatliroq
        out.compress(Bitmap.CompressFormat.JPEG, if (maxW <= SMALL) 55 else 75, bytes)
        if (out !== src) out.recycle()
        return Base64.getEncoder().encodeToString(bytes.toByteArray())
    }

    private const val SMALL = 320
}
