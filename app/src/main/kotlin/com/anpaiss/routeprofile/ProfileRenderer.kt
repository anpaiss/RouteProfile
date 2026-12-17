package com.anpaiss.routeprofile

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import java.util.Locale
import kotlin.math.max

/**
 * The field as one bitmap of the cell's size. Dark like the native fields on the map page,
 * so the gradient colours read the same with the Karoo in light or dark mode.
 * Top line: small view label on the left, "km · +m" still to go on the right; the rest is the profile.
 */
object ProfileRenderer {

    const val EASY = 0xFF4CAF50.toInt()
    const val MODERATE = 0xFFD7CF2C.toInt()
    const val HARD = 0xFFF5961E.toInt()
    const val STEEP = 0xFFE13C28.toInt()
    const val VERY_STEEP = 0xFF9C1C2A.toInt()
    const val DESCENT = 0xFF6E96C8.toInt()
    const val DONE = 0xFF5A5A5A.toInt()
    const val BG = 0xFF000000.toInt()
    const val LABEL = 0xFFB0B0B0.toInt()
    const val RIDER = 0xFF1E88FF.toInt()
    private const val MAX_BYTES = 900_000L

    /**
     * The panels' day look (Andrea 17/12/2026, "stili COERENTI"): white like every panel by day, the grade colours
     * unchanged; at night and in Classic the black of before. The inks of karoopanels' PanelInk.
     */
    class Ink(val light: Boolean) {
        val bg = if (light) 0xFFFFFFFF.toInt() else BG
        val label = if (light) 0xFF616161.toInt() else LABEL
        val text = if (light) 0xFF000000.toInt() else Color.WHITE
        val done = if (light) 0xFF9E9E9E.toInt() else DONE   // 2.7:1 on white (Antigravity, Stili 05)
        val line = if (light) 0xFF212121.toInt() else Color.WHITE
    }

    fun colorOf(s: Shade) = when (s) {
        Shade.DESCENT -> DESCENT; Shade.EASY -> EASY; Shade.MODERATE -> MODERATE
        Shade.HARD -> HARD; Shade.STEEP -> STEEP; Shade.VERY_STEEP -> VERY_STEEP
    }

    /** Smooth colours: each class colour sits at the middle of its range, the grades between blend. */
    private val ANCHORS = listOf(-6.0 to DESCENT, -2.5 to DESCENT, -1.0 to EASY, 1.5 to EASY, 4.5 to MODERATE,
        7.5 to HARD, 10.5 to STEEP, 13.5 to VERY_STEEP)

    fun smoothColorOf(g: Double): Int {
        if (g <= ANCHORS.first().first) return ANCHORS.first().second
        for (i in 1 until ANCHORS.size) {
            val (g1, c1) = ANCHORS[i]
            if (g <= g1) {
                val (g0, c0) = ANCHORS[i - 1]
                val t = ((g - g0) / (g1 - g0)).toFloat()
                fun ch(sh: Int) = (((c0 shr sh) and 0xFF) + (((c1 shr sh) and 0xFF) - ((c0 shr sh) and 0xFF)) * t).toInt()
                return Color.rgb(ch(16), ch(8), ch(0))
            }
        }
        return ANCHORS.last().second
    }

    private val condensed: Typeface by lazy { Typeface.create("ibm-plex-sans-condensed", Typeface.NORMAL) }
    private val condensedBold: Typeface by lazy { Typeface.create(condensed, Typeface.BOLD) }

    /**
     * The instant grade beside the dot, in the profile's colour on a dark pill: to the right of the
     * dot, or to its left near the right edge; above it, but never over the top line nor below
     * the cell. Dropped when the profile area is too low for it.
     */
    private fun drawGrade(c: Canvas, g: Double, rx: Float, ry: Float, left: Float, right: Float,
                          top: Float, bottom: Float, lineH: Float, px: Float, smooth: Boolean) {
        val col = if (smooth) smoothColorOf(g) else colorOf(InstantGrade.shade(g))
        val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { typeface = condensedBold; textSize = lineH * 0.8f; color = col }
        val label = InstantGrade.text(g)
        val tw = p.measureText(label)
        val th = p.textSize
        val padX = 3 * px; val padY = 1.5f * px
        if (bottom - top < th + 2 * padY) return
        val gap = 8 * px
        var x = rx + gap
        if (x + tw + padX > right) x = rx - gap - tw
        if (right - left < tw + 2 * padX) return   // a cell narrower than the pill: coerceIn would throw
        x = x.coerceIn(left + padX, right - tw - padX)
        val base = (ry - 6 * px).coerceIn(top + th + padY, bottom - padY)
        val bg = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xCC000000.toInt() }
        c.drawRoundRect(RectF(x - padX, base - th * 0.85f - padY, x + tw + padX, base + th * 0.2f + padY), 4 * px, 4 * px, bg)
        c.drawText(label, x, base, p)
    }

    /**
     * The instant grade again, big, in the empty dark space above the profile (a tall cell: a
     * climb leaves the top left free, a descent the top right). The corner with more room wins,
     * kept clear of the rider's line; with too little room (a low cell, a rolling profile) it is
     * not drawn and the pill by the dot stays alone. [topOfProfile] gives the highest screen y of
     * the profile under an x range.
     */
    private fun drawBigGrade(c: Canvas, g: Double, rx: Float, left: Float, right: Float, top: Float,
                             px: Float, smooth: Boolean, ink: Ink, topOfProfile: (Pair<Float, Float>) -> Float) {
        val gap = 10 * px
        val p = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = condensedBold; textAlign = Paint.Align.CENTER
            color = if (smooth) smoothColorOf(g) else colorOf(InstantGrade.shade(g))
        }
        val label = InstantGrade.text(g).replace(" ", "")   // big: no space, more room for the digits
        p.textSize = 100f
        val widthPerSize = p.measureText(label) / 100f   // text width for a text size of 1
        // candidate boxes: the two corners and the two sides of the rider's line, two widths each;
        // never across the rider's line. The one that takes the biggest text wins.
        var bestX = 0f; var bestW = 0f; var bestFree = 0f; var bestSize = 0f
        val boxes = ArrayList<Pair<Float, Float>>()   // x0, width
        for (frac in floatArrayOf(0.45f, 0.32f)) {
            val bw = (right - left) * frac
            for (x0 in floatArrayOf(left, right - bw, rx + gap, rx - gap - bw)) boxes += x0 to bw
        }
        // and all the room on either side of the rider's line, when narrower than that
        boxes += (rx + gap) to (right - rx - gap)
        boxes += left to (rx - gap - left)
        for ((x0, bw) in boxes) {
            if (bw <= 0f || x0 < left - 0.5f || x0 + bw > right + 0.5f) continue
            if (rx > x0 - gap + 0.5f && rx < x0 + bw + gap - 0.5f) continue
            val free = topOfProfile(x0 to x0 + bw) - top - 6 * px
            val size = minOf(free * 0.9f, 90 * px, bw / widthPerSize)
            if (size > bestSize) { bestX = x0; bestW = bw; bestFree = free; bestSize = size }
        }
        if (bestSize < 28 * px) return
        p.textSize = bestSize
        val x0 = bestX; val bw = bestW; val free = bestFree
        // vertically centred in the free space (cap height ~0.72 of the text size)
        val base = top + 3 * px + free / 2 + p.textSize * 0.36f
        // on white the light colours (green, yellow) need an edge to be read
        if (ink.light) c.drawText(label, x0 + bw / 2, base, Paint(p).apply {
            style = Paint.Style.STROKE; strokeWidth = 2.5f * px; color = ink.text })
        c.drawText(label, x0 + bw / 2, base, p)
    }

    fun render(state: ProfileState, w: Int, h: Int, density: Float, ink: Ink = Ink(false)): Bitmap {
        // A full page (478x642) in ARGB_8888 is 1.2 MB, over what a RemoteViews carries (about 1 MB): there half
        // the bytes (RGB_565, square corners, no transparency) so the field never stays blank (Antigravity, Stili 05)
        val big = max(w, 40).toLong() * max(h, 30) * 4 > MAX_BYTES
        val bmp = Bitmap.createBitmap(max(w, 40), max(h, 30), if (big) Bitmap.Config.RGB_565 else Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        val px = density   // 1 dp
        val bg = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = ink.bg }
        if (big) c.drawColor(ink.bg)
        else c.drawRoundRect(RectF(0f, 0f, bmp.width.toFloat(), bmp.height.toFloat()), 6 * px, 6 * px, bg)

        val p = state.profile
        val text = Paint(Paint.ANTI_ALIAS_FLAG).apply { typeface = condensed }
        if (p == null) {
            text.color = ink.label; text.textSize = 19 * px; text.textAlign = Paint.Align.CENTER
            c.drawText("No route", bmp.width / 2f, bmp.height / 2f + 7 * px, text)
            return bmp
        }

        // Top line, as high as the cell allows but never more than a fifth of it (also sizes the grade pill)
        val lineH = (bmp.height * 0.24f).coerceIn(14 * px, 24 * px)
        val pad = 4 * px
        val climb = state.climb
        // A low cell (the map page's top row) has no room for the big grade over the profile:
        // there the instant grade sits in a coloured box at the left of the top line, instead of the
        // view label and of the pill by the dot (Andrea 15/11, option B of the preview)
        val small = !state.graphOnly && bmp.height - 2 * pad - lineH - 3 * px < 60 * px
        val boxGrade = if (small && state.posM != null) state.gradePct else null
        if (!state.graphOnly) {
        val numbers = if (state.zoom == Zoom.CLIMB && climb != null) {
            // on the climb: what is left to the top; approaching: the whole climb
            val n = ClimbNumbers.of(p, climb, state.posM)
            String.format(Locale.US, "%.1f %s · +%d %s · %d %%", Units.long(n.distanceM), Units.longUnit, Units.height(n.ascentM),
                Units.heightUnit, Math.round(n.gradePct)) +
                (state.climbTimeText()?.let { " · $it" } ?: "")
        } else String.format(Locale.US, "%.1f %s · +%d %s",
            Units.long(state.remainingM ?: 0.0), Units.longUnit, Units.height(state.remainingAscentM ?: 0.0), Units.heightUnit)
        text.typeface = condensedBold; text.color = ink.text; text.textSize = lineH * 0.92f
        text.textAlign = Paint.Align.RIGHT
        // never cut on the left: a long line (climb numbers + time to the top) shrinks to fit
        var boxW = 0f
        if (boxGrade != null) {
            val gp = Paint(Paint.ANTI_ALIAS_FLAG).apply { typeface = condensedBold; textSize = lineH * 0.92f; textAlign = Paint.Align.CENTER }
            val gl = InstantGrade.text(boxGrade)
            boxW = gp.measureText(gl) + 10 * px
            val col = if (state.smooth) smoothColorOf(boxGrade) else colorOf(InstantGrade.shade(boxGrade))
            val bgp = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = col }
            c.drawRoundRect(RectF(2 * pad, pad, 2 * pad + boxW, pad + lineH), 4 * px, 4 * px, bgp)
            // dark text on the light colours (green, yellow, orange), white on red, dark red and blue
            val lum = 0.299 * ((col shr 16) and 0xFF) + 0.587 * ((col shr 8) and 0xFF) + 0.114 * (col and 0xFF)
            gp.color = if (lum > 140) Color.BLACK else Color.WHITE
            c.drawText(gl, 2 * pad + boxW / 2, pad + lineH * 0.82f, gp)
            boxW += 8 * px
        }
        val maxW = bmp.width - 4 * pad - boxW
        while (text.textSize > 8 * px && text.measureText(numbers) > maxW) text.textSize -= 0.5f * px
        val base = pad + lineH * 0.82f
        c.drawText(numbers, bmp.width - 2 * pad, base, text)
        val numbersW = text.measureText(numbers)
        text.typeface = condensed; text.color = ink.label; text.textSize = lineH * 0.62f
        text.textAlign = Paint.Align.LEFT
        val label = if (state.locationOff) "LOCATION OFF" else when (state.zoom) {
            Zoom.CLIMB -> climb?.category?.takeIf { it != ClimbCategory.UNCATEGORIZED }?.let { "CLIMB · ${it.label}" } ?: "CLIMB"
            Zoom.WHOLE -> "ROUTE"
            else -> state.zoom.label()
        }
        // narrow cell: the numbers matter more than the label
        if (boxGrade == null && 2 * pad + text.measureText(label) + 8 * px + numbersW <= bmp.width - 2 * pad) c.drawText(label, 2 * pad, base, text)
        }

        // Profile area: below the top line, or the whole cell when the graph is alone
        val left = 2 * pad
        val right = bmp.width - 2 * pad
        val top = if (state.graphOnly) pad + 2 * px else pad + lineH + 3 * px
        val bottom = bmp.height - pad
        if (bottom - top < 8 * px) return bmp
        val (from, to) = ZoomLogic.window(state.zoom, state.posM, p.totalM, state.climb, state.climbSpanM)
        val span = max(1.0, to - from)
        var lo = Double.MAX_VALUE; var hi = -Double.MAX_VALUE
        var m = from
        while (m <= to) { val e = p.elevationAt(m); lo = minOf(lo, e); hi = maxOf(hi, e); m += p.stepM }
        p.elevationAt(to).let { lo = minOf(lo, it); hi = maxOf(hi, it) }   // the window's end, between two steps
        if (hi - lo < 60.0) { val mid = (hi + lo) / 2; lo = mid - 30; hi = mid + 30 }
        val padE = (hi - lo) * 0.08
        lo -= padE; hi += padE
        fun x(d: Double) = (left + (d - from) / span * (right - left)).toFloat()
        fun y(e: Double) = (bottom - (e - lo) / (hi - lo) * (bottom - top)).toFloat()

        val fill = Paint().apply { style = Paint.Style.FILL; isAntiAlias = false }
        val pos = state.posM
        // ~90 bands across the cell: 100 m when zoomed, ~500 m on a 44 km route (a barcode otherwise)
        val bandM = Math.ceil(span / Profile.BANDS_PER_VIEW / 100.0) * 100.0
        val bands = p.bands(from, to, bandM)
        // the area under the line from a to b (a < b), as one closed path
        fun area(a: Double, b: Double): Path {
            val path = Path(); path.moveTo(x(a), bottom)
            var dd = a
            while (dd < b) { path.lineTo(x(dd), y(p.elevationAt(dd))); dd += p.stepM / 2 }
            path.lineTo(x(b), y(p.elevationAt(b))); path.lineTo(x(b), bottom); path.close()
            return path
        }
        if (state.smooth && bands.size >= 2) {
            // one fill whose colour runs through every band's grade, from band middle to band middle
            val xs = FloatArray(bands.size) { i -> ((x((bands[i].fromM + bands[i].toM) / 2) - left) / (right - left)).coerceIn(0f, 1f) }
            for (i in 1 until xs.size) if (xs[i] < xs[i - 1]) xs[i] = xs[i - 1]
            val cs = IntArray(bands.size) { i -> smoothColorOf(bands[i].gradePct) }
            fill.shader = LinearGradient(left, 0f, right, 0f, cs, xs, Shader.TileMode.CLAMP)
            c.drawPath(area(from, to), fill)
            fill.shader = null
            if (pos != null && pos > from) { fill.color = ink.done; c.drawPath(area(from, minOf(pos, to)), fill) }
        } else for (b in bands) {
            fill.color = if (pos != null && b.toM <= pos) ink.done else colorOf(b.shade)
            val path = Path()
            path.moveTo(x(b.fromM), bottom)
            var d = b.fromM
            while (d < b.toM) { path.lineTo(x(d), y(p.elevationAt(d))); d += p.stepM / 2 }
            path.lineTo(x(b.toM), y(p.elevationAt(b.toM)))
            path.lineTo(x(b.toM), bottom)
            path.close()
            c.drawPath(path, fill)
            // a band split by the rider: its done part grey
            if (pos != null && b.fromM < pos && pos < b.toM) {
                val done = Path(); done.moveTo(x(b.fromM), bottom)
                var dd = b.fromM
                while (dd < pos) { done.lineTo(x(dd), y(p.elevationAt(dd))); dd += p.stepM / 2 }
                done.lineTo(x(pos), y(p.elevationAt(pos))); done.lineTo(x(pos), bottom); done.close()
                fill.color = ink.done; c.drawPath(done, fill)
            }
        }
        val line = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; color = ink.line; strokeWidth = 1.6f * px }
        val outline = Path()
        var d = from
        outline.moveTo(x(d), y(p.elevationAt(d)))
        while (d < to) { d = minOf(to, d + p.stepM / 2); outline.lineTo(x(d), y(p.elevationAt(d))) }
        c.drawPath(outline, line)

        if (!small && pos != null && pos in from..to) state.gradePct?.let { g ->
            drawBigGrade(c, g, x(pos), left, right, top, px, state.smooth, ink) { xs ->
                // highest point of the profile under the screen x range [xs.first, xs.second]
                val a = from + (xs.first - left) / (right - left) * span
                val b = from + (xs.second - left) / (right - left) * span
                var e = -Double.MAX_VALUE; var dd = a
                while (dd <= b) { e = maxOf(e, p.elevationAt(dd)); dd += p.stepM / 2 }
                y(maxOf(e, p.elevationAt(b)))
            }
        }

        if (pos != null && pos in from..to) {
            val rx = x(pos)
            line.strokeWidth = 1.3f * px
            c.drawLine(rx, top, rx, bottom, line)
            val dot = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = RIDER }
            val r = 4.5f * px
            val ry = y(p.elevationAt(pos))
            c.drawCircle(rx, ry, r + 1.5f * px, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE })
            c.drawCircle(rx, ry, r, dot)
            if (boxGrade == null) state.gradePct?.let { g -> drawGrade(c, g, rx, ry, left, right, top, bottom, lineH, px, state.smooth) }
        }
        return bmp
    }
}
