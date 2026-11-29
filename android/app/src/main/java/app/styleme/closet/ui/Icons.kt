package app.styleme.closet.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Fill
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/** Minimal 24-unit line icon set, drawn from SVG path data. */
enum class Ic(vararg val d: String, val filled: Boolean = false) {
    Explore(circle(12f, 12f, 9f), "M15.6 8.4l-2.1 5.1-5.1 2.1 2.1-5.1z"),
    Sparkles("M11 4l1.6 4.4L17 10l-4.4 1.6L11 16l-1.6-4.4L5 10l4.4-1.6z", "M18 3v3.5M16.25 4.75h3.5", "M18 16v3M16.5 17.5h3"),
    Heart("M12 20s-7.5-4.6-7.5-10.2A4.3 4.3 0 0 1 12 7.2a4.3 4.3 0 0 1 7.5 2.6C19.5 15.4 12 20 12 20z"),
    HeartFilled("M12 20s-7.5-4.6-7.5-10.2A4.3 4.3 0 0 1 12 7.2a4.3 4.3 0 0 1 7.5 2.6C19.5 15.4 12 20 12 20z", filled = true),
    Camera("M4 8.5A2.5 2.5 0 0 1 6.5 6h1.7l1.3-2h5l1.3 2h1.7A2.5 2.5 0 0 1 20 8.5v9a2.5 2.5 0 0 1-2.5 2.5h-11A2.5 2.5 0 0 1 4 17.5z", circle(12f, 13f, 3.5f)),
    Search(circle(11f, 11f, 6.5f), "M20 20l-4.2-4.2"),
    Bag("M5 8h14l-1 12H6L5 8z", "M9 8V6a3 3 0 0 1 6 0v2"),
    Menu("M4 7h16M4 12h16M4 17h16"),
    Back("M15 18l-6-6 6-6"),
    Forward("M9 18l6-6-6-6"),
    Close("M6 6l12 12M18 6 6 18"),
    Download("M12 4v11M7.5 10.5 12 15l4.5-4.5M5 20h14"),
    Share("M12 15V4M8 8l4-4 4 4", "M5 13v5a2 2 0 0 0 2 2h10a2 2 0 0 0 2-2v-5"),
    Plus("M12 5v14M5 12h14"),
    Check("M5 12.5 9.5 17 19 7.5"),
    ArrowRight("M5 12h14M13 6l6 6-6 6"),
    ArrowUp("M12 19V5M6 11l6-6 6 6"),
    Image("M6 4h12a3 3 0 0 1 3 3v10a3 3 0 0 1-3 3H6a3 3 0 0 1-3-3V7a3 3 0 0 1 3-3z", circle(9f, 10f, 2f), "M21 16l-5-5-9 9"),
    Flip("M4 9a8 8 0 0 1 14-3l2 2M20 4v4h-4M20 15a8 8 0 0 1-14 3l-2-2M4 20v-4h4"),
    Timer(circle(12f, 13f, 8f), "M12 9v4l2.5 2.5M9.5 2h5"),
    Shuffle("M16 4h4v4M20 4l-7 7M4 20l6-6M16 20h4v-4M20 20 4 4"),
    Trash("M4 7h16M9 7V4h6v3M6 7l1 13h10l1-13"),
    Sliders("M4 6h10M18 6h2M4 12h4M12 12h8M4 18h12", circle(16f, 6f, 2f), circle(10f, 12f, 2f), circle(18f, 18f, 2f)),
    Hanger("M12 4a2 2 0 1 1 2 2c-1 0-2 .6-2 1.6V8", "M12 8 3 15.2A1.2 1.2 0 0 0 3.8 17.4h16.4a1.2 1.2 0 0 0 .8-2.2L12 8z"),
    Link("M10 14a4 4 0 0 0 5.7 0l3-3a4 4 0 0 0-5.7-5.7l-1 1", "M14 10a4 4 0 0 0-5.7 0l-3 3a4 4 0 0 0 5.7 5.7l1-1"),
    User(circle(12f, 8f, 4f), "M4 21a8 8 0 0 1 16 0"),
}

private fun circle(cx: Float, cy: Float, r: Float) =
    "M${cx - r} ${cy}a$r $r 0 1 0 ${2 * r} 0a$r $r 0 1 0 ${-2 * r} 0z"

private val parsed = HashMap<Ic, List<Path>>()
private fun paths(ic: Ic) = parsed.getOrPut(ic) { ic.d.map { PathParser().parsePathString(it).toPath() } }

@Composable
fun Icon(ic: Ic, modifier: Modifier = Modifier, size: Dp = 22.dp, tint: Color = Ink.Text, stroke: Float = 1.7f) {
    Canvas(modifier.size(size)) {
        val k = this.size.minDimension / 24f
        scale(k, k, pivot = androidx.compose.ui.geometry.Offset.Zero) {
            for (p in paths(ic)) {
                if (ic.filled) drawPath(p, tint, style = Fill)
                drawPath(p, tint, style = Stroke(width = stroke, cap = StrokeCap.Round, join = StrokeJoin.Round))
            }
        }
    }
}
