package com.seulgae.techlab.app.post.ui

import android.widget.Toast
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.Create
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
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.seulgae.techlab.app.TechLabApp
import com.seulgae.techlab.app.markdown.MdDocument
import com.seulgae.techlab.app.markdown.MdParser
import com.seulgae.techlab.app.markdown.ui.BlockRegistry
import com.seulgae.techlab.app.markdown.ui.MarkdownView
import com.seulgae.techlab.app.note.ui.NoteLayer
import com.seulgae.techlab.app.note.ui.NoteToolbar
import com.seulgae.techlab.app.note.ui.NoteViewModel
import com.seulgae.techlab.app.post.Post
import com.seulgae.techlab.app.post.PostStatus
import com.seulgae.techlab.app.ui.formatDate
import com.seulgae.techlab.app.study.buildReviewPrompt
import com.seulgae.techlab.app.study.ui.copyText
import com.seulgae.techlab.app.ui.theme.TechLabTokens
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.net.URLDecoder

/**
 * 글 상세: 카테고리·제목·날짜·태그·요약·마크다운 본문(목차), 본문 위 손글씨 필기.
 * 더보기에 상태 변경·수정·필기 보이기·반영한 필기 보기·삭제.
 *
 * @author 길태형
 * @version 1.1, 마크다운 렌더러와 필기
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PostDetailScreen(
    slug: String,
    onBack: () -> Unit,
    onEdit: (String) -> Unit,
    onOpenPost: (String) -> Unit,
    onGenerate: (String) -> Unit,
) {
    val context = LocalContext.current
    val container = (context.applicationContext as TechLabApp).container
    val vm: PostDetailViewModel = viewModel(key = "post-$slug", factory = PostDetailViewModel.factory(container, slug))
    val post by vm.post.collectAsStateWithLifecycle()
    val loaded by vm.loaded.collectAsStateWithLifecycle()
    val deleted by vm.deleted.collectAsStateWithLifecycle()
    var menuOpen by remember { mutableStateOf(false) }
    var tocOpen by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }
    var noting by remember { mutableStateOf(false) }
    var notesVisible by remember { mutableStateOf(true) }
    var showResolved by remember { mutableStateOf(false) }
    val scroll = rememberScrollState()
    val scope = rememberCoroutineScope()
    val registry = remember(slug) { BlockRegistry() }
    val content = remember { arrayOfNulls<LayoutCoordinates>(1) }
    val uriHandler = LocalUriHandler.current

    /* 수정 화면에서 돌아오면 다시 읽는다 */
    LifecycleResumeEffect(slug) {
        vm.reload()
        onPauseOrDispose { }
    }
    LaunchedEffect(deleted) { if (deleted) onBack() }

    val body = post?.bodyMd
    val document by produceState<MdDocument?>(null, body) {
        value = body?.let { withContext(Dispatchers.Default) { MdParser.parse(it) } }
    }
    val notes: NoteViewModel? = post?.let { p -> viewModel(key = "notes-${p.uid}", factory = NoteViewModel.factory(container, p.uid)) }
    val noteState = notes?.state?.collectAsStateWithLifecycle()?.value
    val pen = notes?.pen?.collectAsStateWithLifecycle()?.value
    val groups = noteState?.groups.orEmpty()
    val resolvedCount = groups.count { it.resolved }

    fun scrollToBlock(index: Int) {
        val top = content[0]?.let { registry.topIn(it, index) } ?: return
        scope.launch { scroll.animateScrollTo((top - 16).toInt().coerceAtLeast(0)) }
    }

    /* 본문 링크: 사이트 안 글은 앱 화면으로, #제목은 그 자리로, 그 밖은 브라우저로 */
    fun openLink(url: String) {
        when {
            url.startsWith("#") -> {
                val id = runCatching { URLDecoder.decode(url.drop(1), "UTF-8") }.getOrDefault(url.drop(1))
                document?.headings?.firstOrNull { it.id == id }?.let { scrollToBlock(it.blockIndex) }
            }
            url.startsWith("/posts/") -> {
                val target = url.removePrefix("/posts/").substringBefore('/').substringBefore('?').substringBefore('#')
                if (target.isNotEmpty()) onOpenPost(URLDecoder.decode(target, "UTF-8"))
            }
            /* 열 앱이 없거나 주소가 잘못되면 아무것도 하지 않는다 */
            else -> try {
                uriHandler.openUri(url)
            } catch (_: Exception) {
            }
        }
    }

    val finishNoting: () -> Unit = {
        noting = false
        notes?.done()
    }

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
                    val headings = document?.headings.orEmpty()
                    if (headings.isNotEmpty()) {
                        Box {
                            IconButton(onClick = { tocOpen = true }) { Icon(Icons.AutoMirrored.Filled.List, contentDescription = "목차") }
                            DropdownMenu(expanded = tocOpen, onDismissRequest = { tocOpen = false }) {
                                headings.forEach { h ->
                                    DropdownMenuItem(
                                        text = { Text(h.text, modifier = Modifier.padding(start = (12 * (h.depth - 1).coerceAtMost(3)).dp)) },
                                        onClick = {
                                            tocOpen = false
                                            scrollToBlock(h.blockIndex)
                                        },
                                    )
                                }
                            }
                        }
                    }
                    if (p != null && notes != null) {
                        IconButton(onClick = {
                            if (noting) finishNoting() else {
                                noting = true
                                notesVisible = true
                            }
                        }) { Icon(Icons.Filled.Create, contentDescription = if (noting) "필기 끝" else "필기") }
                    }
                    if (p != null) {
                        Box {
                            IconButton(onClick = { menuOpen = true }) { Icon(Icons.Filled.MoreVert, contentDescription = "더보기") }
                            DetailMenu(
                                expanded = menuOpen,
                                post = p,
                                hasNotes = groups.isNotEmpty(),
                                notesVisible = notesVisible,
                                resolvedCount = resolvedCount,
                                showResolved = showResolved,
                                onDismiss = { menuOpen = false },
                                onStatus = vm::setStatus,
                                onEdit = { onEdit(p.slug) },
                                onToggleNotes = { notesVisible = !notesVisible },
                                onToggleResolved = { showResolved = !showResolved },
                                onDelete = { confirmDelete = true },
                                onGenerate = { onGenerate(p.slug) },
                                onCopyReview = {
                                    val ok = copyText(context, buildReviewPrompt(p.title, p.summary, p.tags, p.bodyMd))
                                    Toast.makeText(context, if (ok) "AI 검토 프롬프트를 복사했습니다" else "복사하지 못했습니다", Toast.LENGTH_SHORT).show()
                                },
                            )
                        }
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = TechLabTokens.paper),
            )
        },
        bottomBar = {
            if (noting && notes != null && pen != null && noteState != null) {
                NoteToolbar(
                    pen = pen,
                    canUndo = noteState.canUndo,
                    canRedo = noteState.canRedo,
                    onPen = notes::setPen,
                    onUndo = notes::undo,
                    onRedo = notes::redo,
                    onDone = finishNoting,
                )
            }
        },
    ) { padding ->
        val p = post
        Column(
            Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(scroll)
                .onPlaced { content[0] = it }
                .padding(horizontal = 20.dp, vertical = 8.dp),
        ) {
            if (p == null) {
                if (loaded) Text("글을 찾을 수 없습니다.", color = TechLabTokens.ink2)
                return@Column
            }
            Header(p)
            HorizontalDivider(Modifier.padding(vertical = 16.dp), color = TechLabTokens.line)
            val doc = document
            if (doc != null) {
                /* 본문 상자: 필기 층이 같은 크기로 위에 겹친다 */
                Box(Modifier.fillMaxWidth().onPlaced(registry::setSurface)) {
                    /* 필기 중에는 필기 층이 위에서 펜 입력을 먼저 받으므로 글 고르기와 겹치지 않는다 */
                    SelectionContainer { MarkdownView(doc, registry, ::openLink) }
                    if (notes != null && pen != null) {
                        NoteLayer(
                            registry = registry,
                            vm = notes,
                            groups = groups,
                            pen = pen,
                            drawing = noting,
                            visible = notesVisible,
                            showResolved = showResolved,
                            modifier = Modifier.matchParentSize(),
                        )
                    }
                }
            }
            Box(Modifier.padding(bottom = 48.dp))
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

/* 카테고리·제목·날짜·태그·요약 */
@Composable
private fun Header(p: Post) {
    val meta = listOfNotNull(p.categoryLabel, p.status.label.takeIf { p.status == PostStatus.DRAFT }).joinToString(" · ")
    if (meta.isNotEmpty()) Text(meta, style = MaterialTheme.typography.labelMedium, color = TechLabTokens.ink2)
    Text(p.title, style = MaterialTheme.typography.headlineSmall, modifier = Modifier.padding(top = 6.dp))
    Text(formatDate(p.createdAt), style = MaterialTheme.typography.bodySmall, color = TechLabTokens.ink2, modifier = Modifier.padding(top = 6.dp))
    if (p.tags.isNotEmpty()) {
        FlowRow(Modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            p.tags.forEach { Text("#$it", style = MaterialTheme.typography.labelMedium, color = TechLabTokens.ink2) }
        }
    }
    if (p.summary.isNotBlank()) {
        Text(p.summary, style = MaterialTheme.typography.bodyMedium, color = TechLabTokens.ink2, modifier = Modifier.padding(top = 12.dp))
    }
}

/* 더보기 메뉴 */
@Composable
private fun DetailMenu(
    expanded: Boolean,
    post: Post,
    hasNotes: Boolean,
    notesVisible: Boolean,
    resolvedCount: Int,
    showResolved: Boolean,
    onDismiss: () -> Unit,
    onStatus: (PostStatus) -> Unit,
    onEdit: () -> Unit,
    onToggleNotes: () -> Unit,
    onToggleResolved: () -> Unit,
    onDelete: () -> Unit,
    onGenerate: () -> Unit,
    onCopyReview: () -> Unit,
) {
    DropdownMenu(expanded = expanded, onDismissRequest = onDismiss) {
        val next = if (post.status == PostStatus.DONE) PostStatus.DRAFT else PostStatus.DONE
        DropdownMenuItem(text = { Text(if (next == PostStatus.DRAFT) "정리 중으로" else "정리 완료") }, onClick = {
            onDismiss()
            onStatus(next)
        })
        DropdownMenuItem(text = { Text("수정") }, onClick = {
            onDismiss()
            onEdit()
        })
        if (hasNotes) {
            DropdownMenuItem(text = { Text(if (notesVisible) "필기 숨기기" else "필기 보이기") }, onClick = {
                onDismiss()
                onToggleNotes()
            })
        }
        if (resolvedCount > 0 && notesVisible) {
            DropdownMenuItem(text = { Text(if (showResolved) "반영한 필기 숨기기" else "반영한 필기 보기($resolvedCount)") }, onClick = {
                onDismiss()
                onToggleResolved()
            })
        }
        DropdownMenuItem(text = { Text("문제 만들기") }, onClick = {
            onDismiss()
            onGenerate()
        })
        DropdownMenuItem(text = { Text("AI 검토 프롬프트 복사") }, onClick = {
            onDismiss()
            onCopyReview()
        })
        DropdownMenuItem(text = { Text("삭제", color = TechLabTokens.danger) }, onClick = {
            onDismiss()
            onDelete()
        })
    }
}
