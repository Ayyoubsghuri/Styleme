package app.styleme.closet.ui

import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.os.Build
import android.provider.MediaStore
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.FileProvider
import app.styleme.closet.data.Item
import app.styleme.closet.data.OCCASIONS
import app.styleme.closet.data.Store
import app.styleme.closet.data.Stylist
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.math.abs

/**
 * "Your Look": the outfit on your body. Swipe the upper/lower half of the photo
 * to change the top/bottom; "Try another look" asks the stylist for the next one.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun YourLookScreen(s: Screen.YourLook) {
    val saved = s.lookId?.let { id -> Store.looks.firstOrNull { it.id == id } }
    val occasion = saved?.occasion ?: s.occasion ?: s.prompt?.let { Stylist.occasionFor(it) } ?: "Casual"
    var seed by remember { mutableIntStateOf(0) }
    var idx by remember { mutableIntStateOf(0) }
    val ranked = remember(occasion, seed, Store.revision) { Stylist.outfits(occasion, seed) }

    var top by remember { mutableStateOf(Store.item(saved?.topId ?: s.topId) ?: ranked.firstOrNull()?.first) }
    var bottom by remember { mutableStateOf(Store.item(saved?.bottomId ?: s.bottomId) ?: ranked.firstOrNull()?.second) }
    // A fixed piece (from an item page) stays; the stylist fills the other half.
    LaunchedEffect(Unit) {
        if (s.topId != null && s.bottomId == null) bottom = Stylist.outfits(occasion).firstOrNull { it.first.id == s.topId }?.second ?: bottom
        if (s.bottomId != null && s.topId == null) top = Stylist.outfits(occasion).firstOrNull { it.second.id == s.bottomId }?.first ?: top
    }

    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var saveOpen by remember { mutableStateOf(false) }
    var expanded by remember { mutableStateOf(false) }
    val pager = rememberPagerState { 2 }
    val isSaved = Store.looks.any { it.topId == top?.id && it.bottomId == bottom?.id }

    fun step(kind: String, dir: Int) {
        val list = if (kind == "top") Store.tops() else Store.bottoms()
        if (list.isEmpty()) return
        val cur = list.indexOfFirst { it.id == (if (kind == "top") top else bottom)?.id }
        val next = list[((cur + dir) % list.size + list.size) % list.size]
        if (kind == "top") top = next else bottom = next
    }

    fun another() {
        val list = ranked
        if (list.isEmpty()) return
        // walk the ranked list, skipping the outfit on screen
        var tries = 0
        do { idx = (idx + 1) % list.size; tries++ } while (list[idx].first.id == top?.id && list[idx].second.id == bottom?.id && tries < list.size)
        if (tries >= list.size || idx == 0) seed++
        top = list[idx].first; bottom = list[idx].second
    }

    Column(Modifier.fillMaxSize()) {
        DetailBar("Your Look", { Nav.back() }) {
            IconTap(Ic.Share, { top?.let { t -> bottom?.let { b -> scope.launch { share(ctx, t, b) } } } })
        }
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 20.dp)) {
            Box(Modifier.fillMaxWidth().aspectRatio(0.75f).clip(RoundedLg)) {
                HorizontalPager(pager, Modifier.fillMaxSize(), userScrollEnabled = false) { page ->
                    if (page == 0) {
                        var w by remember { mutableIntStateOf(1) }
                        OutfitImage(
                            top, bottom,
                            Modifier.fillMaxSize().pointerInput(top?.id, bottom?.id) {
                                var startY = 0f; var total = 0f
                                detectHorizontalDragGestures(
                                    onDragStart = { startY = it.y; total = 0f },
                                    onDragEnd = {
                                        if (abs(total) > 60) {
                                            val kind = if (startY < size.height * (bottom?.waist ?: 0.47f)) "top" else "bottom"
                                            step(kind, if (total < 0) 1 else -1)
                                        } else if (abs(total) < 10) Unit
                                    },
                                ) { _, dx -> total += dx }
                            },
                        )
                    } else {
                        FlatLay(top, bottom)
                    }
                }
                if (pager.currentPage == 0) {
                    RoundIconButton(
                        Ic.Download, { top?.let { t -> bottom?.let { b -> scope.launch { download(ctx, t, b) } } } },
                        Modifier.align(Alignment.TopEnd).padding(14.dp), size = 46.dp, shadow = true,
                    )
                    Text(
                        occasion, style = Type.small.copy(color = Color.White, fontSize = 12.sp),
                        modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 14.dp).clip(CircleShape).background(Color(0x99111111)).padding(horizontal = 12.dp, vertical = 5.dp),
                    )
                }
            }
            Dots(2, pager.currentPage, Modifier.align(Alignment.CenterHorizontally).padding(top = 14.dp)) { scope.launch { pager.animateScrollToPage(it) } }
            Spacer(Modifier.height(18.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Wearing", style = Type.h1.copy(fontSize = 26.sp))
                Spacer(Modifier.weight(1f))
                Text(if (pager.currentPage == 0) "Swipe the photo to swap" else "", style = Type.small)
            }
            Spacer(Modifier.height(12.dp))
            if (top == null || bottom == null) {
                Text("Add at least one top and one bottom to build a look.", style = Type.small)
            } else {
                WearingCard(top!!, bottom!!, expanded) { expanded = !expanded }
                AnimatedVisibility(expanded) {
                    Column(Modifier.padding(top = 10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        PieceRow(top!!, "Top", { step("top", -1) }, { step("top", 1) })
                        PieceRow(bottom!!, "Bottom", { step("bottom", -1) }, { step("bottom", 1) })
                    }
                }
            }
            Spacer(Modifier.height(20.dp))
        }
        Row(
            Modifier.fillMaxWidth().navigationBarsPadding().padding(start = 20.dp, end = 20.dp, bottom = 12.dp, top = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically,
        ) {
            PillButton("Try another look", { another() }, Modifier.weight(1f))
            Box(
                Modifier.size(54.dp).clip(CircleShape).border(1.dp, Ink.Line, CircleShape).clickable { if (!isSaved) saveOpen = true else Toasts.show("Already in your saved looks") },
                contentAlignment = Alignment.Center,
            ) { Icon(if (isSaved) Ic.HeartFilled else Ic.Heart, size = 24.dp) }
        }
    }

    if (saveOpen && top != null && bottom != null) {
        SaveLookSheet(occasion, { saveOpen = false }) { name, occ ->
            saveOpen = false
            scope.launch { Store.saveLook(top!!, bottom!!, name, occ); Toasts.show("Saved to $occ") }
        }
    }
}

/** Store-style "Wearing" card: thumbnail, names, item count and a bag badge. */
@Composable
private fun WearingCard(top: Item, bottom: Item, expanded: Boolean, onClick: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .shadow(14.dp, RoundedCornerShape(16.dp), ambientColor = Color(0x22000000), spotColor = Color(0x22000000))
            .clip(RoundedCornerShape(16.dp))
            .background(Color.White)
            .clickable(onClick = onClick)
            .padding(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(64.dp).clip(RoundedCornerShape(10.dp)).background(TileBrush)) {
            ItemCut(top, Modifier.fillMaxSize().padding(bottom = 18.dp), padding = 2.dp)
            ItemCut(bottom, Modifier.size(34.dp).align(Alignment.BottomEnd), padding = 1.dp)
        }
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.Bottom) {
                Text(top.label, style = Type.title, modifier = Modifier.weight(1f), maxLines = 1)
                Text("+1 items", style = Type.small.copy(color = Ink.Faint))
            }
            Text("${top.name} & ${bottom.name}", style = Type.small.copy(color = Ink.Text), maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Spacer(Modifier.width(12.dp))
        Box {
            Icon(if (expanded) Ic.Close else Ic.Bag, size = 26.dp)
            if (!expanded) Text(
                "2", style = Type.small.copy(color = Color.White, fontSize = 10.sp),
                modifier = Modifier.align(Alignment.TopEnd).offset(6.dp, (-6).dp).size(17.dp).clip(CircleShape).background(Ink.Dark).padding(top = 1.dp),
                textAlign = androidx.compose.ui.text.style.TextAlign.Center,
            )
        }
    }
}

@Composable
private fun PieceRow(item: Item, kind: String, prev: () -> Unit, next: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).border(1.dp, Ink.Line, RoundedCornerShape(16.dp)).padding(10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        ItemCut(item, Modifier.size(56.dp).clip(RoundedCornerShape(10.dp)).clickable { Nav.go(Screen.ItemDetail(item.id)) }, padding = 3.dp)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Eyebrow(kind)
            Text(item.name, style = Type.label, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text("${item.category} · ${item.colorName}", style = Type.small)
        }
        IconTap(Ic.Back, prev, size = 20.dp)
        IconTap(Ic.Forward, next, size = 20.dp)
    }
}

/** Second page: both pieces laid flat, like a product listing. */
@Composable
private fun FlatLay(top: Item?, bottom: Item?) {
    Column(Modifier.fillMaxSize().background(TileBrush).padding(24.dp), verticalArrangement = Arrangement.SpaceEvenly, horizontalAlignment = Alignment.CenterHorizontally) {
        top?.let { val b = rememberBitmap(it.id) { Store.bitmap(it.id, "cut.png") }; Bmp(b, Modifier.fillMaxWidth(0.78f).weight(1f)) }
        bottom?.let { val b = rememberBitmap(it.id) { Store.bitmap(it.id, "cut.png") }; Bmp(b, Modifier.fillMaxWidth(0.78f).weight(1.2f)) }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun SaveLookSheet(occasion: String, onDismiss: () -> Unit, onSave: (String, String) -> Unit) {
    var name by remember { mutableStateOf("") }
    var occ by remember { mutableStateOf(occasion) }
    ModalBottomSheet(onDismissRequest = onDismiss, containerColor = Color.White) {
        Column(Modifier.padding(horizontal = 20.dp).padding(bottom = 24.dp).navigationBarsPadding()) {
            Text("Save this look", style = Type.h2)
            Spacer(Modifier.height(16.dp))
            Field(name, { name = it }, "Name it (e.g. Friday dinner)")
            Spacer(Modifier.height(18.dp))
            Eyebrow("Occasion")
            Spacer(Modifier.height(10.dp))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OCCASIONS.forEach { o -> Chip(o, o == occ) { occ = o } }
            }
            Spacer(Modifier.height(24.dp))
            PillButton("Save look", { onSave(name.trim(), occ) }, Modifier.fillMaxWidth(), icon = Ic.Check)
        }
    }
}

@Composable
fun Field(value: String, onChange: (String) -> Unit, placeholder: String, modifier: Modifier = Modifier) {
    Box(
        modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).border(1.dp, Ink.Line, RoundedCornerShape(14.dp)).padding(horizontal = 16.dp, vertical = 15.dp),
    ) {
        if (value.isEmpty()) Text(placeholder, style = Type.body.copy(color = Ink.Faint))
        BasicTextField(value, onChange, textStyle = Type.body, singleLine = true, modifier = Modifier.fillMaxWidth())
    }
}

/* ---------- export ---------- */

private suspend fun render(t: Item, b: Item): Bitmap = withContext(Dispatchers.Default) { Store.composite(t, b, 1080) }

private suspend fun download(ctx: Context, t: Item, b: Item) {
    if (Build.VERSION.SDK_INT < 29) return share(ctx, t, b) // older Android needs a storage permission; share instead
    val bmp = render(t, b)
    withContext(Dispatchers.IO) {
        val values = ContentValues().apply {
            put(MediaStore.Images.Media.DISPLAY_NAME, "StyleMe-${System.currentTimeMillis()}.jpg")
            put(MediaStore.Images.Media.MIME_TYPE, "image/jpeg")
            if (Build.VERSION.SDK_INT >= 29) put(MediaStore.Images.Media.RELATIVE_PATH, "Pictures/StyleMe")
        }
        val uri = ctx.contentResolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
        uri?.let { ctx.contentResolver.openOutputStream(it)?.use { o -> bmp.compress(Bitmap.CompressFormat.JPEG, 92, o) } }
    }
    Toasts.show("Saved to Photos")
}

private suspend fun share(ctx: Context, t: Item, b: Item) {
    val bmp = render(t, b)
    val f = withContext(Dispatchers.IO) {
        File(ctx.cacheDir, "shared").apply { mkdirs() }.let { d -> File(d, "look.jpg").also { f -> f.outputStream().use { bmp.compress(Bitmap.CompressFormat.JPEG, 92, it) } } }
    }
    val uri = FileProvider.getUriForFile(ctx, ctx.packageName + ".files", f)
    ctx.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).apply {
        type = "image/jpeg"; putExtra(Intent.EXTRA_STREAM, uri); addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }, "Share your look"))
}
