package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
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
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.Account
import com.example.data.model.CategoryIcons
import com.example.data.model.LedgerTransaction
import com.example.data.model.TransactionType
import com.example.data.util.CurrencyFormatter
import com.example.data.util.LedgerDateUtils
import com.example.data.util.YearMonthKey
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.LocalLedgerColors
import com.example.viewmodel.StatsPeriod
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.ceil
import kotlin.math.pow

private data class SubcategoryRowStat(
    val name: String,
    val amountPaise: Long,
    val percent: Int
)

private data class TrendMonthPoint(
    val monthKey: YearMonthKey,
    val label: String,
    val amountPaise: Long
)

internal fun extractSubcategoryName(tx: LedgerTransaction): String {
    val idx = tx.categoryName.indexOf(" / ")
    return if (idx > 0 && idx + 3 < tx.categoryName.length) {
        tx.categoryName.substring(idx + 3).trim()
    } else {
        "General"
    }
}

@Composable
internal fun CategorySubcategoryReportScreen(
    categoryKey: String,
    categoryName: String,
    categoryIconKey: String,
    categoryColor: Color,
    statsType: TransactionType,
    statsPeriod: StatsPeriod,
    selectedMonth: YearMonthKey,
    accounts: List<Account>,
    allTransactions: List<LedgerTransaction>,
    onBack: () -> Unit,
    onPreviousPeriod: () -> Unit,
    onNextPeriod: () -> Unit,
    onTransactionClick: (LedgerTransaction) -> Unit
) {
    BackHandler { onBack() }

    val ledgerColors = LocalLedgerColors.current
    val coralAccent = Color(0xFFF45B4E)
    val themeAccent = if (statsType == TransactionType.INCOME) ledgerColors.income else coralAccent
    val accountMap = remember(accounts) { accounts.associateBy { it.id } }

    // All transactions for this parent category & type across all months (needed for 8-month trend)
    val categoryAllHistory = remember(allTransactions, categoryKey, categoryName, statsType) {
        allTransactions.filter { tx ->
            if (tx.transactionType != statsType) return@filter false
            val txKey = tx.categoryId.ifBlank { tx.categoryName.substringBefore(" / ").ifBlank { "Uncategorized" } }
            txKey == categoryKey || tx.categoryName.substringBefore(" / ").equals(categoryName, ignoreCase = true)
        }
    }

    // Transactions in the currently selected Month or Year
    val periodTransactions = remember(categoryAllHistory, selectedMonth, statsPeriod) {
        categoryAllHistory.filter { tx ->
            when (statsPeriod) {
                StatsPeriod.MONTHLY -> YearMonthKey.fromMillis(tx.occurredAtMillis) == selectedMonth
                StatsPeriod.ANNUAL -> LedgerDateUtils.yearOf(tx.occurredAtMillis) == selectedMonth.year
            }
        }.sortedByDescending { it.occurredAtMillis }
    }

    val totalPeriodPaise = remember(periodTransactions) {
        periodTransactions.sumOf { it.amountPaise }
    }

    // Subcategory breakdown rows
    val subcategoryStats = remember(periodTransactions, totalPeriodPaise) {
        if (periodTransactions.isEmpty()) emptyList()
        else {
            periodTransactions
                .groupBy { extractSubcategoryName(it) }
                .entries
                .map { (subName, list) ->
                    val sum = list.sumOf { it.amountPaise }
                    val pct = if (totalPeriodPaise > 0L) ((sum * 100.0) / totalPeriodPaise.toDouble()).toInt() else 0
                    SubcategoryRowStat(subName, sum, pct)
                }
                .sortedByDescending { it.amountPaise }
        }
    }

    // null = "All" selected; otherwise specific subcategory name
    var selectedSubcategory by remember(categoryKey, selectedMonth, statsPeriod) {
        mutableStateOf<String?>(null)
    }

    val displayedTotalPaise = remember(selectedSubcategory, totalPeriodPaise, subcategoryStats) {
        if (selectedSubcategory == null) totalPeriodPaise
        else subcategoryStats.firstOrNull { it.name == selectedSubcategory }?.amountPaise ?: 0L
    }

    // Filter transactions for list and 8-month trend based on selected subcategory
    val filteredHistoryForTrend = remember(categoryAllHistory, selectedSubcategory) {
        if (selectedSubcategory == null) categoryAllHistory
        else categoryAllHistory.filter { extractSubcategoryName(it) == selectedSubcategory }
    }

    val displayedTransactions = remember(periodTransactions, selectedSubcategory) {
        if (selectedSubcategory == null) periodTransactions
        else periodTransactions.filter { extractSubcategoryName(it) == selectedSubcategory }
    }

    // Build 8-month rolling trend ending on selectedMonth (matching screenshot: May..Dec)
    val trendPoints = remember(filteredHistoryForTrend, selectedMonth) {
        val months = mutableListOf<YearMonthKey>()
        var cursor = selectedMonth
        repeat(8) {
            months.add(0, cursor)
            cursor = cursor.previous()
        }
        val monthShortLabels = arrayOf("Jan", "Feb", "Mar", "Apr", "May", "Jun", "Jul", "Aug", "Sept", "Oct", "Nov", "Dec")
        months.map { ym ->
            val sum = filteredHistoryForTrend
                .filter { YearMonthKey.fromMillis(it.occurredAtMillis) == ym }
                .sumOf { it.amountPaise }
            TrendMonthPoint(
                monthKey = ym,
                label = monthShortLabels[(ym.month - 1).coerceIn(0, 11)],
                amountPaise = sum
            )
        }
    }

    val groupedByDay = remember(displayedTransactions) {
        displayedTransactions
            .groupBy { LedgerDateUtils.dayKey(it.occurredAtMillis) }
            .entries
            .sortedByDescending { it.key }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.surface)
    ) {
        // Top App Bar (matches Screenshot: <- [Icon] Apparel    < Dec 2026 >)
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
                    modifier = Modifier.testTag("stats_sub_back")
                ) {
                    Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back to stats")
                }
                Box(
                    modifier = Modifier
                        .size(28.dp)
                        .clip(CircleShape)
                        .background(categoryColor.copy(alpha = 0.16f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = CategoryIcons.resolve(categoryIconKey),
                        contentDescription = null,
                        tint = categoryColor,
                        modifier = Modifier.size(16.dp)
                    )
                }
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = categoryName,
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(
                    onClick = onPreviousPeriod,
                    modifier = Modifier
                        .size(36.dp)
                        .testTag("stats_sub_prev")
                ) {
                    Icon(Icons.AutoMirrored.Rounded.KeyboardArrowLeft, contentDescription = "Previous period")
                }
                Text(
                    text = if (statsPeriod == StatsPeriod.MONTHLY) selectedMonth.displayMonthYear() else "${selectedMonth.year}",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Medium
                )
                IconButton(
                    onClick = onNextPeriod,
                    modifier = Modifier
                        .size(36.dp)
                        .testTag("stats_sub_next")
                ) {
                    Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, contentDescription = "Next period")
                }
            }
        }
        HorizontalDivider(thickness = 0.5.dp, color = ledgerColors.cardBorder)

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(bottom = 96.dp)
        ) {
            // 1. Total Balance Header (exact screenshot style)
            item(key = "total_balance_header") {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 18.dp, vertical = 14.dp)
                ) {
                    Text(
                        text = "Total Balance",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = CurrencyFormatter.formatInr(displayedTotalPaise, showDecimalsIfWhole = true),
                        fontFamily = JetBrainsMonoFamily,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 24.sp,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.testTag("stats_sub_total_balance")
                    )
                }
            }

            // 2. Subcategory Breakdown Table ("All" + each subcategory)
            item(key = "sub_row_all") {
                val isAllSelected = selectedSubcategory == null
                SubcategoryBreakdownRow(
                    label = "All",
                    percentText = if (totalPeriodPaise > 0L) "100%" else "0%",
                    amountText = CurrencyFormatter.formatInr(totalPeriodPaise, showDecimalsIfWhole = true),
                    isSelected = isAllSelected,
                    highlightTint = themeAccent,
                    testTag = "stats_sub_row_all",
                    onClick = { selectedSubcategory = null }
                )
                HorizontalDivider(thickness = 0.5.dp, color = ledgerColors.cardBorder)
            }

            subcategoryStats.forEach { stat ->
                item(key = "sub_row_${stat.name}") {
                    val isSelected = selectedSubcategory == stat.name
                    SubcategoryBreakdownRow(
                        label = stat.name,
                        percentText = "${stat.percent}%",
                        amountText = CurrencyFormatter.formatInr(stat.amountPaise, showDecimalsIfWhole = true),
                        isSelected = isSelected,
                        highlightTint = themeAccent,
                        testTag = "stats_sub_row_${stat.name}",
                        onClick = {
                            selectedSubcategory = if (isSelected) null else stat.name
                        }
                    )
                    HorizontalDivider(thickness = 0.5.dp, color = ledgerColors.cardBorder)
                }
            }

            // 3. 8-Month Trend Line Chart (matching screenshot: May..Dec with Y-axis gridlines & dots)
            item(key = "trend_line_chart") {
                Spacer(modifier = Modifier.height(8.dp))
                MonthlyTrendLineChart(
                    points = trendPoints,
                    lineColor = themeAccent,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 6.dp)
                )
                Spacer(modifier = Modifier.height(6.dp))
                HorizontalDivider(thickness = 0.5.dp, color = ledgerColors.cardBorder)
            }

            // 4. Date-Grouped Transaction List (exact screenshot rows)
            if (groupedByDay.isEmpty()) {
                item(key = "empty_sub_tx") {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 36.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "No transactions in this period.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            } else {
                groupedByDay.forEach { (dayKey, dayList) ->
                    val sampleMillis = dayList.first().occurredAtMillis
                    val dayNum = SimpleDateFormat("dd", Locale.ENGLISH).format(Date(sampleMillis))
                    val dayOfWeek = SimpleDateFormat("EEE", Locale.ENGLISH).format(Date(sampleMillis))
                    val monthYearDot = SimpleDateFormat("MM.yyyy", Locale.ENGLISH).format(Date(sampleMillis))

                    val dayIncome = dayList
                        .filter { it.transactionType == TransactionType.INCOME }
                        .sumOf { it.amountPaise }
                    val dayExpense = dayList
                        .filter { it.transactionType == TransactionType.EXPENSE }
                        .sumOf { it.amountPaise }

                    item(key = "day_hdr_$dayKey") {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(MaterialTheme.colorScheme.surface)
                                .padding(horizontal = 14.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text(
                                    text = dayNum,
                                    fontFamily = JetBrainsMonoFamily,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 18.sp,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Surface(
                                    shape = RoundedCornerShape(4.dp),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.72f)
                                ) {
                                    Text(
                                        text = dayOfWeek,
                                        color = MaterialTheme.colorScheme.surface,
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Medium,
                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                    )
                                }
                                Text(
                                    text = monthYearDot,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }

                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(18.dp)
                            ) {
                                Text(
                                    text = CurrencyFormatter.formatInr(dayIncome, showDecimalsIfWhole = true),
                                    fontFamily = JetBrainsMonoFamily,
                                    fontSize = 13.sp,
                                    color = ledgerColors.income
                                )
                                Text(
                                    text = CurrencyFormatter.formatInr(dayExpense, showDecimalsIfWhole = true),
                                    fontFamily = JetBrainsMonoFamily,
                                    fontSize = 13.sp,
                                    color = coralAccent
                                )
                            }
                        }
                        HorizontalDivider(thickness = 0.5.dp, color = ledgerColors.cardBorder)
                    }

                    dayList.forEach { tx ->
                        item(key = "sub_tx_${tx.id}") {
                            val subName = extractSubcategoryName(tx)
                            val accName = accountMap[tx.accountId]?.name ?: "Account"
                            val amountColor = if (tx.transactionType == TransactionType.INCOME) ledgerColors.income else coralAccent

                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { onTransactionClick(tx) }
                                    .padding(horizontal = 14.dp, vertical = 12.dp)
                                    .testTag("stats_sub_tx_${tx.id}"),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                // Left: Icon + Category + Subcategory
                                Column(modifier = Modifier.weight(0.36f)) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Icon(
                                            imageVector = CategoryIcons.resolve(categoryIconKey),
                                            contentDescription = null,
                                            tint = categoryColor,
                                            modifier = Modifier.size(16.dp)
                                        )
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text(
                                            text = categoryName,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    if (subName != "General") {
                                        Text(
                                            text = subName,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.85f),
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.padding(top = 2.dp)
                                        )
                                    }
                                }

                                // Center: Account & Note
                                Column(
                                    modifier = Modifier
                                        .weight(0.34f)
                                        .padding(horizontal = 6.dp)
                                ) {
                                    Text(
                                        text = if (tx.note.isNotBlank()) tx.note else accName,
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    if (tx.note.isNotBlank()) {
                                        Text(
                                            text = accName,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }

                                // Right: Amount
                                Text(
                                    text = CurrencyFormatter.formatInr(tx.amountPaise, showDecimalsIfWhole = true),
                                    fontFamily = JetBrainsMonoFamily,
                                    fontWeight = FontWeight.Medium,
                                    fontSize = 14.sp,
                                    color = amountColor,
                                    textAlign = TextAlign.End,
                                    modifier = Modifier.weight(0.30f)
                                )
                            }
                            HorizontalDivider(thickness = 0.5.dp, color = ledgerColors.cardBorder)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SubcategoryBreakdownRow(
    label: String,
    percentText: String,
    amountText: String,
    isSelected: Boolean,
    highlightTint: Color,
    testTag: String,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(if (isSelected) highlightTint.copy(alpha = 0.09f) else MaterialTheme.colorScheme.surface)
            .clickable(onClick = onClick)
            .padding(horizontal = 18.dp, vertical = 14.dp)
            .testTag(testTag),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(0.42f)
        )
        Text(
            text = percentText,
            fontFamily = JetBrainsMonoFamily,
            fontSize = 13.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
            modifier = Modifier.weight(0.24f)
        )
        Text(
            text = amountText,
            fontFamily = JetBrainsMonoFamily,
            fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal,
            fontSize = 14.sp,
            color = MaterialTheme.colorScheme.onSurface,
            textAlign = TextAlign.End,
            modifier = Modifier.weight(0.34f)
        )
    }
}

@Composable
private fun MonthlyTrendLineChart(
    points: List<TrendMonthPoint>,
    lineColor: Color,
    modifier: Modifier = Modifier
) {
    val gridColor = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.65f)
    val labelColor = MaterialTheme.colorScheme.onSurfaceVariant

    val maxRupees = remember(points) {
        val rawMax = (points.maxOfOrNull { it.amountPaise } ?: 0L) / 100.0
        niceChartCeiling(rawMax)
    }

    val ySteps = remember(maxRupees) {
        listOf(
            maxRupees,
            maxRupees * 2.0 / 3.0,
            maxRupees * 1.0 / 3.0,
            0.0
        )
    }

    Column(modifier = modifier) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(175.dp)
        ) {
            // Y-axis numeric labels (top to bottom: e.g. 1500, 1000, 500, 0)
            Column(
                modifier = Modifier
                    .width(44.dp)
                    .fillMaxHeight()
                    .padding(end = 6.dp),
                verticalArrangement = Arrangement.SpaceBetween,
                horizontalAlignment = Alignment.End
            ) {
                ySteps.forEach { value ->
                    Text(
                        text = formatAxisValue(value),
                        fontFamily = JetBrainsMonoFamily,
                        fontSize = 11.sp,
                        color = labelColor,
                        maxLines = 1
                    )
                }
            }

            // Line + Dots Canvas
            Canvas(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .padding(vertical = 6.dp)
            ) {
                val w = size.width
                val h = size.height
                val leftBorderX = 0f

                // Draw 4 horizontal gridlines (top, 1/3, 2/3, baseline) + left Y-axis spine
                for (i in 0..3) {
                    val y = h * (i / 3f)
                    drawLine(
                        color = gridColor,
                        start = Offset(leftBorderX, y),
                        end = Offset(w, y),
                        strokeWidth = 1.dp.toPx()
                    )
                }
                drawLine(
                    color = gridColor,
                    start = Offset(leftBorderX, 0f),
                    end = Offset(leftBorderX, h),
                    strokeWidth = 1.dp.toPx()
                )

                if (points.isNotEmpty()) {
                    val slotWidth = w / points.size.toFloat()
                    val coords = points.mapIndexed { idx, pt ->
                        val x = slotWidth * idx + slotWidth / 2f
                        val ratio = ((pt.amountPaise / 100.0) / maxRupees).toFloat().coerceIn(0f, 1f)
                        val y = h - (ratio * h)
                        Offset(x, y)
                    }

                    // Connecting segments
                    for (i in 0 until coords.lastIndex) {
                        drawLine(
                            color = lineColor,
                            start = coords[i],
                            end = coords[i + 1],
                            strokeWidth = 2.5.dp.toPx(),
                            cap = StrokeCap.Round
                        )
                    }

                    // Filled point dots
                    val dotRadius = 4.5.dp.toPx()
                    coords.forEach { pt ->
                        drawCircle(
                            color = lineColor,
                            radius = dotRadius,
                            center = pt
                        )
                    }
                }
            }
        }

        // X-axis Month labels aligned under each dot
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 44.dp, top = 4.dp)
        ) {
            points.forEach { pt ->
                Text(
                    text = pt.label,
                    style = MaterialTheme.typography.labelSmall,
                    color = labelColor,
                    textAlign = TextAlign.Center,
                    maxLines = 1,
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }
}

private fun niceChartCeiling(rawMax: Double): Double {
    if (rawMax <= 0.0) return 1500.0
    val target = rawMax * 1.35
    val magnitude = 10.0.pow(kotlin.math.floor(kotlin.math.log10(target)))
    val normalized = target / magnitude
    val niceNorm = when {
        normalized <= 1.5 -> 1.5
        normalized <= 3.0 -> 3.0
        normalized <= 6.0 -> 6.0
        else -> 9.0
    }
    val ceiling = niceNorm * magnitude
    return ceil(ceiling / 3.0) * 3.0
}

private fun formatAxisValue(value: Double): String {
    val longVal = kotlin.math.round(value).toLong()
    return when {
        longVal >= 100_000L -> "${longVal / 100_000L}L"
        longVal >= 10_000L -> "${longVal / 1000L}k"
        else -> longVal.toString()
    }
}
