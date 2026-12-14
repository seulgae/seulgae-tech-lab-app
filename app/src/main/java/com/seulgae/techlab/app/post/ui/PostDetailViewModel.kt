package com.seulgae.techlab.app.post.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.seulgae.techlab.app.AppContainer
import com.seulgae.techlab.app.post.Post
import com.seulgae.techlab.app.post.PostStatus
import com.seulgae.techlab.app.post.data.PostRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch

/**
 * 글 상세 상태. 상태 변경·삭제를 맡는다.
 *
 * @author 길태형
 * @version 1.0, 로컬 글 화면
 */
class PostDetailViewModel(private val repo: PostRepository, private val slug: String) : ViewModel() {
    private val _post = MutableStateFlow<Post?>(null)
    val post: StateFlow<Post?> = _post

    private val _loaded = MutableStateFlow(false)

    /** 한 번이라도 불러왔으면 true(없는 글이면 post 는 null 그대로). */
    val loaded: StateFlow<Boolean> = _loaded

    private val _deleted = MutableStateFlow(false)
    val deleted: StateFlow<Boolean> = _deleted

    init {
        reload()
    }

    /** 수정 화면에서 돌아왔을 때 등 다시 읽는다. */
    fun reload() {
        viewModelScope.launch {
            _post.value = repo.get(slug)
            _loaded.value = true
        }
    }

    fun setStatus(status: PostStatus) {
        viewModelScope.launch {
            repo.setStatus(slug, status)
            _post.value = repo.get(slug)
        }
    }

    fun delete() {
        viewModelScope.launch {
            repo.delete(slug)
            _deleted.value = true
        }
    }

    companion object {
        fun factory(container: AppContainer, slug: String): ViewModelProvider.Factory = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T = PostDetailViewModel(container.postRepository, slug) as T
        }
    }
}
