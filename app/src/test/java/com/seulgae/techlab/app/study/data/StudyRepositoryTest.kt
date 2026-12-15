package com.seulgae.techlab.app.study.data

import com.seulgae.techlab.app.data.AppDatabase
import com.seulgae.techlab.app.post.PostForm
import com.seulgae.techlab.app.post.PostStatus
import com.seulgae.techlab.app.post.data.PostRepository
import com.seulgae.techlab.app.study.AttemptResult
import com.seulgae.techlab.app.study.QuestionDraft
import com.seulgae.techlab.app.testing.MutableClock
import com.seulgae.techlab.app.testing.memoryDb
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.SQLiteMode
import java.time.Instant
import java.time.LocalDate

/**
 * 문제·풀이 저장소: 만들기·풀이 큐·기록·요약·오답 노트·숨기기/지우기.
 *
 * @author 길태형
 * @version 1.0, 학습실
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
@SQLiteMode(SQLiteMode.Mode.LEGACY)
class StudyRepositoryTest {
    /* 2026-12-15 10:00 KST(화요일) */
    private val clock = MutableClock(Instant.parse("2026-12-15T01:00:00Z"))
    private lateinit var db: AppDatabase
    private lateinit var posts: PostRepository
    private lateinit var repo: StudyRepository

    private fun short(q: String) = QuestionDraft(
        type = "short", difficulty = "basic", question = q, acceptedAnswers = listOf("MVCC"), explanation = "해설",
        sourceQuote = "근거", sourceBlockIndex = 2,
    )

    private val choice = QuestionDraft(
        type = "choice", difficulty = "interview", question = "고르기", choices = listOf("가", "나", "다"), answerIndex = 1,
        choiceExplanations = listOf("a", "b", "c"), explanation = "해설",
    )

    private val essay = QuestionDraft(
        type = "essay", difficulty = "advanced", question = "설명", modelAnswer = "모범", rubric = listOf("기준"), explanation = "e",
    )

    private suspend fun post(slug: String, category: String = "DB"): String =
        posts.create(PostForm(slug, "제목 $slug", "", category, "", "본문 $slug", PostStatus.DONE)).getOrThrow().uid

    @Before
    fun setUp() {
        db = memoryDb()
        posts = PostRepository(db.postDao(), db, clock)
        repo = StudyRepository(db, clock)
    }

    @After
    fun tearDown() = db.close()

    @Test
    fun createdQuestionsComeBackInOrderWithPostAndFreshState() = runBlocking {
        val p = post("mvcc")
        repo.createAll(p, listOf(short("하나"), choice, essay))
        val list = repo.listForPost(p)
        assertEquals(listOf("하나", "고르기", "설명"), list.map { it.draft.question })
        assertEquals(listOf(short("하나"), choice, essay), list.map { it.draft })
        assertEquals("mvcc", list[0].postSlug)
        assertEquals("제목 mvcc", list[0].postTitle)
        assertEquals(0, list[0].reviewStage)
        assertFalse(list[0].stale)
        assertTrue(db.studyDao().getQuestion(list[0].uid)!!.dirty)
        val summary = repo.summary(null)
        assertEquals(3, summary.fresh)
        assertEquals(listOf(StudySet("mvcc", p, "제목 mvcc", PostStatus.DONE, 3, null, 0)), summary.sets)
    }

    @Test
    fun attemptMovesScheduleOnKoreanDateAndFeedsSummary() = runBlocking {
        val p = post("mvcc")
        repo.createAll(p, listOf(short("하나"), short("둘")))
        val (a, b) = repo.listForPost(p)
        /* 2026-12-15 23:30 KST = 14:30Z, 2026-12-16 00:30 KST = 15:30Z */
        clock.now = Instant.parse("2026-12-15T14:30:00Z")
        repo.recordAttempt(a.uid, AttemptResult.CORRECT, "mvcc")
        clock.now = Instant.parse("2026-12-15T15:30:00Z")
        repo.recordAttempt(b.uid, AttemptResult.WRONG, "모름")

        val after = repo.listForPost(p).associateBy { it.uid }
        assertEquals(LocalDate.of(2026, 12, 16), after.getValue(a.uid).nextReviewOn)
        assertEquals(LocalDate.of(2026, 12, 17), after.getValue(b.uid).nextReviewOn)
        assertTrue(after.getValue(b.uid).inWrongNote)
        assertEquals(AttemptResult.WRONG, after.getValue(b.uid).lastResult)

        val s = repo.summary(null)
        assertEquals(1, s.due) // a 의 복습일(16일)이 오늘(16일 KST)
        assertEquals(1, s.wrong)
        assertEquals(0, s.fresh)
        assertEquals(2, s.weekCount)
        assertEquals(0.5, s.weekAccuracy!!, 1e-9)
        assertEquals(2, s.streakDays)
        assertEquals(0.5, s.sets.single().accuracy!!, 1e-9)
        assertEquals(1, s.sets.single().due)
        assertEquals(listOf(a.uid), repo.queue(SolveMode.DUE, null, null).map { it.uid })
        assertEquals(listOf(b.uid), repo.queue(SolveMode.WRONG, null, null).map { it.uid })
        assertEquals(2, db.studyDao().attemptsFor(listOf(a.uid, b.uid)).size)
    }

    @Test
    fun hiddenDeletedAndDeletedPostQuestionsAreLeftOutEverywhere() = runBlocking {
        val p = post("live")
        val gone = post("gone")
        repo.createAll(p, listOf(short("보임"), short("숨김"), short("지움")))
        repo.createAll(gone, listOf(short("지운 글")))
        val byText = repo.listForPost(p).associateBy { it.draft.question }
        repo.setHidden(byText.getValue("숨김").uid, true)
        repo.delete(byText.getValue("지움").uid)
        posts.delete("gone")

        for (mode in listOf(SolveMode.NEW, SolveMode.MIX)) {
            assertEquals(mode.name, listOf("보임"), repo.queue(mode, null, null).map { it.draft.question })
        }
        assertEquals(listOf("보임"), repo.queue(SolveMode.POST, p, null).map { it.draft.question })
        assertEquals(listOf("보임", "숨김"), repo.listForPost(p).map { it.draft.question })
        val s = repo.summary(null)
        assertEquals(1, s.fresh)
        assertEquals(listOf(1), s.sets.map { it.count })
        assertTrue(db.studyDao().getQuestion(byText.getValue("지움").uid)!!.deletedAt != null)

        repo.deleteAllForPost(p)
        assertEquals(emptyList<Any>(), repo.listForPost(p))
        assertEquals(0, repo.summary(null).fresh)
    }

    @Test
    fun categoryFilterAndStaleAfterPostEdit() = runBlocking {
        val db1 = post("db1", "DB")
        val net = post("net", "네트워크")
        repo.createAll(db1, listOf(short("DB 문제")))
        repo.createAll(net, listOf(short("망 문제")))
        val netCategory = db.postDao().getLive("net")!!.post.categoryUid
        assertEquals(listOf("망 문제"), repo.queue(SolveMode.NEW, null, netCategory).map { it.draft.question })
        assertEquals(1, repo.summary(netCategory).fresh)

        clock.now = clock.now.plusSeconds(60)
        assertTrue(posts.update("db1", PostForm("db1", "제목 db1", "", "DB", "", "바뀐 본문", PostStatus.DONE)).isSuccess)
        val q = repo.listForPost(db1).single()
        assertTrue(q.stale)
        assertEquals(1, repo.summary(null).stale)
        repo.markChecked(q.uid)
        assertFalse(repo.listForPost(db1).single().stale)
    }

    @Test
    fun wrongNoteShowsLastAnswerAndCountAndCanBeRemoved() = runBlocking {
        val p = post("mvcc")
        repo.createAll(p, listOf(short("하나")))
        val q = repo.listForPost(p).single()
        repo.recordAttempt(q.uid, AttemptResult.WRONG, "첫 답")
        clock.now = clock.now.plusSeconds(10)
        repo.recordAttempt(q.uid, AttemptResult.PARTIAL, "둘째 답")
        val note = repo.wrongNote().single()
        assertEquals("둘째 답", note.lastAnswer)
        assertEquals(2, note.wrongCount)
        repo.removeFromWrongNote(q.uid)
        assertEquals(emptyList<Any>(), repo.wrongNote())
        assertNull(repo.queue(SolveMode.WRONG, null, null).firstOrNull())
    }
}
