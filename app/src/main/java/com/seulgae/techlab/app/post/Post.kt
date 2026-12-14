package com.seulgae.techlab.app.post

import java.time.Instant

/**
 * 화면에서 쓰는 글.
 *
 * @author 길태형
 * @version 1.0, 로컬 글
 */
data class Post(
    val uid: String,
    val slug: String,
    val title: String,
    val summary: String,
    val bodyMd: String,
    val categoryUid: String?,
    val categoryLabel: String?,
    val tags: List<String>,
    val status: PostStatus,
    val createdAt: Instant,
    val updatedAt: Instant,
    val doneAt: Instant?,
)

/**
 * 글 저장 실패. [message]는 화면에 그대로 보여 줄 문구다.
 *
 * @author 길태형
 * @version 1.0, 로컬 글
 */
class PostError(message: String) : Exception(message)
