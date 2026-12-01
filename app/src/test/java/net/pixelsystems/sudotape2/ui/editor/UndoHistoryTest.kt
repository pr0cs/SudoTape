package net.pixelsystems.sudotape2.ui.editor

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class UndoHistoryTest {
    @Test
    fun emptyHistoryHasNothingToUndoOrRedo() {
        val history = UndoHistory<String>()
        assertFalse(history.canUndo)
        assertFalse(history.canRedo)
        assertNull(history.undo("a"))
        assertNull(history.redo("a"))
    }

    @Test
    fun undoGoesBackAndRedoForwardThroughSteps() {
        val history = UndoHistory<String>()
        history.record("a") // a -> b
        history.record("b") // b -> c
        assertEquals("b", history.undo("c"))
        assertEquals("a", history.undo("b"))
        assertFalse(history.canUndo)
        assertEquals("b", history.redo("a"))
        assertEquals("c", history.redo("b"))
        assertFalse(history.canRedo)
    }

    @Test
    fun aNewChangeClearsRedo() {
        val history = UndoHistory<String>()
        history.record("a") // a -> b
        history.undo("b")
        assertTrue(history.canRedo)
        history.record("a") // a -> x
        assertFalse(history.canRedo)
        assertEquals("a", history.undo("x"))
    }
}
