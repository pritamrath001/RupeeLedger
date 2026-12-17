package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowDropDown
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DateRange
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.PictureAsPdf
import androidx.compose.material.icons.rounded.Print
import androidx.compose.material3.Button
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.data.model.Account
import com.example.data.model.Category
import com.example.data.model.LedgerTransaction
import com.example.data.util.AccountStatementPdfManager
import com.example.data.util.AccountStatementReportData
import com.example.data.util.CurrencyFormatter
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.LocalLedgerColors
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.TimeZone

private enum class StatementPreset(val label: String) {
    THIS_MONTH("This Month"),
    LAST_MONTH("Last Month"),
    LAST_3_MONTHS("3 Months"),
    THIS_YEAR("This Year"),
    ALL_TIME("All Time"),
    CUSTOM("Custom")
}

private fun startOfLocalDay(millis: Long): Long = Calendar.getInstance().apply {
    timeInMillis = millis
    set(Calendar.HOUR_OF_DAY, 0)
    set(Calendar.MINUTE, 0)
    set(Calendar.SECOND, 0)
    set(Calendar.MILLISECOND, 0)
}.timeInMillis

private fun endOfLocalDay(millis: Long): Long = Calendar.getInstance().apply {
    timeInMillis = millis
    set(Calendar.HOUR_OF_DAY, 23)
    set(Calendar.MINUTE, 59)
    set(Calendar.SECOND, 59)
    set(Calendar.MILLISECOND, 999)
}.timeInMillis

private fun utcPickerMillisToLocalDay(utcMillis: Long, endOfDay: Boolean): Long {
    val utcCal = Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply { timeInMillis = utcMillis }
    return Calendar.getInstance().apply {
        set(Calendar.YEAR, utcCal.get(Calendar.YEAR))
        set(Calendar.MONTH, utcCal.get(Calendar.MONTH))
        set(Calendar.DAY_OF_MONTH, utcCal.get(Calendar.DAY_OF_MONTH))
        if (endOfDay) {
            set(Calendar.HOUR_OF_DAY, 23)
            set(Calendar.MINUTE, 59)
            set(Calendar.SECOND, 59)
            set(Calendar.MILLISECOND, 999)
        } else {
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
    }.timeInMillis
}

private fun localDayToUtcPickerMillis(localMillis: Long): Long {
    val localCal = Calendar.getInstance().apply { timeInMillis = localMillis }
    return Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply {
        set(Calendar.YEAR, localCal.get(Calendar.YEAR))
        set(Calendar.MONTH, localCal.get(Calendar.MONTH))
        set(Calendar.DAY_OF_MONTH, localCal.get(Calendar.DAY_OF_MONTH))
        set(Calendar.HOUR_OF_DAY, 0)
        set(Calendar.MINUTE, 0)
        set(Calendar.SECOND, 0)
        set(Calendar.MILLISECOND, 0)
    }.timeInMillis
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AccountStatementExportDialog(
    accounts: List<Account>,
    initialAccount: Account,
    initialFromMillis: Long,
    initialToMillis: Long,
    allTransactions: List<LedgerTransaction>,
    categories: List<Category>,
    onDismiss: () -> Unit,
    onDownloadPdf: (AccountStatementReportData) -> Unit,
    onPrintStatement: (AccountStatementReportData) -> Unit
) {
    val ledgerColors = LocalLedgerColors.current
    val accountMap = remember(accounts) { accounts.associateBy { it.id } }
    val categoryMap = remember(categories) { categories.associateBy { it.id } }

    var selectedAccount by remember(initialAccount.id) { mutableStateOf(initialAccount) }
    var showAccountMenu by remember { mutableStateOf(false) }

    var fromMillis by remember { mutableLongStateOf(startOfLocalDay(initialFromMillis)) }
    var toMillis by remember { mutableLongStateOf(endOfLocalDay(initialToMillis)) }
    var activePreset by remember { mutableStateOf(StatementPreset.THIS_MONTH) }

    var pickingFromDate by remember { mutableStateOf(false) }
    var pickingToDate by remember { mutableStateOf(false) }

    val accountTransactions = remember(allTransactions, selectedAccount.id) {
        allTransactions.filter {
            it.accountId == selectedAccount.id || it.toAccountId == selectedAccount.id
        }
    }

    val reportData = remember(selectedAccount, fromMillis, toMillis, accountTransactions, accountMap, categoryMap) {
        AccountStatementReportData(
            account = selectedAccount,
            fromDateMillis = fromMillis,
            toDateMillis = toMillis,
            allAccountTransactions = accountTransactions,
            accountMap = accountMap,
            categoryMap = categoryMap
        )
    }

    val preview = remember(reportData) {
        AccountStatementPdfManager.computeStatement(reportData)
    }

    val dateFormatter = remember { SimpleDateFormat("dd MMM yyyy", Locale.ENGLISH) }

    fun applyPreset(preset: StatementPreset) {
        activePreset = preset
        val now = Calendar.getInstance()
        when (preset) {
            StatementPreset.THIS_MONTH -> {
                val start = (now.clone() as Calendar).apply { set(Calendar.DAY_OF_MONTH, 1) }
                val end = (now.clone() as Calendar).apply { set(Calendar.DAY_OF_MONTH, getActualMaximum(Calendar.DAY_OF_MONTH)) }
                fromMillis = startOfLocalDay(start.timeInMillis)
                toMillis = endOfLocalDay(end.timeInMillis)
            }
            StatementPreset.LAST_MONTH -> {
                val start = (now.clone() as Calendar).apply {
                    add(Calendar.MONTH, -1)
                    set(Calendar.DAY_OF_MONTH, 1)
                }
                val end = (start.clone() as Calendar).apply {
                    set(Calendar.DAY_OF_MONTH, getActualMaximum(Calendar.DAY_OF_MONTH))
                }
                fromMillis = startOfLocalDay(start.timeInMillis)
                toMillis = endOfLocalDay(end.timeInMillis)
            }
            StatementPreset.LAST_3_MONTHS -> {
                val start = (now.clone() as Calendar).apply {
                    add(Calendar.MONTH, -2)
                    set(Calendar.DAY_OF_MONTH, 1)
                }
                fromMillis = startOfLocalDay(start.timeInMillis)
                toMillis = endOfLocalDay(now.timeInMillis)
            }
            StatementPreset.THIS_YEAR -> {
                val start = (now.clone() as Calendar).apply {
                    set(Calendar.MONTH, Calendar.JANUARY)
                    set(Calendar.DAY_OF_MONTH, 1)
                }
                val end = (now.clone() as Calendar).apply {
                    set(Calendar.MONTH, Calendar.DECEMBER)
                    set(Calendar.DAY_OF_MONTH, 31)
                }
                fromMillis = startOfLocalDay(start.timeInMillis)
                toMillis = endOfLocalDay(end.timeInMillis)
            }
            StatementPreset.ALL_TIME -> {
                val oldest = accountTransactions.minOfOrNull { it.occurredAtMillis } ?: now.timeInMillis
                val newest = maxOf(accountTransactions.maxOfOrNull { it.occurredAtMillis } ?: now.timeInMillis, now.timeInMillis)
                fromMillis = startOfLocalDay(oldest)
                toMillis = endOfLocalDay(newest)
            }
            StatementPreset.CUSTOM -> Unit
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            shape = RoundedCornerShape(24.dp),
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 6.dp,
            border = BorderStroke(1.dp, ledgerColors.cardBorder),
            modifier = Modifier
                .fillMaxWidth(0.94f)
                .widthIn(max = 520.dp)
                .padding(vertical = 16.dp)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                // Header
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            modifier = Modifier
                                .size(40.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(MaterialTheme.colorScheme.primaryContainer),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.PictureAsPdf,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                        }
                        Spacer(modifier = Modifier.width(12.dp))
                        Column {
                            Text(
                                text = "Account Statement",
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "Download PDF or Print for any date range",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Rounded.Close, contentDescription = "Close")
                    }
                }

                HorizontalDivider(color = ledgerColors.cardBorder)

                // Account Picker Dropdown
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = "Select Account",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        fontWeight = FontWeight.SemiBold
                    )
                    Box(modifier = Modifier.fillMaxWidth()) {
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerLow,
                            border = BorderStroke(1.dp, ledgerColors.cardBorder),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { showAccountMenu = true }
                                .testTag("statement_account_selector")
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 14.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(10.dp)
                                            .clip(CircleShape)
                                            .background(Color(selectedAccount.colorHex))
                                    )
                                    Spacer(modifier = Modifier.width(10.dp))
                                    Column {
                                        Text(
                                            text = selectedAccount.name,
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.Bold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = "${selectedAccount.accountGroup.label} • Bal: ${CurrencyFormatter.formatInr(selectedAccount.balancePaise, showDecimalsIfWhole = true)}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                                Icon(Icons.Rounded.ArrowDropDown, contentDescription = "Switch account")
                            }
                        }

                        DropdownMenu(
                            expanded = showAccountMenu,
                            onDismissRequest = { showAccountMenu = false }
                        ) {
                            accounts.forEach { acc ->
                                DropdownMenuItem(
                                    text = {
                                        Column {
                                            Text(acc.name, fontWeight = FontWeight.SemiBold)
                                            Text(
                                                "${acc.accountGroup.label} • ${CurrencyFormatter.formatInr(acc.balancePaise, showDecimalsIfWhole = true)}",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                    },
                                    onClick = {
                                        selectedAccount = acc
                                        showAccountMenu = false
                                    }
                                )
                            }
                        }
                    }
                }

                // Quick Date Presets
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = "Quick Period",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        fontWeight = FontWeight.SemiBold
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        listOf(
                            StatementPreset.THIS_MONTH,
                            StatementPreset.LAST_MONTH,
                            StatementPreset.LAST_3_MONTHS,
                            StatementPreset.THIS_YEAR,
                            StatementPreset.ALL_TIME
                        ).forEach { preset ->
                            FilterChip(
                                selected = activePreset == preset,
                                onClick = { applyPreset(preset) },
                                label = { Text(preset.label) }
                            )
                        }
                    }
                }

                // From Date -> To Date Pickers
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    DatePickFieldCard(
                        label = "From Date",
                        value = dateFormatter.format(Date(fromMillis)),
                        testTag = "statement_from_date_btn",
                        onClick = { pickingFromDate = true },
                        modifier = Modifier.weight(1f)
                    )
                    DatePickFieldCard(
                        label = "To Date",
                        value = dateFormatter.format(Date(toMillis)),
                        testTag = "statement_to_date_btn",
                        onClick = { pickingToDate = true },
                        modifier = Modifier.weight(1f)
                    )
                }

                // Live Preview Summary Card
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    border = BorderStroke(1.dp, ledgerColors.cardBorder),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Statement Preview",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "${preview.rows.size} entries",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.primary,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            PreviewMetric(
                                label = "Deposit",
                                amount = CurrencyFormatter.formatInr(preview.totalDepositPaise, showDecimalsIfWhole = true),
                                color = ledgerColors.income
                            )
                            PreviewMetric(
                                label = "Withdrawal",
                                amount = CurrencyFormatter.formatInr(preview.totalWithdrawalPaise, showDecimalsIfWhole = true),
                                color = ledgerColors.expense
                            )
                            PreviewMetric(
                                label = "Closing Bal.",
                                amount = CurrencyFormatter.formatInr(preview.closingBalancePaise, showDecimalsIfWhole = true),
                                color = if (preview.closingBalancePaise < 0L) ledgerColors.expense else ledgerColors.positive
                            )
                        }
                    }
                }

                // Download PDF & Print Action Buttons
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Button(
                        onClick = { onDownloadPdf(reportData) },
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .weight(1f)
                            .height(50.dp)
                            .testTag("statement_download_pdf_btn")
                    ) {
                        Icon(Icons.Rounded.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Download PDF", fontWeight = FontWeight.SemiBold)
                    }
                    FilledTonalButton(
                        onClick = { onPrintStatement(reportData) },
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .weight(1f)
                            .height(50.dp)
                            .testTag("statement_print_btn")
                    ) {
                        Icon(Icons.Rounded.Print, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Print", fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        }
    }

    if (pickingFromDate) {
        val state = rememberDatePickerState(initialSelectedDateMillis = localDayToUtcPickerMillis(fromMillis))
        DatePickerDialog(
            onDismissRequest = { pickingFromDate = false },
            confirmButton = {
                TextButton(
                    onClick = {
                        state.selectedDateMillis?.let { pickedUtc ->
                            val newFrom = utcPickerMillisToLocalDay(pickedUtc, endOfDay = false)
                            fromMillis = newFrom
                            if (toMillis < newFrom) {
                                toMillis = endOfLocalDay(newFrom)
                            }
                            activePreset = StatementPreset.CUSTOM
                        }
                        pickingFromDate = false
                    }
                ) { Text("OK") }
            },
            dismissButton = {
                TextButton(onClick = { pickingFromDate = false }) { Text("Cancel") }
            }
        ) {
            DatePicker(state = state)
        }
    }

    if (pickingToDate) {
        val state = rememberDatePickerState(initialSelectedDateMillis = localDayToUtcPickerMillis(toMillis))
        DatePickerDialog(
            onDismissRequest = { pickingToDate = false },
            confirmButton = {
                TextButton(
                    onClick = {
                        state.selectedDateMillis?.let { pickedUtc ->
                            val newTo = utcPickerMillisToLocalDay(pickedUtc, endOfDay = true)
                            toMillis = newTo
                            if (fromMillis > newTo) {
                                fromMillis = startOfLocalDay(newTo)
                            }
                            activePreset = StatementPreset.CUSTOM
                        }
                        pickingToDate = false
                    }
                ) { Text("OK") }
            },
            dismissButton = {
                TextButton(onClick = { pickingToDate = false }) { Text("Cancel") }
            }
        ) {
            DatePicker(state = state)
        }
    }
}

@Composable
private fun DatePickFieldCard(
    label: String,
    value: String,
    testTag: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val ledgerColors = LocalLedgerColors.current
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, ledgerColors.cardBorder),
        modifier = modifier
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
            .testTag(testTag)
    ) {
        Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.DateRange,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(14.dp)
                )
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = value,
                style = MaterialTheme.typography.titleSmall,
                fontFamily = JetBrainsMonoFamily,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun PreviewMetric(
    label: String,
    amount: String,
    color: Color
) {
    Column {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Text(
            text = amount,
            fontFamily = JetBrainsMonoFamily,
            fontWeight = FontWeight.Bold,
            fontSize = 12.sp,
            color = color
        )
    }
}
