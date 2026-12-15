package com.seulgae.techlab.app.note.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performMouseInput
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipe
import androidx.compose.ui.unit.dp
import com.seulgae.techlab.app.data.AppDatabase
import com.seulgae.techlab.app.markdown.MdParser
import com.seulgae.techlab.app.markdown.ui.BlockRegistry
import com.seulgae.techlab.app.markdown.ui.MarkdownView
import com.seulgae.techlab.app.note.PenSettings
import com.seulgae.techlab.app.note.PenSettingsStore
import com.seulgae.techlab.app.note.data.NoteRepository
import com.seulgae.techlab.app.testing.MemoryDataStore
import com.seulgae.techlab.app.testing.MutableClock
import com.seulgae.techlab.app.testing.memoryDb
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.SQLiteMode

/**
 * 마크다운 본문 위 필기 층: 손가락은 기본으로 쓰지 않고(스크롤), 펜·마우스는 쓰며,
 * 쓴 묶음은 그 자리 블록의 번호·해시에 붙는다. "손가락으로도 쓰기"를 켜면 손가락도 쓴다.
 *
 * @author 길태형
 * @version 1.0, 손글씨 필기
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
@SQLiteMode(SQLiteMode.Mode.LEGACY)
class NoteLayerTest {
    @get:Rule
    val compose = createComposeRule()

    private lateinit var db: AppDatabase
    private lateinit var vm: NoteViewModel
    private val doc = MdParser.parse("# 제목\n\n첫 문단입니다. 조금 길게 써서 줄을 채운다.\n\n둘째 문단\n\n- 목록 하나\n- 목록 둘\n")

    @Before
    fun setUp() {
        db = memoryDb()
        vm = NoteViewModel(
            NoteRepository(db.noteDao(), MutableClock()),
            PenSettingsStore(MemoryDataStore()),
            CoroutineScope(SupervisorJob() + Dispatchers.Default),
            "post-1",
            saveDelayMs = 30,
        )
    }

    @After
    fun tearDown() = db.close()

    @Test
    fun touchScrollsMouseWritesAndAllowTouchWrites() {
        var pen by mutableStateOf(PenSettings.DEFAULT)
        compose.setContent {
            val registry = remember { BlockRegistry() }
            val state by vm.state.collectAsState()
            Box(Modifier.size(360.dp, 640.dp).onPlaced(registry::setSurface).testTag("surface")) {
                MarkdownView(doc, registry, onLink = {})
                NoteLayer(registry, vm, state.groups, pen, drawing = true, visible = true, showResolved = false, modifier = Modifier.size(360.dp, 640.dp))
            }
        }
        compose.waitUntil(3000) { vm.loaded.value }
        compose.onNodeWithText("둘째 문단").assertExists()

        /* 손가락: 쓰지 않는다 */
        compose.onNodeWithTag("surface").performTouchInput { swipe(Offset(40f, 120f), Offset(220f, 130f)) }
        compose.waitForIdle()
        assertTrue(vm.state.value.groups.isEmpty())

        /* 마우스(데스크톱·펜과 같이 쓰기): 한 묶음이 생기고 그 블록의 번호·해시를 가진다 */
        compose.onNodeWithTag("surface").performMouseInput {
            moveTo(Offset(40f, 120f))
            press()
            moveBy(Offset(60f, 4f))
            moveBy(Offset(60f, 4f))
            release()
        }
        compose.waitForIdle()
        val group = vm.state.value.groups.single()
        val anchor = doc.anchors.first { it.anchor.index == group.blockIndex }.anchor
        assertEquals(anchor.hash, group.blockHash)
        assertTrue("획에 점이 여러 개", group.strokes.single().size >= 2)

        /* 손가락으로도 쓰기를 켜면 손가락도 쓴다(같은 블록에 3초 안이면 같은 묶음) */
        pen = pen.copy(allowTouch = true)
        compose.waitForIdle()
        compose.onNodeWithTag("surface").performTouchInput { swipe(Offset(40f, 120f), Offset(220f, 130f)) }
        compose.waitForIdle()
        assertEquals(2, vm.state.value.groups.sumOf { it.strokes.size })
    }
}
