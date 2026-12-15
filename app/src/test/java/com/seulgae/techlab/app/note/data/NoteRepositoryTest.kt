package com.seulgae.techlab.app.note.data

import com.seulgae.techlab.app.data.AppDatabase
import com.seulgae.techlab.app.note.NoteDiff
import com.seulgae.techlab.app.note.NoteGroup
import com.seulgae.techlab.app.note.NotePoint
import com.seulgae.techlab.app.note.NoteTool
import com.seulgae.techlab.app.note.PenSettings
import com.seulgae.techlab.app.note.PenSettingsStore
import com.seulgae.techlab.app.testing.MemoryDataStore
import com.seulgae.techlab.app.testing.MutableClock
import com.seulgae.techlab.app.testing.memoryDb
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.SQLiteMode
import java.time.Instant

/**
 * 필기 저장소: 바뀐 묶음만 쓰고, 지운 묶음은 동기화를 위해 표시만 하며, 되살리면 같은 uid 로 살아난다.
 *
 * @author 길태형
 * @version 1.0, 손글씨 필기
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
@SQLiteMode(SQLiteMode.Mode.LEGACY)
class NoteRepositoryTest {
    private val clock = MutableClock()
    private lateinit var db: AppDatabase
    private lateinit var repo: NoteRepository

    private val group = NoteGroup(
        key = "n1", blockIndex = 3, blockHash = "abcd0123", anchorX = 0.25, anchorY = 0.5, refWidth = 320.0,
        tool = NoteTool.HIGHLIGHTER, color = "#ffd400", width = 16.0,
        strokes = listOf(listOf(NotePoint(0.0, 0.0, 0.5), NotePoint(12.5, -3.0, 0.75))), resolved = false,
    )

    @Before
    fun setUp() {
        db = memoryDb()
        repo = NoteRepository(db.noteDao(), clock)
    }

    @After
    fun tearDown() = db.close()

    @Test
    fun createLoadsBackSameGroupAndMarksDirty() = runBlocking {
        repo.save("post-1", NoteDiff(creates = listOf(group), updates = emptyList(), deletes = emptyList()))
        assertEquals(listOf(group), repo.load("post-1"))
        assertTrue(repo.load("post-2").isEmpty())
        val row = db.noteDao().get("n1")!!
        assertTrue(row.dirty)
        assertEquals("highlighter", row.tool)
        assertEquals("[[[0.0,0.0,0.5],[12.5,-3.0,0.75]]]", row.strokes)
    }

    @Test
    fun updateChangesStrokesAndTime() = runBlocking {
        repo.save("post-1", NoteDiff(listOf(group), emptyList(), emptyList()))
        clock.now = Instant.parse("2026-12-15T02:00:00Z")
        val changed = group.copy(resolved = true, strokes = group.strokes + listOf(listOf(NotePoint(1.0, 1.0, 0.5))))
        repo.save("post-1", NoteDiff(emptyList(), listOf(changed), emptyList()))
        assertEquals(listOf(changed), repo.load("post-1"))
        val row = db.noteDao().get("n1")!!
        assertEquals(Instant.parse("2026-12-15T01:00:00Z"), row.createdAt)
        assertEquals(clock.now, row.updatedAt)
    }

    @Test
    fun deleteKeepsTombstoneAndRecreateRevivesSameUid() = runBlocking {
        repo.save("post-1", NoteDiff(listOf(group), emptyList(), emptyList()))
        repo.save("post-1", NoteDiff(emptyList(), emptyList(), listOf("n1")))
        assertTrue(repo.load("post-1").isEmpty())
        assertNotNull(db.noteDao().get("n1")!!.deletedAt)
        /* 되돌리기로 되살리면 새로 만들기로 오지만 같은 uid 행이 살아난다 */
        repo.save("post-1", NoteDiff(listOf(group), emptyList(), emptyList()))
        assertEquals(listOf(group), repo.load("post-1"))
        assertNull(db.noteDao().get("n1")!!.deletedAt)
    }

    @Test
    fun penSettingsPersist() = runBlocking {
        val store = PenSettingsStore(MemoryDataStore())
        assertEquals(PenSettings.DEFAULT, store.pen.first())
        val next = PenSettings("highlighter", "#74c0fc", 24.0, allowTouch = true)
        store.set(next)
        assertEquals(next, store.pen.first())
    }
}
