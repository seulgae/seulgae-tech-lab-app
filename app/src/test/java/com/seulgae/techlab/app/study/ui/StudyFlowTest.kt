package com.seulgae.techlab.app.study.ui

import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isEnabled
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.test.core.app.ApplicationProvider
import com.seulgae.techlab.app.TechLabApp
import com.seulgae.techlab.app.post.PostForm
import com.seulgae.techlab.app.post.PostStatus
import com.seulgae.techlab.app.study.AttemptResult
import com.seulgae.techlab.app.study.QuestionDraft
import com.seulgae.techlab.app.ui.TechLabNavHost
import com.seulgae.techlab.app.ui.theme.TechLabTheme
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.SQLiteMode

/**
 * 실제 앱 내비게이션으로 학습실을 한 바퀴 돈다: 홈 → 학습실 → 새 문제 풀기 → 채점 → 결과, 글 상세 → 문제 만들기.
 *
 * @author 길태형
 * @version 1.0, 학습실
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w411dp-h2000dp")
@SQLiteMode(SQLiteMode.Mode.LEGACY)
class StudyFlowTest {
    @get:Rule
    val compose = createComposeRule()

    private val container = ApplicationProvider.getApplicationContext<TechLabApp>().container

    private fun waitText(text: String) = compose.waitUntil(5000) { compose.onAllNodesWithText(text, substring = true).fetchSemanticsNodes().isNotEmpty() }

    @Test
    fun solveNewQuestionFromHomeAndOpenGenerator() {
        val postUid = runBlocking {
            val p = container.postRepository.create(PostForm("mvcc", "MVCC 정리", "", "DB", "", "MVCC 는 스냅샷을 읽습니다.", PostStatus.DONE)).getOrThrow()
            container.studyRepository.createAll(
                p.uid,
                listOf(QuestionDraft(type = "short", difficulty = "basic", question = "다중 버전 동시성 제어의 약자는?", acceptedAnswers = listOf("MVCC"), explanation = "해설입니다")),
            )
            p.uid
        }
        compose.setContent { TechLabTheme { TechLabNavHost() } }

        compose.onNodeWithText("학습실").performClick()
        waitText("아직 한 번도 안 푼 문제")
        compose.onNodeWithText("MVCC 정리").assertExists()
        /* 새 문제 줄이 강조된 첫 풀기 버튼이다(오늘 복습·오답은 0) */
        compose.onAllNodes(hasText("풀기") and isEnabled()).onFirst().performClick()
        waitText("다중 버전 동시성 제어의 약자는?")
        compose.onNode(hasSetTextAction()).performTextInput(" mvcc ")
        compose.onNodeWithText("제출").performClick()
        waitText("맞았습니다")
        compose.onNodeWithText("해설입니다").assertExists()
        compose.onNodeWithText("결과 보기").performScrollTo().performClick()
        waitText("다 풀었습니다")
        compose.onNodeWithText("맞음 1 · 일부 0 · 틀림 0").assertExists()
        assertEquals(AttemptResult.CORRECT, runBlocking { container.studyRepository.listForPost(postUid).single().lastResult })

        /* 학습실로 돌아오면 숫자가 다시 세어진다 */
        compose.onNodeWithText("학습실로").performClick()
        waitText("정답률 100%")
        compose.onNodeWithContentDescription("뒤로").performClick()

        /* 글 상세 → 더보기 → 문제 만들기 */
        compose.onNode(hasText("MVCC 정리")).performClick()
        waitText("MVCC 는 스냅샷을 읽습니다.")
        compose.onNodeWithContentDescription("더보기").performClick()
        compose.onNodeWithText("문제 만들기").performClick()
        waitText("① 조건")
        compose.onNodeWithText("프롬프트 복사").assertExists()
    }
}
