package app.styleme.closet.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.styleme.closet.shop.Catalog
import app.styleme.closet.shop.CatalogException
import app.styleme.closet.shop.Product
import app.styleme.closet.shop.STORES
import app.styleme.closet.shop.ShopState

object ShopUiState {
    var category by mutableStateOf(0)
    var storeIdx by mutableStateOf<Int?>(null)
    var query by mutableStateOf("")
    var submitted by mutableStateOf("")
}

private val CATS = listOf("All" to "new arrivals", "Tops" to "t-shirts and shirts", "Bottoms" to "jeans and trousers", "Shoes" to "sneakers and shoes", "Outerwear" to "jackets and coats")

/** Store home: search, Men/Women, categories, shop by store, product grid. Step 1 of the flow. */
@Composable
fun ShopScreen() {
    val s = ShopUiState
    var gender by remember { mutableStateOf(Catalog.gender) }
    var products by remember { mutableStateOf<List<Product>>(emptyList()) }
    var error by remember { mutableStateOf<String?>(null) }
    var loading by remember { mutableStateOf(false) }
    var keyVersion by remember { mutableStateOf(0) }
    val store = s.storeIdx?.let { STORES[it] }
    val query = s.submitted.ifBlank { (store?.let { "" } ?: "") + CATS[s.category].second }

    LaunchedEffect(query, gender, store, keyVersion) {
        if (!Catalog.hasKey) { products = emptyList(); error = null; return@LaunchedEffect }
        loading = true; error = null
        // No store picked: show the famous stores only (searches still cover every brand).
        val brands = store?.let { listOf(it.id) } ?: if (s.submitted.isBlank()) STORES.map { it.id } else emptyList()
        products = try { Catalog.search(query, gender, brands, limit = 30) } catch (e: CatalogException) { error = e.message; emptyList() }
        loading = false
    }

    LazyVerticalGrid(
        GridCells.Fixed(2), Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 120.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp), verticalArrangement = Arrangement.spacedBy(20.dp),
    ) {
        item(span = { GridItemSpan(2) }) {
            Column(Modifier.statusBarsPadding()) {
                Row(Modifier.fillMaxWidth().height(64.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text("StyleMe", style = Type.logo, modifier = Modifier.padding(top = 6.dp))
                    Spacer(Modifier.weight(1f))
                    Box {
                        IconTap(Ic.Bag, { Nav.go(Screen.LookBuilder) })
                        Badge(ShopState.look.size, Modifier.align(Alignment.TopEnd).offset((-4).dp, 4.dp))
                    }
                    IconTap(Ic.Menu, { Nav.go(Screen.Profile) })
                }
                // search
                Row(
                    Modifier.fillMaxWidth().clip(CircleShape).background(Ink.Tile).padding(horizontal = 16.dp, vertical = 13.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(Ic.Search, size = 18.dp, tint = Ink.Muted)
                    Spacer(Modifier.width(10.dp))
                    Box(Modifier.weight(1f)) {
                        if (s.query.isEmpty()) Text("Search products, brands or styles…", style = Type.body.copy(color = Ink.Faint))
                        BasicTextField(
                            s.query, { s.query = it }, textStyle = Type.body, singleLine = true, modifier = Modifier.fillMaxWidth(),
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search), keyboardActions = KeyboardActions(onSearch = { s.submitted = s.query.trim() }),
                        )
                    }
                    if (s.submitted.isNotEmpty()) Box(Modifier.clickable { s.query = ""; s.submitted = "" }) { Icon(Ic.Close, size = 18.dp, tint = Ink.Muted) }
                }
                Spacer(Modifier.height(14.dp))
                // Men / Women
                Row(Modifier.clip(CircleShape).background(Ink.Tile).padding(4.dp)) {
                    listOf("male" to "Men", "female" to "Women").forEach { (g, label) ->
                        Box(
                            Modifier.clip(CircleShape).background(if (gender == g) Ink.Dark else Color.Transparent)
                                .clickable { gender = g; Catalog.gender = g }.padding(horizontal = 18.dp, vertical = 8.dp),
                        ) { Text(label, style = Type.label.copy(fontSize = 14.sp, color = if (gender == g) Color.White else Ink.Text)) }
                    }
                }
                Spacer(Modifier.height(6.dp))
                // categories
                Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(22.dp)) {
                    CATS.forEachIndexed { i, (label, _) ->
                        val on = i == s.category && s.submitted.isEmpty()
                        Column(Modifier.clickable(remember { MutableInteractionSource() }, null) { s.category = i; s.submitted = ""; s.query = "" }, horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(label, style = Type.title.copy(fontSize = 15.sp, color = if (on) Ink.Text else Ink.Muted), modifier = Modifier.padding(vertical = 10.dp))
                            Box(Modifier.width(28.dp).height(2.dp).background(if (on) Ink.Text else Color.Transparent))
                        }
                    }
                }
                Box(Modifier.fillMaxWidth().height(1.dp).background(Ink.Line))
                Spacer(Modifier.height(18.dp))
                Row(verticalAlignment = Alignment.Bottom) {
                    Text("Shop by store", style = Type.h2.copy(fontSize = 19.sp))
                    Spacer(Modifier.weight(1f))
                    if (store != null) Text("All stores", style = Type.small.copy(color = Ink.Text), modifier = Modifier.clickable { s.storeIdx = null })
                }
                Spacer(Modifier.height(12.dp))
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    STORES.forEachIndexed { i, b ->
                        val on = s.storeIdx == i
                        Box(
                            Modifier.size(width = 96.dp, height = 60.dp).clip(RoundedCornerShape(14.dp))
                                .background(if (on) Ink.Dark else Ink.Tile).clickable { s.storeIdx = if (on) null else i },
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                b.name.uppercase(), style = Type.label.copy(fontSize = if (b.name.length > 9) 11.sp else 14.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = 0.5.sp, color = if (on) Color.White else Ink.Text),
                                maxLines = 1,
                            )
                        }
                    }
                }
                Spacer(Modifier.height(22.dp))
                Row(verticalAlignment = Alignment.Bottom) {
                    Text(
                        when { s.submitted.isNotEmpty() -> "“${s.submitted}”"; store != null -> store.name; else -> "Popular in your style" },
                        style = Type.h2.copy(fontSize = 19.sp),
                    )
                    Spacer(Modifier.weight(1f))
                    if (products.isNotEmpty()) Text("${products.size} items", style = Type.small)
                }
                Spacer(Modifier.height(2.dp))
                Text("Pick a piece — StyleMe finds what goes with it, then dresses you in the look.", style = Type.small)
            }
        }
        when {
            !Catalog.hasKey -> item(span = { GridItemSpan(2) }) { KeySetup { keyVersion++ } }
            error != null -> item(span = { GridItemSpan(2) }) { Text(error!!, style = Type.body.copy(color = Ink.Muted), modifier = Modifier.padding(vertical = 24.dp)) }
            loading && products.isEmpty() -> items(6) { Box(Modifier.fillMaxWidth().height(250.dp).clip(Rounded).background(Ink.Tile)) }
            else -> items(products, key = { it.id }) { p -> ProductTile(p) { Nav.go(Screen.ProductDetail(p.id)) } }
        }
    }
}

/** First-run card: paste a Channel3 key to load real store products. */
@Composable
fun KeySetup(onSaved: () -> Unit) {
    var key by remember { mutableStateOf("") }
    Column(Modifier.fillMaxWidth().clip(RoundedLg).border(1.dp, Ink.Line, RoundedLg).padding(20.dp)) {
        Text("Connect the stores", style = Type.h2)
        Spacer(Modifier.height(6.dp))
        Text(
            "StyleMe shows real products from Zara, Nike, Ralph Lauren, H&M and more through Channel3. Create a free developer account at channel3.ai (1,000 searches a month) and paste your API key. It stays on this phone.",
            style = Type.small,
        )
        Spacer(Modifier.height(14.dp))
        Field(key, { key = it }, "Channel3 API key")
        Spacer(Modifier.height(12.dp))
        PillButton("Connect", { Catalog.apiKey = key; onSaved() }, Modifier.fillMaxWidth(), enabled = key.isNotBlank())
    }
}

