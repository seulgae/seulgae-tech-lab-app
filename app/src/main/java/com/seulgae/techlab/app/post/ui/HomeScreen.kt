package com.seulgae.techlab.app.post.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.seulgae.techlab.app.TechLabApp
import com.seulgae.techlab.app.post.PostStatus
import com.seulgae.techlab.app.ui.PostRow
import com.seulgae.techlab.app.ui.theme.TechLabTokens

/**
 * 홈: 상단 한 줄(이름·검색), 정리 완료/정리 중 탭, 카테고리 칩, 글 목록, 글쓰기 버튼.
 *
 * @author 길태형
 * @version 1.0, 로컬 글 화면
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(onOpenPost: (String) -> Unit, onWrite: () -> Unit, onSearch: () -> Unit, onStudy: () -> Unit, onSettings: () -> Unit = {}) {
    val container = (LocalContext.current.applicationContext as TechLabApp).container
    val vm: HomeViewModel = viewModel(factory = HomeViewModel.factory(container))
    val tab by vm.tab.collectAsStateWithLifecycle()
    val category by vm.category.collectAsStateWithLifecycle()
    val posts by vm.posts.collectAsStateWithLifecycle()
    val categories by vm.categories.collectAsStateWithLifecycle()

    Scaffold(
        containerColor = TechLabTokens.paper,
        topBar = {
            TopAppBar(
                title = { Text("슬개 기술 연구소", style = MaterialTheme.typography.titleMedium) },
                actions = {
                    TextButton(onClick = onStudy) { Text("학습실") }
                    IconButton(onClick = onSearch) { Icon(Icons.Filled.Search, contentDescription = "검색") }
                    IconButton(onClick = onSettings) { Icon(Icons.Filled.Settings, contentDescription = "설정") }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = TechLabTokens.paper),
            )
        },
        floatingActionButton = {
            FloatingActionButton(onClick = onWrite, containerColor = TechLabTokens.accent, contentColor = TechLabTokens.accentInk) {
                Icon(Icons.Filled.Add, contentDescription = "글쓰기")
            }
        },
    ) { padding ->
        LazyColumn(Modifier.fillMaxSize().padding(padding), contentPadding = PaddingValues(bottom = 88.dp)) {
            item {
                PrimaryTabRow(selectedTabIndex = if (tab == PostStatus.DONE) 0 else 1, containerColor = TechLabTokens.paper) {
                    listOf(PostStatus.DONE, PostStatus.DRAFT).forEach { s ->
                        Tab(selected = tab == s, onClick = { vm.selectTab(s) }, text = { Text(s.label) })
                    }
                }
            }
            if (categories.isNotEmpty()) {
                item {
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        items(categories, key = { it.uid }) { c ->
                            FilterChip(
                                selected = category == c.uid,
                                onClick = { vm.selectCategory(c.uid) },
                                label = { Text("${c.label} ${c.count}") },
                            )
                        }
                    }
                }
            }
            if (posts.isEmpty()) {
                item {
                    Box(Modifier.fillMaxWidth().padding(48.dp), contentAlignment = Alignment.Center) {
                        Text(if (tab == PostStatus.DONE) "정리 완료한 글이 없습니다." else "정리 중인 글이 없습니다.", color = TechLabTokens.ink2)
                    }
                }
            }
            items(posts, key = { it.uid }) { post -> PostRow(post) { onOpenPost(post.slug) } }
        }
    }
}
