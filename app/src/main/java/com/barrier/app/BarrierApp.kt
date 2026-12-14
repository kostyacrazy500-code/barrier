package com.barrier.app

import android.app.Application
import com.barrier.app.data.BlockStore
import com.barrier.app.notify.BarrierNotifications

class BarrierApp : Application() {
    override fun onCreate() {
        super.onCreate()
        BlockStore.init(this)
        BarrierNotifications.ensureChannels(this)
    }
}
