package app.styleme.closet.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import app.styleme.closet.R

/** Clean editorial look: white canvas, near-black ink, soft grey product tiles, pill buttons. */
object Ink {
    val Bg = Color(0xFFFFFFFF)
    val Text = Color(0xFF0B0B0B)
    val Muted = Color(0xFF6E6E73)
    val Faint = Color(0xFFA1A1A6)
    val Line = Color(0xFFE7E7EA)
    val Tile = Color(0xFFF1F1F2)
    val TileTop = Color(0xFFE9E9EB)
    val Dark = Color(0xFF0B0B0B)
    val DarkRaised = Color(0xFF2A2A2C)
    val DarkLine = Color(0xFF2C2C2E)
}

val Inter = FontFamily(
    Font(R.font.inter_400, FontWeight.Normal),
    Font(R.font.inter_500, FontWeight.Medium),
    Font(R.font.inter_600, FontWeight.SemiBold),
    Font(R.font.inter_700, FontWeight.Bold),
    Font(R.font.inter_800, FontWeight.ExtraBold),
)
val Script = FontFamily(Font(R.font.allison, FontWeight.Normal))

object Type {
    val display = TextStyle(fontFamily = Inter, fontWeight = FontWeight.Bold, fontSize = 44.sp, lineHeight = 44.sp, letterSpacing = (-0.04).em, color = Ink.Text)
    val h1 = TextStyle(fontFamily = Inter, fontWeight = FontWeight.Bold, fontSize = 30.sp, lineHeight = 34.sp, letterSpacing = (-0.03).em, color = Ink.Text)
    val h2 = TextStyle(fontFamily = Inter, fontWeight = FontWeight.Bold, fontSize = 22.sp, lineHeight = 26.sp, letterSpacing = (-0.02).em, color = Ink.Text)
    val title = TextStyle(fontFamily = Inter, fontWeight = FontWeight.SemiBold, fontSize = 17.sp, lineHeight = 22.sp, letterSpacing = (-0.01).em, color = Ink.Text)
    val body = TextStyle(fontFamily = Inter, fontWeight = FontWeight.Normal, fontSize = 15.sp, lineHeight = 21.sp, color = Ink.Text)
    val label = TextStyle(fontFamily = Inter, fontWeight = FontWeight.SemiBold, fontSize = 15.sp, lineHeight = 19.sp, color = Ink.Text)
    val small = TextStyle(fontFamily = Inter, fontWeight = FontWeight.Normal, fontSize = 13.sp, lineHeight = 18.sp, color = Ink.Muted)
    val eyebrow = TextStyle(fontFamily = Inter, fontWeight = FontWeight.Medium, fontSize = 11.sp, letterSpacing = 0.2.em, color = Ink.Muted)
    val button = TextStyle(fontFamily = Inter, fontWeight = FontWeight.SemiBold, fontSize = 16.sp, color = Ink.Text)
    val logo = TextStyle(fontFamily = Script, fontSize = 46.sp, lineHeight = 46.sp, color = Ink.Text)
}

@Composable
fun StyleMeTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = lightColorScheme(
            primary = Ink.Text, onPrimary = Color.White, background = Ink.Bg, surface = Ink.Bg,
            onBackground = Ink.Text, onSurface = Ink.Text, surfaceVariant = Ink.Tile, outline = Ink.Line,
        ),
        typography = Typography(bodyLarge = Type.body, bodyMedium = Type.body, labelLarge = Type.button),
        content = content,
    )
}
