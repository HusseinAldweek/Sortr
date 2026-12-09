package com.sortr.desktop.ui

import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.DriveFileMove
import androidx.compose.material.icons.rounded.CallMerge
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Face
import androidx.compose.material.icons.rounded.MoreHoriz
import androidx.compose.material.icons.rounded.People
import androidx.compose.material.icons.rounded.PersonAdd
import androidx.compose.material.icons.rounded.PersonOff
import androidx.compose.material.icons.rounded.Swipe
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.isCtrlPressed
import androidx.compose.ui.input.pointer.isMetaPressed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.sortr.desktop.data.FaceState
import com.sortr.desktop.data.FaceView
import com.sortr.desktop.data.People
import com.sortr.desktop.data.PersonSummary
import com.sortr.desktop.data.Question
import com.sortr.desktop.data.Selection
import com.sortr.desktop.resources.Res
import com.sortr.desktop.resources.action_cancel
import com.sortr.desktop.resources.action_save
import com.sortr.desktop.resources.album_more
import com.sortr.desktop.resources.albums_select
import com.sortr.desktop.resources.albums_select_done
import com.sortr.desktop.resources.face_count
import com.sortr.desktop.resources.face_question_is_this
import com.sortr.desktop.resources.face_question_is_this_unnamed
import com.sortr.desktop.resources.face_question_no
import com.sortr.desktop.resources.face_question_same_person
import com.sortr.desktop.resources.face_question_skip
import com.sortr.desktop.resources.face_question_yes
import com.sortr.desktop.resources.face_questions_intro
import com.sortr.desktop.resources.face_questions_left
import com.sortr.desktop.resources.face_questions_title
import com.sortr.desktop.resources.grid_count
import com.sortr.desktop.resources.grid_moving
import com.sortr.desktop.resources.page_people
import com.sortr.desktop.resources.people_count
import com.sortr.desktop.resources.people_empty_body
import com.sortr.desktop.resources.people_empty_title
import com.sortr.desktop.resources.people_hidden_label
import com.sortr.desktop.resources.people_hide
import com.sortr.desktop.resources.people_merge
import com.sortr.desktop.resources.people_merge_body
import com.sortr.desktop.resources.people_merge_body_named
import com.sortr.desktop.resources.people_merge_title
import com.sortr.desktop.resources.people_off_body
import com.sortr.desktop.resources.people_off_title
import com.sortr.desktop.resources.people_picker_empty
import com.sortr.desktop.resources.people_scanning
import com.sortr.desktop.resources.people_select_hint
import com.sortr.desktop.resources.people_show_hidden
import com.sortr.desktop.resources.people_unhide
import com.sortr.desktop.resources.people_unsorted
import com.sortr.desktop.resources.person_add_name
import com.sortr.desktop.resources.person_faces_removed
import com.sortr.desktop.resources.person_hint
import com.sortr.desktop.resources.person_merge_pick
import com.sortr.desktop.resources.person_merge_pick_body
import com.sortr.desktop.resources.person_merge_with
import com.sortr.desktop.resources.person_merged
import com.sortr.desktop.resources.person_move_all
import com.sortr.desktop.resources.person_not_them
import com.sortr.desktop.resources.person_rename
import com.sortr.desktop.resources.person_rename_title
import com.sortr.desktop.resources.person_sort_photos
import com.sortr.desktop.resources.person_unnamed
import com.sortr.desktop.resources.unsorted_add_to_person
import com.sortr.desktop.resources.unsorted_empty_body
import com.sortr.desktop.resources.unsorted_empty_title
import com.sortr.desktop.resources.unsorted_grouped
import com.sortr.desktop.resources.unsorted_hint
import com.sortr.desktop.resources.unsorted_new_person
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.getPluralString
import org.jetbrains.compose.resources.getString
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource
import androidx.compose.runtime.mutableIntStateOf
import kotlinx.coroutines.Job
import kotlinx.coroutines.joinAll
import com.sortr.desktop.resources.face_questions_intro_keys
import com.sortr.desktop.resources.face_questions_progress

/** Questions skipped this time Sortr is open; they're asked again next time. */
private var skippedQuestions by mutableStateOf(emptySet<String>())

/**
 * Everyone Sortr found, most photos first. Click opens a person; Ctrl+click (or Select) chooses
 * people to merge or hide. Above them: how the face scan is going, quick questions, and the
 * faces Sortr wasn't sure about.
 */
@Composable
fun PeoplePage() {
    val services = LocalServices.current
    val navigator = LocalNavigator.current
    val messages = LocalMessages.current
    val people = services.people
    val state by people.state.collectAsState()
    val everyone by remember { people.people() }.collectAsState(null)
    val unsorted by remember { people.unsorted() }.collectAsState(emptyList())
    var showHidden by remember { mutableStateOf(false) }
    var selecting by remember { mutableStateOf(false) }
    var chosen by remember { mutableStateOf(emptySet<Long>()) }
    var merging by remember { mutableStateOf<List<PersonSummary>?>(null) }
    val all = everyone.orEmpty()
    val hiddenCount = all.count { it.hidden }
    val visible = all.filter { showHidden || !it.hidden }
    val chosenPeople = visible.filter { it.id in chosen }
    val clearChoice = {
        chosen = emptySet()
        selecting = false
    }

    KeyHandler(enabled = selecting || chosen.isNotEmpty()) { event ->
        if (event.type != KeyEventType.KeyDown || event.key != Key.Escape) return@KeyHandler false
        clearChoice()
        true
    }

    LargeTitleScaffold(
        title = stringResource(Res.string.page_people),
        subtitle = everyone?.let { pluralStringResource(Res.plurals.people_count, visible.size, formatCount(visible.size)) },
        actions = {
            if (hiddenCount > 0) Capsule(stringResource(Res.string.people_show_hidden), showHidden, { showHidden = !showHidden })
            if (visible.size >= 2) {
                TintedButton(
                    stringResource(if (selecting) Res.string.albums_select_done else Res.string.albums_select),
                    onClick = { if (selecting) clearChoice() else selecting = true },
                    compact = true,
                )
            }
        },
        bottomBar = {
            SelectionBar(chosenPeople.size, clearChoice) {
                TintedButton(
                    stringResource(Res.string.people_merge),
                    onClick = { merging = chosenPeople },
                    enabled = chosenPeople.size >= 2,
                    icon = Icons.Rounded.CallMerge,
                    compact = true,
                )
                val allHidden = chosenPeople.all { it.hidden }
                TintedButton(
                    stringResource(if (allHidden) Res.string.people_unhide else Res.string.people_hide),
                    onClick = {
                        val ids = chosenPeople.map { it.id }
                        services.scope.launch { people.setHidden(ids, !allHidden) }
                        clearChoice()
                    },
                    icon = if (allHidden) Icons.Rounded.Visibility else Icons.Rounded.VisibilityOff,
                    color = MaterialTheme.palette.gray,
                    compact = true,
                )
            }
        },
    ) {
        Column(Modifier.fillMaxSize()) {
            FaceStatus(state)
            if (everyone == null) return@Column
            if (visible.isEmpty() && unsorted.isEmpty()) {
                if (state !is FaceState.Off) {
                    EmptyState(Icons.Rounded.People, stringResource(Res.string.people_empty_title), stringResource(Res.string.people_empty_body), Modifier.weight(1f))
                }
                return@Column
            }
            val choosing = selecting || chosen.isNotEmpty()
            LazyVerticalGrid(
                columns = GridCells.Adaptive(150.dp),
                contentPadding = PaddingValues(start = ScreenPadding, end = ScreenPadding, bottom = 24.dp, top = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(18.dp),
                verticalArrangement = Arrangement.spacedBy(18.dp),
                modifier = Modifier.weight(1f),
            ) {
                if (state is FaceState.Idle) fullLine { QuestionsCard() }
                if (unsorted.isNotEmpty()) {
                    fullLine {
                        GroupedCard(onClick = { navigator.open(Page.UnsortedFaces) }) {
                            ListRow(
                                title = stringResource(Res.string.people_unsorted),
                                value = pluralStringResource(Res.plurals.face_count, unsorted.size, formatCount(unsorted.size)),
                                icon = Icons.Rounded.Face,
                                iconColor = MaterialTheme.palette.orange,
                                onClick = { navigator.open(Page.UnsortedFaces) },
                            )
                        }
                    }
                }
                if (selecting) fullLine { Footnote(stringResource(Res.string.people_select_hint)) }
                items(visible, key = { it.id }) { person ->
                    PersonTile(
                        person = person,
                        chosen = person.id in chosen,
                        choosing = choosing,
                        onClick = { ctrl ->
                            if (choosing || ctrl) {
                                chosen = if (person.id in chosen) chosen - person.id else chosen + person.id
                            } else {
                                navigator.open(Page.Person(person.id))
                            }
                        },
                    )
                }
            }
        }
    }

    merging?.let { group ->
        // Faces go to a named person if there is one, else to whoever has most photos.
        val into = group.firstOrNull { it.name != null } ?: group.first()
        ConfirmDialog(
            title = pluralStringResource(Res.plurals.people_merge_title, group.size, formatCount(group.size)),
            text = into.name?.let { stringResource(Res.string.people_merge_body_named, it) } ?: stringResource(Res.string.people_merge_body),
            confirmLabel = stringResource(Res.string.people_merge),
            onConfirm = {
                merging = null
                clearChoice()
                services.scope.launch {
                    people.merge(group.map { it.id }, into.id)
                    messages.show { getString(Res.string.person_merged) }
                }
            },
            onDismiss = { merging = null },
        )
    }
}

/** How the face scan is going, or why it's off. Nothing while it's idle. */
@Composable
private fun FaceStatus(state: FaceState) {
    when (state) {
        is FaceState.Off -> GroupedCard(Modifier.padding(horizontal = ScreenPadding, vertical = 8.dp).widthIn(max = 720.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(16.dp)) {
                IconBadge(Icons.Rounded.PersonOff, MaterialTheme.palette.gray, size = 40.dp)
                Spacer(Modifier.width(14.dp))
                Column {
                    Text(stringResource(Res.string.people_off_title), style = MaterialTheme.typography.titleMedium)
                    Footnote(stringResource(Res.string.people_off_body, state.reason))
                }
            }
        }
        is FaceState.Scanning -> Column(Modifier.padding(horizontal = ScreenPadding, vertical = 8.dp).widthIn(max = 720.dp)) {
            Footnote(stringResource(Res.string.people_scanning, formatCount(state.done), formatCount(state.total)))
            Spacer(Modifier.size(6.dp))
            LinearProgressIndicator(
                progress = { if (state.total == 0) 0f else state.done.toFloat() / state.total },
                modifier = Modifier.fillMaxWidth(),
            )
        }
        FaceState.Idle -> Unit
    }
}

/** A person's face, name and number of photos. */
@Composable
private fun PersonTile(person: PersonSummary, chosen: Boolean, choosing: Boolean, onClick: (ctrl: Boolean) -> Unit) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier.pointerInput(person.id, choosing) {
            awaitEachGesture {
                awaitFirstDown()
                val keys = currentEvent.keyboardModifiers
                waitForUpOrCancellation() ?: return@awaitEachGesture
                onClick(keys.isCtrlPressed || keys.isMetaPressed)
            }
        },
    ) {
        Box {
            FaceImage(
                person.cover,
                Modifier
                    .fillMaxWidth()
                    .aspectRatio(1f)
                    .then(if (chosen) Modifier.border(3.dp, MaterialTheme.colorScheme.primary, CircleShape) else Modifier),
            )
            if (choosing) SelectionMark(chosen, Modifier.align(Alignment.TopEnd).padding(6.dp))
        }
        Text(
            person.name ?: stringResource(Res.string.person_unnamed),
            style = MaterialTheme.typography.titleSmall,
            color = if (person.name == null) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(top = 8.dp),
        )
        Footnote(
            buildString {
                append(pluralStringResource(Res.plurals.grid_count, person.photoCount, formatCount(person.photoCount)))
                if (person.hidden) append(" · ").append(stringResource(Res.string.people_hidden_label))
            },
        )
    }
}

/**
 * One question at a time about faces Sortr wasn't sure of: "Is this Sara?" or "Same person?".
 * Yes and No teach the grouping; Skip leaves the question until Sortr is opened again. The
 * questions are worked out once and answered from that list, so each answer is instant; the
 * faces of the next few are read ahead. Y, N and S answer from the keyboard.
 */
@Composable
private fun QuestionsCard() {
    val services = LocalServices.current
    val people = services.people
    var queue by remember { mutableStateOf<List<Question>?>(null) }
    var answered by remember { mutableIntStateOf(0) }
    // Answers still being saved: the next list is worked out once they're in.
    val saving = remember { mutableListOf<Job>() }
    var refills by remember { mutableIntStateOf(0) }

    LaunchedEffect(refills) {
        saving.toList().joinAll()
        saving.clear()
        queue = people.questions(skippedQuestions)
    }
    // The next questions' faces, read ahead so they show at once.
    LaunchedEffect(queue) {
        queue.orEmpty().take(PRELOAD_QUESTIONS).forEach { question ->
            when (question) {
                is Question.IsThis -> listOfNotNull(question.face, question.person.cover)
                is Question.SamePerson -> listOfNotNull(question.first.cover, question.second.cover)
            }.forEach { FaceCrops.load(it) }
        }
    }
    val question = queue?.firstOrNull()

    fun answer(yes: Boolean?) {
        val current = question ?: return
        // Questions this answer settles, or that are about someone who's just been merged, go too.
        val people = when (current) {
            is Question.IsThis -> emptySet()
            is Question.SamePerson -> if (yes == true) setOf(current.first.id, current.second.id) else emptySet()
        }
        queue = queue.orEmpty().drop(1).filterNot { next ->
            when (next) {
                is Question.IsThis -> (current is Question.IsThis && next.face.id == current.face.id) || next.person.id in people
                is Question.SamePerson -> next.first.id in people || next.second.id in people
            }
        }
        answered++
        if (yes == null) {
            skippedQuestions = skippedQuestions + People.key(current)
        } else {
            saving += services.scope.launch { services.people.answer(current, yes) }
        }
        if (queue.isNullOrEmpty()) refills++
    }

    KeyHandler(enabled = question != null) { event ->
        if (event.type != KeyEventType.KeyDown) return@KeyHandler false
        when (event.key) {
            Key.Y -> answer(true)
            Key.N -> answer(false)
            Key.S -> answer(null)
            else -> return@KeyHandler false
        }
        true
    }

    val shown = question ?: return
    GroupedCard(Modifier.widthIn(max = 720.dp)) {
        Column(Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(stringResource(Res.string.face_questions_title), style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                Footnote(
                    if (answered > 0) {
                        stringResource(Res.string.face_questions_progress, formatCount(answered), formatCount(queue.orEmpty().size))
                    } else {
                        stringResource(Res.string.face_questions_left, formatCount(queue.orEmpty().size))
                    },
                )
            }
            Footnote(stringResource(Res.string.face_questions_intro_keys), Modifier.padding(top = 2.dp, bottom = 12.dp))
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                val (first, second, text) = when (shown) {
                    is Question.IsThis -> Triple(
                        shown.face,
                        shown.person.cover,
                        shown.person.name?.let { stringResource(Res.string.face_question_is_this, it) }
                            ?: stringResource(Res.string.face_question_is_this_unnamed),
                    )
                    is Question.SamePerson -> Triple(shown.first.cover, shown.second.cover, stringResource(Res.string.face_question_same_person))
                }
                FaceImage(first, Modifier.size(88.dp))
                FaceImage(second, Modifier.size(88.dp))
                Spacer(Modifier.width(4.dp))
                Text(text, style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
                TintedButton(stringResource(Res.string.face_question_skip), onClick = { answer(null) }, color = MaterialTheme.palette.gray, compact = true)
                TintedButton(stringResource(Res.string.face_question_no), onClick = { answer(false) }, color = MaterialTheme.palette.red, compact = true)
                TintedButton(stringResource(Res.string.face_question_yes), onClick = { answer(true) }, color = MaterialTheme.palette.green, compact = true)
            }
        }
    }
}

private const val PRELOAD_QUESTIONS = 4

/**
 * One person's photos. Choosing photos and clicking Not them takes this person's face off them
 * for good; everything else works as on any page of photos.
 */
@Composable
fun PersonPage(id: Long) {
    val services = LocalServices.current
    val navigator = LocalNavigator.current
    val messages = LocalMessages.current
    val people = services.people
    val person by remember(id) { people.person(id) }.collectAsState(null)
    val photos by remember(id) { people.photosOf(id) }.collectAsState(null)
    val everyone by remember { people.people() }.collectAsState(emptyList())
    val albums by services.library.albums().collectAsState(emptyList())
    var menu by remember { mutableStateOf(false) }
    var naming by remember { mutableStateOf(false) }
    var pickingMerge by remember { mutableStateOf(false) }
    var movingAll by remember { mutableStateOf(false) }

    // Merged into someone else: this person is gone.
    LaunchedEffect(id) { people.person(id).collect { if (it == null) navigator.back() } }

    val current = person
    LibraryGridPage(
        title = current?.name ?: stringResource(Res.string.person_unnamed),
        files = photos,
        emptyIcon = Icons.Rounded.People,
        emptyTitle = stringResource(Res.string.people_empty_title),
        emptyBody = stringResource(Res.string.people_empty_body),
        onBack = navigator::back,
        hint = stringResource(Res.string.person_hint),
        key = id,
        extraActions = {
            TintedButton(
                stringResource(if (current?.name == null) Res.string.person_add_name else Res.string.person_rename),
                onClick = { naming = true },
                icon = Icons.Rounded.Edit,
                compact = true,
            )
            TintedButton(
                stringResource(Res.string.person_sort_photos),
                onClick = { photos?.let { navigator.open(Page.Sort(Selection.Files(it.map { file -> file.id }), SortKind.CHOSEN)) } },
                enabled = !photos.isNullOrEmpty(),
                icon = Icons.Rounded.Swipe,
                compact = true,
            )
            Box {
                IconButton(onClick = { menu = true }) {
                    Icon(Icons.Rounded.MoreHoriz, contentDescription = stringResource(Res.string.album_more), tint = MaterialTheme.colorScheme.primary)
                }
                DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                    DropdownMenuItem(
                        text = { Text(stringResource(Res.string.person_merge_with)) },
                        leadingIcon = { Icon(Icons.Rounded.CallMerge, contentDescription = null) },
                        onClick = {
                            menu = false
                            pickingMerge = true
                        },
                    )
                    DropdownMenuItem(
                        text = { Text(stringResource(Res.string.person_move_all)) },
                        leadingIcon = { Icon(Icons.AutoMirrored.Rounded.DriveFileMove, contentDescription = null) },
                        enabled = !photos.isNullOrEmpty(),
                        onClick = {
                            menu = false
                            movingAll = true
                        },
                    )
                    val hidden = current?.hidden == true
                    DropdownMenuItem(
                        text = { Text(stringResource(if (hidden) Res.string.people_unhide else Res.string.people_hide)) },
                        leadingIcon = { Icon(if (hidden) Icons.Rounded.Visibility else Icons.Rounded.VisibilityOff, contentDescription = null) },
                        onClick = {
                            menu = false
                            services.scope.launch { people.setHidden(listOf(id), !hidden) }
                        },
                    )
                }
            }
        },
        selectionActions = { chosen, selection ->
            TintedButton(stringResource(Res.string.person_not_them), onClick = {
                val files = chosen
                selection.clear()
                services.scope.launch {
                    val removed = people.notThem(id, files)
                    messages.show { getPluralString(Res.plurals.person_faces_removed, removed, formatCount(removed)) }
                }
            }, icon = Icons.Rounded.Close, color = MaterialTheme.palette.gray, compact = true)
        },
    )

    if (naming) {
        NamePersonDialog(
            name = current?.name.orEmpty(),
            onSave = { name ->
                naming = false
                services.scope.launch { people.rename(id, name) }
            },
            onDismiss = { naming = false },
        )
    }
    if (pickingMerge) {
        PersonPickerDialog(
            people = everyone.filter { it.id != id },
            title = stringResource(Res.string.person_merge_pick),
            body = stringResource(Res.string.person_merge_pick_body),
            onPick = { other ->
                pickingMerge = false
                services.scope.launch {
                    // This page stays open: the other person joins this one.
                    people.merge(listOf(id, other.id), id)
                    messages.show { getString(Res.string.person_merged) }
                }
            },
            onDismiss = { pickingMerge = false },
        )
    }
    if (movingAll) {
        val files = photos.orEmpty()
        AlbumPickerDialog(
            albums = albums,
            onPick = { album ->
                movingAll = false
                services.scope.launch { services.library.sortIntoAlbum(files, album) }
                messages.show { getPluralString(Res.plurals.grid_moving, files.size, formatCount(files.size)) }
            },
            onDismiss = { movingAll = false },
        )
    }
}

/** Faces Sortr wasn't sure about. Choose some and make a new person of them, or add them to someone. */
@Composable
fun UnsortedFacesPage() {
    val services = LocalServices.current
    val navigator = LocalNavigator.current
    val messages = LocalMessages.current
    val people = services.people
    val faces by remember { people.unsorted() }.collectAsState(null)
    val everyone by remember { people.people() }.collectAsState(emptyList())
    var chosen by remember { mutableStateOf(emptySet<Long>()) }
    var adding by remember { mutableStateOf(false) }
    val list = faces.orEmpty()
    val chosenIds = list.filter { it.id in chosen }.map { it.id }

    KeyHandler(enabled = chosen.isNotEmpty()) { event ->
        if (event.type != KeyEventType.KeyDown || event.key != Key.Escape) return@KeyHandler false
        chosen = emptySet()
        true
    }

    fun grouped(count: Int) = messages.show { getPluralString(Res.plurals.unsorted_grouped, count, formatCount(count)) }

    LargeTitleScaffold(
        title = stringResource(Res.string.people_unsorted),
        subtitle = faces?.let { pluralStringResource(Res.plurals.face_count, it.size, formatCount(it.size)) },
        onBack = navigator::back,
        bottomBar = {
            SelectionBar(chosenIds.size, { chosen = emptySet() }) {
                TintedButton(stringResource(Res.string.unsorted_new_person), onClick = {
                    val ids = chosenIds
                    chosen = emptySet()
                    services.scope.launch {
                        val person = people.newPerson(ids)
                        grouped(ids.size)
                        navigator.open(Page.Person(person))
                    }
                }, icon = Icons.Rounded.PersonAdd, compact = true)
                TintedButton(
                    stringResource(Res.string.unsorted_add_to_person),
                    onClick = { adding = true },
                    enabled = everyone.isNotEmpty(),
                    icon = Icons.Rounded.People,
                    compact = true,
                )
            }
        },
    ) {
        when {
            faces == null -> Unit
            list.isEmpty() -> EmptyState(Icons.Rounded.Face, stringResource(Res.string.unsorted_empty_title), stringResource(Res.string.unsorted_empty_body))
            else -> LazyVerticalGrid(
                columns = GridCells.Adaptive(110.dp),
                contentPadding = PaddingValues(start = ScreenPadding, end = ScreenPadding, bottom = 24.dp, top = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxSize(),
            ) {
                fullLine { Footnote(stringResource(Res.string.unsorted_hint), Modifier.padding(bottom = 8.dp)) }
                items(list, key = { it.id }) { face ->
                    FaceTile(face, face.id in chosen) {
                        chosen = if (face.id in chosen) chosen - face.id else chosen + face.id
                    }
                }
            }
        }
    }

    if (adding) {
        PersonPickerDialog(
            people = everyone,
            title = stringResource(Res.string.unsorted_add_to_person),
            onPick = { person ->
                adding = false
                val ids = chosenIds
                chosen = emptySet()
                services.scope.launch {
                    people.addTo(ids, person.id)
                    grouped(ids.size)
                }
            },
            onDismiss = { adding = false },
        )
    }
}

/** One unsorted face; a click chooses it or takes it out of the choice. */
@Composable
private fun FaceTile(face: FaceView, chosen: Boolean, onClick: () -> Unit) {
    val shape = RoundedCornerShape(10.dp)
    Box(
        Modifier
            .aspectRatio(1f)
            .then(if (chosen) Modifier.border(3.dp, MaterialTheme.colorScheme.primary, shape) else Modifier)
            .clickable(onClick = onClick),
    ) {
        FaceImage(face, Modifier.fillMaxSize(), shape)
        SelectionMark(chosen, Modifier.align(Alignment.TopEnd).padding(6.dp))
    }
}

/** Picks one person from [people]. */
@Composable
private fun PersonPickerDialog(
    people: List<PersonSummary>,
    title: String,
    onPick: (PersonSummary) -> Unit,
    onDismiss: () -> Unit,
    body: String? = null,
) {
    KeyHandler { event ->
        if (event.type == KeyEventType.KeyDown && event.key == Key.Escape) onDismiss()
        true
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column(Modifier.width(420.dp)) {
                if (body != null) Footnote(body, Modifier.padding(bottom = 12.dp))
                if (people.isEmpty()) {
                    Text(stringResource(Res.string.people_picker_empty), color = MaterialTheme.colorScheme.onSurfaceVariant)
                } else {
                    LazyColumn(Modifier.heightIn(max = 360.dp)) {
                        items(people, key = { it.id }) { person ->
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { onPick(person) }
                                    .padding(horizontal = 8.dp, vertical = 8.dp),
                            ) {
                                FaceImage(person.cover, Modifier.size(40.dp))
                                Spacer(Modifier.width(12.dp))
                                Text(
                                    person.name ?: stringResource(Res.string.person_unnamed),
                                    style = MaterialTheme.typography.bodyLarge,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f),
                                )
                                Text(formatCount(person.photoCount), color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            HorizontalDivider(thickness = 0.5.dp, color = MaterialTheme.palette.separator)
                        }
                    }
                }
            }
        },
        confirmButton = {},
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(Res.string.action_cancel)) } },
        containerColor = MaterialTheme.colorScheme.surfaceContainer,
    )
}

/** Names a person. An empty name takes the name away. Enter saves. */
@Composable
private fun NamePersonDialog(name: String, onSave: (String) -> Unit, onDismiss: () -> Unit) {
    var text by remember { mutableStateOf(name) }
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { focus.requestFocus() }
    KeyHandler { event ->
        if (event.type == KeyEventType.KeyDown) {
            when (event.key) {
                Key.Enter, Key.NumPadEnter -> onSave(text)
                Key.Escape -> onDismiss()
            }
        }
        true
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(Res.string.person_rename_title)) },
        text = {
            OutlinedTextField(
                value = text,
                onValueChange = { text = it.take(MAX_NAME) },
                label = { Text(stringResource(Res.string.person_rename)) },
                singleLine = true,
                modifier = Modifier.width(400.dp).focusRequester(focus),
            )
        },
        confirmButton = { TextButton(onClick = { onSave(text) }) { Text(stringResource(Res.string.action_save)) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(Res.string.action_cancel)) } },
        containerColor = MaterialTheme.colorScheme.surfaceContainer,
    )
}

private const val MAX_NAME = 60
