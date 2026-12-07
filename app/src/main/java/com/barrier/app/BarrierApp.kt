package com.barrier.app

import android.app.Application
import com.barrier.app.data.BlockStore

class BarrierApp : Application() {
    override fun onCreate() {
        super.onCreate()
        BlockStore.init(this)
    }
}
