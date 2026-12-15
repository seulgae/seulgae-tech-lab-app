package com.seulgae.techlab.app.note

/**
 * 필기 점 하나: 기준점에서의 거리(x, y, refWidth 기준 단위)와 필압(0~1).
 * 서버 strokes JSON 의 `[x, y, 필압]` 과 같다.
 *
 * @author 길태형
 * @version 1.0, 손글씨 필기
 */
data class NotePoint(val x: Double, val y: Double, val p: Double)

/** 필기 도구(서버 tool 값과 같은 code). 지우개는 저장하지 않는다. */
enum class NoteTool(val code: String, val label: String, val short: String) {
    PEN("pen", "펜", "펜"),
    HIGHLIGHTER("highlighter", "형광펜", "형광"),
    ERASER("eraser", "지우개", "지움"),
    ;

    companion object {
        fun fromCode(code: String): NoteTool = entries.firstOrNull { it.code == code } ?: PEN
    }
}

/**
 * 획 묶음 하나(= 서버 tb_lab_note 한 행). key 는 폰에서 만든 uid 다.
 *
 * @author 길태형
 * @version 1.0, 손글씨 필기
 */
data class NoteGroup(
    val key: String,
    val blockIndex: Int,
    val blockHash: String,
    val anchorX: Double,
    val anchorY: Double,
    val refWidth: Double,
    val tool: NoteTool,
    val color: String,
    val width: Double,
    val strokes: List<List<NotePoint>>,
    val resolved: Boolean,
)
