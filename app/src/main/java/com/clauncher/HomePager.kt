package com.clauncher

import android.animation.ValueAnimator
import android.content.ComponentName
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.drawable.AdaptiveIconDrawable
import android.view.MotionEvent
import android.view.VelocityTracker
import android.view.View
import android.view.ViewConfiguration
import android.view.ViewGroup
import android.view.animation.DecelerateInterpolator
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Páginas de la pantalla de inicio que se pasan deslizando a los lados, como en el
 * iPhone. Cada hija ocupa toda la vista; al soltar, se queda en la página más cercana
 * (o en la siguiente si el gesto fue rápido).
 */
class HomePager(context: Context) : ViewGroup(context) {

    var current = 0
        private set
    /** Se llama al cambiar de página y al empezar o acabar de deslizar. */
    var onPageChanged: ((Int) -> Unit)? = null
    var onScrolling: ((Boolean) -> Unit)? = null
    /** Deslizar hacia abajo (abre el buscador). Sin asignar, el gesto no hace nada. */
    var onSwipeDown: (() -> Unit)? = null
    /** Si se puede abrir el buscador deslizando en la página actual (no en las que se desplazan). */
    var swipeDownAllowed: () -> Boolean = { true }

    private val slop = ViewConfiguration.get(context).scaledTouchSlop
    private val minFling = ViewConfiguration.get(context).scaledMinimumFlingVelocity * 4
    private var downX = 0f
    private var downY = 0f
    private var startScroll = 0
    private var dragging = false
    private var swiped = false
    private var velocity: VelocityTracker? = null
    private var animator: ValueAnimator? = null

    val pageCount get() = childCount

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val w = MeasureSpec.getSize(widthMeasureSpec)
        val h = MeasureSpec.getSize(heightMeasureSpec)
        for (i in 0 until childCount) {
            getChildAt(i).measure(
                MeasureSpec.makeMeasureSpec(w, MeasureSpec.EXACTLY),
                MeasureSpec.makeMeasureSpec(h, MeasureSpec.EXACTLY),
            )
        }
        setMeasuredDimension(w, h)
    }

    override fun onLayout(changed: Boolean, l: Int, t: Int, r: Int, b: Int) {
        val w = r - l
        for (i in 0 until childCount) getChildAt(i).layout(i * w, 0, (i + 1) * w, b - t)
        if (!dragging && animator?.isRunning != true) scrollTo(current * w, 0)
    }

    override fun onInterceptTouchEvent(ev: MotionEvent): Boolean {
        when (ev.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                downX = ev.x; downY = ev.y
                startScroll = scrollX
                dragging = false
                swiped = false
                animator?.cancel()
                velocity = VelocityTracker.obtain().apply { addMovement(ev) }
            }
            MotionEvent.ACTION_MOVE -> {
                velocity?.addMovement(ev)
                val dx = abs(ev.x - downX)
                if (childCount > 1 && dx > slop && dx > abs(ev.y - downY) * 1.2f) {
                    startDrag()
                    return true
                }
                if (checkSwipeDown(ev)) return true
            }
        }
        return false
    }

    private fun checkSwipeDown(ev: MotionEvent): Boolean {
        val dy = ev.y - downY
        if (swiped || onSwipeDown == null || !swipeDownAllowed() || dy < slop * 2 || dy < abs(ev.x - downX) * 1.5f) return false
        swiped = true
        parent?.requestDisallowInterceptTouchEvent(true)
        onSwipeDown?.invoke()
        return true
    }

    private fun startDrag() {
        dragging = true
        parent?.requestDisallowInterceptTouchEvent(true)
        onScrolling?.invoke(true)
    }

    override fun onTouchEvent(ev: MotionEvent): Boolean {
        velocity?.addMovement(ev)
        when (ev.actionMasked) {
            MotionEvent.ACTION_DOWN -> return true
            MotionEvent.ACTION_MOVE -> {
                if (swiped || (!dragging && checkSwipeDown(ev))) return true
                if (!dragging && abs(ev.x - downX) > slop) startDrag()
                if (dragging) {
                    val max = (childCount - 1) * width
                    var x = startScroll - (ev.x - downX)
                    // Resistencia al pasar del principio o del final.
                    if (x < 0) x /= 3 else if (x > max) x = max + (x - max) / 3
                    scrollTo(x.roundToInt(), 0)
                }
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                if (dragging) {
                    velocity?.computeCurrentVelocity(1000)
                    val vx = velocity?.xVelocity ?: 0f
                    val target = when {
                        vx < -minFling -> current + 1
                        vx > minFling -> current - 1
                        else -> (scrollX.toFloat() / width).roundToInt()
                    }
                    goTo(target)
                }
                dragging = false
                velocity?.recycle()
                velocity = null
            }
        }
        return true
    }

    fun goTo(page: Int, animate: Boolean = true) {
        val target = page.coerceIn(0, maxOf(0, childCount - 1))
        val changed = target != current
        current = target
        animator?.cancel()
        if (!animate || width == 0) {
            scrollTo(target * width, 0)
            onScrolling?.invoke(false)
        } else {
            animator = ValueAnimator.ofInt(scrollX, target * width).apply {
                duration = 320
                interpolator = DecelerateInterpolator(2f)
                addUpdateListener { scrollTo(it.animatedValue as Int, 0) }
                addListener(object : android.animation.AnimatorListenerAdapter() {
                    override fun onAnimationEnd(animation: android.animation.Animator) {
                        onScrolling?.invoke(false)
                    }
                })
                start()
            }
        }
        if (changed) onPageChanged?.invoke(target)
    }

    /** Pone las páginas nuevas sin moverse de la actual (si sigue existiendo). */
    fun setPages(pages: List<View>) {
        removeAllViews()
        pages.forEach { addView(it) }
        current = current.coerceIn(0, maxOf(0, pages.size - 1))
        requestLayout()
    }
}

/**
 * Iconos con la forma del iPhone: cuadrado de esquinas muy redondeadas. Los iconos
 * adaptables de Android se recortan a esa forma; los antiguos van sobre fondo blanco.
 */
object HomeIcons {

    fun shape(size: Float): Path = Path().apply {
        addRoundRect(RectF(0f, 0f, size, size), size * 0.225f, size * 0.225f, Path.Direction.CW)
    }

    /**
     * Iconos que no son adaptables (en HyperOS, casi todos: el sistema los da ya dibujados
     * con su forma). Se recorta el margen transparente; si lo que queda es una baldosa
     * (esquinas rellenas), se amplía hasta llenar la forma, con su propio color de fondo
     * detrás de las esquinas. Si es un dibujo suelto (redondo, con huecos), va sobre blanco.
     */
    private fun drawLegacy(canvas: Canvas, icon: android.graphics.drawable.Drawable, sizePx: Int) {
        val n = 192
        val src = Bitmap.createBitmap(n, n, Bitmap.Config.ARGB_8888)
        icon.setBounds(0, 0, n, n)
        icon.draw(Canvas(src))
        val px = IntArray(n * n).also { src.getPixels(it, 0, n, 0, 0, n, n) }
        fun a(x: Int, y: Int) = px[y * n + x] ushr 24
        var l = n; var t = n; var r = -1; var b = -1
        for (y in 0 until n) for (x in 0 until n) if (a(x, y) > 24) {
            if (x < l) l = x; if (x > r) r = x; if (y < t) t = y; if (y > b) b = y
        }
        val s = sizePx.toFloat()
        if (r < l || b < t) { canvas.drawColor(Color.WHITE); return }
        val w = r - l + 1; val h = b - t + 1
        // Puntos un 12 % hacia dentro de cada esquina: en una baldosa están rellenos, en un círculo no.
        val ix = (w * 0.12f).roundToInt(); val iy = (h * 0.12f).roundToInt()
        val tile = abs(w - h) < n / 12 && listOf(l + ix to t + iy, r - ix to t + iy, l + ix to b - iy, r - ix to b - iy)
            .all { (x, y) -> a(x, y) > 200 }
        val dst: RectF
        if (tile) {
            // Fondo con el color del borde de la baldosa, por si sus esquinas son más redondas que las nuestras.
            canvas.drawColor(px[(t + h / 2) * n + l + 3] or (0xFF shl 24))
            val over = s * 0.04f
            dst = RectF(-over, -over, s + over, s + over)
        } else {
            canvas.drawColor(Color.WHITE)
            val pad = s * 0.1f
            val scale = (s - 2 * pad) / maxOf(w, h)
            val dw = w * scale; val dh = h * scale
            dst = RectF((s - dw) / 2, (s - dh) / 2, (s + dw) / 2, (s + dh) / 2)
        }
        canvas.drawBitmap(src, android.graphics.Rect(l, t, r + 1, b + 1), dst,
            Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG))
        src.recycle()
    }

    fun original(context: Context, component: ComponentName, sizePx: Int): Bitmap {
        val icon = try {
            context.packageManager.getActivityIcon(component)
        } catch (e: Exception) {
            context.packageManager.defaultActivityIcon
        }
        val bmp = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        val s = sizePx.toFloat()
        canvas.clipPath(shape(s))
        if (icon is AdaptiveIconDrawable) {
            // La capa mide 108 y se ve el centro (72): se amplía para que llene la forma.
            val extra = (s * 0.25f).roundToInt()
            listOf(icon.background, icon.foreground).forEach { layer ->
                layer?.setBounds(-extra, -extra, sizePx + extra, sizePx + extra)
                layer?.draw(canvas)
            }
        } else {
            drawLegacy(canvas, icon, sizePx)
        }
        // Borde muy fino, para que los iconos blancos no se pierdan en fondos claros.
        canvas.drawPath(shape(s), Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = s * 0.012f
            color = 0x1A000000
        })
        return bmp
    }
}
