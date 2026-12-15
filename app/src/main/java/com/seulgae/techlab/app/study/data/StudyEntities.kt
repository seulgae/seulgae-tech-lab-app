package com.seulgae.techlab.app.study.data

import androidx.room.ColumnInfo
import androidx.room.Embedded
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import java.time.Instant

/**
 * 학습실 문제 한 개(웹 tb_lab_question 과 같은 칸 + 동기화 칸). 목록 칸(보기·해설·인정 답·채점 기준)은 JSON 글자로 둔다.
 * 지우면 동기화를 위해 deletedAt 만 표시한다. 복습 상태도 웹처럼 이 행에 둔다.
 *
 * @author 길태형
 * @version 1.0, 학습실
 */
@Entity(tableName = "question", indices = [Index(value = ["postUid"]), Index(value = ["nextReviewOn"])])
data class QuestionEntity(
    @PrimaryKey val uid: String,
    val serverId: String?,
    val postUid: String,
    val type: String,
    val difficulty: String,
    val question: String,
    val choicesJson: String?,
    val answerIndex: Int?,
    val choiceExplanationsJson: String?,
    val acceptedAnswersJson: String?,
    val modelAnswer: String?,
    val rubricJson: String?,
    val explanation: String,
    val sourceQuote: String?,
    val sourceBlockIndex: Int?,
    /** 이 시각 뒤에 글 내용이 바뀌면 "확인 필요" */
    val postCheckedAt: Instant,
    val hidden: Boolean,
    val reviewStage: Int,
    /** 다음 복습일(한국 날짜의 epochDay), 안 풀었으면 null */
    val nextReviewOn: Long?,
    val inWrongNote: Boolean,
    val correctStreak: Int,
    val lastResult: String?,
    val lastAttemptedAt: Instant?,
    val createdAt: Instant,
    val updatedAt: Instant,
    val deletedAt: Instant?,
    val serverVersion: Long?,
    val dirty: Boolean,
)

/**
 * 풀이 기록 한 줄(풀 때마다 추가만 한다).
 *
 * @author 길태형
 * @version 1.0, 학습실
 */
@Entity(tableName = "question_attempt", indices = [Index(value = ["questionUid", "attemptedAt"]), Index(value = ["attemptedAt"])])
data class AttemptEntity(
    @PrimaryKey val uid: String,
    val questionUid: String,
    val result: String,
    val answer: String,
    val attemptedAt: Instant,
    val dirty: Boolean,
)

/** 문제 + 그 글의 주소·제목·내용 바뀐 시각. */
data class QuestionRow(
    @Embedded val q: QuestionEntity,
    @ColumnInfo(name = "postSlug") val postSlug: String,
    @ColumnInfo(name = "postTitle") val postTitle: String,
    @ColumnInfo(name = "postContentChangedAt") val postContentChangedAt: Instant,
)

/** 학습실 홈의 오늘 할 것 숫자. */
data class StudyCounts(val due: Int, val wrong: Int, val fresh: Int, val stale: Int)

/** 기간 안의 풀이 수. */
data class AttemptTally(val total: Int, val correct: Int, val partial: Int)

/** 글별 문제집 한 줄(집계 그대로). */
data class StudySetRow(
    val slug: String,
    val postUid: String,
    val title: String,
    val status: String,
    val count: Int,
    val due: Int,
    val correct: Int,
    val partial: Int,
    val attempts: Int,
)
