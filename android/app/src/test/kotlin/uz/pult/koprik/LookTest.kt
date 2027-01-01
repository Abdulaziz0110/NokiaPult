package uz.pult.koprik

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import org.junit.Assert.assertTrue
import org.junit.Test
import uz.pult.koprik.ui.look.DarkLook
import uz.pult.koprik.ui.look.LightLook
import uz.pult.koprik.ui.look.Look

/** Har yozuv o'z fonida o'qiladigan bo'lsin: farqi kamida 4,5:1. */
class LookTest {
    private fun contrast(a: Color, b: Color): Float {
        val (x, y) = listOf(a.luminance(), b.luminance()).sortedDescending()
        return (x + 0.05f) / (y + 0.05f)
    }

    private fun pairs(l: Look) = mapOf(
        "LCD" to (l.onLcd to l.lcd), "fon" to (l.ink to l.body), "fondagi izoh" to (l.muted to l.body), "karta" to (l.ink to l.key),
        "kartadagi izoh" to (l.muted to l.key), "karta ustidagi klavish" to (l.ink to l.plateKey), "asosiy klavish" to (l.onMain to l.main),
        "yashil go'shak" to (l.onCall to l.call), "qizil go'shak" to (l.onEnd to l.end), "yaxshi" to (l.good to l.key), "yomon" to (l.bad to l.key),
        "pastdagi xabar" to ((if (l.dark) l.body else Color.White) to (if (l.dark) l.ink else l.bezel)),
    )

    @Test
    fun everythingIsReadable() {
        for (l in listOf(LightLook, DarkLook)) for ((name, p) in pairs(l)) {
            val c = contrast(p.first, p.second)
            assertTrue("$name (${if (l.dark) "qorong'i" else "yorug'"}): $c", c >= 4.5f)
        }
    }
}
