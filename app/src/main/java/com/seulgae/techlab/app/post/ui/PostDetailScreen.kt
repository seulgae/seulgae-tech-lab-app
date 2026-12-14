package com.seulgae.techlab.app.post.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.seulgae.techlab.app.TechLabApp
import com.seulgae.techlab.app.post.PostStatus
import com.seulgae.techlab.app.ui.formatDate
import com.seulgae.techlab.app.ui.theme.TechLabTokens

/**
 * 글 상세: 카테고리·제목·날짜·태그·본문. 더보기에 상태 변경·수정·삭제.
 * 마크다운 렌더링은 2단계라 지금은 본문을 그대로 보여 준다(선택·복사 가능).
 *
 * @author 길태형
 * @version 1.0, 로컬 글 화면
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PostDetailScreen(slug: String, onBack: () -> Unit, onEdit: (String) -> Unit) {
    val container = (LocalContext.current.applicationContext as TechLabApp).container
    val vm: PostDetailViewModel = viewModel(key = "post-$slug", factory = PostDetailViewModel.factory(container, slug))
    val post by vm.post.collectAsStateWithLifecycle()
    val loaded by vm.loaded.collectAsStateWithLifecycle()
    val deleted by vm.deleted.collectAsStateWithLifecycle()
    var menuOpen by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }

    /* 수정 화면에서 돌아오면 다시 읽는다 */
    LifecycleResumeEffect(slug) {
        vm.reload()
        onPauseOrDispose { }
    }
    LaunchedEffect(deleted) { if (deleted) onBack() }

    Scaffold(
        containerColor = TechLabTokens.paper,
        topBar = {
            TopAppBar(
                title = {},
                navigationIcon = {
                    IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "뒤로") }
                },
                actions = {
                    val p = post
                    if (p != null) {
                        IconButton(onClick = { menuOpen = true }) { Icon(Icons.Filled.MoreVert, contentDescription = "더보기") }
                        DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                            val next = if (p.status == PostStatus.DONE) PostStatus.DRAFT else PostStatus.DONE
                            DropdownMenuItem(
                                text = { Text(if (next == PostStatus.DRAFT) "정리 중으로" else "정리 완료") },
                                onClick = {
                                    menuOpen = false
                                    vm.setStatus(next)
                                },
                            )
                            DropdownMenuItem(text = { Text("수정") }, onClick = {
                                menuOpen = false
                                onEdit(p.slug)
                            })
                            DropdownMenuItem(text = { Text("삭제", color = TechLabTokens.danger) }, onClick = {
                                menuOpen = false
                                confirmDelete = true
                            })
                        }
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = TechLabTokens.paper),
            )
        },
    ) { padding ->
        val p = post
        Column(
            Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 8.dp),
        ) {
            if (p == null) {
                if (loaded) Text("글을 찾을 수 없습니다.", color = TechLabTokens.ink2)
                return@Column
            }
            val meta = listOfNotNull(p.categoryLabel, p.status.label.takeIf { p.status == PostStatus.DRAFT }).joinToString(" · ")
            if (meta.isNotEmpty()) Text(meta, style = MaterialTheme.typography.labelMedium, color = TechLabTokens.ink2)
            Text(p.title, style = MaterialTheme.typography.headlineSmall, modifier = Modifier.padding(top = 6.dp))
            Text(
                formatDate(p.createdAt),
                style = MaterialTheme.typography.bodySmall,
                color = TechLabTokens.ink2,
                modifier = Modifier.padding(top = 6.dp),
            )
            if (p.tags.isNotEmpty()) {
                FlowRow(Modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    p.tags.forEach { Text("#$it", style = MaterialTheme.typography.labelMedium, color = TechLabTokens.ink2) }
                }
            }
            if (p.summary.isNotBlank()) {
                Text(p.summary, style = MaterialTheme.typography.bodyMedium, color = TechLabTokens.ink2, modifier = Modifier.padding(top = 12.dp))
            }
            HorizontalDivider(Modifier.padding(vertical = 16.dp), color = TechLabTokens.line)
            SelectionContainer { Text(p.bodyMd, style = MaterialTheme.typography.bodyLarge) }
        }
    }

    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text("글을 삭제할까요?") },
            text = { Text("목록과 검색에서 사라집니다. 같은 주소(slug)는 다시 쓸 수 없습니다.") },
            confirmButton = {
                TextButton(onClick = {
                    confirmDelete = false
                    vm.delete()
                }) { Text("삭제", color = TechLabTokens.danger) }
            },
            dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text("취소") } },
        )
    }
}
