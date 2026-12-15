package com.seulgae.techlab.app.sync

import java.time.Instant
import java.time.OffsetDateTime
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement

/*
 * 서버 동기화 API(seulgae-tech-lab /api/sync)와 주고받는 모양. 서버 DTO 이름과 같다.
 * 시각은 ISO 문자열이다(서버는 +09:00 같은 오프셋을 붙여 줄 수 있어 OffsetDateTime 으로 읽는다).
 */

/** 동기화 JSON 설정: 서버가 칸을 더해도 깨지지 않게 모르는 칸은 무시한다. */
val SyncJson: Json = Json {
    ignoreUnknownKeys = true
    explicitNulls = false
    encodeDefaults = true
}

/** 시각 문자열 변환. */
object WireTime {
    fun format(instant: Instant): String = instant.toString()

    fun parse(text: String?): Instant? = text?.let { OffsetDateTime.parse(it).toInstant() }
}

/** 동기화 대상 종류(서버 type 값). 보내는 순서이기도 하다. */
object SyncType {
    const val CATEGORY = "category"
    const val POST = "post"
    const val NOTE = "note"
    const val QUESTION = "question"
    const val ATTEMPT = "attempt"
    val ORDER = listOf(CATEGORY, POST, NOTE, QUESTION, ATTEMPT)
}

/** 보내기 결과 상태(서버 SyncPushResultDTO). */
object PushStatus {
    const val APPLIED = "applied"
    const val PHONE_WON = "phone_won"
    const val SERVER_WON = "server_won"
    const val MERGED = "merged"
    const val REJECTED = "rejected"
}

@Serializable
data class WireChange(val type: String, val uid: String, val version: Long, val deleted: Boolean, val data: JsonElement? = null)

@Serializable
data class ChangesResponse(val changes: List<WireChange>, val next: Long, val hasMore: Boolean)

@Serializable
data class PushChange(
    val type: String,
    val uid: String,
    val baseVersion: Long?,
    val changedAt: String?,
    val deleted: Boolean,
    val data: JsonElement?,
)

@Serializable
data class PushRequest(val changes: List<PushChange>)

@Serializable
data class PushResult(
    val type: String,
    val uid: String,
    val status: String,
    val current: WireChange? = null,
    val previous: WireChange? = null,
    val message: String? = null,
)

@Serializable
data class PushResponse(val results: List<PushResult>)

@Serializable
data class TokenResponse(val token: String, val expiresAt: String)

@Serializable
data class CategoryData(val id: String? = null, val label: String, val createdAt: String? = null)

@Serializable
data class PostData(
    val slug: String? = null,
    val title: String,
    val summary: String = "",
    val bodyMd: String,
    val categoryUid: String? = null,
    val tags: List<String> = emptyList(),
    val status: String = "draft",
    val doneAt: String? = null,
    val contentChangedAt: String? = null,
    val createdAt: String? = null,
    val updatedAt: String? = null,
    val deletedAt: String? = null,
)

@Serializable
data class NoteData(
    val postUid: String,
    val blockIndex: Int,
    val blockHash: String,
    val anchorX: Double,
    val anchorY: Double,
    val refWidth: Double,
    val tool: String,
    val color: String,
    val width: Double,
    val strokes: List<List<List<Double>>>,
    val resolved: Boolean = false,
    val createdAt: String? = null,
    val updatedAt: String? = null,
)

@Serializable
data class QuestionData(
    val postUid: String,
    val type: String,
    val difficulty: String,
    val question: String,
    val choices: List<String>? = null,
    val answerIndex: Int? = null,
    val choiceExplanations: List<String>? = null,
    val acceptedAnswers: List<String>? = null,
    val modelAnswer: String? = null,
    val rubric: List<String>? = null,
    val explanation: String,
    val sourceQuote: String? = null,
    val sourceBlockIndex: Int? = null,
    val postCheckedAt: String? = null,
    val hidden: Boolean = false,
    val reviewStage: Int = 0,
    val nextReviewOn: String? = null,
    val inWrongNote: Boolean = false,
    val correctStreak: Int = 0,
    val lastResult: String? = null,
    val lastAttemptedAt: String? = null,
    val createdAt: String? = null,
    val updatedAt: String? = null,
)

@Serializable
data class AttemptData(val questionUid: String, val result: String, val answer: String = "", val attemptedAt: String)
