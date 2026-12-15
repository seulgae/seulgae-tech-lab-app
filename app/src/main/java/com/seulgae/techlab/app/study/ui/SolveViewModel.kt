package com.seulgae.techlab.app.study.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.seulgae.techlab.app.AppContainer
import com.seulgae.techlab.app.study.AttemptResult
import com.seulgae.techlab.app.study.data.SolveMode
import com.seulgae.techlab.app.study.data.StudyQuestion
import com.seulgae.techlab.app.study.data.StudyRepository
import com.seulgae.techlab.app.study.isShortCorrect
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** 풀이 화면 단계 */
enum class SolvePhase { LOADING, SOLVING, EMPTY, DONE, ERROR }

/**
 * 제출한 답의 결과. 서술형은 직접 고르기 전까지 result 가 null.
 *
 * @param overridden 단답형 "내 답도 맞음으로 처리"를 눌렀음
 */
data class Outcome(val result: AttemptResult?, val answer: String, val overridden: Boolean = false)

/** 다 푼 문제 하나의 결과. */
data class SolveResult(val question: StudyQuestion, val result: AttemptResult)

/**
 * 풀이 화면 상태.
 *
 * @param choice 고른 보기(객관식), text 입력한 답(단답·서술)
 * @param received 처음에 받은 문제 수(최대치를 받았으면 "더 풀기")
 */
data class SolveState(
    val phase: SolvePhase = SolvePhase.LOADING,
    val questions: List<StudyQuestion> = emptyList(),
    val index: Int = 0,
    val choice: Int? = null,
    val text: String = "",
    val outcome: Outcome? = null,
    val results: List<SolveResult> = emptyList(),
    val received: Int = 0,
    val recording: Boolean = false,
    val recordFailed: Boolean = false,
    val error: String? = null,
) {
    val current: StudyQuestion? get() = questions.getOrNull(index)
    val last: Boolean get() = index + 1 == questions.size
    val canSubmit: Boolean
        get() = outcome == null && current != null && if (current!!.draft.type == "choice") choice != null else text.isNotBlank()
}

/**
 * 풀이 화면(웹 SolvePage 이식). 객관식·단답형은 바로 채점하고, 서술형은 채점 프롬프트를 복사한 뒤 직접 ○△× 를 고른다.
 * 기록은 결과를 보고 떠날 때(다음·그만 풀기·결과 보기) 한 문제씩 저장한다.
 *
 * @author 길태형
 * @version 1.0, 학습실
 */
class SolveViewModel(
    private val repo: StudyRepository,
    val mode: SolveMode,
    private val postUid: String?,
    private val categoryUid: String?,
    private val shuffle: (List<StudyQuestion>) -> List<StudyQuestion> = { it.shuffled() },
    /* 풀이를 마치거나 기록하고 그만둘 때(동기화 요청) */
    private val onRecorded: () -> Unit = {},
) : ViewModel() {
    private val _state = MutableStateFlow(SolveState())
    val state: StateFlow<SolveState> = _state

    /* 다시 받으면 남은 문제가 나오는 모드(푼 문제는 복습일이 밀려 빠짐) */
    val canLoadMore: Boolean
        get() = _state.value.received >= StudyRepository.MAX_QUEUE && mode in listOf(SolveMode.DUE, SolveMode.WRONG, SolveMode.NEW)

    init {
        load()
    }

    /** 문제를 (다시) 받는다. */
    fun loadMore() = load()

    private fun load() {
        _state.value = SolveState()
        viewModelScope.launch {
            try {
                val list = repo.queue(mode, postUid, categoryUid)
                start(list)
                _state.update { it.copy(received = list.size) }
            } catch (e: Exception) {
                _state.value = SolveState(phase = SolvePhase.ERROR, error = e.message ?: "문제를 불러오지 못했습니다.")
            }
        }
    }

    private fun start(list: List<StudyQuestion>) {
        _state.update {
            it.copy(
                phase = if (list.isEmpty()) SolvePhase.EMPTY else SolvePhase.SOLVING, questions = shuffle(list), index = 0,
                choice = null, text = "", outcome = null, results = emptyList(), recordFailed = false,
            )
        }
    }

    fun choose(index: Int) = _state.update { if (it.outcome == null) it.copy(choice = index) else it }

    fun type(text: String) = _state.update { if (it.outcome == null) it.copy(text = text) else it }

    /** 제출: 객관식·단답형은 채점, 서술형은 답만 남긴다. */
    fun submit() {
        val s = _state.value
        val q = s.current ?: return
        if (!s.canSubmit) return
        val outcome = when (q.draft.type) {
            "choice" -> Outcome(if (s.choice == q.draft.answerIndex) AttemptResult.CORRECT else AttemptResult.WRONG, s.choice.toString())
            "short" -> s.text.trim().let { Outcome(if (isShortCorrect(it, q.draft.acceptedAnswers)) AttemptResult.CORRECT else AttemptResult.WRONG, it) }
            else -> Outcome(null, s.text.trim())
        }
        _state.update { it.copy(outcome = outcome) }
    }

    /** 서술형: 직접 ○△× 고르기. */
    fun grade(result: AttemptResult) = _state.update { s -> s.outcome?.let { s.copy(outcome = it.copy(result = result)) } ?: s }

    /** 단답형: 내 답도 맞음으로 처리. */
    fun override() = _state.update { s -> s.outcome?.let { s.copy(outcome = it.copy(result = AttemptResult.CORRECT, overridden = true)) } ?: s }

    /* 지금 문제의 결과를 저장한다. 성공하면 true */
    private suspend fun record(): Boolean {
        val s = _state.value
        val q = s.current ?: return false
        val result = s.outcome?.result ?: return false
        if (s.recording) return false
        _state.update { it.copy(recording = true, recordFailed = false) }
        return try {
            repo.recordAttempt(q.uid, result, s.outcome.answer)
            true
        } catch (_: Exception) {
            _state.update { it.copy(recordFailed = true) }
            false
        } finally {
            _state.update { it.copy(recording = false) }
        }
    }

    /** 기록하고 다음 문제로(마지막이면 결과 화면). */
    fun next() {
        viewModelScope.launch {
            if (!record()) return@launch
            val finished = _state.value.last
            _state.update { s ->
                val done = s.results + SolveResult(s.current!!, s.outcome!!.result!!)
                if (s.last) {
                    s.copy(results = done, phase = SolvePhase.DONE, outcome = null, choice = null, text = "")
                } else {
                    s.copy(results = done, index = s.index + 1, outcome = null, choice = null, text = "")
                }
            }
            if (finished) onRecorded()
        }
    }

    /** 그만 풀기: 결과까지 본 문제는 기록한 뒤 떠난다. */
    fun stop(onLeave: () -> Unit) {
        viewModelScope.launch {
            if (_state.value.outcome?.result != null) {
                if (!record()) return@launch
                onRecorded()
            }
            onLeave()
        }
    }

    /** 틀리거나 일부 맞은 문제만 다시. */
    fun retryMissed() = start(_state.value.results.filter { it.result != AttemptResult.CORRECT }.map { it.question })

    companion object {
        fun factory(container: AppContainer, mode: SolveMode, postUid: String?, categoryUid: String?) =
            object : ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : ViewModel> create(modelClass: Class<T>): T =
                    SolveViewModel(container.studyRepository, mode, postUid, categoryUid, onRecorded = container.syncScheduler::requestNow) as T
            }
    }
}
