package com.parclips.keyboard

import android.content.Context
import android.content.res.ColorStateList
import android.graphics.Typeface
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.RippleDrawable
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.widget.LinearLayout
import android.widget.TextView
import kotlin.math.roundToInt

/** The parclips palette, the same as the website. */
object Pal {
    const val BG = 0xFFFAF9F5.toInt()
    const val PANEL = 0xFFF0EEE6.toInt()
    const val KB = 0xFFECE9E1.toInt()
    const val LINE = 0xFFE3E0D6.toInt()
    const val BORDER = 0xFFD6D1C4.toInt()
    const val KEY = 0xFFFFFFFF.toInt()
    const val KEY_SHADOW = 0xFFC9C4B8.toInt()
    const val KEY_DARK = 0xFFDAD6CC.toInt()
    const val INK = 0xFF1F1E1D.toInt()
    const val MUTED = 0xFF5E5D59.toInt()
    const val BODY = 0xFF3D3C39.toInt()
    const val ORANGE = 0xFFD97757.toInt()
    const val BUTTON = 0xFFB85530.toInt()
    const val TINT = 0xFFF7E3D9.toInt()
    const val TINT_TEXT = 0xFF8A3D20.toInt()
    const val GREEN = 0xFF1E7B45.toInt()
    const val GREEN_TINT = 0xFFDCEFE3.toInt()
    const val RED = 0xFFB42318.toInt()
    const val RIPPLE = 0x221F1E1D
}

fun Context.dp(v: Number): Int = (v.toFloat() * resources.displayMetrics.density).roundToInt()
fun View.dp(v: Number): Int = context.dp(v)

fun rounded(color: Int, radiusPx: Float, strokePx: Int = 0, strokeColor: Int = 0): GradientDrawable =
    GradientDrawable().apply {
        setColor(color)
        cornerRadius = radiusPx
        if (strokePx > 0) setStroke(strokePx, strokeColor)
    }

/** A rounded background with the platform touch ripple. */
fun pressable(color: Int, radiusPx: Float, strokePx: Int = 0, strokeColor: Int = 0, ripple: Int = Pal.RIPPLE): Drawable =
    RippleDrawable(ColorStateList.valueOf(ripple), rounded(color, radiusPx, strokePx, strokeColor), rounded(0xFFFFFFFF.toInt(), radiusPx))

object Type {
    val heavy: Typeface = Typeface.create("sans-serif-black", Typeface.NORMAL)
    val bold: Typeface = Typeface.create("sans-serif", Typeface.BOLD)
    val medium: Typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
    val regular: Typeface = Typeface.create("sans-serif", Typeface.NORMAL)
}

fun Context.text(s: CharSequence, sp: Float = 16f, color: Int = Pal.INK, face: Typeface = Type.regular): TextView =
    TextView(this).apply {
        text = s
        setTextSize(TypedValue.COMPLEX_UNIT_SP, sp)
        setTextColor(color)
        typeface = face
        setLineSpacing(0f, 1.15f)
    }

fun Context.button(label: String, style: String = "orange"): TextView = text(label, 16f, Pal.INK, Type.bold).apply {
    gravity = Gravity.CENTER
    minHeight = dp(48)
    setPadding(dp(20), 0, dp(20), 0)
    isClickable = true
    isFocusable = true
    val r = dp(24).toFloat()
    when (style) {
        "orange" -> { background = pressable(Pal.BUTTON, r, ripple = 0x33FFFFFF); setTextColor(0xFFFFFFFF.toInt()) }
        "ink" -> { background = pressable(Pal.INK, r, ripple = 0x33FFFFFF); setTextColor(Pal.BG) }
        "line" -> background = pressable(0x00000000, r, dp(1.5f), Pal.BORDER)
        "danger" -> { background = pressable(0x00000000, r, dp(1.5f), Pal.BORDER); setTextColor(Pal.RED) }
    }
}

fun lp(w: Int = LinearLayout.LayoutParams.MATCH_PARENT, h: Int = LinearLayout.LayoutParams.WRAP_CONTENT, weight: Float = 0f) =
    LinearLayout.LayoutParams(w, h, weight)

fun LinearLayout.LayoutParams.margins(l: Int = 0, t: Int = 0, r: Int = 0, b: Int = 0) = apply { setMargins(l, t, r, b) }
