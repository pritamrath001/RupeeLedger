package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.AccountBalanceWallet
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.Bookmarks
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.ReceiptLong
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.TabRowDefaults
import androidx.compose.material3.TabRowDefaults.tabIndicatorOffset
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.model.Account
import com.example.data.model.AccountGroup
import com.example.data.model.Category
import com.example.data.model.CategoryIcons
import com.example.data.model.LedgerTransaction
import com.example.data.model.MonthlyBudget
import com.example.data.model.RecurringTemplate
import com.example.data.model.RepeatFrequency
import com.example.data.model.TransactionType
import com.example.data.util.BudgetAlertLevel
import com.example.data.util.BudgetEnforcementEngine
import com.example.data.util.CurrencyFormatter
import com.example.data.util.LedgerDateUtils
import com.example.data.util.YearMonthKey
import com.example.ui.components.InlineBannerAdCard
import com.example.ui.components.SponsoredScriptAdCard
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.LocalLedgerColors
import com.example.viewmodel.TransactionSubTab

@Composable
fun TransactionsScreen(
    selectedMonth: YearMonthKey,
    selectedSubTab: TransactionSubTab,
    selectedCalendarDay: Int?,
    accounts: List<Account>,
    categories: List<Category>,
    transactions: List<LedgerTransaction>,
    budgets: List<MonthlyBudget>,
    recurring: List<RecurringTemplate>,
    hasActiveFilter: Boolean,
    onPreviousMonth: () -> Unit,
    onNextMonth: () -> Unit,
    onSelectMonth: (Int, Int) -> Unit,
    onSelectSubTab: (TransactionSubTab) -> Unit,
    onSelectCalendarDay: (Int) -> Unit,
    onOpenSearch: () -> Unit,
    onOpenBookmarks: () -> Unit,
    onOpenRecurring: () -> Unit,
    onTransactionClick: (LedgerTransaction) -> Unit,
    onAddForDate: (Long) -> Unit,
    onPostRecurringNow: (RecurringTemplate) -> Unit,
    onDeleteTransaction: ((LedgerTransaction) -> Unit)? = null,
    onOpenAccountsTab: () -> Unit = {},
    onOpenBudgets: () -> Unit = {},
    notificationsPermissionGranted: Boolean = true,
    onRequestNotificationPermission: () -> Unit = {}
) {
    val ledgerColors = LocalLedgerColors.current
    val accountMap = remember(accounts) { accounts.associateBy { it.id } }
    val categoryMap = remember(categories) { categories.associateBy { it.id } }
    val visibleAccounts = remember(accounts) { accounts.filter { !it.hidden } }
    var pendingDeleteTx by remember { mutableStateOf<LedgerTransaction?>(null) }

    val monthTransactions = remember(transactions, selectedMonth) {
        transactions.filter { YearMonthKey.fromMillis(it.occurredAtMillis) == selectedMonth }
    }

    val monthBudgetAlerts = remember(budgets, monthTransactions, selectedMonth) {
        BudgetEnforcementEngine.evaluateMonthlyBudgetAlerts(
            month = selectedMonth,
            budgets = budgets,
            transactions = monthTransactions
        )
    }

    val monthIncome = remember(monthTransactions) {
        monthTransactions.filter { it.transactionType == TransactionType.INCOME }.sumOf { it.amountPaise }
    }
    val monthExpense = remember(monthTransactions) {
        monthTransactions.filter { it.transactionType == TransactionType.EXPENSE }.sumOf { it.amountPaise }
    }
    val monthNet = monthIncome - monthExpense

    Column(modifier = Modifier.fillMaxSize()) {
        // Top Bar: < Dec 2026 > + Search & Bookmarks
        Surface(
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 1.dp
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 8.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(
                            onClick = onPreviousMonth,
                            modifier = Modifier.testTag("month_prev_button")
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowLeft,
                                contentDescription = "Previous month"
                            )
                        }
                        Text(
                            text = if (selectedSubTab == TransactionSubTab.MONTHLY) {
                                selectedMonth.year.toString()
                            } else {
                                selectedMonth.displayMonthYear()
                            },
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier
                                .padding(horizontal = 6.dp)
                                .testTag("selected_month_label")
                        )
                        IconButton(
                            onClick = onNextMonth,
                            modifier = Modifier.testTag("month_next_button")
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                                contentDescription = "Next month"
                            )
                        }
                    }

                    Row(verticalAlignment = Alignment.CenterVertically) {
                        val activeRecurringCount = remember(recurring) { recurring.count { it.active } }
                        IconButton(
                            onClick = onOpenRecurring,
                            modifier = Modifier.testTag("top_recurring_button")
                        ) {
                            BadgedBox(
                                badge = {
                                    if (activeRecurringCount > 0) {
                                        Badge(containerColor = MaterialTheme.colorScheme.primary) {
                                            Text("$activeRecurringCount")
                                        }
                                    }
                                }
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Repeat,
                                    contentDescription = "Recurring schedules",
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        IconButton(
                            onClick = onOpenBookmarks,
                            modifier = Modifier.testTag("bookmarks_quick_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Bookmarks,
                                contentDescription = "Bookmarked entries",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        IconButton(
                            onClick = onOpenSearch,
                            modifier = Modifier.testTag("search_transactions_button")
                        ) {
                            BadgedBox(
                                badge = {
                                    if (hasActiveFilter) {
                                        Badge(containerColor = ledgerColors.expense)
                                    }
                                }
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Search,
                                    contentDescription = stringResource(R.string.action_search),
                                    tint = if (hasActiveFilter) ledgerColors.expense else MaterialTheme.colorScheme.onSurface
                                )
                            }
                        }
                    }
                }

                // 4 Sub-Tabs: Daily | Calendar | Monthly | Summary
                val subTabs = listOf(
                    TransactionSubTab.DAILY to stringResource(R.string.subtab_daily),
                    TransactionSubTab.CALENDAR to stringResource(R.string.subtab_calendar),
                    TransactionSubTab.MONTHLY to stringResource(R.string.subtab_monthly),
                    TransactionSubTab.SUMMARY to stringResource(R.string.subtab_summary)
                )
                val selectedIndex = subTabs.indexOfFirst { it.first == selectedSubTab }.coerceAtLeast(0)

                TabRow(
                    selectedTabIndex = selectedIndex,
                    containerColor = MaterialTheme.colorScheme.surface,
                    contentColor = MaterialTheme.colorScheme.primary,
                    indicator = { tabPositions ->
                        TabRowDefaults.SecondaryIndicator(
                            modifier = Modifier.tabIndicatorOffset(tabPositions[selectedIndex]),
                            height = 3.dp,
                            color = MaterialTheme.colorScheme.primary
                        )
                    },
                    divider = { HorizontalDivider(color = ledgerColors.cardBorder) }
                ) {
                    subTabs.forEach { (tab, title) ->
                        Tab(
                            selected = selectedSubTab == tab,
                            onClick = { onSelectSubTab(tab) },
                            modifier = Modifier.testTag("subtab_${tab.name.lowercase()}"),
                            text = {
                                Text(
                                    text = title,
                                    style = MaterialTheme.typography.labelLarge,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        )
                    }
                }

                // Realbyte-Style Top Summary Strip: Income (Blue) | Expense (Red) | Total
                MonthSummaryStrip(
                    incomePaise = monthIncome,
                    expensePaise = monthExpense,
                    totalPaise = monthNet
                )

                // Live Cash & Bank Account Balances Quick Strip
                if (visibleAccounts.isNotEmpty()) {
                    LiveAccountBalancesStrip(
                        accounts = visibleAccounts,
                        onAccountTap = onOpenAccountsTab
                    )
                }

                // 80%+ Monthly Budget Warning Banner
                if (monthBudgetAlerts.isNotEmpty()) {
                    val topAlert = monthBudgetAlerts.first()
                    val bannerColor = if (topAlert.level == BudgetAlertLevel.WARNING_80) {
                        ledgerColors.warning
                    } else {
                        ledgerColors.expense
                    }
                    Surface(
                        color = bannerColor.copy(alpha = 0.12f),
                        border = BorderStroke(1.dp, bannerColor.copy(alpha = 0.40f)),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 6.dp)
                            .clickable(onClick = onOpenBudgets)
                            .testTag("transactions_budget_warning_banner")
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Warning,
                                contentDescription = "Budget warning alert",
                                tint = bannerColor,
                                modifier = Modifier.size(20.dp)
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = if (monthBudgetAlerts.size == 1) {
                                        topAlert.buildAlertTitle()
                                    } else {
                                        "${monthBudgetAlerts.size} budgets at 80%+ in ${selectedMonth.shortMonthName()}"
                                    },
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.Bold,
                                    color = bannerColor,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = if (monthBudgetAlerts.size == 1) {
                                        "Left: ${CurrencyFormatter.formatInr(topAlert.remainingPaise.coerceAtLeast(0L))} of ${CurrencyFormatter.formatInr(topAlert.budget.limitPaise)}"
                                    } else {
                                        monthBudgetAlerts.take(3).joinToString(" • ") {
                                            "${it.budget.categoryName} (${it.percentUsed}%)"
                                        }
                                    },
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            if (!notificationsPermissionGranted) {
                                Surface(
                                    shape = RoundedCornerShape(8.dp),
                                    color = bannerColor.copy(alpha = 0.18f),
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .clickable(onClick = onRequestNotificationPermission)
                                        .testTag("budget_banner_enable_notifications")
                                ) {
                                    Text(
                                        text = "Notify",
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = bannerColor,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp)
                                    )
                                }
                            }
                            Text(
                                text = "View",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                color = bannerColor
                            )
                        }
                    }
                }
            }
        }

        // Sub-Tab Content
        when (selectedSubTab) {
            TransactionSubTab.DAILY -> DailyTransactionsView(
                monthTransactions = monthTransactions,
                accountMap = accountMap,
                categoryMap = categoryMap,
                onTransactionClick = onTransactionClick,
                onRequestDelete = if (onDeleteTransaction != null) { tx -> pendingDeleteTx = tx } else null
            )
            TransactionSubTab.CALENDAR -> CalendarTransactionsView(
                selectedMonth = selectedMonth,
                selectedDay = selectedCalendarDay ?: 1,
                monthTransactions = monthTransactions,
                accountMap = accountMap,
                categoryMap = categoryMap,
                onSelectDay = onSelectCalendarDay,
                onTransactionClick = onTransactionClick,
                onAddForDate = onAddForDate,
                onRequestDelete = if (onDeleteTransaction != null) { tx -> pendingDeleteTx = tx } else null
            )
            TransactionSubTab.MONTHLY -> MonthlyOverviewView(
                year = selectedMonth.year,
                allTransactions = transactions,
                onMonthTap = { month ->
                    onSelectMonth(selectedMonth.year, month)
                    onSelectSubTab(TransactionSubTab.DAILY)
                }
            )
            TransactionSubTab.SUMMARY -> MonthFinancialSummaryView(
                selectedMonth = selectedMonth,
                monthTransactions = monthTransactions,
                accounts = accounts,
                budgets = budgets,
                recurring = recurring,
                onPostRecurringNow = onPostRecurringNow
            )
        }
    }

    pendingDeleteTx?.let { tx ->
        val amtText = CurrencyFormatter.formatInr(tx.amountPaise)
        val fromName = accountMap[tx.accountId]?.name ?: "Account"
        val toName = tx.toAccountId?.let { accountMap[it]?.name ?: "Account" } ?: "Account"
        val impactMessage = when (tx.transactionType) {
            TransactionType.EXPENSE -> "$amtText will be returned to $fromName immediately."
            TransactionType.INCOME -> "$amtText will be deducted back from $fromName."
            TransactionType.TRANSFER -> "$amtText will be returned to $fromName and deducted from $toName."
        }
        AlertDialog(
            onDismissRequest = { pendingDeleteTx = null },
            title = { Text("Delete ${tx.transactionType.label}?") },
            text = {
                Text(
                    text = "Remove ${tx.categoryName.ifBlank { tx.transactionType.label }} ($amtText)?\n\n$impactMessage",
                    style = MaterialTheme.typography.bodyMedium
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        val target = tx
                        pendingDeleteTx = null
                        onDeleteTransaction?.invoke(target)
                    },
                    modifier = Modifier.testTag("confirm_quick_delete_tx")
                ) {
                    Text(
                        text = "Delete & Restore Balance",
                        color = ledgerColors.expense,
                        fontWeight = FontWeight.Bold
                    )
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingDeleteTx = null }) {
                    Text("Cancel")
                }
            }
        )
    }
}

@Composable
private fun LiveAccountBalancesStrip(
    accounts: List<Account>,
    onAccountTap: () -> Unit
) {
    val ledgerColors = LocalLedgerColors.current
    val totalBalancePaise = remember(accounts) { accounts.sumOf { it.balancePaise } }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.surfaceContainerLowest)
    ) {
        LazyRow(
            modifier = Modifier
                .fillMaxWidth()
                .testTag("live_account_balances_strip"),
            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // Total Available Balance Chip
            item(key = "total_balance_chip") {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.72f),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.25f)),
                    modifier = Modifier
                        .clickable(onClick = onAccountTap)
                        .testTag("live_balance_total_chip")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.AccountBalanceWallet,
                            contentDescription = "Total balance",
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(16.dp)
                        )
                        Column {
                            Text(
                                text = "Total Balance",
                                style = MaterialTheme.typography.labelSmall,
                                fontSize = 10.sp,
                                color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.8f)
                            )
                            Text(
                                text = CurrencyFormatter.formatInr(totalBalancePaise),
                                fontFamily = JetBrainsMonoFamily,
                                fontWeight = FontWeight.Bold,
                                fontSize = 12.sp,
                                color = when {
                                    totalBalancePaise < 0L -> ledgerColors.expense
                                    else -> MaterialTheme.colorScheme.onPrimaryContainer
                                }
                            )
                        }
                    }
                }
            }

            // Individual Cash / Bank / Card Live Balance Chips
            items(accounts, key = { "live_acc_${it.id}" }) { acc ->
                val accColor = Color(acc.colorHex)
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, ledgerColors.cardBorder),
                    modifier = Modifier
                        .clickable(onClick = onAccountTap)
                        .testTag("live_balance_chip_${acc.id}")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(7.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(24.dp)
                                .clip(CircleShape)
                                .background(accColor.copy(alpha = 0.15f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = CategoryIcons.resolve(acc.iconKey),
                                contentDescription = acc.name,
                                tint = accColor,
                                modifier = Modifier.size(14.dp)
                            )
                        }
                        Column {
                            Text(
                                text = acc.name,
                                style = MaterialTheme.typography.labelSmall,
                                fontSize = 10.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = CurrencyFormatter.formatInr(acc.balancePaise),
                                fontFamily = JetBrainsMonoFamily,
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 12.sp,
                                color = when {
                                    acc.balancePaise < 0L -> ledgerColors.expense
                                    acc.balancePaise > 0L -> ledgerColors.income
                                    else -> MaterialTheme.colorScheme.onSurface
                                }
                            )
                        }
                    }
                }
            }
        }
        HorizontalDivider(color = ledgerColors.cardBorder)
    }
}

@Composable
private fun MonthSummaryStrip(
    incomePaise: Long,
    expensePaise: Long,
    totalPaise: Long
) {
    val ledgerColors = LocalLedgerColors.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.surface)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        horizontalArrangement = Arrangement.SpaceEvenly
    ) {
        SummaryMetricCell(
            label = stringResource(R.string.label_income),
            amount = CurrencyFormatter.formatInr(incomePaise),
            color = ledgerColors.income,
            modifier = Modifier.weight(1f)
        )
        SummaryMetricCell(
            label = stringResource(R.string.label_expense),
            amount = CurrencyFormatter.formatInr(expensePaise),
            color = ledgerColors.expense,
            modifier = Modifier.weight(1f)
        )
        SummaryMetricCell(
            label = stringResource(R.string.label_total),
            amount = CurrencyFormatter.formatInr(totalPaise, showSign = totalPaise > 0),
            color = when {
                totalPaise > 0 -> ledgerColors.income
                totalPaise < 0 -> ledgerColors.expense
                else -> MaterialTheme.colorScheme.onSurface
            },
            modifier = Modifier.weight(1f)
        )
    }
    HorizontalDivider(color = ledgerColors.cardBorder)
}

@Composable
private fun SummaryMetricCell(
    label: String,
    amount: String,
    color: Color,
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
        Spacer(modifier = Modifier.height(2.dp))
        Text(
            text = amount,
            fontFamily = JetBrainsMonoFamily,
            fontWeight = FontWeight.SemiBold,
            fontSize = 13.sp,
            color = color,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun DailyTransactionsView(
    monthTransactions: List<LedgerTransaction>,
    accountMap: Map<String, Account>,
    categoryMap: Map<String, Category>,
    onTransactionClick: (LedgerTransaction) -> Unit,
    onRequestDelete: ((LedgerTransaction) -> Unit)? = null
) {
    val ledgerColors = LocalLedgerColors.current
    if (monthTransactions.isEmpty()) {
        EmptyTransactionsPlaceholder(
            title = "No entries this month",
            subtitle = "Tap the + button below to record an income, expense, or account transfer."
        )
        return
    }

    val groupedByDay = remember(monthTransactions) {
        monthTransactions
            .groupBy { LedgerDateUtils.dayKey(it.occurredAtMillis) }
            .entries
            .sortedByDescending { it.key }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 12.dp, end = 12.dp, top = 10.dp, bottom = 96.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        items(groupedByDay, key = { it.key }) { (_, dayEntries) ->
            val sampleMillis = dayEntries.first().occurredAtMillis
            val dayIncome = dayEntries.filter { it.transactionType == TransactionType.INCOME }.sumOf { it.amountPaise }
            val dayExpense = dayEntries.filter { it.transactionType == TransactionType.EXPENSE }.sumOf { it.amountPaise }

            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, ledgerColors.cardBorder),
                elevation = CardDefaults.cardElevation(defaultElevation = 0.dp)
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    // Day Header
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(MaterialTheme.colorScheme.surfaceContainerLow)
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                text = LedgerDateUtils.dayOfMonth(sampleMillis).toString().padStart(2, '0'),
                                fontFamily = JetBrainsMonoFamily,
                                fontWeight = FontWeight.Bold,
                                fontSize = 20.sp,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Surface(
                                shape = RoundedCornerShape(6.dp),
                                color = MaterialTheme.colorScheme.primaryContainer
                            ) {
                                Text(
                                    text = LedgerDateUtils.formatDayHeaderWeekday(sampleMillis),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                )
                            }
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = LedgerDateUtils.formatMonthYearShort(sampleMillis),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }

                        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            if (dayIncome > 0L) {
                                Text(
                                    text = CurrencyFormatter.formatInr(dayIncome),
                                    fontFamily = JetBrainsMonoFamily,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = ledgerColors.income
                                )
                            }
                            if (dayExpense > 0L) {
                                Text(
                                    text = CurrencyFormatter.formatInr(dayExpense),
                                    fontFamily = JetBrainsMonoFamily,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = ledgerColors.expense
                                )
                            }
                        }
                    }

                    HorizontalDivider(color = ledgerColors.cardBorder)

                    dayEntries.forEachIndexed { idx, tx ->
                        TransactionRowItem(
                            tx = tx,
                            accountMap = accountMap,
                            categoryMap = categoryMap,
                            onClick = { onTransactionClick(tx) },
                            onDeleteClick = onRequestDelete?.let { deleteCb -> { deleteCb(tx) } }
                        )
                        if (idx < dayEntries.lastIndex) {
                            HorizontalDivider(
                                color = ledgerColors.cardBorder.copy(alpha = 0.6f),
                                modifier = Modifier.padding(start = 60.dp)
                            )
                        }
                    }
                }
            }
        }

        item(key = "daily_footer_ad") {
            SponsoredScriptAdCard(
                slotTag = "tx_daily_footer",
                modifier = Modifier.padding(top = 4.dp)
            )
        }
    }
}

@Composable
fun TransactionRowItem(
    tx: LedgerTransaction,
    accountMap: Map<String, Account>,
    categoryMap: Map<String, Category>,
    onClick: () -> Unit,
    onDeleteClick: (() -> Unit)? = null
) {
    val ledgerColors = LocalLedgerColors.current
    val type = tx.transactionType
    val category = categoryMap[tx.categoryId]
    val fromAcc = accountMap[tx.accountId]?.name ?: "Account"
    val toAcc = tx.toAccountId?.let { accountMap[it]?.name ?: "Account" }

    val badgeColor = when (type) {
        TransactionType.TRANSFER -> ledgerColors.transfer
        else -> category?.let { Color(it.colorHex) } ?: if (type == TransactionType.INCOME) ledgerColors.income else ledgerColors.expense
    }
    val icon = when (type) {
        TransactionType.TRANSFER -> Icons.Rounded.SwapHoriz
        else -> CategoryIcons.resolve(category?.iconKey ?: "category")
    }
    val amountColor = when (type) {
        TransactionType.INCOME -> ledgerColors.income
        TransactionType.EXPENSE -> ledgerColors.expense
        TransactionType.TRANSFER -> ledgerColors.transfer
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 12.dp)
            .testTag("tx_row_${tx.id}"),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(38.dp)
                .clip(CircleShape)
                .background(badgeColor.copy(alpha = 0.14f)),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = tx.categoryName.ifBlank { type.label },
                tint = badgeColor,
                modifier = Modifier.size(20.dp)
            )
        }

        Spacer(modifier = Modifier.width(12.dp))

        Column(modifier = Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = if (type == TransactionType.TRANSFER) {
                        "Transfer"
                    } else {
                        tx.categoryName.ifBlank { category?.name ?: type.label }
                    },
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (tx.bookmarked) {
                    Spacer(modifier = Modifier.width(4.dp))
                    Icon(
                        imageVector = Icons.Rounded.Bookmark,
                        contentDescription = "Bookmarked",
                        tint = ledgerColors.warning,
                        modifier = Modifier.size(14.dp)
                    )
                }
                if (tx.repeatEnum != RepeatFrequency.NONE) {
                    Spacer(modifier = Modifier.width(4.dp))
                    Icon(
                        imageVector = Icons.Rounded.Repeat,
                        contentDescription = "Recurring",
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(14.dp)
                    )
                }
                if (!tx.receiptUri.isNullOrBlank()) {
                    Spacer(modifier = Modifier.width(4.dp))
                    Icon(
                        imageVector = Icons.Rounded.Image,
                        contentDescription = "Has receipt attachment",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(14.dp)
                    )
                }
            }

            if (tx.note.isNotBlank()) {
                Text(
                    text = tx.note,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Spacer(modifier = Modifier.height(3.dp))
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                // Clear tinted Cash/Bank account badge showing where money went in or out
                Surface(
                    shape = RoundedCornerShape(6.dp),
                    color = amountColor.copy(alpha = 0.11f)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(3.dp)
                    ) {
                        val prefix = when (type) {
                            TransactionType.INCOME -> "+"
                            TransactionType.EXPENSE -> "−"
                            TransactionType.TRANSFER -> ""
                        }
                        Text(
                            text = "$prefix $fromAcc".trim(),
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Medium,
                            color = amountColor,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        if (type == TransactionType.TRANSFER && toAcc != null) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.ArrowForward,
                                contentDescription = "to",
                                tint = amountColor,
                                modifier = Modifier.size(11.dp)
                            )
                            Text(
                                text = toAcc,
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Medium,
                                color = amountColor,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
                Text(
                    text = LedgerDateUtils.formatTimeOnly(tx.occurredAtMillis),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.75f)
                )
            }
        }

        Spacer(modifier = Modifier.width(6.dp))

        val signedAmount = when (type) {
            TransactionType.INCOME -> "+${CurrencyFormatter.formatInr(tx.amountPaise)}"
            TransactionType.EXPENSE -> "-${CurrencyFormatter.formatInr(tx.amountPaise)}"
            TransactionType.TRANSFER -> CurrencyFormatter.formatInr(tx.amountPaise)
        }
        Text(
            text = signedAmount,
            fontFamily = JetBrainsMonoFamily,
            fontWeight = FontWeight.SemiBold,
            fontSize = 14.sp,
            color = amountColor
        )

        if (onDeleteClick != null) {
            IconButton(
                onClick = onDeleteClick,
                modifier = Modifier
                    .size(36.dp)
                    .testTag("quick_delete_tx_${tx.id}")
            ) {
                Icon(
                    imageVector = Icons.Rounded.DeleteOutline,
                    contentDescription = "Delete entry and restore balance",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
                    modifier = Modifier.size(18.dp)
                )
            }
        }
    }
}

@Composable
private fun CalendarTransactionsView(
    selectedMonth: YearMonthKey,
    selectedDay: Int,
    monthTransactions: List<LedgerTransaction>,
    accountMap: Map<String, Account>,
    categoryMap: Map<String, Category>,
    onSelectDay: (Int) -> Unit,
    onTransactionClick: (LedgerTransaction) -> Unit,
    onAddForDate: (Long) -> Unit,
    onRequestDelete: ((LedgerTransaction) -> Unit)? = null
) {
    val ledgerColors = LocalLedgerColors.current
    val daysInMonth = selectedMonth.daysInMonth()
    val startOffset = selectedMonth.firstDayOfWeekOffset()
    val safeSelectedDay = selectedDay.coerceIn(1, daysInMonth)

    val dayStats = remember(monthTransactions) {
        monthTransactions.groupBy { LedgerDateUtils.dayOfMonth(it.occurredAtMillis) }
            .mapValues { (_, list) ->
                val inc = list.filter { it.transactionType == TransactionType.INCOME }.sumOf { it.amountPaise }
                val exp = list.filter { it.transactionType == TransactionType.EXPENSE }.sumOf { it.amountPaise }
                inc to exp
            }
    }

    val selectedDayEntries = remember(monthTransactions, safeSelectedDay) {
        monthTransactions.filter { LedgerDateUtils.dayOfMonth(it.occurredAtMillis) == safeSelectedDay }
    }

    val totalCells = startOffset + daysInMonth
    val rows = (totalCells + 6) / 7
    val weekdays = listOf("Sun", "Mon", "Tue", "Wed", "Thu", "Fri", "Sat")
    val todayMonth = YearMonthKey.current()
    val todayDay = LedgerDateUtils.dayOfMonth(System.currentTimeMillis())

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(bottom = 96.dp)
    ) {
        // Weekday header
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(MaterialTheme.colorScheme.surface)
                    .padding(vertical = 6.dp)
            ) {
                weekdays.forEachIndexed { idx, dayName ->
                    Text(
                        text = dayName,
                        modifier = Modifier.weight(1f),
                        textAlign = TextAlign.Center,
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = when (idx) {
                            0 -> ledgerColors.expense
                            6 -> ledgerColors.income
                            else -> MaterialTheme.colorScheme.onSurfaceVariant
                        }
                    )
                }
            }
            HorizontalDivider(color = ledgerColors.cardBorder)
        }

        // Calendar grid rows
        items(rows) { rowIndex ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(MaterialTheme.colorScheme.surface)
            ) {
                for (col in 0 until 7) {
                    val cellIndex = rowIndex * 7 + col
                    val dayNum = cellIndex - startOffset + 1
                    val isValidDay = dayNum in 1..daysInMonth
                    val isSelected = isValidDay && dayNum == safeSelectedDay
                    val isToday = isValidDay && selectedMonth == todayMonth && dayNum == todayDay
                    val (inc, exp) = if (isValidDay) (dayStats[dayNum] ?: (0L to 0L)) else (0L to 0L)

                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(60.dp)
                            .border(
                                width = if (isSelected) 1.5.dp else 0.5.dp,
                                color = if (isSelected) MaterialTheme.colorScheme.primary else ledgerColors.cardBorder.copy(alpha = 0.65f)
                            )
                            .background(
                                when {
                                    isSelected -> MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)
                                    else -> Color.Transparent
                                }
                            )
                            .clickable(enabled = isValidDay) { onSelectDay(dayNum) }
                            .padding(horizontal = 3.dp, vertical = 3.dp)
                            .let { m -> if (isValidDay) m.testTag("calendar_day_$dayNum") else m }
                    ) {
                        if (isValidDay) {
                            Column(
                                modifier = Modifier.fillMaxSize(),
                                verticalArrangement = Arrangement.SpaceBetween
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(18.dp)
                                        .clip(CircleShape)
                                        .background(if (isToday) MaterialTheme.colorScheme.primary else Color.Transparent),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = dayNum.toString(),
                                        fontSize = 10.sp,
                                        fontWeight = if (isToday || isSelected) FontWeight.Bold else FontWeight.Medium,
                                        color = when {
                                            isToday -> MaterialTheme.colorScheme.onPrimary
                                            col == 0 -> ledgerColors.expense
                                            col == 6 -> ledgerColors.income
                                            else -> MaterialTheme.colorScheme.onSurface
                                        }
                                    )
                                }

                                Column(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalAlignment = Alignment.End
                                ) {
                                    if (inc > 0L) {
                                        Text(
                                            text = CurrencyFormatter.formatCompactInr(inc),
                                            fontFamily = JetBrainsMonoFamily,
                                            fontSize = 9.sp,
                                            lineHeight = 11.sp,
                                            color = ledgerColors.income,
                                            maxLines = 1,
                                            overflow = TextOverflow.Clip
                                        )
                                    }
                                    if (exp > 0L) {
                                        Text(
                                            text = CurrencyFormatter.formatCompactInr(exp),
                                            fontFamily = JetBrainsMonoFamily,
                                            fontSize = 9.sp,
                                            lineHeight = 11.sp,
                                            color = ledgerColors.expense,
                                            maxLines = 1,
                                            overflow = TextOverflow.Clip
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // Selected Day Transactions Drawer Section
        item {
            Spacer(modifier = Modifier.height(12.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "$safeSelectedDay ${selectedMonth.displayMonthYear()}",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
                TextButton(
                    onClick = {
                        onAddForDate(
                            LedgerDateUtils.millisForDate(selectedMonth.year, selectedMonth.month, safeSelectedDay)
                        )
                    },
                    modifier = Modifier.testTag("calendar_add_day_button")
                ) {
                    Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Add Entry")
                }
            }
        }

        if (selectedDayEntries.isEmpty()) {
            item {
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 4.dp),
                    shape = RoundedCornerShape(14.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, ledgerColors.cardBorder)
                ) {
                    Text(
                        text = "No transactions recorded on $safeSelectedDay ${selectedMonth.shortMonthName()}.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(18.dp),
                        textAlign = TextAlign.Center
                    )
                }
            }
        } else {
            item {
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 4.dp),
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, ledgerColors.cardBorder)
                ) {
                    Column {
                        selectedDayEntries.forEachIndexed { idx, tx ->
                            TransactionRowItem(
                                tx = tx,
                                accountMap = accountMap,
                                categoryMap = categoryMap,
                                onClick = { onTransactionClick(tx) },
                                onDeleteClick = onRequestDelete?.let { deleteCb -> { deleteCb(tx) } }
                            )
                            if (idx < selectedDayEntries.lastIndex) {
                                HorizontalDivider(
                                    color = ledgerColors.cardBorder.copy(alpha = 0.6f),
                                    modifier = Modifier.padding(start = 60.dp)
                                )
                            }
                        }
                    }
                }
            }
        }

        item(key = "calendar_footer_ad") {
            InlineBannerAdCard(
                slotTag = "tx_calendar_footer",
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)
            )
        }
    }
}

@Composable
private fun MonthlyOverviewView(
    year: Int,
    allTransactions: List<LedgerTransaction>,
    onMonthTap: (Int) -> Unit
) {
    val ledgerColors = LocalLedgerColors.current
    val yearTransactions = remember(allTransactions, year) {
        allTransactions.filter { LedgerDateUtils.yearOf(it.occurredAtMillis) == year }
    }
    val monthlyTotals = remember(yearTransactions, year) {
        (1..12).map { m ->
            val key = YearMonthKey(year, m)
            val entries = yearTransactions.filter { YearMonthKey.fromMillis(it.occurredAtMillis) == key }
            val inc = entries.filter { it.transactionType == TransactionType.INCOME }.sumOf { it.amountPaise }
            val exp = entries.filter { it.transactionType == TransactionType.EXPENSE }.sumOf { it.amountPaise }
            Triple(key, inc, exp)
        }.reversed()
    }
    val maxVolume = remember(monthlyTotals) {
        monthlyTotals.maxOfOrNull { maxOf(it.second, it.third) }?.coerceAtLeast(1L) ?: 1L
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 12.dp, end = 12.dp, top = 10.dp, bottom = 96.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        items(monthlyTotals, key = { it.first.month }) { (ym, inc, exp) ->
            val net = inc - exp
            Card(
                shape = RoundedCornerShape(14.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, ledgerColors.cardBorder),
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onMonthTap(ym.month) }
                    .testTag("monthly_row_${ym.month}")
            ) {
                Column(modifier = Modifier.padding(14.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = ym.displayMonthYear(),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = CurrencyFormatter.formatInr(net, showSign = net > 0),
                            fontFamily = JetBrainsMonoFamily,
                            fontWeight = FontWeight.Bold,
                            fontSize = 14.sp,
                            color = when {
                                net > 0 -> ledgerColors.income
                                net < 0 -> ledgerColors.expense
                                else -> MaterialTheme.colorScheme.onSurfaceVariant
                            }
                        )
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "In: ${CurrencyFormatter.formatInr(inc)}",
                            fontFamily = JetBrainsMonoFamily,
                            fontSize = 12.sp,
                            color = ledgerColors.income
                        )
                        Text(
                            text = "Out: ${CurrencyFormatter.formatInr(exp)}",
                            fontFamily = JetBrainsMonoFamily,
                            fontSize = 12.sp,
                            color = ledgerColors.expense
                        )
                    }
                    if (inc > 0L || exp > 0L) {
                        Spacer(modifier = Modifier.height(8.dp))
                        LinearProgressIndicator(
                            progress = { (inc.toFloat() / maxVolume.toFloat()).coerceIn(0f, 1f) },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(4.dp)
                                .clip(RoundedCornerShape(4.dp)),
                            color = ledgerColors.income,
                            trackColor = MaterialTheme.colorScheme.surfaceVariant
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        LinearProgressIndicator(
                            progress = { (exp.toFloat() / maxVolume.toFloat()).coerceIn(0f, 1f) },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(4.dp)
                                .clip(RoundedCornerShape(4.dp)),
                            color = ledgerColors.expense,
                            trackColor = MaterialTheme.colorScheme.surfaceVariant
                        )
                    }
                }
            }
        }

        item(key = "monthly_footer_ad") {
            InlineBannerAdCard(
                slotTag = "tx_monthly_footer",
                modifier = Modifier.padding(top = 4.dp)
            )
        }
    }
}

@Composable
private fun MonthFinancialSummaryView(
    selectedMonth: YearMonthKey,
    monthTransactions: List<LedgerTransaction>,
    accounts: List<Account>,
    budgets: List<MonthlyBudget>,
    recurring: List<RecurringTemplate>,
    onPostRecurringNow: (RecurringTemplate) -> Unit
) {
    val ledgerColors = LocalLedgerColors.current
    val accountMap = remember(accounts) { accounts.associateBy { it.id } }

    val expenses = remember(monthTransactions) {
        monthTransactions.filter { it.transactionType == TransactionType.EXPENSE }
    }
    val totalExpense = remember(expenses) { expenses.sumOf { it.amountPaise } }

    val spendingByGroup = remember(expenses, accountMap) {
        AccountGroup.entries.map { group ->
            val sum = expenses.filter { accountMap[it.accountId]?.accountGroup == group }
                .sumOf { it.amountPaise }
            group to sum
        }
    }

    val activeBudgets = remember(budgets, selectedMonth) {
        val monthStr = selectedMonth.keyString()
        budgets.filter { it.monthKey == "ALL" || it.monthKey == monthStr }
    }

    val dueRecurring = remember(recurring) {
        recurring.filter { it.active }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 14.dp, end = 14.dp, top = 12.dp, bottom = 96.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Cash vs Bank vs Card Breakdown Card
        item {
            Card(
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, ledgerColors.cardBorder)
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text(
                        text = "Spending by Payment Mode",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "Cash vs Bank/UPI vs Cards in ${selectedMonth.displayMonthYear()}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.height(14.dp))

                    spendingByGroup.forEach { (group, spent) ->
                        val ratio = if (totalExpense > 0L) (spent.toFloat() / totalExpense.toFloat()).coerceIn(0f, 1f) else 0f
                        val pct = (ratio * 100).toInt()
                        val barColor = when (group) {
                            AccountGroup.CASH -> ledgerColors.positive
                            AccountGroup.BANK -> ledgerColors.income
                            AccountGroup.SAVINGS -> Color(0xFF0F766E)
                            AccountGroup.CARD -> ledgerColors.expense
                            AccountGroup.INVESTMENTS -> Color(0xFF7C3AED)
                            AccountGroup.LOAN -> ledgerColors.warning
                            AccountGroup.OTHER -> ledgerColors.transfer
                        }
                        Column(modifier = Modifier.padding(vertical = 6.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = "${group.label} ($pct%)",
                                    style = MaterialTheme.typography.titleSmall
                                )
                                Text(
                                    text = CurrencyFormatter.formatInr(spent),
                                    fontFamily = JetBrainsMonoFamily,
                                    fontWeight = FontWeight.SemiBold,
                                    fontSize = 13.sp,
                                    color = barColor
                                )
                            }
                            Spacer(modifier = Modifier.height(6.dp))
                            LinearProgressIndicator(
                                progress = { ratio },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(7.dp)
                                    .clip(RoundedCornerShape(6.dp)),
                                color = barColor,
                                trackColor = MaterialTheme.colorScheme.surfaceVariant
                            )
                        }
                    }
                }
            }
        }

        // Budget Overview Card
        item {
            Card(
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, ledgerColors.cardBorder)
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text(
                        text = "Monthly Budget Overview",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Spacer(modifier = Modifier.height(10.dp))

                    if (activeBudgets.isEmpty()) {
                        Text(
                            text = "No monthly budgets configured yet. Set category or overall spending caps in the Accounts or More tab.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    } else {
                        activeBudgets.forEach { budget ->
                            val spent = com.example.data.util.BudgetEnforcementEngine.spentForBudgetInMonth(
                                budget = budget,
                                month = selectedMonth,
                                transactions = monthTransactions
                            )
                            val ratio = (spent.toFloat() / budget.limitPaise.coerceAtLeast(1L).toFloat())
                            val pct = (ratio * 100).toInt()
                            val remaining = budget.limitPaise - spent
                            val progressColor = when {
                                ratio >= 1f -> ledgerColors.expense
                                ratio >= 0.8f -> ledgerColors.warning
                                else -> ledgerColors.positive
                            }

                            Column(modifier = Modifier.padding(vertical = 8.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = budget.categoryName,
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.SemiBold,
                                        modifier = Modifier.weight(1f, fill = false),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Surface(
                                        shape = RoundedCornerShape(6.dp),
                                        color = progressColor.copy(alpha = 0.14f)
                                    ) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                                        ) {
                                            if (ratio >= 0.8f) {
                                                Icon(
                                                    imageVector = Icons.Rounded.Warning,
                                                    contentDescription = "Budget warning",
                                                    tint = progressColor,
                                                    modifier = Modifier.size(12.dp)
                                                )
                                            }
                                            Text(
                                                text = when {
                                                    ratio >= 1f -> "$pct% • LIMIT HIT"
                                                    ratio >= 0.8f -> "$pct% • 80%+ WARN"
                                                    else -> "$pct% used"
                                                },
                                                style = MaterialTheme.typography.labelSmall,
                                                color = progressColor,
                                                fontWeight = FontWeight.Bold
                                            )
                                        }
                                    }
                                }
                                Spacer(modifier = Modifier.height(6.dp))
                                LinearProgressIndicator(
                                    progress = { ratio.coerceIn(0f, 1f) },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(8.dp)
                                        .clip(RoundedCornerShape(6.dp)),
                                    color = progressColor,
                                    trackColor = MaterialTheme.colorScheme.surfaceVariant
                                )
                                Spacer(modifier = Modifier.height(4.dp))
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(
                                        text = "Spent: ${CurrencyFormatter.formatInr(spent)}",
                                        fontFamily = JetBrainsMonoFamily,
                                        fontSize = 11.sp,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Text(
                                        text = if (remaining >= 0) {
                                            "Left: ${CurrencyFormatter.formatInr(remaining)}"
                                        } else {
                                            "Over by ${CurrencyFormatter.formatInr(-remaining)}"
                                        },
                                        fontFamily = JetBrainsMonoFamily,
                                        fontSize = 11.sp,
                                        color = progressColor
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // Active Recurring Reminders Card
        if (dueRecurring.isNotEmpty()) {
            item {
                Card(
                    shape = RoundedCornerShape(18.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, ledgerColors.cardBorder)
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Text(
                            text = "Recurring Schedules",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        dueRecurring.forEach { rule ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = rule.title,
                                        style = MaterialTheme.typography.titleSmall
                                    )
                                    Text(
                                        text = "${rule.repeatEnum.label} • Next: ${LedgerDateUtils.formatDateOnly(rule.nextDueMillis)}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Text(
                                    text = CurrencyFormatter.formatInr(rule.amountPaise),
                                    fontFamily = JetBrainsMonoFamily,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = if (rule.transactionType == TransactionType.INCOME) ledgerColors.income else ledgerColors.expense
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                TextButton(onClick = { onPostRecurringNow(rule) }) {
                                    Text("Post")
                                }
                            }
                        }
                    }
                }
            }
        }

        item(key = "summary_footer_ad") {
            SponsoredScriptAdCard(
                slotTag = "tx_summary_footer"
            )
        }
    }
}

@Composable
private fun EmptyTransactionsPlaceholder(title: String, subtitle: String) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 20.dp, vertical = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Surface(
            shape = CircleShape,
            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.6f),
            modifier = Modifier.size(72.dp)
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = Icons.Rounded.ReceiptLong,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(34.dp)
                )
            }
        }
        Spacer(modifier = Modifier.height(16.dp))
        Text(
            text = title,
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.SemiBold
        )
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = subtitle,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center
        )
        Spacer(modifier = Modifier.height(24.dp))
        SponsoredScriptAdCard(
            slotTag = "tx_empty_space"
        )
    }
}
