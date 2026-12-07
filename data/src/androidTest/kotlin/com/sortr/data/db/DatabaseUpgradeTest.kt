package com.sortr.data.db

import android.content.ContentValues
import android.database.sqlite.SQLiteDatabase
import androidx.room.Room
import androidx.room.testing.MigrationTestHelper
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * Every database upgrade keeps the user's data. Each step is checked on its own, and a version 1
 * database full of sample rows is upgraded all the way to the latest version.
 *
 * Run on a phone or emulator: `gradle :data:connectedDebugAndroidTest`.
 */
@RunWith(AndroidJUnit4::class)
class DatabaseUpgradeTest {

    @get:Rule
    val helper = MigrationTestHelper(
        InstrumentationRegistry.getInstrumentation(),
        SortrDatabase::class.java,
        listOf(SortrDatabase.RecheckBlur()),
    )

    @Test
    fun everyStepUpgrades() {
        for (version in FIRST until LATEST) {
            val name = "step-$version.db"
            helper.createDatabase(name, version).close()
            // Checks the upgraded tables match what the app expects at the next version exactly.
            helper.runMigrationsAndValidate(name, version + 1, true).close()
        }
    }

    @Test
    fun versionOneDataSurvivesEveryUpgrade() {
        helper.createDatabase(DB, FIRST).use { db ->
            db.insert("photos", photo(1, status = "KEPT", dHash = 12345L, blurScore = 250.0))
            db.insert("photos", photo(2, status = "TRASHED", dHash = null, blurScore = 50.0))
            db.insert("people", values("id" to 1, "name" to "Sara", "averageEmbedding" to EMBEDDING, "coverFaceId" to 1, "hidden" to 0, "faceCount" to 1))
            db.insert(
                "faces",
                values("id" to 1, "photoId" to 1, "left" to 10, "top" to 20, "right" to 30, "bottom" to 40, "embedding" to EMBEDDING, "personId" to 1, "confidence" to 0.9),
            )
            db.insert(
                "vault_items",
                values(
                    "id" to 1, "encryptedFilePath" to "vault/1.enc", "thumbnailPath" to "vault/1.thumb", "originalName" to "IMG_3.jpg",
                    "mimeType" to "image/jpeg", "originalSize" to 3000, "dateTaken" to 900, "iv" to byteArrayOf(1), "wrappedKey" to byteArrayOf(2),
                    "addedAt" to 1700, "sourceMediaStoreId" to 3, "originalRemoved" to 1,
                ),
            )
            db.insert("actions", values("id" to 1, "photoId" to 2, "action" to "DELETE", "previousStatus" to "UNREVIEWED", "sizeBytes" to 2000, "timestamp" to 1800))
        }

        helper.runMigrationsAndValidate(DB, LATEST, true).use { db ->
            db.query("SELECT status, dHash, blurScore, mediaType, isFavorite, smallFacesChecked FROM photos ORDER BY mediaStoreId").use { c ->
                assertEquals(2, c.count)
                c.moveToFirst()
                assertEquals("KEPT", c.getString(0))
                assertEquals(12345L, c.getLong(1))
                // The photo check changed in versions 13 and 14: photos are measured again, hashes stay.
                assertTrue(c.isNull(2))
                assertEquals("IMAGE", c.getString(3))
                assertEquals(0, c.getInt(4))
                assertEquals(0, c.getInt(5))
                c.moveToNext()
                assertEquals("TRASHED", c.getString(0))
            }
            db.query("SELECT name, pinned, looks FROM people").use { c ->
                c.moveToFirst()
                assertEquals("Sara", c.getString(0))
                assertEquals(0, c.getInt(1))
                assertTrue(c.isNull(2))
            }
            db.query("SELECT personId, embedding, quality, rejectedPersonId FROM faces").use { c ->
                c.moveToFirst()
                assertEquals(1L, c.getLong(0))
                assertContentEquals(EMBEDDING, c.getBlob(1))
                assertEquals(0, c.getInt(2))
                assertTrue(c.isNull(3))
            }
            db.query("SELECT encryptedFilePath, wrappedKey, originalRemoved FROM vault_items").use { c ->
                c.moveToFirst()
                assertEquals("vault/1.enc", c.getString(0))
                assertContentEquals(byteArrayOf(2), c.getBlob(1))
                assertEquals(1, c.getInt(2))
            }
            db.query("SELECT action, previousStatus FROM actions").use { c ->
                c.moveToFirst()
                assertEquals("DELETE", c.getString(0))
                assertEquals("UNREVIEWED", c.getString(1))
            }
        }

        // The app itself opens the upgraded database without complaint.
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val room = Room.databaseBuilder(context, SortrDatabase::class.java, DB).build()
        try {
            room.openHelper.writableDatabase.query("SELECT COUNT(*) FROM photos").use { c ->
                c.moveToFirst()
                assertEquals(2, c.getInt(0))
            }
        } finally {
            room.close()
        }
    }

    @Test
    fun laterTablesSurviveAndTheBlurCheckRunsAgain() {
        helper.createDatabase(DB_12, 12).use { db ->
            db.insert("photos", photo(1, status = "UNREVIEWED", dHash = 7L, blurScore = 50.0, extra = values("placeText" to " amman ", "locationRead" to 1)))
            // −1 means the photo couldn't be read; that stays as it is.
            db.insert("photos", photo(2, status = "UNREVIEWED", dHash = null, blurScore = -1.0))
            db.insert("photos", photo(3, status = "KEPT", dHash = null, blurScore = 80.0, extra = values("mediaType" to "VIDEO", "durationMs" to 4000)))
            db.execSQL("INSERT INTO photo_text (rowid, text) VALUES (1, 'receipt total')")
            db.insert(
                "remembered_decisions",
                values("mediaStoreId" to 9, "relativePath" to "DCIM/", "displayName" to "a.jpg", "size" to 10, "status" to "KEPT", "statusChangedAt" to 1, "rememberedAt" to 2),
            )
        }

        helper.runMigrationsAndValidate(DB_12, LATEST, true).use { db ->
            db.query("SELECT blurScore, dHash, placeText FROM photos ORDER BY mediaStoreId").use { c ->
                c.moveToFirst()
                assertTrue(c.isNull(0))
                assertEquals(7L, c.getLong(1))
                assertEquals(" amman ", c.getString(2))
                c.moveToNext()
                assertEquals(-1.0, c.getDouble(0))
                c.moveToNext()
                assertEquals(80.0, c.getDouble(0))
            }
            db.query("SELECT rowid FROM photo_text WHERE photo_text MATCH 'receipt'").use { c ->
                assertEquals(1, c.count)
            }
            db.query("SELECT status FROM remembered_decisions WHERE mediaStoreId = 9").use { c ->
                c.moveToFirst()
                assertEquals("KEPT", c.getString(0))
            }
            // v17: every photo is read by the image model again, and no category corrections yet.
            db.query("SELECT COUNT(*) FROM photos WHERE contentVector IS NULL").use { c ->
                c.moveToFirst()
                assertEquals(3, c.getInt(0))
            }
            db.query("SELECT COUNT(*) FROM category_corrections").use { c ->
                c.moveToFirst()
                assertEquals(0, c.getInt(0))
            }
        }
    }

    private fun SupportSQLiteDatabase.insert(table: String, values: ContentValues) {
        insert(table, SQLiteDatabase.CONFLICT_ABORT, values)
    }

    private fun photo(id: Long, status: String, dHash: Long?, blurScore: Double, extra: ContentValues = ContentValues()) = values(
        "mediaStoreId" to id, "uri" to "content://media/external/images/media/$id", "displayName" to "IMG_$id.jpg",
        "mimeType" to "image/jpeg", "dateTaken" to 1000 + id, "size" to 2000, "width" to 4000, "height" to 3000,
        "bucketName" to "Camera", "relativePath" to "DCIM/Camera/", "dateModified" to 1500, "status" to status,
        "statusChangedAt" to 1600, "indexed" to 1, "dHash" to dHash, "blurScore" to blurScore,
    ).apply { putAll(extra) }

    private fun values(vararg pairs: Pair<String, Any?>) = ContentValues().apply {
        for ((key, value) in pairs) {
            when (value) {
                null -> putNull(key)
                is String -> put(key, value)
                is Int -> put(key, value)
                is Long -> put(key, value)
                is Double -> put(key, value)
                is ByteArray -> put(key, value)
                else -> error("Unsupported value for $key")
            }
        }
    }

    private companion object {
        const val FIRST = 1
        const val LATEST = SortrDatabase.VERSION
        const val DB = "upgrade-test.db"
        const val DB_12 = "upgrade-test-12.db"
        val EMBEDDING = byteArrayOf(1, 2, 3, 4)
    }
}
