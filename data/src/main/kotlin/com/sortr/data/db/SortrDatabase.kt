package com.sortr.data.db

import androidx.room.AutoMigration
import androidx.room.Database
import androidx.room.RoomDatabase
import androidx.room.TypeConverters
import androidx.room.migration.AutoMigrationSpec
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [
        PhotoEntity::class,
        FaceEntity::class,
        PersonEntity::class,
        VaultItemEntity::class,
        ActionEntity::class,
        PhotoTextEntity::class,
        RememberedDecisionEntity::class,
        PeopleApartEntity::class,
        CategoryCorrectionEntity::class,
    ],
    version = SortrDatabase.VERSION,
    exportSchema = true,
    autoMigrations = [
        // v2: vault content hash and dimensions.
        AutoMigration(from = 1, to = 2),
        // v3: face quality, rejected-person links, pinned people, index on photos.indexed.
        AutoMigration(from = 2, to = 3),
        // v4: videos (media type, duration) and an index for grouping by album.
        AutoMigration(from = 3, to = 4),
        // v5: the album a vault photo came from.
        AutoMigration(from = 4, to = 5),
        // v6: photos and videos read from folders the gallery hides (WhatsApp).
        AutoMigration(from = 5, to = 6),
        // v7: content fingerprints for exact duplicates.
        AutoMigration(from = 6, to = 7),
        // v8: smart categories and the photo_text search table.
        AutoMigration(from = 7, to = 8),
        // v9: albums photos are waiting to be moved to.
        AutoMigration(from = 8, to = 9),
        // v10: favorites, and decisions remembered while a photo is out of "Select photos" access.
        AutoMigration(from = 9, to = 10),
        // v11: frame hashes for similar videos, and faces found in videos.
        AutoMigration(from = 10, to = 11),
        // v12: where photos were taken.
        AutoMigration(from = 11, to = 12),
        // v13: how much detail a photo has; photos are checked for blur again with the new check.
        AutoMigration(from = 12, to = 13, spec = SortrDatabase.RecheckBlur::class),
        // v14: exposure and faces for picking the best shot; photos are checked again for exposure.
        AutoMigration(from = 13, to = 14, spec = SortrDatabase.RecheckBlur::class),
        // v15: several looks per person, and people the user said aren't the same.
        AutoMigration(from = 14, to = 15),
        // v16: group photos looked at again for small faces.
        AutoMigration(from = 15, to = 16),
        // v17: what's in each photo (image model), for similar photos and "More like this", and
        // photos taken out of a category.
        AutoMigration(from = 16, to = 17),
    ],
)
@TypeConverters(Converters::class)
abstract class SortrDatabase : RoomDatabase() {
    abstract fun photoDao(): PhotoDao
    abstract fun actionDao(): ActionDao
    abstract fun vaultDao(): VaultDao
    abstract fun faceDao(): FaceDao
    abstract fun libraryDao(): LibraryDao

    companion object {
        /** Raise by one with every schema change, and add an AutoMigration above. */
        const val VERSION = 17
    }

    /** The photo check changed: photos are looked at again in the background. Their hashes stay. */
    class RecheckBlur : AutoMigrationSpec {
        override fun onPostMigrate(db: SupportSQLiteDatabase) {
            db.execSQL("UPDATE photos SET blurScore = NULL WHERE mediaType = 'IMAGE' AND blurScore >= 0")
        }
    }
}
