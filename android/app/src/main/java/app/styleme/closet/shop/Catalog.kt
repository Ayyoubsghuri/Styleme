package app.styleme.closet.shop

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest
import java.util.UUID

/** What a piece is, for building outfits. */
enum class Kind(val label: String) { Top("Top"), Bottom("Bottom"), Shoes("Shoes"), Outer("Outerwear"), Dress("Dress"), Other("Other") }

/** A store product (one canonical item; price and buy link come from its best offer). */
data class Product(
    val id: String,
    val title: String,
    val brand: String,
    val images: List<String>,
    val sticker: String?,
    /** True when the first image is a background-free product shot (good for grids and try-on). */
    val clean: Boolean = true,
    val categoryTitle: String,
    val categoryPath: List<String>,
    val gender: String?,
    val colors: List<Pair<String, Float>>, // hex to share of the product image
    val price: Double?,
    val compareAt: Double?,
    val currency: String,
    val store: String,
    val buyUrl: String?,
    val attributes: Map<String, List<String>>,
    val description: String?,
    val features: List<String>,
) {
    val image: String? get() = images.firstOrNull()
    /** Best garment-only image for AI try-on: the transparent sticker, else the clean shot. */
    val garmentImage: String? get() = sticker ?: images.firstOrNull()
    val kind: Kind get() = kindOf(categoryPath + categoryTitle, title)
    val priceLabel: String get() = price?.let { money(it, currency) } ?: ""
    val onSale: Boolean get() = compareAt != null && price != null && compareAt > price
}

fun money(v: Double, currency: String): String {
    val sym = when (currency) { "USD" -> "$"; "EUR" -> "€"; "GBP" -> "£"; else -> "$currency " }
    return if (v % 1.0 == 0.0) "$sym${v.toLong()}" else "$sym${"%.2f".format(v)}"
}

private val TOP_WORDS = listOf("t-shirt", "tee", "shirt", "top", "hoodie", "sweatshirt", "sweater", "knit", "polo", "blouse", "tank", "cardigan", "jumper", "crewneck", "longsleeve")
private val OUTER_WORDS = listOf("jacket", "coat", "blazer", "parka", "puffer", "vest", "gilet", "bomber", "overshirt", "windbreaker", "outerwear", "trench")
private val BOTTOM_WORDS = listOf("jeans", "pants", "trousers", "shorts", "skirt", "chinos", "joggers", "cargo", "leggings", "sweatpants", "denim")
private val SHOE_WORDS = listOf("shoe", "sneaker", "trainer", "boot", "loafer", "sandal", "footwear", "slide", "mule", "heel", "derby", "oxford shoe")

fun kindOf(category: List<String>, title: String): Kind {
    val cat = category.joinToString(" ").lowercase()
    val t = title.lowercase()
    fun has(words: List<String>, s: String) = words.any { it in s }
    return when {
        has(SHOE_WORDS, cat) -> Kind.Shoes
        "dress" in cat && "shirt" !in cat -> Kind.Dress
        has(OUTER_WORDS, cat) -> Kind.Outer
        has(BOTTOM_WORDS, cat) -> Kind.Bottom
        has(TOP_WORDS, cat) -> Kind.Top
        has(SHOE_WORDS, t) -> Kind.Shoes
        has(OUTER_WORDS, t) -> Kind.Outer
        has(BOTTOM_WORDS, t) -> Kind.Bottom
        has(TOP_WORDS, t) -> Kind.Top
        else -> Kind.Other
    }
}

/** Stores shown as "Shop by store" (Channel3 brand ids). */
data class StoreBrand(val name: String, val id: String)

val STORES = listOf(
    StoreBrand("Zara", "pjbn"), StoreBrand("H&M", "XLFw"), StoreBrand("Nike", "MpZS"), StoreBrand("Ralph Lauren", "15LA"),
    StoreBrand("Uniqlo", "Bi6K"), StoreBrand("adidas", "MJDR"), StoreBrand("Mango", "tWvc"), StoreBrand("Levi's", "MEKK"),
    StoreBrand("Carhartt WIP", "DHka"), StoreBrand("The North Face", "7JdA"), StoreBrand("COS", "VYIB"), StoreBrand("New Balance", "hXBE"),
    StoreBrand("Calvin Klein", "v0rk"), StoreBrand("Tommy Hilfiger", "1Huy"), StoreBrand("Stüssy", "FMbd"), StoreBrand("Abercrombie", "s0nA"),
)

class CatalogException(message: String) : Exception(message)

/**
 * Channel3 product catalog: real products from Zara, Nike, Ralph Lauren… with
 * background-removed photos, prices and buy links. Results are cached on disk for a day.
 * Docs: https://channel3.ai/docs
 */
object Catalog {
    private const val BASE = "https://api.trychannel3.com/v1"
    private const val TTL_MS = 24 * 60 * 60 * 1000L

    private lateinit var app: Context
    private val prefs get() = app.getSharedPreferences("styleme", Context.MODE_PRIVATE)
    private val memory = HashMap<String, List<Product>>()
    private val details = HashMap<String, Product>()

    fun init(context: Context) { app = context.applicationContext }

    var apiKey: String
        get() = prefs.getString("channel3_key", "") ?: ""
        set(v) { prefs.edit().putString("channel3_key", v.trim()).apply(); memory.clear() }

    val hasKey get() = apiKey.isNotBlank()

    /** Men's or women's store. */
    var gender: String
        get() = prefs.getString("gender", "male") ?: "male"
        set(v) { prefs.edit().putString("gender", v).apply() }

    private val userId: String
        get() = prefs.getString("uid", null) ?: UUID.randomUUID().toString().also { prefs.edit().putString("uid", it).apply() }

    suspend fun search(query: String, gender: String? = this.gender, brandIds: List<String> = emptyList(), limit: Int = 24, maxPrice: Double? = null): List<Product> {
        val filters = JSONObject()
        gender?.let { filters.put("gender", it) }
        if (brandIds.isNotEmpty()) filters.put("brand_ids", JSONArray(brandIds))
        filters.put("availability", JSONArray(listOf("InStock")))
        filters.put("age", JSONArray(listOf("adult")))
        maxPrice?.let { filters.put("price", JSONObject().put("max_price", it)) }
        val body = JSONObject().put("query", query).put("limit", limit.coerceIn(1, 30)).put("filters", filters)
        val key = "search:" + body.toString()
        memory[key]?.let { return it }
        val json = cached(key) { post("/search", body) }
        val list = JSONObject(json).optJSONArray("products")?.let { a -> (0 until a.length()).mapNotNull { parse(a.getJSONObject(it)) } } ?: emptyList()
        list.forEach { details.putIfAbsent(it.id, it) }
        memory[key] = list
        return list
    }

    suspend fun product(id: String): Product? {
        details[id]?.takeIf { it.description != null || it.attributes.isNotEmpty() }?.let { return it }
        val json = cached("product:$id") { get("/products/$id") }
        return parse(JSONObject(json))?.also { details[id] = it }
    }

    fun peek(id: String): Product? = details[id]

    /* ---------- http ---------- */

    private suspend fun cached(key: String, fetch: () -> String): String = withContext(Dispatchers.IO) {
        val f = File(File(app.cacheDir, "catalog").apply { mkdirs() }, sha(key) + ".json")
        if (f.exists() && System.currentTimeMillis() - f.lastModified() < TTL_MS) return@withContext f.readText()
        fetch().also { f.writeText(it) }
    }

    private fun open(path: String): HttpURLConnection {
        if (!hasKey) throw CatalogException("Add your Channel3 API key in Menu to load the store.")
        return (URL(BASE + path).openConnection() as HttpURLConnection).apply {
            connectTimeout = 15000; readTimeout = 30000
            setRequestProperty("x-api-key", apiKey)
            setRequestProperty("x-user-id", userId)
            setRequestProperty("Accept", "application/json")
        }
    }

    private fun read(c: HttpURLConnection): String {
        val code = c.responseCode
        if (code !in 200..299) {
            val msg = runCatching { c.errorStream?.bufferedReader()?.readText() }.getOrNull().orEmpty()
            throw CatalogException(
                when (code) {
                    401, 403 -> "Your Channel3 API key was rejected. Check it in Menu."
                    402 -> "Your Channel3 credits are used up for this month."
                    429 -> "The store is busy — try again in a few seconds."
                    else -> "Store error $code ${msg.take(120)}"
                },
            )
        }
        return c.inputStream.bufferedReader().readText()
    }

    private fun post(path: String, body: JSONObject): String = try {
        val c = open(path)
        c.requestMethod = "POST"; c.doOutput = true
        c.setRequestProperty("Content-Type", "application/json")
        c.outputStream.use { it.write(body.toString().toByteArray()) }
        read(c)
    } catch (e: IOException) { throw CatalogException("Can't reach the store. Check your connection.") }

    private fun get(path: String): String = try { read(open(path)) } catch (e: IOException) { throw CatalogException("Can't reach the store. Check your connection.") }

    /* ---------- parsing ---------- */

    private fun JSONObject.str(k: String): String? = if (isNull(k)) null else optString(k).ifBlank { null }

    fun parse(o: JSONObject): Product? {
        val id = o.str("id") ?: return null
        val raw = o.optJSONArray("images")?.let { a -> (0 until a.length()).map { a.getJSONObject(it) }.sortedByDescending { it.optBoolean("is_main_image") } } ?: emptyList()
        val sticker = o.str("sticker_url")
        // Clean product shots first: background-removed image, else the transparent sticker, else the raw photo.
        val mainCleaned = raw.firstOrNull()?.str("cleaned_url")
        val imgs = (if (mainCleaned == null && sticker != null) listOf(sticker) else emptyList()) +
            raw.mapNotNull { it.str("cleaned_url") ?: it.str("url") }
        val cat = o.optJSONObject("category")
        val path = cat?.optJSONArray("path")?.let { a -> (0 until a.length()).map { a.getJSONObject(it).optString("title") } } ?: emptyList()
        val offers = o.optJSONArray("offers")?.let { a -> (0 until a.length()).map { a.getJSONObject(it) } } ?: emptyList()
        val offer = offers.filter { it.optString("availability") != "OutOfStock" }
            .minByOrNull { it.optJSONObject("price")?.let { p -> p.optDouble("price", p.optDouble("amount", Double.MAX_VALUE)) } ?: Double.MAX_VALUE }
            ?: offers.firstOrNull()
        val price = offer?.optJSONObject("price")
        val attrs = o.optJSONObject("structured_attributes")?.let { s ->
            s.keys().asSequence().associateWith { k -> s.optJSONArray(k)?.let { a -> (0 until a.length()).map { a.optString(it) } } ?: listOf(s.optString(k)) }
        } ?: emptyMap()
        return Product(
            id = id,
            title = o.optString("title"),
            brand = o.optJSONArray("brands")?.optJSONObject(0)?.optString("name").orEmpty(),
            images = imgs,
            sticker = sticker,
            clean = mainCleaned != null || sticker != null,
            categoryTitle = cat?.optString("title").orEmpty(),
            categoryPath = path,
            gender = o.str("gender"),
            colors = o.optJSONArray("colors")?.let { a -> (0 until a.length()).map { a.getJSONObject(it).let { c -> c.optString("hex") to c.optDouble("percentage").toFloat() } } } ?: emptyList(),
            price = price?.let { if (it.has("price")) it.optDouble("price") else it.optDouble("amount") }?.takeIf { !it.isNaN() },
            compareAt = price?.takeIf { !it.isNull("compare_at_price") }?.optDouble("compare_at_price")?.takeIf { !it.isNaN() },
            currency = price?.optString("currency")?.ifBlank { null } ?: "USD",
            store = offer?.optString("domain").orEmpty(),
            buyUrl = offer?.str("url"),
            attributes = attrs,
            description = o.str("description"),
            features = o.optJSONArray("key_features")?.let { a -> (0 until a.length()).map { a.optString(it) } } ?: emptyList(),
        )
    }

    private fun sha(s: String) = MessageDigest.getInstance("SHA-1").digest(s.toByteArray()).joinToString("") { "%02x".format(it) }
}
