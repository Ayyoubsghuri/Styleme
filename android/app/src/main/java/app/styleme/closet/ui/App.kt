package app.styleme.closet.ui

import android.graphics.Bitmap
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

/** Where the app is. A tiny back stack; bitmaps for in-progress captures ride along in memory. */
sealed interface Screen {
    enum class Tab { Shop, Closet, Stylist, Saved }
    data class Home(val tab: Tab) : Screen
    data class ItemDetail(val id: String) : Screen
    /** "Your Look": either a saved look, an occasion from the stylist, or a starting top/bottom. */
    data class YourLook(val lookId: String? = null, val occasion: String? = null, val topId: String? = null, val bottomId: String? = null, val prompt: String? = null) : Screen
    data class Capture(val type: String) : Screen
    class Waist(val type: String, val photo: Bitmap) : Screen
    class Details(val type: String, val photo: Bitmap, val waist: Float) : Screen
    class TryOn(val product: Bitmap) : Screen
    data object Profile : Screen
    // store-first flow
    data class ProductDetail(val id: String) : Screen
    data object LookBuilder : Screen
    data class SlotPicker(val kind: String, val anchorKey: String?) : Screen
    data class AiDress(val outfitId: String?) : Screen
    data class OutfitView(val id: String) : Screen
}

object Nav {
    val stack = mutableStateListOf<Screen>(Screen.Home(Screen.Tab.Shop))
    val current get() = stack.last()
    fun go(s: Screen) { stack.add(s) }
    fun back(): Boolean = if (stack.size > 1) { stack.removeAt(stack.lastIndex); true } else false
    fun tab(t: Screen.Tab) { stack.clear(); stack.add(Screen.Home(t)) }
    /** Replace everything above home with [s]. */
    fun replaceTop(s: Screen) { while (stack.size > 1) stack.removeAt(stack.lastIndex); stack.add(s) }
    fun home() { while (stack.size > 1) stack.removeAt(stack.lastIndex) }
}

@Composable
fun App(openAdd: () -> Unit) {
    val screen = Nav.current
    BackHandler(enabled = Nav.stack.size > 1) { Nav.back() }
    Box(Modifier.fillMaxSize().background(Ink.Bg)) {
        AnimatedContent(screen, transitionSpec = { fadeIn() togetherWith fadeOut() }, label = "screen") { s ->
            when (s) {
                is Screen.Home -> when (s.tab) {
                    Screen.Tab.Shop -> ShopScreen()
                    Screen.Tab.Closet -> ExploreScreen()
                    Screen.Tab.Stylist -> StylistScreen()
                    Screen.Tab.Saved -> SavedScreen()
                }
                is Screen.ItemDetail -> ItemScreen(s.id)
                is Screen.YourLook -> YourLookScreen(s)
                is Screen.Capture -> CaptureScreen(s.type)
                is Screen.Waist -> WaistScreen(s)
                is Screen.Details -> DetailsScreen(s)
                is Screen.TryOn -> TryOnScreen(s.product)
                Screen.Profile -> ProfileScreen()
                is Screen.ProductDetail -> ProductScreen(s.id)
                Screen.LookBuilder -> LookBuilderScreen()
                is Screen.SlotPicker -> SlotPickerScreen(s.kind, s.anchorKey)
                is Screen.AiDress -> AiDressScreen(s.outfitId)
                is Screen.OutfitView -> OutfitViewScreen(s.id)
            }
        }
        if (screen is Screen.Home) BottomBar(screen.tab, openAdd, Modifier.align(Alignment.BottomCenter))
        ToastHost()
    }
}

/** Floating dark pill with the three tabs, plus a separate round camera button. */
@Composable
fun BottomBar(tab: Screen.Tab, onCamera: () -> Unit, modifier: Modifier = Modifier) {
    Row(
        modifier.fillMaxWidth().navigationBarsPadding().padding(start = 16.dp, end = 16.dp, bottom = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Row(
            Modifier
                .weight(1f)
                .height(62.dp)
                .shadow(18.dp, CircleShape, ambientColor = Color(0x55000000), spotColor = Color(0x55000000))
                .clip(CircleShape)
                .background(Ink.Dark)
                .padding(6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            listOf(Screen.Tab.Shop to Ic.Bag, Screen.Tab.Closet to Ic.Hanger, Screen.Tab.Stylist to Ic.Sparkles, Screen.Tab.Saved to Ic.Heart).forEach { (t, ic) ->
                val on = t == tab
                Box(
                    Modifier
                        .weight(1f)
                        .fillMaxSize()
                        .clip(CircleShape)
                        .background(if (on) Ink.DarkRaised else Color.Transparent)
                        .clickable(remember { MutableInteractionSource() }, null) { Nav.tab(t) },
                    contentAlignment = Alignment.Center,
                ) { Icon(if (on && ic == Ic.Heart) Ic.HeartFilled else ic, size = 24.dp, tint = Color.White, stroke = if (on) 2f else 1.6f) }
            }
        }
        Box(
            Modifier
                .size(62.dp)
                .shadow(18.dp, CircleShape, ambientColor = Color(0x55000000), spotColor = Color(0x55000000))
                .clip(CircleShape)
                .background(Ink.Dark)
                .clickable(onClick = onCamera),
            contentAlignment = Alignment.Center,
        ) { Icon(Ic.Camera, size = 25.dp, tint = Color.White) }
    }
}
