package uz.pult.koprik.data

import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.RoomDatabase
import kotlinx.coroutines.flow.Flow

@Entity(tableName = "log")
data class LogEntry(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val time: Long,
    val text: String,
)

@Dao
interface LogDao {
    @Insert
    fun insert(entry: LogEntry): Long

    @Query("DELETE FROM log WHERE id NOT IN (SELECT id FROM log ORDER BY id DESC LIMIT 200)")
    fun trim()

    @Query("SELECT * FROM log ORDER BY id DESC LIMIT 50")
    fun recent(): Flow<List<LogEntry>>

    @Query("DELETE FROM log")
    fun clear()
}

@Database(entities = [LogEntry::class], version = 1, exportSchema = false)
abstract class LogDb : RoomDatabase() {
    abstract fun logDao(): LogDao
}

/** Jurnal. add() fon oqimidan chaqiriladi (Bluetooth, worker). */
class LogRepository(private val dao: LogDao) {
    val recent: Flow<List<LogEntry>> = dao.recent()

    fun add(text: String) {
        dao.insert(LogEntry(time = System.currentTimeMillis(), text = text))
        dao.trim()
    }

    fun clear() = dao.clear()
}
