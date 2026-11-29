package com.foliopdf.core.data.repository

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import androidx.documentfile.provider.DocumentFile
import com.foliopdf.core.data.local.AnnotationDao
import com.foliopdf.core.data.local.AnnotationEntity
import com.foliopdf.core.data.local.AutofillProfileEntity
import com.foliopdf.core.data.local.BookmarkDao
import com.foliopdf.core.data.local.BookmarkEntity
import com.foliopdf.core.data.local.DocumentDao
import com.foliopdf.core.data.local.DocumentEntity
import com.foliopdf.core.data.local.OpenTabDao
import com.foliopdf.core.data.local.OpenTabEntity
import com.foliopdf.core.data.local.SignatureDao
import com.foliopdf.core.data.local.SignatureEntity
import com.foliopdf.core.data.local.SpaceDao
import com.foliopdf.core.data.local.SpaceDocumentCrossRef
import com.foliopdf.core.data.local.SpaceEntity
import com.foliopdf.core.data.model.AnnotationKind
import com.foliopdf.core.data.model.AutofillProfile
import com.foliopdf.core.data.model.BookmarkItem
import com.foliopdf.core.data.model.CachedAnnotation
import com.foliopdf.core.data.model.DocumentItem
import com.foliopdf.core.data.model.NormalizedPoint
import com.foliopdf.core.data.model.NormalizedRect
import com.foliopdf.core.data.model.OpenTabItem
import com.foliopdf.core.data.model.SafFileEntry
import com.foliopdf.core.data.model.SavedSignature
import com.foliopdf.core.data.model.SpaceCollection
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class DocumentRepository @Inject constructor(
    @ApplicationContext private val context: Context,
    private val documentDao: DocumentDao,
    private val spaceDao: SpaceDao,
    private val bookmarkDao: BookmarkDao,
    private val annotationDao: AnnotationDao,
    private val signatureDao: SignatureDao,
    private val openTabDao: OpenTabDao,
) {
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }

    val documentsDir: File
        get() = File(context.filesDir, "documents").apply { mkdirs() }

    val exportsDir: File
        get() = File(context.filesDir, "exports").apply { mkdirs() }

    val signaturesDir: File
        get() = File(context.filesDir, "signatures").apply { mkdirs() }

    val audioNotesDir: File
        get() = File(context.filesDir, "audio_notes").apply { mkdirs() }

    val thumbnailsDir: File
        get() = File(context.cacheDir, "thumbnails").apply { mkdirs() }

    // --- Documents ---
    fun observeRecentDocuments(): Flow<List<DocumentItem>> =
        documentDao.observeActiveDocuments().map { list -> list.map { it.toDomain() } }

    fun observeStarredDocuments(): Flow<List<DocumentItem>> =
        documentDao.observeStarredDocuments().map { list -> list.map { it.toDomain() } }

    fun observeTrashedDocuments(): Flow<List<DocumentItem>> =
        documentDao.observeTrashedDocuments().map { list -> list.map { it.toDomain() } }

    suspend fun getDocumentById(id: String): DocumentItem? =
        documentDao.getById(id)?.toDomain()

    suspend fun getDocumentByPath(path: String): DocumentItem? =
        documentDao.getByFilePath(path)?.toDomain()

    suspend fun registerLocalPdf(
        file: File,
        title: String = file.nameWithoutExtension.ifBlank { "Document" },
        sourceUri: String? = null,
        pageCount: Int = 0,
        isEncrypted: Boolean = false,
    ): DocumentItem = withContext(Dispatchers.IO) {
        val existing = documentDao.getByFilePath(file.absolutePath)
        val now = System.currentTimeMillis()
        val entity = existing?.copy(
            title = title,
            fileSizeBytes = file.length(),
            pageCount = if (pageCount > 0) pageCount else existing.pageCount,
            lastOpenedAt = now,
            modifiedAt = file.lastModified().takeIf { it > 0 } ?: now,
            isEncrypted = isEncrypted,
            deletedAt = null,
        ) ?: DocumentEntity(
            id = UUID.randomUUID().toString(),
            title = title,
            filePath = file.absolutePath,
            sourceUri = sourceUri,
            pageCount = pageCount,
            fileSizeBytes = file.length(),
            lastOpenedAt = now,
            modifiedAt = file.lastModified().takeIf { it > 0 } ?: now,
            lastReadPage = 0,
            isStarred = false,
            isEncrypted = isEncrypted,
            thumbnailPath = null,
            deletedAt = null,
        )
        documentDao.upsert(entity)
        entity.toDomain()
    }

    suspend fun importPdfFromUri(uri: Uri): DocumentItem = withContext(Dispatchers.IO) {
        val displayName = resolveDisplayName(uri) ?: "Imported_${System.currentTimeMillis()}.pdf"
        val cleanName = displayName.replace(Regex("[^a-zA-Z0-9._\\- ]"), "_")
        val finalName = if (cleanName.endsWith(".pdf", ignoreCase = true)) cleanName else "$cleanName.pdf"
        val destFile = uniqueFile(documentsDir, finalName)
        val tempFile = File(destFile.parentFile, "${destFile.name}.tmp")

        context.contentResolver.openInputStream(uri)?.use { input ->
            tempFile.outputStream().use { output ->
                input.copyTo(output)
            }
        } ?: throw IllegalStateException("Unable to read selected document URI")

        if (!tempFile.renameTo(destFile)) {
            tempFile.copyTo(destFile, overwrite = true)
            tempFile.delete()
        }

        registerLocalPdf(
            file = destFile,
            title = destFile.nameWithoutExtension,
            sourceUri = uri.toString(),
        )
    }

    fun resolveDisplayName(uri: Uri): String? {
        if (uri.scheme == "file") return File(uri.path ?: return null).name
        return runCatching {
            context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
                ?.use { cursor ->
                    if (cursor.moveToFirst()) cursor.getString(0) else null
                }
        }.getOrNull()
    }

    suspend fun updateReadProgress(documentId: String, pageIndex: Int) {
        documentDao.updateProgress(documentId, pageIndex, System.currentTimeMillis())
        openTabDao.updateTabPage(documentId, pageIndex)
    }

    suspend fun updateDocumentMetadata(
        documentId: String,
        pageCount: Int,
        fileSizeBytes: Long,
        isEncrypted: Boolean,
    ) {
        documentDao.updateMetadata(
            id = documentId,
            pageCount = pageCount,
            sizeBytes = fileSizeBytes,
            modifiedAt = System.currentTimeMillis(),
            encrypted = isEncrypted,
        )
    }

    suspend fun toggleStarred(documentId: String, starred: Boolean) {
        documentDao.setStarred(documentId, starred)
    }

    suspend fun renameDocument(documentId: String, newTitle: String) {
        documentDao.rename(documentId, newTitle.trim())
    }

    suspend fun moveToTrash(documentId: String) {
        documentDao.moveToTrash(documentId, System.currentTimeMillis())
        openTabDao.closeTab(documentId)
    }

    suspend fun restoreFromTrash(documentId: String) {
        documentDao.restoreFromTrash(documentId)
    }

    suspend fun deletePermanently(documentId: String) = withContext(Dispatchers.IO) {
        val doc = documentDao.getById(documentId)
        if (doc != null) {
            runCatching { File(doc.filePath).delete() }
            doc.thumbnailPath?.let { runCatching { File(it).delete() } }
        }
        annotationDao.deleteAllForDocument(documentId)
        openTabDao.closeTab(documentId)
        documentDao.deletePermanently(documentId)
    }

    suspend fun purgeExpiredTrash(retentionDays: Int = 30) = withContext(Dispatchers.IO) {
        val cutoff = System.currentTimeMillis() - retentionDays * 24L * 60L * 60L * 1000L
        val expired = documentDao.getExpiredTrash(cutoff)
        expired.forEach { entity ->
            runCatching { File(entity.filePath).delete() }
            documentDao.deletePermanently(entity.id)
        }
    }

    suspend fun emptyTrash() = withContext(Dispatchers.IO) {
        val trashed = documentDao.getExpiredTrash(Long.MAX_VALUE)
        trashed.forEach { entity ->
            runCatching { File(entity.filePath).delete() }
        }
        documentDao.emptyTrash()
    }

    // --- Spaces / Collections ---
    fun observeSpaces(): Flow<List<SpaceCollection>> =
        spaceDao.observeSpaces().map { list ->
            list.map {
                SpaceCollection(
                    id = it.id,
                    name = it.name,
                    description = it.description,
                    createdAt = it.createdAt,
                    documentCount = it.documentCount,
                )
            }
        }

    fun observeDocumentsInSpace(spaceId: String): Flow<List<DocumentItem>> =
        spaceDao.observeDocumentsInSpace(spaceId).map { list -> list.map { it.toDomain() } }

    suspend fun getDocumentsInSpaceOnce(spaceId: String): List<DocumentItem> =
        spaceDao.getDocumentsInSpaceOnce(spaceId).map { it.toDomain() }

    suspend fun createSpace(name: String, description: String = ""): SpaceCollection {
        val entity = SpaceEntity(
            id = UUID.randomUUID().toString(),
            name = name.trim(),
            description = description.trim(),
            createdAt = System.currentTimeMillis(),
        )
        spaceDao.upsertSpace(entity)
        return SpaceCollection(entity.id, entity.name, entity.description, entity.createdAt, 0)
    }

    suspend fun deleteSpace(spaceId: String) {
        spaceDao.deleteSpace(spaceId)
    }

    suspend fun addDocumentToSpace(spaceId: String, documentId: String) {
        spaceDao.addDocumentToSpace(
            SpaceDocumentCrossRef(
                spaceId = spaceId,
                documentId = documentId,
                addedAt = System.currentTimeMillis(),
            )
        )
    }

    suspend fun removeDocumentFromSpace(spaceId: String, documentId: String) {
        spaceDao.removeDocumentFromSpace(spaceId, documentId)
    }

    // --- Bookmarks ---
    fun observeBookmarks(documentId: String): Flow<List<BookmarkItem>> =
        bookmarkDao.observeForDocument(documentId).map { list ->
            list.map {
                BookmarkItem(
                    id = it.id,
                    documentId = it.documentId,
                    pageIndex = it.pageIndex,
                    title = it.title,
                    sortOrder = it.sortOrder,
                    createdAt = it.createdAt,
                )
            }
        }

    suspend fun addOrUpdateBookmark(bookmark: BookmarkItem) {
        bookmarkDao.upsert(
            BookmarkEntity(
                id = bookmark.id,
                documentId = bookmark.documentId,
                pageIndex = bookmark.pageIndex,
                title = bookmark.title,
                sortOrder = bookmark.sortOrder,
                createdAt = bookmark.createdAt,
            )
        )
    }

    suspend fun reorderBookmarks(bookmarks: List<BookmarkItem>) {
        bookmarkDao.updateAll(
            bookmarks.mapIndexed { index, item ->
                BookmarkEntity(
                    id = item.id,
                    documentId = item.documentId,
                    pageIndex = item.pageIndex,
                    title = item.title,
                    sortOrder = index,
                    createdAt = item.createdAt,
                )
            }
        )
    }

    suspend fun deleteBookmark(id: String) = bookmarkDao.delete(id)

    // --- Annotations ---
    fun observeAnnotations(documentId: String): Flow<List<CachedAnnotation>> =
        annotationDao.observeForDocument(documentId).map { list -> list.map { it.toDomain() } }

    suspend fun getAnnotationsOnce(documentId: String): List<CachedAnnotation> =
        annotationDao.getForDocumentOnce(documentId).map { it.toDomain() }

    suspend fun saveAnnotation(annotation: CachedAnnotation) {
        annotationDao.upsert(annotation.toEntity())
    }

    suspend fun setAnnotationResolved(id: String, resolved: Boolean) {
        annotationDao.setResolved(id, resolved)
    }

    suspend fun deleteAnnotation(id: String) {
        annotationDao.delete(id)
    }

    suspend fun clearAnnotationsForDocument(documentId: String) {
        annotationDao.deleteAllForDocument(documentId)
    }

    // --- Signatures & Autofill ---
    fun observeSignatures(): Flow<List<SavedSignature>> =
        signatureDao.observeSignatures().map { list ->
            list.map {
                SavedSignature(
                    id = it.id,
                    label = it.label,
                    isInitials = it.isInitials,
                    imagePath = it.imagePath,
                    createdAt = it.createdAt,
                )
            }
        }

    suspend fun saveSignature(label: String, isInitials: Boolean, pngBytes: ByteArray): SavedSignature =
        withContext(Dispatchers.IO) {
            val id = UUID.randomUUID().toString()
            val file = File(signaturesDir, "sig_$id.png")
            file.writeBytes(pngBytes)
            val entity = SignatureEntity(
                id = id,
                label = label.ifBlank { if (isInitials) "Initials" else "Signature" },
                isInitials = isInitials,
                imagePath = file.absolutePath,
                createdAt = System.currentTimeMillis(),
            )
            signatureDao.upsertSignature(entity)
            SavedSignature(entity.id, entity.label, entity.isInitials, entity.imagePath, entity.createdAt)
        }

    suspend fun deleteSignature(id: String, imagePath: String) = withContext(Dispatchers.IO) {
        runCatching { File(imagePath).delete() }
        signatureDao.deleteSignature(id)
    }

    fun observeAutofillProfile(): Flow<AutofillProfile> =
        signatureDao.observeDefaultProfile().map { entity ->
            if (entity == null) {
                AutofillProfile()
            } else {
                AutofillProfile(
                    id = entity.id,
                    fullName = entity.fullName,
                    email = entity.email,
                    title = entity.title,
                    company = entity.company,
                    phone = entity.phone,
                )
            }
        }

    suspend fun saveAutofillProfile(profile: AutofillProfile) {
        signatureDao.upsertProfile(
            AutofillProfileEntity(
                id = "default",
                fullName = profile.fullName.trim(),
                email = profile.email.trim(),
                title = profile.title.trim(),
                company = profile.company.trim(),
                phone = profile.phone.trim(),
            )
        )
    }

    // --- Open Tabs ---
    fun observeOpenTabs(): Flow<List<OpenTabItem>> =
        openTabDao.observeOpenTabs().map { list ->
            list.map {
                OpenTabItem(
                    documentId = it.documentId,
                    title = it.title,
                    filePath = it.filePath,
                    currentPage = it.currentPage,
                    openedAt = it.openedAt,
                )
            }
        }

    suspend fun openTab(doc: DocumentItem) {
        openTabDao.upsertTab(
            OpenTabEntity(
                documentId = doc.id,
                title = doc.title,
                filePath = doc.filePath,
                currentPage = doc.lastReadPage,
                openedAt = System.currentTimeMillis(),
            )
        )
    }

    suspend fun closeTab(documentId: String) = openTabDao.closeTab(documentId)

    // --- SAF Folder Browsing (Supports ALL document formats: PDF, DOCX, XLSX, PPTX, TXT, MD, CSV, HTML, RTF, Images) ---
    suspend fun listSafDirectory(treeUriString: String): List<SafFileEntry> = withContext(Dispatchers.IO) {
        if (treeUriString.isBlank()) return@withContext emptyList()
        val uri = Uri.parse(treeUriString)
        val root = DocumentFile.fromTreeUri(context, uri) ?: return@withContext emptyList()
        val supportedExts = setOf("pdf", "docx", "doc", "xlsx", "xls", "csv", "pptx", "ppt", "txt", "md", "rtf", "html", "htm", "jpg", "jpeg", "png", "webp")
        root.listFiles()
            .filter { file ->
                val ext = file.name?.substringAfterLast('.', "")?.lowercase().orEmpty()
                file.isDirectory || ext in supportedExts || file.type == "application/pdf"
            }
            .map { file ->
                SafFileEntry(
                    name = file.name ?: "Unnamed",
                    uriString = file.uri.toString(),
                    isDirectory = file.isDirectory,
                    sizeBytes = file.length(),
                    lastModified = file.lastModified(),
                    mimeType = file.type,
                )
            }
            .sortedWith(compareByDescending<SafFileEntry> { it.isDirectory }.thenBy { it.name.lowercase() })
    }

    fun uniqueFile(dir: File, fileName: String): File {
        var candidate = File(dir, fileName)
        if (!candidate.exists()) return candidate
        val base = fileName.substringBeforeLast('.')
        val ext = fileName.substringAfterLast('.', "")
        var counter = 1
        while (candidate.exists()) {
            candidate = File(dir, if (ext.isNotEmpty()) "${base}_$counter.$ext" else "${base}_$counter")
            counter++
        }
        return candidate
    }

    private fun DocumentEntity.toDomain() = DocumentItem(
        id = id,
        title = title,
        filePath = filePath,
        sourceUri = sourceUri,
        pageCount = pageCount,
        fileSizeBytes = fileSizeBytes,
        lastOpenedAt = lastOpenedAt,
        modifiedAt = modifiedAt,
        lastReadPage = lastReadPage,
        isStarred = isStarred,
        isEncrypted = isEncrypted,
        thumbnailPath = thumbnailPath,
        deletedAt = deletedAt,
    )

    private fun AnnotationEntity.toDomain(): CachedAnnotation {
        val parsedKind = runCatching { AnnotationKind.valueOf(kind) }.getOrDefault(AnnotationKind.HIGHLIGHT)
        val parsedBounds = runCatching { json.decodeFromString<NormalizedRect>(boundsJson) }
            .getOrDefault(NormalizedRect(0f, 0f, 0f, 0f))
        val parsedPoints = runCatching { json.decodeFromString<List<NormalizedPoint>>(pointsJson) }
            .getOrDefault(emptyList())
        return CachedAnnotation(
            id = id,
            documentId = documentId,
            pageIndex = pageIndex,
            kind = parsedKind,
            author = author,
            colorArgb = colorArgb,
            opacity = opacity,
            strokeWidth = strokeWidth,
            textContent = textContent,
            bounds = parsedBounds,
            points = parsedPoints,
            attachmentPath = attachmentPath,
            measurementLabel = measurementLabel,
            createdAt = createdAt,
            resolved = resolved,
        )
    }

    private fun CachedAnnotation.toEntity() = AnnotationEntity(
        id = id,
        documentId = documentId,
        pageIndex = pageIndex,
        kind = kind.name,
        author = author,
        colorArgb = colorArgb,
        opacity = opacity,
        strokeWidth = strokeWidth,
        textContent = textContent,
        boundsJson = json.encodeToString(bounds),
        pointsJson = json.encodeToString(points),
        attachmentPath = attachmentPath,
        measurementLabel = measurementLabel,
        createdAt = createdAt,
        resolved = resolved,
    )
}
