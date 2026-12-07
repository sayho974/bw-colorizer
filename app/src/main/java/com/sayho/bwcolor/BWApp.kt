package com.sayho.bwcolor

import android.app.Application

class BWApp : Application() {
    override fun onCreate() {
        super.onCreate()
        CrashReporter.install(this)
        Thread { CrashReporter.checkPreviousExit(this) }.start()
    }
}
