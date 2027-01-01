package io.github.muhrafitriandi.sample

import android.app.Application

class SampleApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        startDevTools(this)
    }
}
