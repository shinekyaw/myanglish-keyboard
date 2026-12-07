package com.myanglish.keyboard.ui

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import android.provider.Settings
import android.util.TypedValue
import android.view.ContextThemeWrapper
import android.view.inputmethod.InputMethodManager
import android.widget.LinearLayout
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import com.google.android.material.color.DynamicColors
import com.google.android.material.color.MaterialColors
import com.myanglish.keyboard.R
import com.myanglish.keyboard.databinding.ActivitySettingsBinding
import com.myanglish.keyboard.ime.EngineHolder
import com.myanglish.keyboard.ime.KeyboardPalette
import com.myanglish.keyboard.ime.KeyboardThemeId
import com.myanglish.keyboard.ime.MyanglishImeService
import com.myanglish.keyboard.ime.ThemeSwatchCard
import com.myanglish.keyboard.prefs.KeyboardPrefs

class SettingsActivity : AppCompatActivity() {

    private lateinit var binding: ActivitySettingsBinding
    private lateinit var prefs: KeyboardPrefs
    private val themeCards = mutableListOf<ThemeSwatchCard>()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivitySettingsBinding.inflate(layoutInflater)
        setContentView(binding.root)

        prefs = KeyboardPrefs(this)

        binding.btnEnableKeyboard.setOnClickListener {
            startActivity(Intent(Settings.ACTION_INPUT_METHOD_SETTINGS))
        }
        binding.btnSelectKeyboard.setOnClickListener {
            val imm = getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager
            imm.showInputMethodPicker()
        }

        setupThemeGallery()

        binding.switchKeyBorders.isChecked = prefs.showKeyBorders
        binding.switchKeyBorders.setOnCheckedChangeListener { _, isChecked ->
            prefs.showKeyBorders = isChecked
            themeCards.forEach { it.updateBorders(isChecked) }
        }

        binding.switchHaptic.isChecked = prefs.hapticFeedback
        binding.switchHaptic.setOnCheckedChangeListener { _, isChecked ->
            prefs.hapticFeedback = isChecked
        }

        binding.switchSound.isChecked = prefs.soundFeedback
        binding.switchSound.setOnCheckedChangeListener { _, isChecked ->
            prefs.soundFeedback = isChecked
        }

        binding.btnClearLearned.setOnClickListener {
            EngineHolder.get(this).clearPersonalData()
            Toast.makeText(this, R.string.pref_clear_learned_done, Toast.LENGTH_SHORT).show()
        }
    }

    override fun onResume() {
        super.onResume()
        refreshImeStatus()
        refreshThemeSelection()
    }

    private fun setupThemeGallery() {
        val labelColor = MaterialColors.getColor(
            binding.root,
            com.google.android.material.R.attr.colorOnSurface,
            Color.BLACK,
        )
        val marginPx = TypedValue.applyDimension(
            TypedValue.COMPLEX_UNIT_DIP,
            8f,
            resources.displayMetrics,
        ).toInt()

        binding.themeGalleryContainer.removeAllViews()
        themeCards.clear()
        val selected = prefs.themeId
        val borders = prefs.showKeyBorders
        // Preview "System" with the same Material You context the keyboard itself uses
        // (MyanglishImeService), not this page's fixed brand theme.
        val keyboardContext = DynamicColors.wrapContextIfAvailable(
            ContextThemeWrapper(this, R.style.Theme_MyanglishKeyboard),
        )
        for (id in KeyboardThemeId.entries) {
            val palette = KeyboardPalette.resolve(keyboardContext, id, borders)
            val card = ThemeSwatchCard(
                context = this,
                themeId = id,
                palette = palette,
                selected = id == selected,
                labelColor = labelColor,
            ) { chosen ->
                prefs.themeId = chosen
                refreshThemeSelection()
            }.apply {
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT,
                ).apply {
                    marginEnd = marginPx
                }
            }
            themeCards.add(card)
            binding.themeGalleryContainer.addView(card)
        }
    }

    private fun refreshThemeSelection() {
        val selected = prefs.themeId
        val borders = prefs.showKeyBorders
        if (binding.switchKeyBorders.isChecked != borders) {
            binding.switchKeyBorders.isChecked = borders
        }
        themeCards.forEach { card ->
            card.setSelectedState(card.themeId == selected)
            card.updateBorders(borders)
        }
    }

    private fun refreshImeStatus() {
        val imm = getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager
        val targetId = ComponentName(this, MyanglishImeService::class.java).flattenToShortString()
        val enabled = imm.enabledInputMethodList.any { it.id == targetId }
        val defaultIme = Settings.Secure.getString(contentResolver, Settings.Secure.DEFAULT_INPUT_METHOD)
        val selected = defaultIme == targetId

        binding.statusEnabledText.setText(
            if (enabled) R.string.status_enabled else R.string.status_not_enabled,
        )
        binding.statusSelectedText.setText(
            if (selected) R.string.status_selected else R.string.status_not_selected,
        )
    }
}
