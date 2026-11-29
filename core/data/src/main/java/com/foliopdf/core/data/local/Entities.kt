package com.foliopdf.core.data.local

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(tableName = "documents")
data class DocumentEntity(
    @PrimaryKey val id: String,
    val title: String,
    val filePath: String,
    val sourceUri: String?,
    val pageCount: Int,
    val fileSizeBytes: Long,
    val lastOpenedAt: Long,
    val modifiedAt: Long,
    val lastReadPage: Int,
    val isStarred: Boolean,
    val isEncrypted: Boolean,
    val thumbnailPath: String?,
    val deletedAt: Long?,
)

@Entity(tableName = "spaces")
data class SpaceEntity(
    @PrimaryKey val id: String,
    val name: String,
    val description: String,
    val createdAt: Long,
)

@Entity(
    tableName = "space_documents",
    primaryKeys = ["spaceId", "documentId"],
    foreignKeys = [
        ForeignKey(
            entity = SpaceEntity::class,
            parentColumns = ["id"],
            childColumns = ["spaceId"],
            onDelete = ForeignKey.CASCADE,
        ),
        ForeignKey(
            entity = DocumentEntity::class,
            parentColumns = ["id"],
            childColumns = ["documentId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [Index("documentId")],
)
data class SpaceDocumentCrossRef(
    val spaceId: String,
    val documentId: String,
    val addedAt: Long,
)

@Entity(
    tableName = "bookmarks",
    indices = [Index("documentId")],
)
data class BookmarkEntity(
    @PrimaryKey val id: String,
    val documentId: String,
    val pageIndex: Int,
    val title: String,
    val sortOrder: Int,
    val createdAt: Long,
)

@Entity(
    tableName = "annotations",
    indices = [Index("documentId"), Index("pageIndex")],
)
data class AnnotationEntity(
    @PrimaryKey val id: String,
    val documentId: String,
    val pageIndex: Int,
    val kind: String,
    val author: String,
    val colorArgb: Long,
    val opacity: Float,
    val strokeWidth: Float,
    val textContent: String,
    val boundsJson: String,
    val pointsJson: String,
    val attachmentPath: String?,
    val measurementLabel: String?,
    val createdAt: Long,
    val resolved: Boolean,
)

@Entity(tableName = "signatures")
data class SignatureEntity(
    @PrimaryKey val id: String,
    val label: String,
    val isInitials: Boolean,
    val imagePath: String,
    val createdAt: Long,
)

@Entity(tableName = "autofill_profiles")
data class AutofillProfileEntity(
    @PrimaryKey val id: String,
    val fullName: String,
    val email: String,
    val title: String,
    val company: String,
    val phone: String,
)

@Entity(tableName = "open_tabs")
data class OpenTabEntity(
    @PrimaryKey val documentId: String,
    val title: String,
    val filePath: String,
    val currentPage: Int,
    val openedAt: Long,
)
