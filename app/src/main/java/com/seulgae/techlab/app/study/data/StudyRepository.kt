package com.seulgae.techlab.app.study.data

import androidx.room.withTransaction
import com.seulgae.techlab.app.data.AppDatabase
import com.seulgae.techlab.app.post.PostStatus
import com.seulgae.techlab.app.study.AttemptResult
import com.seulgae.techlab.app.study.QuestionDraft
import com.seulgae.techlab.app.study.ReviewSchedule
import com.seulgae.techlab.app.study.ReviewState
import com.seulgae.techlab.app.study.StudyStats
import kotlinx.serialization.json.Json
import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import java.util.UUID

/** 풀이 모드(웹 mode 값과 같음). */
enum class SolveMode(val code: String, val label: String) {
    DUE("due", "오늘 복습"),
    WRONG("wrong", "오답 다시"),
    NEW("new", "새 문제"),
    MIX("mix", "섞어 풀기"),
    POST("post", "글 문제집"),
    ;

    companion object {
        fun fromCode(code: String?): SolveMode = entries.firstOrNull { it.code == code } ?: MIX
    }
}

/** 화면에 쓰는 문제 한 개(내용 + 글 + 복습 상태). */
data class StudyQuestion(
    val uid: String,
    val postUid: String,
    val postSlug: String,
    val postTitle: String,
    val draft: QuestionDraft,
    val hidden: Boolean,
    val reviewStage: Int,
    val nextReviewOn: LocalDate?,
    val inWrongNote: Boolean,
    val correctStreak: Int,
    val lastResult: AttemptResult?,
    val lastAttemptedAt: Instant?,
    /** 문제를 만든(확인한) 뒤 글 내용이 바뀜 */
    val stale: Boolean,
)

/** 글별 문제집 한 줄. */
data class StudySet(
    val slug: String,
    val postUid: String,
    val title: String,
    val status: PostStatus,
    val count: Int,
    val accuracy: Double?,
    val due: Int,
)

/** 학습실 홈 숫자. */
data class StudySummary(
    val due: Int,
    val wrong: Int,
    val fresh: Int,
    val stale: Int,
    val weekCount: Int,
    val weekAccuracy: Double?,
    val streakDays: Int,
    val sets: List<StudySet>,
)

/** 오답 노트 한 줄. */
data class WrongItem(val question: StudyQuestion, val lastAnswer: String?, val wrongCount: Int)

/**
 * 학습실 저장소(서버 QuestionService·StudyService 를 폰에서). 바꾼 행은 dirty 로 표시해 동기화 때 올린다.
 *
 * @author 길태형
 * @version 1.0, 학습실
 */
class StudyRepository(private val db: AppDatabase, private val clock: Clock) {
    private val dao = db.studyDao()

    private fun today(): LocalDate = ReviewSchedule.today(clock)

    /** 검사를 마친 문제들을 한 글에 저장한다(만든 순서를 지키려고 1ms 씩 띄운다). */
    suspend fun createAll(postUid: String, drafts: List<QuestionDraft>) {
        val now = clock.instant()
        dao.insertQuestions(
            drafts.mapIndexed { i, d ->
                val at = now.plusMillis(i.toLong())
                QuestionEntity(
                    uid = UUID.randomUUID().toString(), serverId = null, postUid = postUid,
                    type = d.type, difficulty = d.difficulty, question = d.question,
                    choicesJson = d.choices?.let(::encode), answerIndex = d.answerIndex,
                    choiceExplanationsJson = d.choiceExplanations?.let(::encode),
                    acceptedAnswersJson = d.acceptedAnswers?.let(::encode), modelAnswer = d.modelAnswer,
                    rubricJson = d.rubric?.let(::encode), explanation = d.explanation,
                    sourceQuote = d.sourceQuote, sourceBlockIndex = d.sourceBlockIndex,
                    postCheckedAt = now, hidden = false, reviewStage = 0, nextReviewOn = null, inWrongNote = false,
                    correctStreak = 0, lastResult = null, lastAttemptedAt = null,
                    createdAt = at, updatedAt = at, deletedAt = null, serverVersion = null, dirty = true,
                )
            },
        )
    }

    /** 글별 문제집(숨긴 것 포함, 만든 순서). */
    suspend fun listForPost(postUid: String): List<StudyQuestion> = dao.listForPost(postUid).map { it.toQuestion() }

    /** 풀 문제(최대 [MAX_QUEUE]개, 글 문제집은 전부). */
    suspend fun queue(mode: SolveMode, postUid: String?, categoryUid: String?): List<StudyQuestion> {
        val rows = when (mode) {
            SolveMode.DUE -> dao.due(categoryUid, today().toEpochDay(), MAX_QUEUE)
            SolveMode.WRONG -> dao.wrong(categoryUid, MAX_QUEUE)
            SolveMode.NEW -> dao.fresh(categoryUid, MAX_QUEUE)
            SolveMode.MIX -> dao.mix(categoryUid, MAX_QUEUE)
            SolveMode.POST -> dao.forPostQueue(requireNotNull(postUid) { "post 모드에는 글이 필요합니다." })
        }
        return rows.map { it.toQuestion() }
    }

    /** 풀이 결과를 복습 상태에 반영하고 기록을 한 줄 더한다(한 트랜잭션). */
    suspend fun recordAttempt(questionUid: String, result: AttemptResult, answer: String) {
        db.withTransaction {
            val q = dao.getQuestion(questionUid)?.takeIf { it.deletedAt == null } ?: throw IllegalStateException("문제를 찾을 수 없습니다.")
            val now = clock.instant()
            val current = ReviewState(q.reviewStage, q.nextReviewOn?.let(LocalDate::ofEpochDay), q.inWrongNote, q.correctStreak)
            val next = ReviewSchedule.apply(current, result, ReviewSchedule.dayOf(now))
            dao.updateQuestion(
                q.copy(
                    reviewStage = next.stage, nextReviewOn = next.nextReviewOn?.toEpochDay(), inWrongNote = next.inWrongNote,
                    correctStreak = next.correctStreak, lastResult = result.code, lastAttemptedAt = now,
                    updatedAt = now, dirty = true,
                ),
            )
            dao.insertAttempt(AttemptEntity(UUID.randomUUID().toString(), questionUid, result.code, answer, now, dirty = true))
        }
    }

    /** 학습실 홈 숫자(연속일은 카테고리와 상관없이 전체). */
    suspend fun summary(categoryUid: String?): StudySummary {
        val today = today()
        val counts = dao.counts(categoryUid, today.toEpochDay())
        val weekStart = StudyStats.weekStart(today).atStartOfDay(ReviewSchedule.ZONE).toInstant()
        val week = dao.tallySince(categoryUid, weekStart)
        val since = today.minusDays(STREAK_LOOKBACK_DAYS).atStartOfDay(ReviewSchedule.ZONE).toInstant()
        val days = dao.attemptTimesSince(since).map(ReviewSchedule::dayOf)
        val sets = dao.sets(categoryUid, today.toEpochDay()).map {
            StudySet(it.slug, it.postUid, it.title, PostStatus.fromCode(it.status), it.count,
                StudyStats.accuracy(it.correct, it.partial, it.attempts), it.due)
        }
        return StudySummary(
            due = counts.due, wrong = counts.wrong, fresh = counts.fresh, stale = counts.stale,
            weekCount = week.total, weekAccuracy = StudyStats.accuracy(week.correct, week.partial, week.total),
            streakDays = StudyStats.streak(days, today), sets = sets,
        )
    }

    /** 오답 노트(최근에 푼 것 먼저) + 마지막 내 답·틀린(일부 포함) 횟수. */
    suspend fun wrongNote(): List<WrongItem> {
        val questions = dao.wrongNote().map { it.toQuestion() }
        if (questions.isEmpty()) return emptyList()
        val attempts = dao.attemptsFor(questions.map { it.uid }).groupBy { it.questionUid }
        return questions.map { q ->
            val mine = attempts[q.uid].orEmpty()
            WrongItem(q, mine.firstOrNull()?.answer, mine.count { it.result != AttemptResult.CORRECT.code })
        }
    }

    suspend fun setHidden(uid: String, hidden: Boolean) = change(uid) { it.copy(hidden = hidden) }

    /** "지금 글과 맞음": 확인 필요 표시를 지운다. */
    suspend fun markChecked(uid: String) = change(uid) { it.copy(postCheckedAt = clock.instant()) }

    /** 오답 노트에서 뺀다(넣기는 틀렸을 때만). */
    suspend fun removeFromWrongNote(uid: String) = change(uid) { it.copy(inWrongNote = false) }

    /** 지운다(동기화를 위해 표시만). */
    suspend fun delete(uid: String) = change(uid) { it.copy(deletedAt = clock.instant()) }

    /** 한 글의 문제를 모두 지운다. 지운 개수. */
    suspend fun deleteAllForPost(postUid: String): Int = db.withTransaction {
        val now = clock.instant()
        val live = dao.liveForPost(postUid)
        live.forEach { dao.updateQuestion(it.copy(deletedAt = now, updatedAt = now, dirty = true)) }
        live.size
    }

    private suspend fun change(uid: String, edit: (QuestionEntity) -> QuestionEntity) {
        val q = dao.getQuestion(uid)?.takeIf { it.deletedAt == null } ?: return
        dao.updateQuestion(edit(q).copy(updatedAt = clock.instant(), dirty = true))
    }

    private fun QuestionRow.toQuestion() = StudyQuestion(
        uid = q.uid, postUid = q.postUid, postSlug = postSlug, postTitle = postTitle,
        draft = QuestionDraft(
            type = q.type, difficulty = q.difficulty, question = q.question,
            choices = q.choicesJson?.let(::decode), answerIndex = q.answerIndex,
            choiceExplanations = q.choiceExplanationsJson?.let(::decode),
            acceptedAnswers = q.acceptedAnswersJson?.let(::decode), modelAnswer = q.modelAnswer,
            rubric = q.rubricJson?.let(::decode), explanation = q.explanation,
            sourceQuote = q.sourceQuote, sourceBlockIndex = q.sourceBlockIndex,
        ),
        hidden = q.hidden, reviewStage = q.reviewStage, nextReviewOn = q.nextReviewOn?.let(LocalDate::ofEpochDay),
        inWrongNote = q.inWrongNote, correctStreak = q.correctStreak,
        lastResult = q.lastResult?.let(AttemptResult::from), lastAttemptedAt = q.lastAttemptedAt,
        stale = postContentChangedAt.isAfter(q.postCheckedAt),
    )

    companion object {
        /** 한 번에 푸는 최대 문제 수(웹과 같음) */
        const val MAX_QUEUE = 20

        /* 연속 학습일을 셀 때 보는 날 수(서버와 같이 400일) */
        private const val STREAK_LOOKBACK_DAYS = 400L

        private fun encode(list: List<String>): String = Json.encodeToString(list)

        private fun decode(raw: String): List<String> = Json.decodeFromString(raw)
    }
}
