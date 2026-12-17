package com.example.data.model

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

enum class TransactionType(val label: String) {
    INCOME("Income"),
    EXPENSE("Expense"),
    TRANSFER("Transfer");

    companion object {
        fun fromRaw(raw: String): TransactionType =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: EXPENSE
    }
}

enum class AccountGroup(val label: String, val shortLabel: String, val defaultIconKey: String) {
    CASH("Cash", "Cash", "wallet"),
    BANK("Bank Accounts", "Bank", "bank"),
    SAVINGS("Saving Accounts", "Savings", "savings"),
    CARD("Cards", "Card", "credit_card"),
    INVESTMENTS("Investments", "Invest", "investment"),
    LOAN("Loans", "Loan", "bills"),
    OTHER("Other", "Other", "category");

    companion object {
        fun fromRaw(raw: String): AccountGroup =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: OTHER
    }
}

enum class CategoryType(val label: String) {
    INCOME("Income"),
    EXPENSE("Expense");

    companion object {
        fun fromRaw(raw: String): CategoryType =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: EXPENSE
    }
}

enum class RepeatFrequency(val label: String) {
    NONE("None"),
    DAILY("Daily"),
    WEEKLY("Weekly"),
    MONTHLY("Monthly"),
    YEARLY("Yearly");

    companion object {
        fun fromRaw(raw: String): RepeatFrequency =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: NONE
    }
}

enum class ThemeMode(val label: String) {
    SYSTEM("System"),
    LIGHT("Light"),
    DARK("Dark");

    companion object {
        fun fromRaw(raw: String): ThemeMode =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: SYSTEM
    }
}

@Keep
@IgnoreExtraProperties
data class UserLedgerMeta(
    @DocumentId val id: String = "",
    val userId: String = "",
    val seeded: Boolean = false,
    val currencyCode: String = "INR",
    val displayName: String? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class Account(
    @DocumentId val id: String = "",
    val userId: String = "",
    val name: String = "",
    val group: String = AccountGroup.CASH.name,
    val balancePaise: Long = 0L,
    val iconKey: String = "wallet",
    val colorHex: Long = 0xFF0F766E,
    val note: String? = null,
    val hidden: Boolean = false,
    val sortOrder: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    val accountGroup: AccountGroup get() = AccountGroup.fromRaw(group)

    fun toCreateMap(uid: String): Map<String, Any> = buildMap {
        put("userId", uid)
        put("name", name.trim().ifBlank { "Account" }.take(60))
        put("group", AccountGroup.fromRaw(group).name)
        put("balancePaise", balancePaise.coerceIn(-999_999_999_999L, 999_999_999_999L))
        put("iconKey", iconKey.ifBlank { "wallet" }.take(40))
        put("colorHex", colorHex)
        val trimmedNote = note?.trim()?.take(200)
        if (!trimmedNote.isNullOrEmpty()) {
            put("note", trimmedNote)
        }
        put("hidden", hidden)
        put("sortOrder", sortOrder.coerceIn(0L, 10000L))
        put("createdAt", FieldValue.serverTimestamp())
        put("updatedAt", FieldValue.serverTimestamp())
    }

    fun toUpdateMap(): Map<String, Any?> = mapOf(
        "name" to name.trim().ifBlank { "Account" }.take(60),
        "group" to AccountGroup.fromRaw(group).name,
        "balancePaise" to balancePaise.coerceIn(-999_999_999_999L, 999_999_999_999L),
        "iconKey" to iconKey.ifBlank { "wallet" }.take(40),
        "colorHex" to colorHex,
        "note" to note?.trim()?.take(200)?.ifEmpty { null },
        "hidden" to hidden,
        "sortOrder" to sortOrder.coerceIn(0L, 10000L),
        "updatedAt" to FieldValue.serverTimestamp()
    )
}

@Keep
@IgnoreExtraProperties
data class Category(
    @DocumentId val id: String = "",
    val userId: String = "",
    val name: String = "",
    val type: String = CategoryType.EXPENSE.name,
    val iconKey: String = "category",
    val colorHex: Long = 0xFFE11D48,
    val sortOrder: Long = 0L,
    val subcategories: List<String> = emptyList(),
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    val categoryType: CategoryType get() = CategoryType.fromRaw(type)

    fun toCreateMap(uid: String): Map<String, Any> = mapOf(
        "userId" to uid,
        "name" to name.trim().ifBlank { "Category" }.take(40),
        "type" to CategoryType.fromRaw(type).name,
        "iconKey" to iconKey.ifBlank { "category" }.take(40),
        "colorHex" to colorHex,
        "sortOrder" to sortOrder.coerceIn(0L, 10000L),
        "subcategories" to subcategories.map { it.trim().take(30) }.filter { it.isNotEmpty() }.distinct().take(30),
        "createdAt" to FieldValue.serverTimestamp(),
        "updatedAt" to FieldValue.serverTimestamp()
    )

    fun toUpdateMap(): Map<String, Any> = mapOf(
        "name" to name.trim().ifBlank { "Category" }.take(40),
        "type" to CategoryType.fromRaw(type).name,
        "iconKey" to iconKey.ifBlank { "category" }.take(40),
        "colorHex" to colorHex,
        "sortOrder" to sortOrder.coerceIn(0L, 10000L),
        "subcategories" to subcategories.map { it.trim().take(30) }.filter { it.isNotEmpty() }.distinct().take(30),
        "updatedAt" to FieldValue.serverTimestamp()
    )
}

@Keep
@IgnoreExtraProperties
data class LedgerTransaction(
    @DocumentId val id: String = "",
    val userId: String = "",
    val type: String = TransactionType.EXPENSE.name,
    val amountPaise: Long = 0L,
    val accountId: String = "",
    val toAccountId: String? = null,
    val categoryId: String = "",
    val categoryName: String = "",
    val note: String = "",
    val occurredAtMillis: Long = System.currentTimeMillis(),
    val receiptUri: String? = null,
    val repeatFrequency: String = RepeatFrequency.NONE.name,
    val bookmarked: Boolean = false,
    val bookmarkTitle: String? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    val transactionType: TransactionType get() = TransactionType.fromRaw(type)
    val repeatEnum: RepeatFrequency get() = RepeatFrequency.fromRaw(repeatFrequency)

    fun toCreateMap(uid: String): Map<String, Any> = buildMap {
        val safeType = TransactionType.fromRaw(type)
        put("userId", uid)
        put("type", safeType.name)
        put("amountPaise", amountPaise.coerceIn(1L, 999_999_999_999L))
        put("accountId", accountId)
        val destId = if (safeType == TransactionType.TRANSFER) toAccountId?.trim() else null
        if (!destId.isNullOrEmpty()) {
            put("toAccountId", destId.take(128))
        }
        put("categoryId", categoryId.take(128))
        put("categoryName", categoryName.trim().take(60))
        put("note", note.trim().take(300))
        put("occurredAtMillis", occurredAtMillis.coerceAtLeast(1L))
        val uri = receiptUri?.trim()
        if (!uri.isNullOrEmpty()) {
            put("receiptUri", uri.take(1000))
        }
        put("repeatFrequency", RepeatFrequency.fromRaw(repeatFrequency).name)
        put("bookmarked", bookmarked)
        val bmTitle = bookmarkTitle?.trim()
        if (!bmTitle.isNullOrEmpty()) {
            put("bookmarkTitle", bmTitle.take(60))
        }
        put("createdAt", FieldValue.serverTimestamp())
        put("updatedAt", FieldValue.serverTimestamp())
    }

    fun toUpdateMap(): Map<String, Any?> {
        val safeType = TransactionType.fromRaw(type)
        return mapOf(
            "type" to safeType.name,
            "amountPaise" to amountPaise.coerceIn(1L, 999_999_999_999L),
            "accountId" to accountId,
            "toAccountId" to if (safeType == TransactionType.TRANSFER) toAccountId?.trim()?.take(128)?.ifEmpty { null } else null,
            "categoryId" to categoryId.take(128),
            "categoryName" to categoryName.trim().take(60),
            "note" to note.trim().take(300),
            "occurredAtMillis" to occurredAtMillis.coerceAtLeast(1L),
            "receiptUri" to receiptUri?.trim()?.take(1000)?.ifEmpty { null },
            "repeatFrequency" to RepeatFrequency.fromRaw(repeatFrequency).name,
            "bookmarked" to bookmarked,
            "bookmarkTitle" to bookmarkTitle?.trim()?.take(60)?.ifEmpty { null },
            "updatedAt" to FieldValue.serverTimestamp()
        )
    }
}

@Keep
@IgnoreExtraProperties
data class MonthlyBudget(
    @DocumentId val id: String = "",
    val userId: String = "",
    val monthKey: String = "ALL",
    val categoryId: String = OVERALL_CATEGORY_ID,
    val categoryName: String = "Overall Monthly Budget",
    val limitPaise: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun toCreateMap(uid: String): Map<String, Any> = mapOf(
        "userId" to uid,
        "monthKey" to (monthKey.trim().takeIf { it.length >= 3 }?.take(10) ?: "ALL"),
        "categoryId" to categoryId.trim().ifBlank { OVERALL_CATEGORY_ID }.take(128),
        "categoryName" to categoryName.trim().ifBlank { "Monthly Budget" }.take(60),
        "limitPaise" to limitPaise.coerceIn(1L, 999_999_999_999L),
        "createdAt" to FieldValue.serverTimestamp(),
        "updatedAt" to FieldValue.serverTimestamp()
    )

    fun toUpdateMap(): Map<String, Any> = mapOf(
        "monthKey" to (monthKey.trim().takeIf { it.length >= 3 }?.take(10) ?: "ALL"),
        "categoryId" to categoryId.trim().ifBlank { OVERALL_CATEGORY_ID }.take(128),
        "categoryName" to categoryName.trim().ifBlank { "Monthly Budget" }.take(60),
        "limitPaise" to limitPaise.coerceIn(1L, 999_999_999_999L),
        "updatedAt" to FieldValue.serverTimestamp()
    )

    val isOverall: Boolean
        get() = categoryId == OVERALL_CATEGORY_ID

    val parentCategoryName: String
        get() = categoryName.substringBefore(" / ").trim()

    val subcategoryName: String?
        get() {
            val idx = categoryName.indexOf(" / ")
            return if (idx > 0) categoryName.substring(idx + 3).trim().ifEmpty { null } else null
        }

    val isSubcategoryBudget: Boolean
        get() = !isOverall && subcategoryName != null

    companion object {
        const val OVERALL_CATEGORY_ID = "OVERALL"
    }
}

@Keep
@IgnoreExtraProperties
data class RecurringTemplate(
    @DocumentId val id: String = "",
    val userId: String = "",
    val title: String = "",
    val type: String = TransactionType.EXPENSE.name,
    val amountPaise: Long = 0L,
    val accountId: String = "",
    val toAccountId: String? = null,
    val categoryId: String = "",
    val categoryName: String = "",
    val note: String = "",
    val frequency: String = RepeatFrequency.MONTHLY.name,
    val nextDueMillis: Long = System.currentTimeMillis(),
    val active: Boolean = true,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    val transactionType: TransactionType get() = TransactionType.fromRaw(type)
    val repeatEnum: RepeatFrequency get() = RepeatFrequency.fromRaw(frequency)

    fun toCreateMap(uid: String): Map<String, Any> = buildMap {
        val safeType = TransactionType.fromRaw(type)
        put("userId", uid)
        put("title", title.trim().ifBlank { categoryName.ifBlank { "Recurring Entry" } }.take(60))
        put("type", safeType.name)
        put("amountPaise", amountPaise.coerceIn(1L, 999_999_999_999L))
        put("accountId", accountId)
        val destId = if (safeType == TransactionType.TRANSFER) toAccountId?.trim() else null
        if (!destId.isNullOrEmpty()) {
            put("toAccountId", destId.take(128))
        }
        put("categoryId", categoryId.take(128))
        put("categoryName", categoryName.trim().take(60))
        put("note", note.trim().take(300))
        val safeFreq = when (RepeatFrequency.fromRaw(frequency)) {
            RepeatFrequency.NONE -> RepeatFrequency.MONTHLY.name
            else -> RepeatFrequency.fromRaw(frequency).name
        }
        put("frequency", safeFreq)
        put("nextDueMillis", nextDueMillis.coerceAtLeast(1L))
        put("active", active)
        put("createdAt", FieldValue.serverTimestamp())
        put("updatedAt", FieldValue.serverTimestamp())
    }

    fun toUpdateMap(): Map<String, Any?> {
        val safeType = TransactionType.fromRaw(type)
        val safeFreq = when (RepeatFrequency.fromRaw(frequency)) {
            RepeatFrequency.NONE -> RepeatFrequency.MONTHLY.name
            else -> RepeatFrequency.fromRaw(frequency).name
        }
        return mapOf(
            "title" to title.trim().ifBlank { categoryName.ifBlank { "Recurring Entry" } }.take(60),
            "type" to safeType.name,
            "amountPaise" to amountPaise.coerceIn(1L, 999_999_999_999L),
            "accountId" to accountId,
            "toAccountId" to if (safeType == TransactionType.TRANSFER) toAccountId?.trim()?.take(128)?.ifEmpty { null } else null,
            "categoryId" to categoryId.take(128),
            "categoryName" to categoryName.trim().take(60),
            "note" to note.trim().take(300),
            "frequency" to safeFreq,
            "nextDueMillis" to nextDueMillis.coerceAtLeast(1L),
            "active" to active,
            "updatedAt" to FieldValue.serverTimestamp()
        )
    }
}

enum class KhataPartyType(val label: String) {
    CUSTOMER("Customer"),
    SUPPLIER("Supplier");

    companion object {
        fun fromRaw(raw: String): KhataPartyType =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: CUSTOMER
    }
}

enum class KhataEntryType(val label: String) {
    YOU_GAVE("You Gave"),
    YOU_GOT("You Got");

    companion object {
        fun fromRaw(raw: String): KhataEntryType =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: YOU_GAVE
    }
}

@Keep
@IgnoreExtraProperties
data class KhataParty(
    @DocumentId val id: String = "",
    val userId: String = "",
    val name: String = "",
    val phone: String = "",
    val partyType: String = KhataPartyType.CUSTOMER.name,
    val note: String = "",
    val dueDateMillis: Long? = null,
    val lastRemindedMillis: Long? = null,
    val createdAtMillis: Long = System.currentTimeMillis(),
    val updatedAtMillis: Long = System.currentTimeMillis()
) {
    val partyKind: KhataPartyType get() = KhataPartyType.fromRaw(partyType)
}

@Keep
@IgnoreExtraProperties
data class KhataEntry(
    @DocumentId val id: String = "",
    val userId: String = "",
    val partyId: String = "",
    val entryType: String = KhataEntryType.YOU_GAVE.name,
    val amountPaise: Long = 0L,
    val note: String = "",
    val paymentMode: String = "Udhar / Credit",
    val billNumber: String = "",
    val attachmentUri: String? = null,
    val occurredAtMillis: Long = System.currentTimeMillis()
) {
    val khataEntryType: KhataEntryType get() = KhataEntryType.fromRaw(entryType)
}

