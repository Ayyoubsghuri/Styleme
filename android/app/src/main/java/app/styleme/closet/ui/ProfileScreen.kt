package app.styleme.closet.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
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

/** Menu: your try-on body, stats, shooting tips, demo closet, erase. */
@Composable
fun ProfileScreen() {
    val scope = rememberCoroutineScope()
    var erase by remember { mutableStateOf(false) }
    val base = Store.baseItem()
    Column(Modifier.fillMaxSize()) {
        DetailBar("Menu", { Nav.back() })
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 20.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                val bmp = rememberBitmap(base?.id) { base?.let { Store.bitmap(it.id, "jpg") } }
                Box(Modifier.size(84.dp, 112.dp).clip(RoundedCornerShape(16.dp)).background(TileBrush)) { Bmp(bmp, Modifier.fillMaxSize(), ContentScale.Crop) }
                Spacer(Modifier.width(16.dp))
                Column {
                    Text("Your try-on body", style = Type.title)
                    Spacer(Modifier.height(4.dp))
                    Text("Store pieces are placed on this photo. Change it from any top's page.", style = Type.small)
                }
            }
            Spacer(Modifier.height(22.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Stat("${Store.tops().size}", "Tops", Modifier.weight(1f))
                Stat("${Store.bottoms().size}", "Bottoms", Modifier.weight(1f))
                Stat("${Store.tops().size * Store.bottoms().size}", "Looks", Modifier.weight(1f))
            }
            Spacer(Modifier.height(26.dp))
            Connections()
            Spacer(Modifier.height(26.dp))
            Text("Shoot like a studio", style = Type.h2)
            Spacer(Modifier.height(10.dp))
            listOf(
                "Head to shoes in the frame, every time.",
                "Same spot, same distance, same camera height — prop the phone and use the timer.",
                "Plain wall, even light. Arms slightly away from your body.",
                "One photo per top and one per bottom. StyleMe mixes the rest.",
            ).forEachIndexed { i, t ->
                Row(Modifier.padding(vertical = 6.dp)) {
                    Text("0${i + 1}", style = Type.label.copy(color = Ink.Faint), modifier = Modifier.width(32.dp))
                    Text(t, style = Type.body)
                }
            }
            Spacer(Modifier.height(24.dp))
            MenuRow("Load the demo closet", "Studio-mannequin photos to play with") { scope.launch { Store.loadDemo(); Toasts.show("Demo closet ready"); Nav.tab(Screen.Tab.Closet) } }
            MenuRow("Erase everything", "Deletes every photo and look on this phone", danger = true) { erase = true }
            Spacer(Modifier.height(24.dp))
            Text("Everything stays on your phone. No account, no upload.", style = Type.small, modifier = Modifier.padding(bottom = 24.dp))
        }
    }
    if (erase) {
        AlertDialog(
            onDismissRequest = { erase = false },
            confirmButton = { TextButton({ erase = false; Store.eraseAll(); Nav.tab(Screen.Tab.Shop); Toasts.show("Closet erased") }) { Text("Erase", style = Type.label.copy(color = Color(0xFFD92D20))) } },
            dismissButton = { TextButton({ erase = false }) { Text("Cancel", style = Type.label.copy(color = Ink.Muted)) } },
            title = { Text("Erase everything?", style = Type.h2) },
            text = { Text("This can't be undone.", style = Type.small) },
            containerColor = Color.White,
        )
    }
}

@Composable
private fun Stat(n: String, label: String, modifier: Modifier) {
    Column(modifier.clip(RoundedCornerShape(16.dp)).background(Ink.Tile).padding(14.dp)) {
        Text(n, style = Type.h1)
        Text(label, style = Type.small)
    }
}

@Composable
private fun MenuRow(title: String, sub: String, danger: Boolean = false, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().padding(vertical = 5.dp).clip(RoundedCornerShape(16.dp)).border(1.dp, Ink.Line, RoundedCornerShape(16.dp)).clickable(onClick = onClick).padding(16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, style = Type.label.copy(color = if (danger) Color(0xFFD92D20) else Ink.Text))
            Text(sub, style = Type.small)
        }
        Icon(Ic.Forward, size = 18.dp, tint = Ink.Faint)
    }
}

/** Store catalog key and the desktop try-on studio. */
@Composable
private fun Connections() {
    val scope = rememberCoroutineScope()
    var key by remember { mutableStateOf(app.styleme.closet.shop.Catalog.apiKey) }
    var studio by remember { mutableStateOf(app.styleme.closet.shop.Studio.address) }
    var studioState by remember { mutableStateOf<String?>(null) }
    Text("Stores & AI studio", style = Type.h2)
    Spacer(Modifier.height(12.dp))
    Eyebrow("Channel3 API key (store products)")
    Spacer(Modifier.height(8.dp))
    Row(verticalAlignment = Alignment.CenterVertically) {
        Field(key, { key = it }, "Paste your key from channel3.ai", Modifier.weight(1f))
        Spacer(Modifier.width(8.dp))
        PillButton("Save", { app.styleme.closet.shop.Catalog.apiKey = key; Toasts.show(if (key.isBlank()) "Store disconnected" else "Store connected") }, dark = true, height = 50.dp)
    }
    Spacer(Modifier.height(16.dp))
    Eyebrow("StyleMe Studio address (desktop try-on)")
    Spacer(Modifier.height(8.dp))
    Row(verticalAlignment = Alignment.CenterVertically) {
        Field(studio, { studio = it }, "e.g. 192.168.1.20:8765", Modifier.weight(1f))
        Spacer(Modifier.width(8.dp))
        PillButton("Test", {
            app.styleme.closet.shop.Studio.address = studio
            studio = app.styleme.closet.shop.Studio.address
            studioState = "Checking…"
            scope.launch {
                val h = app.styleme.closet.shop.Studio.health()
                studioState = if (h.ok) "Connected · ${h.model} on ${h.device}" else h.error
            }
        }, dark = true, height = 50.dp)
    }
    studioState?.let { Spacer(Modifier.height(6.dp)); Text(it, style = Type.small.copy(color = Ink.Text)) }
    Spacer(Modifier.height(4.dp))
    Text("Run StyleMe Studio on a PC with an NVIDIA GPU on the same Wi-Fi; it shows this address on screen.", style = Type.small)
}
