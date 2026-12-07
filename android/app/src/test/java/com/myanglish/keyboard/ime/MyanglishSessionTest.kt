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

        override fun getTextBeforeCursor(n: Int): String {
            val full = committed.toString()
            return if (full.length <= n) full else full.substring(full.length - n)
        }

        override fun setComposingText(text: String) {
            composing = text
        }

        override fun commitText(text: String) {
            composing = ""
            committed.append(text)
        }

        override fun deleteSurroundingText(beforeLength: Int, afterLength: Int) {
            val start = (committed.length - beforeLength).coerceAtLeast(0)
            committed.delete(start, committed.length)
        }

        override fun finishComposingText() {
            committed.append(composing)
            composing = ""
        }

        override fun sendEnterAction() {
            committed.append("\n")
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
}
