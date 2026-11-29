package app.styleme.closet.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.LruCache
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import app.styleme.closet.imaging.Imaging
import app.styleme.closet.imaging.Segmenter
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.UUID

data class Item(
    val id: String,
    val type: String, // "top" | "bottom"
    val name: String,
    val category: String,
    val brand: String = "",
    val color: Int,
    val colorName: String,
    val waist: Float,
    val owned: Boolean = true,
    val price: String = "",
    val demo: Boolean = false,
    val createdAt: Long,
) {
    val isTop get() = type == "top"
    /** Bold label on cards: the store if known, else the category. */
    val label get() = brand.ifBlank { category }
}

data class Look(
    val id: String,
    val name: String,
    val topId: String,
    val bottomId: String,
    val occasion: String,
    val demo: Boolean = false,
    val createdAt: Long,
)

val TOP_CATS = listOf("T-Shirts", "Shirts", "Hoodies", "Sweaters", "Longsleeves", "Outerwear", "Tanks")
val BOTTOM_CATS = listOf("Jeans", "Pants", "Shorts", "Skirts", "Sweats", "Leggings")
val OCCASIONS = listOf("Casual", "Work", "Night Out", "Weekend", "Vacation", "School", "Gym", "Church")

fun newId(): String = UUID.randomUUID().toString().take(12)

/**
 * Everything lives on the device: a small JSON index plus one folder of images
 * (photo, person mask and product cut-out per item; a thumbnail per saved look).
 */
object Store {
    val items = mutableStateListOf<Item>()
    val looks = mutableStateListOf<Look>()
    var baseId by mutableStateOf<String?>(null) // item whose photo is the base body for try-on
        private set
    var revision by mutableStateOf(0)
        private set

    private lateinit var dir: File
    private lateinit var app: Context
    private val bitmaps = object : LruCache<String, Bitmap>(64 * 1024 * 1024) {
        override fun sizeOf(key: String, value: Bitmap) = value.byteCount
    }

    fun init(context: Context) {
        if (::dir.isInitialized) return
        app = context.applicationContext
        dir = File(app.filesDir, "closet").apply { mkdirs() }
        load()
    }

    val isEmpty get() = items.isEmpty()

    fun item(id: String?) = items.firstOrNull { it.id == id }
    fun tops() = items.filter { it.isTop && it.owned }
    fun bottoms() = items.filter { !it.isTop && it.owned }

    /* ---------- files ---------- */

    fun file(id: String, kind: String) = File(dir, "$id.$kind")
    private fun keyOf(id: String, kind: String) = "$id.$kind"

    /** kind: "jpg" photo, "mask.png" person mask, "cut.png" product cut-out, "look.jpg" look thumbnail. */
    fun bitmap(id: String, kind: String): Bitmap? {
        val k = keyOf(id, kind)
        bitmaps.get(k)?.let { return it }
        val f = file(id, kind)
        if (!f.exists()) return null
        val opts = BitmapFactory.Options().apply { inPreferredConfig = Bitmap.Config.ARGB_8888; inMutable = false }
        return BitmapFactory.decodeFile(f.path, opts)?.also { bitmaps.put(k, it) }
    }

    private fun write(id: String, kind: String, bmp: Bitmap) {
        val png = kind.endsWith("png")
        file(id, kind).outputStream().use { bmp.compress(if (png) Bitmap.CompressFormat.PNG else Bitmap.CompressFormat.JPEG, if (png) 100 else 90, it) }
        bitmaps.put(keyOf(id, kind), bmp)
    }

    /* ---------- persistence ---------- */

    private fun load() {
        val f = File(dir, "index.json")
        if (!f.exists()) return
        val j = JSONObject(f.readText())
        items.clear(); looks.clear()
        j.optJSONArray("items")?.let { a ->
            for (i in 0 until a.length()) a.getJSONObject(i).let { o ->
                items += Item(
                    o.getString("id"), o.getString("type"), o.getString("name"), o.getString("category"),
                    o.optString("brand"), o.getInt("color"), o.getString("colorName"), o.getDouble("waist").toFloat(),
                    o.optBoolean("owned", true), o.optString("price"), o.optBoolean("demo"), o.getLong("createdAt"),
                )
            }
        }
        j.optJSONArray("looks")?.let { a ->
            for (i in 0 until a.length()) a.getJSONObject(i).let { o ->
                looks += Look(o.getString("id"), o.getString("name"), o.getString("topId"), o.getString("bottomId"), o.getString("occasion"), o.optBoolean("demo"), o.getLong("createdAt"))
            }
        }
        baseId = j.optString("baseId").ifBlank { null }
    }

    private fun save() {
        val j = JSONObject()
        j.put("items", JSONArray(items.map {
            JSONObject().put("id", it.id).put("type", it.type).put("name", it.name).put("category", it.category).put("brand", it.brand)
                .put("color", it.color).put("colorName", it.colorName).put("waist", it.waist.toDouble()).put("owned", it.owned)
                .put("price", it.price).put("demo", it.demo).put("createdAt", it.createdAt)
        }))
        j.put("looks", JSONArray(looks.map {
            JSONObject().put("id", it.id).put("name", it.name).put("topId", it.topId).put("bottomId", it.bottomId)
                .put("occasion", it.occasion).put("demo", it.demo).put("createdAt", it.createdAt)
        }))
        j.put("baseId", baseId ?: "")
        File(dir, "index.json").writeText(j.toString())
        revision++
    }

    /* ---------- items ---------- */

    /**
     * Save a new closet item from a normalised photo: runs segmentation once to get
     * the person mask (clean mixing + auto-align) and the product cut-out.
     */
    suspend fun addItem(photo: Bitmap, type: String, waist: Float, name: String, category: String, brand: String, owned: Boolean = true, price: String = "", prepared: Prepared? = null): Item =
        withContext(Dispatchers.Default) {
            val p = prepared ?: prepare(photo, type, waist)
            val color = p.cut?.let { Imaging.averageColor(it) } ?: android.graphics.Color.GRAY
            val cname = Imaging.colorName(color)
            val item = Item(
                newId(), type, name.ifBlank { "$cname ${category.removeSuffix("s")}" }, category, brand, color, cname, waist,
                owned, price, false, System.currentTimeMillis(),
            )
            write(item.id, "jpg", photo)
            p.mask?.let { write(item.id, "mask.png", it) }
            p.cut?.let { write(item.id, "cut.png", it) }
            withContext(Dispatchers.Main) { items.add(0, item); save() }
            item
        }

    class Prepared(val mask: Bitmap?, val cut: Bitmap?)

    /** Segmentation + cut-out for a photo (slow on first run while the model loads). */
    suspend fun prepare(photo: Bitmap, type: String, waist: Float): Prepared = withContext(Dispatchers.Default) {
        val seg = Segmenter.segment(app, photo)
        val cut = Imaging.garmentCutout(photo, type == "top", waist, seg?.person, seg?.clothes)
        Prepared(seg?.person, cut)
    }

    fun updateItem(item: Item) {
        val i = items.indexOfFirst { it.id == item.id }
        if (i >= 0) { items[i] = item; save() }
    }

    fun deleteItem(id: String) {
        items.removeAll { it.id == id }
        looks.removeAll { it.topId == id || it.bottomId == id }
        listOf("jpg", "mask.png", "cut.png").forEach { file(id, it).delete(); bitmaps.remove(keyOf(id, it)) }
        if (baseId == id) baseId = null
        save()
    }

    fun setBase(id: String) { baseId = id; save() }

    /** The body photo used for store try-on: chosen base, else the newest owned top. */
    fun baseItem(): Item? = item(baseId) ?: items.firstOrNull { it.isTop && it.owned } ?: items.firstOrNull()

    /* ---------- looks ---------- */

    private val composites = object : LruCache<String, Bitmap>(48 * 1024 * 1024) {
        override fun sizeOf(key: String, value: Bitmap) = value.byteCount
    }

    /** The outfit on the body (cached). Call off the main thread. */
    fun composite(top: Item, bottom: Item, width: Int = 768): Bitmap {
        val key = "${top.id}|${bottom.id}|$width"
        composites.get(key)?.let { return it }
        return Imaging.compose(
            bitmap(top.id, "jpg"), bitmap(bottom.id, "jpg"), top.waist, bottom.waist,
            bitmap(top.id, "mask.png"), bitmap(bottom.id, "mask.png"), width = width,
        ).also { composites.put(key, it) }
    }

    suspend fun saveLook(top: Item, bottom: Item, name: String, occasion: String, demo: Boolean = false): Look = withContext(Dispatchers.Default) {
        val look = Look(newId(), name.ifBlank { occasion }, top.id, bottom.id, occasion, demo, System.currentTimeMillis())
        write(look.id, "look.jpg", composite(top, bottom, 480))
        withContext(Dispatchers.Main) { looks.add(0, look); save() }
        look
    }

    fun deleteLook(id: String) {
        looks.removeAll { it.id == id }
        file(id, "look.jpg").delete(); bitmaps.remove(keyOf(id, "look.jpg"))
        save()
    }

    fun eraseAll() {
        items.clear(); looks.clear(); baseId = null
        dir.listFiles()?.forEach { it.delete() }
        bitmaps.evictAll(); composites.evictAll()
        save()
    }

    /* ---------- demo closet ---------- */

    private data class DemoPiece(val src: String, val type: String, val name: String, val category: String)

    private val demoWaist = mapOf("him" to 0.47f, "tee" to 0.418f)
    private val demoPieces = listOf(
        DemoPiece("him", "bottom", "Washed Baggy Jeans", "Jeans"),
        DemoPiece("tee", "bottom", "Grey Straight Jeans", "Jeans"),
        DemoPiece("him", "top", "Black Trucker Jacket", "Outerwear"),
        DemoPiece("tee", "top", "Charcoal T-Shirt", "T-Shirts"),
    )
    private val demoLooks = listOf(
        listOf("Night out", "Black Trucker Jacket", "Washed Baggy Jeans", "Night Out"),
        listOf("Class day", "Charcoal T-Shirt", "Grey Straight Jeans", "School"),
        listOf("Easy Sunday", "Charcoal T-Shirt", "Washed Baggy Jeans", "Weekend"),
        listOf("Layered up", "Black Trucker Jacket", "Grey Straight Jeans", "Casual"),
    )

    /** Real studio-mannequin photos, pre-processed (photo, mask, cut-out) by scripts/build-demo.cjs. */
    suspend fun loadDemo() = withContext(Dispatchers.IO) {
        withContext(Dispatchers.Main) {
            items.filter { it.demo }.forEach { deleteItem(it.id) }
            looks.filter { it.demo }.forEach { deleteLook(it.id) }
        }
        fun asset(name: String) = app.assets.open("demo/$name").use { BitmapFactory.decodeStream(it) }
        val now = System.currentTimeMillis()
        val made = ArrayList<Item>()
        demoPieces.forEachIndexed { i, d ->
            val cut = asset("${d.src}-${d.type}.cut.png")
            val color = Imaging.averageColor(cut)
            val item = Item(newId(), d.type, d.name, d.category, "", color, Imaging.colorName(color), demoWaist.getValue(d.src), demo = true, createdAt = now + i)
            write(item.id, "jpg", asset("${d.src}.jpg"))
            write(item.id, "mask.png", asset("${d.src}.mask.png"))
            write(item.id, "cut.png", cut)
            made += item
        }
        withContext(Dispatchers.Main) {
            items.addAll(0, made.reversed())
            baseId = made.first { it.isTop && it.name == "Charcoal T-Shirt" }.id
            save()
        }
        demoLooks.reversed().forEach { (name, t, b, occ) ->
            saveLook(made.first { it.name == t }, made.first { it.name == b }, name, occ, demo = true)
        }
    }

    fun demoProduct(): Bitmap = app.assets.open("demo/product.jpg").use { BitmapFactory.decodeStream(it) }

    /** First launch: start with the demo closet so the app is never empty. */
    suspend fun seedIfNeeded() {
        val prefs = app.getSharedPreferences("styleme", Context.MODE_PRIVATE)
        if (prefs.getBoolean("seeded", false)) return
        if (items.isEmpty()) loadDemo()
        prefs.edit().putBoolean("seeded", true).apply()
    }
}
