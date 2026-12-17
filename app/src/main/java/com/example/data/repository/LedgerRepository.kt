package com.example.data.repository

import android.content.Context
import com.example.R
import com.example.data.model.Account
import com.example.data.model.AccountGroup
import com.example.data.model.Category
import com.example.data.model.CategoryType
import com.example.data.model.DefaultCatalog
import com.example.data.model.LedgerTransaction
import com.example.data.model.MonthlyBudget
import com.example.data.model.RecurringTemplate
import com.example.data.model.RepeatFrequency
import com.example.data.model.TransactionType
import com.example.data.local.LOCAL_USER_ID
import com.example.data.util.ExportImportManager
import com.example.data.util.LedgerBackupBundle
import com.example.data.util.LedgerDateUtils
import com.example.security.CloudVaultCipher
import com.example.security.EncryptedVaultPayload
import com.example.security.VaultKeyMode
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import java.security.GeneralSecurityException

sealed interface VaultFetchResult {
    data class Restored(
        val bundle: LedgerBackupBundle,
        val keyMode: VaultKeyMode,
        val migratedFromLegacy: Boolean = false
    ) : VaultFetchResult

    data class NeedsPassphrase(
        val algorithm: String,
        val kdfIterations: Int
    ) : VaultFetchResult

    data object WrongPassphrase : VaultFetchResult
    data object Empty : VaultFetchResult
    data class Error(val message: String) : VaultFetchResult
}

class LedgerRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth
) {
    constructor(context: Context) : this(
        FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        )
    )

    private fun requireUserId(expectedUserId: String? = null): String {
        val uid = auth.currentUser?.uid
            ?: throw IllegalStateException("User must be signed in with Google before accessing Firestore.")
        if (expectedUserId != null && uid != expectedUserId) {
            throw IllegalStateException("Signed-in user changed; refusing cross-user operation.")
        }
        return uid
    }

    private fun userDoc(uid: String) = db.collection("users").document(uid)
    private fun accountsCol(uid: String) = userDoc(uid).collection("accounts")
    private fun categoriesCol(uid: String) = userDoc(uid).collection("categories")
    private fun transactionsCol(uid: String) = userDoc(uid).collection("transactions")
    private fun budgetsCol(uid: String) = userDoc(uid).collection("budgets")
    private fun recurringCol(uid: String) = userDoc(uid).collection("recurring")
    private fun vaultCol(uid: String) = userDoc(uid).collection("e2ee_vault")

    // --- Real-Time Snapshot Streams ---

    fun observeAccounts(userId: String): Flow<List<Account>> =
        observeSubcollection(userId, "accounts", accountsCol(userId), Account::class.java)

    fun observeCategories(userId: String): Flow<List<Category>> =
        observeSubcollection(userId, "categories", categoriesCol(userId), Category::class.java)

    fun observeTransactions(userId: String): Flow<List<LedgerTransaction>> =
        observeSubcollection(userId, "transactions", transactionsCol(userId), LedgerTransaction::class.java)

    fun observeBudgets(userId: String): Flow<List<MonthlyBudget>> =
        observeSubcollection(userId, "budgets", budgetsCol(userId), MonthlyBudget::class.java)

    fun observeRecurring(userId: String): Flow<List<RecurringTemplate>> =
        observeSubcollection(userId, "recurring", recurringCol(userId), RecurringTemplate::class.java)

    private fun <T> observeSubcollection(
        userId: String,
        subName: String,
        query: Query,
        clazz: Class<T>
    ): Flow<List<T>> = flow {
        val uid = requireUserId(userId)
        val path = "users/$uid/$subName"
        emitAll(
            query.snapshots()
                .map { snapshot ->
                    snapshot.toObjects(clazz, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val exceptionToLog = firestoreError ?: (error as? Exception)
                    if (exceptionToLog != null && auth.currentUser?.uid == uid) {
                        handleFirestoreError(exceptionToLog, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    // --- First-Run Seeding (Starter Accounts & Categories Only, No Fake Transactions) ---

    suspend fun seedDefaultsIfNeeded(userId: String): Result<Unit> {
        val path = "users/$userId"
        return try {
            val uid = requireUserId(userId)
            val metaSnap = userDoc(uid).get().await()
            if (metaSnap.exists() && metaSnap.getBoolean("seeded") == true) {
                return Result.success(Unit)
            }

            val batch = db.batch()
            val metaData = buildMap<String, Any> {
                put("userId", uid)
                put("seeded", true)
                put("currencyCode", "INR")
                auth.currentUser?.displayName?.trim()?.take(80)?.takeIf { it.isNotEmpty() }?.let {
                    put("displayName", it)
                }
                put("createdAt", FieldValue.serverTimestamp())
                put("updatedAt", FieldValue.serverTimestamp())
            }
            batch.set(userDoc(uid), metaData)

            DefaultCatalog.starterAccounts(uid).forEach { (id, acc) ->
                batch.set(accountsCol(uid).document(id), acc.toCreateMap(uid))
            }
            DefaultCatalog.starterCategories(uid).forEach { (id, cat) ->
                batch.set(categoriesCol(uid).document(id), cat.toCreateMap(uid))
            }
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    // --- Atomic Double-Entry Transactions ---

    suspend fun addTransaction(
        userId: String,
        transaction: LedgerTransaction,
        createRecurringSchedule: Boolean = false
    ): Result<Unit> {
        var docPath = "users/$userId/transactions"
        return try {
            val uid = requireUserId(userId)
            require(transaction.amountPaise in 1L..999_999_999_999L) { "Amount must be greater than ${com.example.data.util.CurrencyFormatter.symbol}0" }
            require(transaction.accountId.isNotBlank()) { "Please select an account" }
            val type = transaction.transactionType
            if (type == TransactionType.TRANSFER) {
                require(!transaction.toAccountId.isNullOrBlank()) { "Please select destination account" }
                require(transaction.toAccountId != transaction.accountId) { "From and To accounts must differ" }
            }

            val txRef = transactionsCol(uid).document()
            docPath = txRef.path

            val batch = db.batch()
            batch.set(txRef, transaction.toCreateMap(uid))

            // Apply double-entry deltas to affected account(s)
            val deltas = computeAccountDeltas(
                type = type,
                amountPaise = transaction.amountPaise,
                accountId = transaction.accountId,
                toAccountId = transaction.toAccountId
            )
            deltas.forEach { (accId, delta) ->
                if (delta != 0L) {
                    batch.update(
                        accountsCol(uid).document(accId),
                        mapOf(
                            "balancePaise" to FieldValue.increment(delta),
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                }
            }

            // Optionally register a recurring rule for future automated reminders/posting
            if (createRecurringSchedule && transaction.repeatEnum != RepeatFrequency.NONE) {
                val recRef = recurringCol(uid).document()
                val nextDue = LedgerDateUtils.advanceByFrequency(
                    transaction.occurredAtMillis,
                    transaction.repeatEnum
                )
                val template = RecurringTemplate(
                    userId = uid,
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
                batch.set(recRef, template.toCreateMap(uid))
            }

            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun updateTransaction(
        userId: String,
        original: LedgerTransaction,
        updated: LedgerTransaction
    ): Result<Unit> {
        val docPath = "users/$userId/transactions/${original.id}"
        return try {
            val uid = requireUserId(userId)
            require(original.id.isNotBlank()) { "Transaction ID required" }
            require(updated.amountPaise in 1L..999_999_999_999L) { "Amount must be greater than ${com.example.data.util.CurrencyFormatter.symbol}0" }
            val newType = updated.transactionType
            if (newType == TransactionType.TRANSFER) {
                require(!updated.toAccountId.isNullOrBlank()) { "Destination account required" }
                require(updated.toAccountId != updated.accountId) { "From and To accounts must differ" }
            }

            val batch = db.batch()
            val txRef = transactionsCol(uid).document(original.id)

            val updatePayload = mutableMapOf<String, Any?>(
                "type" to newType.name,
                "amountPaise" to updated.amountPaise,
                "accountId" to updated.accountId,
                "toAccountId" to if (newType == TransactionType.TRANSFER) updated.toAccountId else null,
                "categoryId" to updated.categoryId.take(128),
                "categoryName" to updated.categoryName.trim().take(60),
                "note" to updated.note.trim().take(300),
                "occurredAtMillis" to updated.occurredAtMillis.coerceAtLeast(1L),
                "receiptUri" to updated.receiptUri?.trim()?.take(1000)?.ifEmpty { null },
                "repeatFrequency" to updated.repeatEnum.name,
                "bookmarked" to updated.bookmarked,
                "bookmarkTitle" to updated.bookmarkTitle?.trim()?.take(60)?.ifEmpty { null },
                "updatedAt" to FieldValue.serverTimestamp()
            )
            batch.update(txRef, updatePayload)

            // Net double-entry adjustment: reverse original + apply updated
            val netDeltas = mutableMapOf<String, Long>()
            computeAccountDeltas(
                original.transactionType,
                original.amountPaise,
                original.accountId,
                original.toAccountId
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
                    batch.update(
                        accountsCol(uid).document(accId),
                        mapOf(
                            "balancePaise" to FieldValue.increment(delta),
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                }
            }

            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun deleteTransaction(userId: String, transaction: LedgerTransaction): Result<Unit> {
        val docPath = "users/$userId/transactions/${transaction.id}"
        return try {
            val uid = requireUserId(userId)
            require(transaction.id.isNotBlank()) { "Transaction ID required" }

            val batch = db.batch()
            batch.delete(transactionsCol(uid).document(transaction.id))

            // Reverse double-entry deltas
            computeAccountDeltas(
                transaction.transactionType,
                transaction.amountPaise,
                transaction.accountId,
                transaction.toAccountId
            ).forEach { (accId, delta) ->
                if (delta != 0L && accId.isNotBlank()) {
                    batch.update(
                        accountsCol(uid).document(accId),
                        mapOf(
                            "balancePaise" to FieldValue.increment(-delta),
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                }
            }
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }

    suspend fun toggleBookmark(
        userId: String,
        transactionId: String,
        bookmarked: Boolean,
        bookmarkTitle: String?
    ): Result<Unit> {
        val docPath = "users/$userId/transactions/$transactionId"
        return try {
            val uid = requireUserId(userId)
            transactionsCol(uid).document(transactionId).update(
                mapOf(
                    "bookmarked" to bookmarked,
                    "bookmarkTitle" to bookmarkTitle?.trim()?.take(60)?.ifEmpty { null },
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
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

    // --- Accounts CRUD ---

    suspend fun saveAccount(userId: String, account: Account): Result<Unit> {
        val isNew = account.id.isBlank()
        var docPath = "users/$userId/accounts/${account.id}"
        return try {
            val uid = requireUserId(userId)
            val trimmedName = account.name.trim()
            require(trimmedName.isNotEmpty() && trimmedName.length <= 60) { "Account name must be 1-60 characters" }

            if (isNew) {
                val ref = accountsCol(uid).document()
                docPath = ref.path
                ref.set(account.copy(name = trimmedName).toCreateMap(uid)).await()
            } else {
                val ref = accountsCol(uid).document(account.id)
                docPath = ref.path
                ref.update(
                    mapOf(
                        "name" to trimmedName,
                        "group" to AccountGroup.fromRaw(account.group).name,
                        "balancePaise" to account.balancePaise.coerceIn(-999_999_999_999L, 999_999_999_999L),
                        "iconKey" to account.iconKey.ifBlank { "wallet" }.take(40),
                        "colorHex" to account.colorHex,
                        "note" to account.note?.trim()?.take(200)?.ifEmpty { null },
                        "hidden" to account.hidden,
                        "sortOrder" to account.sortOrder.coerceIn(0L, 10000L),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, if (isNew) OperationType.CREATE else OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun setAccountHidden(userId: String, accountId: String, hidden: Boolean): Result<Unit> {
        val docPath = "users/$userId/accounts/$accountId"
        return try {
            val uid = requireUserId(userId)
            accountsCol(uid).document(accountId).update(
                mapOf(
                    "hidden" to hidden,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun updateAccountOrders(userId: String, orderedAccountIds: List<String>): Result<Unit> {
        val path = "users/$userId/accounts"
        return try {
            val uid = requireUserId(userId)
            if (orderedAccountIds.isEmpty()) return Result.success(Unit)
            val batch = db.batch()
            orderedAccountIds.forEachIndexed { index, accId ->
                if (accId.isNotBlank()) {
                    batch.update(
                        accountsCol(uid).document(accId),
                        mapOf(
                            "sortOrder" to index.toLong().coerceIn(0L, 10000L),
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                }
            }
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteAccount(userId: String, accountId: String): Result<Unit> {
        val docPath = "users/$userId/accounts/$accountId"
        return try {
            val uid = requireUserId(userId)
            accountsCol(uid).document(accountId).delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }

    // --- Categories CRUD ---

    suspend fun saveCategory(userId: String, category: Category): Result<Unit> {
        val isNew = category.id.isBlank()
        var docPath = "users/$userId/categories/${category.id}"
        return try {
            val uid = requireUserId(userId)
            val trimmedName = category.name.trim()
            require(trimmedName.isNotEmpty() && trimmedName.length <= 40) { "Category name must be 1-40 characters" }

            if (isNew) {
                val ref = categoriesCol(uid).document()
                docPath = ref.path
                ref.set(category.copy(name = trimmedName).toCreateMap(uid)).await()
            } else {
                val ref = categoriesCol(uid).document(category.id)
                docPath = ref.path
                ref.update(
                    mapOf(
                        "name" to trimmedName,
                        "type" to CategoryType.fromRaw(category.type).name,
                        "iconKey" to category.iconKey.ifBlank { "category" }.take(40),
                        "colorHex" to category.colorHex,
                        "sortOrder" to category.sortOrder.coerceIn(0L, 10000L),
                        "subcategories" to category.subcategories.map { it.trim().take(30) }.filter { it.isNotEmpty() }.distinct().take(30),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, if (isNew) OperationType.CREATE else OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun deleteCategory(userId: String, categoryId: String): Result<Unit> {
        val docPath = "users/$userId/categories/$categoryId"
        return try {
            val uid = requireUserId(userId)
            categoriesCol(uid).document(categoryId).delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }

    // --- Budgets CRUD ---

    suspend fun saveBudget(userId: String, budget: MonthlyBudget): Result<Unit> {
        val isNew = budget.id.isBlank()
        var docPath = "users/$userId/budgets/${budget.id}"
        return try {
            val uid = requireUserId(userId)
            require(budget.limitPaise in 1L..999_999_999_999L) { "Budget limit must be greater than ${com.example.data.util.CurrencyFormatter.symbol}0" }
            if (isNew) {
                val ref = budgetsCol(uid).document()
                docPath = ref.path
                ref.set(budget.toCreateMap(uid)).await()
            } else {
                val ref = budgetsCol(uid).document(budget.id)
                docPath = ref.path
                ref.update(
                    mapOf(
                        "monthKey" to budget.monthKey.trim().ifBlank { "ALL" }.take(10),
                        "categoryId" to budget.categoryId.trim().take(128),
                        "categoryName" to budget.categoryName.trim().take(60),
                        "limitPaise" to budget.limitPaise,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, if (isNew) OperationType.CREATE else OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun deleteBudget(userId: String, budgetId: String): Result<Unit> {
        val docPath = "users/$userId/budgets/$budgetId"
        return try {
            val uid = requireUserId(userId)
            budgetsCol(uid).document(budgetId).delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }

    // --- Recurring Schedules ---

    suspend fun saveRecurringTemplate(userId: String, template: RecurringTemplate): Result<Unit> {
        val isNew = template.id.isBlank()
        var docPath = "users/$userId/recurring/${template.id}"
        return try {
            val uid = requireUserId(userId)
            require(template.amountPaise in 1L..999_999_999_999L) { "Amount must be greater than ${com.example.data.util.CurrencyFormatter.symbol}0" }
            if (isNew) {
                val ref = recurringCol(uid).document()
                docPath = ref.path
                ref.set(template.toCreateMap(uid)).await()
            } else {
                val ref = recurringCol(uid).document(template.id)
                docPath = ref.path
                ref.update(
                    mapOf(
                        "title" to template.title.trim().take(60),
                        "type" to template.transactionType.name,
                        "amountPaise" to template.amountPaise,
                        "accountId" to template.accountId,
                        "toAccountId" to template.toAccountId?.ifBlank { null },
                        "categoryId" to template.categoryId.take(128),
                        "categoryName" to template.categoryName.trim().take(60),
                        "note" to template.note.trim().take(300),
                        "frequency" to template.repeatEnum.name,
                        "nextDueMillis" to template.nextDueMillis.coerceAtLeast(1L),
                        "active" to template.active,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, if (isNew) OperationType.CREATE else OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun toggleRecurringActive(userId: String, templateId: String, active: Boolean): Result<Unit> {
        val docPath = "users/$userId/recurring/$templateId"
        return try {
            val uid = requireUserId(userId)
            recurringCol(uid).document(templateId).update(
                mapOf(
                    "active" to active,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun executeRecurringNow(userId: String, template: RecurringTemplate): Result<Unit> {
        val docPath = "users/$userId/recurring/${template.id}"
        return try {
            val uid = requireUserId(userId)
            val batch = db.batch()
            val txRef = transactionsCol(uid).document()
            val tx = LedgerTransaction(
                userId = uid,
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
            batch.set(txRef, tx.toCreateMap(uid))

            computeAccountDeltas(
                template.transactionType,
                template.amountPaise,
                template.accountId,
                template.toAccountId
            ).forEach { (accId, delta) ->
                if (delta != 0L) {
                    batch.update(
                        accountsCol(uid).document(accId),
                        mapOf(
                            "balancePaise" to FieldValue.increment(delta),
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                }
            }

            val nextDue = LedgerDateUtils.advanceByFrequency(
                maxOf(template.nextDueMillis, System.currentTimeMillis()),
                template.repeatEnum
            )
            batch.update(
                recurringCol(uid).document(template.id),
                mapOf(
                    "nextDueMillis" to nextDue,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )

            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docPath)
            Result.failure(e)
        }
    }

    suspend fun deleteRecurringTemplate(userId: String, templateId: String): Result<Unit> {
        val docPath = "users/$userId/recurring/$templateId"
        return try {
            val uid = requireUserId(userId)
            recurringCol(uid).document(templateId).delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }

    // --- JSON Backup / Cloud Sync (Create vs Update preserving immutable createdAt) ---

    private val validDocIdRegex = Regex("^[a-zA-Z0-9_\\-]{1,128}$")

    private fun isValidDocId(id: String): Boolean = validDocIdRegex.matches(id)

    suspend fun restoreBackup(userId: String, bundle: LedgerBackupBundle): Result<Int> {
        val path = "users/$userId"
        return try {
            val uid = requireUserId(userId)
            var count = 0

            // Query existing document IDs so updates preserve immutable createdAt & userId per firestore.rules
            val existingAccountIds = accountsCol(uid).get().await().documents.map { it.id }.toSet()
            val existingCategoryIds = categoriesCol(uid).get().await().documents.map { it.id }.toSet()
            val existingTransactionIds = transactionsCol(uid).get().await().documents.map { it.id }.toSet()
            val existingBudgetIds = budgetsCol(uid).get().await().documents.map { it.id }.toSet()
            val existingRecurringIds = recurringCol(uid).get().await().documents.map { it.id }.toSet()

            // 1. Accounts first so existsAfter() checks on transactions & recurring always pass
            val syncedAccountIds = existingAccountIds.toMutableSet()
            bundle.accounts.chunked(200).forEach { chunk ->
                val batch = db.batch()
                chunk.forEach { acc ->
                    val hasValidId = isValidDocId(acc.id)
                    val ref = if (hasValidId) accountsCol(uid).document(acc.id) else accountsCol(uid).document()
                    if (hasValidId && acc.id in existingAccountIds) {
                        batch.update(ref, acc.toUpdateMap())
                    } else {
                        batch.set(ref, acc.toCreateMap(uid))
                    }
                    syncedAccountIds.add(ref.id)
                    count++
                }
                batch.commit().await()
            }

            // 2. Categories
            bundle.categories.chunked(200).forEach { chunk ->
                val batch = db.batch()
                chunk.forEach { cat ->
                    val hasValidId = isValidDocId(cat.id)
                    val ref = if (hasValidId) categoriesCol(uid).document(cat.id) else categoriesCol(uid).document()
                    if (hasValidId && cat.id in existingCategoryIds) {
                        batch.update(ref, cat.toUpdateMap())
                    } else {
                        batch.set(ref, cat.toCreateMap(uid))
                    }
                    count++
                }
                batch.commit().await()
            }

            // 3. Transactions (only those referencing valid synced accounts)
            bundle.transactions
                .filter { tx ->
                    isValidDocId(tx.accountId) &&
                        tx.accountId in syncedAccountIds &&
                        tx.amountPaise > 0L &&
                        (tx.transactionType != TransactionType.TRANSFER ||
                            (!tx.toAccountId.isNullOrBlank() &&
                                isValidDocId(tx.toAccountId) &&
                                tx.toAccountId in syncedAccountIds &&
                                tx.toAccountId != tx.accountId))
                }
                .chunked(200)
                .forEach { chunk ->
                    val batch = db.batch()
                    chunk.forEach { tx ->
                        val hasValidId = isValidDocId(tx.id)
                        val ref = if (hasValidId) transactionsCol(uid).document(tx.id) else transactionsCol(uid).document()
                        if (hasValidId && tx.id in existingTransactionIds) {
                            batch.update(ref, tx.toUpdateMap())
                        } else {
                            batch.set(ref, tx.toCreateMap(uid))
                        }
                        count++
                    }
                    batch.commit().await()
                }

            // 4. Budgets
            bundle.budgets
                .filter { it.limitPaise > 0L }
                .chunked(200)
                .forEach { chunk ->
                    val batch = db.batch()
                    chunk.forEach { b ->
                        val hasValidId = isValidDocId(b.id)
                        val ref = if (hasValidId) budgetsCol(uid).document(b.id) else budgetsCol(uid).document()
                        if (hasValidId && b.id in existingBudgetIds) {
                            batch.update(ref, b.toUpdateMap())
                        } else {
                            batch.set(ref, b.toCreateMap(uid))
                        }
                        count++
                    }
                    batch.commit().await()
                }

            // 5. Recurring templates
            val syncedRecurringIds = mutableSetOf<String>()
            bundle.recurring
                .filter { r ->
                    isValidDocId(r.accountId) &&
                        r.accountId in syncedAccountIds &&
                        r.amountPaise > 0L &&
                        (r.transactionType != TransactionType.TRANSFER ||
                            (!r.toAccountId.isNullOrBlank() &&
                                isValidDocId(r.toAccountId) &&
                                r.toAccountId in syncedAccountIds &&
                                r.toAccountId != r.accountId))
                }
                .chunked(200)
                .forEach { chunk ->
                    val batch = db.batch()
                    chunk.forEach { r ->
                        val hasValidId = isValidDocId(r.id)
                        val ref = if (hasValidId) recurringCol(uid).document(r.id) else recurringCol(uid).document()
                        if (hasValidId && r.id in existingRecurringIds) {
                            batch.update(ref, r.toUpdateMap())
                        } else {
                            batch.set(ref, r.toCreateMap(uid))
                        }
                        syncedRecurringIds.add(ref.id)
                        count++
                    }
                    batch.commit().await()
                }

            // 6. Prune stale remote documents deleted locally so restoring years later matches exact ledger state
            // Only prune when local bundle has valid accounts/categories so an unseeded client never wipes cloud!
            if (bundle.accounts.isNotEmpty() || bundle.categories.isNotEmpty()) {
                val localTxIds = bundle.transactions.mapNotNull { it.id.takeIf(::isValidDocId) }.toSet()
                val localBudgetIds = bundle.budgets.mapNotNull { it.id.takeIf(::isValidDocId) }.toSet()
                val localCategoryIds = bundle.categories.mapNotNull { it.id.takeIf(::isValidDocId) }.toSet()
                val localAccountIds = bundle.accounts.mapNotNull { it.id.takeIf(::isValidDocId) }.toSet()

                (existingTransactionIds - localTxIds).chunked(200).forEach { staleIds ->
                    val batch = db.batch()
                    staleIds.forEach { id -> batch.delete(transactionsCol(uid).document(id)) }
                    batch.commit().await()
                }
                (existingBudgetIds - localBudgetIds).chunked(200).forEach { staleIds ->
                    val batch = db.batch()
                    staleIds.forEach { id -> batch.delete(budgetsCol(uid).document(id)) }
                    batch.commit().await()
                }
                (existingRecurringIds - syncedRecurringIds).chunked(200).forEach { staleIds ->
                    val batch = db.batch()
                    staleIds.forEach { id -> batch.delete(recurringCol(uid).document(id)) }
                    batch.commit().await()
                }
                if (bundle.categories.isNotEmpty()) {
                    (existingCategoryIds - localCategoryIds).chunked(200).forEach { staleIds ->
                        val batch = db.batch()
                        staleIds.forEach { id -> batch.delete(categoriesCol(uid).document(id)) }
                        batch.commit().await()
                    }
                }
                if (bundle.accounts.isNotEmpty()) {
                    (existingAccountIds - localAccountIds).chunked(200).forEach { staleIds ->
                        val batch = db.batch()
                        staleIds.forEach { id -> batch.delete(accountsCol(uid).document(id)) }
                        batch.commit().await()
                    }
                }
            }

            Result.success(count)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun fetchBackupBundle(userId: String): Result<LedgerBackupBundle> {
        val path = "users/$userId"
        return try {
            val uid = requireUserId(userId)
            val accounts = accountsCol(uid).get().await()
                .toObjects(Account::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            val categories = categoriesCol(uid).get().await()
                .toObjects(Category::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            val transactions = transactionsCol(uid).get().await()
                .toObjects(LedgerTransaction::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            val budgets = budgetsCol(uid).get().await()
                .toObjects(MonthlyBudget::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            val recurring = recurringCol(uid).get().await()
                .toObjects(RecurringTemplate::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            Result.success(
                LedgerBackupBundle(
                    accounts = accounts,
                    categories = categories,
                    transactions = transactions,
                    budgets = budgets,
                    recurring = recurring
                )
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.LIST, path)
            Result.failure(e)
        }
    }

    // --- End-to-End Encrypted Zero-Knowledge Cloud Vault (AES-256-GCM) ---

    /**
     * Encrypts the entire user ledger locally (GZIP + AES-256-GCM + PBKDF2-HMAC-SHA256) and stores
     * ONLY authenticated ciphertext chunks under `/users/{userId}/e2ee_vault/chunk_N`.
     * Once committed, purges any legacy plaintext subcollection records so 0% plaintext remains in cloud.
     */
    suspend fun uploadEncryptedVault(
        userId: String,
        email: String,
        customPassphrase: String?,
        bundle: LedgerBackupBundle
    ): Result<Int> {
        val path = "users/$userId/e2ee_vault"
        return try {
            val uid = requireUserId(userId)
            val resolvedEmail = auth.currentUser?.email?.takeIf { it.isNotBlank() } ?: email
            val totalRecords = bundle.accounts.size +
                bundle.categories.size +
                bundle.transactions.size +
                bundle.budgets.size +
                bundle.recurring.size +
                bundle.khataParties.size +
                bundle.khataEntries.size

            val payload = withContext(Dispatchers.Default) {
                val plaintextJson = ExportImportManager.buildJsonBackup(bundle)
                CloudVaultCipher.encryptVaultJson(
                    plaintextJson = plaintextJson,
                    userId = uid,
                    email = resolvedEmail,
                    customPassphrase = customPassphrase
                )
            }

            val cipherChunks = payload.ciphertextB64
                .chunked(VAULT_CHUNK_SIZE)
                .ifEmpty { listOf("") }
            require(cipherChunks.size <= MAX_VAULT_CHUNKS) {
                "Ledger backup exceeds maximum cloud vault capacity."
            }

            val existingChunkIds = vaultCol(uid).get().await().documents.map { it.id }.toSet()
            val writtenChunkIds = mutableSetOf<String>()

            val writeOps = cipherChunks.mapIndexed { index, chunkText ->
                val docId = "chunk_$index"
                writtenChunkIds.add(docId)
                docId to chunkText
            }
            val staleChunks = (existingChunkIds - writtenChunkIds).toList()

            // Commit chunk updates & stale chunk removals atomically inside WriteBatch(es)
            val batch = db.batch()
            writeOps.forEach { (docId, chunkText) ->
                val index = docId.removePrefix("chunk_").toIntOrNull() ?: 0
                val ref = vaultCol(uid).document(docId)
                if (docId in existingChunkIds) {
                    val updateMap = hashMapOf<String, Any>(
                        "version" to payload.version,
                        "algorithm" to payload.algorithm,
                        "keyMode" to payload.keyMode.raw,
                        "kdfIterations" to payload.kdfIterations,
                        "saltB64" to payload.saltB64,
                        "ivB64" to payload.ivB64,
                        "ciphertextB64" to chunkText,
                        "chunkIndex" to index,
                        "chunkCount" to cipherChunks.size,
                        "checksumSha256" to payload.checksumSha256,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                    batch.update(ref, updateMap)
                } else {
                    val createMap = hashMapOf<String, Any>(
                        "userId" to uid,
                        "version" to payload.version,
                        "algorithm" to payload.algorithm,
                        "keyMode" to payload.keyMode.raw,
                        "kdfIterations" to payload.kdfIterations,
                        "saltB64" to payload.saltB64,
                        "ivB64" to payload.ivB64,
                        "ciphertextB64" to chunkText,
                        "chunkIndex" to index,
                        "chunkCount" to cipherChunks.size,
                        "checksumSha256" to payload.checksumSha256,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                    batch.set(ref, createMap)
                }
            }
            staleChunks.forEach { id ->
                batch.delete(vaultCol(uid).document(id))
            }
            batch.commit().await()

            // Purge any legacy plaintext subcollection docs now that encrypted vault is safely stored
            runCatching { purgeLegacyPlaintextSubcollections(uid) }

            Result.success(totalRecords)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    /**
     * Fetches and decrypts the user's E2EE cloud vault locally on-device.
     * Seamlessly detects legacy plaintext cloud data (if no encrypted vault exists yet)
     * so existing accounts migrate cleanly with zero data loss.
     */
    suspend fun fetchEncryptedVault(
        userId: String,
        email: String,
        customPassphrase: String?
    ): VaultFetchResult {
        val path = "users/$userId/e2ee_vault"
        return try {
            val uid = requireUserId(userId)
            val resolvedEmail = auth.currentUser?.email?.takeIf { it.isNotBlank() } ?: email
            val snap = vaultCol(uid).get().await()
            if (snap.documents.isNotEmpty()) {
                val sortedDocs = snap.documents.sortedBy {
                    (it.get("chunkIndex") as? Number)?.toInt() ?: 0
                }
                val first = sortedDocs.first()
                val expectedCount = (first.get("chunkCount") as? Number)?.toInt() ?: sortedDocs.size
                if (expectedCount != sortedDocs.size) {
                    return VaultFetchResult.Error("Cloud vault is still syncing. Please try again in a moment.")
                }

                val version = (first.get("version") as? Number)?.toInt() ?: EncryptedVaultPayload.VAULT_VERSION
                val algorithm = first.getString("algorithm") ?: EncryptedVaultPayload.ALGORITHM_LABEL
                val keyMode = VaultKeyMode.fromRaw(first.getString("keyMode"))
                val kdfIterations = (first.get("kdfIterations") as? Number)?.toInt() ?: CloudVaultCipher.KDF_ITERATIONS
                val saltB64 = first.getString("saltB64").orEmpty()
                val ivB64 = first.getString("ivB64").orEmpty()
                val checksumSha256 = first.getString("checksumSha256").orEmpty()

                if (keyMode == VaultKeyMode.PASSPHRASE && customPassphrase.isNullOrBlank()) {
                    return VaultFetchResult.NeedsPassphrase(
                        algorithm = algorithm,
                        kdfIterations = kdfIterations
                    )
                }

                val combinedCiphertext = buildString {
                    sortedDocs.forEach { doc ->
                        append(doc.getString("ciphertextB64").orEmpty())
                    }
                }
                val payload = EncryptedVaultPayload(
                    version = version,
                    algorithm = algorithm,
                    keyMode = keyMode,
                    kdfIterations = kdfIterations,
                    saltB64 = saltB64,
                    ivB64 = ivB64,
                    ciphertextB64 = combinedCiphertext,
                    checksumSha256 = checksumSha256
                )

                val decryptedJson = try {
                    withContext(Dispatchers.Default) {
                        CloudVaultCipher.decryptVaultJson(
                            payload = payload,
                            userId = uid,
                            email = resolvedEmail,
                            customPassphrase = customPassphrase
                        )
                    }
                } catch (e: GeneralSecurityException) {
                    if (keyMode == VaultKeyMode.AUTO_ACCOUNT && resolvedEmail.isNotBlank()) {
                        // Fallback if the vault was originally encrypted with an empty email string
                        try {
                            withContext(Dispatchers.Default) {
                                CloudVaultCipher.decryptVaultJson(
                                    payload = payload,
                                    userId = uid,
                                    email = "",
                                    customPassphrase = null
                                )
                            }
                        } catch (_: GeneralSecurityException) {
                            return VaultFetchResult.Error("Unable to decrypt your automatic account vault (${e.message}).")
                        }
                    } else if (keyMode == VaultKeyMode.PASSPHRASE) {
                        return VaultFetchResult.WrongPassphrase
                    } else {
                        return VaultFetchResult.Error("Unable to decrypt your automatic account vault.")
                    }
                }

                val parsed = ExportImportManager.parseJsonBackup(decryptedJson, LOCAL_USER_ID)
                val bundle = parsed.getOrElse { err ->
                    return VaultFetchResult.Error("Decrypted vault format error: ${err.message}")
                }
                return VaultFetchResult.Restored(
                    bundle = bundle,
                    keyMode = keyMode,
                    migratedFromLegacy = false
                )
            }

            // Fallback: check legacy plaintext subcollections once so pre-E2EE accounts migrate seamlessly
            val legacyResult = fetchBackupBundle(uid)
            val legacy = legacyResult.getOrElse { err ->
                return VaultFetchResult.Error(err.message ?: "Unable to check cloud backup")
            }
            val hasLegacyData = legacy.transactions.isNotEmpty() ||
                legacy.budgets.isNotEmpty() ||
                legacy.recurring.isNotEmpty() ||
                legacy.accounts.any { it.balancePaise != 0L } ||
                legacy.accounts.size > 3
            if (hasLegacyData) {
                VaultFetchResult.Restored(
                    bundle = legacy,
                    keyMode = VaultKeyMode.AUTO_ACCOUNT,
                    migratedFromLegacy = true
                )
            } else {
                VaultFetchResult.Empty
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.LIST, path)
            VaultFetchResult.Error(e.message ?: "Unable to fetch encrypted cloud vault")
        }
    }

    private suspend fun purgeLegacyPlaintextSubcollections(uid: String) {
        val collections = listOf(
            transactionsCol(uid),
            budgetsCol(uid),
            recurringCol(uid),
            categoriesCol(uid),
            accountsCol(uid)
        )
        for (col in collections) {
            val docs = col.get().await().documents
            if (docs.isEmpty()) continue
            docs.chunked(200).forEach { chunk ->
                val batch = db.batch()
                chunk.forEach { d -> batch.delete(d.reference) }
                batch.commit().await()
            }
        }
    }

    private companion object {
        const val VAULT_CHUNK_SIZE = 600_000
        const val MAX_VAULT_CHUNKS = 200
    }
}

