package uz.pult.engine

import org.junit.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * Kutilgan qiymatlar Python (hashlib, pult.py) dan olingan va Nokia PultCoreTest da ham xuddi shu -
 * shuning uchun uchala tomon (server, Nokia, Android) bir xil imzo hisoblaydi.
 */
class PultProtocolTest {
    @Test fun sha1Vectors() {
        assertEquals("a9993e364706816aba3e25717850c26c9cd0d89d", PultProtocol.sha1Hex("abc"))
        assertEquals("da39a3ee5e6b4b0d3255bfef95601890afd80709", PultProtocol.sha1Hex(""))
        assertEquals("e4628f81f6bd0a7f80c16bc7e32afee4ddb1b182", PultProtocol.sha1Hex("o‘zbek я"))
    }

    @Test fun signMatchesPython() {
        assertEquals("74f551455a32612be72ec653bbb559c3f238b88b", PultProtocol.sign("5829", "9f1c", "xabar", "Salom o'rtoq"))
    }

    @Test fun urlEncode() {
        assertEquals("Ha%20%2B%20yo%27q", PultProtocol.urlEncode("Ha + yo'q"))
        assertEquals("a-b_c.d~", PultProtocol.urlEncode("a-b_c.d~"))
        assertEquals("%D1%8F", PultProtocol.urlEncode("я"))
    }

    @Test fun runPath() {
        assertEquals("/api/run?c=xabar&a=Ha%20o%27q&n=n1&s=SIG", PultProtocol.runPath("xabar", "Ha o'q", "n1", "SIG"))
    }

    @Test fun responses() {
        assertEquals("abc123", PultProtocol.parseNonce("OK abc123\n"))
        assertNull(PultProtocol.parseNonce("ERR blok"))
        assertTrue(PultProtocol.isOk("OK\nkod=0"))
        assertFalse(PultProtocol.isOk("ERR x"))
        assertEquals("kod=0\nsalom", PultProtocol.payload("OK\nkod=0\nsalom"))
        assertEquals("PIN noto'g'ri", PultProtocol.errorText("ERR PIN noto'g'ri"))
    }

    @Test fun validation() {
        assertTrue(PultProtocol.isArgValid("Salom o'rtoq, 12:30 +5 -1 a_b."))
        assertFalse(PultProtocol.isArgValid("a;b"))
        assertFalse(PultProtocol.isArgValid("x".repeat(101)))
        assertTrue(PultProtocol.isIdValid("ovoz_up-2"))
        assertFalse(PultProtocol.isIdValid("a b"))
        assertFalse(PultProtocol.isIdValid(""))
    }
}

class BtProtocolTest {
    @Test fun uuidMatchesNokia() {
        assertEquals("6e6f6b6961706f6c7400000000000001", BtProtocol.SERVICE_UUID.replace("-", ""))
    }

    @Test fun parseRequest() {
        assertEquals("/api/nonce", BtProtocol.parseRequest("GET /api/nonce\n"))
        assertEquals("/api/ping", BtProtocol.parseRequest("GET /api/ping\r\n"))
        assertEquals("/api/run?c=salom&a=&n=ab12&s=ff00", BtProtocol.parseRequest("GET /api/run?c=salom&a=&n=ab12&s=ff00"))
        assertEquals("/api/run?c=x&a=Ha%20o%27q&n=n&s=s", BtProtocol.parseRequest("GET /api/run?c=x&a=Ha%20o%27q&n=n&s=s"))
        assertNull(BtProtocol.parseRequest("GET /admin"))
        assertNull(BtProtocol.parseRequest("POST /api/run"))
        assertNull(BtProtocol.parseRequest("GET /api/run?c=a b"))
        assertNull(BtProtocol.parseRequest("GET /api/../etc"))
        assertNull(BtProtocol.parseRequest("GET http://evil/api/ping"))
    }

    @Test fun frame() {
        assertContentEquals("6\nOK abc".toByteArray(), BtProtocol.frame("OK abc"))
        // UTF-8: uzunlik baytlarda (o' -> o’ 3 bayt)
        assertContentEquals("4\no’".toByteArray(Charsets.UTF_8), BtProtocol.frame("o’"))
        assertContentEquals("0\n".toByteArray(), BtProtocol.frame(""))
    }

    @Test fun commandOf() {
        assertEquals("salom", BtProtocol.commandOf("/api/run?c=salom&a=&n=1&s=2"))
        assertNull(BtProtocol.commandOf("/api/nonce"))
        assertNull(BtProtocol.commandOf("/api/run?a=1"))
    }
}

class SmsProtocolTest {
    @Test fun buildMatchesNokiaAndPython() {
        assertEquals("NP1 7 xabar 702894eb64f2 Salom o'rtoq", SmsProtocol.build("qwerty77", 7, "xabar", "Salom o'rtoq"))
        assertEquals("NP1 1 ping dd29df102d9f", SmsProtocol.build("qwerty77", 1, "ping", ""))
        assertEquals("NP1 1 salom 6fe8fdb3a7f1", SmsProtocol.build("qwerty77", 1, "salom", ""))
    }

    @Test fun parseOk() {
        val p = SmsProtocol.parse("NP1 7 xabar 702894eb64f2 Salom o'rtoq")
        assertIs<SmsParse.Ok>(p)
        assertEquals(SmsCommand(7, "xabar", "702894eb64f2", "Salom o'rtoq"), p.command)
        val q = SmsProtocol.parse("  NP1 1 ping dd29df102d9f  ")
        assertIs<SmsParse.Ok>(q)
        assertEquals("", q.command.arg)
    }

    @Test fun parseRejects() {
        assertEquals(SmsParse.NotOurs, SmsProtocol.parse("Salom, qalaysan?"))
        assertEquals(SmsParse.Malformed, SmsProtocol.parse("NP1 x salom 702894eb64f2"))
        assertEquals(SmsParse.Malformed, SmsProtocol.parse("NP1 0 salom 702894eb64f2"))
        assertEquals(SmsParse.Malformed, SmsProtocol.parse("NP1 5 sal;om 702894eb64f2"))
        assertEquals(SmsParse.Malformed, SmsProtocol.parse("NP1 5 salom 702894"))
        assertEquals(SmsParse.Malformed, SmsProtocol.parse("NP1 5 salom 702894eb64f2 a;b"))
        assertEquals(SmsParse.Malformed, SmsProtocol.parse("NP1 5"))
    }

    @Test fun verify() {
        val ok = (SmsProtocol.parse("NP1 7 xabar 702894eb64f2 Salom o'rtoq") as SmsParse.Ok).command
        assertEquals(SmsVerdict.OK, SmsProtocol.verify(ok, "qwerty77", 6))
        assertEquals(SmsVerdict.OLD_COUNTER, SmsProtocol.verify(ok, "qwerty77", 7))
        assertEquals(SmsVerdict.BAD_SIGNATURE, SmsProtocol.verify(ok, "boshqaPIN", 0))
        assertEquals(SmsVerdict.BAD_SIGNATURE, SmsProtocol.verify(ok.copy(arg = "Boshqa"), "qwerty77", 0))
        assertEquals(SmsVerdict.BAD_SIGNATURE, SmsProtocol.verify(ok, "", 0))
    }

    @Test fun phones() {
        assertTrue(SmsProtocol.phoneMatches("+998901234567", ""))
        assertTrue(SmsProtocol.phoneMatches("+998901234567", "901234567"))
        assertTrue(SmsProtocol.phoneMatches("8901234567", "+998 90 123-45-67, +998911111111"))
        assertFalse(SmsProtocol.phoneMatches("+998907777777", "+998901234567"))
        assertFalse(SmsProtocol.phoneMatches("Beeline", "+998901234567"))
    }

    @Test fun reply() {
        assertEquals("salom: kod=0\nsalom dunyo", SmsProtocol.reply("salom", "OK\nkod=0\nsalom dunyo", "OK", "XATO: "))
        assertEquals("salom: XATO: PIN", SmsProtocol.reply("salom", "ERR PIN", "OK", "XATO: "))
        assertEquals("x: OK", SmsProtocol.reply("x", "OK\n", "OK", "XATO: "))
        val long = SmsProtocol.reply("x", "OK\n" + "a".repeat(1000), "OK", "XATO: ", maxLen = 50)
        assertEquals(50, long.length)
        assertTrue(long.endsWith("..."))
    }
}
