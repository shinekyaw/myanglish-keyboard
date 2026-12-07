package com.myanglish.keyboard

import android.app.Application
import com.google.android.material.color.DynamicColors

class MyanglishApp : Application() {
    override fun onCreate() {
        super.onCreate()
        DynamicColors.applyToActivitiesIfAvailable(this)
    }
}
