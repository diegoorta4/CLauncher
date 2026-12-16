package com.clauncher

import android.content.Context
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.StateListDrawable
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.TextView

/**
 * Estilo visual de CLauncher: tarjetas de cristal oscuro sobre el fondo de
 * pantalla, esquinas redondeadas, líneas finas y la letra Inter en distintos
 * pesos. Inspirado en el aire de iOS, sin copiar sus recursos.
 */
object Ui {
    const val TEXT = Color.WHITE
    const val TEXT_SECONDARY = 0xB3FFFFFF.toInt()   // 70 %
    const val TEXT_TERTIARY = 0x80FFFFFF.toInt()    // 50 %
    const val GLASS = 0x4D000000                   // cristal oscuro, 30 %: se distingue bien y deja ver la hora
    const val GLASS_BORDER = 0x24FFFFFF            // borde sutil
    const val SELECTED = 0x38FFFFFF                // segmento elegido
    const val PRESSED = 0x22FFFFFF                 // fila pulsada
    const val SEPARATOR = 0x24FFFFFF
    const val SCRIM_TOP = 0x26000000               // oscurece un poco el fondo
    const val SCRIM_BOTTOM = 0x66000000

    const val BIG_CLOCK = 0x59FFFFFF               // hora de fondo, 35 %
    const val BIG_CLOCK_TOP = 64                   // dp desde el buscador hasta la hora de fondo
    const val BIG_DATE = 0xC0FFFFFF.toInt()        // fecha de fondo, 75 % (más que la hora para leerse bien)

    const val CARD_RADIUS = 22
    const val ROW_HEIGHT = 52
    const val SIDE = 20                            // margen lateral de la pantalla
    const val ROW_PADDING = 18                     // margen del texto dentro de la tarjeta
}

fun Context.dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()
fun Context.dpf(value: Float): Float = value * resources.displayMetrics.density

/** Letra Inter (licencia OFL) con el peso pedido: 300, 400, 500 o 600. */
private val fonts = HashMap<Int, Typeface>()

fun Context.font(weight: Int): Typeface = fonts.getOrPut(weight) {
    Typeface.create(resources.getFont(R.font.inter), weight, false)
}

fun TextView.textStyle(sizeSp: Float, weight: Int = 400, color: Int = Ui.TEXT) {
    setTextSize(TypedValue.COMPLEX_UNIT_SP, sizeSp)
    typeface = context.font(weight)
    setTextColor(color)
    includeFontPadding = false
}

fun Context.rounded(color: Int, radiusDp: Int, borderColor: Int = 0): GradientDrawable =
    GradientDrawable().apply {
        setColor(color)
        cornerRadius = dpf(radiusDp.toFloat())
        if (borderColor != 0) setStroke(maxOf(1, dp(1) / 2), borderColor)
    }

fun Context.glass(radiusDp: Int = Ui.CARD_RADIUS): Drawable =
    rounded(Ui.GLASS, radiusDp, Ui.GLASS_BORDER)

/** Fondo que se ilumina un poco mientras se pulsa. */
fun pressable(): Drawable = StateListDrawable().apply {
    addState(intArrayOf(android.R.attr.state_pressed), ColorDrawable(Ui.PRESSED))
    addState(intArrayOf(), ColorDrawable(Color.TRANSPARENT))
}

/** Tarjeta de cristal con filas separadas por líneas finas, como una lista agrupada. */
fun Context.groupCard(rows: List<View>): LinearLayout = LinearLayout(this).apply {
    orientation = LinearLayout.VERTICAL
    background = glass()
    clipToOutline = true
    rows.forEachIndexed { i, row ->
        if (i > 0) {
            addView(View(context).apply { setBackgroundColor(Ui.SEPARATOR) },
                LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, maxOf(1, dp(1) / 2)).apply {
                    marginStart = dp(Ui.ROW_PADDING)
                })
        }
        addView(row, ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
    }
}

/** Una fila de texto de una tarjeta. */
fun Context.rowText(label: String, sizeSp: Float = 17f, color: Int = Ui.TEXT): TextView =
    TextView(this).apply {
        text = label
        textStyle(sizeSp, 400, color)
        gravity = Gravity.CENTER_VERTICAL
        // maxLines y no isSingleLine: isSingleLine anula la altura mínima.
        maxLines = 1
        minHeight = dp(Ui.ROW_HEIGHT)
        ellipsize = android.text.TextUtils.TruncateAt.END
        setPadding(dp(Ui.ROW_PADDING), 0, dp(Ui.ROW_PADDING), 0)
    }

/** Título pequeño encima de una tarjeta («Favoritas», «A», «B»…). */
fun Context.sectionHeader(label: String): TextView = TextView(this).apply {
    text = label
    textStyle(13f, 600, Ui.TEXT_SECONDARY)
    letterSpacing = 0.02f
    setPadding(dp(Ui.ROW_PADDING), dp(22), dp(Ui.ROW_PADDING), dp(8))
}

/** Inicial de una app dentro de un círculo fino, para las que no traen icono de una tinta. */
class LetterDrawable(
    private val letter: String,
    typeface: Typeface,
    private val tint: Int,
    private val stroke: Float,
) : Drawable() {
    private val textPaint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
        this.typeface = typeface
        color = tint
        textAlign = android.graphics.Paint.Align.CENTER
    }
    private val ringPaint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
        style = android.graphics.Paint.Style.STROKE
        strokeWidth = stroke
        color = tint
    }

    override fun draw(canvas: android.graphics.Canvas) {
        val b = bounds
        val r = minOf(b.width(), b.height()) / 2f - stroke
        canvas.drawCircle(b.exactCenterX(), b.exactCenterY(), r, ringPaint)
        textPaint.textSize = r * 1.1f
        val y = b.exactCenterY() - (textPaint.descent() + textPaint.ascent()) / 2
        canvas.drawText(letter, b.exactCenterX(), y, textPaint)
    }

    override fun setAlpha(alpha: Int) {
        textPaint.alpha = alpha
        ringPaint.alpha = alpha
    }

    override fun setColorFilter(colorFilter: android.graphics.ColorFilter?) {
        textPaint.colorFilter = colorFilter
        ringPaint.colorFilter = colorFilter
    }

    @Deprecated("Deprecated in Java")
    override fun getOpacity() = android.graphics.PixelFormat.TRANSLUCENT
}
