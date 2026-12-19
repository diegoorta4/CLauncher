package com.clauncher

import android.animation.ValueAnimator
import android.app.Activity
import android.app.Dialog
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.drawable.ColorDrawable
import android.os.Build
import android.view.Gravity
import android.view.HapticFeedbackConstants
import android.view.KeyEvent
import android.view.View
import android.view.ViewGroup
import android.view.Window
import android.view.WindowManager
import android.view.animation.DecelerateInterpolator
import android.view.animation.OvershootInterpolator
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.window.OnBackInvokedDispatcher

/**
 * Piezas al estilo de iOS: menú desplegable, interruptor y pantalla de ajustes
 * agrupada. Solo con vistas del sistema, sin librerías.
 */
object Ios {
    const val MENU_BG = 0xF0232326.toInt()        // menú: gris muy oscuro, casi opaco
    const val SHEET_BG = Color.BLACK              // fondo de Configuración
    const val GROUP_BG = 0xFF1C1C1E.toInt()       // tarjetas de Configuración
    const val ICON_TILE = 0xFF2C2C2E.toInt()      // cuadradito del icono de cada fila
    const val HAIRLINE = 0x2EFFFFFF
    const val SWITCH_ON = 0xFF34C759.toInt()      // verde de los interruptores
    const val SWITCH_OFF = 0x3DFFFFFF
    const val DESTRUCTIVE = 0xFFFF453A.toInt()     // rojo de iOS en modo oscuro
}

/** Opción de menú; [destructive] la pinta en rojo, como «Eliminar app» en iOS. */
class MenuItem(val label: String, val icon: Int, val destructive: Boolean = false, val action: () -> Unit)

/**
 * Menú desplegable bajo [anchor] (o encima, si abajo no cabe): texto a la
 * izquierda, icono a la derecha, como los menús del iPhone.
 */
fun Activity.showIosMenu(anchor: View, items: List<MenuItem>) {
    val dialog = Dialog(this)
    dialog.requestWindowFeature(Window.FEATURE_NO_TITLE)

    val card = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        background = rounded(Ios.MENU_BG, 14, Ui.GLASS_BORDER)
        clipToOutline = true
        elevation = dpf(12f)
    }
    items.forEachIndexed { i, item ->
        if (i > 0) card.addView(View(this).apply { setBackgroundColor(Ios.HAIRLINE) },
            LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, maxOf(1, dp(1) / 2)))
        card.addView(LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(16), 0, dp(16), 0)
            background = pressable()
            addView(TextView(context).apply {
                text = item.label
                textStyle(16f, 400, if (item.destructive) Ios.DESTRUCTIVE else Ui.TEXT)
                maxLines = 1
            }, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
            addView(ImageView(context).apply {
                setImageResource(item.icon)
                imageAlpha = 230
                if (item.destructive) setColorFilter(Ios.DESTRUCTIVE)
            }, LinearLayout.LayoutParams(dp(20), dp(20)))
            setOnClickListener {
                dialog.dismiss()
                item.action()
            }
        }, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(46)))
    }
    // Margen alrededor para que se vea la sombra.
    val frame = FrameLayout(this).apply {
        setPadding(dp(12), dp(4), dp(12), dp(16))
        addView(card, FrameLayout.LayoutParams(dp(240), ViewGroup.LayoutParams.WRAP_CONTENT))
    }
    dialog.setContentView(frame)

    val loc = IntArray(2)
    anchor.getLocationOnScreen(loc)
    val menuHeight = items.size * dp(46) + dp(20)
    val screenH = resources.displayMetrics.heightPixels
    val below = loc[1] + anchor.height + dp(6)
    val above = loc[1] - menuHeight - dp(6) + dp(16)
    val openUp = below + menuHeight > screenH - dp(24) && above > 0
    dialog.window?.apply {
        setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
        addFlags(WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or WindowManager.LayoutParams.FLAG_DIM_BEHIND)
        setWindowAnimations(0)
        val screenW = resources.displayMetrics.widthPixels
        attributes = attributes.apply {
            gravity = Gravity.TOP or Gravity.END
            x = screenW - (loc[0] + anchor.width) - dp(12) + dp(4)
            y = if (openUp) above else below
            width = ViewGroup.LayoutParams.WRAP_CONTENT
            height = ViewGroup.LayoutParams.WRAP_CONTENT
            dimAmount = 0.35f
        }
        // Difumina lo de detrás, como iOS (en móviles que lo permiten, Android 12+).
        if (Build.VERSION.SDK_INT >= 31) {
            addFlags(WindowManager.LayoutParams.FLAG_BLUR_BEHIND)
            attributes = attributes.apply { blurBehindRadius = dp(18) }
        }
    }

    // Se abre creciendo desde la esquina del botón.
    card.alpha = 0f
    card.scaleX = 0.8f
    card.scaleY = 0.8f
    card.post {
        card.pivotX = card.width.toFloat()
        card.pivotY = if (openUp) card.height.toFloat() else 0f
        card.animate().alpha(1f).scaleX(1f).scaleY(1f).setDuration(220)
            .setInterpolator(OvershootInterpolator(0.8f)).start()
    }
    dialog.show()
}

/** Interruptor redondo verde, como el de iOS. */
class IosSwitch(context: Context, checked: Boolean, private val onChange: (Boolean) -> Unit) : View(context) {

    var isOn = checked
        private set
    private var position = if (checked) 1f else 0f   // 0 = apagado, 1 = encendido
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val rect = RectF()

    init {
        isClickable = true
        contentDescription = ""
        setOnClickListener { toggle() }
    }

    fun toggle() {
        isOn = !isOn
        performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
        ValueAnimator.ofFloat(position, if (isOn) 1f else 0f).apply {
            duration = 180
            interpolator = DecelerateInterpolator()
            addUpdateListener { position = it.animatedValue as Float; invalidate() }
            start()
        }
        onChange(isOn)
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) =
        setMeasuredDimension(context.dp(51), context.dp(31))

    override fun onDraw(canvas: Canvas) {
        val w = width.toFloat()
        val h = height.toFloat()
        rect.set(0f, 0f, w, h)
        paint.color = blend(Ios.SWITCH_OFF, Ios.SWITCH_ON, position)
        canvas.drawRoundRect(rect, h / 2, h / 2, paint)
        val r = h / 2 - context.dpf(2f)
        val cx = h / 2 + (w - h) * position
        paint.color = Color.WHITE
        canvas.drawCircle(cx, h / 2, r, paint)
    }

    private fun blend(a: Int, b: Int, t: Float): Int = Color.argb(
        (Color.alpha(a) + (Color.alpha(b) - Color.alpha(a)) * t).toInt(),
        (Color.red(a) + (Color.red(b) - Color.red(a)) * t).toInt(),
        (Color.green(a) + (Color.green(b) - Color.green(a)) * t).toInt(),
        (Color.blue(a) + (Color.blue(b) - Color.blue(a)) * t).toInt(),
    )
}

/**
 * Pantalla de ajustes a pantalla completa con páginas, como Ajustes del iPhone:
 * título grande, grupos en tarjetas, «›» para entrar y «‹» para volver.
 */
class IosSettings(private val activity: Activity) {

    private val dialog = Dialog(activity, android.R.style.Theme_DeviceDefault_NoActionBar)
    private val host = FrameLayout(activity).apply { setBackgroundColor(Ios.SHEET_BG) }
    private val pages = ArrayList<Pair<String, () -> View>>()   // título y cómo construirla

    init {
        // Deja sitio a la barra de estado y a la de navegación.
        host.setOnApplyWindowInsetsListener { v, insets ->
            if (Build.VERSION.SDK_INT >= 30) {
                val bars = insets.getInsets(android.view.WindowInsets.Type.systemBars())
                v.setPadding(bars.left, bars.top, bars.right, bars.bottom)
            } else {
                @Suppress("DEPRECATION")
                v.setPadding(insets.systemWindowInsetLeft, insets.systemWindowInsetTop,
                    insets.systemWindowInsetRight, insets.systemWindowInsetBottom)
            }
            insets
        }
        dialog.setContentView(host)
        dialog.window?.apply {
            setBackgroundDrawable(ColorDrawable(Ios.SHEET_BG))
            setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
            setWindowAnimations(0)
        }
        if (Build.VERSION.SDK_INT >= 33) {
            dialog.onBackInvokedDispatcher.registerOnBackInvokedCallback(
                OnBackInvokedDispatcher.PRIORITY_DEFAULT
            ) { back() }
        }
        dialog.setOnKeyListener { _, keyCode, event ->
            if (keyCode == KeyEvent.KEYCODE_BACK && event.action == KeyEvent.ACTION_UP) {
                back(); true
            } else keyCode == KeyEvent.KEYCODE_BACK
        }
    }

    /** Abre una página nueva encima; la primera abre la pantalla. */
    fun push(title: String, build: (Page) -> Unit) {
        val content: () -> View = { Page(title).also(build).view() }
        pages.add(title to content)
        show(forward = true)
        if (!dialog.isShowing) dialog.show()
    }

    /** Vuelve a dibujar la página actual (por ejemplo, tras cambiar un valor). */
    fun refresh() {
        val current = pages.lastOrNull() ?: return
        host.removeAllViews()
        host.addView(current.second())
    }

    fun dismiss() = dialog.dismiss()

    fun back() {
        if (pages.size <= 1) {
            dialog.dismiss()
            return
        }
        pages.removeAt(pages.size - 1)
        show(forward = false)
    }

    private fun show(forward: Boolean) {
        val old = host.getChildAt(0)
        val new = pages.last().second()
        host.addView(new)
        if (old == null) return
        val w = host.width.toFloat().takeIf { it > 0 } ?: activity.resources.displayMetrics.widthPixels.toFloat()
        new.translationX = if (forward) w else -w * 0.3f
        new.animate().translationX(0f).setDuration(260).setInterpolator(DecelerateInterpolator(2f)).start()
        old.animate().translationX(if (forward) -w * 0.3f else w).setDuration(260)
            .setInterpolator(DecelerateInterpolator(2f))
            .withEndAction { host.removeView(old) }.start()
    }

    inner class Page(private val title: String) {
        private val list = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(activity.dp(16), 0, activity.dp(16), activity.dp(32))
        }
        private var group: LinearLayout? = null

        /** Barra fija abajo (por ejemplo, acciones de una selección). */
        var bottom: View? = null

        /** Empieza un grupo (tarjeta); [header] es el título pequeño de encima. */
        fun group(header: String? = null) {
            header?.let {
                list.addView(TextView(activity).apply {
                    text = it.uppercase()
                    activity.run { textStyle(13f, 400, Ui.TEXT_TERTIARY) }
                    letterSpacing = 0.03f
                    setPadding(activity.dp(16), activity.dp(24), activity.dp(16), activity.dp(7))
                })
            }
            group = LinearLayout(activity).apply {
                orientation = LinearLayout.VERTICAL
                background = activity.rounded(Ios.GROUP_BG, 12)
                clipToOutline = true
            }
            list.addView(group, LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { if (header == null) topMargin = activity.dp(20) })
        }

        /** Una vista cualquiera dentro del grupo actual. */
        fun add(view: View) {
            val g = group ?: run { group(); group!! }
            g.addView(view)
        }

        /** Texto gris pequeño debajo del grupo. */
        fun footer(text: String) {
            list.addView(TextView(activity).apply {
                this.text = text
                activity.run { textStyle(13f, 400, Ui.TEXT_TERTIARY) }
                setLineSpacing(0f, 1.15f)
                setPadding(activity.dp(16), activity.dp(7), activity.dp(16), 0)
            })
        }

        /** Fila que lleva a otra página: icono, texto, valor y «›». */
        fun nav(label: String, icon: Int? = null, value: String? = null, onClick: () -> Unit) =
            addRow(label, icon) { row ->
                value?.let {
                    row.addView(TextView(activity).apply {
                        text = it
                        activity.run { textStyle(16f, 400, Ui.TEXT_TERTIARY) }
                        maxLines = 1
                    })
                }
                row.addView(ImageView(activity).apply {
                    setImageResource(R.drawable.ic_chevron)
                    imageAlpha = 90
                }, LinearLayout.LayoutParams(activity.dp(16), activity.dp(16)).apply { marginStart = activity.dp(8) })
                row.setOnClickListener { onClick() }
            }

        /** Fila con interruptor. */
        fun toggle(label: String, icon: Int? = null, checked: Boolean, onChange: (Boolean) -> Unit) =
            addRow(label, icon) { row ->
                val sw = IosSwitch(activity, checked, onChange)
                row.addView(sw)
                row.setOnClickListener { sw.toggle() }
            }

        /** Fila elegible de una lista, con ✓ si es la elegida. */
        fun choice(label: String, selected: Boolean, onClick: () -> Unit) =
            addRow(label, null) { row ->
                if (selected) row.addView(ImageView(activity).apply {
                    setImageResource(R.drawable.ic_check)
                }, LinearLayout.LayoutParams(activity.dp(20), activity.dp(20)))
                row.setOnClickListener { onClick() }
            }

        private fun addRow(label: String, icon: Int?, end: (LinearLayout) -> Unit) {
            val g = group ?: run { group(); group!! }
            if (g.childCount > 0) {
                // Línea fina que empieza donde el texto, como en iOS.
                g.addView(View(activity).apply { setBackgroundColor(Ios.HAIRLINE) },
                    LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, maxOf(1, activity.dp(1) / 2))
                        .apply { marginStart = activity.dp(if (icon != null) 58 else 16) })
            }
            val row = LinearLayout(activity).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding(activity.dp(16), 0, activity.dp(14), 0)
                minimumHeight = activity.dp(50)
                background = pressable()
            }
            icon?.let {
                row.addView(ImageView(activity).apply {
                    setImageResource(it)
                    background = activity.rounded(Ios.ICON_TILE, 7)
                    setPadding(activity.dp(5), activity.dp(5), activity.dp(5), activity.dp(5))
                }, LinearLayout.LayoutParams(activity.dp(29), activity.dp(29)).apply { marginEnd = activity.dp(13) })
            }
            row.addView(TextView(activity).apply {
                text = label
                activity.run { textStyle(16f, 400) }
                setPadding(0, activity.dp(12), activity.dp(8), activity.dp(12))
            }, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
            end(row)
            g.addView(row)
        }

        fun view(): View {
            val back = if (pages.size > 1) LinearLayout(activity).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding(activity.dp(8), 0, activity.dp(12), 0)
                addView(ImageView(activity).apply { setImageResource(R.drawable.ic_back) },
                    LinearLayout.LayoutParams(activity.dp(22), activity.dp(22)))
                addView(TextView(activity).apply {
                    text = pages[pages.size - 2].first
                    activity.run { textStyle(17f, 400) }
                })
                setOnClickListener { back() }
            } else TextView(activity).apply {
                text = activity.getString(R.string.done)
                activity.run { textStyle(17f, 600) }
                gravity = Gravity.CENTER_VERTICAL
                setPadding(activity.dp(16), 0, activity.dp(16), 0)
                setOnClickListener { back() }
            }
            val bar = FrameLayout(activity).apply {
                addView(back, FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, activity.dp(44),
                    if (pages.size > 1) Gravity.START else Gravity.END
                ))
            }
            val big = TextView(activity).apply {
                text = title
                activity.run { textStyle(32f, 600) }
                setPadding(activity.dp(20), activity.dp(4), activity.dp(20), activity.dp(4))
            }
            val column = LinearLayout(activity).apply {
                orientation = LinearLayout.VERTICAL
                addView(big)
                addView(list)
            }
            return LinearLayout(activity).apply {
                orientation = LinearLayout.VERTICAL
                setBackgroundColor(Ios.SHEET_BG)
                setPadding(0, activity.dp(8), 0, 0)
                addView(bar, ViewGroup.LayoutParams.MATCH_PARENT, activity.dp(44))
                addView(ScrollView(activity).apply {
                    isVerticalScrollBarEnabled = false
                    overScrollMode = View.OVER_SCROLL_NEVER
                    addView(column)
                }, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f))
                this@Page.bottom?.let { addView(it, ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT) }
            }
        }
    }
}
