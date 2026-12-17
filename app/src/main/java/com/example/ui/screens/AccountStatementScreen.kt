package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.BarChart
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.FormatListBulleted
import androidx.compose.material.icons.rounded.Print
import androidx.compose.material.icons.rounded.ReceiptLong
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FloatingActionButton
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
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.Account
import com.example.data.model.Category
import com.example.data.model.CategoryIcons
import com.example.data.model.LedgerTransaction
import com.example.data.model.TransactionType
import com.example.data.util.AccountStatementReportData
import com.example.data.util.CurrencyFormatter
import com.example.data.util.LedgerDateUtils
import com.example.data.util.YearMonthKey
import com.example.ui.components.AccountStatementExportDialog
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.LocalLedgerColors
import java.util.Calendar
import java.util.Locale

private enum class AccountStatementTab(val label: String) {
    DAILY("Daily"),
    MONTHLY("Monthly"),
    ANNUALLY("Annually")
}

private data class AccountFlowSummary(
    val depositPaise: Long,
    val withdrawalPaise: Long,
    val totalPaise: Long,
    val closingBalancePaise: Long
)

private fun signedAccountEffect(tx: LedgerTransaction, accountId: String): Long = when (tx.transactionType) {
    TransactionType.INCOME -> if (tx.accountId == accountId) tx.amountPaise else 0L
    TransactionType.EXPENSE -> if (tx.accountId == accountId) -tx.amountPaise else 0L
    TransactionType.TRANSFER -> when {
        tx.accountId == accountId -> -tx.amountPaise
        tx.toAccountId == accountId -> tx.amountPaise
        else -> 0L
    }
}

private fun isDepositForAccount(tx: LedgerTransaction, accountId: String): Boolean =
    signedAccountEffect(tx, accountId) > 0L

private fun endOfMonthMillis(ym: YearMonthKey): Long = Calendar.getInstance().apply {
    set(Calendar.YEAR, ym.year)
    set(Calendar.MONTH, ym.month - 1)
    set(Calendar.DAY_OF_MONTH, ym.daysInMonth())
    set(Calendar.HOUR_OF_DAY, 23)
    set(Calendar.MINUTE, 59)
    set(Calendar.SECOND, 59)
    set(Calendar.MILLISECOND, 999)
}.timeInMillis

private fun endOfYearMillis(year: Int): Long = Calendar.getInstance().apply {
    set(Calendar.YEAR, year)
    set(Calendar.MONTH, Calendar.DECEMBER)
    set(Calendar.DAY_OF_MONTH, 31)
    set(Calendar.HOUR_OF_DAY, 23)
    set(Calendar.MINUTE, 59)
    set(Calendar.SECOND, 59)
    set(Calendar.MILLISECOND, 999)
}.timeInMillis

private fun computeSummary(
    account: Account,
    allAccountTransactions: List<LedgerTransaction>,
    periodTransactions: List<LedgerTransaction>,
    periodEndMillis: Long?
): AccountFlowSummary {
    var deposits = 0L
    var withdrawals = 0L
    periodTransactions.forEach { tx ->
        val effect = signedAccountEffect(tx, account.id)
        if (effect > 0L) deposits += effect else if (effect < 0L) withdrawals += -effect
    }
    val futureNetEffect = if (periodEndMillis == null) {
        0L
    } else {
        allAccountTransactions
            .filter { it.occurredAtMillis > periodEndMillis }
            .sumOf { signedAccountEffect(it, account.id) }
    }
    val closingBalance = account.balancePaise - futureNetEffect
    return AccountFlowSummary(
        depositPaise = deposits,
        withdrawalPaise = withdrawals,
        totalPaise = deposits - withdrawals,
        closingBalancePaise = closingBalance
    )
}

@Composable
fun AccountStatementScreen(
    account: Account,
    initialMonth: YearMonthKey,
    accounts: List<Account>,
    categories: List<Category>,
    allAccountTransactions: List<LedgerTransaction>,
    allLedgerTransactions: List<LedgerTransaction> = allAccountTransactions,
    onBack: () -> Unit,
    onEditAccount: () -> Unit,
    onAddTransactionForAccount: (String) -> Unit,
    onTransactionClick: (LedgerTransaction) -> Unit,
    onDownloadStatementPdf: (AccountStatementReportData) -> Unit,
    onPrintStatement: (AccountStatementReportData) -> Unit
) {
    BackHandler { onBack() }

    val ledgerColors = LocalLedgerColors.current
    val accountMap = remember(accounts) { accounts.associateBy { it.id } }
    val categoryMap = remember(categories) { categories.associateBy { it.id } }

    var activeTab by remember { mutableStateOf(AccountStatementTab.DAILY) }
    var periodMonth by remember(initialMonth) { mutableStateOf(initialMonth) }
    var showReport by remember { mutableStateOf(false) }
    var showExportDialog by remember { mutableStateOf(false) }

    val periodTransactions = remember(allAccountTransactions, activeTab, periodMonth) {
        when (activeTab) {
            AccountStatementTab.DAILY -> allAccountTransactions.filter {
                YearMonthKey.fromMillis(it.occurredAtMillis) == periodMonth
            }
            AccountStatementTab.MONTHLY -> allAccountTransactions.filter {
                LedgerDateUtils.yearOf(it.occurredAtMillis) == periodMonth.year
            }
            AccountStatementTab.ANNUALLY -> allAccountTransactions
        }
    }

    val summary = remember(account, allAccountTransactions, periodTransactions, activeTab, periodMonth) {
        val endMs = when (activeTab) {
            AccountStatementTab.DAILY -> endOfMonthMillis(periodMonth)
            AccountStatementTab.MONTHLY -> endOfYearMillis(periodMonth.year)
            AccountStatementTab.ANNUALLY -> null
        }
        computeSummary(account, allAccountTransactions, periodTransactions, endMs)
    }

    val statementDateRange = remember(activeTab, periodMonth) {
        when (activeTab) {
            AccountStatementTab.DAILY -> {
                val mm = "%02d".format(Locale.US, periodMonth.month)
                val ddEnd = "%02d".format(Locale.US, periodMonth.daysInMonth())
                "01.$mm.${periodMonth.year} ~ $ddEnd.$mm"
            }
            AccountStatementTab.MONTHLY -> "01.01.${periodMonth.year} ~ 31.12.${periodMonth.year}"
            AccountStatementTab.ANNUALLY -> "All Years Statement"
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        Column(modifier = Modifier.fillMaxSize()) {
            // Top Bar: <- Account Name        < Dec 2026 >
            Surface(color = MaterialTheme.colorScheme.surface, tonalElevation = 1.dp) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 4.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.weight(1f)
                        ) {
                            IconButton(
                                onClick = onBack,
                                modifier = Modifier.testTag("account_ledger_back")
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                                    contentDescription = "Back to accounts"
                                )
                            }
                            Text(
                                text = account.name,
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }

                        if (activeTab != AccountStatementTab.ANNUALLY) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                IconButton(
                                    onClick = {
                                        periodMonth = if (activeTab == AccountStatementTab.DAILY) {
                                            periodMonth.previous()
                                        } else {
                                            YearMonthKey(periodMonth.year - 1, periodMonth.month)
                                        }
                                    },
                                    modifier = Modifier.testTag("statement_prev_period")
                                ) {
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowLeft,
                                        contentDescription = "Previous period"
                                    )
                                }
                                Text(
                                    text = if (activeTab == AccountStatementTab.DAILY) {
                                        periodMonth.displayMonthYear()
                                    } else {
                                        periodMonth.year.toString()
                                    },
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.SemiBold
                                )
                                IconButton(
                                    onClick = {
                                        periodMonth = if (activeTab == AccountStatementTab.DAILY) {
                                            periodMonth.next()
                                        } else {
                                            YearMonthKey(periodMonth.year + 1, periodMonth.month)
                                        }
                                    },
                                    modifier = Modifier.testTag("statement_next_period")
                                ) {
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                                        contentDescription = "Next period"
                                    )
                                }
                            }
                        } else {
                            Text(
                                text = "All Years",
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(end = 14.dp)
                            )
                        }
                    }

                    // 3 Sub-Tabs: Daily | Monthly | Annually
                    val selectedIndex = AccountStatementTab.entries.indexOf(activeTab)
                    TabRow(
                        selectedTabIndex = selectedIndex,
                        containerColor = MaterialTheme.colorScheme.surface,
                        contentColor = MaterialTheme.colorScheme.onSurface,
                        indicator = { tabPositions ->
                            TabRowDefaults.SecondaryIndicator(
                                modifier = Modifier.tabIndicatorOffset(tabPositions[selectedIndex]),
                                height = 3.dp,
                                color = ledgerColors.expense
                            )
                        },
                        divider = { HorizontalDivider(color = ledgerColors.cardBorder) }
                    ) {
                        AccountStatementTab.entries.forEach { tab ->
                            val isSelected = tab == activeTab
                            Tab(
                                selected = isSelected,
                                onClick = { activeTab = tab },
                                modifier = Modifier.testTag("statement_tab_${tab.name.lowercase()}"),
                                text = {
                                    Text(
                                        text = tab.label,
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                        color = if (isSelected) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            )
                        }
                    }

                    // Statement Date Range Row + Report Chart Icon + Edit Icon
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = if (showReport) "Account Report" else "Statement",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = statementDateRange,
                                fontFamily = JetBrainsMonoFamily,
                                fontWeight = FontWeight.Bold,
                                fontSize = 15.sp,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }

                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.7f),
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)),
                                modifier = Modifier
                                    .size(40.dp)
                                    .clickable { showExportDialog = true }
                                    .testTag("statement_export_print_btn")
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = Icons.Rounded.Print,
                                        contentDescription = "Download PDF or print statement",
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                            }
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = if (showReport) MaterialTheme.colorScheme.primaryContainer else Color.Transparent,
                                border = BorderStroke(
                                    width = 1.dp,
                                    color = if (showReport) MaterialTheme.colorScheme.primary else ledgerColors.cardBorder
                                ),
                                modifier = Modifier
                                    .size(40.dp)
                                    .clickable { showReport = !showReport }
                                    .testTag("statement_report_toggle")
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = if (showReport) Icons.Rounded.FormatListBulleted else Icons.Rounded.BarChart,
                                        contentDescription = if (showReport) "Show statement list" else "Show account report",
                                        tint = if (showReport) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                            }
                            IconButton(
                                onClick = onEditAccount,
                                modifier = Modifier.testTag("account_ledger_edit")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Edit,
                                    contentDescription = "Edit account",
                                    tint = MaterialTheme.colorScheme.onSurface
                                )
                            }
                        }
                    }

                    HorizontalDivider(color = ledgerColors.cardBorder)

                    // 4-Column Summary Strip: Deposit | Withdrawal | Total | Balance
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(MaterialTheme.colorScheme.surface)
                            .padding(horizontal = 8.dp, vertical = 12.dp),
                        horizontalArrangement = Arrangement.SpaceEvenly
                    ) {
                        StatementMetricColumn(
                            label = "Deposit",
                            value = CurrencyFormatter.formatInr(summary.depositPaise, showDecimalsIfWhole = true),
                            color = ledgerColors.income,
                            modifier = Modifier.weight(1f)
                        )
                        StatementMetricColumn(
                            label = "Withdrawal",
                            value = CurrencyFormatter.formatInr(summary.withdrawalPaise, showDecimalsIfWhole = true),
                            color = ledgerColors.expense,
                            modifier = Modifier.weight(1f)
                        )
                        StatementMetricColumn(
                            label = "Total",
                            value = CurrencyFormatter.formatInr(summary.totalPaise, showDecimalsIfWhole = true),
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.weight(1f)
                        )
                        StatementMetricColumn(
                            label = "Balance",
                            value = CurrencyFormatter.formatInr(summary.closingBalancePaise, showDecimalsIfWhole = true),
                            color = if (summary.closingBalancePaise < 0L) ledgerColors.expense else ledgerColors.income,
                            modifier = Modifier.weight(1f)
                        )
                    }
                    HorizontalDivider(color = ledgerColors.cardBorder)
                }
            }

            // Content Area: Report View OR Daily / Monthly / Annually Statement View
            if (showReport) {
                AccountReportContent(
                    account = account,
                    activeTab = activeTab,
                    periodMonth = periodMonth,
                    periodTransactions = periodTransactions,
                    summary = summary,
                    categoryMap = categoryMap
                )
            } else {
                when (activeTab) {
                    AccountStatementTab.DAILY -> AccountDailyStatementList(
                        account = account,
                        transactions = periodTransactions,
                        accountMap = accountMap,
                        categoryMap = categoryMap,
                        onTransactionClick = onTransactionClick
                    )
                    AccountStatementTab.MONTHLY -> AccountMonthlyStatementList(
                        account = account,
                        year = periodMonth.year,
                        allAccountTransactions = allAccountTransactions,
                        onSelectMonth = { month ->
                            periodMonth = YearMonthKey(periodMonth.year, month)
                            activeTab = AccountStatementTab.DAILY
                        }
                    )
                    AccountStatementTab.ANNUALLY -> AccountAnnualStatementList(
                        account = account,
                        allAccountTransactions = allAccountTransactions,
                        onSelectYear = { year ->
                            periodMonth = YearMonthKey(year, periodMonth.month)
                            activeTab = AccountStatementTab.MONTHLY
                        }
                    )
                }
            }
        }

        // Red-coral Floating Action Button (+) matching the Realbyte screenshot
        FloatingActionButton(
            onClick = { onAddTransactionForAccount(account.id) },
            shape = CircleShape,
            containerColor = ledgerColors.expense,
            contentColor = Color.White,
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(16.dp)
                .testTag("statement_fab_add")
        ) {
            Icon(
                imageVector = Icons.Rounded.Add,
                contentDescription = "Add entry for ${account.name}"
            )
        }
    }

    if (showExportDialog) {
        val defaultStartMs = remember(activeTab, periodMonth, allAccountTransactions) {
            when (activeTab) {
                AccountStatementTab.DAILY -> Calendar.getInstance().apply {
                    set(Calendar.YEAR, periodMonth.year)
                    set(Calendar.MONTH, periodMonth.month - 1)
                    set(Calendar.DAY_OF_MONTH, 1)
                }.timeInMillis
                AccountStatementTab.MONTHLY -> Calendar.getInstance().apply {
                    set(Calendar.YEAR, periodMonth.year)
                    set(Calendar.MONTH, Calendar.JANUARY)
                    set(Calendar.DAY_OF_MONTH, 1)
                }.timeInMillis
                AccountStatementTab.ANNUALLY -> allAccountTransactions.minOfOrNull { it.occurredAtMillis }
                    ?: System.currentTimeMillis()
            }
        }
        val defaultEndMs = remember(activeTab, periodMonth) {
            when (activeTab) {
                AccountStatementTab.DAILY -> endOfMonthMillis(periodMonth)
                AccountStatementTab.MONTHLY -> endOfYearMillis(periodMonth.year)
                AccountStatementTab.ANNUALLY -> System.currentTimeMillis()
            }
        }

        AccountStatementExportDialog(
            accounts = accounts,
            initialAccount = account,
            initialFromMillis = defaultStartMs,
            initialToMillis = defaultEndMs,
            allTransactions = allLedgerTransactions,
            categories = categories,
            onDismiss = { showExportDialog = false },
            onDownloadPdf = { reportData ->
                showExportDialog = false
                onDownloadStatementPdf(reportData)
            },
            onPrintStatement = { reportData ->
                showExportDialog = false
                onPrintStatement(reportData)
            }
        )
    }
}

@Composable
private fun StatementMetricColumn(
    label: String,
    value: String,
    color: Color,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier.padding(horizontal = 2.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1
        )
        Spacer(modifier = Modifier.height(3.dp))
        Text(
            text = value,
            fontFamily = JetBrainsMonoFamily,
            fontWeight = FontWeight.SemiBold,
            fontSize = 12.sp,
            color = color,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun AccountDailyStatementList(
    account: Account,
    transactions: List<LedgerTransaction>,
    accountMap: Map<String, Account>,
    categoryMap: Map<String, Category>,
    onTransactionClick: (LedgerTransaction) -> Unit
) {
    val ledgerColors = LocalLedgerColors.current
    if (transactions.isEmpty()) {
        AccountStatementEmptyState()
        return
    }

    val groupedByDay = remember(transactions) {
        transactions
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
            val dayDeposits = dayEntries.sumOf { signedAccountEffect(it, account.id).coerceAtLeast(0L) }
            val dayWithdrawals = dayEntries.sumOf { (-signedAccountEffect(it, account.id)).coerceAtLeast(0L) }

            Card(
                shape = RoundedCornerShape(14.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, ledgerColors.cardBorder)
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(MaterialTheme.colorScheme.surfaceContainerLow)
                            .padding(horizontal = 14.dp, vertical = 9.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                text = LedgerDateUtils.dayOfMonth(sampleMillis).toString().padStart(2, '0'),
                                fontFamily = JetBrainsMonoFamily,
                                fontWeight = FontWeight.Bold,
                                fontSize = 18.sp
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
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            if (dayDeposits > 0L) {
                                Text(
                                    text = CurrencyFormatter.formatInr(dayDeposits),
                                    fontFamily = JetBrainsMonoFamily,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = ledgerColors.income
                                )
                            }
                            if (dayWithdrawals > 0L) {
                                Text(
                                    text = CurrencyFormatter.formatInr(dayWithdrawals),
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
                        val deposit = isDepositForAccount(tx, account.id)
                        val amountColor = if (deposit) ledgerColors.income else ledgerColors.expense
                        val cat = categoryMap[tx.categoryId]
                        val badgeColor = when (tx.transactionType) {
                            TransactionType.TRANSFER -> ledgerColors.transfer
                            else -> cat?.let { Color(it.colorHex) } ?: amountColor
                        }
                        val icon = when (tx.transactionType) {
                            TransactionType.TRANSFER -> Icons.Rounded.SwapHoriz
                            else -> CategoryIcons.resolve(cat?.iconKey ?: "category")
                        }
                        val counterpartyLabel = when (tx.transactionType) {
                            TransactionType.TRANSFER -> {
                                val fromName = accountMap[tx.accountId]?.name ?: "Account"
                                val toName = tx.toAccountId?.let { accountMap[it]?.name ?: "Account" } ?: "Account"
                                "$fromName → $toName"
                            }
                            else -> if (deposit) "Deposit" else "Withdrawal"
                        }

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onTransactionClick(tx) }
                                .padding(horizontal = 14.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(36.dp)
                                    .clip(CircleShape)
                                    .background(badgeColor.copy(alpha = 0.14f)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = icon,
                                    contentDescription = null,
                                    tint = badgeColor,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                            Spacer(modifier = Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = if (tx.transactionType == TransactionType.TRANSFER) {
                                        if (deposit) "Transfer In" else "Transfer Out"
                                    } else {
                                        tx.categoryName.ifBlank { cat?.name ?: tx.transactionType.label }
                                    },
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                if (tx.note.isNotBlank()) {
                                    Text(
                                        text = tx.note,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                Text(
                                    text = "$counterpartyLabel • ${LedgerDateUtils.formatTimeOnly(tx.occurredAtMillis)}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = (if (deposit) "+" else "-") + CurrencyFormatter.formatInr(tx.amountPaise),
                                fontFamily = JetBrainsMonoFamily,
                                fontWeight = FontWeight.Bold,
                                fontSize = 14.sp,
                                color = amountColor
                            )
                        }
                        if (idx < dayEntries.lastIndex) {
                            HorizontalDivider(
                                color = ledgerColors.cardBorder.copy(alpha = 0.6f),
                                modifier = Modifier.padding(start = 62.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun AccountMonthlyStatementList(
    account: Account,
    year: Int,
    allAccountTransactions: List<LedgerTransaction>,
    onSelectMonth: (Int) -> Unit
) {
    val ledgerColors = LocalLedgerColors.current
    val rows = remember(account, year, allAccountTransactions) {
        (1..12).map { m ->
            val ym = YearMonthKey(year, m)
            val entries = allAccountTransactions.filter { YearMonthKey.fromMillis(it.occurredAtMillis) == ym }
            ym to computeSummary(account, allAccountTransactions, entries, endOfMonthMillis(ym))
        }.reversed()
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 12.dp, end = 12.dp, top = 10.dp, bottom = 96.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        items(rows, key = { it.first.month }) { (ym, sum) ->
            Card(
                shape = RoundedCornerShape(14.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, ledgerColors.cardBorder),
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onSelectMonth(ym.month) }
            ) {
                Column(modifier = Modifier.padding(14.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(ym.displayMonthYear(), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                        Text(
                            text = "Bal: ${CurrencyFormatter.formatInr(sum.closingBalancePaise)}",
                            fontFamily = JetBrainsMonoFamily,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold,
                            color = if (sum.closingBalancePaise < 0L) ledgerColors.expense else ledgerColors.income
                        )
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "Dep: ${CurrencyFormatter.formatInr(sum.depositPaise)}",
                            fontFamily = JetBrainsMonoFamily,
                            fontSize = 12.sp,
                            color = ledgerColors.income
                        )
                        Text(
                            text = "Wdr: ${CurrencyFormatter.formatInr(sum.withdrawalPaise)}",
                            fontFamily = JetBrainsMonoFamily,
                            fontSize = 12.sp,
                            color = ledgerColors.expense
                        )
                        Text(
                            text = "Net: ${CurrencyFormatter.formatInr(sum.totalPaise, showSign = sum.totalPaise > 0)}",
                            fontFamily = JetBrainsMonoFamily,
                            fontSize = 12.sp,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun AccountAnnualStatementList(
    account: Account,
    allAccountTransactions: List<LedgerTransaction>,
    onSelectYear: (Int) -> Unit
) {
    val ledgerColors = LocalLedgerColors.current
    val currentYear = YearMonthKey.current().year
    val years = remember(allAccountTransactions, currentYear) {
        (allAccountTransactions.map { LedgerDateUtils.yearOf(it.occurredAtMillis) } + currentYear)
            .distinct()
            .sortedDescending()
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 12.dp, end = 12.dp, top = 10.dp, bottom = 96.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        items(years, key = { it }) { yr ->
            val entries = allAccountTransactions.filter { LedgerDateUtils.yearOf(it.occurredAtMillis) == yr }
            val sum = computeSummary(account, allAccountTransactions, entries, endOfYearMillis(yr))
            Card(
                shape = RoundedCornerShape(14.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, ledgerColors.cardBorder),
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onSelectYear(yr) }
            ) {
                Column(modifier = Modifier.padding(14.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text("Year $yr", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                            Icon(Icons.AutoMirrored.Rounded.ArrowForward, contentDescription = null, modifier = Modifier.size(14.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Text(
                            text = "Bal: ${CurrencyFormatter.formatInr(sum.closingBalancePaise)}",
                            fontFamily = JetBrainsMonoFamily,
                            fontWeight = FontWeight.Bold,
                            fontSize = 13.sp,
                            color = if (sum.closingBalancePaise < 0L) ledgerColors.expense else ledgerColors.income
                        )
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "Deposit: ${CurrencyFormatter.formatInr(sum.depositPaise)}",
                            fontFamily = JetBrainsMonoFamily,
                            fontSize = 12.sp,
                            color = ledgerColors.income
                        )
                        Text(
                            text = "Withdrawal: ${CurrencyFormatter.formatInr(sum.withdrawalPaise)}",
                            fontFamily = JetBrainsMonoFamily,
                            fontSize = 12.sp,
                            color = ledgerColors.expense
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun AccountReportContent(
    account: Account,
    activeTab: AccountStatementTab,
    periodMonth: YearMonthKey,
    periodTransactions: List<LedgerTransaction>,
    summary: AccountFlowSummary,
    categoryMap: Map<String, Category>
) {
    val ledgerColors = LocalLedgerColors.current

    if (periodTransactions.isEmpty()) {
        AccountStatementEmptyState(message = "No transactions in this period to generate a report.")
        return
    }

    // Build chart buckets: Weekly buckets for Daily tab, 12 Months for Monthly tab, Years for Annually tab
    val chartBuckets = remember(periodTransactions, activeTab, periodMonth, account.id) {
        when (activeTab) {
            AccountStatementTab.DAILY -> {
                val labels = listOf("W1", "W2", "W3", "W4", "W5")
                labels.mapIndexed { idx, label ->
                    val minD = idx * 7 + 1
                    val maxD = if (idx == 4) 31 else (idx + 1) * 7
                    val bucketEntries = periodTransactions.filter { LedgerDateUtils.dayOfMonth(it.occurredAtMillis) in minD..maxD }
                    val dep = bucketEntries.sumOf { signedAccountEffect(it, account.id).coerceAtLeast(0L) }
                    val wdr = bucketEntries.sumOf { (-signedAccountEffect(it, account.id)).coerceAtLeast(0L) }
                    Triple(label, dep, wdr)
                }
            }
            AccountStatementTab.MONTHLY -> {
                (1..12).map { m ->
                    val ym = YearMonthKey(periodMonth.year, m)
                    val bucketEntries = periodTransactions.filter { YearMonthKey.fromMillis(it.occurredAtMillis) == ym }
                    val dep = bucketEntries.sumOf { signedAccountEffect(it, account.id).coerceAtLeast(0L) }
                    val wdr = bucketEntries.sumOf { (-signedAccountEffect(it, account.id)).coerceAtLeast(0L) }
                    Triple(ym.shortMonthName().take(1), dep, wdr)
                }
            }
            AccountStatementTab.ANNUALLY -> {
                periodTransactions
                    .groupBy { LedgerDateUtils.yearOf(it.occurredAtMillis) }
                    .entries
                    .sortedBy { it.key }
                    .map { (yr, list) ->
                        val dep = list.sumOf { signedAccountEffect(it, account.id).coerceAtLeast(0L) }
                        val wdr = list.sumOf { (-signedAccountEffect(it, account.id)).coerceAtLeast(0L) }
                        Triple(yr.toString().takeLast(2), dep, wdr)
                    }
            }
        }
    }

    val withdrawalCategories = remember(periodTransactions, account.id, categoryMap) {
        periodTransactions
            .filter { signedAccountEffect(it, account.id) < 0L }
            .groupBy {
                if (it.transactionType == TransactionType.TRANSFER) "Transfer Out"
                else it.categoryName.ifBlank { categoryMap[it.categoryId]?.name ?: "Other" }
            }
            .mapValues { (_, list) -> list.sumOf { it.amountPaise } }
            .entries
            .sortedByDescending { it.value }
    }

    val depositCategories = remember(periodTransactions, account.id, categoryMap) {
        periodTransactions
            .filter { signedAccountEffect(it, account.id) > 0L }
            .groupBy {
                if (it.transactionType == TransactionType.TRANSFER) "Transfer In"
                else it.categoryName.ifBlank { categoryMap[it.categoryId]?.name ?: "Other" }
            }
            .mapValues { (_, list) -> list.sumOf { it.amountPaise } }
            .entries
            .sortedByDescending { it.value }
    }

    val maxBucketVal = remember(chartBuckets) {
        chartBuckets.maxOfOrNull { maxOf(it.second, it.third) }?.coerceAtLeast(1L) ?: 1L
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 14.dp, end = 14.dp, top = 12.dp, bottom = 96.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Grouped Bar Chart: Deposit vs Withdrawal
        item {
            Card(
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, ledgerColors.cardBorder)
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Deposit vs Withdrawal", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            LegendDot("Deposit", ledgerColors.income)
                            LegendDot("Withdrawal", ledgerColors.expense)
                        }
                    }
                    Spacer(modifier = Modifier.height(14.dp))

                    Canvas(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(150.dp)
                    ) {
                        val count = chartBuckets.size.coerceAtLeast(1)
                        val slotWidth = size.width / count
                        val barWidth = (slotWidth * 0.28f).coerceAtMost(24.dp.toPx())
                        val gap = 3.dp.toPx()

                        // Subtle baseline
                        drawLine(
                            color = ledgerColors.cardBorder,
                            start = Offset(0f, size.height),
                            end = Offset(size.width, size.height),
                            strokeWidth = 1.dp.toPx()
                        )

                        chartBuckets.forEachIndexed { idx, (_, dep, wdr) ->
                            val centerX = slotWidth * idx + slotWidth / 2f
                            val depH = (dep.toFloat() / maxBucketVal.toFloat()) * (size.height - 8.dp.toPx())
                            val wdrH = (wdr.toFloat() / maxBucketVal.toFloat()) * (size.height - 8.dp.toPx())

                            if (depH > 0f) {
                                drawRoundRect(
                                    color = ledgerColors.income,
                                    topLeft = Offset(centerX - barWidth - gap / 2f, size.height - depH),
                                    size = Size(barWidth, depH),
                                    cornerRadius = CornerRadius(4.dp.toPx(), 4.dp.toPx())
                                )
                            }
                            if (wdrH > 0f) {
                                drawRoundRect(
                                    color = ledgerColors.expense,
                                    topLeft = Offset(centerX + gap / 2f, size.height - wdrH),
                                    size = Size(barWidth, wdrH),
                                    cornerRadius = CornerRadius(4.dp.toPx(), 4.dp.toPx())
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(6.dp))
                    Row(modifier = Modifier.fillMaxWidth()) {
                        chartBuckets.forEach { (label, _, _) ->
                            Text(
                                text = label,
                                modifier = Modifier.weight(1f),
                                textAlign = TextAlign.Center,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        }

        // Report Key Stats Card
        item {
            Card(
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, ledgerColors.cardBorder)
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Statement Summary", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    ReportKeyValueRow("Transactions", "${periodTransactions.size} entries")
                    ReportKeyValueRow("Total Deposits", CurrencyFormatter.formatInr(summary.depositPaise, true), ledgerColors.income)
                    ReportKeyValueRow("Total Withdrawals", CurrencyFormatter.formatInr(summary.withdrawalPaise, true), ledgerColors.expense)
                    ReportKeyValueRow("Net Cashflow", CurrencyFormatter.formatInr(summary.totalPaise, true, showSign = summary.totalPaise > 0))
                    ReportKeyValueRow(
                        "Closing Balance",
                        CurrencyFormatter.formatInr(summary.closingBalancePaise, true),
                        if (summary.closingBalancePaise < 0L) ledgerColors.expense else ledgerColors.income
                    )
                }
            }
        }

        // Withdrawals by Category
        if (withdrawalCategories.isNotEmpty()) {
            item {
                ReportCategoryBreakdownCard(
                    title = "Withdrawals Breakdown",
                    entries = withdrawalCategories,
                    totalPaise = summary.withdrawalPaise.coerceAtLeast(1L),
                    barColor = ledgerColors.expense
                )
            }
        }

        // Deposits by Category
        if (depositCategories.isNotEmpty()) {
            item {
                ReportCategoryBreakdownCard(
                    title = "Deposits Breakdown",
                    entries = depositCategories,
                    totalPaise = summary.depositPaise.coerceAtLeast(1L),
                    barColor = ledgerColors.income
                )
            }
        }
    }
}

@Composable
private fun LegendDot(label: String, color: Color) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        Box(modifier = Modifier.size(8.dp).clip(CircleShape).background(color))
        Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun ReportKeyValueRow(label: String, value: String, valueColor: Color = MaterialTheme.colorScheme.onSurface) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(label, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(
            text = value,
            fontFamily = JetBrainsMonoFamily,
            fontWeight = FontWeight.SemiBold,
            fontSize = 13.sp,
            color = valueColor
        )
    }
}

@Composable
private fun ReportCategoryBreakdownCard(
    title: String,
    entries: List<Map.Entry<String, Long>>,
    totalPaise: Long,
    barColor: Color
) {
    val ledgerColors = LocalLedgerColors.current
    Card(
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, ledgerColors.cardBorder)
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            entries.forEach { (name, amt) ->
                val ratio = (amt.toFloat() / totalPaise.toFloat()).coerceIn(0f, 1f)
                val pct = (ratio * 100).toInt()
                Column {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("$name ($pct%)", style = MaterialTheme.typography.bodyMedium)
                        Text(
                            text = CurrencyFormatter.formatInr(amt),
                            fontFamily = JetBrainsMonoFamily,
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 13.sp,
                            color = barColor
                        )
                    }
                    Spacer(modifier = Modifier.height(4.dp))
                    LinearProgressIndicator(
                        progress = { ratio },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(6.dp)
                            .clip(RoundedCornerShape(4.dp)),
                        color = barColor,
                        trackColor = MaterialTheme.colorScheme.surfaceVariant
                    )
                }
            }
        }
    }
}

@Composable
private fun AccountStatementEmptyState(message: String = "No data available.") {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Surface(
            shape = CircleShape,
            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
            modifier = Modifier.size(72.dp)
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = Icons.Rounded.ReceiptLong,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f),
                    modifier = Modifier.size(34.dp)
                )
            }
        }
        Spacer(modifier = Modifier.height(14.dp))
        Text(
            text = message,
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center
        )
    }
}
