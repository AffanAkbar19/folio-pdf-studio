package com.foliopdf.core.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface DocumentDao {
    @Query("SELECT * FROM documents WHERE deletedAt IS NULL ORDER BY lastOpenedAt DESC")
    fun observeActiveDocuments(): Flow<List<DocumentEntity>>

    @Query("SELECT * FROM documents WHERE deletedAt IS NULL AND isStarred = 1 ORDER BY lastOpenedAt DESC")
    fun observeStarredDocuments(): Flow<List<DocumentEntity>>

    @Query("SELECT * FROM documents WHERE deletedAt IS NOT NULL ORDER BY deletedAt DESC")
    fun observeTrashedDocuments(): Flow<List<DocumentEntity>>

    @Query("SELECT * FROM documents WHERE id = :id LIMIT 1")
    suspend fun getById(id: String): DocumentEntity?

    @Query("SELECT * FROM documents WHERE filePath = :path LIMIT 1")
    suspend fun getByFilePath(path: String): DocumentEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: DocumentEntity)

    @Query("UPDATE documents SET isStarred = :starred WHERE id = :id")
    suspend fun setStarred(id: String, starred: Boolean)

    @Query("UPDATE documents SET lastReadPage = :page, lastOpenedAt = :openedAt WHERE id = :id")
    suspend fun updateProgress(id: String, page: Int, openedAt: Long)

    @Query("UPDATE documents SET pageCount = :pageCount, fileSizeBytes = :sizeBytes, modifiedAt = :modifiedAt, isEncrypted = :encrypted WHERE id = :id")
    suspend fun updateMetadata(id: String, pageCount: Int, sizeBytes: Long, modifiedAt: Long, encrypted: Boolean)

    @Query("UPDATE documents SET title = :title WHERE id = :id")
    suspend fun rename(id: String, title: String)

    @Query("UPDATE documents SET deletedAt = :deletedAt WHERE id = :id")
    suspend fun moveToTrash(id: String, deletedAt: Long)

    @Query("UPDATE documents SET deletedAt = NULL WHERE id = :id")
    suspend fun restoreFromTrash(id: String)

    @Query("DELETE FROM documents WHERE id = :id")
    suspend fun deletePermanently(id: String)

    @Query("SELECT * FROM documents WHERE deletedAt IS NOT NULL AND deletedAt < :cutoffMs")
    suspend fun getExpiredTrash(cutoffMs: Long): List<DocumentEntity>

    @Query("DELETE FROM documents WHERE deletedAt IS NOT NULL")
    suspend fun emptyTrash()
}

data class SpaceWithCount(
    val id: String,
    val name: String,
    val description: String,
    val createdAt: Long,
    val documentCount: Int,
)

@Dao
interface SpaceDao {
    @Query(
        """
        SELECT s.id, s.name, s.description, s.createdAt,
               COUNT(CASE WHEN d.deletedAt IS NULL THEN sd.documentId ELSE NULL END) AS documentCount
        FROM spaces s
        LEFT JOIN space_documents sd ON s.id = sd.spaceId
        LEFT JOIN documents d ON sd.documentId = d.id
        GROUP BY s.id
        ORDER BY s.createdAt DESC
        """
    )
    fun observeSpaces(): Flow<List<SpaceWithCount>>

    @Query(
        """
        SELECT d.* FROM documents d
        INNER JOIN space_documents sd ON d.id = sd.documentId
        WHERE sd.spaceId = :spaceId AND d.deletedAt IS NULL
        ORDER BY sd.addedAt DESC
        """
    )
    fun observeDocumentsInSpace(spaceId: String): Flow<List<DocumentEntity>>

    @Query(
        """
        SELECT d.* FROM documents d
        INNER JOIN space_documents sd ON d.id = sd.documentId
        WHERE sd.spaceId = :spaceId AND d.deletedAt IS NULL
        ORDER BY sd.addedAt DESC
        """
    )
    suspend fun getDocumentsInSpaceOnce(spaceId: String): List<DocumentEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertSpace(space: SpaceEntity)

    @Query("DELETE FROM spaces WHERE id = :spaceId")
    suspend fun deleteSpace(spaceId: String)

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun addDocumentToSpace(crossRef: SpaceDocumentCrossRef)

    @Query("DELETE FROM space_documents WHERE spaceId = :spaceId AND documentId = :documentId")
    suspend fun removeDocumentFromSpace(spaceId: String, documentId: String)
}

@Dao
interface BookmarkDao {
    @Query("SELECT * FROM bookmarks WHERE documentId = :documentId ORDER BY sortOrder ASC, pageIndex ASC")
    fun observeForDocument(documentId: String): Flow<List<BookmarkEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(bookmark: BookmarkEntity)

    @Update
    suspend fun updateAll(bookmarks: List<BookmarkEntity>)

    @Query("DELETE FROM bookmarks WHERE id = :id")
    suspend fun delete(id: String)
}

@Dao
interface AnnotationDao {
    @Query("SELECT * FROM annotations WHERE documentId = :documentId ORDER BY pageIndex ASC, createdAt DESC")
    fun observeForDocument(documentId: String): Flow<List<AnnotationEntity>>

    @Query("SELECT * FROM annotations WHERE documentId = :documentId ORDER BY pageIndex ASC, createdAt ASC")
    suspend fun getForDocumentOnce(documentId: String): List<AnnotationEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(annotation: AnnotationEntity)

    @Query("UPDATE annotations SET resolved = :resolved WHERE id = :id")
    suspend fun setResolved(id: String, resolved: Boolean)

    @Query("DELETE FROM annotations WHERE id = :id")
    suspend fun delete(id: String)

    @Query("DELETE FROM annotations WHERE documentId = :documentId")
    suspend fun deleteAllForDocument(documentId: String)
}

@Dao
interface SignatureDao {
    @Query("SELECT * FROM signatures ORDER BY createdAt DESC")
    fun observeSignatures(): Flow<List<SignatureEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertSignature(signature: SignatureEntity)

    @Query("DELETE FROM signatures WHERE id = :id")
    suspend fun deleteSignature(id: String)

    @Query("SELECT * FROM autofill_profiles WHERE id = 'default' LIMIT 1")
    fun observeDefaultProfile(): Flow<AutofillProfileEntity?>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertProfile(profile: AutofillProfileEntity)
}

@Dao
interface OpenTabDao {
    @Query("SELECT * FROM open_tabs ORDER BY openedAt ASC")
    fun observeOpenTabs(): Flow<List<OpenTabEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertTab(tab: OpenTabEntity)

    @Query("UPDATE open_tabs SET currentPage = :page WHERE documentId = :documentId")
    suspend fun updateTabPage(documentId: String, page: Int)

    @Query("DELETE FROM open_tabs WHERE documentId = :documentId")
    suspend fun closeTab(documentId: String)

    @Query("DELETE FROM open_tabs")
    suspend fun closeAllTabs()
}
