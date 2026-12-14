package com.seulgae.techlab.app.post.data

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.seulgae.techlab.app.data.AppDatabase
import com.seulgae.techlab.app.post.PostForm
import com.seulgae.techlab.app.post.PostStatus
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
import java.time.Clock
import java.time.Instant
import java.time.ZoneId
import java.time.ZoneOffset

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
// 네이티브 SQLite 런타임 DLL은 Windows 애플리케이션 제어 정책에 막히므로 LEGACY 모드로 돌린다(오디세이 앱과 같음).
@SQLiteMode(SQLiteMode.Mode.LEGACY)
class PostRepositoryTest {
    private var now = Instant.parse("2026-12-15T01:00:00Z")
    private val clock = object : Clock() {
        override fun getZone(): ZoneId = ZoneOffset.UTC
        override fun withZone(zone: ZoneId?): Clock = this
        override fun instant(): Instant = now
    }
    private lateinit var db: AppDatabase
    private lateinit var repo: PostRepository

    private fun form(slug: String = "spring-tx", category: String = "Spring", status: PostStatus = PostStatus.DRAFT) =
        PostForm(slug, "트랜잭션", "요약", category, "db, tx", "본문", status)

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java).allowMainThreadQueries().build()
        repo = PostRepository(db.postDao(), db, clock)
    }

    @After
    fun tearDown() = db.close()

    private fun raw(slug: String) = runBlocking { db.postDao().findAnyBySlug(slug)!! }

    @Test
    fun 만들면_목록과_조회에_나오고_동기화_대기다() = runBlocking {
        val post = repo.create(form()).getOrThrow()
        assertEquals("Spring", post.categoryLabel)
        assertEquals(listOf("db", "tx"), post.tags)
        assertEquals(listOf("spring-tx"), repo.observeList(null, null).first().map { it.slug })
        val row = raw("spring-tx")
        assertTrue(row.dirty)
        assertNull(row.serverVersion)
        assertEquals(now, row.updatedAt)
        assertNull(row.doneAt)
    }

    @Test
    fun 같은_slug_는_거절하고_삭제된_글의_slug_도_다시_못_쓴다() = runBlocking {
        repo.create(form()).getOrThrow()
        assertEquals("이미 있는 주소(slug)입니다: spring-tx", repo.create(form()).exceptionOrNull()?.message)
        repo.delete("spring-tx")
        assertEquals("이미 있는 주소(slug)입니다: spring-tx", repo.create(form()).exceptionOrNull()?.message)
    }

    @Test
    fun 규칙_위반은_웹과_같은_문구로_거절() = runBlocking {
        assertEquals("제목을 입력해 주세요.", repo.create(form().copy(title = " ")).exceptionOrNull()?.message)
    }

    @Test
    fun 카테고리는_대소문자_앞뒤_공백을_무시하고_하나() = runBlocking {
        repo.create(form(slug = "a", category = "Spring")).getOrThrow()
        repo.create(form(slug = "b", category = " spring ")).getOrThrow()
        val counts = repo.observeCategoryCounts(null).first()
        assertEquals(1, counts.size)
        assertEquals("Spring", counts[0].label)
        assertEquals(2, counts[0].count)
        assertNull(repo.create(form(slug = "c", category = "")).getOrThrow().categoryUid)
    }

    @Test
    fun 상태와_카테고리로_거른다() = runBlocking {
        repo.create(form(slug = "a", category = "Spring")).getOrThrow()
        now = now.plusSeconds(60)
        repo.create(form(slug = "b", category = "DB", status = PostStatus.DONE)).getOrThrow()
        assertEquals(listOf("b", "a"), repo.observeList(null, null).first().map { it.slug })
        assertEquals(listOf("b"), repo.observeList(PostStatus.DONE, null).first().map { it.slug })
        val springUid = repo.get("a")!!.categoryUid
        assertEquals(listOf("a"), repo.observeList(null, springUid).first().map { it.slug })
        assertEquals(listOf("DB"), repo.observeCategoryCounts(PostStatus.DONE).first().map { it.label })
    }

    @Test
    fun 수정은_slug_를_바꿀_수_없고_updatedAt_과_dirty_를_갱신() = runBlocking {
        repo.create(form()).getOrThrow()
        db.postDao().updatePost(raw("spring-tx").copy(dirty = false, serverVersion = 3))
        assertEquals("주소(slug)는 바꿀 수 없습니다.", repo.update("spring-tx", form(slug = "other")).exceptionOrNull()?.message)
        now = now.plusSeconds(120)
        val updated = repo.update("spring-tx", form().copy(title = "새 제목")).getOrThrow()
        assertEquals("새 제목", updated.title)
        val row = raw("spring-tx")
        assertTrue(row.dirty)
        assertEquals(now, row.updatedAt)
        assertEquals(now, row.contentChangedAt)
        assertEquals(3L, row.serverVersion)
    }

    @Test
    fun 정리_완료로_바꾸면_doneAt_정리_중으로_되돌리면_비운다() = runBlocking {
        repo.create(form()).getOrThrow()
        now = now.plusSeconds(60)
        repo.setStatus("spring-tx", PostStatus.DONE)
        assertEquals(now, raw("spring-tx").doneAt)
        repo.setStatus("spring-tx", PostStatus.DRAFT)
        assertNull(raw("spring-tx").doneAt)
    }

    @Test
    fun 삭제하면_목록과_조회에서_빠지고_삭제_표시가_남는다() = runBlocking {
        repo.create(form()).getOrThrow()
        repo.delete("spring-tx")
        assertTrue(repo.observeList(null, null).first().isEmpty())
        assertNull(repo.get("spring-tx"))
        assertNotNull(raw("spring-tx").deletedAt)
        assertTrue(repo.observeCategoryCounts(null).first().isEmpty())
    }

    @Test
    fun 검색은_제목_요약_본문_부분_일치_대소문자_무시_삭제_제외() = runBlocking {
        repo.create(PostForm("a", "Spring 트랜잭션", "", "", "", "본문", PostStatus.DRAFT)).getOrThrow()
        repo.create(PostForm("b", "인덱스", "B-Tree 요약", "", "", "본문", PostStatus.DONE)).getOrThrow()
        repo.create(PostForm("c", "락", "", "", "", "MVCC 와 100% 이해", PostStatus.DRAFT)).getOrThrow()
        assertEquals(listOf("a"), repo.search("spring").map { it.slug })
        assertEquals(listOf("a"), repo.search("잭션").map { it.slug })
        assertEquals(listOf("b"), repo.search("b-tree").map { it.slug })
        assertEquals(listOf("c"), repo.search("100%").map { it.slug })
        assertTrue(repo.search("10_%").isEmpty())
        assertTrue(repo.search("  ").isEmpty())
        repo.delete("a")
        assertTrue(repo.search("spring").isEmpty())
    }
}
