package com.seulgae.techlab.app.search

import com.seulgae.techlab.app.testing.MemoryDataStore
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/** 웹 recentSearches.js 와 같은 규칙인지 확인한다. */
class RecentSearchStoreTest {
    private lateinit var store: RecentSearchStore

    @Before fun setUp() {
        store = RecentSearchStore(MemoryDataStore())
    }

    @Test fun 최근_것이_앞_같은_말은_하나() = runBlocking {
        store.add("a"); store.add("b"); store.add("a")
        assertEquals(listOf("a", "b"), store.items.first())
    }

    @Test fun 최대_10개() = runBlocking {
        (1..12).forEach { store.add("q$it") }
        val items = store.items.first()
        assertEquals(10, items.size)
        assertEquals("q12", items.first())
        assertEquals("q3", items.last())
    }

    @Test fun 하나_지우기와_전체_삭제() = runBlocking {
        store.add("a"); store.add("b")
        store.remove("a")
        assertEquals(listOf("b"), store.items.first())
        store.clear()
        assertTrue(store.items.first().isEmpty())
    }

    @Test fun 꺼져_있으면_저장하지_않고_목록은_그대로() = runBlocking {
        store.add("a")
        store.setOff(true)
        assertTrue(store.off.first())
        store.add("b")
        assertEquals(listOf("a"), store.items.first())
        store.setOff(false)
        assertFalse(store.off.first())
    }

    @Test fun 공백만_있는_검색어는_저장하지_않고_앞뒤_공백은_지운다() = runBlocking {
        store.add("  "); store.add(" spring ")
        assertEquals(listOf("spring"), store.items.first())
    }
}
