package uz.pult.koprik.update

import java.io.File
import java.io.IOException
import uz.pult.koprik.data.SettingsStore
import uz.pult.server.Json
import uz.pult.server.Notes
import uz.pult.server.Reminder
import uz.pult.server.Reminders

/** Yozuvlar, eslatmalar, rejimlar va sozlamalar bitta faylda. PIN va AI kaliti zaxiraga yozilmaydi. */
class Backup(private val folder: File, private val settings: SettingsStore, private val notes: Notes, private val reminders: Reminders) {

    fun write(): String = Json.write(
        mapOf(
            "app" to APP, "version" to 1, "settings" to settings.export(), "notes" to notes.all(),
            "reminders" to reminders.all().map { mapOf("at" to it.at, "text" to it.text, "daily" to it.daily) },
        )
    )

    /** true - tiklandi; false - bu PultKoprik zaxirasi emas. */
    fun read(text: String, now: Long = System.currentTimeMillis()): Boolean {
        val m = Json.parseOrNull(text) as? Map<*, *> ?: return false
        if (m["app"] != APP) return false
        (m["settings"] as? Map<*, *>)?.let { settings.restore(it) }
        (m["notes"] as? List<*>)?.let { list -> notes.set((notes.all() + list.filterIsInstance<String>()).distinct().take(Notes.MAX)) }
        (m["reminders"] as? List<*>)?.let { list ->
            val old = list.mapNotNull { x ->
                val r = x as? Map<*, *> ?: return@mapNotNull null
                val at = (r["at"] as? Number)?.toLong() ?: return@mapNotNull null
                Reminder(at, r["text"] as? String ?: return@mapNotNull null, r["daily"] == true)
            }.filter { it.daily || it.at > now }
            reminders.set((reminders.all() + old).distinct().take(Reminders.MAX))
        }
        return true
    }

    /** Yangilanishdan oldingi nusxa (oxirgi 3 tasi turadi). */
    fun automatic() {
        try {
            folder.mkdirs()
            File(folder, "zaxira-${System.currentTimeMillis()}.json").writeText(write())
            folder.listFiles().orEmpty().sortedByDescending { it.name }.drop(3).forEach { it.delete() }
        } catch (e: IOException) {
            // joy yo'q: yangilanish baribir ma'lumotga tegmaydi
        }
    }

    private companion object {
        const val APP = "PultKoprik"
    }
}
