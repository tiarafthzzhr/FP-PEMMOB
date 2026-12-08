package com.snapmap.app.data.local.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

/**
 * Satu perjalanan (trip). endTime == null berarti trip masih aktif.
 * Aturan "maksimal satu trip aktif" dijaga di TripRepository.
 */
@Entity(
    tableName = "trips",
    indices = [Index("endTime")],
)
data class TripEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val title: String,
    val description: String? = null,
    val startTime: Long,
    val endTime: Long? = null,
    @ColumnInfo(defaultValue = "0") val totalSteps: Int = 0,
    val coverPhotoId: Long? = null,
    val aiSummary: String? = null,
    val createdAt: Long = System.currentTimeMillis(),
)

val TripEntity.isActive: Boolean get() = endTime == null
