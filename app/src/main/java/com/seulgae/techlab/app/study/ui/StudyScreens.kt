package com.seulgae.techlab.app.study.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.seulgae.techlab.app.TechLabApp
import com.seulgae.techlab.app.post.PostStatus
import com.seulgae.techlab.app.study.data.SolveMode
import com.seulgae.techlab.app.study.data.StudyQuestion
import com.seulgae.techlab.app.study.data.StudySet
import com.seulgae.techlab.app.study.data.WrongItem
import com.seulgae.techlab.app.study.formatAccuracy
import com.seulgae.techlab.app.ui.theme.TechLabTokens

private val STALE = Color(0xFFFFB74D)

/**
 * 학습실 홈. 오늘 복습·오답 노트·새 문제를 숫자와 풀기 버튼이 함께 있는 줄로, 이번 주 기록과 글별 문제집을 보여 준다.
 * 카테고리를 고르면 숫자·기록·문제집이 그 카테고리로 좁혀진다(연속일은 전체).
 *
 * @author 길태형
 * @version 1.0, 학습실
 */
@Composable
fun StudyHomeScreen(
    onBack: () -> Unit,
    onSolve: (SolveMode, String?, String?) -> Unit,
    onOpenSet: (String) -> Unit,
    onWrongNote: () -> Unit,
) {
    val container = (LocalContext.current.applicationContext as TechLabApp).container
    val vm: StudyHomeViewModel = viewModel(factory = StudyHomeViewModel.factory(container))
    val summary by vm.summary.collectAsStateWithLifecycle()
    val category by vm.category.collectAsStateWithLifecycle()
    val categories by vm.categories.collectAsStateWithLifecycle()
    var selecting by remember { mutableStateOf(false) }
    var picked by remember { mutableStateOf(setOf<String>()) }
    var confirm by remember { mutableStateOf(false) }
    LifecycleResumeEffect(Unit) {
        vm.reload()
        onPauseOrDispose { }
    }

    Scaffold(
        containerColor = TechLabTokens.paper,
        topBar = { StudyTopBar("학습실", onBack) { TextButton(onClick = onWrongNote) { Text("오답 노트") } } },
    ) { padding ->
        val s = summary
        LazyColumn(Modifier.fillMaxSize().padding(padding)) {
            if (s == null) {
                item { Text("불러오는 중…", color = TechLabTokens.ink2, modifier = Modifier.padding(20.dp)) }
                return@LazyColumn
            }
            /* 오늘 할 것: 풀 문제가 있는 첫 줄을 강조 */
            val rows = listOf(
                Triple(SolveMode.DUE, "오늘 복습" to "복습 날짜가 된 문제", s.due),
                Triple(SolveMode.WRONG, "오답 노트" to "틀렸거나 일부 맞은 문제", s.wrong),
                Triple(SolveMode.NEW, "새 문제" to "아직 한 번도 안 푼 문제", s.fresh),
            )
            val primary = rows.firstOrNull { it.third > 0 }?.first
            items(rows) { (mode, text, count) ->
                TodoRow(text.first, text.second, count, primary = mode == primary) { onSolve(mode, null, category) }
            }
            item { TodoRow("확인 필요", "글이 바뀌어 다시 볼 문제(문제집에서 확인)", s.stale, primary = false, onSolve = null) }
            item {
                Text(
                    "이번 주 ${s.weekCount}문제 · 정답률 ${formatAccuracy(s.weekAccuracy)} · 연속 ${s.streakDays}일",
                    color = TechLabTokens.ink2, modifier = Modifier.padding(horizontal = 20.dp, vertical = 12.dp),
                )
                HorizontalDivider(color = TechLabTokens.line)
            }
            /* 문제집 머리: 제목, 선택, 카테고리 */
            item {
                Row(Modifier.fillMaxWidth().padding(start = 20.dp, end = 8.dp, top = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text("문제집", style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                    if (s.sets.isNotEmpty()) {
                        TextButton(onClick = {
                            selecting = !selecting
                            picked = emptySet()
                        }) { Text(if (selecting) "선택 취소" else "선택") }
                    }
                }
                Row(Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 20.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(selected = category == null, onClick = { vm.choose(null) }, label = { Text("전체") })
                    categories.forEach { c -> FilterChip(selected = category == c.uid, onClick = { vm.choose(c.uid) }, label = { Text(c.label) }) }
                }
            }
            if (s.sets.isEmpty()) {
                item { Text("아직 문제가 없습니다. 글 상세의 더보기 → 문제 만들기로 만들 수 있어요.", color = TechLabTokens.ink2, modifier = Modifier.padding(20.dp)) }
            }
            items(s.sets, key = { it.postUid }) { set ->
                SetRow(
                    set, selecting, set.postUid in picked,
                    onPick = { picked = if (set.postUid in picked) picked - set.postUid else picked + set.postUid },
                    onOpen = { onOpenSet(set.slug) },
                    onSolve = { onSolve(SolveMode.POST, set.postUid, null) },
                )
            }
            item {
                Row(Modifier.padding(20.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (selecting) {
                        OutlinedButton(onClick = { picked = s.sets.map { it.postUid }.toSet() }) { Text("전체 선택") }
                        Button(
                            onClick = { confirm = true },
                            enabled = picked.isNotEmpty(),
                            colors = ButtonDefaults.buttonColors(containerColor = TechLabTokens.danger),
                        ) { Text("선택한 ${picked.size}개 삭제") }
                    } else {
                        Button(onClick = { onSolve(SolveMode.MIX, null, category) }, enabled = s.sets.isNotEmpty()) { Text("전체에서 섞어 풀기 20문제") }
                    }
                }
            }
        }
    }

    val s = summary
    if (confirm && s != null) {
        val chosen = s.sets.filter { it.postUid in picked }
        AlertDialog(
            onDismissRequest = { confirm = false },
            title = { Text("문제집을 지울까요?") },
            text = { Text("문제집 ${chosen.size}개(문제 ${chosen.sumOf { it.count }}개)를 지웁니다. 풀이 기록도 함께 사라집니다.") },
            confirmButton = {
                TextButton(onClick = {
                    confirm = false
                    vm.deleteSets(picked)
                    selecting = false
                    picked = emptySet()
                }) { Text("삭제", color = TechLabTokens.danger) }
            },
            dismissButton = { TextButton(onClick = { confirm = false }) { Text("취소") } },
        )
    }
}

/* 오늘 할 것 한 줄: 숫자 · 이름 · 설명 + 풀기 */
@Composable
private fun TodoRow(label: String, hint: String, count: Int, primary: Boolean, onSolve: (() -> Unit)?) {
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 10.dp).alpha(if (count == 0) 0.55f else 1f),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text("$count", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold, modifier = Modifier.width(56.dp))
        Column(Modifier.weight(1f)) {
            Text(label, fontWeight = if (primary) FontWeight.Bold else FontWeight.Normal)
            Text(hint, style = MaterialTheme.typography.bodySmall, color = TechLabTokens.ink2)
        }
        if (onSolve != null) {
            if (primary) {
                Button(onClick = onSolve, enabled = count > 0) { Text("풀기") }
            } else {
                OutlinedButton(onClick = onSolve, enabled = count > 0) { Text("풀기") }
            }
        }
    }
}

/* 문제집 한 줄 */
@Composable
private fun SetRow(set: StudySet, selecting: Boolean, picked: Boolean, onPick: () -> Unit, onOpen: () -> Unit, onSolve: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable(onClick = if (selecting) onPick else onOpen).padding(horizontal = 20.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (selecting) Checkbox(checked = picked, onCheckedChange = { onPick() })
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(set.title, maxLines = 2, modifier = Modifier.weight(1f, fill = false))
                if (set.status == PostStatus.DRAFT) {
                    Spacer(Modifier.width(6.dp))
                    Text("정리 중", style = MaterialTheme.typography.labelSmall, color = TechLabTokens.ink2)
                }
            }
            val acc = if (set.accuracy == null) "아직 안 풂" else "정답률 ${formatAccuracy(set.accuracy)}"
            Text(
                "${set.count}문제 · $acc${if (set.due > 0) " · 복습 ${set.due}" else ""}",
                style = MaterialTheme.typography.bodySmall, color = TechLabTokens.ink2,
            )
        }
        if (!selecting) OutlinedButton(onClick = onSolve) { Text("풀기") }
    }
    HorizontalDivider(color = TechLabTokens.lineSoft)
}

/**
 * 글별 문제집. 그 글의 문제를 모두 보여 주고 확인·숨기기·지우기를 한다. 글이 바뀌어 확인이 필요한 문제는 맨 위로 모은다.
 *
 * @author 길태형
 * @version 1.0, 학습실
 */
@Composable
fun StudySetScreen(
    slug: String,
    onBack: () -> Unit,
    onOpenPost: (String) -> Unit,
    onSolve: (String) -> Unit,
    onGenerate: (String) -> Unit,
) {
    val container = (LocalContext.current.applicationContext as TechLabApp).container
    val vm: StudySetViewModel = viewModel(key = "set-$slug", factory = StudySetViewModel.factory(container, slug))
    val post by vm.post.collectAsStateWithLifecycle()
    val questions by vm.questions.collectAsStateWithLifecycle()
    val accuracy by vm.accuracy.collectAsStateWithLifecycle()
    var deleting by remember { mutableStateOf<StudyQuestion?>(null) }
    LifecycleResumeEffect(Unit) {
        vm.reload()
        onPauseOrDispose { }
    }

    Scaffold(containerColor = TechLabTokens.paper, topBar = { StudyTopBar(post?.title ?: "문제집", onBack) }) { padding ->
        LazyColumn(Modifier.fillMaxSize().padding(padding)) {
            val p = post
            val list = questions
            if (list == null) return@LazyColumn
            if (p == null) {
                item { Text("글을 찾을 수 없습니다.", color = TechLabTokens.ink2, modifier = Modifier.padding(20.dp)) }
                return@LazyColumn
            }
            item {
                Column(Modifier.padding(horizontal = 20.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        "${list.size}문제 · ${if (accuracy == null) "아직 안 풂" else "정답률 ${formatAccuracy(accuracy)}"}",
                        color = TechLabTokens.ink2,
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(onClick = { onSolve(p.uid) }, enabled = list.any { !it.hidden }) { Text("이 글 풀기") }
                        OutlinedButton(onClick = { onGenerate(p.slug) }) { Text("문제 더 만들기") }
                        TextButton(onClick = { onOpenPost(p.slug) }) { Text("글 보기") }
                    }
                }
                HorizontalDivider(color = TechLabTokens.line)
            }
            if (list.isEmpty()) item { Text("문제가 없습니다.", color = TechLabTokens.ink2, modifier = Modifier.padding(20.dp)) }
            items(list, key = { it.uid }) { q ->
                Column(Modifier.fillMaxWidth().alpha(if (q.hidden) 0.5f else 1f).padding(horizontal = 20.dp, vertical = 12.dp)) {
                    if (q.stale) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text("확인 필요 — 출처 글이 바뀌었습니다", color = STALE, style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
                            TextButton(onClick = { vm.markChecked(q) }) { Text("지금 글과 맞음") }
                        }
                    }
                    QuestionHead(q)
                    Text(
                        (if (q.hidden) "숨김 · " else "") + reviewLine(q),
                        style = MaterialTheme.typography.bodySmall, color = TechLabTokens.ink2, modifier = Modifier.padding(top = 4.dp),
                    )
                    Row {
                        TextButton(onClick = { vm.setHidden(q, !q.hidden) }) { Text(if (q.hidden) "보이기" else "숨기기") }
                        TextButton(onClick = { deleting = q }) { Text("지우기", color = TechLabTokens.danger) }
                    }
                }
                HorizontalDivider(color = TechLabTokens.lineSoft)
            }
        }
    }

    deleting?.let { q ->
        AlertDialog(
            onDismissRequest = { deleting = null },
            title = { Text("이 문제를 지울까요?") },
            text = { Text("풀이 기록도 함께 사라집니다.") },
            confirmButton = {
                TextButton(onClick = {
                    vm.delete(q)
                    deleting = null
                }) { Text("삭제", color = TechLabTokens.danger) }
            },
            dismissButton = { TextButton(onClick = { deleting = null }) { Text("취소") } },
        )
    }
}

/**
 * 오답 노트. 오답 노트에 든 문제를 글별로 묶어 내 답·정답·틀린 횟수를 보여 주고, 직접 뺄 수 있다.
 *
 * @author 길태형
 * @version 1.0, 학습실
 */
@Composable
fun WrongNoteScreen(onBack: () -> Unit, onOpenSet: (String) -> Unit, onSolveWrong: () -> Unit) {
    val container = (LocalContext.current.applicationContext as TechLabApp).container
    val vm: WrongNoteViewModel = viewModel(factory = WrongNoteViewModel.factory(container))
    val items by vm.items.collectAsStateWithLifecycle()
    LifecycleResumeEffect(Unit) {
        vm.reload()
        onPauseOrDispose { }
    }

    Scaffold(
        containerColor = TechLabTokens.paper,
        topBar = {
            StudyTopBar("오답 노트", onBack) {
                if (!items.isNullOrEmpty()) TextButton(onClick = onSolveWrong) { Text("다시 풀기") }
            }
        },
    ) { padding ->
        val list = items ?: return@Scaffold
        LazyColumn(Modifier.fillMaxSize().padding(padding)) {
            if (list.isEmpty()) {
                item { Text("오답 노트가 비었습니다.", color = TechLabTokens.ink2, modifier = Modifier.padding(20.dp)) }
            }
            /* 글별로 묶는다(처음 나온 순서 유지) */
            list.groupBy { it.question.postSlug }.forEach { (slug, group) ->
                item(key = "head-$slug") {
                    Text(
                        group.first().question.postTitle,
                        style = MaterialTheme.typography.titleMedium,
                        modifier = Modifier.fillMaxWidth().clickable { onOpenSet(slug) }.padding(start = 20.dp, end = 20.dp, top = 16.dp, bottom = 4.dp),
                    )
                }
                items(group, key = { it.question.uid }) { WrongRow(it, onRemove = { vm.remove(it) }) }
            }
        }
    }
}

/* 오답 한 줄: 문제, 내 답, 정답, 틀린 횟수 */
@Composable
private fun WrongRow(item: WrongItem, onRemove: () -> Unit) {
    val d = item.question.draft
    Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        QuestionHead(item.question)
        val mine = item.lastAnswer?.let { a ->
            if (d.type == "choice") a.toIntOrNull()?.let { "${CIRCLED.getOrElse(it) { "${it + 1}." }} ${d.choices?.getOrNull(it).orEmpty()}" } ?: a else a
        }
        Text("내 답: ${mine ?: "—"}", color = TechLabTokens.danger, style = MaterialTheme.typography.bodySmall)
        when (d.type) {
            "choice" -> d.answerIndex?.let { Text("정답: ${CIRCLED.getOrElse(it) { "${it + 1}." }} ${d.choices?.getOrNull(it).orEmpty()}", color = TechLabTokens.ok, style = MaterialTheme.typography.bodySmall) }
            "short" -> Text("정답: ${d.acceptedAnswers.orEmpty().joinToString(", ")}", color = TechLabTokens.ok, style = MaterialTheme.typography.bodySmall)
            else -> {
                Text("모범 답안", color = TechLabTokens.ok, style = MaterialTheme.typography.bodySmall)
                Md(d.modelAnswer.orEmpty())
            }
        }
        Text("틀린 횟수 ${item.wrongCount}", color = TechLabTokens.ink2, style = MaterialTheme.typography.bodySmall)
        TextButton(onClick = onRemove) { Text("오답 노트에서 빼기") }
    }
    HorizontalDivider(color = TechLabTokens.lineSoft)
}
