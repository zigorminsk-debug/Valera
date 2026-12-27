package com.valera

import android.app.Application

class ValeraApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        Config.init(this)
    }
}
