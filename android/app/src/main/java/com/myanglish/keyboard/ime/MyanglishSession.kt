package com.myanglish.keyboard.ime

import com.myanglish.keyboard.prefs.InputMode
import uniffi.myanglish_core.Candidate
import uniffi.myanglish_core.MyanglishEngineInterface

interface TextTarget {
    fun getTextBeforeCursor(n: Int): String
    fun setComposingText(text: String)
    fun commitText(text: String)
    fun deleteSurroundingText(beforeLength: Int, afterLength: Int)
    fun finishComposingText()
    fun sendEnterAction()
    fun hasSelection(): Boolean = false
    fun deleteSelection() {}
}

data class UndoCommitRecord(
    val originalLatin: String,
    val committedText: String,
    val prevContext: String,
)

/**
 * Pure state machine governing Myanglish hybrid typing, smart-join spacing,
 * immediate-backspace undo-commit, Bagan/Gboard direct Myanmar reordering,
 * and English pass-through.
 */
class MyanglishSession(
    private val engine: MyanglishEngineInterface,
    private val onCandidatesChanged: (List<Candidate>) -> Unit,
    private val onModeChanged: (InputMode) -> Unit,
    private val onShiftChanged: (Boolean) -> Unit,
) {
    var mode: InputMode = InputMode.MYANGLISH
        private set
    var shifted: Boolean = false
        private set
    var capsLock: Boolean = false
        private set
    var allowMyanglish: Boolean = true
        private set

    private val composingLatin = StringBuilder()
    private var currentCandidates: List<Candidate> = emptyList()
    private var lastContextWord: String = ""
    private var lastUndoRecord: UndoCommitRecord? = null
    private var internalEditDepth = 0

    fun currentComposingText(): String = composingLatin.toString()

    fun setAllowMyanglish(allowed: Boolean, target: TextTarget? = null) {
        allowMyanglish = allowed
        if (!allowed && mode == InputMode.MYANGLISH) {
            setMode(InputMode.ENGLISH, target)
        }
    }

    fun setMode(newMode: InputMode, target: TextTarget?) {
        val resolvedMode = if (!allowMyanglish && newMode == InputMode.MYANGLISH) {
            InputMode.ENGLISH
        } else {
            newMode
        }
        if (mode == resolvedMode) return
        if (target != null && composingLatin.isNotEmpty()) {
            commitTopOrRaw(target, insertSpaceIfEnglish = false)
        }
        clearComposingOnly()
        lastUndoRecord = null
        mode = resolvedMode
        shifted = false
        capsLock = false
        onShiftChanged(false)
        onModeChanged(resolvedMode)
    }

    fun cycleMode(target: TextTarget?) {
        val next = if (!allowMyanglish) {
            when (mode) {
                InputMode.MYANMAR_DIRECT -> InputMode.ENGLISH
                InputMode.ENGLISH, InputMode.MYANGLISH -> InputMode.MYANMAR_DIRECT
            }
        } else {
            when (mode) {
                InputMode.MYANGLISH -> InputMode.MYANMAR_DIRECT
                InputMode.MYANMAR_DIRECT -> InputMode.ENGLISH
                InputMode.ENGLISH -> InputMode.MYANGLISH
            }
        }
        setMode(next, target)
    }

    fun toggleShift() {
        if (shifted && !capsLock && mode == InputMode.ENGLISH) {
            capsLock = true
            shifted = true
        } else {
            capsLock = false
            shifted = !shifted
        }
        onShiftChanged(shifted)
    }

    fun onStartInput(autoCapitalize: Boolean) {
        clearComposingOnly()
        lastUndoRecord = null
        lastContextWord = ""
        if (mode == InputMode.ENGLISH && autoCapitalize) {
            shifted = true
            onShiftChanged(true)
        }
    }

    fun onCursorMovedOutsideOurEdit() {
        if (internalEditDepth > 0) return
        clearComposingOnly()
        lastUndoRecord = null
    }

    fun handleCharacter(ch: String, target: TextTarget) {
        lastUndoRecord = null
        when (mode) {
            InputMode.MYANGLISH -> if (allowMyanglish) {
                handleMyanglishChar(ch, target)
            } else {
                handleEnglishChar(ch, target)
            }
            InputMode.MYANMAR_DIRECT -> handleDirectMyanmarChar(ch, target)
            InputMode.ENGLISH -> handleEnglishChar(ch, target)
        }
    }

    fun handleSpace(target: TextTarget) {
        if (mode == InputMode.MYANGLISH) {
            if (composingLatin.isNotEmpty()) {
                val top = currentCandidates.firstOrNull()
                if (top != null) {
                    val commitStr = if (top.isEnglish) "${top.text} " else top.text
                    commitCandidateInternal(top, commitStr, target)
                } else {
                    val raw = composingLatin.toString()
                    commitRawInternal("$raw ", target)
                }
                return
            }
            // Second space after smart-join Myanmar commit inserts an actual space.
            lastUndoRecord = null
            lastContextWord = ""
            performEdit { target.commitText(" ") }
            return
        }

        lastUndoRecord = null
        if (mode == InputMode.MYANMAR_DIRECT) {
            lastContextWord = ""
        }
        performEdit { target.commitText(" ") }
    }

    fun handleBackspace(target: TextTarget) {
        if (target.hasSelection()) {
            clearComposingOnly()
            lastUndoRecord = null
            lastContextWord = ""
            performEdit { target.deleteSelection() }
            refreshCandidates()
            return
        }

        if (mode == InputMode.MYANGLISH) {
            if (composingLatin.isNotEmpty()) {
                lastUndoRecord = null
                composingLatin.deleteCharAt(composingLatin.length - 1)
                if (composingLatin.isEmpty()) {
                    performEdit { target.commitText("") }
                    refreshCandidates()
                } else {
                    performEdit { target.setComposingText(composingLatin.toString()) }
                    refreshCandidates()
                }
                return
            }

            // Smart undo-commit: immediate Backspace reverts last auto-committed word back to Myanglish.
            val undo = lastUndoRecord
            if (undo != null) {
                val before = target.getTextBeforeCursor(undo.committedText.length + 4)
                if (before.endsWith(undo.committedText)) {
                    lastUndoRecord = null
                    lastContextWord = undo.prevContext
                    composingLatin.clear()
                    composingLatin.append(undo.originalLatin)
                    performEdit {
                        target.deleteSurroundingText(undo.committedText.length, 0)
                        target.setComposingText(composingLatin.toString())
                    }
                    refreshCandidates()
                    return
                }
                lastUndoRecord = null
            }
        }

        lastUndoRecord = null
        if (mode == InputMode.MYANMAR_DIRECT) {
            val before = target.getTextBeforeCursor(16)
            if (before.isNotEmpty()) {
                val count = engine.directMyanmarBackspace(before).toInt().coerceAtLeast(1)
                performEdit { target.deleteSurroundingText(count, 0) }
            }
            return
        }

        val before = target.getTextBeforeCursor(32)
        if (before.isNotEmpty()) {
            val clusterLen = GraphemeUtils.lastClusterLength(before)
            performEdit { target.deleteSurroundingText(clusterLen, 0) }
        }
    }

    fun handleEnter(target: TextTarget) {
        lastUndoRecord = null
        if (mode == InputMode.MYANGLISH && composingLatin.isNotEmpty()) {
            commitTopOrRaw(target, insertSpaceIfEnglish = false)
        }
        lastContextWord = ""
        target.sendEnterAction()
    }

    fun selectCandidate(candidate: Candidate, target: TextTarget) {
        if (composingLatin.isEmpty()) return
        val commitStr = if (candidate.isEnglish) "${candidate.text} " else candidate.text
        commitCandidateInternal(candidate, commitStr, target)
    }

    fun commitEmoji(emoji: String, target: TextTarget) {
        lastUndoRecord = null
        if (composingLatin.isNotEmpty()) {
            commitTopOrRaw(target, insertSpaceIfEnglish = false)
        }
        performEdit { target.commitText(emoji) }
    }

    private fun handleMyanglishChar(ch: String, target: TextTarget) {
        val isSingleAsciiLetter = ch.length == 1 && ch[0] in 'a'..'z' || ch.length == 1 && ch[0] in 'A'..'Z'
        if (isSingleAsciiLetter) {
            val lowerOrShifted = if (shifted) ch.uppercase() else ch.lowercase()
            composingLatin.append(lowerOrShifted)
            if (shifted && !capsLock) {
                shifted = false
                onShiftChanged(false)
            }
            performEdit { target.setComposingText(composingLatin.toString()) }
            refreshCandidates()
        } else {
            // Punctuation / digits / Myanmar symbol tapped while in Myanglish mode
            if (composingLatin.isNotEmpty()) {
                commitTopOrRaw(target, insertSpaceIfEnglish = false)
            }
            lastContextWord = ""
            performEdit { target.commitText(ch) }
        }
    }

    private fun handleDirectMyanmarChar(ch: String, target: TextTarget) {
        val before = target.getTextBeforeCursor(24)
        val edit = engine.processDirectMyanmarKey(before, ch)
        performEdit {
            if (edit.deleteBeforeCursorUtf16 > 0u) {
                target.deleteSurroundingText(edit.deleteBeforeCursorUtf16.toInt(), 0)
            }
            target.commitText(edit.insertText)
        }
        if (shifted) {
            shifted = false
            onShiftChanged(false)
        }
    }

    private fun handleEnglishChar(ch: String, target: TextTarget) {
        val out = if (shifted && ch.length == 1 && ch[0].isLetter()) ch.uppercase() else ch
        performEdit { target.commitText(out) }
        if (shifted && !capsLock && ch.length == 1 && ch[0].isLetter()) {
            shifted = false
            onShiftChanged(false)
        }
    }

    private fun commitTopOrRaw(target: TextTarget, insertSpaceIfEnglish: Boolean) {
        val top = currentCandidates.firstOrNull()
        if (top != null) {
            val text = if (insertSpaceIfEnglish && top.isEnglish) "${top.text} " else top.text
            commitCandidateInternal(top, text, target)
        } else {
            commitRawInternal(composingLatin.toString(), target)
        }
    }

    private fun commitCandidateInternal(candidate: Candidate, committedText: String, target: TextTarget) {
        val originalLatin = composingLatin.toString()
        val prevCtx = lastContextWord
        engine.recordSelection(originalLatin, candidate.text, prevCtx)
        lastUndoRecord = UndoCommitRecord(
            originalLatin = originalLatin,
            committedText = committedText,
            prevContext = prevCtx,
        )
        lastContextWord = if (candidate.isEnglish) "" else candidate.text
        clearComposingOnly()
        performEdit { target.commitText(committedText) }
    }

    private fun commitRawInternal(committedText: String, target: TextTarget) {
        val originalLatin = composingLatin.toString()
        val prevCtx = lastContextWord
        lastUndoRecord = UndoCommitRecord(
            originalLatin = originalLatin,
            committedText = committedText,
            prevContext = prevCtx,
        )
        lastContextWord = ""
        clearComposingOnly()
        performEdit { target.commitText(committedText) }
    }

    private fun refreshCandidates() {
        val query = composingLatin.toString()
        if (query.isEmpty()) {
            currentCandidates = emptyList()
            onCandidatesChanged(emptyList())
            return
        }
        currentCandidates = engine.suggest(query, lastContextWord)
        onCandidatesChanged(currentCandidates)
    }

    private fun clearComposingOnly() {
        composingLatin.clear()
        currentCandidates = emptyList()
        onCandidatesChanged(emptyList())
    }

    private inline fun performEdit(block: () -> Unit) {
        internalEditDepth++
        try {
            block()
        } finally {
            internalEditDepth--
        }
    }
}
