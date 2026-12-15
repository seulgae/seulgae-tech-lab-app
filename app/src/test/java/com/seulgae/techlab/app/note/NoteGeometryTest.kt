package com.seulgae.techlab.app.note

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 웹 geometry.js·strokes.js 와 같은 계산인지.
 *
 * @author 길태형
 * @version 1.0, 손글씨 필기
 */
class NoteGeometryTest {
    private val blocks = listOf(
        BlockRect(0, "aaaa0000", 0.0, 0.0, 300.0, 40.0),
        BlockRect(1, "bbbb0000", 0.0, 50.0, 300.0, 100.0),
        BlockRect(2, "cccc0000", 20.0, 60.0, 280.0, 30.0),
        BlockRect(3, "dddd0000", 0.0, 160.0, 300.0, 40.0),
    )

    @Test
    fun findBlockAtPicksInnermostInRowAndNearestOutside() {
        assertEquals(2, findBlockAt(blocks, 100.0, 70.0)!!.index)
        assertEquals(1, findBlockAt(blocks, 100.0, 120.0)!!.index)
        /* 여백(오른쪽 바깥)에 쓴 메모도 그 줄 블록에 */
        assertEquals(0, findBlockAt(blocks, 500.0, 20.0)!!.index)
        /* 블록 사이 틈은 세로로 가장 가까운 블록 */
        assertEquals(3, findBlockAt(blocks, 10.0, 157.0)!!.index)
        assertNull(findBlockAt(emptyList(), 0.0, 0.0))
    }

    @Test
    fun anchorAndLayoutRoundTrip() {
        val anchor = toAnchor(blocks[1], 150.0, 100.0)
        assertEquals(0.5, anchor.anchorX, 1e-9)
        assertEquals(0.5, anchor.anchorY, 1e-9)
        assertEquals(300.0, anchor.refWidth, 1e-9)
        /* 폭이 절반인 화면에서는 배율 0.5 */
        val narrow = listOf(BlockRect(1, "bbbb0000", 0.0, 10.0, 150.0, 80.0))
        val layout = layoutNote(group(1, "bbbb0000", anchor), narrow)!!
        assertEquals(75.0, layout.originX, 1e-9)
        assertEquals(50.0, layout.originY, 1e-9)
        assertEquals(0.5, layout.scale, 1e-9)
        val local = toLocal(layout, 85.0, 60.0)
        assertEquals(20.0, local.first, 1e-9)
        assertEquals(20.0, local.second, 1e-9)
        assertEquals(NotePoint(85.0, 60.0, 0.7), toScreen(layout, listOf(NotePoint(20.0, 20.0, 0.7))).single())
    }

    @Test
    fun resolveBlockMovesToSameHashOrMarksStale() {
        val same = resolveBlock(1, "bbbb0000", blocks)!!
        assertEquals(1, same.block.index)
        assertFalse(same.stale)
        /* 위에 문단이 들어와 순번이 밀려도 같은 글자의 블록으로 */
        val moved = resolveBlock(0, "dddd0000", blocks)!!
        assertEquals(3, moved.block.index)
        assertTrue(moved.moved)
        /* 글자가 바뀌면 밀린 칸만큼 옮긴 자리에 stale */
        val stale = resolveBlock(1, "zzzz0000", blocks, shift = 2)!!
        assertEquals(3, stale.block.index)
        assertTrue(stale.stale)
        /* 순번도 없으면 마지막 블록 */
        assertEquals(3, resolveBlock(9, "zzzz0000", blocks)!!.block.index)
        assertNull(resolveBlock(0, "x", emptyList()))
    }

    @Test
    fun estimateShiftFollowsNearestFoundNoteAbove() {
        assertEquals(0, estimateShift(5, emptyList()))
        assertEquals(2, estimateShift(5, listOf(ShiftFound(1, 2), ShiftFound(4, 6), ShiftFound(8, 8))))
        assertEquals(1, estimateShift(0, listOf(ShiftFound(3, 4), ShiftFound(6, 9))))
    }

    @Test
    fun strokesAppendSmoothAndHit() {
        val points = mutableListOf<NotePoint>()
        assertTrue(appendPoint(points, NotePoint(0.0, 0.0, 1.0)))
        assertFalse(appendPoint(points, NotePoint(0.5, 0.0, 1.0)))
        assertTrue(appendPoint(points, NotePoint(10.0, 0.0, 0.0)))
        assertEquals(0.4, points[1].p, 1e-9)
        assertTrue(hitStroke(points, 5.0, 3.0, 4.0))
        assertFalse(hitStroke(points, 5.0, 9.0, 4.0))
        assertEquals(DEFAULT_PRESSURE, normalizePressure(isStylus = false, pressure = 0.9), 1e-9)
        assertEquals(0.05, normalizePressure(isStylus = true, pressure = 0.01), 1e-9)
        assertEquals(DEFAULT_PRESSURE, normalizePressure(isStylus = true, pressure = 0.0), 1e-9)
    }

    @Test
    fun switchToolKeepsColorWhenAllowed() {
        val pen = PenSettings.DEFAULT
        assertEquals("#e5484d", pen.color)
        val highlighter = switchTool(pen, NoteTool.HIGHLIGHTER)
        assertEquals("#ffd400", highlighter.color)
        assertEquals(16.0, highlighter.width, 1e-9)
        val eraser = switchTool(highlighter, NoteTool.ERASER)
        assertEquals("#ffd400", eraser.color)
        assertEquals(16.0, eraser.width, 1e-9)
    }

    private fun group(index: Int, hash: String, anchor: Anchor) = NoteGroup(
        key = "k", blockIndex = index, blockHash = hash, anchorX = anchor.anchorX, anchorY = anchor.anchorY,
        refWidth = anchor.refWidth, tool = NoteTool.PEN, color = "#1f2328", width = 2.5, strokes = emptyList(), resolved = false,
    )
}
