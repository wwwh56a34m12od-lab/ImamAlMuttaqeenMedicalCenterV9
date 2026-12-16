package com.imam.muttaqeen.v9.core.printing

import android.content.Context
import android.print.PageRange
import android.print.PrintAttributes
import android.print.PrintDocumentAdapter
import android.print.PrintDocumentInfo
import android.print.PrintManager
import android.os.Bundle
import android.os.CancellationSignal
import android.os.ParcelFileDescriptor
import android.webkit.WebView
import android.webkit.WebViewClient
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap

/**
 * HTML-based print pipeline. WebView keeps the actual CSS tables, RTL layout,
 * section columns, borders and the supplied center logo in the printed PDF.
 */
object PrintHelper {
    private val activePrintViews = ConcurrentHashMap<String, WebView>()

    fun printHtml(context: Context, jobName: String, html: String) {
        val manager = context.getSystemService(Context.PRINT_SERVICE) as PrintManager
        val attributes = PrintAttributes.Builder()
            .setMediaSize(PrintAttributes.MediaSize.ISO_A4)
            .setResolution(PrintAttributes.Resolution("pdf", "PDF", 300, 300))
            .setMinMargins(PrintAttributes.Margins(20, 20, 20, 20))
            .build()
        val token = UUID.randomUUID().toString()
        val webView = WebView(context)
        webView.settings.javaScriptEnabled = false
        webView.settings.defaultTextEncodingName = "UTF-8"
        webView.setBackgroundColor(android.graphics.Color.WHITE)
        activePrintViews[token] = webView
        var submitted = false
        webView.webViewClient = object : WebViewClient() {
            override fun onPageFinished(view: WebView, url: String) {
                if (submitted) return
                submitted = true
                val delegate = view.createPrintDocumentAdapter(jobName)
                val adapter = object : PrintDocumentAdapter() {
                    override fun onLayout(
                        oldAttributes: PrintAttributes?,
                        newAttributes: PrintAttributes?,
                        cancellationSignal: CancellationSignal?,
                        callback: LayoutResultCallback,
                        extras: Bundle?,
                    ) {
                        delegate.onLayout(oldAttributes, newAttributes, cancellationSignal, callback, extras)
                    }

                    override fun onWrite(
                        pages: Array<out PageRange>?,
                        destination: ParcelFileDescriptor?,
                        cancellationSignal: CancellationSignal?,
                        callback: WriteResultCallback,
                    ) {
                        delegate.onWrite(pages, destination, cancellationSignal, callback)
                    }

                    override fun onFinish() {
                        delegate.onFinish()
                        activePrintViews.remove(token)?.destroy()
                    }
                }
                manager.print(jobName, adapter, attributes)
            }
        }
        webView.loadDataWithBaseURL(
            "file:///android_res/",
            html,
            "text/html",
            "UTF-8",
            null,
        )
    }

    fun letterheadHtml(centerPhone: String, bodyHtml: String): String {
        return """
        <!doctype html>
        <html dir="rtl" lang="ar">
        <head>
        <meta charset="utf-8">
        <meta name="viewport" content="width=device-width, initial-scale=1">
        <style>
          @page { size: A4; margin: 10mm; }
          * { box-sizing: border-box; }
          body { font-family: sans-serif; font-size: 11pt; color: #10243a; direction: rtl; margin: 0; }
          .header { display: grid; grid-template-columns: 1fr 1.2fr 1fr; gap: 8px; align-items: center; border-bottom: 2px solid #16799a; padding: 0 0 8px; margin-bottom: 10px; }
          .header-side { font-size: 8.5pt; line-height: 1.6; }
          .header-side.left { text-align: left; }
          .header-center { text-align: center; }
          .center-logo { width: 104px; height: auto; display: block; margin: 0 auto 3px; }
          .center-name { font-size: 14pt; font-weight: 700; color: #07506d; }
          .center-name-en { font-size: 8pt; color: #347b69; }
          .content { width: 100%; }
          .footer { border-top: 1px solid #8aa9b6; padding-top: 5px; margin-top: 12px; text-align: center; font-size: 8pt; }
          table { width: 100%; border-collapse: collapse; }
          th, td { border: 1px solid #7b9eae; padding: 4px 5px; text-align: right; vertical-align: middle; }
          th { background: #e5f0f5; font-weight: 700; }
          .section-title { background: #dcebf2; border: 1px solid #4c879e; border-radius: 5px; padding: 4px 7px; font-weight: 700; margin: 6px 0 3px; }
          .small { font-size: 8pt; }
        </style>
        </head>
        <body>
          <div class="header">
            <div class="header-side">
              <div>الجمهورية اليمنية</div>
              <div>وزارة الصحة والبيئة</div>
              <div>مكتب الصحة والبيئة - محافظة صنعاء</div>
              <div>مديرية بني مطر</div>
            </div>
            <div class="header-center">
              <img class="center-logo" src="drawable-nodpi/ic_center_logo.jpg" alt="شعار مركز إمام المتقين الطبي">
              <div class="center-name">مركز إمام المتقين الطبي</div>
              <div class="center-name-en">Imam Al-Muttaqeen Medical Center</div>
            </div>
            <div class="header-side left">
              <div>العنوان: بني مطر - عزلة الحدب - قرية الحرف</div>
              <div>هاتف المركز: $centerPhone</div>
            </div>
          </div>
          <main class="content">$bodyHtml</main>
          <div class="footer">مركز إمام المتقين الطبي - وثيقة داخلية</div>
        </body>
        </html>
        """.trimIndent()
    }
}
