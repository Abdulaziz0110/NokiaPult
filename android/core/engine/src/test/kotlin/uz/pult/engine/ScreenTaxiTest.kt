package uz.pult.engine

import org.junit.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class ScreenModelTest {
    private fun item(t: String, top: Int, left: Int = 0, click: Boolean = false, edit: Boolean = false) =
        ScreenItem(t, click, edit, left, top, left + 100, top + 50)

    @Test fun selectSortsCleansAndDedups() {
        val raw = listOf(
            item("  Pastda ", 900),
            item("Yuqorida\nikki qator", 100, click = true),
            item("", 300),
            item("Yuqorida ikki qator", 100, click = true), // takror
            item("Chapda", 500, left = 0),
            item("O'ngda", 505, left = 600),
            ScreenItem("Nol o'lcham", false, false, 10, 10, 10, 10),
        )
        val s = ScreenModel.select(raw)
        assertEquals(listOf("Yuqorida ikki qator", "Chapda", "O'ngda", "Pastda"), s.map { it.text })
    }

    @Test fun selectLimits() {
        val raw = (1..100).map { item("e$it", it * 60) }
        assertEquals(ScreenModel.MAX_ITEMS, ScreenModel.select(raw).size)
        val long = ScreenModel.clean("x".repeat(100))
        assertEquals(ScreenModel.MAX_TEXT, long.length)
        assertTrue(long.endsWith("…"))
    }

    @Test fun format() {
        val s = ScreenModel.format("Ilova: Yandex Go", listOf(item("Куда?", 0, edit = true), item("Заказать", 60, click = true), item("15 000 сум", 120)))
        assertEquals("Ilova: Yandex Go\n1. Куда? \u270e\n2. Заказать *\n3. 15 000 сум", s)
    }

    @Test fun tapArgs() {
        assertEquals(TapTarget.Index(3), ScreenModel.parseTap(" 3 "))
        assertEquals(TapTarget.Text("Заказать"), ScreenModel.parseTap("Заказать"))
        assertNull(ScreenModel.parseTap("0"))
        assertNull(ScreenModel.parseTap(" "))
        assertEquals(540 to 1200, ScreenModel.parseXY("540 1200"))
        assertEquals(540 to 1200, ScreenModel.parseXY("540,1200"))
        assertNull(ScreenModel.parseXY("540"))
        assertNull(ScreenModel.parseXY("a b"))
        assertNull(ScreenModel.parseXY("-1 5"))
    }

    @Test fun swipe() {
        assertEquals(SwipeDir.UP, ScreenModel.parseSwipe("yuqori"))
        assertEquals(SwipeDir.DOWN, ScreenModel.parseSwipe("Pastga"))
        assertEquals(SwipeDir.RIGHT, ScreenModel.parseSwipe("o'ng"))
        assertEquals(SwipeDir.LEFT, ScreenModel.parseSwipe("4"))
        assertNull(ScreenModel.parseSwipe("aylana"))
    }

    @Test fun findByText() {
        val items = listOf(item("Заказать такси", 0), item("Заказать", 60), item("Отмена", 120))
        assertEquals(1, ScreenModel.findByText(items, "заказать"))
        assertEquals(2, ScreenModel.findByText(items, "отм"))
        assertEquals(-1, ScreenModel.findByText(items, "yo'q"))
    }
}

class TaxiTest {
    @Test fun places() {
        val p = Taxi.parsePlaces("uy=40.3864,71.7864\nIsh: 40.39, 71.79\nbuzuq\nx=200,1\nuy=1,1\nbozor=40.1;71.2")
        assertEquals(listOf("uy", "ish"), p.map { it.name })
        assertEquals("40.3864", p[0].lat)
        assertEquals("71.79", p[1].lon)
    }

    @Test fun request() {
        val p = Taxi.parsePlaces("uy=40.3864,71.7864\nkatta bozor=40.38,71.79")
        assertEquals(TaxiRequest(p[0], "econom"), Taxi.parseRequest("Uy", p))
        assertEquals(TaxiRequest(p[0], "business"), Taxi.parseRequest("uy business", p))
        assertEquals(TaxiRequest(p[1], "econom"), Taxi.parseRequest("katta bozor", p))
        assertEquals(TaxiRequest(p[1], "comfortplus"), Taxi.parseRequest("katta bozor comfortplus", p))
        assertNull(Taxi.parseRequest("maktab", p))
        assertNull(Taxi.parseRequest("", p))
    }

    @Test fun link() {
        val r = TaxiRequest(TaxiPlace("uy", "40.3864", "71.7864"), "econom")
        assertEquals(
            "https://3.redirect.appmetrica.yandex.com/route?end-lat=40.3864&end-lon=71.7864&tariffClass=econom" +
                "&ref=nokiapult&appmetrica_tracking_id=1178268795219780156",
            Taxi.link(r)
        )
    }

    @Test fun orderButton() {
        fun i(t: String, c: Boolean) = ScreenItem(t, c, false, 0, 0, 10, 10)
        assertEquals(2, Taxi.findOrderButton(listOf(i("Заказать", false), i("Эконом", true), i("заказать", true))))
        assertEquals(-1, Taxi.findOrderButton(listOf(i("Заказать доставку", true))))
        assertEquals(listOf("15 000 сум", "Заказать", "5 мин"),
            Taxi.summary(listOf(i("Куда?", true), i("15 000 сум", false), i("Заказать", true), i("5 мин", false))))
    }
}
