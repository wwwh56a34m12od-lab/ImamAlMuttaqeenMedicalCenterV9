package com.imam.muttaqeen.v9.core.printing

import android.content.Context
import android.graphics.Canvas
import android.graphics.pdf.PdfDocument
import android.os.Bundle
import android.os.CancellationSignal
import android.os.ParcelFileDescriptor
import android.print.PageRange
import android.print.PrintAttributes
import android.print.PrintDocumentAdapter
import android.print.PrintDocumentInfo
import android.print.PrintManager
import com.imam.muttaqeen.v9.R
import java.io.FileOutputStream

/** A4 Android Print Framework output with paginated content and the center's bundled logo. */
object PrintHelper {
    const val A4_WIDTH_PT = 595
    const val A4_HEIGHT_PT = 842

    fun printHtml(context: Context, jobName: String, html: String) {
        val manager = context.getSystemService(Context.PRINT_SERVICE) as PrintManager
        val attrs = PrintAttributes.Builder()
            .setMediaSize(PrintAttributes.MediaSize.ISO_A4)
            .setResolution(PrintAttributes.Resolution("pdf", "PDF", 300, 300))
            .setMinMargins(PrintAttributes.Margins(20, 20, 20, 20))
            .build()
        manager.print(jobName, object : PrintDocumentAdapter() {
            private val logoTopInset = if (context.getDrawable(R.drawable.ic_center_logo) != null) 76 else 0

            override fun onLayout(
                oldAttributes: PrintAttributes?,
                newAttributes: PrintAttributes?,
                cancellationSignal: CancellationSignal?,
                callback: LayoutResultCallback,
                extras: Bundle?,
            ) {
                if (cancellationSignal?.isCanceled == true) {
                    callback.onLayoutCancelled()
                    return
                }
                val pages = HtmlRasterizer.pageCount(html, A4_WIDTH_PT, A4_HEIGHT_PT, logoTopInset)
                callback.onLayoutFinished(
                    PrintDocumentInfo.Builder(jobName)
                        .setContentType(PrintDocumentInfo.CONTENT_TYPE_DOCUMENT)
                        .setPageCount(pages)
                        .build(),
                    oldAttributes != newAttributes,
                )
            }

            override fun onWrite(
                pages: Array<out PageRange>?,
                destination: ParcelFileDescriptor?,
                cancellationSignal: CancellationSignal?,
                callback: WriteResultCallback,
            ) {
                var document: PdfDocument? = null
                var bitmap: android.graphics.Bitmap? = null
                try {
                    if (cancellationSignal?.isCanceled == true) {
                        callback.onWriteCancelled()
                        return
                    }
                    val totalPages = HtmlRasterizer.pageCount(html, A4_WIDTH_PT, A4_HEIGHT_PT, logoTopInset)
                    val requestedPages = pages?.flatMap { range ->
                        (range.start.coerceAtLeast(0)..range.end.coerceAtMost(totalPages - 1)).toList()
                    }?.distinct()?.filter { it in 0 until totalPages } ?: (0 until totalPages).toList()

                    document = PdfDocument()
                    requestedPages.forEach { pageIndex ->
                        if (cancellationSignal?.isCanceled == true) {
                            callback.onWriteCancelled()
                            return
                        }
                        val page = document.startPage(
                            PdfDocument.PageInfo.Builder(A4_WIDTH_PT, A4_HEIGHT_PT, pageIndex + 1).create(),
                        )
                        bitmap = HtmlRasterizer.rasterizePage(
                            html = html,
                            widthPx = A4_WIDTH_PT,
                            heightPx = A4_HEIGHT_PT,
                            pageIndex = pageIndex,
                            topInset = logoTopInset,
                        )
                        if (pageIndex == 0) {
                            val logo = context.getDrawable(R.drawable.ic_center_logo)
                            if (logo != null) {
                                val size = 58
                                val left = (A4_WIDTH_PT - size) / 2
                                logo.setBounds(left, 8, left + size, 8 + size)
                                logo.draw(Canvas(bitmap))
                            }
                        }
                        page.canvas.drawBitmap(bitmap, 0f, 0f, null)
                        document.finishPage(page)
                        bitmap.recycle()
                        bitmap = null
                    }
                    destination?.let { fd ->
                        FileOutputStream(fd.fileDescriptor).use { output -> document.writeTo(output) }
                    }
                    callback.onWriteFinished(requestedPages.map { PageRange(it, it) }.toTypedArray())
                } catch (e: Exception) {
                    callback.onWriteFailed(e.message ?: "تعذر إنشاء مستند الطباعة")
                } finally {
                    bitmap?.recycle()
                    document?.close()
                }
            }
        }, attrs)
    }

    fun letterheadHtml(centerPhone: String, bodyHtml: String): String = """
        <html dir="rtl" lang="ar"><head><meta charset="utf-8">
        <style>
          @page { size: A4; margin: 12mm; }
          body { font-family: 'Noto Naskh Arabic', serif; font-size: 12pt; color: #000; direction: rtl; }
          .header { width: 100%; border-bottom: 2px solid #0E7A6B; margin-bottom: 8px; }
          .header table { width: 100%; border-collapse: collapse; }
          .header td { vertical-align: middle; text-align: center; font-size: 10pt; }
          .ministry { font-size: 9pt; color: #333; }
          .center-name { font-size: 15pt; font-weight: bold; color: #0E7A6B; }
          .center-name-en { font-size: 9pt; font-weight: bold; color: #0E7A6B; }
          .address { font-size: 9pt; }
          .footer { margin-top: 20px; border-top: 1px solid #999; padding-top: 6px; font-size: 9pt; text-align: center; color: #444; }
          .content { margin-top: 10px; }
        </style></head><body><div class="header"><table><tr>
          <td style="width:33%;text-align:right;"><div class="ministry">وزارة الصحة والبيئة</div><div class="ministry">مكتب الصحة والبيئة محافظة صنعاء</div><div class="ministry">مكتب الصحة والبيئة مديرية بني مطر</div></td>
          <td style="width:34%;"><div class="center-name">مركز إمام المتقين الطبي</div><div class="center-name-en">IMAM AL-MUTTAQEEN MEDICAL CENTER</div></td>
          <td style="width:33%;text-align:left;"><div class="address">مركز إمام المتقين</div><div class="address">بني مطر - عزلة الحدب - قرية الحرف</div><div class="address">الجمهورية اليمنية</div><div class="address">$centerPhone</div></td>
        </tr></table></div><div class="content">$bodyHtml</div><div class="footer">صادر عن مركز إمام المتقين الطبي - V9</div></body></html>
    """.trimIndent()
}
