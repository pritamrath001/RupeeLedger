package com.example.data.util

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import java.text.DecimalFormat
import java.text.DecimalFormatSymbols
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToLong

object CurrencyFormatter {

    /**
     * Compose-observable active main currency (defaults to India • INR ₹).
     * Updating this automatically recomposes every formatted currency value across the entire app!
     */
    var activeCurrency: WorldCurrencyOption by mutableStateOf(WorldCurrencyCatalog.DEFAULT_INR)
        private set

    var activeSubCurrency: WorldCurrencyOption? by mutableStateOf(null)
        private set

    val symbol: String
        get() = activeCurrency.symbol

    val code: String
        get() = activeCurrency.currencyCode

    fun applyCurrencySettings(mainCurrencyPref: String?, subCurrencyPref: String? = null) {
        val resolvedMain = WorldCurrencyCatalog.resolve(mainCurrencyPref)
        if (activeCurrency != resolvedMain) {
            activeCurrency = resolvedMain
        }
        val resolvedSub = WorldCurrencyCatalog.resolveNullable(subCurrencyPref)
        if (activeSubCurrency != resolvedSub) {
            activeSubCurrency = resolvedSub
        }
    }

    /**
     * Formats stored minor units (paise/cents) using the user's selected Main Currency.
     * Defaults to authentic Indian Rupee notation (₹1,25,000.00 or ₹450) when INR is selected,
     * and switches live to any world currency symbol + grouping (e.g. $125,000.00, €450, ¥12,000, د.إ 500).
     */
    fun formatInr(
        paise: Long,
        showDecimalsIfWhole: Boolean = false,
        showSign: Boolean = false
    ): String = formatAmount(
        paise = paise,
        currency = activeCurrency,
        showDecimalsIfWhole = showDecimalsIfWhole,
        showSign = showSign
    )

    fun formatAmount(
        paise: Long,
        currency: WorldCurrencyOption,
        showDecimalsIfWhole: Boolean = false,
        showSign: Boolean = false
    ): String {
        val isNegative = paise < 0
        val absPaise = abs(paise)
        val wholeUnits = absPaise / 100
        val remUnits = (absPaise % 100).toInt()

        val formattedInt = if (currency.useIndianGrouping) {
            formatIndianInteger(wholeUnits)
        } else {
            formatInternationalInteger(wholeUnits)
        }

        val decimalPart = when {
            currency.zeroDecimal -> ""
            remUnits > 0 -> ".${remUnits.toString().padStart(2, '0')}"
            showDecimalsIfWhole -> ".00"
            else -> ""
        }

        val sym = currency.symbol
        val needsSpace = sym.length > 2 && sym.last().isLetter()
        val symWithSpace = if (needsSpace) "$sym " else sym

        val prefix = when {
            isNegative -> "-$symWithSpace"
            showSign && paise > 0 -> "+$symWithSpace"
            else -> symWithSpace
        }
        return "$prefix$formattedInt$decimalPart"
    }

    /**
     * Compact notation for dense calendar cells:
     * Uses Indian L/Cr suffixes for South Asian currencies, and k/M/B for international currencies.
     */
    fun formatCompactInr(paise: Long): String {
        val units = abs(paise) / 100.0
        val symbols = DecimalFormatSymbols(Locale.US)
        val oneDec = DecimalFormat("0.#", symbols)
        return if (activeCurrency.useIndianGrouping) {
            when {
                units >= 10_000_000.0 -> "${oneDec.format(units / 10_000_000.0)}Cr"
                units >= 100_000.0 -> "${oneDec.format(units / 100_000.0)}L"
                units >= 1_000.0 -> "${oneDec.format(units / 1_000.0)}k"
                else -> oneDec.format(units)
            }
        } else {
            when {
                units >= 1_000_000_000.0 -> "${oneDec.format(units / 1_000_000_000.0)}B"
                units >= 1_000_000.0 -> "${oneDec.format(units / 1_000_000.0)}M"
                units >= 1_000.0 -> "${oneDec.format(units / 1_000.0)}k"
                else -> oneDec.format(units)
            }
        }
    }

    fun rupeesToPaise(rupees: Double): Long = (rupees * 100.0).roundToLong()

    fun paiseToInputString(paise: Long): String {
        val absPaise = abs(paise)
        val rupees = absPaise / 100
        val rem = absPaise % 100
        return if (rem == 0L || activeCurrency.zeroDecimal) rupees.toString() else "$rupees.${rem.toString().padStart(2, '0')}"
    }

    private fun formatIndianInteger(value: Long): String {
        val str = value.toString()
        if (str.length <= 3) return str
        val lastThree = str.takeLast(3)
        val remaining = str.dropLast(3)
        val grouped = StringBuilder()
        var idx = remaining.length
        while (idx > 0) {
            val start = (idx - 2).coerceAtLeast(0)
            if (grouped.isNotEmpty()) grouped.insert(0, ',')
            grouped.insert(0, remaining.substring(start, idx))
            idx = start
        }
        return "$grouped,$lastThree"
    }

    private fun formatInternationalInteger(value: Long): String {
        val str = value.toString()
        if (str.length <= 3) return str
        val grouped = StringBuilder()
        var idx = str.length
        while (idx > 0) {
            val start = (idx - 3).coerceAtLeast(0)
            if (grouped.isNotEmpty()) grouped.insert(0, ',')
            grouped.insert(0, str.substring(start, idx))
            idx = start
        }
        return grouped.toString()
    }
}

/**
 * Safe recursive-descent expression evaluator for the custom calculator keypad (+, -, *, /).
 */
object CalculatorEvaluator {

    fun evaluate(rawExpression: String): Double? {
        val cleaned = rawExpression
            .replace("×", "*")
            .replace("÷", "/")
            .replace(" ", "")
            .trimEnd('+', '-', '*', '/', '.')
        if (cleaned.isEmpty()) return 0.0
        return try {
            val parser = Parser(cleaned)
            val result = parser.parseExpression()
            if (result.isNaN() || result.isInfinite()) null else result
        } catch (_: Exception) {
            null
        }
    }

    fun evaluateToPaise(rawExpression: String): Long? {
        val value = evaluate(rawExpression) ?: return null
        if (value <= 0.0 || value > 9_999_999_999.0) return null
        return CurrencyFormatter.rupeesToPaise(value)
    }

    fun formatResult(value: Double): String {
        val roundedPaise = (value * 100.0).roundToLong()
        val sign = if (roundedPaise < 0) "-" else ""
        return sign + CurrencyFormatter.paiseToInputString(roundedPaise)
    }

    private class Parser(private val input: String) {
        private var pos = 0

        fun parseExpression(): Double {
            var x = parseTerm()
            while (pos < input.length) {
                when (input[pos]) {
                    '+' -> { pos++; x += parseTerm() }
                    '-' -> { pos++; x -= parseTerm() }
                    else -> break
                }
            }
            return x
        }

        private fun parseTerm(): Double {
            var x = parseFactor()
            while (pos < input.length) {
                when (input[pos]) {
                    '*' -> { pos++; x *= parseFactor() }
                    '/' -> {
                        pos++
                        val divisor = parseFactor()
                        if (divisor == 0.0) throw ArithmeticException("Division by zero")
                        x /= divisor
                    }
                    else -> break
                }
            }
            return x
        }

        private fun parseFactor(): Double {
            if (pos < input.length && input[pos] == '+') { pos++; return parseFactor() }
            if (pos < input.length && input[pos] == '-') { pos++; return -parseFactor() }
            val start = pos
            while (pos < input.length && (input[pos].isDigit() || input[pos] == '.')) {
                pos++
            }
            if (start == pos) throw IllegalArgumentException("Expected number")
            return input.substring(start, pos).toDouble()
        }
    }
}
