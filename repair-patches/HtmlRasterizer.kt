package com.imam.muttaqeen.v9.core.printing

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.text.Layout
import android.text.SpannableString
import android.text.Spanned
import android.text.StaticLayout
import android.text.TextPaint
import kotlin.math.ceil

/** Dependency-free HTML-to-text page rasterizer for Android's print framework. */
object HtmlRasterizer {
    private data class PreparedDocument(val text: Spanned, val layout: StaticLayout)

    private fun prepare(html: String, widthPx: Int): PreparedDocument {
        val plain = html
            .replace(Regex("<style>.*?</style>", RegexOption.DOT_MATCHES_ALL), "")
            .replace(Regex("<head>.*?</head>", RegexOption.DOT_MATCHES_ALL), "")
            .replace(Regex("<script>.*?</script>", RegexOption.DOT_MATCHES_ALL), "")
            .replace(Regex("<br\\s*/?>", RegexOption.IGNORE_CASE), "\n")
            .replace(Regex("</(p|div|tr|h[1-6]|li)>", RegexOption.IGNORE_CASE), "\n")
            .replace(Regex("<[^>]+>"), "")
            .replace("&nbsp;", " ")
            .replace("&amp;", "&")
            .replace("&lt;", "<")
            .replace("&gt;", ">")
            .replace("&quot;", "\"")
            .trim()
        val text: Spanned = SpannableString(plain)
        val paint = TextPaint().apply {
            color = Color.BLACK
            textSize = 16f
            isAntiAlias = true
        }
        val layout = StaticLayout(
            text,
            paint,
            (widthPx - 40).coerceAtLeast(1),
            Layout.Alignment.ALIGN_NORMAL,
            1.2f,
            0f,
            false,
        )
        return PreparedDocument(text, layout)
    }

    private fun contentHeight(heightPx: Int, topInset: Int): Int =
        (heightPx - topInset - 40).coerceAtLeast(1)

    fun pageCount(html: String, widthPx: Int, heightPx: Int, topInset: Int = 0): Int {
        val layout = prepare(html, widthPx).layout
        return ceil(layout.height.toDouble() / contentHeight(heightPx, topInset)).toInt().coerceAtLeast(1)
    }

    fun rasterizePage(
        html: String,
        widthPx: Int,
        heightPx: Int,
        pageIndex: Int,
        topInset: Int = 0,
    ): Bitmap {
        require(pageIndex >= 0) { "Page index cannot be negative" }
        val bitmap = Bitmap.createBitmap(widthPx, heightPx, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        canvas.drawColor(Color.WHITE)
        val layout = prepare(html, widthPx).layout
        val pageHeight = contentHeight(heightPx, topInset)
        canvas.save()
        canvas.clipRect(0, 0, widthPx, heightPx)
        canvas.translate(20f, 20f + topInset - (pageIndex * pageHeight).toFloat())
        layout.draw(canvas)
        canvas.restore()
        return bitmap
    }

    /** Backwards-compatible first-page rendering for existing callers. */
    fun rasterize(html: String, widthPx: Int, heightPx: Int, topInset: Int = 0): Bitmap =
        rasterizePage(html, widthPx, heightPx, pageIndex = 0, topInset = topInset)
}
