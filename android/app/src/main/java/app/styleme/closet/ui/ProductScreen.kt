package app.styleme.closet.ui

import android.content.Intent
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.styleme.closet.shop.Catalog
import app.styleme.closet.shop.Kind
import app.styleme.closet.shop.Match
import app.styleme.closet.shop.Matcher
import app.styleme.closet.shop.Piece
import app.styleme.closet.shop.ShopState
import kotlinx.coroutines.launch

/** Step 2: one product, and the pieces that go with it (from the stores and your closet). */
@Composable
fun ProductScreen(id: String) {
    val product by produceState(Catalog.peek(id), id) { value = runCatching { Catalog.product(id) }.getOrNull() ?: value }
    val p = product
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    if (p == null) {
        Column(Modifier.fillMaxSize()) { DetailBar("", { Nav.back() }); Text("Loading…", style = Type.small, modifier = Modifier.padding(24.dp)) }
        return
    }
    val piece = Piece.Shop(p)
    val pager = rememberPagerState { p.images.size.coerceAtLeast(1) }
    val inLook = ShopState.inLook(piece)

    Column(Modifier.fillMaxSize()) {
        DetailBar(p.kind.label, { Nav.back() }) {
            IconTap(if (ShopState.isFavorite(p.id)) Ic.HeartFilled else Ic.Heart, { ShopState.toggleFavorite(p) })
            IconTap(Ic.Share, {
                ctx.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).apply { type = "text/plain"; putExtra(Intent.EXTRA_TEXT, "${p.brand} ${p.title} ${p.buyUrl ?: ""}") }, "Share"))
            })
        }
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
            Box(Modifier.padding(horizontal = 20.dp).fillMaxWidth().aspectRatio(0.86f).clip(RoundedLg).background(TileBrush)) {
                HorizontalPager(pager, Modifier.fillMaxSize()) { i -> NetImage(p.images.getOrNull(i), Modifier.fillMaxSize().padding(22.dp), maxSide = 1080) }
            }
            if (p.images.size > 1) Dots(p.images.size.coerceAtMost(8), pager.currentPage.coerceAtMost(7), Modifier.align(Alignment.CenterHorizontally).padding(top = 12.dp)) { scope.launch { pager.animateScrollToPage(it) } }
            Column(Modifier.padding(horizontal = 20.dp, vertical = 16.dp)) {
                Row(verticalAlignment = Alignment.Top) {
                    Column(Modifier.weight(1f)) {
                        Text(p.brand.uppercase(), style = BrandStyle)
                        Spacer(Modifier.height(4.dp))
                        Text(p.title, style = Type.h2)
                    }
                    Spacer(Modifier.width(12.dp))
                    Price(p, big = true)
                }
                Spacer(Modifier.height(6.dp))
                Text("Sold by ${p.store}", style = Type.small)
                if (p.colors.isNotEmpty()) {
                    Spacer(Modifier.height(14.dp))
                    Eyebrow("Colour")
                    Spacer(Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        p.colors.take(4).forEach { (hex, _) ->
                            Box(Modifier.size(26.dp).clip(CircleShape).background(Color(android.graphics.Color.parseColor(hex))).border(1.dp, Ink.Line, CircleShape))
                        }
                    }
                }
                val details = (p.attributes.filterKeys { it in setOf("top-fit", "bottom-fit", "fit", "fabric", "pattern", "rise", "leg-style", "neckline", "sleeve-length-type") }
                    .map { (k, v) -> "${k.replace('-', ' ').replaceFirstChar { it.uppercase() }}: ${v.joinToString()}" } + p.features).take(5)
                if (details.isNotEmpty()) {
                    Spacer(Modifier.height(14.dp))
                    details.forEach { Text("·  $it", style = Type.small.copy(color = Ink.Text), modifier = Modifier.padding(vertical = 2.dp)) }
                }
            }
            // The core idea: what goes with this?
            Matcher.partnersFor(p.kind).forEach { target -> PairsRow(piece, target) }
            Spacer(Modifier.height(16.dp))
        }
        Row(
            Modifier.fillMaxWidth().navigationBarsPadding().padding(start = 20.dp, end = 20.dp, bottom = 12.dp, top = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            PillButton(
                if (inLook) "In your look" else "Add to look", {
                    if (inLook) Nav.go(Screen.LookBuilder) else { ShopState.put(piece); Toasts.show("Added — now pick what goes with it") }
                },
                Modifier.weight(1f), icon = if (inLook) Ic.Check else Ic.Plus,
            )
            PillButton("Buy", { p.buyUrl?.let { ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(it))) } }, dark = false, trailing = Ic.ArrowRight, enabled = p.buyUrl != null)
        }
    }
}

/** "Pairs well with: Bottoms" — store matches ranked by colour + style, plus your own clothes. */
@Composable
fun PairsRow(picked: Piece, target: Kind) {
    var matches by remember(picked.key, target) { mutableStateOf<List<Match>?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    val closet = remember(picked.key, target) { Matcher.closetMatches(picked, target).take(4) }
    LaunchedEffect(picked.key, target) {
        matches = runCatching { Matcher.storeMatches(picked, target).take(10) }.onFailure { error = it.message }.getOrDefault(emptyList())
    }
    val label = when (target) { Kind.Bottom -> "bottoms"; Kind.Top -> "tops"; Kind.Shoes -> "shoes"; Kind.Outer -> "a jacket"; else -> target.label.lowercase() }
    Column(Modifier.padding(top = 18.dp)) {
        Row(Modifier.padding(horizontal = 20.dp), verticalAlignment = Alignment.Bottom) {
            Text("Pairs well: $label", style = Type.h2.copy(fontSize = 19.sp))
            Spacer(Modifier.weight(1f))
            Text("More", style = Type.small.copy(color = Ink.Text), modifier = Modifier.clickable { Nav.go(Screen.SlotPicker(target.name, picked.key)) }.padding(start = 8.dp, top = 4.dp, bottom = 4.dp))
        }
        Spacer(Modifier.height(12.dp))
        val all = closet + (matches ?: emptyList())
        when {
            matches == null && closet.isEmpty() -> Row(Modifier.padding(horizontal = 20.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                repeat(3) { Box(Modifier.size(150.dp, 176.dp).clip(Rounded).background(Ink.Tile)) }
            }
            all.isEmpty() -> Text(error ?: "Nothing found yet.", style = Type.small, modifier = Modifier.padding(horizontal = 20.dp))
            else -> LazyRow(contentPadding = PaddingValues(horizontal = 20.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                items(all, key = { it.piece.key }) { m ->
                    MatchCard(m.piece, m.score, m.reasons.firstOrNull(), onOpen = {
                        when (val pc = m.piece) { is Piece.Shop -> Nav.go(Screen.ProductDetail(pc.p.id)); is Piece.Closet -> Nav.go(Screen.ItemDetail(pc.item.id)) }
                    }, onAdd = {
                        if (!ShopState.inLook(picked)) ShopState.put(picked)
                        if (ShopState.inLook(m.piece)) ShopState.remove(ShopState.slotOf(m.piece)) else ShopState.put(m.piece)
                    })
                }
            }
        }
    }
}
