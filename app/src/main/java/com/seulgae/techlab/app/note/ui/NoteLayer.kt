package com.seulgae.techlab.app.note.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.PointerInputChange
import androidx.compose.ui.input.pointer.PointerType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.core.graphics.toColorInt
import com.seulgae.techlab.app.markdown.ui.BlockRegistry
import com.seulgae.techlab.app.note.BlockRect
import com.seulgae.techlab.app.note.NoteGroup
import com.seulgae.techlab.app.note.NoteLayout
import com.seulgae.techlab.app.note.NotePoint
import com.seulgae.techlab.app.note.NoteTool
import com.seulgae.techlab.app.note.PenSettings
import com.seulgae.techlab.app.note.ShiftFound
import com.seulgae.techlab.app.note.StrokeHit
import com.seulgae.techlab.app.note.appendPoint
import com.seulgae.techlab.app.note.boundsOf
import com.seulgae.techlab.app.note.estimateShift
import com.seulgae.techlab.app.note.findBlockAt
import com.seulgae.techlab.app.note.hitStroke
import com.seulgae.techlab.app.note.layoutNote
import com.seulgae.techlab.app.note.normalizePressure
import com.seulgae.techlab.app.note.resolveBlock
import com.seulgae.techlab.app.note.toAnchor
import com.seulgae.techlab.app.note.toLocal
import com.seulgae.techlab.app.note.toScreen
import com.seulgae.techlab.app.ui.theme.TechLabTokens
import kotlin.math.roundToInt

/** 같은 블록에 이 시간(ms) 안에 이어 쓴 획은 한 묶음으로 저장한다(웹과 같음). */
const val GROUP_GAP_MS = 3000L

/** 지우개가 닿는 거리(dp, 웹 px 와 같은 값). */
private const val ERASER_RADIUS = 12.0

/* 어두운 화면에서 검정 펜은 밝게(저장 색은 그대로, 웹 다크 테마와 같음) */
private fun inkColor(hex: String): Color =
    if (hex == "#1f2328") Color(0xFFE8E8E8) else Color(hex.toColorInt())

/** 화면에 놓인 묶음. */
private data class Placed(val group: NoteGroup, val layout: NoteLayout)

/* 이어 쓰기 판단용 마지막 묶음 */
private data class LastGroup(val key: String, val blockIndex: Int, val pen: PenSettings, val at: Long)

/**
 * 본문 위 필기 층(웹 NoteSurface). 본문 상자(surface)와 같은 크기로 위에 겹쳐 놓는다.
 * - 읽기: 필기만 그리고, 누름은 아래 본문으로 간다.
 * - 쓰기: 펜·펜 지우개 끝은 언제나, 손가락은 "손가락으로도 쓰기"를 켠 때만 쓴다. 나머지 터치는 평소처럼 스크롤한다.
 * 글이 바뀌어 블록 글자가 달라진 필기는 흐리게 그리고 "위치 확인 필요" 표시를 붙인다.
 *
 * @author 길태형
 * @version 1.0, 손글씨 필기
 */
@Composable
fun NoteLayer(
    registry: BlockRegistry,
    vm: NoteViewModel,
    groups: List<NoteGroup>,
    pen: PenSettings,
    drawing: Boolean,
    visible: Boolean,
    showResolved: Boolean,
    modifier: Modifier = Modifier,
) {
    val density = LocalDensity.current.density
    val version = registry.version
    val blocks = remember(version, density) { registry.rects(density) }
    val placed = remember(groups, blocks, visible, showResolved) { place(groups, blocks, visible, showResolved) }
    val live = remember { mutableStateListOf<NotePoint>() }
    val lastGroup = remember { arrayOfNulls<LastGroup>(1) }
    val current by rememberUpdatedState(Triple(groups, blocks, placed))
    val currentPen by rememberUpdatedState(pen)

    val input = if (!drawing) Modifier else Modifier.pointerInput(Unit) {
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false)
            val type = down.type
            val p = currentPen
            val allowed = type == PointerType.Stylus || type == PointerType.Eraser || type == PointerType.Mouse ||
                (type == PointerType.Touch && p.allowTouch)
            if (!allowed) return@awaitEachGesture // 손가락·손바닥은 스크롤
            down.consume()
            val erasing = p.tool == NoteTool.ERASER || type == PointerType.Eraser
            fun point(c: PointerInputChange, x: Float = c.position.x, y: Float = c.position.y) =
                NotePoint(x / density.toDouble(), y / density.toDouble(), normalizePressure(type == PointerType.Stylus, c.pressure.toDouble()))

            fun eraseAt(pt: NotePoint, merge: Boolean): Boolean {
                val hits = ArrayList<StrokeHit>()
                for ((group, layout) in current.third) {
                    val reach = ERASER_RADIUS + group.width * layout.scale / 2
                    group.strokes.forEachIndexed { i, stroke ->
                        if (hitStroke(toScreen(layout, stroke), pt.x, pt.y, reach)) hits.add(StrokeHit(group.key, i))
                    }
                }
                if (hits.isNotEmpty()) vm.erase(hits, merge)
                return hits.isNotEmpty()
            }

            var erased = false
            live.clear()
            if (erasing) erased = eraseAt(point(down), merge = false) else live.add(point(down))
            while (true) {
                val event = awaitPointerEvent()
                val change = event.changes.firstOrNull { it.id == down.id } ?: break
                /* 사이사이 받은 점(historical)까지 모아 획을 매끄럽게 */
                val samples = change.historical.map { point(change, it.position.x, it.position.y) } + point(change)
                if (erasing) {
                    for (s in samples) if (eraseAt(s, erased)) erased = true
                } else {
                    val pts = ArrayList(live)
                    var changed = false
                    for (s in samples) changed = appendPoint(pts, s) || changed
                    if (changed) {
                        live.clear()
                        live.addAll(pts)
                    }
                }
                /* 쓰는 동안에는 손바닥 등 다른 터치로도 스크롤되지 않게 모두 소비(웹 touchmove preventDefault 와 같음) */
                event.changes.forEach { it.consume() }
                if (!change.pressed) break
            }
            if (!erasing && live.isNotEmpty()) {
                finishStroke(ArrayList(live), current.second, current.first, currentPen, lastGroup, vm)
            }
            live.clear()
        }
    }

    Box(modifier.then(input)) {
        Canvas(Modifier.fillMaxSize()) {
            for ((group, layout) in placed) drawGroup(group, layout, density)
            if (drawing && live.isNotEmpty() && pen.tool != NoteTool.ERASER) {
                val livePoints = live.toList()
                if (pen.tool == NoteTool.HIGHLIGHTER) drawHighlight(livePoints, pen.width, inkColor(pen.color), 1f, density)
                else drawPen(livePoints, pen.width, inkColor(pen.color), 1f, density)
            }
        }
        /* 글이 바뀌어 위치를 확인해야 하는 필기 표시 */
        for ((group, layout) in placed) {
            if (!layout.stale) continue
            val box = boundsOf(group.strokes.flatMap { toScreen(layout, it) })
            if (box[0].isInfinite()) continue
            StaleMarker(
                x = box[0].coerceAtLeast(0.0),
                y = (box[1] - 30).coerceAtLeast(0.0),
                density = density,
                onRepin = { vm.repin(group.key, layout.block.index, layout.block.hash) },
                onDelete = { vm.removeGroup(group.key) },
            )
        }
    }
}

/* 보일 묶음의 배치(제자리를 찾은 필기로 바뀐 블록의 순번 밀림을 가늠) */
private fun place(groups: List<NoteGroup>, blocks: List<BlockRect>, visible: Boolean, showResolved: Boolean): List<Placed> {
    if (!visible || blocks.isEmpty()) return emptyList()
    val found = groups.mapNotNull { g ->
        resolveBlock(g.blockIndex, g.blockHash, blocks)?.takeIf { !it.stale }?.let { ShiftFound(g.blockIndex, it.block.index) }
    }
    return groups.filter { showResolved || !it.resolved }.mapNotNull { g ->
        layoutNote(g, blocks, estimateShift(g.blockIndex, found))?.let { Placed(g, it) }
    }
}

/* 획 하나를 마친다: 같은 블록·같은 도구로 3초 안이면 이어 붙이고, 아니면 새 묶음 */
private fun finishStroke(
    points: List<NotePoint>,
    blocks: List<BlockRect>,
    groups: List<NoteGroup>,
    pen: PenSettings,
    last: Array<LastGroup?>,
    vm: NoteViewModel,
) {
    val first = points.first()
    val block = findBlockAt(blocks, first.x, first.y) ?: return
    val now = System.currentTimeMillis()
    val prev = last[0]
    val continuing = prev?.takeIf { it.blockIndex == block.index && it.pen.tool == pen.tool && it.pen.color == pen.color && it.pen.width == pen.width && now - it.at < GROUP_GAP_MS }
        ?.let { p -> groups.firstOrNull { it.key == p.key } }
    if (continuing != null) {
        val layout = layoutNote(continuing, blocks) ?: return
        val stroke = points.map { val (x, y) = toLocal(layout, it.x, it.y); NotePoint(x, y, it.p) }
        vm.addStroke(continuing.key, null, stroke)
        last[0] = prev.copy(at = now)
        return
    }
    val key = vm.newKey()
    val anchor = toAnchor(block, first.x, first.y)
    val group = NoteGroup(
        key = key, blockIndex = anchor.blockIndex, blockHash = anchor.blockHash, anchorX = anchor.anchorX, anchorY = anchor.anchorY,
        refWidth = anchor.refWidth, tool = pen.tool, color = pen.color, width = pen.width, strokes = emptyList(), resolved = false,
    )
    vm.addStroke(null, group, points.map { NotePoint(it.x - first.x, it.y - first.y, it.p) })
    last[0] = LastGroup(key, block.index, pen, now)
}

private fun DrawScope.drawGroup(group: NoteGroup, layout: NoteLayout, density: Float) {
    val alpha = when {
        layout.stale -> 0.3f
        group.resolved -> 0.45f
        else -> 1f
    }
    val width = group.width * layout.scale
    val color = inkColor(group.color)
    for (stroke in group.strokes) {
        val pts = toScreen(layout, stroke)
        if (group.tool == NoteTool.HIGHLIGHTER) drawHighlight(pts, width, color, alpha, density) else drawPen(pts, width, color, alpha, density)
    }
}

/* 펜: 필압으로 굵기가 바뀐다(굵기 = 기본 × (0.3 + 1.4 × 필압), 웹 outlinePath 와 같은 비율) */
private fun DrawScope.drawPen(points: List<NotePoint>, width: Double, color: Color, alpha: Float, density: Float) {
    fun w(p: Double) = (width * (0.3 + 1.4 * p) * density).toFloat()
    fun o(p: NotePoint) = Offset((p.x * density).toFloat(), (p.y * density).toFloat())
    if (points.size == 1) {
        drawCircle(color, w(points[0].p) / 2, o(points[0]), alpha)
        return
    }
    for (i in 1 until points.size) {
        val a = points[i - 1]
        val b = points[i]
        drawLine(color, o(a), o(b), strokeWidth = w((a.p + b.p) / 2), cap = StrokeCap.Round, alpha = alpha)
    }
}

/* 형광펜: 일정한 굵기의 반투명 선(중간점을 잇는 곡선, 어두운 화면이라 screen 섞기) */
private fun DrawScope.drawHighlight(points: List<NotePoint>, width: Double, color: Color, alpha: Float, density: Float) {
    if (points.isEmpty()) return
    fun x(p: NotePoint) = (p.x * density).toFloat()
    fun y(p: NotePoint) = (p.y * density).toFloat()
    val path = Path().apply {
        moveTo(x(points[0]), y(points[0]))
        if (points.size == 1) lineTo(x(points[0]) + 0.1f, y(points[0]))
        for (i in 1 until points.size - 1) {
            val a = points[i]
            val b = points[i + 1]
            quadraticTo(x(a), y(a), (x(a) + x(b)) / 2, (y(a) + y(b)) / 2)
        }
        if (points.size > 1) lineTo(x(points.last()), y(points.last()))
    }
    drawPath(
        path,
        color,
        alpha = 0.55f * alpha,
        style = Stroke(width = (width * density).toFloat(), cap = StrokeCap.Round, join = StrokeJoin.Round),
        blendMode = BlendMode.Screen,
    )
}

@Composable
private fun StaleMarker(x: Double, y: Double, density: Float, onRepin: () -> Unit, onDelete: () -> Unit) {
    var open by remember { mutableStateOf(false) }
    Box(Modifier.offset { IntOffset((x * density).roundToInt(), (y * density).roundToInt()) }) {
        Text(
            "글이 바뀌어 위치 확인 필요",
            style = MaterialTheme.typography.labelSmall,
            color = Color(0xFFD29922),
            modifier = Modifier
                .background(TechLabTokens.paper2, RoundedCornerShape(12.dp))
                .border(1.dp, Color(0xFFD29922), RoundedCornerShape(12.dp))
                .clickable { open = true }
                .padding(horizontal = 10.dp, vertical = 4.dp),
        )
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            DropdownMenuItem(text = { Text("여기에 다시 고정") }, onClick = {
                open = false
                onRepin()
            })
            DropdownMenuItem(text = { Text("필기 삭제", color = TechLabTokens.danger) }, onClick = {
                open = false
                onDelete()
            })
        }
    }
}
