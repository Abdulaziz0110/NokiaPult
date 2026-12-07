package uz.pult.koprik

import android.content.Context
import androidx.room.Room
import uz.pult.koprik.data.LogDb
import uz.pult.koprik.data.LogRepository
import uz.pult.koprik.data.SettingsStore
import uz.pult.koprik.net.PultClient

/** Qo'lda DI: ilova bo'ylab yagona obyektlar. */
class AppContainer(context: Context) {
    private val appContext = context.applicationContext

    val settings = SettingsStore(appContext)

    private val db: LogDb = Room.databaseBuilder(appContext, LogDb::class.java, "koprik.db").build()

    val log = LogRepository(db.logDao())

    val client = PultClient { settings.load().serverUrl }
}
