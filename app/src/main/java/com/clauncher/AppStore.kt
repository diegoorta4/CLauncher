package com.clauncher

import android.Manifest
import android.app.AppOpsManager
import android.app.usage.UsageStatsManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Process
import android.provider.MediaStore
import android.telecom.TelecomManager
import java.text.Collator
import java.text.Normalizer

/**
 * Una app que se puede abrir. `key` identifica la actividad (paquete/clase).
 * `label` es el nombre que se muestra (el propio o el que puso el usuario).
 */
data class AppEntry(val label: String, val originalLabel: String, val component: ComponentName) {
    val key: String = component.flattenToString()
    // Se busca por los dos nombres.
    val searchKey: String = normalize(if (label == originalLabel) label else "$label $originalLabel")
}

/** Carpeta de la pantalla de inicio: en las páginas aparece como «folder:<id>». */
data class Folder(val id: String, var name: String, val apps: MutableList<String>) {
    val key get() = FOLDER_PREFIX + id
}

const val FOLDER_PREFIX = "folder:"

fun isFolderKey(key: String) = key.startsWith(FOLDER_PREFIX)

/** Widget de la pantalla de inicio: «widget:<id>:<columnas>x<filas>». */
const val WIDGET_PREFIX = "widget:"

fun isWidgetKey(key: String) = key.startsWith(WIDGET_PREFIX)

fun widgetKey(id: Int, cols: Int, rows: Int) = "$WIDGET_PREFIX$id:${cols}x$rows"

fun widgetIdOf(key: String) = key.removePrefix(WIDGET_PREFIX).substringBefore(':').toIntOrNull()

/** Cuántas columnas y filas ocupa una pieza de la cuadrícula (las apps y carpetas, una). */
fun spanOf(key: String): Pair<Int, Int> {
    if (!isWidgetKey(key)) return 1 to 1
    val size = key.substringAfterLast(':').split('x')
    return (size.getOrNull(0)?.toIntOrNull() ?: 2) to (size.getOrNull(1)?.toIntOrNull() ?: 2)
}

/**
 * Coloca las piezas en orden, cada una en el primer hueco donde cabe (las apps rodean
 * a los widgets, como en el iPhone). Devuelve la posición (columna, fila) de las que
 * caben y, aparte, las que no.
 */
fun layoutGrid(keys: List<String>, columns: Int, rows: Int): Pair<LinkedHashMap<String, Pair<Int, Int>>, List<String>> {
    val used = Array(rows) { BooleanArray(columns) }
    val placed = LinkedHashMap<String, Pair<Int, Int>>()
    val rest = ArrayList<String>()
    for (key in keys) {
        val (c0, r0) = spanOf(key)
        val c = c0.coerceIn(1, columns)
        val r = r0.coerceIn(1, maxOf(1, rows))
        var spot: Pair<Int, Int>? = null
        search@ for (y in 0..rows - r) for (x in 0..columns - c) {
            if ((y until y + r).all { yy -> (x until x + c).none { xx -> used[yy][xx] } }) {
                spot = x to y
                break@search
            }
        }
        if (spot == null) { rest += key; continue }
        for (yy in spot.second until spot.second + r) for (xx in spot.first until spot.first + c) used[yy][xx] = true
        placed[key] = spot
    }
    return placed to rest
}

enum class SortMode { ALPHABETICAL, MOST_USED }

/** Quita tildes y pasa a minúsculas, para buscar «camara» y encontrar «Cámara». */
fun normalize(text: String): String =
    Normalizer.normalize(text, Normalizer.Form.NFD)
        .replace(Regex("\\p{Mn}+"), "")
        .lowercase()

/**
 * Datos de CLauncher, solo en el móvil: favoritas, orden elegido y tiempo de uso
 * de cada app. Separado de la interfaz para poder reutilizarlo con ControlApps.
 */
class AppStore(private val context: Context) {

    private val prefs = context.getSharedPreferences("clauncher", Context.MODE_PRIVATE)
    private val iconPrefs = context.getSharedPreferences("custom_icons", Context.MODE_PRIVATE)
    private val names = context.getSharedPreferences("custom_names", Context.MODE_PRIVATE)

    fun loadInstalledApps(): List<AppEntry> {
        val pm = context.packageManager
        val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        return pm.queryIntentActivities(intent, 0)
            .filter { it.activityInfo.packageName != context.packageName }
            .map {
                val component = ComponentName(it.activityInfo.packageName, it.activityInfo.name)
                val original = it.loadLabel(pm).toString()
                val custom = names.getString(component.flattenToString(), null)
                AppEntry(custom ?: original, original, component)
            }
    }

    // --- Dock: 4 huecos que elige el usuario ---

    /** Las 4 apps del dock en orden; null es un hueco vacío. Sin elegir, las de [defaultDock]. */
    fun dockSlots(apps: List<AppEntry>): List<AppEntry?> {
        val saved = prefs.getString(KEY_DOCK, null) ?: return defaultDock(apps)
        val byKey = apps.associateBy { it.key }
        return saved.split("\n").take(DOCK_SIZE).map { byKey[it] }
            .let { it + List(DOCK_SIZE - it.size) { null } }
    }

    /** Pone [app] en el hueco [index] del dock (null lo deja vacío). */
    fun setDockSlot(apps: List<AppEntry>, index: Int, app: AppEntry?) {
        val slots = dockSlots(apps).map { it?.key ?: "" }.toMutableList()
        slots[index] = app?.key ?: ""
        prefs.edit().putString(KEY_DOCK, slots.joinToString("\n")).apply()
    }

    /** Iconos minimalistas (blancos, de una tinta) u originales. */
    var minimalIcons: Boolean
        get() = prefs.getBoolean(KEY_MINIMAL_ICONS, true)
        set(value) = prefs.edit().putBoolean(KEY_MINIMAL_ICONS, value).apply()

    /** Icono minimalista a la derecha de cada app de la lista. */
    var listIcons: Boolean
        get() = prefs.getBoolean(KEY_LIST_ICONS, true)
        set(value) = prefs.edit().putBoolean(KEY_LIST_ICONS, value).apply()

    /** Paquete de iconos elegido (nombre del paquete), o null para ninguno. */
    var iconPack: String?
        get() = prefs.getString(KEY_ICON_PACK, null)
        set(value) = prefs.edit().putString(KEY_ICON_PACK, value).apply()

    /** Dock de partida: teléfono, Chrome, WhatsApp y cámara; null si no está instalada. */
    /** Iconos elegidos a mano en «Cambiar icono»: clave de la app → nombre del icono o «letter». */
    fun customIcons(): Map<String, String> =
        iconPrefs.all.mapNotNull { (k, v) -> (v as? String)?.let { k to it } }.toMap()

    fun setCustomIcon(app: AppEntry, name: String?) =
        iconPrefs.edit().apply { if (name == null) remove(app.key) else putString(app.key, name) }.apply()

    /**
     * Páginas de la pantalla de inicio: lista de claves de app por página, en el orden
     * en que se ven. Quita lo desinstalado, lo oculto y lo que está en el dock, añade al
     * final las apps nuevas y reparte lo que no quepa en [perPage] a la página siguiente.
     */
    fun homePages(
        apps: List<AppEntry>, columns: Int, rows: Int, widgetExists: (Int) -> Boolean = { true },
    ): List<List<String>> {
        val visible = apps.map { it.key }.toSet() - hiddenKeys() -
            dockSlots(apps).mapNotNull { it?.key }.toSet()
        val folders = folders()
        // Una carpeta sigue mientras le quede alguna app visible.
        fun keep(key: String) = when {
            isFolderKey(key) -> folders[key.removePrefix(FOLDER_PREFIX)]?.apps?.any { it in visible } == true
            isWidgetKey(key) -> widgetIdOf(key)?.let(widgetExists) == true
            else -> key in visible
        }
        val saved = prefs.getString(KEY_HOME_PAGES, null)
            ?.split('\n')?.map { line -> line.split('|').filter { it.isNotEmpty() && keep(it) } }
            ?: emptyList()
        val placed = saved.flatten().flatMap { key ->
            if (isFolderKey(key)) folders[key.removePrefix(FOLDER_PREFIX)]?.apps.orEmpty() else listOf(key)
        }.toSet()
        val missing = apps.filter { it.key in visible && it.key !in placed }
            .sortedBy { normalize(it.label) }.map { it.key }
        val pages = saved.map { it.toMutableList() }.toMutableList()
        if (pages.isEmpty()) pages.add(mutableListOf())
        pages.last().addAll(missing)
        // Lo que no cabe pasa a la página siguiente.
        var i = 0
        while (i < pages.size) {
            val rest = layoutGrid(pages[i], columns, rows).second
            if (rest.isNotEmpty()) {
                pages[i].removeAll(rest.toSet())
                if (i + 1 >= pages.size) pages.add(mutableListOf())
                pages[i + 1].addAll(0, rest)
            }
            i++
        }
        // No se guarda: el orden guardado solo cambia cuando se mueve una app a mano.
        return pages.filter { it.isNotEmpty() }.ifEmpty { listOf(mutableListOf()) }
    }

    // --- Carpetas: una por línea, «id<TAB>nombre<TAB>app|app|…» ---

    fun folders(): MutableMap<String, Folder> {
        val map = LinkedHashMap<String, Folder>()
        prefs.getString(KEY_FOLDERS, "")!!.split('\n').forEach { line ->
            val parts = line.split('\t')
            if (parts.size == 3) map[parts[0]] = Folder(parts[0], parts[1], parts[2].split('|').filter { it.isNotEmpty() }.toMutableList())
        }
        return map
    }

    fun saveFolders(folders: Map<String, Folder>) = prefs.edit().putString(
        KEY_FOLDERS,
        folders.values.filter { it.apps.isNotEmpty() }.joinToString("\n") {
            "${it.id}\t${it.name.replace('\t', ' ').replace('\n', ' ')}\t${it.apps.joinToString("|")}"
        }
    ).apply()

    // --- Widgets de la página de widgets, en orden ---

    fun widgetIds(): List<Int> =
        prefs.getString(KEY_WIDGETS, "")!!.split(',').mapNotNull { it.toIntOrNull() }

    fun saveWidgetIds(ids: List<Int>) = prefs.edit().putString(KEY_WIDGETS, ids.joinToString(",")).apply()

    /** Widgets que no se quieren ver en la galería (componentes, uno por línea). */
    fun hiddenWidgets(): Set<String> =
        prefs.getString("hidden_widgets", "")!!.split('\n').filter { it.isNotBlank() }.toSet()

    fun saveHiddenWidgets(set: Set<String>) =
        prefs.edit().putString("hidden_widgets", set.joinToString("\n")).apply()

    fun saveHomePages(pages: List<List<String>>) =
        prefs.edit().putString(KEY_HOME_PAGES, pages.joinToString("\n") { it.joinToString("|") }).apply()

    /** Iconos minimalistas (blancos sobre cristal) en vez de los originales. De partida, originales. */
    // --- Recientes del buscador: apps abiertas y búsquedas hechas, la última primero ---

    fun recentApps(): List<String> =
        prefs.getString(KEY_RECENT_APPS, "")!!.split('\n').filter { it.isNotEmpty() }

    fun addRecentApp(key: String) = prefs.edit().putString(
        KEY_RECENT_APPS, (listOf(key) + recentApps().filter { it != key }).take(RECENT_APPS).joinToString("\n")
    ).apply()

    fun recentSearches(): List<String> =
        prefs.getString(KEY_RECENT_SEARCHES, "")!!.split('\n').filter { it.isNotEmpty() }

    fun addRecentSearch(query: String) {
        val q = query.trim().replace('\n', ' ')
        if (q.isEmpty()) return
        prefs.edit().putString(
            KEY_RECENT_SEARCHES,
            (listOf(q) + recentSearches().filter { !it.equals(q, ignoreCase = true) }).take(RECENT_SEARCHES).joinToString("\n")
        ).apply()
    }

    fun clearRecentSearches() = prefs.edit().remove(KEY_RECENT_SEARCHES).apply()

    var homeMinimal: Boolean
        get() = prefs.getBoolean(KEY_HOME_MINIMAL, false)
        set(value) = prefs.edit().putBoolean(KEY_HOME_MINIMAL, value).apply()

    /** Apps en cuadrícula de 4 por fila, como un móvil normal, en vez de en lista. */
    var gridView: Boolean
        get() = prefs.getBoolean(KEY_GRID_VIEW, false)
        set(value) = prefs.edit().putBoolean(KEY_GRID_VIEW, value).apply()

    /** En la cuadrícula, iconos minimalistas (de partida) u originales. */
    var gridMinimal: Boolean
        get() = prefs.getBoolean(KEY_GRID_MINIMAL, true)
        set(value) = prefs.edit().putBoolean(KEY_GRID_MINIMAL, value).apply()

    fun defaultDock(apps: List<AppEntry>): List<AppEntry?> {
        val pm = context.packageManager
        fun byPackage(vararg packages: String?): AppEntry? =
            packages.firstNotNullOfOrNull { p -> apps.firstOrNull { it.component.packageName == p } }
        fun defaultFor(intent: Intent): String? =
            pm.resolveActivity(intent, PackageManager.MATCH_DEFAULT_ONLY)?.activityInfo?.packageName
                ?.takeIf { it != "android" }   // "android" es el selector, no hay app por defecto

        val dialer = context.getSystemService(TelecomManager::class.java)?.defaultDialerPackage
        return listOf(
            byPackage(dialer, defaultFor(Intent(Intent.ACTION_DIAL)),
                "com.google.android.dialer", "com.android.dialer", "com.android.contacts"),
            byPackage("com.android.chrome", "com.chrome.beta"),
            byPackage("com.whatsapp", "com.whatsapp.w4b"),
            byPackage(defaultFor(Intent(MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA)),
                "com.android.camera", "com.google.android.GoogleCamera", "com.android.camera2"),
        )
    }

    // --- Nombres propios ---

    /** Cambia el nombre que se muestra; vacío vuelve al original. */
    fun rename(app: AppEntry, name: String) {
        val clean = name.trim()
        names.edit().apply {
            if (clean.isEmpty() || clean == app.originalLabel) remove(app.key) else putString(app.key, clean)
        }.apply()
    }

    // --- Apps ocultas: no salen en la lista, ni en favoritas, ni al buscar ---

    fun hiddenKeys(): Set<String> = prefs.getStringSet(KEY_HIDDEN, emptySet())!!.toSet()

    fun setHiddenKeys(keys: Set<String>) = prefs.edit().putStringSet(KEY_HIDDEN, keys).apply()

    fun hide(app: AppEntry) = setHiddenKeys(hiddenKeys() + app.key)

    // --- Favoritas, en el orden en que se añadieron ---

    fun favorites(): List<String> =
        prefs.getString(KEY_FAVORITES, "")!!.split('\n').filter { it.isNotEmpty() }

    fun isFavorite(app: AppEntry) = app.key in favorites()

    fun addFavorite(app: AppEntry) {
        if (!isFavorite(app)) saveFavorites(favorites() + app.key)
    }

    fun removeFavorite(app: AppEntry) = saveFavorites(favorites() - app.key)

    private fun saveFavorites(list: List<String>) =
        prefs.edit().putString(KEY_FAVORITES, list.joinToString("\n")).apply()

    // --- Tiempo de uso (permiso «Acceso al uso», que el usuario activa en Ajustes) ---

    fun hasUsageAccess(): Boolean {
        val appOps = context.getSystemService(AppOpsManager::class.java)
        val mode = appOps.unsafeCheckOpNoThrow(
            AppOpsManager.OPSTR_GET_USAGE_STATS, Process.myUid(), context.packageName
        )
        return if (mode == AppOpsManager.MODE_DEFAULT) {
            context.checkSelfPermission(Manifest.permission.PACKAGE_USAGE_STATS) ==
                PackageManager.PERMISSION_GRANTED
        } else {
            mode == AppOpsManager.MODE_ALLOWED
        }
    }

    /** Milisegundos en primer plano de cada paquete en los últimos [USAGE_DAYS] días. */
    fun usageTimes(): Map<String, Long> {
        if (!hasUsageAccess()) return emptyMap()
        val usm = context.getSystemService(UsageStatsManager::class.java)
        val end = System.currentTimeMillis()
        val start = end - USAGE_DAYS * 24L * 60 * 60 * 1000
        return usm.queryAndAggregateUsageStats(start, end)
            .mapValues { it.value.totalTimeInForeground }
    }

    // --- Orden ---

    var sortMode: SortMode
        get() = SortMode.entries.getOrElse(prefs.getInt(KEY_SORT, 0)) { SortMode.ALPHABETICAL }
        set(value) = prefs.edit().putInt(KEY_SORT, value.ordinal).apply()

    /** Ordena por nombre, o por tiempo de uso y, a igual tiempo, por nombre. */
    fun sorted(
        apps: List<AppEntry>,
        mode: SortMode,
        usage: Map<String, Long>,
    ): List<AppEntry> {
        val collator = Collator.getInstance()
        val alphabetical = Comparator<AppEntry> { a, b -> collator.compare(a.label, b.label) }
        return when (mode) {
            SortMode.ALPHABETICAL -> apps.sortedWith(alphabetical)
            SortMode.MOST_USED -> apps.sortedWith(
                compareByDescending<AppEntry> { usage[it.component.packageName] ?: 0L }
                    .then(alphabetical)
            )
        }
    }

    /** Apps cuyo nombre contiene el texto: primero las que empiezan por él. */
    fun search(
        apps: List<AppEntry>,
        query: String,
        mode: SortMode,
        usage: Map<String, Long>,
    ): List<AppEntry> {
        val q = normalize(query.trim())
        if (q.isEmpty()) return emptyList()
        return sorted(apps.filter { q in it.searchKey }, mode, usage).sortedBy { app ->
            when {
                app.searchKey.startsWith(q) -> 0
                app.searchKey.split(' ').any { it.startsWith(q) } -> 1
                else -> 2
            }
        }
    }

    companion object {
        const val KEY_FAVORITES = "favorites"
        const val KEY_SORT = "sort_mode"
        const val KEY_HIDDEN = "hidden"
        const val KEY_DOCK = "dock"
        const val KEY_MINIMAL_ICONS = "minimal_icons"
        const val KEY_LIST_ICONS = "list_icons"
        const val KEY_ICON_PACK = "icon_pack"
        const val DOCK_SIZE = 4
        const val ICON_LETTER = "letter"
        const val KEY_GRID_VIEW = "grid_view"
        const val KEY_HOME_PAGES = "home_pages"
        const val KEY_FOLDERS = "folders"
        const val KEY_WIDGETS = "widgets"
        const val KEY_HOME_MINIMAL = "home_minimal"
        const val KEY_RECENT_APPS = "recent_apps"
        const val KEY_RECENT_SEARCHES = "recent_searches"
        const val RECENT_APPS = 8
        const val RECENT_SEARCHES = 4
        const val KEY_GRID_MINIMAL = "grid_minimal"
        const val USAGE_DAYS = 7
    }
}
