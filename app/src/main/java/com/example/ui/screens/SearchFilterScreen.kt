package com.example.ui.screens

import android.app.DatePickerDialog
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.CalendarToday
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.FilterListOff
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.Account
import com.example.data.model.Category
import com.example.data.model.LedgerTransaction
import com.example.data.model.TransactionType
import com.example.data.util.CurrencyFormatter
import com.example.data.util.LedgerDateUtils
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.LocalLedgerColors
import com.example.viewmodel.SearchFilterState
import java.util.Calendar

@Composable
fun SearchFilterScreen(
    initialFilter: SearchFilterState,
    accounts: List<Account>,
    categories: List<Category>,
    transactions: List<LedgerTransaction>,
    onUpdateFilter: (SearchFilterState) -> Unit,
    onDismiss: () -> Unit,
    onTransactionClick: (LedgerTransaction) -> Unit
) {
    BackHandler { onDismiss() }

    val context = LocalContext.current
    val ledgerColors = LocalLedgerColors.current
    val accountMap = remember(accounts) { accounts.associateBy { it.id } }
    val categoryMap = remember(categories) { categories.associateBy { it.id } }

    var filter by remember { mutableStateOf(initialFilter) }
    var minAmtText by remember {
        mutableStateOf(initialFilter.minAmountPaise?.let { CurrencyFormatter.paiseToInputString(it) }.orEmpty())
    }
    var maxAmtText by remember {
        mutableStateOf(initialFilter.maxAmountPaise?.let { CurrencyFormatter.paiseToInputString(it) }.orEmpty())
    }

    fun applyFilter(next: SearchFilterState) {
        filter = next
        onUpdateFilter(next)
    }

    fun pickDate(currentMillis: Long?, onPicked: (Long) -> Unit) {
        val cal = Calendar.getInstance().apply {
            if (currentMillis != null) timeInMillis = currentMillis
        }
        DatePickerDialog(
            context,
            { _, year, month, day ->
                cal.set(Calendar.YEAR, year)
                cal.set(Calendar.MONTH, month)
                cal.set(Calendar.DAY_OF_MONTH, day)
                onPicked(cal.timeInMillis)
            },
            cal.get(Calendar.YEAR),
            cal.get(Calendar.MONTH),
            cal.get(Calendar.DAY_OF_MONTH)
        ).show()
    }

    val matchingTransactions = remember(transactions, filter) {
        val q = filter.query.trim().lowercase()
        transactions.filter { tx ->
            val matchesQuery = q.isEmpty() ||
                tx.note.lowercase().contains(q) ||
                tx.categoryName.lowercase().contains(q) ||
                (accountMap[tx.accountId]?.name?.lowercase()?.contains(q) == true)
            val matchesType = filter.type == null || tx.transactionType == filter.type
            val matchesCat = filter.categoryId == null || tx.categoryId == filter.categoryId
            val matchesAcc = filter.accountId == null || tx.accountId == filter.accountId || tx.toAccountId == filter.accountId
            val matchesMin = filter.minAmountPaise == null || tx.amountPaise >= filter.minAmountPaise!!
            val matchesMax = filter.maxAmountPaise == null || tx.amountPaise <= filter.maxAmountPaise!!
            val matchesStart = filter.startDateMillis == null || tx.occurredAtMillis >= LedgerDateUtils.startOfDayMillis(filter.startDateMillis!!)
            val matchesEnd = filter.endDateMillis == null || tx.occurredAtMillis <= LedgerDateUtils.endOfDayMillis(filter.endDateMillis!!)
            matchesQuery && matchesType && matchesCat && matchesAcc && matchesMin && matchesMax && matchesStart && matchesEnd
        }
    }

    val matchedIncome = remember(matchingTransactions) {
        matchingTransactions.filter { it.transactionType == TransactionType.INCOME }.sumOf { it.amountPaise }
    }
    val matchedExpense = remember(matchingTransactions) {
        matchingTransactions.filter { it.transactionType == TransactionType.EXPENSE }.sumOf { it.amountPaise }
    }

    Surface(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .navigationBarsPadding(),
        color = MaterialTheme.colorScheme.background
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            Surface(color = MaterialTheme.colorScheme.surface, tonalElevation = 2.dp) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 10.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        IconButton(onClick = onDismiss, modifier = Modifier.testTag("search_back_button")) {
                            Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
                        }
                        OutlinedTextField(
                            value = filter.query,
                            onValueChange = { applyFilter(filter.copy(query = it)) },
                            placeholder = { Text("Search note, category, or account...") },
                            leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                            trailingIcon = {
                                if (filter.query.isNotEmpty()) {
                                    IconButton(onClick = { applyFilter(filter.copy(query = "")) }) {
                                        Icon(Icons.Rounded.Close, contentDescription = "Clear query")
                                    }
                                }
                            },
                            singleLine = true,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("search_query_input")
                        )
                        if (filter.isActive) {
                            IconButton(
                                onClick = {
                                    minAmtText = ""
                                    maxAmtText = ""
                                    applyFilter(SearchFilterState())
                                },
                                modifier = Modifier.testTag("search_reset_filters")
                            ) {
                                Icon(Icons.Rounded.FilterListOff, contentDescription = "Reset all filters", tint = ledgerColors.expense)
                            }
                        }
                    }

                    // Type Filter Chips
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        item {
                            FilterChip(
                                selected = filter.type == null,
                                onClick = { applyFilter(filter.copy(type = null)) },
                                label = { Text("All Types") }
                            )
                        }
                        items(TransactionType.entries) { type ->
                            FilterChip(
                                selected = filter.type == type,
                                onClick = { applyFilter(filter.copy(type = if (filter.type == type) null else type)) },
                                label = { Text(type.label) }
                            )
                        }
                    }

                    // Category Filter Chips
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        item {
                            FilterChip(
                                selected = filter.categoryId == null,
                                onClick = { applyFilter(filter.copy(categoryId = null)) },
                                label = { Text("All Categories") }
                            )
                        }
                        items(categories, key = { it.id }) { cat ->
                            FilterChip(
                                selected = filter.categoryId == cat.id,
                                onClick = {
                                    applyFilter(filter.copy(categoryId = if (filter.categoryId == cat.id) null else cat.id))
                                },
                                label = { Text(cat.name) }
                            )
                        }
                    }

                    // Amount Range + Date Range Row
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedTextField(
                            value = minAmtText,
                            onValueChange = { raw ->
                                minAmtText = raw
                                val p = raw.trim().toDoubleOrNull()?.let { CurrencyFormatter.rupeesToPaise(it) }
                                applyFilter(filter.copy(minAmountPaise = p))
                            },
                            label = { Text("Min ${CurrencyFormatter.symbol}") },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = maxAmtText,
                            onValueChange = { raw ->
                                maxAmtText = raw
                                val p = raw.trim().toDoubleOrNull()?.let { CurrencyFormatter.rupeesToPaise(it) }
                                applyFilter(filter.copy(maxAmountPaise = p))
                            },
                            label = { Text("Max ${CurrencyFormatter.symbol}") },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            modifier = Modifier.weight(1f)
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerLow,
                            border = BorderStroke(1.dp, ledgerColors.cardBorder),
                            modifier = Modifier
                                .weight(1f)
                                .clickable {
                                    pickDate(filter.startDateMillis) { ms ->
                                        applyFilter(filter.copy(startDateMillis = ms))
                                    }
                                }
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(Icons.Rounded.CalendarToday, contentDescription = null, modifier = Modifier.size(15.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = filter.startDateMillis?.let { "From: ${LedgerDateUtils.formatDateOnly(it)}" } ?: "From Date",
                                    style = MaterialTheme.typography.labelMedium
                                )
                            }
                        }

                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerLow,
                            border = BorderStroke(1.dp, ledgerColors.cardBorder),
                            modifier = Modifier
                                .weight(1f)
                                .clickable {
                                    pickDate(filter.endDateMillis) { ms ->
                                        applyFilter(filter.copy(endDateMillis = ms))
                                    }
                                }
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(Icons.Rounded.CalendarToday, contentDescription = null, modifier = Modifier.size(15.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = filter.endDateMillis?.let { "To: ${LedgerDateUtils.formatDateOnly(it)}" } ?: "To Date",
                                    style = MaterialTheme.typography.labelMedium
                                )
                            }
                        }
                    }

                    // Match Summary Strip
                    HorizontalDivider(color = ledgerColors.cardBorder)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "${matchingTransactions.size} results",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            Text(
                                text = "+${CurrencyFormatter.formatInr(matchedIncome)}",
                                fontFamily = JetBrainsMonoFamily,
                                fontSize = 12.sp,
                                color = ledgerColors.income
                            )
                            Text(
                                text = "-${CurrencyFormatter.formatInr(matchedExpense)}",
                                fontFamily = JetBrainsMonoFamily,
                                fontSize = 12.sp,
                                color = ledgerColors.expense
                            )
                        }
                    }
                }
            }

            if (matchingTransactions.isEmpty()) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(32.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    Text("No matching transactions", style = MaterialTheme.typography.titleMedium)
                    Spacer(modifier = Modifier.height(6.dp))
                    TextButton(onClick = {
                        minAmtText = ""
                        maxAmtText = ""
                        applyFilter(SearchFilterState())
                    }) {
                        Text("Clear filters")
                    }
                }
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(matchingTransactions, key = { it.id }) { tx ->
                        Card(
                            shape = RoundedCornerShape(14.dp),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                            border = BorderStroke(1.dp, ledgerColors.cardBorder)
                        ) {
                            Column {
                                Text(
                                    text = LedgerDateUtils.formatDateOnly(tx.occurredAtMillis),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(start = 14.dp, top = 8.dp)
                                )
                                TransactionRowItem(
                                    tx = tx,
                                    accountMap = accountMap,
                                    categoryMap = categoryMap,
                                    onClick = { onTransactionClick(tx) }
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
