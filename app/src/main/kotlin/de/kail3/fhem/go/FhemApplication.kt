package de.kail3.fhem.go

import android.app.Application
import dagger.hilt.android.HiltAndroidApp
import de.kail3.fhem.go.core.data.crash.CrashLog
import javax.inject.Inject

@HiltAndroidApp
class FhemApplication : Application() {

    @Inject
    lateinit var crashLog: CrashLog

    override fun onCreate() {
        // Hilt injects the fields here.
        super.onCreate()
        crashLog.install()
    }
}
