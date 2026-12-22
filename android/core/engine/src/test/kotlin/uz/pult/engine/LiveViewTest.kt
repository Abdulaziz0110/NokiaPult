package uz.pult.engine

import org.junit.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class LiveViewTest {
    private fun req(s: String): LiveRequest = assertNotNull(LiveView.parse(s))

    @Test fun parse() {
        val r = req("tap 512 733 0 250 1000 500 240 300")
        assertEquals(LiveRequest(LiveOp.TAP, 512, 733, 0, 250, 1000, 500, 240, 300), r)
        assertEquals(SwipeDir.LEFT, req("swipe 3 0 0 0 1000 1000 240 300").swipe)
        for (bad in listOf(
            "", "tap", "uch 1 1 0 0 1000 1000 240 300", "tap 1001 0 0 0 1000 1000 240 300",
            "tap -1 0 0 0 1000 1000 240 300", "look 0 0 0 0 10 1000 240 300", "look 0 0 0 0 1000 1000 5000 300",
            "swipe 7 0 0 0 1000 1000 240 300", "tap x 0 0 0 1000 1000 240 300", "look 0 0 0 0 1000 1000 240 300 1",
        )) assertNull(LiveView.parse(bad), bad)
    }

    @Test fun cropAndPoint() {
        val r = req("tap 500 1000 0 700 1000 526 240 300")
        assertEquals(Crop(0, 1138, 1080, 1262), LiveView.crop(r, 1080, 2400)) // pastga chiqib ketmaydi
        assertEquals(540 to 2399, LiveView.point(r, 1080, 2400))
        assertEquals(Crop(0, 0, 1080, 2400), LiveView.crop(req("look 0 0 0 0 1000 1000 240 300"), 1080, 2400))
    }

    @Test fun fit() {
        assertEquals(135 to 300, LiveView.fit(1080, 2400, 240, 300))
        assertEquals(240 to 108, LiveView.fit(2400, 1080, 240, 300))
        assertEquals(240 to 280, LiveView.fit(1080, 1262, 240, 300))
        assertEquals(100 to 100, LiveView.fit(100, 100, 240, 300))
        assertEquals("SCR 1080 2400\nIMG QUJD", LiveView.response(1080, 2400, "QUJD"))
    }

    @Test fun camera() {
        assertEquals(CameraRequest(false, 240, 300), CameraRequest.parse(""))
        assertEquals(CameraRequest(true, 240, 300), CameraRequest.parse("old"))
        assertEquals(CameraRequest(false, 720, 720), CameraRequest.parse("orqa 720"))
        assertNull(CameraRequest.parse("yon"))
        assertNull(CameraRequest.parse("orqa 9999"))
        assertNull(CameraRequest.parse("orqa 720 1"))
    }

    @Test fun music() {
        assertEquals(MusicOp.TOGGLE, MusicInfo.parseOp(" toggle "))
        assertNull(MusicInfo.parseOp("stop"))
        assertEquals("ST 1 45\nQo'shiq nomi\nIjrochi\nYouTube",
            MusicInfo.format(true, 45, "Qo'shiq\n nomi", "Ijrochi", "YouTube"))
        assertEquals("ST - 30\n\n\n", MusicInfo.format(null, 30, null, null, null))
    }
}

class NotifWatchTest {
    private fun n(k: String, text: String, time: Long = 5, seq: Long = 0) =
        NotifItem("0|$k|1", "Telegram", "Ali", text, time, true, seq = seq)

    @Test fun seq() {
        val old = listOf(n("a", "salom", seq = 100))
        assertEquals(100, Notifs.nextSeq(old, n("a", "salom"), 100, 900, true)) // matn o'zgarmadi
        assertEquals(900, Notifs.nextSeq(old, n("a", "yangi"), 100, 900, true))
        assertEquals(1001, Notifs.nextSeq(old, n("b", "x"), 1000, 900, true)) // soat orqaga ketsa ham o'sadi
        assertEquals(5, Notifs.nextSeq(old, n("b", "x"), 1000, 900, false)) // qayta ulanishda eski vaqti
    }

    @Test fun newer() {
        val l = listOf(n("org.t", "3", seq = 30), n("android", "tizim", seq = 25), n("org.x", "2", seq = 20), n("org.y", "1", seq = 10))
        assertEquals(listOf("2", "3"), Notifs.newer(l, 10).map { it.text })
        assertEquals(5, Notifs.newer((1..9).map { n("p$it", "$it", seq = it.toLong()) }, 0).size)
        assertEquals("SEQ 30\n[Telegram] Ali: 3", Notifs.formatNew(30, Notifs.newer(l, 20)))
        assertEquals("SEQ 7", Notifs.formatNew(7, emptyList()))
    }

    @Test fun full() {
        val x = n("a", "qisqa", time = 60_000).copy(full = "Ali: 1-xabar\nAli: 2-xabar")
        assertEquals("[Telegram] Ali (0:01)\nAli: 1-xabar\nAli: 2-xabar", Notifs.formatFull(x, 0))
        assertEquals("[Telegram] Ali (0:01)\nqisqa", Notifs.formatFull(x.copy(full = ""), 0))
        assertTrue(Notifs.formatFull(x.copy(full = "z".repeat(5000)), 0).length < 1600)
    }

    @Test fun smsDropsImage() {
        assertEquals("kamera: bajarildi", SmsProtocol.reply("kamera", "OK\nIMG QUJD", "bajarildi", "XATO: "))
    }
}
