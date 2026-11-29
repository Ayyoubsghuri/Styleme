package app.styleme.closet.ui

import android.Manifest
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Matrix
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.ImageProxy
import androidx.camera.view.LifecycleCameraController
import androidx.camera.view.PreviewView
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import app.styleme.closet.data.BOTTOM_CATS
import app.styleme.closet.data.Store
import app.styleme.closet.data.TOP_CATS
import app.styleme.closet.imaging.Imaging
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/* ======================= 1. guided camera ======================= */

/**
 * Shoot the same way every time: body outline, a ghost of your last photo to line
 * up with, and a self-timer so you can prop the phone and step back.
 */
@Composable
fun CaptureScreen(type: String) {
    val ctx = LocalContext.current
    val owner = LocalLifecycleOwner.current
    var granted by remember { mutableStateOf(ContextCompat.checkSelfPermission(ctx, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED) }
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted = it }
    LaunchedEffect(Unit) { if (!granted) ask.launch(Manifest.permission.CAMERA) }

    var front by remember { mutableStateOf(false) }
    var timer by remember { mutableIntStateOf(10) }
    var countdown by remember { mutableIntStateOf(0) }
    var busy by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val controller = remember { LifecycleCameraController(ctx).apply { setEnabledUseCases(LifecycleCameraController.IMAGE_CAPTURE) } }
    LaunchedEffect(front) { controller.cameraSelector = if (front) CameraSelector.DEFAULT_FRONT_CAMERA else CameraSelector.DEFAULT_BACK_CAMERA }
    val ghost = rememberBitmap("ghost") { Store.items.firstOrNull { !it.demo }?.let { Store.bitmap(it.id, "jpg") } }
    val pick = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        uri ?: return@rememberLauncherForActivityResult
        decodeUri(ctx, uri)?.let { Nav.replaceTop(Screen.Waist(type, Imaging.normalise(it, contain = true))) }
    }

    fun shoot() {
        if (busy) return
        busy = true
        scope.launch {
            for (i in timer downTo 1) { countdown = i; delay(1000) }
            countdown = 0
            controller.takePicture(ContextCompat.getMainExecutor(ctx), object : ImageCapture.OnImageCapturedCallback() {
                override fun onCaptureSuccess(image: ImageProxy) {
                    val bmp = image.toBitmap().let { b ->
                        val r = image.imageInfo.rotationDegrees
                        if (r != 0) Bitmap.createBitmap(b, 0, 0, b.width, b.height, Matrix().apply { postRotate(r.toFloat()) }, true) else b
                    }
                    image.close()
                    busy = false
                    Nav.replaceTop(Screen.Waist(type, Imaging.normalise(bmp, mirror = front, contain = false)))
                }
                override fun onError(e: ImageCaptureException) { busy = false; Toasts.show("Couldn't take the photo") }
            })
        }
    }

    Box(Modifier.fillMaxSize().background(Color.Black)) {
        if (granted) {
            AndroidView(
                factory = { PreviewView(it).apply { scaleType = PreviewView.ScaleType.FILL_CENTER; this.controller = controller; controller.bindToLifecycle(owner) } },
                modifier = Modifier.fillMaxWidth().aspectRatio(0.75f).align(Alignment.Center),
            )
            ghost?.let { Bmp(it, Modifier.fillMaxWidth().aspectRatio(0.75f).align(Alignment.Center).alpha(0.28f), ContentScale.Crop) }
            BodyGuide(Modifier.fillMaxWidth().aspectRatio(0.75f).align(Alignment.Center))
        } else {
            Column(Modifier.align(Alignment.Center).padding(32.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Text("Camera access is off", style = Type.h2.copy(color = Color.White))
                Spacer(Modifier.height(8.dp))
                Text("You can still upload a photo from your gallery.", style = Type.small.copy(color = Color(0xFFBBBBBB)))
            }
        }
        if (countdown > 0) Text(countdown.toString(), style = Type.display.copy(color = Color.White, fontSize = 120.sp), modifier = Modifier.align(Alignment.Center))

        Row(Modifier.statusBarsPadding().padding(12.dp).fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            RoundIconButton(Ic.Close, { Nav.back() }, dark = true, size = 42.dp)
            Spacer(Modifier.weight(1f))
            Text(if (type == "top") "Shoot a top" else "Shoot a bottom", style = Type.title.copy(color = Color.White))
            Spacer(Modifier.weight(1f))
            RoundIconButton(Ic.Flip, { front = !front }, dark = true, size = 42.dp)
        }
        Column(Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(bottom = 18.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Text("Same spot, same pose, head to shoes", style = Type.small.copy(color = Color(0xFFDDDDDD)))
            Spacer(Modifier.height(16.dp))
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(34.dp)) {
                RoundIconButton(Ic.Image, { pick.launch(androidx.activity.result.PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }, dark = true, size = 50.dp)
                Box(
                    Modifier.size(78.dp).clip(CircleShape).border(4.dp, Color.White, CircleShape).padding(7.dp).clip(CircleShape).background(if (busy) Color(0xFF888888) else Color.White)
                        .clickable(enabled = granted) { shoot() },
                )
                Box(
                    Modifier.size(50.dp).clip(CircleShape).background(Ink.DarkRaised).clickable { timer = when (timer) { 10 -> 3; 3 -> 0; else -> 10 } },
                    contentAlignment = Alignment.Center,
                ) { Text(if (timer == 0) "Off" else "${timer}s", style = Type.small.copy(color = Color.White)) }
            }
        }
    }
}

@Composable
private fun BodyGuide(modifier: Modifier) {
    Canvas(modifier) {
        val w = size.width; val h = size.height
        val st = Stroke(width = 2.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(14f, 12f)))
        val c = Color.White.copy(alpha = 0.55f)
        drawOval(c, Offset(w * 0.44f, h * 0.06f), Size(w * 0.12f, h * 0.11f), style = st)
        drawRoundRect(c, Offset(w * 0.33f, h * 0.19f), Size(w * 0.34f, h * 0.29f), androidx.compose.ui.geometry.CornerRadius(40f), style = st)
        drawRoundRect(c, Offset(w * 0.36f, h * 0.48f), Size(w * 0.28f, h * 0.44f), androidx.compose.ui.geometry.CornerRadius(30f), style = st)
        drawLine(Color.White.copy(alpha = 0.35f), Offset(w * 0.2f, h * 0.47f), Offset(w * 0.8f, h * 0.47f), 1.dp.toPx())
    }
}

/* ======================= 2. waist line ======================= */

@Composable
fun WaistScreen(s: Screen.Waist) {
    var waist by remember { mutableFloatStateOf(Store.items.firstOrNull { !it.demo }?.waist ?: 0.47f) }
    Column(Modifier.fillMaxSize()) {
        DetailBar("Mark your waist", { Nav.back() })
        Text(
            "Drag the line to where the ${if (s.type == "top") "top ends" else "waistband sits"}. Keep it in the same spot on every photo.",
            style = Type.small, modifier = Modifier.padding(horizontal = 24.dp),
        )
        Spacer(Modifier.height(14.dp))
        var h by remember { mutableFloatStateOf(1f) }
        Box(
            Modifier
                .padding(horizontal = 20.dp)
                .weight(1f)
                .aspectRatio(0.75f, matchHeightConstraintsFirst = true)
                .align(Alignment.CenterHorizontally)
                .clip(RoundedLg)
                .background(Ink.Tile)
                .pointerInput(Unit) {
                    h = size.height.toFloat()
                    detectVerticalDragGestures { change, _ -> waist = (change.position.y / size.height).coerceIn(0.2f, 0.8f) }
                },
        ) {
            Bmp(s.photo, Modifier.fillMaxSize(), ContentScale.Crop)
            Canvas(Modifier.fillMaxSize()) {
                val y = size.height * waist
                drawRect(Color.Black.copy(alpha = 0.18f), Offset(0f, if (s.type == "top") y else 0f), Size(size.width, if (s.type == "top") size.height - y else y))
                drawLine(Color.White, Offset(0f, y), Offset(size.width, y), 3.dp.toPx())
                drawCircle(Color.White, 13.dp.toPx(), Offset(size.width - 34.dp.toPx(), y))
                drawCircle(Ink.Dark, 5.dp.toPx(), Offset(size.width - 34.dp.toPx(), y))
            }
        }
        PillButton(
            "Next", { Nav.replaceTop(Screen.Details(s.type, s.photo, waist)) },
            Modifier.fillMaxWidth().navigationBarsPadding().padding(20.dp), trailing = Ic.ArrowRight,
        )
    }
}

/* ======================= 3. details ======================= */

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DetailsScreen(s: Screen.Details) {
    val scope = rememberCoroutineScope()
    val prep: Deferred<Store.Prepared> = remember { val d = CompletableDeferred<Store.Prepared>(); scope.launch { d.complete(Store.prepare(s.photo, s.type, s.waist)) }; d }
    var cut by remember { mutableStateOf<Bitmap?>(null) }
    var color by remember { mutableIntStateOf(android.graphics.Color.GRAY) }
    LaunchedEffect(Unit) { val p = prep.await(); cut = p.cut; p.cut?.let { color = Imaging.averageColor(it) } }

    val cats = if (s.type == "top") TOP_CATS else BOTTOM_CATS
    var category by remember { mutableStateOf(cats.first()) }
    var name by remember { mutableStateOf("") }
    var brand by remember { mutableStateOf("") }
    var saving by remember { mutableStateOf(false) }
    val cname = Imaging.colorName(color)

    Column(Modifier.fillMaxSize()) {
        DetailBar(if (s.type == "top") "New top" else "New bottom", { Nav.back() })
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 20.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(132.dp).clip(Rounded).background(TileBrush), contentAlignment = Alignment.Center) {
                    if (cut != null) Bmp(cut, Modifier.fillMaxSize().padding(8.dp))
                    else Text("Cutting out…", style = Type.small)
                }
                Spacer(Modifier.width(18.dp))
                Column {
                    Eyebrow("Detected colour")
                    Spacer(Modifier.height(8.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.size(26.dp).clip(RoundedCornerShape(7.dp)).background(Color(color)))
                        Spacer(Modifier.width(10.dp))
                        Text(if (cut == null) "…" else cname, style = Type.h2)
                    }
                }
            }
            Spacer(Modifier.height(24.dp))
            Eyebrow("Name"); Spacer(Modifier.height(8.dp))
            Field(name, { name = it }, "e.g. $cname ${category.removeSuffix("s")}")
            Spacer(Modifier.height(18.dp))
            Eyebrow("Store (optional)"); Spacer(Modifier.height(8.dp))
            Field(brand, { brand = it }, "e.g. Uniqlo")
            Spacer(Modifier.height(18.dp))
            Eyebrow("Category"); Spacer(Modifier.height(10.dp))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                cats.forEach { c -> Chip(c, c == category) { category = c } }
            }
            Spacer(Modifier.height(24.dp))
        }
        PillButton(
            if (saving) "Cutting out your photo…" else "Save to closet",
            {
                saving = true
                scope.launch {
                    val item = Store.addItem(s.photo, s.type, s.waist, name.trim(), category, brand.trim(), prepared = prep.await())
                    Toasts.show("Added to your closet")
                    Nav.replaceTop(Screen.ItemDetail(item.id))
                }
            },
            Modifier.fillMaxWidth().navigationBarsPadding().padding(20.dp), icon = if (saving) null else Ic.Check, enabled = !saving,
        )
    }
}

fun decodeUri(ctx: android.content.Context, uri: android.net.Uri): Bitmap? = runCatching {
    val src = android.graphics.ImageDecoder.createSource(ctx.contentResolver, uri)
    android.graphics.ImageDecoder.decodeBitmap(src) { d, info, _ ->
        d.allocator = android.graphics.ImageDecoder.ALLOCATOR_SOFTWARE
        val m = maxOf(info.size.width, info.size.height)
        if (m > 2048) { val k = 2048f / m; d.setTargetSize((info.size.width * k).toInt(), (info.size.height * k).toInt()) }
    }
}.getOrNull()
