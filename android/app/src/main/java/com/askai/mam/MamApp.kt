package com.askai.mam

import android.app.Application

class MamApp : Application() {
    override fun onCreate() {
        super.onCreate()
        L.init(this)
    }
}
