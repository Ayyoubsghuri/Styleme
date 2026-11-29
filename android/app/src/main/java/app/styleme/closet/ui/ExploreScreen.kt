package app.styleme.closet.ui

import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.styleme.closet.data.BOTTOM_CATS
import app.styleme.closet.data.Item
import app.styleme.closet.data.Store
import app.styleme.closet.data.TOP_CATS

private enum class ClosetTab(val label: String) { All("All"), Tops("Tops"), Bottoms("Bottoms"), Wishlist("Wishlist") }
private enum class Sort(val label: String) { Newest("Newest"), Colour("Colour"), Name("Name") }

object ExploreState {
    var tab by mutableStateOf(0)
    var category by mutableStateOf<String?>(null)
    var sort by mutableStateOf(0)
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun ExploreScreen() {
    val tab = ClosetTab.entries[ExploreState.tab]
    var searching by rememberSaveable { mutableStateOf(false) }
    var query by rememberSaveable { mutableStateOf("") }
    var filterOpen by remember { mutableStateOf(false) }

    val shown = Store.items
        .filter {
            when (tab) {
                ClosetTab.All -> it.owned
                ClosetTab.Tops -> it.owned && it.isTop
                ClosetTab.Bottoms -> it.owned && !it.isTop
                ClosetTab.Wishlist -> !it.owned
            }
        }
        .filter { ExploreState.category == null || it.category == ExploreState.category }
        .filter { query.isBlank() || listOf(it.name, it.brand, it.category, it.colorName).any { f -> f.contains(query, true) } }
        .let { l ->
            when (Sort.entries[ExploreState.sort]) {
                Sort.Newest -> l.sortedByDescending { it.createdAt }
                Sort.Colour -> l.sortedBy { android.graphics.Color.luminance(it.color) }
                Sort.Name -> l.sortedBy { it.name }
            }
        }

    LazyVerticalGrid(
        GridCells.Fixed(2),
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 120.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalArrangement = Arrangement.spacedBy(18.dp),
    ) {
        item(span = { GridItemSpan(2) }) {
            Column(Modifier.statusBarsPadding()) {
                // Header: script wordmark + search / bag / menu
                Row(Modifier.fillMaxWidth().height(64.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text("StyleMe", style = Type.logo, modifier = Modifier.padding(top = 6.dp))
                    Spacer(Modifier.weight(1f))
                    IconTap(Ic.Search, { searching = !searching; if (!searching) query = "" })
                    IconTap(Ic.Bag, { ExploreState.tab = ClosetTab.Wishlist.ordinal; ExploreState.category = null })
                    IconTap(Ic.Menu, { Nav.go(Screen.Profile) })
                }
                if (searching) {
                    Row(
                        Modifier.fillMaxWidth().padding(bottom = 8.dp).clip(CircleShape).background(Ink.Tile).padding(horizontal = 16.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(Ic.Search, size = 18.dp, tint = Ink.Muted)
                        Spacer(Modifier.width(10.dp))
                        Box(Modifier.weight(1f)) {
                            if (query.isEmpty()) Text("Search your closet", style = Type.body.copy(color = Ink.Faint))
                            BasicTextField(query, { query = it }, textStyle = Type.body, singleLine = true, modifier = Modifier.fillMaxWidth())
                        }
                    }
                }
                // Underline tabs
                Row(Modifier.fillMaxWidth()) {
                    ClosetTab.entries.forEach { t ->
                        val on = t == tab
                        Column(
                            Modifier
                                .weight(1f)
                                .clickable(remember { MutableInteractionSource() }, null) { ExploreState.tab = t.ordinal; ExploreState.category = null },
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            Text(t.label, style = Type.title.copy(color = if (on) Ink.Text else Ink.Muted), modifier = Modifier.padding(vertical = 10.dp))
                            Box(Modifier.width(56.dp).height(2.5.dp).background(if (on) Ink.Text else Color.Transparent))
                        }
                    }
                }
                Box(Modifier.fillMaxWidth().height(1.dp).background(Ink.Line))
                Row(Modifier.padding(top = 16.dp, bottom = 2.dp), verticalAlignment = Alignment.CenterVertically) {
                    Chip("Sort and filter") { filterOpen = true }
                    ExploreState.category?.let { Spacer(Modifier.width(8.dp)); Chip("$it  ✕", selected = true) { ExploreState.category = null } }
                    Spacer(Modifier.weight(1f))
                    Text("${shown.size} pieces", style = Type.small)
                }
            }
        }
        if (shown.isEmpty()) item(span = { GridItemSpan(2) }) { EmptyCloset(tab == ClosetTab.Wishlist) }
        items(shown, key = { it.id }) { ProductCard(it) { Nav.go(Screen.ItemDetail(it.id)) } }
    }

    if (filterOpen) {
        ModalBottomSheet(onDismissRequest = { filterOpen = false }, containerColor = Color.White) {
            Column(Modifier.padding(horizontal = 20.dp).padding(bottom = 28.dp).navigationBarsPadding().animateContentSize()) {
                Text("Sort and filter", style = Type.h2)
                Spacer(Modifier.height(18.dp))
                Eyebrow("Sort by")
                Spacer(Modifier.height(10.dp))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Sort.entries.forEach { s -> Chip(s.label, ExploreState.sort == s.ordinal) { ExploreState.sort = s.ordinal } }
                }
                Spacer(Modifier.height(20.dp))
                Eyebrow("Category")
                Spacer(Modifier.height(10.dp))
                val cats = when (tab) { ClosetTab.Tops -> TOP_CATS; ClosetTab.Bottoms -> BOTTOM_CATS; else -> TOP_CATS + BOTTOM_CATS }
                val have = Store.items.map { it.category }.toSet()
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Chip("All", ExploreState.category == null) { ExploreState.category = null }
                    cats.filter { it in have }.forEach { c -> Chip(c, ExploreState.category == c) { ExploreState.category = c } }
                }
                Spacer(Modifier.height(24.dp))
                PillButton("Show results", { filterOpen = false }, Modifier.fillMaxWidth())
            }
        }
    }
}

/** Store-listing card: grey tile with the garment cut-out, bold label, grey name. */
@Composable
fun ProductCard(item: Item, onClick: () -> Unit) {
    Column(Modifier.clickable(remember { MutableInteractionSource() }, null, onClick = onClick)) {
        ItemCut(item, Modifier.fillMaxWidth().aspectRatio(0.86f).clip(Rounded), padding = 10.dp)
        Spacer(Modifier.height(10.dp))
        Text(item.label, style = Type.label, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(horizontal = 4.dp))
        Text(
            if (!item.owned && item.price.isNotBlank()) "${item.name} · ${item.price}" else item.name,
            style = Type.small, maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp),
        )
    }
}

@Composable
private fun EmptyCloset(wishlist: Boolean) {
    Column(Modifier.fillMaxWidth().padding(vertical = 48.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Text(if (wishlist) "Nothing on your wishlist" else "Your closet is empty", style = Type.h2)
        Spacer(Modifier.height(8.dp))
        Text(
            if (wishlist) "Share a store screenshot to StyleMe to try it on first." else "Tap the camera to shoot your first top or bottom.",
            style = Type.small,
        )
    }
}
