package uz.pult.server

import java.io.BufferedReader
import java.io.File
import java.nio.file.Files
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Random
import org.junit.AfterClass
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.BeforeClass
import org.junit.Rule
import org.junit.Test
import org.junit.rules.Timeout

/** Ilovadagi server Python dagi asl server bilan bir xil javob beradimi: bir xil saytlar, bir xil telefon, bir xil buyruqlar. */
class SameAsPythonTest {
    /** Tashqi dastur javob bermay qolsa, test osilib turmaydi. */
    @get:Rule
    val limit: Timeout = Timeout.seconds(90)


    companion object {
        private val dir = File(System.getProperty("server.dir").orEmpty())
        private var python: Process? = null
        private lateinit var out: BufferedReader
        private lateinit var base: String
        private lateinit var server: PultServer
        private lateinit var commands: List<Command>
        private var engines = listOf<String>()

        private fun ask(x: Any): String {
            val p = python ?: error("python yo'q")
            p.outputStream.write((Json.write(x) + "\n").toByteArray())
            p.outputStream.flush()
            return Json.parse(out.readLine()).at("body").text().orEmpty()
        }

        @BeforeClass
        @JvmStatic
        fun start() {
            val script = File("src/test/python/asl.py").absoluteFile
            val p = try {
                ProcessBuilder("python3", "-u", script.path, dir.path).redirectError(ProcessBuilder.Redirect.INHERIT).start()
            } catch (e: java.io.IOException) {
                null
            }
            assumeTrue("python3 kerak", p != null && dir.isDirectory)
            python = p
            out = p!!.inputStream.bufferedReader()
            base = Json.parse(out.readLine()).at("base").text().orEmpty()
            commands = Catalog.parse(File(dir, "pult-termux.json").readText())
            val folder = Files.createTempDirectory("yozuv").toFile()
            val sites = commands.first { it.id == "brauzer" }.variants
            val phone = Phone { a, v -> Net.text("$base/act", listOf("a" to a, "v" to v)) }
            server = PultServer(
                pin = { "k7m29q" }, commands = { commands }, phone = phone,
                notes = Notes(ListFile(File(folder, "n.json"))), reminders = Reminders(ListFile(File(folder, "r.json"))),
                ai = Ai { AiSettings("kalit", base, listOf("yoq-model", "bor-model")) },
                tools = Tools(
                    Tools.Sites("$base/weather", "$base/geocode", "$base/currency", "$base/news", "$base/wiki", "$base/reverse")
                ),
                browser = Browser(object { }.let {
                    Browser.Rules(
                        search = object : AbstractList<String>() {
                            override val size get() = engines.size
                            override fun get(index: Int) = engines[index]
                        },
                        check = { if ("ichki" in it) throw ToolError("ichki manzil ochilmaydi") },
                    )
                }),
                sites = { sites },
                today = { SimpleDateFormat("yyyy-MM-dd HH:mm").format(Date()) },
            )
        }

        @AfterClass
        @JvmStatic
        fun stop() {
            python?.destroyForcibly()
        }
    }

    private fun run(id: String, arg: String = ""): String {
        val c = commands.firstOrNull { it.id == id } ?: return server.run(id, arg)
        return server.execute(c, arg)
    }

    private fun same(id: String, arg: String = "") =
        assertEquals("$id [$arg]", show(ask(mapOf("id" to id, "arg" to arg))), show(run(id, arg).replace(", har kuni 8:00 dori", "")))

    private fun show(s: String) = s.map { if (it < ' ' && it != '\n') "^${('A' + it.code - 1)}" else it.toString() }.joinToString("")

    private fun search(kind: String) {
        val paths = mapOf(
            "ddg" to listOf("/bosh?q=%s", "/ddg?q=%s"), "bing" to listOf("/404?q=%s", "/bing?q=%s"),
            "mbing" to listOf("/mbing?q=%s"), "start" to listOf("/start?q=%s"),
        )
        engines = paths.getValue(kind).map { base + it }
        ask(mapOf("engines" to kind))
    }

    @Test
    fun listIsTheSame() {
        val python = ask(mapOf("list" to 1)).split('\n').filter { !it.startsWith("termux\t") && !it.startsWith("skript\t") }
        val door = server.Door()
        val n = door.answer("/api/nonce").substring(3)
        val mine = door.answer("/api/list?n=$n&s=" + ask(mapOf("sign" to listOf("k7m29q", n, "list", "")))).split('\n')
        assertEquals(python.joinToString("\n"), mine.joinToString("\n"))
        assertTrue(mine.size > 60)
    }

    @Test
    fun phoneCommands() {
        for (c in commands.filter { it.phone != null }) {
            same(c.id, if (c.arg) "3 Salom, o'rtoq" else "")
            same(c.id, if (c.arg) "a\nb" else "ortiqcha")
        }
        same("qayerda")
        same("yoqbuyruq")
        same("yozish", "x".repeat(301))
        for (m in commands.filter { it.steps.isNotEmpty() }) same(m.id)
    }

    @Test
    fun internetTools() {
        for (x in listOf("", "Farg'ona", "fargona", "Farg`ona", "Qo\u2018qon", "xiva", "Yo'qshahar", "Toshkent", "Nukus")) same("ob_havo", x)
        same("valyuta")
        val money = listOf(
            "100 usd", "usd", "1 usd", "500000 som usd", "1 000 000 so'm eur", "250,5 eur", "10 idr", "7 xyz", "usd eur", "100", "12.3.4 usd",
            "som", "1000000 som", "abc def ghi", "0 usd", "999999999999 usd", "1 EUR IDR",
        )
        for (x in money) same("ayirbosh", x)
        same("yangilik")
        for (x in listOf("", "qisqa", "yoq", "Farg'ona viloyati")) same("wiki", x)
    }

    @Test
    fun calculator() {
        val fixed = listOf(
            "2+2*5", "1500000/12", "200+15%", "200-15%", "sqrt(81)", "ildiz(2)", "2^10", "2^-2", "-2^2", "(1+2)*3", "1 500 000 / 12", "7x8", "3(4)",
            "10/3", "1/0", "0/0", "2**200", "100^50", "", "abc", "2+", "((2)", "50%", "200*15%", "1,5+1,5", "10:4", "3\u00d73", "-5+2", "2^0.5", "0.1+0.2",
            "99999999999999999999*99999999", "1/3*3", "5-5", "-0", "+3", "--3", "2*-3", "sqrt(-1)", "0^0", "1000000", "1234567.891", "4^0.5", "2^101",
        )
        for (x in fixed) same("hisob", x)
        val r = Random(7)
        fun num(): String = if (r.nextInt(3) == 0) "${r.nextInt(900) + 1}.${r.nextInt(99)}" else "${r.nextInt(5000) + 1}"
        fun expr(d: Int): String = when {
            d == 0 || r.nextInt(4) == 0 -> num()
            r.nextInt(8) == 0 -> "sqrt(${num()})"
            r.nextInt(8) == 0 -> "${r.nextInt(30) + 1}^${r.nextInt(6)}"
            r.nextInt(6) == 0 -> "-(${expr(d - 1)})"
            else -> "(${expr(d - 1)})${"+-*/"[r.nextInt(4)]}${expr(d - 1)}"
        }
        repeat(400) { same("hisob", expr(3)) }
    }

    @Test
    fun notesAndReminders() {
        same("yozuvlar")
        for (x in listOf("Non olish", " sut ", "", "o'qish")) same("yozuv", x)
        same("yozuvlar")
        for (x in listOf("2", "9", "x", "0", "")) same("yozuv_ochir", x)
        same("yozuvlar")
        same("eslatmalar")
        for (x in listOf("23:59 dorixona", "0:01 uyqu", "00:30", "salom", "25:00 x", "0", "99999", "")) same("eslat", x)
        same("eslatmalar")
        for (x in listOf("1", "7", "a")) same("eslatma_ochir", x)
        same("eslatmalar")
    }

    @Test
    fun ai() {
        for (x in listOf("Salom, *qalaysan*?", "ikkinchi savol", "", "band server", "kalit xato", "uchinchi \"qo'shtirnoq\" \\ va \u044f")) same("ai", x)
        same("ai_yangi")
        same("ai", "suhbat yangidan")
        for (x in listOf("tarjima_en", "tarjima_ru", "tarjima_uz")) same(x, "Ertaga kelaman")
        same("ai_javob", "1")
        same("xulosa")
        same("koz_ekran")
        same("koz_kamera")
        same("aqlli", "gap yoq")
        val a = ask(mapOf("id" to "aqlli", "arg" to "fonarni yoq"))
        val b = run("aqlli", "fonarni yoq")
        assertEquals(a, b)
        assertTrue(b, "Fonar yoq" in b && "tasdiq" !in b)
    }

    @Test
    fun browser() {
        for (x in listOf("", "/", "/uzun", "/kirill", "/ketish", "/ichkariga", "/js", "/a.jar", "/r.txt", "/react", "/menyu", "/royxat", "/rss", "/yoq", "/o'zbek", "/\u044f")) {
            same("brauzer", if (x.isEmpty()) "" else base + x)
        }
        same("brauzer", "@3 p2")
        same("brauzer", "@3 p99")
        same("brauzer", "@2 1")
        same("brauzer", "@1 1000")
        same("brauzer", "@999 1")
        for (k in listOf("ddg", "bing", "mbing", "start")) {
            search(k)
            same("brauzer", "ob havo \u0431\u0443\u0433\u0443\u043d & 1")
            same("brauzer", "ftp://a.uz/")
        }
        repeat(700) { same("brauzer", "$base/r/$it") }
    }
}
