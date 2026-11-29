package app.styleme.closet.shop

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.LruCache
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest

/** Product photos: downloaded once, kept on disk, decoded at screen size. */
object NetImages {
    private lateinit var dir: File
    private val memory = object : LruCache<String, Bitmap>(40 * 1024 * 1024) {
        override fun sizeOf(key: String, value: Bitmap) = value.byteCount
    }
    private val locks = HashMap<String, Mutex>()

    fun init(context: Context) { dir = File(context.cacheDir, "img").apply { mkdirs() } }

    fun cached(url: String, maxSide: Int = 720): Bitmap? = memory.get("$url@$maxSide")

    /** The original bytes on disk (downloading them if needed). */
    suspend fun file(url: String): File? = withContext(Dispatchers.IO) {
        val f = File(dir, sha(url))
        val lock = synchronized(locks) { locks.getOrPut(url) { Mutex() } }
        lock.withLock {
            if (f.exists() && f.length() > 0) return@withLock f
            runCatching {
                val c = URL(url).openConnection() as HttpURLConnection
                c.connectTimeout = 15000; c.readTimeout = 30000
                c.setRequestProperty("User-Agent", "StyleMe/2.0 (Android)")
                if (c.responseCode !in 200..299) return@runCatching null
                val tmp = File(dir, f.name + ".part")
                c.inputStream.use { i -> tmp.outputStream().use { o -> i.copyTo(o) } }
                tmp.renameTo(f); f
            }.getOrNull()
        }
    }

    suspend fun load(url: String, maxSide: Int = 720): Bitmap? {
        val key = "$url@$maxSide"
        memory.get(key)?.let { return it }
        val f = file(url) ?: return null
        return withContext(Dispatchers.Default) {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(f.path, bounds)
            var sample = 1
            while (maxOf(bounds.outWidth, bounds.outHeight) / (sample * 2) >= maxSide) sample *= 2
            BitmapFactory.decodeFile(f.path, BitmapFactory.Options().apply { inSampleSize = sample })
        }?.also { memory.put(key, it) }
    }

    private fun sha(s: String) = MessageDigest.getInstance("SHA-1").digest(s.toByteArray()).joinToString("") { "%02x".format(it) }
}
