package app.styleme.closet.ui

import android.graphics.Bitmap
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.styleme.closet.data.Item
import app.styleme.closet.data.Store
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

/* ---------- images ---------- */

@Composable
fun rememberBitmap(vararg keys: Any?, load: () -> Bitmap?): Bitmap? {
    val state = produceState<Bitmap?>(null, *keys, Store.revision) {
        value = withContext(Dispatchers.Default) { runCatching(load).getOrNull() }
    }
    return state.value
}

@Composable
fun Bmp(bitmap: Bitmap?, modifier: Modifier = Modifier, scale: ContentScale = ContentScale.Fit, colorFilter: androidx.compose.ui.graphics.ColorFilter? = null) {
    if (bitmap != null) Image(bitmap.asImageBitmap(), null, modifier, contentScale = scale, colorFilter = colorFilter)
    else Box(modifier)
}

/** Multiplying by the tile colour makes a store photo's white backdrop melt into the grey tile. */
val OnTile = androidx.compose.ui.graphics.ColorFilter.tint(Ink.Tile, androidx.compose.ui.graphics.BlendMode.Multiply)

/** Soft grey product tile, like a store listing. */
val TileBrush = Brush.verticalGradient(listOf(Ink.TileTop, Ink.Tile))

@Composable
fun ItemCut(item: Item, modifier: Modifier = Modifier, padding: Dp = 6.dp) {
    val bmp = rememberBitmap(item.id) { Store.bitmap(item.id, "cut.png") ?: Store.bitmap(item.id, "jpg") }
    Box(modifier.background(TileBrush), contentAlignment = Alignment.Center) {
        Bmp(bmp, Modifier.fillMaxSize().padding(padding))
    }
}

@Composable
fun OutfitImage(top: Item?, bottom: Item?, modifier: Modifier = Modifier, width: Int = 768, scale: ContentScale = ContentScale.Crop) {
    val bmp = rememberBitmap(top?.id, bottom?.id, width) {
        if (top != null && bottom != null) Store.composite(top, bottom, width) else null
    }
    Box(modifier.background(TileBrush)) {
        Bmp(bmp, Modifier.fillMaxSize(), scale)
    }
}


/* ---------- buttons ---------- */

@Composable
fun PillButton(
    text: String, onClick: () -> Unit, modifier: Modifier = Modifier, dark: Boolean = true, icon: Ic? = null,
    trailing: Ic? = null, enabled: Boolean = true, height: Dp = 54.dp,
) {
    val bg = if (dark) Ink.Dark else Color.White
    val fg = if (dark) Color.White else Ink.Text
    Row(
        modifier
            .height(height)
            .clip(CircleShape)
            .background(if (enabled) bg else bg.copy(alpha = 0.4f))
            .then(if (dark) Modifier else Modifier.border(1.dp, Ink.Line, CircleShape))
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 22.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center,
    ) {
        if (icon != null) { Icon(icon, size = 18.dp, tint = fg); Spacer(Modifier.width(8.dp)) }
        Text(text, style = Type.button.copy(color = fg), textAlign = TextAlign.Center)
        if (trailing != null) { Spacer(Modifier.width(8.dp)); Icon(trailing, size = 18.dp, tint = fg) }
    }
}

@Composable
fun Chip(text: String, selected: Boolean = false, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Box(
        modifier
            .clip(CircleShape)
            .background(if (selected) Ink.Dark else Color.White)
            .border(BorderStroke(1.dp, if (selected) Ink.Dark else Ink.Line), CircleShape)
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 9.dp),
    ) {
        Text(text, style = Type.small.copy(color = if (selected) Color.White else Ink.Text))
    }
}

@Composable
fun RoundIconButton(ic: Ic, onClick: () -> Unit, modifier: Modifier = Modifier, size: Dp = 44.dp, dark: Boolean = false, shadow: Boolean = false, tint: Color? = null) {
    Box(
        modifier
            .then(if (shadow) Modifier.shadow(10.dp, CircleShape, ambientColor = Color(0x33000000), spotColor = Color(0x33000000)) else Modifier)
            .size(size)
            .clip(CircleShape)
            .background(if (dark) Ink.Dark else Color.White)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) { Icon(ic, size = size * 0.48f, tint = tint ?: if (dark) Color.White else Ink.Text) }
}

@Composable
fun IconTap(ic: Ic, onClick: () -> Unit, modifier: Modifier = Modifier, size: Dp = 24.dp, tint: Color = Ink.Text) {
    Box(
        modifier.size(40.dp).clip(CircleShape).clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) { Icon(ic, size = size, tint = tint) }
}

/* ---------- bars ---------- */

/** Centered title with a back chevron, like an iOS-style detail screen. */
@Composable
fun DetailBar(title: String, onBack: () -> Unit, actions: @Composable () -> Unit = {}) {
    Box(
        Modifier
            .fillMaxWidth()
            .statusBarsPadding()
            .height(56.dp)
            .padding(horizontal = 8.dp),
    ) {
        IconTap(Ic.Back, onBack, Modifier.align(Alignment.CenterStart), size = 26.dp)
        Text(title, style = Type.h2, modifier = Modifier.align(Alignment.Center))
        Row(Modifier.align(Alignment.CenterEnd), verticalAlignment = Alignment.CenterVertically) { actions() }
    }
}

@Composable
fun Eyebrow(text: String, modifier: Modifier = Modifier) = Text(text.uppercase(), style = Type.eyebrow, modifier = modifier)

@Composable
fun Dots(count: Int, current: Int, modifier: Modifier = Modifier, onPick: (Int) -> Unit = {}) {
    Row(modifier, horizontalArrangement = Arrangement.spacedBy(7.dp), verticalAlignment = Alignment.CenterVertically) {
        repeat(count) { i ->
            Box(
                Modifier
                    .size(if (i == current) 7.dp else 6.dp)
                    .clip(CircleShape)
                    .background(if (i == current) Ink.Text else Ink.Line)
                    .clickable { onPick(i) },
            )
        }
    }
}

/* ---------- toast ---------- */

object Toasts {
    var message by mutableStateOf<String?>(null)
    var serial by mutableStateOf(0)
    fun show(m: String) { message = m; serial++ }
}

@Composable
fun BoxScope.ToastHost() {
    val serial = Toasts.serial
    var visible by remember { mutableStateOf(false) }
    LaunchedEffect(serial) {
        if (Toasts.message == null) return@LaunchedEffect
        visible = true; delay(2200); visible = false
    }
    AnimatedVisibility(
        visible, Modifier.align(Alignment.TopCenter).statusBarsPadding().padding(top = 12.dp),
        enter = fadeIn() + slideInVertically { -it }, exit = fadeOut() + slideOutVertically { -it },
    ) {
        Box(
            Modifier
                .shadow(16.dp, CircleShape)
                .clip(CircleShape)
                .background(Ink.Dark)
                .padding(PaddingValues(horizontal = 20.dp, vertical = 12.dp)),
        ) { Text(Toasts.message ?: "", style = Type.label.copy(color = Color.White)) }
    }
}

val Rounded = RoundedCornerShape(18.dp)
val RoundedLg = RoundedCornerShape(28.dp)
