package uz.pult.server

import java.io.File
import java.net.InetAddress
import java.net.ServerSocket
import java.nio.file.Files
import java.util.Calendar
import java.util.TimeZone
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import kotlin.concurrent.thread
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.Timeout
import uz.pult.engine.PultProtocol

/** Ilova serverining o'z xatti-harakati: PIN, takror so'rov, qulf, eslatmalar, kompyuter qo'shilishi. */
class ServerTest {
    /** Tashqi dastur javob bermay qolsa, test osilib turmaydi. */
    @get:Rule
    val limit: Timeout = Timeout.seconds(90)

    private val folder = Files.createTempDirectory("server").toFile()
    private val dir = File(System.getProperty("server.dir").orEmpty())
    private val commands = Catalog.parse(File(dir, "pult-termux.json").readText())
    private var now = 1_800_000_000_000L
    private val seen = ArrayList<String>()
    private val happened = ArrayList<Happened>()
    private var extra: Extra? = null
    private var pin = "k7m29q"
    private var work: (String, String) -> String = { a, v -> "OK\n$a $v".trimEnd() }

    private val server = PultServer(
        pin = { pin }, commands = { commands },
        phone = { a, v -> synchronized(seen) { seen.add("$a $v".trim()) }; work(a, v) },
        notes = Notes(ListFile(File(folder, "n.json"))),
        reminders = Reminders(ListFile(File(folder, "r.json")), clock = { now }, zone = { TimeZone.getTimeZone("Asia/Samarkand") }),
        ai = Ai { AiSettings() }, extra = { extra }, happened = { happened.add(it) }, clock = { now },
    )
    private val door = server.Door()

    private fun code(d: PultServer.Door = door) = d.answer("/api/nonce").removePrefix("OK ")
    private fun path(id: String, arg: String = "", n: String = code(), p: String = pin) =
        PultProtocol.runPath(id, arg, n, PultProtocol.sign(p, n, id, arg))

    @Test
    fun commandIsDoneOnceEvenWhenNokiaRepeatsIt() {
        val p = path("fonar_on")
        assertEquals("OK\nkod=0\ntorch_on", door.answer(p))
        assertEquals("ulanish uzilib, qayta so'ralsa", "OK\nkod=0\ntorch_on", door.answer(p))
        assertEquals(listOf("torch_on"), seen)
        assertEquals("buzilgan imzo", "ERR PIN noto'g'ri yoki kod eskirgan", door.answer(p.dropLast(1) + "0"))
        assertEquals(listOf("torch_on"), seen)
    }

    @Test
    fun repeatedRequestWaitsForTheFirstOne() {
        val go = CountDownLatch(1)
        val times = AtomicInteger()
        work = { _, _ -> times.incrementAndGet(); go.await(5, TimeUnit.SECONDS); "OK\ntayyor" }
        val p = path("ekran_rasm")
        val answers = ArrayList<String>()
        val all = (1..3).map { thread { val a = door.answer(p); synchronized(answers) { answers.add(a) } } }
        Thread.sleep(150)
        go.countDown()
        all.forEach { it.join(5000) }
        assertEquals(List(3) { "OK\nkod=0\ntayyor" }, answers)
        assertEquals(1, times.get())
    }

    @Test
    fun nextCodeComesWithTheAnswer() {
        val n = code()
        val body = door.answer(path("batareya", n = n) + "&r=1")
        assertTrue(body, body.startsWith("N ") && body.endsWith("\nOK\nkod=0\nbattery"))
        val next = body.substringBefore('\n').substring(2)
        assertEquals("OK\nkod=0\nbattery", door.answer(path("batareya", n = next)))
    }

    @Test
    fun wrongPinLocksOnlyItsOwnDoor() {
        val other = server.Door()
        repeat(4) { assertTrue(door.answer(path("info", p = "xato")).startsWith("ERR PIN")) }
        assertEquals("OK\nkod=0\ninfo", door.answer(path("info")))          // to'g'risi hisobni nolga tushiradi
        repeat(5) { door.answer(path("info", p = "xato")) }
        assertEquals("ERR blok: ko'p noto'g'ri PIN, keyinroq urining", door.answer("/api/nonce"))
        assertEquals(9, happened.count { it == Happened.WrongPin })
        assertEquals("OK\nkod=0\ninfo", other.answer(path("info", n = code(other))))
        now += 600_001
        assertEquals("OK\nkod=0\ninfo", door.answer(path("info")))
        repeat(5) { door.answer(path("info", p = "xato")) }
        door.forgive()                                                        // PIN almashtirildi
        assertEquals("OK\nkod=0\ninfo", door.answer(path("info")))
    }

    @Test
    fun codeGetsOld() {
        val p = path("info")
        now += 121_000
        assertTrue(door.answer(p).startsWith("ERR PIN"))
        pin = ""
        assertTrue("PIN qo'yilmagan bo'lsa hech kim kira olmaydi", door.answer(path("info")).startsWith("ERR PIN"))
    }

    @Test
    fun strangeRequests() {
        for (p in listOf("/api/run", "/api/list", "/api/run?c=&a=&n=&s=", "/api/run?c=%zz", "/api/list?n=1&n=2")) {
            assertTrue(p, door.answer(p).startsWith("ERR "))
        }
        assertEquals("ERR topilmadi", door.answer("/api/boshqa"))
        assertEquals("OK NokiaPult 3.0", door.answer("/api/ping"))
    }

    private fun at(text: String): String = server.reminders.parse(text).let { server.reminders.time(it) + " " + it.text }

    @Test
    fun reminderTimes() {
        val c = Calendar.getInstance(TimeZone.getTimeZone("Asia/Samarkand"))
        c.set(2026, Calendar.DECEMBER, 31, 15, 20, 30)
        now = c.timeInMillis
        assertEquals("31.12 15:30 choy", at("10 choy"))
        assertEquals("31.12 17:20 dars", at("2 soat dars"))
        assertEquals("31.12 18:30 dorixona", at("18:30 dorixona"))
        assertEquals("01.01 09:00 bozor", at("9:00 bozor"))
        assertEquals("01.01 18:30 dars", at("ertaga 18:30 dars"))
        assertEquals("har kuni 08:00 dori", at("har kuni 8:00 dori"))
        assertEquals("01.01 15:20 Vaqt bo'ldi", at("1440"))
        for (bad in listOf("", "salom", "0 x", "25:00 x", "9:75 x", "99999 x")) {
            try {
                server.reminders.parse(bad)
                throw AssertionError("qabul qilindi: $bad")
            } catch (e: ToolError) {
                assertTrue(e.text, "masalan" in e.text)
            }
        }
    }

    @Test
    fun dailyReminderComesEveryDay() {
        val r = server.reminders
        r.add("5 choy")
        r.add("har kuni 8:00 dori")
        assertEquals(emptyList<Reminder>(), r.due())
        now += 24 * 3_600_000L
        assertEquals(setOf("choy", "dori"), r.due().map { it.text }.toSet())
        assertEquals(listOf("dori"), r.all().map { it.text })
        assertTrue(r.all()[0].at > now)
        now += 3 * 24 * 3_600_000L          // telefon uch kun o'chiq turdi
        assertEquals(1, r.due().size)
        assertTrue(r.all()[0].at in now..now + 24 * 3_600_000L)
        val again = Reminders(ListFile(File(folder, "r.json")))
        assertEquals(r.all(), again.all())
    }

    @Test
    fun watchTellsOnlyNewThings() {
        work = { a, v -> if (a == "notif_new") "OK\nSEQ 50" + (if (v == "7") "\n[Telegram] Ali: salom" else "") else "OK" }
        val w = commands.first { it.id == "kuzat" }
        val first = resultText(server.execute(w, "0.0"))
        assertTrue(first, first.startsWith("SEQ 50."))
        server.event("[Eslatma] choy")
        val b = first.substringAfter('.')
        assertEquals("[Telegram] Ali: salom\n[Eslatma] choy", resultText(server.execute(w, "7.$b")).substringAfter('\n'))
        val last = resultText(server.execute(w, "50.$b")).substringBefore('\n').substring(4)
        assertEquals("SEQ $last", resultText(server.execute(w, last)))
        assertTrue("kuzatuv jurnalga yozilmaydi", happened.isEmpty())
    }

    @Test
    fun lostFileIsAnEmptyList() {
        File(folder, "x.json").writeText("{buzuq")
        val n = Notes(ListFile(File(folder, "x.json")))
        assertEquals("Yozuv yo'q", n.list())
        n.add("bir \"ikki\"\n\\")
        assertEquals(listOf("bir \"ikki\"\n\\"), Notes(ListFile(File(folder, "x.json"))).all())
    }

    // ---------------- kompyuter ----------------

    private fun python(config: String): Pair<Process, Int> {
        val port = ServerSocket(0, 1, InetAddress.getLoopbackAddress()).use { it.localPort }
        val conf = Json.parse(File(dir, config).readText()) as Map<*, *>
        val own = File(folder, config)
        own.writeText(Json.write(conf + mapOf("pin" to "pc-pin", "port" to port, "host" to "127.0.0.1")))
        // "-u": birinchi qator darrov kelsin, aks holda u bufer to'lguncha ushlanib qoladi
        val p = ProcessBuilder("python3", "-u", File(dir, "pult.py").path, own.path).redirectErrorStream(true).start()
        val line = p.inputStream.bufferedReader().readLine()
        assertTrue(line, "ishlayapti" in line)
        return p to port
    }

    private fun rows() = code().let { n -> door.answer("/api/list?n=$n&s=" + PultProtocol.sign(pin, n, "list", "")) }.split('\n')

    @Test
    fun computerCommandsJoinTheList() {
        assumeTrue(File("/usr/bin/python3").exists())
        val alone = rows()
        val (p, port) = python("pult.json")
        try {
            // "127.0.0.2" - sinov kompyuterining o'zi, lekin ilova uchun boshqa qurilma kabi ko'rinadi
            extra = Extra("http://localhost.localdomain:$port".takeIf { resolves("localhost.localdomain") } ?: "http://[::ffff:127.0.0.1]:$port", "pc-pin")
            val all = rows()
            assertEquals(alone, all.take(alone.size))
            val more = all.drop(alone.size).map { it.split('\t') }
            val ids = more.map { it[0] }
            assertTrue(ids.toString(), "qulf" in ids && "pc_ovoz_up" in ids && "ob_havo" !in ids && "pc_ob_havo" !in ids && "brauzer" !in ids)
            assertEquals("Kompyuter", more.first { it[0] == "qulf" }[3])
            assertEquals("PC Ovoz", more.first { it[0] == "pc_ovoz_up" }[3])
            assertTrue(seen.toString(), seen.none { "volume" in it })
            val body = door.answer(path("yop", "???"))
            assertNotEquals("ERR buyruq topilmadi", body)
            assertEquals("ERR buyruq topilmadi", door.answer(path("yoq_buyruq")))
            assertTrue(extra!!.check() > 20)
        } finally {
            p.destroy()
        }
        now += 1000
        val t = System.currentTimeMillis()
        assertEquals("kompyuter o'chiq", alone, rows())
        assertTrue(door.answer(path("qulf")).startsWith("ERR kompyuter javob bermadi"))
        assertTrue(System.currentTimeMillis() - t < 6000)
    }

    private fun resolves(host: String) = try {
        InetAddress.getByName(host).isLoopbackAddress
    } catch (e: java.net.UnknownHostException) {
        false
    }

    @Test
    fun termuxOnThisPhoneAddsOnlyItsOwn() {
        assumeTrue(File("/usr/bin/python3").exists())
        val alone = rows()
        val (p, port) = python("pult-termux.json")
        try {
            extra = Extra("http://127.0.0.1:$port/", "pc-pin")
            assertEquals(listOf("termux", "skript"), rows().drop(alone.size).map { it.split('\t')[0] })
            val body = door.answer(path("termux"))
            assertTrue(body, body.startsWith("OK\nkod=0\n"))
            extra = Extra("http://127.0.0.1:$port/", "boshqa")
            assertEquals(alone, rows())
            try {
                extra!!.check()
                throw AssertionError("xato PIN qabul qilindi")
            } catch (e: ToolError) {
                assertTrue(e.text, "PIN" in e.text)
            }
        } finally {
            p.destroy()
        }
    }

    @Test
    fun jsonReadsAndWrites() {
        val t = "{\"a\":[1,-2.5,true,false,null,\"x\\n\\u0041\\\"\"],\"b\":{}}"
        val v = Json.parse(t)
        assertEquals(v, Json.parse(Json.write(v)))
        assertEquals(1, v.at("a").at(0).int())
        for (bad in listOf("", "{", "[1,]", "{\"a\"}", "tru", "\"x", "1 2", "{\"a\":1,}", "[".repeat(5000))) assertEquals(bad.take(9), null, Json.parseOrNull(bad))
    }

    @Test
    fun privateAddressesAreClosed() {
        fun open(a: String) = Urls.isPublic(InetAddress.getByName(a))
        for (a in listOf("127.0.0.1", "10.1.2.3", "192.168.1.5", "172.16.0.1", "169.254.1.1", "100.64.0.1", "0.0.0.0", "224.0.0.1", "::1", "fe80::1", "fd00::1",
            "64:ff9b::192.168.1.1", "::ffff:10.0.0.1")) assertFalse(a, open(a))
        for (a in listOf("8.8.8.8", "172.32.0.1", "100.128.0.1", "2a00:1450::1", "64:ff9b::8.8.8.8")) assertTrue(a, open(a))
    }
}
