package com.seulgae.techlab.app.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.seulgae.techlab.app.post.Post
import com.seulgae.techlab.app.ui.theme.TechLabTokens
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

private val DATE = DateTimeFormatter.ofPattern("yyyy.MM.dd")

/** 웹과 같은 날짜 표기(2026.12.15). */
fun formatDate(instant: Instant): String = DATE.format(instant.atZone(ZoneId.systemDefault()))

/**
 * 글 목록 한 줄(웹 PostRow 와 같은 구성: 제목, 카테고리 · 날짜).
 *
 * @author 길태형
 * @version 1.0, 로컬 글 화면
 */
@Composable
fun PostRow(post: Post, onClick: () -> Unit) {
    Column(
        Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 20.dp, vertical = 14.dp),
    ) {
        Text(post.title, style = MaterialTheme.typography.titleMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
        Row(Modifier.padding(top = 4.dp)) {
            post.categoryLabel?.let {
                Text(it, style = MaterialTheme.typography.bodySmall, color = TechLabTokens.ink2)
                Spacer(Modifier.width(8.dp))
            }
            Text(formatDate(post.createdAt), style = MaterialTheme.typography.bodySmall, color = TechLabTokens.ink2)
        }
    }
    HorizontalDivider(color = TechLabTokens.lineSoft)
}
