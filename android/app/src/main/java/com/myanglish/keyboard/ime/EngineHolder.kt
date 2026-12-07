package com.myanglish.keyboard.ime

import android.content.Context
import uniffi.myanglish_core.MyanglishEngine
import uniffi.myanglish_core.MyanglishEngineInterface

object EngineHolder {
    @Volatile
    private var instance: MyanglishEngine? = null

    fun get(context: Context): MyanglishEngineInterface {
        val current = instance
        if (current != null) return current
        return synchronized(this) {
            instance ?: MyanglishEngine(context.applicationContext.filesDir.absolutePath).also {
                instance = it
            }
        }
    }
}
