package com.seulgae.techlab.app.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable

private val TechLabColorScheme = darkColorScheme(
    primary = TechLabTokens.accent,
    onPrimary = TechLabTokens.accentInk,
    primaryContainer = TechLabTokens.paper2,
    onPrimaryContainer = TechLabTokens.ink,
    secondary = TechLabTokens.ink2,
    onSecondary = TechLabTokens.accentInk,
    secondaryContainer = TechLabTokens.line,
    onSecondaryContainer = TechLabTokens.ink,
    background = TechLabTokens.paper,
    onBackground = TechLabTokens.ink,
    surface = TechLabTokens.paper,
    onSurface = TechLabTokens.ink,
    surfaceVariant = TechLabTokens.paper2,
    onSurfaceVariant = TechLabTokens.ink2,
    surfaceContainer = TechLabTokens.paper2,
    surfaceContainerLow = TechLabTokens.paper2,
    surfaceContainerHigh = TechLabTokens.lineSoft,
    surfaceContainerHighest = TechLabTokens.line,
    outline = TechLabTokens.line,
    outlineVariant = TechLabTokens.lineSoft,
    error = TechLabTokens.danger,
    onError = TechLabTokens.accentInk,
)

private val TechLabShapes = Shapes(
    small = RoundedCornerShape(TechLabTokens.radius),
    medium = RoundedCornerShape(TechLabTokens.radius),
    large = RoundedCornerShape(TechLabTokens.radius),
)

/**
 * 연구소 공용 테마. 웹 기본과 같은 다크 흑백 테마다.
 *
 * @author 길태형
 * @version 1.0, 앱 뼈대
 */
@Composable
fun TechLabTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = TechLabColorScheme, typography = TechLabTypography, shapes = TechLabShapes, content = content)
}
