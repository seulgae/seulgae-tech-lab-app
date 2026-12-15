package com.seulgae.techlab.app.study

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 프롬프트와 근거 블록 찾기. 근거 사례는 웹 sourceBlock.test.js 와 같다.
 *
 * @author 길태형
 * @version 1.0, 학습실
 */
class StudyPromptsTest {
    private val blocks = listOf(
        SourceBlock(0, "트랜잭션 격리 수준은 네 가지입니다."),
        SourceBlock(1, "MVCC 는 읽기와 쓰기가 서로 막지 않게 합니다. 스냅샷을 읽습니다."),
        SourceBlock(2, "SELECT * FROM t;"),
    )

    @Test
    fun findsSourceBlockExactlyOrByOverlap() {
        assertEquals(1, findSourceBlock("스냅샷을 읽습니다.", blocks))
        assertEquals(1, findSourceBlock("**MVCC** 는 읽기와  쓰기가 서로 막지 않게 `합니다`.", blocks))
        assertEquals(0, findSourceBlock("트랜잭션 격리 수준은 네 가지로 나뉜다", blocks))
        assertNull(findSourceBlock("인덱스는 B-Tree 로 되어 있습니다", blocks))
        assertNull(findSourceBlock("", blocks))
        assertNull(findSourceBlock(null, blocks))
    }

    @Test
    fun questionPromptHasConditionsExistingAndBodyInTildeFence() {
        val p = buildQuestionPrompt(
            title = "MVCC", summary = "요약", bodyMd = "```sql\nSELECT 1;\n```", count = 5,
            types = setOf("essay", "choice"), difficulty = "interview", existing = listOf("이미 낸 문제"),
        )
        assertTrue(p.startsWith("당신은 기술 면접 대비 문제를 내는 선생님입니다."))
        assertTrue(p.contains("- 문제 수: 5개"))
        assertTrue(p.contains("- 허용 유형: 객관식, 서술형 (type 값: choice, essay)"))
        assertTrue(p.contains("(difficulty 값: interview)"))
        assertTrue(p.contains("## 이미 있는 문제 (이것과 겹치지 않게 내 주세요)\n- 이미 낸 문제\n"))
        assertTrue(p.contains("\"type\": \"essay\""))
        assertFalse(p.contains("\"type\": \"short\""))
        assertTrue(p.contains("제목: MVCC\n요약: 요약"))
        assertTrue(p.endsWith("~~~~markdown\n```sql\nSELECT 1;\n```\n~~~~\n"))
    }

    @Test
    fun gradingAndReviewPrompts() {
        val g = buildGradingPrompt("문제", listOf("기준1", "기준2"), "모범", "내 답")
        assertTrue(g.contains("## 채점 기준 (꼭 들어가야 할 점)\n- 기준1\n- 기준2"))
        assertTrue(g.contains("## 제 답\n~~~~\n내 답\n~~~~"))
        val r = buildReviewPrompt("제목", "", listOf("a", "b"), "본문")
        assertTrue(r.contains("## 글 정보\n제목: 제목\n태그: a, b\n"))
        assertTrue(r.endsWith("~~~~markdown\n본문\n~~~~\n"))
    }
}
