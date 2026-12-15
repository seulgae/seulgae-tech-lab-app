package com.seulgae.techlab.app.study.ui

import com.seulgae.techlab.app.data.AppDatabase
import com.seulgae.techlab.app.post.PostForm
import com.seulgae.techlab.app.post.PostStatus
import com.seulgae.techlab.app.post.data.PostRepository
import com.seulgae.techlab.app.study.AttemptResult
import com.seulgae.techlab.app.study.QuestionDraft
import com.seulgae.techlab.app.study.data.SolveMode
import com.seulgae.techlab.app.study.data.StudyRepository
import com.seulgae.techlab.app.testing.MutableClock
import com.seulgae.techlab.app.testing.memoryDb
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import kotlinx.coroutines.withTimeout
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

/**
 * 풀이·문제 만들기 화면 상태: 채점, 기록, 결과, 다시 풀기 / 답변 읽기, 근거 블록, 선택 저장.
 *
 * @author 길태형
 * @version 1.0, 학습실
 */
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
@SQLiteMode(SQLiteMode.Mode.LEGACY)
class StudyViewModelsTest {
    private val clock = MutableClock()
    private lateinit var db: AppDatabase
    private lateinit var posts: PostRepository
    private lateinit var study: StudyRepository

    private val choice = QuestionDraft(
        type = "choice", difficulty = "interview", question = "고르기", choices = listOf("가", "나", "다"), answerIndex = 1, explanation = "해설",
    )
    private val short = QuestionDraft(type = "short", difficulty = "basic", question = "약자는?", acceptedAnswers = listOf("MVCC"), explanation = "해설")
    private val essay = QuestionDraft(type = "essay", difficulty = "advanced", question = "설명", modelAnswer = "모범", rubric = listOf("기준"), explanation = "e")

    @Before
    fun setUp() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
        db = memoryDb()
        posts = PostRepository(db.postDao(), db, clock)
        study = StudyRepository(db, clock)
    }

    @After
    fun tearDown() {
        db.close()
        Dispatchers.resetMain()
    }

    private suspend fun <T> await(read: () -> T, ok: (T) -> Boolean): T = withTimeout(3000) {
        while (!ok(read())) delay(10)
        read()
    }

    private suspend fun post(body: String = "본문"): String =
        posts.create(PostForm("mvcc", "MVCC", "", "DB", "", body, PostStatus.DONE)).getOrThrow().uid

    @Test
    fun solvesEachTypeRecordsOnNextAndRetriesMissed() = runBlocking {
        val p = post()
        study.createAll(p, listOf(choice, short, essay))
        val vm = SolveViewModel(study, SolveMode.POST, p, null, shuffle = { it })
        await({ vm.state.value.phase }) { it == SolvePhase.SOLVING }

        vm.choose(0)
        vm.submit()
        assertEquals(AttemptResult.WRONG, vm.state.value.outcome?.result)
        vm.next()
        await({ vm.state.value.index }) { it == 1 }
        assertEquals(1, study.wrongNote().size)

        assertFalse(vm.state.value.canSubmit)
        vm.type(" mvcc. ")
        vm.submit()
        assertEquals(AttemptResult.CORRECT, vm.state.value.outcome?.result)
        vm.next()
        await({ vm.state.value.index }) { it == 2 }

        vm.type("내 설명")
        vm.submit()
        assertNull(vm.state.value.outcome?.result)
        assertEquals("내 설명", vm.state.value.outcome?.answer)
        vm.grade(AttemptResult.PARTIAL)
        vm.next()
        await({ vm.state.value.phase }) { it == SolvePhase.DONE }
        assertEquals(listOf(AttemptResult.WRONG, AttemptResult.CORRECT, AttemptResult.PARTIAL), vm.state.value.results.map { it.result })

        vm.retryMissed()
        assertEquals(SolvePhase.SOLVING, vm.state.value.phase)
        assertEquals(listOf("고르기", "설명"), vm.state.value.questions.map { it.draft.question })
        assertEquals(emptyList<Any>(), vm.state.value.results)
    }

    @Test
    fun finishingOrStoppingAfterRecordingAsksForSync() = runBlocking {
        val p = post()
        study.createAll(p, listOf(short))
        var syncs = 0
        val vm = SolveViewModel(study, SolveMode.POST, p, null, shuffle = { it }, onRecorded = { syncs++ })
        await({ vm.state.value.phase }) { it == SolvePhase.SOLVING }
        var left = false
        vm.stop { left = true }
        await({ left }) { it }
        assertEquals(0, syncs)

        vm.type("MVCC")
        vm.submit()
        vm.next()
        await({ vm.state.value.phase }) { it == SolvePhase.DONE }
        assertEquals(1, syncs)
    }

    @Test
    fun shortOverrideCountsAsCorrectAndStopRecordsTheShownResult() = runBlocking {
        val p = post()
        study.createAll(p, listOf(short))
        val vm = SolveViewModel(study, SolveMode.POST, p, null, shuffle = { it })
        await({ vm.state.value.phase }) { it == SolvePhase.SOLVING }
        vm.type("MVC")
        vm.submit()
        assertEquals(AttemptResult.WRONG, vm.state.value.outcome?.result)
        vm.override()
        assertEquals(AttemptResult.CORRECT, vm.state.value.outcome?.result)
        assertTrue(vm.state.value.outcome!!.overridden)
        var left = false
        vm.stop { left = true }
        await({ left }) { it }
        assertEquals(AttemptResult.CORRECT, study.listForPost(p).single().lastResult)
    }

    @Test
    fun emptyQueueShowsEmpty() = runBlocking {
        post()
        val vm = SolveViewModel(study, SolveMode.DUE, null, null, shuffle = { it })
        assertEquals(SolvePhase.EMPTY, await({ vm.state.value.phase }) { it != SolvePhase.LOADING })
    }

    @Test
    fun generatorReadsAnswerFindsSourceAndSavesOnlySelected() = runBlocking {
        val p = post("# 제목\n\n트랜잭션 격리 수준은 네 가지입니다.\n\nMVCC 는 스냅샷을 읽습니다.\n")
        val vm = QuestionGeneratorViewModel(study, posts, "mvcc")
        await({ vm.state.value.post }) { it != null }
        assertTrue(vm.prompt().contains("제목: MVCC"))

        vm.setAnswer(
            "```json\n{\"questions\":[" +
                "{\"type\":\"short\",\"difficulty\":\"basic\",\"question\":\"약자는?\",\"answers\":[\"MVCC\"],\"explanation\":\"e\",\"source\":\"MVCC 는 스냅샷을 읽습니다.\"}," +
                "{\"type\":\"choice\",\"difficulty\":\"basic\",\"question\":\"틀린 것\",\"choices\":[\"a\",\"b\"],\"answer\":9,\"explanation\":\"e\"}" +
                "]}\n```",
        )
        vm.read()
        val items = vm.state.value.items
        assertEquals(2, items.size)
        assertTrue(items[0].selected)
        assertEquals(2, items[0].value!!.sourceBlockIndex)
        assertFalse(items[1].selected)
        vm.toggle(1)
        assertFalse(vm.state.value.items[1].selected)

        vm.save()
        await({ vm.state.value.savedCount }) { it != null }
        assertEquals(1, vm.state.value.savedCount)
        assertEquals(emptyList<Any>(), vm.state.value.items)
        assertEquals("", vm.state.value.answer)
        val saved = study.listForPost(p).single()
        assertEquals(2, saved.draft.sourceBlockIndex)
        await({ vm.state.value.existing }) { it.isNotEmpty() }
        assertTrue(vm.prompt().contains("## 이미 있는 문제 (이것과 겹치지 않게 내 주세요)\n- 약자는?"))
    }
}
