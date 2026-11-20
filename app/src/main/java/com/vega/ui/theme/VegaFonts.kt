package com.vega.ui.theme

import android.content.Context
import android.graphics.Typeface
import android.graphics.fonts.Font
import android.graphics.fonts.FontFamily
import com.vega.R

/** Explicit glyph fallback for mixed Latin/Devanagari text, rather than two competing font weights. */
internal object VegaFonts {
    private var cached: Typeface? = null
    @Synchronized
    fun typeface(context: Context): Typeface {
        cached?.let { return it }
        val latin = FontFamily.Builder(Font.Builder(context.resources, R.font.noto_sans).build()).build()
        val devanagari = FontFamily.Builder(Font.Builder(context.resources, R.font.noto_sans_devanagari).build()).build()
        return Typeface.CustomFallbackBuilder(latin).addCustomFallback(devanagari).setSystemFallback("sans-serif").build().also { cached = it }
    }
}
