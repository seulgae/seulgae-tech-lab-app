package com.seulgae.techlab.app.post.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.seulgae.techlab.app.AppContainer
import com.seulgae.techlab.app.post.PostForm
import com.seulgae.techlab.app.post.PostStatus
import com.seulgae.techlab.app.post.data.PostRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/**
 * 글쓰기·수정 상태. [editSlug]가 있으면 그 글을 불러와 고치고, 주소(slug)는 바꿀 수 없다.
 *
 * @author 길태형
 * @version 1.0, 로컬 글 화면
 */
class WriteViewModel(private val repo: PostRepository, private val editSlug: String?) : ViewModel() {
    val isEdit: Boolean = editSlug != null

    private val baseline = MutableStateFlow(EMPTY)
    private val _form = MutableStateFlow(EMPTY)
    val form: StateFlow<PostForm> = _form

    /** 불러온 값(새 글은 빈 값)과 달라졌으면 true — 나갈 때 확인에 쓴다. */
    val dirty: StateFlow<Boolean> = combine(_form, baseline) { f, b -> f != b }
        .stateIn(viewModelScope, SharingStarted.Eagerly, false)

    private val _error = MutableStateFlow<String?>(null)
    val error: StateFlow<String?> = _error

    private val _saving = MutableStateFlow(false)
    val saving: StateFlow<Boolean> = _saving

    /** 저장에 성공한 글의 slug(화면이 상세로 이동한 뒤 비운다). */
    private val _saved = MutableStateFlow<String?>(null)
    val saved: StateFlow<String?> = _saved

    /** 글쓰기에서 고를 수 있는 기존 카테고리 이름. */
    val categoryLabels: StateFlow<List<String>> = repo.observeCategoryLabels()
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    init {
        if (editSlug != null) viewModelScope.launch {
            val post = repo.get(editSlug)
            if (post == null) {
                _error.value = "글을 찾을 수 없습니다."
                return@launch
            }
            val loaded = PostForm(post.slug, post.title, post.summary, post.categoryLabel.orEmpty(), post.tags.joinToString(", "), post.bodyMd, post.status)
            baseline.value = loaded
            _form.value = loaded
        }
    }

    /** 입력이 바뀌었다. 수정 중에는 slug 를 원래 값으로 둔다. */
    fun change(next: PostForm) {
        _form.value = if (editSlug != null) next.copy(slug = editSlug) else next
        _error.value = null
    }

    fun save() {
        if (_saving.value) return
        _saving.value = true
        viewModelScope.launch {
            val form = _form.value
            val result = if (editSlug == null) repo.create(form) else repo.update(editSlug, form)
            result.onSuccess {
                baseline.value = form
                _saved.value = it.slug
            }.onFailure { _error.value = it.message ?: "저장하지 못했습니다." }
            _saving.value = false
        }
    }

    fun clearSaved() {
        _saved.value = null
    }

    companion object {
        private val EMPTY = PostForm("", "", "", "", "", "", PostStatus.DRAFT)

        fun factory(container: AppContainer, editSlug: String?): ViewModelProvider.Factory = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T = WriteViewModel(container.postRepository, editSlug) as T
        }
    }
}
