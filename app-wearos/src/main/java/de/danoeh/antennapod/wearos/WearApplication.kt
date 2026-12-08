package de.danoeh.antennapod.wearos

import android.app.Application
import de.danoeh.antennapod.wearos.download.PodDBAdapter

class WearApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        PodDBAdapter.init(this)
    }
}
