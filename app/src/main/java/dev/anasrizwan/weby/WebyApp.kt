package dev.anasrizwan.weby

import android.app.Application
import dev.anasrizwan.weby.core.DataStore
import dev.anasrizwan.weby.crash.CrashReporter
import dev.anasrizwan.weby.core.MessageStore
import dev.anasrizwan.weby.core.Prefs
import dev.anasrizwan.weby.service.Notifs
import dev.anasrizwan.weby.update.UpdateWorker

class WebyApp : Application() {
    override fun onCreate() {
        super.onCreate()
        CrashReporter.install(this)
        Prefs.init(this)
        DataStore.init(this)
        MessageStore.init(this)
        Notifs.createChannels(this)
        UpdateWorker.schedule(this)
    }
}
