package com.clauncher

import android.animation.ObjectAnimator
import android.animation.ValueAnimator
import android.app.Activity
import android.app.ActivityOptions
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProviderInfo
import android.app.AlertDialog
import android.content.BroadcastReceiver
import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ApplicationInfo
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.RenderEffect
import android.graphics.Shader
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.Drawable
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.text.Editable
import android.text.InputType
import android.text.TextUtils
import android.text.TextWatcher
import android.view.DragEvent
import android.view.Gravity
import android.view.HapticFeedbackConstants
import android.view.View
import android.view.ViewGroup
import android.view.WindowInsets
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import android.window.OnBackInvokedDispatcher
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Pantalla de inicio al estilo del iPhone: páginas de iconos (4 por fila) que se pasan
 * deslizando, la cápsula «Buscar» y el dock de cristal con 4 apps. Mantener pulsada
 * una app abre su menú; en «Editar pantalla de inicio» los iconos se mueven arrastrándolos.
 */
class MainActivity : Activity() {

    private lateinit var store: AppStore
    private var apps: List<AppEntry> = emptyList()
    private var usage: Map<String, Long> = emptyMap()
    private var byKey: Map<String, AppEntry> = emptyMap()
    // Icono minimalista (dibujo blanco) y original (forma de iPhone) de cada app.
    private var glyphs: Map<String, Bitmap?> = emptyMap()
    private var originals: Map<String, Bitmap> = emptyMap()

    private lateinit var root: FrameLayout
    private lateinit var home: LinearLayout
    private lateinit var pager: HomePager
    private lateinit var pill: FrameLayout
    private lateinit var pillSearch: LinearLayout
    private lateinit var pillDots: LinearLayout
    private lateinit var dock: LinearLayout
    private lateinit var doneButton: TextView
    private lateinit var searchOverlay: FrameLayout
    private lateinit var searchField: EditText
    private lateinit var searchResults: LinearLayout

    private var pageKeys: List<List<String>> = emptyList()
    private var rows = 0  // se calcula al medir la pantalla
    private var editMode = false
    private var searching = false
    private var insetTop = 0
    private var insetBottom = 0
    private val handler = Handler(Looper.getMainLooper())

    private val columns = 4

    private companion object {
        const val REQ_WIDGET_BIND = 11
        const val REQ_WIDGET_CONFIG = 12
    }
    private val iconPx by lazy {
        val w = resources.configuration.screenWidthDp
        dp(minOf(64, (w * 0.155f).roundToInt()))
    }
    private val cellHeight by lazy { iconPx + dp(40) }
    private val dockHeight by lazy { iconPx + dp(18) }
    private var dockGlass: android.app.Dialog? = null
    private var folders: Map<String, Folder> = emptyMap()
    private var openFolderId: String? = null
    private var folderOverlay: FrameLayout? = null
    private var hoverCell: View? = null
    // Páginas: 0 = widgets, 1…homeCount = inicio, la última = biblioteca de apps.
    private var homeCount = 1
    private var placedFirstPage = false
    private val widgetHost by lazy { WidgetHost(applicationContext) }
    private val widgetManager by lazy { AppWidgetManager.getInstance(this) }
    private var widgetPage: View? = null
    private var pendingWidgetId = -1
    private var appCategory: Map<String, Int> = emptyMap()
    private var installTime: Map<String, Long> = emptyMap()
    private var launchedApp = false
    private var pendingWidgetTarget = -1   // -1: página de widgets; si no, página del inicio
    // Posición (columna, fila) de cada pieza y su vista, por página del inicio.
    private var pageLayouts: List<Map<String, Pair<Int, Int>>> = emptyList()
    private var pageCellViews: List<Map<String, View>> = emptyList()

    private val packageReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) = loadApps()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        store = AppStore(this)
        setupWindow()
        setContentView(buildLayout())

        registerReceiver(packageReceiver, IntentFilter().apply {
            addAction(Intent.ACTION_PACKAGE_ADDED)
            addAction(Intent.ACTION_PACKAGE_REMOVED)
            addAction(Intent.ACTION_PACKAGE_CHANGED)
            addDataScheme("package")
        })
        if (Build.VERSION.SDK_INT >= 33) {
            onBackInvokedDispatcher.registerOnBackInvokedCallback(
                OnBackInvokedDispatcher.PRIORITY_DEFAULT
            ) { goBack() }
        }
        loadApps()
        // Hasta que la ventana de cristal está puesta, el dock lleva su propio cristal.
        dock.background = glass(dockHeight * 0.42f)
        dock.addOnLayoutChangeListener { _, _, _, _, _, _, _, _, _ ->
            if (dockGlass == null) dock.post { showDockGlass() } else placeDockGlass()
        }
    }

    /**
     * Cristal del dock: una ventanita detrás de la pantalla de inicio, justo bajo el dock.
     * Android (12 o posterior, si el móvil lo permite) difumina lo que tiene detrás, el fondo
     * de pantalla, como el cristal del iPhone; los iconos siguen en el inicio, encima.
     */
    private fun showDockGlass() {
        if (isFinishing || isDestroyed || dock.width == 0) return
        val d = dockGlass ?: android.app.Dialog(this).apply {
            requestWindowFeature(android.view.Window.FEATURE_NO_TITLE)
            setContentView(View(context))
            setCancelable(false)
            window?.apply {
                setBackgroundDrawable(glass(dockHeight * 0.42f))
                clearFlags(android.view.WindowManager.LayoutParams.FLAG_DIM_BEHIND)
                addFlags(
                    android.view.WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                        android.view.WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE
                )
                setWindowAnimations(0)
                attributes = attributes.apply {
                    // Ventana «media»: se dibuja detrás de la ventana del inicio.
                    type = android.view.WindowManager.LayoutParams.TYPE_APPLICATION_MEDIA
                    token = this@MainActivity.window.decorView.windowToken
                }
                if (Build.VERSION.SDK_INT >= 31) setBackgroundBlurRadius(dp(12))
            }
            dockGlass = this
        }
        placeDockGlass()
        if (!searching) d.show()
        dock.background = null
    }

    private fun placeDockGlass() {
        val w = dockGlass?.window ?: return
        val loc = IntArray(2).also { dock.getLocationOnScreen(it) }
        w.setGravity(Gravity.TOP or Gravity.START)
        w.setLayout(dock.width, dock.height)
        w.attributes = w.attributes.apply {
            if (Build.VERSION.SDK_INT >= 30) fitInsetsTypes = 0
            x = loc[0]; y = loc[1]
        }
    }

    override fun onStart() {
        super.onStart()
        try { widgetHost.startListening() } catch (e: Exception) {}
    }

    override fun onStop() {
        super.onStop()
        try { widgetHost.stopListening() } catch (e: Exception) {}
    }

    /** Al volver de una app: el inicio se acerca un poco, como en el iPhone. */
    override fun onRestart() {
        super.onRestart()
        if (!launchedApp) return
        launchedApp = false
        dockGlass?.hide()
        home.scaleX = 1.07f; home.scaleY = 1.07f; home.alpha = 0.3f
        home.animate().scaleX(1f).scaleY(1f).alpha(1f).setDuration(320)
            .setInterpolator(android.view.animation.DecelerateInterpolator(2f))
            .withEndAction { if (!searching && folderOverlay == null) dockGlass?.show() }
            .start()
    }

    @Deprecated("Resultado de permitir o configurar un widget")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        val id = pendingWidgetId
        if (id == -1) return
        when (requestCode) {
            REQ_WIDGET_BIND -> if (resultCode == RESULT_OK) {
                widgetManager.getAppWidgetInfo(id)?.let { configureWidget(id, it) } ?: cancelWidget(id)
            } else cancelWidget(id)
            REQ_WIDGET_CONFIG -> if (resultCode == RESULT_OK) finishAddWidget(id) else cancelWidget(id)
        }
    }

    override fun onDestroy() {
        dockGlass?.dismiss()
        unregisterReceiver(packageReceiver)
        super.onDestroy()
    }

    @Deprecated("Solo para Android 12 o anterior")
    override fun onBackPressed() = goBack()

    // Pulsar inicio estando ya en el lanzador: cerrar lo abierto o volver a la primera página.
    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        when {
            searching -> closeSearch()
            folderOverlay != null -> closeFolder()
            editMode -> setEditMode(false)
            else -> pager.goTo(1)
        }
    }

    private fun goBack() {
        when {
            searching -> closeSearch()
            folderOverlay != null -> closeFolder()
            editMode -> setEditMode(false)
            else -> pager.goTo(1)
        }
    }

    @Suppress("DEPRECATION")
    private fun setupWindow() {
        window.statusBarColor = Color.TRANSPARENT
        window.navigationBarColor = Color.TRANSPARENT
        if (Build.VERSION.SDK_INT >= 30) {
            window.setDecorFitsSystemWindows(false)
        } else {
            window.decorView.systemUiVisibility = View.SYSTEM_UI_FLAG_LAYOUT_STABLE or
                View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN or
                View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
        }
    }

    // ---------- Construcción de la pantalla ----------

    private fun buildLayout(): View {
        pager = HomePager(this).apply {
            onPageChanged = { updateDots() }
            onScrolling = { scrolling -> showDots(scrolling) }
            onSwipeDown = { if (!editMode && folderOverlay == null) openSearch() }
            swipeDownAllowed = { current in 1..homeCount }
        }
        // Al soltar un icono arrastrado sobre una página, o al acercarlo al borde.
        pager.setOnDragListener { _, e -> onPagerDrag(e) }
        pager.addOnLayoutChangeListener { _, _, top, _, bottom, _, oldTop, _, oldBottom ->
            val newRows = maxOf(3, (bottom - top - dp(12)) / cellHeight)
            // Con el teclado abierto la pantalla encoge: no se recolocan las apps.
            if (!searching && (newRows != rows || (oldBottom - oldTop) == 0)) {
                rows = newRows
                pager.post { refresh() }
            }
        }

        // Cápsula «Buscar»; mientras se pasan páginas enseña los puntos de página.
        pillSearch = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            setPadding(dp(14), 0, dp(16), 0)
            addView(ImageView(context).apply {
                setImageResource(R.drawable.ic_search)
                imageAlpha = 230
            }, LinearLayout.LayoutParams(dp(13), dp(13)).apply { marginEnd = dp(6) })
            addView(TextView(context).apply {
                text = getString(R.string.search_pill)
                textStyle(13f, 500)
            })
        }
        pillDots = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            setPadding(dp(12), 0, dp(12), 0)
            alpha = 0f
        }
        pill = FrameLayout(this).apply {
            background = glass(dpf(14f))
            addView(pillSearch, FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, dp(28), Gravity.CENTER))
            addView(pillDots, FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, dp(28), Gravity.CENTER))
            setOnClickListener { if (editMode) setEditMode(false) else openSearch() }
        }

        dock = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            setPadding(dp(4), dp(9), dp(4), dp(9))
            setOnDragListener { _, e -> onDockDrag(e) }
        }

        home = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            addView(pager, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f))
            addView(pill, LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { gravity = Gravity.CENTER_HORIZONTAL; bottomMargin = dp(14) })
            addView(dock, LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dockHeight
            ).apply { setMargins(dp(10), 0, dp(10), dp(6)) })
        }

        doneButton = TextView(this).apply {
            text = getString(R.string.done)
            textStyle(15f, 600)
            gravity = Gravity.CENTER
            setPadding(dp(22), 0, dp(22), 0)
            visibility = View.GONE
        }
        pill.addView(doneButton, FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, dp(30), Gravity.CENTER))

        searchOverlay = buildSearch()

        root = FrameLayout(this).apply {
            addView(home, ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
            addView(searchOverlay, ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
            setOnApplyWindowInsetsListener { _, insets -> applyInsets(insets) }
        }
        return root
    }

    @Suppress("DEPRECATION")
    private fun applyInsets(insets: WindowInsets): WindowInsets {
        val top: Int
        val bottom: Int
        var ime = 0
        if (Build.VERSION.SDK_INT >= 30) {
            val bars = insets.getInsets(WindowInsets.Type.systemBars())
            top = bars.top
            bottom = bars.bottom
            ime = insets.getInsets(WindowInsets.Type.ime()).bottom
        } else {
            top = insets.systemWindowInsetTop
            bottom = insets.systemWindowInsetBottom
        }
        insetTop = top
        insetBottom = bottom
        home.setPadding(0, top + dp(10), 0, bottom)
        searchOverlay.setPadding(0, top, 0, maxOf(bottom, ime))
        return insets
    }

    /** Vuelve a pintar las páginas y el dock. */
    private fun refresh() {
        if (apps.isEmpty() || rows == 0) return
        folders = store.folders()
        val pages = store.homePages(apps, columns, rows, ::widgetExists).toMutableList()
        // En modo edición, una página vacía al final para poder llevar iconos a ella.
        if (editMode && pages.last().isNotEmpty()) pages.add(emptyList())
        pageKeys = pages
        homeCount = pages.size
        pageLayouts = pages.map { layoutGrid(it, columns, rows).first }
        val cellViews = pages.map { HashMap<String, View>() }
        pageCellViews = cellViews
        val widgets = widgetPage ?: buildWidgetPage().also { widgetPage = it }
        pager.setPages(listOf(widgets) + pages.indices.map { i -> buildPage(i, cellViews[i]) } + buildLibraryPage())
        if (!placedFirstPage) {
            placedFirstPage = true
            pager.goTo(1, animate = false)
        }
        fillDock()
        updateDots()
        openFolderId?.let { openFolder(it, animate = false) }
    }

    private val colWidth get() = ((if (pager.width > 0) pager.width else resources.displayMetrics.widthPixels) - dp(28)) / columns.toFloat()

    /** Página del inicio: cada pieza en su sitio de la cuadrícula; los widgets ocupan varias casillas. */
    private fun buildPage(pageIndex: Int, views: MutableMap<String, View>): View {
        val grid = FrameLayout(this)
        val colW = colWidth
        pageLayouts[pageIndex].forEach { (key, pos) ->
            val (c, r) = spanOf(key).let { (c, r) -> c.coerceIn(1, columns) to r.coerceIn(1, rows) }
            val view = when {
                isWidgetKey(key) -> homeWidgetCell(key, pageIndex, c, r)
                isFolderKey(key) -> folders[key.removePrefix(FOLDER_PREFIX)]?.let { folderCell(it, pageIndex) }
                else -> byKey[key]?.let { appCell(it, pageIndex) }
            } ?: return@forEach
            views[key] = view
            grid.addView(view, FrameLayout.LayoutParams((c * colW).roundToInt(), r * cellHeight).apply {
                leftMargin = (dp(14) + pos.first * colW).roundToInt()
                topMargin = dp(6) + pos.second * cellHeight
            })
        }
        // Mantener pulsado un hueco vacío: menú de la pantalla de inicio.
        grid.setOnLongClickListener {
            it.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
            showHomeMenu(it)
            true
        }
        return grid
    }

    /** Pieza de la cuadrícula que hay en la casilla (columna, fila) de una página. */
    private fun keyAt(page: Int, col: Int, row: Int): String? =
        pageLayouts.getOrNull(page)?.entries?.firstOrNull { (key, pos) ->
            val (c, r) = spanOf(key)
            col in pos.first until pos.first + c && row in pos.second until pos.second + r
        }?.key

    private fun widgetExists(id: Int) = try { widgetManager.getAppWidgetInfo(id) != null } catch (e: Exception) { false }

    /** Casillas que ocupa un widget en la cuadrícula del inicio (como mucho, 4 de ancho y 4 de alto). */
    private fun widgetSpan(info: AppWidgetProviderInfo): Pair<Int, Int> {
        val d = resources.displayMetrics.density
        val cols = if (Build.VERSION.SDK_INT >= 31 && info.targetCellWidth > 0) info.targetCellWidth
        else kotlin.math.ceil(info.minWidth / colWidth.toDouble()).toInt()
        val rws = if (Build.VERSION.SDK_INT >= 31 && info.targetCellHeight > 0) info.targetCellHeight
        else kotlin.math.ceil(info.minHeight / (cellHeight - 14 * d).toDouble()).toInt()
        return cols.coerceIn(1, columns) to rws.coerceIn(1, minOf(4, maxOf(1, rows)))
    }

    /** Widget en una página del inicio, en una tarjeta de cristal alineada con los iconos. */
    private fun homeWidgetCell(key: String, pageIndex: Int, c: Int, r: Int): View? {
        val id = widgetIdOf(key) ?: return null
        val info = try { widgetManager.getAppWidgetInfo(id) } catch (e: Exception) { null } ?: return null
        val side = ((colWidth - iconPx) / 2).roundToInt()
        val w = (c * colWidth).roundToInt() - 2 * side
        val h = r * cellHeight - dp(22)
        val card = FrameLayout(this).apply {
            background = glass(dpf(22f))
            clipToOutline = true
        }
        val hv = widgetHost.createView(applicationContext, id, info)
        (hv as? WidgetHostView)?.onLongPress = {
            if (editMode) startIconDrag(card, DragInfo(key, pageIndex, null)) else showHomeWidgetMenu(card, key)
        }
        val d = resources.displayMetrics.density
        @Suppress("DEPRECATION")
        hv.updateAppWidgetSize(null, (w / d).toInt(), (h / d).toInt(), (w / d).toInt(), (h / d).toInt())
        card.addView(hv, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
        val cell = FrameLayout(this)
        cell.addView(card, FrameLayout.LayoutParams(w, h).apply { leftMargin = side; topMargin = dp(10) })
        if (editMode) {
            jiggle(card)
            cell.addView(TextView(this).apply {
                text = "−"
                textStyle(16f, 600, Color.BLACK)
                gravity = Gravity.CENTER
                includeFontPadding = false
                background = rounded(0xE6EBEBF0.toInt(), 11, 0)
                setOnClickListener { badge -> showHomeWidgetMenu(badge, key) }
            }, FrameLayout.LayoutParams(dp(22), dp(22)).apply { leftMargin = side - dp(6); topMargin = dp(4) })
        }
        return cell
    }

    private fun removeKeyFromPages(key: String) {
        val pages = mutablePages()
        pages.forEach { it.remove(key) }
        store.saveHomePages(pages.filter { it.isNotEmpty() })
    }

    private fun showHomeWidgetMenu(anchor: View, key: String) {
        val id = widgetIdOf(key) ?: return
        showIosMenu(anchor, listOfNotNull(
            if (!editMode) MenuItem(getString(R.string.edit_home), R.drawable.ic_menu_grid) { setEditMode(true) } else null,
            MenuItem(getString(R.string.widget_to_today), R.drawable.ic_menu_swap) {
                removeKeyFromPages(key)
                store.saveWidgetIds(store.widgetIds() + id)
                rebuildWidgets()
                pager.goTo(0)
            },
            MenuItem(getString(R.string.widget_remove), R.drawable.ic_menu_remove, destructive = true) {
                widgetHost.deleteAppWidgetId(id)
                removeKeyFromPages(key)
                refresh()
            },
        ))
    }

    /** Pone un widget arriba del todo en una página del inicio. */
    private fun putWidgetOnHome(id: Int, page: Int) {
        val info = widgetManager.getAppWidgetInfo(id) ?: return
        val (c, r) = widgetSpan(info)
        val pages = mutablePages().filter { it.isNotEmpty() }.toMutableList()
        while (pages.size <= page) pages.add(mutableListOf())
        pages[page].add(0, widgetKey(id, c, r))
        store.saveHomePages(pages)
        refresh()
        pager.goTo(page + 1)
    }

    /** Icono con su nombre debajo; devuelve la celda y la caja del icono (para el «−»). */
    private fun labeledCell(icon: View, label: String): Pair<LinearLayout, FrameLayout> {
        val cell = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            contentDescription = label
            setPadding(0, dp(4), 0, 0)
        }
        val box = FrameLayout(this).apply {
            addView(icon, FrameLayout.LayoutParams(iconPx, iconPx, Gravity.CENTER))
        }
        cell.addView(box, LinearLayout.LayoutParams(iconPx + dp(12), iconPx + dp(12)).apply {
            gravity = Gravity.CENTER_HORIZONTAL
        })
        cell.addView(TextView(this).apply {
            text = label
            textStyle(11.5f, 500)
            setShadowLayer(dpf(3f), 0f, dpf(1f), 0x66000000)
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
            gravity = Gravity.CENTER
            setPadding(dp(2), 0, dp(2), 0)
        }, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
            topMargin = -dp(2)
        })
        return cell to box
    }

    private fun appCell(app: AppEntry, pageIndex: Int?, folderId: String? = null): View {
        val icon = iconView(app, iconPx)
        val (cell, box) = labeledCell(icon, app.label)
        bindIcon(cell, box, icon, app, DragInfo(app.key, pageIndex, null, folderId))
        return cell
    }

    /** Toque, pulsación larga, arrastre y temblor en modo edición. */
    private fun bindIcon(view: View, box: FrameLayout, icon: View, app: AppEntry, info: DragInfo) {
        if (!editMode) {
            view.setOnClickListener {
                launch(app, icon)
                if (searching) closeSearch()
                if (info.folder != null || folderOverlay != null) closeFolder(animate = false)
            }
            view.setOnLongClickListener {
                it.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
                if (info.dock != null) showDockMenu(icon, info.dock, app) else showAppMenu(icon, app)
                true
            }
            return
        }
        jiggle(icon)
        view.setOnLongClickListener {
            it.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
            startIconDrag(icon, info)
            true
        }
        // «−» arriba a la izquierda: quitar de la pantalla de inicio o desinstalar.
        box.addView(TextView(this).apply {
            text = "−"
            textStyle(16f, 600, Color.BLACK)
            gravity = Gravity.CENTER
            includeFontPadding = false
            background = rounded(0xE6EBEBF0.toInt(), 11, 0)
            setOnClickListener { badge -> showRemoveMenu(badge, app, info) }
        }, FrameLayout.LayoutParams(dp(22), dp(22), Gravity.TOP or Gravity.START))
    }

    /** El icono de una app con la forma del iPhone: original o minimalista. */
    private fun iconView(app: AppEntry, size: Int): View {
        if (!store.homeMinimal) {
            val bmp = originals[app.key] ?: HomeIcons.original(this, app.component, size)
            return ImageView(this).apply { setImageDrawable(BitmapDrawable(resources, bmp)) }
        }
        val tile = rounded(Home.TILE, (size * 0.225f / resources.displayMetrics.density).roundToInt(), Home.GLASS_BORDER)
        val glyph = glyphs[app.key]
        return if (glyph != null) ImageView(this).apply {
            setImageDrawable(BitmapDrawable(resources, glyph).apply { setTint(Ui.TEXT) })
            scaleType = ImageView.ScaleType.FIT_CENTER
            val pad = (size * 0.24f).roundToInt()
            setPadding(pad, pad, pad, pad)
            background = tile
        } else TextView(this).apply {
            text = app.label.trim().take(1).uppercase()
            textStyle(size / resources.displayMetrics.density * 0.42f, 500)
            gravity = Gravity.CENTER
            background = tile
        }
    }

    private fun jiggle(v: View) {
        ObjectAnimator.ofFloat(v, View.ROTATION, -1.6f, 1.6f).apply {
            duration = 120L + (Math.random() * 40).toLong()
            repeatMode = ValueAnimator.REVERSE
            repeatCount = ValueAnimator.INFINITE
            startDelay = (Math.random() * 100).toLong()
            start()
        }
    }

    // ---------- Dock ----------

    private fun fillDock() {
        dock.removeAllViews()
        val slots = store.dockSlots(apps)
        slots.forEachIndexed { index, app ->
            val cell = FrameLayout(this)
            if (app != null) {
                val icon = iconView(app, iconPx)
                cell.addView(icon, FrameLayout.LayoutParams(iconPx, iconPx, Gravity.CENTER))
                cell.contentDescription = app.label
                bindIcon(cell, cell, icon, app, DragInfo(app.key, null, index))
            } else if (editMode) {
                cell.addView(emptySlot().apply { setOnClickListener { chooseDockApp(index) } },
                    FrameLayout.LayoutParams(iconPx, iconPx, Gravity.CENTER))
            } else {
                cell.setOnClickListener { chooseDockApp(index) }
            }
            dock.addView(cell, LinearLayout.LayoutParams(0, iconPx, 1f))
        }
    }

    /**
     * Cristal como el del iPhone: blanco muy transparente, algo más claro arriba, con un
     * borde fino de luz. (Un lanzador no puede difuminar el fondo de pantalla del sistema
     * solo detrás de una pieza.)
     */
    private fun glass(radius: Float, fill: Int = Home.GLASS_FILL) =
        LiquidGlassDrawable(radius, fill, dpf(1.1f))

    private fun emptySlot(): View = TextView(this).apply {
        text = "+"
        textStyle(24f, 300, Ui.TEXT_SECONDARY)
        gravity = Gravity.CENTER
        background = rounded(0, (iconPx * 0.225f / resources.displayMetrics.density).roundToInt(), 0x66FFFFFF)
        contentDescription = getString(R.string.dock_add)
    }

    // ---------- Puntos de página ----------

    private fun updateDots() {
        pillDots.removeAllViews()
        for (i in 0 until homeCount) {
            pillDots.addView(View(this).apply {
                background = rounded(if (i == pager.current - 1) Color.WHITE else 0x66FFFFFF, 4, 0)
            }, LinearLayout.LayoutParams(dp(7), dp(7)).apply { setMargins(dp(4), 0, dp(4), 0) })
        }
    }

    private fun showDots(show: Boolean) {
        if (homeCount < 2 && show) return
        pillDots.animate().alpha(if (show) 1f else 0f).setDuration(150).start()
        pillSearch.animate().alpha(if (show) 0f else 1f).setDuration(150).start()
    }

    // ---------- Modo edición y arrastre ----------

    private class DragInfo(val key: String, val page: Int?, val dock: Int?, val folder: String? = null)

    private fun setEditMode(on: Boolean) {
        if (editMode == on) return
        editMode = on
        doneButton.visibility = if (on) View.VISIBLE else View.GONE
        pillSearch.visibility = if (on) View.INVISIBLE else View.VISIBLE
        pillDots.visibility = if (on) View.INVISIBLE else View.VISIBLE
        val page = pager.current
        refresh()
        pager.goTo(minOf(page, pager.pageCount - 1), animate = false)
    }

    private fun startIconDrag(icon: View, info: DragInfo) {
        val data = ClipData.newPlainText("app", info.key)
        icon.animate().cancel()
        icon.rotation = 0f
        icon.startDragAndDrop(data, View.DragShadowBuilder(icon), info, 0)
        icon.alpha = 0.3f
    }

    private var edgeRunnable: Runnable? = null

    private fun onPagerDrag(e: DragEvent): Boolean {
        val info = e.localState as? DragInfo ?: return false
        when (e.action) {
            DragEvent.ACTION_DRAG_STARTED -> return true
            DragEvent.ACTION_DRAG_LOCATION -> {
                setHover(mergeTarget(e.x, e.y, info)?.second)
                // Cerca del borde: pasar de página tras un momento.
                val edge = dp(28)
                val dir = when {
                    e.x < edge -> -1
                    e.x > pager.width - edge -> 1
                    else -> 0
                }
                if (dir == 0) cancelEdge()
                else if (edgeRunnable == null) {
                    edgeRunnable = Runnable {
                        edgeRunnable = null
                        pager.goTo((pager.current + dir).coerceIn(1, homeCount))
                    }.also { handler.postDelayed(it, 550) }
                }
            }
            DragEvent.ACTION_DRAG_EXITED -> { cancelEdge(); setHover(null) }
            DragEvent.ACTION_DROP -> {
                cancelEdge()
                setHover(null)
                mergeTarget(e.x, e.y, info)?.let { (key, _) ->
                    mergeInto(info, key)
                    return true
                }
                val page = pager.current - 1
                if (page !in 0 until homeCount) return false
                val col = ((e.x - dp(14)) / colWidth).toInt().coerceIn(0, columns - 1)
                val row = ((e.y - dp(6)) / cellHeight).toInt().coerceIn(0, rows - 1)
                // Se pone delante de lo que haya en esa casilla, o de lo primero que venga después.
                val layout = pageLayouts.getOrNull(page).orEmpty()
                val before = keyAt(page, col, row)?.takeIf { it != info.key }
                    ?: layout.entries.filter { it.key != info.key }
                        .firstOrNull { (_, p) -> p.second * columns + p.first > row * columns + col }?.key
                moveToPage(info, page, before)
                return true
            }
            DragEvent.ACTION_DRAG_ENDED -> {
                cancelEdge()
                setHover(null)
                if (!e.result) refresh()
            }
        }
        return true
    }

    /**
     * Si se suelta sobre el centro de otro icono (no en el hueco entre dos), se juntan en
     * una carpeta, como en el iPhone. Devuelve la clave de ese icono y su celda.
     */
    private fun mergeTarget(x: Float, y: Float, info: DragInfo): Pair<String, View>? {
        if (isFolderKey(info.key) || isWidgetKey(info.key)) return null
        val colW = colWidth
        val col = ((x - dp(14)) / colW).toInt().coerceIn(0, columns - 1)
        val row = ((y - dp(6)) / cellHeight).toInt().coerceIn(0, rows - 1)
        val page = pager.current - 1
        val key = keyAt(page, col, row) ?: return null
        if (key == info.key || isWidgetKey(key)) return null
        val cx = dp(14) + (col + 0.5f) * colW
        val cy = dp(6) + row * cellHeight + dp(4) + (iconPx + dp(12)) / 2f
        if (abs(x - cx) > iconPx * 0.34f || abs(y - cy) > iconPx * 0.34f) return null
        val cell = pageCellViews.getOrNull(page)?.get(key) ?: return null
        return key to cell
    }

    /** Agranda un poco el icono sobre el que se va a soltar, para avisar de que se hará carpeta. */
    private fun setHover(cell: View?) {
        if (cell === hoverCell) return
        hoverCell?.animate()?.scaleX(1f)?.scaleY(1f)?.setDuration(120)?.start()
        hoverCell = cell
        cell?.animate()?.scaleX(1.14f)?.scaleY(1.14f)?.setDuration(160)?.start()
    }

    private fun cancelEdge() {
        edgeRunnable?.let { handler.removeCallbacks(it) }
        edgeRunnable = null
    }

    private fun onDockDrag(e: DragEvent): Boolean {
        val info = e.localState as? DragInfo ?: return false
        if (e.action == DragEvent.ACTION_DROP) {
            val slot = (e.x / (dock.width / AppStore.DOCK_SIZE.toFloat())).toInt().coerceIn(0, AppStore.DOCK_SIZE - 1)
            moveToDock(info, slot)
        }
        return true
    }

    private fun mutablePages() = pageKeys.map { it.toMutableList() }.toMutableList()

    /** Lleva una app a la posición [index] de la página [page]. */
    private fun moveToPage(info: DragInfo, page: Int, before: String?) {
        val pages = mutablePages()
        pages.forEach { it.remove(info.key) }
        if (info.dock != null) store.setDockSlot(apps, info.dock, null)
        removeFromFolder(info)
        while (pages.size <= page) pages.add(mutableListOf())
        val target = pages[page]
        val index = before?.let { target.indexOf(it) }?.takeIf { it >= 0 } ?: target.size
        target.add(index, info.key)
        store.saveHomePages(pages.filter { it.isNotEmpty() })
        refresh()
    }

    /** Lleva una app al hueco [slot] del dock; la que hubiera allí ocupa su sitio. */
    private fun moveToDock(info: DragInfo, slot: Int) {
        if (isFolderKey(info.key) || isWidgetKey(info.key)) { refresh(); return }  // ni carpetas ni widgets en el dock
        removeFromFolder(info)
        val slots = store.dockSlots(apps)
        val displaced = slots[slot]
        if (info.dock != null) {
            store.setDockSlot(apps, info.dock, displaced)
            store.setDockSlot(apps, slot, byKey[info.key])
        } else {
            val pages = mutablePages()
            val page = info.page ?: 0
            val index = pages.getOrNull(page)?.indexOf(info.key) ?: -1
            pages.forEach { it.remove(info.key) }
            if (displaced != null && displaced.key != info.key) {
                if (page < pages.size && index >= 0) pages[page].add(index, displaced.key)
                else pages.last().add(displaced.key)
            }
            store.setDockSlot(apps, slot, byKey[info.key])
            store.saveHomePages(pages.filter { it.isNotEmpty() })
        }
        refresh()
    }

    // ---------- Carpetas ----------

    private fun removeFromFolder(info: DragInfo) {
        val id = info.folder ?: return
        val fs = store.folders()
        fs[id]?.apps?.remove(info.key)
        store.saveFolders(fs)
    }

    private fun folderApps(f: Folder): List<AppEntry> {
        val hidden = store.hiddenKeys()
        return f.apps.filter { it !in hidden }.mapNotNull { byKey[it] }
    }

    /** Une la app arrastrada con [targetKey]: la mete en esa carpeta o crea una nueva con las dos. */
    private fun mergeInto(info: DragInfo, targetKey: String) {
        val pages = mutablePages()
        val fs = store.folders()
        pages.forEach { it.remove(info.key) }
        if (info.dock != null) store.setDockSlot(apps, info.dock, null)
        fs.values.forEach { it.apps.remove(info.key) }
        val created: Folder?
        if (isFolderKey(targetKey)) {
            val f = fs[targetKey.removePrefix(FOLDER_PREFIX)] ?: run { refresh(); return }
            f.apps.add(info.key)
            created = null
        } else {
            created = Folder(System.currentTimeMillis().toString(36), suggestFolderName(targetKey, info.key),
                mutableListOf(targetKey, info.key))
            fs[created.id] = created
            pages.forEach { p -> p.indexOf(targetKey).takeIf { it >= 0 }?.let { p[it] = created.key } }
        }
        store.saveFolders(fs)
        store.saveHomePages(pages.filter { it.isNotEmpty() })
        refresh()
        // Como en el iPhone, la carpeta nueva se abre para ver su nombre.
        created?.let { openFolder(it.id) }
    }

    /** Nombre de partida según el tipo de las apps (juegos, redes sociales…). */
    private fun suggestFolderName(vararg keys: String): String {
        val category = keys.asSequence().mapNotNull { byKey[it] }.map { app ->
            try { packageManager.getApplicationInfo(app.component.packageName, 0).category }
            catch (e: Exception) { ApplicationInfo.CATEGORY_UNDEFINED }
        }.firstOrNull { it != ApplicationInfo.CATEGORY_UNDEFINED }
        return getString(when (category) {
            ApplicationInfo.CATEGORY_GAME -> R.string.folder_games
            ApplicationInfo.CATEGORY_SOCIAL -> R.string.folder_social
            ApplicationInfo.CATEGORY_AUDIO -> R.string.folder_music
            ApplicationInfo.CATEGORY_VIDEO -> R.string.folder_video
            ApplicationInfo.CATEGORY_IMAGE -> R.string.folder_photos
            ApplicationInfo.CATEGORY_NEWS -> R.string.folder_news
            ApplicationInfo.CATEGORY_MAPS -> R.string.folder_travel
            ApplicationInfo.CATEGORY_PRODUCTIVITY -> R.string.folder_productivity
            else -> R.string.folder_default
        })
    }

    /** Icono de carpeta: cristal claro con las 9 primeras apps en pequeño. */
    private fun folderIcon(f: Folder, size: Int): View {
        val frame = FrameLayout(this).apply {
            background = glass(size * 0.225f, Home.FOLDER_TILE)
        }
        val pad = size * 0.1f
        val gap = size * 0.045f
        val mini = ((size - 2 * pad - 2 * gap) / 3).roundToInt()
        folderApps(f).take(9).forEachIndexed { i, app ->
            frame.addView(iconView(app, mini), FrameLayout.LayoutParams(mini, mini).apply {
                leftMargin = (pad + (i % 3) * (mini + gap)).roundToInt()
                topMargin = (pad + (i / 3) * (mini + gap)).roundToInt()
            })
        }
        return frame
    }

    private fun folderCell(f: Folder, pageIndex: Int): View {
        val icon = folderIcon(f, iconPx)
        val (cell, box) = labeledCell(icon, f.name)
        cell.setOnClickListener { openFolder(f.id) }
        if (!editMode) {
            cell.setOnLongClickListener {
                it.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
                showFolderMenu(icon, f)
                true
            }
            return cell
        }
        jiggle(icon)
        cell.setOnLongClickListener {
            it.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
            startIconDrag(icon, DragInfo(f.key, pageIndex, null))
            true
        }
        box.addView(TextView(this).apply {
            text = "−"
            textStyle(16f, 600, Color.BLACK)
            gravity = Gravity.CENTER
            includeFontPadding = false
            background = rounded(0xE6EBEBF0.toInt(), 11, 0)
            setOnClickListener { badge -> showFolderMenu(badge, f) }
        }, FrameLayout.LayoutParams(dp(22), dp(22), Gravity.TOP or Gravity.START))
        return cell
    }

    private fun showFolderMenu(anchor: View, f: Folder) {
        showIosMenu(anchor, listOfNotNull(
            if (!editMode) MenuItem(getString(R.string.edit_home), R.drawable.ic_menu_grid) { setEditMode(true) } else null,
            MenuItem(getString(R.string.rename), R.drawable.ic_menu_rename) { renameFolder(f) },
            MenuItem(getString(R.string.folder_ungroup), R.drawable.ic_menu_remove, destructive = true) { ungroupFolder(f) },
        ))
    }

    /** Deshace la carpeta: sus apps vuelven a la página, en el sitio de la carpeta. */
    private fun ungroupFolder(f: Folder) {
        val pages = mutablePages()
        val contents = folderApps(f).map { it.key }
        pages.forEach { p -> p.indexOf(f.key).takeIf { it >= 0 }?.let { p.removeAt(it); p.addAll(it, contents) } }
        val fs = store.folders()
        fs.remove(f.id)
        store.saveFolders(fs)
        store.saveHomePages(pages.filter { it.isNotEmpty() })
        if (openFolderId == f.id) closeFolder(animate = false)
        refresh()
    }

    private fun renameFolder(f: Folder) {
        val input = EditText(this).apply {
            setText(f.name)
            isSingleLine = true
            selectAll()
        }
        AlertDialog.Builder(this, android.R.style.Theme_DeviceDefault_Dialog_Alert)
            .setTitle(R.string.folder_name)
            .setView(FrameLayout(this).apply {
                setPadding(dp(24), dp(8), dp(24), 0)
                addView(input)
            })
            .setPositiveButton(android.R.string.ok) { _, _ ->
                val name = input.text.toString().trim()
                if (name.isNotEmpty()) {
                    val fs = store.folders()
                    fs[f.id]?.name = name
                    store.saveFolders(fs)
                    refresh()
                }
            }
            .setNegativeButton(android.R.string.cancel, null)
            .show()
        input.requestFocus()
    }

    /**
     * Carpeta abierta, como en el iPhone: el inicio difuminado, el nombre grande arriba y
     * una caja de cristal redondeada con las apps de 3 en 3 (más de 9: páginas a los lados).
     */
    private fun openFolder(id: String, animate: Boolean = true) {
        val f = store.folders()[id]
        val list = f?.let { folderApps(it) }.orEmpty()
        if (f == null || list.isEmpty()) { closeFolder(animate = false); return }
        openGroup(f.name, list, f, animate)
        openFolderId = id
    }

    /** Abre una carpeta ([f]) o un grupo de la biblioteca de apps ([f] = null, sin editar). */
    private fun openGroup(name: String, list: List<AppEntry>, f: Folder?, animate: Boolean = true) {
        folderOverlay?.let { root.removeView(it) }
        folderOverlay = null
        openFolderId = null

        val boxW = minOf(root.width - dp(44), dp(340))
        val pad = dp(14)
        val inner = HomePager(this)
        val pages = list.chunked(9).map { chunk ->
            LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                chunk.chunked(3).forEach { rowApps ->
                    addView(LinearLayout(context).apply {
                        orientation = LinearLayout.HORIZONTAL
                        rowApps.forEach { addView(appCell(it, null, f?.id), LinearLayout.LayoutParams(0, cellHeight, 1f)) }
                        repeat(3 - rowApps.size) { addView(View(context), LinearLayout.LayoutParams(0, cellHeight, 1f)) }
                    })
                }
            }
        }
        inner.setPages(pages)
        val box = FrameLayout(this).apply {
            background = glass(dpf(38f), Home.FOLDER_BOX)
            setPadding(pad, pad, pad, pad)
            isClickable = true  // tocar dentro no cierra
            addView(inner, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 3 * cellHeight))
        }
        val dots = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            fun paint() {
                removeAllViews()
                if (pages.size > 1) repeat(pages.size) { i ->
                    addView(View(context).apply {
                        background = rounded(if (i == inner.current) Color.WHITE else 0x66FFFFFF, 4, 0)
                    }, LinearLayout.LayoutParams(dp(7), dp(7)).apply { setMargins(dp(4), 0, dp(4), 0) })
                }
            }
            paint()
            inner.onPageChanged = { paint() }
        }
        val title = TextView(this).apply {
            text = name
            textStyle(30f, 600)
            gravity = Gravity.CENTER
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
            setShadowLayer(dpf(6f), 0f, dpf(1f), 0x40000000)
            if (f != null) setOnClickListener { renameFolder(f) }  // tocar el nombre lo cambia
        }
        val column = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            addView(title, LinearLayout.LayoutParams(boxW, ViewGroup.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(22) })
            addView(box, LinearLayout.LayoutParams(boxW, 3 * cellHeight + 2 * pad))
            addView(dots, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(28)))
        }
        val overlay = FrameLayout(this).apply {
            setBackgroundColor(Home.FOLDER_DIM)
            isClickable = true
            setOnClickListener { closeFolder() }
            addView(column, FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.CENTER
            ).apply { bottomMargin = dp(30) })
        }
        overlay.setOnDragListener { _, e ->
            if (f != null) onFolderDrag(e, overlay, box, inner, f)
            else (e.localState is DragInfo).also { if (it && e.action == DragEvent.ACTION_DRAG_LOCATION) closeFolder() }
        }
        root.addView(overlay, root.indexOfChild(searchOverlay))
        folderOverlay = overlay
        setBlur(true)
        dockGlass?.hide()
        if (animate) {
            overlay.alpha = 0f
            overlay.animate().alpha(1f).setDuration(200).start()
            column.scaleX = 0.82f; column.scaleY = 0.82f
            column.animate().scaleX(1f).scaleY(1f).setDuration(260)
                .setInterpolator(android.view.animation.DecelerateInterpolator(2.2f)).start()
        }
    }

    private fun closeFolder(animate: Boolean = true) {
        openFolderId = null
        val ov = folderOverlay ?: return
        folderOverlay = null
        if (!searching) {
            setBlur(false)
            dockGlass?.show()
        }
        if (animate) ov.animate().alpha(0f).setDuration(150).withEndAction { root.removeView(ov) }.start()
        else root.post { root.removeView(ov) }
    }

    /** Arrastre dentro de la carpeta: reordenar; al salir de la caja, la carpeta se cierra y se suelta en el inicio. */
    private fun onFolderDrag(e: DragEvent, overlay: View, box: View, inner: HomePager, f: Folder): Boolean {
        val info = e.localState as? DragInfo ?: return false
        if (folderOverlay !== overlay) return false
        val inside = e.x >= box.left + (box.parent as View).left && e.x <= box.right + (box.parent as View).left &&
            e.y >= box.top + (box.parent as View).top && e.y <= box.bottom + (box.parent as View).top
        when (e.action) {
            DragEvent.ACTION_DRAG_STARTED -> return true
            DragEvent.ACTION_DRAG_LOCATION -> if (!inside && info.folder == f.id) closeFolder()
            DragEvent.ACTION_DROP -> {
                if (!inside || info.folder != f.id) return false
                val pad = dp(14)
                val colW = (box.width - 2 * pad) / 3f
                val x = e.x - (box.parent as View).left - box.left - pad
                val y = e.y - (box.parent as View).top - box.top - pad
                val col = (x / colW).toInt().coerceIn(0, 2)
                val row = (y / cellHeight).toInt().coerceIn(0, 2)
                val fs = store.folders()
                val target = fs[f.id] ?: return false
                val visible = folderApps(target).map { it.key }.toMutableList()
                visible.remove(info.key)
                visible.add((inner.current * 9 + row * 3 + col).coerceIn(0, visible.size), info.key)
                val rest = target.apps.filter { it !in visible }
                target.apps.clear()
                target.apps.addAll(visible + rest)
                store.saveFolders(fs)
                refresh()
                return true
            }
        }
        return true
    }

    // ---------- Página de widgets (a la izquierda de la primera página) ----------

    private fun buildWidgetPage(): View {
        val column = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(14), dp(10), dp(14), dp(24))
        }
        val today = java.text.SimpleDateFormat(
            android.text.format.DateFormat.getBestDateTimePattern(java.util.Locale.getDefault(), "EEEEdMMMM"),
            java.util.Locale.getDefault()
        ).format(java.util.Date()).replaceFirstChar { it.uppercase() }
        column.addView(TextView(this).apply {
            text = today
            textStyle(22f, 600)
            setShadowLayer(dpf(4f), 0f, dpf(1f), 0x40000000)
            setPadding(dp(6), 0, 0, dp(14))
        })
        val ids = store.widgetIds().filter { widgetManager.getAppWidgetInfo(it) != null }
        val cardW = (if (root.width > 0) root.width else resources.displayMetrics.widthPixels) - dp(28)
        ids.forEach { id ->
            val info = widgetManager.getAppWidgetInfo(id) ?: return@forEach
            val h = info.minHeight.coerceIn(dp(100), dp(420))
            val card = FrameLayout(this).apply {
                background = glass(dpf(24f))
                clipToOutline = true
            }
            val hv = widgetHost.createView(applicationContext, id, info)
            (hv as? WidgetHostView)?.onLongPress = { showWidgetMenu(card, id) }
            @Suppress("DEPRECATION")
            hv.updateAppWidgetSize(null, (cardW / resources.displayMetrics.density).toInt(),
                (h / resources.displayMetrics.density).toInt(), (cardW / resources.displayMetrics.density).toInt(),
                (h / resources.displayMetrics.density).toInt())
            card.addView(hv, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, h))
            column.addView(card, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, h).apply { bottomMargin = dp(14) })
        }
        if (ids.isEmpty()) column.addView(TextView(this).apply {
            text = getString(R.string.widgets_empty)
            textStyle(15f, 500)
            setShadowLayer(dpf(4f), 0f, dpf(1f), 0x66000000)
            setPadding(dp(6), dp(4), dp(6), dp(18))
        })
        column.addView(TextView(this).apply {
            text = getString(R.string.widgets_add)
            textStyle(15f, 600)
            gravity = Gravity.CENTER
            setPadding(dp(22), 0, dp(22), 0)
            background = glass(dpf(18f))
            setOnClickListener { pickWidget(-1) }
        }, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, dp(36)).apply { gravity = Gravity.CENTER_HORIZONTAL })
        return ScrollView(this).apply {
            isVerticalScrollBarEnabled = false
            overScrollMode = View.OVER_SCROLL_NEVER
            addView(column)
        }
    }

    private fun rebuildWidgets() {
        widgetPage = null
        refresh()
    }

    /** Vistas previas de la galería ya cargadas (pequeñas), para que se abra al momento. */
    private val widgetPreviews = HashMap<android.content.ComponentName, Drawable?>()
    private val widgetPreviewPool by lazy { java.util.concurrent.Executors.newFixedThreadPool(3) }

    /**
     * Galería de widgets, como la del iPhone: buscador arriba («tiempo» encuentra los del
     * tiempo) y los widgets de cada app con su vista previa y su tamaño. [target]: la página
     * del inicio donde se pondrá (desde la página de widgets, la primera). Mantener pulsado
     * selecciona widgets para que no vuelvan a salir; «Restaurar» los recupera.
     */
    private fun pickWidget(target: Int) {
        pendingWidgetTarget = maxOf(target, 0)
        val s = IosSettings(this)
        val selected = LinkedHashSet<String>()
        var all: List<Triple<AppWidgetProviderInfo, String, String>>? = null
        s.push(getString(R.string.widgets_add)) { page ->
            page.group()
            val results = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
            val rowUpdates = ArrayList<() -> Unit>()
            var query = ""
            val count = TextView(this).apply {
                textStyle(15f, 500, Ui.TEXT_SECONDARY)
                gravity = Gravity.CENTER
            }
            fun barButton(text: String, color: Int, weight: Int, onClick: () -> Unit) = TextView(this).apply {
                this.text = text
                textStyle(17f, weight, color)
                gravity = Gravity.CENTER_VERTICAL
                setPadding(dp(20), 0, dp(20), 0)
                background = pressable()
                setOnClickListener { onClick() }
            }
            lateinit var show: () -> Unit
            fun updateSelection() {
                count.text = getString(R.string.widgets_selected, selected.size)
                page.bottom?.visibility = if (selected.isEmpty()) View.GONE else View.VISIBLE
                rowUpdates.forEach { it() }
            }
            fun toggle(keys: Collection<String>, select: Boolean) {
                if (select) selected.addAll(keys) else selected.removeAll(keys.toSet())
                updateSelection()
            }
            page.bottom = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setBackgroundColor(Ios.GROUP_BG)
                visibility = View.GONE
                addView(barButton(getString(R.string.widgets_cancel), Ui.TEXT, 400) {
                    selected.clear(); updateSelection()
                }, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, dp(52)))
                addView(count, LinearLayout.LayoutParams(0, dp(52), 1f))
                addView(barButton(getString(R.string.widgets_hide), Ios.DESTRUCTIVE, 600) {
                    store.saveHiddenWidgets(store.hiddenWidgets() + selected)
                    selected.clear()
                    show()
                    updateSelection()
                }, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, dp(52)))
            }
            show = show@{
                results.removeAllViews()
                rowUpdates.clear()
                val list = all ?: return@show
                val hidden = store.hiddenWidgets()
                val terms = widgetSearchTerms(query)
                val found = list.filter { (info, label, app) ->
                    info.provider.flattenToString() !in hidden &&
                        (terms.isEmpty() || terms.any { t -> t in normalize("$label $app") })
                }
                if (found.isEmpty()) results.addView(TextView(this).apply {
                    text = getString(if (list.isEmpty()) R.string.widgets_none else R.string.widgets_no_results)
                    textStyle(15f, 400, Ui.TEXT_TERTIARY)
                    setPadding(dp(16), dp(16), dp(16), dp(16))
                })
                found.groupBy { it.third }.forEach { (app, items) ->
                    val keys = items.map { it.first.provider.flattenToString() }
                    results.addView(TextView(this).apply {
                        text = app.uppercase()
                        textStyle(12.5f, 500, Ui.TEXT_TERTIARY)
                        letterSpacing = 0.03f
                        setPadding(dp(16), dp(16), dp(16), dp(4))
                        // Tocar el nombre de la app (al seleccionar) elige o quita todos sus widgets.
                        setOnClickListener {
                            if (selected.isNotEmpty()) toggle(keys, !selected.containsAll(keys))
                        }
                        setOnLongClickListener {
                            performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
                            toggle(keys, !selected.containsAll(keys)); true
                        }
                    })
                    items.forEach { (info, label, _) ->
                        val key = info.provider.flattenToString()
                        val (row, update) = widgetRow(info, label,
                            onClick = {
                                if (selected.isNotEmpty()) toggle(listOf(key), key !in selected)
                                else {
                                    s.dismiss()
                                    pager.post { addWidget(info) }
                                }
                            },
                            onLongClick = { toggle(listOf(key), key !in selected) },
                            state = { (selected.isNotEmpty()) to (key in selected) })
                        rowUpdates.add(update)
                        results.addView(row)
                    }
                }
                if (hidden.isNotEmpty()) results.addView(TextView(this).apply {
                    text = getString(R.string.widgets_restore, hidden.size)
                    textStyle(16f, 500, 0xFF0A84FF.toInt())
                    gravity = Gravity.CENTER
                    setPadding(dp(16), dp(18), dp(16), dp(18))
                    background = pressable()
                    setOnClickListener {
                        store.saveHiddenWidgets(emptySet())
                        show()
                    }
                })
            }
            val input = EditText(this).apply {
                hint = getString(R.string.widgets_search_hint)
                textStyle(16f)
                setHintTextColor(Ui.TEXT_TERTIARY)
                background = null
                isSingleLine = true
                inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS
                setPadding(dp(16), dp(14), dp(16), dp(14))
                var pending: Runnable? = null
                addTextChangedListener(object : TextWatcher {
                    override fun beforeTextChanged(t: CharSequence?, a: Int, b: Int, c: Int) {}
                    override fun onTextChanged(t: CharSequence?, a: Int, b: Int, c: Int) {}
                    override fun afterTextChanged(t: Editable?) {
                        pending?.let { removeCallbacks(it) }
                        pending = Runnable { query = t.toString(); show() }.also { postDelayed(it, 200) }
                    }
                })
            }
            page.add(LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding(dp(14), 0, 0, 0)
                addView(ImageView(context).apply {
                    setImageResource(R.drawable.ic_search)
                    imageAlpha = 150
                }, LinearLayout.LayoutParams(dp(17), dp(17)))
                addView(input, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
            })
            page.footer(getString(R.string.widgets_hide_hint))
            page.group()
            page.add(results)
            if (all != null) show()
            else Thread {
                // Nombres y orden fuera del hilo principal: la galería se abre sin esperar.
                val labels = HashMap<String, String>()
                val list = widgetManager.installedProviders.map { info ->
                    val pkg = info.provider.packageName
                    Triple(info, info.loadLabel(packageManager) ?: "", labels.getOrPut(pkg) {
                        try { packageManager.getApplicationLabel(packageManager.getApplicationInfo(pkg, 0)).toString() } catch (e: Exception) { pkg }
                    })
                }.sortedWith(compareBy({ normalize(it.third) }, { normalize(it.second) }))
                runOnUiThread { all = list; show() }
            }.start()
        }
    }

    /** Palabras que se buscan: lo escrito y sus equivalentes en el otro idioma («tiempo» → «weather»). */
    private fun widgetSearchTerms(query: String): List<String> {
        val q = normalize(query.trim())
        if (q.isEmpty()) return emptyList()
        val synonyms = listOf(
            listOf("tiempo", "clima", "weather", "meteo"),
            listOf("reloj", "hora", "clock", "alarma", "alarm"),
            listOf("calendario", "agenda", "calendar", "evento", "event"),
            listOf("musica", "music", "reproductor", "player"),
            listOf("notas", "notes", "keep"),
            listOf("bateria", "battery"),
            listOf("busqueda", "buscar", "search"),
            listOf("fotos", "photos", "galeria", "gallery"),
            listOf("tareas", "tasks", "recordatorios", "reminders"),
            listOf("correo", "mail", "email"),
            listOf("contactos", "contacts"),
            listOf("mapas", "maps", "trafico", "traffic"),
        )
        val group = synonyms.firstOrNull { list -> list.any { it.startsWith(q) || q.startsWith(it) } }
        return listOf(q) + group.orEmpty()
    }

    /**
     * Fila de la galería: vista previa (se carga aparte), nombre, y tamaño en casillas del
     * inicio o, al seleccionar, un círculo. Devuelve la fila y cómo repintar su selección.
     */
    private fun widgetRow(
        info: AppWidgetProviderInfo, label: String, onClick: () -> Unit, onLongClick: () -> Unit,
        state: () -> Pair<Boolean, Boolean>,
    ): Pair<View, () -> Unit> {
        val (c, r) = widgetSpan(info)
        val image = ImageView(this).apply { scaleType = ImageView.ScaleType.FIT_CENTER }
        val key = info.provider
        if (widgetPreviews.containsKey(key)) image.setImageDrawable(widgetPreviews[key])
        else {
            val maxW = dp(128); val maxH = dp(104)
            widgetPreviewPool.execute {
                val d = try { info.loadPreviewImage(this, resources.displayMetrics.densityDpi) } catch (e: Exception) { null }
                    ?: try { info.loadIcon(this, resources.displayMetrics.densityDpi) } catch (e: Exception) { null }
                val small = d?.let { shrink(it, maxW, maxH) }
                runOnUiThread {
                    widgetPreviews[key] = small
                    image.setImageDrawable(small)
                }
            }
        }
        val size = TextView(this).apply {
            text = "$c×$r"
            textStyle(15f, 400, Ui.TEXT_TERTIARY)
            setPadding(dp(10), 0, 0, 0)
        }
        val mark = ImageView(this).apply { setPadding(dp(4), dp(4), dp(4), dp(4)) }
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(14), dp(8), dp(16), dp(8))
            background = pressable()
            addView(image, LinearLayout.LayoutParams(dp(64), dp(52)).apply { marginEnd = dp(14) })
            addView(TextView(context).apply {
                text = label
                textStyle(16f)
                maxLines = 2
                ellipsize = TextUtils.TruncateAt.END
            }, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
            addView(size)
            addView(mark, LinearLayout.LayoutParams(dp(24), dp(24)).apply { marginStart = dp(10) })
            setOnClickListener { onClick() }
            setOnLongClickListener {
                performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
                onLongClick(); true
            }
        }
        val update = {
            val (selecting, on) = state()
            size.visibility = if (selecting) View.GONE else View.VISIBLE
            mark.visibility = if (selecting) View.VISIBLE else View.GONE
            mark.background = android.graphics.drawable.GradientDrawable().apply {
                shape = android.graphics.drawable.GradientDrawable.OVAL
                if (on) setColor(0xFF0A84FF.toInt()) else setStroke(dp(2), 0x66FFFFFF)
            }
            mark.setImageResource(if (on) R.drawable.ic_check else 0)
            row.setBackgroundColor(if (on) 0x1A0A84FF else Color.TRANSPARENT)
            if (!on) row.background = pressable()
        }
        update()
        return row to update
    }

    /** Copia pequeña de una vista previa: las de algunos widgets son enormes y frenan la lista. */
    private fun shrink(d: Drawable, maxW: Int, maxH: Int): Drawable {
        val w = d.intrinsicWidth.takeIf { it > 0 } ?: maxW
        val h = d.intrinsicHeight.takeIf { it > 0 } ?: maxH
        val k = minOf(1f, minOf(maxW / w.toFloat(), maxH / h.toFloat()))
        val bw = (w * k).roundToInt().coerceAtLeast(1)
        val bh = (h * k).roundToInt().coerceAtLeast(1)
        val bmp = Bitmap.createBitmap(bw, bh, Bitmap.Config.ARGB_8888)
        val canvas = android.graphics.Canvas(bmp)
        d.setBounds(0, 0, bw, bh)
        d.draw(canvas)
        return BitmapDrawable(resources, bmp)
    }

    private fun addWidget(info: AppWidgetProviderInfo) {
        val id = widgetHost.allocateAppWidgetId()
        if (widgetManager.bindAppWidgetIdIfAllowed(id, info.provider)) {
            configureWidget(id, info)
        } else {
            // Android pregunta una vez si CLauncher puede poner widgets.
            pendingWidgetId = id
            @Suppress("DEPRECATION")
            startActivityForResult(Intent(AppWidgetManager.ACTION_APPWIDGET_BIND)
                .putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, id)
                .putExtra(AppWidgetManager.EXTRA_APPWIDGET_PROVIDER, info.provider), REQ_WIDGET_BIND)
        }
    }

    private fun configureWidget(id: Int, info: AppWidgetProviderInfo) {
        val optional = Build.VERSION.SDK_INT >= 31 &&
            info.widgetFeatures and AppWidgetProviderInfo.WIDGET_FEATURE_CONFIGURATION_OPTIONAL != 0
        if (info.configure == null || optional) { finishAddWidget(id); return }
        pendingWidgetId = id
        try {
            widgetHost.startAppWidgetConfigureActivityForResult(this, id, 0, REQ_WIDGET_CONFIG, null)
        } catch (e: Exception) {
            finishAddWidget(id)
        }
    }

    private fun finishAddWidget(id: Int) {
        pendingWidgetId = -1
        if (pendingWidgetTarget >= 0) {
            putWidgetOnHome(id, pendingWidgetTarget)
            return
        }
        store.saveWidgetIds(store.widgetIds() + id)
        rebuildWidgets()
        pager.goTo(0, animate = false)
    }

    private fun cancelWidget(id: Int) {
        pendingWidgetId = -1
        widgetHost.deleteAppWidgetId(id)
    }

    private fun showWidgetMenu(anchor: View, id: Int) {
        val ids = store.widgetIds().toMutableList()
        val i = ids.indexOf(id)
        showIosMenu(anchor, listOfNotNull(
            if (i > 0) MenuItem(getString(R.string.widget_up), R.drawable.ic_menu_swap) {
                ids.removeAt(i); ids.add(i - 1, id); store.saveWidgetIds(ids); rebuildWidgets()
            } else null,
            if (i in 0 until ids.size - 1) MenuItem(getString(R.string.widget_down), R.drawable.ic_menu_swap) {
                ids.removeAt(i); ids.add(i + 1, id); store.saveWidgetIds(ids); rebuildWidgets()
            } else null,
            MenuItem(getString(R.string.widget_to_home), R.drawable.ic_menu_grid) {
                store.saveWidgetIds(ids - id)
                widgetPage = null
                putWidgetOnHome(id, 0)
            },
            MenuItem(getString(R.string.widget_remove), R.drawable.ic_menu_remove, destructive = true) {
                widgetHost.deleteAppWidgetId(id)
                store.saveWidgetIds(ids - id)
                rebuildWidgets()
            },
        ))
    }

    // ---------- Biblioteca de apps (después de la última página) ----------

    /** Grupos de la biblioteca: sugerencias, añadidas hace poco y uno por tipo de app. */
    private fun libraryGroups(): List<Pair<String, List<AppEntry>>> {
        val hidden = store.hiddenKeys()
        val visible = apps.filter { it.key !in hidden }.sortedBy { normalize(it.label) }
        val groups = ArrayList<Pair<String, List<AppEntry>>>()
        groups += getString(R.string.search_suggestions) to suggestedApps().take(4)
        groups += getString(R.string.library_recent) to visible.sortedByDescending { installTime[it.key] ?: 0L }.take(12)
        val order = listOf(
            ApplicationInfo.CATEGORY_SOCIAL to R.string.folder_social,
            ApplicationInfo.CATEGORY_GAME to R.string.folder_games,
            ApplicationInfo.CATEGORY_VIDEO to R.string.folder_video,
            ApplicationInfo.CATEGORY_AUDIO to R.string.folder_music,
            ApplicationInfo.CATEGORY_IMAGE to R.string.folder_photos,
            ApplicationInfo.CATEGORY_PRODUCTIVITY to R.string.folder_productivity,
            ApplicationInfo.CATEGORY_NEWS to R.string.folder_news,
            ApplicationInfo.CATEGORY_MAPS to R.string.folder_travel,
        )
        val known = order.map { it.first }.toSet()
        order.forEach { (cat, name) ->
            val list = visible.filter { appCategory[it.key] == cat }
            if (list.isNotEmpty()) groups += getString(name) to list
        }
        val rest = visible.filter { appCategory[it.key] !in known }
        if (rest.isNotEmpty()) groups += getString(R.string.folder_utilities) to rest
        return groups.filter { it.second.isNotEmpty() }
    }

    private fun buildLibraryPage(): View {
        val column = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(18), dp(6), dp(18), dp(24))
        }
        // Buscador de la biblioteca: abre el buscador con todas las apps.
        column.addView(LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            background = glass(dpf(12f))
            setPadding(dp(12), 0, dp(12), 0)
            addView(ImageView(context).apply {
                setImageResource(R.drawable.ic_search)
                imageAlpha = 170
            }, LinearLayout.LayoutParams(dp(16), dp(16)).apply { marginEnd = dp(8) })
            addView(TextView(context).apply {
                text = getString(R.string.library_title)
                textStyle(16f, 500)
                setShadowLayer(dpf(3f), 0f, dpf(1f), 0x55000000)
            })
            setOnClickListener { openSearch() }
        }, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(40)).apply { bottomMargin = dp(18) })

        val width = (if (root.width > 0) root.width else resources.displayMetrics.widthPixels) - dp(36)
        val gap = dp(20)
        val tile = (width - gap) / 2
        libraryGroups().chunked(2).forEach { pair ->
            val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
            pair.forEachIndexed { i, (name, list) ->
                row.addView(LinearLayout(this).apply {
                    orientation = LinearLayout.VERTICAL
                    gravity = Gravity.CENTER_HORIZONTAL
                    addView(libraryTile(name, list, tile), LinearLayout.LayoutParams(tile, tile))
                    addView(TextView(context).apply {
                        text = name
                        textStyle(12.5f, 500)
                        gravity = Gravity.CENTER
                        maxLines = 1
                        ellipsize = TextUtils.TruncateAt.END
                        setShadowLayer(dpf(3f), 0f, dpf(1f), 0x66000000)
                        setPadding(0, dp(6), 0, 0)
                    })
                }, LinearLayout.LayoutParams(tile, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                    if (i == 1) marginStart = gap
                })
            }
            column.addView(row, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
                .apply { bottomMargin = dp(16) })
        }
        return ScrollView(this).apply {
            isVerticalScrollBarEnabled = false
            overScrollMode = View.OVER_SCROLL_NEVER
            addView(column)
        }
    }

    /**
     * Cuadro de un grupo, como en la biblioteca del iPhone: tres apps grandes que se abren
     * directamente y, en la cuarta esquina, las siguientes en pequeño, que abren el grupo entero.
     */
    private fun libraryTile(name: String, list: List<AppEntry>, size: Int): View {
        val frame = FrameLayout(this).apply {
            background = glass(size * 0.2f, Home.FOLDER_BOX)
            setOnClickListener { openGroup(name, list, null) }
        }
        val pad = size * 0.11f
        val gap = size * 0.08f
        val q = ((size - 2 * pad - gap) / 2).roundToInt()
        fun pos(i: Int) = FrameLayout.LayoutParams(q, q).apply {
            leftMargin = (pad + (i % 2) * (q + gap)).roundToInt()
            topMargin = (pad + (i / 2) * (q + gap)).roundToInt()
        }
        val big = if (list.size <= 4) list else list.take(3)
        big.forEachIndexed { i, app ->
            val icon = iconView(app, q)
            icon.setOnClickListener { launch(app, icon) }
            icon.setOnLongClickListener {
                it.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
                showAppMenu(icon, app)
                true
            }
            frame.addView(icon, pos(i))
        }
        if (list.size > 4) {
            val mini = FrameLayout(this).apply { setOnClickListener { openGroup(name, list, null) } }
            val mg = q * 0.08f
            val m = ((q - mg) / 2).roundToInt()
            list.drop(3).take(4).forEachIndexed { i, app ->
                mini.addView(iconView(app, m), FrameLayout.LayoutParams(m, m).apply {
                    leftMargin = ((i % 2) * (m + mg)).roundToInt()
                    topMargin = ((i / 2) * (m + mg)).roundToInt()
                })
            }
            frame.addView(mini, pos(3))
        }
        return frame
    }

    // ---------- Búsqueda ----------

    private fun buildSearch(): FrameLayout {
        searchField = EditText(this).apply {
            hint = getString(R.string.search_hint)
            textStyle(17f)
            setHintTextColor(Ui.TEXT_TERTIARY)
            background = null
            isSingleLine = true
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS or
                InputType.TYPE_TEXT_VARIATION_FILTER
            imeOptions = EditorInfo.IME_ACTION_GO
            setPadding(dp(8), 0, dp(12), 0)
            addTextChangedListener(object : TextWatcher {
                override fun beforeTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
                override fun onTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
                override fun afterTextChanged(s: Editable?) = showResults()
            })
            setOnEditorActionListener { _, actionId, _ ->
                if (actionId == EditorInfo.IME_ACTION_GO) {
                    searchMatches().firstOrNull()?.let { launch(it); closeSearch() }
                    true
                } else false
            }
        }
        val field = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            background = rounded(Home.GLASS, 12, Home.GLASS_BORDER)
            setPadding(dp(12), 0, 0, 0)
            addView(ImageView(context).apply {
                setImageResource(R.drawable.ic_search)
                imageAlpha = 170
            }, LinearLayout.LayoutParams(dp(17), dp(17)))
            addView(searchField, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f))
        }
        val cancel = TextView(this).apply {
            text = getString(android.R.string.cancel)
            textStyle(16f, 500)
            setPadding(dp(14), 0, dp(4), 0)
            gravity = Gravity.CENTER_VERTICAL
            setOnClickListener { closeSearch() }
        }
        val top = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(16), dp(10), dp(16), dp(10))
            addView(field, LinearLayout.LayoutParams(0, dp(42), 1f))
            addView(cancel, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, dp(42)))
        }
        searchResults = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(14), dp(12), dp(14), dp(8))
        }
        // Como en el iPhone: resultados arriba y el campo abajo, pegado al teclado.
        // «‹» arriba a la izquierda, para salir del buscador como en el iPhone.
        val back = TextView(this).apply {
            text = "‹"
            textStyle(38f, 300)
            includeFontPadding = false
            gravity = Gravity.CENTER
            setPadding(dp(14), 0, dp(14), dp(4))
            contentDescription = getString(R.string.back)
            setOnClickListener { closeSearch() }
        }
        val column = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            addView(back, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, dp(44)).apply { marginStart = dp(4) })
            addView(ScrollView(context).apply {
                isVerticalScrollBarEnabled = false
                overScrollMode = View.OVER_SCROLL_NEVER
                addView(searchResults)
            }, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f))
            addView(top)
        }
        return FrameLayout(this).apply {
            setBackgroundColor(Home.SEARCH_DIM)
            visibility = View.GONE
            isClickable = true
            addView(column, ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
        }
    }

    private fun searchMatches(): List<AppEntry> {
        val visible = apps.filter { it.key !in store.hiddenKeys() }
        val q = searchField.text.toString()
        return if (q.isBlank()) store.sorted(visible, SortMode.ALPHABETICAL, usage)
        else store.search(visible, q, SortMode.ALPHABETICAL, usage)
    }

    private fun showResults() {
        searchResults.removeAllViews()
        if (searchField.text.isBlank()) {
            showSuggestions()
            return
        }
        val found = searchMatches()
        if (found.isEmpty()) {
            searchResults.addView(TextView(this).apply {
                text = getString(R.string.no_results)
                textStyle(15f, 400, Ui.TEXT_SECONDARY)
                gravity = Gravity.CENTER
                setPadding(0, dp(40), 0, 0)
            })
            return
        }
        searchResults.addView(appGrid(found))
    }

    private fun appGrid(list: List<AppEntry>): LinearLayout = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        list.chunked(columns).forEach { chunk ->
            val row = LinearLayout(context).apply { orientation = LinearLayout.HORIZONTAL }
            chunk.forEach { row.addView(appCell(it, null), LinearLayout.LayoutParams(0, cellHeight, 1f)) }
            repeat(columns - chunk.size) { row.addView(View(context), LinearLayout.LayoutParams(0, cellHeight, 1f)) }
            addView(row)
        }
    }

    /** Apps que más se usan (o las últimas abiertas), para la tarjeta de sugerencias. */
    private fun suggestedApps(): List<AppEntry> {
        val visible = apps.filter { it.key !in store.hiddenKeys() }
        val used = visible.filter { (usage[it.component.packageName] ?: 0L) > 0L }
            .sortedByDescending { usage[it.component.packageName] }
        val recent = store.recentApps().mapNotNull { k -> visible.firstOrNull { it.key == k } }
        val firstPage = store.homePages(apps, columns, maxOf(1, rows)).firstOrNull().orEmpty().mapNotNull { byKey[it] }
        return (used + recent + firstPage + visible).distinctBy { it.key }.take(8)
    }

    private fun searchSection(title: String, action: String? = null, onAction: (() -> Unit)? = null) =
        LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(6), dp(14), dp(6), dp(8))
            addView(TextView(context).apply {
                text = title
                textStyle(14f, 600, Ui.TEXT_SECONDARY)
            }, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
            if (action != null) addView(TextView(context).apply {
                text = action
                textStyle(14f, 500, Ui.TEXT_SECONDARY)
                setOnClickListener { onAction?.invoke() }
            })
        }

    private fun showSuggestions() {
        searchResults.addView(searchSection(getString(R.string.search_suggestions)))
        searchResults.addView(appGrid(suggestedApps()).apply {
            background = rounded(Home.GLASS, 26, Home.GLASS_BORDER)
            setPadding(dp(4), dp(12), dp(4), dp(4))
        })
        val recent = store.recentSearches()
        if (recent.isNotEmpty()) {
            searchResults.addView(searchSection(getString(R.string.search_recent), getString(R.string.search_clear)) {
                store.clearRecentSearches()
                showResults()
            })
            recent.forEachIndexed { i, q ->
                if (i > 0) searchResults.addView(View(this).apply { setBackgroundColor(Home.GLASS_BORDER) },
                    LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 1).apply { marginStart = dp(34) })
                searchResults.addView(LinearLayout(this).apply {
                    orientation = LinearLayout.HORIZONTAL
                    gravity = Gravity.CENTER_VERTICAL
                    setPadding(dp(6), 0, dp(6), 0)
                    addView(ImageView(context).apply {
                        setImageResource(R.drawable.ic_search)
                        imageAlpha = 150
                    }, LinearLayout.LayoutParams(dp(17), dp(17)).apply { marginEnd = dp(12) })
                    addView(TextView(context).apply {
                        text = q
                        textStyle(16f)
                    })
                    setOnClickListener {
                        searchField.setText(q)
                        searchField.setSelection(q.length)
                    }
                }, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(46)))
            }
        }
    }

    private fun openSearch() {
        if (editMode) return
        searching = true
        searchField.text.clear()
        dockGlass?.hide()
        showResults()
        // Tiempo de uso para las sugerencias, si CLauncher tiene acceso (no bloquea la apertura).
        Thread {
            val times = store.usageTimes()
            runOnUiThread {
                if (times != usage) {
                    usage = times
                    if (searching && searchField.text.isBlank()) showResults()
                }
            }
        }.start()
        setBlur(true)
        searchOverlay.alpha = 0f
        searchOverlay.visibility = View.VISIBLE
        searchOverlay.animate().alpha(1f).setDuration(180).start()
        searchField.requestFocus()
        searchField.post {
            getSystemService(InputMethodManager::class.java).showSoftInput(searchField, InputMethodManager.SHOW_IMPLICIT)
        }
    }

    private fun closeSearch() {
        if (!searching) return
        searching = false
        getSystemService(InputMethodManager::class.java).hideSoftInputFromWindow(searchField.windowToken, 0)
        searchField.clearFocus()
        setBlur(false)
        searchOverlay.animate().alpha(0f).setDuration(150).withEndAction {
            searchOverlay.visibility = View.GONE
            if (!searching) dockGlass?.show()
        }.start()
    }

    /** Difumina la pantalla de inicio (y el fondo, donde el móvil lo permite) detrás de lo abierto. */
    private fun setBlur(on: Boolean) {
        if (Build.VERSION.SDK_INT < 31) return
        home.setRenderEffect(if (on) RenderEffect.createBlurEffect(dpf(18f), dpf(18f), Shader.TileMode.CLAMP) else null)
        window.setBackgroundBlurRadius(if (on) dp(40) else 0)
    }

    // ---------- Datos ----------

    private fun loadApps() {
        Thread {
            val loaded = store.loadInstalledApps()
            // Primero los iconos originales (los que se ven), en paralelo; luego los minimalistas.
            val pool = java.util.concurrent.Executors.newFixedThreadPool(
                maxOf(2, Runtime.getRuntime().availableProcessors() - 1)
            )
            val orig = loaded.map { app -> app.key to pool.submit<Bitmap> { HomeIcons.original(this, app.component, iconPx) } }
                .associate { (k, f) -> k to f.get() }
            // Tipo de app y fecha de instalación, para la biblioteca de apps.
            val cats = HashMap<String, Int>()
            val installed = HashMap<String, Long>()
            loaded.forEach { app ->
                try {
                    val pkg = app.component.packageName
                    cats[app.key] = packageManager.getApplicationInfo(pkg, 0).category
                    installed[app.key] = packageManager.getPackageInfo(pkg, 0).firstInstallTime
                } catch (e: Exception) {}
            }
            runOnUiThread {
                appCategory = cats
                installTime = installed
                apps = loaded
                byKey = loaded.associateBy { it.key }
                originals = orig
                refresh()
            }
            val pack = IconPack.load(this, store.iconPack)
            val custom = store.customIcons()
            val made = loaded.map { app -> app.key to pool.submit<Bitmap?> { MinimalIcons.make(this, app.component, pack, custom[app.key]) } }
                .associate { (k, f) -> k to f.get() }
            pool.shutdown()
            runOnUiThread {
                glyphs = made
                if (store.homeMinimal) refresh()
            }
        }.start()
    }

    // ---------- Menús ----------

    /** Menú al mantener pulsado un hueco vacío de la pantalla de inicio. */
    private fun showHomeMenu(anchor: View) {
        showIosMenu(anchor, listOf(
            MenuItem(getString(R.string.edit_home), R.drawable.ic_menu_grid) { setEditMode(true) },
            MenuItem(getString(R.string.widgets_add), R.drawable.ic_menu_widget) {
                pickWidget((pager.current - 1).coerceIn(0, homeCount - 1))
            },
            MenuItem(getString(R.string.wallpaper), R.drawable.mi_gallery) {
                try {
                    startActivity(Intent.createChooser(Intent(Intent.ACTION_SET_WALLPAPER), getString(R.string.wallpaper)))
                } catch (e: Exception) {
                    Toast.makeText(this, R.string.cannot_open, Toast.LENGTH_SHORT).show()
                }
            },
            MenuItem(getString(R.string.settings), R.drawable.ic_menu_settings) { openSettings() },
        ))
    }

    /** «−» en modo edición: quitar de la pantalla de inicio (ocultar) o desinstalar. */
    private fun showRemoveMenu(anchor: View, app: AppEntry, info: DragInfo) {
        showIosMenu(anchor, listOfNotNull(
            MenuItem(getString(R.string.remove_from_home), R.drawable.ic_menu_hidden) {
                if (info.dock != null) store.setDockSlot(apps, info.dock, null)
                store.hide(app)
                refresh()
            },
            if (canUninstall(app)) MenuItem(getString(R.string.uninstall), R.drawable.ic_menu_trash, destructive = true) {
                uninstall(app)
            } else null,
        ))
    }

    private fun showDockMenu(anchor: View, index: Int, app: AppEntry) {
        showIosMenu(anchor, listOfNotNull(
            MenuItem(getString(R.string.edit_home), R.drawable.ic_menu_grid) { setEditMode(true) },
            MenuItem(getString(R.string.dock_change), R.drawable.ic_menu_swap) { chooseDockApp(index) },
            MenuItem(getString(R.string.change_icon), R.drawable.ic_menu_icons) { chooseIcon(app) },
            MenuItem(getString(R.string.dock_remove), R.drawable.ic_menu_remove) {
                store.setDockSlot(apps, index, null)
                refresh()
            },
            MenuItem(getString(R.string.app_info), R.drawable.ic_menu_info) { showAppInfo(app) },
            if (canUninstall(app)) MenuItem(getString(R.string.uninstall), R.drawable.ic_menu_trash, destructive = true) {
                uninstall(app)
            } else null,
        ))
    }

    /** Lista de todas las apps para poner una en el hueco [index] del dock. */
    private fun chooseDockApp(index: Int) {
        val s = IosSettings(this)
        val current = store.dockSlots(apps).getOrNull(index)
        s.push(getString(R.string.dock_choose)) { page ->
            page.group()
            store.sorted(apps.filter { it.key !in store.hiddenKeys() }, SortMode.ALPHABETICAL, usage).forEach { app ->
                page.choice(app.label, app.key == current?.key) {
                    store.setDockSlot(apps, index, app)
                    refresh()
                    s.dismiss()
                }
            }
        }
    }

    /** Abre la app; si se sabe desde qué icono, crece desde él, como en el iPhone. */
    private fun launch(app: AppEntry, from: View? = null) {
        store.addRecentApp(app.key)
        if (searching) store.addRecentSearch(searchField.text.toString())
        val intent = Intent(Intent.ACTION_MAIN)
            .addCategory(Intent.CATEGORY_LAUNCHER)
            .setComponent(app.component)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED)
        val options = from?.takeIf { it.width > 0 && it.isAttachedToWindow }?.let {
            ActivityOptions.makeScaleUpAnimation(it, 0, 0, it.width, it.height).toBundle()
        }
        try {
            startActivity(intent, options)
            launchedApp = true
        } catch (e: Exception) {
            Toast.makeText(this, R.string.cannot_open, Toast.LENGTH_SHORT).show()
        }
    }

    private fun showAppInfo(app: AppEntry) = startActivity(
        Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS)
            .setData(Uri.fromParts("package", app.component.packageName, null))
    )

    /** Menú de una app al mantenerla pulsada, junto a su icono. */
    private fun showAppMenu(anchor: View, app: AppEntry) {
        showIosMenu(anchor, listOfNotNull(
            MenuItem(getString(R.string.edit_home), R.drawable.ic_menu_grid) { setEditMode(true) },
            MenuItem(getString(R.string.rename), R.drawable.ic_menu_rename) { showRenameDialog(app) },
            MenuItem(getString(R.string.change_icon), R.drawable.ic_menu_icons) { chooseIcon(app) },
            MenuItem(getString(R.string.hide), R.drawable.ic_menu_hidden) {
                store.hide(app)
                refresh()
            },
            MenuItem(getString(R.string.app_info), R.drawable.ic_menu_info) { showAppInfo(app) },
            if (canUninstall(app)) MenuItem(getString(R.string.uninstall), R.drawable.ic_menu_trash, destructive = true) {
                uninstall(app)
            } else null,
        ))
    }

    /** Las apps de sistema no se pueden desinstalar; las demás sí. */
    private fun canUninstall(app: AppEntry): Boolean = try {
        val info = packageManager.getApplicationInfo(app.component.packageName, 0)
        info.flags and ApplicationInfo.FLAG_SYSTEM == 0 && app.component.packageName != packageName
    } catch (e: Exception) {
        false
    }

    /** Abre la confirmación del sistema; al desinstalarse, la lista se actualiza sola. */
    @Suppress("DEPRECATION")
    private fun uninstall(app: AppEntry) {
        try {
            startActivity(Intent(Intent.ACTION_DELETE, Uri.fromParts("package", app.component.packageName, null)))
        } catch (e: Exception) {
            showAppInfo(app)
        }
    }

    private fun showRenameDialog(app: AppEntry) {
        val input = EditText(this).apply {
            setText(app.label)
            hint = app.originalLabel
            isSingleLine = true
            selectAll()
        }
        val box = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(24), dp(8), dp(24), 0)
            addView(input)
            addView(TextView(this@MainActivity).apply {
                text = getString(R.string.rename_hint)
                alpha = 0.6f
                setPadding(dp(4), dp(4), 0, 0)
            })
        }
        AlertDialog.Builder(this, android.R.style.Theme_DeviceDefault_Dialog_Alert)
            .setTitle(R.string.rename)
            .setView(box)
            .setPositiveButton(android.R.string.ok) { _, _ ->
                store.rename(app, input.text.toString())
                loadApps()
            }
            .setNegativeButton(android.R.string.cancel, null)
            .show()
        input.requestFocus()
    }

    private fun openHomeSettings() = startActivity(Intent(Settings.ACTION_HOME_SETTINGS))

    /** Configuración, como la app Ajustes del iPhone: páginas con grupos. */
    private fun openSettings() {
        val s = IosSettings(this)
        s.push(getString(R.string.settings)) { page ->
            page.group()
            page.nav(getString(R.string.edit_home), R.drawable.ic_menu_grid) {
                s.dismiss()
                setEditMode(true)
            }
            page.nav(getString(R.string.settings_icons), R.drawable.ic_menu_icons) {
                s.push(getString(R.string.settings_icons)) { iconsPage(s, it) }
            }
            page.nav(getString(R.string.hidden_apps), R.drawable.ic_menu_hidden,
                store.hiddenKeys().count { k -> apps.any { it.key == k } }.takeIf { it > 0 }?.toString()) {
                s.push(getString(R.string.hidden_apps)) { hiddenAppsPage(it) }
            }
            page.group()
            page.nav(getString(R.string.settings_home), R.drawable.ic_menu_home) { openHomeSettings() }
        }
    }

    /** Nombre del paquete de iconos elegido, incluido o instalado. */
    private fun packLabel(id: String?): String = when {
        id == null -> getString(R.string.icon_pack_none)
        id.startsWith(BundledPacks.PREFIX) ->
            BundledPacks.all.firstOrNull { BundledPacks.PREFIX + it.id == id }?.label ?: id
        else -> IconPack.installed(this)[id] ?: getString(R.string.icon_pack_none)
    }

    private fun iconsPage(s: IosSettings, page: IosSettings.Page) {
        page.group()
        page.toggle(getString(R.string.home_minimal), null, store.homeMinimal) {
            store.homeMinimal = it
            refresh()
        }
        page.footer(getString(R.string.home_minimal_footer))
        page.group()
        page.nav(getString(R.string.icon_pack), null, packLabel(store.iconPack)) {
            s.push(getString(R.string.icon_pack)) { iconPackPage(s, it) }
        }
    }

    /** Elegir un paquete de iconos instalado, o ninguno. */
    private fun iconPackPage(s: IosSettings, page: IosSettings.Page) {
        val packs = IconPack.installed(this).entries.sortedBy { it.value.lowercase() }
        page.group()
        page.choice(getString(R.string.icon_pack_none), store.iconPack == null) {
            store.iconPack = null
            loadApps()
            s.refresh()
        }
        page.group(getString(R.string.packs_bundled))
        BundledPacks.all.forEach { pack ->
            val id = BundledPacks.PREFIX + pack.id
            page.choice(pack.label, store.iconPack == id) {
                store.iconPack = id
                loadApps()
                s.refresh()
            }
        }
        page.footer(getString(R.string.packs_credits))
        page.group(getString(R.string.packs_installed))
        packs.forEach { pack ->
            page.choice(pack.value, store.iconPack == pack.key) {
                store.iconPack = pack.key
                loadApps()   // vuelve a hacer los iconos con el paquete nuevo
                s.refresh()
            }
        }
        if (packs.isEmpty()) page.footer(getString(R.string.icon_pack_help))
    }

    /** Todas las apps con un interruptor: encendido = oculta. */
    private fun hiddenAppsPage(page: IosSettings.Page) {
        page.group()
        store.sorted(apps, SortMode.ALPHABETICAL, usage).forEach { app ->
            page.toggle(app.label, null, app.key in store.hiddenKeys()) { hide ->
                val keys = store.hiddenKeys()
                store.setHiddenKeys(if (hide) keys + app.key else keys - app.key)
                refresh()
            }
        }
        page.footer(getString(R.string.hidden_apps_footer))
    }

    /** Elegir a mano el icono minimalista de una app: automático, inicial o uno de línea. */
    private fun chooseIcon(app: AppEntry) {
        val s = IosSettings(this)
        s.push(app.label) { page ->
            val current = store.customIcons()[app.key]
            val pick = { name: String? ->
                store.setCustomIcon(app, name)
                updateGlyph(app)
                s.dismiss()
            }
            page.group(getString(R.string.change_icon))
            page.choice(getString(R.string.icon_auto), current == null) { pick(null) }
            page.choice(getString(R.string.icon_letter), current == AppStore.ICON_LETTER) { pick(AppStore.ICON_LETTER) }
            // El icono de esta app en cada paquete incluido, si lo tiene.
            val matches = BundledPacks.all.mapNotNull { info ->
                val pack = BundledPacks.get(this, info.id) ?: return@mapNotNull null
                val name = pack.nameFor(app.component) ?: return@mapNotNull null
                pack.icon(name)?.let { "${info.id}:$name" to it }
            }
            if (matches.isNotEmpty()) {
                page.group(getString(R.string.icon_from_pack))
                page.add(iconGrid(matches, current) { pick(it) })
                page.footer(matches.joinToString(" · ") { m ->
                    BundledPacks.all.first { it.id == m.first.substringBefore(':') }.label
                })
            }
            page.group(getString(R.string.icon_search))
            page.add(packSearch(current) { pick(it) })
            page.group(getString(R.string.icon_lines))
            page.add(iconGrid(BuiltInIcons.all.map { it.first to getDrawable(it.second)!! }, current) { pick(it) })
        }
    }

    /** Buscador de iconos en los paquetes incluidos; enseña hasta 20 de cada uno. */
    private fun packSearch(selected: String?, onPick: (String) -> Unit): View {
        val results = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        val input = EditText(this).apply {
            hint = getString(R.string.icon_search_hint)
            textStyle(16f)
            setHintTextColor(Ui.TEXT_TERTIARY)
            background = null
            isSingleLine = true
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS
            setPadding(dp(16), dp(14), dp(16), dp(14))
        }
        var pending: Runnable? = null
        input.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
            override fun onTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
            override fun afterTextChanged(s: Editable?) {
                pending?.let { input.removeCallbacks(it) }
                pending = Runnable {
                    results.removeAllViews()
                    val q = s.toString()
                    BundledPacks.all.forEach { info ->
                        val pack = BundledPacks.get(this@MainActivity, info.id) ?: return@forEach
                        val found = pack.search(q, 20).mapNotNull { n -> pack.icon(n)?.let { "${info.id}:$n" to it } }
                        if (found.isNotEmpty()) {
                            results.addView(TextView(this@MainActivity).apply {
                                text = info.label
                                textStyle(13f, 400, Ui.TEXT_TERTIARY)
                                setPadding(dp(16), dp(8), dp(16), 0)
                            })
                            results.addView(iconGrid(found, selected, onPick))
                        }
                    }
                }.also { input.postDelayed(it, 250) }
            }
        })
        return LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            addView(input)
            addView(results)
        }
    }

    /** Rejilla de iconos, cinco por fila; el elegido, con fondo. */
    private fun iconGrid(icons: List<Pair<String, Drawable>>, selected: String?, onPick: (String) -> Unit): View {
        val columns = 5
        val grid = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(8), dp(8), dp(8), dp(8))
        }
        icons.chunked(columns).forEach { chunk ->
            val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
            chunk.forEach { (name, drawable) ->
                row.addView(FrameLayout(this).apply {
                    addView(ImageView(context).apply {
                        setImageDrawable(drawable)
                        setPadding(dp(12), dp(12), dp(12), dp(12))
                        background = if (name == selected) rounded(Ios.ICON_TILE, 14) else pressable()
                        imageAlpha = if (name == selected) 255 else 210
                        setOnClickListener { onPick(name) }
                    }, FrameLayout.LayoutParams(dp(54), dp(54), Gravity.CENTER))
                }, LinearLayout.LayoutParams(0, dp(60), 1f))
            }
            repeat(columns - chunk.size) { row.addView(View(this), LinearLayout.LayoutParams(0, dp(60), 1f)) }
            grid.addView(row)
        }
        return grid
    }

    /** Vuelve a hacer el icono de una sola app (tras elegirlo a mano). */
    private fun updateGlyph(app: AppEntry) {
        Thread {
            val pack = IconPack.load(this, store.iconPack)
            val glyph = MinimalIcons.make(this, app.component, pack, store.customIcons()[app.key])
            runOnUiThread {
                glyphs = glyphs + (app.key to glyph)
                fillDock()
                refresh()
            }
        }.start()
    }

}
