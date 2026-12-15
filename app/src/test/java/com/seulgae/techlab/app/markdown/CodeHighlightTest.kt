package com.seulgae.techlab.app.markdown

import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * 코드 색칠(간단한 토큰): 주석·문자열·숫자·예약어를 언어별 주석 문법에 맞게 찾는지.
 *
 * @author 길태형
 * @version 1.0, 마크다운 렌더러
 */
class CodeHighlightTest {
    private fun tokens(code: String, lang: String) =
        CodeHighlight.tokenize(code, lang).map { "${it.kind}:${code.substring(it.start, it.end)}" }

    @Test
    fun javaKeywordsNumbersAndLineComment() {
        assertEquals(
            listOf("KEYWORD:int", "NUMBER:1", "COMMENT:// 주석 \"x\""),
            tokens("int a = 1; // 주석 \"x\"", "java"),
        )
    }

    @Test
    fun stringsKeepEscapedQuotesAndHideKeywordsInside() {
        assertEquals(
            listOf("KEYWORD:val", "STRING:\"a \\\" if\"", "COMMENT:/* 여러\n줄 */"),
            tokens("val s = \"a \\\" if\" /* 여러\n줄 */", "kotlin"),
        )
    }

    @Test
    fun sqlIsCaseInsensitiveWithDashComment() {
        assertEquals(
            listOf("KEYWORD:select", "KEYWORD:FROM", "STRING:'x'", "COMMENT:-- 끝"),
            tokens("select * FROM t where a = 'x' -- 끝", "sql").filterNot { it == "KEYWORD:where" },
        )
    }

    @Test
    fun hashCommentOnlyForScriptLanguages() {
        assertEquals(listOf("KEYWORD:def", "COMMENT:# 주석"), tokens("def f(): # 주석", "python"))
        assertEquals(listOf("KEYWORD:const"), tokens("const c = a # b", "js"))
    }
}
