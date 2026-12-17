package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.Account
import com.example.data.model.Category
import com.example.data.model.CategoryType
import com.example.data.model.RecurringTemplate
import com.example.data.model.RepeatFrequency
import com.example.data.model.TransactionType
import com.example.data.util.CurrencyFormatter
import com.example.data.util.LedgerDateUtils
import com.example.ui.components.SponsoredScriptAdCard
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.LocalLedgerColors
import java.util.Locale

private data class RecurringPreset(
    val title: String,
    val type: TransactionType,
    val frequency: RepeatFrequency,
    val categoryHint: String
)

private val QUICK_RECURRING_PRESETS = listOf(
    RecurringPreset("House Rent", TransactionType.EXPENSE, RepeatFrequency.MONTHLY, "Rent"),
    RecurringPreset("Monthly Salary", TransactionType.INCOME, RepeatFrequency.MONTHLY, "Salary"),
    RecurringPreset("OTT / Netflix", TransactionType.EXPENSE, RepeatFrequency.MONTHLY, "Subscription"),
    RecurringPreset("Wi-Fi / Broadband", TransactionType.EXPENSE, RepeatFrequency.MONTHLY, "Bills"),
    RecurringPreset("Electricity Bill", TransactionType.EXPENSE, RepeatFrequency.MONTHLY, "Bills"),
    RecurringPreset("Weekly Groceries", TransactionType.EXPENSE, RepeatFrequency.WEEKLY, "Groceries"),
    RecurringPreset("Gym Membership", TransactionType.EXPENSE, RepeatFrequency.MONTHLY, "Health"),
    RecurringPreset("Weekly Allowance", TransactionType.EXPENSE, RepeatFrequency.WEEKLY, "Other")
)

private enum class RecurringFilter(val label: String) {
    ALL("All"),
    MONTHLY("Monthly"),
    WEEKLY("Weekly"),
    INCOME("Income"),
    EXPENSE("Expense")
}

/**
 * Full-featured Recurring Transactions Scheduler for monthly & weekly Rent, Salary, Subscriptions, and Bills.
 * Active rules automatically post transactions on their due date and advance to the next cycle.
 */
@Composable
fun RecurringScheduleScreen(
    recurring: List<RecurringTemplate>,
    accounts: List<Account>,
    categories: List<Category>,
    onBack: () -> Unit,
    onSaveRecurring: (RecurringTemplate) -> Unit,
    onToggleActive: (RecurringTemplate) -> Unit,
    onPostNow: (RecurringTemplate) -> Unit,
    onDelete: (String) -> Unit
) {
    BackHandler { onBack() }
    val ledgerColors = LocalLedgerColors.current
    val accountMap = remember(accounts) { accounts.associateBy { it.id } }

    var selectedFilter by remember { mutableStateOf(RecurringFilter.ALL) }
    var editingRule by remember { mutableStateOf<RecurringTemplate?>(null) }
    var showEditorDialog by remember { mutableStateOf(false) }

    val filteredRules = remember(recurring, selectedFilter) {
        when (selectedFilter) {
            RecurringFilter.ALL -> recurring
            RecurringFilter.MONTHLY -> recurring.filter { it.repeatEnum == RepeatFrequency.MONTHLY }
            RecurringFilter.WEEKLY -> recurring.filter { it.repeatEnum == RepeatFrequency.WEEKLY }
            RecurringFilter.INCOME -> recurring.filter { it.transactionType == TransactionType.INCOME }
            RecurringFilter.EXPENSE -> recurring.filter { it.transactionType == TransactionType.EXPENSE }
        }
    }

    val activeMonthlyIncome = remember(recurring) {
        recurring.filter { it.active && it.transactionType == TransactionType.INCOME }.sumOf { rule ->
            when (rule.repeatEnum) {
                RepeatFrequency.DAILY -> rule.amountPaise * 30
                RepeatFrequency.WEEKLY -> rule.amountPaise * 4
                RepeatFrequency.MONTHLY -> rule.amountPaise
                RepeatFrequency.YEARLY -> rule.amountPaise / 12
                RepeatFrequency.NONE -> 0L
            }
        }
    }
    val activeMonthlyExpense = remember(recurring) {
        recurring.filter { it.active && it.transactionType == TransactionType.EXPENSE }.sumOf { rule ->
            when (rule.repeatEnum) {
                RepeatFrequency.DAILY -> rule.amountPaise * 30
                RepeatFrequency.WEEKLY -> rule.amountPaise * 4
                RepeatFrequency.MONTHLY -> rule.amountPaise
                RepeatFrequency.YEARLY -> rule.amountPaise / 12
                RepeatFrequency.NONE -> 0L
            }
        }
    }

    fun openPresetEditor(preset: RecurringPreset) {
        val defaultAcc = accounts.firstOrNull { !it.hidden } ?: accounts.firstOrNull()
        val catType = if (preset.type == TransactionType.INCOME) CategoryType.INCOME else CategoryType.EXPENSE
        val matchingCats = categories.filter { it.categoryType == catType }
        val chosenCat = matchingCats.firstOrNull {
            it.name.contains(preset.categoryHint, ignoreCase = true)
        } ?: matchingCats.firstOrNull()

        editingRule = RecurringTemplate(
            id = "",
            title = preset.title,
            type = preset.type.name,
            amountPaise = 0L,
            accountId = defaultAcc?.id.orEmpty(),
            categoryId = chosenCat?.id.orEmpty(),
            categoryName = chosenCat?.name ?: preset.categoryHint,
            frequency = preset.frequency.name,
            nextDueMillis = System.currentTimeMillis(),
            active = true
        )
        showEditorDialog = true
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        floatingActionButton = {
            ExtendedFloatingActionButton(
                onClick = {
                    editingRule = null
                    showEditorDialog = true
                },
                icon = { Icon(Icons.Rounded.Add, contentDescription = null) },
                text = { Text("New Schedule", fontWeight = FontWeight.Bold) },
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary,
                modifier = Modifier.testTag("recurring_add_fab")
            )
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            // Header
            Surface(color = MaterialTheme.colorScheme.surface) {
                Column {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 8.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        IconButton(
                            onClick = onBack,
                            modifier = Modifier.testTag("recurring_back_button")
                        ) {
                            Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Recurring Schedules",
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = "Auto-post monthly & weekly rent, salary & bills",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                    HorizontalDivider(thickness = 0.5.dp, color = ledgerColors.cardBorder)
                }
            }

            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 14.dp, bottom = 96.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // Monthly Impact Summary Card
                item {
                    Surface(
                        shape = RoundedCornerShape(18.dp),
                        color = MaterialTheme.colorScheme.surface,
                        border = BorderStroke(1.dp, ledgerColors.cardBorder),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(14.dp),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Est. Monthly Income",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Text(
                                    text = CurrencyFormatter.formatInr(activeMonthlyIncome),
                                    fontFamily = JetBrainsMonoFamily,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 15.sp,
                                    color = ledgerColors.income
                                )
                            }
                            Column(
                                modifier = Modifier.weight(1f),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Text(
                                    text = "Est. Monthly Bills",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Text(
                                    text = CurrencyFormatter.formatInr(activeMonthlyExpense),
                                    fontFamily = JetBrainsMonoFamily,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 15.sp,
                                    color = ledgerColors.expense
                                )
                            }
                            Column(horizontalAlignment = Alignment.End) {
                                Text(
                                    text = "Active",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Text(
                                    text = "${recurring.count { it.active }} / ${recurring.size}",
                                    fontFamily = JetBrainsMonoFamily,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 15.sp,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                        }
                    }
                }

                // Quick-Start Preset Chips (Rent, Salary, Subscriptions, etc.)
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            text = "Quick Add Schedule",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            QUICK_RECURRING_PRESETS.forEach { preset ->
                                Surface(
                                    shape = RoundedCornerShape(12.dp),
                                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f),
                                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.28f)),
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(12.dp))
                                        .clickable { openPresetEditor(preset) }
                                        .testTag("preset_${preset.title.lowercase().replace(" ", "_")}")
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.Add,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.size(16.dp)
                                        )
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text(
                                            text = "${preset.title} (${preset.frequency.label})",
                                            style = MaterialTheme.typography.labelMedium,
                                            fontWeight = FontWeight.SemiBold,
                                            color = MaterialTheme.colorScheme.onSurface
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                // Filter Chips
                item {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        RecurringFilter.entries.forEach { filter ->
                            FilterChip(
                                selected = selectedFilter == filter,
                                onClick = { selectedFilter = filter },
                                label = { Text(filter.label) },
                                modifier = Modifier.testTag("recurring_filter_${filter.name.lowercase()}")
                            )
                        }
                    }
                }

                if (filteredRules.isEmpty()) {
                    item {
                        Surface(
                            shape = RoundedCornerShape(18.dp),
                            color = MaterialTheme.colorScheme.surface,
                            border = BorderStroke(1.dp, ledgerColors.cardBorder),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(28.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(52.dp)
                                        .clip(CircleShape)
                                        .background(MaterialTheme.colorScheme.primaryContainer),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Repeat,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(28.dp)
                                    )
                                }
                                Text(
                                    text = "No scheduled transactions yet",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = "Tap any quick preset above (like House Rent, Monthly Salary, or OTT) or hit + New Schedule to automate your regular bills & income.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                } else {
                    items(filteredRules, key = { it.id }) { rule ->
                        val accountName = accountMap[rule.accountId]?.name ?: "Account"
                        val dueBadgeText = formatDueCountdown(rule.nextDueMillis)
                        val isIncome = rule.transactionType == TransactionType.INCOME

                        Card(
                            shape = RoundedCornerShape(18.dp),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                            border = BorderStroke(1.dp, ledgerColors.cardBorder),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("recurring_rule_card_${rule.id}")
                        ) {
                            Column(modifier = Modifier.padding(14.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            Text(
                                                text = rule.title.ifBlank { rule.categoryName },
                                                style = MaterialTheme.typography.titleMedium,
                                                fontWeight = FontWeight.Bold,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            Surface(
                                                shape = RoundedCornerShape(6.dp),
                                                color = MaterialTheme.colorScheme.secondaryContainer
                                            ) {
                                                Text(
                                                    text = rule.repeatEnum.label,
                                                    fontSize = 10.sp,
                                                    fontWeight = FontWeight.Bold,
                                                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                                )
                                            }
                                        }
                                        Spacer(modifier = Modifier.height(3.dp))
                                        Text(
                                            text = "${rule.categoryName.ifBlank { rule.transactionType.label }} • $accountName",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                        Text(
                                            text = "Next: ${LedgerDateUtils.formatDateOnly(rule.nextDueMillis)} ($dueBadgeText)",
                                            style = MaterialTheme.typography.labelMedium,
                                            color = if (rule.active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    Switch(
                                        checked = rule.active,
                                        onCheckedChange = { onToggleActive(rule) },
                                        modifier = Modifier.testTag("recurring_toggle_${rule.id}")
                                    )
                                }

                                Spacer(modifier = Modifier.height(10.dp))
                                HorizontalDivider(thickness = 0.5.dp, color = ledgerColors.cardBorder)
                                Spacer(modifier = Modifier.height(6.dp))

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = (if (isIncome) "+" else "-") + CurrencyFormatter.formatInr(rule.amountPaise),
                                        fontFamily = JetBrainsMonoFamily,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 16.sp,
                                        color = if (isIncome) ledgerColors.income else ledgerColors.expense
                                    )
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        TextButton(
                                            onClick = { onPostNow(rule) },
                                            contentPadding = PaddingValues(horizontal = 8.dp)
                                        ) {
                                            Icon(Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size(16.dp))
                                            Spacer(modifier = Modifier.width(3.dp))
                                            Text("Post Now")
                                        }
                                        IconButton(
                                            onClick = {
                                                editingRule = rule
                                                showEditorDialog = true
                                            }
                                        ) {
                                            Icon(
                                                imageVector = Icons.Rounded.Edit,
                                                contentDescription = "Edit schedule",
                                                tint = MaterialTheme.colorScheme.primary
                                            )
                                        }
                                        IconButton(onClick = { onDelete(rule.id) }) {
                                            Icon(
                                                imageVector = Icons.Rounded.Delete,
                                                contentDescription = "Delete schedule",
                                                tint = ledgerColors.expense
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                item(key = "recurring_footer_ad") {
                    SponsoredScriptAdCard(
                        slotTag = "recurring_footer",
                        modifier = Modifier.padding(top = 4.dp)
                    )
                }
            }
        }
    }

    if (showEditorDialog) {
        RecurringRuleEditorDialog(
            initial = editingRule,
            accounts = accounts,
            categories = categories,
            onDismiss = {
                showEditorDialog = false
                editingRule = null
            },
            onSave = { saved ->
                onSaveRecurring(saved)
                showEditorDialog = false
                editingRule = null
            }
        )
    }
}

@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)
@Composable
private fun RecurringRuleEditorDialog(
    initial: RecurringTemplate?,
    accounts: List<Account>,
    categories: List<Category>,
    onDismiss: () -> Unit,
    onSave: (RecurringTemplate) -> Unit
) {
    val visibleAccounts = remember(accounts) {
        accounts.filterNot { it.hidden }.ifEmpty { accounts }
    }

    var txType by remember(initial) {
        mutableStateOf(
            if (initial?.transactionType == TransactionType.INCOME) TransactionType.INCOME
            else TransactionType.EXPENSE
        )
    }
    var title by remember(initial) { mutableStateOf(initial?.title.orEmpty()) }
    var amountText by remember(initial) {
        mutableStateOf(
            if (initial != null && initial.amountPaise > 0L) {
                String.format(Locale.US, "%.2f", initial.amountPaise / 100.0).removeSuffix(".00")
            } else ""
        )
    }
    var frequency by remember(initial) {
        mutableStateOf(
            initial?.repeatEnum?.takeIf { it != RepeatFrequency.NONE } ?: RepeatFrequency.MONTHLY
        )
    }
    var selectedAccountId by remember(initial, visibleAccounts) {
        mutableStateOf(
            initial?.accountId?.takeIf { id -> visibleAccounts.any { it.id == id } }
                ?: visibleAccounts.firstOrNull()?.id.orEmpty()
        )
    }
    val typeCategories = remember(categories, txType) {
        val catType = if (txType == TransactionType.INCOME) CategoryType.INCOME else CategoryType.EXPENSE
        categories.filter { it.categoryType == catType }
    }
    var selectedCategoryId by remember(initial, txType, typeCategories) {
        mutableStateOf(
            initial?.categoryId?.takeIf { id -> typeCategories.any { it.id == id } }
                ?: typeCategories.firstOrNull()?.id.orEmpty()
        )
    }
    var nextDueMillis by remember(initial) {
        mutableLongStateOf(initial?.nextDueMillis ?: System.currentTimeMillis())
    }
    var note by remember(initial) { mutableStateOf(initial?.note.orEmpty()) }
    var active by remember(initial) { mutableStateOf(initial?.active ?: true) }
    var showDatePicker by remember { mutableStateOf(false) }
    var validationError by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = if (initial?.id.isNullOrBlank()) "Schedule Recurring Transaction" else "Edit Schedule",
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // Expense / Income Toggle
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FilterChip(
                        selected = txType == TransactionType.EXPENSE,
                        onClick = { txType = TransactionType.EXPENSE },
                        label = { Text("Expense (Rent/Bill)") },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("recurring_editor_expense_chip")
                    )
                    FilterChip(
                        selected = txType == TransactionType.INCOME,
                        onClick = { txType = TransactionType.INCOME },
                        label = { Text("Income (Salary)") },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("recurring_editor_income_chip")
                    )
                }

                OutlinedTextField(
                    value = title,
                    onValueChange = {
                        title = it.take(60)
                        validationError = null
                    },
                    label = { Text("Schedule Name (e.g., House Rent, Salary)") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("recurring_editor_title_input")
                )

                OutlinedTextField(
                    value = amountText,
                    onValueChange = { raw ->
                        if (raw.all { it.isDigit() || it == '.' }) {
                            amountText = raw
                            validationError = null
                        }
                    },
                    label = { Text("Amount (${CurrencyFormatter.symbol})") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("recurring_editor_amount_input")
                )

                // Frequency selector (Monthly & Weekly highlighted first)
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text("Repeat Frequency", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf(
                            RepeatFrequency.MONTHLY,
                            RepeatFrequency.WEEKLY,
                            RepeatFrequency.DAILY,
                            RepeatFrequency.YEARLY
                        ).forEach { freq ->
                            FilterChip(
                                selected = frequency == freq,
                                onClick = { frequency = freq },
                                label = { Text(freq.label) },
                                modifier = Modifier.testTag("recurring_freq_${freq.name.lowercase()}")
                            )
                        }
                    }
                }

                // Next Due Date Picker Row
                OutlinedButton(
                    onClick = { showDatePicker = true },
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("recurring_editor_date_button")
                ) {
                    Icon(Icons.Rounded.CalendarMonth, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Next Due Date: ${LedgerDateUtils.formatDateOnly(nextDueMillis)}")
                }

                // Account Picker
                if (visibleAccounts.isNotEmpty()) {
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text("Account", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            visibleAccounts.forEach { acc ->
                                FilterChip(
                                    selected = selectedAccountId == acc.id,
                                    onClick = { selectedAccountId = acc.id },
                                    label = { Text(acc.name, maxLines = 1) }
                                )
                            }
                        }
                    }
                }

                // Category Picker
                if (typeCategories.isNotEmpty()) {
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text("Category", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            typeCategories.take(10).forEach { cat ->
                                FilterChip(
                                    selected = selectedCategoryId == cat.id,
                                    onClick = { selectedCategoryId = cat.id },
                                    label = { Text(cat.name, maxLines = 1) }
                                )
                            }
                        }
                    }
                }

                OutlinedTextField(
                    value = note,
                    onValueChange = { note = it.take(200) },
                    label = { Text("Note (Optional)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Auto-post on due date", style = MaterialTheme.typography.bodyMedium)
                    Switch(checked = active, onCheckedChange = { active = it })
                }

                validationError?.let { err ->
                    Text(
                        text = err,
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.bodySmall
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val amountVal = amountText.trim().toDoubleOrNull()
                    if (title.isBlank()) {
                        validationError = "Please enter a name (e.g., Rent or Salary)"
                        return@Button
                    }
                    if (amountVal == null || amountVal <= 0.0) {
                        validationError = "Please enter a valid amount greater than ${CurrencyFormatter.symbol}0"
                        return@Button
                    }
                    if (selectedAccountId.isBlank()) {
                        validationError = "Please select an account"
                        return@Button
                    }
                    val chosenCat = typeCategories.firstOrNull { it.id == selectedCategoryId }
                        ?: typeCategories.firstOrNull()
                    onSave(
                        RecurringTemplate(
                            id = initial?.id.orEmpty(),
                            title = title.trim(),
                            type = txType.name,
                            amountPaise = Math.round(amountVal * 100.0).coerceIn(1L, 999_999_999_999L),
                            accountId = selectedAccountId,
                            categoryId = chosenCat?.id.orEmpty(),
                            categoryName = chosenCat?.name ?: txType.label,
                            note = note.trim(),
                            frequency = frequency.name,
                            nextDueMillis = nextDueMillis,
                            active = active
                        )
                    )
                },
                modifier = Modifier.testTag("recurring_editor_save_button")
            ) {
                Text("Save Schedule")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )

    if (showDatePicker) {
        val pickerState = rememberDatePickerState(initialSelectedDateMillis = nextDueMillis)
        DatePickerDialog(
            onDismissRequest = { showDatePicker = false },
            confirmButton = {
                TextButton(
                    onClick = {
                        pickerState.selectedDateMillis?.let { chosen ->
                            nextDueMillis = chosen
                        }
                        showDatePicker = false
                    }
                ) { Text("Select") }
            },
            dismissButton = {
                TextButton(onClick = { showDatePicker = false }) { Text("Cancel") }
            }
        ) {
            DatePicker(state = pickerState)
        }
    }
}

private fun formatDueCountdown(nextDueMillis: Long): String {
    val todayStart = LedgerDateUtils.startOfDayMillis(System.currentTimeMillis())
    val dueStart = LedgerDateUtils.startOfDayMillis(nextDueMillis)
    val diffDays = ((dueStart - todayStart) / (24L * 60L * 60L * 1000L)).toInt()
    return when {
        diffDays < 0 -> "Overdue by ${-diffDays}d"
        diffDays == 0 -> "Due today"
        diffDays == 1 -> "Tomorrow"
        else -> "In $diffDays days"
    }
}
