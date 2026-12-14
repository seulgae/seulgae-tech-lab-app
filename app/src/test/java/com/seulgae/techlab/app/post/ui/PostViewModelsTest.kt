package com.seulgae.techlab.app.post.ui

import com.seulgae.techlab.app.data.AppDatabase
import com.seulgae.techlab.app.post.PostForm
import com.seulgae.techlab.app.post.PostStatus
import com.seulgae.techlab.app.post.data.PostRepository
import com.seulgae.techlab.app.testing.MutableClock
import com.seulgae.techlab.app.testing.memoryDb
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.SQLiteMode

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
@SQLiteMode(SQLiteMode.Mode.LEGACY)
class PostViewModelsTest {
    private val clock = MutableClock()
    private lateinit var db: AppDatabase
    private lateinit var repo: PostRepository

    @Before
    fun setUp() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
        db = memoryDb()
        repo = PostRepository(db.postDao(), db, clock)
    }

    @After
    fun tearDown() {
        db.close()
        Dispatchers.resetMain()
    }

    private fun form(slug: String, category: String, status: PostStatus) = PostForm(slug, "제목 $slug", "", category, "", "본문", status)

    /* Room 이 다른 스레드에서 흘려 주는 값을 조건이 맞을 때까지 기다린다 */
    private suspend fun <T> awaitValue(read: () -> T, ok: (T) -> Boolean): T = withTimeout(3000) {
        while (!ok(read())) delay(10)
        read()
    }

    @Test
    fun 홈은_정리_완료_탭이_기본이고_탭과_카테고리로_거른다() = runBlocking {
        repo.create(form("a", "Spring", PostStatus.DONE)).getOrThrow()
        repo.create(form("b", "DB", PostStatus.DONE)).getOrThrow()
        repo.create(form("c", "Spring", PostStatus.DRAFT)).getOrThrow()
        val vm = HomeViewModel(repo)
        assertEquals(PostStatus.DONE, vm.tab.value)
        assertEquals(setOf("a", "b"), awaitValue({ vm.posts.value }) { it.size == 2 }.map { it.slug }.toSet())
        val spring = awaitValue({ vm.categories.value }) { it.size == 2 }.first { it.label == "Spring" }
        vm.selectCategory(spring.uid)
        assertEquals(listOf("a"), awaitValue({ vm.posts.value }) { it.size == 1 }.map { it.slug })
        vm.selectTab(PostStatus.DRAFT)
        assertNull("탭을 바꾸면 카테고리 선택을 푼다", vm.category.value)
        assertEquals(listOf("c"), awaitValue({ vm.posts.value }) { it.map { p -> p.slug } == listOf("c") }.map { it.slug })
    }

    @Test
    fun 글쓰기는_잘못된_입력이면_문구만_보이고_저장하지_않는다() = runBlocking {
        val vm = WriteViewModel(repo, editSlug = null)
        vm.change(vm.form.value.copy(slug = "Bad Slug", title = "t", bodyMd = "b"))
        vm.save()
        assertEquals("주소(slug)는 영문 소문자·숫자와 하이픈(-)만 쓸 수 있습니다.", awaitValue({ vm.error.value }) { it != null })
        assertNull(vm.saved.value)
        assertTrue(repo.observeList(null, null).first().isEmpty())
    }

    @Test
    fun 글쓰기_저장하면_slug_를_알리고_새_글은_정리_중이_기본() = runBlocking {
        val vm = WriteViewModel(repo, editSlug = null)
        assertEquals(PostStatus.DRAFT, vm.form.value.status)
        assertFalse(vm.dirty.value)
        vm.change(vm.form.value.copy(slug = "new-post", title = "새 글", bodyMd = "본문"))
        assertTrue(vm.dirty.value)
        vm.save()
        assertEquals("new-post", awaitValue({ vm.saved.value }) { it != null })
        assertEquals("새 글", repo.get("new-post")!!.title)
    }

    @Test
    fun 수정_모드는_기존_값을_불러오고_slug_는_고정() = runBlocking {
        repo.create(PostForm("old", "옛 제목", "요약", "Spring", "a, b", "본문", PostStatus.DONE)).getOrThrow()
        val vm = WriteViewModel(repo, editSlug = "old")
        val loaded = awaitValue({ vm.form.value }) { it.slug == "old" }
        assertEquals("Spring", loaded.categoryName)
        assertEquals("a, b", loaded.tagsText)
        assertEquals(PostStatus.DONE, loaded.status)
        assertTrue(vm.isEdit)
        assertFalse(vm.dirty.value)
        vm.change(loaded.copy(slug = "changed", title = "새 제목"))
        assertEquals("old", vm.form.value.slug)
        vm.save()
        assertEquals("old", awaitValue({ vm.saved.value }) { it != null })
        assertEquals("새 제목", repo.get("old")!!.title)
    }

    @Test
    fun 상세에서_상태를_바꾸고_삭제한다() = runBlocking {
        repo.create(form("a", "Spring", PostStatus.DRAFT)).getOrThrow()
        val vm = PostDetailViewModel(repo, "a")
        awaitValue({ vm.post.value }) { it != null }
        vm.setStatus(PostStatus.DONE)
        awaitValue({ vm.post.value?.status }) { it == PostStatus.DONE }
        vm.delete()
        assertTrue(awaitValue({ vm.deleted.value }) { it })
        assertNull(repo.get("a"))
    }
}
