package com.seulgae.techlab.app.study.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.seulgae.techlab.app.AppContainer
import com.seulgae.techlab.app.markdown.MdParser
import com.seulgae.techlab.app.post.Post
import com.seulgae.techlab.app.post.data.PostRepository
import com.seulgae.techlab.app.study.QuestionDraft
import com.seulgae.techlab.app.study.SourceBlock
import com.seulgae.techlab.app.study.buildQuestionPrompt
import com.seulgae.techlab.app.study.findSourceBlock
import com.seulgae.techlab.app.study.parseQuestions
import com.seulgae.techlab.app.study.data.StudyRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** 미리보기 한 문제. 오류가 있으면 고를 수 없다. */
data class GenItem(val no: Int, val value: QuestionDraft?, val errors: List<String>, val selected: Boolean)

/** 문제 만들기 화면 상태. */
data class GenState(
    val post: Post? = null,
    val existing: List<String> = emptyList(),
    val count: Int = 5,
    val types: Set<String> = setOf("choice", "short", "essay"),
    val difficulty: String = "interview",
    val answer: String = "",
    val parseError: String? = null,
    val items: List<GenItem> = emptyList(),
    val saving: Boolean = false,
    val savedCount: Int? = null,
    val saveError: String? = null,
) {
    val chosen: List<GenItem> get() = items.filter { it.selected && it.value != null && it.errors.isEmpty() }
    val okCount: Int get() = items.count { it.value != null && it.errors.isEmpty() }
}

/** 문제 수 선택지(웹과 같음) */
val QUESTION_COUNTS = listOf(3, 5, 10, 15)

/**
 * 문제 만들기(웹 QuestionGenerator 이식). ① 조건을 골라 프롬프트를 복사하고, ② AI 답변을 붙여 넣어 읽고,
 * ③ 미리보기에서 골라 한 번에 저장한다. AI 를 직접 부르지 않는다.
 *
 * @author 길태형
 * @version 1.0, 학습실
 */
class QuestionGeneratorViewModel(
    private val study: StudyRepository,
    private val posts: PostRepository,
    private val slug: String,
) : ViewModel() {
    private val _state = MutableStateFlow(GenState())
    val state: StateFlow<GenState> = _state

    /* 근거 문장을 찾을 본문 블록(웹 data-block-index 와 같은 번호) */
    private var blocks: List<SourceBlock> = emptyList()

    init {
        viewModelScope.launch {
            val post = posts.get(slug) ?: return@launch
            blocks = withContext(Dispatchers.Default) {
                MdParser.parse(post.bodyMd).anchors.map { SourceBlock(it.anchor.index, it.text) }
            }
            _state.update { it.copy(post = post) }
            refreshExisting(post.uid)
        }
    }

    /* 이미 있는 문제(최근 것 먼저)를 프롬프트에 넣어 겹치지 않게 한다 */
    private suspend fun refreshExisting(postUid: String) {
        val existing = study.listForPost(postUid).map { it.draft.question }.reversed()
        _state.update { it.copy(existing = existing) }
    }

    fun setCount(n: Int) = _state.update { it.copy(count = n) }

    fun toggleType(type: String) = _state.update { it.copy(types = if (type in it.types) it.types - type else it.types + type) }

    fun setDifficulty(d: String) = _state.update { it.copy(difficulty = d) }

    fun setAnswer(text: String) = _state.update { it.copy(answer = text) }

    /** 지금 조건의 프롬프트. */
    fun prompt(): String {
        val s = _state.value
        val p = s.post ?: return ""
        return buildQuestionPrompt(p.title, p.summary, p.bodyMd, s.count, s.types, s.difficulty, s.existing)
    }

    /** 붙여 넣은 답변을 읽어 미리보기를 만든다(근거 블록 번호를 찾아 넣고, 정상인 것만 미리 고른다). */
    fun read() {
        val result = parseQuestions(_state.value.answer)
        val items = result.items.map { item ->
            val value = item.value?.let { it.copy(sourceBlockIndex = findSourceBlock(it.sourceQuote, blocks)) }
            GenItem(item.no, value, item.errors, selected = value != null && item.errors.isEmpty())
        }
        _state.update { it.copy(parseError = result.error, items = items, savedCount = null, saveError = null) }
    }

    /** 미리보기 한 문제 고르기/빼기(오류 난 문제는 못 고름). */
    fun toggle(index: Int) = _state.update { s ->
        s.copy(items = s.items.mapIndexed { i, it -> if (i == index && it.value != null && it.errors.isEmpty()) it.copy(selected = !it.selected) else it })
    }

    /** 고른 문제를 저장한다. */
    fun save() {
        val s = _state.value
        val post = s.post ?: return
        val chosen = s.chosen.mapNotNull { it.value }
        if (chosen.isEmpty() || s.saving) return
        _state.update { it.copy(saving = true, saveError = null) }
        viewModelScope.launch {
            try {
                study.createAll(post.uid, chosen)
                _state.update { it.copy(saving = false, savedCount = chosen.size, items = emptyList(), answer = "", parseError = null) }
                refreshExisting(post.uid)
            } catch (e: Exception) {
                _state.update { it.copy(saving = false, saveError = e.message ?: "저장하지 못했습니다.") }
            }
        }
    }

    companion object {
        fun factory(container: AppContainer, slug: String) = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T =
                QuestionGeneratorViewModel(container.studyRepository, container.postRepository, slug) as T
        }
    }
}
