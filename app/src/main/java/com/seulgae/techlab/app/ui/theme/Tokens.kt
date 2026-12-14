package com.seulgae.techlab.app.ui.theme

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

/**
 * 웹 `frontend/src/styles/tokens.css` 의 다크 테마 토큰(흑백 모던).
 *
 * @author 길태형
 * @version 1.0, 앱 뼈대
 */
object TechLabTokens {
    val paper = Color(0xFF000000)
    val paper2 = Color(0xFF0A0A0A)
    val ink = Color(0xFFF5F5F5)
    val ink2 = Color(0xFF8A8A8A)
    val line = Color(0xFF262626)
    val lineSoft = Color(0xFF1A1A1A)
    val accent = Color(0xFFFFFFFF)
    val accentInk = Color(0xFF000000)
    val accentSoft = Color(0x14FFFFFF)
    val danger = Color(0xFFEF5350)
    val ok = Color(0xFF66BB6A)

    /** 모서리 */
    val radius = 8.dp
}
