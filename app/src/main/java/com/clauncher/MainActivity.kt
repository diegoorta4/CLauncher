package com.clauncher

import android.app.Activity
import android.app.AlertDialog
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.graphics.Color
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.text.Editable
import android.text.InputType
import android.text.TextWatcher
import android.text.format.DateFormat
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.WindowInsets
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import android.graphics.Bitmap
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.Drawable
import android.graphics.drawable.InsetDrawable
import android.graphics.drawable.LayerDrawable
import android.view.HapticFeedbackConstants
import android.util.TypedValue
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextClock
import android.widget.TextView
import android.widget.Toast
import android.window.OnBackInvokedDispatcher
import java.util.Locale

/**
 * Pantalla de inicio: buscador arriba; debajo reloj, fecha, favoritas y todas
 * las apps. Tocar abre la app; mantener pulsado abre el menú de la app.
 */
class MainActivity : Activity() {

    private lateinit var store: AppStore
    private var apps: List<AppEntry> = emptyList()
    private var usage: Map<String, Long> = emptyMap()   // paquete -> ms de uso
    private var waitingForUsageAccess = false

    private lateinit var search: EditText
    private lateinit var scroll: ScrollView
    private lateinit var bigClock: TextClock
    private lateinit var bigDate: TextClock
    private lateinit var homeSection: LinearLayout   // reloj, fecha y favoritas
    private lateinit var favoritesList: LinearLayout
    private lateinit var sortRow: LinearLayout
    private lateinit var sortAz: TextView
    private lateinit var sortUsed: TextView
    private lateinit var appList: LinearLayout
    private lateinit var dock: LinearLayout
    private var keyboardOpen = false
    // Icono minimalista de cada app (clave de la app): dibujo blanco, o null para usar la inicial.
    private var glyphs: Map<String, Bitmap?> = emptyMap()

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
            ) { resetHome() }
        }

        loadApps()
    }

    override fun onResume() {
        super.onResume()
        // Vuelve de Ajustes tras dar el acceso al uso: activar «Más usadas».
        if (waitingForUsageAccess && store.hasUsageAccess()) {
            waitingForUsageAccess = false
            store.sortMode = SortMode.MOST_USED
        }
        if (store.sortMode == SortMode.MOST_USED) loadUsage() else refresh()
    }

    override fun onDestroy() {
        unregisterReceiver(packageReceiver)
        super.onDestroy()
    }

    @Deprecated("Solo para Android 12 o anterior")
    override fun onBackPressed() = resetHome()

    // Pulsar inicio estando ya en el lanzador.
    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        resetHome()
    }

    /** Vacía el buscador, cierra el teclado y vuelve arriba. */
    private fun resetHome() {
        search.text.clear()
        search.clearFocus()
        getSystemService(InputMethodManager::class.java)
            .hideSoftInputFromWindow(search.windowToken, 0)
        scroll.smoothScrollTo(0, 0)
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
        search = EditText(this).apply {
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
                override fun afterTextChanged(s: Editable?) = refresh()
            })
            // «Ir» en el teclado abre la primera app encontrada.
            setOnEditorActionListener { _, actionId, _ ->
                if (actionId == EditorInfo.IME_ACTION_GO) {
                    store.search(visibleApps(), text.toString(), currentSort(), usage)
                        .firstOrNull()?.let { launch(it) }
                    true
                } else false
            }
        }

        val column = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(Ui.SIDE), dp(8), dp(Ui.SIDE), dp(40))
        }

        // La fecha y la hora van fijas de fondo (bigDate y bigClock), detrás de las tarjetas.
        // Este hueco, del alto de la fecha, deja las favoritas justo debajo de ella.
        homeSection = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        val dateGap = View(this)
        homeSection.addView(dateGap, ViewGroup.LayoutParams.MATCH_PARENT, 0)
        homeSection.addView(sectionHeader(getString(R.string.favorites_title)))
        favoritesList = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        homeSection.addView(favoritesList)
        column.addView(homeSection)

        // Control segmentado «A–Z · Más usadas».
        sortAz = segment(getString(R.string.sort_az)) { setSort(SortMode.ALPHABETICAL) }
        sortUsed = segment(getString(R.string.sort_used)) { setSort(SortMode.MOST_USED) }
        sortRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            background = rounded(Ui.GLASS, 10, Ui.GLASS_BORDER)
            setPadding(dp(3), dp(3), dp(3), dp(3))
            addView(sortAz, LinearLayout.LayoutParams(0, dp(32), 1f))
            addView(sortUsed, LinearLayout.LayoutParams(0, dp(32), 1f))
        }
        column.addView(sortRow, LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
        ).apply { topMargin = dp(28) })

        appList = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        column.addView(appList)

        scroll = ScrollView(this).apply {
            isVerticalScrollBarEnabled = false
            overScrollMode = View.OVER_SCROLL_NEVER
            // La lista se difumina al pasar bajo el buscador.
            isVerticalFadingEdgeEnabled = true
            setFadingEdgeLength(dp(28))
            addView(column)
        }

        // Hora grande y alta, fija detrás de la lista.
        val widthDp = resources.configuration.screenWidthDp
        bigClock = TextClock(this).apply {
            format24Hour = "H:mm"
            format12Hour = "h:mm"
            // Trazo grueso (seminegrita) y estirada en vertical, como la hora alta de iOS.
            typeface = font(600)
            fontVariationSettings = "'wght' 600, 'opsz' 32"
            // En dp, no sp: así no se desborda si la letra del sistema está ampliada.
            setTextSize(TypedValue.COMPLEX_UNIT_DIP, widthDp * 0.34f)
            setTextColor(Ui.BIG_CLOCK)
            letterSpacing = -0.03f
            isSingleLine = true
            gravity = Gravity.CENTER
            scaleY = 2.3f
            importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
        }
        val datePattern = DateFormat.getBestDateTimePattern(Locale.getDefault(), "EEEEdMMMM")
        bigDate = TextClock(this).apply {
            format24Hour = datePattern
            format12Hour = datePattern
            textStyle(17f, 600, Ui.BIG_DATE)
            gravity = Gravity.CENTER_HORIZONTAL
            maxLines = 1
            setPadding(dp(Ui.SIDE), dp(16), dp(Ui.SIDE), 0)
            addOnLayoutChangeListener { v, _, _, _, bottom, _, _, _, _ ->
                // El hueco de la lista mide lo que la fecha (menos el margen de arriba de la columna).
                val h = maxOf(0, bottom - v.top - dp(8))
                if (dateGap.layoutParams.height != h) {
                    dateGap.post { dateGap.layoutParams = dateGap.layoutParams.apply { height = h } }
                }
            }
        }
        val content = FrameLayout(this).apply {
            addView(bigDate, FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.TOP
            ))
            addView(bigClock, FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.TOP
            ).apply { topMargin = dp(Ui.BIG_CLOCK_TOP) })
            addView(scroll, ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
        }

        return LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            // Oscurece un poco el fondo de pantalla, más abajo que arriba.
            background = GradientDrawable(
                GradientDrawable.Orientation.TOP_BOTTOM, intArrayOf(Ui.SCRIM_TOP, Ui.SCRIM_BOTTOM)
            )
            addView(buildTopRow(), ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
            addView(content, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f))
            addView(buildDock(), LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { setMargins(dp(Ui.SIDE), dp(8), dp(Ui.SIDE), dp(10)) })
            setOnApplyWindowInsetsListener { v, insets -> applyInsets(v, insets) }
        }
    }

    /** Dock fijo abajo, de cristal, con 4 huecos para las apps que elija el usuario. */
    private fun buildDock(): View {
        dock = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            background = rounded(Ui.GLASS, 28, Ui.GLASS_BORDER)
            setPadding(dp(8), dp(12), dp(8), dp(12))
            visibility = View.GONE   // hasta que se carguen las apps
        }
        return dock
    }

    /**
     * Rellena el dock. Tocar abre la app; mantener pulsado permite cambiarla o quitarla.
     * Un hueco vacío muestra «+» y al tocarlo se elige la app.
     */
    private fun fillDock() {
        dock.removeAllViews()
        store.dockSlots(apps).forEachIndexed { index, app ->
            val icon = if (app == null) emptySlot() else dockIcon(app)
            icon.setOnClickListener { if (app == null) chooseDockApp(index) else launch(app) }
            icon.setOnLongClickListener {
                it.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
                if (app == null) chooseDockApp(index) else showDockMenu(index, app)
                true
            }
            val cell = FrameLayout(this).apply {
                addView(icon, FrameLayout.LayoutParams(dp(56), dp(56), Gravity.CENTER))
            }
            dock.addView(cell, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        }
        updateDockVisibility()
    }

    /** Icono de una app: minimalista (blanco sobre círculo de cristal) u original. */
    private fun dockIcon(app: AppEntry): View {
        val icon = try {
            packageManager.getActivityIcon(app.component)
        } catch (e: Exception) {
            packageManager.defaultActivityIcon
        }
        if (!store.minimalIcons) {
            return ImageView(this).apply {
                setImageDrawable(icon)
                contentDescription = app.label
            }
        }
        val circle = rounded(0x1FFFFFFF, 28, Ui.GLASS_BORDER)
        val glyph = glyphs[app.key]
        if (glyph != null) {
            return ImageView(this).apply {
                setImageDrawable(BitmapDrawable(resources, glyph).apply { setTint(Ui.TEXT) })
                scaleType = ImageView.ScaleType.FIT_CENTER
                setPadding(dp(15), dp(15), dp(15), dp(15))
                background = circle
                contentDescription = app.label
            }
        }
        // Sin icono de una tinta: su inicial, con la misma letra que el resto.
        return TextView(this).apply {
            text = app.label.trim().take(1).uppercase()
            textStyle(22f, 500)
            gravity = Gravity.CENTER
            background = circle
            contentDescription = app.label
        }
    }

    private fun emptySlot(): View = TextView(this).apply {
        text = "+"
        textStyle(24f, 300, Ui.TEXT_TERTIARY)
        gravity = Gravity.CENTER
        background = rounded(0, 28, Ui.GLASS_BORDER)
        contentDescription = getString(R.string.dock_add)
    }

    private fun showDockMenu(index: Int, app: AppEntry) {
        val options = arrayOf(
            getString(R.string.dock_change), getString(R.string.dock_remove), getString(R.string.app_info)
        )
        AlertDialog.Builder(this, android.R.style.Theme_DeviceDefault_Dialog_Alert)
            .setTitle(app.label)
            .setItems(options) { _, which ->
                when (which) {
                    0 -> chooseDockApp(index)
                    1 -> {
                        store.setDockSlot(apps, index, null)
                        fillDock()
                    }
                    2 -> startActivity(
                        Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS)
                            .setData(Uri.fromParts("package", app.component.packageName, null))
                    )
                }
            }
            .show()
    }

    /** Lista de todas las apps para poner una en el hueco [index] del dock. */
    private fun chooseDockApp(index: Int) {
        val all = store.sorted(apps, SortMode.ALPHABETICAL, usage)
        AlertDialog.Builder(this, android.R.style.Theme_DeviceDefault_Dialog_Alert)
            .setTitle(R.string.dock_choose)
            .setItems(all.map { it.label }.toTypedArray()) { _, i ->
                store.setDockSlot(apps, index, all[i])
                fillDock()
            }
            .setNegativeButton(android.R.string.cancel, null)
            .show()
    }

    /** El dock se esconde al buscar o con el teclado abierto. */
    private fun updateDockVisibility() {
        val hide = dock.childCount == 0 || keyboardOpen || search.text.isNotBlank()
        dock.visibility = if (hide) View.GONE else View.VISIBLE
    }

    private fun segment(label: String, onClick: () -> Unit) = TextView(this).apply {
        text = label
        textStyle(13f, 600)
        gravity = Gravity.CENTER
        setOnClickListener { onClick() }
    }

    /** Buscador en cápsula y, a la derecha, el icono de CLauncher, que abre su menú. */
    private fun buildTopRow(): View {
        val searchPill = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            background = rounded(Ui.GLASS, 12, Ui.GLASS_BORDER)
            setPadding(dp(12), 0, 0, 0)
            addView(ImageView(context).apply {
                setImageResource(R.drawable.ic_search)
                imageAlpha = 150
                importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
            }, LinearLayout.LayoutParams(dp(18), dp(18)))
            addView(search, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f))
            setOnClickListener { search.requestFocus() }
        }
        // Icono de CLauncher en trazo blanco, sobre un círculo de cristal como el buscador.
        val icon = ImageView(this).apply {
            setImageResource(R.drawable.ic_clauncher_mark)
            scaleType = ImageView.ScaleType.CENTER
            background = rounded(Ui.GLASS, 22, Ui.GLASS_BORDER)
            contentDescription = getString(R.string.menu_description)
            setOnClickListener { showLauncherMenu() }
        }
        return LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(Ui.SIDE), dp(10), dp(Ui.SIDE - 4), dp(6))
            addView(searchPill, LinearLayout.LayoutParams(0, dp(44), 1f))
            addView(icon, LinearLayout.LayoutParams(dp(44), dp(44)).apply { marginStart = dp(10) })
        }
    }

    /** Deja sitio a las barras del sistema y al teclado. */
    @Suppress("DEPRECATION")
    private fun applyInsets(v: View, insets: WindowInsets): WindowInsets {
        if (Build.VERSION.SDK_INT >= 30) {
            val bars = insets.getInsets(WindowInsets.Type.systemBars())
            val ime = insets.getInsets(WindowInsets.Type.ime())
            val open = ime.bottom > 0
            if (open != keyboardOpen) {
                keyboardOpen = open
                v.post { updateDockVisibility() }
            }
            v.setPadding(bars.left, bars.top, bars.right, maxOf(bars.bottom, ime.bottom))
        } else {
            v.setPadding(
                insets.systemWindowInsetLeft, insets.systemWindowInsetTop,
                insets.systemWindowInsetRight, insets.systemWindowInsetBottom
            )
        }
        return insets
    }

    // ---------- Datos y listas ----------

    private fun loadApps() {
        Thread {
            val loaded = store.loadInstalledApps()
            val pack = IconPack.load(this, store.iconPack)
            val made = loaded.associate { it.key to MinimalIcons.make(packageManager, it.component, pack) }
            runOnUiThread {
                apps = loaded
                glyphs = made
                fillDock()
                refresh()
            }
        }.start()
    }

    private fun loadUsage() {
        Thread {
            val loaded = store.usageTimes()
            runOnUiThread {
                usage = loaded
                refresh()
            }
        }.start()
    }

    /** El orden guardado; si falta el acceso al uso, alfabético. */
    private fun currentSort(): SortMode =
        if (store.sortMode == SortMode.MOST_USED && !store.hasUsageAccess()) SortMode.ALPHABETICAL
        else store.sortMode

    private fun setSort(mode: SortMode) {
        if (mode == SortMode.MOST_USED && !store.hasUsageAccess()) {
            showUsageAccessDialog()
            return
        }
        store.sortMode = mode
        if (mode == SortMode.MOST_USED) loadUsage() else refresh()
    }

    private fun showUsageAccessDialog() {
        AlertDialog.Builder(this, android.R.style.Theme_DeviceDefault_Dialog_Alert)
            .setTitle(R.string.usage_title)
            .setMessage(R.string.usage_message)
            .setPositiveButton(R.string.usage_grant) { _, _ ->
                waitingForUsageAccess = true
                val direct = Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS)
                    .setData(Uri.fromParts("package", packageName, null))
                try {
                    startActivity(direct)
                } catch (e: Exception) {
                    startActivity(Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS))
                }
            }
            .setNegativeButton(android.R.string.cancel, null)
            .show()
    }

    private fun visibleApps(): List<AppEntry> {
        val hidden = store.hiddenKeys()
        return apps.filter { it.key !in hidden }
    }

    /** Vuelve a pintar favoritas y lista según el buscador y el orden. */
    private fun refresh() {
        val apps = visibleApps()
        val query = search.text.toString()
        val searching = query.isNotBlank()

        homeSection.visibility = if (searching) View.GONE else View.VISIBLE
        bigClock.visibility = if (searching) View.INVISIBLE else View.VISIBLE
        bigDate.visibility = bigClock.visibility
        updateDockVisibility()
        sortRow.visibility = if (searching) View.GONE else View.VISIBLE
        appList.removeAllViews()

        if (searching) {
            val results = store.search(apps, query, currentSort(), usage)
            appList.addView(spacer(12))
            appList.addView(
                if (results.isEmpty()) groupCard(listOf(hintRow(getString(R.string.no_results))))
                else appCard(results)
            )
            return
        }

        val byKey = apps.associateBy { it.key }
        val favorites = store.favorites().mapNotNull { byKey[it] }
        favoritesList.removeAllViews()
        favoritesList.addView(
            if (favorites.isEmpty()) groupCard(listOf(hintRow(getString(R.string.favorites_empty))))
            else appCard(favorites)
        )

        val mode = currentSort()
        sortAz.background = if (mode == SortMode.ALPHABETICAL) rounded(Ui.SELECTED, 8) else null
        sortUsed.background = if (mode == SortMode.MOST_USED) rounded(Ui.SELECTED, 8) else null
        sortAz.setTextColor(if (mode == SortMode.ALPHABETICAL) Ui.TEXT else Ui.TEXT_SECONDARY)
        sortUsed.setTextColor(if (mode == SortMode.MOST_USED) Ui.TEXT else Ui.TEXT_SECONDARY)

        val sorted = store.sorted(apps, mode, usage)
        if (mode == SortMode.ALPHABETICAL) {
            // Agrupadas por inicial, como los contactos.
            sorted.groupBy { initial(it.label) }.forEach { (letter, group) ->
                appList.addView(sectionHeader(letter))
                appList.addView(appCard(group))
            }
        } else {
            appList.addView(spacer(16))
            appList.addView(appCard(sorted))
        }
    }

    private fun initial(label: String): String {
        val c = normalize(label).firstOrNull()?.uppercaseChar() ?: return "#"
        return if (c.isLetter()) c.toString() else "#"
    }

    /** Tarjeta de apps; con [stars], las favoritas llevan una estrella a la derecha. */
    private fun appCard(list: List<AppEntry>, stars: Boolean = true) = groupCard(list.map { app ->
        rowText(app.label).apply {
            val star = if (stars && store.isFavorite(app))
                getDrawable(R.drawable.ic_star)!!.mutate().apply { alpha = 170 } else null
            val icon = if (store.listIcons) listIcon(app) else null
            setCompoundDrawablesRelative(null, null, endDrawable(star, icon), null)
            compoundDrawablePadding = dp(12)
            background = pressable()
            setOnClickListener { launch(app) }
            setOnLongClickListener {
                performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
                showAppMenu(app)
                true
            }
        }
    })

    /** Icono minimalista pequeño, en blanco; si no se pudo hacer, la inicial en un círculo. */
    private fun listIcon(app: AppEntry): Drawable {
        val glyph = glyphs[app.key]
        if (glyph != null) {
            return InsetDrawable(BitmapDrawable(resources, glyph).apply { setTint(Ui.TEXT_SECONDARY) }, 0.12f)
        }
        return LetterDrawable(app.label.trim().take(1).uppercase(), font(500), Ui.TEXT_SECONDARY, dpf(1.2f))
    }

    /** Junta la estrella y el icono a la derecha de la fila (cualquiera puede faltar). */
    private fun endDrawable(star: Drawable?, icon: Drawable?): Drawable? {
        val iconSize = dp(26)
        val starSize = dp(16)
        val gap = dp(12)
        if (icon == null) return star?.apply { setBounds(0, 0, starSize, starSize) }
        if (star == null) return icon.apply { setBounds(0, 0, iconSize, iconSize) }
        return LayerDrawable(arrayOf(star, icon)).apply {
            setLayerSize(0, starSize, starSize)
            setLayerGravity(0, Gravity.START or Gravity.CENTER_VERTICAL)
            setLayerSize(1, iconSize, iconSize)
            setLayerGravity(1, Gravity.END or Gravity.CENTER_VERTICAL)
            setBounds(0, 0, starSize + gap + iconSize, iconSize)
        }
    }

    private fun hintRow(message: String) = rowText(message, 15f, Ui.TEXT_TERTIARY).apply {
        maxLines = 3
        setPadding(dp(Ui.ROW_PADDING), dp(14), dp(Ui.ROW_PADDING), dp(14))
    }

    private fun spacer(heightDp: Int) = View(this).apply {
        layoutParams = LinearLayout.LayoutParams(1, dp(heightDp))
    }

    // ---------- Acciones ----------

    private fun launch(app: AppEntry) {
        val intent = Intent(Intent.ACTION_MAIN)
            .addCategory(Intent.CATEGORY_LAUNCHER)
            .setComponent(app.component)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED)
        try {
            startActivity(intent)
            resetHome()
        } catch (e: Exception) {
            Toast.makeText(this, R.string.cannot_open, Toast.LENGTH_SHORT).show()
        }
    }

    private fun showAppMenu(app: AppEntry) {
        val favorite = store.isFavorite(app)
        val options = arrayOf(
            getString(if (favorite) R.string.remove_favorite else R.string.add_favorite),
            getString(R.string.rename),
            getString(R.string.hide),
            getString(R.string.app_info)
        )
        AlertDialog.Builder(this, android.R.style.Theme_DeviceDefault_Dialog_Alert)
            .setTitle(app.label)
            .setItems(options) { _, which ->
                when (which) {
                    0 -> {
                        if (favorite) store.removeFavorite(app) else store.addFavorite(app)
                        refresh()
                    }
                    1 -> showRenameDialog(app)
                    2 -> {
                        store.hide(app)
                        refresh()
                    }
                    3 -> startActivity(
                        Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS)
                            .setData(Uri.fromParts("package", app.component.packageName, null))
                    )
                }
            }
            .show()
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

    /** Menú del icono de CLauncher. */
    private fun showLauncherMenu() {
        val options = arrayOf(
            getString(R.string.hidden_apps), getString(R.string.settings), getString(R.string.settings_home)
        )
        AlertDialog.Builder(this, android.R.style.Theme_DeviceDefault_Dialog_Alert)
            .setItems(options) { _, which ->
                when (which) {
                    0 -> showHiddenAppsDialog()
                    1 -> showSettings()
                    2 -> startActivity(Intent(Settings.ACTION_HOME_SETTINGS))
                }
            }
            .show()
    }

    /** Configuración: de momento, solo «Iconos». Aquí irán más apartados. */
    private fun showSettings() {
        AlertDialog.Builder(this, android.R.style.Theme_DeviceDefault_Dialog_Alert)
            .setTitle(R.string.settings)
            .setItems(arrayOf(getString(R.string.settings_icons))) { _, _ -> showIconSettings() }
            .setNegativeButton(R.string.close, null)
            .show()
    }

    /** Opciones de iconos; cada una cambia al tocarla y el diálogo se vuelve a abrir al día. */
    private fun showIconSettings() {
        val packName = store.iconPack?.let { IconPack.installed(this)[it] } ?: getString(R.string.icon_pack_none)
        val options = arrayOf(
            getString(if (store.minimalIcons) R.string.icons_minimal else R.string.icons_original),
            getString(if (store.listIcons) R.string.list_icons_on else R.string.list_icons_off),
            getString(R.string.icon_pack_current, packName)
        )
        AlertDialog.Builder(this, android.R.style.Theme_DeviceDefault_Dialog_Alert)
            .setTitle(R.string.settings_icons)
            .setItems(options) { _, which ->
                when (which) {
                    0 -> {
                        store.minimalIcons = !store.minimalIcons
                        fillDock()
                        showIconSettings()
                    }
                    1 -> {
                        store.listIcons = !store.listIcons
                        refresh()
                        showIconSettings()
                    }
                    2 -> chooseIconPack()
                }
            }
            .setNegativeButton(R.string.back) { _, _ -> showSettings() }
            .show()
    }

    /** Elegir un paquete de iconos instalado, o ninguno. */
    private fun chooseIconPack() {
        val packs = IconPack.installed(this).entries.sortedBy { it.value.lowercase() }
        if (packs.isEmpty()) {
            AlertDialog.Builder(this, android.R.style.Theme_DeviceDefault_Dialog_Alert)
                .setTitle(R.string.icon_pack)
                .setMessage(R.string.icon_pack_help)
                .setPositiveButton(android.R.string.ok) { _, _ -> showIconSettings() }
                .show()
            return
        }
        val names = listOf(getString(R.string.icon_pack_none)) + packs.map { it.value }
        val current = packs.indexOfFirst { it.key == store.iconPack } + 1
        AlertDialog.Builder(this, android.R.style.Theme_DeviceDefault_Dialog_Alert)
            .setTitle(R.string.icon_pack)
            .setSingleChoiceItems(names.toTypedArray(), current) { dialog, i ->
                store.iconPack = if (i == 0) null else packs[i - 1].key
                dialog.dismiss()
                loadApps()   // vuelve a hacer los iconos con el paquete nuevo
                showIconSettings()
            }
            .show()
    }

    /** Todas las apps; las marcadas están ocultas. Desmarcar vuelve a mostrarlas. */
    private fun showHiddenAppsDialog() {
        val all = store.sorted(apps, SortMode.ALPHABETICAL, usage)
        val hidden = store.hiddenKeys().toMutableSet()
        val checked = BooleanArray(all.size) { all[it].key in hidden }
        AlertDialog.Builder(this, android.R.style.Theme_DeviceDefault_Dialog_Alert)
            .setTitle(getString(R.string.hidden_apps) + " · " + getString(R.string.hidden_apps_help))
            .setMultiChoiceItems(all.map { it.label }.toTypedArray(), checked) { _, i, isChecked ->
                if (isChecked) hidden.add(all[i].key) else hidden.remove(all[i].key)
            }
            .setPositiveButton(android.R.string.ok) { _, _ ->
                store.setHiddenKeys(hidden)
                refresh()
            }
            .setNegativeButton(android.R.string.cancel, null)
            .show()
    }

}
