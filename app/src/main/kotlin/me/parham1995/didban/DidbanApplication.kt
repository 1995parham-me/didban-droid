package me.parham1995.didban

import android.app.Application
import me.parham1995.didban.data.NodeRepository
import me.parham1995.didban.data.Settings
import me.parham1995.didban.monitor.Notifications

class DidbanApplication : Application() {
    lateinit var settings: Settings
        private set
    lateinit var repository: NodeRepository
        private set

    override fun onCreate() {
        super.onCreate()
        settings = Settings(this)
        repository = NodeRepository(settings)
        Notifications.ensureChannels(this)
    }
}
