package com.seulgae.techlab.app.study.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Update
import java.time.Instant

/* 문제 + 글 정보(지운 문제·지운 글 제외) */
private const val ROW =
    "SELECT q.*, p.slug AS postSlug, p.title AS postTitle, p.contentChangedAt AS postContentChangedAt " +
        "FROM question q JOIN post p ON p.uid = q.postUid WHERE q.deletedAt IS NULL AND p.deletedAt IS NULL"

/* 풀이·요약 대상: 숨기지 않은 문제, 카테고리를 고르면 그 카테고리만 */
private const val LIVE_FILTER = " AND q.hidden = 0 AND (:category IS NULL OR p.categoryUid = :category)"

private const val LIVE_FROM =
    " FROM question q JOIN post p ON p.uid = q.postUid WHERE q.deletedAt IS NULL AND p.deletedAt IS NULL$LIVE_FILTER"

/**
 * 학습실 문제·풀이 기록 DAO. 조건·정렬은 서버 QuestionRepository·QuestionAttemptRepository 와 같다.
 *
 * @author 길태형
 * @version 1.0, 학습실
 */
@Dao
interface StudyDao {
    @Insert
    suspend fun insertQuestions(list: List<QuestionEntity>)

    @Update
    suspend fun updateQuestion(entity: QuestionEntity)

    @Insert
    suspend fun insertAttempt(entity: AttemptEntity)

    @Query("SELECT * FROM question WHERE uid = :uid")
    suspend fun getQuestion(uid: String): QuestionEntity?

    @Query("SELECT * FROM question WHERE postUid = :postUid AND deletedAt IS NULL")
    suspend fun liveForPost(postUid: String): List<QuestionEntity>

    /** 글별 문제집(숨긴 것 포함). */
    @Query("$ROW AND q.postUid = :postUid ORDER BY q.createdAt, q.uid")
    suspend fun listForPost(postUid: String): List<QuestionRow>

    @Query("$ROW AND q.uid = :uid")
    suspend fun row(uid: String): QuestionRow?

    @Query("$ROW$LIVE_FILTER AND q.nextReviewOn <= :today ORDER BY q.nextReviewOn, q.reviewStage, RANDOM() LIMIT :limit")
    suspend fun due(category: String?, today: Long, limit: Int): List<QuestionRow>

    @Query("$ROW$LIVE_FILTER AND q.inWrongNote = 1 ORDER BY q.lastAttemptedAt IS NOT NULL, q.lastAttemptedAt, q.createdAt LIMIT :limit")
    suspend fun wrong(category: String?, limit: Int): List<QuestionRow>

    @Query("$ROW$LIVE_FILTER AND q.reviewStage = 0 ORDER BY q.createdAt, q.uid LIMIT :limit")
    suspend fun fresh(category: String?, limit: Int): List<QuestionRow>

    @Query("$ROW$LIVE_FILTER ORDER BY RANDOM() LIMIT :limit")
    suspend fun mix(category: String?, limit: Int): List<QuestionRow>

    @Query("$ROW AND q.hidden = 0 AND q.postUid = :postUid ORDER BY q.createdAt, q.uid")
    suspend fun forPostQueue(postUid: String): List<QuestionRow>

    @Query("$ROW AND q.hidden = 0 AND q.inWrongNote = 1 ORDER BY q.lastAttemptedAt DESC, q.createdAt DESC")
    suspend fun wrongNote(): List<QuestionRow>

    @Query(
        "SELECT COALESCE(SUM(q.nextReviewOn <= :today), 0) AS due, COALESCE(SUM(q.inWrongNote), 0) AS wrong, " +
            "COALESCE(SUM(q.reviewStage = 0), 0) AS fresh, COALESCE(SUM(p.contentChangedAt > q.postCheckedAt), 0) AS stale$LIVE_FROM",
    )
    suspend fun counts(category: String?, today: Long): StudyCounts

    @Query(
        "SELECT COUNT(*) AS total, COALESCE(SUM(a.result = 'correct'), 0) AS correct, COALESCE(SUM(a.result = 'partial'), 0) AS partial " +
            "FROM question_attempt a JOIN question q ON q.uid = a.questionUid JOIN post p ON p.uid = q.postUid " +
            "WHERE a.attemptedAt >= :since AND q.deletedAt IS NULL AND p.deletedAt IS NULL$LIVE_FILTER",
    )
    suspend fun tallySince(category: String?, since: Instant): AttemptTally

    /** 연속 학습일 계산용 풀이 시각(지운 문제 기록 제외). */
    @Query(
        "SELECT a.attemptedAt FROM question_attempt a JOIN question q ON q.uid = a.questionUid " +
            "WHERE a.attemptedAt >= :since AND q.deletedAt IS NULL",
    )
    suspend fun attemptTimesSince(since: Instant): List<Instant>

    @Query(
        "SELECT p.slug AS slug, p.uid AS postUid, p.title AS title, p.status AS status, COUNT(*) AS count, " +
            "COALESCE(SUM(q.nextReviewOn <= :today), 0) AS due, COALESCE(SUM(a.correct), 0) AS correct, " +
            "COALESCE(SUM(a.partial), 0) AS partial, COALESCE(SUM(a.total), 0) AS attempts " +
            "FROM question q JOIN post p ON p.uid = q.postUid " +
            "LEFT JOIN (SELECT questionUid, SUM(result = 'correct') AS correct, SUM(result = 'partial') AS partial, " +
            "COUNT(*) AS total FROM question_attempt GROUP BY questionUid) a ON a.questionUid = q.uid " +
            "WHERE q.deletedAt IS NULL AND p.deletedAt IS NULL$LIVE_FILTER " +
            "GROUP BY p.uid ORDER BY MAX(q.createdAt) DESC, p.uid DESC",
    )
    suspend fun sets(category: String?, today: Long): List<StudySetRow>

    /** 문제들의 풀이 기록(최근 것 먼저). */
    @Query("SELECT * FROM question_attempt WHERE questionUid IN (:uids) ORDER BY attemptedAt DESC, uid DESC")
    suspend fun attemptsFor(uids: List<String>): List<AttemptEntity>
}
