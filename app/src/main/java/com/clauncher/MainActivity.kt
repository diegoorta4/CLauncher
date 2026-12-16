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
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.WindowInsets
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import android.widget.EditText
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
    private lateinit var homeSection: LinearLayout   // reloj, fecha y favoritas
    private lateinit var favoritesList: LinearLayout
    private lateinit var sortRow: LinearLayout
    private lateinit var sortAz: TextView
    private lateinit var sortUsed: TextView
    private lateinit var appList: LinearLayout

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
            style(20f)
            setHintTextColor(0x99FFFFFF.toInt())
            background = null
            isSingleLine = true
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS or
                InputType.TYPE_TEXT_VARIATION_FILTER
            imeOptions = EditorInfo.IME_ACTION_GO
            setPadding(dp(32), dp(16), dp(8), dp(16))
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
            setPadding(dp(32), dp(24), dp(32), dp(48))
        }

        homeSection = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        homeSection.addView(TextClock(this).apply {
            format24Hour = "HH:mm"
            format12Hour = "h:mm"
            style(56f)
        })
        val datePattern = DateFormat.getBestDateTimePattern(Locale.getDefault(), "EEEEdMMMM")
        homeSection.addView(TextClock(this).apply {
            format24Hour = datePattern
            format12Hour = datePattern
            style(18f)
            setPadding(0, 0, 0, dp(32))
        })
        favoritesList = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        homeSection.addView(favoritesList)
        column.addView(homeSection)

        sortAz = TextView(this).apply {
            text = getString(R.string.sort_az)
            style(14f)
            setPadding(0, dp(8), dp(24), dp(8))
            setOnClickListener { setSort(SortMode.ALPHABETICAL) }
        }
        sortUsed = TextView(this).apply {
            text = getString(R.string.sort_used)
            style(14f)
            setPadding(0, dp(8), dp(24), dp(8))
            setOnClickListener { setSort(SortMode.MOST_USED) }
        }
        sortRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(0, dp(32), 0, dp(8))
            addView(sortAz)
            addView(sortUsed)
        }
        column.addView(sortRow)

        appList = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        column.addView(appList)


        scroll = ScrollView(this).apply {
            isVerticalScrollBarEnabled = false
            addView(column)
        }

        return LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            addView(buildTopRow(), ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
            addView(scroll, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f))
            setOnApplyWindowInsetsListener { v, insets -> applyInsets(v, insets) }
        }
    }

    /** Buscador y, a la derecha, el icono de CLauncher, que abre su menú. */
    private fun buildTopRow(): View {
        val icon = ImageView(this).apply {
            setImageResource(R.mipmap.ic_launcher)
            contentDescription = getString(R.string.menu_description)
            alpha = 0.85f
            setPadding(dp(8), dp(8), dp(8), dp(8))
            setOnClickListener { showLauncherMenu() }
        }
        return LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, 0, dp(20), 0)
            addView(search, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
            addView(icon, LinearLayout.LayoutParams(dp(44), dp(44)))
        }
    }

    /** Deja sitio a las barras del sistema y al teclado. */
    @Suppress("DEPRECATION")
    private fun applyInsets(v: View, insets: WindowInsets): WindowInsets {
        if (Build.VERSION.SDK_INT >= 30) {
            val bars = insets.getInsets(WindowInsets.Type.systemBars())
            val ime = insets.getInsets(WindowInsets.Type.ime())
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
            runOnUiThread {
                apps = loaded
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
        sortRow.visibility = if (searching) View.GONE else View.VISIBLE

        if (searching) {
            val results = store.search(apps, query, currentSort(), usage)
            fillList(appList, results)
            if (results.isEmpty()) appList.addView(hintText(getString(R.string.no_results)))
            return
        }

        val byKey = apps.associateBy { it.key }
        val favorites = store.favorites().mapNotNull { byKey[it] }
        fillList(favoritesList, favorites)
        if (favorites.isEmpty()) favoritesList.addView(hintText(getString(R.string.favorites_empty)))

        val mode = currentSort()
        sortAz.alpha = if (mode == SortMode.ALPHABETICAL) 1f else 0.5f
        sortUsed.alpha = if (mode == SortMode.MOST_USED) 1f else 0.5f
        fillList(appList, store.sorted(apps, mode, usage))
    }

    private fun fillList(container: LinearLayout, list: List<AppEntry>) {
        container.removeAllViews()
        for (app in list) {
            container.addView(TextView(this).apply {
                text = app.label
                style(22f)
                setPadding(0, dp(10), 0, dp(10))
                setOnClickListener { launch(app) }
                setOnLongClickListener { showAppMenu(app); true }
            })
        }
    }

    private fun hintText(message: String) = TextView(this).apply {
        text = message
        style(14f)
        alpha = 0.6f
        setPadding(0, dp(10), 0, dp(10))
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
        val options = arrayOf(getString(R.string.hidden_apps), getString(R.string.settings_home))
        AlertDialog.Builder(this, android.R.style.Theme_DeviceDefault_Dialog_Alert)
            .setItems(options) { _, which ->
                when (which) {
                    0 -> showHiddenAppsDialog()
                    1 -> startActivity(Intent(Settings.ACTION_HOME_SETTINGS))
                }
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

    private fun TextView.style(sizeSp: Float) {
        setTextColor(Color.WHITE)
        setTextSize(TypedValue.COMPLEX_UNIT_SP, sizeSp)
        setShadowLayer(4f, 0f, 1f, 0x80000000.toInt())
        gravity = Gravity.START
    }

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()
}
