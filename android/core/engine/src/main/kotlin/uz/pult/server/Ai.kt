package uz.pult.server

import java.io.IOException

/** AI sozlamasi: OpenAI ga mos xizmat (odatda Google Gemini, kaliti bepul). */
data class AiSettings(
    val key: String = "",
    val baseUrl: String = "https://generativelanguage.googleapis.com/v1beta/openai",
    val models: List<String> = listOf("gemini-flash-latest", "gemini-2.5-flash", "gemini-2.0-flash"),
)

class Ai(private val settings: () -> AiSettings) {

    private class Turn(val role: String, val text: String)

    private val history = ArrayList<Turn>()

    @Synchronized
    fun reset(): String {
        history.clear()
        return "Yangi suhbat boshlandi."
    }

    /** Kalit qo'yilganini telefonni bezovta qilmasdan tekshirish. */
    fun needKey() {
        if (settings().key.isBlank()) {
            throw ToolError("AI kaliti yo'q. Redmi da PultKoprik > AI ga kalitni yozing (bepul: aistudio.google.com)")
        }
    }

    private fun message(role: String, content: Any) = mapOf("role" to role, "content" to content)

    fun chat(messages: List<Map<String, Any>>, max: Int = MAX_CHARS): String {
        needKey()
        val s = settings()
        var error = "noma'lum"
        for (model in s.models) {
            val body = try {
                Net.post(
                    s.baseUrl.trimEnd('/') + "/chat/completions",
                    mapOf("Content-Type" to "application/json", "Authorization" to "Bearer ${s.key.trim()}"),
                    Json.write(mapOf("model" to model, "messages" to messages)), 50_000, 2 * 1024 * 1024,
                )
            } catch (e: HttpCode) {
                error = when (e.code) {
                    404 -> "model topilmadi: $model"
                    400, 401, 403 -> throw ToolError("AI kaliti noto'g'ri yoki ruxsat yo'q (HTTP ${e.code})")
                    429 -> "AI limiti tugadi, birozdan keyin urining"
                    500, 502, 503, 504 -> "AI serveri band (HTTP ${e.code}), qayta urining"
                    else -> throw ToolError("AI xatosi HTTP ${e.code}")
                }
                continue
            } catch (e: IOException) {
                throw ToolError("AI ga ulanib bo'lmadi (Redmi da internet bormi?)")
            }
            val m = Json.parseOrNull(body).at("choices").at(0).at("message") ?: throw ToolError("AI javobini o'qib bo'lmadi")
            val answer = m.at("content").text().orEmpty()
            return if (answer.length > max) answer.take(max) + "..." else answer
        }
        throw ToolError(error)
    }

    /** Suhbat xotirasisiz bitta savol (ixtiyoriy JPEG base64 bilan). */
    fun once(prompt: String, image: String? = null): String {
        val content: Any = if (image == null) prompt else listOf(
            mapOf("type" to "text", "text" to prompt),
            mapOf("type" to "image_url", "image_url" to mapOf("url" to "data:image/jpeg;base64,$image")),
        )
        return clean(chat(listOf(message("system", SYSTEM), message("user", content))))
    }

    fun ask(q: String): String {
        val before = synchronized(this) { history.map { message(it.role, it.text) } }
        val answer = clean(chat(listOf(message("system", SYSTEM)) + before + message("user", q)))
        synchronized(this) {
            history.add(Turn("user", q))
            history.add(Turn("assistant", answer))
            while (history.size > MAX_HISTORY * 2) history.removeAt(0)
        }
        return answer.ifEmpty { "(bo'sh javob)" }
    }

    /** Uchta tayyor javob (rozi, rad, neytral). */
    fun replies(text: String): String {
        val raw = once(
            "Menga shunday xabar keldi:\n\"\"\"\n${text.take(1500)}\n\"\"\"\nUnga men yuborishim mumkin bo'lgan 3 xil qisqa javob " +
                "yoz (xabar qaysi tilda bo'lsa, o'sha tilda): birinchisi rozi, ikkinchisi rad, uchinchisi neytral. " +
                "Har biri alohida qatorda, raqamsiz, boshqa hech narsa yozma."
        )
        val out = raw.split('\n').map { line ->
            NUMBERED.replace(line, "").trim().trim('"').map { if (it < ' ' || it == '\u007f') ' ' else it }.joinToString("").take(200)
        }.filter { it.isNotEmpty() }
        if (out.isEmpty()) throw ToolError("AI taklif bermadi")
        return out.take(3).mapIndexed { i, t -> "${i + 1}. $t" }.joinToString("\n")
    }

    internal class Plan(val steps: List<Step>, val note: String)

    /** Oddiy gapdan reja: faqat [allowed] dagi buyruqlar, ko'pi bilan 5 ta. */
    internal fun plan(q: String, now: String, allowed: List<Command>, examples: (Command) -> List<String>): Plan {
        val lines = allowed.joinToString("\n") { c ->
            val vs = if (c.arg) examples(c).take(8) else emptyList()
            c.id + " - " + c.title + if (c.arg) " (arg kerak" + (if (vs.isEmpty()) "" else ", masalan: " + vs.joinToString("; ")) + ")" else ""
        }
        val system = "Sen telefonni boshqaruvchi yordamchisan. Hozir: $now. Foydalanuvchi gapini quyidagi buyruqlarga aylantir. " +
            "Faqat JSON qaytar: {\"buyruqlar\":[{\"id\":\"...\",\"arg\":\"...\"}],\"javob\":\"qisqa o'zbekcha izoh\"}. " +
            "Ko'pi bilan 5 ta buyruq. Mos buyruq bo'lmasa buyruqlar bo'sh bo'lsin, javobda sababini yoz.\nBuyruqlar:\n$lines"
        val text = chat(listOf(message("system", system), message("user", q)), 4000)
        val a = text.indexOf('{')
        val b = text.lastIndexOf('}')
        if (a < 0 || b <= a) return Plan(emptyList(), clean(text))
        val d = Json.parseOrNull(text.substring(a, b + 1)) as? Map<*, *> ?: return Plan(emptyList(), "")
        val byId = allowed.associateBy { it.id }
        val steps = d["buyruqlar"].items().orEmpty().mapNotNull { x ->
            val c = byId[x.at("id").text()] ?: return@mapNotNull null
            val arg = x.at("arg")?.toString().orEmpty().trim()
            if (!isText(arg) || c.arg && arg.isEmpty()) null else Step(c.id, if (c.arg) arg else "")
        }
        return Plan(steps.take(5), clean(d["javob"]?.toString().orEmpty()))
    }

    companion object {
        private const val MAX_CHARS = 700
        private const val MAX_HISTORY = 10
        private val NUMBERED = Regex("^[ \t]*(?:[0-9]+[.)]|[-\u2022])[ \t]*")
        private val MARKS = Regex("[*#`_]{1,3}")
        private val GAPS = Regex("\n{3,}")
        private const val SYSTEM = "Sen NokiaPult yordamchisisan. Foydalanuvchi eski Nokia telefonidan yozmoqda: ekran kichik. " +
            "O'zbek tilida (lotin), qisqa va aniq javob ber, 500 belgidan oshirma. Markdown, jadval va emoji ishlatma."

        /** Nokia ekrani uchun: bezak belgilarisiz. */
        internal fun clean(t: String): String = GAPS.replace(MARKS.replace(t.replace("\r", ""), ""), "\n\n").trim()
    }
}
