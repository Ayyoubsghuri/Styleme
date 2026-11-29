package app.styleme.closet.ui

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import app.styleme.closet.data.BOTTOM_CATS
import app.styleme.closet.data.Store
import app.styleme.closet.data.TOP_CATS
import app.styleme.closet.imaging.Imaging
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt

/**
 * Try a store piece on before buying: the screenshot's backdrop is removed and
 * you drag / pinch / rotate it onto your body photo. Saved pieces join the closet
 * (or the wishlist) and mix with everything you own.
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun TryOnScreen(product: Bitmap) {
    val base = Store.baseItem()
    val cut = rememberBitmap(product) { Imaging.productCutout(product) }
    val baseBmp = rememberBitmap(base?.id) { base?.let { Store.bitmap(it.id, "jpg") } }
    var zone by remember { mutableStateOf("top") }
    val waist = base?.waist ?: 0.47f
    // position in frame units (0..1), width as fraction of frame width
    var cx by remember { mutableFloatStateOf(0.5f) }
    var cy by remember { mutableFloatStateOf(waist * 0.62f) }
    var widthF by remember { mutableFloatStateOf(0.56f) }
    var rot by remember { mutableFloatStateOf(0f) }
    fun reset(z: String) {
        zone = z
        widthF = if (z == "top") 0.56f else 0.5f
        val ar = cut?.let { it.height.toFloat() / it.width } ?: 1f
        val hF = widthF * Imaging.FRAME_W * ar / Imaging.FRAME_H
        cy = if (z == "top") waist - 0.23f + hF / 2 else waist + hF / 2 - 0.01f // tops hang from the shoulders, bottoms from the waist
        cx = 0.5f; rot = 0f
    }
    // Place the piece over the torso (or hips) as soon as its cut-out is ready.
    androidx.compose.runtime.LaunchedEffect(cut) { if (cut != null) reset(zone) }
    var sheet by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()

    Column(Modifier.fillMaxSize()) {
        DetailBar("Try it on", { Nav.back() })
        Row(Modifier.padding(horizontal = 20.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Chip("Top", zone == "top") { reset("top") }
            Chip("Bottom", zone == "bottom") { reset("bottom") }
            Spacer(Modifier.weight(1f))
            Text("Drag, pinch, twist", style = Type.small, modifier = Modifier.align(Alignment.CenterVertically))
        }
        Spacer(Modifier.height(12.dp))
        BoxWithConstraints(
            Modifier.padding(horizontal = 20.dp).weight(1f).aspectRatio(0.75f, matchHeightConstraintsFirst = true)
                .align(Alignment.CenterHorizontally).clip(RoundedLg).background(TileBrush),
        ) {
            val wPx = constraints.maxWidth.toFloat(); val hPx = constraints.maxHeight.toFloat()
            val density = LocalDensity.current
            Bmp(baseBmp, Modifier.fillMaxSize(), ContentScale.Crop)
            cut?.let { c ->
                val pw = widthF * wPx
                val ph = pw * c.height / c.width
                Image(
                    c.asImageBitmap(), null,
                    Modifier
                        .offset { IntOffset((cx * wPx - pw / 2).roundToInt(), (cy * hPx - ph / 2).roundToInt()) }
                        .width(with(density) { pw.toDp() })
                        .height(with(density) { ph.toDp() })
                        .graphicsLayer { rotationZ = rot },
                    contentScale = ContentScale.FillBounds,
                )
            }
            Box(Modifier.fillMaxSize().pointerInput(Unit) {
                detectTransformGestures { _, pan, zoom, r ->
                    cx = (cx + pan.x / wPx).coerceIn(0f, 1f); cy = (cy + pan.y / hPx).coerceIn(0f, 1f)
                    widthF = (widthF * zoom).coerceIn(0.15f, 1.4f); rot += r
                }
            })
        }
        PillButton("Save this piece", { sheet = true }, Modifier.fillMaxWidth().navigationBarsPadding().padding(20.dp), enabled = cut != null && baseBmp != null, icon = Ic.Check)
    }

    if (sheet) {
        var owned by remember { mutableStateOf(false) }
        var name by remember { mutableStateOf("") }
        var brand by remember { mutableStateOf("") }
        var price by remember { mutableStateOf("") }
        val cats = if (zone == "top") TOP_CATS else BOTTOM_CATS
        var cat by remember { mutableStateOf(cats.first()) }
        var saving by remember { mutableStateOf(false) }
        ModalBottomSheet(onDismissRequest = { sheet = false }, containerColor = Color.White) {
            Column(Modifier.padding(horizontal = 20.dp).padding(bottom = 24.dp).navigationBarsPadding().verticalScroll(rememberScrollState())) {
                Text("Save this piece", style = Type.h2)
                Spacer(Modifier.height(14.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Chip("Wishlist", !owned) { owned = false }
                    Chip("I bought it", owned) { owned = true }
                }
                Spacer(Modifier.height(14.dp))
                Field(name, { name = it }, "Name (e.g. Leather jacket)")
                Spacer(Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Field(brand, { brand = it }, "Store", Modifier.weight(1f))
                    Field(price, { price = it }, "Price", Modifier.weight(0.7f))
                }
                Spacer(Modifier.height(14.dp))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    cats.forEach { c -> Chip(c, c == cat) { cat = c } }
                }
                Spacer(Modifier.height(20.dp))
                PillButton(if (saving) "Saving…" else "Save", {
                    val b = baseBmp ?: return@PillButton
                    val c = cut ?: return@PillButton
                    saving = true
                    scope.launch {
                        val photo = withContext(Dispatchers.Default) { flatten(b, c, cx, cy, widthF, rot) }
                        val prep = Store.prepare(photo, zone, waist)
                        val square = withContext(Dispatchers.Default) { squareCut(c) }
                        val item = Store.addItem(photo, zone, waist, name.trim(), cat, brand.trim(), owned, price.trim(), Store.Prepared(prep.mask, square))
                        sheet = false
                        Toasts.show(if (owned) "Added to your closet" else "Added to your wishlist")
                        Nav.replaceTop(Screen.ItemDetail(item.id))
                    }
                }, Modifier.fillMaxWidth(), enabled = !saving)
            }
        }
    }
    if (base == null) Text("Add a photo of yourself first.", style = Type.small, modifier = Modifier.padding(20.dp))
}

/** Bake the placed product into a full-size closet photo. */
private fun flatten(base: Bitmap, cut: Bitmap, cx: Float, cy: Float, widthF: Float, rot: Float): Bitmap {
    val out = base.copy(Bitmap.Config.ARGB_8888, true)
    val c = Canvas(out)
    val w = widthF * out.width
    val h = w * cut.height / cut.width
    c.save()
    c.rotate(rot, cx * out.width, cy * out.height)
    c.drawBitmap(cut, null, android.graphics.RectF(cx * out.width - w / 2, cy * out.height - h / 2, cx * out.width + w / 2, cy * out.height + h / 2), Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG))
    c.restore()
    return out
}

private fun squareCut(cut: Bitmap, size: Int = 512): Bitmap {
    val out = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
    val k = minOf(size * 0.86f / cut.width, size * 0.86f / cut.height)
    val w = cut.width * k; val h = cut.height * k
    Canvas(out).drawBitmap(cut, null, android.graphics.RectF((size - w) / 2, (size - h) / 2, (size + w) / 2, (size + h) / 2), Paint(Paint.FILTER_BITMAP_FLAG))
    return out
}
