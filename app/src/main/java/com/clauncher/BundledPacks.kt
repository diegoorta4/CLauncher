package com.clauncher

import android.content.ComponentName
import android.content.Context
import android.graphics.Canvas
import android.graphics.ColorFilter
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PixelFormat
import android.graphics.drawable.Drawable
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.math.tan

/** Algo que da un icono para cada app: un paquete instalado o uno incluido en CLauncher. */
interface IconSource {
    fun drawableFor(component: ComponentName): Drawable?
}

/**
 * Paquetes de iconos incluidos en CLauncher, en `assets/packs/<id>/` (formato propio,
 * convertido de sus SVG): `map.txt` (componente → icono) y un `.txt` por icono.
 * - Arcticons, iconos CC BY-SA 4.0 de Arcticons Team (https://github.com/Arcticons-Team/Arcticons).
 * - Lawnicons, Apache 2.0, de Lawnchair (https://github.com/LawnchairLauncher/lawnicons).
 */
object BundledPacks {
    const val PREFIX = "bundled:"

    class Info(val id: String, val label: String, val strokeScale: Float)

    val all = listOf(
        Info("arcticons", "Arcticons", 2.2f),   // trazo muy fino de origen: se engorda
        Info("lawnicons", "Lawnicons", 1f),
    )

    private val cache = HashMap<String, BundledPack>()

    fun get(context: Context, id: String): BundledPack? = synchronized(cache) {
        val info = all.firstOrNull { it.id == id } ?: return null
        cache.getOrPut(id) { BundledPack(context.applicationContext, info) }
    }

    /** Icono «paquete:nombre», como se guarda en «Cambiar icono». */
    fun icon(context: Context, ref: String): Drawable? {
        val (id, name) = ref.split(':', limit = 2).takeIf { it.size == 2 } ?: return null
        return get(context, id)?.icon(name)
    }
}

class BundledPack(private val context: Context, val info: BundledPacks.Info) : IconSource {

    private val byComponent = HashMap<String, String>()
    private val byPackage = HashMap<String, String>()

    init {
        context.assets.open("packs/${info.id}/map.txt").bufferedReader().useLines { lines ->
            lines.forEach { line ->
                val tab = line.indexOf('\t')
                if (tab > 0) {
                    val component = line.substring(0, tab)
                    val name = line.substring(tab + 1)
                    byComponent[component] = name
                    byPackage.putIfAbsent(component.substringBefore('/'), name)
                }
            }
        }
    }

    /** Nombres de todos los iconos, para buscar. */
    val names: List<String> by lazy {
        (context.assets.list("packs/${info.id}") ?: emptyArray())
            .filter { it.endsWith(".txt") && it != "map.txt" }
            .map { it.removeSuffix(".txt") }
            .sorted()
    }

    fun nameFor(component: ComponentName): String? =
        byComponent["${component.packageName}/${component.className}"] ?: byPackage[component.packageName]

    override fun drawableFor(component: ComponentName): Drawable? = nameFor(component)?.let { icon(it) }

    fun icon(name: String): Drawable? = try {
        context.assets.open("packs/${info.id}/$name.txt").bufferedReader().use { reader ->
            val size = reader.readLine().split(' ')
            val shapes = reader.lineSequence().filter { it.isNotBlank() }.map { parseShape(it) }.toList()
            PackIconDrawable(size[0].toFloat(), size[1].toFloat(), shapes, info.strokeScale)
        }
    } catch (e: Exception) {
        null
    }

    /** Busca iconos cuyo nombre contenga [query] (sin tildes ni espacios). */
    fun search(query: String, limit: Int): List<String> {
        val q = normalize(query).replace(" ", "_")
        if (q.length < 2) return emptyList()
        val starts = names.filter { it.startsWith(q) }
        val contains = names.filter { !it.startsWith(q) && q in it }
        return (starts + contains).take(limit)
    }

    private fun parseShape(line: String): PackIconDrawable.Shape {
        // "<tipo> <grosor> <matriz|-> <path>"
        val p1 = line.indexOf(' ')
        val p2 = line.indexOf(' ', p1 + 1)
        val p3 = line.indexOf(' ', p2 + 1)
        val kind = line[0]
        val width = line.substring(p1 + 1, p2).toFloat()
        val m = line.substring(p2 + 1, p3)
        val path = SvgPath.parse(line.substring(p3 + 1))
        if (m != "-") {
            val v = m.split(',').map { it.toFloat() }
            path.transform(Matrix().apply {
                setValues(floatArrayOf(v[0], v[2], v[4], v[1], v[3], v[5], 0f, 0f, 1f))
            })
        }
        if (kind == 'E') path.fillType = Path.FillType.EVEN_ODD
        return PackIconDrawable.Shape(kind, width, path)
    }
}

/** Dibuja en blanco los trazos y rellenos de un icono de paquete incluido. */
class PackIconDrawable(
    private val w: Float, private val h: Float,
    private val shapes: List<Shape>, private val strokeScale: Float,
) : Drawable() {

    class Shape(val kind: Char, val width: Float, val path: Path)

    private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0xFFFFFFFF.toInt()
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }

    override fun draw(canvas: Canvas) {
        val b = bounds
        val scale = minOf(b.width() / w, b.height() / h)
        canvas.save()
        canvas.translate(b.left + (b.width() - w * scale) / 2, b.top + (b.height() - h * scale) / 2)
        canvas.scale(scale, scale)
        for (s in shapes) {
            if (s.kind != 'S') {
                paint.style = Paint.Style.FILL
                canvas.drawPath(s.path, paint)
            }
            if (s.kind == 'S' || s.kind == 'B') {
                paint.style = Paint.Style.STROKE
                paint.strokeWidth = s.width * strokeScale
                canvas.drawPath(s.path, paint)
            }
        }
        canvas.restore()
    }

    override fun setAlpha(alpha: Int) { paint.alpha = alpha }
    override fun setColorFilter(colorFilter: ColorFilter?) { paint.colorFilter = colorFilter }
    @Deprecated("Deprecated in Java")
    override fun getOpacity() = PixelFormat.TRANSLUCENT
    override fun getIntrinsicWidth() = 96
    override fun getIntrinsicHeight() = 96
}

/** Lee datos de path SVG en coordenadas absolutas (M L H V C S Q T A Z), como los deja el conversor. */
object SvgPath {

    fun parse(d: String): Path {
        val path = Path()
        val t = Tokens(d)
        var cmd = 'M'
        var x = 0f; var y = 0f            // punto actual
        var sx = 0f; var sy = 0f          // inicio del subtrazo
        var cx = 0f; var cy = 0f          // último punto de control (para S y T)
        var last = ' '
        while (t.more()) {
            if (t.isCommand()) cmd = t.command()
            when (cmd) {
                'M' -> { x = t.num(); y = t.num(); path.moveTo(x, y); sx = x; sy = y; cmd = 'L' ; last = 'M'; continue }
                'L' -> { x = t.num(); y = t.num(); path.lineTo(x, y) }
                'H' -> { x = t.num(); path.lineTo(x, y) }
                'V' -> { y = t.num(); path.lineTo(x, y) }
                'C' -> {
                    val x1 = t.num(); val y1 = t.num(); cx = t.num(); cy = t.num(); x = t.num(); y = t.num()
                    path.cubicTo(x1, y1, cx, cy, x, y)
                }
                'S' -> {
                    val x1 = if (last == 'C' || last == 'S') 2 * x - cx else x
                    val y1 = if (last == 'C' || last == 'S') 2 * y - cy else y
                    cx = t.num(); cy = t.num(); x = t.num(); y = t.num()
                    path.cubicTo(x1, y1, cx, cy, x, y)
                }
                'Q' -> { cx = t.num(); cy = t.num(); x = t.num(); y = t.num(); path.quadTo(cx, cy, x, y) }
                'T' -> {
                    if (last == 'Q' || last == 'T') { cx = 2 * x - cx; cy = 2 * y - cy } else { cx = x; cy = y }
                    x = t.num(); y = t.num()
                    path.quadTo(cx, cy, x, y)
                }
                'A' -> {
                    val rx = t.num(); val ry = t.num(); val rot = t.num()
                    val large = t.num() != 0f; val sweep = t.num() != 0f
                    val ex = t.num(); val ey = t.num()
                    arc(path, x, y, rx, ry, rot, large, sweep, ex, ey)
                    x = ex; y = ey
                }
                'Z' -> { path.close(); x = sx; y = sy }
                else -> return path
            }
            last = cmd
        }
        return path
    }

    private class Tokens(val s: String) {
        var i = 0
        private fun skip() { while (i < s.length && (s[i] == ' ' || s[i] == ',')) i++ }
        fun more(): Boolean { skip(); return i < s.length }
        fun isCommand(): Boolean { skip(); return i < s.length && s[i].isLetter() && s[i] != 'e' && s[i] != 'E' }
        fun command(): Char = s[i++]
        fun num(): Float {
            skip()
            val start = i
            if (i < s.length && (s[i] == '-' || s[i] == '+')) i++
            while (i < s.length && (s[i].isDigit() || s[i] == '.')) i++
            if (i < s.length && (s[i] == 'e' || s[i] == 'E')) {
                i++
                if (i < s.length && (s[i] == '-' || s[i] == '+')) i++
                while (i < s.length && s[i].isDigit()) i++
            }
            if (start == i) { i++; return 0f }
            return s.substring(start, i).toFloat()
        }
    }

    /** Arco elíptico de SVG pasado a curvas de Bézier. */
    private fun arc(
        path: Path, x0: Float, y0: Float, rxIn: Float, ryIn: Float, angle: Float,
        large: Boolean, sweep: Boolean, x: Float, y: Float,
    ) {
        if (x0 == x && y0 == y) return
        var rx = abs(rxIn.toDouble()); var ry = abs(ryIn.toDouble())
        if (rx == 0.0 || ry == 0.0) { path.lineTo(x, y); return }
        val phi = angle * PI / 180
        val cosP = cos(phi); val sinP = sin(phi)
        val dx = (x0 - x) / 2.0; val dy = (y0 - y) / 2.0
        val x1 = cosP * dx + sinP * dy
        val y1 = -sinP * dx + cosP * dy
        val lambda = (x1 * x1) / (rx * rx) + (y1 * y1) / (ry * ry)
        if (lambda > 1) { rx *= sqrt(lambda); ry *= sqrt(lambda) }
        val num = rx * rx * ry * ry - rx * rx * y1 * y1 - ry * ry * x1 * x1
        val den = rx * rx * y1 * y1 + ry * ry * x1 * x1
        var coef = sqrt(maxOf(0.0, num / den))
        if (large == sweep) coef = -coef
        val cxp = coef * rx * y1 / ry
        val cyp = -coef * ry * x1 / rx
        val cx = cosP * cxp - sinP * cyp + (x0 + x) / 2.0
        val cy = sinP * cxp + cosP * cyp + (y0 + y) / 2.0
        val theta1 = atan2((y1 - cyp) / ry, (x1 - cxp) / rx)
        var dTheta = atan2((-y1 - cyp) / ry, (-x1 - cxp) / rx) - theta1
        if (sweep && dTheta < 0) dTheta += 2 * PI
        if (!sweep && dTheta > 0) dTheta -= 2 * PI
        val segments = ceil(abs(dTheta) / (PI / 2)).toInt().coerceAtLeast(1)
        val delta = dTheta / segments
        val k = 4.0 / 3.0 * tan(delta / 4)
        var t = theta1
        repeat(segments) {
            val cos1 = cos(t); val sin1 = sin(t)
            val cos2 = cos(t + delta); val sin2 = sin(t + delta)
            fun px(c: Double, s: Double) = cx + rx * c * cosP - ry * s * sinP
            fun py(c: Double, s: Double) = cy + rx * c * sinP + ry * s * cosP
            val e1x = px(cos1, sin1); val e1y = py(cos1, sin1)
            val e2x = px(cos2, sin2); val e2y = py(cos2, sin2)
            val d1x = -rx * sin1 * cosP - ry * cos1 * sinP; val d1y = -rx * sin1 * sinP + ry * cos1 * cosP
            val d2x = -rx * sin2 * cosP - ry * cos2 * sinP; val d2y = -rx * sin2 * sinP + ry * cos2 * cosP
            path.cubicTo(
                (e1x + k * d1x).toFloat(), (e1y + k * d1y).toFloat(),
                (e2x - k * d2x).toFloat(), (e2y - k * d2y).toFloat(),
                e2x.toFloat(), e2y.toFloat(),
            )
            t += delta
        }
    }
}
