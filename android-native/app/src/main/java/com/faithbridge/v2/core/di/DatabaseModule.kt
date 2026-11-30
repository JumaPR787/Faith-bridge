package com.faithbridge.v2.core.di

import android.content.Context
import androidx.room.Room
import com.faithbridge.v2.bible.BibleRepository
import com.faithbridge.v2.bible.VerseLookup
import com.faithbridge.v2.data.db.BibleDao
import com.faithbridge.v2.data.db.FaithBridgeDatabase
import com.faithbridge.v2.data.db.GlossaryDao
import com.faithbridge.v2.glossary.GlossaryRepository
import com.faithbridge.v2.glossary.GlossarySource
import dagger.Binds
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object DatabaseModule {
    @Provides
    @Singleton
    fun provideDatabase(@ApplicationContext context: Context): FaithBridgeDatabase =
        Room.databaseBuilder(context, FaithBridgeDatabase::class.java, FaithBridgeDatabase.NAME)
            .addMigrations(FaithBridgeDatabase.MIGRATION_1_2)
            .build()

    @Provides
    fun provideGlossaryDao(db: FaithBridgeDatabase): GlossaryDao = db.glossaryDao()

    @Provides
    fun provideBibleDao(db: FaithBridgeDatabase): BibleDao = db.bibleDao()

    @Provides
    fun provideHistoryDao(db: FaithBridgeDatabase): com.faithbridge.v2.data.db.HistoryDao = db.historyDao()
}

@Module
@InstallIn(SingletonComponent::class)
abstract class ContentModule {
    @Binds
    abstract fun bindGlossarySource(impl: GlossaryRepository): GlossarySource

    @Binds
    abstract fun bindVerseLookup(impl: BibleRepository): VerseLookup
}
