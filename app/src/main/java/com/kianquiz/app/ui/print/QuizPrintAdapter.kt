package com.kianquiz.app.ui.print

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.os.Bundle
import android.os.CancellationSignal
import android.os.ParcelFileDescriptor
import android.print.PageRange
import android.print.PrintAttributes
import android.print.PrintDocumentAdapter
import android.print.PrintDocumentInfo
import android.text.Layout
import android.text.StaticLayout
import android.text.TextDirectionHeuristics
import android.text.TextPaint
import java.io.FileOutputStream
import java.io.OutputStream

data class PrintQuestion(
    val displayId: Int,
    val topic: String,
    val source: String,
    val stem: String,
    val options: List<String>,
    val correctIndex: Int,
    val explanation: String,
    val correctionNote: String,
    val note: String,
    val selected: Int?
)

data class PrintSnapshot(
    val title: String,
    val subtitle: String,
    val questions: List<PrintQuestion>,
    val includeAnswerKey: Boolean = true,
    val includeExplanations: Boolean = true,
    val includeCorrections: Boolean = true,
    val includeNotes: Boolean = false
)

/** Native print adapter: A4 portrait, Persian RTL, mixed-script text, page splitting, no clipping. */
class QuizPrintAdapter(
    private val context: Context,
    private val snapshot: PrintSnapshot
) : PrintDocumentAdapter() {

    private var attributes: PrintAttributes? = null

    override fun onLayout(
        oldAttributes: PrintAttributes?,
        newAttributes: PrintAttributes,
        cancellationSignal: CancellationSignal?,
        callback: LayoutResultCallback,
        extras: Bundle?
    ) {
        attributes = newAttributes
        if (cancellationSignal?.isCanceled == true) {
            callback.onLayoutCancelled()
            return
        }
        val info = PrintDocumentInfo.Builder("${snapshot.title}.pdf")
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
        val attrs = attributes ?: PrintAttributes.Builder().build()
        val pdf = PrintedPdfDocumentCompat(context, attrs)
        try {
            val pageWidthPt = pdf.pageWidth
            val pageHeightPt = pdf.pageHeight
            val margin = 40f
            val contentWidth = (pageWidthPt - margin * 2).toInt().coerceAtLeast(100)
            val contentBottom = pageHeightPt - margin - 24f

            val renderer = Renderer(context, snapshot, contentWidth, margin, pageHeightPt - margin - 10f)

            var pageNumber = 1
            var page = pdf.document.startPage(PdfDocument.PageInfo.Builder(pageWidthPt.toInt(), pageHeightPt.toInt(), pageNumber).create())
            var canvas = page.canvas
            var y = margin + renderer.drawHeader(canvas, margin, margin, pageWidthPt - margin * 2)
            var pageHasContent = false

            for (q in snapshot.questions) {
                val blocks = renderer.blocksFor(q)
                for (block in blocks) {
                    val layout = block.layout
                    var line = 0
                    while (line < layout.lineCount) {
                        val available = contentBottom - y
                        if (pageHasContent && available < layout.getLineBottom(line) - layout.getLineTop(line)) {
                            pdf.document.finishPage(page)
                            pageNumber++
                            page = pdf.document.startPage(PdfDocument.PageInfo.Builder(pageWidthPt.toInt(), pageHeightPt.toInt(), pageNumber).create())
                            canvas = page.canvas
                            y = margin + renderer.drawHeader(canvas, margin, margin, pageWidthPt - margin * 2)
                            pageHasContent = false
                        }
                        val lineTop = layout.getLineTop(line)
                        val lineBottom = layout.getLineBottom(line)
                        canvas.save()
                        canvas.clipRect(margin, y, margin + contentWidth, contentBottom)
                        canvas.translate(margin, y - lineTop)
                        layout.draw(canvas)
                        canvas.restore()
                        y += (lineBottom - lineTop)
                        pageHasContent = true
                        line++
                    }
                    y += block.spaceAfter
                }
                if (cancellationSignal?.isCanceled == true) {
                    pdf.document.finishPage(page)
                    callback.onWriteCancelled()
                    return
                }
            }
            pdf.document.finishPage(page)
            FileOutputStream(destination.fileDescriptor).use { out ->
                pdf.document.writeTo(out)
                out.flush()
            }
            callback.onWriteFinished(arrayOf(PageRange.ALL_PAGES))
        } catch (e: Exception) {
            callback.onWriteFailed(e.message ?: "چاپ ناموفق بود")
        } finally {
            pdf.document.close()
        }
    }

    private class Block(val layout: StaticLayout, val spaceAfter: Float)

    private class Renderer(
        private val context: Context,
        private val snapshot: PrintSnapshot,
        private val width: Int,
        private val marginLeft: Float,
        private val headerBaselineLimit: Float
    ) {
        private val density = context.resources.displayMetrics.density
        private val bodyPaint = textPaint(11f)
        private val boldPaint = textPaint(11f, bold = true)
        private val smallPaint = textPaint(9f, color = Color.DKGRAY)
        private val titlePaint = textPaint(17f, bold = true)
        private val stemPaint = textPaint(12f, bold = true)

        private fun textPaint(size: Float, bold: Boolean = false, color: Int = Color.BLACK): TextPaint =
            TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                textSize = size
                this.color = color
                typeface = Typeface.create(Typeface.SERIF, if (bold) Typeface.BOLD else Typeface.NORMAL)
            }

        fun drawHeader(canvas: Canvas, x: Float, y: Float, headerWidth: Float): Float {
            var cursor = y
            val titleLayout = layout(snapshot.title, titlePaint, headerWidth.toInt())
            canvas.save()
            canvas.translate(x, cursor)
            titleLayout.draw(canvas)
            canvas.restore()
            cursor += titleLayout.height + 2f
            val subLayout = layout(snapshot.subtitle, smallPaint, headerWidth.toInt())
            canvas.save()
            canvas.translate(x, cursor)
            subLayout.draw(canvas)
            canvas.restore()
            cursor += subLayout.height + 8f
            val linePaint = Paint().apply { color = Color.LTGRAY; strokeWidth = 1f }
            canvas.drawLine(x, cursor, x + headerWidth, cursor, linePaint)
            return cursor + 10f
        }

        fun blocksFor(q: PrintQuestion): List<Block> {
            val out = ArrayList<Block>()
            val meta = buildString {
                append(com.kianquiz.app.domain.Digits.toFa(q.displayId))
                if (q.topic.isNotBlank()) append("  •  ").append(q.topic)
                if (q.source.isNotBlank()) append("  •  ").append(q.source)
            }
            out.add(Block(layout(meta, smallPaint, width), 3f))
            out.add(Block(layout(q.stem, stemPaint, width), 5f))
            q.options.forEachIndexed { index, option ->
                val letter = com.kianquiz.app.ui.common.optionLetterFa(index)
                val marker = when {
                    snapshot.includeAnswerKey && index == q.correctIndex -> "✓ "
                    snapshot.includeAnswerKey && q.selected == index -> "✗ "
                    else -> ""
                }
                val paint = if (snapshot.includeAnswerKey && index == q.correctIndex) boldPaint else bodyPaint
                out.add(Block(layout("$marker$letter) $option", paint, width - 8), 2f))
            }
            if (snapshot.includeAnswerKey) {
                out.add(Block(layout("پاسخ صحیح: ${com.kianquiz.app.ui.common.optionLetterFa(q.correctIndex)}", boldPaint, width), 4f))
            }
            if (snapshot.includeExplanations && q.explanation.isNotBlank()) {
                out.add(Block(layout("توضیح: " + com.kianquiz.app.domain.SafeExplanation.plainText(q.explanation), bodyPaint, width), 6f))
            }
            if (snapshot.includeCorrections && q.correctionNote.isNotBlank()) {
                out.add(Block(layout("اصلاحیه: " + com.kianquiz.app.domain.SafeExplanation.plainText(q.correctionNote), bodyPaint, width), 6f))
            }
            if (snapshot.includeNotes && q.note.isNotBlank()) {
                out.add(Block(layout("یادداشت شخصی: $q.note", bodyPaint, width), 6f))
            }
            out.add(Block(layout("──────", smallPaint, width), 8f))
            return out
        }

        private fun layout(text: String, paint: TextPaint, layoutWidth: Int): StaticLayout =
            StaticLayout.Builder.obtain(text, 0, text.length, paint, layoutWidth)
                .setAlignment(Layout.Alignment.ALIGN_NORMAL)
                .setTextDirection(TextDirectionHeuristics.RTL)
                .setIncludePad(false)
                .setLineSpacing(2f, 1f)
                .build()
    }
}

private class PrintedPdfDocumentCompat(context: Context, attributes: PrintAttributes) {
    val document = PdfDocument()
    val pageWidth: Float = attributes.mediaSize?.widthMils?.let { it / 1000f * 72f } ?: 595f
    val pageHeight: Float = attributes.mediaSize?.heightMils?.let { it / 1000f * 72f } ?: 842f
}
