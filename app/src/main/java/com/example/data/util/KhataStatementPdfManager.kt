package com.example.data.util

import android.content.Context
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
import com.example.data.model.KhataEntry
import com.example.data.model.KhataEntryType
import com.example.data.model.KhataParty
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.abs

data class KhataStatementRow(
    val entry: KhataEntry,
    val dateLabel: String,
    val details: String,
    val gavePaise: Long,
    val gotPaise: Long,
    val runningNetPaise: Long
)

data class KhataStatementReportData(
    val party: KhataParty,
    val entries: List<KhataEntry>
)

object KhataStatementPdfManager {

    private const val PAGE_WIDTH = 595
    private const val PAGE_HEIGHT = 842
    private const val MARGIN_X = 32f
    private const val CONTENT_WIDTH = PAGE_WIDTH - MARGIN_X * 2

    fun suggestedPartyFileName(party: KhataParty): String {
        val clean = party.name.replace(Regex("[^A-Za-z0-9_-]"), "_").ifBlank { "Party" }.take(28)
        val stamp = SimpleDateFormat("yyyyMMdd", Locale.US).format(Date())
        return "RupeeLedger_Khata_${clean}_$stamp.pdf"
    }

    fun buildRowsWithRunningBalance(entries: List<KhataEntry>): List<KhataStatementRow> {
        val chronological = entries.sortedBy { it.occurredAtMillis }
        var running = 0L
        return chronological.map { e ->
            val gave = if (e.khataEntryType == KhataEntryType.YOU_GAVE) e.amountPaise else 0L
            val got = if (e.khataEntryType == KhataEntryType.YOU_GOT) e.amountPaise else 0L
            running += (gave - got)
            val details = buildString {
                if (e.note.isNotBlank()) append(e.note.trim())
                if (e.billNumber.isNotBlank()) {
                    if (isNotEmpty()) append(" • ")
                    append("Bill #${e.billNumber.trim()}")
                }
                if (e.paymentMode.isNotBlank()) {
                    if (isNotEmpty()) append(" • ")
                    append(e.paymentMode.trim())
                }
                if (isEmpty()) append(e.khataEntryType.label)
            }
            KhataStatementRow(
                entry = e,
                dateLabel = LedgerDateUtils.formatDateOnly(e.occurredAtMillis),
                details = details,
                gavePaise = gave,
                gotPaise = got,
                runningNetPaise = running
            )
        }
    }

    suspend fun writePartyStatementPdfToUri(
        context: Context,
        uri: Uri,
        reportData: KhataStatementReportData
    ): Result<Int> = withContext(Dispatchers.IO) {
        runCatching {
            val bytes = generatePartyPdfBytes(reportData)
            context.contentResolver.openOutputStream(uri)?.use { out ->
                out.write(bytes)
                out.flush()
            } ?: error("Unable to open output stream")
            reportData.entries.size
        }
    }

    fun printPartyStatement(
        context: Context,
        reportData: KhataStatementReportData
    ): Result<Unit> = runCatching {
        val printManager = context.getSystemService(Context.PRINT_SERVICE) as? PrintManager
            ?: error("Android Print service unavailable")
        val jobName = "RupeeLedger Khata - ${reportData.party.name}"
        val adapter = object : PrintDocumentAdapter() {
            override fun onLayout(
                oldAttributes: PrintAttributes?,
                newAttributes: PrintAttributes?,
                cancellationSignal: CancellationSignal?,
                callback: LayoutResultCallback?,
                extras: Bundle?
            ) {
                if (cancellationSignal?.isCanceled == true) {
                    callback?.onLayoutCancelled()
                    return
                }
                val info = PrintDocumentInfo.Builder(suggestedPartyFileName(reportData.party))
                    .setContentType(PrintDocumentInfo.CONTENT_TYPE_DOCUMENT)
                    .build()
                callback?.onLayoutFinished(info, true)
            }

            override fun onWrite(
                pages: Array<out PageRange>?,
                destination: ParcelFileDescriptor?,
                cancellationSignal: CancellationSignal?,
                callback: WriteResultCallback?
            ) {
                if (cancellationSignal?.isCanceled == true) {
                    callback?.onWriteCancelled()
                    return
                }
                runCatching {
                    val bytes = generatePartyPdfBytes(reportData)
                    FileOutputStream(destination?.fileDescriptor).use { out ->
                        out.write(bytes)
                        out.flush()
                    }
                    callback?.onWriteFinished(arrayOf(PageRange.ALL_PAGES))
                }.onFailure { err ->
                    callback?.onWriteFailed(err.message ?: "Failed to render Khata PDF")
                }
            }
        }
        printManager.print(jobName, adapter, null)
    }

    private fun generatePartyPdfBytes(reportData: KhataStatementReportData): ByteArray {
        val doc = PdfDocument()
        val rowsDesc = buildRowsWithRunningBalance(reportData.entries).asReversed()
        val totalGave = rowsDesc.sumOf { it.gavePaise }
        val totalGot = rowsDesc.sumOf { it.gotPaise }
        val netBalance = totalGave - totalGot

        val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#0F172A")
            textSize = 16f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val subtitlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#475569")
            textSize = 10f
        }
        val labelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#64748B")
            textSize = 8.5f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val valuePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#0F172A")
            textSize = 10f
        }
        val gavePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#DC2626")
            textSize = 9.5f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            textAlign = Paint.Align.RIGHT
        }
        val gotPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#16A34A")
            textSize = 9.5f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            textAlign = Paint.Align.RIGHT
        }
        val balPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#0F172A")
            textSize = 9.5f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            textAlign = Paint.Align.RIGHT
        }
        val boxBgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#F8FAFC")
        }
        val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#CBD5E1")
            style = Paint.Style.STROKE
            strokeWidth = 0.8f
        }
        val headerBgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#0F766E")
        }
        val headerTextPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textSize = 9f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }

        var pageNum = 1
        var rowIndex = 0
        val rowHeight = 26f

        do {
            val pageInfo = PdfDocument.PageInfo.Builder(PAGE_WIDTH, PAGE_HEIGHT, pageNum).create()
            val page = doc.startPage(pageInfo)
            val canvas = page.canvas
            var y = 38f

            if (pageNum == 1) {
                canvas.drawText("RupeeLedger • Khata Statement", MARGIN_X, y, titlePaint)
                y += 16f
                val partyLine = buildString {
                    append("${reportData.party.name} (${reportData.party.partyKind.label})")
                    if (reportData.party.phone.isNotBlank()) append(" • ${reportData.party.phone}")
                }
                canvas.drawText(partyLine, MARGIN_X, y, subtitlePaint)
                y += 14f
                canvas.drawText(
                    "Generated: ${LedgerDateUtils.formatDateTime(System.currentTimeMillis())}",
                    MARGIN_X,
                    y,
                    subtitlePaint
                )
                y += 14f

                val boxRect = RectF(MARGIN_X, y, PAGE_WIDTH - MARGIN_X, y + 54f)
                canvas.drawRoundRect(boxRect, 8f, 8f, boxBgPaint)
                canvas.drawRoundRect(boxRect, 8f, 8f, borderPaint)

                val colW = CONTENT_WIDTH / 3f
                canvas.drawText("TOTAL YOU GAVE", MARGIN_X + 12f, y + 18f, labelPaint)
                canvas.drawText(
                    CurrencyFormatter.formatInr(totalGave),
                    MARGIN_X + 12f,
                    y + 38f,
                    Paint(gavePaint).apply { textAlign = Paint.Align.LEFT; textSize = 12f }
                )

                canvas.drawText("TOTAL YOU GOT", MARGIN_X + colW + 12f, y + 18f, labelPaint)
                canvas.drawText(
                    CurrencyFormatter.formatInr(totalGot),
                    MARGIN_X + colW + 12f,
                    y + 38f,
                    Paint(gotPaint).apply { textAlign = Paint.Align.LEFT; textSize = 12f }
                )

                val netLabel = when {
                    netBalance > 0L -> "NET (YOU WILL GET)"
                    netBalance < 0L -> "NET (YOU WILL GIVE)"
                    else -> "NET (SETTLED)"
                }
                val netColor = when {
                    netBalance > 0L -> Color.parseColor("#16A34A")
                    netBalance < 0L -> Color.parseColor("#DC2626")
                    else -> Color.parseColor("#0F172A")
                }
                canvas.drawText(netLabel, MARGIN_X + colW * 2f + 12f, y + 18f, labelPaint)
                canvas.drawText(
                    CurrencyFormatter.formatInr(abs(netBalance)),
                    MARGIN_X + colW * 2f + 12f,
                    y + 38f,
                    Paint(valuePaint).apply {
                        color = netColor
                        textSize = 12f
                        typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
                    }
                )
                y += 70f
            } else {
                canvas.drawText("Khata Statement • ${reportData.party.name} (Page $pageNum)", MARGIN_X, y, subtitlePaint)
                y += 18f
            }

            // Table Header
            canvas.drawRect(MARGIN_X, y, PAGE_WIDTH - MARGIN_X, y + 22f, headerBgPaint)
            canvas.drawText("Date", MARGIN_X + 8f, y + 14f, headerTextPaint)
            canvas.drawText("Details", MARGIN_X + 90f, y + 14f, headerTextPaint)
            canvas.drawText(
                "You Gave",
                PAGE_WIDTH - MARGIN_X - 155f,
                y + 14f,
                Paint(headerTextPaint).apply { textAlign = Paint.Align.RIGHT }
            )
            canvas.drawText(
                "You Got",
                PAGE_WIDTH - MARGIN_X - 80f,
                y + 14f,
                Paint(headerTextPaint).apply { textAlign = Paint.Align.RIGHT }
            )
            canvas.drawText(
                "Balance",
                PAGE_WIDTH - MARGIN_X - 8f,
                y + 14f,
                Paint(headerTextPaint).apply { textAlign = Paint.Align.RIGHT }
            )
            y += 24f

            if (rowsDesc.isEmpty()) {
                canvas.drawText("No Khata entries recorded yet.", MARGIN_X + 8f, y + 22f, subtitlePaint)
            } else {
                while (rowIndex < rowsDesc.size && y + rowHeight < PAGE_HEIGHT - 36f) {
                    val row = rowsDesc[rowIndex]
                    if (rowIndex % 2 == 1) {
                        canvas.drawRect(MARGIN_X, y, PAGE_WIDTH - MARGIN_X, y + rowHeight, boxBgPaint)
                    }
                    canvas.drawText(row.dateLabel, MARGIN_X + 8f, y + 16f, valuePaint)
                    val trimmedDetails = if (row.details.length > 26) row.details.take(24) + "…" else row.details
                    canvas.drawText(trimmedDetails, MARGIN_X + 90f, y + 16f, valuePaint)

                    if (row.gavePaise > 0L) {
                        canvas.drawText(CurrencyFormatter.formatInr(row.gavePaise), PAGE_WIDTH - MARGIN_X - 155f, y + 16f, gavePaint)
                    }
                    if (row.gotPaise > 0L) {
                        canvas.drawText(CurrencyFormatter.formatInr(row.gotPaise), PAGE_WIDTH - MARGIN_X - 80f, y + 16f, gotPaint)
                    }
                    val suffix = when {
                        row.runningNetPaise > 0L -> " Get"
                        row.runningNetPaise < 0L -> " Give"
                        else -> ""
                    }
                    canvas.drawText(
                        CurrencyFormatter.formatInr(abs(row.runningNetPaise)) + suffix,
                        PAGE_WIDTH - MARGIN_X - 8f,
                        y + 16f,
                        balPaint
                    )
                    canvas.drawLine(MARGIN_X, y + rowHeight, PAGE_WIDTH - MARGIN_X, y + rowHeight, borderPaint)
                    y += rowHeight
                    rowIndex++
                }
            }

            doc.finishPage(page)
            pageNum++
        } while (rowIndex < rowsDesc.size)

        val baos = ByteArrayOutputStream()
        doc.writeTo(baos)
        doc.close()
        return baos.toByteArray()
    }
}
