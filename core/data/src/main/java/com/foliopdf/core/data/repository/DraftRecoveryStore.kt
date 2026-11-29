package com.foliopdf.core.data.repository

import android.content.Context
import com.foliopdf.core.data.model.AnnotationKind
import com.foliopdf.core.data.model.CachedAnnotation
import com.foliopdf.core.data.model.NormalizedPoint
import com.foliopdf.core.data.model.NormalizedRect
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton

@Serializable
data class DraftAnnotationSnapshot(
    val id: String,
    val pageIndex: Int,
    val kind: String,
    val author: String,
    val colorArgb: Long,
    val opacity: Float,
    val strokeWidth: Float,
    val textContent: String,
    val bounds: NormalizedRect,
    val points: List<NormalizedPoint>,
    val attachmentPath: String? = null,
    val measurementLabel: String? = null,
    val createdAt: Long,
    val resolved: Boolean,
)

@Serializable
data class DocumentEditDraft(
    val documentId: String,
    val savedAtEpochMs: Long,
    val lastPageIndex: Int,
    val annotations: List<DraftAnnotationSnapshot>,
)

/**
 * Silent Draft Auto-Save & Crash Recovery store inside private `filesDir/drafts/`.
 * Never triggers Save animations; cleanly allows restoring or discarding unsaved edits
 * if Android killed the process before the user tapped Save/Done.
 */
@Singleton
class DraftRecoveryStore @Inject constructor(
    @ApplicationContext private val context: Context,
) {
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }
    private val draftsDir: File
        get() = File(context.filesDir, "drafts").apply { mkdirs() }

    private fun draftFileFor(documentId: String): File {
        val safe = documentId.replace(Regex("[^a-zA-Z0-9._-]"), "_")
        return File(draftsDir, "draft_$safe.json")
    }

    suspend fun saveDraftSilently(
        documentId: String,
        lastPageIndex: Int,
        annotations: List<CachedAnnotation>,
    ) = withContext(Dispatchers.IO) {
        if (annotations.isEmpty()) {
            clearDraft(documentId)
            return@withContext
        }
        val payload = DocumentEditDraft(
            documentId = documentId,
            savedAtEpochMs = System.currentTimeMillis(),
            lastPageIndex = lastPageIndex,
            annotations = annotations.map { it.toSnapshot() },
        )
        val target = draftFileFor(documentId)
        val tmp = File(draftsDir, "${target.name}.tmp")
        runCatching {
            tmp.writeText(json.encodeToString(payload), Charsets.UTF_8)
            if (!tmp.renameTo(target)) {
                tmp.copyTo(target, overwrite = true)
                tmp.delete()
            }
        }
    }

    suspend fun loadDraft(documentId: String): DocumentEditDraft? = withContext(Dispatchers.IO) {
        val f = draftFileFor(documentId)
        if (!f.exists() || f.length() == 0L) return@withContext null
        runCatching {
            json.decodeFromString<DocumentEditDraft>(f.readText(Charsets.UTF_8))
        }.getOrNull()
    }

    suspend fun clearDraft(documentId: String) = withContext(Dispatchers.IO) {
        runCatching { draftFileFor(documentId).delete() }
    }

    fun toCachedAnnotations(draft: DocumentEditDraft): List<CachedAnnotation> =
        draft.annotations.map { snap ->
            CachedAnnotation(
                id = snap.id,
                documentId = draft.documentId,
                pageIndex = snap.pageIndex,
                kind = runCatching { AnnotationKind.valueOf(snap.kind) }.getOrDefault(AnnotationKind.HIGHLIGHT),
                author = snap.author,
                colorArgb = snap.colorArgb,
                opacity = snap.opacity,
                strokeWidth = snap.strokeWidth,
                textContent = snap.textContent,
                bounds = snap.bounds,
                points = snap.points,
                attachmentPath = snap.attachmentPath,
                measurementLabel = snap.measurementLabel,
                createdAt = snap.createdAt,
                resolved = snap.resolved,
            )
        }

    private fun CachedAnnotation.toSnapshot() = DraftAnnotationSnapshot(
        id = id,
        pageIndex = pageIndex,
        kind = kind.name,
        author = author,
        colorArgb = colorArgb,
        opacity = opacity,
        strokeWidth = strokeWidth,
        textContent = textContent,
        bounds = bounds,
        points = points,
        attachmentPath = attachmentPath,
        measurementLabel = measurementLabel,
        createdAt = createdAt,
        resolved = resolved,
    )
}
