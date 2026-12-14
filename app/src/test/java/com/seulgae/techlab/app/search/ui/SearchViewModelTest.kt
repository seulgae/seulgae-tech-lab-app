package com.seulgae.techlab.app.search.ui

import com.seulgae.techlab.app.data.AppDatabase
import com.seulgae.techlab.app.post.PostForm
import com.seulgae.techlab.app.post.PostStatus
import com.seulgae.techlab.app.post.data.PostRepository
import com.seulgae.techlab.app.search.RecentSearchStore
import com.seulgae.techlab.app.testing.MemoryDataStore
import com.seulgae.techlab.app.testing.MutableClock
import com.seulgae.techlab.app.testing.memoryDb
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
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
class SearchViewModelTest {
    private lateinit var db: AppDatabase
    private lateinit var repo: PostRepository

    @Before
    fun setUp() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
        db = memoryDb()
        repo = PostRepository(db.postDao(), db, MutableClock())
    }

    @After
    fun tearDown() {
        db.close()
        Dispatchers.resetMain()
    }

    private suspend fun <T> awaitValue(read: () -> T, ok: (T) -> Boolean): T = withTimeout(3000) {
        while (!ok(read())) delay(10)
        read()
    }

    @Test
    fun 검색하면_결과와_최근_검색어가_생기고_빈_검색어는_무시() = runBlocking {
        repo.create(PostForm("a", "Spring 트랜잭션", "", "", "", "본문", PostStatus.DONE)).getOrThrow()
        val vm = SearchViewModel(repo, RecentSearchStore(MemoryDataStore()))
        assertNull("검색 전에는 결과 대신 최근 검색어를 보여 준다", vm.results.value)
        vm.submit("   ")
        assertNull(vm.results.value)
        vm.submit(" 트랜잭션 ")
        assertEquals(listOf("a"), awaitValue({ vm.results.value }) { it != null }!!.map { it.slug })
        assertEquals(listOf("트랜잭션"), awaitValue({ vm.recent.value }) { it.isNotEmpty() })
    }
}
