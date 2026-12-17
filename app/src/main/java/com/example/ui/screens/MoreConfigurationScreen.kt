package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.InputChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.model.ThemeMode
import com.example.data.repository.AppPreferences
import com.example.data.util.WorldCurrencyCatalog
import com.example.ui.components.ClickAnimationCatalog
import com.example.ui.components.ClickSoundCatalog
import com.example.ui.theme.LocalLedgerColors

private val CoralSettingValue = Color(0xFFF45B4E)

private data class ChoiceDialogState(
    val title: String,
    val options: List<String>,
    val selected: String,
    val onSelect: (String) -> Unit
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun ConfigurationSettingsScreen(
    preferences: AppPreferences,
    onBack: () -> Unit,
    onUpdatePreferences: ((AppPreferences) -> AppPreferences) -> Unit,
    onOpenIncomeCategories: () -> Unit,
    onOpenExpenseCategories: () -> Unit,
    onOpenBudgets: () -> Unit,
    onOpenRepeatSettings: () -> Unit,
    onSetThemeMode: (ThemeMode) -> Unit,
    onRequestSetupPin: () -> Unit,
    onDisablePin: () -> Unit,
    onToggleFingerprint: (Boolean) -> Unit = {},
    onOpenEncryptionSecurity: () -> Unit = {},
    onOpenMainCurrencyPicker: () -> Unit = {},
    onOpenSubCurrencyPicker: () -> Unit = {},
    onOpenClickSoundPicker: () -> Unit,
    onOpenClickAnimationPicker: () -> Unit,
    onToggleBudgetWarningAlerts: (Boolean) -> Unit = {}
) {
    BackHandler { onBack() }
    val ledgerColors = LocalLedgerColors.current

    var choiceDialog by remember { mutableStateOf<ChoiceDialogState?>(null) }
    var showTagDialog by remember { mutableStateOf(false) }
    var showInputButtonDialog by remember { mutableStateOf(false) }
    var showStyleDialog by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.surface)
    ) {
        // Top App Bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 4.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(
                onClick = onBack,
                modifier = Modifier.testTag("config_back_button")
            ) {
                Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
            }
            Text(
                text = "Configuration",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Medium
            )
        }
        HorizontalDivider(thickness = 0.5.dp, color = ledgerColors.cardBorder)

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(bottom = 96.dp)
        ) {
            // Section 1: Category/Repeat (matches Screenshot 4)
            item { RealbyteSettingSectionHeader("Category/Repeat") }
            item {
                RealbyteSettingRow(
                    title = "Income Category Setting",
                    testTag = "cfg_income_categories",
                    onClick = onOpenIncomeCategories
                )
                RealbyteSettingRow(
                    title = "Expenses Category Setting",
                    testTag = "cfg_expense_categories",
                    onClick = onOpenExpenseCategories
                )
                RealbyteSettingRow(
                    title = "Subcategory",
                    value = if (preferences.subcategoryEnabled) "ON" else "OFF",
                    testTag = "cfg_subcategory_toggle",
                    onClick = {
                        onUpdatePreferences { it.copy(subcategoryEnabled = !it.subcategoryEnabled) }
                    }
                )
                RealbyteSettingRow(
                    title = "Budget Setting",
                    testTag = "cfg_budget_setting",
                    onClick = onOpenBudgets
                )
                RealbyteSettingRow(
                    title = "Budget 80% Alerts",
                    value = if (preferences.budgetWarningNotificationsEnabled) "ON" else "OFF",
                    testTag = "cfg_budget_warning_alerts",
                    onClick = {
                        val next = !preferences.budgetWarningNotificationsEnabled
                        onUpdatePreferences { it.copy(budgetWarningNotificationsEnabled = next) }
                        onToggleBudgetWarningAlerts(next)
                    }
                )
                RealbyteSettingRow(
                    title = "Tag Settings",
                    value = "${preferences.savedTags.size} tags",
                    testTag = "cfg_tag_settings",
                    onClick = { showTagDialog = true }
                )
                RealbyteSettingRow(
                    title = "Repeat Setting",
                    testTag = "cfg_repeat_setting",
                    onClick = onOpenRepeatSettings
                )
            }

            // Section 2: Configuration (matches Screenshots 3 & 4)
            item { RealbyteSettingSectionHeader("Configuration") }
            item {
                RealbyteSettingRow(
                    title = "Main Currency Setting",
                    value = WorldCurrencyCatalog.formatPreferenceLabel(preferences.mainCurrency),
                    testTag = "cfg_main_currency",
                    onClick = onOpenMainCurrencyPicker
                )
                RealbyteSettingRow(
                    title = "Sub Currency Setting",
                    value = if (preferences.subCurrency.equals("None", ignoreCase = true) || preferences.subCurrency.isBlank()) {
                        ""
                    } else {
                        WorldCurrencyCatalog.formatPreferenceLabel(preferences.subCurrency)
                    },
                    testTag = "cfg_sub_currency",
                    onClick = onOpenSubCurrencyPicker
                )
                RealbyteSettingRow(
                    title = "Start Screen (Daily/Calendar)",
                    value = preferences.startScreen,
                    testTag = "cfg_start_screen",
                    onClick = {
                        choiceDialog = ChoiceDialogState(
                            title = "Start Screen",
                            options = listOf("Daily", "Calendar", "Monthly", "Summary"),
                            selected = preferences.startScreen,
                            onSelect = { chosen -> onUpdatePreferences { it.copy(startScreen = chosen) } }
                        )
                    }
                )
                RealbyteSettingRow(
                    title = "Monthly Start Date",
                    value = "Every ${preferences.monthlyStartDate}",
                    testTag = "cfg_monthly_start_date",
                    onClick = {
                        choiceDialog = ChoiceDialogState(
                            title = "Monthly Start Date",
                            options = (1..28).map { "Every $it" },
                            selected = "Every ${preferences.monthlyStartDate}",
                            onSelect = { chosen ->
                                val day = chosen.removePrefix("Every ").toIntOrNull() ?: 1
                                onUpdatePreferences { it.copy(monthlyStartDate = day) }
                            }
                        )
                    }
                )
                RealbyteSettingRow(
                    title = "Weekly Start Day",
                    value = preferences.weeklyStartDay,
                    testTag = "cfg_weekly_start_day",
                    onClick = {
                        choiceDialog = ChoiceDialogState(
                            title = "Weekly Start Day",
                            options = listOf("Sunday", "Monday", "Saturday"),
                            selected = preferences.weeklyStartDay,
                            onSelect = { chosen -> onUpdatePreferences { it.copy(weeklyStartDay = chosen) } }
                        )
                    }
                )
                RealbyteSettingRow(
                    title = "Carry-over Setting",
                    value = if (preferences.carryOverEnabled) "ON" else "OFF",
                    testTag = "cfg_carry_over",
                    onClick = {
                        onUpdatePreferences { it.copy(carryOverEnabled = !it.carryOverEnabled) }
                    }
                )
                RealbyteSettingRow(
                    title = "Swipe",
                    value = preferences.swipeMode,
                    testTag = "cfg_swipe_mode",
                    onClick = {
                        choiceDialog = ChoiceDialogState(
                            title = "Swipe Action",
                            options = listOf("To Change Date", "To Change Tab", "OFF"),
                            selected = preferences.swipeMode,
                            onSelect = { chosen -> onUpdatePreferences { it.copy(swipeMode = chosen) } }
                        )
                    }
                )
                RealbyteSettingRow(
                    title = "Income-Expenses Color Setting",
                    value = preferences.colorSetting,
                    testTag = "cfg_color_setting",
                    onClick = {
                        choiceDialog = ChoiceDialogState(
                            title = "Income-Expenses Color Setting",
                            options = listOf("Set. A", "Set. B", "Set. C"),
                            selected = preferences.colorSetting,
                            onSelect = { chosen -> onUpdatePreferences { it.copy(colorSetting = chosen) } }
                        )
                    }
                )
                RealbyteSettingRow(
                    title = "Time Input",
                    value = preferences.timeInputMode,
                    testTag = "cfg_time_input",
                    onClick = {
                        choiceDialog = ChoiceDialogState(
                            title = "Time Input",
                            options = listOf("Input Only, Desc.", "Date & Time", "Date Only"),
                            selected = preferences.timeInputMode,
                            onSelect = { chosen -> onUpdatePreferences { it.copy(timeInputMode = chosen) } }
                        )
                    }
                )
                RealbyteSettingRow(
                    title = "Show description",
                    value = if (preferences.showDescription) "ON" else "OFF",
                    testTag = "cfg_show_description",
                    onClick = {
                        onUpdatePreferences { it.copy(showDescription = !it.showDescription) }
                    }
                )
                RealbyteSettingRow(
                    title = "Autocomplete",
                    value = if (preferences.autocompleteEnabled) "ON" else "OFF",
                    testTag = "cfg_autocomplete",
                    onClick = {
                        onUpdatePreferences { it.copy(autocompleteEnabled = !it.autocompleteEnabled) }
                    }
                )
                RealbyteSettingRow(
                    title = "Input order",
                    value = preferences.inputOrder,
                    testTag = "cfg_input_order",
                    onClick = {
                        choiceDialog = ChoiceDialogState(
                            title = "Input Order",
                            options = listOf("From Amount", "From Category", "From Account"),
                            selected = preferences.inputOrder,
                            onSelect = { chosen -> onUpdatePreferences { it.copy(inputOrder = chosen) } }
                        )
                    }
                )
                RealbyteSettingRow(
                    title = "Input Button Settings",
                    value = if (preferences.calcBarDefaultOn) "Calc ON" else "",
                    testTag = "cfg_input_button_settings",
                    onClick = { showInputButtonDialog = true }
                )
            }

            // Section 3: Other (matches Screenshots 3 & 5)
            item { RealbyteSettingSectionHeader("Other") }
            item {
                RealbyteSettingRow(
                    title = "Passcode",
                    value = if (preferences.pinEnabled && preferences.hasPinConfigured) "ON" else "OFF",
                    testTag = "cfg_passcode",
                    onClick = {
                        if (preferences.pinEnabled && preferences.hasPinConfigured) onDisablePin() else onRequestSetupPin()
                    }
                )
                RealbyteSettingRow(
                    title = "Fingerprint Lock",
                    value = if (preferences.fingerprintEnabled) "ON" else "OFF",
                    testTag = "cfg_fingerprint_lock",
                    onClick = {
                        onToggleFingerprint(!preferences.fingerprintEnabled)
                    }
                )
                RealbyteSettingRow(
                    title = "End-to-End Encryption",
                    value = if (preferences.e2eeCustomPassphraseEnabled) "Zero-Knowledge" else "AES-256 ON",
                    testTag = "cfg_e2ee_security",
                    onClick = onOpenEncryptionSecurity
                )
                RealbyteSettingRow(
                    title = "Alarm Setting",
                    value = if (preferences.alarmEnabled) "ON" else "OFF",
                    testTag = "cfg_alarm_setting",
                    onClick = {
                        onUpdatePreferences { it.copy(alarmEnabled = !it.alarmEnabled) }
                    }
                )
                RealbyteSettingRow(
                    title = "Quick add",
                    value = if (preferences.quickAddEnabled) "ON" else "OFF",
                    testTag = "cfg_quick_add",
                    onClick = {
                        onUpdatePreferences { it.copy(quickAddEnabled = !it.quickAddEnabled) }
                    }
                )
                val systemInDarkCfg = isSystemInDarkTheme()
                val isAutoSystemCfg = preferences.themeMode == ThemeMode.SYSTEM
                val isEffectiveDarkCfg = when (preferences.themeMode) {
                    ThemeMode.DARK -> true
                    ThemeMode.LIGHT -> false
                    ThemeMode.SYSTEM -> systemInDarkCfg
                }
                RealbyteSwitchSettingRow(
                    title = "Dark Theme",
                    subtitle = when {
                        isAutoSystemCfg -> "Following phone setting (${if (systemInDarkCfg) "Dark" else "Light"})"
                        isEffectiveDarkCfg -> "Comfortable low-light dark appearance enabled"
                        else -> "Bright daylight appearance enabled"
                    },
                    checked = isEffectiveDarkCfg,
                    testTag = "cfg_dark_theme_switch",
                    onCheckedChange = { enableDark ->
                        onSetThemeMode(if (enableDark) ThemeMode.DARK else ThemeMode.LIGHT)
                    }
                )
                RealbyteSwitchSettingRow(
                    title = "Auto (Follow System Theme)",
                    subtitle = if (isAutoSystemCfg) {
                        "Detected phone mode: ${if (systemInDarkCfg) "Dark" else "Light"}"
                    } else {
                        "Automatically switch based on system dark mode"
                    },
                    checked = isAutoSystemCfg,
                    testTag = "cfg_auto_system_theme_switch",
                    onCheckedChange = { useSystem ->
                        if (useSystem) {
                            onSetThemeMode(ThemeMode.SYSTEM)
                        } else {
                            onSetThemeMode(if (systemInDarkCfg) ThemeMode.DARK else ThemeMode.LIGHT)
                        }
                    }
                )
                RealbyteSettingRow(
                    title = "Style",
                    value = preferences.themeMode.label,
                    testTag = "cfg_style_theme",
                    onClick = { showStyleDialog = true }
                )
                RealbyteSettingRow(
                    title = "Click Sound (12 Styles)",
                    value = if (preferences.clickSoundEnabled) {
                        ClickSoundCatalog.resolve(preferences.clickSoundStyleId).name
                    } else {
                        "OFF"
                    },
                    testTag = "cfg_click_sound",
                    onClick = onOpenClickSoundPicker
                )
                RealbyteSettingRow(
                    title = "Click Animation (12 Styles)",
                    value = if (preferences.clickAnimationEnabled) {
                        ClickAnimationCatalog.resolve(preferences.clickAnimationStyleId).name
                    } else {
                        "OFF"
                    },
                    testTag = "cfg_click_animation",
                    onClick = onOpenClickAnimationPicker
                )
                RealbyteSettingRow(
                    title = "Language Setting",
                    value = preferences.languageSetting,
                    testTag = "cfg_language_setting",
                    onClick = {
                        choiceDialog = ChoiceDialogState(
                            title = "Language Setting",
                            options = listOf("English", "हिन्दी (Hinglish)"),
                            selected = preferences.languageSetting,
                            onSelect = { chosen -> onUpdatePreferences { it.copy(languageSetting = chosen) } }
                        )
                    }
                )
            }
        }
    }

    // Choice Picker Dialog
    choiceDialog?.let { dlg ->
        AlertDialog(
            onDismissRequest = { choiceDialog = null },
            title = { Text(dlg.title) },
            text = {
                LazyColumn(modifier = Modifier.height(minOf(dlg.options.size * 50, 320).dp)) {
                    items(dlg.options.size) { idx ->
                        val opt = dlg.options[idx]
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    dlg.onSelect(opt)
                                    choiceDialog = null
                                }
                                .padding(vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            RadioButton(
                                selected = opt == dlg.selected,
                                onClick = {
                                    dlg.onSelect(opt)
                                    choiceDialog = null
                                }
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(opt, style = MaterialTheme.typography.bodyLarge)
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { choiceDialog = null }) { Text("Close") }
            }
        )
    }

    // Tag Manager Dialog
    if (showTagDialog) {
        var newTag by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showTagDialog = false },
            title = { Text("Tag Settings") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        OutlinedTextField(
                            value = newTag,
                            onValueChange = { if (it.length <= 24) newTag = it },
                            placeholder = { Text("Add new tag") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        Button(
                            onClick = {
                                val cleaned = newTag.trim()
                                if (cleaned.isNotEmpty()) {
                                    onUpdatePreferences { prefs ->
                                        prefs.copy(savedTags = (prefs.savedTags + cleaned).distinct().take(30))
                                    }
                                    newTag = ""
                                }
                            },
                            shape = RoundedCornerShape(10.dp),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 14.dp)
                        ) {
                            Icon(Icons.Rounded.Add, contentDescription = "Add tag", modifier = Modifier.size(18.dp))
                        }
                    }
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        preferences.savedTags.forEach { tag ->
                            InputChip(
                                selected = false,
                                onClick = {
                                    onUpdatePreferences { prefs ->
                                        prefs.copy(savedTags = prefs.savedTags.filterNot { it == tag })
                                    }
                                },
                                label = { Text("#$tag") },
                                trailingIcon = {
                                    Icon(Icons.Rounded.Close, contentDescription = "Remove $tag", modifier = Modifier.size(14.dp))
                                }
                            )
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showTagDialog = false }) { Text("Done") }
            }
        )
    }

    // Input Button Settings Dialog
    if (showInputButtonDialog) {
        AlertDialog(
            onDismissRequest = { showInputButtonDialog = false },
            title = { Text("Input Button Settings") },
            text = {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Show Calculator Row (+ - × ÷)", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                        Text(
                            text = "Keep math operators open automatically in Amount keypad",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(
                        checked = preferences.calcBarDefaultOn,
                        onCheckedChange = { checked ->
                            onUpdatePreferences { it.copy(calcBarDefaultOn = checked) }
                        }
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = { showInputButtonDialog = false }) { Text("Done") }
            }
        )
    }

    // Style / Theme Dialog
    if (showStyleDialog) {
        AlertDialog(
            onDismissRequest = { showStyleDialog = false },
            title = { Text("App Style") },
            text = {
                Column {
                    ThemeMode.entries.forEach { mode ->
                        val desc = when (mode) {
                            ThemeMode.SYSTEM -> "Auto-detect device dark/light preference"
                            ThemeMode.LIGHT -> "Always use comfortable daylight theme"
                            ThemeMode.DARK -> "Always use night dark theme"
                        }
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    onSetThemeMode(mode)
                                    showStyleDialog = false
                                }
                                .padding(vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            RadioButton(
                                selected = preferences.themeMode == mode,
                                onClick = {
                                    onSetThemeMode(mode)
                                    showStyleDialog = false
                                }
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Column {
                                Text(mode.label, style = MaterialTheme.typography.bodyLarge)
                                Text(
                                    text = desc,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showStyleDialog = false }) { Text("Close") }
            }
        )
    }
}

@Composable
internal fun RealbyteSettingSectionHeader(title: String) {
    val ledgerColors = LocalLedgerColors.current
    Surface(
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Medium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 18.dp, vertical = 11.dp)
            )
            HorizontalDivider(thickness = 0.5.dp, color = ledgerColors.cardBorder)
        }
    }
}

@Composable
internal fun RealbyteSettingRow(
    title: String,
    value: String = "",
    testTag: String,
    onClick: () -> Unit
) {
    val ledgerColors = LocalLedgerColors.current
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.surface)
            .clickable(onClick = onClick)
            .testTag(testTag)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 18.dp, vertical = 16.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.weight(1f)
            )
            if (value.isNotBlank()) {
                Spacer(modifier = Modifier.width(12.dp))
                Text(
                    text = value,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Medium,
                    color = CoralSettingValue
                )
            }
        }
        HorizontalDivider(thickness = 0.5.dp, color = ledgerColors.cardBorder.copy(alpha = 0.7f))
    }
}

@Composable
internal fun RealbyteSwitchSettingRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    testTag: String,
    onCheckedChange: (Boolean) -> Unit
) {
    val ledgerColors = LocalLedgerColors.current
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.surface)
            .clickable { onCheckedChange(!checked) }
            .testTag("${testTag}_row")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 18.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Spacer(modifier = Modifier.width(12.dp))
            Switch(
                checked = checked,
                onCheckedChange = onCheckedChange,
                modifier = Modifier.testTag(testTag)
            )
        }
        HorizontalDivider(thickness = 0.5.dp, color = ledgerColors.cardBorder.copy(alpha = 0.7f))
    }
}
