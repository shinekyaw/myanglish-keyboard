package com.myanglish.keyboard

import android.app.Application

class MyanglishApp : Application() {
    override fun onCreate() {
        super.onCreate()
        // No DynamicColors here: the Settings page keeps the brand Teal theme so it matches the logo.
        // The keyboard's "System" theme still applies Material You itself in MyanglishImeService.
    }
}
