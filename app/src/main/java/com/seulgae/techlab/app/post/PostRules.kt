package com.seulgae.techlab.app.post

/**
 * 글 상태. 웹·서버의 status 값과 같다.
 *
 * @author 길태형
 * @version 1.0, 로컬 글
 */
enum class PostStatus(val code: String, val label: String) {
    DRAFT("draft", "정리 중"),
    DONE("done", "정리 완료");

    companion object {
        /** 서버·DB 의 문자열 값에서 상태를 찾는다. 모르는 값이면 [DRAFT]. */
        fun fromCode(code: String?): PostStatus = entries.firstOrNull { it.code == code } ?: DRAFT
    }
}

/**
 * 글쓰기 화면의 입력값. 태그는 쉼표로 나눈 글자 그대로 받는다.
 *
 * @author 길태형
 * @version 1.0, 로컬 글
 */
data class PostForm(
    val slug: String,
    val title: String,
    val summary: String,
    val categoryName: String,
    val tagsText: String,
    val bodyMd: String,
    val status: PostStatus,
)

/**
 * 글 입력 규칙. 웹 `frontend/src/pages/WritePage.jsx` 의 validate·parseTags 와 같은 규칙·문구다.
 *
 * @author 길태형
 * @version 1.0, 로컬 글
 */
object PostRules {
    /** 주소(slug): 영문 소문자·숫자를 하이픈 하나로 잇는다. */
    val SLUG = Regex("^[a-z0-9]+(?:-[a-z0-9]+)*$")

    /** 쉼표로 나눈 태그 입력을 정리한다(공백 제거, 빈 값·중복 제거, 처음 나온 순서 유지). */
    fun parseTags(input: String): List<String> =
        input.split(",").map { it.trim() }.filter { it.isNotEmpty() }.distinct()

    /** 입력 오류 문구. 문제가 없으면 null. */
    fun validate(form: PostForm): String? {
        val tags = parseTags(form.tagsText)
        return when {
            !SLUG.matches(form.slug) -> "주소(slug)는 영문 소문자·숫자와 하이픈(-)만 쓸 수 있습니다."
            form.title.isBlank() -> "제목을 입력해 주세요."
            form.title.length > 200 -> "제목은 200자 이하여야 합니다."
            form.summary.length > 500 -> "요약은 500자 이하여야 합니다."
            form.categoryName.length > 80 -> "카테고리 이름은 80자 이하여야 합니다."
            tags.size > 20 -> "태그는 20개까지 달 수 있습니다."
            tags.any { it.length > 40 } -> "태그는 하나당 40자 이하여야 합니다."
            form.bodyMd.isBlank() -> "본문을 입력해 주세요."
            else -> null
        }
    }
}
