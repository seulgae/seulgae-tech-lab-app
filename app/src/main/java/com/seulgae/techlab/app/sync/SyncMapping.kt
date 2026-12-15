package com.seulgae.techlab.app.sync

import com.seulgae.techlab.app.note.data.NoteEntity
import com.seulgae.techlab.app.post.data.CategoryEntity
import com.seulgae.techlab.app.post.data.PostEntity
import com.seulgae.techlab.app.study.data.AttemptEntity
import com.seulgae.techlab.app.study.data.QuestionEntity
import java.time.LocalDate
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.encodeToJsonElement

/*
 * 폰 행 → 서버로 보낼 내용(*Data). 받은 내용 → 폰 행 쓰기는 SyncApplier 가 한다.
 * 문제의 목록 칸은 폰에 JSON 문자열로, 다음 복습일은 epochDay 로 들어 있다.
 */

private fun list(json: String?): List<String>? = json?.let { SyncJson.decodeFromString<List<String>>(it) }

internal fun listJson(value: List<String>?): String? = value?.let { SyncJson.encodeToString(it) }

fun CategoryEntity.toData(): JsonElement =
    SyncJson.encodeToJsonElement(CategoryData(serverId, label, WireTime.format(createdAt)))

fun PostEntity.toData(): JsonElement = SyncJson.encodeToJsonElement(
    PostData(
        slug = slug, title = title, summary = summary, bodyMd = bodyMd, categoryUid = categoryUid, tags = tags,
        status = status, doneAt = doneAt?.let(WireTime::format), contentChangedAt = WireTime.format(contentChangedAt),
        createdAt = WireTime.format(createdAt), updatedAt = WireTime.format(updatedAt), deletedAt = deletedAt?.let(WireTime::format),
    ),
)

fun NoteEntity.toData(): JsonElement = SyncJson.encodeToJsonElement(
    NoteData(
        postUid = postUid, blockIndex = blockIndex, blockHash = blockHash, anchorX = anchorX, anchorY = anchorY,
        refWidth = refWidth, tool = tool, color = color, width = width,
        strokes = SyncJson.decodeFromString(strokes), resolved = resolved,
        createdAt = WireTime.format(createdAt), updatedAt = WireTime.format(updatedAt),
    ),
)

fun QuestionEntity.toData(): JsonElement = SyncJson.encodeToJsonElement(
    QuestionData(
        postUid = postUid, type = type, difficulty = difficulty, question = question, choices = list(choicesJson),
        answerIndex = answerIndex, choiceExplanations = list(choiceExplanationsJson), acceptedAnswers = list(acceptedAnswersJson),
        modelAnswer = modelAnswer, rubric = list(rubricJson), explanation = explanation, sourceQuote = sourceQuote,
        sourceBlockIndex = sourceBlockIndex, postCheckedAt = WireTime.format(postCheckedAt), hidden = hidden,
        reviewStage = reviewStage, nextReviewOn = nextReviewOn?.let { LocalDate.ofEpochDay(it).toString() },
        inWrongNote = inWrongNote, correctStreak = correctStreak, lastResult = lastResult,
        lastAttemptedAt = lastAttemptedAt?.let(WireTime::format), createdAt = WireTime.format(createdAt),
        updatedAt = WireTime.format(updatedAt),
    ),
)

fun AttemptEntity.toData(): JsonElement =
    SyncJson.encodeToJsonElement(AttemptData(questionUid, result, answer, WireTime.format(attemptedAt)))
