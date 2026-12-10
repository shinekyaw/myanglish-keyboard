package com.myanglish.keyboard.ime

import com.myanglish.keyboard.prefs.InputMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import uniffi.myanglish_core.Candidate
import uniffi.myanglish_core.DirectInputEdit
import uniffi.myanglish_core.MyanglishEngineInterface

class MyanglishSessionTest {

    private class FakeEngine : MyanglishEngineInterface {
        val recorded = mutableListOf<Triple<String, String, String>>()

        override fun clearPersonalData() {}

        override fun directMyanmarBackspace(currentTextBeforeCursor: String): UInt = 1u

        override fun processDirectMyanmarKey(currentTextBeforeCursor: String, key: String): DirectInputEdit {
            return if (currentTextBeforeCursor.endsWith("ေ") && key == "န") {
                DirectInputEdit(1u, "နေ")
            } else {
                DirectInputEdit(0u, key)
            }
        }

        override fun recordSelection(latin: String, chosen: String, prevMyanmarContext: String) {
            recorded.add(Triple(latin, chosen, prevMyanmarContext))
        }

        override fun suggest(composingLatin: String, prevMyanmarContext: String): List<Candidate> {
            return when (composingLatin.lowercase()) {
                "nay" -> listOf(Candidate("နေ", false, 1000))
                "kaung" -> listOf(
                    Candidate("ကောင်း", false, 1000),
                    Candidate("ကောင်", false, 800),
                )
                "lar" -> listOf(Candidate("လား", false, 1000))
                "coffee" -> listOf(
                    Candidate("coffee", true, 50000),
                    Candidate("ကော်ဖီ", false, 1000),
                )
                else -> listOf(Candidate(composingLatin, true, 100))
            }
        }
    }

    private class FakeTarget : TextTarget {
        val committed = StringBuilder()
        var composing: String = ""
        var selectionRange: IntRange? = null

        override fun getTextBeforeCursor(n: Int): String {
            val end = selectionRange?.first ?: committed.length
            val start = (end - n).coerceAtLeast(0)
            return committed.substring(start, end)
        }

        override fun setComposingText(text: String) {
            selectionRange = null
            composing = text
        }

        override fun commitText(text: String) {
            composing = ""
            val range = selectionRange
            if (range != null) {
                committed.replace(range.first, range.last + 1, text)
                selectionRange = null
            } else {
                committed.append(text)
            }
        }

        override fun deleteSurroundingText(beforeLength: Int, afterLength: Int) {
            val end = selectionRange?.first ?: committed.length
            val start = (end - beforeLength).coerceAtLeast(0)
            committed.delete(start, end)
        }

        override fun finishComposingText() {
            committed.append(composing)
            composing = ""
        }

        override fun sendEnterAction() {
            committed.append("\n")
        }

        override fun hasSelection(): Boolean = selectionRange != null

        override fun deleteSelection() {
            val range = selectionRange ?: return
            committed.delete(range.first, range.last + 1)
            selectionRange = null
        }
    }

    @Test
    fun spaceSmartJoinProducesNayKaungLarAndSecondSpaceAddsSpace() {
        val engine = FakeEngine()
        var lastCands: List<Candidate> = emptyList()
        val session = MyanglishSession(engine, { lastCands = it }, {}, {})
        val target = FakeTarget()

        "nay".forEach { session.handleCharacter(it.toString(), target) }
        assertEquals("nay", target.composing)
        assertEquals("နေ", lastCands.first().text)
        session.handleSpace(target)
        assertEquals("နေ", target.committed.toString())

        "kaung".forEach { session.handleCharacter(it.toString(), target) }
        session.handleSpace(target)
        assertEquals("နေကောင်း", target.committed.toString())

        "lar".forEach { session.handleCharacter(it.toString(), target) }
        session.handleSpace(target)
        assertEquals("နေကောင်းလား", target.committed.toString())

        // Second space inserts actual space
        session.handleSpace(target)
        assertEquals("နေကောင်းလား ", target.committed.toString())
    }

    @Test
    fun immediateBackspaceAfterSpaceRevertsCommitBackToComposing() {
        val engine = FakeEngine()
        var lastCands: List<Candidate> = emptyList()
        val session = MyanglishSession(engine, { lastCands = it }, {}, {})
        val target = FakeTarget()

        "kaung".forEach { session.handleCharacter(it.toString(), target) }
        session.handleSpace(target)
        assertEquals("ကောင်း", target.committed.toString())

        // Immediate backspace reverts "ကောင်း" back to composing "kaung"
        session.handleBackspace(target)
        assertEquals("", target.committed.toString())
        assertEquals("kaung", target.composing)
        assertTrue(lastCands.any { it.text == "ကောင်" })

        // Picking alternate candidate commits it
        session.selectCandidate(Candidate("ကောင်", false, 800), target)
        assertEquals("ကောင်", target.committed.toString())
    }

    @Test
    fun englishCandidateInsertsTrailingSpace() {
        val engine = FakeEngine()
        val session = MyanglishSession(engine, {}, {}, {})
        val target = FakeTarget()

        "coffee".forEach { session.handleCharacter(it.toString(), target) }
        session.handleSpace(target)
        assertEquals("coffee ", target.committed.toString())
    }

    @Test
    fun directMyanmarModeAppliesReordering() {
        val engine = FakeEngine()
        val session = MyanglishSession(engine, {}, {}, {})
        val target = FakeTarget()

        session.setMode(InputMode.MYANMAR_DIRECT, target)
        session.handleCharacter("ေ", target)
        session.handleCharacter("န", target)
        assertEquals("နေ", target.committed.toString())
    }

    @Test
    fun enterWhileComposingCommitsTopMatchAndTriggersSearchOrEnterAction() {
        val engine = FakeEngine()
        val session = MyanglishSession(engine, {}, {}, {})
        var enterCount = 0
        val target = object : TextTarget {
            val committed = StringBuilder()
            override fun getTextBeforeCursor(n: Int): String = committed.toString()
            override fun setComposingText(text: String) {}
            override fun commitText(text: String) { committed.append(text) }
            override fun deleteSurroundingText(beforeLength: Int, afterLength: Int) {}
            override fun finishComposingText() {}
            override fun sendEnterAction() { enterCount++ }
        }

        "coffee".forEach { session.handleCharacter(it.toString(), target) }
        session.handleEnter(target)
        assertEquals("coffee", target.committed.toString())
        assertEquals(1, enterCount)
    }

    @Test
    fun backspaceDeletesWholeMultiCodePointEmojiSequences() {
        val engine = FakeEngine()
        val session = MyanglishSession(engine, {}, {}, {})
        session.setMode(InputMode.ENGLISH, null)
        val target = FakeTarget()

        val sequences = listOf(
            "hi 🇲🇲",
            "ok 👍🏽",
            "yo ✌️",
            "yo ✌🏻",
            "fire ❤️‍🔥",
            "fam 👨‍👩‍👧‍👦",
            "one 1️⃣",
        )
        for (sample in sequences) {
            target.committed.clear()
            target.committed.append(sample)
            val prefixBeforeSpace = sample.substringBeforeLast(' ') + " "
            session.handleBackspace(target)
            assertEquals("Failed to delete last emoji cleanly for [$sample]", prefixBeforeSpace, target.committed.toString())
        }
    }

    @Test
    fun backspaceDeletesSelectedTextAcrossAllModes() {
        val engine = FakeEngine()
        for (mode in InputMode.entries) {
            val session = MyanglishSession(engine, {}, {}, {})
            session.setMode(mode, null)
            val target = FakeTarget().apply {
                committed.append("hello world")
                selectionRange = 6..10 // "world" selected
            }
            session.handleBackspace(target)
            assertEquals("Failed selection delete in $mode", "hello ", target.committed.toString())

            // Full select-all from index 0 (where getTextBeforeCursor is empty) also deletes cleanly
            target.selectionRange = 0 until target.committed.length
            session.handleBackspace(target)
            assertEquals("Failed full-selection delete in $mode", "", target.committed.toString())
        }
    }

    @Test
    fun disablingMyanglishPreventsComposingAndRestrictsModeCycling() {
        var suggestCalls = 0
        val engine = object : MyanglishEngineInterface {
            override fun clearPersonalData() {}
            override fun directMyanmarBackspace(currentTextBeforeCursor: String): UInt = 1u
            override fun processDirectMyanmarKey(currentTextBeforeCursor: String, key: String): DirectInputEdit =
                DirectInputEdit(0u, key)
            override fun recordSelection(latin: String, chosen: String, prevMyanmarContext: String) {}
            override fun suggest(composingLatin: String, prevMyanmarContext: String): List<Candidate> {
                suggestCalls++
                return listOf(Candidate(composingLatin, true, 100))
            }
        }
        var latestCandidates: List<Candidate> = emptyList()
        val session = MyanglishSession(engine, { latestCandidates = it }, {}, {})
        val target = FakeTarget()

        session.setAllowMyanglish(false, target)
        assertEquals(InputMode.ENGLISH, session.mode)

        // Trying to force MYANGLISH coerces to ENGLISH
        session.setMode(InputMode.MYANGLISH, target)
        assertEquals(InputMode.ENGLISH, session.mode)

        // Typing commits directly without composing or querying suggestions
        "secret".forEach { session.handleCharacter(it.toString(), target) }
        assertEquals("secret", target.committed.toString())
        assertEquals("", target.composing)
        assertEquals(0, suggestCalls)
        assertTrue(latestCandidates.isEmpty())

        // Cycling only alternates between ENGLISH and MYANMAR_DIRECT
        session.cycleMode(target)
        assertEquals(InputMode.MYANMAR_DIRECT, session.mode)
        session.cycleMode(target)
        assertEquals(InputMode.ENGLISH, session.mode)

        // Re-enabling restores MYANGLISH capability
        session.setAllowMyanglish(true, target)
        session.setMode(InputMode.MYANGLISH, target)
        assertEquals(InputMode.MYANGLISH, session.mode)
    }
}
