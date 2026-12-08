package com.snapmap.app.data.local.entity

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index

/** Tabel penghubung many-to-many foto ↔ tag, beserta confidence dari ML Kit. */
@Entity(
    tableName = "photo_tag_cross_ref",
    primaryKeys = ["photoId", "tagId"],
    foreignKeys = [
        ForeignKey(
            entity = PhotoEntryEntity::class,
            parentColumns = ["id"],
            childColumns = ["photoId"],
            onDelete = ForeignKey.CASCADE,
        ),
        ForeignKey(
            entity = TagEntity::class,
            parentColumns = ["id"],
            childColumns = ["tagId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [Index("tagId")],
)
data class PhotoTagCrossRef(
    val photoId: Long,
    val tagId: Long,
    val confidence: Float? = null,
)
