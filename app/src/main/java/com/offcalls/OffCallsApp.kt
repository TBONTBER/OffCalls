package com.offcalls

import android.app.Application
import com.offcalls.data.AppData
import com.offcalls.notify.CallNotificationHelper

/**
 * Application entry. One-time setup: register the heads-up notification channel and wire the
 * data layer ([AppData.init] only builds objects — no disk I/O on the main thread; the one-time
 * IO start-up is [AppData.ensureReady]). Everything else stays lazy / on-demand per PRD §6.2.
 */
class OffCallsApp : Application() {
    override fun onCreate() {
        super.onCreate()
        CallNotificationHelper.ensureChannel(this)
        AppData.init(this)
    }
}
