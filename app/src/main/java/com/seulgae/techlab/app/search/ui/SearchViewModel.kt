package com.seulgae.techlab.app.search.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.seulgae.techlab.app.AppContainer
import com.seulgae.techlab.app.post.Post
import com.seulgae.techlab.app.post.data.PostRepository
import com.seulgae.techlab.app.search.RecentSearchStore
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/**
 * 검색 화면 상태(웹 `/search` 와 같은 흐름). 검색 전에는 최근 검색어를, 검색하면 결과를 보여 준다.
 *
 * @author 길태형
 * @version 1.0, 로컬 글 화면
 */
class SearchViewModel(private val repo: PostRepository, private val recentStore: RecentSearchStore) : ViewModel() {
    /** 검색 결과. 아직 검색하지 않았으면 null. */
    private val _results = MutableStateFlow<List<Post>?>(null)
    val results: StateFlow<List<Post>?> = _results

    private val _submitted = MutableStateFlow("")

    /** 마지막으로 검색한 말. */
    val submitted: StateFlow<String> = _submitted

    val recent: StateFlow<List<String>> = recentStore.items.stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())
    val recentOff: StateFlow<Boolean> = recentStore.off.stateIn(viewModelScope, SharingStarted.Eagerly, false)

    fun submit(input: String) {
        val q = input.trim()
        if (q.isEmpty()) return
        viewModelScope.launch {
            recentStore.add(q)
            _submitted.value = q
            _results.value = repo.search(q)
        }
    }

    /** 결과를 닫고 최근 검색어로 돌아간다(입력을 지웠을 때). */
    fun clearResults() {
        _results.value = null
    }

    fun removeRecent(term: String) = viewModelScope.launch { recentStore.remove(term) }

    fun clearRecent() = viewModelScope.launch { recentStore.clear() }

    fun toggleRecentOff() = viewModelScope.launch { recentStore.setOff(!recentOff.value) }

    companion object {
        fun factory(container: AppContainer): ViewModelProvider.Factory = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T =
                SearchViewModel(container.postRepository, container.recentSearchStore) as T
        }
    }
}
