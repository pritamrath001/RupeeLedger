package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.Backspace
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Backup
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Restore
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.Account
import com.example.data.model.AccountGroup
import com.example.data.repository.AppPreferences
import com.example.data.repository.DeletedAccountRecord
import com.example.data.util.CalculatorEvaluator
import com.example.data.util.CurrencyFormatter
import com.example.data.util.LedgerDateUtils
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.LocalLedgerColors

private enum class AccountsSettingsSubPage {
    MENU,
    ACCOUNT_GROUP,
    ACCOUNTS_LIST,
    DELETED_GROUPS,
    DELETED_ACCOUNTS
}

@Composable
internal fun AccountsSettingsScreen(
    preferences: AppPreferences,
    accounts: List<Account>,
    onBack: () -> Unit,
    onUpdatePreferences: ((AppPreferences) -> AppPreferences) -> Unit,
    onSaveAccount: (Account) -> Unit,
    onDeleteAccount: (Account) -> Unit,
    onToggleAccountHidden: (Account) -> Unit,
    onRestoreDeletedAccount: (DeletedAccountRecord) -> Unit,
    onClearDeletedAccount: (String) -> Unit
) {
    val ledgerColors = LocalLedgerColors.current
    var subPage by remember { mutableStateOf(AccountsSettingsSubPage.MENU) }
    var showTransferDialog by remember { mutableStateOf(false) }
    var showCardConfigDialog by remember { mutableStateOf(false) }

    var editingAccount by remember { mutableStateOf<Account?>(null) }
    var defaultGroup by remember { mutableStateOf(AccountGroup.SAVINGS) }
    var showAccountEditor by remember { mutableStateOf(false) }

    BackHandler {
        if (subPage != AccountsSettingsSubPage.MENU) {
            subPage = AccountsSettingsSubPage.MENU
        } else {
            onBack()
        }
    }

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
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(
                    onClick = {
                        if (subPage != AccountsSettingsSubPage.MENU) subPage = AccountsSettingsSubPage.MENU
                        else onBack()
                    },
                    modifier = Modifier.testTag("accounts_settings_back")
                ) {
                    Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
                }
                Text(
                    text = when (subPage) {
                        AccountsSettingsSubPage.MENU -> "Accounts"
                        AccountsSettingsSubPage.ACCOUNT_GROUP -> "Account Group"
                        AccountsSettingsSubPage.ACCOUNTS_LIST -> "Accounts Setting"
                        AccountsSettingsSubPage.DELETED_GROUPS -> "Deleted account group"
                        AccountsSettingsSubPage.DELETED_ACCOUNTS -> "Deleted accounts"
                    },
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Medium
                )
            }
            if (subPage == AccountsSettingsSubPage.ACCOUNTS_LIST || subPage == AccountsSettingsSubPage.ACCOUNT_GROUP) {
                IconButton(
                    onClick = {
                        editingAccount = null
                        defaultGroup = AccountGroup.SAVINGS
                        showAccountEditor = true
                    },
                    modifier = Modifier.testTag("accounts_settings_add_btn")
                ) {
                    Icon(Icons.Rounded.Add, contentDescription = "Add Account")
                }
            }
        }
        HorizontalDivider(thickness = 0.5.dp, color = ledgerColors.cardBorder)

        when (subPage) {
            AccountsSettingsSubPage.MENU -> {
                // Exact Screenshot 2 list
                Column(modifier = Modifier.fillMaxSize()) {
                    RealbyteSettingRow(
                        title = "Account Group",
                        testTag = "acc_cfg_group",
                        onClick = { subPage = AccountsSettingsSubPage.ACCOUNT_GROUP }
                    )
                    RealbyteSettingRow(
                        title = "Accounts Setting",
                        testTag = "acc_cfg_setting",
                        onClick = { subPage = AccountsSettingsSubPage.ACCOUNTS_LIST }
                    )
                    RealbyteSettingRow(
                        title = "Deleted account group",
                        testTag = "acc_cfg_deleted_group",
                        onClick = { subPage = AccountsSettingsSubPage.DELETED_GROUPS }
                    )
                    RealbyteSettingRow(
                        title = "Deleted accounts",
                        value = if (preferences.deletedAccounts.isEmpty()) "" else "${preferences.deletedAccounts.size}",
                        testTag = "acc_cfg_deleted_accounts",
                        onClick = { subPage = AccountsSettingsSubPage.DELETED_ACCOUNTS }
                    )
                    RealbyteSettingRow(
                        title = "Transfer-Expense setting",
                        value = if (preferences.transferExpenseMode == "Exclude from Income/Expense") "" else preferences.transferExpenseMode,
                        testTag = "acc_cfg_transfer_expense",
                        onClick = { showTransferDialog = true }
                    )
                    RealbyteSettingRow(
                        title = "Card expenses display config",
                        value = preferences.cardExpenseDisplayConfig,
                        testTag = "acc_cfg_card_display",
                        onClick = { showCardConfigDialog = true }
                    )
                }
            }

            AccountsSettingsSubPage.ACCOUNT_GROUP -> {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(bottom = 96.dp)
                ) {
                    items(AccountGroup.entries) { group ->
                        val list = accounts.filter { it.accountGroup == group }
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    editingAccount = null
                                    defaultGroup = group
                                    showAccountEditor = true
                                }
                                .padding(horizontal = 18.dp, vertical = 15.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column {
                                Text(group.label, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium)
                                Text(
                                    text = "${list.size} account${if (list.size == 1) "" else "s"} • Tap to add",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Text(
                                text = CurrencyFormatter.formatInr(list.sumOf { it.balancePaise }, showDecimalsIfWhole = true),
                                fontFamily = JetBrainsMonoFamily,
                                fontSize = 14.sp,
                                color = ledgerColors.income
                            )
                        }
                        HorizontalDivider(thickness = 0.5.dp, color = ledgerColors.cardBorder)
                    }
                }
            }

            AccountsSettingsSubPage.ACCOUNTS_LIST -> {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(bottom = 96.dp)
                ) {
                    items(accounts, key = { it.id }) { acc ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    editingAccount = acc
                                    showAccountEditor = true
                                }
                                .padding(horizontal = 16.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(acc.name, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium)
                                Text(
                                    text = "${acc.accountGroup.label} • ${CurrencyFormatter.formatInr(acc.balancePaise, showDecimalsIfWhole = true)}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Switch(
                                checked = !acc.hidden,
                                onCheckedChange = { onToggleAccountHidden(acc) }
                            )
                            IconButton(onClick = {
                                editingAccount = acc
                                showAccountEditor = true
                            }) {
                                Icon(Icons.Rounded.Edit, contentDescription = "Edit account")
                            }
                            IconButton(onClick = { onDeleteAccount(acc) }) {
                                Icon(Icons.Rounded.DeleteOutline, contentDescription = "Delete account", tint = ledgerColors.expense)
                            }
                        }
                        HorizontalDivider(thickness = 0.5.dp, color = ledgerColors.cardBorder)
                    }
                }
            }

            AccountsSettingsSubPage.DELETED_GROUPS -> {
                val deletedByGroup = remember(preferences.deletedAccounts) {
                    preferences.deletedAccounts.groupBy { AccountGroup.fromRaw(it.group) }
                }
                if (deletedByGroup.isEmpty()) {
                    Box(modifier = Modifier.fillMaxSize().padding(32.dp), contentAlignment = Alignment.Center) {
                        Text(
                            text = "No deleted account groups yet.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                } else {
                    LazyColumn(modifier = Modifier.fillMaxSize()) {
                        deletedByGroup.forEach { (group, itemsInGroup) ->
                            item(key = "del_grp_${group.name}") {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable { subPage = AccountsSettingsSubPage.DELETED_ACCOUNTS }
                                        .padding(horizontal = 18.dp, vertical = 15.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(group.label, style = MaterialTheme.typography.bodyLarge)
                                    Text(
                                        text = "${itemsInGroup.size} archived",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                HorizontalDivider(thickness = 0.5.dp, color = ledgerColors.cardBorder)
                            }
                        }
                    }
                }
            }

            AccountsSettingsSubPage.DELETED_ACCOUNTS -> {
                if (preferences.deletedAccounts.isEmpty()) {
                    Box(modifier = Modifier.fillMaxSize().padding(32.dp), contentAlignment = Alignment.Center) {
                        Text(
                            text = "No deleted accounts. Any account you delete will appear here so you can restore it anytime.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center
                        )
                    }
                } else {
                    LazyColumn(modifier = Modifier.fillMaxSize()) {
                        items(preferences.deletedAccounts, key = { it.id }) { rec ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(rec.name, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium)
                                    Text(
                                        text = "${AccountGroup.fromRaw(rec.group).label} • ${CurrencyFormatter.formatInr(rec.balancePaise, showDecimalsIfWhole = true)} • Deleted ${LedgerDateUtils.formatDateOnly(rec.deletedAtMillis)}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                TextButton(
                                    onClick = { onRestoreDeletedAccount(rec) },
                                    modifier = Modifier.testTag("restore_account_${rec.id}")
                                ) {
                                    Text("Restore", fontWeight = FontWeight.Bold)
                                }
                                IconButton(onClick = { onClearDeletedAccount(rec.id) }) {
                                    Icon(Icons.Rounded.DeleteOutline, contentDescription = "Permanently remove", tint = ledgerColors.expense)
                                }
                            }
                            HorizontalDivider(thickness = 0.5.dp, color = ledgerColors.cardBorder)
                        }
                    }
                }
            }
        }
    }

    if (showAccountEditor) {
        val nextOrder = (accounts.maxOfOrNull { it.sortOrder } ?: -1L) + 1L
        AccountEditorDialog(
            existing = editingAccount,
            defaultGroup = defaultGroup,
            nextSortOrder = nextOrder,
            onDismiss = { showAccountEditor = false },
            onSave = { acc ->
                onSaveAccount(acc)
                showAccountEditor = false
            },
            onDelete = editingAccount?.let { acc ->
                {
                    onDeleteAccount(acc)
                    showAccountEditor = false
                }
            }
        )
    }

    if (showTransferDialog) {
        val options = listOf(
            "Exclude from Income/Expense",
            "Show in Statement Only",
            "Include Transfer Fees"
        )
        AlertDialog(
            onDismissRequest = { showTransferDialog = false },
            title = { Text("Transfer-Expense setting") },
            text = {
                Column {
                    options.forEach { opt ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    onUpdatePreferences { it.copy(transferExpenseMode = opt) }
                                    showTransferDialog = false
                                }
                                .padding(vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            RadioButton(
                                selected = preferences.transferExpenseMode == opt,
                                onClick = {
                                    onUpdatePreferences { it.copy(transferExpenseMode = opt) }
                                    showTransferDialog = false
                                }
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(opt, style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { showTransferDialog = false }) { Text("Close") } }
        )
    }

    if (showCardConfigDialog) {
        val options = listOf(
            "A. At the time",
            "B. On payment date",
            "C. Statement cycle"
        )
        AlertDialog(
            onDismissRequest = { showCardConfigDialog = false },
            title = { Text("Card expenses display config") },
            text = {
                Column {
                    options.forEach { opt ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    onUpdatePreferences { it.copy(cardExpenseDisplayConfig = opt) }
                                    showCardConfigDialog = false
                                }
                                .padding(vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            RadioButton(
                                selected = preferences.cardExpenseDisplayConfig == opt,
                                onClick = {
                                    onUpdatePreferences { it.copy(cardExpenseDisplayConfig = opt) }
                                    showCardConfigDialog = false
                                }
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(opt, style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { showCardConfigDialog = false }) { Text("Close") } }
        )
    }
}

@Composable
internal fun CalcBoxScreen(onBack: () -> Unit) {
    BackHandler { onBack() }
    val ledgerColors = LocalLedgerColors.current
    var expr by remember { mutableStateOf("") }
    var lastResult by remember { mutableStateOf("0") }

    val liveEval = CalculatorEvaluator.evaluate(expr)?.let { CalculatorEvaluator.formatResult(it) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.surface)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 4.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onBack, modifier = Modifier.testTag("calcbox_back")) {
                Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
            }
            Text("CalcBox", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Medium)
        }
        HorizontalDivider(thickness = 0.5.dp, color = ledgerColors.cardBorder)

        // Display Panel
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .padding(20.dp),
            verticalArrangement = Arrangement.Bottom,
            horizontalAlignment = Alignment.End
        ) {
            Text(
                text = if (expr.isBlank()) "0" else expr,
                fontFamily = JetBrainsMonoFamily,
                fontSize = 32.sp,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface,
                textAlign = TextAlign.End
            )
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = "= ${CurrencyFormatter.symbol} ${liveEval ?: lastResult}",
                fontFamily = JetBrainsMonoFamily,
                fontSize = 20.sp,
                color = ledgerColors.income
            )
        }

        HorizontalDivider(color = ledgerColors.cardBorder)
        val rows = listOf(
            listOf("C", "÷", "×", "⌫"),
            listOf("7", "8", "9", "-"),
            listOf("4", "5", "6", "+"),
            listOf("1", "2", "3", "="),
            listOf("00", "0", ".", "=")
        )
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            rows.forEach { row ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    row.forEach { key ->
                        val isEquals = key == "="
                        val isOp = key in listOf("+", "-", "×", "÷", "C", "⌫")
                        Button(
                            onClick = {
                                when (key) {
                                    "C" -> {
                                        expr = ""
                                        lastResult = "0"
                                    }
                                    "⌫" -> if (expr.isNotEmpty()) expr = expr.dropLast(1)
                                    "=" -> {
                                        val res = CalculatorEvaluator.evaluate(expr)
                                        if (res != null) {
                                            val formatted = CalculatorEvaluator.formatResult(res)
                                            lastResult = formatted
                                            expr = formatted
                                        }
                                    }
                                    else -> if (expr.length < 28) expr += key
                                }
                            },
                            shape = RoundedCornerShape(12.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = when {
                                    isEquals -> Color(0xFFF45B4E)
                                    isOp -> MaterialTheme.colorScheme.secondaryContainer
                                    else -> MaterialTheme.colorScheme.surfaceContainerLow
                                },
                                contentColor = when {
                                    isEquals -> Color.White
                                    isOp -> MaterialTheme.colorScheme.onSecondaryContainer
                                    else -> MaterialTheme.colorScheme.onSurface
                                }
                            ),
                            contentPadding = PaddingValues(0.dp),
                            modifier = Modifier
                                .weight(1f)
                                .height(54.dp)
                        ) {
                            if (key == "⌫") {
                                Icon(Icons.AutoMirrored.Rounded.Backspace, contentDescription = "Backspace")
                            } else {
                                Text(key, fontFamily = JetBrainsMonoFamily, fontSize = 20.sp, fontWeight = FontWeight.SemiBold)
                            }
                        }
                    }
                }
            }
        }
    }
}


