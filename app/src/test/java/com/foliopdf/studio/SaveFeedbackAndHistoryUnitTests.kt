package com.foliopdf.studio

import com.foliopdf.core.data.model.AnnotationKind
import com.foliopdf.core.data.model.CachedAnnotation
import com.foliopdf.core.designsystem.components.SaveFeedbackDecision
import com.foliopdf.core.designsystem.components.SaveFeedbackEvent
import com.foliopdf.core.designsystem.components.SaveFeedbackPolicy
import com.foliopdf.core.designsystem.components.SaveSealKind
import com.foliopdf.feature.reader.EditHistoryManager
import com.foliopdf.feature.reader.EditorUndoAction
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SaveFeedbackAndHistoryUnitTests {

    @Test
    fun saveFeedbackPolicy_enforcesStrictTriggerMatrix() {
        val policy = SaveFeedbackPolicy(duplicateWindowMs = 10_000L)

        // NEVER play on background auto-save
        assertEquals(
            SaveFeedbackDecision.SUPPRESSED,
            policy.evaluate(
                SaveFeedbackEvent(SaveSealKind.SAVED, "Doc", documentKey = "d1", isAutoSave = true),
                nowMs = 1_000L,
            ),
        )

        // NEVER play on Share sheet launch
        assertEquals(
            SaveFeedbackDecision.SUPPRESSED,
            policy.evaluate(
                SaveFeedbackEvent(SaveSealKind.EXPORTED, "Doc", documentKey = "d1", isShareSheetLaunch = true),
                nowMs = 1_500L,
            ),
        )

        // NEVER play when exiting with zero substantive changes
        assertEquals(
            SaveFeedbackDecision.SUPPRESSED,
            policy.evaluate(
                SaveFeedbackEvent(
                    kind = SaveSealKind.SAVED,
                    subtitle = "Doc",
                    documentKey = "d1",
                    requiresSubstantiveChanges = true,
                    hasSubstantiveChanges = false,
                ),
                nowMs = 2_000L,
            ),
        )

        // PLAY full Seal on substantive save
        assertEquals(
            SaveFeedbackDecision.PLAY_FULL_SEAL,
            policy.evaluate(
                SaveFeedbackEvent(
                    kind = SaveSealKind.SAVED,
                    subtitle = "Doc",
                    documentKey = "d1",
                    editRevision = 3,
                    requiresSubstantiveChanges = true,
                    hasSubstantiveChanges = true,
                ),
                nowMs = 3_000L,
            ),
        )

        // Duplicate Save tap within 10s with no new edits -> tiny "Already saved" pill ONLY
        assertEquals(
            SaveFeedbackDecision.ALREADY_SAVED_PILL,
            policy.evaluate(
                SaveFeedbackEvent(SaveSealKind.SAVED, "Doc", documentKey = "d1", editRevision = 3),
                nowMs = 8_000L,
            ),
        )

        // New edit revision within 10s -> PLAY full Seal again
        assertEquals(
            SaveFeedbackDecision.PLAY_FULL_SEAL,
            policy.evaluate(
                SaveFeedbackEvent(SaveSealKind.SAVED, "Doc", documentKey = "d1", editRevision = 4),
                nowMs = 9_000L,
            ),
        )
    }

    @Test
    fun editHistoryManager_tracksUndoRedoAndUnsavedChanges() {
        val history = EditHistoryManager()
        assertFalse(history.canUndo)
        assertFalse(history.canRedo)
        assertFalse(history.hasUnsavedSubstantiveChanges)

        val ann1 = CachedAnnotation(id = "a1", documentId = "d1", pageIndex = 0, kind = AnnotationKind.HIGHLIGHT)
        val ann2 = CachedAnnotation(id = "a2", documentId = "d1", pageIndex = 0, kind = AnnotationKind.INK)

        history.record(EditorUndoAction.AddAnnotation(ann1))
        history.record(EditorUndoAction.AddAnnotation(ann2))
        assertTrue(history.canUndo)
        assertFalse(history.canRedo)
        assertTrue(history.hasUnsavedSubstantiveChanges)
        assertEquals(2, history.undoCount)

        val popped = history.popUndo() as EditorUndoAction.AddAnnotation
        assertEquals("a2", popped.annotation.id)
        assertTrue(history.canUndo)
        assertTrue(history.canRedo)

        val redone = history.popRedo() as EditorUndoAction.AddAnnotation
        assertEquals("a2", redone.annotation.id)
        assertFalse(history.canRedo)

        history.markSaved()
        assertFalse(history.hasUnsavedSubstantiveChanges)
    }
}
