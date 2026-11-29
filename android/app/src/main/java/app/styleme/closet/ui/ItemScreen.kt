package app.styleme.closet.ui

import androidx.compose.foundation.background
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.unit.dp
import app.styleme.closet.data.Store
import kotlinx.coroutines.launch

@Composable
fun ItemScreen(id: String) {
    val item = Store.item(id) ?: run { androidx.compose.runtime.LaunchedEffect(id) { Nav.back() }; return }
    val pager = rememberPagerState { 2 }
    val scope = rememberCoroutineScope()
    var confirm by remember { mutableStateOf(false) }
    val partners = if (item.isTop) Store.bottoms() else Store.tops()

    Column(Modifier.fillMaxSize()) {
        DetailBar(item.category, { Nav.back() }) { IconTap(Ic.Trash, { confirm = true }, size = 21.dp) }
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
            Box(Modifier.padding(horizontal = 20.dp).fillMaxWidth().aspectRatio(0.8f).clip(RoundedLg)) {
                HorizontalPager(pager, Modifier.fillMaxSize()) { page ->
                    if (page == 0) ItemCut(item, Modifier.fillMaxSize(), padding = 24.dp)
                    else {
                        val photo = rememberBitmap(item.id) { Store.bitmap(item.id, "jpg") }
                        Bmp(photo, Modifier.fillMaxSize().background(Ink.Tile), ContentScale.Crop)
                    }
                }
                Text(
                    if (pager.currentPage == 0) "Product" else "On you",
                    style = Type.small.copy(color = Ink.Text),
                    modifier = Modifier.align(Alignment.TopStart).padding(14.dp).clip(CircleShape).background(Color.White).padding(horizontal = 12.dp, vertical = 5.dp),
                )
            }
            Dots(2, pager.currentPage, Modifier.align(Alignment.CenterHorizontally).padding(top = 14.dp)) { scope.launch { pager.animateScrollToPage(it) } }
            Column(Modifier.padding(horizontal = 20.dp, vertical = 18.dp)) {
                Text(item.label, style = Type.title.copy(color = Ink.Muted))
                Text(item.name, style = Type.h1)
                Spacer(Modifier.height(14.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(18.dp).clip(CircleShape).background(Color(item.color)))
                    Text(item.colorName, style = Type.body)
                    Text("·", style = Type.body.copy(color = Ink.Faint))
                    Text(if (item.owned) "In your closet" else "Wishlist${if (item.price.isNotBlank()) " · ${item.price}" else ""}", style = Type.body)
                }
                if (!item.owned) {
                    Spacer(Modifier.height(14.dp))
                    PillButton("I bought it", { Store.updateItem(item.copy(owned = true)); Toasts.show("Moved to your closet") }, dark = false, icon = Ic.Check, height = 44.dp)
                }
                if (Store.baseId != item.id && item.isTop) {
                    Spacer(Modifier.height(10.dp))
                    Text(
                        "Use this photo for store try-ons", style = Type.small.copy(color = Ink.Text),
                        modifier = Modifier.clickable { Store.setBase(item.id); Toasts.show("Try-on body updated") }.padding(vertical = 6.dp),
                    )
                }
            }
            if (partners.isNotEmpty() && item.owned) {
                Text("Pairs with", style = Type.h2, modifier = Modifier.padding(horizontal = 20.dp))
                Spacer(Modifier.height(12.dp))
                LazyRow(contentPadding = PaddingValues(horizontal = 20.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    items(partners, key = { it.id }) { p ->
                        val (t, b) = if (item.isTop) item to p else p to item
                        Column(Modifier.width(120.dp).clickable { Nav.go(Screen.YourLook(topId = t.id, bottomId = b.id)) }) {
                            OutfitImage(t, b, Modifier.fillMaxWidth().aspectRatio(0.75f).clip(RoundedCornerShape(16.dp)), width = 300)
                            Spacer(Modifier.height(6.dp))
                            Text(p.name, style = Type.small, maxLines = 1)
                        }
                    }
                }
            }
            Spacer(Modifier.height(24.dp))
        }
        PillButton(
            "Try it on", { Nav.go(if (item.isTop) Screen.YourLook(topId = item.id) else Screen.YourLook(bottomId = item.id)) },
            Modifier.fillMaxWidth().navigationBarsPadding().padding(start = 20.dp, end = 20.dp, bottom = 12.dp),
            trailing = Ic.ArrowRight,
        )
    }

    if (confirm) {
        AlertDialog(
            onDismissRequest = { confirm = false },
            confirmButton = { TextButton({ confirm = false; Store.deleteItem(item.id); Nav.back() }) { Text("Delete", style = Type.label) } },
            dismissButton = { TextButton({ confirm = false }) { Text("Cancel", style = Type.label.copy(color = Ink.Muted)) } },
            title = { Text("Delete ${item.name}?", style = Type.h2) },
            text = { Text("Saved looks with this piece are removed too.", style = Type.small) },
            containerColor = Color.White,
        )
    }
}
