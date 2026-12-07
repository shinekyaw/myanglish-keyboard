package com.myanglish.keyboard.ui

import com.google.android.material.color.MaterialColors
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Regression: the app applied Material You dynamic colour to its activities, so the Settings page
 * (and its colorPrimary-filled logo) took wallpaper colours instead of the brand Teal #006A60.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "notnight")
class SettingsActivityBrandColorTest {

    @Test
    fun settingsPageUsesBrandTealNotWallpaperColours() {
        val activity = Robolectric.buildActivity(SettingsActivity::class.java).setup().get()
        val primary = MaterialColors.getColor(
            activity,
            com.google.android.material.R.attr.colorPrimary,
            "colorPrimary",
        )
        assertEquals(String.format("#%08X", 0xFF006A60.toInt()), String.format("#%08X", primary))
    }
}
