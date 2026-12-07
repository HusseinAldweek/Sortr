package com.sortr.domain.repository

import kotlinx.coroutines.flow.Flow

interface AppSettings {

    val onboardingDone: Flow<Boolean>

    suspend fun setOnboardingDone()

    /** Cosine similarity needed for two faces to count as the same person. */
    val faceSimilarityThreshold: Flow<Float>

    suspend fun setFaceSimilarityThreshold(value: Float)

    val scanOnlyWhileCharging: Flow<Boolean>

    suspend fun setScanOnlyWhileCharging(value: Boolean)

    /** Look again for small faces (people in the back) in group photos. Off by default: slower. */
    val includeSmallFaces: Flow<Boolean>

    suspend fun setIncludeSmallFaces(value: Boolean)

    /** Whether Sortr has already asked to show the scanning notification. */
    val notificationPermissionAsked: Flow<Boolean>

    suspend fun setNotificationPermissionAsked()

    /** How the album list is ordered; null until the user picks one. */
    val albumSort: Flow<String?>

    suspend fun setAlbumSort(value: String)

    /** Folders outside the gallery the user let Sortr read (document tree URIs). */
    val hiddenFolders: Flow<Set<String>>

    suspend fun addHiddenFolder(treeUri: String)

    suspend fun removeHiddenFolder(treeUri: String)

    /** The user closed the Home card offering hidden WhatsApp media. */
    val whatsAppPromptDismissed: Flow<Boolean>

    suspend fun dismissWhatsAppPrompt()

    /** Photos to sort each day; 0 means no goal. */
    val dailyGoal: Flow<Int>

    suspend fun setDailyGoal(value: Int)

    /** GF mode's Settings section was revealed (tap the version 7 times). */
    val gfModeUnlocked: Flow<Boolean>

    suspend fun setGfModeUnlocked(value: Boolean)

    /** The GF mode switch shows in sorting sessions. */
    val gfModeEnabled: Flow<Boolean>

    suspend fun setGfModeEnabled(value: Boolean)

    /** Sorting sessions start in GF mode (the last mode used). */
    val gfModeActive: Flow<Boolean>

    suspend fun setGfModeActive(value: Boolean)

    /** The user's own swipe setups, in the order they were made. */
    val swipeSetups: Flow<List<com.sortr.domain.model.SwipeSetup>>

    suspend fun setSwipeSetups(value: List<com.sortr.domain.model.SwipeSetup>)

    /** The setup sessions use (a [com.sortr.domain.model.SwipeSetup.id]); null for Normal. */
    val activeSwipeSetup: Flow<Long?>

    suspend fun setActiveSwipeSetup(value: Long?)

    /** Rapid mode: swipes skip the card animation, so the next photo appears at once. */
    val rapidMode: Flow<Boolean>

    suspend fun setRapidMode(value: Boolean)

    /** The folder (a document tree address) the weekly progress backup goes to; null when off. */
    val autoBackupFolder: Flow<String?>

    suspend fun setAutoBackupFolder(value: String?)

    /** When people were last regrouped from scratch in the background. */
    val lastFaceRegroupAt: Flow<Long?>

    suspend fun setLastFaceRegroupAt(value: Long)

    /** When the last automatic progress backup was written. */
    val lastAutoBackupAt: Flow<Long?>

    suspend fun setLastAutoBackupAt(value: Long)

    /** When Home's "back up your vault" reminder was last dismissed. */
    val vaultReminderDismissedAt: Flow<Long?>

    suspend fun setVaultReminderDismissedAt(value: Long)

    /** Minutes after midnight for the daily goal reminder; null when it's off. */
    val goalReminderMinutes: Flow<Int?>

    suspend fun setGoalReminderMinutes(value: Int?)
}
