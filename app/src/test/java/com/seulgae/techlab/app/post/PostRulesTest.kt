package com.seulgae.techlab.app.post

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** 웹 WritePage validate·parseTags 와 같은 규칙·문구인지 확인한다. */
class PostRulesTest {
    private val ok = PostForm(slug = "spring-tx", title = "트랜잭션", summary = "", categoryName = "Spring", tagsText = "db, tx", bodyMd = "본문", status = PostStatus.DRAFT)

    @Test fun 정상_입력은_오류가_없다() = assertNull(PostRules.validate(ok))

    @Test fun slug_규칙() {
        val msg = "주소(slug)는 영문 소문자·숫자와 하이픈(-)만 쓸 수 있습니다."
        listOf("", "Hello", "a--b", "-a", "a-", "한글", "a_b").forEach { assertEquals(it, msg, PostRules.validate(ok.copy(slug = it))) }
        listOf("a", "a-b-c", "v2-x9").forEach { assertNull(it, PostRules.validate(ok.copy(slug = it))) }
    }

    @Test fun 제목() {
        assertEquals("제목을 입력해 주세요.", PostRules.validate(ok.copy(title = "   ")))
        assertEquals("제목은 200자 이하여야 합니다.", PostRules.validate(ok.copy(title = "가".repeat(201))))
        assertNull(PostRules.validate(ok.copy(title = "가".repeat(200))))
    }

    @Test fun 요약_카테고리_본문() {
        assertEquals("요약은 500자 이하여야 합니다.", PostRules.validate(ok.copy(summary = "a".repeat(501))))
        assertEquals("카테고리 이름은 80자 이하여야 합니다.", PostRules.validate(ok.copy(categoryName = "a".repeat(81))))
        assertEquals("본문을 입력해 주세요.", PostRules.validate(ok.copy(bodyMd = " \n ")))
    }

    @Test fun 태그() {
        assertEquals("태그는 20개까지 달 수 있습니다.", PostRules.validate(ok.copy(tagsText = (1..21).joinToString(",") { "t$it" })))
        assertEquals("태그는 하나당 40자 이하여야 합니다.", PostRules.validate(ok.copy(tagsText = "a".repeat(41))))
        assertEquals(listOf("a", "b"), PostRules.parseTags(" a, b ,a,, "))
        assertEquals(emptyList<String>(), PostRules.parseTags("  "))
    }

    @Test fun 상태_코드() {
        assertEquals("draft", PostStatus.DRAFT.code)
        assertEquals(PostStatus.DONE, PostStatus.fromCode("done"))
    }
}
