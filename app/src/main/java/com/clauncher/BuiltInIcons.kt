package com.clauncher

import android.content.ComponentName

/**
 * Iconos de línea propios de CLauncher para apps de sistema que no traen icono
 * temático (sobre todo las de Xiaomi), donde el dibujo sacado del original queda mal.
 */
object BuiltInIcons {

    private val byPackage = mapOf(
        // Cámara
        "com.android.camera" to R.drawable.mi_camera,
        "com.android.camera2" to R.drawable.mi_camera,
        "com.sec.android.app.camera" to R.drawable.mi_camera,
        // Galería
        "com.miui.gallery" to R.drawable.mi_gallery,
        "com.android.gallery3d" to R.drawable.mi_gallery,
        "com.sec.android.gallery3d" to R.drawable.mi_gallery,
        // Ajustes
        "com.android.settings" to R.drawable.mi_settings,
        // Mensajes
        "com.android.mms" to R.drawable.mi_messages,
        "com.samsung.android.messaging" to R.drawable.mi_messages,
        // Reloj, calculadora, calendario, notas
        "com.android.deskclock" to R.drawable.mi_clock,
        "com.sec.android.app.clockpackage" to R.drawable.mi_clock,
        "com.miui.calculator" to R.drawable.mi_calculator,
        "com.android.calculator2" to R.drawable.mi_calculator,
        "com.sec.android.app.popupcalculator" to R.drawable.mi_calculator,
        "com.android.calendar" to R.drawable.mi_calendar,
        "com.xiaomi.calendar" to R.drawable.mi_calendar,
        "com.miui.notes" to R.drawable.mi_notes,
        // Archivos y descargas
        "com.mi.android.globalFileexplorer" to R.drawable.mi_files,
        "com.android.fileexplorer" to R.drawable.mi_files,
        "com.sec.android.app.myfiles" to R.drawable.mi_files,
        "com.android.providers.downloads.ui" to R.drawable.mi_download,
        // Otras de Xiaomi
        "com.miui.weather2" to R.drawable.mi_weather,
        "com.android.soundrecorder" to R.drawable.mi_recorder,
        "com.miui.compass" to R.drawable.mi_compass,
        "com.miui.securitycenter" to R.drawable.mi_security,
        "com.android.thememanager" to R.drawable.mi_themes,
        "com.miui.videoplayer" to R.drawable.mi_video,
        "com.miui.player" to R.drawable.mi_music,
        "com.xiaomi.scanner" to R.drawable.mi_scanner,
        "com.xiaomi.mipicks" to R.drawable.mi_store,
        "com.xiaomi.market" to R.drawable.mi_store,
    )

    /** Todos los iconos de línea, por nombre, para elegirlos a mano en «Cambiar icono». */
    val all: List<Pair<String, Int>> = listOf(
        "mi_phone" to R.drawable.mi_phone,
        "mi_messages" to R.drawable.mi_messages,
        "mi_contacts" to R.drawable.mi_contacts,
        "mi_mail" to R.drawable.mi_mail,
        "mi_camera" to R.drawable.mi_camera,
        "mi_gallery" to R.drawable.mi_gallery,
        "mi_video" to R.drawable.mi_video,
        "mi_music" to R.drawable.mi_music,
        "mi_recorder" to R.drawable.mi_recorder,
        "mi_settings" to R.drawable.mi_settings,
        "mi_security" to R.drawable.mi_security,
        "mi_themes" to R.drawable.mi_themes,
        "mi_clock" to R.drawable.mi_clock,
        "mi_calendar" to R.drawable.mi_calendar,
        "mi_calculator" to R.drawable.mi_calculator,
        "mi_notes" to R.drawable.mi_notes,
        "mi_files" to R.drawable.mi_files,
        "mi_download" to R.drawable.mi_download,
        "mi_weather" to R.drawable.mi_weather,
        "mi_compass" to R.drawable.mi_compass,
        "mi_scanner" to R.drawable.mi_scanner,
        "mi_store" to R.drawable.mi_store,
        "mi_cart" to R.drawable.mi_cart,
        "mi_card" to R.drawable.mi_card,
        "mi_globe" to R.drawable.mi_globe,
        "mi_map" to R.drawable.mi_map,
        "mi_car" to R.drawable.mi_car,
        "mi_plane" to R.drawable.mi_plane,
        "mi_book" to R.drawable.mi_book,
        "mi_fitness" to R.drawable.mi_fitness,
        "mi_coffee" to R.drawable.mi_coffee,
        "mi_heart" to R.drawable.mi_heart,
        "mi_star" to R.drawable.mi_star,
        "mi_bolt" to R.drawable.mi_bolt,
        "mi_crown" to R.drawable.mi_crown,
        "mi_trophy" to R.drawable.mi_trophy,
        "mi_gamepad" to R.drawable.mi_gamepad,
    )

    fun byName(name: String): Int? = all.firstOrNull { it.first == name }?.second

    fun forApp(component: ComponentName): Int? {
        val pkg = component.packageName
        // En Xiaomi el teléfono y los contactos son la misma app con dos entradas.
        if (pkg == "com.android.contacts") {
            val cls = component.className.lowercase()
            return if ("dial" in cls || "twelvekey" in cls) R.drawable.mi_phone else R.drawable.mi_contacts
        }
        return byPackage[pkg]
    }
}
