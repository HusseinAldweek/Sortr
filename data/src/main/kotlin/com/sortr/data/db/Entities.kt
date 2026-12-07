package com.sortr.data.db

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Fts4
import androidx.room.FtsOptions
import androidx.room.Index
import androidx.room.PrimaryKey
import com.sortr.domain.model.ActionType
import com.sortr.domain.model.MediaType
import com.sortr.domain.model.PhotoStatus

@Entity(
    tableName = "photos",
    indices = [Index("status"), Index("dateTaken"), Index("indexed"), Index("relativePath")],
)
@Suppress("ArrayInDataClass")
data class PhotoEntity(
    @PrimaryKey val mediaStoreId: Long,
    val uri: String,
    val displayName: String,
    val mimeType: String,
    val dateTaken: Long,
    val size: Long,
    val width: Int,
    val height: Int,
    val bucketName: String?,
    val relativePath: String?,
    /** MediaStore DATE_MODIFIED (seconds), used to spot edited files during sync. */
    val dateModified: Long,
    val status: PhotoStatus,
    val statusChangedAt: Long,
    /** Scanned for faces. */
    val indexed: Boolean = false,
    /** Perceptual hash for finding duplicates; null until analysed. */
    val dHash: Long? = null,
    /** Sharpness score; null until analysed, −1 if the photo couldn't be read. */
    val blurScore: Double? = null,
    /** How much detail the photo has (see BlurMeter); null until analysed, −1 if unreadable. */
    @ColumnInfo(defaultValue = "NULL")
    val detailScore: Double? = null,
    @ColumnInfo(defaultValue = "'IMAGE'")
    val mediaType: MediaType = MediaType.IMAGE,
    /** Video length in milliseconds; null for photos. */
    @ColumnInfo(defaultValue = "NULL")
    val durationMs: Long? = null,
    /**
     * Found by reading a folder the gallery hides (e.g. WhatsApp's sent media), not through
     * MediaStore. Such rows have negative ids and a document [uri].
     */
    @ColumnInfo(defaultValue = "0")
    val fromHiddenFolder: Boolean = false,
    /**
     * Fingerprint of the file's bytes, for finding exact copies. Only worked out for files whose
     * size matches another file's; "" when the file couldn't be read.
     */
    @ColumnInfo(defaultValue = "NULL")
    val contentHash: String? = null,
    /** SmartCategory bits (documents, food, pets…); null until the photo has been read. */
    @ColumnInfo(defaultValue = "NULL")
    val smartCategories: Int? = null,
    /**
     * Album this photo was sorted into but hasn't been moved to yet (GF mode); moves wait so one
     * Android confirmation can cover them all.
     */
    @ColumnInfo(defaultValue = "NULL")
    val pendingMovePath: String? = null,
    /** Android's own favorite flag, read during sync and set through its dialog. */
    @ColumnInfo(defaultValue = "0")
    val isFavorite: Boolean = false,
    /**
     * Videos only: perceptual hashes of a few frames (VideoSimilarity's format), for finding
     * near-identical clips. Null until read; "" if the video couldn't be read.
     */
    @ColumnInfo(defaultValue = "NULL")
    val videoHashes: String? = null,
    /** Where it was taken, read from the file; null when it has no location (or not read yet). */
    @ColumnInfo(defaultValue = "NULL")
    val latitude: Double? = null,
    @ColumnInfo(defaultValue = "NULL")
    val longitude: Double? = null,
    /** Country (ISO code) and GeoNames city id of [latitude]/[longitude]; null city = country only. */
    @ColumnInfo(defaultValue = "NULL")
    val placeCountry: String? = null,
    @ColumnInfo(defaultValue = "NULL")
    val placeId: Int? = null,
    /** City and country names in English and Arabic, for search (see PlaceText.searchText). */
    @ColumnInfo(defaultValue = "NULL")
    val placeText: String? = null,
    /** The location has been looked for (found or not). */
    @ColumnInfo(defaultValue = "0")
    val locationRead: Boolean = false,
    /** How well exposed the photo is, 0–1 (see Exposure); null until analysed, −1 if unreadable. */
    @ColumnInfo(defaultValue = "NULL")
    val exposureScore: Double? = null,
    /**
     * How good the faces look (eyes open, smiling; see BestShot.photoScore), only worked out for
     * photos in a group of similar photos. −1 for no faces; null until checked.
     */
    @ColumnInfo(defaultValue = "NULL")
    val faceScore: Double? = null,
    /** Looked at again for small faces (the "Include small faces" setting). */
    @ColumnInfo(defaultValue = "0")
    val smallFacesChecked: Boolean = false,
    /**
     * What's in the photo, from the image model (see ContentVectors); null until read, empty if
     * the photo couldn't be read.
     */
    @ColumnInfo(defaultValue = "NULL")
    val contentVector: ByteArray? = null,
)

/**
 * A decision on a photo that dropped out of "Select photos" access. If the photo is selected
 * again (same id, or the same album, name and size), the decision is put back. Kept 90 days.
 */
@Entity(
    tableName = "remembered_decisions",
    indices = [Index("rememberedAt")],
)
data class RememberedDecisionEntity(
    @PrimaryKey val mediaStoreId: Long,
    val relativePath: String?,
    val displayName: String,
    val size: Long,
    val status: PhotoStatus,
    val statusChangedAt: Long,
    val rememberedAt: Long,
)

/**
 * A photo the user took out of a category ([category] is its SmartCategory bit). Photos that look
 * very much like it leave the category too (see CategoryCorrections).
 */
@Entity(tableName = "category_corrections", primaryKeys = ["photoId", "category"])
data class CategoryCorrectionEntity(
    val photoId: Long,
    val category: Int,
    val correctedAt: Long,
)

/** Text read from photos, for searching. Rows of photos that went into the vault are deleted. */
@Fts4(tokenizer = FtsOptions.TOKENIZER_UNICODE61)
@Entity(tableName = "photo_text")
data class PhotoTextEntity(
    @PrimaryKey @ColumnInfo(name = "rowid") val photoId: Long,
    val text: String,
)

@Entity(
    tableName = "faces",
    foreignKeys = [
        ForeignKey(
            entity = PhotoEntity::class,
            parentColumns = ["mediaStoreId"],
            childColumns = ["photoId"],
            onDelete = ForeignKey.CASCADE,
        ),
        ForeignKey(
            entity = PersonEntity::class,
            parentColumns = ["id"],
            childColumns = ["personId"],
            onDelete = ForeignKey.SET_NULL,
        ),
    ],
    indices = [Index("photoId"), Index("personId")],
)
class FaceEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val photoId: Long,
    /** Bounding box in units of 1/10,000 of the photo's displayed width and height. */
    val left: Int,
    val top: Int,
    val right: Int,
    val bottom: Int,
    /** L2-normalised embedding, little-endian float32. */
    val embedding: ByteArray,
    val personId: Long?,
    /** Similarity to the person's average when the face was placed. */
    val confidence: Float,
    /** FaceQuality ordinal: 0 weak, 1 good. */
    @ColumnInfo(defaultValue = "0")
    val quality: Int = 0,
    /** The user said this face isn't this person. */
    @ColumnInfo(defaultValue = "NULL")
    val rejectedPersonId: Long? = null,
    /** For a face found in a video: where in the video (ms) the frame was taken. Null for photos. */
    @ColumnInfo(defaultValue = "NULL")
    val frameMs: Long? = null,
)

@Entity(tableName = "people")
class PersonEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String?,
    /** Plain average of the member embeddings (not re-normalised). */
    val averageEmbedding: ByteArray,
    /** Reserved for a user-chosen cover; screens use the person's largest clear face. */
    val coverFaceId: Long?,
    val hidden: Boolean = false,
    /** Members counted in [averageEmbedding]. */
    val faceCount: Int = 0,
    /** Named, merged, hidden or corrected by the user, so regrouping leaves it alone. */
    @ColumnInfo(defaultValue = "0")
    val pinned: Boolean = false,
    /** The person's looks (FaceMath.encodeLooks); null until worked out. */
    @ColumnInfo(defaultValue = "NULL")
    val looks: ByteArray? = null,
)

/** Two people the user said aren't the same person, so "Same person?" isn't asked again. [low] < [high]. */
@Entity(tableName = "people_apart", primaryKeys = ["low", "high"])
class PeopleApartEntity(
    val low: Long,
    val high: Long,
)

/** BOX_SCALE units per photo width or height. */
const val BOX_SCALE = 10_000

@Entity(
    tableName = "vault_items",
    indices = [Index("sourceMediaStoreId"), Index("contentSha256")],
)
class VaultItemEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val encryptedFilePath: String,
    val thumbnailPath: String?,
    val originalName: String,
    val mimeType: String,
    val originalSize: Long,
    val dateTaken: Long,
    val iv: ByteArray,
    /** Per-file data key, encrypted with the Keystore master key. */
    val wrappedKey: ByteArray,
    val addedAt: Long,
    /** Gallery entry this was copied from, until the original has been removed. */
    val sourceMediaStoreId: Long?,
    val originalRemoved: Boolean = false,
    /** Hex SHA-256 of the plaintext, used to skip duplicates when importing a backup. */
    @ColumnInfo(defaultValue = "NULL")
    val contentSha256: String? = null,
    @ColumnInfo(defaultValue = "0")
    val width: Int = 0,
    @ColumnInfo(defaultValue = "0")
    val height: Int = 0,
    /** Album the photo came from, so restoring can put it back there. Null for backup imports. */
    @ColumnInfo(defaultValue = "NULL")
    val originalRelativePath: String? = null,
)

/** Action log, used for undo and stats. No foreign key: rows outlive deleted photos. */
@Entity(
    tableName = "actions",
    indices = [Index("photoId"), Index("timestamp")],
)
data class ActionEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val photoId: Long,
    val action: ActionType,
    val previousStatus: PhotoStatus?,
    val sizeBytes: Long,
    val timestamp: Long,
)
