package com.seulgae.techlab.app.search

/**
 * 검색어 → SQL LIKE 패턴. 서버(제목·요약·본문 `ILIKE '%q%'`)와 같게 검색어 전체를 부분 일치로 찾는다.
 * `%`·`_`·`\` 는 글자 그대로 찾도록 `\` 로 이스케이프한다(쿼리에 `ESCAPE '\'`).
 *
 * @author 길태형
 * @version 1.0, 로컬 글 검색
 */
object SearchQuery {
    /** 빈 검색어면 null. */
    fun toLikePattern(input: String): String? {
        val q = input.trim()
        if (q.isEmpty()) return null
        val escaped = q.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_")
        return "%$escaped%"
    }
}
