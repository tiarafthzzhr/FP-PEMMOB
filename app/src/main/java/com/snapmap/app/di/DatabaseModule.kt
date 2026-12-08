package com.snapmap.app.di

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.preferencesDataStore
import androidx.room.Room
import com.snapmap.app.data.local.SnapMapDatabase
import com.snapmap.app.data.local.dao.PhotoEntryDao
import com.snapmap.app.data.local.dao.StampDao
import com.snapmap.app.data.local.dao.TagDao
import com.snapmap.app.data.local.dao.TripDao
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

private val Context.settingsDataStore: DataStore<Preferences> by preferencesDataStore(name = "snapmap_settings")

/** Menyediakan database Room, DAO, dan DataStore sebagai singleton untuk seluruh aplikasi. */
@Module
@InstallIn(SingletonComponent::class)
object DatabaseModule {

    @Provides
    @Singleton
    fun provideDatabase(@ApplicationContext context: Context): SnapMapDatabase =
        Room.databaseBuilder(context, SnapMapDatabase::class.java, SnapMapDatabase.NAME).build()

    @Provides fun provideTripDao(db: SnapMapDatabase): TripDao = db.tripDao()
    @Provides fun providePhotoEntryDao(db: SnapMapDatabase): PhotoEntryDao = db.photoEntryDao()
    @Provides fun provideTagDao(db: SnapMapDatabase): TagDao = db.tagDao()
    @Provides fun provideStampDao(db: SnapMapDatabase): StampDao = db.stampDao()

    @Provides
    @Singleton
    fun provideDataStore(@ApplicationContext context: Context): DataStore<Preferences> =
        context.settingsDataStore
}
