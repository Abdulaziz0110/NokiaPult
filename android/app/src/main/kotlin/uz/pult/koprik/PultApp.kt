package uz.pult.koprik

import android.app.Application

open class PultApp : Application() {
    lateinit var container: AppContainer
        private set

    protected open fun create(): AppContainer = AppContainer(this)

    override fun onCreate() {
        super.onCreate()
        container = create()
        container.problems.watchCrashes()
        container.alarms.plan(container.reminders.all())
    }
}
