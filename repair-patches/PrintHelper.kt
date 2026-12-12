package com.imam.muttaqeen.v9.core.printing

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.pdf.PdfDocument
import android.graphics.drawable.Drawable
import android.os.Bundle
import android.os.CancellationSignal
import android.os.ParcelFileDescriptor
import android.print.PageRange
import android.print.PrintAttributes
import android.print.PrintDocumentAdapter
import android.print.PrintDocumentInfo
import android.print.PrintManager
import android.util.Base64
import com.imam.muttaqeen.v9.R
import java.io.ByteArrayOutputStream
import java.io.FileOutputStream

/**
 * Prints A4 documents through Android Print Framework.
 * The center logo is embedded in the generated HTML so it remains available
 * to the print renderer without depending on external files or network access.
 */
object PrintHelper {
    const val A4_WIDTH_PT = 595
    const val A4_HEIGHT_PT = 842

    fun printHtml(context: Context, jobName: String, html: String) {
        val printableHtml = embedCenterLogo(context, html)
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
                    if (cancellationSignal?.isCanceled == true) {
                        callback.onWriteCancelled()
                        return
                    }
                    val document = PdfDocument()
                    val pageInfo = PdfDocument.PageInfo.Builder(A4_WIDTH_PT, A4_HEIGHT_PT, 1).create()
                    val page = document.startPage(pageInfo)
                    val bitmap = HtmlRasterizer.rasterize(printableHtml, A4_WIDTH_PT, A4_HEIGHT_PT)
                    page.canvas.drawBitmap(bitmap, 0f, 0f, null)
                    document.finishPage(page)
                    destination?.let { fd ->
                        FileOutputStream(fd.fileDescriptor).use { out -> document.writeTo(out) }
                    }
                    document.close()
                    bitmap.recycle()
                    callback.onWriteFinished(arrayOf(PageRange.ALL_PAGES))
                } catch (e: Exception) {
                    callback.onWriteFailed(e.message ?: "تعذر إنشاء مستند الطباعة")
                }
            }
        }, attributes)
    }

    private fun embedCenterLogo(context: Context, html: String): String {
        if (!html.contains("center-name") || html.contains("data-v9-center-logo")) return html
        return runCatching {
            val drawable = context.getDrawable(R.drawable.ic_center_logo) ?: return html
            val bitmap = drawableToBitmap(drawable)
            val output = ByteArrayOutputStream()
            bitmap.compress(Bitmap.CompressFormat.PNG, 100, output)
            bitmap.recycle()
            val encoded = Base64.encodeToString(output.toByteArray(), Base64.NO_WRAP)
            val logo = """<div style="text-align:center;margin-bottom:4px;"><img data-v9-center-logo="true" alt="شعار مركز إمام المتقين" style="width:58px;height:58px;object-fit:contain;" src="data:image/png;base64,$encoded"></div>"""
            html.replaceFirst("<div class=\"center-name\">", "$logo<div class=\"center-name\">")
        }.getOrDefault(html)
    }

    private fun drawableToBitmap(drawable: Drawable): Bitmap {
        val width = drawable.intrinsicWidth.takeIf { it > 0 } ?: 256
        val height = drawable.intrinsicHeight.takeIf { it > 0 } ?: 256
        val bitmap = Bitmap.createBitmap(width.coerceAtMost(512), height.coerceAtMost(512), Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        drawable.setBounds(0, 0, canvas.width, canvas.height)
        drawable.draw(canvas)
        return bitmap
    }

    fun letterheadHtml(centerPhone: String, bodyHtml: String): String = """
        <html dir="rtl" lang="ar">
        <head><meta charset="utf-8">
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
        </style></head>
        <body><div class="header"><table><tr>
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
        </tr></table></div><div class="content">$bodyHtml</div>
        <div class="footer">صادر عن مركز إمام المتقين الطبي - V9</div></body></html>
    """.trimIndent()
}
