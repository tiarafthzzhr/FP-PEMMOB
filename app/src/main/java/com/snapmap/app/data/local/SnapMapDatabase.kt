package com.snapmap.app.data.local

import androidx.room.Database
import androidx.room.RoomDatabase
import com.snapmap.app.data.local.dao.PhotoEntryDao
import com.snapmap.app.data.local.dao.StampDao
import com.snapmap.app.data.local.dao.TagDao
import com.snapmap.app.data.local.dao.TripDao
import com.snapmap.app.data.local.entity.PhotoEntryEntity
import com.snapmap.app.data.local.entity.PhotoTagCrossRef
import com.snapmap.app.data.local.entity.StampEntity
import com.snapmap.app.data.local.entity.TagEntity
import com.snapmap.app.data.local.entity.TripEntity

/** Database lokal SnapMap (SQLite via Room). Skema diekspor ke app/schemas. */
@Database(
    entities = [
        TripEntity::class,
        PhotoEntryEntity::class,
        TagEntity::class,
        PhotoTagCrossRef::class,
        StampEntity::class,
    ],
    version = 1,
    exportSchema = true,
)
abstract class SnapMapDatabase : RoomDatabase() {
    abstract fun tripDao(): TripDao
    abstract fun photoEntryDao(): PhotoEntryDao
    abstract fun tagDao(): TagDao
    abstract fun stampDao(): StampDao

    companion object {
        const val NAME = "snapmap.db"
    }
}
