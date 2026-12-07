package com.sortr.app.ui.people

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.sortr.app.R
import com.sortr.app.ui.common.formatCount
import com.sortr.app.ui.design.EmptyState
import com.sortr.app.ui.design.GroupedCard
import com.sortr.app.ui.design.LargeTitleScaffold
import com.sortr.app.ui.design.PillButton
import com.sortr.app.ui.design.TintedButton
import com.sortr.app.ui.theme.palette
import com.sortr.domain.model.FaceQuestion
import com.sortr.domain.model.Person
import com.sortr.domain.repository.AppSettings
import com.sortr.domain.repository.PeopleRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

data class FaceQuestionsUiState(
    /** Null while the questions are being worked out. */
    val question: FaceQuestion? = null,
    val loading: Boolean = true,
    val answered: Int = 0,
    /** Questions left, the current one included. */
    val left: Int = 0,
    val busy: Boolean = false,
)

@HiltViewModel
class FaceQuestionsViewModel @Inject constructor(
    private val repository: PeopleRepository,
    private val settings: AppSettings,
) : ViewModel() {

    private val _state = MutableStateFlow(FaceQuestionsUiState())
    val state: StateFlow<FaceQuestionsUiState> = _state

    /** Questions passed over with Skip, so they don't come straight back. */
    private val skipped = HashSet<FaceQuestion>()

    init {
        reload()
    }

    fun answer(yes: Boolean) {
        val question = _state.value.question ?: return
        if (_state.value.busy) return
        _state.update { it.copy(busy = true) }
        viewModelScope.launch {
            repository.answer(question, yes)
            _state.update { it.copy(answered = it.answered + 1) }
            // An answer can merge people or change who a face nearly matches, so ask afresh.
            reload()
        }
    }

    fun skip() {
        val question = _state.value.question ?: return
        skipped += question
        reload()
    }

    private fun reload() {
        viewModelScope.launch {
            val questions = repository.questions(settings.faceSimilarityThreshold.first()).filterNot { it in skipped }
            _state.update { it.copy(question = questions.firstOrNull(), left = questions.size, loading = false, busy = false) }
        }
    }
}

/** One yes/no question at a time: "Is this Sara?" or "Same person?". */
@Composable
fun FaceQuestionsScreen(
    onBack: () -> Unit,
    viewModel: FaceQuestionsViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    LargeTitleScaffold(title = stringResource(R.string.face_questions_title), onBack = onBack) { padding ->
        Box(Modifier.padding(padding).fillMaxSize()) {
            val question = state.question
            when {
                state.loading -> CircularProgressIndicator(Modifier.align(Alignment.Center))
                question == null -> EmptyState(
                    icon = Icons.Rounded.CheckCircle,
                    iconColor = MaterialTheme.palette.green,
                    title = stringResource(R.string.face_questions_empty_title),
                    body = stringResource(R.string.face_questions_empty_body),
                )
                else -> Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier
                        .fillMaxSize()
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 20.dp, vertical = 8.dp),
                ) {
                    Text(
                        text = stringResource(R.string.face_questions_intro),
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                    )
                    Spacer(Modifier.height(20.dp))
                    AnimatedContent(
                        targetState = question,
                        transitionSpec = { fadeIn() togetherWith fadeOut() },
                        label = "question",
                    ) { shown ->
                        QuestionCard(shown)
                    }
                    Spacer(Modifier.height(24.dp))
                    PillButton(
                        text = stringResource(R.string.face_question_yes),
                        onClick = { viewModel.answer(yes = true) },
                        enabled = !state.busy,
                        color = MaterialTheme.palette.green,
                    )
                    Spacer(Modifier.height(10.dp))
                    TintedButton(
                        text = stringResource(R.string.face_question_no),
                        onClick = { viewModel.answer(yes = false) },
                        enabled = !state.busy,
                        color = MaterialTheme.palette.red,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Spacer(Modifier.height(4.dp))
                    TextButton(onClick = viewModel::skip, enabled = !state.busy) {
                        Text(stringResource(R.string.action_skip))
                    }
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = stringResource(R.string.face_questions_left, formatCount(state.left)),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}

@Composable
private fun QuestionCard(question: FaceQuestion) {
    GroupedCard(Modifier.fillMaxWidth()) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier
                .fillMaxWidth()
                .padding(20.dp),
        ) {
            when (question) {
                is FaceQuestion.IsThis -> {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center) {
                        FaceImage(question.face, size = 132.dp, shape = RoundedCornerShape(20.dp))
                        Icon(
                            Icons.AutoMirrored.Rounded.ArrowForward,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 12.dp),
                        )
                        PersonFace(question.person, size = 88.dp)
                    }
                    Spacer(Modifier.height(20.dp))
                    Text(
                        text = question.person.name?.let { stringResource(R.string.face_question_is_this, it) }
                            ?: stringResource(R.string.face_question_is_this_unnamed),
                        style = MaterialTheme.typography.titleLarge,
                        textAlign = TextAlign.Center,
                    )
                }
                is FaceQuestion.SamePerson -> {
                    Row(horizontalArrangement = Arrangement.spacedBy(20.dp)) {
                        PersonFace(question.first, size = 112.dp)
                        PersonFace(question.second, size = 112.dp)
                    }
                    Spacer(Modifier.height(20.dp))
                    Text(
                        text = stringResource(R.string.face_question_same_person),
                        style = MaterialTheme.typography.titleLarge,
                        textAlign = TextAlign.Center,
                    )
                }
            }
        }
    }
}

@Composable
private fun PersonFace(person: Person, size: Dp) {
    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.width(size + 16.dp)) {
        FaceImage(person.cover, size = size)
        Spacer(Modifier.height(6.dp))
        Text(
            text = personLabel(person),
            style = MaterialTheme.typography.bodyMedium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center,
        )
    }
}
