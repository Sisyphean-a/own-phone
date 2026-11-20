package com.readlearn.app.progress

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ProgressStateTest {
    @Test
    fun correctAnswerIsCompletedAndRemovesOldMistake() {
        val state = ProgressState(wrongIds = setOf("q-1"))
            .afterAnswer("q-1", correct = true)

        assertTrue("q-1" in state.completedIds)
        assertFalse("q-1" in state.wrongIds)
    }

    @Test
    fun readingModeCompletesWithoutCreatingMistake() {
        val state = ProgressState().afterRead("q-2")

        assertEquals(setOf("q-2"), state.completedIds)
        assertTrue(state.wrongIds.isEmpty())
    }

    @Test
    fun recoveryAddsOnlyProgressMissingFromTheDatabase() {
        val current = ProgressState(
            completedIds = setOf("q-1"),
            lastQuestionId = "q-1",
        )
        val previous = ProgressState(
            completedIds = setOf("q-1", "q-2"),
            wrongIds = setOf("q-1", "q-2"),
            lastQuestionId = "q-2",
        )

        val restored = current.restoreMissingFrom(previous)

        assertEquals(setOf("q-1", "q-2"), restored.completedIds)
        assertEquals(setOf("q-2"), restored.wrongIds)
        assertEquals("q-1", restored.lastQuestionId)
    }

    @Test
    fun intersectDropsIdsFromAnOldQuestionBank() {
        val state = ProgressState(
            completedIds = setOf("q-1", "old"),
            wrongIds = setOf("old"),
            lastQuestionId = "old",
        )

        val current = state.intersect(setOf("q-1"))

        assertEquals(setOf("q-1"), current.completedIds)
        assertTrue(current.wrongIds.isEmpty())
        assertEquals(null, current.lastQuestionId)
    }
}
