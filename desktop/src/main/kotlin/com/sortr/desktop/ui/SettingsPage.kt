package com.sortr.desktop.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.Groups
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Keyboard
import androidx.compose.material.icons.rounded.Flag
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Swipe
import androidx.compose.material.icons.rounded.Upload
import androidx.compose.material.icons.rounded.WifiOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.type
import androidx.compose.ui.unit.dp
import com.sortr.desktop.data.FaceEngine
import com.sortr.desktop.data.FaceState
import com.sortr.desktop.data.MediaFiles
import com.sortr.desktop.data.ProgressFile
import com.sortr.desktop.data.ProgressFileException
import com.sortr.desktop.resources.Res
import com.sortr.desktop.resources.about_credits
import com.sortr.desktop.resources.about_offline
import com.sortr.desktop.resources.about_offline_body
import com.sortr.desktop.resources.about_version
import com.sortr.desktop.resources.action_cancel
import com.sortr.desktop.resources.settings_goal
import com.sortr.desktop.resources.settings_goal_dialog_title
import com.sortr.desktop.resources.settings_goal_footer
import com.sortr.desktop.resources.settings_goal_off
import com.sortr.desktop.resources.settings_goal_value
import com.sortr.desktop.resources.settings_reset_confirm
import com.sortr.desktop.resources.settings_reset_confirm_title
import com.sortr.desktop.resources.settings_reset_done
import com.sortr.desktop.resources.settings_reset_reviewed
import com.sortr.desktop.resources.settings_reset_reviewed_body
import com.sortr.desktop.resources.action_delete
import com.sortr.desktop.resources.action_save
import com.sortr.desktop.resources.app_name
import com.sortr.desktop.resources.direction_down
import com.sortr.desktop.resources.direction_left
import com.sortr.desktop.resources.direction_right
import com.sortr.desktop.resources.direction_up
import com.sortr.desktop.resources.gf_hidden
import com.sortr.desktop.resources.gf_unlocked
import com.sortr.desktop.resources.keys_arrows
import com.sortr.desktop.resources.keys_arrows_body
import com.sortr.desktop.resources.keys_delete
import com.sortr.desktop.resources.keys_delete_body
import com.sortr.desktop.resources.keys_escape
import com.sortr.desktop.resources.keys_escape_body
import com.sortr.desktop.resources.keys_open
import com.sortr.desktop.resources.keys_open_body
import com.sortr.desktop.resources.keys_viewer
import com.sortr.desktop.resources.keys_viewer_body
import com.sortr.desktop.resources.keys_select
import com.sortr.desktop.resources.keys_select_all
import com.sortr.desktop.resources.keys_select_all_body
import com.sortr.desktop.resources.keys_select_body
import com.sortr.desktop.resources.keys_undo
import com.sortr.desktop.resources.keys_undo_body
import com.sortr.desktop.resources.page_settings
import com.sortr.desktop.resources.progress_load
import com.sortr.desktop.resources.progress_load_failed
import com.sortr.desktop.resources.progress_loaded
import com.sortr.desktop.resources.progress_not_sortr
import com.sortr.desktop.resources.progress_save
import com.sortr.desktop.resources.progress_save_failed
import com.sortr.desktop.resources.progress_saved
import com.sortr.desktop.resources.settings_about
import com.sortr.desktop.resources.settings_face_strictness
import com.sortr.desktop.resources.settings_face_strictness_body
import com.sortr.desktop.resources.settings_face_strictness_looser
import com.sortr.desktop.resources.settings_face_strictness_stricter
import com.sortr.desktop.resources.settings_faces_off
import com.sortr.desktop.resources.settings_gf_body
import com.sortr.desktop.resources.settings_gf_footer
import com.sortr.desktop.resources.settings_gf_title
import com.sortr.desktop.resources.settings_keys
import com.sortr.desktop.resources.settings_people_regrouped
import com.sortr.desktop.resources.settings_progress
import com.sortr.desktop.resources.settings_progress_footer
import com.sortr.desktop.resources.settings_rapid_mode
import com.sortr.desktop.resources.settings_rapid_mode_body
import com.sortr.desktop.resources.settings_rescan
import com.sortr.desktop.resources.settings_rescan_body
import com.sortr.desktop.resources.settings_rescan_confirm
import com.sortr.desktop.resources.settings_rescan_confirm_body
import com.sortr.desktop.resources.settings_rescan_confirm_title
import com.sortr.desktop.resources.settings_rescan_started
import com.sortr.desktop.resources.settings_section_gf
import com.sortr.desktop.resources.settings_section_people
import com.sortr.desktop.resources.settings_setup_new
import com.sortr.desktop.resources.settings_setups
import com.sortr.desktop.resources.settings_setups_footer
import com.sortr.desktop.resources.settings_small_faces
import com.sortr.desktop.resources.settings_small_faces_body
import com.sortr.desktop.resources.settings_sorting
import com.sortr.desktop.resources.setup_album_name
import com.sortr.desktop.resources.setup_edit_title
import com.sortr.desktop.resources.setup_name
import com.sortr.desktop.resources.setup_new_title
import com.sortr.domain.model.DailyGoal
import com.sortr.domain.model.SetupAction
import com.sortr.domain.model.SetupStep
import com.sortr.domain.model.SwipeSetup
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.jetbrains.compose.resources.getString
import org.jetbrains.compose.resources.stringResource
import java.time.LocalDate
import com.sortr.desktop.data.ThemeMode
import com.sortr.desktop.data.SortMedia
import com.sortr.desktop.data.SortOrder
import com.sortr.desktop.data.Settings
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.Mouse
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.PermMedia
import androidx.compose.material.icons.rounded.SwapVert
import androidx.compose.material.icons.rounded.Screenshot
import com.sortr.desktop.resources.click_chooses
import com.sortr.desktop.resources.click_opens
import com.sortr.desktop.resources.keys_copy
import com.sortr.desktop.resources.keys_copy_body
import com.sortr.desktop.resources.keys_drag
import com.sortr.desktop.resources.keys_drag_body
import com.sortr.desktop.resources.keys_questions
import com.sortr.desktop.resources.keys_questions_body
import com.sortr.desktop.resources.keys_size
import com.sortr.desktop.resources.keys_size_body
import com.sortr.desktop.resources.keys_zoom
import com.sortr.desktop.resources.keys_zoom_body
import com.sortr.desktop.resources.order_biggest
import com.sortr.desktop.resources.order_newest
import com.sortr.desktop.resources.order_oldest
import com.sortr.desktop.resources.order_random
import com.sortr.desktop.resources.settings_click
import com.sortr.desktop.resources.settings_customize
import com.sortr.desktop.resources.settings_customize_footer
import com.sortr.desktop.resources.settings_order
import com.sortr.desktop.resources.settings_skip_screenshots
import com.sortr.desktop.resources.settings_skip_screenshots_body
import com.sortr.desktop.resources.settings_sort_media
import com.sortr.desktop.resources.settings_theme
import com.sortr.desktop.resources.settings_tile
import com.sortr.desktop.resources.settings_watch
import com.sortr.desktop.resources.settings_watch_body
import com.sortr.desktop.resources.sort_media_all
import com.sortr.desktop.resources.sort_media_photos
import com.sortr.desktop.resources.sort_media_videos
import com.sortr.desktop.resources.theme_dark
import com.sortr.desktop.resources.theme_light
import com.sortr.desktop.resources.theme_system
import com.sortr.desktop.resources.tile_large
import com.sortr.desktop.resources.tile_medium
import com.sortr.desktop.resources.tile_small

/** Swipe setups, the progress file, keyboard shortcuts and About. */
@Composable
fun SettingsPage() {
    val services = LocalServices.current
    val messages = LocalMessages.current
    val settings = services.settings
    val setups by settings.setups.collectAsState()
    val rapid by settings.rapidMode.collectAsState()
    val gfUnlocked by settings.gfUnlocked.collectAsState()
    val gfEnabled by settings.gfEnabled.collectAsState()
    val dailyGoal by settings.dailyGoal.collectAsState()
    var editing by remember { mutableStateOf<SwipeSetup?>(null) }
    var choosingGoal by remember { mutableStateOf(false) }
    var resetting by remember { mutableStateOf(false) }
    // Clicking the version 7 times in a row reveals (or hides) GF mode, like on the phone.
    var versionClicks by remember { mutableIntStateOf(0) }
    var lastVersionClick by remember { mutableLongStateOf(0L) }

    fun onVersionClicked() {
        val now = System.currentTimeMillis()
        versionClicks = if (now - lastVersionClick < SECRET_CLICK_GAP_MS) versionClicks + 1 else 1
        lastVersionClick = now
        if (versionClicks >= SECRET_CLICKS) {
            versionClicks = 0
            val unlocked = settings.toggleGfUnlocked()
            messages.show { getString(if (unlocked) Res.string.gf_unlocked else Res.string.gf_hidden) }
        }
    }
    val saveTitle = stringResource(Res.string.progress_save)
    val loadTitle = stringResource(Res.string.progress_load)

    fun saveProgress() {
        val file = SystemFiles.chooseSaveFile(saveTitle, "sortr-progress-${LocalDate.now()}.json") ?: return
        services.scope.launch {
            val ok = withContext(Dispatchers.IO) {
                runCatching { file.writeText(ProgressFile.write(services.library.allFiles())) }.isSuccess
            }
            messages.show { getString(if (ok) Res.string.progress_saved else Res.string.progress_save_failed) }
        }
    }

    fun loadProgress() {
        val file = SystemFiles.chooseOpenFile(loadTitle) ?: return
        services.scope.launch {
            try {
                val saved = withContext(Dispatchers.IO) { ProgressFile.read(file.readText()) }
                val (updates, result) = ProgressFile.match(saved, services.library.allFiles())
                services.library.applyImported(updates)
                messages.show {
                    getString(Res.string.progress_loaded, formatCount(result.restored), formatCount(result.alreadySorted), formatCount(result.notFound))
                }
            } catch (e: ProgressFileException) {
                messages.show { getString(Res.string.progress_not_sortr) }
            } catch (e: java.io.IOException) {
                messages.show { getString(Res.string.progress_load_failed) }
            }
        }
    }

    LargeTitleScaffold(title = stringResource(Res.string.page_settings)) {
        Column(
            Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = ScreenPadding),
        ) {
            Column(Modifier.widthIn(max = 720.dp)) {
                val theme by settings.theme.collectAsState()
                val clickOpens by settings.clickOpens.collectAsState()
                val tile by settings.tileSize.collectAsState()
                val watch by settings.watchFolders.collectAsState()
                val media by settings.sortMedia.collectAsState()
                val order by settings.sortOrder.collectAsState()
                GroupedSection(header = stringResource(Res.string.settings_customize), footer = stringResource(Res.string.settings_customize_footer)) {
                    row {
                        ChoiceRow(
                            title = stringResource(Res.string.settings_theme),
                            icon = Icons.Rounded.DarkMode,
                            iconColor = MaterialTheme.palette.indigo,
                            options = ThemeMode.entries,
                            selected = theme,
                            label = {
                                when (it) {
                                    ThemeMode.SYSTEM -> stringResource(Res.string.theme_system)
                                    ThemeMode.LIGHT -> stringResource(Res.string.theme_light)
                                    ThemeMode.DARK -> stringResource(Res.string.theme_dark)
                                }
                            },
                            onSelect = settings::setTheme,
                        )
                    }
                    row {
                        ChoiceRow(
                            title = stringResource(Res.string.settings_click),
                            icon = Icons.Rounded.Mouse,
                            iconColor = MaterialTheme.palette.blue,
                            options = listOf(false, true),
                            selected = clickOpens,
                            label = { stringResource(if (it) Res.string.click_opens else Res.string.click_chooses) },
                            onSelect = settings::setClickOpens,
                        )
                    }
                    row {
                        ChoiceRow(
                            title = stringResource(Res.string.settings_tile),
                            icon = Icons.Rounded.GridView,
                            iconColor = MaterialTheme.palette.teal,
                            options = TILE_SIZES,
                            selected = TILE_SIZES.minBy { kotlin.math.abs(it - tile) },
                            label = {
                                when (it) {
                                    TILE_SIZES[0] -> stringResource(Res.string.tile_small)
                                    TILE_SIZES[1] -> stringResource(Res.string.tile_medium)
                                    else -> stringResource(Res.string.tile_large)
                                }
                            },
                            onSelect = settings::setTileSize,
                        )
                    }
                    row {
                        SwitchRow(
                            title = stringResource(Res.string.settings_watch),
                            subtitle = stringResource(Res.string.settings_watch_body),
                            icon = Icons.Rounded.Visibility,
                            iconColor = MaterialTheme.palette.green,
                            checked = watch,
                            onChange = settings::setWatchFolders,
                        )
                    }
                }

                GroupedSection(header = stringResource(Res.string.settings_sorting)) {
                    row {
                        ChoiceRow(
                            title = stringResource(Res.string.settings_sort_media),
                            icon = Icons.Rounded.PermMedia,
                            iconColor = MaterialTheme.palette.blue,
                            options = SortMedia.entries,
                            selected = media,
                            label = {
                                when (it) {
                                    SortMedia.ALL -> stringResource(Res.string.sort_media_all)
                                    SortMedia.PHOTOS -> stringResource(Res.string.sort_media_photos)
                                    SortMedia.VIDEOS -> stringResource(Res.string.sort_media_videos)
                                }
                            },
                            onSelect = settings::setSortMedia,
                        )
                    }
                    row {
                        ChoiceRow(
                            title = stringResource(Res.string.settings_order),
                            icon = Icons.Rounded.SwapVert,
                            iconColor = MaterialTheme.palette.purple,
                            options = SortOrder.entries,
                            selected = order,
                            label = {
                                when (it) {
                                    SortOrder.NEWEST -> stringResource(Res.string.order_newest)
                                    SortOrder.OLDEST -> stringResource(Res.string.order_oldest)
                                    SortOrder.BIGGEST -> stringResource(Res.string.order_biggest)
                                    SortOrder.RANDOM -> stringResource(Res.string.order_random)
                                }
                            },
                            onSelect = settings::setSortOrder,
                        )
                    }
                    row {
                        SwitchRow(
                            title = stringResource(Res.string.settings_rapid_mode),
                            subtitle = stringResource(Res.string.settings_rapid_mode_body),
                            icon = Icons.Rounded.Bolt,
                            iconColor = MaterialTheme.palette.orange,
                            checked = rapid,
                            onChange = settings::setRapidMode,
                        )
                    }
                    row {
                        ListRow(
                            title = stringResource(Res.string.settings_reset_reviewed),
                            subtitle = stringResource(Res.string.settings_reset_reviewed_body),
                            icon = Icons.Rounded.Refresh,
                            iconColor = MaterialTheme.palette.gray,
                            showChevron = false,
                            onClick = { resetting = true },
                        )
                    }
                }

                GroupedSection(header = stringResource(Res.string.settings_goal), footer = stringResource(Res.string.settings_goal_footer)) {
                    row {
                        ListRow(
                            title = stringResource(Res.string.settings_goal),
                            value = if (dailyGoal > 0) stringResource(Res.string.settings_goal_value, formatCount(dailyGoal)) else stringResource(Res.string.settings_goal_off),
                            icon = Icons.Rounded.Flag,
                            iconColor = MaterialTheme.palette.green,
                            onClick = { choosingGoal = true },
                        )
                    }
                }

                GroupedSection(header = stringResource(Res.string.settings_setups), footer = stringResource(Res.string.settings_setups_footer)) {
                    setups.forEach { setup ->
                        row {
                            ListRow(
                                title = setup.name,
                                subtitle = Direction.entries.map { stepLabel(setup.step(it)) }.joinToString("  ·  "),
                                icon = Icons.Rounded.Swipe,
                                iconColor = setupColor(setup.color),
                                onClick = { editing = setup },
                            )
                        }
                    }
                    row {
                        ListRow(
                            title = stringResource(Res.string.settings_setup_new),
                            icon = Icons.Rounded.Add,
                            iconColor = MaterialTheme.palette.green,
                            titleColor = if (setups.size < SwipeSetup.MAX) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline,
                            showChevron = false,
                            onClick = if (setups.size < SwipeSetup.MAX) {
                                { editing = SwipeSetup.blank(System.currentTimeMillis(), color = setups.size % SETUP_COLOR_COUNT) }
                            } else {
                                null
                            },
                        )
                    }
                }

                PeopleSettings()

                if (gfUnlocked) {
                    GroupedSection(header = stringResource(Res.string.settings_section_gf), footer = stringResource(Res.string.settings_gf_footer)) {
                        row {
                            SwitchRow(
                                title = stringResource(Res.string.settings_gf_title),
                                subtitle = stringResource(Res.string.settings_gf_body),
                                icon = Icons.Rounded.Favorite,
                                iconColor = SwipeColors.Gf,
                                checked = gfEnabled,
                                onChange = settings::setGfEnabled,
                            )
                        }
                    }
                }

                GroupedSection(header = stringResource(Res.string.settings_progress), footer = stringResource(Res.string.settings_progress_footer)) {
                    row { ListRow(stringResource(Res.string.progress_save), icon = Icons.Rounded.Upload, iconColor = MaterialTheme.palette.blue, onClick = ::saveProgress) }
                    row { ListRow(stringResource(Res.string.progress_load), icon = Icons.Rounded.Download, iconColor = MaterialTheme.palette.green, onClick = ::loadProgress) }
                }

                GroupedSection(header = stringResource(Res.string.settings_keys)) {
                    listOf(
                        Res.string.keys_arrows to Res.string.keys_arrows_body,
                        Res.string.keys_undo to Res.string.keys_undo_body,
                        Res.string.keys_select to Res.string.keys_select_body,
                        Res.string.keys_select_all to Res.string.keys_select_all_body,
                        Res.string.keys_delete to Res.string.keys_delete_body,
                        Res.string.keys_open to Res.string.keys_open_body,
                        Res.string.keys_viewer to Res.string.keys_viewer_body,
                        Res.string.keys_zoom to Res.string.keys_zoom_body,
                        Res.string.keys_copy to Res.string.keys_copy_body,
                        Res.string.keys_size to Res.string.keys_size_body,
                        Res.string.keys_drag to Res.string.keys_drag_body,
                        Res.string.keys_questions to Res.string.keys_questions_body,
                        Res.string.keys_escape to Res.string.keys_escape_body,
                    ).forEach { (keys, body) ->
                        row { ListRow(stringResource(keys), subtitle = stringResource(body), icon = Icons.Rounded.Keyboard, iconColor = MaterialTheme.palette.gray) }
                    }
                }

                GroupedSection(header = stringResource(Res.string.settings_about), footer = stringResource(Res.string.about_credits)) {
                    row {
                        ListRow(
                            stringResource(Res.string.app_name),
                            subtitle = stringResource(Res.string.about_version, System.getProperty("sortr.version") ?: "dev"),
                            icon = Icons.Rounded.Info,
                            iconColor = MaterialTheme.palette.blue,
                            showChevron = false,
                            onClick = ::onVersionClicked,
                        )
                    }
                    row {
                        ListRow(
                            stringResource(Res.string.about_offline),
                            subtitle = stringResource(Res.string.about_offline_body),
                            icon = Icons.Rounded.WifiOff,
                            iconColor = MaterialTheme.palette.green,
                        )
                    }
                }
                Spacer(Modifier.height(32.dp))
            }
        }
    }

    if (choosingGoal) {
        AlertDialog(
            onDismissRequest = { choosingGoal = false },
            title = { Text(stringResource(Res.string.settings_goal_dialog_title)) },
            text = {
                Column(Modifier.width(320.dp)) {
                    (listOf(0) + DailyGoal.CHOICES).forEach { choice ->
                        CheckRow(
                            title = if (choice == 0) stringResource(Res.string.settings_goal_off) else stringResource(Res.string.settings_goal_value, formatCount(choice)),
                            checked = dailyGoal == choice,
                            onClick = {
                                settings.setDailyGoal(choice)
                                choosingGoal = false
                            },
                        )
                    }
                }
            },
            confirmButton = {},
            dismissButton = { TextButton(onClick = { choosingGoal = false }) { Text(stringResource(Res.string.action_cancel)) } },
            containerColor = MaterialTheme.colorScheme.surfaceContainer,
        )
    }

    if (resetting) {
        ConfirmDialog(
            title = stringResource(Res.string.settings_reset_confirm_title),
            text = stringResource(Res.string.settings_reset_reviewed_body),
            confirmLabel = stringResource(Res.string.settings_reset_confirm),
            destructive = true,
            onConfirm = {
                resetting = false
                services.scope.launch {
                    services.library.resetReviewed()
                    messages.show { getString(Res.string.settings_reset_done) }
                }
            },
            onDismiss = { resetting = false },
        )
    }

    editing?.let { setup ->
        SetupEditor(
            initial = setup,
            isNew = setups.none { it.id == setup.id },
            onSave = { saved ->
                editing = null
                val updated = if (setups.any { it.id == saved.id }) setups.map { if (it.id == saved.id) saved else it } else setups + saved
                settings.saveSetups(updated)
            },
            onDelete = {
                editing = null
                settings.saveSetups(setups.filterNot { it.id == setup.id })
                if (settings.activeSetup.value == setup.id) settings.setActiveSetup(null)
            },
            onDismiss = { editing = null },
        )
    }
}

/**
 * How strictly faces are grouped (changing it regroups everyone the user hasn't named or
 * fixed), the small-faces pass, and starting over.
 */
@Composable
private fun PeopleSettings() {
    val services = LocalServices.current
    val messages = LocalMessages.current
    val settings = services.settings
    val people = services.people
    val state by people.state.collectAsState()
    val saved by settings.faceThreshold.collectAsState()
    val small by settings.smallFaces.collectAsState()
    var strictness by remember(saved) { mutableFloatStateOf(saved) }
    var rescanning by remember { mutableStateOf(false) }
    val off = state is FaceState.Off
    GroupedSection(
        header = stringResource(Res.string.settings_section_people),
        footer = if (off) stringResource(Res.string.settings_faces_off) else null,
    ) {
        row {
            Column(Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
                Text(stringResource(Res.string.settings_face_strictness), style = MaterialTheme.typography.bodyLarge)
                Footnote(stringResource(Res.string.settings_face_strictness_body))
                Slider(
                    value = strictness,
                    onValueChange = { strictness = it },
                    valueRange = FaceEngine.MIN_THRESHOLD..FaceEngine.MAX_THRESHOLD,
                    enabled = !off,
                    onValueChangeFinished = {
                        if (strictness != saved) {
                            settings.setFaceThreshold(strictness)
                            services.scope.launch {
                                people.regroup()
                                messages.show { getString(Res.string.settings_people_regrouped) }
                            }
                        }
                    },
                )
                Row {
                    Footnote(stringResource(Res.string.settings_face_strictness_looser), Modifier.weight(1f))
                    Footnote(stringResource(Res.string.settings_face_strictness_stricter))
                }
            }
        }
        row {
            val skip by settings.skipScreenshotFaces.collectAsState()
            SwitchRow(
                title = stringResource(Res.string.settings_skip_screenshots),
                subtitle = stringResource(Res.string.settings_skip_screenshots_body),
                icon = Icons.Rounded.Screenshot,
                iconColor = MaterialTheme.palette.blue,
                checked = skip,
                onChange = { on ->
                    settings.setSkipScreenshotFaces(on)
                    people.restart()
                },
            )
        }
        row {
            SwitchRow(
                title = stringResource(Res.string.settings_small_faces),
                subtitle = stringResource(Res.string.settings_small_faces_body),
                icon = Icons.Rounded.Groups,
                iconColor = MaterialTheme.palette.teal,
                checked = small,
                onChange = { on ->
                    settings.setSmallFaces(on)
                    if (on) people.start()
                },
            )
        }
        row {
            ListRow(
                stringResource(Res.string.settings_rescan),
                subtitle = stringResource(Res.string.settings_rescan_body),
                icon = Icons.Rounded.Refresh,
                iconColor = MaterialTheme.palette.orange,
                showChevron = false,
                onClick = if (off) null else ({ rescanning = true }),
            )
        }
    }
    if (rescanning) {
        ConfirmDialog(
            title = stringResource(Res.string.settings_rescan_confirm_title),
            text = stringResource(Res.string.settings_rescan_confirm_body),
            confirmLabel = stringResource(Res.string.settings_rescan_confirm),
            destructive = true,
            onConfirm = {
                rescanning = false
                services.scope.launch { people.rescanAll() }
                messages.show { getString(Res.string.settings_rescan_started) }
            },
            onDismiss = { rescanning = false },
        )
    }
}

/** Small, medium and large photos in the grids, in dp. */
private val TILE_SIZES = listOf(110, Settings.DEFAULT_TILE, 220)

/** A setting with a few choices: its name, then the choices side by side. */
@Composable
private fun <T> ChoiceRow(
    title: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    iconColor: androidx.compose.ui.graphics.Color,
    options: List<T>,
    selected: T,
    label: @Composable (T) -> String,
    onSelect: (T) -> Unit,
) {
    Column(Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconBadge(icon, iconColor, size = 30.dp)
            Spacer(Modifier.width(14.dp))
            Text(title, style = MaterialTheme.typography.bodyLarge)
        }
        Spacer(Modifier.height(10.dp))
        SegmentedControl(options = options, selected = selected, label = label, onSelect = onSelect)
    }
}

/** A row with a switch on its end; clicking anywhere on it flips the switch. */
@Composable
private fun SwitchRow(
    title: String,
    subtitle: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    iconColor: androidx.compose.ui.graphics.Color,
    checked: Boolean,
    onChange: (Boolean) -> Unit,
) {
    ListRow(
        title = title,
        subtitle = subtitle,
        icon = icon,
        iconColor = iconColor,
        showChevron = false,
        onClick = { onChange(!checked) },
        trailing = {
            Switch(
                checked = checked,
                onCheckedChange = onChange,
                colors = SwitchDefaults.colors(checkedTrackColor = MaterialTheme.palette.green, checkedBorderColor = MaterialTheme.palette.green),
            )
        },
    )
}

private const val SECRET_CLICKS = 7
private const val SECRET_CLICK_GAP_MS = 1500L

/** Makes or changes a swipe setup: a name, a colour and what each direction does. */
@Composable
private fun SetupEditor(initial: SwipeSetup, isNew: Boolean, onSave: (SwipeSetup) -> Unit, onDelete: () -> Unit, onDismiss: () -> Unit) {
    var setup by remember { mutableStateOf(initial) }
    KeyHandler { event ->
        if (event.type == KeyEventType.KeyDown && event.key == Key.Escape) onDismiss()
        true
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(if (isNew) Res.string.setup_new_title else Res.string.setup_edit_title)) },
        text = {
            Column(Modifier.width(460.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedTextField(
                    value = setup.name,
                    onValueChange = { setup = setup.copy(name = it.take(SwipeSetup.MAX_NAME)) },
                    label = { Text(stringResource(Res.string.setup_name)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    repeat(SETUP_COLOR_COUNT) { index ->
                        val color = setupColor(index)
                        Box(
                            Modifier
                                .size(28.dp)
                                .clip(CircleShape)
                                .background(color)
                                .then(if (setup.color == index) Modifier.border(3.dp, MaterialTheme.colorScheme.onSurface, CircleShape) else Modifier)
                                .clickable { setup = setup.copy(color = index) },
                        )
                    }
                }
                Direction.entries.forEach { direction ->
                    StepEditor(direction, setup.step(direction)) { step ->
                        setup = when (direction) {
                            Direction.RIGHT -> setup.copy(right = step)
                            Direction.LEFT -> setup.copy(left = step)
                            Direction.UP -> setup.copy(up = step)
                            Direction.DOWN -> setup.copy(down = step)
                        }
                    }
                }
            }
        },
        confirmButton = {
            val valid = setup.isComplete && setup.steps.all { it.action != SetupAction.MOVE || MediaFiles.isValidAlbumName(it.album.orEmpty()) }
            TextButton(onClick = { onSave(setup.copy(name = setup.name.trim())) }, enabled = valid) { Text(stringResource(Res.string.action_save)) }
        },
        dismissButton = {
            Row {
                if (!isNew) {
                    TextButton(onClick = onDelete) { Text(stringResource(Res.string.action_delete), color = MaterialTheme.palette.red) }
                }
                TextButton(onClick = onDismiss) { Text(stringResource(Res.string.action_cancel)) }
            }
        },
        containerColor = MaterialTheme.colorScheme.surfaceContainer,
    )
}

/** One direction of a setup: what it does and, for a move, the album's name. */
@Composable
private fun StepEditor(direction: Direction, step: SetupStep, onChange: (SetupStep) -> Unit) {
    var open by remember { mutableStateOf(false) }
    val directionName = stringResource(
        when (direction) {
            Direction.RIGHT -> Res.string.direction_right
            Direction.LEFT -> Res.string.direction_left
            Direction.UP -> Res.string.direction_up
            Direction.DOWN -> Res.string.direction_down
        },
    )
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(directionName, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.width(90.dp))
        Box {
            TintedButton(actionLabel(step.action), onClick = { open = true }, icon = step.action.icon, color = step.action.color, compact = true)
            DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
                SetupAction.entries.forEach { action ->
                    DropdownMenuItem(
                        text = { Text(actionLabel(action)) },
                        onClick = {
                            open = false
                            onChange(SetupStep(action, if (action == SetupAction.MOVE) step.album else null))
                        },
                    )
                }
            }
        }
        if (step.action == SetupAction.MOVE) {
            val album = step.album.orEmpty()
            OutlinedTextField(
                value = album,
                onValueChange = { onChange(step.copy(album = it.take(MediaFiles.MAX_NAME))) },
                singleLine = true,
                placeholder = { Text(stringResource(Res.string.setup_album_name)) },
                isError = album.isNotEmpty() && !MediaFiles.isValidAlbumName(album),
                modifier = Modifier.weight(1f),
            )
        }
    }
}
