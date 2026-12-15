package com.seulgae.techlab.app.markdown

/* 자바스크립트 정규식 \s 와 String.trim 이 공백으로 보는 글자(웹과 같은 해시를 내려고 그대로 맞춘다) */
private fun isJsSpace(c: Char): Boolean =
    c == ' ' || c in '\t'..'\r' || c == ' ' || c == ' ' || c in ' '..' ' ||
        c == ' ' || c == ' ' || c == ' ' || c == ' ' || c == '　' || c == '﻿'

/**
 * 블록 글자의 FNV-1a 32비트 해시(16진수 8자리). 웹 `blockAnchors.js` 의 hashText 와 같은 값이다.
 * 공백 차이(줄바꿈·연속 공백)는 무시한다.
 *
 * @author 길태형
 * @version 1.0, 마크다운 렌더러
 * @param text 블록 글자
 * @return 16진수 해시
 */
fun hashText(text: String): String {
    val collapsed = StringBuilder(text.length)
    var inSpace = false
    for (c in text) {
        if (isJsSpace(c)) {
            if (!inSpace) collapsed.append(' ')
            inSpace = true
        } else {
            collapsed.append(c)
            inSpace = false
        }
    }
    val normalized = collapsed.toString().trim(::isJsSpace)
    var hash = 0x811c9dc5.toInt()
    for (c in normalized) {
        hash = hash xor c.code
        hash *= 0x01000193
    }
    return Integer.toUnsignedString(hash, 16).padStart(8, '0')
}
