package com.seulgae.techlab.app.sync

import com.seulgae.techlab.app.data.AppDatabase
import com.seulgae.techlab.app.post.PostForm
import com.seulgae.techlab.app.post.PostStatus
import com.seulgae.techlab.app.post.data.PostRepository
import com.seulgae.techlab.app.sync.ui.SettingsViewModel
import com.seulgae.techlab.app.testing.MemoryDataStore
import com.seulgae.techlab.app.testing.MutableClock
import com.seulgae.techlab.app.testing.memoryDb
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.SQLiteMode
import java.time.Instant

/**
 * 설정 화면 상태: 로그인·실패 문구·지금 동기화·남은 변경 수·충돌 기록 되살리기·로그아웃.
 *
 * @author 길태형
 * @version 1.0, 동기화
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
@SQLiteMode(SQLiteMode.Mode.LEGACY)
class SettingsViewModelTest {
    private val clock = MutableClock(Instant.parse("2026-12-15T01:00:00Z"))
    private val server = FakeSyncServer()
    private lateinit var db: AppDatabase
    private lateinit var posts: PostRepository
    private lateinit var vm: SettingsViewModel

    private suspend fun <T> await(read: () -> T, ok: (T) -> Boolean): T = withTimeout(3000) {
        while (!ok(read())) delay(10)
        read()
    }

    @Before
    fun setUp() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
        db = memoryDb()
        posts = PostRepository(db.postDao(), db, clock)
        val settings = SyncSettingsStore(MemoryDataStore(), ReverseCipher(), "http://test")
        val applier = SyncApplier(db, db.syncDao(), clock)
        vm = SettingsViewModel(SyncEngine(server, settings, db.syncDao(), applier, clock), settings, db.syncDao(), applier)
    }

    @After
    fun tearDown() {
        db.close()
        Dispatchers.resetMain()
    }

    @Test
    fun loginSyncAndRestoreConflict() = runBlocking {
        val post = posts.create(PostForm("p1", "처음", "", "", "", "본문", PostStatus.DRAFT)).getOrThrow()
        await({ vm.state.value.pending }) { it == 1 }
        assertFalse(vm.state.value.loggedIn)

        vm.login("틀림")
        await({ vm.state.value.error }) { it == "비밀번호가 맞지 않습니다." }
        vm.login("pw")
        await({ vm.state.value.loggedIn }) { it }

        /* 로그인하면 바로 한 번 동기화한다 */
        await({ vm.state.value.lastMessage }) { it?.startsWith("보냄 1") == true }
        assertEquals(0, vm.state.value.pending)

        clock.now = clock.now.plusSeconds(60)
        posts.update("p1", PostForm("p1", "폰 고침", "", "", "", "본문", PostStatus.DRAFT))
        server.put(SyncType.POST, post.uid, server.row(SyncType.POST, post.uid)!!.data!!, clock.now.plusSeconds(10))
        vm.syncNow()
        val conflict = await({ vm.state.value.conflicts }) { it.size == 1 }.single()
        assertEquals("폰 고침", conflict.title)

        vm.restore(conflict)
        await({ vm.state.value.conflicts }) { it.isEmpty() }
        assertEquals("폰 고침", posts.get("p1")?.title)

        vm.logout()
        await({ vm.state.value.loggedIn }) { !it }
        Unit
    }

    @Test
    fun serverUrlIsSavedTrimmed() = runBlocking {
        vm.saveServerUrl("  http://other:8080/  ")
        await({ vm.state.value.serverUrl }) { it == "http://other:8080/" }
        Unit
    }
}
