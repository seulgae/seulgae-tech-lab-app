package com.seulgae.techlab.app.study.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.seulgae.techlab.app.TechLabApp
import com.seulgae.techlab.app.study.DIFFICULTY_LABEL
import com.seulgae.techlab.app.study.TYPE_LABEL
import com.seulgae.techlab.app.ui.theme.TechLabTokens

/**
 * 문제 만들기 화면. ① 조건 → 프롬프트 복사, ② AI 답변 붙여 넣기 → 읽기, ③ 미리보기에서 골라 저장.
 *
 * @author 길태형
 * @version 1.0, 학습실
 */
@Composable
fun QuestionGeneratorScreen(slug: String, onBack: () -> Unit, onOpenSet: (String) -> Unit) {
    val context = LocalContext.current
    val container = (context.applicationContext as TechLabApp).container
    val vm: QuestionGeneratorViewModel = viewModel(key = "gen-$slug", factory = QuestionGeneratorViewModel.factory(container, slug))
    val s by vm.state.collectAsStateWithLifecycle()
    var copied by remember { mutableStateOf<String?>(null) }
    var confirmLeave by remember { mutableStateOf(false) }
    /* 붙여 넣은 답변이나 미리보기가 남아 있으면 나가기 전에 묻는다 */
    val dirty = s.answer.isNotBlank() || s.items.isNotEmpty()
    val tryLeave = { if (dirty) confirmLeave = true else onBack() }
    BackHandler(enabled = dirty) { confirmLeave = true }

    Scaffold(containerColor = TechLabTokens.paper, topBar = { StudyTopBar("문제 만들기 · ${s.post?.title.orEmpty()}", tryLeave) }) { padding ->
        Column(
            Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            if (s.post == null) {
                Text("글을 불러오는 중…", color = TechLabTokens.ink2)
                return@Column
            }
            /* ① 조건과 프롬프트 복사 */
            Text("① 조건", fontWeight = FontWeight.Bold)
            Text("문제 수", style = MaterialTheme.typography.labelMedium, color = TechLabTokens.ink2)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                QUESTION_COUNTS.forEach { n -> FilterChip(selected = s.count == n, onClick = { vm.setCount(n) }, label = { Text("$n") }) }
            }
            Text("유형", style = MaterialTheme.typography.labelMedium, color = TechLabTokens.ink2)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TYPE_LABEL.forEach { (k, v) -> FilterChip(selected = k in s.types, onClick = { vm.toggleType(k) }, label = { Text(v) }) }
            }
            Text("난이도", style = MaterialTheme.typography.labelMedium, color = TechLabTokens.ink2)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                DIFFICULTY_LABEL.forEach { (k, v) -> FilterChip(selected = s.difficulty == k, onClick = { vm.setDifficulty(k) }, label = { Text(v) }) }
            }
            Button(onClick = {
                copied = if (copyText(context, vm.prompt())) "복사했습니다. ChatGPT·Claude 에 붙여 넣으세요." else "복사하지 못했습니다."
            }, enabled = s.types.isNotEmpty()) { Text("프롬프트 복사") }
            copied?.let { Text(it, color = TechLabTokens.ink2, style = MaterialTheme.typography.bodySmall) }

            /* ② AI 답변 붙여 넣기 */
            Text("② AI 답변 붙여 넣기", fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 8.dp))
            OutlinedTextField(
                value = s.answer,
                onValueChange = vm::setAnswer,
                placeholder = { Text("AI 가 준 답변을 그대로 붙여 넣으세요") },
                minLines = 6,
                maxLines = 12,
                modifier = Modifier.fillMaxWidth(),
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = { pasteText(context)?.let(vm::setAnswer) }) { Text("붙여넣기") }
                Button(onClick = vm::read, enabled = s.answer.isNotBlank()) { Text("문제 읽기") }
            }
            s.parseError?.let { Text(it, color = TechLabTokens.danger) }

            /* ③ 미리보기와 저장 */
            if (s.items.isNotEmpty()) {
                val errorCount = s.items.size - s.okCount
                Text(
                    "③ 미리보기 (${s.items.size}개 중 ${s.okCount}개 정상${if (errorCount > 0) ", ${errorCount}개 오류" else ""})",
                    fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 8.dp),
                )
                s.items.forEachIndexed { i, it ->
                    val hasError = it.errors.isNotEmpty()
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .border(1.dp, if (hasError) TechLabTokens.danger else TechLabTokens.line, RoundedCornerShape(TechLabTokens.radius))
                            .padding(8.dp),
                        verticalAlignment = Alignment.Top,
                    ) {
                        Checkbox(checked = it.selected, onCheckedChange = { _ -> vm.toggle(i) }, enabled = !hasError)
                        Column(Modifier.weight(1f).padding(top = 12.dp)) {
                            it.value?.let { v -> Text(tagOf(v.type, v.difficulty), style = MaterialTheme.typography.labelMedium, color = TechLabTokens.ink2) }
                            Text(it.value?.question?.ifBlank { null } ?: "(문제 없음)")
                            it.value?.let { v ->
                                Text(
                                    if (v.sourceBlockIndex == null) "근거 못 찾음" else "근거 찾음",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = if (v.sourceBlockIndex == null) TechLabTokens.ink2 else TechLabTokens.ok,
                                )
                            }
                            it.errors.forEach { e -> Text(e, color = TechLabTokens.danger, style = MaterialTheme.typography.bodySmall) }
                        }
                    }
                }
                Button(onClick = vm::save, enabled = !s.saving && s.chosen.isNotEmpty()) { Text("선택한 ${s.chosen.size}개 저장") }
                s.saveError?.let { Text(it, color = TechLabTokens.danger) }
            }
            s.savedCount?.let { n ->
                Text("${n}문제를 저장했습니다", color = TechLabTokens.ok)
                TextButton(onClick = { onOpenSet(slug) }) { Text("학습실 문제집에서 보기") }
            }
        }
    }

    if (confirmLeave) {
        AlertDialog(
            onDismissRequest = { confirmLeave = false },
            title = { Text("나갈까요?") },
            text = { Text("붙여 넣은 답변과 미리보기가 사라집니다.") },
            confirmButton = {
                TextButton(onClick = {
                    confirmLeave = false
                    onBack()
                }) { Text("나가기") }
            },
            dismissButton = { TextButton(onClick = { confirmLeave = false }) { Text("취소") } },
        )
    }
}
