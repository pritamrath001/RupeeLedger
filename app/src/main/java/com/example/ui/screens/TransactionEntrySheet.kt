package com.example.ui.screens

import android.app.DatePickerDialog
import android.app.TimePickerDialog
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.Backspace
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Block
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.Calculate
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.PhotoCamera
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.StarBorder
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.example.data.model.Account
import com.example.data.model.AccountGroup
import com.example.data.model.Category
import com.example.data.model.CategoryIcons
import com.example.data.model.CategoryType
import com.example.data.model.LedgerTransaction
import com.example.data.model.MonthlyBudget
import com.example.data.model.RepeatFrequency
import com.example.data.model.TransactionType
import com.example.data.util.BudgetEnforcementEngine
import com.example.data.util.BudgetViolation
import com.example.data.util.CalculatorEvaluator
import com.example.data.util.CurrencyFormatter
import com.example.data.util.ReceiptStorage
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.LocalLedgerColors
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

private enum class EntryDockPanel {
    NONE,
    AMOUNT,
    CATEGORY,
    ACCOUNT,
    TO_ACCOUNT
}

@Composable
fun TransactionEntryScreen(
    existing: LedgerTransaction?,
    initialDateMillis: Long,
    initialAccountId: String? = null,
    accounts: List<Account>,
    categories: List<Category>,
    bookmarkedTransactions: List<LedgerTransaction>,
    onDismiss: () -> Unit,
    onSave: (draft: LedgerTransaction, createRecurring: Boolean) -> Unit,
    onDelete: ((LedgerTransaction) -> Unit)? = null,
    onSaveCategory: (Category) -> Unit = {},
    onDeleteCategory: (String) -> Unit = {},
    subcategoryEnabled: Boolean = true,
    initialInputOrder: String = "From Amount",
    calcBarDefaultOn: Boolean = false,
    savedTags: List<String> = emptyList(),
    budgets: List<MonthlyBudget> = emptyList(),
    allTransactions: List<LedgerTransaction> = emptyList()
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val focusManager = LocalFocusManager.current
    val ledgerColors = LocalLedgerColors.current

    var showCategoryManager by remember { mutableStateOf(false) }

    BackHandler {
        if (showCategoryManager) {
            showCategoryManager = false
        } else {
            onDismiss()
        }
    }

    var selectedType by remember {
        mutableStateOf(existing?.transactionType ?: TransactionType.EXPENSE)
    }
    var expression by remember {
        mutableStateOf(
            if (existing != null && existing.amountPaise > 0L) {
                CurrencyFormatter.paiseToInputString(existing.amountPaise)
            } else {
                ""
            }
        )
    }
    var occurredAtMillis by remember {
        mutableLongStateOf(existing?.occurredAtMillis ?: initialDateMillis)
    }
    var accountId by remember {
        mutableStateOf(
            existing?.accountId?.takeIf { id -> accounts.any { it.id == id } }
                ?: initialAccountId?.takeIf { id -> accounts.any { it.id == id } }
                ?: accounts.firstOrNull { !it.hidden }?.id
                ?: accounts.firstOrNull()?.id.orEmpty()
        )
    }
    var toAccountId by remember {
        mutableStateOf(
            existing?.toAccountId?.takeIf { id -> accounts.any { it.id == id } }
                ?: accounts.firstOrNull { it.id != accountId && !it.hidden }?.id
                ?: accounts.firstOrNull { it.id != accountId }?.id.orEmpty()
        )
    }

    val filteredCategories = remember(categories, selectedType) {
        val target = if (selectedType == TransactionType.INCOME) CategoryType.INCOME else CategoryType.EXPENSE
        categories.filter { it.categoryType == target }
    }

    // Parse existing "Category / Subcategory" if present
    val existingSplit = remember(existing) {
        val raw = existing?.categoryName.orEmpty()
        val idx = raw.indexOf(" / ")
        if (idx > 0) raw.substring(0, idx) to raw.substring(idx + 3) else raw to null
    }

    var categoryId by remember {
        mutableStateOf(
            existing?.categoryId?.takeIf { id -> categories.any { it.id == id } }
                ?: ""
        )
    }
    var selectedSubcategory by remember {
        mutableStateOf<String?>(existingSplit.second)
    }
    // Highlighted parent category in the 2-pane split Category Picker
    var browsingCategoryId by remember(filteredCategories, categoryId) {
        mutableStateOf(
            categoryId.takeIf { id -> filteredCategories.any { it.id == id } }
                ?: filteredCategories.firstOrNull()?.id.orEmpty()
        )
    }

    var note by remember { mutableStateOf(existing?.note.orEmpty()) }
    var description by remember { mutableStateOf("") }
    var tagText by remember { mutableStateOf(existing?.bookmarkTitle.orEmpty()) }
    var showTagDialog by remember { mutableStateOf(false) }
    var receiptUri by remember { mutableStateOf(existing?.receiptUri) }
    var repeatFrequency by remember { mutableStateOf(existing?.repeatEnum ?: RepeatFrequency.NONE) }
    var showRepeatDialog by remember { mutableStateOf(false) }
    var bookmarked by remember { mutableStateOf(existing?.bookmarked ?: false) }
    var showBookmarksDialog by remember { mutableStateOf(false) }
    var validationError by remember { mutableStateOf<String?>(null) }
    var showReceiptPreview by remember { mutableStateOf(false) }
    var showDeleteConfirmDialog by remember { mutableStateOf(false) }
    var deleteInProgress by remember { mutableStateOf(false) }

    // Bottom dock state — respects Configuration -> Input order & Input Button Settings
    var activeDock by remember {
        mutableStateOf(
            when (initialInputOrder) {
                "From Category" -> if (selectedType == TransactionType.TRANSFER) EntryDockPanel.ACCOUNT else EntryDockPanel.CATEGORY
                "From Account" -> EntryDockPanel.ACCOUNT
                else -> EntryDockPanel.AMOUNT
            }
        )
    }
    var showCalcBar by remember { mutableStateOf(calcBarDefaultOn) }
    var quickSubcategoryTarget by remember { mutableStateOf<Category?>(null) }
    var blockedBudgetViolation by remember { mutableStateOf<BudgetViolation?>(null) }

    val photoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            scope.launch {
                val savedPath = ReceiptStorage.copyPickedImageToInternal(context, uri)
                if (savedPath != null) {
                    receiptUri = savedPath
                } else {
                    validationError = "Could not attach selected receipt image"
                }
            }
        }
    }

    val coralExpense = Color(0xFFF45B4E)
    val accentColor = when (selectedType) {
        TransactionType.INCOME -> ledgerColors.income
        TransactionType.EXPENSE -> coralExpense
        TransactionType.TRANSFER -> ledgerColors.transfer
    }

    val evaluatedPaise = CalculatorEvaluator.evaluateToPaise(expression)
    val hasOperator = expression.any { it == '+' || it == '-' || it == '×' || it == '÷' }

    val selectedAccount = accounts.firstOrNull { it.id == accountId }
    val selectedToAccount = accounts.firstOrNull { it.id == toAccountId }
    val selectedCategory = filteredCategories.firstOrNull { it.id == categoryId }
    val categoryDisplayLabel = remember(selectedCategory, selectedSubcategory) {
        when {
            selectedCategory == null -> ""
            !selectedSubcategory.isNullOrBlank() -> "${selectedCategory.name} / $selectedSubcategory"
            else -> selectedCategory.name
        }
    }

    val formattedDate = remember(occurredAtMillis) {
        SimpleDateFormat("dd/MM/yyyy (EEE)", Locale.ENGLISH).format(Date(occurredAtMillis))
    }
    val formattedTime = remember(occurredAtMillis) {
        SimpleDateFormat("hh:mm a", Locale.ENGLISH).format(Date(occurredAtMillis)).lowercase(Locale.ENGLISH)
    }

    fun openDatePicker() {
        val cal = Calendar.getInstance().apply { timeInMillis = occurredAtMillis }
        DatePickerDialog(
            context,
            { _, year, month, dayOfMonth ->
                cal.set(Calendar.YEAR, year)
                cal.set(Calendar.MONTH, month)
                cal.set(Calendar.DAY_OF_MONTH, dayOfMonth)
                occurredAtMillis = cal.timeInMillis
            },
            cal.get(Calendar.YEAR),
            cal.get(Calendar.MONTH),
            cal.get(Calendar.DAY_OF_MONTH)
        ).show()
    }

    fun openTimePicker() {
        val cal = Calendar.getInstance().apply { timeInMillis = occurredAtMillis }
        TimePickerDialog(
            context,
            { _, hourOfDay, minute ->
                cal.set(Calendar.HOUR_OF_DAY, hourOfDay)
                cal.set(Calendar.MINUTE, minute)
                occurredAtMillis = cal.timeInMillis
            },
            cal.get(Calendar.HOUR_OF_DAY),
            cal.get(Calendar.MINUTE),
            false
        ).show()
    }

    fun submitTransaction() {
        val paise = CalculatorEvaluator.evaluateToPaise(expression)
        if (paise == null || paise <= 0L) {
            validationError = "Enter a valid amount greater than ${CurrencyFormatter.symbol}0"
            activeDock = EntryDockPanel.AMOUNT
            return
        }
        if (accountId.isBlank()) {
            validationError = "Please select an account"
            activeDock = EntryDockPanel.ACCOUNT
            return
        }
        if (selectedType == TransactionType.TRANSFER) {
            if (toAccountId.isBlank() || toAccountId == accountId) {
                validationError = "Select two different accounts for transfer"
                activeDock = EntryDockPanel.TO_ACCOUNT
                return
            }
        }
        val activeCategory = if (selectedType == TransactionType.TRANSFER) {
            null
        } else {
            selectedCategory ?: filteredCategories.firstOrNull()
        }
        val finalCatName = when {
            selectedType == TransactionType.TRANSFER -> "Transfer"
            activeCategory == null -> ""
            !selectedSubcategory.isNullOrBlank() -> "${activeCategory.name} / $selectedSubcategory".take(60)
            else -> activeCategory.name
        }
        val combinedNote = buildString {
            if (tagText.isNotBlank()) append("#${tagText.trim()} ")
            if (note.isNotBlank()) append(note.trim())
            if (description.isNotBlank()) {
                if (isNotEmpty()) append(" — ")
                append(description.trim())
            }
        }.trim().take(300)

        val draft = LedgerTransaction(
            id = existing?.id.orEmpty(),
            type = selectedType.name,
            amountPaise = paise,
            accountId = accountId,
            toAccountId = if (selectedType == TransactionType.TRANSFER) toAccountId else null,
            categoryId = activeCategory?.id.orEmpty(),
            categoryName = finalCatName,
            note = combinedNote,
            occurredAtMillis = occurredAtMillis,
            receiptUri = receiptUri,
            repeatFrequency = repeatFrequency.name,
            bookmarked = bookmarked,
            bookmarkTitle = if (bookmarked) {
                tagText.trim().ifBlank { note.trim().ifBlank { finalCatName.ifBlank { selectedType.label } } }.take(50)
            } else {
                null
            }
        )

        // Strict monthly budget cap enforcement (Subcategory -> Category -> Overall)
        if (selectedType == TransactionType.EXPENSE && budgets.isNotEmpty()) {
            val violation = BudgetEnforcementEngine.findBudgetViolation(
                draft = draft,
                original = existing,
                budgets = budgets,
                transactions = allTransactions
            )
            if (violation != null) {
                blockedBudgetViolation = violation
                validationError = violation.buildUserMessage()
                return
            }
        }

        onSave(draft, existing == null && repeatFrequency != RepeatFrequency.NONE)
    }

    if (showCategoryManager) {
        Surface(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
        ) {
            CategoryManagerOverlay(
                categories = categories,
                initialType = if (selectedType == TransactionType.INCOME) CategoryType.INCOME else CategoryType.EXPENSE,
                onBack = { showCategoryManager = false },
                onSaveCategory = onSaveCategory,
                onDeleteCategory = onDeleteCategory
            )
        }
        return
    }

    Surface(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .navigationBarsPadding(),
        color = MaterialTheme.colorScheme.surface
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            // Top App Bar (matches Screenshot 1 & 2: Back + Type Name + Star Bookmark)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 6.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier.testTag("entry_back_button")
                    ) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Close entry form")
                    }
                    Text(
                        text = if (existing == null) selectedType.label else "Edit ${selectedType.label}",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Medium
                    )
                }

                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(
                        onClick = {
                            if (existing == null && bookmarkedTransactions.isNotEmpty() && !bookmarked) {
                                showBookmarksDialog = true
                            } else {
                                bookmarked = !bookmarked
                            }
                        },
                        modifier = Modifier.testTag("entry_bookmark_toggle")
                    ) {
                        Icon(
                            imageVector = if (bookmarked) Icons.Rounded.Star else Icons.Rounded.StarBorder,
                            contentDescription = "Bookmark entry",
                            tint = if (bookmarked) ledgerColors.warning else MaterialTheme.colorScheme.onSurface
                        )
                    }
                    if (existing != null && onDelete != null) {
                        IconButton(
                            onClick = { showDeleteConfirmDialog = true },
                            enabled = !deleteInProgress,
                            modifier = Modifier.testTag("entry_delete_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Delete,
                                contentDescription = "Delete transaction",
                                tint = coralExpense
                            )
                        }
                    }
                }
            }

            // 3-Way Type Selector Pills (Income | Expense | Transfer — exact Realbyte outlined style)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                TransactionType.entries.forEach { type ->
                    val isSelected = selectedType == type
                    val typeColor = when (type) {
                        TransactionType.INCOME -> ledgerColors.income
                        TransactionType.EXPENSE -> coralExpense
                        TransactionType.TRANSFER -> ledgerColors.transfer
                    }
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = if (isSelected) MaterialTheme.colorScheme.surface else MaterialTheme.colorScheme.surfaceContainerLow,
                        border = BorderStroke(
                            width = if (isSelected) 1.5.dp else 1.dp,
                            color = if (isSelected) typeColor else ledgerColors.cardBorder
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .height(38.dp)
                            .clickable {
                                selectedType = type
                                validationError = null
                                selectedSubcategory = null
                                if (type == TransactionType.TRANSFER) {
                                    if (activeDock == EntryDockPanel.CATEGORY) activeDock = EntryDockPanel.TO_ACCOUNT
                                    if (toAccountId.isBlank() || toAccountId == accountId) {
                                        toAccountId = accounts.firstOrNull { it.id != accountId }?.id.orEmpty()
                                    }
                                } else {
                                    val target = if (type == TransactionType.INCOME) CategoryType.INCOME else CategoryType.EXPENSE
                                    if (categories.none { it.id == categoryId && it.categoryType == target }) {
                                        categoryId = ""
                                    }
                                }
                            }
                            .testTag("type_chip_${type.name.lowercase()}")
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Text(
                                text = type.label,
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal,
                                color = if (isSelected) typeColor else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }

            // Clean Underline Form Fields
            Column(
                modifier = Modifier
                    .weight(1f)
                    .verticalScroll(rememberScrollState())
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 6.dp)
                ) {
                    // 1. Date & Time Row + Rep/Inst.
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(50.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Date",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.width(78.dp)
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    Text(
                                        text = formattedDate,
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        modifier = Modifier
                                            .clickable { openDatePicker() }
                                            .padding(vertical = 6.dp)
                                            .testTag("entry_date_field")
                                    )
                                    Text(
                                        text = formattedTime,
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        modifier = Modifier
                                            .clickable { openTimePicker() }
                                            .padding(vertical = 6.dp)
                                            .testTag("entry_time_field")
                                    )
                                }

                                // Rep/Inst. compact button
                                Column(
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(8.dp))
                                        .clickable { showRepeatDialog = true }
                                        .padding(horizontal = 6.dp, vertical = 2.dp)
                                        .testTag("entry_repeat_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Repeat,
                                        contentDescription = "Repeat or Installment",
                                        tint = if (repeatFrequency != RepeatFrequency.NONE) accentColor else MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Text(
                                        text = if (repeatFrequency == RepeatFrequency.NONE) "Rep/Inst." else repeatFrequency.label,
                                        fontSize = 10.sp,
                                        color = if (repeatFrequency != RepeatFrequency.NONE) accentColor else MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                            HorizontalDivider(thickness = 1.dp, color = ledgerColors.cardBorder)
                        }
                    }

                    // 2. Amount Row
                    UnderlineFormRow(
                        label = "Amount",
                        value = if (expression.isBlank()) "" else "${CurrencyFormatter.symbol} $expression",
                        trailingHint = if (hasOperator && evaluatedPaise != null) "= ${CurrencyFormatter.formatInr(evaluatedPaise)}" else null,
                        isFocused = activeDock == EntryDockPanel.AMOUNT,
                        accentColor = accentColor,
                        isMonospace = true,
                        testTag = "entry_amount_display",
                        onClick = {
                            focusManager.clearFocus()
                            activeDock = EntryDockPanel.AMOUNT
                        }
                    )

                    // 3. Category Row (Income / Expense) OR From/To Account (Transfer)
                    if (selectedType != TransactionType.TRANSFER) {
                        UnderlineFormRow(
                            label = "Category",
                            value = categoryDisplayLabel,
                            isFocused = activeDock == EntryDockPanel.CATEGORY,
                            accentColor = accentColor,
                            testTag = "entry_category_field",
                            onClick = {
                                focusManager.clearFocus()
                                activeDock = EntryDockPanel.CATEGORY
                            }
                        )
                    } else {
                        UnderlineFormRow(
                            label = "From",
                            value = selectedAccount?.name.orEmpty(),
                            trailingHint = selectedAccount?.let { "Bal: ${CurrencyFormatter.formatInr(it.balancePaise)}" },
                            isFocused = activeDock == EntryDockPanel.ACCOUNT,
                            accentColor = accentColor,
                            testTag = "entry_from_account_field",
                            onClick = {
                                focusManager.clearFocus()
                                activeDock = EntryDockPanel.ACCOUNT
                            }
                        )
                    }

                    // 4. Account Row (or To Account for Transfer)
                    if (selectedType != TransactionType.TRANSFER) {
                        UnderlineFormRow(
                            label = "Account",
                            value = selectedAccount?.name.orEmpty(),
                            trailingHint = selectedAccount?.let { "Bal: ${CurrencyFormatter.formatInr(it.balancePaise)}" },
                            isFocused = activeDock == EntryDockPanel.ACCOUNT,
                            accentColor = accentColor,
                            testTag = "entry_account_field",
                            onClick = {
                                focusManager.clearFocus()
                                activeDock = EntryDockPanel.ACCOUNT
                            }
                        )

                        // Quick 1-Tap Cash / Bank Account Chips with Live Balances
                        val quickAccounts = remember(accounts) {
                            val vis = accounts.filter { !it.hidden }
                            if (vis.isNotEmpty()) vis else accounts
                        }
                        if (quickAccounts.isNotEmpty()) {
                            LazyRow(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(top = 6.dp, bottom = 4.dp)
                                    .testTag("entry_quick_account_chips"),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                items(quickAccounts, key = { "qacc_${it.id}" }) { acc ->
                                    val isChosen = acc.id == accountId
                                    val accColor = Color(acc.colorHex)
                                    Surface(
                                        shape = RoundedCornerShape(10.dp),
                                        color = if (isChosen) accentColor.copy(alpha = 0.13f) else MaterialTheme.colorScheme.surfaceContainerLow,
                                        border = BorderStroke(
                                            width = if (isChosen) 1.5.dp else 1.dp,
                                            color = if (isChosen) accentColor else ledgerColors.cardBorder
                                        ),
                                        modifier = Modifier
                                            .clickable {
                                                accountId = acc.id
                                                validationError = null
                                            }
                                            .testTag("quick_account_chip_${acc.id}")
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            Icon(
                                                imageVector = CategoryIcons.resolve(acc.iconKey),
                                                contentDescription = null,
                                                tint = if (isChosen) accentColor else accColor,
                                                modifier = Modifier.size(15.dp)
                                            )
                                            Column {
                                                Text(
                                                    text = acc.name,
                                                    style = MaterialTheme.typography.labelSmall,
                                                    fontWeight = if (isChosen) FontWeight.Bold else FontWeight.Medium,
                                                    color = if (isChosen) accentColor else MaterialTheme.colorScheme.onSurface
                                                )
                                                Text(
                                                    text = CurrencyFormatter.formatInr(acc.balancePaise),
                                                    fontFamily = JetBrainsMonoFamily,
                                                    fontSize = 11.sp,
                                                    color = if (acc.balancePaise < 0L) ledgerColors.expense else MaterialTheme.colorScheme.onSurfaceVariant
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    } else {
                        UnderlineFormRow(
                            label = "To",
                            value = selectedToAccount?.name.orEmpty(),
                            trailingHint = selectedToAccount?.let { "Bal: ${CurrencyFormatter.formatInr(it.balancePaise)}" },
                            isFocused = activeDock == EntryDockPanel.TO_ACCOUNT,
                            accentColor = accentColor,
                            testTag = "entry_to_account_field",
                            onClick = {
                                focusManager.clearFocus()
                                activeDock = EntryDockPanel.TO_ACCOUNT
                            }
                        )
                    }

                    // Live Balance Impact Preview Pill whenever an amount is entered
                    if (evaluatedPaise != null && evaluatedPaise > 0L && selectedAccount != null) {
                        BalanceImpactPreviewBar(
                            existing = existing,
                            selectedType = selectedType,
                            amountPaise = evaluatedPaise,
                            fromAccount = selectedAccount,
                            toAccount = selectedToAccount
                        )
                    }

                    // Live Monthly Budget Cap Status Pill for Expense Entries
                    if (selectedType == TransactionType.EXPENSE && budgets.isNotEmpty()) {
                        val effectiveCategory = selectedCategory ?: filteredCategories.firstOrNull()
                        val effectiveCatId = effectiveCategory?.id.orEmpty()
                        val effectiveCatName = when {
                            effectiveCategory == null -> ""
                            !selectedSubcategory.isNullOrBlank() -> "${effectiveCategory.name} / $selectedSubcategory"
                            else -> effectiveCategory.name
                        }
                        val liveBudgets = remember(
                            effectiveCatId,
                            effectiveCatName,
                            occurredAtMillis,
                            evaluatedPaise,
                            existing,
                            budgets,
                            allTransactions
                        ) {
                            BudgetEnforcementEngine.evaluateBudgetsForSelection(
                                categoryId = effectiveCatId,
                                categoryName = effectiveCatName,
                                occurredAtMillis = occurredAtMillis,
                                enteredAmountPaise = evaluatedPaise ?: 0L,
                                original = existing,
                                budgets = budgets,
                                transactions = allTransactions
                            )
                        }
                        val primaryStatus = liveBudgets.firstOrNull { it.isExceeded }
                            ?: liveBudgets.firstOrNull { it.isWarning80Plus }
                            ?: liveBudgets.firstOrNull()
                        if (primaryStatus != null) {
                            val statusColor = when {
                                primaryStatus.isExceeded || primaryStatus.remainingPaise <= 0L -> ledgerColors.expense
                                primaryStatus.isWarning80Plus -> ledgerColors.warning
                                else -> MaterialTheme.colorScheme.primary
                            }
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = statusColor.copy(alpha = 0.11f),
                                border = BorderStroke(1.dp, statusColor.copy(alpha = 0.40f)),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(top = 8.dp)
                                    .testTag("entry_live_budget_banner")
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Icon(
                                        imageVector = when {
                                            primaryStatus.isExceeded || primaryStatus.remainingPaise <= 0L -> Icons.Rounded.Block
                                            primaryStatus.isWarning80Plus -> Icons.Rounded.Warning
                                            else -> Icons.Rounded.Shield
                                        },
                                        contentDescription = if (primaryStatus.isWarning80Plus) "80 percent budget warning" else null,
                                        tint = statusColor,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = when {
                                                primaryStatus.isExceeded ->
                                                    "Exceeds ${primaryStatus.budget.categoryName} Monthly Cap"
                                                primaryStatus.isWarning80Plus ->
                                                    "80%+ Warning: ${primaryStatus.budget.categoryName} (${primaryStatus.projectedPercentUsed}%)"
                                                else ->
                                                    "Budget: ${primaryStatus.budget.categoryName}"
                                            },
                                            style = MaterialTheme.typography.labelMedium,
                                            fontWeight = FontWeight.Bold,
                                            color = statusColor,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = if ((evaluatedPaise ?: 0L) > 0L && primaryStatus.isWarning80Plus) {
                                                "After entry: ${CurrencyFormatter.formatInr(primaryStatus.projectedSpentPaise)} / ${CurrencyFormatter.formatInr(primaryStatus.budget.limitPaise)} (${primaryStatus.projectedPercentUsed}%)"
                                            } else {
                                                "Spent ${CurrencyFormatter.formatInr(primaryStatus.alreadySpentPaise)} / ${CurrencyFormatter.formatInr(primaryStatus.budget.limitPaise)} • Left ${CurrencyFormatter.formatInr(primaryStatus.remainingPaise)}"
                                            },
                                            fontFamily = JetBrainsMonoFamily,
                                            fontSize = 11.sp,
                                            color = MaterialTheme.colorScheme.onSurface
                                        )
                                    }
                                }
                            }
                        }
                    }

                    // 5. Note Inline Underlined Field
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Note",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.width(78.dp)
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            BasicTextField(
                                value = note,
                                onValueChange = { if (it.length <= 200) note = it },
                                singleLine = true,
                                textStyle = TextStyle(
                                    color = MaterialTheme.colorScheme.onSurface,
                                    fontSize = 15.sp
                                ),
                                cursorBrush = SolidColor(accentColor),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 8.dp)
                                    .onFocusChanged { if (it.isFocused) activeDock = EntryDockPanel.NONE }
                                    .testTag("entry_note_input")
                            )
                            HorizontalDivider(thickness = 1.dp, color = ledgerColors.cardBorder)
                        }
                    }

                    if (validationError != null) {
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = validationError!!,
                            style = MaterialTheme.typography.bodySmall,
                            color = coralExpense
                        )
                    }
                }

                Spacer(modifier = Modifier.height(6.dp))
                // Soft grey band separator (matching Screenshot 1)
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(8.dp)
                        .background(MaterialTheme.colorScheme.surfaceContainerLow)
                )

                // Lower Strip: + Tag chip, Description input & Camera receipt button
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Surface(
                            shape = RoundedCornerShape(20.dp),
                            color = if (tagText.isNotBlank()) accentColor.copy(alpha = 0.14f) else MaterialTheme.colorScheme.surfaceContainerLow,
                            modifier = Modifier
                                .clickable { showTagDialog = true }
                                .testTag("entry_tag_chip")
                        ) {
                            Text(
                                text = if (tagText.isBlank()) "+ Tag" else "#$tagText",
                                style = MaterialTheme.typography.bodySmall,
                                fontWeight = FontWeight.Medium,
                                color = if (tagText.isNotBlank()) accentColor else MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp)
                            )
                        }

                        if (existing == null && bookmarkedTransactions.isNotEmpty()) {
                            AssistChip(
                                onClick = { showBookmarksDialog = true },
                                leadingIcon = {
                                    Icon(
                                        Icons.Rounded.Bookmark,
                                        contentDescription = null,
                                        tint = ledgerColors.warning,
                                        modifier = Modifier.size(16.dp)
                                    )
                                },
                                label = { Text("Bookmarks (${bookmarkedTransactions.size})", fontSize = 12.sp) }
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(modifier = Modifier.weight(1f)) {
                            if (description.isBlank()) {
                                Text(
                                    text = "Description",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f)
                                )
                            }
                            BasicTextField(
                                value = description,
                                onValueChange = { if (it.length <= 200) description = it },
                                singleLine = true,
                                textStyle = TextStyle(
                                    color = MaterialTheme.colorScheme.onSurface,
                                    fontSize = 15.sp
                                ),
                                cursorBrush = SolidColor(accentColor),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 6.dp)
                                    .onFocusChanged { if (it.isFocused) activeDock = EntryDockPanel.NONE }
                            )
                        }

                        val receiptFile = ReceiptStorage.resolveReceiptFile(receiptUri)
                        if (receiptFile != null) {
                            AsyncImage(
                                model = receiptFile,
                                contentDescription = "Receipt thumbnail",
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .size(36.dp)
                                    .clip(RoundedCornerShape(8.dp))
                                    .clickable { showReceiptPreview = true }
                                    .testTag("entry_receipt_button")
                            )
                        } else {
                            IconButton(
                                onClick = {
                                    photoPicker.launch(
                                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                    )
                                },
                                modifier = Modifier.testTag("entry_receipt_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.PhotoCamera,
                                    contentDescription = "Attach receipt photo",
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                    HorizontalDivider(thickness = 1.dp, color = ledgerColors.cardBorder.copy(alpha = 0.7f))

                    // Save Button when bottom dock is dismissed
                    if (activeDock == EntryDockPanel.NONE) {
                        Spacer(modifier = Modifier.height(4.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Button(
                                onClick = { submitTransaction() },
                                shape = RoundedCornerShape(10.dp),
                                colors = ButtonDefaults.buttonColors(containerColor = accentColor, contentColor = Color.White),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .testTag("entry_save_button")
                            ) {
                                Text("Save", fontWeight = FontWeight.Bold, fontSize = 16.sp)
                            }
                        }
                    }
                }
            }

            // Bottom Interactive Realbyte Dock Panel (Amount Keypad / 2-Pane Category+Subcategory / Account Picker)
            when (activeDock) {
                EntryDockPanel.NONE -> Unit
                EntryDockPanel.AMOUNT -> RealbyteAmountDock(
                    accentColor = accentColor,
                    showCalcBar = showCalcBar,
                    hasOperator = hasOperator,
                    onToggleCalcBar = { showCalcBar = !showCalcBar },
                    onClose = { activeDock = EntryDockPanel.NONE },
                    onAppend = { token ->
                        validationError = null
                        expression = appendCalcToken(expression, token)
                    },
                    onBackspace = {
                        if (expression.isNotEmpty()) expression = expression.dropLast(1)
                    },
                    onClear = {
                        expression = ""
                        validationError = null
                    },
                    onEvaluate = {
                        val result = CalculatorEvaluator.evaluate(expression)
                        if (result != null && result >= 0.0) {
                            expression = CalculatorEvaluator.formatResult(result)
                        } else {
                            validationError = "Invalid calculation"
                        }
                    },
                    onDone = {
                        if (hasOperator) {
                            val result = CalculatorEvaluator.evaluate(expression)
                            if (result != null && result >= 0.0) {
                                expression = CalculatorEvaluator.formatResult(result)
                            } else {
                                validationError = "Invalid calculation"
                                return@RealbyteAmountDock
                            }
                        }
                        if (selectedType != TransactionType.TRANSFER && categoryId.isBlank()) {
                            activeDock = EntryDockPanel.CATEGORY
                        } else if (accountId.isBlank()) {
                            activeDock = EntryDockPanel.ACCOUNT
                        } else {
                            submitTransaction()
                        }
                    }
                )

                EntryDockPanel.CATEGORY -> RealbyteCategorySplitDock(
                    categories = filteredCategories,
                    browsingCategoryId = browsingCategoryId,
                    selectedCategoryId = categoryId,
                    selectedSubcategory = selectedSubcategory,
                    accentColor = accentColor,
                    subcategoryEnabled = subcategoryEnabled,
                    onHighlightCategory = { cat ->
                        browsingCategoryId = cat.id
                        categoryId = cat.id
                        selectedSubcategory = null
                        if (!subcategoryEnabled) {
                            activeDock = if (accountId.isBlank()) EntryDockPanel.ACCOUNT else EntryDockPanel.NONE
                        }
                    },
                    onSelectCategoryDirectly = { cat ->
                        categoryId = cat.id
                        selectedSubcategory = null
                        activeDock = if (accountId.isBlank()) EntryDockPanel.ACCOUNT else EntryDockPanel.NONE
                    },
                    onSelectSubcategory = { cat, sub ->
                        categoryId = cat.id
                        selectedSubcategory = sub
                        activeDock = if (accountId.isBlank()) EntryDockPanel.ACCOUNT else EntryDockPanel.NONE
                    },
                    onQuickAddSubcategory = { cat ->
                        quickSubcategoryTarget = cat
                    },
                    onOpenCategoryEditor = { showCategoryManager = true },
                    onClose = { activeDock = EntryDockPanel.NONE }
                )

                EntryDockPanel.ACCOUNT, EntryDockPanel.TO_ACCOUNT -> {
                    val isDestination = activeDock == EntryDockPanel.TO_ACCOUNT
                    RealbyteAccountPickerDock(
                        title = when {
                            isDestination -> "To Account"
                            selectedType == TransactionType.TRANSFER -> "From Account"
                            else -> "Account"
                        },
                        accounts = if (isDestination) accounts.filter { it.id != accountId } else accounts,
                        selectedId = if (isDestination) toAccountId else accountId,
                        accentColor = accentColor,
                        onSelect = { acc ->
                            if (isDestination) {
                                toAccountId = acc.id
                                activeDock = EntryDockPanel.NONE
                            } else {
                                accountId = acc.id
                                if (selectedType == TransactionType.TRANSFER) {
                                    if (toAccountId == acc.id) {
                                        toAccountId = accounts.firstOrNull { it.id != acc.id }?.id.orEmpty()
                                    }
                                    activeDock = EntryDockPanel.TO_ACCOUNT
                                } else {
                                    activeDock = EntryDockPanel.NONE
                                }
                            }
                        },
                        onClose = { activeDock = EntryDockPanel.NONE }
                    )
                }
            }
        }
    }

    // Quick "+ Add Subcategory" Dialog directly from Right Pane of Category Picker
    quickSubcategoryTarget?.let { parentCat ->
        var subName by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { quickSubcategoryTarget = null },
            title = { Text("Add Subcategory") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "Under \"${parentCat.name}\"",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    OutlinedTextField(
                        value = subName,
                        onValueChange = { if (it.length <= 30) subName = it },
                        label = { Text("Subcategory Name") },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("quick_subcategory_input")
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val cleaned = subName.trim()
                        if (cleaned.isNotEmpty()) {
                            val updatedSubs = (parentCat.subcategories + cleaned).distinct().take(30)
                            onSaveCategory(parentCat.copy(subcategories = updatedSubs))
                            categoryId = parentCat.id
                            selectedSubcategory = cleaned
                            quickSubcategoryTarget = null
                        }
                    },
                    modifier = Modifier.testTag("quick_subcategory_save")
                ) { Text("Add") }
            },
            dismissButton = {
                TextButton(onClick = { quickSubcategoryTarget = null }) { Text("Cancel") }
            }
        )
    }

    // Strict Monthly Budget Exceeded Blocking Dialog
    blockedBudgetViolation?.let { violation ->
        AlertDialog(
            onDismissRequest = { blockedBudgetViolation = null },
            icon = {
                Icon(
                    imageVector = Icons.Rounded.Block,
                    contentDescription = null,
                    tint = ledgerColors.expense,
                    modifier = Modifier.size(30.dp)
                )
            },
            title = {
                Text(
                    text = "Monthly Budget Limit Reached",
                    fontWeight = FontWeight.Bold
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = violation.buildUserMessage(),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        border = BorderStroke(1.dp, ledgerColors.cardBorder),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text("Budget", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                Text(violation.budget.categoryName, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text("Monthly Cap", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                Text(CurrencyFormatter.formatInr(violation.budget.limitPaise), fontFamily = JetBrainsMonoFamily, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text("Already Spent", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                Text(CurrencyFormatter.formatInr(violation.alreadySpentPaise), fontFamily = JetBrainsMonoFamily, fontSize = 12.sp)
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text("Allowed Remaining", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                Text(
                                    text = CurrencyFormatter.formatInr(violation.remainingPaise),
                                    fontFamily = JetBrainsMonoFamily,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = if (violation.remainingPaise > 0L) ledgerColors.positive else ledgerColors.expense
                                )
                            }
                        }
                    }
                }
            },
            confirmButton = {
                if (violation.remainingPaise > 0L) {
                    Button(
                        onClick = {
                            expression = CurrencyFormatter.paiseToInputString(violation.remainingPaise)
                            validationError = null
                            blockedBudgetViolation = null
                        },
                        modifier = Modifier.testTag("budget_blocked_use_remaining")
                    ) {
                        Text("Use ${CurrencyFormatter.formatInr(violation.remainingPaise)}")
                    }
                } else {
                    Button(
                        onClick = { blockedBudgetViolation = null },
                        modifier = Modifier.testTag("budget_blocked_ok")
                    ) {
                        Text("OK")
                    }
                }
            },
            dismissButton = {
                if (violation.remainingPaise > 0L) {
                    TextButton(onClick = { blockedBudgetViolation = null }) {
                        Text("Cancel")
                    }
                }
            }
        )
    }

    // Repeat / Installment Picker Dialog
    if (showRepeatDialog) {
        AlertDialog(
            onDismissRequest = { showRepeatDialog = false },
            title = { Text("Repeat / Installment") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    RepeatFrequency.entries.forEach { freq ->
                        val selected = repeatFrequency == freq
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = if (selected) accentColor.copy(alpha = 0.14f) else Color.Transparent,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    repeatFrequency = freq
                                    showRepeatDialog = false
                                }
                        ) {
                            Text(
                                text = freq.label,
                                style = MaterialTheme.typography.bodyLarge,
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
                                color = if (selected) accentColor else MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)
                            )
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showRepeatDialog = false }) { Text("Close") }
            }
        )
    }

    // Tag Dialog
    if (showTagDialog) {
        var draftTag by remember { mutableStateOf(tagText) }
        AlertDialog(
            onDismissRequest = { showTagDialog = false },
            title = { Text("Add Tag") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    if (savedTags.isNotEmpty()) {
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            items(savedTags) { preset ->
                                AssistChip(
                                    onClick = { draftTag = preset },
                                    label = { Text("#$preset") }
                                )
                            }
                        }
                    }
                    OutlinedTextField(
                        value = draftTag,
                        onValueChange = { if (it.length <= 24) draftTag = it },
                        label = { Text("Tag (e.g. Office, Trip, Family)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(onClick = {
                    tagText = draftTag.trim()
                    showTagDialog = false
                }) { Text("Apply") }
            },
            dismissButton = {
                Row {
                    if (tagText.isNotBlank()) {
                        TextButton(onClick = {
                            tagText = ""
                            showTagDialog = false
                        }) { Text("Clear", color = coralExpense) }
                    }
                    TextButton(onClick = { showTagDialog = false }) { Text("Cancel") }
                }
            }
        )
    }

    // Quick Bookmarks Picker Dialog
    if (showBookmarksDialog) {
        AlertDialog(
            onDismissRequest = { showBookmarksDialog = false },
            title = { Text("Bookmarks") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    OutlinedButton(
                        onClick = {
                            bookmarked = !bookmarked
                            showBookmarksDialog = false
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(if (bookmarked) "Unstar Current Entry" else "Bookmark Current Entry")
                    }
                    if (bookmarkedTransactions.isNotEmpty()) {
                        HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
                        Text("Fill from saved bookmark:", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        bookmarkedTransactions.take(6).forEach { bm ->
                            TextButton(
                                onClick = {
                                    selectedType = bm.transactionType
                                    expression = CurrencyFormatter.paiseToInputString(bm.amountPaise)
                                    accountId = bm.accountId
                                    toAccountId = bm.toAccountId.orEmpty()
                                    categoryId = bm.categoryId
                                    val splitIdx = bm.categoryName.indexOf(" / ")
                                    selectedSubcategory = if (splitIdx > 0) bm.categoryName.substring(splitIdx + 3) else null
                                    note = bm.note
                                    repeatFrequency = bm.repeatEnum
                                    showBookmarksDialog = false
                                }
                            ) {
                                Text("${bm.bookmarkTitle ?: bm.categoryName} • ${CurrencyFormatter.formatInr(bm.amountPaise)}")
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showBookmarksDialog = false }) { Text("Close") }
            }
        )
    }

    // Full Receipt Lightbox Dialog
    if (showReceiptPreview) {
        val file = ReceiptStorage.resolveReceiptFile(receiptUri)
        AlertDialog(
            onDismissRequest = { showReceiptPreview = false },
            title = { Text("Receipt Attachment") },
            text = {
                if (file != null) {
                    AsyncImage(
                        model = file,
                        contentDescription = "Full receipt preview",
                        contentScale = ContentScale.Fit,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(300.dp)
                            .clip(RoundedCornerShape(12.dp))
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    showReceiptPreview = false
                    photoPicker.launch(
                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                    )
                }) { Text("Replace") }
            },
            dismissButton = {
                Row {
                    TextButton(onClick = {
                        receiptUri = null
                        showReceiptPreview = false
                    }) { Text("Remove", color = coralExpense) }
                    TextButton(onClick = { showReceiptPreview = false }) { Text("Close") }
                }
            }
        )
    }

    // Delete Confirmation Dialog with Exact Balance Refund Explanation
    if (showDeleteConfirmDialog && existing != null && onDelete != null) {
        val origAmt = CurrencyFormatter.formatInr(existing.amountPaise)
        val origFromAcc = accounts.firstOrNull { it.id == existing.accountId }?.name ?: "Account"
        val origToAcc = existing.toAccountId?.let { id -> accounts.firstOrNull { it.id == id }?.name } ?: "Account"
        val refundExplanation = when (existing.transactionType) {
            TransactionType.EXPENSE -> "$origAmt will be returned to $origFromAcc immediately."
            TransactionType.INCOME -> "$origAmt will be deducted back from $origFromAcc."
            TransactionType.TRANSFER -> "$origAmt will be returned to $origFromAcc and deducted from $origToAcc."
        }
        AlertDialog(
            onDismissRequest = { if (!deleteInProgress) showDeleteConfirmDialog = false },
            title = { Text("Delete ${existing.transactionType.label}?") },
            text = {
                Text(
                    text = "Are you sure you want to delete this $origAmt entry?\n\n$refundExplanation",
                    style = MaterialTheme.typography.bodyMedium
                )
            },
            confirmButton = {
                TextButton(
                    enabled = !deleteInProgress,
                    onClick = {
                        deleteInProgress = true
                        showDeleteConfirmDialog = false
                        onDelete(existing)
                    },
                    modifier = Modifier.testTag("confirm_entry_delete_button")
                ) {
                    Text("Delete & Restore", color = coralExpense, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(
                    enabled = !deleteInProgress,
                    onClick = { showDeleteConfirmDialog = false }
                ) {
                    Text("Cancel")
                }
            }
        )
    }
}

@Composable
private fun BalanceImpactPreviewBar(
    existing: LedgerTransaction?,
    selectedType: TransactionType,
    amountPaise: Long,
    fromAccount: Account,
    toAccount: Account?
) {
    val ledgerColors = LocalLedgerColors.current

    // Calculate net effect if editing vs adding so projected balance is 100% exact
    fun oldEffectOn(accId: String): Long {
        if (existing == null) return 0L
        return when (existing.transactionType) {
            TransactionType.INCOME -> if (existing.accountId == accId) existing.amountPaise else 0L
            TransactionType.EXPENSE -> if (existing.accountId == accId) -existing.amountPaise else 0L
            TransactionType.TRANSFER -> when {
                existing.accountId == accId -> -existing.amountPaise
                existing.toAccountId == accId -> existing.amountPaise
                else -> 0L
            }
        }
    }

    val newEffectFrom = when (selectedType) {
        TransactionType.INCOME -> amountPaise
        TransactionType.EXPENSE -> -amountPaise
        TransactionType.TRANSFER -> -amountPaise
    }
    val baseFrom = fromAccount.balancePaise - oldEffectOn(fromAccount.id)
    val projectedFrom = baseFrom + newEffectFrom

    val accent = when {
        selectedType == TransactionType.EXPENSE && projectedFrom < 0L -> ledgerColors.warning
        selectedType == TransactionType.INCOME -> ledgerColors.income
        selectedType == TransactionType.EXPENSE -> ledgerColors.expense
        else -> ledgerColors.transfer
    }

    Surface(
        shape = RoundedCornerShape(10.dp),
        color = accent.copy(alpha = 0.10f),
        border = BorderStroke(1.dp, accent.copy(alpha = 0.30f)),
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 6.dp, bottom = 2.dp)
            .testTag("balance_impact_preview")
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            if (selectedType == TransactionType.TRANSFER && toAccount != null && toAccount.id != fromAccount.id) {
                val baseTo = toAccount.balancePaise - oldEffectOn(toAccount.id)
                val projectedTo = baseTo + amountPaise
                Text(
                    text = "${fromAccount.name}: ${CurrencyFormatter.formatInr(baseFrom)} → ${CurrencyFormatter.formatInr(projectedFrom)}",
                    fontFamily = JetBrainsMonoFamily,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Medium,
                    color = accent
                )
                Text(
                    text = "${toAccount.name}: ${CurrencyFormatter.formatInr(baseTo)} → ${CurrencyFormatter.formatInr(projectedTo)}",
                    fontFamily = JetBrainsMonoFamily,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Medium,
                    color = ledgerColors.income
                )
            } else {
                val deltaLabel = if (selectedType == TransactionType.INCOME) {
                    "+${CurrencyFormatter.formatInr(amountPaise)}"
                } else {
                    "-${CurrencyFormatter.formatInr(amountPaise)}"
                }
                Text(
                    text = "${fromAccount.name}: ${CurrencyFormatter.formatInr(baseFrom)} → ${CurrencyFormatter.formatInr(projectedFrom)} ($deltaLabel)",
                    fontFamily = JetBrainsMonoFamily,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = accent
                )
                if (selectedType == TransactionType.EXPENSE && projectedFrom < 0L) {
                    Text(
                        text = "Balance will go negative in ${fromAccount.name}",
                        style = MaterialTheme.typography.labelSmall,
                        color = ledgerColors.warning
                    )
                }
            }
        }
    }
}

@Composable
private fun UnderlineFormRow(
    label: String,
    value: String,
    trailingHint: String? = null,
    isFocused: Boolean,
    accentColor: Color,
    isMonospace: Boolean = false,
    testTag: String,
    onClick: () -> Unit
) {
    val ledgerColors = LocalLedgerColors.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(48.dp)
            .clickable(onClick = onClick)
            .testTag(testTag),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.width(78.dp)
        )
        Column(modifier = Modifier.weight(1f)) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = value,
                    fontFamily = if (isMonospace) JetBrainsMonoFamily else null,
                    fontWeight = if (isMonospace) FontWeight.SemiBold else FontWeight.Normal,
                    fontSize = if (isMonospace) 17.sp else 15.sp,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                if (!trailingHint.isNullOrBlank()) {
                    Text(
                        text = trailingHint,
                        fontFamily = JetBrainsMonoFamily,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = accentColor
                    )
                }
            }
            HorizontalDivider(
                thickness = if (isFocused) 2.dp else 1.dp,
                color = if (isFocused) accentColor else ledgerColors.cardBorder
            )
        }
    }
}

@Composable
private fun RealbyteAmountDock(
    accentColor: Color,
    showCalcBar: Boolean,
    hasOperator: Boolean,
    onToggleCalcBar: () -> Unit,
    onClose: () -> Unit,
    onAppend: (String) -> Unit,
    onBackspace: () -> Unit,
    onClear: () -> Unit,
    onEvaluate: () -> Unit,
    onDone: () -> Unit
) {
    val ledgerColors = LocalLedgerColors.current
    Column(modifier = Modifier.fillMaxWidth()) {
        // Black Realbyte Dock Header Bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(Color(0xFF111111))
                .padding(horizontal = 16.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "Amount",
                color = Color.White,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Medium
            )
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(
                    onClick = onToggleCalcBar,
                    modifier = Modifier
                        .size(36.dp)
                        .testTag("toggle_calc_bar")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Calculate,
                        contentDescription = "Calculator operators",
                        tint = if (showCalcBar) accentColor else Color.White
                    )
                }
                IconButton(
                    onClick = onClose,
                    modifier = Modifier
                        .size(36.dp)
                        .testTag("close_amount_dock")
                ) {
                    Icon(Icons.Rounded.Close, contentDescription = "Close keypad", tint = Color.White)
                }
            }
        }

        // Optional full Calculator Operator Bar (+ - × ÷ =)
        if (showCalcBar) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(MaterialTheme.colorScheme.surfaceContainerLow)
                    .height(44.dp)
            ) {
                listOf("+", "-", "×", "÷", "=").forEachIndexed { i, op ->
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .clickable {
                                if (op == "=") onEvaluate() else onAppend(op)
                            }
                            .testTag("calc_op_$op"),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = op,
                            fontFamily = JetBrainsMonoFamily,
                            fontSize = 20.sp,
                            fontWeight = FontWeight.Bold,
                            color = if (op == "=") accentColor else MaterialTheme.colorScheme.onSurface
                        )
                    }
                    if (i < 4) VerticalDivider(thickness = 0.5.dp, color = ledgerColors.cardBorder)
                }
            }
            HorizontalDivider(thickness = 0.5.dp, color = ledgerColors.cardBorder)
        }

        // Crisp 4x4 Grid Matching Screenshot 1
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(MaterialTheme.colorScheme.surface)
        ) {
            // Row 1: 1 | 2 | 3 | Backspace
            Row(modifier = Modifier.fillMaxWidth().height(56.dp)) {
                KeypadCell("1", onClick = { onAppend("1") }, modifier = Modifier.weight(1f))
                VerticalDivider(thickness = 0.5.dp, color = ledgerColors.cardBorder)
                KeypadCell("2", onClick = { onAppend("2") }, modifier = Modifier.weight(1f))
                VerticalDivider(thickness = 0.5.dp, color = ledgerColors.cardBorder)
                KeypadCell("3", onClick = { onAppend("3") }, modifier = Modifier.weight(1f))
                VerticalDivider(thickness = 0.5.dp, color = ledgerColors.cardBorder)
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .clickable(onClick = onBackspace)
                        .testTag("calc_key_backspace"),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.Backspace,
                        contentDescription = "Backspace",
                        modifier = Modifier.size(22.dp)
                    )
                }
            }
            HorizontalDivider(thickness = 0.5.dp, color = ledgerColors.cardBorder)

            // Row 2: 4 | 5 | 6 | -
            Row(modifier = Modifier.fillMaxWidth().height(56.dp)) {
                KeypadCell("4", onClick = { onAppend("4") }, modifier = Modifier.weight(1f))
                VerticalDivider(thickness = 0.5.dp, color = ledgerColors.cardBorder)
                KeypadCell("5", onClick = { onAppend("5") }, modifier = Modifier.weight(1f))
                VerticalDivider(thickness = 0.5.dp, color = ledgerColors.cardBorder)
                KeypadCell("6", onClick = { onAppend("6") }, modifier = Modifier.weight(1f))
                VerticalDivider(thickness = 0.5.dp, color = ledgerColors.cardBorder)
                KeypadCell(
                    label = if (showCalcBar) "+" else "-",
                    onClick = { onAppend(if (showCalcBar) "+" else "-") },
                    modifier = Modifier.weight(1f)
                )
            }
            HorizontalDivider(thickness = 0.5.dp, color = ledgerColors.cardBorder)

            // Row 3: 7 | 8 | 9 | Calc Toggle
            Row(modifier = Modifier.fillMaxWidth().height(56.dp)) {
                KeypadCell("7", onClick = { onAppend("7") }, modifier = Modifier.weight(1f))
                VerticalDivider(thickness = 0.5.dp, color = ledgerColors.cardBorder)
                KeypadCell("8", onClick = { onAppend("8") }, modifier = Modifier.weight(1f))
                VerticalDivider(thickness = 0.5.dp, color = ledgerColors.cardBorder)
                KeypadCell("9", onClick = { onAppend("9") }, modifier = Modifier.weight(1f))
                VerticalDivider(thickness = 0.5.dp, color = ledgerColors.cardBorder)
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .clickable(onClick = onToggleCalcBar)
                        .testTag("calc_key_mode"),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Calculate,
                        contentDescription = "Calculator mode",
                        tint = if (showCalcBar) accentColor else MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.size(22.dp)
                    )
                }
            }
            HorizontalDivider(thickness = 0.5.dp, color = ledgerColors.cardBorder)

            // Row 4: C | 0 | . | Done
            Row(modifier = Modifier.fillMaxWidth().height(56.dp)) {
                KeypadCell(
                    label = "C",
                    onClick = onClear,
                    textColor = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.weight(1f)
                )
                VerticalDivider(thickness = 0.5.dp, color = ledgerColors.cardBorder)
                KeypadCell("0", onClick = { onAppend("0") }, modifier = Modifier.weight(1f))
                VerticalDivider(thickness = 0.5.dp, color = ledgerColors.cardBorder)
                KeypadCell(".", onClick = { onAppend(".") }, modifier = Modifier.weight(1f))
                VerticalDivider(thickness = 0.5.dp, color = ledgerColors.cardBorder)
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .background(accentColor)
                        .clickable(onClick = onDone)
                        .testTag("entry_save_button"),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = if (hasOperator) "=" else "Done",
                        color = Color.White,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 16.sp
                    )
                }
            }
        }
    }
}

@Composable
private fun KeypadCell(
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    textColor: Color = MaterialTheme.colorScheme.onSurface
) {
    Box(
        modifier = modifier
            .fillMaxHeight()
            .clickable(onClick = onClick)
            .testTag("calc_key_$label"),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            fontFamily = JetBrainsMonoFamily,
            fontSize = 20.sp,
            fontWeight = FontWeight.Medium,
            color = textColor
        )
    }
}

@Composable
private fun RealbyteCategorySplitDock(
    categories: List<Category>,
    browsingCategoryId: String,
    selectedCategoryId: String,
    selectedSubcategory: String?,
    accentColor: Color,
    subcategoryEnabled: Boolean,
    onHighlightCategory: (Category) -> Unit,
    onSelectCategoryDirectly: (Category) -> Unit,
    onSelectSubcategory: (Category, String) -> Unit,
    onQuickAddSubcategory: (Category) -> Unit,
    onOpenCategoryEditor: () -> Unit,
    onClose: () -> Unit
) {
    val ledgerColors = LocalLedgerColors.current
    val activeCategory = categories.firstOrNull { it.id == browsingCategoryId } ?: categories.firstOrNull()

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .height(310.dp)
            .background(MaterialTheme.colorScheme.surface)
    ) {
        // Exact Screenshot 2 Black Header Bar: "Category" + Pencil Edit Icon + Close X
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(Color(0xFF111111))
                .padding(horizontal = 16.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "Category",
                color = Color.White,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Medium
            )
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(
                    onClick = onOpenCategoryEditor,
                    modifier = Modifier
                        .size(36.dp)
                        .testTag("edit_categories_pencil_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Edit,
                        contentDescription = "Edit categories and subcategories",
                        tint = Color.White
                    )
                }
                IconButton(
                    onClick = onClose,
                    modifier = Modifier
                        .size(36.dp)
                        .testTag("close_category_dock")
                ) {
                    Icon(Icons.Rounded.Close, contentDescription = "Close category picker", tint = Color.White)
                }
            }
        }

        // 2-Pane Split View: Left = Main Categories (with >), Right = Subcategories + Add Subcategory
        Row(modifier = Modifier.fillMaxSize()) {
            // Left Pane: Main Categories
            LazyColumn(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
            ) {
                items(categories, key = { it.id }) { cat ->
                    val isBrowsing = activeCategory?.id == cat.id
                    val catColor = Color(cat.colorHex)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(
                                if (isBrowsing) MaterialTheme.colorScheme.surfaceContainerLow
                                else MaterialTheme.colorScheme.surface
                            )
                            .clickable { onHighlightCategory(cat) }
                            .padding(horizontal = 12.dp, vertical = 13.dp)
                            .testTag("cat_left_${cat.id}"),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.weight(1f)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(26.dp)
                                    .clip(CircleShape)
                                    .background(catColor.copy(alpha = 0.16f)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = CategoryIcons.resolve(cat.iconKey),
                                    contentDescription = null,
                                    tint = catColor,
                                    modifier = Modifier.size(15.dp)
                                )
                            }
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = cat.name,
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = if (isBrowsing) FontWeight.SemiBold else FontWeight.Normal,
                                color = if (isBrowsing) accentColor else MaterialTheme.colorScheme.onSurface,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                            contentDescription = null,
                            tint = if (isBrowsing) accentColor else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    HorizontalDivider(thickness = 0.5.dp, color = ledgerColors.cardBorder)
                }
            }

            if (subcategoryEnabled) {
            VerticalDivider(thickness = 1.dp, color = ledgerColors.cardBorder)

            // Right Pane: Subcategories for highlighted category
            LazyColumn(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .background(MaterialTheme.colorScheme.surface)
            ) {
                if (activeCategory != null) {
                    // Option 1: Select parent category directly (without subcategory)
                    item(key = "parent_direct_${activeCategory.id}") {
                        val isSelectedDirect = selectedCategoryId == activeCategory.id && selectedSubcategory.isNullOrBlank()
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(if (isSelectedDirect) accentColor.copy(alpha = 0.08f) else Color.Transparent)
                                .clickable { onSelectCategoryDirectly(activeCategory) }
                                .padding(horizontal = 14.dp, vertical = 13.dp)
                                .testTag("cat_select_direct_${activeCategory.id}"),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = activeCategory.name,
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = if (isSelectedDirect) FontWeight.Bold else FontWeight.Medium,
                                color = if (isSelectedDirect) accentColor else MaterialTheme.colorScheme.onSurface
                            )
                        }
                        HorizontalDivider(thickness = 0.5.dp, color = ledgerColors.cardBorder)
                    }

                    // Existing Subcategories
                    items(activeCategory.subcategories, key = { "sub_${activeCategory.id}_$it" }) { sub ->
                        val isSubSelected = selectedCategoryId == activeCategory.id && selectedSubcategory == sub
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(if (isSubSelected) accentColor.copy(alpha = 0.1f) else Color.Transparent)
                                .clickable { onSelectSubcategory(activeCategory, sub) }
                                .padding(horizontal = 14.dp, vertical = 13.dp)
                                .testTag("cat_sub_${activeCategory.id}_$sub"),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = sub,
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = if (isSubSelected) FontWeight.Bold else FontWeight.Normal,
                                color = if (isSubSelected) accentColor else MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        HorizontalDivider(thickness = 0.5.dp, color = ledgerColors.cardBorder)
                    }

                    // Quick "+ Add Subcategory" Row right inside the right pane!
                    item(key = "add_sub_${activeCategory.id}") {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onQuickAddSubcategory(activeCategory) }
                                .padding(horizontal = 14.dp, vertical = 13.dp)
                                .testTag("quick_add_subcategory_row"),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Add,
                                contentDescription = null,
                                tint = accentColor,
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = "Add Subcategory",
                                style = MaterialTheme.typography.bodySmall,
                                fontWeight = FontWeight.SemiBold,
                                color = accentColor
                            )
                        }
                    }
                }
            }
            }
        }
    }
}

@Composable
private fun RealbyteAccountPickerDock(
    title: String,
    accounts: List<Account>,
    selectedId: String,
    accentColor: Color,
    onSelect: (Account) -> Unit,
    onClose: () -> Unit
) {
    val ledgerColors = LocalLedgerColors.current
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .height(290.dp)
            .background(MaterialTheme.colorScheme.surface)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(Color(0xFF111111))
                .padding(horizontal = 16.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = title,
                color = Color.White,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Medium
            )
            IconButton(onClick = onClose, modifier = Modifier.size(36.dp)) {
                Icon(Icons.Rounded.Close, contentDescription = "Close account picker", tint = Color.White)
            }
        }

        LazyColumn(modifier = Modifier.fillMaxSize()) {
            AccountGroup.entries.forEach { group ->
                val groupAccounts = accounts.filter { it.accountGroup == group }
                if (groupAccounts.isNotEmpty()) {
                    item(key = "pick_grp_${group.name}") {
                        Text(
                            text = group.label,
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(MaterialTheme.colorScheme.surfaceContainerLow)
                                .padding(horizontal = 14.dp, vertical = 6.dp)
                        )
                    }
                    items(groupAccounts, key = { "pick_acc_${it.id}" }) { acc ->
                        val isSelected = acc.id == selectedId
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(if (isSelected) accentColor.copy(alpha = 0.08f) else Color.Transparent)
                                .clickable { onSelect(acc) }
                                .padding(horizontal = 16.dp, vertical = 12.dp)
                                .testTag("pick_account_${acc.id}"),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = acc.name,
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                                color = if (isSelected) accentColor else MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = CurrencyFormatter.formatInr(acc.balancePaise, showDecimalsIfWhole = true),
                                fontFamily = JetBrainsMonoFamily,
                                fontSize = 13.sp,
                                color = if (acc.balancePaise < 0L) ledgerColors.expense else ledgerColors.income
                            )
                        }
                        HorizontalDivider(thickness = 0.5.dp, color = ledgerColors.cardBorder)
                    }
                }
            }
        }
    }
}

private fun appendCalcToken(current: String, token: String): String {
    if (current.length >= 24) return current
    val ops = setOf('+', '-', '×', '÷')
    val ch = token.first()
    if (ch in ops) {
        if (current.isEmpty()) return ""
        return if (current.last() in ops) current.dropLast(1) + token else current + token
    }
    if (ch == '.') {
        val lastNumber = current.takeLastWhile { it !in ops }
        if (lastNumber.contains('.')) return current
        return if (lastNumber.isEmpty()) "${current}0." else "$current."
    }
    return current + token
}
