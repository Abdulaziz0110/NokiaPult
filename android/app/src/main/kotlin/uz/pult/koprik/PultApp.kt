package uz.pult.koprik

import android.app.Application
import android.content.Context
import android.provider.Settings
import uz.pult.koprik.bt.BridgeService

open class PultApp : Application() {
    lateinit var container: AppContainer
        private set

    protected open fun create(): AppContainer = AppContainer(this)

    override fun onCreate() {
        super.onCreate()
        container = create()
        container.problems.watchCrashes()
        container.alarms.plan(container.reminders.all())
        revive()
    }

    /**
     * Xotira yetmay ilova yopib yuborilgan bo'lsa, ko'prik shu yerda qaytadi: Android 8 va 9 xizmatni o'zi tiklab ulgurmay to'xtatib qo'yadi.
     * Telefon qayta yoqilgan bo'lsa, buni BootReceiver va "o'zi yoqilsin" sozlamasi hal qiladi.
     */
    internal fun revive() {
        val s = container.settings
        if (s.load().wanted && s.boot == boots(this)) BridgeService.start(this)
    }

    companion object {
        /** Telefon necha marta yoqilgan. */
        fun boots(c: Context): Int = Settings.Global.getInt(c.contentResolver, Settings.Global.BOOT_COUNT, 0)
    }
}
