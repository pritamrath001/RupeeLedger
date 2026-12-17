package com.example.data.util

import com.example.data.model.Account
import com.example.data.model.AccountGroup
import com.example.data.model.Category
import com.example.data.model.KhataEntry
import com.example.data.model.KhataEntryType
import com.example.data.model.KhataParty
import com.example.data.model.KhataPartyType
import com.example.data.model.LedgerTransaction
import com.example.data.model.MonthlyBudget
import com.example.data.model.RecurringTemplate
import com.example.data.model.RepeatFrequency
import com.example.data.model.TransactionType
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.roundToLong

data class LedgerBackupBundle(
    val accounts: List<Account>,
    val categories: List<Category>,
    val transactions: List<LedgerTransaction>,
    val budgets: List<MonthlyBudget>,
    val recurring: List<RecurringTemplate>,
    val khataParties: List<KhataParty> = emptyList(),
    val khataEntries: List<KhataEntry> = emptyList(),
    val mainCurrency: String? = null,
    val subCurrency: String? = null,
    val savedTags: List<String>? = null,
    val startScreen: String? = null,
    val exportedAtMillis: Long = 0L
)

data class CsvImportedAccount(
    val id: String = "",
    val name: String,
    val group: String = AccountGroup.CASH.name,
    val balancePaise: Long = 0L,
    val hidden: Boolean = false,
    val sortOrder: Long = 0L,
    val note: String? = null
)

data class CsvImportedRow(
    val id: String = "",
    val occurredAtMillis: Long,
    val type: TransactionType,
    val categoryName: String,
    val accountName: String,
    val toAccountName: String,
    val amountPaise: Long,
    val note: String,
    val repeatFrequency: RepeatFrequency,
    val bookmarked: Boolean
)

data class CsvLedgerImportResult(
    val accounts: List<CsvImportedAccount> = emptyList(),
    val transactions: List<CsvImportedRow> = emptyList()
)

object ExportImportManager {

    private fun doubleEntrySides(
        tx: LedgerTransaction,
        accountMap: Map<String, Account>
    ): Pair<String, String> {
        val accName = accountMap[tx.accountId]?.name ?: tx.accountId
        val toAccName = tx.toAccountId?.let { accountMap[it]?.name ?: it }.orEmpty()
        return when (tx.transactionType) {
            TransactionType.INCOME -> accName to tx.categoryName.ifBlank { "Income" }
            TransactionType.EXPENSE -> tx.categoryName.ifBlank { "Expense" } to accName
            TransactionType.TRANSFER -> toAccName.ifBlank { "Destination Account" } to accName
        }
    }

    private fun formatIsoTimestamp(millis: Long): String {
        val safeMillis = millis.takeIf { it > 0L } ?: System.currentTimeMillis()
        return SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ssZ", Locale.US).format(Date(safeMillis))
    }

    /**
     * Generates an Excel-compatible UTF-8 BOM CSV containing ALL Accounts (groups, balances, notes)
     * and ALL Double-Entry Transactions (Debit Account (+), Credit Account (-), Category, Amount, Note).
     */
    fun buildFullLedgerCsv(
        accounts: List<Account>,
        transactions: List<LedgerTransaction>,
        exportedAtMillis: Long = System.currentTimeMillis()
    ): String {
        val sb = StringBuilder()
        sb.append('\uFEFF') // UTF-8 BOM so Excel/Sheets renders currency symbols properly
        val currencyCode = CurrencyFormatter.code
        val sortedAccounts = accounts.sortedWith(compareBy<Account> { it.sortOrder }.thenBy { it.name.lowercase() })
        val accountMap = sortedAccounts.associateBy { it.id }

        sb.appendLine(csvEscape("RupeeLedger Offline Double-Entry Ledger"))
        sb.appendLine(
            listOf(
                csvEscape("Exported At"),
                csvEscape(LedgerDateUtils.formatCsvDate(exportedAtMillis)),
                csvEscape("Currency"),
                csvEscape(currencyCode),
                csvEscape("Accounts"),
                sortedAccounts.size.toString(),
                csvEscape("Transactions"),
                transactions.size.toString()
            ).joinToString(",")
        )
        sb.appendLine()

        // Section 1: Accounts
        sb.appendLine(csvEscape("[ACCOUNTS]"))
        sb.appendLine(
            listOf(
                "RecordType",
                "Account ID",
                "Account Name",
                "Account Group",
                "Balance ($currencyCode)",
                "Hidden",
                "Sort Order",
                "Note"
            ).joinToString(",") { csvEscape(it) }
        )
        sortedAccounts.forEach { acc ->
            val balanceDecimal = String.format(Locale.US, "%.2f", acc.balancePaise / 100.0)
            sb.appendLine(
                listOf(
                    csvEscape("ACCOUNT"),
                    csvEscape(acc.id),
                    csvEscape(acc.name),
                    csvEscape(acc.group),
                    balanceDecimal,
                    acc.hidden.toString(),
                    acc.sortOrder.toString(),
                    csvEscape(acc.note.orEmpty())
                ).joinToString(",")
            )
        }
        sb.appendLine()

        // Section 2: Double-Entry Transactions
        sb.appendLine(csvEscape("[DOUBLE-ENTRY TRANSACTIONS]"))
        sb.appendLine(
            listOf(
                "RecordType",
                "Transaction ID",
                "Date",
                "Entry Type",
                "Debit Account (+)",
                "Credit Account (-)",
                "Account",
                "To Account",
                "Category",
                "Amount ($currencyCode)",
                "Note",
                "Repeat",
                "Bookmarked"
            ).joinToString(",") { csvEscape(it) }
        )
        transactions.sortedByDescending { it.occurredAtMillis }.forEach { tx ->
            val dateStr = LedgerDateUtils.formatCsvDate(tx.occurredAtMillis)
            val accName = accountMap[tx.accountId]?.name ?: tx.accountId
            val toAccName = tx.toAccountId?.let { accountMap[it]?.name ?: it }.orEmpty()
            val (debitAcc, creditAcc) = doubleEntrySides(tx, accountMap)
            val amountDecimal = String.format(Locale.US, "%.2f", tx.amountPaise / 100.0)
            sb.appendLine(
                listOf(
                    csvEscape("TRANSACTION"),
                    csvEscape(tx.id),
                    csvEscape(dateStr),
                    csvEscape(tx.type),
                    csvEscape(debitAcc),
                    csvEscape(creditAcc),
                    csvEscape(accName),
                    csvEscape(toAccName),
                    csvEscape(tx.categoryName),
                    amountDecimal,
                    csvEscape(tx.note),
                    csvEscape(tx.repeatFrequency),
                    tx.bookmarked.toString()
                ).joinToString(",")
            )
        }
        return sb.toString()
    }

    /**
     * Backward-compatible transaction-only CSV builder.
     */
    fun buildTransactionsCsv(
        transactions: List<LedgerTransaction>,
        accountMap: Map<String, Account>
    ): String = buildFullLedgerCsv(
        accounts = accountMap.values.toList(),
        transactions = transactions
    )

    fun buildKhataCsv(
        parties: List<KhataParty>,
        entries: List<KhataEntry>,
        exportedAtMillis: Long = System.currentTimeMillis()
    ): String {
        val sb = StringBuilder()
        sb.append('\uFEFF')
        val currencyCode = CurrencyFormatter.code
        val partyMap = parties.associateBy { it.id }
        val entriesByParty = entries.groupBy { it.partyId }

        sb.appendLine(csvEscape("RupeeLedger Khata Book Report"))
        sb.appendLine(
            listOf(
                csvEscape("Exported At"),
                csvEscape(LedgerDateUtils.formatCsvDate(exportedAtMillis)),
                csvEscape("Parties"),
                parties.size.toString(),
                csvEscape("Entries"),
                entries.size.toString()
            ).joinToString(",")
        )
        sb.appendLine()
        sb.appendLine(csvEscape("[KHATA PARTIES SUMMARY]"))
        sb.appendLine(
            listOf(
                "Party Name",
                "Phone",
                "Type",
                "You Gave ($currencyCode)",
                "You Got ($currencyCode)",
                "Net Balance ($currencyCode)",
                "Status",
                "Note"
            ).joinToString(",") { csvEscape(it) }
        )
        parties.forEach { p ->
            val pEntries = entriesByParty[p.id].orEmpty()
            val gave = pEntries.filter { it.khataEntryType == KhataEntryType.YOU_GAVE }.sumOf { it.amountPaise }
            val got = pEntries.filter { it.khataEntryType == KhataEntryType.YOU_GOT }.sumOf { it.amountPaise }
            val net = gave - got
            val status = when {
                net > 0L -> "You Will Get"
                net < 0L -> "You Will Give"
                else -> "Settled"
            }
            sb.appendLine(
                listOf(
                    csvEscape(p.name),
                    csvEscape(p.phone),
                    csvEscape(p.partyKind.label),
                    String.format(Locale.US, "%.2f", gave / 100.0),
                    String.format(Locale.US, "%.2f", got / 100.0),
                    String.format(Locale.US, "%.2f", kotlin.math.abs(net) / 100.0),
                    csvEscape(status),
                    csvEscape(p.note)
                ).joinToString(",")
            )
        }
        sb.appendLine()
        sb.appendLine(csvEscape("[KHATA ENTRIES]"))
        sb.appendLine(
            listOf(
                "Date",
                "Party Name",
                "Party Type",
                "Entry Type",
                "Amount ($currencyCode)",
                "Mode",
                "Bill No",
                "Details"
            ).joinToString(",") { csvEscape(it) }
        )
        entries.sortedByDescending { it.occurredAtMillis }.forEach { e ->
            val p = partyMap[e.partyId]
            sb.appendLine(
                listOf(
                    csvEscape(LedgerDateUtils.formatCsvDate(e.occurredAtMillis)),
                    csvEscape(p?.name ?: "Party"),
                    csvEscape(p?.partyKind?.label ?: "Customer"),
                    csvEscape(e.khataEntryType.label),
                    String.format(Locale.US, "%.2f", e.amountPaise / 100.0),
                    csvEscape(e.paymentMode),
                    csvEscape(e.billNumber),
                    csvEscape(e.note)
                ).joinToString(",")
            )
        }
        return sb.toString()
    }

    /**
     * Generates a pretty-printed (indented) formatted JSON archive of all double-entry
     * accounts, transactions (with debit/credit legs), categories, budgets, and recurring rules.
     */
    fun buildJsonBackup(bundle: LedgerBackupBundle): String {
        val root = JSONObject()
        val exportTimestamp = bundle.exportedAtMillis.takeIf { it > 0L } ?: System.currentTimeMillis()
        val currencyCode = CurrencyFormatter.code
        val accountMap = bundle.accounts.associateBy { it.id }

        root.put("format", "rupeeledger-double-entry-v1")
        root.put("version", 2)
        root.put("exportedAtMillis", exportTimestamp)
        root.put("exportedAtIso", formatIsoTimestamp(exportTimestamp))
        root.put("currencyCode", currencyCode)

        val accArr = JSONArray()
        bundle.accounts.forEach { acc ->
            accArr.put(JSONObject().apply {
                put("id", acc.id)
                put("name", acc.name)
                put("group", acc.group)
                put("balancePaise", acc.balancePaise)
                put("balanceDecimal", String.format(Locale.US, "%.2f", acc.balancePaise / 100.0))
                put("balanceFormatted", CurrencyFormatter.formatInr(acc.balancePaise, showDecimalsIfWhole = true))
                put("iconKey", acc.iconKey)
                put("colorHex", acc.colorHex)
                if (!acc.note.isNullOrBlank()) put("note", acc.note)
                put("hidden", acc.hidden)
                put("sortOrder", acc.sortOrder)
            })
        }
        root.put("accounts", accArr)

        val catArr = JSONArray()
        bundle.categories.forEach { cat ->
            catArr.put(JSONObject().apply {
                put("id", cat.id)
                put("name", cat.name)
                put("type", cat.type)
                put("iconKey", cat.iconKey)
                put("colorHex", cat.colorHex)
                put("sortOrder", cat.sortOrder)
                put("subcategories", JSONArray(cat.subcategories))
            })
        }
        root.put("categories", catArr)

        val txArr = JSONArray()
        bundle.transactions.forEach { tx ->
            val accName = accountMap[tx.accountId]?.name ?: tx.accountId
            val toAccName = tx.toAccountId?.let { accountMap[it]?.name ?: it }.orEmpty()
            val (debitAcc, creditAcc) = doubleEntrySides(tx, accountMap)
            txArr.put(JSONObject().apply {
                put("id", tx.id)
                put("type", tx.type)
                put("amountPaise", tx.amountPaise)
                put("amountDecimal", String.format(Locale.US, "%.2f", tx.amountPaise / 100.0))
                put("accountId", tx.accountId)
                put("accountName", accName)
                if (!tx.toAccountId.isNullOrBlank()) {
                    put("toAccountId", tx.toAccountId)
                    put("toAccountName", toAccName)
                }
                put("debitAccount", debitAcc)
                put("creditAccount", creditAcc)
                put("categoryId", tx.categoryId)
                put("categoryName", tx.categoryName)
                put("note", tx.note)
                put("occurredAtMillis", tx.occurredAtMillis)
                put("occurredAtIso", formatIsoTimestamp(tx.occurredAtMillis))
                put("repeatFrequency", tx.repeatFrequency)
                put("bookmarked", tx.bookmarked)
                if (!tx.bookmarkTitle.isNullOrBlank()) put("bookmarkTitle", tx.bookmarkTitle)
            })
        }
        root.put("transactions", txArr)

        val budgetArr = JSONArray()
        bundle.budgets.forEach { b ->
            budgetArr.put(JSONObject().apply {
                put("id", b.id)
                put("monthKey", b.monthKey)
                put("categoryId", b.categoryId)
                put("categoryName", b.categoryName)
                put("limitPaise", b.limitPaise)
            })
        }
        root.put("budgets", budgetArr)

        val recArr = JSONArray()
        bundle.recurring.forEach { r ->
            recArr.put(JSONObject().apply {
                put("id", r.id)
                put("title", r.title)
                put("type", r.type)
                put("amountPaise", r.amountPaise)
                put("accountId", r.accountId)
                if (!r.toAccountId.isNullOrBlank()) put("toAccountId", r.toAccountId)
                put("categoryId", r.categoryId)
                put("categoryName", r.categoryName)
                put("note", r.note)
                put("frequency", r.frequency)
                put("nextDueMillis", r.nextDueMillis)
                put("active", r.active)
            })
        }
        root.put("recurring", recArr)

        val khataPartiesArr = JSONArray()
        bundle.khataParties.forEach { p ->
            khataPartiesArr.put(JSONObject().apply {
                put("id", p.id)
                put("name", p.name)
                put("phone", p.phone)
                put("partyType", p.partyType)
                put("note", p.note)
                if (p.dueDateMillis != null) put("dueDateMillis", p.dueDateMillis)
                if (p.lastRemindedMillis != null) put("lastRemindedMillis", p.lastRemindedMillis)
                put("createdAtMillis", p.createdAtMillis)
                put("updatedAtMillis", p.updatedAtMillis)
            })
        }
        root.put("khataParties", khataPartiesArr)

        val khataEntriesArr = JSONArray()
        bundle.khataEntries.forEach { e ->
            khataEntriesArr.put(JSONObject().apply {
                put("id", e.id)
                put("partyId", e.partyId)
                put("entryType", e.entryType)
                put("amountPaise", e.amountPaise)
                put("note", e.note)
                put("paymentMode", e.paymentMode)
                put("billNumber", e.billNumber)
                put("occurredAtMillis", e.occurredAtMillis)
            })
        }
        root.put("khataEntries", khataEntriesArr)

        val hasPrefs = !bundle.mainCurrency.isNullOrBlank() ||
            !bundle.subCurrency.isNullOrBlank() ||
            !bundle.savedTags.isNullOrEmpty() ||
            !bundle.startScreen.isNullOrBlank()
        if (hasPrefs) {
            root.put("preferences", JSONObject().apply {
                if (!bundle.mainCurrency.isNullOrBlank()) put("mainCurrency", bundle.mainCurrency)
                if (!bundle.subCurrency.isNullOrBlank()) put("subCurrency", bundle.subCurrency)
                if (!bundle.startScreen.isNullOrBlank()) put("startScreen", bundle.startScreen)
                if (bundle.savedTags != null) put("savedTags", JSONArray(bundle.savedTags))
            })
        }

        return root.toString(2)
    }

    fun parseJsonBackup(rawJson: String, uid: String): Result<LedgerBackupBundle> = runCatching {
        val trimmedJson = rawJson.removePrefix("\uFEFF").trim()
        val root = JSONObject(trimmedJson)
        val exportedAtMillis = root.optLong("exportedAtMillis", 0L).coerceAtLeast(0L)

        val accounts = mutableListOf<Account>()
        val accountIdByName = mutableMapOf<String, String>()
        val accArr = root.optJSONArray("accounts") ?: JSONArray()
        for (i in 0 until accArr.length()) {
            val o = accArr.getJSONObject(i)
            val id = sanitizeDocId(o.optString("id"), "acc_imp_$i")
            val name = o.optString("name", "Account").ifBlank { "Account" }.take(60)
            val balancePaise = when {
                o.has("balancePaise") -> o.optLong("balancePaise", 0L)
                o.has("balanceDecimal") -> parseDecimalToPaise(o.optString("balanceDecimal")) ?: 0L
                o.has("balance") -> parseDecimalToPaise(o.optString("balance")) ?: 0L
                else -> 0L
            }
            accounts.add(
                Account(
                    id = id,
                    userId = uid,
                    name = name,
                    group = AccountGroup.fromRaw(o.optString("group", "CASH")).name,
                    balancePaise = balancePaise,
                    iconKey = o.optString("iconKey", "wallet").ifBlank { "wallet" },
                    colorHex = o.optLong("colorHex", 0xFF0F766E),
                    note = o.optString("note").takeIf { it.isNotBlank() },
                    hidden = o.optBoolean("hidden", false),
                    sortOrder = o.optLong("sortOrder", i.toLong())
                )
            )
            accountIdByName[name.lowercase(Locale.US)] = id
        }

        val categories = mutableListOf<Category>()
        val catArr = root.optJSONArray("categories") ?: JSONArray()
        for (i in 0 until catArr.length()) {
            val o = catArr.getJSONObject(i)
            val id = sanitizeDocId(o.optString("id"), "cat_imp_$i")
            val subArr = o.optJSONArray("subcategories")
            val subs = buildList {
                if (subArr != null) {
                    for (j in 0 until subArr.length()) {
                        val s = subArr.optString(j).trim()
                        if (s.isNotEmpty()) add(s.take(30))
                    }
                }
            }
            categories.add(
                Category(
                    id = id,
                    userId = uid,
                    name = o.optString("name", "Other").ifBlank { "Other" }.take(40),
                    type = o.optString("type", "EXPENSE"),
                    iconKey = o.optString("iconKey", "category"),
                    colorHex = o.optLong("colorHex", 0xFFE11D48),
                    sortOrder = o.optLong("sortOrder", i.toLong()),
                    subcategories = subs
                )
            )
        }

        fun resolveJsonAccountId(rawId: String, rawName: String, fallbackId: String): String {
            val cleanId = rawId.trim()
            if (cleanId.isNotBlank() && accounts.any { it.id == cleanId }) return sanitizeDocId(cleanId, fallbackId)
            val cleanName = rawName.trim()
            if (cleanName.isNotBlank()) {
                accountIdByName[cleanName.lowercase(Locale.US)]?.let { return it }
            }
            return if (cleanId.isNotBlank()) sanitizeDocId(cleanId, fallbackId) else fallbackId
        }

        val transactions = mutableListOf<LedgerTransaction>()
        val txArr = root.optJSONArray("transactions") ?: JSONArray()
        for (i in 0 until txArr.length()) {
            val o = txArr.getJSONObject(i)
            val id = sanitizeDocId(o.optString("id"), "tx_imp_$i")
            val amount = when {
                o.has("amountPaise") -> o.optLong("amountPaise", 0L)
                o.has("amountDecimal") -> parseDecimalToPaise(o.optString("amountDecimal")) ?: 0L
                o.has("amount") -> parseDecimalToPaise(o.optString("amount")) ?: 0L
                else -> 0L
            }
            if (amount <= 0L) continue

            val fallbackAccId = accounts.firstOrNull()?.id ?: "acc_cash"
            val resolvedAccId = resolveJsonAccountId(
                rawId = o.optString("accountId"),
                rawName = o.optString("accountName"),
                fallbackId = fallbackAccId
            )
            val rawToId = o.optString("toAccountId")
            val rawToName = o.optString("toAccountName")
            val resolvedToId = if (rawToId.isNotBlank() || rawToName.isNotBlank()) {
                resolveJsonAccountId(rawToId, rawToName, "").takeIf { it.isNotBlank() }
            } else null

            val occurredMillis = when {
                o.optLong("occurredAtMillis", 0L) > 0L -> o.optLong("occurredAtMillis")
                o.optString("occurredAtIso").isNotBlank() -> parseFlexibleDateMillis(o.optString("occurredAtIso"))
                o.optString("date").isNotBlank() -> parseFlexibleDateMillis(o.optString("date"))
                else -> System.currentTimeMillis()
            }.coerceAtLeast(1L)

            transactions.add(
                LedgerTransaction(
                    id = id,
                    userId = uid,
                    type = TransactionType.fromRaw(o.optString("type", "EXPENSE")).name,
                    amountPaise = amount,
                    accountId = resolvedAccId,
                    toAccountId = resolvedToId,
                    categoryId = o.optString("categoryId", ""),
                    categoryName = o.optString("categoryName", ""),
                    note = o.optString("note", ""),
                    occurredAtMillis = occurredMillis,
                    repeatFrequency = RepeatFrequency.fromRaw(o.optString("repeatFrequency", "NONE")).name,
                    bookmarked = o.optBoolean("bookmarked", false),
                    bookmarkTitle = o.optString("bookmarkTitle").takeIf { it.isNotBlank() }
                )
            )
        }

        val budgets = mutableListOf<MonthlyBudget>()
        val budgetArr = root.optJSONArray("budgets") ?: JSONArray()
        for (i in 0 until budgetArr.length()) {
            val o = budgetArr.getJSONObject(i)
            val limit = o.optLong("limitPaise", 0L)
            if (limit <= 0L) continue
            budgets.add(
                MonthlyBudget(
                    id = sanitizeDocId(o.optString("id"), "bgt_imp_$i"),
                    userId = uid,
                    monthKey = o.optString("monthKey", "ALL"),
                    categoryId = o.optString("categoryId", MonthlyBudget.OVERALL_CATEGORY_ID),
                    categoryName = o.optString("categoryName", "Monthly Budget"),
                    limitPaise = limit
                )
            )
        }

        val recurring = mutableListOf<RecurringTemplate>()
        val recArr = root.optJSONArray("recurring") ?: JSONArray()
        for (i in 0 until recArr.length()) {
            val o = recArr.getJSONObject(i)
            val amount = o.optLong("amountPaise", 0L)
            if (amount <= 0L) continue
            recurring.add(
                RecurringTemplate(
                    id = sanitizeDocId(o.optString("id"), "rec_imp_$i"),
                    userId = uid,
                    title = o.optString("title", "Recurring"),
                    type = o.optString("type", "EXPENSE"),
                    amountPaise = amount,
                    accountId = sanitizeDocId(o.optString("accountId"), accounts.firstOrNull()?.id ?: "acc_cash"),
                    toAccountId = o.optString("toAccountId").takeIf { it.isNotBlank() }?.let { sanitizeDocId(it, "") }?.takeIf { it.isNotBlank() },
                    categoryId = o.optString("categoryId", ""),
                    categoryName = o.optString("categoryName", ""),
                    note = o.optString("note", ""),
                    frequency = o.optString("frequency", "MONTHLY"),
                    nextDueMillis = o.optLong("nextDueMillis", System.currentTimeMillis()).coerceAtLeast(1L),
                    active = o.optBoolean("active", true)
                )
            )
        }

        val khataParties = mutableListOf<KhataParty>()
        val khataPartiesArr = root.optJSONArray("khataParties") ?: JSONArray()
        for (i in 0 until khataPartiesArr.length()) {
            val o = khataPartiesArr.getJSONObject(i)
            val id = sanitizeDocId(o.optString("id"), "khp_imp_$i")
            khataParties.add(
                KhataParty(
                    id = id,
                    userId = uid,
                    name = o.optString("name", "Party").ifBlank { "Party" }.take(60),
                    phone = o.optString("phone", "").take(24),
                    partyType = KhataPartyType.fromRaw(o.optString("partyType", "CUSTOMER")).name,
                    note = o.optString("note", "").take(200),
                    dueDateMillis = if (o.has("dueDateMillis") && !o.isNull("dueDateMillis")) o.optLong("dueDateMillis") else null,
                    lastRemindedMillis = if (o.has("lastRemindedMillis") && !o.isNull("lastRemindedMillis")) o.optLong("lastRemindedMillis") else null,
                    createdAtMillis = o.optLong("createdAtMillis", System.currentTimeMillis()).coerceAtLeast(1L),
                    updatedAtMillis = o.optLong("updatedAtMillis", System.currentTimeMillis()).coerceAtLeast(1L)
                )
            )
        }

        val khataEntries = mutableListOf<KhataEntry>()
        val khataEntriesArr = root.optJSONArray("khataEntries") ?: JSONArray()
        for (i in 0 until khataEntriesArr.length()) {
            val o = khataEntriesArr.getJSONObject(i)
            val amount = o.optLong("amountPaise", 0L)
            if (amount <= 0L) continue
            val partyId = sanitizeDocId(o.optString("partyId"), "")
            if (partyId.isBlank()) continue
            khataEntries.add(
                KhataEntry(
                    id = sanitizeDocId(o.optString("id"), "khe_imp_$i"),
                    userId = uid,
                    partyId = partyId,
                    entryType = KhataEntryType.fromRaw(o.optString("entryType", "YOU_GAVE")).name,
                    amountPaise = amount,
                    note = o.optString("note", "").take(300),
                    paymentMode = o.optString("paymentMode", "Udhar / Credit").ifBlank { "Udhar / Credit" }.take(40),
                    billNumber = o.optString("billNumber", "").take(40),
                    occurredAtMillis = o.optLong("occurredAtMillis", System.currentTimeMillis()).coerceAtLeast(1L)
                )
            )
        }

        val prefsObj = root.optJSONObject("preferences")
        val mainCurrency = prefsObj?.optString("mainCurrency")?.takeIf { it.isNotBlank() }
        val subCurrency = prefsObj?.optString("subCurrency")?.takeIf { it.isNotBlank() }
        val startScreen = prefsObj?.optString("startScreen")?.takeIf { it.isNotBlank() }
        val savedTagsArr = prefsObj?.optJSONArray("savedTags")
        val savedTags = if (savedTagsArr != null) {
            buildList<String> {
                for (i in 0 until savedTagsArr.length()) {
                    val tag = savedTagsArr.optString(i).trim()
                    if (tag.isNotEmpty()) add(tag.take(30))
                }
            }
        } else null

        LedgerBackupBundle(
            accounts = accounts,
            categories = categories,
            transactions = transactions,
            budgets = budgets,
            recurring = recurring,
            khataParties = khataParties,
            khataEntries = khataEntries,
            mainCurrency = mainCurrency,
            subCurrency = subCurrency,
            savedTags = savedTags,
            startScreen = startScreen,
            exportedAtMillis = exportedAtMillis
        )
    }

    /**
     * Parses both full RupeeLedger Double-Entry CSVs (containing [ACCOUNTS] + [DOUBLE-ENTRY TRANSACTIONS])
     * and legacy/external transaction CSV spreadsheets.
     */
    fun parseLedgerCsv(rawCsv: String): Result<CsvLedgerImportResult> = runCatching {
        val cleaned = rawCsv.removePrefix("\uFEFF").trim()
        if (cleaned.isEmpty()) return@runCatching CsvLedgerImportResult()

        val records = parseCsvRecords(cleaned).filter { row -> row.any { it.isNotBlank() } }
        if (records.isEmpty()) return@runCatching CsvLedgerImportResult()

        val accounts = mutableListOf<CsvImportedAccount>()
        val transactions = mutableListOf<CsvImportedRow>()

        // Detect if structured ACCOUNT / TRANSACTION rows exist
        val hasStructuredRecords = records.any { row ->
            val first = row.firstOrNull().orEmpty().trim().uppercase(Locale.US)
            first == "ACCOUNT" || first == "TRANSACTION"
        }

        if (hasStructuredRecords) {
            records.forEachIndexed { idx, cols ->
                val tag = cols.getOrNull(0).orEmpty().trim().uppercase(Locale.US)
                when (tag) {
                    "ACCOUNT" -> {
                        val accName = cols.getOrNull(2).orEmpty().trim()
                        if (accName.isEmpty()) return@forEachIndexed
                        val accId = cols.getOrNull(1).orEmpty().trim().let {
                            if (it.isNotEmpty()) sanitizeDocId(it, "acc_csv_$idx") else ""
                        }
                        val group = AccountGroup.fromRaw(cols.getOrNull(3).orEmpty().trim()).name
                        val balancePaise = parseDecimalToPaise(cols.getOrNull(4).orEmpty()) ?: 0L
                        val hidden = cols.getOrNull(5)?.trim().equals("true", ignoreCase = true)
                        val sortOrder = cols.getOrNull(6)?.trim()?.toLongOrNull() ?: accounts.size.toLong()
                        val note = cols.getOrNull(7)?.trim()?.takeIf { it.isNotEmpty() }
                        accounts.add(
                            CsvImportedAccount(
                                id = accId,
                                name = accName.take(60),
                                group = group,
                                balancePaise = balancePaise,
                                hidden = hidden,
                                sortOrder = sortOrder,
                                note = note
                            )
                        )
                    }
                    "TRANSACTION" -> {
                        if (cols.size < 10) return@forEachIndexed
                        val txId = cols.getOrNull(1).orEmpty().trim().let {
                            if (it.isNotEmpty()) sanitizeDocId(it, "tx_csv_$idx") else ""
                        }
                        val dateStr = cols.getOrNull(2).orEmpty()
                        val typeRaw = cols.getOrNull(3).orEmpty().trim().uppercase(Locale.US)
                        val debitAcc = cols.getOrNull(4).orEmpty().trim()
                        val creditAcc = cols.getOrNull(5).orEmpty().trim()
                        val accountRaw = cols.getOrNull(6).orEmpty().trim()
                        val toAccountRaw = cols.getOrNull(7).orEmpty().trim()
                        val category = cols.getOrNull(8).orEmpty().trim()
                        val paise = parseDecimalToPaise(cols.getOrNull(9).orEmpty()) ?: return@forEachIndexed
                        if (paise <= 0L) return@forEachIndexed

                        val type = parseTransactionType(typeRaw)
                        val resolvedAccount = accountRaw.ifBlank {
                            when (type) {
                                TransactionType.INCOME -> debitAcc
                                TransactionType.EXPENSE, TransactionType.TRANSFER -> creditAcc
                            }
                        }.ifBlank { "Cash" }
                        val resolvedToAccount = toAccountRaw.ifBlank {
                            if (type == TransactionType.TRANSFER) debitAcc else ""
                        }
                        val resolvedCategory = category.ifBlank {
                            when (type) {
                                TransactionType.INCOME -> creditAcc.ifBlank { "Income" }
                                TransactionType.EXPENSE -> debitAcc.ifBlank { "Other" }
                                TransactionType.TRANSFER -> "Transfer"
                            }
                        }
                        val note = cols.getOrNull(10).orEmpty().trim()
                        val repeat = RepeatFrequency.fromRaw(cols.getOrNull(11).orEmpty().trim().uppercase(Locale.US))
                        val bookmarked = cols.getOrNull(12)?.trim().equals("true", ignoreCase = true)

                        transactions.add(
                            CsvImportedRow(
                                id = txId,
                                occurredAtMillis = parseFlexibleDateMillis(dateStr),
                                type = type,
                                categoryName = resolvedCategory,
                                accountName = resolvedAccount,
                                toAccountName = resolvedToAccount,
                                amountPaise = paise,
                                note = note,
                                repeatFrequency = repeat,
                                bookmarked = bookmarked
                            )
                        )
                    }
                }
            }
            return@runCatching CsvLedgerImportResult(accounts = accounts, transactions = transactions)
        }

        // Legacy or generic single-table transaction CSV
        val firstCols = records.first()
        val hasHeader = firstCols.any {
            it.contains("amount", ignoreCase = true) ||
                it.contains("date", ignoreCase = true) ||
                it.contains("account", ignoreCase = true)
        }
        val startIndex = if (hasHeader) 1 else 0

        for (i in startIndex until records.size) {
            val cols = records[i]
            if (cols.size < 4) continue
            val dateStr = cols.getOrNull(0).orEmpty()
            val typeRaw = cols.getOrNull(1).orEmpty().trim().uppercase(Locale.US)
            val category = cols.getOrNull(2).orEmpty().trim()
            val account = cols.getOrNull(3).orEmpty().trim()
            val toAccount = cols.getOrNull(4).orEmpty().trim()
            val paise = parseDecimalToPaise(cols.getOrNull(5).orEmpty()) ?: continue
            if (paise <= 0L) continue

            val type = parseTransactionType(typeRaw)
            val note = cols.getOrNull(6).orEmpty().trim()
            val repeat = RepeatFrequency.fromRaw(cols.getOrNull(7).orEmpty().trim().uppercase(Locale.US))
            val bookmarked = cols.getOrNull(8)?.trim().equals("true", ignoreCase = true)

            transactions.add(
                CsvImportedRow(
                    occurredAtMillis = parseFlexibleDateMillis(dateStr),
                    type = type,
                    categoryName = category,
                    accountName = account.ifBlank { "Cash" },
                    toAccountName = toAccount,
                    amountPaise = paise,
                    note = note,
                    repeatFrequency = repeat,
                    bookmarked = bookmarked
                )
            )
        }
        CsvLedgerImportResult(accounts = emptyList(), transactions = transactions)
    }

    fun parseTransactionsCsv(rawCsv: String): Result<List<CsvImportedRow>> =
        parseLedgerCsv(rawCsv).map { it.transactions }

    private fun parseTransactionType(raw: String): TransactionType {
        val upper = raw.trim().uppercase(Locale.US)
        return when {
            upper.contains("INC") -> TransactionType.INCOME
            upper.contains("TRANS") -> TransactionType.TRANSFER
            else -> TransactionType.EXPENSE
        }
    }

    private fun parseDecimalToPaise(raw: String): Long? {
        val amountStr = Regex("[^0-9.\\-]").replace(raw, "").trim()
        val value = amountStr.toDoubleOrNull() ?: return null
        return (value * 100.0).roundToLong()
    }

    private fun parseFlexibleDateMillis(text: String): Long {
        val trimmed = text.trim()
        if (trimmed.isEmpty()) return System.currentTimeMillis()
        val dateFormats = listOf(
            SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ssZ", Locale.US),
            SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss", Locale.US),
            SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US),
            SimpleDateFormat("yyyy-MM-dd", Locale.US),
            SimpleDateFormat("dd/MM/yyyy HH:mm", Locale.US),
            SimpleDateFormat("dd/MM/yyyy", Locale.US),
            SimpleDateFormat("MM/dd/yyyy", Locale.US)
        )
        for (fmt in dateFormats) {
            val parsed = runCatching { fmt.parse(trimmed)?.time }.getOrNull()
            if (parsed != null && parsed > 0L) return parsed
        }
        return System.currentTimeMillis()
    }

    /**
     * RFC-4180 CSV record parser supporting quoted fields containing commas, escaped quotes, and newlines.
     */
    private fun parseCsvRecords(input: String): List<List<String>> {
        val records = mutableListOf<List<String>>()
        var currentRow = mutableListOf<String>()
        val currentField = StringBuilder()
        var inQuotes = false
        var i = 0
        while (i < input.length) {
            val ch = input[i]
            when {
                inQuotes -> {
                    if (ch == '"') {
                        if (i + 1 < input.length && input[i + 1] == '"') {
                            currentField.append('"')
                            i++
                        } else {
                            inQuotes = false
                        }
                    } else {
                        currentField.append(ch)
                    }
                }
                ch == '"' -> {
                    inQuotes = true
                }
                ch == ',' -> {
                    currentRow.add(currentField.toString())
                    currentField.clear()
                }
                ch == '\r' -> {
                    if (i + 1 < input.length && input[i + 1] == '\n') i++
                    currentRow.add(currentField.toString())
                    currentField.clear()
                    records.add(currentRow)
                    currentRow = mutableListOf()
                }
                ch == '\n' -> {
                    currentRow.add(currentField.toString())
                    currentField.clear()
                    records.add(currentRow)
                    currentRow = mutableListOf()
                }
                else -> currentField.append(ch)
            }
            i++
        }
        if (currentField.isNotEmpty() || currentRow.isNotEmpty()) {
            currentRow.add(currentField.toString())
            records.add(currentRow)
        }
        return records
    }

    private fun csvEscape(raw: String): String {
        val escaped = raw.replace("\"", "\"\"")
        return "\"$escaped\""
    }

    private fun sanitizeDocId(raw: String, fallback: String): String {
        val cleaned = raw.replace(Regex("[^a-zA-Z0-9_\\-]"), "").take(128)
        return cleaned.ifBlank { fallback }
    }
}
