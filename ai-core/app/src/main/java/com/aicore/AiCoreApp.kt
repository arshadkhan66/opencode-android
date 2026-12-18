package com.aicore

import android.app.Application

/**
 * Application entry point for AI Core.
 *
 * Manual dependency injection will be wired here in later phases.
 * No secrets or API keys are stored in source or build config.
 */
class AiCoreApp : Application() {
    override fun onCreate() {
        super.onCreate()
        // AppContainer / manual DI initialization will be added in Phase 1+.
    }
}
