package com.example.data.repository

import androidx.room.withTransaction
import com.example.data.local.LOCAL_USER_ID
import com.example.data.local.RupeeLedgerDatabase
import com.example.data.local.toEntity
import com.example.data.model.Account
import com.example.data.model.AccountGroup
import com.example.data.model.Category
import com.example.data.model.DefaultCatalog
import com.example.data.model.KhataEntry
import com.example.data.model.KhataEntryType
import com.example.data.model.KhataParty
import com.example.data.model.LedgerTransaction
import com.example.data.model.MonthlyBudget
import com.example.data.model.RecurringTemplate
import com.example.data.model.RepeatFrequency
import com.example.data.model.TransactionType
import com.example.data.util.BudgetEnforcementEngine
import com.example.data.util.BudgetExceededException
import com.example.data.util.CsvImportedRow
import com.example.data.util.CsvLedgerImportResult
import com.example.data.util.LedgerBackupBundle
import com.example.data.util.LedgerDateUtils
import com.example.security.DeviceKeystoreCipher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import java.util.UUID

class LocalLedgerRepository(
    private val database: RupeeLedgerDatabase
) {
    private val dao = database.ledgerDao()

    fun observeAccounts(): Flow<List<Account>> =
        dao.observeAccounts()
            .map { list ->
                list.map { it.toModel() }.sortedWith(compareBy({ it.sortOrder }, { it.name.lowercase() }))
            }
            .flowOn(Dispatchers.Default)

    fun observeCategories(): Flow<List<Category>> =
        dao.observeCategories()
            .map { list ->
                list.map { it.toModel() }.sortedWith(compareBy({ it.sortOrder }, { it.name.lowercase() }))
            }
            .flowOn(Dispatchers.Default)

    fun observeTransactions(): Flow<List<LedgerTransaction>> =
        dao.observeTransactions()
            .map { list -> list.map { it.toModel() } }
            .flowOn(Dispatchers.Default)

    fun observeBudgets(): Flow<List<MonthlyBudget>> =
        dao.observeBudgets()
            .map { list -> list.map { it.toModel() } }
            .flowOn(Dispatchers.Default)

    fun observeRecurring(): Flow<List<RecurringTemplate>> =
        dao.observeRecurring()
            .map { list -> list.map { it.toModel() } }
            .flowOn(Dispatchers.Default)

    fun observeKhataParties(): Flow<List<KhataParty>> =
        dao.observeKhataParties()
            .map { list -> list.map { it.toModel() }.sortedByDescending { it.updatedAtMillis } }
            .flowOn(Dispatchers.Default)

    fun observeKhataEntries(): Flow<List<KhataEntry>> =
        dao.observeKhataEntries()
            .map { list -> list.map { it.toModel() }.sortedByDescending { it.occurredAtMillis } }
            .flowOn(Dispatchers.Default)

    suspend fun seedDefaultsIfNeeded(): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            database.withTransaction {
                if (dao.countAccounts() == 0 && dao.countCategories() == 0) {
                    val starterAccs = DefaultCatalog.starterAccounts(LOCAL_USER_ID)
                        .map { (id, acc) -> acc.toEntity(resolvedId = id) }
                    val starterCats = DefaultCatalog.starterCategories(LOCAL_USER_ID)
                        .map { (id, cat) -> cat.toEntity(resolvedId = id) }
                    dao.upsertAccounts(starterAccs)
                    dao.upsertCategories(starterCats)
                } else {
                    // Transparently upgrade any pre-existing plaintext rows to Android Keystore AES-256-GCM
                    migrateUnencryptedRowsLocked()
                }
            }
        }
    }

    private suspend fun migrateUnencryptedRowsLocked() {
        val unencryptedAccounts = dao.getAllAccountsOnce().filter {
            (it.name.isNotEmpty() && !DeviceKeystoreCipher.isEncrypted(it.name)) ||
                (!it.note.isNullOrEmpty() && !DeviceKeystoreCipher.isEncrypted(it.note))
        }
        if (unencryptedAccounts.isNotEmpty()) {
            dao.upsertAccounts(unencryptedAccounts.map { it.toModel().toEntity(resolvedId = it.id) })
        }

        val unencryptedCategories = dao.getAllCategoriesOnce().filter {
            (it.name.isNotEmpty() && !DeviceKeystoreCipher.isEncrypted(it.name)) ||
                (it.subcategoriesJson.isNotEmpty() && !DeviceKeystoreCipher.isEncrypted(it.subcategoriesJson))
        }
        if (unencryptedCategories.isNotEmpty()) {
            dao.upsertCategories(unencryptedCategories.map { it.toModel().toEntity(resolvedId = it.id) })
        }

        val unencryptedTxs = dao.getAllTransactionsOnce().filter {
            (it.categoryName.isNotEmpty() && !DeviceKeystoreCipher.isEncrypted(it.categoryName)) ||
                (it.note.isNotEmpty() && !DeviceKeystoreCipher.isEncrypted(it.note)) ||
                (!it.bookmarkTitle.isNullOrEmpty() && !DeviceKeystoreCipher.isEncrypted(it.bookmarkTitle)) ||
                (!it.receiptUri.isNullOrEmpty() && !DeviceKeystoreCipher.isEncrypted(it.receiptUri))
        }
        if (unencryptedTxs.isNotEmpty()) {
            dao.upsertTransactions(unencryptedTxs.map { it.toModel().toEntity(resolvedId = it.id) })
        }

        val unencryptedBudgets = dao.getAllBudgetsOnce().filter {
            it.categoryName.isNotEmpty() && !DeviceKeystoreCipher.isEncrypted(it.categoryName)
        }
        if (unencryptedBudgets.isNotEmpty()) {
            dao.upsertBudgets(unencryptedBudgets.map { it.toModel().toEntity(resolvedId = it.id) })
        }

        val unencryptedRecurring = dao.getAllRecurringOnce().filter {
            (it.title.isNotEmpty() && !DeviceKeystoreCipher.isEncrypted(it.title)) ||
                (it.categoryName.isNotEmpty() && !DeviceKeystoreCipher.isEncrypted(it.categoryName)) ||
                (it.note.isNotEmpty() && !DeviceKeystoreCipher.isEncrypted(it.note))
        }
        if (unencryptedRecurring.isNotEmpty()) {
            dao.upsertRecurringList(unencryptedRecurring.map { it.toModel().toEntity(resolvedId = it.id) })
        }
    }

    // --- Atomic Double-Entry Transactions ---

    suspend fun addTransaction(
        transaction: LedgerTransaction,
        createRecurringSchedule: Boolean = false
    ): Result<Unit> = runCatching {
        require(transaction.amountPaise in 1L..999_999_999_999L) { "Amount must be greater than ${com.example.data.util.CurrencyFormatter.symbol}0" }
        require(transaction.accountId.isNotBlank()) { "Please select an account" }
        val type = transaction.transactionType
        if (type == TransactionType.TRANSFER) {
            require(!transaction.toAccountId.isNullOrBlank()) { "Please select destination account" }
            require(transaction.toAccountId != transaction.accountId) { "From and To accounts must differ" }
        }

        val id = transaction.id.ifBlank { "tx_${UUID.randomUUID().toString().replace("-", "").take(16)}" }
        database.withTransaction {
            require(dao.getAccountById(transaction.accountId) != null) {
                "Selected account no longer exists. Please choose Cash or Bank."
            }
            if (type == TransactionType.TRANSFER) {
                val destId = transaction.toAccountId.orEmpty()
                require(dao.getAccountById(destId) != null) {
                    "Destination account no longer exists."
                }
            }
            if (type == TransactionType.EXPENSE) {
                val allBudgets = dao.getAllBudgetsOnce().map { it.toModel() }
                if (allBudgets.isNotEmpty()) {
                    val allTxs = dao.getAllTransactionsOnce().map { it.toModel() }
                    val violation = BudgetEnforcementEngine.findBudgetViolation(
                        draft = transaction,
                        original = null,
                        budgets = allBudgets,
                        transactions = allTxs
                    )
                    if (violation != null) {
                        throw BudgetExceededException(violation)
                    }
                }
            }
            dao.upsertTransaction(transaction.toEntity(resolvedId = id))
            computeAccountDeltas(type, transaction.amountPaise, transaction.accountId, transaction.toAccountId)
                .forEach { (accId, delta) ->
                    if (delta != 0L) dao.incrementAccountBalance(accId, delta)
                }

            if (createRecurringSchedule && transaction.repeatEnum != RepeatFrequency.NONE) {
                val recId = "rec_${UUID.randomUUID().toString().replace("-", "").take(16)}"
                val nextDue = LedgerDateUtils.advanceByFrequency(
                    transaction.occurredAtMillis,
                    transaction.repeatEnum
                )
                val template = RecurringTemplate(
                    id = recId,
                    userId = LOCAL_USER_ID,
                    title = transaction.note.ifBlank { transaction.categoryName.ifBlank { type.label } }.take(60),
                    type = type.name,
                    amountPaise = transaction.amountPaise,
                    accountId = transaction.accountId,
                    toAccountId = transaction.toAccountId,
                    categoryId = transaction.categoryId,
                    categoryName = transaction.categoryName,
                    note = transaction.note,
                    frequency = transaction.repeatEnum.name,
                    nextDueMillis = nextDue,
                    active = true
                )
                dao.upsertRecurring(template.toEntity(resolvedId = recId))
            }
        }
    }

    suspend fun updateTransaction(
        original: LedgerTransaction,
        updated: LedgerTransaction
    ): Result<Unit> = runCatching {
        require(original.id.isNotBlank()) { "Transaction ID required" }
        require(updated.amountPaise in 1L..999_999_999_999L) { "Amount must be greater than ${com.example.data.util.CurrencyFormatter.symbol}0" }
        require(updated.accountId.isNotBlank()) { "Please select an account" }
        val newType = updated.transactionType
        if (newType == TransactionType.TRANSFER) {
            require(!updated.toAccountId.isNullOrBlank()) { "Destination account required" }
            require(updated.toAccountId != updated.accountId) { "From and To accounts must differ" }
        }

        database.withTransaction {
            val authoritativeOriginal = dao.getTransactionById(original.id)?.toModel() ?: original
            require(dao.getAccountById(updated.accountId) != null) {
                "Selected account no longer exists."
            }
            if (newType == TransactionType.TRANSFER) {
                val destId = updated.toAccountId.orEmpty()
                require(dao.getAccountById(destId) != null) {
                    "Destination account no longer exists."
                }
            }
            if (newType == TransactionType.EXPENSE) {
                val allBudgets = dao.getAllBudgetsOnce().map { it.toModel() }
                if (allBudgets.isNotEmpty()) {
                    val allTxs = dao.getAllTransactionsOnce().map { it.toModel() }
                    val violation = BudgetEnforcementEngine.findBudgetViolation(
                        draft = updated,
                        original = authoritativeOriginal,
                        budgets = allBudgets,
                        transactions = allTxs
                    )
                    if (violation != null) {
                        throw BudgetExceededException(violation)
                    }
                }
            }

            dao.upsertTransaction(updated.toEntity(resolvedId = original.id))
            val netDeltas = mutableMapOf<String, Long>()
            computeAccountDeltas(
                authoritativeOriginal.transactionType,
                authoritativeOriginal.amountPaise,
                authoritativeOriginal.accountId,
                authoritativeOriginal.toAccountId
            ).forEach { (accId, delta) ->
                netDeltas[accId] = (netDeltas[accId] ?: 0L) - delta
            }
            computeAccountDeltas(
                newType,
                updated.amountPaise,
                updated.accountId,
                updated.toAccountId
            ).forEach { (accId, delta) ->
                netDeltas[accId] = (netDeltas[accId] ?: 0L) + delta
            }
            netDeltas.forEach { (accId, delta) ->
                if (delta != 0L && accId.isNotBlank()) {
                    dao.incrementAccountBalance(accId, delta)
                }
            }
        }
    }

    /**
     * Atomically deletes the transaction and restores the exact amount back to the affected account(s).
     * Returns the authoritative deleted transaction if removed, or null if already deleted (preventing double refunds).
     */
    suspend fun deleteTransaction(transaction: LedgerTransaction): Result<LedgerTransaction?> = runCatching {
        require(transaction.id.isNotBlank()) { "Transaction ID required" }
        var deletedTx: LedgerTransaction? = null
        database.withTransaction {
            val stored = dao.getTransactionById(transaction.id)?.toModel() ?: return@withTransaction
            val removedRows = dao.deleteTransaction(stored.id)
            if (removedRows <= 0) return@withTransaction

            computeAccountDeltas(
                stored.transactionType,
                stored.amountPaise,
                stored.accountId,
                stored.toAccountId
            ).forEach { (accId, delta) ->
                if (delta != 0L && accId.isNotBlank()) {
                    dao.incrementAccountBalance(accId, -delta)
                }
            }
            deletedTx = stored
        }
        deletedTx
    }

    suspend fun toggleBookmark(
        transactionId: String,
        bookmarked: Boolean,
        bookmarkTitle: String?
    ): Result<Unit> = runCatching {
        val encryptedTitle = DeviceKeystoreCipher.encryptNullable(
            bookmarkTitle?.trim()?.take(60)?.ifEmpty { null }
        )
        dao.updateBookmark(transactionId, bookmarked, encryptedTitle)
    }

    // --- Accounts CRUD ---

    suspend fun saveAccount(account: Account): Result<Unit> = runCatching {
        val trimmed = account.name.trim()
        require(trimmed.isNotEmpty() && trimmed.length <= 60) { "Account name must be 1-60 characters" }
        val id = account.id.ifBlank { "acc_${UUID.randomUUID().toString().replace("-", "").take(16)}" }
        dao.upsertAccount(account.copy(name = trimmed).toEntity(resolvedId = id))
    }

    suspend fun setAccountHidden(accountId: String, hidden: Boolean): Result<Unit> = runCatching {
        dao.setAccountHidden(accountId, hidden)
    }

    suspend fun updateAccountOrders(orderedAccountIds: List<String>): Result<Unit> = runCatching {
        database.withTransaction {
            orderedAccountIds.forEachIndexed { index, accId ->
                if (accId.isNotBlank()) {
                    dao.updateAccountOrder(accId, index.toLong().coerceIn(0L, 10000L))
                }
            }
        }
    }

    suspend fun deleteAccount(accountId: String): Result<Unit> = runCatching {
        dao.deleteAccount(accountId)
    }

    /**
     * Recomputes every account's balance strictly from all recorded Income, Expense, and Transfer entries.
     */
    suspend fun recalculateBalancesFromTransactions(): Result<Int> = runCatching {
        var updatedCount = 0
        database.withTransaction {
            val accounts = dao.getAllAccountsOnce()
            val transactions = dao.getAllTransactionsOnce().map { it.toModel() }
            val computedBalances = mutableMapOf<String, Long>()
            accounts.forEach { computedBalances[it.id] = 0L }

            transactions.forEach { tx ->
                computeAccountDeltas(
                    type = tx.transactionType,
                    amountPaise = tx.amountPaise,
                    accountId = tx.accountId,
                    toAccountId = tx.toAccountId
                ).forEach { (accId, delta) ->
                    if (accId in computedBalances) {
                        computedBalances[accId] = (computedBalances[accId] ?: 0L) + delta
                    }
                }
            }

            accounts.forEach { acc ->
                val exactBalance = computedBalances[acc.id] ?: 0L
                dao.setAccountBalance(acc.id, exactBalance)
                updatedCount++
            }
        }
        updatedCount
    }

    // --- Categories CRUD ---

    suspend fun saveCategory(category: Category): Result<Unit> = runCatching {
        val trimmed = category.name.trim()
        require(trimmed.isNotEmpty() && trimmed.length <= 40) { "Category name must be 1-40 characters" }
        val id = category.id.ifBlank { "cat_${UUID.randomUUID().toString().replace("-", "").take(16)}" }
        dao.upsertCategory(category.copy(name = trimmed).toEntity(resolvedId = id))
    }

    suspend fun deleteCategory(categoryId: String): Result<Unit> = runCatching {
        dao.deleteCategory(categoryId)
    }

    // --- Budgets CRUD ---

    suspend fun saveBudget(budget: MonthlyBudget): Result<Unit> = runCatching {
        require(budget.limitPaise in 1L..999_999_999_999L) { "Budget limit must be greater than ${com.example.data.util.CurrencyFormatter.symbol}0" }
        val id = budget.id.ifBlank { "bgt_${UUID.randomUUID().toString().replace("-", "").take(16)}" }
        dao.upsertBudget(budget.toEntity(resolvedId = id))
    }

    suspend fun deleteBudget(budgetId: String): Result<Unit> = runCatching {
        dao.deleteBudget(budgetId)
    }

    // --- Recurring CRUD ---

    suspend fun saveRecurringTemplate(template: RecurringTemplate): Result<Unit> = runCatching {
        require(template.amountPaise in 1L..999_999_999_999L) { "Amount must be greater than ${com.example.data.util.CurrencyFormatter.symbol}0" }
        val id = template.id.ifBlank { "rec_${UUID.randomUUID().toString().replace("-", "").take(16)}" }
        dao.upsertRecurring(template.toEntity(resolvedId = id))
    }

    suspend fun toggleRecurringActive(templateId: String, active: Boolean): Result<Unit> = runCatching {
        dao.setRecurringActive(templateId, active)
    }

    suspend fun executeRecurringNow(template: RecurringTemplate): Result<Unit> = runCatching {
        database.withTransaction {
            val txId = "tx_${UUID.randomUUID().toString().replace("-", "").take(16)}"
            val tx = LedgerTransaction(
                id = txId,
                userId = LOCAL_USER_ID,
                type = template.type,
                amountPaise = template.amountPaise,
                accountId = template.accountId,
                toAccountId = template.toAccountId,
                categoryId = template.categoryId,
                categoryName = template.categoryName,
                note = template.note.ifBlank { template.title },
                occurredAtMillis = System.currentTimeMillis(),
                repeatFrequency = template.frequency,
                bookmarked = false
            )
            dao.upsertTransaction(tx.toEntity(resolvedId = txId))
            computeAccountDeltas(
                template.transactionType,
                template.amountPaise,
                template.accountId,
                template.toAccountId
            ).forEach { (accId, delta) ->
                if (delta != 0L) dao.incrementAccountBalance(accId, delta)
            }
            val nextDue = LedgerDateUtils.advanceByFrequency(
                maxOf(template.nextDueMillis, System.currentTimeMillis()),
                template.repeatEnum
            )
            dao.updateRecurringNextDue(template.id, nextDue)
        }
    }

    /**
     * Automatically posts all active recurring schedules whose nextDueMillis <= nowMillis,
     * updates account balances atomically, and advances each rule's nextDueMillis.
     */
    suspend fun processDueRecurringTransactions(
        nowMillis: Long = System.currentTimeMillis()
    ): Result<Int> = runCatching {
        var postedCount = 0
        database.withTransaction {
            val dueRules = dao.getActiveDueRecurringOnce(nowMillis)
            dueRules.forEach { entity ->
                val template = entity.toModel()
                val freq = template.repeatEnum
                if (freq == RepeatFrequency.NONE) return@forEach

                var scheduledDue = template.nextDueMillis
                var iterations = 0
                val maxCatchUpCycles = 12

                while (scheduledDue <= nowMillis && iterations < maxCatchUpCycles) {
                    val txId = "tx_rec_${UUID.randomUUID().toString().replace("-", "").take(14)}"
                    val tx = LedgerTransaction(
                        id = txId,
                        userId = LOCAL_USER_ID,
                        type = template.type,
                        amountPaise = template.amountPaise,
                        accountId = template.accountId,
                        toAccountId = template.toAccountId,
                        categoryId = template.categoryId,
                        categoryName = template.categoryName,
                        note = template.note.ifBlank { template.title },
                        occurredAtMillis = scheduledDue,
                        repeatFrequency = template.frequency,
                        bookmarked = false
                    )
                    dao.upsertTransaction(tx.toEntity(resolvedId = txId))
                    computeAccountDeltas(
                        template.transactionType,
                        template.amountPaise,
                        template.accountId,
                        template.toAccountId
                    ).forEach { (accId, delta) ->
                        if (delta != 0L && accId.isNotBlank()) {
                            dao.incrementAccountBalance(accId, delta)
                        }
                    }
                    postedCount++
                    iterations++
                    val advanced = LedgerDateUtils.advanceByFrequency(scheduledDue, freq)
                    if (advanced <= scheduledDue) break
                    scheduledDue = advanced
                }

                // Ensure next due date is strictly in the future if more than 12 cycles were overdue
                while (scheduledDue <= nowMillis) {
                    val advanced = LedgerDateUtils.advanceByFrequency(scheduledDue, freq)
                    if (advanced <= scheduledDue) break
                    scheduledDue = advanced
                }
                dao.updateRecurringNextDue(template.id, scheduledDue)
            }
        }
        postedCount
    }

    suspend fun deleteRecurringTemplate(templateId: String): Result<Unit> = runCatching {
        dao.deleteRecurring(templateId)
    }

    // --- Khata Book CRUD ---

    suspend fun saveKhataParty(
        party: KhataParty,
        openingAmountPaise: Long = 0L,
        openingEntryType: KhataEntryType = KhataEntryType.YOU_GAVE
    ): Result<String> = runCatching {
        require(party.name.trim().isNotEmpty()) { "Party name is required" }
        val now = System.currentTimeMillis()
        val id = party.id.ifBlank { "khp_${UUID.randomUUID().toString().replace("-", "").take(14)}" }
        val resolved = party.copy(
            id = id,
            createdAtMillis = if (party.id.isBlank()) now else party.createdAtMillis.coerceAtLeast(1L),
            updatedAtMillis = now
        )
        database.withTransaction {
            dao.upsertKhataParty(resolved.toEntity(resolvedId = id))
            if (party.id.isBlank() && openingAmountPaise > 0L) {
                val entryId = "khe_${UUID.randomUUID().toString().replace("-", "").take(14)}"
                val openingEntry = KhataEntry(
                    id = entryId,
                    userId = LOCAL_USER_ID,
                    partyId = id,
                    entryType = openingEntryType.name,
                    amountPaise = openingAmountPaise,
                    note = "Opening Balance",
                    paymentMode = "Udhar / Credit",
                    occurredAtMillis = now
                )
                dao.upsertKhataEntry(openingEntry.toEntity(resolvedId = entryId))
            }
        }
        id
    }

    suspend fun deleteKhataParty(partyId: String): Result<Unit> = runCatching {
        database.withTransaction {
            dao.deleteKhataEntriesForParty(partyId)
            dao.deleteKhataParty(partyId)
        }
    }

    suspend fun markKhataPartyReminded(partyId: String, remindedMillis: Long = System.currentTimeMillis()): Result<Unit> = runCatching {
        dao.updateKhataPartyReminded(partyId, remindedMillis)
    }

    suspend fun saveKhataEntry(entry: KhataEntry): Result<Unit> = runCatching {
        require(entry.partyId.isNotBlank()) { "Select a Khata party" }
        require(entry.amountPaise in 1L..999_999_999_999L) { "Amount must be greater than ${com.example.data.util.CurrencyFormatter.symbol}0" }
        val id = entry.id.ifBlank { "khe_${UUID.randomUUID().toString().replace("-", "").take(14)}" }
        val now = System.currentTimeMillis()
        database.withTransaction {
            require(dao.getKhataPartyById(entry.partyId) != null) { "Khata party not found" }
            dao.upsertKhataEntry(entry.toEntity(resolvedId = id))
            dao.touchKhataPartyUpdated(entry.partyId, maxOf(now, entry.occurredAtMillis))
        }
    }

    suspend fun deleteKhataEntry(entry: KhataEntry): Result<Unit> = runCatching {
        database.withTransaction {
            dao.deleteKhataEntry(entry.id)
            dao.touchKhataPartyUpdated(entry.partyId, System.currentTimeMillis())
        }
    }

    // --- Backup Restore, Excel CSV Import & Reset ---

    suspend fun restoreBackup(bundle: LedgerBackupBundle, replaceExisting: Boolean = false): Result<Int> = runCatching {
        var count = 0
        database.withTransaction {
            if (replaceExisting) {
                dao.deleteAllTransactions()
                dao.deleteAllBudgets()
                dao.deleteAllRecurring()
                dao.deleteAllAccounts()
                dao.deleteAllCategories()
                dao.deleteAllKhataEntries()
                dao.deleteAllKhataParties()
            }
            if (bundle.accounts.isNotEmpty()) {
                dao.upsertAccounts(bundle.accounts.map { it.toEntity(it.id.ifBlank { "acc_${UUID.randomUUID().toString().take(12)}" }) })
                count += bundle.accounts.size
            }
            if (bundle.categories.isNotEmpty()) {
                dao.upsertCategories(bundle.categories.map { it.toEntity(it.id.ifBlank { "cat_${UUID.randomUUID().toString().take(12)}" }) })
                count += bundle.categories.size
            }
            if (bundle.transactions.isNotEmpty()) {
                dao.upsertTransactions(bundle.transactions.map { it.toEntity(it.id.ifBlank { "tx_${UUID.randomUUID().toString().take(12)}" }) })
                count += bundle.transactions.size
            }
            if (bundle.budgets.isNotEmpty()) {
                dao.upsertBudgets(bundle.budgets.map { it.toEntity(it.id.ifBlank { "bgt_${UUID.randomUUID().toString().take(12)}" }) })
                count += bundle.budgets.size
            }
            if (bundle.recurring.isNotEmpty()) {
                dao.upsertRecurringList(bundle.recurring.map { it.toEntity(it.id.ifBlank { "rec_${UUID.randomUUID().toString().take(12)}" }) })
                count += bundle.recurring.size
            }
            if (bundle.khataParties.isNotEmpty()) {
                dao.upsertKhataParties(bundle.khataParties.map { it.toEntity(it.id.ifBlank { "khp_${UUID.randomUUID().toString().take(12)}" }) })
                count += bundle.khataParties.size
            }
            if (bundle.khataEntries.isNotEmpty()) {
                dao.upsertKhataEntries(bundle.khataEntries.map { it.toEntity(it.id.ifBlank { "khe_${UUID.randomUUID().toString().take(12)}" }) })
                count += bundle.khataEntries.size
            }
        }
        count
    }

    suspend fun getBackupSnapshot(): LedgerBackupBundle = withContext(Dispatchers.IO) {
        val accounts = dao.getAllAccountsOnce().map { it.toModel() }
            .sortedWith(compareBy<Account> { it.sortOrder }.thenBy { it.name.lowercase() })
        val categories = dao.getAllCategoriesOnce().map { it.toModel() }
            .sortedWith(compareBy<Category> { it.sortOrder }.thenBy { it.name.lowercase() })
        val transactions = dao.getAllTransactionsOnce().map { it.toModel() }
            .sortedByDescending { it.occurredAtMillis }
        val budgets = dao.getAllBudgetsOnce().map { it.toModel() }
        val recurring = dao.getAllRecurringOnce().map { it.toModel() }
        val khataParties = dao.getAllKhataPartiesOnce().map { it.toModel() }
            .sortedByDescending { it.updatedAtMillis }
        val khataEntries = dao.getAllKhataEntriesOnce().map { it.toModel() }
            .sortedByDescending { it.occurredAtMillis }
        LedgerBackupBundle(
            accounts = accounts,
            categories = categories,
            transactions = transactions,
            budgets = budgets,
            recurring = recurring,
            khataParties = khataParties,
            khataEntries = khataEntries,
            exportedAtMillis = System.currentTimeMillis()
        )
    }

    /**
     * Merges a cloud backup with local Room records by ID when the same account has
     * unsynced offline edits, ensuring entries created on any device are preserved,
     * and recalculates live account balances from the merged transaction history when needed.
     */
    suspend fun mergeWithCloudBackup(cloudBundle: LedgerBackupBundle): Result<Int> = runCatching {
        var total = 0
        database.withTransaction {
            val localAccounts = dao.getAllAccountsOnce().map { it.toModel() }
            val localCategories = dao.getAllCategoriesOnce().map { it.toModel() }
            val localTxs = dao.getAllTransactionsOnce().map { it.toModel() }
            val localBudgets = dao.getAllBudgetsOnce().map { it.toModel() }
            val localRecurring = dao.getAllRecurringOnce().map { it.toModel() }
            val localKhataParties = dao.getAllKhataPartiesOnce().map { it.toModel() }
            val localKhataEntries = dao.getAllKhataEntriesOnce().map { it.toModel() }

            val mergedAccounts = linkedMapOf<String, Account>().apply {
                cloudBundle.accounts.forEach { put(it.id, it) }
                localAccounts.forEach { put(it.id, it) }
            }.values.toList()

            val mergedCategories = linkedMapOf<String, Category>().apply {
                cloudBundle.categories.forEach { put(it.id, it) }
                localCategories.forEach { put(it.id, it) }
            }.values.toList()

            val mergedTxs = linkedMapOf<String, LedgerTransaction>().apply {
                cloudBundle.transactions.forEach { put(it.id, it) }
                localTxs.forEach { put(it.id, it) }
            }.values.toList()

            val mergedBudgets = linkedMapOf<String, MonthlyBudget>().apply {
                cloudBundle.budgets.forEach { put(it.id, it) }
                localBudgets.forEach { put(it.id, it) }
            }.values.toList()

            val mergedRecurring = linkedMapOf<String, RecurringTemplate>().apply {
                cloudBundle.recurring.forEach { put(it.id, it) }
                localRecurring.forEach { put(it.id, it) }
            }.values.toList()

            val mergedKhataParties = linkedMapOf<String, KhataParty>().apply {
                cloudBundle.khataParties.forEach { put(it.id, it) }
                localKhataParties.forEach { put(it.id, it) }
            }.values.toList()

            val mergedKhataEntries = linkedMapOf<String, KhataEntry>().apply {
                cloudBundle.khataEntries.forEach { put(it.id, it) }
                localKhataEntries.forEach { put(it.id, it) }
            }.values.toList()

            if (mergedAccounts.isNotEmpty()) {
                dao.upsertAccounts(mergedAccounts.map { it.toEntity(resolvedId = it.id) })
                total += mergedAccounts.size
            }
            if (mergedCategories.isNotEmpty()) {
                dao.upsertCategories(mergedCategories.map { it.toEntity(resolvedId = it.id) })
                total += mergedCategories.size
            }
            if (mergedTxs.isNotEmpty()) {
                dao.upsertTransactions(mergedTxs.map { it.toEntity(resolvedId = it.id) })
                total += mergedTxs.size
            }
            if (mergedBudgets.isNotEmpty()) {
                dao.upsertBudgets(mergedBudgets.map { it.toEntity(resolvedId = it.id) })
                total += mergedBudgets.size
            }
            if (mergedRecurring.isNotEmpty()) {
                dao.upsertRecurringList(mergedRecurring.map { it.toEntity(resolvedId = it.id) })
                total += mergedRecurring.size
            }
            if (mergedKhataParties.isNotEmpty()) {
                dao.upsertKhataParties(mergedKhataParties.map { it.toEntity(resolvedId = it.id) })
                total += mergedKhataParties.size
            }
            if (mergedKhataEntries.isNotEmpty()) {
                dao.upsertKhataEntries(mergedKhataEntries.map { it.toEntity(resolvedId = it.id) })
                total += mergedKhataEntries.size
            }

            // Recompute account balances cleanly if transactions from both sides combined
            val bothHadTxs = localTxs.isNotEmpty() && cloudBundle.transactions.isNotEmpty()
            if (bothHadTxs) {
                val computed = mutableMapOf<String, Long>()
                mergedAccounts.forEach { computed[it.id] = 0L }
                mergedTxs.forEach { tx ->
                    computeAccountDeltas(
                        type = tx.transactionType,
                        amountPaise = tx.amountPaise,
                        accountId = tx.accountId,
                        toAccountId = tx.toAccountId
                    ).forEach { (accId, delta) ->
                        if (accId in computed) {
                            computed[accId] = (computed[accId] ?: 0L) + delta
                        }
                    }
                }
                mergedAccounts.forEach { acc ->
                    dao.setAccountBalance(acc.id, computed[acc.id] ?: 0L)
                }
            }
        }
        total
    }

    suspend fun importLedgerCsv(importResult: CsvLedgerImportResult): Result<Pair<Int, Int>> = runCatching {
        if (importResult.accounts.isEmpty() && importResult.transactions.isEmpty()) {
            return@runCatching 0 to 0
        }
        var importedAccounts = 0
        var importedTransactions = 0
        database.withTransaction {
            val allExistingAccounts = dao.getAllAccountsOnce()
            val accountsByName = allExistingAccounts.associateBy { it.toModel().name.lowercase() }.toMutableMap()
            val accountsById = allExistingAccounts.associateBy { it.id }.toMutableMap()
            val existingCategories = dao.getAllCategoriesOnce().associateBy { it.toModel().name.lowercase() }.toMutableMap()
            val existingTxIds = dao.getAllTransactionsOnce().map { it.id }.toHashSet()
            val authoritativeBalanceAccountIds = mutableSetOf<String>()

            // 1. Restore/update Accounts when the CSV includes an [ACCOUNTS] section
            importResult.accounts.forEach { accRow ->
                val cleanName = accRow.name.trim().ifBlank { "Account" }.take(60)
                val matchedExisting = accRow.id.takeIf { it.isNotBlank() }?.let { accountsById[it] }
                    ?: accountsByName[cleanName.lowercase()]
                val resolvedId = matchedExisting?.id
                    ?: accRow.id.ifBlank { "acc_${UUID.randomUUID().toString().replace("-", "").take(12)}" }
                val existingModel = matchedExisting?.toModel()
                val updatedModel = Account(
                    id = resolvedId,
                    userId = LOCAL_USER_ID,
                    name = cleanName,
                    group = AccountGroup.fromRaw(accRow.group).name,
                    balancePaise = accRow.balancePaise,
                    iconKey = existingModel?.iconKey ?: AccountGroup.fromRaw(accRow.group).defaultIconKey,
                    colorHex = existingModel?.colorHex ?: 0xFF0F766E,
                    note = accRow.note ?: existingModel?.note,
                    hidden = accRow.hidden,
                    sortOrder = accRow.sortOrder
                )
                val entity = updatedModel.toEntity(resolvedId = resolvedId)
                dao.upsertAccount(entity)
                accountsById[resolvedId] = entity
                accountsByName[cleanName.lowercase()] = entity
                authoritativeBalanceAccountIds.add(resolvedId)
                importedAccounts++
            }

            suspend fun resolveOrCreateAccount(nameRaw: String): String {
                val name = nameRaw.trim().ifBlank { "Cash" }
                accountsById[name]?.let { return it.id }
                accountsByName[name.lowercase()]?.let { return it.id }
                val newId = "acc_${UUID.randomUUID().toString().replace("-", "").take(12)}"
                val entity = Account(
                    id = newId,
                    userId = LOCAL_USER_ID,
                    name = name.take(60),
                    group = "CASH",
                    balancePaise = 0L,
                    sortOrder = accountsById.size.toLong()
                ).toEntity(resolvedId = newId)
                dao.upsertAccount(entity)
                accountsByName[name.lowercase()] = entity
                accountsById[newId] = entity
                return newId
            }

            // 2. Import Double-Entry Transactions
            importResult.transactions.forEach { row ->
                val fromId = resolveOrCreateAccount(row.accountName)
                val toId = if (row.type == TransactionType.TRANSFER) {
                    val dest = resolveOrCreateAccount(row.toAccountName.ifBlank { "Bank Account" })
                    if (dest == fromId) null else dest
                } else null

                val effectiveType = if (row.type == TransactionType.TRANSFER && toId == null) {
                    TransactionType.EXPENSE
                } else {
                    row.type
                }

                val baseCatName = row.categoryName.substringBefore(" / ").trim()
                val matchedCatId = existingCategories[baseCatName.lowercase()]?.id.orEmpty()
                val resolvedTxId = row.id.takeIf { it.isNotBlank() }
                    ?: "tx_csv_${UUID.randomUUID().toString().replace("-", "").take(14)}"
                val alreadyExists = resolvedTxId in existingTxIds

                val tx = LedgerTransaction(
                    id = resolvedTxId,
                    userId = LOCAL_USER_ID,
                    type = effectiveType.name,
                    amountPaise = row.amountPaise,
                    accountId = fromId,
                    toAccountId = toId,
                    categoryId = matchedCatId,
                    categoryName = row.categoryName.ifBlank { if (effectiveType == TransactionType.TRANSFER) "Transfer" else "Other" },
                    note = row.note,
                    occurredAtMillis = row.occurredAtMillis,
                    repeatFrequency = row.repeatFrequency.name,
                    bookmarked = row.bookmarked
                )
                dao.upsertTransaction(tx.toEntity(resolvedId = resolvedTxId))
                existingTxIds.add(resolvedTxId)

                // Avoid double-counting balances when the account's authoritative balance was already imported
                // from [ACCOUNTS] or when re-importing an existing transaction by ID.
                if (!alreadyExists) {
                    computeAccountDeltas(effectiveType, row.amountPaise, fromId, toId).forEach { (accId, delta) ->
                        if (delta != 0L && accId !in authoritativeBalanceAccountIds) {
                            dao.incrementAccountBalance(accId, delta)
                        }
                    }
                }
                importedTransactions++
            }
        }
        importedAccounts to importedTransactions
    }

    suspend fun importCsvRows(rows: List<CsvImportedRow>): Result<Int> =
        importLedgerCsv(CsvLedgerImportResult(transactions = rows)).map { it.second }

    /**
     * Deletes transactions, budgets & recurring schedules and resets account balances to ₹0,
     * while preserving all Accounts, Categories, and Subcategories.
     */
    suspend fun resetContentsOnly(): Result<Unit> = runCatching {
        database.withTransaction {
            dao.deleteAllTransactions()
            dao.deleteAllBudgets()
            dao.deleteAllRecurring()
            dao.deleteAllKhataEntries()
            dao.zeroAllAccountBalances()
        }
    }

    /**
     * Wipes all local database tables and re-seeds clean starter accounts & categories.
     */
    suspend fun completeReset(): Result<Unit> = runCatching {
        database.withTransaction {
            dao.deleteAllTransactions()
            dao.deleteAllBudgets()
            dao.deleteAllRecurring()
            dao.deleteAllAccounts()
            dao.deleteAllCategories()
            dao.deleteAllKhataEntries()
            dao.deleteAllKhataParties()

            val starterAccs = DefaultCatalog.starterAccounts(LOCAL_USER_ID)
                .map { (id, acc) -> acc.toEntity(resolvedId = id) }
            val starterCats = DefaultCatalog.starterCategories(LOCAL_USER_ID)
                .map { (id, cat) -> cat.toEntity(resolvedId = id) }
            dao.upsertAccounts(starterAccs)
            dao.upsertCategories(starterCats)
        }
    }

    private fun computeAccountDeltas(
        type: TransactionType,
        amountPaise: Long,
        accountId: String,
        toAccountId: String?
    ): Map<String, Long> = when (type) {
        TransactionType.INCOME -> mapOf(accountId to amountPaise)
        TransactionType.EXPENSE -> mapOf(accountId to -amountPaise)
        TransactionType.TRANSFER -> buildMap {
            put(accountId, -amountPaise)
            if (!toAccountId.isNullOrBlank()) {
                put(toAccountId, amountPaise)
            }
        }
    }
}
