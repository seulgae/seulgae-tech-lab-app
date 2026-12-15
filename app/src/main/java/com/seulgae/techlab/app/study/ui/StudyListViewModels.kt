package com.seulgae.techlab.app.study.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.seulgae.techlab.app.AppContainer
import com.seulgae.techlab.app.post.Post
import com.seulgae.techlab.app.post.data.CategoryCount
import com.seulgae.techlab.app.post.data.PostRepository
import com.seulgae.techlab.app.study.data.StudyQuestion
import com.seulgae.techlab.app.study.data.StudyRepository
import com.seulgae.techlab.app.study.data.StudySummary
import com.seulgae.techlab.app.study.data.WrongItem
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/**
 * 학습실 홈: 오늘 할 것 숫자, 이번 주 기록, 글별 문제집, 카테고리 좁히기, 문제집 선택 삭제.
 *
 * @author 길태형
 * @version 1.0, 학습실
 */
class StudyHomeViewModel(private val study: StudyRepository, posts: PostRepository) : ViewModel() {
    val categories: StateFlow<List<CategoryCount>> =
        posts.observeCategoryCounts(null).stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    private val _category = MutableStateFlow<String?>(null)
    val category: StateFlow<String?> = _category

    private val _summary = MutableStateFlow<StudySummary?>(null)
    val summary: StateFlow<StudySummary?> = _summary

    /** 숫자를 다시 센다(화면에 돌아올 때마다). */
    fun reload() {
        viewModelScope.launch { _summary.value = study.summary(_category.value) }
    }

    fun choose(categoryUid: String?) {
        _category.value = categoryUid
        reload()
    }

    /** 고른 문제집(글)들의 문제를 모두 지운다. */
    fun deleteSets(postUids: Collection<String>) {
        viewModelScope.launch {
            postUids.forEach { study.deleteAllForPost(it) }
            _summary.value = study.summary(_category.value)
        }
    }

    companion object {
        fun factory(container: AppContainer) = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T =
                StudyHomeViewModel(container.studyRepository, container.postRepository) as T
        }
    }
}

/**
 * 글별 문제집: 그 글의 문제 전부(확인 필요 먼저), 확인·숨기기·지우기.
 *
 * @author 길태형
 * @version 1.0, 학습실
 */
class StudySetViewModel(private val study: StudyRepository, private val posts: PostRepository, private val slug: String) : ViewModel() {
    private val _post = MutableStateFlow<Post?>(null)
    val post: StateFlow<Post?> = _post

    private val _questions = MutableStateFlow<List<StudyQuestion>?>(null)
    val questions: StateFlow<List<StudyQuestion>?> = _questions

    private val _accuracy = MutableStateFlow<Double?>(null)
    val accuracy: StateFlow<Double?> = _accuracy

    fun reload() {
        viewModelScope.launch {
            val p = posts.get(slug)
            _post.value = p
            if (p == null) {
                _questions.value = emptyList()
                return@launch
            }
            _questions.value = study.listForPost(p.uid).sortedByDescending { it.stale }
            _accuracy.value = study.summary(null).sets.firstOrNull { it.postUid == p.uid }?.accuracy
        }
    }

    fun setHidden(q: StudyQuestion, hidden: Boolean) = act { study.setHidden(q.uid, hidden) }

    fun markChecked(q: StudyQuestion) = act { study.markChecked(q.uid) }

    fun delete(q: StudyQuestion) = act { study.delete(q.uid) }

    private fun act(block: suspend () -> Unit) {
        viewModelScope.launch {
            block()
            reload()
        }
    }

    companion object {
        fun factory(container: AppContainer, slug: String) = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T =
                StudySetViewModel(container.studyRepository, container.postRepository, slug) as T
        }
    }
}

/**
 * 오답 노트: 글별로 묶어 내 답·정답·틀린 횟수, 직접 빼기.
 *
 * @author 길태형
 * @version 1.0, 학습실
 */
class WrongNoteViewModel(private val study: StudyRepository) : ViewModel() {
    private val _items = MutableStateFlow<List<WrongItem>?>(null)
    val items: StateFlow<List<WrongItem>?> = _items

    fun reload() {
        viewModelScope.launch { _items.value = study.wrongNote() }
    }

    fun remove(item: WrongItem) {
        viewModelScope.launch {
            study.removeFromWrongNote(item.question.uid)
            _items.value = _items.value?.filterNot { it.question.uid == item.question.uid }
        }
    }

    companion object {
        fun factory(container: AppContainer) = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T = WrongNoteViewModel(container.studyRepository) as T
        }
    }
}
