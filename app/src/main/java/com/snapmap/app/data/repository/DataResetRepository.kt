package com.snapmap.app.data.repository

import com.snapmap.app.data.local.SnapMapDatabase
import com.snapmap.app.data.preferences.UserPreferences
import com.snapmap.app.data.storage.PhotoFileManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import javax.inject.Inject
import javax.inject.Singleton

/** "Hapus semua data": database, file foto, dan pengaturan (kecuali status onboarding). */
@Singleton
class DataResetRepository @Inject constructor(
    private val db: SnapMapDatabase,
    private val fileManager: PhotoFileManager,
    private val preferences: UserPreferences,
) {
    suspend fun deleteAll() = withContext(Dispatchers.IO) {
        db.clearAllTables()
        fileManager.deleteAll()
        preferences.resetAllExceptOnboarding()
    }
}
