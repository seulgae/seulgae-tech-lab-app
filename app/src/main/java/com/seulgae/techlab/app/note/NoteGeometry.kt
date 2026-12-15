package com.seulgae.techlab.app.note

import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min

/**
 * 필기 위치 계산(웹 geometry.js 이식). 블록 사각형(본문 상자 기준 dp)과 필기의 블록 상대 위치 사이를 오간다.
 * 기준점 = (블록 왼쪽 + anchorX × 폭, 블록 위 + anchorY × 높이), 획 좌표·굵기 배율 = 현재 폭 / refWidth.
 *
 * @author 길태형
 * @version 1.0, 손글씨 필기
 */
data class BlockRect(val index: Int, val hash: String, val left: Double, val top: Double, val width: Double, val height: Double)

/** 블록 안의 상대 위치. */
data class Anchor(val blockIndex: Int, val blockHash: String, val anchorX: Double, val anchorY: Double, val refWidth: Double)

/** 필기를 붙일 블록을 찾은 결과. */
data class ResolvedBlock(val block: BlockRect, val stale: Boolean, val moved: Boolean)

/** 필기의 현재 화면 배치. */
data class NoteLayout(val originX: Double, val originY: Double, val scale: Double, val stale: Boolean, val moved: Boolean, val block: BlockRect)

/** 제자리를 찾은 필기의 저장 순번(from) → 지금 순번(to). */
data class ShiftFound(val from: Int, val to: Int)

/**
 * 점이 들어가는 가장 안쪽(가장 작은) 블록. 세로로만 보고(여백 메모도 그 줄 블록에), 없으면 세로로 가장 가까운 블록.
 */
fun findBlockAt(blocks: List<BlockRect>, x: Double, y: Double): BlockRect? {
    if (blocks.isEmpty()) return null
    val inside = blocks.filter { y >= it.top && y <= it.top + it.height }
    val pool = inside.ifEmpty { blocks }
    fun distance(b: BlockRect) = if (y < b.top) b.top - y else if (y > b.top + b.height) y - b.top - b.height else 0.0
    fun horizontal(b: BlockRect) = if (x < b.left) b.left - x else if (x > b.left + b.width) x - b.left - b.width else 0.0
    val order = compareBy<BlockRect>({ distance(it) }, { if (horizontal(it) > 0) 1 else 0 }, { it.width * it.height })
    /* 같으면 앞의 것(웹 reduce 와 같게) */
    return pool.reduce { best, b -> if (order.compare(b, best) < 0) b else best }
}

/** 블록 안의 점을 블록 상대 위치로. */
fun toAnchor(block: BlockRect, x: Double, y: Double): Anchor {
    val width = max(block.width, 1.0)
    val height = max(block.height, 1.0)
    return Anchor(block.index, block.hash, (x - block.left) / width, (y - block.top) / height, width)
}

/**
 * 필기를 붙일 블록. 순번·해시가 같으면 그 블록, 아니면 같은 해시(가장 가까운 순번)로 옮기고,
 * 그래도 없으면 (순번 + shift) 자리, 원래 순번, 마지막 블록 순으로 stale 로 둔다.
 */
fun resolveBlock(blockIndex: Int, blockHash: String, blocks: List<BlockRect>, shift: Int = 0): ResolvedBlock? {
    if (blocks.isEmpty()) return null
    val atIndex = blocks.firstOrNull { it.index == blockIndex }
    if (atIndex != null && atIndex.hash == blockHash) return ResolvedBlock(atIndex, stale = false, moved = false)
    val same = blocks.filter { it.hash == blockHash }
    if (same.isNotEmpty()) {
        val nearest = same.reduce { a, b -> if (abs(b.index - blockIndex) < abs(a.index - blockIndex)) b else a }
        return ResolvedBlock(nearest, stale = false, moved = true)
    }
    val guess = blockIndex + shift
    val fallback = blocks.firstOrNull { it.index == guess } ?: atIndex ?: blocks.reduce { a, b -> if (b.index > a.index) b else a }
    return ResolvedBlock(fallback, stale = true, moved = false)
}

/** 글자가 바뀐 블록이 몇 칸 밀렸을지: 바로 앞(순번이 같거나 작은) 제자리 필기가 밀린 만큼. */
fun estimateShift(index: Int, found: List<ShiftFound>): Int {
    if (found.isEmpty()) return 0
    val before = found.filter { it.from <= index }
    val pick = if (before.isNotEmpty()) before.reduce { a, b -> if (b.from > a.from) b else a } else found.reduce { a, b -> if (b.from < a.from) b else a }
    return pick.to - pick.from
}

/** 필기의 현재 배치. */
fun layoutNote(group: NoteGroup, blocks: List<BlockRect>, shift: Int = 0): NoteLayout? {
    val found = resolveBlock(group.blockIndex, group.blockHash, blocks, shift) ?: return null
    val block = found.block
    val ref = if (group.refWidth > 0) group.refWidth else if (block.width > 0) block.width else 1.0
    return NoteLayout(
        originX = block.left + group.anchorX * block.width,
        originY = block.top + group.anchorY * block.height,
        scale = block.width / ref,
        stale = found.stale,
        moved = found.moved,
        block = block,
    )
}

/** 화면 점 → 필기 좌표. */
fun toLocal(layout: NoteLayout, x: Double, y: Double): Pair<Double, Double> =
    (x - layout.originX) / layout.scale to (y - layout.originY) / layout.scale

/** 필기 좌표 점들 → 화면 점(필압은 그대로). */
fun toScreen(layout: NoteLayout, points: List<NotePoint>): List<NotePoint> =
    points.map { NotePoint(layout.originX + it.x * layout.scale, layout.originY + it.y * layout.scale, it.p) }

/** 점 목록의 바깥 사각형(left, top, right, bottom). */
fun boundsOf(points: List<NotePoint>): DoubleArray {
    var left = Double.POSITIVE_INFINITY
    var top = Double.POSITIVE_INFINITY
    var right = Double.NEGATIVE_INFINITY
    var bottom = Double.NEGATIVE_INFINITY
    for (p in points) {
        left = min(left, p.x)
        top = min(top, p.y)
        right = max(right, p.x)
        bottom = max(bottom, p.y)
    }
    return doubleArrayOf(left, top, right, bottom)
}

/** 필압이 없는 입력(손가락)에 쓰는 기본 필압. */
const val DEFAULT_PRESSURE = 0.5

/** 장치 필압을 0.05~1 로. 펜이 아니거나 0 이면 기본값. */
fun normalizePressure(isStylus: Boolean, pressure: Double): Double =
    if (!isStylus || pressure <= 0.0) DEFAULT_PRESSURE else min(1.0, max(0.05, pressure))

/** 직전 점과 minDistance 미만이면 버리고, 필압은 직전 값과 섞어 떨림을 줄인다. 더했으면 true. */
fun appendPoint(points: MutableList<NotePoint>, point: NotePoint, minDistance: Double = 1.0): Boolean {
    val last = points.lastOrNull()
    if (last != null && hypot(point.x - last.x, point.y - last.y) < minDistance) return false
    val pressure = if (last != null) last.p * 0.4 + point.p * 0.6 else point.p
    points.add(NotePoint(point.x, point.y, pressure))
    return true
}

/** 점에서 선분까지의 거리. */
fun distanceToSegment(px: Double, py: Double, ax: Double, ay: Double, bx: Double, by: Double): Double {
    val dx = bx - ax
    val dy = by - ay
    val lenSq = dx * dx + dy * dy
    val t = if (lenSq == 0.0) 0.0 else max(0.0, min(1.0, ((px - ax) * dx + (py - ay) * dy) / lenSq))
    return hypot(px - (ax + t * dx), py - (ay + t * dy))
}

/** 지우개가 획에 닿았는지(중심선과의 거리 ≤ radius). */
fun hitStroke(points: List<NotePoint>, x: Double, y: Double, radius: Double): Boolean {
    if (points.size == 1) return hypot(points[0].x - x, points[0].y - y) <= radius
    for (i in 1 until points.size) {
        if (distanceToSegment(x, y, points[i - 1].x, points[i - 1].y, points[i].x, points[i].y) <= radius) return true
    }
    return false
}
