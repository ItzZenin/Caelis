package com.caelis.app

import android.app.Application
import com.caelis.app.agent.Notify
import com.caelis.app.agent.Scheduler

class CaelisApp : Application() {
    override fun onCreate() {
        super.onCreate()
        Notify.createChannels(this)
        Scheduler.scheduleAll(this)
    }
}
