package com.example.data.util

import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import androidx.annotation.DrawableRes
import com.example.R

data class AppLogoOption(
    val id: String,
    val name: String,
    val styleTag: String,
    val aliasClassName: String,
    @DrawableRes val previewRes: Int
)

/**
 * Manages the 20 selectable app logos and dynamically switches the real Android home-screen
 * launcher icon via PackageManager activity-aliases.
 */
object AppIconManager {

    const val DEFAULT_LOGO_ID = "logo_01"

    val allLogos: List<AppLogoOption> = listOf(
        AppLogoOption("logo_01", "RupeeLedger Classic", "Signature", "com.example.LauncherLogo01", R.drawable.img_app_icon_fg_1796704083162),
        AppLogoOption("logo_02", "Royal Rupee Crest", "Navy & Gold", "com.example.LauncherLogo02", R.drawable.ic_logo_02_preview),
        AppLogoOption("logo_03", "Emerald Wallet", "Botanical", "com.example.LauncherLogo03", R.drawable.ic_logo_03_preview),
        AppLogoOption("logo_04", "Sapphire Vault", "Banking", "com.example.LauncherLogo04", R.drawable.ic_logo_04_preview),
        AppLogoOption("logo_05", "Obsidian Gold", "Luxury", "com.example.LauncherLogo05", R.drawable.ic_logo_05_preview),
        AppLogoOption("logo_06", "Teal Growth", "Analytics", "com.example.LauncherLogo06", R.drawable.ic_logo_06_preview),
        AppLogoOption("logo_07", "Crimson Ledger", "Passbook", "com.example.LauncherLogo07", R.drawable.ic_logo_07_preview),
        AppLogoOption("logo_08", "Amber Savings", "Warm Gold", "com.example.LauncherLogo08", R.drawable.ic_logo_08_preview),
        AppLogoOption("logo_09", "Indigo Donut", "Stats Pro", "com.example.LauncherLogo09", R.drawable.ic_logo_09_preview),
        AppLogoOption("logo_10", "Mint Cashflow", "Transfer", "com.example.LauncherLogo10", R.drawable.ic_logo_10_preview),
        AppLogoOption("logo_11", "Copper Card", "Credit", "com.example.LauncherLogo11", R.drawable.ic_logo_11_preview),
        AppLogoOption("logo_12", "Slate Calc", "Precision", "com.example.LauncherLogo12", R.drawable.ic_logo_12_preview),
        AppLogoOption("logo_13", "Violet Diamond", "Wealth", "com.example.LauncherLogo13", R.drawable.ic_logo_13_preview),
        AppLogoOption("logo_14", "Coral Receipt", "Expense", "com.example.LauncherLogo14", R.drawable.ic_logo_14_preview),
        AppLogoOption("logo_15", "Sky Cloud", "Minimal", "com.example.LauncherLogo15", R.drawable.ic_logo_15_preview),
        AppLogoOption("logo_16", "Forest Crown", "Executive", "com.example.LauncherLogo16", R.drawable.ic_logo_16_preview),
        AppLogoOption("logo_17", "Rose Rings", "Modern", "com.example.LauncherLogo17", R.drawable.ic_logo_17_preview),
        AppLogoOption("logo_18", "Charcoal Prism", "Geometric", "com.example.LauncherLogo18", R.drawable.ic_logo_18_preview),
        AppLogoOption("logo_19", "Sunset Horizon", "Warm Glow", "com.example.LauncherLogo19", R.drawable.ic_logo_19_preview),
        AppLogoOption("logo_20", "Platinum Monogram", "Light Silver", "com.example.LauncherLogo20", R.drawable.ic_logo_20_preview)
    )

    fun resolveLogo(logoId: String): AppLogoOption =
        allLogos.firstOrNull { it.id == logoId } ?: allLogos.first()

    /**
     * Switches the mobile home-screen launcher icon safely:
     * enables the chosen alias FIRST, then disables all other aliases with DONT_KILL_APP.
     */
    fun applyLauncherLogo(context: Context, logoId: String): Result<AppLogoOption> = runCatching {
        val target = resolveLogo(logoId)
        val pm = context.packageManager
        val pkg = context.packageName

        // 1. Enable target alias FIRST so there is never zero launcher entries
        pm.setComponentEnabledSetting(
            ComponentName(pkg, target.aliasClassName),
            PackageManager.COMPONENT_ENABLED_STATE_ENABLED,
            PackageManager.DONT_KILL_APP
        )

        // 2. Disable all other aliases
        allLogos.forEach { option ->
            if (option.id != target.id) {
                pm.setComponentEnabledSetting(
                    ComponentName(pkg, option.aliasClassName),
                    PackageManager.COMPONENT_ENABLED_STATE_DISABLED,
                    PackageManager.DONT_KILL_APP
                )
            }
        }
        target
    }
}
