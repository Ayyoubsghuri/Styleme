package app.styleme.closet

import android.content.Context
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.test.core.app.ApplicationProvider
import app.styleme.closet.data.Store
import app.styleme.closet.ui.App
import app.styleme.closet.ui.Nav
import app.styleme.closet.ui.Screen
import app.styleme.closet.ui.StyleMeTheme
import com.github.takahirom.roborazzi.captureRoboImage
import android.os.Looper
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.runBlocking
import org.robolectric.Shadows.shadowOf
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Renders every main screen with the demo closet to app/build/shots (one PNG per screen)
 * (Robolectric + Roborazzi: real Compose rendering on the JVM, no emulator needed).
 * Run: ./gradlew testDebugUnitTest
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w411dp-h891dp-xxhdpi")
class ScreensTest {
    @get:Rule val compose = createComposeRule()

    private fun settle() = repeat(6) { Thread.sleep(500); compose.mainClock.advanceTimeBy(500); compose.waitForIdle() }
    private fun shot(name: String) { settle(); compose.onRoot().captureRoboImage("build/shots/$name.png") }

    @Test
    fun screens() {
        val ctx = ApplicationProvider.getApplicationContext<Context>()
        Store.init(ctx)
        Store.eraseAll()
        // Store hops to the main thread, which is this test thread: pump its looper while loading.
        val job = CoroutineScope(Dispatchers.Default).async { Store.loadDemo() }
        while (!job.isCompleted) { shadowOf(Looper.getMainLooper()).idle(); Thread.sleep(10) }
        runBlocking { job.await() }
        Nav.tab(Screen.Tab.Explore)
        compose.setContent { StyleMeTheme { App(openAdd = {}) } }
        shot("1-explore")
        compose.runOnUiThread { Nav.tab(Screen.Tab.Stylist) }; shot("2-stylist")
        compose.runOnUiThread { Nav.tab(Screen.Tab.Saved) }; shot("3-saved")
        compose.runOnUiThread { Nav.go(Screen.YourLook(lookId = Store.looks.first().id)) }; shot("4-your-look")
        compose.runOnUiThread { Nav.replaceTop(Screen.ItemDetail(Store.items.first { it.isTop }.id)) }; shot("5-item")
        compose.runOnUiThread { Nav.replaceTop(Screen.TryOn(Store.demoProduct())) }; shot("6-try-on")
        compose.runOnUiThread { Nav.replaceTop(Screen.Profile) }; shot("7-menu")
    }
}
