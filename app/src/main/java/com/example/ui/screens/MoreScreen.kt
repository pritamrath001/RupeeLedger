package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.HelpOutline
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.outlined.AccountBalanceWallet
import androidx.compose.material.icons.outlined.Apps
import androidx.compose.material.icons.outlined.BookmarkBorder
import androidx.compose.material.icons.outlined.Calculate
import androidx.compose.material.icons.outlined.DocumentScanner
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.LockOpen
import androidx.compose.material.icons.outlined.MailOutline
import androidx.compose.material.icons.outlined.Palette
import androidx.compose.material.icons.outlined.Repeat
import androidx.compose.material.icons.outlined.Restore
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.TextFields
import androidx.compose.material.icons.rounded.AccountCircle
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.BrightnessAuto
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.CloudDone
import androidx.compose.material.icons.rounded.CurrencyExchange
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.EnhancedEncryption
import androidx.compose.material.icons.rounded.Fingerprint
import androidx.compose.material.icons.rounded.LightMode
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.VolumeOff
import androidx.compose.material.icons.rounded.VolumeUp
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.auth.BiometricAvailability
import com.example.auth.BiometricLockHelper
import com.example.data.model.Account
import com.example.data.model.Category
import com.example.data.model.CategoryType
import com.example.data.model.LedgerTransaction
import com.example.data.model.RecurringTemplate
import com.example.data.model.ThemeMode
import com.example.data.model.TransactionType
import com.example.data.repository.AppPreferences
import com.example.data.repository.DeletedAccountRecord
import com.example.data.util.CurrencyFormatter
import com.example.data.util.LedgerDateUtils
import com.example.data.util.WorldCurrencyCatalog
import com.example.ui.components.ClickAnimationCatalog
import com.example.ui.components.ClickSoundCatalog
import com.example.ui.components.SponsoredScriptAdCard
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.LocalLedgerColors

private enum class MoreSubPage {
    MENU,
    CONFIGURATION,
    ACCOUNTS_SETTINGS,
    FONTS,
    THEMES,
    APP_LOGO,
    CLICK_SOUNDS,
    CLICK_ANIMATIONS,
    CATEGORIES_INCOME,
    CATEGORIES_EXPENSE,
    RECURRING,
    BOOKMARKS,
    CALCBOX,
    BACKUP,
    ENCRYPTION,
    MAIN_CURRENCY,
    SUB_CURRENCY,
    FEEDBACK,
    HELP
}

private data class SettingsGridTile(
    val label: String,
    val icon: ImageVector,
    val testTag: String,
    val badge: String? = null,
    val onClick: () -> Unit
)

@Composable
fun MoreScreen(
    connectedGoogleEmail: String?,
    receiptPhotoCount: Int,
    preferences: AppPreferences,
    accounts: List<Account>,
    categories: List<Category>,
    recurring: List<RecurringTemplate>,
    bookmarks: List<LedgerTransaction>,
    onUpdatePreferences: ((AppPreferences) -> AppPreferences) -> Unit,
    onOpenBudgets: () -> Unit,
    onSaveAccount: (Account) -> Unit,
    onDeleteAccount: (Account) -> Unit,
    onToggleAccountHidden: (Account) -> Unit,
    onRestoreDeletedAccount: (DeletedAccountRecord) -> Unit,
    onClearDeletedAccount: (String) -> Unit,
    onSaveCategory: (Category) -> Unit,
    onDeleteCategory: (String) -> Unit,
    onSaveRecurring: (RecurringTemplate) -> Unit,
    onToggleRecurringActive: (RecurringTemplate) -> Unit,
    onPostRecurringNow: (RecurringTemplate) -> Unit,
    onDeleteRecurring: (String) -> Unit,
    onUseBookmark: (LedgerTransaction) -> Unit,
    onRemoveBookmark: (LedgerTransaction) -> Unit,
    onConnectGoogleForBackup: () -> Unit,
    onRegisterBackupEmail: (String) -> Unit,
    onClearRegisteredEmail: () -> Unit,
    onToggleGoogleAutoBackup: (Boolean) -> Unit,
    onBackupToCloudNow: () -> Unit,
    onRestoreFromCloudNow: () -> Unit,
    onBackupToGoogleDrive: () -> Unit = {},
    onRestoreFromGoogleDrive: () -> Unit = {},
    onDisconnectGoogleAccount: () -> Unit,
    onExportBackupToEmail: () -> Unit,
    onExportCsv: () -> Unit,
    onImportCsv: () -> Unit,
    onExportJsonBackup: () -> Unit,
    onExportFormattedJson: () -> Unit = {},
    onRestoreJsonBackup: () -> Unit,
    onExportPhotoFiles: () -> Unit,
    onImportPhotoFiles: () -> Unit,
    onCompleteReset: () -> Unit,
    onResetContentsOnly: () -> Unit,
    onSetThemeMode: (ThemeMode) -> Unit,
    onSelectFont: (String) -> Unit,
    onSelectTheme: (String) -> Unit,
    onSelectLogo: (String) -> Unit,
    onRequestSetupPin: () -> Unit,
    onDisablePin: () -> Unit,
    onToggleFingerprint: (Boolean) -> Unit = {},
    onLockAppNow: () -> Unit = {},
    e2eeKeyFingerprint: String = "",
    onSetCustomVaultPassphrase: (String) -> Unit = {},
    onClearCustomVaultPassphrase: () -> Unit = {},
    onToggleScreenshotProtection: (Boolean) -> Unit = {},
    onReEncryptVaultNow: () -> Unit = {},
    onToggleBudgetWarningAlerts: (Boolean) -> Unit = {},
    onShowMessage: (String) -> Unit = {}
) {
    val context = LocalContext.current
    val ledgerColors = LocalLedgerColors.current
    var subPage by remember { mutableStateOf(MoreSubPage.MENU) }
    var returnToConfig by remember { mutableStateOf(false) }
    var showPasscodeDialog by remember { mutableStateOf(false) }

    when (subPage) {
        MoreSubPage.CONFIGURATION -> ConfigurationSettingsScreen(
            preferences = preferences,
            onBack = { subPage = MoreSubPage.MENU },
            onUpdatePreferences = onUpdatePreferences,
            onOpenIncomeCategories = {
                returnToConfig = true
                subPage = MoreSubPage.CATEGORIES_INCOME
            },
            onOpenExpenseCategories = {
                returnToConfig = true
                subPage = MoreSubPage.CATEGORIES_EXPENSE
            },
            onOpenBudgets = onOpenBudgets,
            onOpenRepeatSettings = {
                returnToConfig = true
                subPage = MoreSubPage.RECURRING
            },
            onSetThemeMode = onSetThemeMode,
            onRequestSetupPin = onRequestSetupPin,
            onDisablePin = onDisablePin,
            onToggleFingerprint = onToggleFingerprint,
            onOpenEncryptionSecurity = {
                returnToConfig = true
                subPage = MoreSubPage.ENCRYPTION
            },
            onOpenMainCurrencyPicker = {
                returnToConfig = true
                subPage = MoreSubPage.MAIN_CURRENCY
            },
            onOpenSubCurrencyPicker = {
                returnToConfig = true
                subPage = MoreSubPage.SUB_CURRENCY
            },
            onOpenClickSoundPicker = {
                returnToConfig = true
                subPage = MoreSubPage.CLICK_SOUNDS
            },
            onOpenClickAnimationPicker = {
                returnToConfig = true
                subPage = MoreSubPage.CLICK_ANIMATIONS
            },
            onToggleBudgetWarningAlerts = onToggleBudgetWarningAlerts
        )

        MoreSubPage.ACCOUNTS_SETTINGS -> AccountsSettingsScreen(
            preferences = preferences,
            accounts = accounts,
            onBack = { subPage = MoreSubPage.MENU },
            onUpdatePreferences = onUpdatePreferences,
            onSaveAccount = onSaveAccount,
            onDeleteAccount = onDeleteAccount,
            onToggleAccountHidden = onToggleAccountHidden,
            onRestoreDeletedAccount = onRestoreDeletedAccount,
            onClearDeletedAccount = onClearDeletedAccount
        )

        MoreSubPage.FONTS -> FontPickerScreen(
            selectedFontId = preferences.appFontId,
            onSelectFont = onSelectFont,
            onBack = { subPage = MoreSubPage.MENU }
        )

        MoreSubPage.THEMES -> ThemePickerScreen(
            selectedThemeId = preferences.appThemeId,
            onSelectTheme = onSelectTheme,
            onBack = { subPage = MoreSubPage.MENU }
        )

        MoreSubPage.APP_LOGO -> AppLogoPickerScreen(
            selectedLogoId = preferences.appLogoId,
            onSelectLogo = onSelectLogo,
            onBack = { subPage = MoreSubPage.MENU }
        )

        MoreSubPage.CLICK_SOUNDS -> ClickSoundPickerScreen(
            enabled = preferences.clickSoundEnabled,
            selectedSoundId = preferences.clickSoundStyleId,
            onToggleEnabled = { enabled ->
                onUpdatePreferences { it.copy(clickSoundEnabled = enabled) }
            },
            onSelectSound = { soundId ->
                onUpdatePreferences { it.copy(clickSoundStyleId = soundId) }
            },
            onBack = {
                subPage = if (returnToConfig) MoreSubPage.CONFIGURATION else MoreSubPage.MENU
                returnToConfig = false
            }
        )

        MoreSubPage.CLICK_ANIMATIONS -> ClickAnimationPickerScreen(
            enabled = preferences.clickAnimationEnabled,
            selectedAnimationId = preferences.clickAnimationStyleId,
            onToggleEnabled = { enabled ->
                onUpdatePreferences { it.copy(clickAnimationEnabled = enabled) }
            },
            onSelectAnimation = { animId ->
                onUpdatePreferences { it.copy(clickAnimationStyleId = animId) }
            },
            onBack = {
                subPage = if (returnToConfig) MoreSubPage.CONFIGURATION else MoreSubPage.MENU
                returnToConfig = false
            }
        )

        MoreSubPage.CATEGORIES_INCOME -> CategoryManagerOverlay(
            categories = categories,
            initialType = CategoryType.INCOME,
            onBack = {
                subPage = if (returnToConfig) MoreSubPage.CONFIGURATION else MoreSubPage.MENU
                returnToConfig = false
            },
            onSaveCategory = onSaveCategory,
            onDeleteCategory = onDeleteCategory
        )

        MoreSubPage.CATEGORIES_EXPENSE -> CategoryManagerOverlay(
            categories = categories,
            initialType = CategoryType.EXPENSE,
            onBack = {
                subPage = if (returnToConfig) MoreSubPage.CONFIGURATION else MoreSubPage.MENU
                returnToConfig = false
            },
            onSaveCategory = onSaveCategory,
            onDeleteCategory = onDeleteCategory
        )

        MoreSubPage.RECURRING -> RecurringScheduleScreen(
            recurring = recurring,
            accounts = accounts,
            categories = categories,
            onBack = {
                subPage = if (returnToConfig) MoreSubPage.CONFIGURATION else MoreSubPage.MENU
                returnToConfig = false
            },
            onSaveRecurring = onSaveRecurring,
            onToggleActive = onToggleRecurringActive,
            onPostNow = onPostRecurringNow,
            onDelete = onDeleteRecurring
        )

        MoreSubPage.BOOKMARKS -> BookmarksManagerScreen(
            bookmarks = bookmarks,
            onBack = { subPage = MoreSubPage.MENU },
            onUseBookmark = onUseBookmark,
            onRemoveBookmark = onRemoveBookmark
        )

        MoreSubPage.CALCBOX -> CalcBoxScreen(
            onBack = { subPage = MoreSubPage.MENU }
        )

        MoreSubPage.BACKUP -> BackupSettingsScreen(
            preferences = preferences,
            connectedGoogleEmail = connectedGoogleEmail,
            receiptPhotoCount = receiptPhotoCount,
            onBack = { subPage = MoreSubPage.MENU },
            onConnectGoogleForBackup = onConnectGoogleForBackup,
            onRegisterBackupEmail = onRegisterBackupEmail,
            onClearRegisteredEmail = onClearRegisteredEmail,
            onToggleGoogleAutoBackup = onToggleGoogleAutoBackup,
            onBackupToCloudNow = onBackupToCloudNow,
            onRestoreFromCloudNow = onRestoreFromCloudNow,
            onBackupToGoogleDrive = onBackupToGoogleDrive,
            onRestoreFromGoogleDrive = onRestoreFromGoogleDrive,
            onDisconnectGoogleAccount = onDisconnectGoogleAccount,
            onExportJsonBackup = onExportJsonBackup,
            onExportFormattedJson = onExportFormattedJson,
            onRestoreJsonBackup = onRestoreJsonBackup,
            onExportBackupToEmail = onExportBackupToEmail,
            onExportExcelCsv = onExportCsv,
            onImportExcelCsv = onImportCsv,
            onExportPhotoFiles = onExportPhotoFiles,
            onImportPhotoFiles = onImportPhotoFiles,
            onCompleteReset = onCompleteReset,
            onResetContentsOnly = onResetContentsOnly
        )

        MoreSubPage.ENCRYPTION -> EncryptionSecurityScreen(
            preferences = preferences,
            connectedEmail = connectedGoogleEmail ?: preferences.registeredBackupEmail.takeIf { it.isNotBlank() },
            keyFingerprint = e2eeKeyFingerprint.ifBlank { preferences.e2eeKeyFingerprint },
            onBack = {
                subPage = if (returnToConfig) MoreSubPage.CONFIGURATION else MoreSubPage.MENU
                returnToConfig = false
            },
            onSetCustomPassphrase = onSetCustomVaultPassphrase,
            onClearCustomPassphrase = onClearCustomVaultPassphrase,
            onToggleScreenshotProtection = onToggleScreenshotProtection,
            onReEncryptVaultNow = onReEncryptVaultNow,
            onShowMessage = onShowMessage
        )

        MoreSubPage.MAIN_CURRENCY -> CurrencyPickerScreen(
            title = "Main Currency Setting",
            currentStoredValue = preferences.mainCurrency,
            allowNoneOption = false,
            onSelectCurrency = { encoded ->
                val chosen = WorldCurrencyCatalog.resolve(encoded)
                CurrencyFormatter.applyCurrencySettings(encoded, preferences.subCurrency)
                onUpdatePreferences { it.copy(mainCurrency = encoded) }
                onShowMessage("Currency changed to ${chosen.flag} ${chosen.countryName} • ${chosen.currencyCode} (${chosen.symbol})")
            },
            onBack = {
                subPage = if (returnToConfig) MoreSubPage.CONFIGURATION else MoreSubPage.MENU
                returnToConfig = false
            }
        )

        MoreSubPage.SUB_CURRENCY -> CurrencyPickerScreen(
            title = "Sub Currency Setting",
            currentStoredValue = preferences.subCurrency,
            allowNoneOption = true,
            onSelectCurrency = { encoded ->
                CurrencyFormatter.applyCurrencySettings(preferences.mainCurrency, encoded)
                onUpdatePreferences { it.copy(subCurrency = encoded) }
                if (encoded.equals("None", ignoreCase = true)) {
                    onShowMessage("Sub currency disabled")
                } else {
                    val chosen = WorldCurrencyCatalog.resolve(encoded)
                    onShowMessage("Sub currency set to ${chosen.flag} ${chosen.currencyCode} (${chosen.symbol})")
                }
            },
            onBack = {
                subPage = if (returnToConfig) MoreSubPage.CONFIGURATION else MoreSubPage.MENU
                returnToConfig = false
            }
        )

        MoreSubPage.FEEDBACK -> FeedbackScreen(
            onBack = { subPage = MoreSubPage.MENU }
        )

        MoreSubPage.HELP -> HelpGuideScreen(
            initialLanguagePreference = preferences.languageSetting,
            onBack = { subPage = MoreSubPage.MENU }
        )

        MoreSubPage.MENU -> {
            // Realbyte Settings Icon Grid (NO PC Manager, NO Recommend, NO Ads)
            val tiles = listOf(
                SettingsGridTile(
                    label = "Configuration",
                    icon = Icons.Outlined.Settings,
                    testTag = "more_tile_configuration",
                    onClick = { subPage = MoreSubPage.CONFIGURATION }
                ),
                SettingsGridTile(
                    label = "Accounts",
                    icon = Icons.Outlined.AccountBalanceWallet,
                    testTag = "more_tile_accounts",
                    onClick = { subPage = MoreSubPage.ACCOUNTS_SETTINGS }
                ),
                SettingsGridTile(
                    label = "App Lock",
                    icon = if ((preferences.pinEnabled && preferences.hasPinConfigured) || preferences.fingerprintEnabled) {
                        Icons.Outlined.Lock
                    } else {
                        Icons.Outlined.LockOpen
                    },
                    testTag = "more_tile_passcode",
                    badge = if ((preferences.pinEnabled && preferences.hasPinConfigured) || preferences.fingerprintEnabled) "ON" else null,
                    onClick = { showPasscodeDialog = true }
                ),
                SettingsGridTile(
                    label = "E2E Vault",
                    icon = Icons.Rounded.EnhancedEncryption,
                    testTag = "more_tile_e2ee_vault",
                    badge = "AES-256",
                    onClick = { subPage = MoreSubPage.ENCRYPTION }
                ),
                SettingsGridTile(
                    label = "Currency",
                    icon = Icons.Rounded.CurrencyExchange,
                    testTag = "more_tile_currency",
                    badge = CurrencyFormatter.code,
                    onClick = { subPage = MoreSubPage.MAIN_CURRENCY }
                ),
                SettingsGridTile(
                    label = "Fonts",
                    icon = Icons.Outlined.TextFields,
                    testTag = "more_tile_fonts",
                    badge = "120",
                    onClick = { subPage = MoreSubPage.FONTS }
                ),
                SettingsGridTile(
                    label = "Themes",
                    icon = Icons.Outlined.Palette,
                    testTag = "more_tile_themes",
                    badge = "12",
                    onClick = { subPage = MoreSubPage.THEMES }
                ),
                SettingsGridTile(
                    label = "App Logo",
                    icon = Icons.Outlined.Apps,
                    testTag = "more_tile_app_logo",
                    badge = "20",
                    onClick = { subPage = MoreSubPage.APP_LOGO }
                ),
                SettingsGridTile(
                    label = "Recurring",
                    icon = Icons.Outlined.Repeat,
                    testTag = "more_tile_recurring",
                    badge = recurring.count { it.active }.takeIf { it > 0 }?.toString(),
                    onClick = { subPage = MoreSubPage.RECURRING }
                ),
                SettingsGridTile(
                    label = "CalcBox",
                    icon = Icons.Outlined.Calculate,
                    testTag = "more_tile_calcbox",
                    onClick = { subPage = MoreSubPage.CALCBOX }
                ),
                SettingsGridTile(
                    label = "Backup",
                    icon = Icons.Outlined.Restore,
                    testTag = "more_tile_backup",
                    badge = "CSV/JSON",
                    onClick = { subPage = MoreSubPage.BACKUP }
                ),
                SettingsGridTile(
                    label = "Bookmarks",
                    icon = Icons.Outlined.BookmarkBorder,
                    testTag = "more_tile_bookmarks",
                    badge = if (bookmarks.isNotEmpty()) "${bookmarks.size}" else null,
                    onClick = { subPage = MoreSubPage.BOOKMARKS }
                ),
                SettingsGridTile(
                    label = "Feedback",
                    icon = Icons.Outlined.MailOutline,
                    testTag = "more_tile_feedback",
                    onClick = { subPage = MoreSubPage.FEEDBACK }
                ),
                SettingsGridTile(
                    label = "Help",
                    icon = Icons.AutoMirrored.Outlined.HelpOutline,
                    testTag = "more_tile_help",
                    onClick = { subPage = MoreSubPage.HELP }
                )
            )

            val activeEmail = connectedGoogleEmail?.takeIf { it.isNotBlank() }
                ?: preferences.registeredBackupEmail.takeIf { it.isNotBlank() }

            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .background(MaterialTheme.colorScheme.background),
                contentPadding = PaddingValues(bottom = 96.dp)
            ) {
                // Settings Header
                item {
                    val systemInDarkHeader = isSystemInDarkTheme()
                    val isEffectiveDarkHeader = when (preferences.themeMode) {
                        ThemeMode.DARK -> true
                        ThemeMode.LIGHT -> false
                        ThemeMode.SYSTEM -> systemInDarkHeader
                    }
                    Surface(color = MaterialTheme.colorScheme.surface) {
                        Column(modifier = Modifier.fillMaxWidth()) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 18.dp, vertical = 10.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column {
                                    Text(
                                        text = "Settings",
                                        style = MaterialTheme.typography.titleLarge,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    Text(
                                        text = "RupeeLedger v1.0",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Surface(
                                    shape = RoundedCornerShape(24.dp),
                                    color = if (isEffectiveDarkHeader) {
                                        MaterialTheme.colorScheme.primaryContainer
                                    } else {
                                        MaterialTheme.colorScheme.surfaceVariant
                                    },
                                    border = BorderStroke(1.dp, ledgerColors.cardBorder),
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .clip(RoundedCornerShape(24.dp))
                                        .clickable {
                                            onSetThemeMode(
                                                if (isEffectiveDarkHeader) ThemeMode.LIGHT else ThemeMode.DARK
                                            )
                                        }
                                        .testTag("settings_header_dark_toggle")
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Icon(
                                            imageVector = if (isEffectiveDarkHeader) Icons.Rounded.DarkMode else Icons.Rounded.LightMode,
                                            contentDescription = if (isEffectiveDarkHeader) "Switch to Light Theme" else "Switch to Dark Theme",
                                            tint = if (isEffectiveDarkHeader) {
                                                MaterialTheme.colorScheme.onPrimaryContainer
                                            } else {
                                                MaterialTheme.colorScheme.primary
                                            },
                                            modifier = Modifier.size(18.dp)
                                        )
                                        Text(
                                            text = if (isEffectiveDarkHeader) "Dark On" else "Dark Off",
                                            style = MaterialTheme.typography.labelMedium,
                                            fontWeight = FontWeight.SemiBold,
                                            color = if (isEffectiveDarkHeader) {
                                                MaterialTheme.colorScheme.onPrimaryContainer
                                            } else {
                                                MaterialTheme.colorScheme.onSurface
                                            }
                                        )
                                    }
                                }
                            }
                            HorizontalDivider(thickness = 0.5.dp, color = ledgerColors.cardBorder)
                        }
                    }
                }

                // Registered Auto-Save Email Banner Card
                if (!activeEmail.isNullOrBlank()) {
                    item {
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = MaterialTheme.colorScheme.surface,
                            border = BorderStroke(1.dp, ledgerColors.cardBorder),
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 14.dp)
                                .clip(RoundedCornerShape(16.dp))
                                .clickable { subPage = MoreSubPage.BACKUP }
                                .testTag("more_autosave_email_card")
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 14.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(40.dp)
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(MaterialTheme.colorScheme.primaryContainer),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.CloudDone,
                                        contentDescription = "Auto-save active",
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(22.dp)
                                    )
                                }
                                Spacer(modifier = Modifier.width(12.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = if (preferences.googleAutoBackupEnabled) "Email Cloud Backup Active" else "Signed-in Email Account",
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.SemiBold,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                    Text(
                                        text = activeEmail,
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.Medium,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                TextButton(
                                    onClick = onDisconnectGoogleAccount,
                                    modifier = Modifier.testTag("more_sign_out_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Rounded.Logout,
                                        contentDescription = "Sign out or switch email",
                                        tint = MaterialTheme.colorScheme.error,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text(
                                        text = "Switch",
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.SemiBold,
                                        color = MaterialTheme.colorScheme.error
                                    )
                                }
                            }
                        }
                    }
                }

                // Polished 3-Column Icon Grid
                item {
                    Surface(
                        shape = RoundedCornerShape(20.dp),
                        color = MaterialTheme.colorScheme.surface,
                        border = BorderStroke(1.dp, ledgerColors.cardBorder),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 4.dp)
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 10.dp, vertical = 16.dp),
                            verticalArrangement = Arrangement.spacedBy(18.dp)
                        ) {
                            tiles.chunked(3).forEach { rowTiles ->
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceEvenly
                                ) {
                                    rowTiles.forEach { tile ->
                                        RealbyteGridItem(
                                            tile = tile,
                                            modifier = Modifier.weight(1f)
                                        )
                                    }
                                    repeat(3 - rowTiles.size) {
                                        Spacer(modifier = Modifier.weight(1f))
                                    }
                                }
                            }
                        }
                    }
                }

                // Appearance & Night Mode Card (Dark Theme Toggle + Automatic System Detection)
                item {
                    val systemInDark = isSystemInDarkTheme()
                    val isAutoSystem = preferences.themeMode == ThemeMode.SYSTEM
                    val isEffectiveDark = when (preferences.themeMode) {
                        ThemeMode.DARK -> true
                        ThemeMode.LIGHT -> false
                        ThemeMode.SYSTEM -> systemInDark
                    }
                    val modeBadge = when (preferences.themeMode) {
                        ThemeMode.SYSTEM -> if (systemInDark) "Auto • Dark" else "Auto • Light"
                        ThemeMode.DARK -> "Dark"
                        ThemeMode.LIGHT -> "Light"
                    }

                    Surface(
                        shape = RoundedCornerShape(20.dp),
                        color = MaterialTheme.colorScheme.surface,
                        border = BorderStroke(1.dp, ledgerColors.cardBorder),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 16.dp, end = 16.dp, top = 14.dp)
                            .testTag("settings_appearance_card")
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 14.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "Appearance & Night Mode",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.primary
                                )
                                Surface(
                                    shape = RoundedCornerShape(8.dp),
                                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.7f),
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .clip(RoundedCornerShape(8.dp))
                                        .clickable { subPage = MoreSubPage.THEMES }
                                        .padding(horizontal = 8.dp, vertical = 3.dp)
                                ) {
                                    Text(
                                        text = "$modeBadge • Themes",
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.SemiBold,
                                        color = MaterialTheme.colorScheme.onPrimaryContainer
                                    )
                                }
                            }

                            // 1. Dark Theme Toggle
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(12.dp))
                                    .clickable {
                                        onSetThemeMode(if (isEffectiveDark) ThemeMode.LIGHT else ThemeMode.DARK)
                                    }
                                    .padding(vertical = 4.dp)
                                    .testTag("settings_dark_theme_row"),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(40.dp)
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = if (isEffectiveDark) Icons.Rounded.DarkMode else Icons.Rounded.LightMode,
                                        contentDescription = "Dark Theme",
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(21.dp)
                                    )
                                }
                                Spacer(modifier = Modifier.width(12.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "Dark Theme",
                                        style = MaterialTheme.typography.bodyLarge,
                                        fontWeight = FontWeight.SemiBold,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    Text(
                                        text = when {
                                            isAutoSystem -> "Following system (${if (systemInDark) "Dark" else "Light"})"
                                            isEffectiveDark -> "Low-glare dark mode active for night comfort"
                                            else -> "Daytime light mode active"
                                        },
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                Spacer(modifier = Modifier.width(6.dp))
                                Switch(
                                    checked = isEffectiveDark,
                                    onCheckedChange = { enableDark ->
                                        onSetThemeMode(if (enableDark) ThemeMode.DARK else ThemeMode.LIGHT)
                                    },
                                    modifier = Modifier.testTag("settings_dark_theme_switch")
                                )
                            }

                            HorizontalDivider(thickness = 0.5.dp, color = ledgerColors.cardBorder)

                            // 2. Automatic System Preference Detection Toggle
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(12.dp))
                                    .clickable {
                                        if (isAutoSystem) {
                                            onSetThemeMode(if (systemInDark) ThemeMode.DARK else ThemeMode.LIGHT)
                                        } else {
                                            onSetThemeMode(ThemeMode.SYSTEM)
                                        }
                                    }
                                    .padding(vertical = 4.dp)
                                    .testTag("settings_auto_system_theme_row"),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(40.dp)
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.65f)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.BrightnessAuto,
                                        contentDescription = "Auto System Theme",
                                        tint = MaterialTheme.colorScheme.secondary,
                                        modifier = Modifier.size(21.dp)
                                    )
                                }
                                Spacer(modifier = Modifier.width(12.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "Auto (Follow System)",
                                        style = MaterialTheme.typography.bodyLarge,
                                        fontWeight = FontWeight.SemiBold,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    Text(
                                        text = if (isAutoSystem) {
                                            "Detected phone setting: ${if (systemInDark) "Dark Mode" else "Light Mode"}"
                                        } else {
                                            "Match your phone's automatic day/night theme"
                                        },
                                        style = MaterialTheme.typography.bodySmall,
                                        color = if (isAutoSystem) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                Spacer(modifier = Modifier.width(6.dp))
                                Switch(
                                    checked = isAutoSystem,
                                    onCheckedChange = { useSystem ->
                                        if (useSystem) {
                                            onSetThemeMode(ThemeMode.SYSTEM)
                                        } else {
                                            onSetThemeMode(if (systemInDark) ThemeMode.DARK else ThemeMode.LIGHT)
                                        }
                                    },
                                    modifier = Modifier.testTag("settings_auto_system_theme_switch")
                                )
                            }
                        }
                    }
                }

                // Independent Click Sound & Click Animation Controls Card (12 styles each)
                item {
                    val currentSoundName = ClickSoundCatalog.resolve(preferences.clickSoundStyleId).name
                    val currentAnimationName = ClickAnimationCatalog.resolve(preferences.clickAnimationStyleId).name

                    Surface(
                        shape = RoundedCornerShape(20.dp),
                        color = MaterialTheme.colorScheme.surface,
                        border = BorderStroke(1.dp, ledgerColors.cardBorder),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 14.dp)
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 14.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "Sound & Click Effects",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.primary
                                )
                                Text(
                                    text = "Tap row to change style",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }

                            // 1. Click Sound row (opens 12-sound picker) + independent ON/OFF switch
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(12.dp))
                                    .clickable { subPage = MoreSubPage.CLICK_SOUNDS }
                                    .padding(vertical = 4.dp)
                                    .testTag("settings_click_sound_row"),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(40.dp)
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = if (preferences.clickSoundEnabled) Icons.Rounded.VolumeUp else Icons.Rounded.VolumeOff,
                                        contentDescription = "Click Sound",
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(21.dp)
                                    )
                                }
                                Spacer(modifier = Modifier.width(12.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "Click Sound",
                                        style = MaterialTheme.typography.bodyLarge,
                                        fontWeight = FontWeight.SemiBold,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    Text(
                                        text = "$currentSoundName • ${ClickSoundCatalog.allSounds.size} sounds",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.primary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                Icon(
                                    imageVector = Icons.Rounded.ChevronRight,
                                    contentDescription = "Choose click sound",
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(20.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Switch(
                                    checked = preferences.clickSoundEnabled,
                                    onCheckedChange = { enabled ->
                                        onUpdatePreferences { it.copy(clickSoundEnabled = enabled) }
                                    },
                                    modifier = Modifier.testTag("settings_click_sound_switch")
                                )
                            }

                            HorizontalDivider(thickness = 0.5.dp, color = ledgerColors.cardBorder)

                            // 2. Click Animation row (opens 12-animation picker) + independent ON/OFF switch
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(12.dp))
                                    .clickable { subPage = MoreSubPage.CLICK_ANIMATIONS }
                                    .padding(vertical = 4.dp)
                                    .testTag("settings_click_animation_row"),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(40.dp)
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.65f)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.AutoAwesome,
                                        contentDescription = "Click Animation",
                                        tint = MaterialTheme.colorScheme.secondary,
                                        modifier = Modifier.size(21.dp)
                                    )
                                }
                                Spacer(modifier = Modifier.width(12.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "Click Animation",
                                        style = MaterialTheme.typography.bodyLarge,
                                        fontWeight = FontWeight.SemiBold,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    Text(
                                        text = "$currentAnimationName • ${ClickAnimationCatalog.allAnimations.size} styles",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.secondary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                Icon(
                                    imageVector = Icons.Rounded.ChevronRight,
                                    contentDescription = "Choose click animation",
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(20.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Switch(
                                    checked = preferences.clickAnimationEnabled,
                                    onCheckedChange = { enabled ->
                                        onUpdatePreferences { it.copy(clickAnimationEnabled = enabled) }
                                    },
                                    modifier = Modifier.testTag("settings_click_animation_switch")
                                )
                            }
                        }
                    }
                }

                // Sponsored Ad Card (Sandboxed Secondary Ad Script)
                item {
                    SponsoredScriptAdCard(
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 2.dp)
                    )
                }
            }
        }
    }

    // Passcode & Fingerprint Lock Dialog
    if (showPasscodeDialog) {
        val biometricStatus = remember(showPasscodeDialog) {
            BiometricLockHelper.checkAvailability(context)
        }
        val pinActive = preferences.pinEnabled && preferences.hasPinConfigured
        val anyLockActive = pinActive || preferences.fingerprintEnabled

        AlertDialog(
            onDismissRequest = { showPasscodeDialog = false },
            icon = {
                Icon(
                    imageVector = Icons.Rounded.Shield,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary
                )
            },
            title = {
                Text(
                    text = "Passcode & Fingerprint Lock",
                    fontWeight = FontWeight.Bold
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    // 4-Digit Passcode Switch
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "4-Digit Passcode Lock",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                text = if (pinActive) "Passcode protection is active" else "Lock app with a 4-digit PIN",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Switch(
                            checked = pinActive,
                            onCheckedChange = { enable ->
                                showPasscodeDialog = false
                                if (enable) onRequestSetupPin() else onDisablePin()
                            },
                            modifier = Modifier.testTag("pin_lock_switch")
                        )
                    }

                    HorizontalDivider(thickness = 0.5.dp, color = ledgerColors.cardBorder)

                    // Fingerprint Lock Switch
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            modifier = Modifier.weight(1f),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Fingerprint,
                                contentDescription = null,
                                tint = if (preferences.fingerprintEnabled) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(22.dp)
                            )
                            Column {
                                Text(
                                    text = "Fingerprint Lock",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Text(
                                    text = when {
                                        preferences.fingerprintEnabled -> "Unlock app with your fingerprint"
                                        biometricStatus == BiometricAvailability.NONE_ENROLLED -> "Enroll a fingerprint in phone Settings first"
                                        biometricStatus == BiometricAvailability.UNAVAILABLE -> "Not available on this device"
                                        else -> "Use fingerprint sensor to open app"
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        Switch(
                            checked = preferences.fingerprintEnabled,
                            onCheckedChange = { enable ->
                                showPasscodeDialog = false
                                onToggleFingerprint(enable)
                            },
                            modifier = Modifier.testTag("fingerprint_lock_switch")
                        )
                    }

                    if (pinActive) {
                        OutlinedButton(
                            onClick = {
                                showPasscodeDialog = false
                                onRequestSetupPin()
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("change_pin_button")
                        ) {
                            Text("Change 4-Digit Passcode")
                        }
                    }

                    if (anyLockActive) {
                        OutlinedButton(
                            onClick = {
                                showPasscodeDialog = false
                                onLockAppNow()
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("lock_app_now_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Lock,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Lock App Now")
                        }
                    }

                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = "Security Note: After repeated failed unlock attempts, the app locks automatically and unlocks only when you sign in again with your registered email and password. All your data stays safely preserved.",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(10.dp)
                        )
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showPasscodeDialog = false }) { Text("Close") }
            }
        )
    }
}

@Composable
private fun RealbyteGridItem(
    tile: SettingsGridTile,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClick = tile.onClick)
            .padding(vertical = 10.dp, horizontal = 6.dp)
            .testTag(tile.testTag),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Box(contentAlignment = Alignment.TopEnd) {
            Box(
                modifier = Modifier
                    .size(52.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .background(MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.48f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = tile.icon,
                    contentDescription = tile.label,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(26.dp)
                )
            }
            if (!tile.badge.isNullOrBlank()) {
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = MaterialTheme.colorScheme.primary
                ) {
                    Text(
                        text = tile.badge,
                        fontSize = 9.sp,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onPrimary,
                        modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
                    )
                }
            }
        }
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = tile.label,
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.Medium,
            color = MaterialTheme.colorScheme.onSurface,
            textAlign = TextAlign.Center,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun BookmarksManagerScreen(
    bookmarks: List<LedgerTransaction>,
    onBack: () -> Unit,
    onUseBookmark: (LedgerTransaction) -> Unit,
    onRemoveBookmark: (LedgerTransaction) -> Unit
) {
    BackHandler { onBack() }
    val ledgerColors = LocalLedgerColors.current
    Column(modifier = Modifier.fillMaxSize()) {
        Surface(color = MaterialTheme.colorScheme.surface, tonalElevation = 2.dp) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = onBack) {
                    Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
                }
                Text("Bookmarks", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Medium)
            }
        }

        if (bookmarks.isEmpty()) {
            Box(modifier = Modifier.fillMaxSize().padding(32.dp), contentAlignment = Alignment.Center) {
                Text(
                    text = "No bookmarks yet. Tap the star icon on the New Entry screen to save frequent transactions for 1-tap logging.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center
                )
            }
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(bookmarks, key = { it.id }) { bm ->
                    Card(
                        shape = RoundedCornerShape(14.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        border = BorderStroke(1.dp, ledgerColors.cardBorder)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(Icons.Rounded.Bookmark, contentDescription = null, tint = ledgerColors.warning)
                            Spacer(modifier = Modifier.width(10.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = bm.bookmarkTitle?.takeIf { it.isNotBlank() } ?: bm.categoryName.ifBlank { bm.transactionType.label },
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = CurrencyFormatter.formatInr(bm.amountPaise),
                                    fontFamily = JetBrainsMonoFamily,
                                    fontSize = 13.sp,
                                    color = if (bm.transactionType == TransactionType.INCOME) ledgerColors.income else ledgerColors.expense
                                )
                            }
                            TextButton(onClick = { onUseBookmark(bm) }) { Text("Log") }
                            IconButton(onClick = { onRemoveBookmark(bm) }) {
                                Icon(Icons.Rounded.Delete, contentDescription = "Remove bookmark", tint = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                }
            }
        }
    }
}
