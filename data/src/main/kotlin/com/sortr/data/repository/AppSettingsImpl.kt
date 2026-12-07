package com.sortr.data.repository

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.sortr.domain.model.SwipeSetup
import com.sortr.domain.faces.FaceClusterer
import com.sortr.domain.repository.AppSettings
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import java.io.IOException
import javax.inject.Inject
import javax.inject.Singleton

private val Context.settingsStore by preferencesDataStore(name = "settings")

@Singleton
class AppSettingsImpl @Inject constructor(
    @ApplicationContext context: Context,
) : AppSettings {

    private val store = context.settingsStore

    private val preferences = store.data.catch { e ->
        if (e is IOException) emit(emptyPreferences()) else throw e
    }

    override val onboardingDone: Flow<Boolean> = preferences.map { it[ONBOARDING_DONE] ?: false }

    override suspend fun setOnboardingDone() {
        store.edit { it[ONBOARDING_DONE] = true }
    }

    override val faceSimilarityThreshold: Flow<Float> = preferences
        .map { (it[FACE_THRESHOLD] ?: FaceClusterer.DEFAULT_THRESHOLD).coerceIn(FaceClusterer.MIN_THRESHOLD, FaceClusterer.MAX_THRESHOLD) }
        .distinctUntilChanged()

    override suspend fun setFaceSimilarityThreshold(value: Float) {
        store.edit { it[FACE_THRESHOLD] = value.coerceIn(FaceClusterer.MIN_THRESHOLD, FaceClusterer.MAX_THRESHOLD) }
    }

    override val scanOnlyWhileCharging: Flow<Boolean> =
        preferences.map { it[SCAN_ONLY_WHILE_CHARGING] ?: false }.distinctUntilChanged()

    override suspend fun setScanOnlyWhileCharging(value: Boolean) {
        store.edit { it[SCAN_ONLY_WHILE_CHARGING] = value }
    }

    override val includeSmallFaces: Flow<Boolean> = preferences.map { it[INCLUDE_SMALL_FACES] ?: false }.distinctUntilChanged()

    override suspend fun setIncludeSmallFaces(value: Boolean) {
        store.edit { it[INCLUDE_SMALL_FACES] = value }
    }

    override val notificationPermissionAsked: Flow<Boolean> =
        preferences.map { it[NOTIFICATION_PERMISSION_ASKED] ?: false }

    override suspend fun setNotificationPermissionAsked() {
        store.edit { it[NOTIFICATION_PERMISSION_ASKED] = true }
    }

    override val albumSort: Flow<String?> = preferences.map { it[ALBUM_SORT] }

    override suspend fun setAlbumSort(value: String) {
        store.edit { it[ALBUM_SORT] = value }
    }

    override val hiddenFolders: Flow<Set<String>> = preferences.map { it[HIDDEN_FOLDERS] ?: emptySet() }

    override suspend fun addHiddenFolder(treeUri: String) {
        store.edit { it[HIDDEN_FOLDERS] = (it[HIDDEN_FOLDERS] ?: emptySet()) + treeUri }
    }

    override suspend fun removeHiddenFolder(treeUri: String) {
        store.edit { it[HIDDEN_FOLDERS] = (it[HIDDEN_FOLDERS] ?: emptySet()) - treeUri }
    }

    override val whatsAppPromptDismissed: Flow<Boolean> = preferences.map { it[WHATSAPP_PROMPT_DISMISSED] ?: false }

    override suspend fun dismissWhatsAppPrompt() {
        store.edit { it[WHATSAPP_PROMPT_DISMISSED] = true }
    }

    override val dailyGoal: Flow<Int> = preferences.map { (it[DAILY_GOAL] ?: 0).coerceAtLeast(0) }.distinctUntilChanged()

    override suspend fun setDailyGoal(value: Int) {
        store.edit { it[DAILY_GOAL] = value.coerceAtLeast(0) }
    }

    override val gfModeUnlocked: Flow<Boolean> = preferences.map { it[GF_UNLOCKED] ?: false }.distinctUntilChanged()

    override suspend fun setGfModeUnlocked(value: Boolean) {
        store.edit {
            it[GF_UNLOCKED] = value
            // Hiding the section again turns the feature off too.
            if (!value) {
                it[GF_ENABLED] = false
                it[GF_ACTIVE] = false
            }
        }
    }

    override val gfModeEnabled: Flow<Boolean> =
        preferences.map { (it[GF_UNLOCKED] ?: false) && (it[GF_ENABLED] ?: false) }.distinctUntilChanged()

    override suspend fun setGfModeEnabled(value: Boolean) {
        store.edit {
            it[GF_ENABLED] = value
            if (!value) it[GF_ACTIVE] = false
        }
    }

    override val gfModeActive: Flow<Boolean> = preferences.map { it[GF_ACTIVE] ?: false }.distinctUntilChanged()

    override suspend fun setGfModeActive(value: Boolean) {
        store.edit { it[GF_ACTIVE] = value }
    }

    override val swipeSetups: Flow<List<SwipeSetup>> =
        preferences.map { it[SWIPE_SETUPS] }.distinctUntilChanged().map { SwipeSetup.decode(it) }

    override suspend fun setSwipeSetups(value: List<SwipeSetup>) {
        store.edit { prefs ->
            prefs[SWIPE_SETUPS] = SwipeSetup.encode(value.take(SwipeSetup.MAX))
            // A deleted setup can't stay in use.
            if (prefs[ACTIVE_SETUP]?.let { id -> value.none { it.id == id } } == true) prefs.remove(ACTIVE_SETUP)
        }
    }

    override val activeSwipeSetup: Flow<Long?> = preferences.map { it[ACTIVE_SETUP] }.distinctUntilChanged()

    override suspend fun setActiveSwipeSetup(value: Long?) {
        store.edit { if (value == null) it.remove(ACTIVE_SETUP) else it[ACTIVE_SETUP] = value }
    }

    override val rapidMode: Flow<Boolean> = preferences.map { it[RAPID_MODE] ?: false }.distinctUntilChanged()

    override suspend fun setRapidMode(value: Boolean) {
        store.edit { it[RAPID_MODE] = value }
    }

    override val autoBackupFolder: Flow<String?> = preferences.map { it[AUTO_BACKUP_FOLDER] }.distinctUntilChanged()

    override suspend fun setAutoBackupFolder(value: String?) {
        store.edit { if (value == null) it.remove(AUTO_BACKUP_FOLDER) else it[AUTO_BACKUP_FOLDER] = value }
    }

    override val lastFaceRegroupAt: Flow<Long?> = preferences.map { it[LAST_FACE_REGROUP_AT] }.distinctUntilChanged()

    override suspend fun setLastFaceRegroupAt(value: Long) {
        store.edit { it[LAST_FACE_REGROUP_AT] = value }
    }

    override val lastAutoBackupAt: Flow<Long?> = preferences.map { it[LAST_AUTO_BACKUP_AT] }.distinctUntilChanged()

    override suspend fun setLastAutoBackupAt(value: Long) {
        store.edit { it[LAST_AUTO_BACKUP_AT] = value }
    }

    override val vaultReminderDismissedAt: Flow<Long?> = preferences.map { it[VAULT_REMINDER_DISMISSED_AT] }.distinctUntilChanged()

    override suspend fun setVaultReminderDismissedAt(value: Long) {
        store.edit { it[VAULT_REMINDER_DISMISSED_AT] = value }
    }

    override val goalReminderMinutes: Flow<Int?> =
        preferences.map { prefs -> prefs[GOAL_REMINDER_MINUTES]?.takeIf { it in 0 until 24 * 60 } }.distinctUntilChanged()

    override suspend fun setGoalReminderMinutes(value: Int?) {
        store.edit {
            if (value == null) it.remove(GOAL_REMINDER_MINUTES) else it[GOAL_REMINDER_MINUTES] = value.coerceIn(0, 24 * 60 - 1)
        }
    }

    private companion object {
        val ONBOARDING_DONE = booleanPreferencesKey("onboarding_done")
        val FACE_THRESHOLD = floatPreferencesKey("face_similarity_threshold")
        val SCAN_ONLY_WHILE_CHARGING = booleanPreferencesKey("scan_only_while_charging")
        val INCLUDE_SMALL_FACES = booleanPreferencesKey("include_small_faces")
        val NOTIFICATION_PERMISSION_ASKED = booleanPreferencesKey("notification_permission_asked")
        val ALBUM_SORT = stringPreferencesKey("album_sort")
        val HIDDEN_FOLDERS = stringSetPreferencesKey("hidden_folders")
        val WHATSAPP_PROMPT_DISMISSED = booleanPreferencesKey("whatsapp_prompt_dismissed")
        val DAILY_GOAL = intPreferencesKey("daily_goal")
        val GOAL_REMINDER_MINUTES = intPreferencesKey("goal_reminder_minutes")
        val GF_UNLOCKED = booleanPreferencesKey("gf_mode_unlocked")
        val GF_ENABLED = booleanPreferencesKey("gf_mode_enabled")
        val GF_ACTIVE = booleanPreferencesKey("gf_mode_active")
        val RAPID_MODE = booleanPreferencesKey("rapid_mode")
        val SWIPE_SETUPS = stringPreferencesKey("swipe_setups")
        val ACTIVE_SETUP = longPreferencesKey("active_swipe_setup")
        val AUTO_BACKUP_FOLDER = stringPreferencesKey("auto_backup_folder")
        val LAST_AUTO_BACKUP_AT = longPreferencesKey("last_auto_backup_at")
        val LAST_FACE_REGROUP_AT = longPreferencesKey("last_face_regroup_at")
        val VAULT_REMINDER_DISMISSED_AT = longPreferencesKey("vault_reminder_dismissed_at")
    }
}
