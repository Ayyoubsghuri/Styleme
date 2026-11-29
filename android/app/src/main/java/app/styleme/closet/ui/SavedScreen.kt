package app.styleme.closet.ui

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.styleme.closet.data.Look
import app.styleme.closet.data.OCCASIONS
import app.styleme.closet.data.Store

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun SavedScreen() {
    var filter by rememberSaveable { mutableStateOf<String?>(null) }
    var deleting by remember { mutableStateOf<Look?>(null) }
    val occasions = (OCCASIONS.filter { o -> Store.looks.any { it.occasion == o } } + Store.looks.map { it.occasion }).distinct()
    val shown = Store.looks.filter { filter == null || it.occasion == filter }

    LazyVerticalGrid(
        GridCells.Fixed(2), Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 120.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp), verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        item(span = { GridItemSpan(2) }) {
            Column(Modifier.statusBarsPadding().padding(top = 18.dp)) {
                Text("Saved looks", style = Type.h1)
                Spacer(Modifier.height(4.dp))
                Text("${Store.looks.size + app.styleme.closet.shop.ShopState.outfits.size} looks · ${app.styleme.closet.shop.ShopState.favorites.size} hearted", style = Type.small)
                Spacer(Modifier.height(16.dp))
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Chip("All", filter == null) { filter = null }
                    occasions.forEach { o -> Chip(o, filter == o) { filter = o } }
                }
                Spacer(Modifier.height(4.dp))
            }
        }
        if (filter == null && app.styleme.closet.shop.ShopState.outfits.isNotEmpty()) {
            item(span = { GridItemSpan(2) }) { Text("From the store", style = Type.h2.copy(fontSize = 19.sp)) }
            items(app.styleme.closet.shop.ShopState.outfits, key = { "o" + it.id }) { o -> OutfitCard(o) }
            item(span = { GridItemSpan(2) }) { Text("From your closet", style = Type.h2.copy(fontSize = 19.sp), modifier = Modifier.padding(top = 8.dp)) }
        }
        if (shown.isEmpty()) item(span = { GridItemSpan(2) }) {
            Column(Modifier.padding(vertical = 40.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Text("No saved looks yet", style = Type.h2)
                Spacer(Modifier.height(8.dp))
                Text("Tap the heart on any look to keep it here.", style = Type.small)
            }
        }
        items(shown, key = { it.id }) { look ->
            val bmp = rememberBitmap(look.id) { Store.bitmap(look.id, "look.jpg") }
            Box(
                Modifier
                    .fillMaxWidth()
                    .aspectRatio(0.62f)
                    .clip(RoundedLg)
                    .background(TileBrush)
                    .combinedClickable(onLongClick = { deleting = look }) { Nav.go(Screen.YourLook(lookId = look.id)) },
            ) {
                Bmp(bmp, Modifier.fillMaxSize(), ContentScale.Crop)
                Box(Modifier.fillMaxSize().background(Brush.verticalGradient(0.6f to Color.Transparent, 1f to Color(0x80000000))))
                Column(Modifier.align(Alignment.BottomStart).padding(14.dp)) {
                    Text(look.name, style = Type.label.copy(color = Color.White))
                    Spacer(Modifier.height(6.dp))
                    Text(
                        look.occasion, style = Type.small.copy(color = Color.White, fontSize = 12.sp),
                        modifier = Modifier.clip(CircleShape).background(Color(0x55FFFFFF)).padding(horizontal = 10.dp, vertical = 3.dp),
                    )
                }
            }
        }
    }

    deleting?.let { l ->
        AlertDialog(
            onDismissRequest = { deleting = null },
            confirmButton = { TextButton({ Store.deleteLook(l.id); deleting = null }) { Text("Delete", style = Type.label) } },
            dismissButton = { TextButton({ deleting = null }) { Text("Cancel", style = Type.label.copy(color = Ink.Muted)) } },
            title = { Text("Delete “${l.name}”?", style = Type.h2) },
            text = { Text("The clothes stay in your closet.", style = Type.small) },
            containerColor = Color.White,
        )
    }
}
