package app.styleme.closet.ui

import android.graphics.Bitmap
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import app.styleme.closet.data.Store
import app.styleme.closet.shop.Kind
import app.styleme.closet.shop.NetImages
import app.styleme.closet.shop.Piece
import app.styleme.closet.shop.Product
import app.styleme.closet.shop.ShopState

/** A remote product photo, fetched and cached. */
@Composable
fun NetImage(url: String?, modifier: Modifier = Modifier, scale: ContentScale = ContentScale.Fit, maxSide: Int = 720, onTile: Boolean = true) {
    val bmp by produceState<Bitmap?>(url?.let { NetImages.cached(it, maxSide) }, url) {
        if (url != null && value == null) value = NetImages.load(url, maxSide)
    }
    Bmp(bmp, modifier, scale, if (onTile) OnTile else null)
}

/** Image for any look piece: store photo or your closet cut-out. */
@Composable
fun PieceImage(p: Piece, modifier: Modifier = Modifier, padding: Dp = 8.dp) {
    when (p) {
        is Piece.Shop -> Box(modifier.background(TileBrush), contentAlignment = Alignment.Center) { NetImage(p.p.image, Modifier.fillMaxSize().padding(padding)) }
        is Piece.Closet -> ItemCut(p.item, modifier, padding)
    }
}

val BrandStyle get() = Type.eyebrow.copy(color = Ink.Text, fontWeight = FontWeight.SemiBold, fontSize = 11.sp, letterSpacing = 0.08.em)

@Composable
fun Price(p: Product, big: Boolean = false) {
    Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(p.priceLabel, style = (if (big) Type.h2 else Type.label).copy(color = if (p.onSale) Color(0xFFC2410C) else Ink.Text))
        if (p.onSale) Text(app.styleme.closet.shop.money(p.compareAt!!, p.currency), style = Type.small.copy(textDecoration = TextDecoration.LineThrough))
    }
}

/** Store product card: grey tile, heart, BRAND, title, price. */
@Composable
fun ProductTile(p: Product, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Column(modifier.clickable(remember { MutableInteractionSource() }, null, onClick = onClick)) {
        Box(Modifier.fillMaxWidth().aspectRatio(0.82f).clip(Rounded).background(TileBrush)) {
            NetImage(p.image, Modifier.fillMaxSize().padding(10.dp))
            val fav = ShopState.isFavorite(p.id)
            Box(
                Modifier.align(Alignment.TopEnd).padding(8.dp).size(32.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.9f))
                    .clickable { ShopState.toggleFavorite(p) },
                contentAlignment = Alignment.Center,
            ) { Icon(if (fav) Ic.HeartFilled else Ic.Heart, size = 17.dp) }
            if (ShopState.inLook(Piece.Shop(p))) Text(
                "In your look", style = Type.small.copy(color = Color.White, fontSize = 11.sp),
                modifier = Modifier.align(Alignment.BottomStart).padding(8.dp).clip(CircleShape).background(Ink.Dark).padding(horizontal = 9.dp, vertical = 3.dp),
            )
        }
        Spacer(Modifier.height(10.dp))
        Text(p.brand.uppercase(), style = BrandStyle, maxLines = 1, modifier = Modifier.padding(horizontal = 2.dp))
        Text(p.title, style = Type.small.copy(color = Ink.Text), maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(horizontal = 2.dp, vertical = 2.dp))
        Box(Modifier.padding(horizontal = 2.dp)) { Price(p) }
    }
}

/** A horizontal suggestion card with a match score. */
@Composable
fun MatchCard(piece: Piece, score: Double, reason: String?, onOpen: () -> Unit, onAdd: () -> Unit) {
    Column(Modifier.width(150.dp).clickable(onClick = onOpen)) {
        Box(Modifier.fillMaxWidth().aspectRatio(0.85f).clip(RoundedCornerShape(16.dp))) {
            PieceImage(piece, Modifier.fillMaxSize())
            Text(
                "${(score * 100).toInt()}% match", style = Type.small.copy(color = Color.White, fontSize = 11.sp),
                modifier = Modifier.align(Alignment.TopStart).padding(8.dp).clip(CircleShape).background(Ink.Dark.copy(alpha = 0.85f)).padding(horizontal = 8.dp, vertical = 3.dp),
            )
            val added = ShopState.inLook(piece)
            Box(
                Modifier.align(Alignment.BottomEnd).padding(8.dp).size(34.dp).clip(CircleShape).background(if (added) Ink.Dark else Color.White).clickable(onClick = onAdd),
                contentAlignment = Alignment.Center,
            ) { Icon(if (added) Ic.Check else Ic.Plus, size = 18.dp, tint = if (added) Color.White else Ink.Text) }
        }
        Spacer(Modifier.height(8.dp))
        Text(piece.subtitle.uppercase(), style = BrandStyle, maxLines = 1)
        Text(piece.title, style = Type.small.copy(color = Ink.Text), maxLines = 1, overflow = TextOverflow.Ellipsis)
        Row(verticalAlignment = Alignment.CenterVertically) {
            (piece as? Piece.Shop)?.let { Text(it.p.priceLabel, style = Type.small.copy(color = Ink.Text, fontWeight = FontWeight.SemiBold)) }
            reason?.let { Text(if (piece is Piece.Shop) " · $it" else it, style = Type.small.copy(fontSize = 12.sp), maxLines = 1, overflow = TextOverflow.Ellipsis) }
        }
    }
}

/** Flat-lay collage of a look, like a styled poster: jacket and top up top, bottom below, shoes at the side. */
@Composable
fun FlatLay(pieces: Map<Kind, Piece>, modifier: Modifier = Modifier) {
    Box(modifier.background(TileBrush)) {
        val outer = pieces[Kind.Outer]; val top = pieces[Kind.Top]; val bottom = pieces[Kind.Bottom]; val shoes = pieces[Kind.Shoes]
        @Composable fun img(p: Piece?, m: Modifier) {
            p ?: return
            when (p) {
                is Piece.Shop -> NetImage(p.p.image, m)
                is Piece.Closet -> { val b = rememberBitmap(p.item.id) { Store.bitmap(p.item.id, "cut.png") }; Bmp(b, m) }
            }
        }
        img(outer, Modifier.fillMaxWidth(0.48f).fillMaxHeight(0.42f).align(Alignment.TopStart).padding(start = 14.dp, top = 18.dp))
        img(top, Modifier.fillMaxWidth(0.52f).fillMaxHeight(0.42f).align(if (outer != null) Alignment.TopEnd else Alignment.TopCenter).padding(end = 10.dp, top = 12.dp))
        img(bottom, Modifier.fillMaxWidth(0.5f).fillMaxHeight(0.54f).align(Alignment.BottomCenter).padding(bottom = 14.dp))
        img(shoes, Modifier.fillMaxWidth(0.3f).fillMaxHeight(0.22f).align(Alignment.BottomEnd).padding(end = 12.dp, bottom = 18.dp))
        if (pieces.isEmpty()) Text("Your look is empty", style = Type.small, modifier = Modifier.align(Alignment.Center))
    }
}

/** Little "3" badge for the bag icon. */
@Composable
fun Badge(n: Int, modifier: Modifier = Modifier) {
    if (n <= 0) return
    Box(modifier.size(17.dp).clip(CircleShape).background(Ink.Dark).border(1.5.dp, Color.White, CircleShape), contentAlignment = Alignment.Center) {
        Text("$n", style = Type.small.copy(color = Color.White, fontSize = 10.sp, lineHeight = 10.sp))
    }
}
