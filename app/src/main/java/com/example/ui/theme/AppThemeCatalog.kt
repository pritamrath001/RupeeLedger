package com.example.ui.theme

import androidx.compose.material3.ColorScheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.ui.graphics.Color

data class AppThemePreset(
    val id: String,
    val name: String,
    val subtitle: String,
    val isDark: Boolean,
    val colorScheme: ColorScheme,
    val extendedColors: LedgerExtendedColors
)

/**
 * 12 eye-comfortable, professional in-app themes (8 soft-glare Light palettes + 4 low-blue-light Dark palettes).
 * Switching themes applies strictly inside RupeeLedger.
 */
object AppThemeCatalog {

    const val DEFAULT_THEME_ID = "heritage_teal"

    val allThemes: List<AppThemePreset> = listOf(
        // 1. Warm Ivory & Heritage Teal (Default)
        AppThemePreset(
            id = "heritage_teal",
            name = "Heritage Teal",
            subtitle = "Warm ivory & deep teal",
            isDark = false,
            colorScheme = lightColorScheme(
                primary = Color(0xFF155E63),
                onPrimary = Color(0xFFFAFDFD),
                primaryContainer = Color(0xFFD6ECEB),
                onPrimaryContainer = Color(0xFF0A373A),
                secondary = Color(0xFF2B5F8A),
                onSecondary = Color(0xFFFAFDFD),
                secondaryContainer = Color(0xFFDFECF7),
                onSecondaryContainer = Color(0xFF13334D),
                background = Color(0xFFF6F5F1),
                onBackground = Color(0xFF1C242B),
                surface = Color(0xFFFDFCFA),
                onSurface = Color(0xFF1C242B),
                surfaceVariant = Color(0xFFECEAE3),
                onSurfaceVariant = Color(0xFF5A6570),
                surfaceContainerLowest = Color(0xFFF9F8F4),
                surfaceContainerLow = Color(0xFFF2F0EA),
                surfaceContainer = Color(0xFFECE9E2),
                surfaceContainerHigh = Color(0xFFE5E2DA),
                outline = Color(0xFFDFDCD3),
                outlineVariant = Color(0xFFDFDCD3),
                error = Color(0xFFC84B4B),
                onError = Color(0xFFFAFDFD)
            ),
            extendedColors = lightExtended(outline = Color(0xFFDFDCD3))
        ),

        // 2. Sapphire Executive
        AppThemePreset(
            id = "sapphire_executive",
            name = "Sapphire Executive",
            subtitle = "Crisp mist & royal blue",
            isDark = false,
            colorScheme = lightColorScheme(
                primary = Color(0xFF1D4E89),
                onPrimary = Color(0xFFFFFFFF),
                primaryContainer = Color(0xFFD8E6F8),
                onPrimaryContainer = Color(0xFF0E2A4D),
                secondary = Color(0xFF2F6F7E),
                onSecondary = Color(0xFFFFFFFF),
                secondaryContainer = Color(0xFFDCEFF3),
                onSecondaryContainer = Color(0xFF133A43),
                background = Color(0xFFF3F6FA),
                onBackground = Color(0xFF16202C),
                surface = Color(0xFFFBFCFE),
                onSurface = Color(0xFF16202C),
                surfaceVariant = Color(0xFFE6ECF4),
                onSurfaceVariant = Color(0xFF536274),
                surfaceContainerLowest = Color(0xFFF7F9FC),
                surfaceContainerLow = Color(0xFFEEF2F8),
                surfaceContainer = Color(0xFFE6ECF4),
                surfaceContainerHigh = Color(0xFFDEE6F0),
                outline = Color(0xFFD4DFEC),
                outlineVariant = Color(0xFFD4DFEC),
                error = Color(0xFFC84B4B),
                onError = Color(0xFFFFFFFF)
            ),
            extendedColors = lightExtended(outline = Color(0xFFD4DFEC))
        ),

        // 3. Botanical Sage
        AppThemePreset(
            id = "botanical_sage",
            name = "Botanical Sage",
            subtitle = "Soft sage & forest green",
            isDark = false,
            colorScheme = lightColorScheme(
                primary = Color(0xFF2D6A4F),
                onPrimary = Color(0xFFF9FCF9),
                primaryContainer = Color(0xFFD8EFE2),
                onPrimaryContainer = Color(0xFF123726),
                secondary = Color(0xFF4F772D),
                onSecondary = Color(0xFFFFFFFF),
                secondaryContainer = Color(0xFFE4F0D7),
                onSecondaryContainer = Color(0xFF243B11),
                background = Color(0xFFF4F7F4),
                onBackground = Color(0xFF1B2821),
                surface = Color(0xFFFBFCFB),
                onSurface = Color(0xFF1B2821),
                surfaceVariant = Color(0xFFE7EFE8),
                onSurfaceVariant = Color(0xFF55685C),
                surfaceContainerLowest = Color(0xFFF7FAF7),
                surfaceContainerLow = Color(0xFFEDF3EE),
                surfaceContainer = Color(0xFFE6EEE7),
                surfaceContainerHigh = Color(0xFFDDE7DF),
                outline = Color(0xFFD3E0D6),
                outlineVariant = Color(0xFFD3E0D6),
                error = Color(0xFFC84B4B),
                onError = Color(0xFFFFFFFF)
            ),
            extendedColors = lightExtended(outline = Color(0xFFD3E0D6))
        ),

        // 4. Warm Sandstone
        AppThemePreset(
            id = "warm_sandstone",
            name = "Warm Sandstone",
            subtitle = "Desert linen & espresso",
            isDark = false,
            colorScheme = lightColorScheme(
                primary = Color(0xFF8C5327),
                onPrimary = Color(0xFFFFFBF7),
                primaryContainer = Color(0xFFF5E3D3),
                onPrimaryContainer = Color(0xFF47260D),
                secondary = Color(0xFF5D6B59),
                onSecondary = Color(0xFFFFFFFF),
                secondaryContainer = Color(0xFFE6ECE4),
                onSecondaryContainer = Color(0xFF283226),
                background = Color(0xFFF8F4EE),
                onBackground = Color(0xFF2A211B),
                surface = Color(0xFFFDFBF8),
                onSurface = Color(0xFF2A211B),
                surfaceVariant = Color(0xFFEFE7DC),
                onSurfaceVariant = Color(0xFF6B5D51),
                surfaceContainerLowest = Color(0xFFFAF7F2),
                surfaceContainerLow = Color(0xFFF3ECE2),
                surfaceContainer = Color(0xFFECE3D6),
                surfaceContainerHigh = Color(0xFFE5DACB),
                outline = Color(0xFFE2D7C8),
                outlineVariant = Color(0xFFE2D7C8),
                error = Color(0xFFC84B4B),
                onError = Color(0xFFFFFFFF)
            ),
            extendedColors = lightExtended(outline = Color(0xFFE2D7C8))
        ),

        // 5. Serene Lavender
        AppThemePreset(
            id = "serene_lavender",
            name = "Serene Lavender",
            subtitle = "Soft pearl & royal indigo",
            isDark = false,
            colorScheme = lightColorScheme(
                primary = Color(0xFF54478C),
                onPrimary = Color(0xFFFCFBFF),
                primaryContainer = Color(0xFFE6E1F8),
                onPrimaryContainer = Color(0xFF261E47),
                secondary = Color(0xFF3A6EA5),
                onSecondary = Color(0xFFFFFFFF),
                secondaryContainer = Color(0xFFDFECF8),
                onSecondaryContainer = Color(0xFF173554),
                background = Color(0xFFF6F5FA),
                onBackground = Color(0xFF201D2E),
                surface = Color(0xFFFDFCFE),
                onSurface = Color(0xFF201D2E),
                surfaceVariant = Color(0xFFECE9F5),
                onSurfaceVariant = Color(0xFF5E5973),
                surfaceContainerLowest = Color(0xFFF9F8FC),
                surfaceContainerLow = Color(0xFFF1EFF8),
                surfaceContainer = Color(0xFFEBE8F4),
                surfaceContainerHigh = Color(0xFFE3DFEF),
                outline = Color(0xFFDDD8EC),
                outlineVariant = Color(0xFFDDD8EC),
                error = Color(0xFFC84B4B),
                onError = Color(0xFFFFFFFF)
            ),
            extendedColors = lightExtended(outline = Color(0xFFDDD8EC))
        ),

        // 6. Muted Rose Quartz
        AppThemePreset(
            id = "rose_quartz",
            name = "Rose Quartz",
            subtitle = "Blush ivory & plum rose",
            isDark = false,
            colorScheme = lightColorScheme(
                primary = Color(0xFF9B4058),
                onPrimary = Color(0xFFFFFBFC),
                primaryContainer = Color(0xFFF7DFE5),
                onPrimaryContainer = Color(0xFF4D1927),
                secondary = Color(0xFF5E548E),
                onSecondary = Color(0xFFFFFFFF),
                secondaryContainer = Color(0xFFE8E4F7),
                onSecondaryContainer = Color(0xFF282245),
                background = Color(0xFFFAF5F6),
                onBackground = Color(0xFF2C1E22),
                surface = Color(0xFFFEFCFC),
                onSurface = Color(0xFF2C1E22),
                surfaceVariant = Color(0xFFF2E7E9),
                onSurfaceVariant = Color(0xFF6F5B61),
                surfaceContainerLowest = Color(0xFFFCF8F9),
                surfaceContainerLow = Color(0xFFF6ECEE),
                surfaceContainer = Color(0xFFF0E4E7),
                surfaceContainerHigh = Color(0xFFE9DBDF),
                outline = Color(0xFFE6D6DA),
                outlineVariant = Color(0xFFE6D6DA),
                error = Color(0xFFC84B4B),
                onError = Color(0xFFFFFFFF)
            ),
            extendedColors = lightExtended(outline = Color(0xFFE6D6DA))
        ),

        // 7. Amber Gold Ledger
        AppThemePreset(
            id = "amber_gold",
            name = "Amber Ledger",
            subtitle = "Parchment & warm ochre",
            isDark = false,
            colorScheme = lightColorScheme(
                primary = Color(0xFF9A6700),
                onPrimary = Color(0xFFFFFDF8),
                primaryContainer = Color(0xFFF9EBC8),
                onPrimaryContainer = Color(0xFF452D00),
                secondary = Color(0xFF2B6CB0),
                onSecondary = Color(0xFFFFFFFF),
                secondaryContainer = Color(0xFFDDECF9),
                onSecondaryContainer = Color(0xFF143559),
                background = Color(0xFFF9F6EE),
                onBackground = Color(0xFF282319),
                surface = Color(0xFFFEFCF7),
                onSurface = Color(0xFF282319),
                surfaceVariant = Color(0xFFF0EADA),
                onSurfaceVariant = Color(0xFF6A614D),
                surfaceContainerLowest = Color(0xFFFCF9F2),
                surfaceContainerLow = Color(0xFFF4EFE2),
                surfaceContainer = Color(0xFFEEE8D8),
                surfaceContainerHigh = Color(0xFFE7DFCB),
                outline = Color(0xFFE4DBC6),
                outlineVariant = Color(0xFFE4DBC6),
                error = Color(0xFFC84B4B),
                onError = Color(0xFFFFFFFF)
            ),
            extendedColors = lightExtended(outline = Color(0xFFE4DBC6))
        ),

        // 8. Nordic Slate Minimal
        AppThemePreset(
            id = "nordic_slate",
            name = "Nordic Slate",
            subtitle = "Calm glacier & graphite",
            isDark = false,
            colorScheme = lightColorScheme(
                primary = Color(0xFF334155),
                onPrimary = Color(0xFFF8FAFC),
                primaryContainer = Color(0xFFE2E8F0),
                onPrimaryContainer = Color(0xFF0F172A),
                secondary = Color(0xFF0F766E),
                onSecondary = Color(0xFFFFFFFF),
                secondaryContainer = Color(0xFFD2F1EE),
                onSecondaryContainer = Color(0xFF073B37),
                background = Color(0xFFF4F5F7),
                onBackground = Color(0xFF1A202C),
                surface = Color(0xFFFCFDFF),
                onSurface = Color(0xFF1A202C),
                surfaceVariant = Color(0xFFE8ECF1),
                onSurfaceVariant = Color(0xFF566170),
                surfaceContainerLowest = Color(0xFFF7F8FA),
                surfaceContainerLow = Color(0xFFEDF0F4),
                surfaceContainer = Color(0xFFE6EAF0),
                surfaceContainerHigh = Color(0xFFDEE3EB),
                outline = Color(0xFFD5DCE4),
                outlineVariant = Color(0xFFD5DCE4),
                error = Color(0xFFC84B4B),
                onError = Color(0xFFFFFFFF)
            ),
            extendedColors = lightExtended(outline = Color(0xFFD5DCE4))
        ),

        // 9. Midnight Obsidian (Dark)
        AppThemePreset(
            id = "midnight_obsidian",
            name = "Midnight Obsidian",
            subtitle = "Velvet dark & sage teal",
            isDark = true,
            colorScheme = darkColorScheme(
                primary = Color(0xFF52B7B0),
                onPrimary = Color(0xFF082628),
                primaryContainer = Color(0xFF174548),
                onPrimaryContainer = Color(0xFFCDEEEB),
                secondary = Color(0xFF72B0E6),
                onSecondary = Color(0xFF0E1B28),
                secondaryContainer = Color(0xFF1A3854),
                onSecondaryContainer = Color(0xFFD7E9FA),
                background = Color(0xFF11161C),
                onBackground = Color(0xFFE6EBEF),
                surface = Color(0xFF182028),
                onSurface = Color(0xFFEDF1F4),
                surfaceVariant = Color(0xFF232E39),
                onSurfaceVariant = Color(0xFF99A7B5),
                surfaceContainerLowest = Color(0xFF131920),
                surfaceContainerLow = Color(0xFF1C252F),
                surfaceContainer = Color(0xFF202A35),
                surfaceContainerHigh = Color(0xFF273340),
                outline = Color(0xFF2D3A48),
                outlineVariant = Color(0xFF2D3A48),
                error = Color(0xFFE88686),
                onError = Color(0xFF3E1418)
            ),
            extendedColors = darkExtended(outline = Color(0xFF2D3A48))
        ),

        // 10. Deep Ocean Night (Dark)
        AppThemePreset(
            id = "deep_ocean_night",
            name = "Deep Ocean Night",
            subtitle = "Abyssal navy & soft sky",
            isDark = true,
            colorScheme = darkColorScheme(
                primary = Color(0xFF69B4F2),
                onPrimary = Color(0xFF092036),
                primaryContainer = Color(0xFF163B5E),
                onPrimaryContainer = Color(0xFFD5EBFC),
                secondary = Color(0xFF64C5B1),
                onSecondary = Color(0xFF072620),
                secondaryContainer = Color(0xFF16423A),
                onSecondaryContainer = Color(0xFFD0F4EC),
                background = Color(0xFF0D1420),
                onBackground = Color(0xFFE5EDF5),
                surface = Color(0xFF141E2E),
                onSurface = Color(0xFFECF2F8),
                surfaceVariant = Color(0xFF1E2C42),
                onSurfaceVariant = Color(0xFF96A9BF),
                surfaceContainerLowest = Color(0xFF101826),
                surfaceContainerLow = Color(0xFF182336),
                surfaceContainer = Color(0xFF1C293E),
                surfaceContainerHigh = Color(0xFF23324B),
                outline = Color(0xFF2B3D59),
                outlineVariant = Color(0xFF2B3D59),
                error = Color(0xFFE88686),
                onError = Color(0xFF3E1418)
            ),
            extendedColors = darkExtended(outline = Color(0xFF2B3D59))
        ),

        // 11. Emerald Noir (Dark)
        AppThemePreset(
            id = "emerald_noir",
            name = "Emerald Noir",
            subtitle = "Deep pine & mint jade",
            isDark = true,
            colorScheme = darkColorScheme(
                primary = Color(0xFF64C89B),
                onPrimary = Color(0xFF0A291C),
                primaryContainer = Color(0xFF184834),
                onPrimaryContainer = Color(0xFFD2F5E5),
                secondary = Color(0xFFE2B96F),
                onSecondary = Color(0xFF2E2007),
                secondaryContainer = Color(0xFF4C3914),
                onSecondaryContainer = Color(0xFFFAE8C5),
                background = Color(0xFF0F1714),
                onBackground = Color(0xFFE5EFEA),
                surface = Color(0xFF16211D),
                onSurface = Color(0xFFECF4F0),
                surfaceVariant = Color(0xFF21312B),
                onSurfaceVariant = Color(0xFF97AEA3),
                surfaceContainerLowest = Color(0xFF121B18),
                surfaceContainerLow = Color(0xFF1A2722),
                surfaceContainer = Color(0xFF1F2D28),
                surfaceContainerHigh = Color(0xFF263731),
                outline = Color(0xFF2D423A),
                outlineVariant = Color(0xFF2D423A),
                error = Color(0xFFE88686),
                onError = Color(0xFF3E1418)
            ),
            extendedColors = darkExtended(outline = Color(0xFF2D423A))
        ),

        // 12. Amethyst Dusk (Dark)
        AppThemePreset(
            id = "amethyst_dusk",
            name = "Amethyst Dusk",
            subtitle = "Twilight plum & wisteria",
            isDark = true,
            colorScheme = darkColorScheme(
                primary = Color(0xFFB39DDB),
                onPrimary = Color(0xFF22173B),
                primaryContainer = Color(0xFF3A2D5C),
                onPrimaryContainer = Color(0xFFECE4FA),
                secondary = Color(0xFF81C3D7),
                onSecondary = Color(0xFF0B252E),
                secondaryContainer = Color(0xFF1E404C),
                onSecondaryContainer = Color(0xFFD9F1F8),
                background = Color(0xFF14121C),
                onBackground = Color(0xFFECE9F2),
                surface = Color(0xFF1C1926),
                onSurface = Color(0xFFF1EFF7),
                surfaceVariant = Color(0xFF282436),
                onSurfaceVariant = Color(0xFFA6A0B8),
                surfaceContainerLowest = Color(0xFF171520),
                surfaceContainerLow = Color(0xFF211E2D),
                surfaceContainer = Color(0xFF262233),
                surfaceContainerHigh = Color(0xFF2E293E),
                outline = Color(0xFF38324B),
                outlineVariant = Color(0xFF38324B),
                error = Color(0xFFE88686),
                onError = Color(0xFF3E1418)
            ),
            extendedColors = darkExtended(outline = Color(0xFF38324B))
        )
    )

    fun resolveTheme(themeId: String): AppThemePreset =
        allThemes.firstOrNull { it.id == themeId } ?: allThemes.first()

    fun resolveThemeForMode(
        themeId: String,
        wantDark: Boolean
    ): AppThemePreset {
        val current = resolveTheme(themeId)
        if (current.isDark == wantDark) return current
        val pairedId = if (wantDark) {
            when (current.id) {
                "botanical_sage" -> "emerald_noir"
                "sapphire_executive", "nordic_slate" -> "deep_ocean_night"
                "serene_lavender", "rose_quartz" -> "amethyst_dusk"
                else -> "midnight_obsidian"
            }
        } else {
            when (current.id) {
                "emerald_noir" -> "botanical_sage"
                "deep_ocean_night" -> "sapphire_executive"
                "amethyst_dusk" -> "serene_lavender"
                else -> DEFAULT_THEME_ID
            }
        }
        return resolveTheme(pairedId)
    }

    private fun lightExtended(outline: Color) = LedgerExtendedColors(
        income = IncomeBlueLight,
        incomeContainer = IncomeContainerLight,
        expense = ExpenseRedLight,
        expenseContainer = ExpenseContainerLight,
        transfer = TransferSlateLight,
        transferContainer = TransferContainerLight,
        warning = WarningAmberLight,
        positive = PositiveEmeraldLight,
        cardBorder = outline,
        isDark = false
    )

    private fun darkExtended(outline: Color) = LedgerExtendedColors(
        income = IncomeBlueDark,
        incomeContainer = IncomeContainerDark,
        expense = ExpenseRedDark,
        expenseContainer = ExpenseContainerDark,
        transfer = TransferSlateDark,
        transferContainer = TransferContainerDark,
        warning = WarningAmberDark,
        positive = PositiveEmeraldDark,
        cardBorder = outline,
        isDark = true
    )
}
