package com.snapmap.app.data.local.entity

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

/**
 * Stempel Paspor Surabaya (Paket A) yang sudah didapat.
 * [landmarkId] merujuk ke id di assets/landmarks.json (Fase 3); satu landmark hanya satu stempel.
 */
@Entity(
    tableName = "stamps",
    foreignKeys = [
        ForeignKey(
            entity = PhotoEntryEntity::class,
            parentColumns = ["id"],
            childColumns = ["photoId"],
            onDelete = ForeignKey.SET_NULL,
        ),
    ],
    indices = [Index("photoId")],
)
data class StampEntity(
    @PrimaryKey val landmarkId: String,
    val photoId: Long? = null,
    val collectedAt: Long = System.currentTimeMillis(),
)
