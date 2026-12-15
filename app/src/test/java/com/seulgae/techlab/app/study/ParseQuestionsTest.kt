package com.seulgae.techlab.app.study

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * AI 답변 읽기와 문제 검사. 사례는 웹 parseQuestions.test.js 와 같다.
 *
 * @author 길태형
 * @version 1.0, 학습실
 */
class ParseQuestionsTest {
    private val shortJson =
        """{"type":"short","difficulty":"basic","question":"약자는?","answers":["MVCC"],"explanation":"해설","source":"s"}"""

    private fun choiceJson(answer: Int, choices: String = """["가","나","다","라"]""", extra: String = "") =
        """{"type":"choice","difficulty":"interview","question":"MVCC 란?","choices":$choices,"answer":$answer,"explanation":"해설","source":"근거 문장"$extra}"""

    @Test
    fun readsJsonBlockWithSurroundingText() {
        val r = parseQuestions("여기 문제입니다.\n```json\n{\"questions\":[$shortJson]}\n```\n도움이 되길!")
        assertNull(r.error)
        assertEquals(1, r.items.size)
        assertEquals(emptyList<String>(), r.items[0].errors)
        assertEquals(
            QuestionDraft(
                type = "short", difficulty = "basic", question = "약자는?", acceptedAnswers = listOf("MVCC"),
                explanation = "해설", sourceQuote = "s",
            ),
            r.items[0].value,
        )
    }

    @Test
    fun withoutBlockReadsFirstBalancedBraceAndTopLevelArray() {
        assertEquals(1, parseQuestions("답변: {\"questions\":[$shortJson]} 끝 {괄호}").items.size)
        assertEquals(listOf(1, 2), parseQuestions("[$shortJson,$shortJson]").items.map { it.no })
    }

    @Test
    fun choiceAnswerIsOneBasedAndOutOfRangeFailsOnlyThatItem() {
        val ok = parseQuestions("{\"questions\":[${choiceJson(2)}]}").items[0]
        assertEquals(emptyList<String>(), ok.errors)
        assertEquals(1, ok.value!!.answerIndex)
        val r = parseQuestions("{\"questions\":[${choiceJson(0)},${choiceJson(5)},$shortJson]}")
        assertTrue(r.items[0].errors.joinToString().contains("정답 번호"))
        assertTrue(r.items[1].errors.joinToString().contains("정답 번호"))
        assertEquals(emptyList<String>(), r.items[2].errors)
    }

    @Test
    fun repairsTrailingCommasAndCurlyQuotesButKeepsQuotesInsideValues() {
        val broken = "{“questions”: [{“type”: “short”, “difficulty”: “basic”, “question”: ““MVCC”란?”, " +
            "“answers”: [“MVCC”,], “explanation”: “해설”},]}"
        val r = parseQuestions(broken)
        assertNull(r.error)
        assertEquals(emptyList<String>(), r.items[0].errors)
        assertEquals(listOf("MVCC"), r.items[0].value!!.acceptedAnswers)
        assertEquals("“MVCC”란?", r.items[0].value!!.question)
        val clean = parseQuestions(
            "```json\n{\"questions\":[{\"type\":\"short\",\"difficulty\":\"basic\",\"question\":\"다음 중 “격리 수준”이란?\"," +
                "\"answers\":[\"a\"],\"explanation\":\"a, ]b\"}]}\n```",
        )
        assertEquals("다음 중 “격리 수준”이란?", clean.items[0].value!!.question)
        assertEquals("a, ]b", clean.items[0].value!!.explanation)
    }

    @Test
    fun blankChoicesAreDroppedAndAnswerAndExplanationsFollow() {
        val r = parseQuestions("[${choiceJson(3, """["A","","C","D"]""", ""","choiceExplanations":["a","","c","d"]""")}]")
        assertEquals(emptyList<String>(), r.items[0].errors)
        assertEquals(listOf("A", "C", "D"), r.items[0].value!!.choices)
        assertEquals(1, r.items[0].value!!.answerIndex)
        assertEquals(listOf("a", "c", "d"), r.items[0].value!!.choiceExplanations)
        val blankAnswer = parseQuestions("[${choiceJson(2, """["A","","C"]""")}]")
        assertTrue(blankAnswer.items[0].errors.contains("정답 번호가 보기 범위를 벗어났습니다."))
        val trimmed = parseQuestions("[${choiceJson(1, """[" 가 ",""," 나 "]""")}]")
        assertEquals(listOf("가", "나"), trimmed.items[0].value!!.choices)
        assertTrue(parseQuestions("[${choiceJson(1, """["가"," "]""")}]").items[0].errors.contains("보기는 2~6개여야 합니다."))
    }

    @Test
    fun notJsonIsOneErrorAndUnknownTypeOrEmptyEssayFailsTheItem() {
        assertEquals(ParseResult(PARSE_ERROR, emptyList()), parseQuestions("그냥 문장입니다"))
        assertEquals(ParseResult(PARSE_ERROR, emptyList()), parseQuestions("{ 깨진 json"))
        assertEquals("JSON 을 읽지 못했습니다. AI 답변의 JSON 부분을 그대로 붙여 넣어 주세요.", PARSE_ERROR)
        val ox = parseQuestions("[${shortJson.replace("\"short\"", "\"ox\"")}]")
        assertTrue(ox.items[0].errors.contains("유형은 choice, short, essay 중 하나여야 합니다."))
        val essay = parseQuestions(
            """[{"type":"essay","difficulty":"advanced","question":"설명","modelAnswer":"","rubric":[],"explanation":"e"}]""",
        )
        assertEquals(listOf("모범 답안이 비었습니다.", "채점 기준이 1개 이상 있어야 합니다."), essay.items[0].errors)
        assertEquals(listOf("문제 형식이 아닙니다."), parseQuestions("[1]").items[0].errors)
    }
}
