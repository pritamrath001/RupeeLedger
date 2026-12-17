package com.example.data.util

import com.example.data.model.LedgerTransaction
import com.example.data.model.MonthlyBudget
import com.example.data.model.TransactionType

enum class BudgetAlertLevel {
    NORMAL,
    WARNING_80,
    LIMIT_REACHED,
    EXCEEDED
}

data class BudgetAlertSummary(
    val budget: MonthlyBudget,
    val month: YearMonthKey,
    val spentPaise: Long,
    val remainingPaise: Long,
    val percentUsed: Int,
    val level: BudgetAlertLevel
) {
    val isWarningOrAbove: Boolean
        get() = level != BudgetAlertLevel.NORMAL

    val alertTierKey: String
        get() = when (level) {
            BudgetAlertLevel.NORMAL -> "NORMAL"
            BudgetAlertLevel.WARNING_80 -> "WARN80"
            BudgetAlertLevel.LIMIT_REACHED, BudgetAlertLevel.EXCEEDED -> "LIMIT100"
        }

    fun buildAlertTitle(): String {
        val target = budget.categoryName.ifBlank { "Monthly Budget" }
        return when (level) {
            BudgetAlertLevel.EXCEEDED -> "Budget Exceeded: $target ($percentUsed%)"
            BudgetAlertLevel.LIMIT_REACHED -> "Budget Limit Reached: $target (100%)"
            BudgetAlertLevel.WARNING_80 -> "80%+ Budget Warning: $target ($percentUsed%)"
            BudgetAlertLevel.NORMAL -> "$target Budget ($percentUsed%)"
        }
    }

    fun buildAlertBody(): String {
        val target = budget.categoryName.ifBlank { "Monthly Budget" }
        val spentStr = CurrencyFormatter.formatInr(spentPaise)
        val limitStr = CurrencyFormatter.formatInr(budget.limitPaise)
        return when {
            remainingPaise < 0L ->
                "Spent $spentStr of your $limitStr monthly limit for $target (over by ${CurrencyFormatter.formatInr(-remainingPaise)})."
            remainingPaise == 0L ->
                "You have spent 100% ($spentStr) of your $limitStr monthly limit for $target."
            else ->
                "Spent $spentStr of $limitStr ($percentUsed%) for $target in ${month.displayMonthYear()}. Only ${CurrencyFormatter.formatInr(remainingPaise)} remaining."
        }
    }
}

data class BudgetViolation(
    val budget: MonthlyBudget,
    val alreadySpentPaise: Long,
    val remainingPaise: Long,
    val attemptedPaise: Long,
    val exceededByPaise: Long
) {
    fun buildUserMessage(): String {
        val target = budget.categoryName.ifBlank { "Monthly Budget" }
        val limitStr = CurrencyFormatter.formatInr(budget.limitPaise)
        val spentStr = CurrencyFormatter.formatInr(alreadySpentPaise)
        val remStr = CurrencyFormatter.formatInr(remainingPaise)
        val attemptedStr = CurrencyFormatter.formatInr(attemptedPaise)
        return if (remainingPaise <= 0L) {
            "Monthly limit reached for $target ($limitStr). Already spent $spentStr — cannot add $attemptedStr."
        } else {
            "Monthly limit for $target is $limitStr. Already spent $spentStr (only $remStr left) — cannot add $attemptedStr."
        }
    }
}

class BudgetExceededException(val violation: BudgetViolation) :
    IllegalStateException(violation.buildUserMessage())

data class BudgetStatusInfo(
    val budget: MonthlyBudget,
    val alreadySpentPaise: Long,
    val remainingPaise: Long,
    val projectedSpentPaise: Long,
    val projectedPercentUsed: Int,
    val isWarning80Plus: Boolean,
    val isExceeded: Boolean
)

/**
 * Pure, authoritative engine for matching Overall, Category, and Subcategory monthly budgets,
 * evaluating 80%+ spending warnings, and blocking expenses that exceed configured monthly limits.
 */
object BudgetEnforcementEngine {

    const val WARNING_THRESHOLD_PERCENT = 80

    fun classifyAlertLevel(spentPaise: Long, limitPaise: Long): BudgetAlertLevel {
        if (limitPaise <= 0L || spentPaise <= 0L) return BudgetAlertLevel.NORMAL
        return when {
            spentPaise > limitPaise -> BudgetAlertLevel.EXCEEDED
            spentPaise == limitPaise -> BudgetAlertLevel.LIMIT_REACHED
            spentPaise * 100L >= limitPaise * WARNING_THRESHOLD_PERCENT -> BudgetAlertLevel.WARNING_80
            else -> BudgetAlertLevel.NORMAL
        }
    }

    fun budgetAppliesToMonth(budget: MonthlyBudget, month: YearMonthKey): Boolean {
        val key = budget.monthKey.trim()
        return key.equals("ALL", ignoreCase = true) || key == month.keyString()
    }

    fun budgetMatchesExpenseCategory(
        budget: MonthlyBudget,
        txCategoryId: String,
        txCategoryName: String
    ): Boolean {
        if (budget.isOverall) return true

        val txParent = txCategoryName.substringBefore(" / ").trim()
        val txSub = txCategoryName.indexOf(" / ").takeIf { it > 0 }
            ?.let { txCategoryName.substring(it + 3).trim().ifEmpty { null } }

        val parentMatches = (txCategoryId.isNotBlank() && txCategoryId == budget.categoryId) ||
            (txParent.isNotBlank() && txParent.equals(budget.parentCategoryName, ignoreCase = true))

        if (!parentMatches) return false

        val requiredSub = budget.subcategoryName
        return if (requiredSub != null) {
            txSub != null && txSub.equals(requiredSub, ignoreCase = true)
        } else {
            true
        }
    }

    fun budgetMatchesTransaction(
        budget: MonthlyBudget,
        tx: LedgerTransaction,
        targetMonth: YearMonthKey
    ): Boolean {
        if (tx.transactionType != TransactionType.EXPENSE) return false
        if (YearMonthKey.fromMillis(tx.occurredAtMillis) != targetMonth) return false
        if (!budgetAppliesToMonth(budget, targetMonth)) return false
        return budgetMatchesExpenseCategory(budget, tx.categoryId, tx.categoryName)
    }

    fun spentForBudgetInMonth(
        budget: MonthlyBudget,
        month: YearMonthKey,
        transactions: List<LedgerTransaction>,
        excludeTransactionId: String? = null
    ): Long {
        return transactions
            .asSequence()
            .filter { tx ->
                (excludeTransactionId.isNullOrBlank() || tx.id != excludeTransactionId) &&
                    budgetMatchesTransaction(budget, tx, month)
            }
            .sumOf { it.amountPaise }
    }

    /**
     * Evaluates all budgets applicable to [month] and returns those at 80% or higher usage,
     * ordered by severity (Exceeded/Limit Reached first, then highest % used).
     */
    fun evaluateMonthlyBudgetAlerts(
        month: YearMonthKey,
        budgets: List<MonthlyBudget>,
        transactions: List<LedgerTransaction>
    ): List<BudgetAlertSummary> {
        if (budgets.isEmpty()) return emptyList()
        return budgets
            .asSequence()
            .filter { it.limitPaise > 0L && budgetAppliesToMonth(it, month) }
            .mapNotNull { budget ->
                val spent = spentForBudgetInMonth(budget, month, transactions)
                val level = classifyAlertLevel(spent, budget.limitPaise)
                if (level == BudgetAlertLevel.NORMAL) {
                    null
                } else {
                    val pct = ((spent * 100L) / budget.limitPaise.coerceAtLeast(1L)).toInt()
                    BudgetAlertSummary(
                        budget = budget,
                        month = month,
                        spentPaise = spent,
                        remainingPaise = budget.limitPaise - spent,
                        percentUsed = pct,
                        level = level
                    )
                }
            }
            .sortedWith(
                compareByDescending<BudgetAlertSummary> { it.level.ordinal }
                    .thenByDescending { it.percentUsed }
                    .thenBy { if (it.budget.isOverall) 1 else 0 }
            )
            .toList()
    }

    /**
     * Evaluates the highest matching budget alert for a specific expense category in [month]
     * (used to show 80%+ warning badges in Stats & Reports).
     */
    fun highestCategoryAlertInMonth(
        categoryId: String,
        categoryName: String,
        month: YearMonthKey,
        budgets: List<MonthlyBudget>,
        transactions: List<LedgerTransaction>
    ): BudgetAlertSummary? {
        if (budgets.isEmpty()) return null
        return budgets
            .asSequence()
            .filter { b ->
                b.limitPaise > 0L &&
                    !b.isOverall &&
                    budgetAppliesToMonth(b, month) &&
                    budgetMatchesExpenseCategory(b, categoryId, categoryName)
            }
            .mapNotNull { b ->
                val spent = spentForBudgetInMonth(b, month, transactions)
                val level = classifyAlertLevel(spent, b.limitPaise)
                if (level == BudgetAlertLevel.NORMAL) {
                    null
                } else {
                    val pct = ((spent * 100L) / b.limitPaise.coerceAtLeast(1L)).toInt()
                    BudgetAlertSummary(
                        budget = b,
                        month = month,
                        spentPaise = spent,
                        remainingPaise = b.limitPaise - spent,
                        percentUsed = pct,
                        level = level
                    )
                }
            }
            .maxByOrNull { it.percentUsed }
    }

    /**
     * Finds budgets applicable to [expense] whose alert tier increased into >= 80% or >= 100%
     * compared to [previousTransactions].
     */
    fun findNewlyCrossedAlertsForExpense(
        expense: LedgerTransaction,
        budgets: List<MonthlyBudget>,
        previousTransactions: List<LedgerTransaction>,
        updatedTransactions: List<LedgerTransaction>
    ): List<BudgetAlertSummary> {
        if (expense.transactionType != TransactionType.EXPENSE || budgets.isEmpty()) return emptyList()
        val month = YearMonthKey.fromMillis(expense.occurredAtMillis)
        return budgets
            .asSequence()
            .filter { b ->
                b.limitPaise > 0L &&
                    budgetAppliesToMonth(b, month) &&
                    budgetMatchesExpenseCategory(b, expense.categoryId, expense.categoryName)
            }
            .sortedBy { b ->
                when {
                    b.isSubcategoryBudget -> 0
                    !b.isOverall -> 1
                    else -> 2
                }
            }
            .mapNotNull { budget ->
                val prevSpent = spentForBudgetInMonth(budget, month, previousTransactions)
                val nextSpent = spentForBudgetInMonth(budget, month, updatedTransactions)
                val prevLevel = classifyAlertLevel(prevSpent, budget.limitPaise)
                val nextLevel = classifyAlertLevel(nextSpent, budget.limitPaise)
                if (nextLevel != BudgetAlertLevel.NORMAL && nextLevel.ordinal > prevLevel.ordinal) {
                    val pct = ((nextSpent * 100L) / budget.limitPaise.coerceAtLeast(1L)).toInt()
                    BudgetAlertSummary(
                        budget = budget,
                        month = month,
                        spentPaise = nextSpent,
                        remainingPaise = budget.limitPaise - nextSpent,
                        percentUsed = pct,
                        level = nextLevel
                    )
                } else {
                    null
                }
            }
            .toList()
    }

    /**
     * Checks all applicable monthly budgets (Subcategory -> Category -> Overall).
     * Returns the most specific [BudgetViolation] if adding/updating [draft] would exceed a limit,
     * or null if the entry is within all budgets.
     */
    fun findBudgetViolation(
        draft: LedgerTransaction,
        original: LedgerTransaction?,
        budgets: List<MonthlyBudget>,
        transactions: List<LedgerTransaction>
    ): BudgetViolation? {
        if (draft.transactionType != TransactionType.EXPENSE) return null
        if (draft.amountPaise <= 0L || budgets.isEmpty()) return null

        val targetMonth = YearMonthKey.fromMillis(draft.occurredAtMillis)
        val excludeId = original?.id?.takeIf { it.isNotBlank() }

        val matchingBudgets = budgets
            .filter { b ->
                b.limitPaise > 0L &&
                    budgetAppliesToMonth(b, targetMonth) &&
                    budgetMatchesExpenseCategory(b, draft.categoryId, draft.categoryName)
            }
            .sortedBy { b ->
                when {
                    b.isSubcategoryBudget -> 0
                    !b.isOverall -> 1
                    else -> 2
                }
            }

        for (budget in matchingBudgets) {
            val alreadySpent = spentForBudgetInMonth(
                budget = budget,
                month = targetMonth,
                transactions = transactions,
                excludeTransactionId = excludeId
            )
            val projected = alreadySpent + draft.amountPaise
            if (projected > budget.limitPaise) {
                return BudgetViolation(
                    budget = budget,
                    alreadySpentPaise = alreadySpent,
                    remainingPaise = (budget.limitPaise - alreadySpent).coerceAtLeast(0L),
                    attemptedPaise = draft.amountPaise,
                    exceededByPaise = projected - budget.limitPaise
                )
            }
        }
        return null
    }

    /**
     * Computes live budget remaining status for the currently selected category/subcategory
     * inside TransactionEntrySheet.
     */
    fun evaluateBudgetsForSelection(
        categoryId: String,
        categoryName: String,
        occurredAtMillis: Long,
        enteredAmountPaise: Long,
        original: LedgerTransaction?,
        budgets: List<MonthlyBudget>,
        transactions: List<LedgerTransaction>
    ): List<BudgetStatusInfo> {
        if (budgets.isEmpty()) return emptyList()
        val targetMonth = YearMonthKey.fromMillis(occurredAtMillis)
        val excludeId = original?.id?.takeIf { it.isNotBlank() }

        return budgets
            .filter { b ->
                b.limitPaise > 0L &&
                    budgetAppliesToMonth(b, targetMonth) &&
                    budgetMatchesExpenseCategory(b, categoryId, categoryName)
            }
            .sortedBy { b ->
                when {
                    b.isSubcategoryBudget -> 0
                    !b.isOverall -> 1
                    else -> 2
                }
            }
            .map { b ->
                val alreadySpent = spentForBudgetInMonth(
                    budget = b,
                    month = targetMonth,
                    transactions = transactions,
                    excludeTransactionId = excludeId
                )
                val projected = alreadySpent + enteredAmountPaise.coerceAtLeast(0L)
                val limit = b.limitPaise.coerceAtLeast(1L)
                val projectedPct = ((projected * 100L) / limit).toInt()
                val exceeded = enteredAmountPaise > 0L && projected > b.limitPaise
                val warning80 = !exceeded && projected * 100L >= limit * WARNING_THRESHOLD_PERCENT
                BudgetStatusInfo(
                    budget = b,
                    alreadySpentPaise = alreadySpent,
                    remainingPaise = (b.limitPaise - alreadySpent).coerceAtLeast(0L),
                    projectedSpentPaise = projected,
                    projectedPercentUsed = projectedPct,
                    isWarning80Plus = warning80,
                    isExceeded = exceeded
                )
            }
    }
}
