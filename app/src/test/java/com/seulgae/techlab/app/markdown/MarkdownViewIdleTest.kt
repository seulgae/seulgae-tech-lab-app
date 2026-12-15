package com.seulgae.techlab.app.markdown

import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import com.seulgae.techlab.app.markdown.ui.BlockRegistry
import com.seulgae.techlab.app.markdown.ui.MarkdownView
import com.seulgae.techlab.app.ui.theme.TechLabTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.SQLiteMode

/**
 * 필기 바탕(surface)을 잡지 않은 채 블록 위치를 알려도 화면이 멈춘다(위치를 모를 때 계속 다시 그리던 문제).
 *
 * @author 길태형
 * @version 1.0, 학습실
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
@SQLiteMode(SQLiteMode.Mode.LEGACY)
class MarkdownViewIdleTest {
    @get:Rule
    val compose = createComposeRule()

    @Test
    fun settlesWithoutSurface() {
        val doc = MdParser.parse("# 제목\n\n문단 하나\n\n- 목록\n")
        compose.setContent { TechLabTheme { MarkdownView(doc, BlockRegistry(), onLink = {}) } }
        compose.waitForIdle()
        compose.onNodeWithText("문단 하나").assertExists()
    }
}
