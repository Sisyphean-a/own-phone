package com.readlearn.app

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.readlearn.app.content.AssetDocumentSource
import com.readlearn.app.content.BackgroundRepository
import com.readlearn.app.content.LearningBackground
import com.readlearn.app.content.LearningDocument
import com.readlearn.app.content.LearningQuestion
import com.readlearn.app.content.QuestionRepository
import com.readlearn.app.database.ReadLearnDatabase
import com.readlearn.app.progress.ProgressRepository
import com.readlearn.app.progress.ProgressState
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class LearningUiState(
    val isLoading: Boolean = true,
    val documents: List<LearningDocument> = emptyList(),
    val questions: List<LearningQuestion> = emptyList(),
    val progress: ProgressState = ProgressState(),
    val destination: AppDestination = AppDestination.HOME,
    val selectedDocumentId: String? = null,
    val selectedChapterId: String? = null,
    val currentQuestionId: String? = null,
    val selectedOption: String? = null,
    val submitted: Boolean = false,
    val reviewWrong: Boolean = false,
    val showBackground: Boolean = false,
    val backgrounds: List<LearningBackground> = emptyList(),
    val questionBackgrounds: Map<String, List<String>> = emptyMap(),
    val errorMessage: String? = null,
)

class LearningViewModel(application: Application) : AndroidViewModel(application) {
    private val database = ReadLearnDatabase.getInstance(application)
    private val contentRepository = QuestionRepository(database, AssetDocumentSource(application))
    private val backgroundRepository = BackgroundRepository(database, AssetDocumentSource(application))
    private val progressRepository = ProgressRepository(application)
    private val navigator = AppNavigator()
    private val _state = MutableStateFlow(LearningUiState())
    val state: StateFlow<LearningUiState> = _state.asStateFlow()

    init {
        viewModelScope.launch {
            try {
                val content = contentRepository.importBundledDocuments()
                if (content.questions.isEmpty()) throw IllegalStateException("题库为空")
                val backgrounds = backgroundRepository.importBundledBackgrounds()
                val validIds = content.questions.mapTo(mutableSetOf(), LearningQuestion::id)
                progressRepository.initialize(validIds)
                val progress = progressRepository.state.value.intersect(validIds)
                _state.update { current ->
                    val restored = content.questions.firstOrNull { it.id == progress.lastQuestionId }
                    val nextId = restored?.id
                        ?: content.questions.firstOrNull()?.id
                    current.copy(
                        isLoading = false,
                        documents = content.documents,
                        questions = content.questions,
                        progress = progress,
                        selectedDocumentId = restored?.documentId ?: content.documents.firstOrNull()?.id,
                        selectedChapterId = restored?.chapterId,
                        currentQuestionId = nextId,
                        backgrounds = backgrounds.backgrounds,
                        questionBackgrounds = backgrounds.questionBackgrounds,
                    )
                }
            } catch (error: Throwable) {
                if (error is CancellationException) throw error
                _state.update { it.copy(isLoading = false, errorMessage = error.message ?: "题库加载失败") }
            }
        }

        viewModelScope.launch {
            try {
                progressRepository.state.collect { progress ->
                    _state.update { current ->
                        val validIds = current.questions.mapTo(mutableSetOf(), LearningQuestion::id)
                        current.copy(progress = if (validIds.isEmpty()) progress else progress.intersect(validIds))
                    }
                }
            } catch (error: Throwable) {
                if (error is CancellationException) throw error
                _state.update { it.copy(errorMessage = error.message ?: "学习进度读取失败") }
            }
        }
    }

    fun navigate(destination: AppDestination) {
        if (destination == AppDestination.PRACTICE) {
            if (_state.value.destination == AppDestination.PRACTICE) return
            navigator.selectTab(destination)
            startPractice()
            return
        }
        if (_state.value.destination == destination) return
        val next = navigator.selectTab(destination)
        _state.update { it.copy(destination = next.destination) }
    }

    fun navigateBack(): Boolean {
        if (!navigator.state.canGoBack) return false
        val next = navigator.goBack()
        _state.update { it.copy(destination = next.destination) }
        return true
    }

    fun selectDocument(documentId: String) {
        _state.update { it.copy(selectedDocumentId = documentId, selectedChapterId = null) }
    }

    fun startPractice(chapterId: String? = null, onlyWrong: Boolean = false) {
        val current = _state.value
        if (current.destination != AppDestination.PRACTICE) {
            navigator.open(AppDestination.PRACTICE)
        }
        val restored = if (onlyWrong) null else current.progress.lastQuestionId?.let { id ->
            current.questions.firstOrNull { question ->
                question.id == id && (chapterId != null || question.documentId == current.selectedDocumentId)
            }
        }
        val effectiveChapterId = chapterId ?: if (!onlyWrong) restored?.chapterId else null
        val pool = current.questions.filter { question ->
            (effectiveChapterId == null || question.chapterId == effectiveChapterId) &&
                (onlyWrong || effectiveChapterId != null || question.documentId == current.selectedDocumentId) &&
                (!onlyWrong || question.id in current.progress.wrongIds)
        }
        val next = pool.firstOrNull { it.id == restored?.id }
            ?: pool.firstOrNull()
        _state.update {
            it.copy(
                destination = AppDestination.PRACTICE,
                selectedChapterId = effectiveChapterId,
                currentQuestionId = next?.id,
                selectedOption = null,
                submitted = false,
                reviewWrong = onlyWrong,
            )
        }
        next?.let { persistLastQuestion(it.id) }
    }

    fun selectOption(optionKey: String) {
        if (!_state.value.submitted) _state.update { it.copy(selectedOption = optionKey) }
    }

    /**
     * Rule: relearning only shows linked backgrounds; it never changes completion or wrong-answer progress.
     */
    fun toggleBackground() {
        _state.update { it.copy(showBackground = !it.showBackground) }
    }

    fun backgroundsForCurrentQuestion(): List<LearningBackground> {
        val current = _state.value
        val questionId = current.currentQuestionId ?: return emptyList()
        val ids = current.questionBackgrounds[questionId].orEmpty()
        val byId = current.backgrounds.associateBy { it.id }
        return ids.mapNotNull { byId[it] }
    }

    fun submitAnswer() {
        val current = currentQuestion() ?: return
        if (_state.value.submitted) return
        val selected = _state.value.selectedOption ?: return
        val answer = current.answerKey
        _state.update { it.copy(submitted = true) }
        viewModelScope.launch {
            if (answer == null) progressRepository.markRead(current.id)
            else progressRepository.recordAnswer(current.id, selected == answer)
        }
    }

    fun markRead() {
        val current = currentQuestion() ?: return
        _state.update { it.copy(submitted = true) }
        viewModelScope.launch { progressRepository.markRead(current.id) }
    }

    fun nextQuestion() {
        val current = _state.value
        val pool = current.questions.filter { question ->
            (current.selectedChapterId == null || question.chapterId == current.selectedChapterId) &&
                (current.reviewWrong || current.selectedChapterId != null || question.documentId == current.selectedDocumentId) &&
                (!current.reviewWrong || (question.id in current.progress.wrongIds && question.id != current.currentQuestionId))
        }
        if (pool.isEmpty()) {
            if (current.reviewWrong && current.submitted) {
                _state.update { it.copy(currentQuestionId = null, selectedOption = null, submitted = false) }
            }
            return
        }
        val currentIndex = pool.indexOfFirst { it.id == current.currentQuestionId }
        val afterCurrent = if (currentIndex >= 0) pool.drop(currentIndex + 1) else pool
        val next = afterCurrent.firstOrNull() ?: pool.first()
        _state.update { it.copy(currentQuestionId = next.id, selectedOption = null, submitted = false) }
        persistLastQuestion(next.id)
    }

    fun currentQuestion(): LearningQuestion? = _state.value.questions.firstOrNull { it.id == _state.value.currentQuestionId }

    fun clearProgress() {
        viewModelScope.launch {
            progressRepository.clearProgress()
            val firstQuestion = _state.value.questions.firstOrNull()
            _state.update {
                it.copy(
                    progress = ProgressState(),
                    selectedDocumentId = firstQuestion?.documentId ?: it.selectedDocumentId,
                    selectedChapterId = null,
                    currentQuestionId = firstQuestion?.id,
                    selectedOption = null,
                    submitted = false,
                    reviewWrong = false,
                )
            }
        }
    }

    private fun persistLastQuestion(questionId: String) {
        viewModelScope.launch { progressRepository.setLastQuestion(questionId) }
    }
}
