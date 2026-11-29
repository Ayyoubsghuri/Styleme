package app.styleme.closet

import android.content.Context
import android.os.Looper
import androidx.test.core.app.ApplicationProvider
import app.styleme.closet.data.Store
import app.styleme.closet.shop.Catalog
import app.styleme.closet.shop.Kind
import app.styleme.closet.shop.NetImages
import app.styleme.closet.shop.Piece
import app.styleme.closet.shop.ShopState
import app.styleme.closet.shop.Studio
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Phone → StyleMe Studio round trip. Runs only when STYLEME_STUDIO points at a running studio
 * (e.g. `python desktop/studio.py --engine mock --no-window` and STYLEME_STUDIO=127.0.0.1:8765).
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34])
class StudioTest {
    private fun <T> pump(block: suspend () -> T): T {
        val job = CoroutineScope(Dispatchers.Default).async { block() }
        while (!job.isCompleted) { shadowOf(Looper.getMainLooper()).idle(); Thread.sleep(10) }
        return runBlocking { job.await() }
    }

    @Test
    fun dressesThroughTheStudio() {
        val addr = System.getenv("STYLEME_STUDIO").orEmpty()
        assumeTrue("set STYLEME_STUDIO to run", addr.isNotBlank())
        val ctx = ApplicationProvider.getApplicationContext<Context>()
        Store.init(ctx); Catalog.init(ctx); NetImages.init(ctx); Studio.init(ctx); ShopState.init(ctx)
        Store.eraseAll(); pump { Store.loadDemo() }
        Studio.address = addr
        assertTrue(pump { Studio.health() }.ok)
        val top = Store.items.first { it.isTop && it.category == "T-Shirts" }
        val bottom = Store.items.first { !it.isTop }
        val out = pump { Studio.dress(Studio.personPhoto()!!, mapOf(Kind.Top to Piece.Closet(top), Kind.Bottom to Piece.Closet(bottom)), steps = 8) }
        assertTrue(out.width > 100 && out.height > 100)
    }
}
