package uz.pult.koprik.data

import android.content.Context
import uz.pult.server.Catalog
import uz.pult.server.Command

/** Buyruq ishlashi uchun telefonda nima yoqilgan bo'lishi kerak. */
enum class Need { NOTHING, SCREEN, MESSAGES, PLACE, CAMERA, AI, TAXI }

/** Buyruqlar ro'yxati: tayyorlari + foydalanuvchining rejimlari - yashirilganlari. */
class CommandBook(context: Context, private val settings: SettingsStore, private val full: Boolean) {

    private val ready: List<Command> = Catalog.parse(context.assets.open("buyruqlar.json").bufferedReader().use { it.readText() })
        .filter { full || need(it) in setOf(Need.NOTHING, Need.AI) && it.ai !in FULL_AI }

    /** Tayyor rejimlar; shu versiyada yo'q buyruqlar (ekran, taksi) ulardan olinadi. */
    val readyModes: List<Mode> = ready.filter { it.steps.isNotEmpty() }
        .map { m -> Mode(m.id, m.title, m.steps.filter { s -> ready.any { it.id == s.id } }) }.filter { it.steps.isNotEmpty() }

    /** Nokia brauzerining tayyor saytlari. */
    val readySites: List<String> = ready.firstOrNull { it.tool == "web" }?.variants.orEmpty()

    fun modes(s: AppSettings = settings.load()): List<Mode> = s.modes ?: readyModes

    /** Ilovada ko'rinadigan hamma buyruq. */
    fun all(s: AppSettings = settings.load()): List<Command> {
        val own = modes(s).filter { it.steps.isNotEmpty() }.map {
            Command(it.id, Catalog.line(it.title), Command.MODES, steps = it.steps, agent = true)
        }
        val at = ready.indexOfFirst { it.steps.isNotEmpty() }.let { if (it < 0) ready.size else it }
        return ready.subList(0, at) + own + ready.subList(at, ready.size).filter { it.steps.isEmpty() }
    }

    /** Nokia ga boradiganlari. */
    fun shown(): List<Command> = settings.load().let { s -> all(s).filter { it.id !in s.hidden } }

    companion object {
        private val SCREEN = setOf(
            "screen", "tap", "tap_xy", "swipe", "type", "back", "home", "recents", "notifications", "quick_settings", "lock", "screenshot",
            "open_app", "screen_image", "live",
        )
        private val FULL_AI = setOf("eye_screen", "eye_camera", "inbox", "replies")

        fun need(c: Command): Need = when {
            c.ai == "eye_camera" || c.phone == "camera" -> Need.CAMERA
            c.tool == "where" || c.phone == "location" -> Need.PLACE
            c.ai != null -> Need.AI
            c.phone == null -> Need.NOTHING
            c.phone in SCREEN -> Need.SCREEN
            c.phone.orEmpty().startsWith("notif_") -> Need.MESSAGES
            c.phone.orEmpty().startsWith("taxi") -> Need.TAXI
            else -> Need.NOTHING
        }
    }
}
