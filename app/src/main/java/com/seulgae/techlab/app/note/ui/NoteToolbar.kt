package com.seulgae.techlab.app.note.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.core.graphics.toColorInt
import androidx.compose.ui.unit.sp
import com.seulgae.techlab.app.note.NOTE_COLORS
import com.seulgae.techlab.app.note.NOTE_WIDTHS
import com.seulgae.techlab.app.note.NoteTool
import com.seulgae.techlab.app.note.PenSettings
import com.seulgae.techlab.app.note.switchTool
import com.seulgae.techlab.app.ui.theme.TechLabTokens

/**
 * 필기 도구 막대(화면 아래 고정). 펜·형광펜·지우개, 색, 굵기, 되돌리기·다시 실행, 손가락으로도 쓰기, 필기 끝.
 * 웹은 끌어 옮기는 동그라미지만 폰은 좁아 아래에 붙인다(도구·색·굵기 값은 웹과 같다).
 *
 * @author 길태형
 * @version 1.0, 손글씨 필기
 */
@Composable
fun NoteToolbar(
    pen: PenSettings,
    canUndo: Boolean,
    canRedo: Boolean,
    onPen: (PenSettings) -> Unit,
    onUndo: () -> Unit,
    onRedo: () -> Unit,
    onDone: () -> Unit,
) {
    val ink = if (pen.tool == NoteTool.HIGHLIGHTER) NoteTool.HIGHLIGHTER else NoteTool.PEN
    Column(
        Modifier
            .fillMaxWidth()
            .background(TechLabTokens.paper2)
            .navigationBarsPadding()
            .padding(horizontal = 12.dp, vertical = 6.dp),
    ) {
        HorizontalDivider(color = TechLabTokens.line)
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            NoteTool.entries.forEach { t ->
                FilterChip(selected = pen.tool == t, onClick = { onPen(switchTool(pen, t)) }, label = { Text(t.label) })
            }
            Spacer(Modifier.weight(1f))
            TextButton(onClick = onUndo, enabled = canUndo, modifier = Modifier.semantics { contentDescription = "되돌리기" }) { Text("↶", fontSize = 20.sp) }
            TextButton(onClick = onRedo, enabled = canRedo, modifier = Modifier.semantics { contentDescription = "다시 실행" }) { Text("↷", fontSize = 20.sp) }
        }
        if (pen.tool != NoteTool.ERASER) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                NOTE_COLORS.getValue(ink).forEach { c ->
                    val selected = pen.color == c.value
                    Box(
                        Modifier
                            .size(28.dp)
                            .border(if (selected) 2.dp else 1.dp, if (selected) TechLabTokens.accent else TechLabTokens.line, CircleShape)
                            .padding(4.dp)
                            .background(Color(c.value.toColorInt()), CircleShape)
                            .semantics {
                                contentDescription = "색 ${c.label}"
                                this.selected = selected
                            }
                            .clickable { onPen(pen.copy(color = c.value)) },
                    )
                }
                Spacer(Modifier.weight(1f))
                NOTE_WIDTHS.getValue(ink).forEach { w ->
                    val selected = pen.width == w.value
                    val dot = (w.value * if (ink == NoteTool.PEN) 2.0 else 0.7).coerceIn(3.0, 18.0)
                    Box(
                        Modifier
                            .size(32.dp)
                            .border(if (selected) 2.dp else 0.dp, if (selected) TechLabTokens.accent else Color.Transparent, CircleShape)
                            .semantics {
                                contentDescription = "굵기 ${w.label}"
                                this.selected = selected
                            }
                            .clickable { onPen(pen.copy(width = w.value)) },
                        contentAlignment = Alignment.Center,
                    ) { Box(Modifier.size(dot.dp).background(TechLabTokens.ink, CircleShape)) }
                }
            }
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Switch(checked = pen.allowTouch, onCheckedChange = { onPen(pen.copy(allowTouch = it)) })
            Text("손가락으로도 쓰기", style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(start = 8.dp))
            Spacer(Modifier.weight(1f))
            Button(
                onClick = onDone,
                colors = ButtonDefaults.buttonColors(containerColor = TechLabTokens.accent, contentColor = TechLabTokens.accentInk),
            ) { Text("필기 끝") }
        }
    }
}
