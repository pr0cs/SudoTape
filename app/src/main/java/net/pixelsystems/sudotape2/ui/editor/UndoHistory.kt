package net.pixelsystems.sudotape2.ui.editor

/**
 * Undo and Redo over snapshots of something immutable (the editor's marker list). Each step is the whole
 * value as it was, so a step can be anything that changes it: one drag, or a visit to a settings sheet.
 */
class UndoHistory<T> {
    private val undoSteps = ArrayDeque<T>()
    private val redoSteps = ArrayDeque<T>()

    val canUndo: Boolean get() = undoSteps.isNotEmpty()
    val canRedo: Boolean get() = redoSteps.isNotEmpty()

    /** A change was made; [before] is the value as it was. A new change can't be redone over, so Redo is cleared. */
    fun record(before: T) {
        undoSteps.addLast(before)
        redoSteps.clear()
    }

    /** The value before the last change, with [current] kept for Redo; null if there is nothing to undo. */
    fun undo(current: T): T? {
        val previous = undoSteps.removeLastOrNull() ?: return null
        redoSteps.addLast(current)
        return previous
    }

    /** The value the last Undo took back, with [current] kept for Undo; null if there is nothing to redo. */
    fun redo(current: T): T? {
        val next = redoSteps.removeLastOrNull() ?: return null
        undoSteps.addLast(current)
        return next
    }
}
