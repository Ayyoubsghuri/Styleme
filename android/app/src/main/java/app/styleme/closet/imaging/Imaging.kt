package app.styleme.closet.imaging

import android.graphics.Bitmap
import android.graphics.BlurMaskFilter
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.LinearGradient
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.RadialGradient
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Shader
import java.util.Collections
import java.util.WeakHashMap
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Image pipeline: every closet photo is normalised to one 3:4 frame so that tops
 * and bottoms from different photos line up when spliced together at the waist.
 */
object Imaging {
    const val FRAME_W = 768
    const val FRAME_H = 1024

    private const val AW = 240
    private const val AH = 320

    fun newFrame(w: Int = FRAME_W, h: Int = FRAME_H): Bitmap = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)

    /**
     * Fit a photo into the standard frame. [contain] keeps the whole photo (uploads,
     * so heads and feet are never cut off) and fills the margins with the photo's own
     * backdrop colour; otherwise it crops (live camera, already 3:4).
     */
    fun normalise(src: Bitmap, mirror: Boolean = false, contain: Boolean = true): Bitmap {
        val out = newFrame()
        val c = Canvas(out)
        if (contain) c.drawColor(edgeColour(src))
        val s = if (contain) min(FRAME_W.toFloat() / src.width, FRAME_H.toFloat() / src.height)
        else max(FRAME_W.toFloat() / src.width, FRAME_H.toFloat() / src.height)
        val dw = src.width * s
        val dh = src.height * s
        val m = Matrix()
        m.postScale(s, s)
        m.postTranslate((FRAME_W - dw) / 2f, (FRAME_H - dh) / 2f)
        if (mirror) m.postScale(-1f, 1f, FRAME_W / 2f, 0f)
        c.drawBitmap(src, m, Paint(Paint.FILTER_BITMAP_FLAG))
        return out
    }

    /** Median colour of a photo's border. */
    private fun edgeColour(src: Bitmap): Int {
        val p = Bitmap.createScaledBitmap(src, 32, 32, true)
        val rs = ArrayList<Int>(); val gs = ArrayList<Int>(); val bs = ArrayList<Int>()
        for (i in 0 until 32) for ((x, y) in listOf(i to 0, i to 31, 0 to i, 31 to i)) {
            val c = p.getPixel(x, y); rs += Color.red(c); gs += Color.green(c); bs += Color.blue(c)
        }
        fun med(l: MutableList<Int>) = l.sorted()[l.size / 2]
        return Color.rgb(med(rs), med(gs), med(bs))
    }

    /* ---------------- person analysis ---------------- */

    class Analysis(
        private val isBg: BooleanArray,
        val bg: IntArray,
        val mask: Bitmap,
    ) {
        val valid: Boolean
        val top: Float
        val bottom: Float
        val bgLum: Float get() = lum(bg)

        init {
            var fg = 0; var t = -1; var b = -1
            for (y in 0 until AH) {
                var row = 0
                for (x in 0 until AW) if (!isBg[y * AW + x]) row++
                fg += row
                if (row > 2) { if (t < 0) t = y; b = y }
            }
            val ratio = fg.toFloat() / (AW * AH)
            valid = ratio > 0.04f && ratio < 0.8f && t >= 0 && b - t > AH * 0.4f
            top = t.toFloat() / AH
            bottom = (b + 1).toFloat() / AH
        }

        /** Mean x (0..1) of the person between two heights (0..1). */
        fun centerBetween(y0: Float, y1: Float): Float {
            var sx = 0L; var n = 0
            for (y in max(0, (y0 * AH).toInt()) until min(AH, kotlin.math.ceil(y1 * AH).toInt()))
                for (x in 0 until AW) if (!isBg[y * AW + x]) { sx += x; n++ }
            return if (n > 0) sx.toFloat() / n / AW else 0.5f
        }

        /** Horizontal extent (0..1) of the person between two heights. */
        fun extent(y0: Float, y1: Float): Pair<Float, Float> {
            var a = AW; var b = -1
            for (y in max(0, (y0 * AH).toInt()) until min(AH, kotlin.math.ceil(y1 * AH).toInt()))
                for (x in 0 until AW) if (!isBg[y * AW + x]) { if (x < a) a = x; if (x > b) b = x }
            return if (b < 0) 0f to 1f else a.toFloat() / AW to (b + 1).toFloat() / AW
        }
    }

    private fun lum(c: IntArray) = 0.2126f * c[0] + 0.7152f * c[1] + 0.0722f * c[2]

    private fun pixels(src: Bitmap): IntArray {
        val small = Bitmap.createScaledBitmap(src, AW, AH, true)
        val px = IntArray(AW * AH)
        small.getPixels(px, 0, AW, 0, 0, AW, AH)
        return px
    }

    private val border: IntArray by lazy {
        val l = ArrayList<Int>()
        for (x in 0 until AW) { l += x; l += (AH - 1) * AW + x }
        for (y in 0 until AH) { l += y * AW; l += y * AW + AW - 1 }
        l.toIntArray()
    }

    private fun alphaToBg(mask: Bitmap): BooleanArray {
        val a = pixels(mask)
        return BooleanArray(a.size) { Color.alpha(a[it]) < 128 }
    }

    /** Colour fallback: region-grow the backdrop from the border. */
    private fun colourBackdrop(px: IntArray, bg: IntArray): BooleanArray {
        val n = AW * AH
        val local = 13 * 13 * 3
        val global = 75 * 75 * 3
        val isBg = BooleanArray(n)
        fun d2(p: Int, q: Int): Int {
            val a = px[p]; val b = px[q]
            val r = Color.red(a) - Color.red(b); val g = Color.green(a) - Color.green(b); val bl = Color.blue(a) - Color.blue(b)
            return r * r + g * g + bl * bl
        }
        fun dbg(p: Int): Int {
            val a = px[p]
            val r = Color.red(a) - bg[0]; val g = Color.green(a) - bg[1]; val b = Color.blue(a) - bg[2]
            return r * r + g * g + b * b
        }
        val stack = ArrayDeque<Int>()
        for (p in border) if (!isBg[p] && dbg(p) < global) { isBg[p] = true; stack.addLast(p) }
        while (stack.isNotEmpty()) {
            val p = stack.removeLast()
            val x = p % AW
            for (q in intArrayOf(if (x > 0) p - 1 else -1, if (x < AW - 1) p + 1 else -1, if (p >= AW) p - AW else -1, if (p < n - AW) p + AW else -1)) {
                if (q < 0 || isBg[q]) continue
                if (d2(p, q) < local && dbg(q) < global) { isBg[q] = true; stack.addLast(q) }
            }
        }
        return isBg
    }

    private val cache: MutableMap<Bitmap, Pair<Bitmap?, Analysis>> = Collections.synchronizedMap(WeakHashMap())

    /** Analyse a closet photo. [mask] is the stored person mask; without it the backdrop is found by colour. */
    fun analyze(img: Bitmap, mask: Bitmap? = null): Analysis {
        cache[img]?.let { (m, a) -> if (m === mask) return a }
        val px = pixels(img)
        fun med(ch: (Int) -> Int) = border.map { ch(px[it]) }.sorted()[border.size / 2]
        val bg = intArrayOf(med(Color::red), med(Color::green), med(Color::blue))
        val isBg: BooleanArray
        val maskBmp: Bitmap
        if (mask != null) {
            isBg = alphaToBg(mask); maskBmp = mask
        } else {
            isBg = colourBackdrop(px, bg)
            maskBmp = Bitmap.createBitmap(AW, AH, Bitmap.Config.ARGB_8888)
            maskBmp.setPixels(IntArray(AW * AH) { if (isBg[it]) 0 else Color.BLACK }, 0, AW, 0, 0, AW, AH)
        }
        val a = Analysis(isBg, bg, maskBmp)
        cache[img] = mask to a
        return a
    }

    /* ---------------- drawing helpers ---------------- */

    private val dstIn = PorterDuffXfermode(PorterDuff.Mode.DST_IN)

    private fun applyMask(c: Canvas, mask: Bitmap, dst: RectF) {
        val p = Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG).apply { xfermode = dstIn }
        c.drawBitmap(mask, null, dst, p)
    }

    private fun gradientMask(c: Canvas, w: Int, h: Int, y0: Float, y1: Float, colors: IntArray, stops: FloatArray?, rect: RectF = RectF(0f, 0f, w.toFloat(), h.toFloat())) {
        val p = Paint().apply {
            xfermode = dstIn
            shader = LinearGradient(0f, y0, 0f, y1, colors, stops, Shader.TileMode.CLAMP)
        }
        c.drawRect(rect, p)
    }

    private fun shade(base: IntArray, k: Float) =
        Color.rgb(min(255, (base[0] * k).roundToInt()), min(255, (base[1] * k).roundToInt()), min(255, (base[2] * k).roundToInt()))

    fun studioBackdrop(c: Canvas, w: Int, h: Int, base: IntArray = intArrayOf(200, 200, 200)) {
        val p = Paint()
        p.shader = LinearGradient(0f, 0f, 0f, h.toFloat(), intArrayOf(shade(base, 1.06f), shade(base, 0.97f), shade(base, 0.88f)), floatArrayOf(0f, 0.7f, 1f), Shader.TileMode.CLAMP)
        c.drawRect(0f, 0f, w.toFloat(), h.toFloat(), p)
        p.shader = RadialGradient(w / 2f, h * 0.4f, w * 0.85f, intArrayOf(Color.argb(46, 255, 255, 255), Color.argb(26, 0, 0, 0)), null, Shader.TileMode.CLAMP)
        c.drawRect(0f, 0f, w.toFloat(), h.toFloat(), p)
    }

    data class Adjust(val dx: Float = 0f, val dy: Float = 0f, val scale: Float = 1f)

    /**
     * Splice an outfit from two photos:
     *  1. find the person in each photo (stored model mask, or colour fallback),
     *  2. auto-align: scale the top photo so head→waist length matches the bottom
     *     photo's, and centre the torso over the hips,
     *  3. match the top photo's exposure to the bottom photo,
     *  4. put both halves on one clean studio backdrop, joined at the waist.
     */
    fun compose(
        top: Bitmap?, bottom: Bitmap?,
        topWaist: Float, bottomWaist: Float,
        topMask: Bitmap? = null, bottomMask: Bitmap? = null,
        adjust: Adjust = Adjust(), width: Int = FRAME_W, feather: Float = 10f,
    ): Bitmap {
        val w = width
        val h = (width * FRAME_H.toFloat() / FRAME_W).roundToInt()
        val out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val ctx = Canvas(out)
        val k = w.toFloat() / FRAME_W
        val full = RectF(0f, 0f, w.toFloat(), h.toFloat())
        val bmpPaint = Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG)
        if (top == null || bottom == null) {
            (top ?: bottom)?.let { ctx.drawBitmap(it, null, full, bmpPaint) }
            return out
        }
        val a = analyze(top, topMask)
        val b = analyze(bottom, bottomMask)
        val both = a.valid && b.valid
        val seam = bottomWaist * h
        val f = feather * k

        var s = 1f; var cT = 0.5f; var cB = 0.5f
        if (both) {
            val hT = topWaist - a.top; val hB = bottomWaist - b.top
            if (hT > 0.12f && hB > 0.12f) s = (hB / hT).coerceIn(0.6f, 1.6f)
            cT = a.centerBetween(a.top + (topWaist - a.top) * 0.4f, topWaist)
            cB = b.centerBetween(bottomWaist, min(b.bottom, bottomWaist + 0.12f))
        }
        val sc = s * adjust.scale
        val tw = w * sc; val th = h * sc
        val tx = cB * w - cT * tw + adjust.dx * k
        val ty = seam - topWaist * th + adjust.dy * k
        val exposure = if (both) (b.bgLum / max(1f, a.bgLum)).coerceIn(0.75f, 1.35f) else 1f

        if (both) {
            studioBackdrop(ctx, w, h, b.bg)
            val (fx0, fx1) = b.extent(b.bottom - 0.04f, b.bottom)
            val cx = (fx0 + fx1) / 2 * w
            val rx = max(60 * k, (fx1 - fx0) / 2 * w * 1.2f)
            val cy = b.bottom * h - 4 * k
            val sp = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.argb(72, 0, 0, 0)
                maskFilter = BlurMaskFilter(max(1f, 12 * k), BlurMaskFilter.Blur.NORMAL)
            }
            ctx.drawOval(RectF(cx - rx, cy - 14 * k, cx + rx, cy + 14 * k), sp)
        }

        // Bottom half: the person below the seam, faded in across it.
        val bl = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        Canvas(bl).apply {
            drawBitmap(bottom, null, full, bmpPaint)
            if (both) {
                applyMask(this, b.mask, full)
                gradientMask(this, w, h, seam - f, seam + f, intArrayOf(0, Color.BLACK), null)
            }
        }
        ctx.drawBitmap(bl, 0f, 0f, null)
        bl.recycle()

        // Top half: scaled + exposure-matched, faded out across the seam.
        val tl = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        Canvas(tl).apply {
            val p = Paint(bmpPaint)
            if (exposure != 1f) p.colorFilter = ColorMatrixColorFilter(ColorMatrix().apply { setScale(exposure, exposure, exposure, 1f) })
            val dst = RectF(tx, ty, tx + tw, ty + th)
            drawBitmap(top, null, dst, p)
            if (both) applyMask(this, a.mask, dst)
            gradientMask(this, w, h, seam - f, seam + f, intArrayOf(Color.BLACK, 0), null)
        }
        ctx.drawBitmap(tl, 0f, 0f, null)
        tl.recycle()
        return out
    }

    /**
     * Product-style cut-out of just the garment of a closet photo (no head, no backdrop),
     * used for cards, rails and the item page.
     */
    fun garmentCutout(img: Bitmap, top: Boolean, waist: Float, mask: Bitmap? = null, clothes: Bitmap? = null, size: Int = 512): Bitmap? {
        val a = analyze(img, mask)
        if (!a.valid) return null
        val sw = img.width; val sh = img.height
        val c = clothes?.let { Analysis(alphaToBg(it), a.bg, it) }
        var y0: Float; var y1: Float
        if (top) { y0 = if (c != null) a.top else a.top + (waist - a.top) * 0.36f; y1 = min(1f, waist + 0.03f) }
        else { y0 = max(0f, waist - 0.015f); y1 = a.bottom }
        if (y1 - y0 < 0.08f) return null
        var (x0, x1) = (c ?: a).extent(y0, y1)
        if (c != null) {
            val rows = ArrayList<Float>()
            var y = y0
            while (y < y1) { val (l, r) = c.extent(y, y + 0.005f); if (r - l < 0.999f) rows += y; y += 0.005f }
            if (rows.size > 10) { y0 = max(y0, rows.first() - 0.01f); y1 = min(y1, rows.last() + 0.015f) }
        }
        val padX = (x1 - x0) * 0.06f
        x0 = max(0f, x0 - padX); x1 = min(1f, x1 + padX)

        val full = Bitmap.createBitmap(sw, sh, Bitmap.Config.ARGB_8888)
        val fc = Canvas(full)
        fc.drawBitmap(img, 0f, 0f, null)
        applyMask(fc, clothes ?: a.mask, RectF(0f, 0f, sw.toFloat(), sh.toFloat()))
        val e = min(0.08f, 0.02f / max(0.05f, y1 - y0))
        val zone = RectF(0f, y0 * sh, sw.toFloat(), y1 * sh)
        // clear outside the zone, with a soft edge at the cut
        val clear = Paint().apply { xfermode = PorterDuffXfermode(PorterDuff.Mode.CLEAR) }
        fc.drawRect(0f, 0f, sw.toFloat(), zone.top, clear)
        fc.drawRect(0f, zone.bottom, sw.toFloat(), sh.toFloat(), clear)
        gradientMask(
            fc, sw, sh, zone.top, zone.bottom,
            intArrayOf(if (top && c == null) 0 else Color.BLACK, Color.BLACK, Color.BLACK, if (top) 0 else Color.BLACK),
            floatArrayOf(0f, e, 1 - e, 1f), zone,
        )
        val cw = (x1 - x0) * sw; val ch = (y1 - y0) * sh
        val out = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val fit = min(size * 0.86f / cw, size * 0.86f / ch)
        val src = Rect((x0 * sw).toInt(), (y0 * sh).toInt(), (x1 * sw).toInt(), (y1 * sh).toInt())
        val dw = cw * fit; val dh = ch * fit
        Canvas(out).drawBitmap(full, src, RectF((size - dw) / 2, (size - dh) / 2, (size + dw) / 2, (size + dh) / 2), Paint(Paint.FILTER_BITMAP_FLAG))
        full.recycle()
        return out
    }

    /**
     * Rough background removal for store screenshots (usually a flat white/grey
     * backdrop): flood-fills from the edges, clearing pixels close to the corner colour.
     */
    fun productCutout(img: Bitmap, tolerance: Int = 42): Bitmap {
        val s = min(1f, 900f / max(img.width, img.height))
        val w = (img.width * s).roundToInt(); val h = (img.height * s).roundToInt()
        val bmp = Bitmap.createScaledBitmap(img, w, h, true).copy(Bitmap.Config.ARGB_8888, true)
        bmp.setHasAlpha(true) // JPEG screenshots decode as opaque; we're about to cut the backdrop out
        val px = IntArray(w * h)
        bmp.getPixels(px, 0, w, 0, 0, w, h)
        var i = 0
        while (i < px.size) { if (Color.alpha(px[i]) < 250) return bmp; i += 97 }
        val corners = intArrayOf(px[0], px[w - 1], px[(h - 1) * w], px[h * w - 1])
        val bg = floatArrayOf(corners.map { Color.red(it) }.average().toFloat(), corners.map { Color.green(it) }.average().toFloat(), corners.map { Color.blue(it) }.average().toFloat())
        val tol2 = tolerance * tolerance
        fun near(p: Int): Boolean {
            val c = px[p]
            val r = Color.red(c) - bg[0]; val g = Color.green(c) - bg[1]; val b = Color.blue(c) - bg[2]
            return r * r + g * g + b * b < tol2
        }
        val seen = BooleanArray(w * h)
        val stack = ArrayDeque<Int>()
        for (x in 0 until w) { stack.addLast(x); stack.addLast((h - 1) * w + x) }
        for (y in 0 until h) { stack.addLast(y * w); stack.addLast(y * w + w - 1) }
        while (stack.isNotEmpty()) {
            val p = stack.removeLast()
            if (seen[p]) continue
            seen[p] = true
            if (!near(p)) continue
            px[p] = 0
            val x = p % w
            if (x > 0) stack.addLast(p - 1)
            if (x < w - 1) stack.addLast(p + 1)
            if (p >= w) stack.addLast(p - w)
            if (p < w * (h - 1)) stack.addLast(p + w)
        }
        val alpha = IntArray(px.size) { Color.alpha(px[it]) }
        for (p in w until w * (h - 1)) {
            if (alpha[p] == 0) continue
            if (alpha[p - 1] == 0 || alpha[p + 1] == 0 || alpha[p - w] == 0 || alpha[p + w] == 0)
                px[p] = (px[p] and 0x00FFFFFF) or (150 shl 24)
        }
        bmp.setPixels(px, 0, w, 0, 0, w, h)
        return trim(bmp, px, w, h)
    }

    /** Crop away fully transparent margins so the piece is centred under your finger. */
    private fun trim(bmp: Bitmap, px: IntArray, w: Int, h: Int): Bitmap {
        var x0 = w; var y0 = h; var x1 = -1; var y1 = -1
        for (y in 0 until h) for (x in 0 until w) if (Color.alpha(px[y * w + x]) > 24) {
            if (x < x0) x0 = x; if (x > x1) x1 = x; if (y < y0) y0 = y; if (y > y1) y1 = y
        }
        if (x1 < x0 || y1 < y0) return bmp
        return Bitmap.createBitmap(bmp, x0, y0, x1 - x0 + 1, y1 - y0 + 1)
    }

    /** Average colour of the opaque pixels of a cut-out. */
    fun averageColor(img: Bitmap): Int {
        val small = Bitmap.createScaledBitmap(img, 64, 64, true)
        val px = IntArray(64 * 64)
        small.getPixels(px, 0, 64, 0, 0, 64, 64)
        var r = 0L; var g = 0L; var b = 0L; var n = 0
        for (c in px) { if (Color.alpha(c) < 220) continue; r += Color.red(c); g += Color.green(c); b += Color.blue(c); n++ }
        if (n == 0) return Color.GRAY
        return Color.rgb((r / n).toInt(), (g / n).toInt(), (b / n).toInt())
    }

    private val COLORS = listOf(
        "Black" to 0x111111, "Charcoal" to 0x3a3a3a, "Grey" to 0x808080, "White" to 0xefefef, "Cream" to 0xefe6d2,
        "Beige" to 0xc8b48f, "Khaki" to 0xb9a27e, "Brown" to 0x6b4a2f, "Red" to 0xc0282d, "Orange" to 0xff5a1f,
        "Yellow" to 0xe9c12c, "Olive" to 0x6b6b3a, "Green" to 0x2f7d4a, "Teal" to 0x1f7a7a, "Sky" to 0x9cc9f0,
        "Blue" to 0x2f5fb3, "Denim" to 0x34507a, "Navy" to 0x1f2a4a, "Purple" to 0x6a3fa0, "Pink" to 0xf2a6c0,
    )

    /** Human colour name. Near-neutrals are named by lightness, not snapped to a hue. */
    fun colorName(c: Int): String {
        val r = Color.red(c); val g = Color.green(c); val b = Color.blue(c)
        val sat = maxOf(r, g, b) - minOf(r, g, b)
        val l = 0.2126 * r + 0.7152 * g + 0.0722 * b
        if (sat < 22) return when { l < 42 -> "Black"; l < 88 -> "Charcoal"; l < 168 -> "Grey"; l < 214 -> "Light Grey"; else -> "White" }
        return COLORS.minBy { (_, hex) ->
            val dr = r - (hex shr 16 and 255); val dg = g - (hex shr 8 and 255); val db = b - (hex and 255)
            dr * dr * 0.3 + dg * dg * 0.59 + db * db * 0.11
        }.first
    }
}
