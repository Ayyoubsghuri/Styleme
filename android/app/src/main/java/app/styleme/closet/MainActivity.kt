package app.styleme.closet

import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import app.styleme.closet.data.Store
import app.styleme.closet.imaging.Imaging
import app.styleme.closet.ui.App
import app.styleme.closet.ui.Ic
import app.styleme.closet.ui.Icon
import app.styleme.closet.ui.Ink
import app.styleme.closet.ui.Nav
import app.styleme.closet.ui.Screen
import app.styleme.closet.ui.StyleMeTheme
import app.styleme.closet.ui.Type
import app.styleme.closet.ui.decodeUri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge(SystemBarStyle.light(android.graphics.Color.TRANSPARENT, android.graphics.Color.TRANSPARENT))
        super.onCreate(savedInstanceState)
        Store.init(this)
        app.styleme.closet.shop.Catalog.init(this)
        app.styleme.closet.shop.NetImages.init(this)
        app.styleme.closet.shop.Studio.init(this)
        app.styleme.closet.shop.ShopState.init(this) // after Store: looks can hold closet pieces
        handleShare(intent)
        setContent {
            StyleMeTheme {
                LaunchedEffect(Unit) { Store.seedIfNeeded() }
                var addOpen by remember { mutableStateOf(false) }
                App(openAdd = { addOpen = true })
                if (addOpen) AddSheet { addOpen = false }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleShare(intent)
    }

    /** "Share → StyleMe" from any store, Instagram or the gallery opens the try-on. */
    private fun handleShare(intent: Intent?) {
        if (intent?.action != Intent.ACTION_SEND) return
        val uri: Uri = (if (Build.VERSION.SDK_INT >= 33) intent.getParcelableExtra(Intent.EXTRA_STREAM, Uri::class.java)
        else @Suppress("DEPRECATION") intent.getParcelableExtra<Uri>(Intent.EXTRA_STREAM)) ?: return
        decodeUri(this, uri)?.let { Nav.go(Screen.TryOn(it)) }
        intent.action = null
    }
}

/** What the camera button offers. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AddSheet(close: () -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var uploadType by remember { mutableStateOf("top") }
    val upload = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        close()
        uri ?: return@rememberLauncherForActivityResult
        scope.launch {
            val bmp = withContext(Dispatchers.IO) { decodeUri(ctx, uri) } ?: return@launch
            Nav.go(Screen.Waist(uploadType, withContext(Dispatchers.Default) { Imaging.normalise(bmp, contain = true) }))
        }
    }
    val store = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        close()
        uri ?: return@rememberLauncherForActivityResult
        decodeUri(ctx, uri)?.let { Nav.go(Screen.TryOn(it)) }
    }
    val images = PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
    ModalBottomSheet(onDismissRequest = close, containerColor = Color.White) {
        Column(Modifier.padding(horizontal = 20.dp).padding(bottom = 20.dp).navigationBarsPadding()) {
            Text("Add to your closet", style = Type.h2)
            Spacer(Modifier.height(4.dp))
            Text("One photo of you per piece — StyleMe mixes the rest.", style = Type.small)
            Spacer(Modifier.height(16.dp))
            Option(Ic.Camera, "Shoot a top", "Guided camera with timer") { close(); Nav.go(Screen.Capture("top")) }
            Option(Ic.Camera, "Shoot a bottom", "Same spot, same pose") { close(); Nav.go(Screen.Capture("bottom")) }
            Option(Ic.Image, "Upload a top", "A full-body photo from your gallery") { uploadType = "top"; upload.launch(images) }
            Option(Ic.Image, "Upload a bottom", "A full-body photo from your gallery") { uploadType = "bottom"; upload.launch(images) }
            Spacer(Modifier.height(12.dp))
            Text("Found it online?", style = Type.title)
            Spacer(Modifier.height(8.dp))
            Option(Ic.Link, "Try on a store piece", "Pick a screenshot — or share one to StyleMe") { store.launch(images) }
            Option(Ic.Sparkles, "Try the demo piece", "A cropped leather jacket") { close(); Nav.go(Screen.TryOn(Store.demoProduct())) }
        }
    }
}

@Composable
private fun Option(ic: Ic, title: String, sub: String, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clip(androidx.compose.foundation.shape.RoundedCornerShape(16.dp)).clickable(onClick = onClick).padding(vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(46.dp).clip(CircleShape).background(Ink.Tile), contentAlignment = Alignment.Center) { Icon(ic, size = 22.dp) }
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(title, style = Type.label)
            Text(sub, style = Type.small)
        }
        Icon(Ic.Forward, size = 18.dp, tint = Ink.Faint)
    }
}
