package com.example.data.util

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.net.Uri
import android.os.Bundle
import android.os.CancellationSignal
import android.os.ParcelFileDescriptor
import android.print.PageRange
import android.print.PrintAttributes
import android.print.PrintDocumentAdapter
import android.print.PrintDocumentInfo
import android.print.PrintManager
import com.example.data.model.Account
import com.example.data.model.Category
import com.example.data.model.LedgerTransaction
import com.example.data.model.TransactionType
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class AccountStatementReportData(
    val account: Account,
    val fromDateMillis: Long,
    val toDateMillis: Long,
    val allAccountTransactions: List<LedgerTransaction>,
    val accountMap: Map<String, Account>,
    val categoryMap: Map<String, Category>
)

data class ComputedStatementRow(
    val tx: LedgerTransaction,
    val dateLabel: String,
    val timeLabel: String,
    val particulars: String,
    val subParticulars: String,
    val depositPaise: Long,
    val withdrawalPaise: Long,
    val runningBalancePaise: Long
)

data class ComputedAccountStatement(
    val openingBalancePaise: Long,
    val totalDepositPaise: Long,
    val totalWithdrawalPaise: Long,
    val netChangePaise: Long,
    val closingBalancePaise: Long,
    val rows: List<ComputedStatementRow>
)

object AccountStatementPdfManager {

    private const val PAGE_WIDTH = 595 // A4 width in PostScript points
    private const val PAGE_HEIGHT = 842 // A4 height in PostScript points
    private const val MARGIN_X = 32f
    private const val CONTENT_WIDTH = PAGE_WIDTH - MARGIN_X * 2

    private fun signedEffect(tx: LedgerTransaction, accountId: String): Long = when (tx.transactionType) {
        TransactionType.INCOME -> if (tx.accountId == accountId) tx.amountPaise else 0L
        TransactionType.EXPENSE -> if (tx.accountId == accountId) -tx.amountPaise else 0L
        TransactionType.TRANSFER -> when {
            tx.accountId == accountId -> -tx.amountPaise
            tx.toAccountId == accountId -> tx.amountPaise
            else -> 0L
        }
    }

    fun computeStatement(data: AccountStatementReportData): ComputedAccountStatement {
        val accountId = data.account.id
        val futureNetEffect = data.allAccountTransactions
            .filter { it.occurredAtMillis > data.toDateMillis }
            .sumOf { signedEffect(it, accountId) }
        val closingBalance = data.account.balancePaise - futureNetEffect

        val periodTxs = data.allAccountTransactions
            .filter { it.occurredAtMillis in data.fromDateMillis..data.toDateMillis }
            .sortedBy { it.occurredAtMillis }

        var totalDeposit = 0L
        var totalWithdrawal = 0L
        periodTxs.forEach { tx ->
            val eff = signedEffect(tx, accountId)
            if (eff > 0L) totalDeposit += eff else if (eff < 0L) totalWithdrawal += -eff
        }

        val netChange = totalDeposit - totalWithdrawal
        val openingBalance = closingBalance - netChange

        val dateFmt = SimpleDateFormat("dd MMM yy", Locale.ENGLISH)
        val timeFmt = SimpleDateFormat("hh:mm a", Locale.ENGLISH)

        var running = openingBalance
        val rows = periodTxs.map { tx ->
            val eff = signedEffect(tx, accountId)
            running += eff
            val dep = if (eff > 0L) eff else 0L
            val wdr = if (eff < 0L) -eff else 0L

            val title = when (tx.transactionType) {
                TransactionType.TRANSFER -> {
                    val fromName = data.accountMap[tx.accountId]?.name ?: "Account"
                    val toName = tx.toAccountId?.let { data.accountMap[it]?.name } ?: "Account"
                    if (eff >= 0L) "Transfer In ($fromName)" else "Transfer Out ($toName)"
                }
                else -> tx.categoryName.ifBlank {
                    data.categoryMap[tx.categoryId]?.name ?: tx.transactionType.label
                }
            }
            val sub = tx.note.trim()

            ComputedStatementRow(
                tx = tx,
                dateLabel = dateFmt.format(Date(tx.occurredAtMillis)),
                timeLabel = timeFmt.format(Date(tx.occurredAtMillis)),
                particulars = title,
                subParticulars = sub,
                depositPaise = dep,
                withdrawalPaise = wdr,
                runningBalancePaise = running
            )
        }

        return ComputedAccountStatement(
            openingBalancePaise = openingBalance,
            totalDepositPaise = totalDeposit,
            totalWithdrawalPaise = totalWithdrawal,
            netChangePaise = netChange,
            closingBalancePaise = closingBalance,
            rows = rows
        )
    }

    fun suggestedFileName(account: Account, fromDateMillis: Long, toDateMillis: Long): String {
        val safeName = account.name
            .replace(Regex("[^A-Za-z0-9]+"), "_")
            .trim('_')
            .ifBlank { "Account" }
            .take(24)
        val fmt = SimpleDateFormat("ddMMMyyyy", Locale.ENGLISH)
        val fromStr = fmt.format(Date(fromDateMillis))
        val toStr = fmt.format(Date(toDateMillis))
        return "Statement_${safeName}_${fromStr}_to_${toStr}.pdf"
    }

    fun formatDateRangeReadable(fromDateMillis: Long, toDateMillis: Long): String {
        val fmt = SimpleDateFormat("dd MMM yyyy", Locale.ENGLISH)
        return "${fmt.format(Date(fromDateMillis))}  to  ${fmt.format(Date(toDateMillis))}"
    }

    suspend fun writeStatementPdfToUri(
        context: Context,
        destinationUri: Uri,
        data: AccountStatementReportData
    ): Result<Int> = withContext(Dispatchers.IO) {
        runCatching {
            val computed = computeStatement(data)
            val bytes = renderPdfBytes(data, computed)
            context.contentResolver.openOutputStream(destinationUri)?.use { out ->
                out.write(bytes)
                out.flush()
            } ?: error("Unable to open destination file for PDF export")
            computed.rows.size
        }
    }

    fun printStatement(
        context: Context,
        data: AccountStatementReportData
    ): Result<Unit> = runCatching {
        val printManager = context.getSystemService(Context.PRINT_SERVICE) as? PrintManager
            ?: error("Print service is not available on this device")
        val computed = computeStatement(data)
        val pdfBytes = renderPdfBytes(data, computed)
        val jobName = suggestedFileName(data.account, data.fromDateMillis, data.toDateMillis)
            .removeSuffix(".pdf")

        val adapter = object : PrintDocumentAdapter() {
            override fun onLayout(
                oldAttributes: PrintAttributes?,
                newAttributes: PrintAttributes,
                cancellationSignal: CancellationSignal?,
                callback: LayoutResultCallback,
                extras: Bundle?
            ) {
                if (cancellationSignal?.isCanceled == true) {
                    callback.onLayoutCancelled()
                    return
                }
                val info = PrintDocumentInfo.Builder("$jobName.pdf")
                    .setContentType(PrintDocumentInfo.CONTENT_TYPE_DOCUMENT)
                    .setPageCount(PrintDocumentInfo.PAGE_COUNT_UNKNOWN)
                    .build()
                callback.onLayoutFinished(info, true)
            }

            override fun onWrite(
                pages: Array<out PageRange>?,
                destination: ParcelFileDescriptor,
                cancellationSignal: CancellationSignal?,
                callback: WriteResultCallback
            ) {
                if (cancellationSignal?.isCanceled == true) {
                    callback.onWriteCancelled()
                    return
                }
                try {
                    FileOutputStream(destination.fileDescriptor).use { out ->
                        out.write(pdfBytes)
                        out.flush()
                    }
                    callback.onWriteFinished(arrayOf(PageRange.ALL_PAGES))
                } catch (e: Exception) {
                    callback.onWriteFailed(e.message ?: "Failed to write PDF for printing")
                }
            }
        }

        val attributes = PrintAttributes.Builder()
            .setMediaSize(PrintAttributes.MediaSize.ISO_A4)
            .setMinMargins(PrintAttributes.Margins.NO_MARGINS)
            .build()

        printManager.print(jobName, adapter, attributes)
    }

    private fun renderPdfBytes(
        data: AccountStatementReportData,
        computed: ComputedAccountStatement
    ): ByteArray {
        val document = PdfDocument()
        try {
            val rows = computed.rows
            // Calculate page slicing: page 1 has header + summary (~255pt), continuation pages have compact header (~95pt)
            val rowHeight = 28f
            val footerReserve = 42f
            val firstPageTableTop = 258f
            val contPageTableTop = 104f
            val tableHeaderHeight = 24f

            val firstPageCapacity = ((PAGE_HEIGHT - footerReserve - firstPageTableTop - tableHeaderHeight) / rowHeight)
                .toInt().coerceAtLeast(1)
            val contPageCapacity = ((PAGE_HEIGHT - footerReserve - contPageTableTop - tableHeaderHeight) / rowHeight)
                .toInt().coerceAtLeast(1)

            val pagesSlices = mutableListOf<List<ComputedStatementRow>>()
            if (rows.isEmpty()) {
                pagesSlices.add(emptyList())
            } else {
                var cursor = 0
                val firstEnd = (cursor + firstPageCapacity).coerceAtMost(rows.size)
                pagesSlices.add(rows.subList(cursor, firstEnd))
                cursor = firstEnd
                while (cursor < rows.size) {
                    val end = (cursor + contPageCapacity).coerceAtMost(rows.size)
                    pagesSlices.add(rows.subList(cursor, end))
                    cursor = end
                }
            }

            val totalPages = pagesSlices.size
            val generatedStamp = SimpleDateFormat("dd MMM yyyy, hh:mm a", Locale.ENGLISH).format(Date())
            val periodLabel = formatDateRangeReadable(data.fromDateMillis, data.toDateMillis)

            pagesSlices.forEachIndexed { pageIndex, slice ->
                val pageNumber = pageIndex + 1
                val pageInfo = PdfDocument.PageInfo.Builder(PAGE_WIDTH, PAGE_HEIGHT, pageNumber).create()
                val page = document.startPage(pageInfo)
                val canvas = page.canvas

                if (pageNumber == 1) {
                    drawFirstPageHeaderAndSummary(
                        canvas = canvas,
                        account = data.account,
                        periodLabel = periodLabel,
                        generatedStamp = generatedStamp,
                        computed = computed
                    )
                    drawTableSection(
                        canvas = canvas,
                        topY = firstPageTableTop,
                        tableHeaderHeight = tableHeaderHeight,
                        rowHeight = rowHeight,
                        rows = slice,
                        isEmptyOverall = rows.isEmpty()
                    )
                } else {
                    drawContinuationHeader(
                        canvas = canvas,
                        account = data.account,
                        periodLabel = periodLabel
                    )
                    drawTableSection(
                        canvas = canvas,
                        topY = contPageTableTop,
                        tableHeaderHeight = tableHeaderHeight,
                        rowHeight = rowHeight,
                        rows = slice,
                        isEmptyOverall = false
                    )
                }

                drawPageFooter(canvas, pageNumber, totalPages)
                document.finishPage(page)
            }

            val out = ByteArrayOutputStream()
            document.writeTo(out)
            return out.toByteArray()
        } finally {
            document.close()
        }
    }

    private fun drawFirstPageHeaderAndSummary(
        canvas: Canvas,
        account: Account,
        periodLabel: String,
        generatedStamp: String,
        computed: ComputedAccountStatement
    ) {
        // Navy Top Banner
        val bannerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#0F172A") }
        canvas.drawRect(0f, 0f, PAGE_WIDTH.toFloat(), 84f, bannerPaint)

        val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textSize = 19f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        }
        val subtitlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#CBD5E1")
            textSize = 10f
        }
        val brandPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#38BDF8")
            textSize = 11f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            textAlign = Paint.Align.RIGHT
        }
        val brandSubPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#94A3B8")
            textSize = 9f
            textAlign = Paint.Align.RIGHT
        }

        canvas.drawText("RupeeLedger — Account Statement", MARGIN_X, 38f, titlePaint)
        canvas.drawText("Generated on $generatedStamp", MARGIN_X, 58f, subtitlePaint)

        canvas.drawText("Bitgurukul", PAGE_WIDTH - MARGIN_X, 36f, brandPaint)
        canvas.drawText("www.bitgurukul.in", PAGE_WIDTH - MARGIN_X, 52f, brandSubPaint)

        // Account Metadata Card
        val metaRect = RectF(MARGIN_X, 98f, PAGE_WIDTH - MARGIN_X, 162f)
        val cardFill = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#F8FAFC") }
        val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#CBD5E1")
            style = Paint.Style.STROKE
            strokeWidth = 1f
        }
        canvas.drawRoundRect(metaRect, 8f, 8f, cardFill)
        canvas.drawRoundRect(metaRect, 8f, 8f, borderPaint)

        val labelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#64748B")
            textSize = 9f
        }
        val valuePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#0F172A")
            textSize = 12f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        }

        canvas.drawText("ACCOUNT NAME", MARGIN_X + 12f, 116f, labelPaint)
        canvas.drawText(truncateText(account.name, valuePaint, 220f), MARGIN_X + 12f, 133f, valuePaint)
        canvas.drawText("Group: ${account.accountGroup.label}", MARGIN_X + 12f, 150f, labelPaint)

        val rightColX = MARGIN_X + CONTENT_WIDTH * 0.52f
        canvas.drawText("STATEMENT PERIOD", rightColX, 116f, labelPaint)
        canvas.drawText(periodLabel, rightColX, 133f, valuePaint)
        canvas.drawText("Entries in period: ${computed.rows.size}", rightColX, 150f, labelPaint)

        // 5-Box Financial Summary Strip
        val boxTop = 176f
        val boxBottom = 240f
        val gap = 6f
        val boxW = (CONTENT_WIDTH - gap * 4) / 5f
        val metrics = listOf(
            Triple("Opening Bal.", CurrencyFormatter.formatInr(computed.openingBalancePaise, showDecimalsIfWhole = true), "#334155"),
            Triple("Total Deposit", CurrencyFormatter.formatInr(computed.totalDepositPaise, showDecimalsIfWhole = true), "#1D4ED8"),
            Triple("Withdrawal", CurrencyFormatter.formatInr(computed.totalWithdrawalPaise, showDecimalsIfWhole = true), "#DC2626"),
            Triple("Net Flow", CurrencyFormatter.formatInr(computed.netChangePaise, showSign = computed.netChangePaise > 0, showDecimalsIfWhole = true), "#0F172A"),
            Triple("Closing Bal.", CurrencyFormatter.formatInr(computed.closingBalancePaise, showDecimalsIfWhole = true), if (computed.closingBalancePaise < 0L) "#DC2626" else "#059669")
        )

        metrics.forEachIndexed { idx, (label, amt, hexColor) ->
            val left = MARGIN_X + idx * (boxW + gap)
            val rect = RectF(left, boxTop, left + boxW, boxBottom)
            canvas.drawRoundRect(rect, 6f, 6f, cardFill)
            canvas.drawRoundRect(rect, 6f, 6f, borderPaint)

            val mLabel = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.parseColor("#64748B")
                textSize = 8.5f
                textAlign = Paint.Align.CENTER
            }
            val mValue = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.parseColor(hexColor)
                textSize = 10.5f
                typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
                textAlign = Paint.Align.CENTER
            }
            val cx = left + boxW / 2f
            canvas.drawText(label, cx, boxTop + 22f, mLabel)
            canvas.drawText(truncateText(amt, mValue, boxW - 8f), cx, boxTop + 44f, mValue)
        }
    }

    private fun drawContinuationHeader(
        canvas: Canvas,
        account: Account,
        periodLabel: String
    ) {
        val bannerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#0F172A") }
        canvas.drawRect(0f, 0f, PAGE_WIDTH.toFloat(), 58f, bannerPaint)

        val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textSize = 14f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        }
        val subPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#CBD5E1")
            textSize = 9.5f
        }
        canvas.drawText("RupeeLedger — ${account.name} Statement (Continued)", MARGIN_X, 28f, titlePaint)
        canvas.drawText("Period: $periodLabel", MARGIN_X, 45f, subPaint)
    }

    private fun drawTableSection(
        canvas: Canvas,
        topY: Float,
        tableHeaderHeight: Float,
        rowHeight: Float,
        rows: List<ComputedStatementRow>,
        isEmptyOverall: Boolean
    ) {
        // Column X positions across CONTENT_WIDTH (531pt)
        val colDateX = MARGIN_X + 6f
        val colPartX = MARGIN_X + 78f
        val colDepRightX = MARGIN_X + 356f
        val colWdrRightX = MARGIN_X + 442f
        val colBalRightX = PAGE_WIDTH - MARGIN_X - 6f

        // Table Header Bar
        val headerBg = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#1E293B") }
        canvas.drawRect(MARGIN_X, topY, PAGE_WIDTH - MARGIN_X, topY + tableHeaderHeight, headerBg)

        val hLeft = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textSize = 9f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        }
        val hRight = Paint(hLeft).apply { textAlign = Paint.Align.RIGHT }

        val hTextY = topY + 15.5f
        canvas.drawText("DATE", colDateX, hTextY, hLeft)
        canvas.drawText("PARTICULARS / NOTE", colPartX, hTextY, hLeft)
        canvas.drawText("DEPOSIT", colDepRightX, hTextY, hRight)
        canvas.drawText("WITHDRAWAL", colWdrRightX, hTextY, hRight)
        canvas.drawText("BALANCE", colBalRightX, hTextY, hRight)

        val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#E2E8F0")
            strokeWidth = 0.7f
        }

        if (isEmptyOverall) {
            val emptyPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.parseColor("#64748B")
                textSize = 11f
                textAlign = Paint.Align.CENTER
            }
            canvas.drawText(
                "No transactions recorded for this account during the selected date range.",
                PAGE_WIDTH / 2f,
                topY + tableHeaderHeight + 40f,
                emptyPaint
            )
            return
        }

        val zebraPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#F8FAFC") }
        val datePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#0F172A")
            textSize = 8.5f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        }
        val timePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#64748B")
            textSize = 7.5f
        }
        val partPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#0F172A")
            textSize = 9f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        }
        val subPartPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#475569")
            textSize = 8f
        }
        val depPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#1D4ED8")
            textSize = 8.8f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            textAlign = Paint.Align.RIGHT
        }
        val wdrPaint = Paint(depPaint).apply { color = Color.parseColor("#DC2626") }
        val balPaint = Paint(depPaint).apply { color = Color.parseColor("#0F172A") }
        val dashPaint = Paint(timePaint).apply { textAlign = Paint.Align.RIGHT }

        var y = topY + tableHeaderHeight
        rows.forEachIndexed { idx, row ->
            if (idx % 2 == 1) {
                canvas.drawRect(MARGIN_X, y, PAGE_WIDTH - MARGIN_X, y + rowHeight, zebraPaint)
            }

            canvas.drawText(row.dateLabel, colDateX, y + 12f, datePaint)
            canvas.drawText(row.timeLabel, colDateX, y + 22f, timePaint)

            val maxPartWidth = colDepRightX - colPartX - 78f
            if (row.subParticulars.isNotBlank()) {
                canvas.drawText(truncateText(row.particulars, partPaint, maxPartWidth), colPartX, y + 12f, partPaint)
                canvas.drawText(truncateText(row.subParticulars, subPartPaint, maxPartWidth), colPartX, y + 22.5f, subPartPaint)
            } else {
                canvas.drawText(truncateText(row.particulars, partPaint, maxPartWidth), colPartX, y + 17f, partPaint)
            }

            if (row.depositPaise > 0L) {
                canvas.drawText(CurrencyFormatter.formatInr(row.depositPaise, showDecimalsIfWhole = true), colDepRightX, y + 17f, depPaint)
            } else {
                canvas.drawText("-", colDepRightX, y + 17f, dashPaint)
            }

            if (row.withdrawalPaise > 0L) {
                canvas.drawText(CurrencyFormatter.formatInr(row.withdrawalPaise, showDecimalsIfWhole = true), colWdrRightX, y + 17f, wdrPaint)
            } else {
                canvas.drawText("-", colWdrRightX, y + 17f, dashPaint)
            }

            balPaint.color = if (row.runningBalancePaise < 0L) Color.parseColor("#DC2626") else Color.parseColor("#0F172A")
            canvas.drawText(CurrencyFormatter.formatInr(row.runningBalancePaise, showDecimalsIfWhole = true), colBalRightX, y + 17f, balPaint)

            y += rowHeight
            canvas.drawLine(MARGIN_X, y, PAGE_WIDTH - MARGIN_X, y, borderPaint)
        }
    }

    private fun drawPageFooter(canvas: Canvas, pageNumber: Int, totalPages: Int) {
        val linePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#CBD5E1")
            strokeWidth = 0.8f
        }
        val footerY = PAGE_HEIGHT - 28f
        canvas.drawLine(MARGIN_X, footerY - 10f, PAGE_WIDTH - MARGIN_X, footerY - 10f, linePaint)

        val leftPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#64748B")
            textSize = 8.5f
        }
        val rightPaint = Paint(leftPaint).apply { textAlign = Paint.Align.RIGHT }

        canvas.drawText("RupeeLedger • Bitgurukul (www.bitgurukul.in)", MARGIN_X, footerY + 4f, leftPaint)
        canvas.drawText("Page $pageNumber of $totalPages", PAGE_WIDTH - MARGIN_X, footerY + 4f, rightPaint)
    }

    private fun truncateText(text: String, paint: Paint, maxWidth: Float): String {
        if (paint.measureText(text) <= maxWidth) return text
        var end = text.length
        while (end > 1 && paint.measureText(text.substring(0, end) + "…") > maxWidth) {
            end--
        }
        return text.substring(0, end) + "…"
    }
}
