package com.example.biovault.data

import android.content.ContentValues
import android.content.Context
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import android.util.Log
import android.widget.Toast
import com.example.biovault.ui.components.openOrSharePdf
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.*

data class PdfColumn(
    val header: String,
    val weight: Float
)

object PdfExportHelper {
    private const val PAGE_WIDTH = 595
    private const val PAGE_HEIGHT = 842
    private const val MARGIN_H = 28f
    private const val CONTENT_WIDTH = PAGE_WIDTH - (MARGIN_H * 2)
    private const val HEADER_BAR_HEIGHT = 68f
    private const val FOOTER_Y = PAGE_HEIGHT - 24f
    private const val MAX_BODY_Y = PAGE_HEIGHT - 44f

    suspend fun exportTablePdfAndOpen(
        context: Context,
        filePrefix: String,
        reportTitle: String,
        hospitalName: String,
        engineerName: String,
        columns: List<PdfColumn>,
        rows: List<List<String>>,
        summaryChips: List<Pair<String, String>> = emptyList()
    ) {
        val resultFile = withContext(Dispatchers.IO) {
            generatePdf(
                context = context,
                filePrefix = filePrefix,
                reportTitle = reportTitle,
                hospitalName = hospitalName,
                engineerName = engineerName,
                columns = columns,
                rows = rows,
                summaryChips = summaryChips
            )
        }

        if (resultFile != null) {
            Toast.makeText(
                context,
                "PDF saved to Downloads/${resultFile.name}",
                Toast.LENGTH_LONG
            ).show()
            openOrSharePdf(context, resultFile.absolutePath, resultFile.name, shareMode = false)
        } else {
            Toast.makeText(context, "Unable to generate PDF export.", Toast.LENGTH_SHORT).show()
        }
    }

    private fun generatePdf(
        context: Context,
        filePrefix: String,
        reportTitle: String,
        hospitalName: String,
        engineerName: String,
        columns: List<PdfColumn>,
        rows: List<List<String>>,
        summaryChips: List<Pair<String, String>>
    ): File? {
        val document = PdfDocument()
        return try {
            val timestampTag = SimpleDateFormat("yyyyMMdd_HHmm", Locale.getDefault()).format(Date())
            val displayDate = SimpleDateFormat("dd-MM-yyyy HH:mm", Locale.getDefault()).format(Date())
            val safePrefix = filePrefix.replace(Regex("[^A-Za-z0-9_-]"), "_")
            val fileName = "${safePrefix}_$timestampTag.pdf"

            val totalWeight = columns.sumOf { it.weight.toDouble() }.toFloat().coerceAtLeast(1f)
            val colWidths = columns.map { (it.weight / totalWeight) * CONTENT_WIDTH }

            val cellTextPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.parseColor("#0F172A")
                textSize = 8.5f
            }

            // First pass: measure and paginate rows so we know totalPages accurately
            val rowLayouts = rows.map { row ->
                val layouts = columns.indices.map { idx ->
                    val text = row.getOrElse(idx) { "" }.ifBlank { "-" }
                    val innerW = (colWidths[idx] - 8f).toInt().coerceAtLeast(20)
                    StaticLayout.Builder.obtain(text, 0, text.length, cellTextPaint, innerW)
                        .setAlignment(Layout.Alignment.ALIGN_NORMAL)
                        .setLineSpacing(1.5f, 1.0f)
                        .build()
                }
                val maxH = (layouts.maxOfOrNull { it.height } ?: 14) + 10f
                layouts to maxH.coerceAtLeast(22f)
            }

            val pages = mutableListOf<List<Pair<List<StaticLayout>, Float>>>()
            var currentPageRows = mutableListOf<Pair<List<StaticLayout>, Float>>()
            var yCursor = MARGIN_H + HEADER_BAR_HEIGHT + if (summaryChips.isNotEmpty()) 44f else 14f
            yCursor += 24f // table header row

            rowLayouts.forEach { entry ->
                if (yCursor + entry.second > MAX_BODY_Y && currentPageRows.isNotEmpty()) {
                    pages.add(currentPageRows)
                    currentPageRows = mutableListOf()
                    yCursor = MARGIN_H + HEADER_BAR_HEIGHT + 14f + 24f
                }
                currentPageRows.add(entry)
                yCursor += entry.second
            }
            if (currentPageRows.isNotEmpty() || pages.isEmpty()) {
                pages.add(currentPageRows)
            }

            val totalPages = pages.size

            // Paints
            val headerBgPaint = Paint().apply { color = Color.parseColor("#0E7490") }
            val headerTitlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.WHITE
                textSize = 14f
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            }
            val headerSubPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.parseColor("#E0F2FE")
                textSize = 8.5f
            }
            val tableHeaderBgPaint = Paint().apply { color = Color.parseColor("#1E293B") }
            val tableHeaderTextPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.WHITE
                textSize = 8.5f
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            }
            val oddRowBgPaint = Paint().apply { color = Color.parseColor("#FFFFFF") }
            val evenRowBgPaint = Paint().apply { color = Color.parseColor("#F1F5F9") }
            val borderPaint = Paint().apply {
                color = Color.parseColor("#CBD5E1")
                style = Paint.Style.STROKE
                strokeWidth = 0.7f
            }
            val chipBgPaint = Paint().apply { color = Color.parseColor("#ECFEFF") }
            val chipLabelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.parseColor("#0F766E")
                textSize = 7.5f
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            }
            val chipValuePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.parseColor("#0F172A")
                textSize = 10f
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            }
            val footerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.parseColor("#64748B")
                textSize = 8f
            }

            pages.forEachIndexed { pageIndex, pageRows ->
                val pageInfo = PdfDocument.PageInfo.Builder(PAGE_WIDTH, PAGE_HEIGHT, pageIndex + 1).create()
                val page = document.startPage(pageInfo)
                val canvas = page.canvas

                // Top Header Banner
                canvas.drawRect(MARGIN_H, MARGIN_H, PAGE_WIDTH - MARGIN_H, MARGIN_H + HEADER_BAR_HEIGHT, headerBgPaint)
                canvas.drawText("BIOVAULT • $reportTitle", MARGIN_H + 12f, MARGIN_H + 24f, headerTitlePaint)
                canvas.drawText(
                    "Hospital: $hospitalName   |   Engineer: ${engineerName.ifBlank { "On Duty" }}",
                    MARGIN_H + 12f,
                    MARGIN_H + 42f,
                    headerSubPaint
                )
                canvas.drawText("Generated: $displayDate", MARGIN_H + 12f, MARGIN_H + 56f, headerSubPaint)

                var curY = MARGIN_H + HEADER_BAR_HEIGHT + 12f

                // Summary Chips on Page 1
                if (pageIndex == 0 && summaryChips.isNotEmpty()) {
                    val chipGap = 6f
                    val chipW = (CONTENT_WIDTH - chipGap * (summaryChips.size - 1)) / summaryChips.size
                    summaryChips.forEachIndexed { idx, (label, value) ->
                        val left = MARGIN_H + idx * (chipW + chipGap)
                        canvas.drawRect(left, curY, left + chipW, curY + 28f, chipBgPaint)
                        canvas.drawRect(left, curY, left + chipW, curY + 28f, borderPaint)
                        canvas.drawText(label, left + 6f, curY + 11f, chipLabelPaint)
                        canvas.drawText(value, left + 6f, curY + 23f, chipValuePaint)
                    }
                    curY += 36f
                }

                // Table Header Row
                val thHeight = 22f
                canvas.drawRect(MARGIN_H, curY, PAGE_WIDTH - MARGIN_H, curY + thHeight, tableHeaderBgPaint)
                var curX = MARGIN_H
                columns.forEachIndexed { idx, col ->
                    canvas.drawText(col.header, curX + 4f, curY + 14f, tableHeaderTextPaint)
                    canvas.drawRect(curX, curY, curX + colWidths[idx], curY + thHeight, borderPaint)
                    curX += colWidths[idx]
                }
                curY += thHeight

                if (pageRows.isEmpty()) {
                    canvas.drawRect(MARGIN_H, curY, PAGE_WIDTH - MARGIN_H, curY + 26f, oddRowBgPaint)
                    canvas.drawRect(MARGIN_H, curY, PAGE_WIDTH - MARGIN_H, curY + 26f, borderPaint)
                    canvas.drawText("No records available for this export.", MARGIN_H + 8f, curY + 16f, cellTextPaint)
                } else {
                    pageRows.forEachIndexed { rIdx, (layouts, rowH) ->
                        val bgPaint = if (rIdx % 2 == 0) oddRowBgPaint else evenRowBgPaint
                        canvas.drawRect(MARGIN_H, curY, PAGE_WIDTH - MARGIN_H, curY + rowH, bgPaint)

                        var cellX = MARGIN_H
                        layouts.forEachIndexed { cIdx, staticLayout ->
                            canvas.save()
                            canvas.translate(cellX + 4f, curY + 5f)
                            staticLayout.draw(canvas)
                            canvas.restore()
                            canvas.drawRect(cellX, curY, cellX + colWidths[cIdx], curY + rowH, borderPaint)
                            cellX += colWidths[cIdx]
                        }
                        curY += rowH
                    }
                }

                // Footer
                canvas.drawText("BioVault Biomedical Portal • $hospitalName", MARGIN_H, FOOTER_Y, footerPaint)
                val pageText = "Page ${pageIndex + 1} of $totalPages"
                val pageTextWidth = footerPaint.measureText(pageText)
                canvas.drawText(pageText, PAGE_WIDTH - MARGIN_H - pageTextWidth, FOOTER_Y, footerPaint)

                document.finishPage(page)
            }

            // Write local FileProvider copy for immediate View/Share
            val exportsDir = File(context.cacheDir, "exports").apply { mkdirs() }
            val cacheFile = File(exportsDir, fileName)
            FileOutputStream(cacheFile).use { out ->
                document.writeTo(out)
            }

            // Save to Android Downloads via MediaStore on API 29+ (zero permissions)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                try {
                    val values = ContentValues().apply {
                        put(MediaStore.Downloads.DISPLAY_NAME, fileName)
                        put(MediaStore.Downloads.MIME_TYPE, "application/pdf")
                        put(MediaStore.Downloads.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS)
                        put(MediaStore.Downloads.IS_PENDING, 1)
                    }
                    val resolver = context.contentResolver
                    val uri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
                    if (uri != null) {
                        resolver.openOutputStream(uri)?.use { out ->
                            cacheFile.inputStream().use { input -> input.copyTo(out) }
                        }
                        values.clear()
                        values.put(MediaStore.Downloads.IS_PENDING, 0)
                        resolver.update(uri, values, null, null)
                    }
                } catch (t: Throwable) {
                    Log.w("PdfExportHelper", "MediaStore Downloads write fallback to FileProvider only", t)
                }
            }

            cacheFile
        } catch (t: Throwable) {
            Log.e("PdfExportHelper", "PDF export generation failed", t)
            null
        } finally {
            try {
                document.close()
            } catch (_: Exception) {
            }
        }
    }
}
