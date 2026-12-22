package uz.pult.engine

import org.junit.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue

class LocalApiTest {
    @Test fun parsesPythonUrlencode() {
        // pult.py: urlencode({"k": "5829", "a": "say", "v": "Salom o'rtoq + 2"})
        val p = LocalApi.parse("GET /act?k=5829&a=say&v=Salom+o%27rtoq+%2B+2 HTTP/1.1")
        assertIs<LocalParse.Ok>(p)
        assertEquals(LocalRequest("5829", "say", "Salom o'rtoq + 2"), p.request)
    }

    @Test fun utf8() {
        val p = LocalApi.parse("GET /act?k=p&a=notify&v=%D0%9F%D1%80%D0%B8%D0%B2%D0%B5%D1%82 HTTP/1.1")
        assertIs<LocalParse.Ok>(p)
        assertEquals("\u041f\u0440\u0438\u0432\u0435\u0442", p.request.value)
    }

    @Test fun missingParams() {
        val p = LocalApi.parse("GET /act HTTP/1.0")
        assertIs<LocalParse.Ok>(p)
        assertEquals(LocalRequest("", "", ""), p.request)
    }

    @Test fun rejects() {
        assertEquals(LocalParse.NotFound, LocalApi.parse("GET /admin HTTP/1.1"))
        assertEquals(LocalParse.BadRequest, LocalApi.parse("POST /act HTTP/1.1"))
        assertEquals(LocalParse.BadRequest, LocalApi.parse("GET /act?v=%ZZ HTTP/1.1"))
        assertEquals(LocalParse.BadRequest, LocalApi.parse("GET /act?v=%4 HTTP/1.1"))
        assertEquals(LocalParse.BadRequest, LocalApi.parse("GET /act?v=" + "x".repeat(401) + " HTTP/1.1"))
        assertEquals(LocalParse.BadRequest, LocalApi.parse(""))
    }

    @Test fun actions() {
        assertEquals(PhoneAction.TORCH_ON, PhoneAction.byId("torch_on"))
        assertTrue(PhoneAction.SAY.needsValue)
        assertFalse(PhoneAction.RING.needsValue)
        assertNull(PhoneAction.byId("rm_rf"))
        // pult-termux.json dagi barcha "koprik" qiymatlari shu ro'yxatda bo'lishi kerak
        val ids = listOf("info", "battery", "torch_on", "torch_off", "ring", "ring_stop", "vibrate", "volume_up",
            "volume_down", "volume_set", "mute", "media_play_pause", "media_next", "media_prev", "notify", "say")
        for (id in ids) assertEquals(id, PhoneAction.byId(id)?.id)
    }

    @Test fun pin() {
        assertTrue(LocalApi.pinMatches("k7m29q", "k7m29q"))
        assertFalse(LocalApi.pinMatches("k7m29", "k7m29q"))
        assertFalse(LocalApi.pinMatches("", ""))
    }

    @Test fun percent() {
        assertEquals(0, LocalApi.parsePercent("0"))
        assertEquals(100, LocalApi.parsePercent(" 100 "))
        assertNull(LocalApi.parsePercent("101"))
        assertNull(LocalApi.parsePercent("-1"))
        assertNull(LocalApi.parsePercent("abc"))
    }

    @Test fun formatting() {
        assertEquals("OK", LocalApi.ok(""))
        assertEquals("OK\nFonar", LocalApi.ok("Fonar"))
        assertEquals("ERR PIN", LocalApi.err("PIN"))
        assertEquals("512 MB", LocalApi.formatMb(512))
        assertEquals("1.5 GB", LocalApi.formatMb(1536))
        assertEquals("3:05", LocalApi.formatUptime(185 * 60_000L, "kun"))
        assertEquals("2 kun 0:07", LocalApi.formatUptime((2 * 24 * 60 + 7) * 60_000L, "kun"))
        val r = String(LocalApi.httpResponse(200, "OK\no\u2019"), Charsets.UTF_8)
        assertTrue(r.startsWith("HTTP/1.0 200 OK\r\n"))
        assertTrue(r.contains("Content-Length: 7\r\n"))
        assertTrue(r.endsWith("\r\n\r\nOK\no\u2019"))
    }
}
