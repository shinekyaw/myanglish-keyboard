package com.myanglish.keyboard.ui

import android.content.ComponentName
import android.content.pm.ActivityInfo
import androidx.test.core.app.ApplicationProvider
import android.content.Context
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/**
 * Regression: the keyboard's settings gear starts SettingsActivity with FLAG_ACTIVITY_NEW_TASK.
 * With the default "standard" launch mode every tap stacked another Settings screen on top of the
 * one already open, so Back landed on Settings again. singleTop reuses the screen already on top.
 */
@RunWith(RobolectricTestRunner::class)
class SettingsActivityLaunchModeTest {

    @Test
    fun settingsActivityIsSingleTopSoTheGearDoesNotStackDuplicates() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val info = context.packageManager.getActivityInfo(
            ComponentName(context, SettingsActivity::class.java),
            0,
        )
        assertEquals(ActivityInfo.LAUNCH_SINGLE_TOP, info.launchMode)
    }
}
