package uz.pult.server

/** Rejim qadami: buyruq va uning matni. */
data class Step(val id: String, val arg: String)

/** Nokia ro'yxatidagi bitta buyruq. Turi: telefon amali, AI, internet vositasi yoki qadamlar (rejim). */
data class Command(
    val id: String,
    val title: String,
    val group: String,
    val phone: String? = null,
    val ai: String? = null,
    val tool: String? = null,
    val steps: List<Step> = emptyList(),
    val prompt: String = "",
    val arg: Boolean = false,
    val variants: List<String> = emptyList(),
    val variantsFrom: String? = null,
    /** AI o'zi bajara oladigan xavfsiz buyruq. */
    val agent: Boolean = false,
) {
    /** Nokia ning maxsus oynalari uchun: ro'yxatda ko'rinmaydi. */
    val inner: Boolean get() = group == INNER

    companion object {
        const val INNER = "~"
        const val MODES = "Rejimlar"
    }
}

object Catalog {
    private fun idOk(s: String) = s.length in 1..32 && s.all { it in 'a'..'z' || it in 'A'..'Z' || it in '0'..'9' || it == '_' || it == '-' }

    /** Ro'yxat faylidan (server/pult-termux.json bilan bir xil). Termux ning o'z buyruqlari ("run") bu yerda ishlamaydi. */
    fun parse(json: String): List<Command> {
        val all = Json.parse(json).at("commands") as? Map<*, *> ?: return emptyList()
        return all.mapNotNull { (k, c) ->
            val id = k.toString()
            if (!idOk(id) || c.at("run") != null) return@mapNotNull null
            Command(
                id = id,
                title = line(c.at("title").text() ?: id),
                group = (c.at("group").text() ?: "Boshqa").replace('\t', ' ').take(20).ifEmpty { "Boshqa" },
                phone = c.at("koprik").text(),
                ai = c.at("ai").text(),
                tool = c.at("tool").text(),
                steps = c.at("steps").items().orEmpty().map { Step(it.at(0).text().orEmpty(), it.at(1).text().orEmpty()) },
                prompt = c.at("prompt").text().orEmpty(),
                arg = c.at("arg") == true,
                variants = c.at("variants").items().orEmpty().mapNotNull { v -> v.text()?.let(::line)?.takeIf { it.isNotEmpty() } }.take(30),
                variantsFrom = c.at("variants_from").text(),
                agent = c.at("agent") == true,
            )
        }
    }

    /** Ro'yxat qatoriga xavfsiz matn: 40 belgigacha, ajratgichlarsiz. */
    fun line(s: String): String = s.replace('\t', ' ').replace('|', ' ').trim().take(40)
}

/** Buyruq natijasi: Nokia ga "OK\n..." yoki "ERR ..." bo'lib boradi. */
internal fun good(text: String): String = "OK\nkod=0" + if (text.isEmpty()) "" else "\n$text"
internal fun isGood(body: String): Boolean = body == "OK" || body.startsWith("OK\n")

/** Natija matni: "kod=0" belgisisiz (telefon ekranida ko'rsatish uchun). */
fun resultText(body: String): String = when {
    body.startsWith("ERR ") -> body.substring(4)
    isGood(body) -> body.drop(3).let { if (it == "kod=0") "" else it.removePrefix("kod=0\n") }
    else -> body
}

fun resultOk(body: String): Boolean = isGood(body)
