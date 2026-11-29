package app.styleme.closet

import android.content.Context
import android.os.Looper
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.test.core.app.ApplicationProvider
import app.styleme.closet.data.Store
import app.styleme.closet.shop.Catalog
import app.styleme.closet.shop.Kind
import app.styleme.closet.shop.Matcher
import app.styleme.closet.shop.NetImages
import app.styleme.closet.shop.Piece
import app.styleme.closet.shop.ShopState
import app.styleme.closet.shop.Studio
import app.styleme.closet.ui.App
import app.styleme.closet.ui.Nav
import app.styleme.closet.ui.Screen
import app.styleme.closet.ui.StyleMeTheme
import com.github.takahirom.roborazzi.captureRoboImage
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.runBlocking
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Renders every main screen to app/build/shots (one PNG per screen) with Robolectric +
 * Roborazzi: real Compose rendering on the JVM, no emulator needed.
 * Run: ./gradlew testDebugUnitTest
 *
 * Store screens use live Channel3 data when CHANNEL3_API_KEY is set (or "proxy-injected"
 * behind a proxy that adds the key); otherwise they show the connect-your-store card.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w411dp-h891dp-xxhdpi")
class ScreensTest {
    @get:Rule val compose = createComposeRule()

    private fun settle(rounds: Int = 6) = repeat(rounds) { Thread.sleep(500); compose.mainClock.advanceTimeBy(500); compose.waitForIdle() }
    private fun shot(name: String, rounds: Int = 6) { settle(rounds); compose.onRoot().captureRoboImage("build/shots/$name.png") }

    /** Run suspend work off the main thread while pumping it (Store hops to Main, which is this thread). */
    private fun <T> pump(block: suspend () -> T): T {
        val job = CoroutineScope(Dispatchers.Default).async { block() }
        while (!job.isCompleted) { shadowOf(Looper.getMainLooper()).idle(); Thread.sleep(10) }
        return runBlocking { job.await() }
    }

    @Test
    fun screens() {
        val ctx = ApplicationProvider.getApplicationContext<Context>()
        Store.init(ctx); Catalog.init(ctx); NetImages.init(ctx); Studio.init(ctx); ShopState.init(ctx)
        Store.eraseAll()
        pump { Store.loadDemo() }
        val key = System.getenv("CHANNEL3_API_KEY").orEmpty()
        Catalog.apiKey = key
        Catalog.gender = "male"
        ShopState.clearLook()

        // Warm the store data the screens will ask for, so the renders aren't spinners.
        var top: Piece.Shop? = null
        if (Catalog.hasKey) {
            val home = pump { Catalog.search("new arrivals", "male", app.styleme.closet.shop.STORES.map { it.id }, limit = 30) }
            pump { home.take(8).forEach { p -> p.image?.let { NetImages.load(it) } } }
            val tee = pump { Catalog.search("oversized t-shirt", "male", limit = 10) }.first { it.kind == Kind.Top && it.colors.isNotEmpty() }
            pump { Catalog.product(tee.id) }
            top = Piece.Shop(pump { Catalog.product(tee.id) } ?: tee)
            pump { tee.images.take(1).forEach { NetImages.load(it, 1080) } }
            for (k in Matcher.partnersFor(Kind.Top)) {
                val ms = pump { Matcher.storeMatches(top!!, k) }
                pump { ms.take(4).forEach { m -> (m.piece as? Piece.Shop)?.p?.image?.let { NetImages.load(it) } } }
            }
        }

        Nav.tab(Screen.Tab.Shop)
        compose.setContent { StyleMeTheme { App(openAdd = {}) } }
        shot("01-shop", 10)
        if (top != null) {
            compose.runOnUiThread { Nav.go(Screen.ProductDetail(top.p.id)) }; shot("02-product", 10)
            val bottom = pump { Matcher.storeMatches(top, Kind.Bottom) }.first().piece
            val shoes = pump { Matcher.storeMatches(top, Kind.Shoes) }.first().piece
            compose.runOnUiThread { ShopState.put(top); ShopState.put(bottom); ShopState.put(shoes); Nav.replaceTop(Screen.LookBuilder) }
            shot("03-your-look", 10)
            compose.runOnUiThread { Nav.replaceTop(Screen.AiDress(null)) }; shot("04-dress-me")
        }
        compose.runOnUiThread { Nav.tab(Screen.Tab.Closet) }; shot("05-closet")
        compose.runOnUiThread { Nav.tab(Screen.Tab.Stylist) }; shot("06-stylist")
        compose.runOnUiThread { Nav.tab(Screen.Tab.Saved) }; shot("07-saved")
        compose.runOnUiThread { Nav.go(Screen.YourLook(lookId = Store.looks.first().id)) }; shot("08-closet-look")
        compose.runOnUiThread { Nav.replaceTop(Screen.TryOn(Store.demoProduct())) }; shot("09-try-on")
        compose.runOnUiThread { Nav.replaceTop(Screen.Profile) }; shot("10-menu")
    }
}
