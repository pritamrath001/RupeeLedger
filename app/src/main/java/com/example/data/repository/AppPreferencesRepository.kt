package com.example.data.repository

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.data.model.Account
import com.example.data.model.ThemeMode
import com.example.security.DeviceKeystoreCipher
import com.example.security.PinKdf
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

private val Context.appPrefsDataStore: DataStore<Preferences> by preferencesDataStore(name = "rupee_ledger_prefs")

data class DeletedAccountRecord(
    val id: String,
    val name: String,
    val group: String,
    val balancePaise: Long,
    val iconKey: String,
    val colorHex: Long,
    val note: String?,
    val deletedAtMillis: Long
) {
    fun toAccount(): Account = Account(
        id = "",
        name = name,
        group = group,
        balancePaise = balancePaise,
        iconKey = iconKey,
        colorHex = colorHex,
        note = note
    )
}

enum class PinVerifyOutcome {
    SUCCESS,
    WRONG_PIN,
    LOCKED_OUT
}

data class AppPreferences(
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val pinEnabled: Boolean = false,
    val hasPinConfigured: Boolean = false,
    val fingerprintEnabled: Boolean = false,
    val securityLockedOut: Boolean = false,
    val lockedAccountEmail: String = "",
    // Configuration -> Category / Repeat
    val subcategoryEnabled: Boolean = true,
    val savedTags: List<String> = listOf("Office", "Family", "Trip", "Personal"),
    // Configuration -> Main
    val mainCurrency: String = "INR (₹)",
    val subCurrency: String = "None",
    val startScreen: String = "Daily",
    val monthlyStartDate: Int = 1,
    val weeklyStartDay: String = "Sunday",
    val carryOverEnabled: Boolean = false,
    val swipeMode: String = "To Change Date",
    val colorSetting: String = "Set. A",
    val timeInputMode: String = "Input Only, Desc.",
    val showDescription: Boolean = false,
    val autocompleteEnabled: Boolean = true,
    val inputOrder: String = "From Amount",
    val calcBarDefaultOn: Boolean = false,
    // Configuration -> Other
    val alarmEnabled: Boolean = true,
    val quickAddEnabled: Boolean = false,
    val languageSetting: String = "English",
    // Accounts Settings
    val transferExpenseMode: String = "Exclude from Income/Expense",
    val cardExpenseDisplayConfig: String = "A. At the time",
    val deletedAccounts: List<DeletedAccountRecord> = emptyList(),
    // Backup Settings (enabled by default for email-backed accounts)
    val googleAutoBackupEnabled: Boolean = true,
    val lastCloudBackupMillis: Long = 0L,
    val registeredBackupEmail: String = "",
    val lastSyncedUserId: String = "",
    val pendingCloudSync: Boolean = false,
    // First-open Bitgurukul Welcome Splash
    val hasSeenBrandSplash: Boolean = false,
    // Personalization: 120 Fonts, 12 In-App Themes, 20 Switchable Mobile Logos
    val appFontId: String = "plus_jakarta_sans",
    val appThemeId: String = "heritage_teal",
    val appLogoId: String = "logo_01",
    // Tactile Feedback: Independent Click Sound & Click Animation (12 styles each)
    val clickSoundEnabled: Boolean = true,
    val clickAnimationEnabled: Boolean = true,
    val clickSoundStyleId: String = "crystal_bubble",
    val clickAnimationStyleId: String = "sparkle_burst",
    // End-to-End Encryption (E2EE) & Anti-Leak Privacy
    val e2eeCustomPassphraseEnabled: Boolean = false,
    val e2eeKeyFingerprint: String = "",
    val screenshotProtectionEnabled: Boolean = false,
    val budgetWarningNotificationsEnabled: Boolean = true
)

class AppPreferencesRepository(private val context: Context) {

    private val keyThemeMode = stringPreferencesKey("theme_mode")
    private val keyPinEnabled = booleanPreferencesKey("pin_enabled")
    private val keyPinHash = stringPreferencesKey("pin_hash")
    private val keyFingerprintEnabled = booleanPreferencesKey("fingerprint_enabled")
    private val keyFailedPinAttempts = intPreferencesKey("security_failed_pin_attempts")
    private val keyFailedBiometricAttempts = intPreferencesKey("security_failed_biometric_attempts")
    private val keySecurityLockedOut = booleanPreferencesKey("security_locked_out")
    private val keyLockedAccountEmail = stringPreferencesKey("security_locked_account_email")

    private val keySubcategoryEnabled = booleanPreferencesKey("cfg_subcategory")
    private val keySavedTags = stringPreferencesKey("cfg_saved_tags")
    private val keyMainCurrency = stringPreferencesKey("cfg_main_currency")
    private val keySubCurrency = stringPreferencesKey("cfg_sub_currency")
    private val keyStartScreen = stringPreferencesKey("cfg_start_screen")
    private val keyMonthlyStartDate = intPreferencesKey("cfg_monthly_start_date")
    private val keyWeeklyStartDay = stringPreferencesKey("cfg_weekly_start_day")
    private val keyCarryOver = booleanPreferencesKey("cfg_carry_over")
    private val keySwipeMode = stringPreferencesKey("cfg_swipe_mode")
    private val keyColorSetting = stringPreferencesKey("cfg_color_setting")
    private val keyTimeInputMode = stringPreferencesKey("cfg_time_input")
    private val keyShowDescription = booleanPreferencesKey("cfg_show_description")
    private val keyAutocomplete = booleanPreferencesKey("cfg_autocomplete")
    private val keyInputOrder = stringPreferencesKey("cfg_input_order")
    private val keyCalcBarDefault = booleanPreferencesKey("cfg_calc_bar_default")
    private val keyAlarmEnabled = booleanPreferencesKey("cfg_alarm")
    private val keyQuickAdd = booleanPreferencesKey("cfg_quick_add")
    private val keyLanguage = stringPreferencesKey("cfg_language")

    private val keyTransferExpenseMode = stringPreferencesKey("acc_transfer_expense")
    private val keyCardExpenseConfig = stringPreferencesKey("acc_card_expense_cfg")
    private val keyDeletedAccounts = stringPreferencesKey("acc_deleted_archive")
    private val keyGoogleAutoBackup = booleanPreferencesKey("backup_google_auto")
    private val keyLastCloudBackup = stringPreferencesKey("backup_last_cloud_ms")
    private val keyRegisteredBackupEmail = stringPreferencesKey("backup_registered_email")
    private val keyLastSyncedUserId = stringPreferencesKey("backup_last_synced_uid")
    private val keyPendingCloudSync = booleanPreferencesKey("backup_pending_cloud_sync")
    private val keyHasSeenBrandSplash = booleanPreferencesKey("has_seen_brand_splash")
    private val keyAppFontId = stringPreferencesKey("pref_app_font_id")
    private val keyAppThemeId = stringPreferencesKey("pref_app_theme_id")
    private val keyAppLogoId = stringPreferencesKey("pref_app_logo_id")
    private val keyClickSoundEnabled = booleanPreferencesKey("pref_click_sound_enabled")
    private val keyClickAnimationEnabled = booleanPreferencesKey("pref_click_animation_enabled")
    private val keyClickSoundStyleId = stringPreferencesKey("pref_click_sound_style_id")
    private val keyClickAnimationStyleId = stringPreferencesKey("pref_click_animation_style_id")
    private val keyE2eeCustomPassphraseEnabled = booleanPreferencesKey("e2ee_custom_passphrase_enabled")
    private val keyE2eeWrappedPassphrase = stringPreferencesKey("e2ee_wrapped_passphrase")
    private val keyE2eeKeyFingerprint = stringPreferencesKey("e2ee_key_fingerprint")
    private val keyScreenshotProtection = booleanPreferencesKey("security_screenshot_shield_v2")
    private val keyBudgetWarningNotifications = booleanPreferencesKey("cfg_budget_warning_notifications")

    val preferencesFlow: Flow<AppPreferences> = context.appPrefsDataStore.data.map { prefs ->
        AppPreferences(
            themeMode = ThemeMode.fromRaw(prefs[keyThemeMode] ?: ThemeMode.SYSTEM.name),
            pinEnabled = prefs[keyPinEnabled] ?: false,
            hasPinConfigured = !prefs[keyPinHash].isNullOrBlank(),
            fingerprintEnabled = prefs[keyFingerprintEnabled] ?: false,
            securityLockedOut = prefs[keySecurityLockedOut] ?: false,
            lockedAccountEmail = prefs[keyLockedAccountEmail].orEmpty(),
            subcategoryEnabled = prefs[keySubcategoryEnabled] ?: true,
            savedTags = parseStringList(prefs[keySavedTags]) ?: listOf("Office", "Family", "Trip", "Personal"),
            mainCurrency = prefs[keyMainCurrency] ?: "INR (₹)",
            subCurrency = prefs[keySubCurrency] ?: "None",
            startScreen = prefs[keyStartScreen] ?: "Daily",
            monthlyStartDate = (prefs[keyMonthlyStartDate] ?: 1).coerceIn(1, 28),
            weeklyStartDay = prefs[keyWeeklyStartDay] ?: "Sunday",
            carryOverEnabled = prefs[keyCarryOver] ?: false,
            swipeMode = prefs[keySwipeMode] ?: "To Change Date",
            colorSetting = prefs[keyColorSetting] ?: "Set. A",
            timeInputMode = prefs[keyTimeInputMode] ?: "Input Only, Desc.",
            showDescription = prefs[keyShowDescription] ?: false,
            autocompleteEnabled = prefs[keyAutocomplete] ?: true,
            inputOrder = prefs[keyInputOrder] ?: "From Amount",
            calcBarDefaultOn = prefs[keyCalcBarDefault] ?: false,
            alarmEnabled = prefs[keyAlarmEnabled] ?: true,
            quickAddEnabled = prefs[keyQuickAdd] ?: false,
            languageSetting = prefs[keyLanguage] ?: "English",
            transferExpenseMode = prefs[keyTransferExpenseMode] ?: "Exclude from Income/Expense",
            cardExpenseDisplayConfig = prefs[keyCardExpenseConfig] ?: "A. At the time",
            deletedAccounts = parseDeletedAccounts(prefs[keyDeletedAccounts]),
            googleAutoBackupEnabled = prefs[keyGoogleAutoBackup] ?: true,
            lastCloudBackupMillis = prefs[keyLastCloudBackup]?.toLongOrNull() ?: 0L,
            registeredBackupEmail = prefs[keyRegisteredBackupEmail].orEmpty(),
            lastSyncedUserId = prefs[keyLastSyncedUserId].orEmpty(),
            pendingCloudSync = prefs[keyPendingCloudSync] ?: false,
            hasSeenBrandSplash = prefs[keyHasSeenBrandSplash] ?: false,
            appFontId = prefs[keyAppFontId] ?: "plus_jakarta_sans",
            appThemeId = prefs[keyAppThemeId] ?: "heritage_teal",
            appLogoId = prefs[keyAppLogoId] ?: "logo_01",
            clickSoundEnabled = prefs[keyClickSoundEnabled] ?: true,
            clickAnimationEnabled = prefs[keyClickAnimationEnabled] ?: true,
            clickSoundStyleId = prefs[keyClickSoundStyleId] ?: "crystal_bubble",
            clickAnimationStyleId = prefs[keyClickAnimationStyleId] ?: "sparkle_burst",
            e2eeCustomPassphraseEnabled = prefs[keyE2eeCustomPassphraseEnabled] ?: false,
            e2eeKeyFingerprint = prefs[keyE2eeKeyFingerprint].orEmpty(),
            screenshotProtectionEnabled = prefs[keyScreenshotProtection] ?: false,
            budgetWarningNotificationsEnabled = prefs[keyBudgetWarningNotifications] ?: true
        )
    }.flowOn(Dispatchers.IO)

    suspend fun setThemeMode(mode: ThemeMode) {
        context.appPrefsDataStore.edit { it[keyThemeMode] = mode.name }
    }

    suspend fun setPin(pin: String) {
        require(pin.length == 4 && pin.all { it.isDigit() }) { "PIN must be 4 digits" }
        val hashed = withContext(Dispatchers.Default) { PinKdf.hashPin(pin) }
        context.appPrefsDataStore.edit { prefs ->
            prefs[keyPinHash] = hashed
            prefs[keyPinEnabled] = true
            prefs[keyFailedPinAttempts] = 0
            prefs[keySecurityLockedOut] = false
            prefs[keyLockedAccountEmail] = ""
        }
    }

    suspend fun disablePin() {
        context.appPrefsDataStore.edit { prefs ->
            prefs[keyPinEnabled] = false
            prefs.remove(keyPinHash)
            prefs[keyFailedPinAttempts] = 0
        }
    }

    suspend fun setFingerprintEnabled(enabled: Boolean) {
        context.appPrefsDataStore.edit { prefs ->
            prefs[keyFingerprintEnabled] = enabled
            prefs[keyFailedBiometricAttempts] = 0
        }
    }

    suspend fun verifyPin(pin: String): Boolean {
        val currentHash = context.appPrefsDataStore.data.first()[keyPinHash]
        val matched = withContext(Dispatchers.Default) { PinKdf.verifyPin(pin, currentHash) }
        if (matched && PinKdf.isLegacyHash(currentHash)) {
            val upgraded = withContext(Dispatchers.Default) { PinKdf.hashPin(pin) }
            context.appPrefsDataStore.edit { prefs -> prefs[keyPinHash] = upgraded }
        }
        return matched
    }

    /**
     * Atomically verifies the 4-digit PIN and silently tracks wrong attempts.
     * On the 3rd wrong attempt, locks the app and requires same-email Google sign-in.
     */
    suspend fun verifyPinAndTrackAttempt(pin: String, accountEmail: String): PinVerifyOutcome {
        val storedHash = context.appPrefsDataStore.data.first()[keyPinHash]
        val matched = withContext(Dispatchers.Default) { PinKdf.verifyPin(pin, storedHash) }
        val upgradedHash = if (matched && PinKdf.isLegacyHash(storedHash)) {
            withContext(Dispatchers.Default) { PinKdf.hashPin(pin) }
        } else {
            null
        }
        var outcome = PinVerifyOutcome.WRONG_PIN
        context.appPrefsDataStore.edit { prefs ->
            if (matched) {
                if (upgradedHash != null) {
                    prefs[keyPinHash] = upgradedHash
                }
                prefs[keyFailedPinAttempts] = 0
                prefs[keyFailedBiometricAttempts] = 0
                prefs[keySecurityLockedOut] = false
                prefs[keyLockedAccountEmail] = ""
                outcome = PinVerifyOutcome.SUCCESS
            } else {
                val nextAttempts = (prefs[keyFailedPinAttempts] ?: 0) + 1
                prefs[keyFailedPinAttempts] = nextAttempts
                if (nextAttempts >= MAX_PIN_ATTEMPTS) {
                    prefs[keySecurityLockedOut] = true
                    val normalized = accountEmail.trim().lowercase()
                    if (normalized.isNotEmpty()) {
                        prefs[keyLockedAccountEmail] = normalized
                    }
                    outcome = PinVerifyOutcome.LOCKED_OUT
                } else {
                    outcome = PinVerifyOutcome.WRONG_PIN
                }
            }
        }
        return outcome
    }

    /**
     * Silently tracks failed fingerprint attempts.
     * On the 5th failed attempt (or system biometric lockout), locks the app and requires same-email Google sign-in.
     */
    suspend fun recordFailedBiometricAttempt(accountEmail: String, forceLockout: Boolean = false): Boolean {
        var lockedOut = false
        context.appPrefsDataStore.edit { prefs ->
            val nextAttempts = if (forceLockout) {
                MAX_BIOMETRIC_ATTEMPTS
            } else {
                (prefs[keyFailedBiometricAttempts] ?: 0) + 1
            }
            prefs[keyFailedBiometricAttempts] = nextAttempts
            if (nextAttempts >= MAX_BIOMETRIC_ATTEMPTS) {
                prefs[keySecurityLockedOut] = true
                val normalized = accountEmail.trim().lowercase()
                if (normalized.isNotEmpty()) {
                    prefs[keyLockedAccountEmail] = normalized
                }
                lockedOut = true
            }
        }
        return lockedOut
    }

    suspend fun resetSecurityAttempts() {
        context.appPrefsDataStore.edit { prefs ->
            prefs[keyFailedPinAttempts] = 0
            prefs[keyFailedBiometricAttempts] = 0
        }
    }

    suspend fun unlockAfterEmailReauth(clearPin: Boolean = false) {
        context.appPrefsDataStore.edit { prefs ->
            prefs[keySecurityLockedOut] = false
            prefs[keyFailedPinAttempts] = 0
            prefs[keyFailedBiometricAttempts] = 0
            prefs[keyLockedAccountEmail] = ""
            if (clearPin) {
                prefs[keyPinEnabled] = false
                prefs.remove(keyPinHash)
            }
        }
    }

    suspend fun updatePreferences(transform: (AppPreferences) -> AppPreferences) {
        context.appPrefsDataStore.edit { prefs ->
            val current = AppPreferences(
                themeMode = ThemeMode.fromRaw(prefs[keyThemeMode] ?: ThemeMode.SYSTEM.name),
                pinEnabled = prefs[keyPinEnabled] ?: false,
                hasPinConfigured = !prefs[keyPinHash].isNullOrBlank(),
                fingerprintEnabled = prefs[keyFingerprintEnabled] ?: false,
                securityLockedOut = prefs[keySecurityLockedOut] ?: false,
                lockedAccountEmail = prefs[keyLockedAccountEmail].orEmpty(),
                subcategoryEnabled = prefs[keySubcategoryEnabled] ?: true,
                savedTags = parseStringList(prefs[keySavedTags]) ?: listOf("Office", "Family", "Trip", "Personal"),
                mainCurrency = prefs[keyMainCurrency] ?: "INR (₹)",
                subCurrency = prefs[keySubCurrency] ?: "None",
                startScreen = prefs[keyStartScreen] ?: "Daily",
                monthlyStartDate = (prefs[keyMonthlyStartDate] ?: 1).coerceIn(1, 28),
                weeklyStartDay = prefs[keyWeeklyStartDay] ?: "Sunday",
                carryOverEnabled = prefs[keyCarryOver] ?: false,
                swipeMode = prefs[keySwipeMode] ?: "To Change Date",
                colorSetting = prefs[keyColorSetting] ?: "Set. A",
                timeInputMode = prefs[keyTimeInputMode] ?: "Input Only, Desc.",
                showDescription = prefs[keyShowDescription] ?: false,
                autocompleteEnabled = prefs[keyAutocomplete] ?: true,
                inputOrder = prefs[keyInputOrder] ?: "From Amount",
                calcBarDefaultOn = prefs[keyCalcBarDefault] ?: false,
                alarmEnabled = prefs[keyAlarmEnabled] ?: true,
                quickAddEnabled = prefs[keyQuickAdd] ?: false,
                languageSetting = prefs[keyLanguage] ?: "English",
                transferExpenseMode = prefs[keyTransferExpenseMode] ?: "Exclude from Income/Expense",
                cardExpenseDisplayConfig = prefs[keyCardExpenseConfig] ?: "A. At the time",
                deletedAccounts = parseDeletedAccounts(prefs[keyDeletedAccounts]),
                googleAutoBackupEnabled = prefs[keyGoogleAutoBackup] ?: true,
                lastCloudBackupMillis = prefs[keyLastCloudBackup]?.toLongOrNull() ?: 0L,
                registeredBackupEmail = prefs[keyRegisteredBackupEmail].orEmpty(),
                lastSyncedUserId = prefs[keyLastSyncedUserId].orEmpty(),
                pendingCloudSync = prefs[keyPendingCloudSync] ?: false,
                hasSeenBrandSplash = prefs[keyHasSeenBrandSplash] ?: false,
                appFontId = prefs[keyAppFontId] ?: "plus_jakarta_sans",
                appThemeId = prefs[keyAppThemeId] ?: "heritage_teal",
                appLogoId = prefs[keyAppLogoId] ?: "logo_01",
                clickSoundEnabled = prefs[keyClickSoundEnabled] ?: true,
                clickAnimationEnabled = prefs[keyClickAnimationEnabled] ?: true,
                clickSoundStyleId = prefs[keyClickSoundStyleId] ?: "crystal_bubble",
                clickAnimationStyleId = prefs[keyClickAnimationStyleId] ?: "sparkle_burst",
                e2eeCustomPassphraseEnabled = prefs[keyE2eeCustomPassphraseEnabled] ?: false,
                e2eeKeyFingerprint = prefs[keyE2eeKeyFingerprint].orEmpty(),
                screenshotProtectionEnabled = prefs[keyScreenshotProtection] ?: false,
                budgetWarningNotificationsEnabled = prefs[keyBudgetWarningNotifications] ?: true
            )
            val updated = transform(current)
            prefs[keyThemeMode] = updated.themeMode.name
            prefs[keySubcategoryEnabled] = updated.subcategoryEnabled
            prefs[keySavedTags] = JSONArray(updated.savedTags).toString()
            prefs[keyMainCurrency] = updated.mainCurrency
            prefs[keySubCurrency] = updated.subCurrency
            prefs[keyStartScreen] = updated.startScreen
            prefs[keyMonthlyStartDate] = updated.monthlyStartDate.coerceIn(1, 28)
            prefs[keyWeeklyStartDay] = updated.weeklyStartDay
            prefs[keyCarryOver] = updated.carryOverEnabled
            prefs[keySwipeMode] = updated.swipeMode
            prefs[keyColorSetting] = updated.colorSetting
            prefs[keyTimeInputMode] = updated.timeInputMode
            prefs[keyShowDescription] = updated.showDescription
            prefs[keyAutocomplete] = updated.autocompleteEnabled
            prefs[keyInputOrder] = updated.inputOrder
            prefs[keyCalcBarDefault] = updated.calcBarDefaultOn
            prefs[keyAlarmEnabled] = updated.alarmEnabled
            prefs[keyQuickAdd] = updated.quickAddEnabled
            prefs[keyLanguage] = updated.languageSetting
            prefs[keyTransferExpenseMode] = updated.transferExpenseMode
            prefs[keyCardExpenseConfig] = updated.cardExpenseDisplayConfig
            prefs[keyDeletedAccounts] = encodeDeletedAccounts(updated.deletedAccounts)
            prefs[keyGoogleAutoBackup] = updated.googleAutoBackupEnabled
            prefs[keyLastCloudBackup] = updated.lastCloudBackupMillis.toString()
            prefs[keyRegisteredBackupEmail] = updated.registeredBackupEmail.trim()
            prefs[keyLastSyncedUserId] = updated.lastSyncedUserId.trim()
            prefs[keyPendingCloudSync] = updated.pendingCloudSync
            prefs[keyHasSeenBrandSplash] = updated.hasSeenBrandSplash
            prefs[keyAppFontId] = updated.appFontId
            prefs[keyAppThemeId] = updated.appThemeId
            prefs[keyAppLogoId] = updated.appLogoId
            prefs[keyClickSoundEnabled] = updated.clickSoundEnabled
            prefs[keyClickAnimationEnabled] = updated.clickAnimationEnabled
            prefs[keyClickSoundStyleId] = updated.clickSoundStyleId
            prefs[keyClickAnimationStyleId] = updated.clickAnimationStyleId
            prefs[keyBudgetWarningNotifications] = updated.budgetWarningNotificationsEnabled
        }
    }

    suspend fun getPreferencesOnce(): AppPreferences {
        return preferencesFlow.first()
    }

    suspend fun setPendingCloudSync(pending: Boolean) {
        context.appPrefsDataStore.edit { prefs ->
            prefs[keyPendingCloudSync] = pending
        }
    }

    suspend fun markCloudSynced(uid: String, email: String, syncedAtMillis: Long) {
        context.appPrefsDataStore.edit { prefs ->
            prefs[keyLastSyncedUserId] = uid.trim()
            if (email.isNotBlank()) {
                prefs[keyRegisteredBackupEmail] = email.trim()
            }
            prefs[keyLastCloudBackup] = syncedAtMillis.toString()
            prefs[keyPendingCloudSync] = false
            prefs[keyGoogleAutoBackup] = true
        }
    }

    suspend fun clearCloudSessionState() {
        context.appPrefsDataStore.edit { prefs ->
            prefs.remove(keyLastSyncedUserId)
            prefs.remove(keyLastCloudBackup)
            prefs.remove(keyRegisteredBackupEmail)
            prefs[keyPendingCloudSync] = false
            prefs.remove(keyE2eeWrappedPassphrase)
            prefs[keyE2eeCustomPassphraseEnabled] = false
            prefs.remove(keyE2eeKeyFingerprint)
        }
    }

    suspend fun archiveDeletedAccount(account: Account) {
        updatePreferences { current ->
            val record = DeletedAccountRecord(
                id = account.id.ifBlank { "del_${System.currentTimeMillis()}" },
                name = account.name,
                group = account.group,
                balancePaise = account.balancePaise,
                iconKey = account.iconKey,
                colorHex = account.colorHex,
                note = account.note,
                deletedAtMillis = System.currentTimeMillis()
            )
            val next = (listOf(record) + current.deletedAccounts.filterNot { it.id == record.id }).take(30)
            current.copy(deletedAccounts = next)
        }
    }

    suspend fun removeDeletedAccountRecord(recordId: String) {
        updatePreferences { current ->
            current.copy(deletedAccounts = current.deletedAccounts.filterNot { it.id == recordId })
        }
    }

    suspend fun saveCustomVaultPassphrase(passphrase: String, keyFingerprint: String) {
        val cleaned = passphrase.trim()
        require(cleaned.length >= 6) { "Secret passphrase must be at least 6 characters" }
        val wrapped = DeviceKeystoreCipher.encrypt(cleaned)
        context.appPrefsDataStore.edit { prefs ->
            prefs[keyE2eeWrappedPassphrase] = wrapped
            prefs[keyE2eeCustomPassphraseEnabled] = true
            prefs[keyE2eeKeyFingerprint] = keyFingerprint
        }
    }

    suspend fun getDecryptedVaultPassphrase(): String? {
        val prefs = context.appPrefsDataStore.data.first()
        if (prefs[keyE2eeCustomPassphraseEnabled] != true) return null
        val wrapped = prefs[keyE2eeWrappedPassphrase] ?: return null
        return DeviceKeystoreCipher.decrypt(wrapped).takeIf { it.isNotBlank() }
    }

    suspend fun clearCustomVaultPassphrase(autoKeyFingerprint: String) {
        context.appPrefsDataStore.edit { prefs ->
            prefs.remove(keyE2eeWrappedPassphrase)
            prefs[keyE2eeCustomPassphraseEnabled] = false
            prefs[keyE2eeKeyFingerprint] = autoKeyFingerprint
        }
    }

    suspend fun updateKeyFingerprint(fingerprint: String) {
        context.appPrefsDataStore.edit { prefs ->
            prefs[keyE2eeKeyFingerprint] = fingerprint
        }
    }

    suspend fun setScreenshotProtectionEnabled(enabled: Boolean) {
        context.appPrefsDataStore.edit { prefs ->
            prefs[keyScreenshotProtection] = enabled
        }
    }

    private fun parseStringList(raw: String?): List<String>? {
        if (raw.isNullOrBlank()) return null
        return runCatching {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val v = arr.optString(i).trim()
                    if (v.isNotEmpty()) add(v)
                }
            }
        }.getOrNull()
    }

    private fun parseDeletedAccounts(raw: String?): List<DeletedAccountRecord> {
        if (raw.isNullOrBlank()) return emptyList()
        val decoded = DeviceKeystoreCipher.decrypt(raw)
        if (decoded.isBlank()) return emptyList()
        return runCatching {
            val arr = JSONArray(decoded)
            buildList {
                for (i in 0 until arr.length()) {
                    val o = arr.getJSONObject(i)
                    add(
                        DeletedAccountRecord(
                            id = o.optString("id"),
                            name = o.optString("name", "Account"),
                            group = o.optString("group", "OTHER"),
                            balancePaise = o.optLong("balancePaise", 0L),
                            iconKey = o.optString("iconKey", "wallet"),
                            colorHex = o.optLong("colorHex", 0xFF2563EB),
                            note = o.optString("note").takeIf { it.isNotBlank() },
                            deletedAtMillis = o.optLong("deletedAtMillis", System.currentTimeMillis())
                        )
                    )
                }
            }
        }.getOrDefault(emptyList())
    }

    private fun encodeDeletedAccounts(items: List<DeletedAccountRecord>): String {
        val arr = JSONArray()
        items.forEach { r ->
            arr.put(JSONObject().apply {
                put("id", r.id)
                put("name", r.name)
                put("group", r.group)
                put("balancePaise", r.balancePaise)
                put("iconKey", r.iconKey)
                put("colorHex", r.colorHex)
                if (!r.note.isNullOrBlank()) put("note", r.note)
                put("deletedAtMillis", r.deletedAtMillis)
            })
        }
        return DeviceKeystoreCipher.encrypt(arr.toString())
    }

    companion object {
        const val MAX_PIN_ATTEMPTS = 3
        const val MAX_BIOMETRIC_ATTEMPTS = 5
    }
}
