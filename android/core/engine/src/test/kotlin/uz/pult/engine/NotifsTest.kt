package uz.pult.engine

import org.junit.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class NotifsTest {
    private fun n(k: String, t: Long, reply: Boolean = false) = NotifItem(k, "Telegram", "Ali", "salom $k", t, reply)

    @Test fun upsertKeepsNewestFirstAndReplaces() {
        var l = emptyList<NotifItem>()
        l = Notifs.upsert(l, n("a", 1))
        l = Notifs.upsert(l, n("b", 2))
        l = Notifs.upsert(l, n("a", 3))
        assertEquals(listOf("a", "b"), l.map { it.key })
        assertEquals(3, l[0].time)
        repeat(40) { l = Notifs.upsert(l, n("k$it", it.toLong())) }
        assertEquals(Notifs.MAX_KEEP, l.size)
        assertEquals(listOf("b"), Notifs.remove(listOf(n("a", 1), n("b", 2)), "a").map { it.key })
    }

    @Test fun format() {
        val t = (21 * 60 + 40) * 60_000L
        val s = Notifs.format(listOf(n("x", t, true), NotifItem("y", "SMS", "", "Kod: 1234", t, false)), 0)
        assertEquals("1. [Telegram] Ali: salom x (21:40) \u21a9\n2. [SMS] Kod: 1234 (21:40)", s)
        assertEquals("2:05", Notifs.hhmm((21 * 60 + 5) * 60_000L, 5 * 3_600_000L))
    }

    @Test fun parse() {
        assertEquals(3 to "Salom, kelyapman", Notifs.parseReply("3 Salom, kelyapman"))
        assertNull(Notifs.parseReply("3"))
        assertNull(Notifs.parseReply("x salom"))
        assertNull(Notifs.parseReply("0 salom"))
        assertEquals(2, Notifs.parseIndex(" 2 "))
        assertNull(Notifs.parseIndex("0"))
    }
}

class TaxiStatusTest {
    @Test fun statusLines() {
        fun i(t: String) = ScreenItem(t, false, false, 0, 0, 10, 10)
        val items = listOf(
            i("Меню"), i("Водитель едет к вам"), i("3 мин"), i("Chevrolet Cobalt, белый"),
            i("01 A 123 BC"), i("15 000 сум"), i("Связаться"), i("Отменить"),
        )
        val s = Taxi.statusLines(items)
        assertEquals(listOf("Водитель едет к вам", "3 мин", "01 A 123 BC", "15 000 сум"), s)
        assertTrue(Taxi.statusLines(listOf(i("Привет"))).isEmpty())
    }
}
