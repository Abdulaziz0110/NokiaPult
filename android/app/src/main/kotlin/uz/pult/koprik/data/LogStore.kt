package uz.pult.koprik.data

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteException
import android.database.sqlite.SQLiteOpenHelper
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class LogEntry(val id: Long, val time: Long, val text: String) {
    /** Bajarilgan buyruq (yoki xatosi), xizmatning o'z xabari emas. */
    val done: Boolean get() = text.startsWith(OK)
    val failed: Boolean get() = text.startsWith(BAD)
    val words: String get() = if (done || failed) text.substring(2) else text

    companion object {
        const val OK = "\u2713 "
        const val BAD = "\u2717 "
    }
}

/** Jurnal: oxirgi 200 ta yozuv. 2.x dagi bazaning o'zi (koprik.db, "log" jadvali), shuning uchun eski yozuvlar ham turadi. */
class LogStore(context: Context) {

    private val helper = object : SQLiteOpenHelper(context.applicationContext, "koprik.db", null, 1) {
        override fun onCreate(db: SQLiteDatabase) {
            db.execSQL("CREATE TABLE IF NOT EXISTS log (id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, time INTEGER NOT NULL, text TEXT NOT NULL)")
        }

        override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit
    }

    private val list = MutableStateFlow<List<LogEntry>>(emptyList())

    /** Eng yangisi boshida. */
    val entries: StateFlow<List<LogEntry>> = list.asStateFlow()

    @Synchronized
    fun load() {
        list.value = try {
            read()
        } catch (e: SQLiteException) {
            emptyList()
        }
    }

    private fun read(): List<LogEntry> =
        helper.readableDatabase.query("log", arrayOf("id", "time", "text"), null, null, null, null, "id DESC", "$KEEP").use { c ->
            val out = ArrayList<LogEntry>(c.count)
            while (c.moveToNext()) out.add(LogEntry(c.getLong(0), c.getLong(1), c.getString(2)))
            out
        }

    @Synchronized
    fun add(text: String, time: Long = System.currentTimeMillis()) {
        try {
            val db = helper.writableDatabase
            val id = db.insert("log", null, ContentValues().apply { put("time", time); put("text", text) })
            db.execSQL("DELETE FROM log WHERE id NOT IN (SELECT id FROM log ORDER BY id DESC LIMIT $KEEP)")
            list.value = (listOf(LogEntry(id, time, text)) + list.value).take(KEEP)
        } catch (e: SQLiteException) {
            // jurnal yozilmasa ham ish to'xtamaydi (xotira to'lgan bo'lishi mumkin)
        }
    }

    /** Hammasini o'chiradi va nima o'chganini qaytaradi: "Qaytarish" uchun. */
    @Synchronized
    fun clear(): List<LogEntry> {
        val old = list.value
        helper.writableDatabase.delete("log", null, null)
        list.value = emptyList()
        return old
    }

    @Synchronized
    fun restore(old: List<LogEntry>) {
        val db = helper.writableDatabase
        for (e in old) {
            db.insertWithOnConflict(
                "log", null, ContentValues().apply { put("id", e.id); put("time", e.time); put("text", e.text) }, SQLiteDatabase.CONFLICT_IGNORE
            )
        }
        list.value = read()
    }

    private companion object {
        const val KEEP = 200
    }
}
