package app.styleme.closet.ui

import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.styleme.closet.data.Store
import app.styleme.closet.shop.Catalog
import app.styleme.closet.shop.Kind
import app.styleme.closet.shop.Match
import app.styleme.closet.shop.Matcher
import app.styleme.closet.shop.Piece
import app.styleme.closet.shop.ShopState
import app.styleme.closet.shop.Studio
import app.styleme.closet.shop.money
import kotlinx.coroutines.launch

/** Step 3: the look you're building — slot by slot, with a style check, total and "Shop the look". */
@Composable
fun LookBuilderScreen() {
    val ctx = LocalContext.current
    val look = ShopState.look
    val pieces = ShopState.lookPieces
    val score = Matcher.lookScore(pieces)
    var saveOpen by remember { mutableStateOf(false) }
    val currency = pieces.firstNotNullOfOrNull { (it as? Piece.Shop)?.p?.currency } ?: "USD"

    Column(Modifier.fillMaxSize()) {
        DetailBar("Your Look", { Nav.back() }) { if (pieces.isNotEmpty()) IconTap(Ic.Trash, { ShopState.clearLook() }, size = 21.dp) }
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 20.dp)) {
            FlatLay(look.toMap(), Modifier.fillMaxWidth().aspectRatio(1f).clip(RoundedLg))
            Spacer(Modifier.height(20.dp))
            Eyebrow("Your look")
            Spacer(Modifier.height(8.dp))
            ShopState.SLOTS.forEach { slot ->
                val p = look[slot]
                if (p != null) SlotRow(p, slot) else EmptySlot(slot, pieces.isNotEmpty())
            }
            if (pieces.size >= 2) {
                Spacer(Modifier.height(20.dp))
                Eyebrow("Style & fit")
                Spacer(Modifier.height(10.dp))
                val reasons = pieces.indices.flatMap { i -> (i + 1 until pieces.size).map { Matcher.score(pieces[i], pieces[it]) } }.flatMap { it.reasons }.distinct().take(4)
                Check("Look score ${(score * 100).toInt()}%", score >= 0.6)
                reasons.forEach { Check(it, it != "Colours may clash" && it != "Two patterns") }
            }
            if (ShopState.lookTotal > 0) {
                Spacer(Modifier.height(18.dp))
                Row(verticalAlignment = Alignment.Bottom) {
                    Text("Total", style = Type.title)
                    Spacer(Modifier.weight(1f))
                    Text(money(ShopState.lookTotal, currency), style = Type.h2)
                }
                Text("Pieces from your closet are free.", style = Type.small)
            }
            Spacer(Modifier.height(20.dp))
        }
        Column(Modifier.fillMaxWidth().navigationBarsPadding().padding(start = 20.dp, end = 20.dp, bottom = 12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                PillButton("Shop the look", {
                    val links = pieces.mapNotNull { (it as? Piece.Shop)?.p?.buyUrl }
                    if (links.isEmpty()) Toasts.show("Nothing to buy — it's all yours already") else ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(links.first())))
                    if (links.size > 1) Toasts.show("Opened 1 of ${links.size} — tap each piece to buy the rest")
                }, Modifier.weight(1f), dark = false, enabled = pieces.isNotEmpty(), height = 50.dp)
                PillButton("Save", { saveOpen = true }, dark = false, enabled = pieces.isNotEmpty(), height = 50.dp, icon = Ic.Heart)
            }
            // Last step: AI dressing.
            PillButton("Dress me with AI", { Nav.go(Screen.AiDress(null)) }, Modifier.fillMaxWidth(), icon = Ic.Sparkles, enabled = pieces.any { it.kind != Kind.Shoes })
        }
    }
    if (saveOpen) {
        var name by remember { mutableStateOf("") }
        androidx.compose.material3.AlertDialog(
            onDismissRequest = { saveOpen = false },
            confirmButton = { androidx.compose.material3.TextButton({ ShopState.saveOutfit(name.trim()); saveOpen = false; Toasts.show("Look saved") }) { Text("Save", style = Type.label) } },
            dismissButton = { androidx.compose.material3.TextButton({ saveOpen = false }) { Text("Cancel", style = Type.label.copy(color = Ink.Muted)) } },
            title = { Text("Name this look", style = Type.h2) },
            text = { Field(name, { name = it }, "e.g. Friday dinner") },
            containerColor = Color.White,
        )
    }
}

@Composable
private fun Check(text: String, ok: Boolean) {
    Row(Modifier.padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(20.dp).clip(CircleShape).background(if (ok) Ink.Dark else Color(0xFFF2D7D3)), contentAlignment = Alignment.Center) {
            Icon(if (ok) Ic.Check else Ic.Close, size = 12.dp, tint = if (ok) Color.White else Color(0xFFB42318), stroke = 2.4f)
        }
        Spacer(Modifier.width(10.dp))
        Text(text, style = Type.body)
    }
}

@Composable
private fun SlotRow(p: Piece, slot: Kind) {
    Row(
        Modifier.fillMaxWidth().padding(vertical = 5.dp).clip(RoundedCornerShape(16.dp)).border(1.dp, Ink.Line, RoundedCornerShape(16.dp))
            .clickable { when (p) { is Piece.Shop -> Nav.go(Screen.ProductDetail(p.p.id)); is Piece.Closet -> Nav.go(Screen.ItemDetail(p.item.id)) } }
            .padding(10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        PieceImage(p, Modifier.size(64.dp).clip(RoundedCornerShape(12.dp)), padding = 4.dp)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(p.subtitle.uppercase(), style = BrandStyle, maxLines = 1)
            Text(p.title, style = Type.label, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(((p as? Piece.Shop)?.p?.priceLabel ?: "Owned") + " · ${slot.label}", style = Type.small)
        }
        IconTap(Ic.Shuffle, { Nav.go(Screen.SlotPicker(slot.name, null)) }, size = 19.dp)
        IconTap(Ic.Close, { ShopState.remove(slot) }, size = 18.dp, tint = Ink.Muted)
    }
}

@Composable
private fun EmptySlot(slot: Kind, suggest: Boolean) {
    Row(
        Modifier.fillMaxWidth().padding(vertical = 5.dp).clip(RoundedCornerShape(16.dp)).background(Ink.Tile)
            .clickable { if (suggest) Nav.go(Screen.SlotPicker(slot.name, null)) else Nav.tab(Screen.Tab.Shop) }
            .padding(horizontal = 14.dp, vertical = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(Ic.Plus, size = 18.dp)
        Spacer(Modifier.width(10.dp))
        Text(
            when (slot) { Kind.Outer -> "Add a jacket"; Kind.Top -> "Add a top"; Kind.Bottom -> "Add a bottom"; Kind.Shoes -> "Add shoes"; else -> "Add" },
            style = Type.label, modifier = Modifier.weight(1f),
        )
        Text(if (suggest) "See what suits it" else "Browse the store", style = Type.small)
    }
}

/** Pick a piece for one slot: ranked by how well it goes with everything already in the look. */
@Composable
fun SlotPickerScreen(kindName: String, anchorKey: String?) {
    val target = Kind.valueOf(kindName)
    val others = ShopState.lookPieces.filter { ShopState.slotOf(it) != target }
    val anchor = others.firstOrNull { it.key == anchorKey } ?: others.firstOrNull { it.kind == Kind.Top || it.kind == Kind.Dress } ?: others.firstOrNull()
    var query by remember { mutableStateOf("") }
    var submitted by remember { mutableStateOf("") }
    var matches by remember { mutableStateOf<List<Match>?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(submitted, anchor?.key) {
        matches = null; error = null
        matches = runCatching {
            val found = if (submitted.isNotBlank()) Catalog.search(submitted).map { Piece.Shop(it) }.filter { it.kind == target }
            else if (anchor != null) Matcher.storeMatches(anchor, target).map { it.piece } else Catalog.search(target.label).map { Piece.Shop(it) }
            val closet = Store.items.filter { it.owned }.map { Piece.Closet(it) }.filter { it.kind == target }
            (closet + found).distinctBy { it.key }.map { c ->
                if (others.isEmpty()) Match(c, 0.7, emptyList())
                else others.map { Matcher.score(it, c) }.let { ms -> Match(c, ms.map { it.score }.average(), ms.flatMap { it.reasons }.distinct().take(1)) }
            }.sortedByDescending { it.score }
        }.onFailure { error = it.message }.getOrDefault(emptyList())
    }
    Column(Modifier.fillMaxSize()) {
        DetailBar("Pick ${target.label.lowercase()}", { Nav.back() })
        Row(Modifier.padding(horizontal = 20.dp), verticalAlignment = Alignment.CenterVertically) {
            Field(query, { query = it }, "Search ${target.label.lowercase()} (e.g. black cargo)", Modifier.weight(1f))
            Spacer(Modifier.width(8.dp))
            RoundIconButton(Ic.Search, { submitted = query.trim() }, dark = true, size = 48.dp)
        }
        if (anchor != null && submitted.isBlank()) Text(
            "Ranked for your ${anchor.title}", style = Type.small, modifier = Modifier.padding(start = 20.dp, top = 10.dp),
        )
        LazyVerticalGrid(
            GridCells.Fixed(2), Modifier.weight(1f), contentPadding = PaddingValues(20.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp), verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            val list = matches
            when {
                list == null -> items(4) { Box(Modifier.fillMaxWidth().height(220.dp).clip(Rounded).background(Ink.Tile)) }
                list.isEmpty() -> item(span = { GridItemSpan(2) }) { Text(error ?: "Nothing found — try a search.", style = Type.small) }
                else -> items(list, key = { it.piece.key }) { m ->
                    MatchCard(m.piece, m.score, m.reasons.firstOrNull(), onOpen = {
                        when (val pc = m.piece) { is Piece.Shop -> Nav.go(Screen.ProductDetail(pc.p.id)); is Piece.Closet -> Nav.go(Screen.ItemDetail(pc.item.id)) }
                    }, onAdd = { ShopState.put(m.piece); Nav.back() })
                }
            }
        }
    }
}

/** Last step: dress your own photo in the look on your desktop GPU (StyleMe Studio + OpenTryOn). */
@Composable
fun AiDressScreen(outfitId: String?) {
    val outfit = outfitId?.let { id -> ShopState.outfits.firstOrNull { it.id == id } }
    val pieces = outfit?.pieces?.associateBy { ShopState.slotOf(it) } ?: ShopState.look.toMap()
    val person = rememberBitmap("person", Store.baseId) { Studio.personPhoto() }
    var result by remember { mutableStateOf<Bitmap?>(null) }
    var busy by remember { mutableStateOf(false) }
    var status by remember { mutableStateOf<String?>(null) }
    var health by remember { mutableStateOf<Studio.Health?>(null) }
    val scope = rememberCoroutineScope()
    LaunchedEffect(Unit) { health = Studio.health() }

    Column(Modifier.fillMaxSize()) {
        DetailBar("Dress me", { Nav.back() })
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 20.dp)) {
            Box(Modifier.fillMaxWidth().aspectRatio(0.75f).clip(RoundedLg).background(TileBrush), contentAlignment = Alignment.Center) {
                Bmp(result ?: person, Modifier.fillMaxSize(), ContentScale.Crop)
                if (busy) Column(
                    Modifier.fillMaxSize().background(Color(0x88FFFFFF)), verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    CircularProgressIndicator(color = Ink.Text, strokeWidth = 2.5.dp)
                    Spacer(Modifier.height(12.dp))
                    Text(status ?: "Dressing you…", style = Type.label)
                }
                if (result != null) Text(
                    "AI try-on", style = Type.small.copy(color = Color.White, fontSize = 12.sp),
                    modifier = Modifier.align(Alignment.TopStart).padding(14.dp).clip(CircleShape).background(Color(0x99111111)).padding(horizontal = 10.dp, vertical = 4.dp),
                )
            }
            Spacer(Modifier.height(14.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                ShopState.SLOTS.mapNotNull { pieces[it] }.forEach { PieceImage(it, Modifier.size(58.dp).clip(RoundedCornerShape(12.dp)), padding = 4.dp) }
            }
            Spacer(Modifier.height(16.dp))
            val h = health
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(9.dp).clip(CircleShape).background(when { h == null -> Ink.Faint; h.ok -> Color(0xFF12B76A); else -> Color(0xFFF04438) }))
                Spacer(Modifier.width(8.dp))
                Text(
                    when { h == null -> "Looking for StyleMe Studio…"; h.ok -> "Studio connected · ${h.model} on ${h.device}"; else -> h.error ?: "Studio offline" },
                    style = Type.small.copy(color = Ink.Text),
                )
            }
            Spacer(Modifier.height(8.dp))
            Text(
                "The try-on model runs on your computer's graphics card with StyleMe Studio (desktop app, OpenTryOn). Start it on a PC on the same Wi-Fi and enter its address in Menu. Uses your try-on body photo.",
                style = Type.small,
            )
            status?.takeIf { !busy }?.let { Spacer(Modifier.height(10.dp)); Text(it, style = Type.small.copy(color = Color(0xFFB42318))) }
            Spacer(Modifier.height(20.dp))
        }
        Column(Modifier.fillMaxWidth().navigationBarsPadding().padding(start = 20.dp, end = 20.dp, bottom = 12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            if (result != null) PillButton("Save to my looks", {
                if (outfit != null) ShopState.setPhoto(outfit.id, result!!) else ShopState.saveOutfit("", result)
                Toasts.show("Saved to your looks"); Nav.tab(Screen.Tab.Saved)
            }, Modifier.fillMaxWidth(), icon = Ic.Heart)
            PillButton(
                if (busy) "Working…" else if (result != null) "Try again" else "Dress me", {
                    val photo = person ?: run { status = "Add a photo of yourself first (camera button)."; return@PillButton }
                    busy = true; status = "Sending to your studio…"
                    scope.launch {
                        try {
                            status = "Dressing you — this takes about 20–60 s on a GPU"
                            result = Studio.dress(photo, pieces); status = null
                        } catch (e: Exception) { status = e.message ?: "Try-on failed" }
                        busy = false
                    }
                },
                Modifier.fillMaxWidth(), icon = Ic.Sparkles, enabled = !busy && health?.ok == true, dark = result == null,
            )
            if (health?.ok != true) PillButton("Set up the studio", { Nav.go(Screen.Profile) }, Modifier.fillMaxWidth(), dark = false)
        }
    }
}
