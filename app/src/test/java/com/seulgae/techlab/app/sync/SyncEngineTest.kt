package com.seulgae.techlab.app.sync

import com.seulgae.techlab.app.data.AppDatabase
import com.seulgae.techlab.app.note.NoteGroup
import com.seulgae.techlab.app.note.NotePoint
import com.seulgae.techlab.app.note.NoteTool
import com.seulgae.techlab.app.note.NoteDiff
import com.seulgae.techlab.app.note.data.NoteRepository
import com.seulgae.techlab.app.post.PostForm
import com.seulgae.techlab.app.post.PostStatus
import com.seulgae.techlab.app.post.data.PostRepository
import com.seulgae.techlab.app.study.AttemptResult
import com.seulgae.techlab.app.study.QuestionDraft
import com.seulgae.techlab.app.study.data.StudyRepository
import com.seulgae.techlab.app.testing.MemoryDataStore
import com.seulgae.techlab.app.testing.MutableClock
import com.seulgae.techlab.app.testing.memoryDb
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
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
 * 동기화 엔진을 메모리 서버와 끝까지: 양방향 첫 동기화, 카테고리 합치기, 충돌 기록·되살리기, 묘비, 거절, 로그인 만료, 오프라인.
 *
 * @author 길태형
 * @version 1.0, 동기화
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
@SQLiteMode(SQLiteMode.Mode.LEGACY)
class SyncEngineTest {
    private val clock = MutableClock(Instant.parse("2026-12-15T01:00:00Z"))
    private val server = FakeSyncServer()
    private lateinit var db: AppDatabase
    private lateinit var posts: PostRepository
    private lateinit var notes: NoteRepository
    private lateinit var study: StudyRepository
    private lateinit var settings: SyncSettingsStore
    private lateinit var engine: SyncEngine
    private lateinit var applier: SyncApplier

    private fun form(slug: String, title: String = "제목 $slug", category: String = "") =
        PostForm(slug, title, "", category, "", "본문 $slug", PostStatus.DRAFT)

    private fun serverPost(slug: String, title: String, category: String? = null) = SyncJson.encodeToJsonElement(
        PostData.serializer(),
        PostData(slug = slug, title = title, bodyMd = "서버 본문", categoryUid = category, createdAt = "2026-12-14T00:00:00+09:00", updatedAt = "2026-12-14T00:00:00+09:00"),
    )

    private fun tick(seconds: Long = 60) {
        clock.now = clock.now.plusSeconds(seconds)
    }

    @Before
    fun setUp() = runBlocking {
        db = memoryDb()
        posts = PostRepository(db.postDao(), db, clock)
        notes = NoteRepository(db.noteDao(), clock)
        study = StudyRepository(db, clock)
        settings = SyncSettingsStore(MemoryDataStore(), ReverseCipher(), "http://test")
        applier = SyncApplier(db, db.syncDao(), clock)
        engine = SyncEngine(server, settings, db.syncDao(), applier, clock)
        engine.login("pw").getOrThrow()
    }

    @After
    fun tearDown() = db.close()

    @Test
    fun firstSyncSendsPhoneRowsAndReceivesServerRows() = runBlocking {
        val local = posts.create(form("phone-post", category = "DB")).getOrThrow()
        study.createAll(local.uid, listOf(QuestionDraft(type = "short", difficulty = "basic", question = "Q?", acceptedAnswers = listOf("a"), explanation = "e")))
        val q = study.listForPost(local.uid).single()
        study.recordAttempt(q.uid, AttemptResult.CORRECT, "a")
        notes.save(local.uid, NoteDiff(listOf(NoteGroup("n1", 0, "h", 1.0, 2.0, 300.0, NoteTool.PEN, "#1f2328", 2.5, listOf(listOf(NotePoint(1.0, 2.0, 0.5))), false)), emptyList(), emptyList()))
        server.put(SyncType.POST, "srv-post", serverPost("server-post", "서버 글"), Instant.parse("2026-12-14T00:00:00Z"))

        val outcome = engine.run()

        assertEquals(SyncOutcome.Done(pushed = 5, pulled = 6, rejected = emptyList()), outcome)
        assertEquals("제목 phone-post", server.text(SyncType.POST, local.uid, "title"))
        assertEquals(1, server.rows.keys.count { it.startsWith("category:") })
        assertNotNull(server.row(SyncType.ATTEMPT, db.syncDao().dirtyAttempts(10).firstOrNull()?.uid ?: server.rows.keys.first { it.startsWith("attempt:") }.substringAfter(':')))
        val strokes = server.row(SyncType.NOTE, "n1")!!.data!!.jsonObject["strokes"]!!.jsonArray
        assertEquals("[[[1.0,2.0,0.5]]]", strokes.toString())
        assertEquals("서버 글", posts.get("server-post")?.title)
        assertEquals(0, db.syncDao().observeDirtyCount().first())
        assertEquals(server.row(SyncType.POST, local.uid)!!.version, db.syncDao().post(local.uid)!!.serverVersion)
        assertTrue(settings.current().cursor > 0)
        assertNotNull(settings.current().lastSyncAt)
    }

    @Test
    fun sameNameCategoryIsMergedIntoServerCategory() = runBlocking {
        server.put(SyncType.CATEGORY, "srv-cat", SyncJson.encodeToJsonElement(CategoryData.serializer(), CategoryData(label = "db")), clock.now)
        val local = posts.create(form("p1", category = "DB")).getOrThrow()
        val phoneCategory = local.categoryUid!!

        engine.run()

        assertEquals("srv-cat", db.syncDao().post(local.uid)!!.categoryUid)
        assertNull(db.syncDao().category(phoneCategory))
        assertEquals("srv-cat", server.text(SyncType.POST, local.uid, "categoryUid"))
        assertNull(server.row(SyncType.CATEGORY, phoneCategory))
    }

    @Test
    fun serverWinsWhenEditedLaterAndPhoneContentIsKeptForRestore() = runBlocking {
        val post = posts.create(form("p1", title = "처음")).getOrThrow()
        engine.run()
        tick()
        posts.update("p1", form("p1", title = "폰에서 고침"))
        server.put(SyncType.POST, post.uid, serverPost("p1", "웹에서 고침"), clock.now.plusSeconds(30))

        engine.run()

        assertEquals("웹에서 고침", posts.get("p1")?.title)
        val conflict = db.syncDao().observeConflicts().first().single()
        assertEquals(PushStatus.SERVER_WON, conflict.kind)
        assertEquals("폰에서 고침", conflict.title)

        tick()
        applier.restore(conflict)
        assertEquals("폰에서 고침", posts.get("p1")?.title)
        assertTrue(db.syncDao().post(post.uid)!!.dirty)
        assertTrue(db.syncDao().observeConflicts().first().isEmpty())

        engine.run()

        assertEquals("폰에서 고침", server.text(SyncType.POST, post.uid, "title"))
        assertFalse(db.syncDao().post(post.uid)!!.dirty)
    }

    @Test
    fun phoneWinsWhenEditedLaterAndServerContentIsLogged() = runBlocking {
        val post = posts.create(form("p1", title = "처음")).getOrThrow()
        engine.run()
        server.put(SyncType.POST, post.uid, serverPost("p1", "웹에서 고침"), clock.now.plusSeconds(10))
        tick()
        posts.update("p1", form("p1", title = "폰에서 나중에 고침"))

        engine.run()

        assertEquals("폰에서 나중에 고침", server.text(SyncType.POST, post.uid, "title"))
        assertEquals("폰에서 나중에 고침", posts.get("p1")?.title)
        val conflict = db.syncDao().observeConflicts().first().single()
        assertEquals(PushStatus.PHONE_WON, conflict.kind)
        assertEquals("웹에서 고침", conflict.title)
    }

    @Test
    fun serverDeleteRemovesCleanNoteButDeletedPostStaysMarked() = runBlocking {
        val post = posts.create(form("p1")).getOrThrow()
        notes.save(post.uid, NoteDiff(listOf(NoteGroup("n1", 0, "h", 0.0, 0.0, 300.0, NoteTool.PEN, "#1f2328", 2.5, emptyList(), false)), emptyList(), emptyList()))
        engine.run()
        tick()
        server.delete(SyncType.NOTE, "n1", clock.now)
        server.delete(SyncType.POST, post.uid, clock.now)

        engine.run()

        assertNull(db.syncDao().note("n1"))
        assertNull(posts.get("p1"))
        assertNotNull(db.syncDao().post(post.uid)!!.deletedAt)
    }

    @Test
    fun phoneDeleteIsSentAndLocalTombstoneIsCleared() = runBlocking {
        val post = posts.create(form("p1")).getOrThrow()
        notes.save(post.uid, NoteDiff(listOf(NoteGroup("n1", 0, "h", 0.0, 0.0, 300.0, NoteTool.PEN, "#1f2328", 2.5, emptyList(), false)), emptyList(), emptyList()))
        engine.run()
        tick()
        notes.save(post.uid, NoteDiff(emptyList(), emptyList(), listOf("n1")))

        engine.run()

        assertTrue(server.row(SyncType.NOTE, "n1")!!.deleted)
        assertNull(db.syncDao().note("n1"))
    }

    @Test
    fun pulledRowDoesNotOverwriteDirtyPhoneRow() = runBlocking {
        val post = posts.create(form("p1", title = "폰 글")).getOrThrow()

        applier.applyPulled(listOf(WireChange(SyncType.POST, post.uid, 99, false, serverPost("p1", "서버 글"))))

        assertEquals("폰 글", posts.get("p1")?.title)
        assertTrue(db.syncDao().post(post.uid)!!.dirty)
    }

    @Test
    fun pulledSlugCollisionRenamesPhonePost() = runBlocking {
        val phone = posts.create(form("same")).getOrThrow()
        db.syncDao().upsertPost(db.syncDao().post(phone.uid)!!.copy(dirty = false))

        applier.applyPulled(listOf(WireChange(SyncType.POST, "srv", 1, false, serverPost("same", "서버 글"))))

        assertEquals("서버 글", posts.get("same")?.title)
        assertEquals("same-2", db.syncDao().post(phone.uid)!!.slug)
    }

    @Test
    fun editDuringPushKeepsPhoneEditAndSendsItNextTime() = runBlocking {
        val post = posts.create(form("p1", title = "처음")).getOrThrow()
        server.onPush = {
            server.onPush = {}
            tick()
            posts.update("p1", form("p1", title = "보내는 사이 고침"))
        }

        engine.run()

        assertEquals("보내는 사이 고침", posts.get("p1")?.title)
        val row = db.syncDao().post(post.uid)!!
        assertTrue(row.dirty)
        assertEquals(server.row(SyncType.POST, post.uid)!!.version, row.serverVersion)

        engine.run()

        assertEquals("보내는 사이 고침", server.text(SyncType.POST, post.uid, "title"))
        assertTrue(db.syncDao().observeConflicts().first().isEmpty())
    }

    @Test
    fun rejectedRowStaysDirtyWithMessage() = runBlocking {
        posts.create(form("p1")).getOrThrow()
        server.rejectTypes = setOf(SyncType.POST)

        val outcome = engine.run() as SyncOutcome.Done

        assertEquals(listOf("글: 테스트 거절"), outcome.rejected)
        assertEquals(1, db.syncDao().dirtyPosts(10).size)
        assertTrue(settings.current().lastMessage!!.contains("거절 1"))
    }

    @Test
    fun expiredTokenClearsLoginAndKeepsDirtyRows() = runBlocking {
        posts.create(form("p1")).getOrThrow()
        server.validToken = "token-2"

        assertEquals(SyncOutcome.NeedLogin, engine.run())
        assertNull(settings.current().token)
        assertEquals(1, db.syncDao().dirtyPosts(10).size)
        assertEquals(SyncOutcome.NeedLogin, engine.run())
    }

    @Test
    fun offlineServerLeavesEverythingOnPhone() = runBlocking {
        posts.create(form("p1")).getOrThrow()
        server.online = false

        assertEquals(SyncOutcome.Offline, engine.run())
        assertEquals(1, db.syncDao().dirtyPosts(10).size)
        assertEquals(0, server.pushCalls)
    }

    @Test
    fun pullFollowsPagesAndStoresCursorPerPage() = runBlocking {
        repeat(5) { server.put(SyncType.POST, "s$it", serverPost("s$it", "서버 $it"), clock.now) }
        server.pageLimit = 2

        val outcome = engine.run() as SyncOutcome.Done

        assertEquals(5, outcome.pulled)
        assertEquals(5L, settings.current().cursor)
        assertEquals("서버 4", posts.get("s4")?.title)
    }

    @Test
    fun wrongPasswordIsReportedAndNoTokenStored() = runBlocking {
        engine.logout()

        val result = engine.login("nope")

        assertEquals("비밀번호가 맞지 않습니다.", result.exceptionOrNull()?.message)
        assertNull(settings.current().token)
    }

    @Test
    fun tokenIsStoredEncrypted() = runBlocking {
        val store = MemoryDataStore()
        val s = SyncSettingsStore(store, ReverseCipher(), "http://test")
        s.setToken("secret-token")

        val raw = store.data.first().asMap().values.map { it.toString() }
        assertFalse(raw.any { it.contains("secret-token") })
        assertEquals("secret-token", s.current().token)
    }

    @Test
    fun changingServerResetsCursorAndToken() = runBlocking {
        settings.setCursor(7)
        settings.setServerUrl("http://test/")
        assertEquals(7L, settings.current().cursor)

        settings.setServerUrl("http://other")

        assertEquals(0L, settings.current().cursor)
        assertNull(settings.current().token)
    }
}
