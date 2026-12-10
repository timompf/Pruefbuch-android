package de.servicebuch

import android.app.Application

class SbApp : Application() {
    override fun onCreate() {
        super.onCreate()
        PythonHost.init(this)
        BtTunnel.init(this)
    }
}
