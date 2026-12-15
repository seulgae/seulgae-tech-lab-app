package com.seulgae.techlab.app.study.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.seulgae.techlab.app.TechLabApp
import com.seulgae.techlab.app.study.AttemptResult
import com.seulgae.techlab.app.study.buildGradingPrompt
import com.seulgae.techlab.app.study.data.SolveMode
import com.seulgae.techlab.app.study.data.StudyQuestion
import com.seulgae.techlab.app.ui.theme.TechLabTokens

private val VERDICT = mapOf(
    AttemptResult.CORRECT to "맞았습니다",
    AttemptResult.PARTIAL to "일부 맞았습니다",
    AttemptResult.WRONG to "틀렸습니다",
)

private fun resultColor(r: AttemptResult): Color = when (r) {
    AttemptResult.CORRECT -> TechLabTokens.ok
    AttemptResult.PARTIAL -> Color(0xFFFFB74D)
    AttemptResult.WRONG -> TechLabTokens.danger
}

/**
 * 문제 풀이 화면. 객관식·단답형은 바로 채점, 서술형은 채점 프롬프트 복사 뒤 직접 ○△×. 다음·그만 풀기 때 기록한다.
 *
 * @author 길태형
 * @version 1.0, 학습실
 */
@Composable
fun SolveScreen(
    mode: SolveMode,
    postUid: String?,
    categoryUid: String?,
    onLeave: () -> Unit,
    onOpenPost: (String) -> Unit,
) {
    val container = (LocalContext.current.applicationContext as TechLabApp).container
    val vm: SolveViewModel = viewModel(key = "solve-${mode.code}-$postUid-$categoryUid", factory = SolveViewModel.factory(container, mode, postUid, categoryUid))
    val s by vm.state.collectAsStateWithLifecycle()
    val leave = { vm.stop(onLeave) }
    BackHandler(enabled = s.phase == SolvePhase.SOLVING) { leave() }

    val title = if (s.phase == SolvePhase.SOLVING) "${mode.label} · ${s.index + 1} / ${s.questions.size}" else mode.label
    Scaffold(
        containerColor = TechLabTokens.paper,
        topBar = {
            StudyTopBar(title, onBack = if (s.phase == SolvePhase.SOLVING) leave else onLeave) {
                if (s.phase == SolvePhase.SOLVING) TextButton(onClick = leave, enabled = !s.recording) { Text("그만 풀기") }
            }
        },
    ) { padding ->
        Column(
            Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            when (s.phase) {
                SolvePhase.LOADING -> Text("문제를 불러오는 중…", color = TechLabTokens.ink2)
                SolvePhase.ERROR -> Text(s.error.orEmpty(), color = TechLabTokens.danger)
                SolvePhase.EMPTY -> {
                    Text("풀 문제가 없습니다", color = TechLabTokens.ink2)
                    OutlinedButton(onClick = onLeave) { Text("학습실로") }
                }
                SolvePhase.DONE -> DoneView(s, canLoadMore = vm.canLoadMore, onRetry = vm::retryMissed, onMore = vm::loadMore, onLeave = onLeave)
                SolvePhase.SOLVING -> s.current?.let { q -> SolveCard(q, s, vm, onOpenPost) }
            }
        }
    }
}

/* 다 푼 뒤 결과 */
@Composable
private fun DoneView(s: SolveState, canLoadMore: Boolean, onRetry: () -> Unit, onMore: () -> Unit, onLeave: () -> Unit) {
    val count = { r: AttemptResult -> s.results.count { it.result == r } }
    val missed = s.results.filter { it.result != AttemptResult.CORRECT }
    Text("다 풀었습니다", style = MaterialTheme.typography.headlineSmall)
    Text("맞음 ${count(AttemptResult.CORRECT)} · 일부 ${count(AttemptResult.PARTIAL)} · 틀림 ${count(AttemptResult.WRONG)}")
    missed.forEach { Text("${it.result.mark} ${it.question.draft.question}", color = TechLabTokens.ink2, maxLines = 2) }
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        if (missed.isNotEmpty()) Button(onClick = onRetry) { Text("틀린 것만 다시") }
        if (canLoadMore) OutlinedButton(onClick = onMore) { Text("더 풀기") }
        OutlinedButton(onClick = onLeave) { Text("학습실로") }
    }
}

/* 문제 한 장: 답 입력 → (서술형 채점) → 결과·해설·근거 */
@Composable
private fun SolveCard(q: StudyQuestion, s: SolveState, vm: SolveViewModel, onOpenPost: (String) -> Unit) {
    val context = LocalContext.current
    var copied by remember(q.uid, s.index) { mutableStateOf<String?>(null) }
    val outcome = s.outcome
    val submitted = outcome != null
    val d = q.draft

    if (q.stale) Text("출처 글이 바뀌었습니다 — 문제가 지금 글과 맞는지 확인하세요", color = Color(0xFFFFB74D), style = MaterialTheme.typography.bodySmall)
    Text("${tagOf(d.type, d.difficulty)} ${q.postTitle}", style = MaterialTheme.typography.labelMedium, color = TechLabTokens.ink2)
    Md(d.question)

    /* 답 입력 */
    if (d.type == "choice") {
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            d.choices.orEmpty().forEachIndexed { i, c ->
                val border = when {
                    submitted && i == d.answerIndex -> TechLabTokens.ok
                    submitted && i == s.choice -> TechLabTokens.danger
                    !submitted && i == s.choice -> TechLabTokens.accent
                    else -> TechLabTokens.line
                }
                Text(
                    "${CIRCLED.getOrElse(i) { "${i + 1}." }} $c",
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(1.dp, border, RoundedCornerShape(TechLabTokens.radius))
                        .background(if (i == s.choice) TechLabTokens.accentSoft else Color.Transparent, RoundedCornerShape(TechLabTokens.radius))
                        .selectable(selected = s.choice == i, enabled = !submitted, role = Role.RadioButton) { vm.choose(i) }
                        .padding(12.dp),
                )
            }
        }
    } else {
        OutlinedTextField(
            value = if (submitted) outcome.answer else s.text,
            onValueChange = vm::type,
            readOnly = submitted,
            label = { Text("내 답") },
            singleLine = d.type == "short",
            minLines = if (d.type == "essay") 6 else 1,
            modifier = Modifier.fillMaxWidth(),
        )
    }
    if (!submitted) {
        Button(onClick = vm::submit, enabled = s.canSubmit) { Text("제출") }
        return
    }

    /* 서술형: 채점 프롬프트, 모범 답안, ○△× 고르기 */
    if (d.type == "essay") {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = {
                val ok = copyText(context, buildGradingPrompt(d.question, d.rubric, d.modelAnswer, outcome.answer))
                copied = if (ok) "복사했습니다" else "복사하지 못했습니다"
            }) { Text("채점 프롬프트 복사") }
        }
        copied?.let { Text(it, color = TechLabTokens.ink2, style = MaterialTheme.typography.bodySmall) }
        Text("모범 답안", fontWeight = FontWeight.Bold)
        Md(d.modelAnswer.orEmpty())
        Text("채점 기준", fontWeight = FontWeight.Bold)
        d.rubric.orEmpty().forEach { Text("• $it") }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            AttemptResult.entries.forEach { r ->
                if (outcome.result == r) {
                    Button(onClick = { vm.grade(r) }) { Text(r.label) }
                } else {
                    OutlinedButton(onClick = { vm.grade(r) }) { Text(r.label) }
                }
            }
        }
    }

    /* 결과와 해설 */
    val result = outcome.result ?: return
    HorizontalDivider(color = TechLabTokens.line)
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(VERDICT.getValue(result), color = resultColor(result), fontWeight = FontWeight.Bold)
        if (d.type == "choice" && result != AttemptResult.CORRECT) d.answerIndex?.let { Text("정답 ${CIRCLED.getOrElse(it) { "${it + 1}" }}") }
    }
    if (d.type == "short") {
        Text("인정 답: ${d.acceptedAnswers.orEmpty().joinToString(", ")}", color = TechLabTokens.ink2)
        if (outcome.overridden) {
            Text("맞음으로 처리함", color = TechLabTokens.ink2, style = MaterialTheme.typography.bodySmall)
        } else if (result == AttemptResult.WRONG) {
            TextButton(onClick = vm::override) { Text("내 답도 맞음으로 처리") }
        }
    }
    Md(d.explanation)
    if (d.type == "choice" && d.choiceExplanations != null) {
        Text("보기별 해설", fontWeight = FontWeight.Bold)
        d.choiceExplanations.forEachIndexed { i, e -> Text("${CIRCLED.getOrElse(i) { "${i + 1}." }} $e", color = TechLabTokens.ink2) }
    }
    d.sourceQuote?.let { quote ->
        Text("근거: “$quote”", color = TechLabTokens.ink2, style = MaterialTheme.typography.bodySmall)
        TextButton(onClick = { onOpenPost(q.postSlug) }) { Text("글에서 보기") }
    }
    Button(
        onClick = vm::next,
        enabled = !s.recording,
        colors = if (s.recordFailed) ButtonDefaults.buttonColors(containerColor = TechLabTokens.danger) else ButtonDefaults.buttonColors(),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Text(
            when {
                s.recordFailed -> "기록을 저장하지 못했습니다. 다시 시도"
                s.last -> "결과 보기"
                else -> "다음"
            },
        )
    }
}
