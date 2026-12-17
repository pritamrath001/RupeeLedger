package com.example.viewmodel

import android.content.Context
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.local.LOCAL_USER_ID
import com.example.data.model.Account
import com.example.data.model.Category
import com.example.data.model.KhataEntry
import com.example.data.model.KhataEntryType
import com.example.data.model.KhataParty
import com.example.data.model.LedgerTransaction
import com.example.data.model.MonthlyBudget
import com.example.data.model.RecurringTemplate
import com.example.data.model.TransactionType
import com.example.data.repository.AppPreferencesRepository
import com.example.data.repository.LedgerRepository
import com.example.data.repository.LocalLedgerRepository
import com.example.data.repository.VaultFetchResult
import com.example.data.util.BudgetAlertNotifier
import com.example.data.util.BudgetAlertSummary
import com.example.data.util.BudgetEnforcementEngine
import com.example.data.util.BudgetExceededException
import com.example.data.util.BudgetViolation
import com.example.data.util.CurrencyFormatter
import com.example.data.util.ExportImportManager
import com.example.data.util.LedgerBackupBundle
import com.example.data.util.LedgerDateUtils
import com.example.data.util.ReceiptStorage
import com.example.data.util.YearMonthKey
import com.example.security.CloudVaultCipher
import com.example.security.VaultKeyMode
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.security.GeneralSecurityException

enum class MainTab { TRANSACTIONS, STATS, ACCOUNTS, MORE }
enum class TransactionSubTab { DAILY, CALENDAR, MONTHLY, SUMMARY }
enum class StatsPeriod { MONTHLY, ANNUAL }

data class SearchFilterState(
    val query: String = "",
    val type: TransactionType? = null,
    val categoryId: String? = null,
    val accountId: String? = null,
    val minAmountPaise: Long? = null,
    val maxAmountPaise: Long? = null,
    val startDateMillis: Long? = null,
    val endDateMillis: Long? = null
) {
    val isActive: Boolean
        get() = query.isNotBlank() || type != null || categoryId != null ||
            accountId != null || minAmountPaise != null || maxAmountPaise != null ||
            startDateMillis != null || endDateMillis != null
}

sealed interface LedgerDataState {
    data object Loading : LedgerDataState
    data class Ready(
        val accounts: List<Account>,
        val categories: List<Category>,
        val transactions: List<LedgerTransaction>,
        val budgets: List<MonthlyBudget>,
        val recurring: List<RecurringTemplate>,
        val khataParties: List<KhataParty> = emptyList(),
        val khataEntries: List<KhataEntry> = emptyList()
    ) : LedgerDataState
    data class Error(val message: String) : LedgerDataState
}

class LedgerViewModel(
    private val localRepository: LocalLedgerRepository,
    private val cloudRepository: LedgerRepository? = null,
    private val prefsRepository: AppPreferencesRepository? = null,
    private val appContext: Context? = null
) : ViewModel() {

    private val _selectedMonth = MutableStateFlow(YearMonthKey.current())
    val selectedMonth: StateFlow<YearMonthKey> = _selectedMonth.asStateFlow()

    private val _selectedTab = MutableStateFlow(MainTab.TRANSACTIONS)
    val selectedTab: StateFlow<MainTab> = _selectedTab.asStateFlow()

    private val _selectedSubTab = MutableStateFlow(TransactionSubTab.DAILY)
    val selectedSubTab: StateFlow<TransactionSubTab> = _selectedSubTab.asStateFlow()

    private val _selectedCalendarDay = MutableStateFlow<Int?>(LedgerDateUtils.dayOfMonth(System.currentTimeMillis()))
    val selectedCalendarDay: StateFlow<Int?> = _selectedCalendarDay.asStateFlow()

    private val _statsType = MutableStateFlow(TransactionType.EXPENSE)
    val statsType: StateFlow<TransactionType> = _statsType.asStateFlow()

    private val _statsPeriod = MutableStateFlow(StatsPeriod.MONTHLY)
    val statsPeriod: StateFlow<StatsPeriod> = _statsPeriod.asStateFlow()

    private val _searchFilter = MutableStateFlow(SearchFilterState())
    val searchFilter: StateFlow<SearchFilterState> = _searchFilter.asStateFlow()

    private val _messages = MutableSharedFlow<String>(extraBufferCapacity = 8)
    val messages: SharedFlow<String> = _messages.asSharedFlow()

    private val _budgetAlertPermissionSignal = MutableSharedFlow<Unit>(extraBufferCapacity = 2)
    val budgetAlertPermissionSignal: SharedFlow<Unit> = _budgetAlertPermissionSignal.asSharedFlow()

    private val _vaultPassphraseRequired = MutableStateFlow(false)
    val vaultPassphraseRequired: StateFlow<Boolean> = _vaultPassphraseRequired.asStateFlow()

    private val _vaultPassphraseError = MutableStateFlow<String?>(null)
    val vaultPassphraseError: StateFlow<String?> = _vaultPassphraseError.asStateFlow()

    private val _isUnlockingVault = MutableStateFlow(false)
    val isUnlockingVault: StateFlow<Boolean> = _isUnlockingVault.asStateFlow()

    private val _isInitialCloudSyncing = MutableStateFlow(false)
    val isInitialCloudSyncing: StateFlow<Boolean> = _isInitialCloudSyncing.asStateFlow()

    private val deletingTransactionIds = mutableSetOf<String>()
    private val backupMutex = Mutex()
    private var debouncedSyncJob: Job? = null
    @Volatile
    private var initialSyncDoneForUid: String? = null

    private val coreStreamsFlow = combine(
        localRepository.observeAccounts(),
        localRepository.observeCategories(),
        localRepository.observeTransactions(),
        localRepository.observeBudgets(),
        localRepository.observeRecurring()
    ) { accounts, categories, transactions, budgets, recurring ->
        LedgerDataState.Ready(
            accounts = accounts.sortedWith(compareBy<Account> { it.sortOrder }.thenBy { it.name.lowercase() }),
            categories = categories.sortedWith(compareBy<Category> { it.sortOrder }.thenBy { it.name.lowercase() }),
            transactions = transactions.sortedByDescending { it.occurredAtMillis },
            budgets = budgets.sortedBy { if (it.categoryId == MonthlyBudget.OVERALL_CATEGORY_ID) "" else it.categoryName.lowercase() },
            recurring = recurring.sortedBy { it.nextDueMillis }
        )
    }

    val dataState: StateFlow<LedgerDataState> = combine(
        coreStreamsFlow,
        localRepository.observeKhataParties(),
        localRepository.observeKhataEntries()
    ) { core, khataParties, khataEntries ->
        core.copy(
            khataParties = khataParties.sortedByDescending { it.updatedAtMillis },
            khataEntries = khataEntries.sortedByDescending { it.occurredAtMillis }
        ) as LedgerDataState
    }
        .flowOn(Dispatchers.Default)
        .catch { error ->
            if (error is CancellationException) throw error
            Log.w(TAG, "Error observing local ledger streams", error)
            emit(LedgerDataState.Error(error.message ?: "Unable to load your ledger data"))
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000L),
            initialValue = LedgerDataState.Loading
        )

    init {
        viewModelScope.launch {
            localRepository.seedDefaultsIfNeeded().onFailure { err ->
                Log.w(TAG, "Starter seeding failed: ${err.message}")
            }
            localRepository.processDueRecurringTransactions()
                .onSuccess { count ->
                    if (count > 0) {
                        val snapshot = localRepository.getBackupSnapshot()
                        val alerts = BudgetEnforcementEngine.evaluateMonthlyBudgetAlerts(
                            month = YearMonthKey.current(),
                            budgets = snapshot.budgets,
                            transactions = snapshot.transactions
                        )
                        val notified = triggerBudgetAlerts(alerts)
                        val baseMsg = if (count == 1) "Auto-posted 1 scheduled recurring transaction"
                        else "Auto-posted $count scheduled recurring transactions"
                        val fullMsg = if (notified.isNotEmpty()) "$baseMsg • ${notified.first().buildAlertTitle()}" else baseMsg
                        _messages.tryEmit(fullMsg)
                    }
                }
                .onFailure { err ->
                    Log.w(TAG, "Due recurring auto-post check failed: ${err.message}")
                }
        }
    }

    fun requestBudgetNotificationPermission() {
        _budgetAlertPermissionSignal.tryEmit(Unit)
    }

    private suspend fun triggerBudgetAlerts(
        alerts: List<BudgetAlertSummary>,
        forceNotify: Boolean = false
    ): List<BudgetAlertSummary> {
        if (alerts.isEmpty()) return emptyList()
        val alertsEnabled = prefsRepository?.getPreferencesOnce()?.budgetWarningNotificationsEnabled != false
        if (!alertsEnabled) return emptyList()
        val ctx = appContext ?: return emptyList()
        val notified = withContext(Dispatchers.IO) {
            BudgetAlertNotifier.notifyBudgetAlerts(ctx, alerts, forceNotifyIfAlreadyAlerted = forceNotify)
        }
        if (notified.isNotEmpty() && !BudgetAlertNotifier.hasNotificationPermission(ctx)) {
            _budgetAlertPermissionSignal.tryEmit(Unit)
        }
        return notified
    }

    // --- Navigation & View State ---

    fun selectTab(tab: MainTab) {
        _selectedTab.value = tab
    }

    fun selectSubTab(subTab: TransactionSubTab) {
        _selectedSubTab.value = subTab
    }

    fun previousMonth() {
        _selectedMonth.value = _selectedMonth.value.previous()
        _selectedCalendarDay.value = 1
    }

    fun nextMonth() {
        _selectedMonth.value = _selectedMonth.value.next()
        _selectedCalendarDay.value = 1
    }

    fun selectMonth(year: Int, month: Int) {
        _selectedMonth.value = YearMonthKey(year, month)
        _selectedCalendarDay.value = 1
    }

    fun selectCalendarDay(day: Int?) {
        _selectedCalendarDay.value = day
    }

    fun setStatsType(type: TransactionType) {
        if (type == TransactionType.INCOME || type == TransactionType.EXPENSE) {
            _statsType.value = type
        }
    }

    fun setStatsPeriod(period: StatsPeriod) {
        _statsPeriod.value = period
    }

    fun updateSearchFilter(filter: SearchFilterState) {
        _searchFilter.value = filter
    }

    fun clearSearchFilter() {
        _searchFilter.value = SearchFilterState()
    }

    // --- Transactions CRUD ---

    private fun accountNameFor(accountId: String?): String {
        if (accountId.isNullOrBlank()) return "Account"
        val ready = dataState.value as? LedgerDataState.Ready ?: return "Account"
        return ready.accounts.firstOrNull { it.id == accountId }?.name ?: "Account"
    }

    fun saveTransaction(
        original: LedgerTransaction?,
        draft: LedgerTransaction,
        createRecurringSchedule: Boolean,
        onBudgetBlocked: ((BudgetViolation) -> Unit)? = null,
        onDone: () -> Unit = {}
    ) {
        viewModelScope.launch {
            val prevTransactions = (dataState.value as? LedgerDataState.Ready)?.transactions
                ?: localRepository.getBackupSnapshot().transactions
            val result = if (original == null) {
                localRepository.addTransaction(draft, createRecurringSchedule)
            } else {
                localRepository.updateTransaction(original, draft)
            }
            result.onSuccess {
                val amt = CurrencyFormatter.formatInr(draft.amountPaise)
                val accName = accountNameFor(draft.accountId)
                val toAccName = accountNameFor(draft.toAccountId)
                val msg = if (original == null) {
                    when (draft.transactionType) {
                        TransactionType.INCOME -> "Added $amt to $accName"
                        TransactionType.EXPENSE -> "Deducted $amt from $accName"
                        TransactionType.TRANSFER -> "Transferred $amt: $accName → $toAccName"
                    }
                } else {
                    when (draft.transactionType) {
                        TransactionType.INCOME -> "Updated income ($amt in $accName) • Balance synced"
                        TransactionType.EXPENSE -> "Updated expense ($amt from $accName) • Balance synced"
                        TransactionType.TRANSFER -> "Updated transfer ($amt: $accName → $toAccName) • Balances synced"
                    }
                }
                var finalMsg = msg
                if (draft.transactionType == TransactionType.EXPENSE) {
                    val snapshot = localRepository.getBackupSnapshot()
                    val crossed = BudgetEnforcementEngine.findNewlyCrossedAlertsForExpense(
                        expense = draft,
                        budgets = snapshot.budgets,
                        previousTransactions = prevTransactions,
                        updatedTransactions = snapshot.transactions
                    )
                    if (crossed.isNotEmpty()) {
                        triggerBudgetAlerts(crossed)
                        finalMsg = "$msg • ${crossed.first().buildAlertTitle()}"
                    }
                }
                _messages.tryEmit(finalMsg)
                scheduleAutoCloudBackup()
                onDone()
            }.onFailure { err ->
                if (err is BudgetExceededException && onBudgetBlocked != null) {
                    onBudgetBlocked(err.violation)
                }
                _messages.tryEmit(err.message ?: "Failed to save transaction")
            }
        }
    }

    fun deleteTransaction(tx: LedgerTransaction, onDone: () -> Unit = {}) {
        if (tx.id.isBlank() || !deletingTransactionIds.add(tx.id)) return
        viewModelScope.launch {
            try {
                localRepository.deleteTransaction(tx)
                    .onSuccess { deleted ->
                        if (deleted != null) {
                            val amt = CurrencyFormatter.formatInr(deleted.amountPaise)
                            val accName = accountNameFor(deleted.accountId)
                            val toAccName = accountNameFor(deleted.toAccountId)
                            val msg = when (deleted.transactionType) {
                                TransactionType.EXPENSE -> "Deleted $amt expense • $amt returned to $accName"
                                TransactionType.INCOME -> "Deleted $amt income • $amt deducted from $accName"
                                TransactionType.TRANSFER -> "Deleted $amt transfer • Restored $accName & $toAccName"
                            }
                            _messages.tryEmit(msg)
                            scheduleAutoCloudBackup()
                        }
                        onDone()
                    }
                    .onFailure { err ->
                        _messages.tryEmit(err.message ?: "Failed to delete transaction")
                    }
            } finally {
                deletingTransactionIds.remove(tx.id)
            }
        }
    }

    fun recalculateAccountBalances() {
        viewModelScope.launch {
            localRepository.recalculateBalancesFromTransactions()
                .onSuccess { count ->
                    _messages.tryEmit("Recalculated live balances for $count accounts from all entries")
                    scheduleAutoCloudBackup()
                }
                .onFailure { err ->
                    _messages.tryEmit(err.message ?: "Failed to recalculate balances")
                }
        }
    }

    fun toggleBookmark(tx: LedgerTransaction) {
        viewModelScope.launch {
            val next = !tx.bookmarked
            val label = if (next) tx.note.ifBlank { tx.categoryName.ifBlank { tx.transactionType.label } }.take(40) else null
            localRepository.toggleBookmark(tx.id, next, label)
                .onSuccess {
                    _messages.tryEmit(if (next) "Saved to Bookmarks" else "Removed from Bookmarks")
                    scheduleAutoCloudBackup()
                }
                .onFailure { err ->
                    _messages.tryEmit(err.message ?: "Unable to update bookmark")
                }
        }
    }

    // --- Accounts CRUD ---

    fun saveAccount(account: Account, onDone: () -> Unit = {}) {
        viewModelScope.launch {
            localRepository.saveAccount(account)
                .onSuccess {
                    _messages.tryEmit(if (account.id.isBlank()) "Account added" else "Account updated")
                    scheduleAutoCloudBackup()
                    onDone()
                }
                .onFailure { err ->
                    _messages.tryEmit(err.message ?: "Failed to save account")
                }
        }
    }

    fun deleteAccount(accountId: String, onDone: () -> Unit = {}) {
        viewModelScope.launch {
            localRepository.deleteAccount(accountId)
                .onSuccess {
                    _messages.tryEmit("Account removed")
                    scheduleAutoCloudBackup()
                    onDone()
                }
                .onFailure { err ->
                    _messages.tryEmit(err.message ?: "Failed to delete account")
                }
        }
    }

    fun toggleAccountHidden(account: Account) {
        viewModelScope.launch {
            val nextHidden = !account.hidden
            localRepository.setAccountHidden(account.id, nextHidden)
                .onSuccess {
                    _messages.tryEmit(if (nextHidden) "${account.name} hidden" else "${account.name} visible")
                    scheduleAutoCloudBackup()
                }
                .onFailure { err ->
                    _messages.tryEmit(err.message ?: "Failed to update visibility")
                }
        }
    }

    fun reorderAccounts(orderedAccountIds: List<String>) {
        viewModelScope.launch {
            localRepository.updateAccountOrders(orderedAccountIds)
                .onSuccess { scheduleAutoCloudBackup() }
                .onFailure { err ->
                    _messages.tryEmit(err.message ?: "Failed to reorder accounts")
                }
        }
    }

    // --- Categories CRUD ---

    fun saveCategory(category: Category, onDone: () -> Unit = {}) {
        viewModelScope.launch {
            localRepository.saveCategory(category)
                .onSuccess {
                    _messages.tryEmit(if (category.id.isBlank()) "Category added" else "Category updated")
                    scheduleAutoCloudBackup()
                    onDone()
                }
                .onFailure { err ->
                    _messages.tryEmit(err.message ?: "Failed to save category")
                }
        }
    }

    fun deleteCategory(categoryId: String) {
        viewModelScope.launch {
            localRepository.deleteCategory(categoryId)
                .onSuccess {
                    _messages.tryEmit("Category deleted")
                    scheduleAutoCloudBackup()
                }
                .onFailure { err -> _messages.tryEmit(err.message ?: "Failed to delete category") }
        }
    }

    // --- Budgets CRUD ---

    fun saveBudget(budget: MonthlyBudget, onDone: () -> Unit = {}) {
        viewModelScope.launch {
            localRepository.saveBudget(budget)
                .onSuccess {
                    val targetMonth = YearMonthKey.fromKeyOrNull(budget.monthKey) ?: _selectedMonth.value
                    appContext?.let { ctx ->
                        if (budget.id.isNotBlank()) {
                            BudgetAlertNotifier.clearAlertStateForBudget(ctx, budget.id, targetMonth.keyString())
                        }
                    }
                    val alertsEnabled = prefsRepository?.getPreferencesOnce()?.budgetWarningNotificationsEnabled != false
                    if (alertsEnabled) {
                        _budgetAlertPermissionSignal.tryEmit(Unit)
                    }
                    val snapshot = localRepository.getBackupSnapshot()
                    val matchingAlerts = BudgetEnforcementEngine.evaluateMonthlyBudgetAlerts(
                        month = targetMonth,
                        budgets = snapshot.budgets,
                        transactions = snapshot.transactions
                    ).filter { alert ->
                        alert.budget.categoryId == budget.categoryId &&
                            alert.budget.categoryName == budget.categoryName
                    }
                    if (matchingAlerts.isNotEmpty()) {
                        triggerBudgetAlerts(matchingAlerts)
                        _messages.tryEmit("Monthly budget saved • ${matchingAlerts.first().buildAlertTitle()}")
                    } else {
                        _messages.tryEmit("Monthly budget saved")
                    }
                    scheduleAutoCloudBackup()
                    onDone()
                }
                .onFailure { err ->
                    _messages.tryEmit(err.message ?: "Failed to save budget")
                }
        }
    }

    fun deleteBudget(budgetId: String) {
        viewModelScope.launch {
            localRepository.deleteBudget(budgetId)
                .onSuccess {
                    _messages.tryEmit("Budget removed")
                    scheduleAutoCloudBackup()
                }
                .onFailure { err -> _messages.tryEmit(err.message ?: "Failed to remove budget") }
        }
    }

    // --- Recurring Templates ---

    fun saveRecurring(template: RecurringTemplate, onDone: () -> Unit = {}) {
        viewModelScope.launch {
            localRepository.saveRecurringTemplate(template)
                .onSuccess {
                    _messages.tryEmit("Recurring rule saved")
                    scheduleAutoCloudBackup()
                    onDone()
                }
                .onFailure { err ->
                    _messages.tryEmit(err.message ?: "Failed to save recurring rule")
                }
        }
    }

    fun toggleRecurringActive(template: RecurringTemplate) {
        viewModelScope.launch {
            localRepository.toggleRecurringActive(template.id, !template.active)
                .onSuccess { scheduleAutoCloudBackup() }
                .onFailure { err -> _messages.tryEmit(err.message ?: "Failed to update schedule") }
        }
    }

    fun postRecurringNow(template: RecurringTemplate) {
        viewModelScope.launch {
            val prevSnapshot = localRepository.getBackupSnapshot()
            val nowMonth = YearMonthKey.current()
            val prevAlertsByKey = BudgetEnforcementEngine.evaluateMonthlyBudgetAlerts(
                month = nowMonth,
                budgets = prevSnapshot.budgets,
                transactions = prevSnapshot.transactions
            ).associateBy { it.budget.id }

            localRepository.executeRecurringNow(template)
                .onSuccess {
                    var msg = "Posted ${template.title} & updated balance"
                    if (template.transactionType == TransactionType.EXPENSE) {
                        val afterSnapshot = localRepository.getBackupSnapshot()
                        val newlyCrossed = BudgetEnforcementEngine.evaluateMonthlyBudgetAlerts(
                            month = nowMonth,
                            budgets = afterSnapshot.budgets,
                            transactions = afterSnapshot.transactions
                        ).filter { afterAlert ->
                            val prevAlert = prevAlertsByKey[afterAlert.budget.id]
                            prevAlert == null || afterAlert.level.ordinal > prevAlert.level.ordinal
                        }
                        if (newlyCrossed.isNotEmpty()) {
                            triggerBudgetAlerts(newlyCrossed)
                            msg = "$msg • ${newlyCrossed.first().buildAlertTitle()}"
                        }
                    }
                    _messages.tryEmit(msg)
                    scheduleAutoCloudBackup()
                }
                .onFailure { err -> _messages.tryEmit(err.message ?: "Failed to post recurring entry") }
        }
    }

    fun deleteRecurring(templateId: String) {
        viewModelScope.launch {
            localRepository.deleteRecurringTemplate(templateId)
                .onSuccess {
                    _messages.tryEmit("Recurring rule deleted")
                    scheduleAutoCloudBackup()
                }
                .onFailure { err -> _messages.tryEmit(err.message ?: "Failed to delete rule") }
        }
    }

    // --- Khata Book CRUD ---

    fun saveKhataParty(
        party: KhataParty,
        openingAmountPaise: Long = 0L,
        openingEntryType: KhataEntryType = KhataEntryType.YOU_GAVE,
        onDone: (String) -> Unit = {}
    ) {
        viewModelScope.launch {
            localRepository.saveKhataParty(party, openingAmountPaise, openingEntryType)
                .onSuccess { partyId ->
                    _messages.tryEmit(
                        if (party.id.isBlank()) "Added ${party.name} to Khata Book"
                        else "Updated ${party.name}"
                    )
                    scheduleAutoCloudBackup()
                    onDone(partyId)
                }
                .onFailure { err ->
                    _messages.tryEmit(err.message ?: "Failed to save party")
                }
        }
    }

    fun deleteKhataParty(party: KhataParty, onDone: () -> Unit = {}) {
        viewModelScope.launch {
            localRepository.deleteKhataParty(party.id)
                .onSuccess {
                    _messages.tryEmit("Removed ${party.name} from Khata Book")
                    scheduleAutoCloudBackup()
                    onDone()
                }
                .onFailure { err ->
                    _messages.tryEmit(err.message ?: "Failed to remove party")
                }
        }
    }

    fun markKhataPartyReminded(partyId: String) {
        viewModelScope.launch {
            localRepository.markKhataPartyReminded(partyId)
                .onSuccess { scheduleAutoCloudBackup() }
        }
    }

    fun saveKhataEntry(
        entry: KhataEntry,
        alsoRecordAccountId: String? = null,
        partyName: String = "",
        onDone: () -> Unit = {}
    ) {
        viewModelScope.launch {
            val isNew = entry.id.isBlank()
            localRepository.saveKhataEntry(entry)
                .onSuccess {
                    val amt = CurrencyFormatter.formatInr(entry.amountPaise)
                    val baseMsg = if (isNew) {
                        "${entry.khataEntryType.label} $amt recorded"
                    } else {
                        "Updated Khata entry ($amt)"
                    }
                    if (isNew && !alsoRecordAccountId.isNullOrBlank()) {
                        val txType = if (entry.khataEntryType == KhataEntryType.YOU_GOT) {
                            TransactionType.INCOME
                        } else {
                            TransactionType.EXPENSE
                        }
                        val noteText = buildString {
                            append("Khata")
                            if (partyName.isNotBlank()) append(": $partyName")
                            if (entry.note.isNotBlank()) append(" • ${entry.note}")
                        }.take(240)
                        val linkedTx = LedgerTransaction(
                            userId = LOCAL_USER_ID,
                            type = txType.name,
                            amountPaise = entry.amountPaise,
                            accountId = alsoRecordAccountId,
                            categoryId = "",
                            categoryName = if (txType == TransactionType.INCOME) "Khata Collection" else "Khata Given",
                            note = noteText,
                            occurredAtMillis = entry.occurredAtMillis
                        )
                        localRepository.addTransaction(linkedTx, createRecurringSchedule = false)
                            .onSuccess {
                                _messages.tryEmit("$baseMsg & synced to ${accountNameFor(alsoRecordAccountId)}")
                            }
                            .onFailure {
                                _messages.tryEmit("$baseMsg (account sync skipped: ${it.message})")
                            }
                    } else {
                        _messages.tryEmit(baseMsg)
                    }
                    scheduleAutoCloudBackup()
                    onDone()
                }
                .onFailure { err ->
                    _messages.tryEmit(err.message ?: "Failed to save Khata entry")
                }
        }
    }

    fun deleteKhataEntry(entry: KhataEntry, onDone: () -> Unit = {}) {
        viewModelScope.launch {
            localRepository.deleteKhataEntry(entry)
                .onSuccess {
                    _messages.tryEmit("Khata entry deleted")
                    scheduleAutoCloudBackup()
                    onDone()
                }
                .onFailure { err ->
                    _messages.tryEmit(err.message ?: "Failed to delete Khata entry")
                }
        }
    }

    fun generateKhataCsvString(): String? {
        val state = dataState.value as? LedgerDataState.Ready ?: return null
        return ExportImportManager.buildKhataCsv(
            parties = state.khataParties,
            entries = state.khataEntries
        )
    }

    private suspend fun buildAuthoritativeBackupBundle(): LedgerBackupBundle {
        val rawSnapshot = localRepository.getBackupSnapshot()
        val prefs = prefsRepository?.getPreferencesOnce()
        return if (prefs != null) {
            rawSnapshot.copy(
                mainCurrency = prefs.mainCurrency,
                subCurrency = prefs.subCurrency,
                savedTags = prefs.savedTags,
                startScreen = prefs.startScreen,
                exportedAtMillis = System.currentTimeMillis()
            )
        } else {
            rawSnapshot
        }
    }

    private suspend fun applyRestoredPreferences(bundle: LedgerBackupBundle) {
        val repo = prefsRepository ?: return
        val hasPrefs = !bundle.mainCurrency.isNullOrBlank() ||
            !bundle.subCurrency.isNullOrBlank() ||
            !bundle.savedTags.isNullOrEmpty() ||
            !bundle.startScreen.isNullOrBlank()
        if (!hasPrefs) return
        repo.updatePreferences { current ->
            val nextMain = bundle.mainCurrency ?: current.mainCurrency
            val nextSub = bundle.subCurrency ?: current.subCurrency
            val nextTags = bundle.savedTags ?: current.savedTags
            val nextStart = bundle.startScreen ?: current.startScreen
            CurrencyFormatter.applyCurrencySettings(nextMain, nextSub)
            current.copy(
                mainCurrency = nextMain,
                subCurrency = nextSub,
                savedTags = nextTags,
                startScreen = nextStart
            )
        }
    }

    fun scheduleAutoCloudBackup() {
        val repo = prefsRepository
        debouncedSyncJob?.cancel()
        debouncedSyncJob = viewModelScope.launch {
            withContext(NonCancellable) {
                repo?.setPendingCloudSync(true)
            }
            delay(450L)
            flushBackupNow(forceEvenIfNotPending = true)
        }
    }

    suspend fun flushBackupNow(forceEvenIfNotPending: Boolean = false): Boolean {
        val cloud = cloudRepository ?: return false
        val user = Firebase.auth.currentUser ?: return false
        val uid = user.uid
        if (uid.isBlank()) return false

        // Never overwrite another user's cloud data before their initial restore finishes!
        if (initialSyncDoneForUid != uid || _vaultPassphraseRequired.value) {
            return false
        }

        val prefs = prefsRepository?.getPreferencesOnce()
        if (prefs != null) {
            if (!prefs.googleAutoBackupEnabled) return false
            if (!forceEvenIfNotPending && !prefs.pendingCloudSync) return false
        }

        return backupMutex.withLock {
            try {
                val bundle = buildAuthoritativeBackupBundle()
                appContext?.let { ctx ->
                    val json = ExportImportManager.buildJsonBackup(bundle)
                    ReceiptStorage.saveLocalAutoBackupSnapshot(ctx, json)
                }
                val customPass = prefsRepository?.getDecryptedVaultPassphrase()
                val email = user.email.orEmpty().ifBlank { prefs?.registeredBackupEmail.orEmpty() }
                val res = withContext(NonCancellable) {
                    cloud.uploadEncryptedVault(
                        userId = uid,
                        email = email,
                        customPassphrase = customPass,
                        bundle = bundle
                    )
                }
                res.onSuccess {
                    val now = System.currentTimeMillis()
                    withContext(NonCancellable) {
                        prefsRepository?.markCloudSynced(uid, email, now)
                    }
                }.onFailure { err ->
                    Log.w(TAG, "Auto E2EE cloud sync failed: ${err.message}")
                }
                res.isSuccess
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w(TAG, "Error flushing cloud backup: ${e.message}")
                false
            }
        }
    }

    fun generateCsvString(): String? {
        val state = dataState.value as? LedgerDataState.Ready ?: return null
        return ExportImportManager.buildFullLedgerCsv(
            accounts = state.accounts,
            transactions = state.transactions
        )
    }

    fun generateJsonBackupString(): String? {
        val state = dataState.value as? LedgerDataState.Ready ?: return null
        return ExportImportManager.buildJsonBackup(
            LedgerBackupBundle(
                accounts = state.accounts,
                categories = state.categories,
                transactions = state.transactions,
                budgets = state.budgets,
                recurring = state.recurring,
                khataParties = state.khataParties,
                khataEntries = state.khataEntries
            )
        )
    }

    suspend fun generateFormattedJsonLedgerString(): String? {
        val bundle = buildAuthoritativeBackupBundle()
        return withContext(Dispatchers.Default) {
            ExportImportManager.buildJsonBackup(bundle)
        }
    }

    suspend fun generateEncryptedJsonBackupString(
        userId: String?,
        email: String?,
        customPassphrase: String?
    ): String? {
        val bundle = buildAuthoritativeBackupBundle()
        val rawJson = ExportImportManager.buildJsonBackup(bundle)
        val uid = userId?.takeIf { it.isNotBlank() } ?: LOCAL_USER_ID
        val cleanEmail = email.orEmpty()
        return withContext(Dispatchers.Default) {
            CloudVaultCipher.encryptBackupFileEnvelope(
                plaintextJson = rawJson,
                userId = uid,
                email = cleanEmail,
                customPassphrase = customPassphrase
            )
        }
    }

    fun importJsonBackup(
        rawJson: String,
        userId: String? = null,
        email: String? = null,
        customPassphrase: String? = null
    ) {
        viewModelScope.launch {
            val isEncrypted = CloudVaultCipher.isEncryptedBackupEnvelope(rawJson)
            val plaintextJson = if (isEncrypted) {
                val uid = userId?.takeIf { it.isNotBlank() } ?: LOCAL_USER_ID
                val cleanEmail = email.orEmpty()
                try {
                    withContext(Dispatchers.Default) {
                        CloudVaultCipher.decryptBackupFileEnvelope(
                            rawEnvelope = rawJson,
                            userId = uid,
                            email = cleanEmail,
                            customPassphrase = customPassphrase
                        )
                    }
                } catch (_: GeneralSecurityException) {
                    _messages.tryEmit("Unable to decrypt backup — sign in with the matching email account and Secret Vault Passphrase")
                    return@launch
                } catch (err: Exception) {
                    _messages.tryEmit("Corrupted encrypted backup file: ${err.message}")
                    return@launch
                }
            } else {
                rawJson
            }

            val parsed = ExportImportManager.parseJsonBackup(plaintextJson, LOCAL_USER_ID)
            parsed.onFailure { err ->
                _messages.tryEmit("Invalid JSON file: ${err.message}")
                return@launch
            }
            val bundle = parsed.getOrThrow()
            if (bundle.accounts.isEmpty() &&
                bundle.transactions.isEmpty() &&
                bundle.categories.isEmpty() &&
                bundle.budgets.isEmpty() &&
                bundle.recurring.isEmpty() &&
                bundle.khataParties.isEmpty() &&
                bundle.khataEntries.isEmpty()
            ) {
                _messages.tryEmit("No ledger accounts, transactions, or Khata entries found in JSON file")
                return@launch
            }
            localRepository.restoreBackup(bundle)
                .onSuccess { count ->
                    applyRestoredPreferences(bundle)
                    val snapshot = localRepository.getBackupSnapshot()
                    val currentAlerts = BudgetEnforcementEngine.evaluateMonthlyBudgetAlerts(
                        month = YearMonthKey.current(),
                        budgets = snapshot.budgets,
                        transactions = snapshot.transactions
                    )
                    triggerBudgetAlerts(currentAlerts)
                    val summary = if (isEncrypted) {
                        "Decrypted & restored $count records from backup"
                    } else {
                        "Imported ${bundle.accounts.size} accounts & ${bundle.transactions.size} transactions from JSON"
                    }
                    _messages.tryEmit(summary)
                    scheduleAutoCloudBackup()
                }
                .onFailure { err ->
                    _messages.tryEmit(err.message ?: "JSON import failed")
                }
        }
    }

    fun importExcelCsv(rawCsv: String) {
        viewModelScope.launch {
            val parsed = ExportImportManager.parseLedgerCsv(rawCsv)
            parsed.onFailure { err ->
                _messages.tryEmit("Could not read CSV file: ${err.message}")
                return@launch
            }
            val result = parsed.getOrThrow()
            if (result.accounts.isEmpty() && result.transactions.isEmpty()) {
                _messages.tryEmit("No valid accounts or transactions found in selected CSV file")
                return@launch
            }
            localRepository.importLedgerCsv(result)
                .onSuccess { (accCount, txCount) ->
                    val snapshot = localRepository.getBackupSnapshot()
                    val currentAlerts = BudgetEnforcementEngine.evaluateMonthlyBudgetAlerts(
                        month = YearMonthKey.current(),
                        budgets = snapshot.budgets,
                        transactions = snapshot.transactions
                    )
                    triggerBudgetAlerts(currentAlerts)
                    val summary = when {
                        accCount > 0 && txCount > 0 -> "Imported $accCount accounts & $txCount transactions from CSV"
                        accCount > 0 -> "Imported $accCount accounts from CSV"
                        else -> "Imported $txCount transactions from Excel/CSV"
                    }
                    _messages.tryEmit(summary)
                    scheduleAutoCloudBackup()
                }
                .onFailure { err ->
                    _messages.tryEmit(err.message ?: "CSV import failed")
                }
        }
    }

    fun backupToGoogleCloud(
        userId: String,
        email: String = "",
        customPassphrase: String? = null,
        silent: Boolean = false,
        onSuccess: (Long) -> Unit = {}
    ) {
        val cloud = cloudRepository ?: run {
            if (!silent) _messages.tryEmit("Encrypted cloud vault service unavailable")
            return
        }
        viewModelScope.launch {
            backupMutex.withLock {
                val bundle = buildAuthoritativeBackupBundle()
                val resolvedEmail = Firebase.auth.currentUser?.email?.takeIf { it.isNotBlank() } ?: email
                cloud.uploadEncryptedVault(
                    userId = userId,
                    email = resolvedEmail,
                    customPassphrase = customPassphrase,
                    bundle = bundle
                )
                    .onSuccess { count ->
                        val now = System.currentTimeMillis()
                        prefsRepository?.markCloudSynced(userId, resolvedEmail, now)
                        initialSyncDoneForUid = userId
                        onSuccess(now)
                        if (!silent) {
                            val modeLabel = if (!customPassphrase.isNullOrBlank()) "Zero-Knowledge Vault" else "E2E Encrypted Vault"
                            _messages.tryEmit("$modeLabel synced ($count items • AES-256-GCM)")
                        }
                    }
                    .onFailure { err ->
                        if (!silent) {
                            _messages.tryEmit(err.message ?: "Encrypted cloud sync failed")
                        } else {
                            Log.w(TAG, "Background E2EE cloud sync failed: ${err.message}")
                        }
                    }
            }
        }
    }

    /**
     * Authoritative login/startup sync for the signed-in email account:
     * 1. Enforces strict account isolation (if another email was signed in previously on this phone,
     *    wipes old local data before loading the newly logged-in email's cloud backup).
     * 2. Always fetches the cloud backup for this email so entries from any phone appear immediately.
     * 3. If this device had unsynced offline entries for the SAME account, safely merges both sides
     *    and pushes the combined ledger back to cloud.
     */
    fun performInitialEmailLoginSync(
        userId: String,
        email: String = "",
        customPassphrase: String? = null,
        onSynced: (Long) -> Unit = {},
        onFinished: () -> Unit = {}
    ) {
        val cloud = cloudRepository ?: run {
            initialSyncDoneForUid = userId
            onFinished()
            return
        }
        if (initialSyncDoneForUid == userId) {
            onFinished()
            return
        }
        viewModelScope.launch {
            _isInitialCloudSyncing.value = true
            try {
                val prefs = prefsRepository?.getPreferencesOnce()
                val prevUid = prefs?.lastSyncedUserId.orEmpty()
                val switchedAccount = prevUid.isNotBlank() && prevUid != userId
                if (switchedAccount) {
                    // Wipe previous user's local records so accounts never mix or overwrite each other
                    localRepository.completeReset()
                    prefsRepository?.clearCloudSessionState()
                } else {
                    localRepository.seedDefaultsIfNeeded()
                }

                val localSnapshot = localRepository.getBackupSnapshot()
                val isFreshLocalLedger = localSnapshot.transactions.isEmpty() &&
                    localSnapshot.budgets.isEmpty() &&
                    localSnapshot.recurring.isEmpty() &&
                    localSnapshot.khataParties.isEmpty() &&
                    localSnapshot.khataEntries.isEmpty() &&
                    localSnapshot.accounts.all { it.balancePaise == 0L } &&
                    localSnapshot.accounts.size <= 3

                val effectiveCustomPass = if (switchedAccount) null else customPassphrase
                when (val result = cloud.fetchEncryptedVault(userId, email, effectiveCustomPass)) {
                    is VaultFetchResult.NeedsPassphrase -> {
                        _vaultPassphraseError.value = null
                        _vaultPassphraseRequired.value = true
                        return@launch
                    }
                    is VaultFetchResult.WrongPassphrase -> {
                        _vaultPassphraseError.value = "Saved vault key did not match. Please enter your Secret Vault Passphrase."
                        _vaultPassphraseRequired.value = true
                        return@launch
                    }
                    is VaultFetchResult.Error -> {
                        // Network offline or transient error: keep local data safe and allow retry on next change
                        Log.w(TAG, "Initial cloud sync fetch error: ${result.message}")
                        initialSyncDoneForUid = userId
                        return@launch
                    }
                    is VaultFetchResult.Restored -> {
                        val cloudBundle = result.bundle
                        val hasPendingLocal = !switchedAccount && (prefs?.pendingCloudSync == true) && !isFreshLocalLedger
                        val cloudCount = cloudBundle.accounts.size +
                            cloudBundle.categories.size +
                            cloudBundle.transactions.size +
                            cloudBundle.budgets.size +
                            cloudBundle.recurring.size +
                            cloudBundle.khataParties.size +
                            cloudBundle.khataEntries.size

                        if (cloudCount > 0) {
                            if (hasPendingLocal) {
                                // Merge same-user offline entries with cloud entries so nothing is lost on any device
                                localRepository.mergeWithCloudBackup(cloudBundle)
                                    .onSuccess { count ->
                                        applyRestoredPreferences(cloudBundle)
                                        val now = System.currentTimeMillis()
                                        initialSyncDoneForUid = userId
                                        val merged = buildAuthoritativeBackupBundle()
                                        cloud.uploadEncryptedVault(userId, email, effectiveCustomPass, merged)
                                        prefsRepository?.markCloudSynced(userId, email, now)
                                        onSynced(now)
                                        if (cloudBundle.transactions.isNotEmpty()) {
                                            _messages.tryEmit("Synced offline & cloud entries ($count records)")
                                        }
                                    }
                            } else {
                                // Authoritative cloud restore (fresh install, switched account, or new entries from another phone)
                                localRepository.restoreBackup(cloudBundle, replaceExisting = true)
                                    .onSuccess { count ->
                                        applyRestoredPreferences(cloudBundle)
                                        val now = System.currentTimeMillis()
                                        initialSyncDoneForUid = userId
                                        if (result.migratedFromLegacy) {
                                            cloud.uploadEncryptedVault(userId, email, effectiveCustomPass, cloudBundle)
                                        }
                                        prefsRepository?.markCloudSynced(userId, email, now)
                                        onSynced(now)
                                        if (cloudBundle.transactions.isNotEmpty() || cloudBundle.accounts.any { it.balancePaise != 0L }) {
                                            _messages.tryEmit("Loaded ${cloudBundle.transactions.size} entries for ${email.ifBlank { "your account" }} ($count total records)")
                                        }
                                    }
                            }
                            return@launch
                        }
                    }
                    VaultFetchResult.Empty -> Unit
                }

                // Cloud vault is empty (brand-new email account): mark owner & upload initial snapshot
                initialSyncDoneForUid = userId
                backupMutex.withLock {
                    val initialBundle = buildAuthoritativeBackupBundle()
                    cloud.uploadEncryptedVault(userId, email, effectiveCustomPass, initialBundle)
                        .onSuccess {
                            val now = System.currentTimeMillis()
                            prefsRepository?.markCloudSynced(userId, email, now)
                            onSynced(now)
                        }
                }
            } finally {
                _isInitialCloudSyncing.value = false
                onFinished()
            }
        }
    }

    /**
     * Backward-compatible alias for manual/connect sync actions.
     */
    fun syncOnGoogleConnect(
        userId: String,
        email: String = "",
        customPassphrase: String? = null,
        silent: Boolean = true,
        onSynced: (Long) -> Unit = {},
        onFinished: () -> Unit = {}
    ) {
        performInitialEmailLoginSync(
            userId = userId,
            email = email,
            customPassphrase = customPassphrase,
            onSynced = onSynced,
            onFinished = onFinished
        )
    }

    fun restoreFromGoogleCloud(
        userId: String,
        email: String = "",
        customPassphrase: String? = null
    ) {
        val cloud = cloudRepository ?: run {
            _messages.tryEmit("Encrypted cloud vault service unavailable")
            return
        }
        viewModelScope.launch {
            when (val result = cloud.fetchEncryptedVault(userId, email, customPassphrase)) {
                is VaultFetchResult.NeedsPassphrase -> {
                    _vaultPassphraseError.value = null
                    _vaultPassphraseRequired.value = true
                }
                is VaultFetchResult.WrongPassphrase -> {
                    _vaultPassphraseError.value = "Incorrect Secret Vault Passphrase. Please enter it to decrypt your cloud vault."
                    _vaultPassphraseRequired.value = true
                }
                is VaultFetchResult.Empty -> {
                    _messages.tryEmit("No encrypted cloud backup found for this email account yet")
                }
                is VaultFetchResult.Error -> {
                    _messages.tryEmit(result.message)
                }
                is VaultFetchResult.Restored -> {
                    val bundle = result.bundle
                    if (bundle.accounts.isEmpty() && bundle.transactions.isEmpty() && bundle.categories.isEmpty()) {
                        _messages.tryEmit("No encrypted cloud backup found for this email account yet")
                        return@launch
                    }
                    localRepository.restoreBackup(bundle, replaceExisting = true)
                        .onSuccess { count ->
                            applyRestoredPreferences(bundle)
                            initialSyncDoneForUid = userId
                            val now = System.currentTimeMillis()
                            prefsRepository?.markCloudSynced(userId, email, now)
                            if (result.migratedFromLegacy) {
                                cloud.uploadEncryptedVault(userId, email, customPassphrase, bundle)
                            }
                            _messages.tryEmit("Restored ${bundle.transactions.size} entries ($count total records) from email backup")
                        }
                        .onFailure { err ->
                            _messages.tryEmit(err.message ?: "Local restore failed")
                        }
                }
            }
        }
    }

    fun unlockCloudVaultWithPassphrase(
        userId: String,
        email: String,
        passphrase: String,
        onUnlocked: (String) -> Unit
    ) {
        val cloud = cloudRepository ?: return
        val clean = passphrase.trim()
        if (clean.length < 6) {
            _vaultPassphraseError.value = "Enter your full Secret Vault Passphrase (at least 6 characters)."
            return
        }
        viewModelScope.launch {
            _isUnlockingVault.value = true
            _vaultPassphraseError.value = null
            try {
                when (val result = cloud.fetchEncryptedVault(userId, email, clean)) {
                    is VaultFetchResult.Restored -> {
                        localRepository.restoreBackup(result.bundle, replaceExisting = true)
                            .onSuccess { count ->
                                applyRestoredPreferences(result.bundle)
                                initialSyncDoneForUid = userId
                                val now = System.currentTimeMillis()
                                prefsRepository?.markCloudSynced(userId, email, now)
                                _vaultPassphraseRequired.value = false
                                _vaultPassphraseError.value = null
                                onUnlocked(clean)
                                _messages.tryEmit("Vault unlocked! Decrypted & restored $count records")
                            }
                            .onFailure { err ->
                                _vaultPassphraseError.value = err.message ?: "Failed to save decrypted records"
                            }
                    }
                    is VaultFetchResult.WrongPassphrase -> {
                        _vaultPassphraseError.value = "Wrong passphrase or recovery key. Please check and try again."
                    }
                    is VaultFetchResult.Error -> {
                        _vaultPassphraseError.value = result.message
                    }
                    VaultFetchResult.Empty, is VaultFetchResult.NeedsPassphrase -> {
                        _vaultPassphraseError.value = "Unable to unlock vault with this passphrase."
                    }
                }
            } finally {
                _isUnlockingVault.value = false
            }
        }
    }

    fun dismissVaultPassphrasePrompt() {
        _vaultPassphraseRequired.value = false
        _vaultPassphraseError.value = null
        initialSyncDoneForUid = Firebase.auth.currentUser?.uid
    }

    fun resetContentsOnly(onDone: () -> Unit = {}) {
        viewModelScope.launch {
            localRepository.resetContentsOnly()
                .onSuccess {
                    _messages.tryEmit("Transactions, budgets & repeat rules cleared; accounts & categories kept")
                    scheduleAutoCloudBackup()
                    onDone()
                }
                .onFailure { err ->
                    _messages.tryEmit(err.message ?: "Reset failed")
                }
        }
    }

    fun completeReset(onDone: () -> Unit = {}) {
        viewModelScope.launch {
            localRepository.completeReset()
                .onSuccess {
                    _messages.tryEmit("Complete reset finished — fresh starter ledger ready")
                    scheduleAutoCloudBackup()
                    onDone()
                }
                .onFailure { err ->
                    _messages.tryEmit(err.message ?: "Complete reset failed")
                }
        }
    }

    fun prepareForSignOut(onReadyToSignOut: () -> Unit) {
        viewModelScope.launch {
            withContext(NonCancellable) {
                debouncedSyncJob?.cancel()
                // Guarantee latest entries are saved to current email cloud vault before signing out
                flushBackupNow(forceEvenIfNotPending = true)
                initialSyncDoneForUid = null
                localRepository.completeReset()
                prefsRepository?.clearCloudSessionState()
            }
            onReadyToSignOut()
        }
    }

    fun postNotice(message: String) {
        _messages.tryEmit(message)
    }

    private companion object {
        const val TAG = "LedgerVM"
    }
}
