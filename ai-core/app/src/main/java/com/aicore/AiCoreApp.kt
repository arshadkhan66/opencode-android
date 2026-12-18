package com.aicore

import android.app.Application
import com.aicore.di.AppContainer

/**
 * Application entry point for AI Core.
 * Holds the manual DI container. No secrets are stored in source.
 */
class AiCoreApp : Application() {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
    }
}
