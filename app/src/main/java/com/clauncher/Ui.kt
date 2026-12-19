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

/** Colores de la pantalla de inicio al estilo del iPhone: cristal claro sobre el fondo. */
object Home {
    const val GLASS_TOP = 0x3DFFFFFF       // cristal del dock y la cápsula: arriba 24 %
    const val GLASS_BOTTOM = 0x24FFFFFF    // abajo 14 %
    const val GLASS_EDGE = 0x33FFFFFF      // borde de luz
    const val GLASS_FILL = 0x14FFFFFF      // cristal líquido: relleno casi transparente (8 %)
    const val FOLDER_TILE = 0x24FFFFFF     // icono de carpeta (14 %)
    const val FOLDER_BOX = 0x17FFFFFF      // caja de la carpeta abierta (9 %)
    const val FOLDER_DIM = 0x14000000      // oscurecido detrás de la carpeta
    const val GLASS = 0x40FFFFFF                    // dock y cápsula de búsqueda
    const val GLASS_BORDER = 0x40FFFFFF
    const val TILE = 0x38FFFFFF                     // cuadrado de los iconos minimalistas
    const val SEARCH_DIM = 0x8C000000.toInt()       // oscurece el fondo al buscar
}

/**
 * Cristal líquido, como el «Liquid Glass» de iOS 26: casi transparente, con un brillo
 * suave arriba y un borde de luz que es más intenso en la esquina de arriba a la
 * izquierda y en la de abajo a la derecha, como un cristal grueso que recoge la luz.
 */
class LiquidGlassDrawable(
    private val radius: Float,
    private val fill: Int = 0x14FFFFFF,
    private val edgeWidth: Float = 2.5f,
) : android.graphics.drawable.Drawable() {
    private val fillPaint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG)
    private val shinePaint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG)
    private val edgePaint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
        style = android.graphics.Paint.Style.STROKE
    }
    private val rect = android.graphics.RectF()
    private val path = android.graphics.Path()

    override fun onBoundsChange(bounds: android.graphics.Rect) {
        val w = bounds.width().toFloat(); val h = bounds.height().toFloat()
        rect.set(bounds)
        fillPaint.color = fill
        shinePaint.shader = android.graphics.LinearGradient(0f, bounds.top.toFloat(), 0f, bounds.top + h * 0.55f,
            0x2EFFFFFF, 0x00FFFFFF, android.graphics.Shader.TileMode.CLAMP)
        edgePaint.strokeWidth = edgeWidth
        edgePaint.shader = android.graphics.LinearGradient(bounds.left.toFloat(), bounds.top.toFloat(),
            bounds.left + w, bounds.top + h,
            intArrayOf(0xB3FFFFFF.toInt(), 0x1FFFFFFF, 0x14FFFFFF, 0x66FFFFFF),
            floatArrayOf(0f, 0.35f, 0.65f, 1f), android.graphics.Shader.TileMode.CLAMP)
        path.reset()
        path.addRoundRect(rect, radius, radius, android.graphics.Path.Direction.CW)
    }

    override fun draw(canvas: android.graphics.Canvas) {
        canvas.drawPath(path, fillPaint)
        canvas.drawPath(path, shinePaint)
        val inset = edgeWidth / 2
        val r = android.graphics.RectF(rect.left + inset, rect.top + inset, rect.right - inset, rect.bottom - inset)
        canvas.drawRoundRect(r, radius - inset, radius - inset, edgePaint)
    }

    // Para que el difuminado de Android detrás de la ventana siga la forma redondeada.
    override fun getOutline(outline: android.graphics.Outline) = outline.setRoundRect(bounds, radius)

    override fun setAlpha(alpha: Int) {}
    override fun setColorFilter(colorFilter: android.graphics.ColorFilter?) {}
    @Deprecated("Obligatorio en Drawable")
    override fun getOpacity() = android.graphics.PixelFormat.TRANSLUCENT
}
