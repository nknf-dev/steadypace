package com.example

import android.app.Application
import com.example.domain.AppResourceStrings

/**
 * Application entry point for SteadyPace (100% local-first FOSS build, zero proprietary SDKs).
 */
class SteadyPaceApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        AppResourceStrings.bind(this)
    }
}
