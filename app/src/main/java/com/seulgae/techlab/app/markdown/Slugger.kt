package com.seulgae.techlab.app.markdown

import java.util.Locale

/**
 * 제목 id 만들기(웹 rehype-slug 가 쓰는 github-slugger 와 같은 규칙).
 * 소문자로 바꾸고 글자·숫자·결합 기호·`-`·`_`·공백만 남긴 뒤 공백을 `-` 로 바꾼다. 같은 id 가 또 나오면 `-1`, `-2` 를 붙인다.
 *
 * @author 길태형
 * @version 1.0, 마크다운 렌더러
 */
class Slugger {
    private val occurrences = HashMap<String, Int>()

    /** 제목 글자에서 문서 안에서 겹치지 않는 id 를 만든다. */
    fun slug(value: String): String {
        val original = value.lowercase(Locale.ROOT).filter(::keep).replace(' ', '-')
        var result = original
        while (occurrences.containsKey(result)) {
            val n = occurrences.getValue(original) + 1
            occurrences[original] = n
            result = "$original-$n"
        }
        occurrences[result] = 0
        return result
    }

    private fun keep(c: Char): Boolean {
        if (c == ' ' || c == '-' || c == '_') return true
        if (Character.isLetterOrDigit(c)) return true
        return when (Character.getType(c).toByte()) {
            Character.NON_SPACING_MARK, Character.COMBINING_SPACING_MARK, Character.ENCLOSING_MARK,
            Character.CONNECTOR_PUNCTUATION, Character.LETTER_NUMBER, Character.OTHER_NUMBER -> true
            else -> false
        }
    }
}
