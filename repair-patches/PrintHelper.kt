package com.imam.muttaqeen.v9.core.printing

import android.content.Context
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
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

/**
 * Prints an A4 RTL document and draws the exact supplied center logo as a bitmap.
 * The HTML content is rasterized below the logo to prevent overlap.
 */
object PrintHelper {

    const val A4_WIDTH_PT = 595
    const val A4_HEIGHT_PT = 842

    fun printHtml(context: Context, jobName: String, html: String) {
        val printManager = context.getSystemService(Context.PRINT_SERVICE) as PrintManager
        val attributes = PrintAttributes.Builder()
            .setMediaSize(PrintAttributes.MediaSize.ISO_A4)
            .setResolution(PrintAttributes.Resolution("pdf", "PDF", 300, 300))
            .setMinMargins(PrintAttributes.Margins(20, 20, 20, 20))
            .build()
        printManager.print(jobName, object : PrintDocumentAdapter() {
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
                val info = PrintDocumentInfo.Builder(jobName)
                    .setContentType(PrintDocumentInfo.CONTENT_TYPE_DOCUMENT)
                    .setPageCount(PrintDocumentInfo.PAGE_COUNT_UNKNOWN)
                    .build()
                callback.onLayoutFinished(info, true)
            }

            override fun onWrite(
                pages: Array<out PageRange>?,
                destination: ParcelFileDescriptor?,
                cancellationSignal: CancellationSignal?,
                callback: WriteResultCallback,
            ) {
                try {
                    val document = PdfDocument()
                    val pageInfo = PdfDocument.PageInfo.Builder(A4_WIDTH_PT, A4_HEIGHT_PT, 1).create()
                    val page = document.startPage(pageInfo)
                    val canvas = page.canvas
                    val logo = BitmapFactory.decodeResource(context.resources, R.drawable.ic_center_logo)
                    val bitmap = HtmlRasterizer.rasterize(
                        html,
                        A4_WIDTH_PT,
                        A4_HEIGHT_PT,
                        topInsetPx = if (logo != null) 132 else 0,
                    )
                    if (logo != null) {
                        val logoWidth = 120f
                        val logoHeight = logoWidth * logo.height / logo.width
                        val left = (A4_WIDTH_PT - logoWidth) / 2f
                        Canvas(bitmap).drawBitmap(
                            logo,
                            null,
                            RectF(left, 6f, left + logoWidth, 6f + logoHeight),
                            Paint(Paint.ANTI_ALIAS_FLAG).apply { isFilterBitmap = true },
                        )
                        logo.recycle()
                    }
                    canvas.drawBitmap(bitmap, 0f, 0f, null)
                    document.finishPage(page)
                    destination?.let { fd ->
                        FileOutputStream(fd.fileDescriptor).use { out ->
                            document.writeTo(out)
                        }
                    }
                    document.close()
                    callback.onWriteFinished(arrayOf(PageRange.ALL_PAGES))
                } catch (e: Exception) {
                    callback.onWriteFailed(e.message)
                }
            }
        }, attributes)
    }

    fun letterheadHtml(centerPhone: String, bodyHtml: String): String {
        return """
        <html dir="rtl" lang="ar">
        <head>
        <meta charset="utf-8">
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
        </style>
        </head>
        <body>
          <div class="header">
            <table>
              <tr>
                <td style="width:33%;text-align:right;">
                  <div class="ministry">وزارة الصحة والبيئة</div>
                  <div class="ministry">مكتب الصحة والبيئة محافظة صنعاء</div>
                  <div class="ministry">مكتب الصحة والبيئة مديرية بني مطر</div>
                </td>
                <td style="width:34%;">
                  <div class="center-name">مركز إمام المتقين الطبي</div>
                  <div class="center-name-en">IMAM AL-MUTTAQEEN MEDICAL CENTER</div>
                </td>
                <td style="width:33%;text-align:left;">
                  <div class="address">مركز إمام المتقين</div>
                  <div class="address">بني مطر - عزلة الحدب - قرية الحرف</div>
                  <div class="address">الجمهورية اليمنية</div>
                  <div class="address">$centerPhone</div>
                </td>
              </tr>
            </table>
          </div>
          <div class="content">$bodyHtml</div>
          <div class="footer">صادر عن مركز إمام المتقين الطبي - V9</div>
        </body>
        </html>
        """.trimIndent()
    }
}
