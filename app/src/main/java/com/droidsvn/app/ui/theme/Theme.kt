package com.droidsvn.app.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import com.droidsvn.app.model.ThemeMode

// Brand colors matching DroidSVN icon: Subversion Slate Blue + Android Emerald Green
val SvnBluePrimary = Color(0xFF1E4E79)
val SvnBlueLight = Color(0xFF3A7BB8)
val SvnBlueDark = Color(0xFF132D47)
val AndroidGreenAccent = Color(0xFF3DDC84)
val AndroidGreenDeep = Color(0xFF1B8A4E)

private val LightColors = lightColorScheme(
    primary = SvnBluePrimary,
    onPrimary = Color.White,
    primaryContainer = Color(0xFFD6E7FA),
    onPrimaryContainer = Color(0xFF0A243D),
    secondary = AndroidGreenDeep,
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFC8F7DB),
    onSecondaryContainer = Color(0xFF06391D),
    tertiary = Color(0xFF5A5B7E),
    onTertiary = Color.White,
    background = Color(0xFFF6F8FB),
    onBackground = Color(0xFF131B24),
    surface = Color(0xFFFFFFFF),
    onSurface = Color(0xFF131B24),
    surfaceVariant = Color(0xFFE7EEF6),
    onSurfaceVariant = Color(0xFF425163),
    outline = Color(0xFFC0CDDB),
    error = Color(0xFFDC2626),
    onError = Color.White
)

private val DarkColors = darkColorScheme(
    primary = Color(0xFF7CB7F0),
    onPrimary = Color(0xFF072440),
    primaryContainer = Color(0xFF183C60),
    onPrimaryContainer = Color(0xFFD6E7FA),
    secondary = AndroidGreenAccent,
    onSecondary = Color(0xFF042B16),
    secondaryContainer = Color(0xFF104F2C),
    onSecondaryContainer = Color(0xFFC8F7DB),
    tertiary = Color(0xFFC3C4EC),
    onTertiary = Color(0xFF282A4A),
    background = Color(0xFF0E141B),
    onBackground = Color(0xFFE5EDF5),
    surface = Color(0xFF151E28),
    onSurface = Color(0xFFE5EDF5),
    surfaceVariant = Color(0xFF1F2B38),
    onSurfaceVariant = Color(0xFFA8B7C9),
    outline = Color(0xFF39495B),
    error = Color(0xFFF87171),
    onError = Color(0xFF450A0A)
)

@Immutable
data class SvnSemanticColors(
    val statusNormal: Color,
    val statusModified: Color,
    val statusAdded: Color,
    val statusDeleted: Color,
    val statusConflicted: Color,
    val statusUnversioned: Color,
    val statusIgnored: Color,
    val statusReplaced: Color,
    val statusLocked: Color,
    val diffAddedBg: Color,
    val diffAddedText: Color,
    val diffRemovedBg: Color,
    val diffRemovedText: Color,
    val diffHunkBg: Color,
    val diffHunkText: Color,
    val winMergeModifiedBg: Color,
    val winMergeModifiedInlineBg: Color,
    val winMergeEmptySlotBg: Color
)

private val LightSemanticColors = SvnSemanticColors(
    statusNormal = Color(0xFF16A34A),
    statusModified = Color(0xFFDC2626),
    statusAdded = Color(0xFF2563EB),
    statusDeleted = Color(0xFFB91C1C),
    statusConflicted = Color(0xFFD97706),
    statusUnversioned = Color(0xFF64748B),
    statusIgnored = Color(0xFF94A3B8),
    statusReplaced = Color(0xFF7C3AED),
    statusLocked = Color(0xFFB45309),
    diffAddedBg = Color(0xFFE6F8EC),
    diffAddedText = Color(0xFF116329),
    diffRemovedBg = Color(0xFFFCE8E8),
    diffRemovedText = Color(0xFFA40E26),
    diffHunkBg = Color(0xFFE8F1FC),
    diffHunkText = Color(0xFF1E4E79),
    winMergeModifiedBg = Color(0xFFFEF3C7),
    winMergeModifiedInlineBg = Color(0xFFFCD34D),
    winMergeEmptySlotBg = Color(0xFFECEFF4)
)

private val DarkSemanticColors = SvnSemanticColors(
    statusNormal = Color(0xFF4ADE80),
    statusModified = Color(0xFFF87171),
    statusAdded = Color(0xFF60A5FA),
    statusDeleted = Color(0xFFEF4444),
    statusConflicted = Color(0xFFFBBF24),
    statusUnversioned = Color(0xFF94A3B8),
    statusIgnored = Color(0xFF64748B),
    statusReplaced = Color(0xFFA78BFA),
    statusLocked = Color(0xFFF59E0B),
    diffAddedBg = Color(0xFF123020),
    diffAddedText = Color(0xFF7CE8A5),
    diffRemovedBg = Color(0xFF3A161B),
    diffRemovedText = Color(0xFFFFA3A8),
    diffHunkBg = Color(0xFF162C46),
    diffHunkText = Color(0xFF8CC5FF),
    winMergeModifiedBg = Color(0xFF3B2F12),
    winMergeModifiedInlineBg = Color(0xFF785712),
    winMergeEmptySlotBg = Color(0xFF1B232E)
)

val LocalSvnColors = staticCompositionLocalOf { LightSemanticColors }

@Composable
fun DroidSvnTheme(
    themeMode: ThemeMode = ThemeMode.SYSTEM,
    content: @Composable () -> Unit
) {
    val isDark = when (themeMode) {
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
    }

    val colorScheme = if (isDark) DarkColors else LightColors
    val semanticColors = if (isDark) DarkSemanticColors else LightSemanticColors

    CompositionLocalProvider(LocalSvnColors provides semanticColors) {
        MaterialTheme(
            colorScheme = colorScheme,
            content = content
        )
    }
}
