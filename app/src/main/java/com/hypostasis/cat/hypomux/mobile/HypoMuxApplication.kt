package com.hypostasis.cat.hypomux.mobile

import android.app.Application
import com.hypostasis.cat.hypomux.mobile.di.AppContainer

class HypoMuxApplication : Application() {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
    }
}
