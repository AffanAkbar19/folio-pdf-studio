package com.foliopdf.core.data.local

import androidx.room.Database
import androidx.room.RoomDatabase

@Database(
    entities = [
        DocumentEntity::class,
        SpaceEntity::class,
        SpaceDocumentCrossRef::class,
        BookmarkEntity::class,
        AnnotationEntity::class,
        SignatureEntity::class,
        AutofillProfileEntity::class,
        OpenTabEntity::class,
    ],
    version = 1,
    exportSchema = false,
)
abstract class FolioDatabase : RoomDatabase() {
    abstract fun documentDao(): DocumentDao
    abstract fun spaceDao(): SpaceDao
    abstract fun bookmarkDao(): BookmarkDao
    abstract fun annotationDao(): AnnotationDao
    abstract fun signatureDao(): SignatureDao
    abstract fun openTabDao(): OpenTabDao
}
