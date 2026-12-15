package com.seulgae.techlab.app.study.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.seulgae.techlab.app.markdown.MdParser
import com.seulgae.techlab.app.markdown.ui.MarkdownView
import com.seulgae.techlab.app.study.DIFFICULTY_LABEL
import com.seulgae.techlab.app.study.TYPE_LABEL
import com.seulgae.techlab.app.study.data.StudyQuestion
import com.seulgae.techlab.app.ui.theme.TechLabTokens
import java.time.format.DateTimeFormatter

/** 보기 번호 표시 */
val CIRCLED = listOf("①", "②", "③", "④", "⑤", "⑥")

private val SHORT_DATE = DateTimeFormatter.ofPattern("MM.dd")

/** 클립보드에 글을 넣는다. 성공하면 true. */
fun copyText(context: Context, text: String): Boolean = try {
    context.getSystemService(ClipboardManager::class.java).setPrimaryClip(ClipData.newPlainText("techlab", text))
    true
} catch (_: Exception) {
    false
}

/** 클립보드의 글(없으면 null). */
fun pasteText(context: Context): String? = try {
    context.getSystemService(ClipboardManager::class.java).primaryClip?.takeIf { it.itemCount > 0 }
        ?.getItemAt(0)?.coerceToText(context)?.toString()
} catch (_: Exception) {
    null
}

/** 학습실 화면 공통 상단바(뒤로 + 제목 + 오른쪽 버튼). */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StudyTopBar(title: String, onBack: () -> Unit, actions: @Composable RowScope.() -> Unit = {}) {
    TopAppBar(
        title = { Text(title, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis) },
        navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "뒤로") } },
        actions = actions,
        colors = TopAppBarDefaults.topAppBarColors(containerColor = TechLabTokens.paper),
    )
}

/** 문제·해설처럼 짧은 마크다운(코드 블록·목록이 들어 있을 수 있음). */
@Composable
fun Md(text: String, modifier: Modifier = Modifier) {
    val doc = remember(text) { MdParser.parse(text) }
    MarkdownView(doc, registry = null, onLink = {}, modifier = modifier)
}

/** "[객관식 · 면접]" 꼬리표. */
fun tagOf(type: String, difficulty: String): String =
    "[${TYPE_LABEL[type] ?: type} · ${DIFFICULTY_LABEL[difficulty] ?: difficulty}]"

/** 문제 머리: 꼬리표와 문제. */
@Composable
fun QuestionHead(q: StudyQuestion) {
    Column {
        Text(tagOf(q.draft.type, q.draft.difficulty), style = MaterialTheme.typography.labelMedium, color = TechLabTokens.ink2)
        Md(q.draft.question, Modifier.padding(top = 4.dp))
    }
}

/** 복습 상태 한 줄: "복습 2단계 · 다음 12.18 · 최근 ○" 또는 "아직 안 풂". */
fun reviewLine(q: StudyQuestion): String {
    if (q.reviewStage == 0) return "아직 안 풂"
    return listOfNotNull(
        "복습 ${q.reviewStage}단계",
        q.nextReviewOn?.let { "다음 ${SHORT_DATE.format(it)}" },
        q.lastResult?.let { "최근 ${it.mark}" },
        "오답 노트".takeIf { q.inWrongNote },
    ).joinToString(" · ")
}
