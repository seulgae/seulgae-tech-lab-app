package com.seulgae.techlab.app.note

import kotlinx.serialization.Serializable

/** 고를 수 있는 색·굵기 하나. */
data class NoteChoice<T>(val value: T, val label: String)

/** 도구별 색(웹 NoteToolbar 와 같은 값). */
val NOTE_COLORS: Map<NoteTool, List<NoteChoice<String>>> = mapOf(
    NoteTool.PEN to listOf(
        NoteChoice("#1f2328", "검정"), NoteChoice("#e5484d", "빨강"), NoteChoice("#0b6bcb", "파랑"), NoteChoice("#2f9e44", "초록"),
    ),
    NoteTool.HIGHLIGHTER to listOf(
        NoteChoice("#ffd400", "노랑"), NoteChoice("#7ee787", "연두"), NoteChoice("#ff9bd2", "분홍"), NoteChoice("#74c0fc", "하늘"),
    ),
)

/** 도구별 굵기(웹과 같은 값). */
val NOTE_WIDTHS: Map<NoteTool, List<NoteChoice<Double>>> = mapOf(
    NoteTool.PEN to listOf(NoteChoice(1.5, "가늘게"), NoteChoice(2.5, "보통"), NoteChoice(4.0, "굵게")),
    NoteTool.HIGHLIGHTER to listOf(NoteChoice(10.0, "가늘게"), NoteChoice(16.0, "보통"), NoteChoice(24.0, "굵게")),
)

/**
 * 쓰기 도구 설정. 다음에 열어도 이어 쓰도록 기기에 남긴다(필기 내용이 아니라 도구 설정만).
 *
 * @author 길태형
 * @version 1.0, 손글씨 필기
 */
@Serializable
data class PenSettings(val toolCode: String, val color: String, val width: Double, val allowTouch: Boolean) {
    val tool: NoteTool get() = NoteTool.fromCode(toolCode)

    companion object {
        val DEFAULT = PenSettings(NoteTool.PEN.code, "#e5484d", 2.5, allowTouch = false)
    }
}

/** 도구를 바꿀 때 그 도구의 색·굵기 목록에 맞춘다(지우개는 색·굵기를 그대로 둔다). */
fun switchTool(pen: PenSettings, tool: NoteTool): PenSettings {
    if (tool == NoteTool.ERASER || tool == pen.tool) return pen.copy(toolCode = tool.code)
    val colors = NOTE_COLORS.getValue(tool)
    val widths = NOTE_WIDTHS.getValue(tool)
    return pen.copy(
        toolCode = tool.code,
        color = if (colors.any { it.value == pen.color }) pen.color else colors[0].value,
        width = widths[1].value,
    )
}
