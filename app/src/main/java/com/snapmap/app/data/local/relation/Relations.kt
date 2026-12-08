package com.snapmap.app.data.local.relation

import androidx.room.Embedded
import androidx.room.Junction
import androidx.room.Relation
import com.snapmap.app.data.local.entity.PhotoEntryEntity
import com.snapmap.app.data.local.entity.PhotoTagCrossRef
import com.snapmap.app.data.local.entity.TagEntity
import com.snapmap.app.data.local.entity.TripEntity

/** Trip beserta seluruh fotonya (relasi one-to-many). */
data class TripWithPhotos(
    @Embedded val trip: TripEntity,
    @Relation(parentColumn = "id", entityColumn = "tripId")
    val photos: List<PhotoEntryEntity>,
)

/** @Relation tidak bisa mengurutkan, jadi diurutkan di sini: takenAt ASC (untuk timeline & polyline). */
val TripWithPhotos.photosByTime: List<PhotoEntryEntity> get() = photos.sortedBy { it.takenAt }

/** Foto beserta tag-tagnya (relasi many-to-many lewat tabel photo_tag_cross_ref). */
data class PhotoWithTags(
    @Embedded val photo: PhotoEntryEntity,
    @Relation(
        parentColumn = "id",
        entityColumn = "id",
        associateBy = Junction(
            value = PhotoTagCrossRef::class,
            parentColumn = "photoId",
            entityColumn = "tagId",
        ),
    )
    val tags: List<TagEntity>,
)

/** Tag + jumlah foto yang memakainya (untuk filter peta & statistik). */
data class TagWithCount(
    val id: Long,
    val name: String,
    val isAiGenerated: Boolean,
    val photoCount: Int,
)
