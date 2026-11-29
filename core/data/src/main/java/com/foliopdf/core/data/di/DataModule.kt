package com.foliopdf.core.data.di

import android.content.Context
import androidx.room.Room
import com.foliopdf.core.data.local.AnnotationDao
import com.foliopdf.core.data.local.BookmarkDao
import com.foliopdf.core.data.local.DocumentDao
import com.foliopdf.core.data.local.FolioDatabase
import com.foliopdf.core.data.local.OpenTabDao
import com.foliopdf.core.data.local.SignatureDao
import com.foliopdf.core.data.local.SpaceDao
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object DataModule {

    @Provides
    @Singleton
    fun provideDatabase(@ApplicationContext context: Context): FolioDatabase =
        Room.databaseBuilder(
            context,
            FolioDatabase::class.java,
            "folio_pdf_studio.db",
        ).fallbackToDestructiveMigration().build()

    @Provides
    fun provideDocumentDao(db: FolioDatabase): DocumentDao = db.documentDao()

    @Provides
    fun provideSpaceDao(db: FolioDatabase): SpaceDao = db.spaceDao()

    @Provides
    fun provideBookmarkDao(db: FolioDatabase): BookmarkDao = db.bookmarkDao()

    @Provides
    fun provideAnnotationDao(db: FolioDatabase): AnnotationDao = db.annotationDao()

    @Provides
    fun provideSignatureDao(db: FolioDatabase): SignatureDao = db.signatureDao()

    @Provides
    fun provideOpenTabDao(db: FolioDatabase): OpenTabDao = db.openTabDao()
}
