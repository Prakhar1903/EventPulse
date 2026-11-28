package com.eventpulse.app

import android.app.Application
import dagger.hilt.android.HiltAndroidApp

@HiltAndroidApp
class EventPulseApplication : Application() {
    override fun onCreate() {
        super.onCreate()
    }
}
