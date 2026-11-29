package app.styleme.closet.shop

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import app.styleme.closet.data.Store
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.DataOutputStream
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

/**
 * Client for StyleMe Studio, the desktop app (desktop/ in the repo) that runs an
 * open-source try-on model (OpenTryOn: FASHN VTON 1.5, CatVTON or Leffa) on your
 * own GPU. The phone sends your photo and the garments over Wi-Fi.
 */
object Studio {
    private lateinit var app: Context
    private val prefs get() = app.getSharedPreferences("styleme", Context.MODE_PRIVATE)

    fun init(context: Context) { app = context.applicationContext }

    var address: String
        get() = prefs.getString("studio", "") ?: ""
        set(v) { prefs.edit().putString("studio", normalise(v)).apply() }

    private fun normalise(v: String): String {
        var s = v.trim().removeSuffix("/")
        if (s.isEmpty()) return s
        if (!s.startsWith("http://") && !s.startsWith("https://")) s = "http://$s"
        if (Regex("^https?://[^/:]+$").matches(s)) s += ":8765"
        return s
    }

    data class Health(val ok: Boolean, val model: String = "", val device: String = "", val error: String? = null)

    suspend fun health(): Health = withContext(Dispatchers.IO) {
        if (address.isBlank()) return@withContext Health(false, error = "No studio address set")
        runCatching {
            val c = (URL("$address/health").openConnection() as HttpURLConnection).apply { connectTimeout = 4000; readTimeout = 6000 }
            if (c.responseCode != 200) return@runCatching Health(false, error = "Studio answered ${c.responseCode}")
            val j = JSONObject(c.inputStream.bufferedReader().readText())
            Health(true, j.optString("model"), j.optString("device"))
        }.getOrElse { Health(false, error = "Can't reach $address — is StyleMe Studio running on the same Wi-Fi?") }
    }

    private class Part(val name: String, val filename: String, val type: String, val bytes: ByteArray)

    /** Garment image for a piece: a store product photo (flat lay) or your own photo of it (worn). */
    private suspend fun garment(p: Piece): Pair<ByteArray, String>? = when (p) {
        is Piece.Shop -> p.p.garmentImage?.let { NetImages.file(it)?.readBytes()?.let { b -> b to if (p.p.clean) "flat-lay" else "model" } }
        is Piece.Closet -> Store.file(p.item.id, "jpg").takeIf { it.exists() }?.readBytes()?.let { it to "model" }
    }

    /**
     * Dress [person] in [pieces] on the desktop: top layer first, then bottom, then
     * outerwear. Returns the final photo.
     */
    suspend fun dress(person: Bitmap, pieces: Map<Kind, Piece>, steps: Int = 30): Bitmap = withContext(Dispatchers.IO) {
        if (address.isBlank()) throw IllegalStateException("Set your StyleMe Studio address in Menu first.")
        val parts = ArrayList<Part>()
        parts += Part("person", "person.jpg", "image/jpeg", ByteArrayOutputStream().also { person.compress(Bitmap.CompressFormat.JPEG, 92, it) }.toByteArray())
        val fields = HashMap<String, String>()
        for ((slot, field) in listOf(Kind.Top to "top", Kind.Bottom to "bottom", Kind.Outer to "outer")) {
            val p = pieces[slot] ?: continue
            val (bytes, photoType) = garment(p) ?: continue
            parts += Part(field, "$field.img", "application/octet-stream", bytes)
            fields["${field}_photo_type"] = photoType
            fields["${field}_description"] = p.title
            if (p.kind == Kind.Dress) fields["top_category"] = "one-pieces"
        }
        if (parts.size == 1) throw IllegalStateException("Add a top, bottom or jacket to your look first.")
        fields["steps"] = steps.toString()

        val boundary = "----StyleMe${System.nanoTime()}"
        val c = (URL("$address/tryon").openConnection() as HttpURLConnection).apply {
            connectTimeout = 8000; readTimeout = 10 * 60 * 1000
            requestMethod = "POST"; doOutput = true
            setRequestProperty("Content-Type", "multipart/form-data; boundary=$boundary")
        }
        DataOutputStream(c.outputStream).use { out ->
            for ((k, v) in fields) {
                out.writeBytes("--$boundary\r\nContent-Disposition: form-data; name=\"$k\"\r\n\r\n"); out.write(v.toByteArray()); out.writeBytes("\r\n")
            }
            for (p in parts) {
                out.writeBytes("--$boundary\r\nContent-Disposition: form-data; name=\"${p.name}\"; filename=\"${p.filename}\"\r\nContent-Type: ${p.type}\r\n\r\n")
                out.write(p.bytes); out.writeBytes("\r\n")
            }
            out.writeBytes("--$boundary--\r\n")
        }
        if (c.responseCode != 200) {
            val msg = runCatching { JSONObject(c.errorStream.bufferedReader().readText()).optString("detail") }.getOrNull()
            throw IllegalStateException(msg?.ifBlank { null } ?: "Studio error ${c.responseCode}")
        }
        c.inputStream.use { BitmapFactory.decodeStream(it) } ?: throw IllegalStateException("Studio sent an unreadable image")
    }

    /** Your body photo for try-on: the try-on body from the closet. */
    fun personPhoto(): Bitmap? = Store.baseItem()?.let { Store.bitmap(it.id, "jpg") }

    @Suppress("unused")
    private fun File.bytes() = readBytes()
}
