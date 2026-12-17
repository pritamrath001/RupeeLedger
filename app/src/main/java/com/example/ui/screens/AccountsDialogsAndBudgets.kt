package com.example.ui.screens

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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.rounded.AccountBalanceWallet
import androidx.compose.material.icons.rounded.Block
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.Account
import com.example.data.model.AccountGroup
import com.example.data.model.Category
import com.example.data.model.CategoryIcons
import com.example.data.model.LedgerTransaction
import com.example.data.model.MonthlyBudget
import com.example.data.model.TransactionType
import com.example.data.util.BudgetAlertLevel
import com.example.data.util.BudgetEnforcementEngine
import com.example.data.util.CurrencyFormatter
import com.example.data.util.YearMonthKey
import com.example.ui.components.InlineBannerAdCard
import com.example.ui.components.SponsoredScriptAdCard
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.LocalLedgerColors
import kotlin.math.abs

@Composable
internal fun AccountsDistributionReport(
    visibleAccounts: List<Account>,
    assetsPaise: Long,
    liabilitiesPaise: Long
) {
    val ledgerColors = LocalLedgerColors.current
    val groupSummaries = remember(visibleAccounts) {
        AccountGroup.entries.mapNotNull { group ->
            val items = visibleAccounts.filter { it.accountGroup == group }
            if (items.isEmpty()) null
            else Triple(group, items.size, items.sumOf { it.balancePaise })
        }
    }
    val totalAbs = remember(groupSummaries) {
        groupSummaries.sumOf { abs(it.third) }.coerceAtLeast(1L)
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 14.dp, end = 14.dp, top = 12.dp, bottom = 96.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, ledgerColors.cardBorder)
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text(
                        text = "Assets vs Liabilities Overview",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    val assetShare = (assetsPaise.toFloat() / (assetsPaise + liabilitiesPaise).coerceAtLeast(1L)).coerceIn(0f, 1f)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(12.dp)
                            .clip(RoundedCornerShape(6.dp))
                            .background(MaterialTheme.colorScheme.surfaceVariant)
                    ) {
                        if (assetsPaise > 0L) {
                            Box(
                                modifier = Modifier
                                    .weight(assetShare.coerceAtLeast(0.02f))
                                    .fillMaxSize()
                                    .background(ledgerColors.income)
                            )
                        }
                        if (liabilitiesPaise > 0L) {
                            Box(
                                modifier = Modifier
                                    .weight((1f - assetShare).coerceAtLeast(0.02f))
                                    .fillMaxSize()
                                    .background(ledgerColors.expense)
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(10.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column {
                            Text("Total Assets", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text(
                                text = CurrencyFormatter.formatInr(assetsPaise, showDecimalsIfWhole = true),
                                fontFamily = JetBrainsMonoFamily,
                                fontWeight = FontWeight.Bold,
                                color = ledgerColors.income
                            )
                        }
                        Column(horizontalAlignment = Alignment.End) {
                            Text("Total Liabilities", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text(
                                text = CurrencyFormatter.formatInr(liabilitiesPaise, showDecimalsIfWhole = true),
                                fontFamily = JetBrainsMonoFamily,
                                fontWeight = FontWeight.Bold,
                                color = ledgerColors.expense
                            )
                        }
                    }
                }
            }
        }

        item {
            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, ledgerColors.cardBorder)
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text(
                        text = "Balance by Account Group",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    if (groupSummaries.isEmpty()) {
                        Text(
                            text = "No visible accounts to summarize.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    } else {
                        groupSummaries.forEachIndexed { idx, (group, count, sum) ->
                            val ratio = (abs(sum).toFloat() / totalAbs.toFloat()).coerceIn(0f, 1f)
                            val pct = (ratio * 100f).toInt()
                            val barColor = if (sum < 0L) ledgerColors.expense else ledgerColors.income
                            Column(modifier = Modifier.fillMaxWidth()) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = "${group.label} ($count)",
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                    Text(
                                        text = "${CurrencyFormatter.formatInr(sum, showDecimalsIfWhole = true)} ($pct%)",
                                        fontFamily = JetBrainsMonoFamily,
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = barColor
                                    )
                                }
                                Spacer(modifier = Modifier.height(6.dp))
                                LinearProgressIndicator(
                                    progress = { ratio },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(8.dp)
                                        .clip(RoundedCornerShape(4.dp)),
                                    color = barColor,
                                    trackColor = MaterialTheme.colorScheme.surfaceVariant
                                )
                            }
                            if (idx < groupSummaries.lastIndex) {
                                Spacer(modifier = Modifier.height(12.dp))
                                HorizontalDivider(color = ledgerColors.cardBorder.copy(alpha = 0.5f))
                                Spacer(modifier = Modifier.height(12.dp))
                            }
                        }
                    }
                }
            }
        }

        item(key = "accounts_report_footer_ad") {
            InlineBannerAdCard(slotTag = "accounts_report_footer")
        }
    }
}

@Composable
internal fun BudgetsManagementList(
    selectedMonth: YearMonthKey,
    budgets: List<MonthlyBudget>,
    transactions: List<LedgerTransaction>,
    categories: List<Category> = emptyList(),
    onEditBudget: (MonthlyBudget) -> Unit,
    onDeleteBudget: (String) -> Unit
) {
    val ledgerColors = LocalLedgerColors.current
    val monthStr = selectedMonth.keyString()
    val categoryById = remember(categories) { categories.associateBy { it.id } }
    val activeBudgets = remember(budgets, monthStr) {
        budgets
            .filter { it.monthKey == "ALL" || it.monthKey == monthStr }
            .sortedWith(
                compareBy<MonthlyBudget>(
                    { if (it.isOverall) 0 else if (!it.isSubcategoryBudget) 1 else 2 },
                    { it.categoryName.lowercase() }
                )
            )
    }

    if (activeBudgets.isEmpty()) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Card(
                shape = RoundedCornerShape(22.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, ledgerColors.cardBorder),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Surface(
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.primaryContainer,
                        modifier = Modifier.size(56.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Rounded.Shield,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(28.dp)
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(14.dp))
                    Text(
                        text = "Strict Monthly Budgets",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        textAlign = TextAlign.Center
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = "Tap + Budget above to set a strict monthly cap for Overall spending, any Category, or a specific Subcategory (for example: Food / Snacks = ${CurrencyFormatter.symbol}100).",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.primary.copy(alpha = 0.09f)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Block,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = "Expenses above your limit are automatically blocked.",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                }
            }
            Spacer(modifier = Modifier.height(18.dp))
            SponsoredScriptAdCard(slotTag = "budgets_empty_space")
        }
        return
    }

    val budgetSnapshots = remember(activeBudgets, transactions, selectedMonth) {
        activeBudgets.map { budget ->
            val spent = BudgetEnforcementEngine.spentForBudgetInMonth(
                budget = budget,
                month = selectedMonth,
                transactions = transactions
            )
            budget to spent
        }
    }

    val overallBudget = activeBudgets.firstOrNull { it.isOverall }
    val summaryLimitPaise = remember(budgetSnapshots, overallBudget) {
        overallBudget?.limitPaise ?: activeBudgets.sumOf { it.limitPaise }
    }
    val summarySpentPaise = remember(budgetSnapshots, overallBudget, transactions, selectedMonth) {
        if (overallBudget != null) {
            BudgetEnforcementEngine.spentForBudgetInMonth(overallBudget, selectedMonth, transactions)
        } else {
            budgetSnapshots.sumOf { it.second }
        }
    }
    val summaryRemaining = summaryLimitPaise - summarySpentPaise
    val summaryRatio = summarySpentPaise.toFloat() / summaryLimitPaise.coerceAtLeast(1L).toFloat()
    val summaryBarColor = when {
        summaryRatio >= 1f -> ledgerColors.expense
        summaryRatio >= 0.8f -> ledgerColors.warning
        else -> ledgerColors.positive
    }

    val budgetAlerts = remember(activeBudgets, transactions, selectedMonth) {
        BudgetEnforcementEngine.evaluateMonthlyBudgetAlerts(
            month = selectedMonth,
            budgets = activeBudgets,
            transactions = transactions
        )
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 14.dp, end = 14.dp, top = 12.dp, bottom = 96.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        if (budgetAlerts.isNotEmpty()) {
            item(key = "budgets_warning_summary_card") {
                val hasLimitReached = budgetAlerts.any { it.level != BudgetAlertLevel.WARNING_80 }
                val alertColor = if (hasLimitReached) ledgerColors.expense else ledgerColors.warning
                Card(
                    shape = RoundedCornerShape(18.dp),
                    colors = CardDefaults.cardColors(containerColor = alertColor.copy(alpha = 0.09f)),
                    border = BorderStroke(1.5.dp, alertColor.copy(alpha = 0.45f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("budgets_warning_summary_card")
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Warning,
                                contentDescription = "80 percent budget warnings",
                                tint = alertColor,
                                modifier = Modifier.size(20.dp)
                            )
                            Text(
                                text = "80%+ Budget Warnings (${budgetAlerts.size})",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = alertColor
                            )
                        }
                        budgetAlerts.forEach { alert ->
                            val rowColor = if (alert.level == BudgetAlertLevel.WARNING_80) {
                                ledgerColors.warning
                            } else {
                                ledgerColors.expense
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = alert.budget.categoryName,
                                    style = MaterialTheme.typography.bodySmall,
                                    fontWeight = FontWeight.SemiBold,
                                    modifier = Modifier.weight(1f),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = if (alert.remainingPaise <= 0L) {
                                        "${alert.percentUsed}% • Cap reached"
                                    } else {
                                        "${alert.percentUsed}% • ${CurrencyFormatter.formatInr(alert.remainingPaise)} left"
                                    },
                                    fontFamily = JetBrainsMonoFamily,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = rowColor
                                )
                            }
                        }
                    }
                }
            }
        }

        // Monthly Summary Hero Card
        item(key = "budget_summary_hero") {
            Card(
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, ledgerColors.cardBorder),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("budgets_summary_card")
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "${selectedMonth.displayMonthYear()} Budgets",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "${activeBudgets.size} active cap${if (activeBudgets.size > 1) "s" else ""}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Surface(
                            shape = RoundedCornerShape(999.dp),
                            color = MaterialTheme.colorScheme.primary.copy(alpha = 0.12f)
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Shield,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(14.dp)
                                )
                                Text(
                                    text = "Strict Cap ON",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(12.dp))
                    LinearProgressIndicator(
                        progress = { summaryRatio.coerceIn(0f, 1f) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(10.dp)
                            .clip(RoundedCornerShape(6.dp)),
                        color = summaryBarColor,
                        trackColor = MaterialTheme.colorScheme.surfaceVariant
                    )
                    Spacer(modifier = Modifier.height(12.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column {
                            Text(
                                text = "Spent",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                text = CurrencyFormatter.formatInr(summarySpentPaise),
                                fontFamily = JetBrainsMonoFamily,
                                fontWeight = FontWeight.Bold,
                                fontSize = 14.sp,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(
                                text = if (overallBudget != null) "Overall Cap" else "Total Caps",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                text = CurrencyFormatter.formatInr(summaryLimitPaise),
                                fontFamily = JetBrainsMonoFamily,
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 14.sp
                            )
                        }
                        Column(horizontalAlignment = Alignment.End) {
                            Text(
                                text = if (summaryRemaining >= 0L) "Left" else "Over",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                text = CurrencyFormatter.formatInr(abs(summaryRemaining)),
                                fontFamily = JetBrainsMonoFamily,
                                fontWeight = FontWeight.Bold,
                                fontSize = 14.sp,
                                color = summaryBarColor
                            )
                        }
                    }
                }
            }
        }

        // Individual Budget Cards (Overall, Category, Subcategory)
        items(budgetSnapshots, key = { it.first.id }) { (budget, spent) ->
            val ratio = spent.toFloat() / budget.limitPaise.coerceAtLeast(1L).toFloat()
            val pct = (ratio * 100).toInt()
            val remaining = budget.limitPaise - spent
            val isWarning = ratio >= 0.8f && ratio < 1f
            val isFull = ratio >= 1f
            val barColor = when {
                isFull -> ledgerColors.expense
                isWarning -> ledgerColors.warning
                else -> ledgerColors.positive
            }
            val matchedCategory = categoryById[budget.categoryId]
            val iconColor = matchedCategory?.let { Color(it.colorHex) } ?: MaterialTheme.colorScheme.primary
            val iconVector = when {
                budget.isOverall -> Icons.Rounded.AccountBalanceWallet
                matchedCategory != null -> CategoryIcons.resolve(matchedCategory.iconKey)
                else -> Icons.Rounded.Shield
            }
            val primaryTitle = when {
                budget.isOverall -> "Overall Monthly Budget"
                budget.isSubcategoryBudget -> budget.subcategoryName ?: budget.categoryName
                else -> budget.parentCategoryName
            }
            val scopeLabel = when {
                budget.isOverall -> "All Expense Categories"
                budget.isSubcategoryBudget -> "${budget.parentCategoryName} • Subcategory Cap"
                else -> "Entire Category Cap"
            }

            Card(
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(
                    width = if (isFull || isWarning) 1.5.dp else 1.dp,
                    color = if (isFull || isWarning) barColor.copy(alpha = 0.65f) else ledgerColors.cardBorder
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onEditBudget(budget) }
                    .testTag("budget_card_${budget.id}")
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(42.dp)
                                .clip(CircleShape)
                                .background(iconColor.copy(alpha = 0.14f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = iconVector,
                                contentDescription = null,
                                tint = iconColor,
                                modifier = Modifier.size(22.dp)
                            )
                        }

                        Column(modifier = Modifier.weight(1f)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text(
                                    text = primaryTitle,
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f, fill = false)
                                )
                                if (isFull) {
                                    Surface(
                                        shape = RoundedCornerShape(6.dp),
                                        color = ledgerColors.expense.copy(alpha = 0.14f)
                                    ) {
                                        Text(
                                            text = "LOCKED",
                                            style = MaterialTheme.typography.labelSmall,
                                            fontWeight = FontWeight.Bold,
                                            color = ledgerColors.expense,
                                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                        )
                                    }
                                } else if (isWarning) {
                                    Surface(
                                        shape = RoundedCornerShape(6.dp),
                                        color = barColor.copy(alpha = 0.16f)
                                    ) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(3.dp),
                                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                        ) {
                                            Icon(
                                                imageVector = Icons.Rounded.Warning,
                                                contentDescription = "80 percent budget warning",
                                                tint = barColor,
                                                modifier = Modifier.size(12.dp)
                                            )
                                            Text(
                                                text = "80%+ WARN",
                                                style = MaterialTheme.typography.labelSmall,
                                                fontWeight = FontWeight.Bold,
                                                color = barColor
                                            )
                                        }
                                    }
                                }
                            }
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = "$scopeLabel • ${if (budget.monthKey == "ALL") "Every Month" else budget.monthKey}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }

                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = barColor.copy(alpha = 0.14f)
                            ) {
                                Text(
                                    text = "$pct%",
                                    fontFamily = JetBrainsMonoFamily,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 12.sp,
                                    color = barColor,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                )
                            }
                            IconButton(
                                onClick = { onEditBudget(budget) },
                                modifier = Modifier.size(34.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Edit,
                                    contentDescription = "Edit budget",
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(17.dp)
                                )
                            }
                            IconButton(
                                onClick = { onDeleteBudget(budget.id) },
                                modifier = Modifier.size(34.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Delete,
                                    contentDescription = "Delete budget",
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(17.dp)
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(12.dp))
                    LinearProgressIndicator(
                        progress = { ratio.coerceIn(0f, 1f) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(9.dp)
                            .clip(RoundedCornerShape(6.dp)),
                        color = barColor,
                        trackColor = MaterialTheme.colorScheme.surfaceVariant
                    )
                    Spacer(modifier = Modifier.height(10.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column {
                            Text(
                                text = "Spent",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                text = CurrencyFormatter.formatInr(spent),
                                fontFamily = JetBrainsMonoFamily,
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 13.sp
                            )
                        }
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(
                                text = "Monthly Limit",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                text = CurrencyFormatter.formatInr(budget.limitPaise),
                                fontFamily = JetBrainsMonoFamily,
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 13.sp
                            )
                        }
                        Column(horizontalAlignment = Alignment.End) {
                            Text(
                                text = if (remaining > 0L) "Remaining" else if (remaining == 0L) "Limit Reached" else "Exceeded",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                text = CurrencyFormatter.formatInr(abs(remaining)),
                                fontFamily = JetBrainsMonoFamily,
                                fontWeight = FontWeight.Bold,
                                fontSize = 13.sp,
                                color = barColor
                            )
                        }
                    }
                }
            }
        }

        item(key = "budgets_footer_ad") {
            InlineBannerAdCard(slotTag = "budgets_footer")
        }
    }
}

@Composable
internal fun AccountEditorDialog(
    existing: Account?,
    defaultGroup: AccountGroup,
    nextSortOrder: Long,
    onDismiss: () -> Unit,
    onSave: (Account) -> Unit,
    onDelete: (() -> Unit)?
) {
    var name by remember { mutableStateOf(existing?.name.orEmpty()) }
    var group by remember { mutableStateOf(existing?.accountGroup ?: defaultGroup) }
    var balanceText by remember {
        mutableStateOf(
            if (existing != null) {
                val sign = if (existing.balancePaise < 0) "-" else ""
                sign + CurrencyFormatter.paiseToInputString(existing.balancePaise)
            } else {
                "0"
            }
        )
    }
    var iconKey by remember { mutableStateOf(existing?.iconKey ?: group.defaultIconKey) }
    var colorHex by remember { mutableLongStateOf(existing?.colorHex ?: 0xFF2563EB) }
    var note by remember { mutableStateOf(existing?.note.orEmpty()) }
    var hidden by remember { mutableStateOf(existing?.hidden ?: false) }
    var error by remember { mutableStateOf<String?>(null) }

    val accountIcons = listOf("wallet", "bank", "savings", "credit_card", "investment", "bills", "salary", "category")

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (existing == null) "Add Account" else "Modify Account") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { if (it.length <= 60) name = it },
                    label = { Text("Account Name (e.g. SBI A/C, SIP, Loan)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Text("Account Group", style = MaterialTheme.typography.labelMedium)
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(AccountGroup.entries) { g ->
                        FilterChip(
                            selected = group == g,
                            onClick = {
                                group = g
                                iconKey = g.defaultIconKey
                            },
                            label = { Text(g.label) }
                        )
                    }
                }
                OutlinedTextField(
                    value = balanceText,
                    onValueChange = { balanceText = it },
                    label = {
                        Text(
                            if (group == AccountGroup.CARD || group == AccountGroup.LOAN) {
                                "Balance (use - for due/loan amount)"
                            } else {
                                "Current Balance (${CurrencyFormatter.symbol})"
                            }
                        )
                    },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = note,
                    onValueChange = { if (it.length <= 200) note = it },
                    label = { Text("Note (optional)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Hide from Accounts list", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                        Text(
                            text = "You can unhide anytime via ⋮ → Show/Hide",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(
                        checked = hidden,
                        onCheckedChange = { hidden = it }
                    )
                }
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(accountIcons) { key ->
                        val selected = iconKey == key
                        Surface(
                            shape = CircleShape,
                            color = if (selected) Color(colorHex).copy(alpha = 0.2f) else MaterialTheme.colorScheme.surfaceVariant,
                            border = if (selected) BorderStroke(2.dp, Color(colorHex)) else null,
                            modifier = Modifier
                                .size(38.dp)
                                .clickable { iconKey = key }
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = CategoryIcons.resolve(key),
                                    contentDescription = key,
                                    tint = if (selected) Color(colorHex) else MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }
                }
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(CategoryIcons.curatedColors) { hex ->
                        Box(
                            modifier = Modifier
                                .size(28.dp)
                                .clip(CircleShape)
                                .background(Color(hex))
                                .clickable { colorHex = hex }
                                .let {
                                    if (colorHex == hex) it.padding(2.dp) else it
                                }
                        )
                    }
                }
                if (error != null) {
                    Text(error!!, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                }
            }
        },
        confirmButton = {
            Button(onClick = {
                if (name.isBlank()) {
                    error = "Account name is required"
                    return@Button
                }
                val parsed = balanceText.trim().toDoubleOrNull()
                if (parsed == null) {
                    error = "Enter a valid number"
                    return@Button
                }
                onSave(
                    Account(
                        id = existing?.id.orEmpty(),
                        name = name.trim(),
                        group = group.name,
                        balancePaise = CurrencyFormatter.rupeesToPaise(parsed),
                        iconKey = iconKey,
                        colorHex = colorHex,
                        note = note.trim().ifEmpty { null },
                        hidden = hidden,
                        sortOrder = existing?.sortOrder ?: nextSortOrder
                    )
                )
            }) { Text("Save") }
        },
        dismissButton = {
            Row {
                if (onDelete != null) {
                    TextButton(onClick = onDelete) {
                        Text("Delete", color = MaterialTheme.colorScheme.error)
                    }
                }
                TextButton(onClick = onDismiss) { Text("Cancel") }
            }
        }
    )
}

@Composable
internal fun BudgetEditorDialog(
    existing: MonthlyBudget?,
    selectedMonth: YearMonthKey,
    expenseCategories: List<Category>,
    onDismiss: () -> Unit,
    onSave: (MonthlyBudget) -> Unit,
    onAddSubcategory: ((Category, String) -> Unit)? = null
) {
    var selectedCategoryId by remember {
        mutableStateOf(existing?.categoryId ?: MonthlyBudget.OVERALL_CATEGORY_ID)
    }
    var selectedSubcategory by remember {
        mutableStateOf<String?>(existing?.subcategoryName)
    }
    var customSubcategoryText by remember { mutableStateOf("") }
    var limitText by remember {
        mutableStateOf(
            if (existing != null && existing.limitPaise > 0L) {
                CurrencyFormatter.paiseToInputString(existing.limitPaise)
            } else {
                ""
            }
        )
    }
    var applyEveryMonth by remember { mutableStateOf(existing?.monthKey != selectedMonth.keyString()) }
    var error by remember { mutableStateOf<String?>(null) }

    val selectedCategory = remember(expenseCategories, selectedCategoryId) {
        expenseCategories.firstOrNull { it.id == selectedCategoryId }
    }
    val quickPresets = remember { listOf(100L, 500L, 1000L, 2000L, 5000L) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.Shield,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary
                )
                Text(
                    text = if (existing == null) "Set Strict Monthly Budget" else "Edit Monthly Budget",
                    fontWeight = FontWeight.Bold
                )
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // Step 1: Category
                Text(
                    text = "1. Select Category",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    item(key = "overall_month") {
                        FilterChip(
                            selected = selectedCategoryId == MonthlyBudget.OVERALL_CATEGORY_ID,
                            onClick = {
                                selectedCategoryId = MonthlyBudget.OVERALL_CATEGORY_ID
                                selectedSubcategory = null
                                customSubcategoryText = ""
                                error = null
                            },
                            label = { Text("Overall Month") },
                            modifier = Modifier.testTag("budget_cat_overall")
                        )
                    }
                    items(expenseCategories, key = { it.id }) { cat ->
                        FilterChip(
                            selected = selectedCategoryId == cat.id,
                            onClick = {
                                if (selectedCategoryId != cat.id) {
                                    selectedCategoryId = cat.id
                                    selectedSubcategory = null
                                    customSubcategoryText = ""
                                    error = null
                                }
                            },
                            leadingIcon = {
                                Icon(
                                    imageVector = CategoryIcons.resolve(cat.iconKey),
                                    contentDescription = null,
                                    tint = Color(cat.colorHex),
                                    modifier = Modifier.size(16.dp)
                                )
                            },
                            label = { Text(cat.name) },
                            modifier = Modifier.testTag("budget_cat_${cat.id}")
                        )
                    }
                }

                // Step 2: Subcategory (Optional)
                if (selectedCategory != null) {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            text = "2. Subcategory (Optional)",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            item(key = "all_subcategories") {
                                FilterChip(
                                    selected = selectedSubcategory == null && customSubcategoryText.isBlank(),
                                    onClick = {
                                        selectedSubcategory = null
                                        customSubcategoryText = ""
                                    },
                                    label = { Text("All ${selectedCategory.name}") },
                                    modifier = Modifier.testTag("budget_sub_all")
                                )
                            }
                            items(selectedCategory.subcategories, key = { "sub_$it" }) { sub ->
                                FilterChip(
                                    selected = selectedSubcategory.equals(sub, ignoreCase = true) && customSubcategoryText.isBlank(),
                                    onClick = {
                                        selectedSubcategory = sub
                                        customSubcategoryText = ""
                                    },
                                    label = { Text(sub) },
                                    modifier = Modifier.testTag("budget_sub_$sub")
                                )
                            }
                        }

                        OutlinedTextField(
                            value = customSubcategoryText,
                            onValueChange = {
                                if (it.length <= 28) {
                                    customSubcategoryText = it
                                    if (it.isNotBlank()) selectedSubcategory = null
                                }
                            },
                            label = { Text("Or enter custom subcategory") },
                            placeholder = { Text("e.g. Snacks, Tea, Petrol") },
                            singleLine = true,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("budget_custom_subcategory_input")
                        )
                    }
                }

                // Step 3: Monthly Limit
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = if (selectedCategory != null) "3. Monthly Limit (${CurrencyFormatter.symbol} ${CurrencyFormatter.code})" else "2. Monthly Limit (${CurrencyFormatter.symbol} ${CurrencyFormatter.code})",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    OutlinedTextField(
                        value = limitText,
                        onValueChange = {
                            limitText = it
                            error = null
                        },
                        label = { Text("Max Spend Per Month (${CurrencyFormatter.symbol})") },
                        placeholder = { Text("e.g. 100") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("budget_limit_input")
                    )
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(quickPresets, key = { "preset_$it" }) { rupees ->
                            FilterChip(
                                selected = limitText.trim() == rupees.toString(),
                                onClick = {
                                    limitText = rupees.toString()
                                    error = null
                                },
                                label = { Text("${CurrencyFormatter.symbol}$rupees") },
                                modifier = Modifier.testTag("budget_preset_$rupees")
                            )
                        }
                    }
                }

                // Step 4: Repeat Scope
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = applyEveryMonth,
                        onClick = { applyEveryMonth = true },
                        label = { Text("Every Month") }
                    )
                    FilterChip(
                        selected = !applyEveryMonth,
                        onClick = { applyEveryMonth = false },
                        label = { Text("Only ${selectedMonth.displayMonthYear()}") }
                    )
                }

                // Strict enforcement banner
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.48f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Block,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = "Strict Cap Active: Once this monthly limit is reached, any expense above the limit will be blocked automatically.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }

                if (error != null) {
                    Text(
                        text = error!!,
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.bodySmall,
                        fontWeight = FontWeight.Medium
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val rupees = limitText.trim().toDoubleOrNull()
                    if (rupees == null || rupees <= 0.0) {
                        error = "Enter a monthly limit greater than ${CurrencyFormatter.symbol}0"
                        return@Button
                    }
                    val cleanedCustomSub = customSubcategoryText.trim()
                    val finalSub = cleanedCustomSub.ifBlank { selectedSubcategory?.trim().orEmpty() }
                        .takeIf { it.isNotBlank() }

                    val resolvedName = when {
                        selectedCategory == null -> "Overall Monthly Budget"
                        finalSub != null -> "${selectedCategory.name} / $finalSub".take(60)
                        else -> selectedCategory.name.take(60)
                    }

                    // If user typed a brand-new subcategory, save it onto the category for instant picker access
                    if (selectedCategory != null && cleanedCustomSub.isNotBlank()) {
                        val existsAlready = selectedCategory.subcategories.any {
                            it.equals(cleanedCustomSub, ignoreCase = true)
                        }
                        if (!existsAlready) {
                            onAddSubcategory?.invoke(selectedCategory, cleanedCustomSub)
                        }
                    }

                    onSave(
                        MonthlyBudget(
                            id = existing?.id.orEmpty(),
                            monthKey = if (applyEveryMonth) "ALL" else selectedMonth.keyString(),
                            categoryId = selectedCategory?.id ?: MonthlyBudget.OVERALL_CATEGORY_ID,
                            categoryName = resolvedName,
                            limitPaise = CurrencyFormatter.rupeesToPaise(rupees)
                        )
                    )
                },
                modifier = Modifier.testTag("save_budget_confirm_button")
            ) {
                Text("Save Budget")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}
