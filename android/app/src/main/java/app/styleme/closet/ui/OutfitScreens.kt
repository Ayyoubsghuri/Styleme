package app.styleme.closet.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import android.graphics.BitmapFactory
import app.styleme.closet.shop.Outfit
import app.styleme.closet.shop.Piece
import app.styleme.closet.shop.ShopState
import app.styleme.closet.shop.money

/** Saved store look: the AI photo if you made one, else a flat lay. */
@Composable
fun OutfitCard(o: Outfit) {
    Box(Modifier.fillMaxWidth().aspectRatio(0.62f).clip(RoundedLg).clickable { Nav.go(Screen.OutfitView(o.id)) }) {
        OutfitPicture(o, Modifier.fillMaxSize())
        Box(Modifier.fillMaxSize().background(Brush.verticalGradient(0.6f to Color.Transparent, 1f to Color(0x80000000))))
        Column(Modifier.align(Alignment.BottomStart).padding(14.dp)) {
            Text(o.name, style = Type.label.copy(color = Color.White))
            Text("${o.pieces.size} pieces" + (if (o.total > 0) " · ${money(o.total, "USD")}" else ""), style = Type.small.copy(color = Color.White, fontSize = 12.sp))
        }
        if (o.hasPhoto) Text(
            "AI", style = Type.small.copy(color = Color.White, fontSize = 11.sp),
            modifier = Modifier.align(Alignment.TopStart).padding(10.dp).clip(CircleShape).background(Color(0x99111111)).padding(horizontal = 8.dp, vertical = 2.dp),
        )
    }
}

@Composable
private fun OutfitPicture(o: Outfit, modifier: Modifier) {
    if (o.hasPhoto) {
        val b = rememberBitmap("outfit", o.id) { BitmapFactory.decodeFile(ShopState.photoFile(o.id).path) }
        Bmp(b, modifier.background(TileBrush), ContentScale.Crop)
    } else FlatLay(o.pieces.associateBy { ShopState.slotOf(it) }, modifier)
}

@Composable
fun OutfitViewScreen(id: String) {
    val o = ShopState.outfits.firstOrNull { it.id == id } ?: run { LaunchedEffect(id) { Nav.back() }; return }
    Column(Modifier.fillMaxSize()) {
        DetailBar(o.name, { Nav.back() }) { IconTap(Ic.Trash, { ShopState.deleteOutfit(o.id); Nav.back() }, size = 21.dp) }
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 20.dp)) {
            OutfitPicture(o, Modifier.fillMaxWidth().aspectRatio(0.75f).clip(RoundedLg))
            Spacer(Modifier.height(18.dp))
            Text("Wearing", style = Type.h1.copy(fontSize = 26.sp))
            Spacer(Modifier.height(8.dp))
            o.pieces.forEach { p ->
                Row(Modifier.fillMaxWidth().padding(vertical = 6.dp).clickable {
                    when (p) { is Piece.Shop -> Nav.go(Screen.ProductDetail(p.p.id)); is Piece.Closet -> Nav.go(Screen.ItemDetail(p.item.id)) }
                }, verticalAlignment = Alignment.CenterVertically) {
                    PieceImage(p, Modifier.size(60.dp).clip(RoundedCornerShape(12.dp)), padding = 4.dp)
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(p.subtitle.uppercase(), style = BrandStyle)
                        Text(p.title, style = Type.label, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    Text((p as? Piece.Shop)?.p?.priceLabel ?: "Owned", style = Type.label)
                }
            }
            Spacer(Modifier.height(16.dp))
        }
        Row(Modifier.fillMaxWidth().navigationBarsPadding().padding(start = 20.dp, end = 20.dp, bottom = 12.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            PillButton("Edit look", {
                ShopState.clearLook(); o.pieces.forEach { ShopState.put(it) }; Nav.go(Screen.LookBuilder)
            }, Modifier.weight(1f), dark = false)
            PillButton("Dress me", { Nav.go(Screen.AiDress(o.id)) }, Modifier.weight(1f), icon = Ic.Sparkles)
        }
    }
}
