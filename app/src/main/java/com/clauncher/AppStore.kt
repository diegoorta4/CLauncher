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
        const val KEY_GRID_MINIMAL = "grid_minimal"
        const val USAGE_DAYS = 7
    }
}
