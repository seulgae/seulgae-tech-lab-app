package com.seulgae.techlab.app.search

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class SearchQueryTest {
    @Test fun 빈_입력은_null() {
        assertNull(SearchQuery.toLikePattern(""))
        assertNull(SearchQuery.toLikePattern("   "))
    }

    @Test fun 앞뒤_공백을_지우고_부분_일치_패턴으로() = assertEquals("%트랜 잭션%", SearchQuery.toLikePattern("  트랜 잭션 "))

    @Test fun LIKE_특수문자는_글자_그대로_찾게_이스케이프() = assertEquals("%100\\%\\_a\\\\b%", SearchQuery.toLikePattern("100%_a\\b"))
}
