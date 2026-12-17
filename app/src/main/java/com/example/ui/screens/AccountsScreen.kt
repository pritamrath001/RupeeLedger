package com.example.ui.screens

import androidx.activity.compose.BackHandler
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.BarChart
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.ImportExport
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Print
import androidx.compose.material.icons.rounded.SwapVert
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.model.Account
import com.example.data.model.AccountGroup
import com.example.data.model.Category
import com.example.data.model.CategoryType
import com.example.data.model.LedgerTransaction
import com.example.data.model.MonthlyBudget
import com.example.data.util.AccountStatementReportData
import com.example.data.util.BudgetAlertLevel
import com.example.data.util.BudgetEnforcementEngine
import com.example.data.util.CurrencyFormatter
import com.example.data.util.YearMonthKey
import com.example.ui.components.AccountStatementExportDialog
import com.example.ui.components.SponsoredScriptAdCard
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.LocalLedgerColors
import java.util.Calendar

private enum class AccountManageMode(val bannerTitle: String, val bannerHint: String) {
    NORMAL("", ""),
    EDIT("Modify Accounts", "Tap any account to edit details or balance"),
    SHOW_HIDE("Show / Hide Accounts", "Toggle accounts to show or hide them from overview"),
    DELETE("Delete Accounts", "Tap the delete icon on any account to remove it"),
    REORDER("Modify Orders", "Use arrows to arrange accounts within each group")
}

@Composable
fun AccountsScreen(
    selectedMonth: YearMonthKey,
    accounts: List<Account>,
    categories: List<Category>,
    transactions: List<LedgerTransaction>,
    budgets: List<MonthlyBudget>,
    initialSubSection: Int = 0, // 0 = Accounts, 1 = Budgets
    onSaveAccount: (Account) -> Unit,
    onDeleteAccount: (String) -> Unit,
    onToggleAccountHidden: (Account) -> Unit,
    onReorderAccounts: (List<String>) -> Unit,
    onSaveBudget: (MonthlyBudget) -> Unit,
    onDeleteBudget: (String) -> Unit,
    onAddTransactionForAccount: (String) -> Unit,
    onInspectingAccountChanged: (Boolean) -> Unit,
    onTransactionClick: (LedgerTransaction) -> Unit,
    onDownloadStatementPdf: (AccountStatementReportData) -> Unit,
    onPrintStatement: (AccountStatementReportData) -> Unit,
    onRecalculateBalances: () -> Unit = {},
    onSaveCategory: (Category) -> Unit = {},
    onExportCsv: () -> Unit = {},
    onImportCsv: () -> Unit = {},
    onExportJson: () -> Unit = {},
    onImportJson: () -> Unit = {}
) {
    val ledgerColors = LocalLedgerColors.current
    var selectedSection by remember(initialSubSection) { mutableIntStateOf(initialSubSection) }
    var inspectAccount by remember { mutableStateOf<Account?>(null) }
    var manageMode by remember { mutableStateOf(AccountManageMode.NORMAL) }
    var showOverflowMenu by remember { mutableStateOf(false) }
    var showReportView by remember { mutableStateOf(false) }
    var showStatementExportDialog by remember { mutableStateOf(false) }
    var showRecalculateDialog by remember { mutableStateOf(false) }
    var showLedgerExportImportDialog by remember { mutableStateOf(false) }

    var editingAccount by remember { mutableStateOf<Account?>(null) }
    var defaultNewGroup by remember { mutableStateOf(AccountGroup.SAVINGS) }
    var showAccountEditor by remember { mutableStateOf(false) }
    var pendingDeleteAccount by remember { mutableStateOf<Account?>(null) }

    var editingBudget by remember { mutableStateOf<MonthlyBudget?>(null) }
    var showBudgetEditor by remember { mutableStateOf(false) }

    // Exit manage mode or report view cleanly on system Back
    BackHandler(enabled = manageMode != AccountManageMode.NORMAL || showReportView) {
        if (manageMode != AccountManageMode.NORMAL) {
            manageMode = AccountManageMode.NORMAL
        } else {
            showReportView = false
        }
    }

    val visibleAccounts = remember(accounts) { accounts.filter { !it.hidden } }
    val hiddenCount = remember(accounts) { accounts.count { it.hidden } }

    val assetsPaise = remember(visibleAccounts) {
        visibleAccounts.filter { it.balancePaise > 0L }.sumOf { it.balancePaise }
    }
    val liabilitiesPaise = remember(visibleAccounts) {
        visibleAccounts.filter { it.balancePaise < 0L }.sumOf { -it.balancePaise }
    }
    val totalNetWorthPaise = assetsPaise - liabilitiesPaise

    // Keep inspected account synced with latest live balance
    val activeInspectedAccount = inspectAccount?.let { target ->
        accounts.firstOrNull { it.id == target.id }
    }

    LaunchedEffect(activeInspectedAccount != null) {
        onInspectingAccountChanged(activeInspectedAccount != null)
    }

    if (activeInspectedAccount != null) {
        AccountStatementScreen(
            account = activeInspectedAccount,
            initialMonth = selectedMonth,
            accounts = accounts,
            categories = categories,
            allAccountTransactions = transactions.filter {
                it.accountId == activeInspectedAccount.id || it.toAccountId == activeInspectedAccount.id
            },
            allLedgerTransactions = transactions,
            onBack = { inspectAccount = null },
            onEditAccount = {
                editingAccount = activeInspectedAccount
                showAccountEditor = true
            },
            onAddTransactionForAccount = onAddTransactionForAccount,
            onTransactionClick = onTransactionClick,
            onDownloadStatementPdf = onDownloadStatementPdf,
            onPrintStatement = onPrintStatement
        )
    } else {
        Column(modifier = Modifier.fillMaxSize()) {
            // Realbyte-style Top App Bar: "Accounts" + BarChart Report Toggle + 3-Dots Overflow Menu
            Surface(color = MaterialTheme.colorScheme.surface) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 16.dp, end = 6.dp, top = 8.dp, bottom = 6.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = if (selectedSection == 0) "Accounts" else "Monthly Budgets",
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.testTag("accounts_screen_title")
                        )

                        if (selectedSection == 0) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                // Accounts Asset/Group Report toggle (matching screenshot chart icon)
                                IconButton(
                                    onClick = {
                                        showReportView = !showReportView
                                        if (showReportView) manageMode = AccountManageMode.NORMAL
                                    },
                                    modifier = Modifier.testTag("accounts_report_toggle")
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.BarChart,
                                        contentDescription = "Accounts overview report",
                                        tint = if (showReportView) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
                                    )
                                }

                                // Three-dots Overflow Menu (Add, Edit/Modify, Show/Hide, Delete, Modify Orders)
                                Box {
                                    IconButton(
                                        onClick = { showOverflowMenu = true },
                                        modifier = Modifier.testTag("accounts_more_menu_button")
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.MoreVert,
                                            contentDescription = "Account options menu"
                                        )
                                    }

                                    DropdownMenu(
                                        expanded = showOverflowMenu,
                                        onDismissRequest = { showOverflowMenu = false },
                                        modifier = Modifier.width(210.dp)
                                    ) {
                                        DropdownMenuItem(
                                            text = { Text("Add", style = MaterialTheme.typography.bodyLarge) },
                                            leadingIcon = { Icon(Icons.Rounded.Add, contentDescription = null) },
                                            onClick = {
                                                showOverflowMenu = false
                                                manageMode = AccountManageMode.NORMAL
                                                editingAccount = null
                                                defaultNewGroup = AccountGroup.SAVINGS
                                                showAccountEditor = true
                                            },
                                            modifier = Modifier.testTag("menu_account_add")
                                        )
                                        DropdownMenuItem(
                                            text = { Text("Edit / Modify", style = MaterialTheme.typography.bodyLarge) },
                                            leadingIcon = { Icon(Icons.Rounded.Edit, contentDescription = null) },
                                            onClick = {
                                                showOverflowMenu = false
                                                showReportView = false
                                                manageMode = AccountManageMode.EDIT
                                            },
                                            modifier = Modifier.testTag("menu_account_edit")
                                        )
                                        DropdownMenuItem(
                                            text = { Text("Show/Hide", style = MaterialTheme.typography.bodyLarge) },
                                            leadingIcon = { Icon(Icons.Rounded.Visibility, contentDescription = null) },
                                            onClick = {
                                                showOverflowMenu = false
                                                showReportView = false
                                                manageMode = AccountManageMode.SHOW_HIDE
                                            },
                                            modifier = Modifier.testTag("menu_account_show_hide")
                                        )
                                        DropdownMenuItem(
                                            text = { Text("Delete", style = MaterialTheme.typography.bodyLarge) },
                                            leadingIcon = {
                                                Icon(
                                                    Icons.Rounded.DeleteOutline,
                                                    contentDescription = null,
                                                    tint = ledgerColors.expense
                                                )
                                            },
                                            onClick = {
                                                showOverflowMenu = false
                                                showReportView = false
                                                manageMode = AccountManageMode.DELETE
                                            },
                                            modifier = Modifier.testTag("menu_account_delete")
                                        )
                                        DropdownMenuItem(
                                            text = { Text("Modify Orders", style = MaterialTheme.typography.bodyLarge) },
                                            leadingIcon = { Icon(Icons.Rounded.SwapVert, contentDescription = null) },
                                            onClick = {
                                                showOverflowMenu = false
                                                showReportView = false
                                                manageMode = AccountManageMode.REORDER
                                            },
                                            modifier = Modifier.testTag("menu_account_modify_orders")
                                        )
                                        if (accounts.isNotEmpty()) {
                                            HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
                                            DropdownMenuItem(
                                                text = { Text("Statement PDF / Print", style = MaterialTheme.typography.bodyLarge) },
                                                leadingIcon = {
                                                    Icon(
                                                        Icons.Rounded.Print,
                                                        contentDescription = null,
                                                        tint = MaterialTheme.colorScheme.primary
                                                    )
                                                },
                                                onClick = {
                                                    showOverflowMenu = false
                                                    showStatementExportDialog = true
                                                },
                                                modifier = Modifier.testTag("menu_account_statement_export")
                                            )
                                            DropdownMenuItem(
                                                text = { Text("Sync / Recalculate Balances", style = MaterialTheme.typography.bodyLarge) },
                                                leadingIcon = {
                                                    Icon(
                                                        Icons.Rounded.Sync,
                                                        contentDescription = null,
                                                        tint = MaterialTheme.colorScheme.primary
                                                    )
                                                },
                                                onClick = {
                                                    showOverflowMenu = false
                                                    showRecalculateDialog = true
                                                },
                                                modifier = Modifier.testTag("menu_account_recalculate_balances")
                                            )
                                        }
                                        HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
                                        DropdownMenuItem(
                                            text = { Text("Export / Import (CSV / JSON)", style = MaterialTheme.typography.bodyLarge) },
                                            leadingIcon = {
                                                Icon(
                                                    Icons.Rounded.ImportExport,
                                                    contentDescription = null,
                                                    tint = MaterialTheme.colorScheme.primary
                                                )
                                            },
                                            onClick = {
                                                showOverflowMenu = false
                                                showLedgerExportImportDialog = true
                                            },
                                            modifier = Modifier.testTag("menu_account_export_import_ledger")
                                        )
                                    }
                                }
                            }
                        } else {
                            Button(
                                onClick = {
                                    editingBudget = null
                                    showBudgetEditor = true
                                },
                                shape = RoundedCornerShape(10.dp),
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                                modifier = Modifier
                                    .padding(end = 8.dp)
                                    .testTag("add_budget_button")
                            ) {
                                Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("Budget")
                            }
                        }
                    }

                    // Compact Sub-Tabs: Accounts | Budgets
                    TabRow(
                        selectedTabIndex = selectedSection,
                        containerColor = MaterialTheme.colorScheme.surface
                    ) {
                        Tab(
                            selected = selectedSection == 0,
                            onClick = { selectedSection = 0 },
                            modifier = Modifier.testTag("accounts_subtab_accounts"),
                            text = { Text("Accounts") }
                        )
                        val budgetAlerts = remember(budgets, transactions, selectedMonth) {
                            BudgetEnforcementEngine.evaluateMonthlyBudgetAlerts(
                                month = selectedMonth,
                                budgets = budgets,
                                transactions = transactions
                            )
                        }
                        Tab(
                            selected = selectedSection == 1,
                            onClick = {
                                selectedSection = 1
                                manageMode = AccountManageMode.NORMAL
                                showReportView = false
                            },
                            modifier = Modifier.testTag("accounts_subtab_budgets"),
                            text = {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Text("Budgets (${selectedMonth.shortMonthName()})")
                                    if (budgetAlerts.isNotEmpty()) {
                                        val badgeColor = if (budgetAlerts.any { it.level != BudgetAlertLevel.WARNING_80 }) {
                                            ledgerColors.expense
                                        } else {
                                            ledgerColors.warning
                                        }
                                        Surface(
                                            shape = CircleShape,
                                            color = badgeColor,
                                            modifier = Modifier.testTag("budgets_tab_alert_badge")
                                        ) {
                                            Text(
                                                text = "${budgetAlerts.size}",
                                                style = MaterialTheme.typography.labelSmall,
                                                fontWeight = FontWeight.Bold,
                                                color = Color.White,
                                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp)
                                            )
                                        }
                                    }
                                }
                            }
                        )
                    }
                }
            }

            if (selectedSection == 0) {
                // Active Management Mode Banner (Edit / Show-Hide / Delete / Modify Orders)
                if (manageMode != AccountManageMode.NORMAL) {
                    Surface(
                        color = MaterialTheme.colorScheme.primaryContainer,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 8.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = manageMode.bannerTitle,
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer
                                )
                                Text(
                                    text = manageMode.bannerHint,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.85f)
                                )
                            }
                            TextButton(
                                onClick = { manageMode = AccountManageMode.NORMAL },
                                modifier = Modifier.testTag("account_manage_done_button")
                            ) {
                                Text("Done", fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }

                // Crisp 3-Column Assets | Liabilities | Total Strip (exact Realbyte layout)
                Surface(
                    color = MaterialTheme.colorScheme.surface,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 12.dp, horizontal = 8.dp),
                        horizontalArrangement = Arrangement.SpaceEvenly
                    ) {
                        SummaryStripColumn(
                            label = stringResource(R.string.label_assets),
                            value = CurrencyFormatter.formatInr(assetsPaise, showDecimalsIfWhole = true),
                            valueColor = ledgerColors.income,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("accounts_summary_assets")
                        )
                        SummaryStripColumn(
                            label = stringResource(R.string.label_liabilities),
                            value = CurrencyFormatter.formatInr(liabilitiesPaise, showDecimalsIfWhole = true),
                            valueColor = ledgerColors.expense,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("accounts_summary_liabilities")
                        )
                        SummaryStripColumn(
                            label = "Total",
                            value = CurrencyFormatter.formatInr(totalNetWorthPaise, showDecimalsIfWhole = true),
                            valueColor = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("net_worth_amount")
                        )
                    }
                }
                HorizontalDivider(color = ledgerColors.cardBorder)

                if (showReportView) {
                    AccountsDistributionReport(
                        visibleAccounts = visibleAccounts,
                        assetsPaise = assetsPaise,
                        liabilitiesPaise = liabilitiesPaise
                    )
                } else {
                    // Full-width Realbyte-style grouped accounts list
                    val displaySource = if (manageMode == AccountManageMode.NORMAL) visibleAccounts else accounts

                    LazyColumn(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(MaterialTheme.colorScheme.surfaceContainerLowest),
                        contentPadding = PaddingValues(bottom = 96.dp)
                    ) {
                        AccountGroup.entries.forEach { group ->
                            val groupAccounts = displaySource.filter { it.accountGroup == group }
                            val groupVisibleSum = groupAccounts.filter { !it.hidden }.sumOf { it.balancePaise }

                            // Group Header Bar (light tinted full-width bar like Cash / Accounts / Card / Savings in screenshot)
                            item(key = "header_${group.name}") {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .background(MaterialTheme.colorScheme.surfaceContainerLow)
                                        .padding(start = 16.dp, end = 6.dp, top = 8.dp, bottom = 8.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = group.label,
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.Medium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Text(
                                            text = CurrencyFormatter.formatInr(groupVisibleSum, showDecimalsIfWhole = true),
                                            fontFamily = JetBrainsMonoFamily,
                                            fontWeight = FontWeight.Medium,
                                            fontSize = 13.sp,
                                            color = when {
                                                groupVisibleSum < 0L -> ledgerColors.expense
                                                groupVisibleSum > 0L -> ledgerColors.income
                                                else -> MaterialTheme.colorScheme.onSurface
                                            }
                                        )
                                        IconButton(
                                            onClick = {
                                                editingAccount = null
                                                defaultNewGroup = group
                                                showAccountEditor = true
                                            },
                                            modifier = Modifier
                                                .size(32.dp)
                                                .testTag("add_account_group_${group.name.lowercase()}")
                                        ) {
                                            Icon(
                                                imageVector = Icons.Rounded.Add,
                                                contentDescription = "Add account in ${group.label}",
                                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                                modifier = Modifier.size(18.dp)
                                            )
                                        }
                                    }
                                }
                                HorizontalDivider(thickness = 0.5.dp, color = ledgerColors.cardBorder)
                            }

                            if (groupAccounts.isEmpty()) {
                                item(key = "empty_${group.name}") {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .background(MaterialTheme.colorScheme.surface)
                                            .clickable {
                                                editingAccount = null
                                                defaultNewGroup = group
                                                showAccountEditor = true
                                            }
                                            .padding(horizontal = 16.dp, vertical = 12.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Text(
                                            text = "Tap + to add ${group.shortLabel} account",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.75f)
                                        )
                                    }
                                    HorizontalDivider(thickness = 0.5.dp, color = ledgerColors.cardBorder)
                                }
                            } else {
                                groupAccounts.forEachIndexed { idx, acc ->
                                    item(key = "acc_${acc.id}") {
                                        RealbyteAccountRow(
                                            account = acc,
                                            manageMode = manageMode,
                                            canMoveUp = idx > 0,
                                            canMoveDown = idx < groupAccounts.lastIndex,
                                            onRowClick = {
                                                when (manageMode) {
                                                    AccountManageMode.NORMAL -> inspectAccount = acc
                                                    AccountManageMode.EDIT -> {
                                                        editingAccount = acc
                                                        showAccountEditor = true
                                                    }
                                                    AccountManageMode.SHOW_HIDE -> onToggleAccountHidden(acc)
                                                    AccountManageMode.DELETE -> pendingDeleteAccount = acc
                                                    AccountManageMode.REORDER -> Unit
                                                }
                                            },
                                            onEditClick = {
                                                editingAccount = acc
                                                showAccountEditor = true
                                            },
                                            onToggleHidden = { onToggleAccountHidden(acc) },
                                            onDeleteClick = { pendingDeleteAccount = acc },
                                            onMoveUp = {
                                                if (idx > 0) {
                                                    val reordered = groupAccounts.map { it.id }.toMutableList()
                                                    val tmp = reordered[idx - 1]
                                                    reordered[idx - 1] = reordered[idx]
                                                    reordered[idx] = tmp
                                                    onReorderAccounts(reordered)
                                                }
                                            },
                                            onMoveDown = {
                                                if (idx < groupAccounts.lastIndex) {
                                                    val reordered = groupAccounts.map { it.id }.toMutableList()
                                                    val tmp = reordered[idx + 1]
                                                    reordered[idx + 1] = reordered[idx]
                                                    reordered[idx] = tmp
                                                    onReorderAccounts(reordered)
                                                }
                                            }
                                        )
                                        HorizontalDivider(thickness = 0.5.dp, color = ledgerColors.cardBorder)
                                    }
                                }
                            }
                        }

                        // Subtle footer pill when accounts are hidden so users never lose track of them
                        if (manageMode == AccountManageMode.NORMAL && hiddenCount > 0) {
                            item(key = "hidden_accounts_footer") {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(vertical = 16.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Surface(
                                        shape = RoundedCornerShape(20.dp),
                                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                                        modifier = Modifier
                                            .clickable { manageMode = AccountManageMode.SHOW_HIDE }
                                            .testTag("manage_hidden_accounts_chip")
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            Icon(
                                                imageVector = Icons.Rounded.VisibilityOff,
                                                contentDescription = null,
                                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                                modifier = Modifier.size(16.dp)
                                            )
                                            Text(
                                                text = "$hiddenCount hidden account${if (hiddenCount > 1) "s" else ""} • Tap to Show/Hide",
                                                style = MaterialTheme.typography.labelMedium,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        item(key = "accounts_footer_ad") {
                            SponsoredScriptAdCard(
                                slotTag = "accounts_footer",
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp)
                            )
                        }
                    }
                }
            } else {
                BudgetsManagementList(
                    selectedMonth = selectedMonth,
                    budgets = budgets,
                    transactions = transactions,
                    categories = categories,
                    onEditBudget = { b ->
                        editingBudget = b
                        showBudgetEditor = true
                    },
                    onDeleteBudget = onDeleteBudget
                )
            }
        }
    }

    if (showAccountEditor) {
        val nextOrder = (accounts.maxOfOrNull { it.sortOrder } ?: -1L) + 1L
        AccountEditorDialog(
            existing = editingAccount,
            defaultGroup = defaultNewGroup,
            nextSortOrder = nextOrder,
            onDismiss = { showAccountEditor = false },
            onSave = { acc ->
                onSaveAccount(acc)
                showAccountEditor = false
            },
            onDelete = editingAccount?.let { acc ->
                {
                    showAccountEditor = false
                    pendingDeleteAccount = acc
                }
            }
        )
    }

    pendingDeleteAccount?.let { accToDelete ->
        AlertDialog(
            onDismissRequest = { pendingDeleteAccount = null },
            title = { Text("Delete Account?") },
            text = {
                Text("Remove \"${accToDelete.name}\" from your accounts list? Existing transactions remain in history.")
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        onDeleteAccount(accToDelete.id)
                        if (inspectAccount?.id == accToDelete.id) inspectAccount = null
                        pendingDeleteAccount = null
                    },
                    modifier = Modifier.testTag("confirm_delete_account")
                ) {
                    Text("Delete", color = MaterialTheme.colorScheme.error, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingDeleteAccount = null }) {
                    Text("Cancel")
                }
            }
        )
    }

    if (showBudgetEditor) {
        BudgetEditorDialog(
            existing = editingBudget,
            selectedMonth = selectedMonth,
            expenseCategories = categories.filter { it.categoryType == CategoryType.EXPENSE },
            onDismiss = { showBudgetEditor = false },
            onSave = { budget ->
                onSaveBudget(budget)
                showBudgetEditor = false
            },
            onAddSubcategory = { category, newSub ->
                val updatedSubs = (category.subcategories + newSub).distinct().take(30)
                onSaveCategory(category.copy(subcategories = updatedSubs))
            }
        )
    }

    if (showStatementExportDialog && accounts.isNotEmpty()) {
        val defaultStartMs = remember(selectedMonth) {
            Calendar.getInstance().apply {
                set(Calendar.YEAR, selectedMonth.year)
                set(Calendar.MONTH, selectedMonth.month - 1)
                set(Calendar.DAY_OF_MONTH, 1)
            }.timeInMillis
        }
        val defaultEndMs = remember(selectedMonth) {
            Calendar.getInstance().apply {
                set(Calendar.YEAR, selectedMonth.year)
                set(Calendar.MONTH, selectedMonth.month - 1)
                set(Calendar.DAY_OF_MONTH, selectedMonth.daysInMonth())
            }.timeInMillis
        }
        AccountStatementExportDialog(
            accounts = accounts,
            initialAccount = visibleAccounts.firstOrNull() ?: accounts.first(),
            initialFromMillis = defaultStartMs,
            initialToMillis = defaultEndMs,
            allTransactions = transactions,
            categories = categories,
            onDismiss = { showStatementExportDialog = false },
            onDownloadPdf = { reportData ->
                showStatementExportDialog = false
                onDownloadStatementPdf(reportData)
            },
            onPrintStatement = { reportData ->
                showStatementExportDialog = false
                onPrintStatement(reportData)
            }
        )
    }

    if (showRecalculateDialog) {
        AlertDialog(
            onDismissRequest = { showRecalculateDialog = false },
            title = { Text("Sync Account Balances?") },
            text = {
                Text(
                    text = "This will recalculate every account's live balance strictly from all recorded Income (+), Expense (−), and Transfer entries starting from ${CurrencyFormatter.symbol}0.",
                    style = MaterialTheme.typography.bodyMedium
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showRecalculateDialog = false
                        onRecalculateBalances()
                    },
                    modifier = Modifier.testTag("confirm_recalculate_balances")
                ) {
                    Text("Recalculate", fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showRecalculateDialog = false }) {
                    Text("Cancel")
                }
            }
        )
    }

    if (showLedgerExportImportDialog) {
        AlertDialog(
            onDismissRequest = { showLedgerExportImportDialog = false },
            title = { Text("Export / Import Ledger") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = "Export all ${accounts.size} accounts and ${transactions.size} double-entry transactions as a formatted CSV spreadsheet or JSON archive, or import records back offline.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Button(
                        onClick = {
                            showLedgerExportImportDialog = false
                            onExportCsv()
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("accounts_export_csv_button")
                    ) {
                        Text("Export Double-Entry CSV (.csv)")
                    }
                    OutlinedButton(
                        onClick = {
                            showLedgerExportImportDialog = false
                            onImportCsv()
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("accounts_import_csv_button")
                    ) {
                        Text("Import CSV Ledger File (.csv)")
                    }
                    Button(
                        onClick = {
                            showLedgerExportImportDialog = false
                            onExportJson()
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("accounts_export_json_button")
                    ) {
                        Text("Export Formatted JSON (.json)")
                    }
                    OutlinedButton(
                        onClick = {
                            showLedgerExportImportDialog = false
                            onImportJson()
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("accounts_import_json_button")
                    ) {
                        Text("Import JSON Ledger File (.json)")
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showLedgerExportImportDialog = false }) {
                    Text("Close")
                }
            }
        )
    }
}

@Composable
private fun SummaryStripColumn(
    label: String,
    value: String,
    valueColor: Color,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(modifier = Modifier.height(3.dp))
        Text(
            text = value,
            fontFamily = JetBrainsMonoFamily,
            fontWeight = FontWeight.SemiBold,
            fontSize = 14.sp,
            color = valueColor,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun RealbyteAccountRow(
    account: Account,
    manageMode: AccountManageMode,
    canMoveUp: Boolean,
    canMoveDown: Boolean,
    onRowClick: () -> Unit,
    onEditClick: () -> Unit,
    onToggleHidden: () -> Unit,
    onDeleteClick: () -> Unit,
    onMoveUp: () -> Unit,
    onMoveDown: () -> Unit
) {
    val ledgerColors = LocalLedgerColors.current
    val accColor = Color(account.colorHex)
    val rowAlpha = if (account.hidden && manageMode != AccountManageMode.NORMAL) 0.55f else 1f

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.surface)
            .clickable(enabled = manageMode != AccountManageMode.REORDER) { onRowClick() }
            .padding(horizontal = 16.dp, vertical = 14.dp)
            .testTag("account_row_${account.id}"),
        verticalAlignment = Alignment.CenterVertically
    ) {
        // Subtle color indicator dot
        Box(
            modifier = Modifier
                .size(10.dp)
                .clip(CircleShape)
                .background(accColor.copy(alpha = rowAlpha))
        )
        Spacer(modifier = Modifier.width(12.dp))

        Column(
            modifier = Modifier
                .weight(1f)
                .alpha(rowAlpha)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    text = account.name,
                    style = MaterialTheme.typography.bodyLarge,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (account.hidden) {
                    Surface(
                        shape = RoundedCornerShape(6.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant
                    ) {
                        Text(
                            text = "Hidden",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }
                }
            }
            if (!account.note.isNullOrBlank()) {
                Text(
                    text = account.note,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        Spacer(modifier = Modifier.width(8.dp))

        when (manageMode) {
            AccountManageMode.NORMAL -> {
                Text(
                    text = CurrencyFormatter.formatInr(account.balancePaise, showDecimalsIfWhole = true),
                    fontFamily = JetBrainsMonoFamily,
                    fontWeight = FontWeight.Medium,
                    fontSize = 14.sp,
                    color = when {
                        account.balancePaise < 0L -> ledgerColors.expense
                        account.balancePaise > 0L -> ledgerColors.income
                        else -> MaterialTheme.colorScheme.onSurface
                    }
                )
            }
            AccountManageMode.EDIT -> {
                Text(
                    text = CurrencyFormatter.formatInr(account.balancePaise, showDecimalsIfWhole = true),
                    fontFamily = JetBrainsMonoFamily,
                    fontSize = 13.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(end = 6.dp)
                )
                IconButton(
                    onClick = onEditClick,
                    modifier = Modifier
                        .size(36.dp)
                        .testTag("edit_account_${account.id}")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Edit,
                        contentDescription = "Edit ${account.name}",
                        tint = MaterialTheme.colorScheme.primary
                    )
                }
            }
            AccountManageMode.SHOW_HIDE -> {
                Switch(
                    checked = !account.hidden,
                    onCheckedChange = { onToggleHidden() },
                    modifier = Modifier.testTag("toggle_visibility_${account.id}")
                )
            }
            AccountManageMode.DELETE -> {
                Text(
                    text = CurrencyFormatter.formatInr(account.balancePaise, showDecimalsIfWhole = true),
                    fontFamily = JetBrainsMonoFamily,
                    fontSize = 13.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(end = 4.dp)
                )
                IconButton(
                    onClick = onDeleteClick,
                    modifier = Modifier
                        .size(36.dp)
                        .testTag("delete_account_${account.id}")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.DeleteOutline,
                        contentDescription = "Delete ${account.name}",
                        tint = ledgerColors.expense
                    )
                }
            }
            AccountManageMode.REORDER -> {
                IconButton(
                    onClick = onMoveUp,
                    enabled = canMoveUp,
                    modifier = Modifier
                        .size(36.dp)
                        .testTag("move_up_${account.id}")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.KeyboardArrowUp,
                        contentDescription = "Move ${account.name} up"
                    )
                }
                IconButton(
                    onClick = onMoveDown,
                    enabled = canMoveDown,
                    modifier = Modifier
                        .size(36.dp)
                        .testTag("move_down_${account.id}")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.KeyboardArrowDown,
                        contentDescription = "Move ${account.name} down"
                    )
                }
            }
        }
    }
}
