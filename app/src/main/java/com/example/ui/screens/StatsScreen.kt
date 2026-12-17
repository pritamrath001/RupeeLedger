package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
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
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.PieChart
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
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
import com.example.data.model.MonthlyBudget
import com.example.data.model.TransactionType
import com.example.data.util.BudgetAlertLevel
import com.example.data.util.BudgetEnforcementEngine
import com.example.data.util.CurrencyFormatter
import com.example.data.util.LedgerDateUtils
import com.example.data.util.YearMonthKey
import com.example.ui.components.SponsoredScriptAdCard
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.LocalLedgerColors
import com.example.viewmodel.StatsPeriod
import kotlin.math.atan2
import kotlin.math.hypot

private data class CategorySlice(
    val categoryId: String,
    val name: String,
    val iconKey: String,
    val color: Color,
    val amountPaise: Long,
    val percent: Float,
    val txCount: Int
)

@Composable
fun StatsScreen(
    selectedMonth: YearMonthKey,
    statsType: TransactionType,
    statsPeriod: StatsPeriod,
    accounts: List<Account>,
    categories: List<Category>,
    transactions: List<LedgerTransaction>,
    budgets: List<MonthlyBudget> = emptyList(),
    onPreviousPeriod: () -> Unit,
    onNextPeriod: () -> Unit,
    onSelectStatsType: (TransactionType) -> Unit,
    onSelectStatsPeriod: (StatsPeriod) -> Unit,
    onTransactionClick: (LedgerTransaction) -> Unit
) {
    val ledgerColors = LocalLedgerColors.current
    val categoryMap = remember(categories) { categories.associateBy { it.id } }
    var inspectCategorySlice by remember { mutableStateOf<CategorySlice?>(null) }

    val filteredTransactions = remember(transactions, selectedMonth, statsType, statsPeriod) {
        transactions.filter { tx ->
            tx.transactionType == statsType && when (statsPeriod) {
                StatsPeriod.MONTHLY -> YearMonthKey.fromMillis(tx.occurredAtMillis) == selectedMonth
                StatsPeriod.ANNUAL -> LedgerDateUtils.yearOf(tx.occurredAtMillis) == selectedMonth.year
            }
        }
    }

    val totalPaise = remember(filteredTransactions) {
        filteredTransactions.sumOf { it.amountPaise }
    }

    val slices = remember(filteredTransactions, categoryMap, totalPaise) {
        if (totalPaise <= 0L) emptyList()
        else {
            filteredTransactions
                .groupBy { it.categoryId.ifBlank { it.categoryName.substringBefore(" / ").ifBlank { "Uncategorized" } } }
                .entries
                .mapIndexed { idx, (key, list) ->
                    val sum = list.sumOf { it.amountPaise }
                    val cat = categoryMap[key]
                    val fallbackColor = Color(CategoryIcons.curatedColors[idx % CategoryIcons.curatedColors.size])
                    CategorySlice(
                        categoryId = key,
                        name = cat?.name ?: list.first().categoryName.substringBefore(" / ").ifBlank { "Other" },
                        iconKey = cat?.iconKey ?: "category",
                        color = cat?.let { Color(it.colorHex) } ?: fallbackColor,
                        amountPaise = sum,
                        percent = (sum.toFloat() / totalPaise.toFloat()) * 100f,
                        txCount = list.size
                    )
                }
                .sortedByDescending { it.amountPaise }
        }
    }

    var selectedSliceIndex by remember(slices) { mutableIntStateOf(-1) }
    val activeSlice = slices.getOrNull(selectedSliceIndex)

    // When a category is clicked, open the Subcategory & 8-Month Trend Drill-Down Report
    val inspected = inspectCategorySlice
    if (inspected != null) {
        CategorySubcategoryReportScreen(
            categoryKey = inspected.categoryId,
            categoryName = inspected.name,
            categoryIconKey = inspected.iconKey,
            categoryColor = inspected.color,
            statsType = statsType,
            statsPeriod = statsPeriod,
            selectedMonth = selectedMonth,
            accounts = accounts,
            allTransactions = transactions,
            onBack = { inspectCategorySlice = null },
            onPreviousPeriod = onPreviousPeriod,
            onNextPeriod = onNextPeriod,
            onTransactionClick = onTransactionClick
        )
        return
    }

    Column(modifier = Modifier.fillMaxSize()) {
        // Top Header & Controls
        Surface(color = MaterialTheme.colorScheme.surface, tonalElevation = 1.dp) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(onClick = onPreviousPeriod, modifier = Modifier.testTag("stats_prev_button")) {
                            Icon(Icons.AutoMirrored.Rounded.KeyboardArrowLeft, contentDescription = "Previous period")
                        }
                        Text(
                            text = if (statsPeriod == StatsPeriod.MONTHLY) {
                                selectedMonth.displayMonthYear()
                            } else {
                                "Year ${selectedMonth.year}"
                            },
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold
                        )
                        IconButton(onClick = onNextPeriod, modifier = Modifier.testTag("stats_next_button")) {
                            Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, contentDescription = "Next period")
                        }
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        FilterChip(
                            selected = statsPeriod == StatsPeriod.MONTHLY,
                            onClick = { onSelectStatsPeriod(StatsPeriod.MONTHLY) },
                            label = { Text("Monthly") },
                            modifier = Modifier.testTag("stats_period_monthly")
                        )
                        FilterChip(
                            selected = statsPeriod == StatsPeriod.ANNUAL,
                            onClick = { onSelectStatsPeriod(StatsPeriod.ANNUAL) },
                            label = { Text("Annual") },
                            modifier = Modifier.testTag("stats_period_annual")
                        )
                    }
                }

                // Income vs Expense Segmented Toggle
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    listOf(TransactionType.EXPENSE, TransactionType.INCOME).forEach { type ->
                        val isSelected = statsType == type
                        val tint = if (type == TransactionType.INCOME) ledgerColors.income else ledgerColors.expense
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = if (isSelected) tint else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                            border = BorderStroke(1.dp, if (isSelected) tint else ledgerColors.cardBorder),
                            modifier = Modifier
                                .weight(1f)
                                .height(42.dp)
                                .clickable { onSelectStatsType(type) }
                                .testTag("stats_toggle_${type.name.lowercase()}")
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Text(
                                    text = type.label,
                                    style = MaterialTheme.typography.labelLarge,
                                    color = if (isSelected) Color.White else MaterialTheme.colorScheme.onSurface
                                )
                            }
                        }
                    }
                }
            }
        }

        if (slices.isEmpty()) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(32.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                Surface(
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.5f),
                    modifier = Modifier.size(72.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Rounded.PieChart,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(34.dp)
                        )
                    }
                }
                Spacer(modifier = Modifier.height(14.dp))
                Text(
                    text = "No ${statsType.label} Data Yet",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.SemiBold
                )
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = "Add ${statsType.label.lowercase()} entries for this period to view interactive category charts.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center
                )
                Spacer(modifier = Modifier.height(24.dp))
                SponsoredScriptAdCard()
            }
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(start = 14.dp, end = 14.dp, top = 12.dp, bottom = 96.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                // Interactive Donut Chart Card
                item {
                    Card(
                        shape = RoundedCornerShape(20.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        border = BorderStroke(1.dp, ledgerColors.cardBorder)
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(18.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Box(
                                modifier = Modifier.size(220.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                InteractiveDonutChart(
                                    slices = slices,
                                    selectedIndex = selectedSliceIndex,
                                    onSliceSelected = { idx ->
                                        selectedSliceIndex = if (selectedSliceIndex == idx) -1 else idx
                                    },
                                    modifier = Modifier.fillMaxSize()
                                )

                                Column(
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    modifier = Modifier.padding(horizontal = 24.dp)
                                ) {
                                    Text(
                                        text = activeSlice?.name ?: "Total ${statsType.label}",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Spacer(modifier = Modifier.height(2.dp))
                                    Text(
                                        text = CurrencyFormatter.formatInr(activeSlice?.amountPaise ?: totalPaise),
                                        fontFamily = JetBrainsMonoFamily,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 17.sp,
                                        color = activeSlice?.color ?: if (statsType == TransactionType.INCOME) ledgerColors.income else ledgerColors.expense,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    if (activeSlice != null) {
                                        Text(
                                            text = String.format(java.util.Locale.US, "%.1f%%", activeSlice.percent),
                                            fontFamily = JetBrainsMonoFamily,
                                            fontSize = 12.sp,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            }
                            Spacer(modifier = Modifier.height(8.dp))
                            Text(
                                text = "Tap any category row for subcategory report & trend",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }

                // Category Breakdown Rows (clicking opens Subcategory & Trend Drill-Down Report)
                itemsIndexed(slices, key = { _, s -> s.categoryId }) { idx, slice ->
                    val isSelected = idx == selectedSliceIndex
                    val categoryBudgetAlert = remember(budgets, transactions, selectedMonth, statsType, statsPeriod, slice) {
                        if (statsType == TransactionType.EXPENSE && statsPeriod == StatsPeriod.MONTHLY) {
                            BudgetEnforcementEngine.highestCategoryAlertInMonth(
                                categoryId = slice.categoryId,
                                categoryName = slice.name,
                                month = selectedMonth,
                                budgets = budgets,
                                transactions = transactions
                            )
                        } else {
                            null
                        }
                    }
                    val alertColor = categoryBudgetAlert?.let { alert ->
                        if (alert.level == BudgetAlertLevel.WARNING_80) ledgerColors.warning else ledgerColors.expense
                    }
                    Card(
                        shape = RoundedCornerShape(14.dp),
                        colors = CardDefaults.cardColors(
                            containerColor = if (isSelected) slice.color.copy(alpha = 0.08f) else MaterialTheme.colorScheme.surface
                        ),
                        border = BorderStroke(
                            width = if (isSelected || alertColor != null) 1.5.dp else 1.dp,
                            color = when {
                                isSelected -> slice.color
                                alertColor != null -> alertColor.copy(alpha = 0.55f)
                                else -> ledgerColors.cardBorder
                            }
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { inspectCategorySlice = slice }
                            .testTag("stats_category_row_${slice.categoryId}")
                    ) {
                        Column(modifier = Modifier.padding(14.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(36.dp)
                                        .clip(CircleShape)
                                        .background(slice.color.copy(alpha = 0.16f)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = CategoryIcons.resolve(slice.iconKey),
                                        contentDescription = slice.name,
                                        tint = slice.color,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                                Spacer(modifier = Modifier.width(12.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Text(
                                            text = slice.name,
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.SemiBold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.weight(1f, fill = false)
                                        )
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Surface(
                                            shape = RoundedCornerShape(6.dp),
                                            color = slice.color.copy(alpha = 0.14f)
                                        ) {
                                            Text(
                                                text = String.format(java.util.Locale.US, "%.1f%%", slice.percent),
                                                fontFamily = JetBrainsMonoFamily,
                                                fontSize = 11.sp,
                                                fontWeight = FontWeight.Bold,
                                                color = slice.color,
                                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                            )
                                        }
                                    }
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Text(
                                            text = "${slice.txCount} ${if (slice.txCount == 1) "entry" else "entries"}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                        if (categoryBudgetAlert != null && alertColor != null) {
                                            Surface(
                                                shape = RoundedCornerShape(6.dp),
                                                color = alertColor.copy(alpha = 0.14f),
                                                modifier = Modifier.testTag("stats_budget_warning_${slice.categoryId}")
                                            ) {
                                                Row(
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    horizontalArrangement = Arrangement.spacedBy(3.dp),
                                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                                ) {
                                                    Icon(
                                                        imageVector = Icons.Rounded.Warning,
                                                        contentDescription = "Budget threshold warning",
                                                        tint = alertColor,
                                                        modifier = Modifier.size(11.dp)
                                                    )
                                                    Text(
                                                        text = if (categoryBudgetAlert.level == BudgetAlertLevel.WARNING_80) {
                                                            "80%+ Cap (${categoryBudgetAlert.percentUsed}%)"
                                                        } else {
                                                            "${categoryBudgetAlert.percentUsed}% Cap Hit"
                                                        },
                                                        style = MaterialTheme.typography.labelSmall,
                                                        fontWeight = FontWeight.Bold,
                                                        color = alertColor
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                                Text(
                                    text = CurrencyFormatter.formatInr(slice.amountPaise),
                                    fontFamily = JetBrainsMonoFamily,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 14.sp,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Icon(
                                    imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                                    contentDescription = "Open subcategory report",
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                            Spacer(modifier = Modifier.height(8.dp))
                            LinearProgressIndicator(
                                progress = { (slice.percent / 100f).coerceIn(0f, 1f) },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(5.dp)
                                    .clip(RoundedCornerShape(4.dp)),
                                color = slice.color,
                                trackColor = MaterialTheme.colorScheme.surfaceVariant
                            )
                        }
                    }
                }

                // Sponsored Ad Card below category breakdown
                item(key = "stats_sponsored_ad") {
                    SponsoredScriptAdCard(
                        modifier = Modifier.padding(top = 6.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun InteractiveDonutChart(
    slices: List<CategorySlice>,
    selectedIndex: Int,
    onSliceSelected: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    Canvas(
        modifier = modifier.pointerInput(slices) {
            detectTapGestures { tapOffset ->
                val cx = size.width / 2f
                val cy = size.height / 2f
                val dx = tapOffset.x - cx
                val dy = tapOffset.y - cy
                val dist = hypot(dx, dy)
                val outerRadius = minOf(size.width, size.height) / 2f
                if (dist in (outerRadius * 0.42f)..outerRadius) {
                    var angle = Math.toDegrees(atan2(dy.toDouble(), dx.toDouble())).toFloat()
                    // Convert from 0° = 3 o'clock to 0° = 12 o'clock (-90°)
                    angle = (angle + 90f + 360f) % 360f
                    var cumulative = 0f
                    slices.forEachIndexed { idx, slice ->
                        val sweep = (slice.percent / 100f) * 360f
                        if (angle >= cumulative && angle <= cumulative + sweep) {
                            onSliceSelected(idx)
                            return@detectTapGestures
                        }
                        cumulative += sweep
                    }
                }
            }
        }
    ) {
        val baseStroke = size.minDimension * 0.16f
        val selectedStroke = baseStroke * 1.25f
        val inset = selectedStroke / 2f + 4.dp.toPx()
        val arcSize = Size(size.width - inset * 2f, size.height - inset * 2f)
        val topLeft = Offset(inset, inset)

        var startAngle = -90f
        slices.forEachIndexed { idx, slice ->
            val sweep = (slice.percent / 100f) * 360f
            val isSelected = idx == selectedIndex
            val gap = if (slices.size > 1) 1.5f else 0f
            drawArc(
                color = slice.color,
                startAngle = startAngle + gap / 2f,
                sweepAngle = (sweep - gap).coerceAtLeast(1f),
                useCenter = false,
                topLeft = topLeft,
                size = arcSize,
                style = Stroke(
                    width = if (isSelected) selectedStroke else baseStroke,
                    cap = StrokeCap.Butt
                )
            )
            startAngle += sweep
        }
    }
}
