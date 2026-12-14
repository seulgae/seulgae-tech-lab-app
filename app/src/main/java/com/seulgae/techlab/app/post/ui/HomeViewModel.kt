package com.seulgae.techlab.app.post.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.seulgae.techlab.app.AppContainer
import com.seulgae.techlab.app.post.Post
import com.seulgae.techlab.app.post.PostStatus
import com.seulgae.techlab.app.post.data.CategoryCount
import com.seulgae.techlab.app.post.data.PostRepository
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.stateIn

/**
 * 홈(글 목록) 상태. 탭은 정리 완료(웹 `/`)·정리 중(웹 `/drafts`)이고, 카테고리 칩으로 거른다.
 *
 * @author 길태형
 * @version 1.0, 로컬 글 화면
 */
@OptIn(ExperimentalCoroutinesApi::class)
class HomeViewModel(private val repo: PostRepository) : ViewModel() {
    private val _tab = MutableStateFlow(PostStatus.DONE)
    val tab: StateFlow<PostStatus> = _tab

    private val _category = MutableStateFlow<String?>(null)

    /** 고른 카테고리 uid(없으면 전체). */
    val category: StateFlow<String?> = _category

    val posts: StateFlow<List<Post>> = combine(_tab, _category) { t, c -> t to c }
        .flatMapLatest { (t, c) -> repo.observeList(t, c) }
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    val categories: StateFlow<List<CategoryCount>> = _tab
        .flatMapLatest { repo.observeCategoryCounts(it) }
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    /** 탭을 바꾸면 카테고리 선택을 푼다(그 탭에 없는 카테고리일 수 있음). */
    fun selectTab(status: PostStatus) {
        _category.value = null
        _tab.value = status
    }

    /** 같은 카테고리를 다시 누르면 선택을 푼다. */
    fun selectCategory(uid: String?) {
        _category.value = if (_category.value == uid) null else uid
    }

    companion object {
        fun factory(container: AppContainer): ViewModelProvider.Factory = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T = HomeViewModel(container.postRepository) as T
        }
    }
}
