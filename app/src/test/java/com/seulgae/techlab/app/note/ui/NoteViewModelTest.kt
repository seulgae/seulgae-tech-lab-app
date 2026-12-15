package com.seulgae.techlab.app.note.ui

import com.seulgae.techlab.app.data.AppDatabase
import com.seulgae.techlab.app.note.NoteDiff
import com.seulgae.techlab.app.note.NoteGroup
import com.seulgae.techlab.app.note.NotePoint
import com.seulgae.techlab.app.note.NoteTool
import com.seulgae.techlab.app.note.PenSettingsStore
import com.seulgae.techlab.app.note.StrokeHit
import com.seulgae.techlab.app.note.data.NoteRepository
import com.seulgae.techlab.app.testing.MemoryDataStore
import com.seulgae.techlab.app.testing.MutableClock
import com.seulgae.techlab.app.testing.memoryDb
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.SQLiteMode

/**
 * 필기 ViewModel: 불러오기, 잠시 뒤 자동 저장, 되돌리기 뒤 저장, 필기 끝에 바로 저장, 도구 설정 저장.
 *
 * @author 길태형
 * @version 1.0, 손글씨 필기
 */
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
@SQLiteMode(SQLiteMode.Mode.LEGACY)
class NoteViewModelTest {
    private val clock = MutableClock()
    private lateinit var db: AppDatabase
    private lateinit var repo: NoteRepository
    private val pens = PenSettingsStore(MemoryDataStore())
    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    private val stroke = listOf(NotePoint(0.0, 0.0, 0.5), NotePoint(10.0, 2.0, 0.6))
    private fun group(key: String) = NoteGroup(key, 1, "hash0001", 0.2, 0.4, 320.0, NoteTool.PEN, "#e5484d", 2.5, emptyList(), false)

    @Before
    fun setUp() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
        db = memoryDb()
        repo = NoteRepository(db.noteDao(), clock)
    }

    @After
    fun tearDown() {
        db.close()
        Dispatchers.resetMain()
    }

    private suspend fun <T> awaitValue(read: suspend () -> T, ok: (T) -> Boolean): T = withTimeout(3000) {
        while (!ok(read())) delay(10)
        read()
    }

    private fun vm(saveDelayMs: Long = 30) = NoteViewModel(repo, pens, appScope, "post-1", saveDelayMs)

    @Test
    fun loadsSavedNotes() = runBlocking {
        repo.save("post-1", NoteDiff(listOf(group("a").copy(strokes = listOf(stroke))), emptyList(), emptyList()))
        val vm = vm()
        assertEquals(listOf("a"), awaitValue({ vm.state.value.groups }) { it.isNotEmpty() }.map { it.key })
        assertTrue(vm.loaded.value)
    }

    @Test
    fun strokeIsSavedShortlyAfterAndUndoRemovesIt() = runBlocking {
        val vm = vm()
        awaitValue({ vm.loaded.value }) { it }
        vm.addStroke(groupKey = null, newGroup = group("a"), stroke = stroke)
        assertEquals(listOf(listOf(stroke)), awaitValue({ repo.load("post-1") }) { it.isNotEmpty() }.map { it.strokes })
        vm.undo()
        awaitValue({ repo.load("post-1") }) { it.isEmpty() }
        vm.redo()
        assertEquals(listOf("a"), awaitValue({ repo.load("post-1") }) { it.isNotEmpty() }.map { it.key })
        vm.erase(listOf(StrokeHit("a", 0)), merge = false)
        awaitValue({ repo.load("post-1") }) { it.isEmpty() }
        Unit
    }

    @Test
    fun doneSavesRightAway() = runBlocking {
        val vm = vm(saveDelayMs = 60_000)
        awaitValue({ vm.loaded.value }) { it }
        vm.addStroke(null, group("a"), stroke)
        vm.setResolved("a", true)
        vm.done()
        assertTrue(awaitValue({ repo.load("post-1") }) { it.isNotEmpty() }.single().resolved)
    }

    @Test
    fun penSettingsAreRemembered() = runBlocking {
        val vm = vm()
        vm.setPen(vm.pen.value.copy(allowTouch = true))
        assertTrue(awaitValue({ pens.pen.first() }) { it.allowTouch }.allowTouch)
    }
}
