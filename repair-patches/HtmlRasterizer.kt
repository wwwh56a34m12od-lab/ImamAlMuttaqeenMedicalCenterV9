package com.imam.muttaqeen.v9.core.printing

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.text.Layout
import android.text.SpannableString
import android.text.Spanned
import android.text.StaticLayout
import android.text.TextPaint

/** Dependency-free basic HTML text rasterizer used by Android printing. */
object HtmlRasterizer {
    fun rasterize(html: String, widthPx: Int, heightPx: Int, topInset: Int = 0): Bitmap {
        val bitmap = Bitmap.createBitmap(widthPx, heightPx, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        canvas.drawColor(Color.WHITE)
        val plain = html
            .replace(Regex("<style>.*?</style>", RegexOption.DOT_MATCHES_ALL), "")
            .replace(Regex("<head>.*?</head>", RegexOption.DOT_MATCHES_ALL), "")
            .replace(Regex("<[^>]+>"), "\n")
            .replace("&nbsp;", " ")
            .replace("&amp;", "&")
            .trim()
        val text: Spanned = SpannableString(plain)
        val paint = TextPaint().apply { color = Color.BLACK; textSize = 16f; isAntiAlias = true }
        val layout = StaticLayout(text, paint, widthPx - 40, Layout.Alignment.ALIGN_NORMAL, 1.2f, 0f, false)
        canvas.save()
        canvas.translate(20f, 20f + topInset)
        layout.draw(canvas)
        canvas.restore()
        return bitmap
    }
}