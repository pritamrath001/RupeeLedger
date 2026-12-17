package com.example.data.local

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import com.example.data.model.Account
import com.example.data.model.Category
import com.example.data.model.KhataEntry
import com.example.data.model.KhataParty
import com.example.data.model.LedgerTransaction
import com.example.data.model.MonthlyBudget
import com.example.data.model.RecurringTemplate
import com.example.security.DeviceKeystoreCipher
import kotlinx.coroutines.flow.Flow
import org.json.JSONArray

@Entity(tableName = "accounts")
data class AccountEntity(
    @PrimaryKey val id: String,
    val name: String,
    val groupName: String,
    val balancePaise: Long,
    val iconKey: String,
    val colorHex: Long,
    val note: String?,
    val hidden: Boolean,
    val sortOrder: Long
) {
    fun toModel(uid: String = LOCAL_USER_ID): Account = Account(
        id = id,
        userId = uid,
        name = DeviceKeystoreCipher.decrypt(name),
        group = groupName,
        balancePaise = balancePaise,
        iconKey = iconKey,
        colorHex = colorHex,
        note = DeviceKeystoreCipher.decryptNullable(note),
        hidden = hidden,
        sortOrder = sortOrder
    )
}

fun Account.toEntity(resolvedId: String = id): AccountEntity = AccountEntity(
    id = resolvedId,
    name = DeviceKeystoreCipher.encrypt(name.trim().take(60)),
    groupName = group,
    balancePaise = balancePaise.coerceIn(-999_999_999_999L, 999_999_999_999L),
    iconKey = iconKey.ifBlank { "wallet" }.take(40),
    colorHex = colorHex,
    note = DeviceKeystoreCipher.encryptNullable(note?.trim()?.take(200)?.ifEmpty { null }),
    hidden = hidden,
    sortOrder = sortOrder.coerceIn(0L, 10000L)
)

@Entity(tableName = "categories")
data class CategoryEntity(
    @PrimaryKey val id: String,
    val name: String,
    val type: String,
    val iconKey: String,
    val colorHex: Long,
    val sortOrder: Long,
    val subcategoriesJson: String
) {
    fun toModel(uid: String = LOCAL_USER_ID): Category {
        val decryptedSubsJson = DeviceKeystoreCipher.decrypt(subcategoriesJson)
        val subs = runCatching {
            val arr = JSONArray(decryptedSubsJson)
            buildList {
                for (i in 0 until arr.length()) {
                    val s = arr.optString(i).trim()
                    if (s.isNotEmpty()) add(s)
                }
            }
        }.getOrDefault(emptyList())
        return Category(
            id = id,
            userId = uid,
            name = DeviceKeystoreCipher.decrypt(name),
            type = type,
            iconKey = iconKey,
            colorHex = colorHex,
            sortOrder = sortOrder,
            subcategories = subs
        )
    }
}

fun Category.toEntity(resolvedId: String = id): CategoryEntity {
    val cleanSubs = subcategories.map { it.trim().take(30) }.filter { it.isNotEmpty() }.distinct().take(30)
    return CategoryEntity(
        id = resolvedId,
        name = DeviceKeystoreCipher.encrypt(name.trim().take(40)),
        type = type,
        iconKey = iconKey.ifBlank { "category" }.take(40),
        colorHex = colorHex,
        sortOrder = sortOrder.coerceIn(0L, 10000L),
        subcategoriesJson = DeviceKeystoreCipher.encrypt(JSONArray(cleanSubs).toString())
    )
}

@Entity(tableName = "transactions")
data class TransactionEntity(
    @PrimaryKey val id: String,
    val type: String,
    val amountPaise: Long,
    val accountId: String,
    val toAccountId: String?,
    val categoryId: String,
    val categoryName: String,
    val note: String,
    val occurredAtMillis: Long,
    val receiptUri: String?,
    val repeatFrequency: String,
    val bookmarked: Boolean,
    val bookmarkTitle: String?
) {
    fun toModel(uid: String = LOCAL_USER_ID): LedgerTransaction = LedgerTransaction(
        id = id,
        userId = uid,
        type = type,
        amountPaise = amountPaise,
        accountId = accountId,
        toAccountId = toAccountId,
        categoryId = categoryId,
        categoryName = DeviceKeystoreCipher.decrypt(categoryName),
        note = DeviceKeystoreCipher.decrypt(note),
        occurredAtMillis = occurredAtMillis,
        receiptUri = DeviceKeystoreCipher.decryptNullable(receiptUri),
        repeatFrequency = repeatFrequency,
        bookmarked = bookmarked,
        bookmarkTitle = DeviceKeystoreCipher.decryptNullable(bookmarkTitle)
    )
}

fun LedgerTransaction.toEntity(resolvedId: String = id): TransactionEntity = TransactionEntity(
    id = resolvedId,
    type = transactionType.name,
    amountPaise = amountPaise,
    accountId = accountId,
    toAccountId = toAccountId?.ifBlank { null },
    categoryId = categoryId.take(128),
    categoryName = DeviceKeystoreCipher.encrypt(categoryName.trim().take(60)),
    note = DeviceKeystoreCipher.encrypt(note.trim().take(300)),
    occurredAtMillis = occurredAtMillis.coerceAtLeast(1L),
    receiptUri = DeviceKeystoreCipher.encryptNullable(receiptUri?.trim()?.take(1000)?.ifEmpty { null }),
    repeatFrequency = repeatEnum.name,
    bookmarked = bookmarked,
    bookmarkTitle = DeviceKeystoreCipher.encryptNullable(bookmarkTitle?.trim()?.take(60)?.ifEmpty { null })
)

@Entity(tableName = "budgets")
data class BudgetEntity(
    @PrimaryKey val id: String,
    val monthKey: String,
    val categoryId: String,
    val categoryName: String,
    val limitPaise: Long
) {
    fun toModel(uid: String = LOCAL_USER_ID): MonthlyBudget = MonthlyBudget(
        id = id,
        userId = uid,
        monthKey = monthKey,
        categoryId = categoryId,
        categoryName = DeviceKeystoreCipher.decrypt(categoryName),
        limitPaise = limitPaise
    )
}

fun MonthlyBudget.toEntity(resolvedId: String = id): BudgetEntity = BudgetEntity(
    id = resolvedId,
    monthKey = monthKey.trim().ifBlank { "ALL" }.take(10),
    categoryId = categoryId.trim().take(128),
    categoryName = DeviceKeystoreCipher.encrypt(categoryName.trim().take(60)),
    limitPaise = limitPaise
)

@Entity(tableName = "recurring")
data class RecurringEntity(
    @PrimaryKey val id: String,
    val title: String,
    val type: String,
    val amountPaise: Long,
    val accountId: String,
    val toAccountId: String?,
    val categoryId: String,
    val categoryName: String,
    val note: String,
    val frequency: String,
    val nextDueMillis: Long,
    val active: Boolean
) {
    fun toModel(uid: String = LOCAL_USER_ID): RecurringTemplate = RecurringTemplate(
        id = id,
        userId = uid,
        title = DeviceKeystoreCipher.decrypt(title),
        type = type,
        amountPaise = amountPaise,
        accountId = accountId,
        toAccountId = toAccountId,
        categoryId = categoryId,
        categoryName = DeviceKeystoreCipher.decrypt(categoryName),
        note = DeviceKeystoreCipher.decrypt(note),
        frequency = frequency,
        nextDueMillis = nextDueMillis,
        active = active
    )
}

fun RecurringTemplate.toEntity(resolvedId: String = id): RecurringEntity = RecurringEntity(
    id = resolvedId,
    title = DeviceKeystoreCipher.encrypt(title.trim().take(60)),
    type = transactionType.name,
    amountPaise = amountPaise,
    accountId = accountId,
    toAccountId = toAccountId?.ifBlank { null },
    categoryId = categoryId.take(128),
    categoryName = DeviceKeystoreCipher.encrypt(categoryName.trim().take(60)),
    note = DeviceKeystoreCipher.encrypt(note.trim().take(300)),
    frequency = repeatEnum.name,
    nextDueMillis = nextDueMillis.coerceAtLeast(1L),
    active = active
)

@Entity(tableName = "khata_parties")
data class KhataPartyEntity(
    @PrimaryKey val id: String,
    val name: String,
    val phone: String,
    val partyType: String,
    val note: String,
    val dueDateMillis: Long?,
    val lastRemindedMillis: Long?,
    val createdAtMillis: Long,
    val updatedAtMillis: Long
) {
    fun toModel(uid: String = LOCAL_USER_ID): KhataParty = KhataParty(
        id = id,
        userId = uid,
        name = DeviceKeystoreCipher.decrypt(name),
        phone = DeviceKeystoreCipher.decrypt(phone),
        partyType = partyType,
        note = DeviceKeystoreCipher.decrypt(note),
        dueDateMillis = dueDateMillis,
        lastRemindedMillis = lastRemindedMillis,
        createdAtMillis = createdAtMillis,
        updatedAtMillis = updatedAtMillis
    )
}

fun KhataParty.toEntity(resolvedId: String = id): KhataPartyEntity = KhataPartyEntity(
    id = resolvedId,
    name = DeviceKeystoreCipher.encrypt(name.trim().ifBlank { "Party" }.take(60)),
    phone = DeviceKeystoreCipher.encrypt(phone.trim().take(24)),
    partyType = partyKind.name,
    note = DeviceKeystoreCipher.encrypt(note.trim().take(200)),
    dueDateMillis = dueDateMillis,
    lastRemindedMillis = lastRemindedMillis,
    createdAtMillis = createdAtMillis.coerceAtLeast(1L),
    updatedAtMillis = updatedAtMillis.coerceAtLeast(1L)
)

@Entity(tableName = "khata_entries")
data class KhataEntryEntity(
    @PrimaryKey val id: String,
    val partyId: String,
    val entryType: String,
    val amountPaise: Long,
    val note: String,
    val paymentMode: String,
    val billNumber: String,
    val attachmentUri: String?,
    val occurredAtMillis: Long
) {
    fun toModel(uid: String = LOCAL_USER_ID): KhataEntry = KhataEntry(
        id = id,
        userId = uid,
        partyId = partyId,
        entryType = entryType,
        amountPaise = amountPaise,
        note = DeviceKeystoreCipher.decrypt(note),
        paymentMode = DeviceKeystoreCipher.decrypt(paymentMode),
        billNumber = DeviceKeystoreCipher.decrypt(billNumber),
        attachmentUri = DeviceKeystoreCipher.decryptNullable(attachmentUri),
        occurredAtMillis = occurredAtMillis
    )
}

fun KhataEntry.toEntity(resolvedId: String = id): KhataEntryEntity = KhataEntryEntity(
    id = resolvedId,
    partyId = partyId.take(128),
    entryType = khataEntryType.name,
    amountPaise = amountPaise.coerceIn(1L, 999_999_999_999L),
    note = DeviceKeystoreCipher.encrypt(note.trim().take(300)),
    paymentMode = DeviceKeystoreCipher.encrypt(paymentMode.trim().ifBlank { "Udhar / Credit" }.take(40)),
    billNumber = DeviceKeystoreCipher.encrypt(billNumber.trim().take(40)),
    attachmentUri = DeviceKeystoreCipher.encryptNullable(attachmentUri?.trim()?.take(1000)?.ifEmpty { null }),
    occurredAtMillis = occurredAtMillis.coerceAtLeast(1L)
)

const val LOCAL_USER_ID = "local_device_user"

@Dao
interface LedgerDao {
    // Accounts
    @Query("SELECT * FROM accounts ORDER BY sortOrder ASC, name ASC")
    fun observeAccounts(): Flow<List<AccountEntity>>

    @Query("SELECT COUNT(*) FROM accounts")
    suspend fun countAccounts(): Int

    @Query("SELECT * FROM accounts")
    suspend fun getAllAccountsOnce(): List<AccountEntity>

    @Query("SELECT * FROM accounts WHERE id = :id LIMIT 1")
    suspend fun getAccountById(id: String): AccountEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAccount(account: AccountEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAccounts(accounts: List<AccountEntity>)

    @Query("UPDATE accounts SET balancePaise = balancePaise + :delta WHERE id = :accountId")
    suspend fun incrementAccountBalance(accountId: String, delta: Long)

    @Query("UPDATE accounts SET balancePaise = :balancePaise WHERE id = :accountId")
    suspend fun setAccountBalance(accountId: String, balancePaise: Long)

    @Query("UPDATE accounts SET balancePaise = 0")
    suspend fun zeroAllAccountBalances()

    @Query("UPDATE accounts SET hidden = :hidden WHERE id = :accountId")
    suspend fun setAccountHidden(accountId: String, hidden: Boolean)

    @Query("UPDATE accounts SET sortOrder = :sortOrder WHERE id = :accountId")
    suspend fun updateAccountOrder(accountId: String, sortOrder: Long)

    @Query("DELETE FROM accounts WHERE id = :accountId")
    suspend fun deleteAccount(accountId: String)

    @Query("DELETE FROM accounts")
    suspend fun deleteAllAccounts()

    // Categories
    @Query("SELECT * FROM categories ORDER BY sortOrder ASC, name ASC")
    fun observeCategories(): Flow<List<CategoryEntity>>

    @Query("SELECT COUNT(*) FROM categories")
    suspend fun countCategories(): Int

    @Query("SELECT * FROM categories")
    suspend fun getAllCategoriesOnce(): List<CategoryEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertCategory(category: CategoryEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertCategories(categories: List<CategoryEntity>)

    @Query("DELETE FROM categories WHERE id = :categoryId")
    suspend fun deleteCategory(categoryId: String)

    @Query("DELETE FROM categories")
    suspend fun deleteAllCategories()

    // Transactions
    @Query("SELECT * FROM transactions ORDER BY occurredAtMillis DESC")
    fun observeTransactions(): Flow<List<TransactionEntity>>

    @Query("SELECT * FROM transactions WHERE id = :id LIMIT 1")
    suspend fun getTransactionById(id: String): TransactionEntity?

    @Query("SELECT * FROM transactions")
    suspend fun getAllTransactionsOnce(): List<TransactionEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertTransaction(tx: TransactionEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertTransactions(txs: List<TransactionEntity>)

    @Query("UPDATE transactions SET bookmarked = :bookmarked, bookmarkTitle = :title WHERE id = :id")
    suspend fun updateBookmark(id: String, bookmarked: Boolean, title: String?)

    @Query("DELETE FROM transactions WHERE id = :id")
    suspend fun deleteTransaction(id: String): Int

    @Query("DELETE FROM transactions")
    suspend fun deleteAllTransactions()

    // Budgets
    @Query("SELECT * FROM budgets")
    fun observeBudgets(): Flow<List<BudgetEntity>>

    @Query("SELECT * FROM budgets")
    suspend fun getAllBudgetsOnce(): List<BudgetEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertBudget(budget: BudgetEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertBudgets(budgets: List<BudgetEntity>)

    @Query("DELETE FROM budgets WHERE id = :id")
    suspend fun deleteBudget(id: String)

    @Query("DELETE FROM budgets")
    suspend fun deleteAllBudgets()

    // Recurring
    @Query("SELECT * FROM recurring ORDER BY nextDueMillis ASC")
    fun observeRecurring(): Flow<List<RecurringEntity>>

    @Query("SELECT * FROM recurring")
    suspend fun getAllRecurringOnce(): List<RecurringEntity>

    @Query("SELECT * FROM recurring WHERE active = 1 AND nextDueMillis <= :nowMillis ORDER BY nextDueMillis ASC")
    suspend fun getActiveDueRecurringOnce(nowMillis: Long): List<RecurringEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertRecurring(template: RecurringEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertRecurringList(templates: List<RecurringEntity>)

    @Query("UPDATE recurring SET active = :active WHERE id = :id")
    suspend fun setRecurringActive(id: String, active: Boolean)

    @Query("UPDATE recurring SET nextDueMillis = :nextDueMillis WHERE id = :id")
    suspend fun updateRecurringNextDue(id: String, nextDueMillis: Long)

    @Query("DELETE FROM recurring WHERE id = :id")
    suspend fun deleteRecurring(id: String)

    @Query("DELETE FROM recurring")
    suspend fun deleteAllRecurring()

    // Khata Book Parties
    @Query("SELECT * FROM khata_parties ORDER BY updatedAtMillis DESC")
    fun observeKhataParties(): Flow<List<KhataPartyEntity>>

    @Query("SELECT * FROM khata_parties")
    suspend fun getAllKhataPartiesOnce(): List<KhataPartyEntity>

    @Query("SELECT * FROM khata_parties WHERE id = :id LIMIT 1")
    suspend fun getKhataPartyById(id: String): KhataPartyEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertKhataParty(party: KhataPartyEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertKhataParties(parties: List<KhataPartyEntity>)

    @Query("UPDATE khata_parties SET updatedAtMillis = :updatedAtMillis WHERE id = :partyId")
    suspend fun touchKhataPartyUpdated(partyId: String, updatedAtMillis: Long)

    @Query("UPDATE khata_parties SET lastRemindedMillis = :remindedMillis WHERE id = :partyId")
    suspend fun updateKhataPartyReminded(partyId: String, remindedMillis: Long)

    @Query("DELETE FROM khata_parties WHERE id = :partyId")
    suspend fun deleteKhataParty(partyId: String)

    @Query("DELETE FROM khata_parties")
    suspend fun deleteAllKhataParties()

    // Khata Book Entries
    @Query("SELECT * FROM khata_entries ORDER BY occurredAtMillis DESC")
    fun observeKhataEntries(): Flow<List<KhataEntryEntity>>

    @Query("SELECT * FROM khata_entries")
    suspend fun getAllKhataEntriesOnce(): List<KhataEntryEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertKhataEntry(entry: KhataEntryEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertKhataEntries(entries: List<KhataEntryEntity>)

    @Query("DELETE FROM khata_entries WHERE id = :entryId")
    suspend fun deleteKhataEntry(entryId: String)

    @Query("DELETE FROM khata_entries WHERE partyId = :partyId")
    suspend fun deleteKhataEntriesForParty(partyId: String)

    @Query("DELETE FROM khata_entries")
    suspend fun deleteAllKhataEntries()
}

@Database(
    entities = [
        AccountEntity::class,
        CategoryEntity::class,
        TransactionEntity::class,
        BudgetEntity::class,
        RecurringEntity::class,
        KhataPartyEntity::class,
        KhataEntryEntity::class
    ],
    version = 2,
    exportSchema = false
)
abstract class RupeeLedgerDatabase : RoomDatabase() {
    abstract fun ledgerDao(): LedgerDao

    companion object {
        @Volatile
        private var INSTANCE: RupeeLedgerDatabase? = null

        private val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `khata_parties` (
                        `id` TEXT NOT NULL,
                        `name` TEXT NOT NULL,
                        `phone` TEXT NOT NULL,
                        `partyType` TEXT NOT NULL,
                        `note` TEXT NOT NULL,
                        `dueDateMillis` INTEGER,
                        `lastRemindedMillis` INTEGER,
                        `createdAtMillis` INTEGER NOT NULL,
                        `updatedAtMillis` INTEGER NOT NULL,
                        PRIMARY KEY(`id`)
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `khata_entries` (
                        `id` TEXT NOT NULL,
                        `partyId` TEXT NOT NULL,
                        `entryType` TEXT NOT NULL,
                        `amountPaise` INTEGER NOT NULL,
                        `note` TEXT NOT NULL,
                        `paymentMode` TEXT NOT NULL,
                        `billNumber` TEXT NOT NULL,
                        `attachmentUri` TEXT,
                        `occurredAtMillis` INTEGER NOT NULL,
                        PRIMARY KEY(`id`)
                    )
                    """.trimIndent()
                )
            }
        }

        fun getInstance(context: Context): RupeeLedgerDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    RupeeLedgerDatabase::class.java,
                    "rupee_ledger_local.db"
                )
                    .addMigrations(MIGRATION_1_2)
                    .build()
                    .also { INSTANCE = it }
            }
        }
    }
}
