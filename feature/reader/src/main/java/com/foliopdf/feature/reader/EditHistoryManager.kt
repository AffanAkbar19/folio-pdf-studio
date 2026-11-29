package com.foliopdf.feature.reader

import com.foliopdf.core.data.model.CachedAnnotation

sealed class EditorUndoAction {
    data class AddAnnotation(val annotation: CachedAnnotation) : EditorUndoAction()
    data class DeleteAnnotation(val annotation: CachedAnnotation) : EditorUndoAction()
    data class PdfFileChange(val beforeSnapshotPath: String, val afterSnapshotPath: String, val label: String) : EditorUndoAction()
}

/**
 * Pure, deterministic multi-step Undo / Redo stack + substantive edit tracker for Editor Mode.
 * Tracks every ink stroke, highlight, text note, signature placement, and in-place PDF mutation.
 */
class EditHistoryManager(
    private val maxDepth: Int = 50,
) {
    private val undoStack = ArrayDeque<EditorUndoAction>()
    private val redoStack = ArrayDeque<EditorUndoAction>()

    var editRevision: Int = 0
        private set

    var lastSavedRevision: Int = 0
        private set

    val canUndo: Boolean
        get() = undoStack.isNotEmpty()

    val canRedo: Boolean
        get() = redoStack.isNotEmpty()

    val hasUnsavedSubstantiveChanges: Boolean
        get() = editRevision != lastSavedRevision

    val undoCount: Int
        get() = undoStack.size

    val redoCount: Int
        get() = redoStack.size

    fun record(action: EditorUndoAction) {
        if (undoStack.size >= maxDepth) {
            undoStack.removeFirst()
        }
        undoStack.addLast(action)
        redoStack.clear()
        editRevision++
    }

    fun popUndo(): EditorUndoAction? {
        if (undoStack.isEmpty()) return null
        val action = undoStack.removeLast()
        redoStack.addLast(action)
        editRevision++
        return action
    }

    fun popRedo(): EditorUndoAction? {
        if (redoStack.isEmpty()) return null
        val action = redoStack.removeLast()
        undoStack.addLast(action)
        editRevision++
        return action
    }

    fun markSaved() {
        lastSavedRevision = editRevision
    }

    fun markHasUnsavedChanges() {
        editRevision++
    }

    fun clearAll() {
        undoStack.clear()
        redoStack.clear()
        editRevision = 0
        lastSavedRevision = 0
    }
}
