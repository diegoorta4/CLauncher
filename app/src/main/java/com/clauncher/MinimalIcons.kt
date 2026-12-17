package com.clauncher

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.content.res.Resources
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Rect
import android.graphics.drawable.AdaptiveIconDrawable
import android.graphics.drawable.Drawable
import android.os.Build
import org.xmlpull.v1.XmlPullParser
import org.xmlpull.v1.XmlPullParserFactory

/**
 * Iconos minimalistas: el dibujo de cada app en blanco sobre transparente, recortado
 * y centrado para que todos tengan el mismo tamaño. En orden de preferencia:
 * 1. el paquete de iconos elegido, si tiene el de esa app;
 * 2. el icono «temático» de una tinta que trae la app (Android 13 o posterior);
 * 3. la capa delantera del icono adaptable, si es un dibujo sobre transparente;
 * 4. el dibujo separado del color de fondo del icono original.
 * Si nada funciona, el mando para los juegos y null (la inicial) para el resto.
 * [custom] es el icono elegido a mano en «Cambiar icono»: va por delante de todo.
 */
object MinimalIcons {

    private const val SIZE = 256   // px a los que se dibuja el icono para analizarlo

    fun make(context: Context, component: ComponentName, pack: IconSource?, custom: String? = null): Bitmap? = try {
        when (custom) {
            AppStore.ICON_LETTER -> null
            null -> automatic(context, component, pack)
            else -> (if (':' in custom) BundledPacks.icon(context, custom)?.let { fromPack(it) }
                else BuiltInIcons.byName(custom)?.let { builtIn(context, it) })
                ?: automatic(context, component, pack)
        }
    } catch (e: Exception) {
        null
    }

    private fun builtIn(context: Context, id: Int) = glyphFromAlpha(render(context.getDrawable(id)!!), true)

    /** Icono de un paquete: dibujo sobre transparente o, si trae fondo, separado del fondo. */
    private fun fromPack(d: Drawable): Bitmap? = render(d)
        .let { glyphFromAlpha(it, false) ?: glyphFromColors(it) ?: glyphFromAlpha(it, true) }

    private fun automatic(context: Context, component: ComponentName, pack: IconSource?): Bitmap? =
        pack?.drawableFor(component)?.let { fromPack(it) }
            ?: run {
                val icon = context.packageManager.getActivityIcon(component)
                val adaptive = icon as? AdaptiveIconDrawable
                val mono = if (Build.VERSION.SDK_INT >= 33) adaptive?.monochrome else null
                // El icono temático lo ha dibujado la propia app: se respeta siempre.
                mono?.let { glyphFromAlpha(render(it), true) }
                    ?: BuiltInIcons.forApp(component)?.let { builtIn(context, it) }
                    ?: adaptive?.foreground?.let { glyphFromAlpha(render(it), false) }
                    ?: glyphFromColors(render(icon))
                    // Juegos con el icono a todo color (Brawl Stars, Clash Royale…): un mando.
                    ?: if (isGame(context, component)) builtIn(context, R.drawable.mi_gamepad) else null
            }

    private fun isGame(context: Context, component: ComponentName): Boolean = try {
        val info = context.packageManager.getApplicationInfo(component.packageName, 0)
        @Suppress("DEPRECATION")
        info.category == ApplicationInfo.CATEGORY_GAME || (info.flags and ApplicationInfo.FLAG_IS_GAME) != 0
    } catch (e: Exception) {
        false
    }

    private fun render(d: Drawable): Bitmap {
        val bmp = Bitmap.createBitmap(SIZE, SIZE, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        val old = Rect(d.bounds)
        d.setBounds(0, 0, SIZE, SIZE)
        d.draw(canvas)
        d.bounds = old
        return bmp
    }

    /**
     * Usa la transparencia. Con [trusted] (icono temático, paquete de iconos o icono
     * propio de CLauncher) vale tal cual. Si no, se descarta lo que parece un fondo
     * lleno o una mancha maciza (un logo redondo de color quedaría como un círculo
     * blanco sin detalle) para probar después con los colores.
     */
    private fun glyphFromAlpha(bmp: Bitmap, trusted: Boolean): Bitmap? {
        val px = IntArray(SIZE * SIZE)
        bmp.getPixels(px, 0, SIZE, 0, 0, SIZE, SIZE)
        val alpha = IntArray(px.size) { Color.alpha(px[it]) }
        val covered = alpha.count { it > 128 }
        if (covered < px.size * 0.005f) return null
        if (trusted) return crop(alpha, checkShape = false)
        if (covered > px.size * 0.45f) return null
        run {
            var l = SIZE; var t = SIZE; var r = -1; var b = -1
            for (i in alpha.indices) if (alpha[i] > 128) {
                val x = i % SIZE; val y = i / SIZE
                if (x < l) l = x; if (x > r) r = x; if (y < t) t = y; if (y > b) b = y
            }
            val box = (r - l + 1) * (b - t + 1)
            if (covered > box * 0.7f) return null
        }
        return crop(alpha, checkShape = true)
    }

    /**
     * Para iconos con fondo de color: el fondo es el color del borde del icono (lo
     * primero opaco de cada fila y columna) y lo que se distingue de él es el dibujo,
     * que pasa a blanco.
     */
    private fun glyphFromColors(bmp: Bitmap): Bitmap? {
        val px = IntArray(SIZE * SIZE)
        bmp.getPixels(px, 0, SIZE, 0, 0, SIZE, SIZE)
        val opaque = px.count { Color.alpha(it) >= 200 }
        if (opaque == 0) return null
        val counts = HashMap<Int, Int>()
        fun edge(i: Int) {
            val p = px[i]
            val bucket = (Color.red(p) shr 4 shl 8) or (Color.green(p) shr 4 shl 4) or (Color.blue(p) shr 4)
            counts[bucket] = (counts[bucket] ?: 0) + 1
        }
        // Se mira un poco hacia dentro del borde (6 px) para saltar el antialiasing.
        for (y in 0 until SIZE) {
            val row = y * SIZE
            val first = (0 until SIZE).firstOrNull { Color.alpha(px[row + it]) >= 200 } ?: continue
            val last = (SIZE - 1 downTo 0).first { Color.alpha(px[row + it]) >= 200 }
            if (last - first > 12) { edge(row + first + 6); edge(row + last - 6) }
        }
        for (x in 0 until SIZE) {
            val first = (0 until SIZE).firstOrNull { Color.alpha(px[it * SIZE + x]) >= 200 } ?: continue
            val last = (SIZE - 1 downTo 0).first { Color.alpha(px[it * SIZE + x]) >= 200 }
            if (last - first > 12) { edge((first + 6) * SIZE + x); edge((last - 6) * SIZE + x) }
        }
        if (counts.isEmpty()) return null
        val bg = counts.maxByOrNull { it.value }!!.key
        val br = ((bg shr 8) and 15) * 16 + 8
        val bgG = ((bg shr 4) and 15) * 16 + 8
        val bb = (bg and 15) * 16 + 8
        var drawn = 0
        val alpha = IntArray(px.size) { i ->
            val p = px[i]
            val a = Color.alpha(p)
            if (a < 128) return@IntArray 0
            val dist = Math.abs(Color.red(p) - br) + Math.abs(Color.green(p) - bgG) + Math.abs(Color.blue(p) - bb)
            val v = ((dist - 70) * 255 / 90).coerceIn(0, 255) * a / 255
            if (v > 128) drawn++
            v
        }
        val share = drawn.toFloat() / opaque
        if (share < 0.02f || share > 0.6f) return null
        return crop(alpha, checkShape = true)
    }

    /** Recorta al dibujo y lo centra en un cuadrado, en blanco. */
    private fun crop(alpha: IntArray, checkShape: Boolean): Bitmap? {
        var l = SIZE; var t = SIZE; var r = -1; var b = -1
        for (y in 0 until SIZE) for (x in 0 until SIZE) {
            if (alpha[y * SIZE + x] > 40) {
                if (x < l) l = x
                if (x > r) r = x
                if (y < t) t = y
                if (y > b) b = y
            }
        }
        if (r < l || b < t) return null
        val w = r - l + 1
        val h = b - t + 1
        // Un logo muy alargado (un nombre escrito) quedaría diminuto: mejor la inicial.
        if (checkShape && maxOf(w, h) > minOf(w, h) * 2.6f) return null
        val side = maxOf(w, h)
        val out = Bitmap.createBitmap(side, side, Bitmap.Config.ARGB_8888)
        val dx = (side - w) / 2
        val dy = (side - h) / 2
        for (y in 0 until h) for (x in 0 until w) {
            val a = alpha[(t + y) * SIZE + (l + x)]
            if (a > 0) out.setPixel(dx + x, dy + y, Color.argb(a, 255, 255, 255))
        }
        return out
    }
}

/** Paquete de iconos de Google Play (formato de ADW/Nova: archivo appfilter.xml). */
class IconPack(private val pm: PackageManager, val packageName: String) : IconSource {

    private val res: Resources = pm.getResourcesForApplication(packageName)
    private val map: Map<String, String> = parseAppFilter()

    override fun drawableFor(component: ComponentName): Drawable? {
        val name = map["ComponentInfo{${component.packageName}/${component.className}}"] ?: return null
        val id = res.getIdentifier(name, "drawable", packageName)
        return if (id == 0) null else res.getDrawable(id, null)
    }

    private fun parseAppFilter(): Map<String, String> {
        val result = HashMap<String, String>()
        val id = res.getIdentifier("appfilter", "xml", packageName)
        val parser: XmlPullParser = if (id != 0) res.getXml(id) else {
            XmlPullParserFactory.newInstance().newPullParser().apply {
                setInput(res.assets.open("appfilter.xml"), "utf-8")
            }
        }
        while (parser.next() != XmlPullParser.END_DOCUMENT) {
            if (parser.eventType == XmlPullParser.START_TAG && parser.name == "item") {
                val component = parser.getAttributeValue(null, "component")
                val drawable = parser.getAttributeValue(null, "drawable")
                if (component != null && drawable != null) result[component] = drawable
            }
        }
        return result
    }

    companion object {
        private val ACTIONS = listOf("org.adw.launcher.THEMES", "com.novalauncher.THEME")

        /** Paquetes de iconos instalados: paquete -> nombre. */
        fun installed(context: Context): Map<String, String> {
            val pm = context.packageManager
            return ACTIONS.flatMap { pm.queryIntentActivities(Intent(it), 0) }
                .associate { it.activityInfo.packageName to it.loadLabel(pm).toString() }
        }

        /** El paquete elegido: uno instalado o uno incluido («bundled:arcticons»). */
        fun load(context: Context, packageName: String?): IconSource? = try {
            if (packageName != null && packageName.startsWith(BundledPacks.PREFIX))
                BundledPacks.get(context, packageName.removePrefix(BundledPacks.PREFIX))
            else packageName?.let { IconPack(context.packageManager, it) }
        } catch (e: Exception) {
            null   // desinstalado o con un formato que no se entiende
        }
    }
}
