package com.example.ui.theme

import android.app.Activity
import android.content.ContextWrapper
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import com.example.data.model.ThemeMode

@Immutable
data class LedgerExtendedColors(
    val income: Color,
    val incomeContainer: Color,
    val expense: Color,
    val expenseContainer: Color,
    val transfer: Color,
    val transferContainer: Color,
    val warning: Color,
    val positive: Color,
    val cardBorder: Color,
    val isDark: Boolean
)

val LocalLedgerColors = staticCompositionLocalOf {
    LedgerExtendedColors(
        income = IncomeBlueLight,
        incomeContainer = IncomeContainerLight,
        expense = ExpenseRedLight,
        expenseContainer = ExpenseContainerLight,
        transfer = TransferSlateLight,
        transferContainer = TransferContainerLight,
        warning = WarningAmberLight,
        positive = PositiveEmeraldLight,
        cardBorder = LightOutline,
        isDark = false
    )
}

private val AppShapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(14.dp),
    large = RoundedCornerShape(20.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

@Composable
fun RupeeLedgerTheme(
    themeId: String = AppThemeCatalog.DEFAULT_THEME_ID,
    themeMode: ThemeMode = ThemeMode.SYSTEM,
    fontId: String = AppFontCatalog.DEFAULT_FONT_ID,
    content: @Composable () -> Unit
) {
    val systemInDark = isSystemInDarkTheme()
    val wantDark = when (themeMode) {
        ThemeMode.DARK -> true
        ThemeMode.LIGHT -> false
        ThemeMode.SYSTEM -> systemInDark
    }
    val preset = remember(themeId, wantDark) {
        AppThemeCatalog.resolveThemeForMode(themeId = themeId, wantDark = wantDark)
    }
    val typography = remember(fontId) {
        buildAppTypography(AppFontCatalog.resolveFontFamily(fontId))
    }

    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            var ctx = view.context
            while (ctx is ContextWrapper && ctx !is Activity) {
                ctx = ctx.baseContext
            }
            val window = (ctx as? Activity)?.window
            if (window != null) {
                val controller = WindowCompat.getInsetsController(window, view)
                controller.isAppearanceLightStatusBars = !preset.isDark
                controller.isAppearanceLightNavigationBars = !preset.isDark
            }
        }
    }

    CompositionLocalProvider(LocalLedgerColors provides preset.extendedColors) {
        MaterialTheme(
            colorScheme = preset.colorScheme,
            typography = typography,
            shapes = AppShapes,
            content = content
        )
    }
}
