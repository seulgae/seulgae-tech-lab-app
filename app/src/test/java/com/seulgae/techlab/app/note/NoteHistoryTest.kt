package com.seulgae.techlab.app.note

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 웹 noteState.js 와 같은 상태 변화인지.
 *
 * @author 길태형
 * @version 1.0, 손글씨 필기
 */
class NoteHistoryTest {
    private val stroke1 = listOf(NotePoint(0.0, 0.0, 0.5), NotePoint(5.0, 0.0, 0.5))
    private val stroke2 = listOf(NotePoint(0.0, 5.0, 0.5))
    private val base = NoteGroup("a", 0, "h", 0.1, 0.2, 300.0, NoteTool.PEN, "#1f2328", 2.5, emptyList(), false)

    @Test
    fun addStrokeCreatesGroupThenAppends() {
        var s = NoteState()
        s = s.addStroke(groupKey = null, newGroup = base, stroke = stroke1)
        s = s.addStroke(groupKey = "a", newGroup = null, stroke = stroke2)
        assertEquals(listOf(stroke1, stroke2), s.groups.single().strokes)
        assertEquals(2, s.past.size)
    }

    @Test
    fun eraseRemovesEmptyGroupAndMergeSkipsHistory() {
        var s = NoteState().addStroke(null, base, stroke1).addStroke("a", null, stroke2)
        s = s.eraseStrokes(listOf(StrokeHit("a", 0)), merge = false)
        assertEquals(listOf(stroke2), s.groups.single().strokes)
        val pastBefore = s.past.size
        s = s.eraseStrokes(listOf(StrokeHit("a", 0)), merge = true)
        assertTrue(s.groups.isEmpty())
        assertEquals(pastBefore, s.past.size)
        assertEquals(s, s.eraseStrokes(emptyList(), merge = false))
    }

    @Test
    fun undoRedoAndPatchAppliesToWholeHistory() {
        var s = NoteState().addStroke(null, base, stroke1).addStroke("a", null, stroke2)
        s = s.patchGroup("a") { it.copy(resolved = true) }
        s = s.undo()
        assertEquals(listOf(stroke1), s.groups.single().strokes)
        assertTrue(s.groups.single().resolved)
        s = s.redo()
        assertEquals(2, s.groups.single().strokes.size)
        assertTrue(s.canUndo)
        assertEquals(false, s.canRedo)
        s = s.removeGroup("a")
        assertTrue(s.groups.isEmpty())
    }

    @Test
    fun historyIsCappedAt100() {
        var s = NoteState().addStroke(null, base, stroke1)
        repeat(150) { s = s.addStroke("a", null, stroke2) }
        assertEquals(HISTORY_LIMIT, s.past.size)
    }

    @Test
    fun diffForSaveFindsCreatesUpdatesDeletes() {
        val b = base.copy(key = "b")
        val c = base.copy(key = "c", strokes = listOf(stroke1))
        val saved = mapOf("b" to b, "c" to c.copy(strokes = emptyList()), "gone" to base.copy(key = "gone"))
        val diff = diffForSave(listOf(base, b, c), saved)
        assertEquals(listOf("a"), diff.creates.map { it.key })
        assertEquals(listOf("c"), diff.updates.map { it.key })
        assertEquals(listOf("gone"), diff.deletes)
    }
}
