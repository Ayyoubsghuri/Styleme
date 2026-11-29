package app.styleme.closet.shop

import android.content.Context
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import app.styleme.closet.data.Store
import app.styleme.closet.data.newId
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

/** A saved outfit built in the store: pieces (store or closet) plus the AI try-on photo, if any. */
data class Outfit(val id: String, val name: String, val pieces: List<Piece>, val createdAt: Long, val hasPhoto: Boolean = false) {
    val total: Double get() = pieces.mapNotNull { it.price }.sum()
}

/**
 * Shopping state: the look being built (one piece per slot), hearted products and
 * saved outfits. Persisted as JSON next to the closet.
 */
object ShopState {
    /** The look being built, by slot. */
    val look = mutableStateMapOf<Kind, Piece>()
    val favorites = mutableStateListOf<Product>()
    val outfits = mutableStateListOf<Outfit>()

    val SLOTS = listOf(Kind.Outer, Kind.Top, Kind.Bottom, Kind.Shoes)

    private lateinit var file: File
    lateinit var dir: File
        private set

    fun init(context: Context) {
        dir = File(context.filesDir, "shop").apply { mkdirs() }
        file = File(dir, "shop.json")
        load()
    }

    fun slotOf(p: Piece): Kind = if (p.kind == Kind.Dress) Kind.Top else if (p.kind == Kind.Other) Kind.Top else p.kind

    fun put(p: Piece) {
        val slot = slotOf(p)
        look[slot] = p
        if (p.kind == Kind.Dress) look.remove(Kind.Bottom)
        save()
    }

    fun remove(slot: Kind) { look.remove(slot); save() }
    fun clearLook() { look.clear(); save() }
    fun inLook(p: Piece) = look.values.any { it.key == p.key }

    val lookPieces: List<Piece> get() = SLOTS.mapNotNull { look[it] }
    val lookTotal: Double get() = lookPieces.mapNotNull { it.price }.sum()

    fun isFavorite(id: String) = favorites.any { it.id == id }
    fun toggleFavorite(p: Product) {
        if (isFavorite(p.id)) favorites.removeAll { it.id == p.id } else favorites.add(0, p)
        save()
    }

    fun photoFile(outfitId: String) = File(dir, "$outfitId.jpg")

    fun saveOutfit(name: String, photo: android.graphics.Bitmap? = null): Outfit {
        val o = Outfit(newId(), name.ifBlank { "Look ${outfits.size + 1}" }, lookPieces, System.currentTimeMillis(), photo != null)
        photo?.let { b -> photoFile(o.id).outputStream().use { b.compress(android.graphics.Bitmap.CompressFormat.JPEG, 92, it) } }
        outfits.add(0, o); save()
        return o
    }

    fun setPhoto(id: String, photo: android.graphics.Bitmap) {
        photoFile(id).outputStream().use { photo.compress(android.graphics.Bitmap.CompressFormat.JPEG, 92, it) }
        val i = outfits.indexOfFirst { it.id == id }
        if (i >= 0) { outfits[i] = outfits[i].copy(hasPhoto = true); save() }
    }

    fun deleteOutfit(id: String) { outfits.removeAll { it.id == id }; photoFile(id).delete(); save() }

    /* ---------- json ---------- */

    private fun productJson(p: Product) = JSONObject()
        .put("id", p.id).put("title", p.title).put("brand", p.brand).put("images", JSONArray(p.images)).put("sticker", p.sticker ?: "").put("clean", p.clean)
        .put("categoryTitle", p.categoryTitle).put("categoryPath", JSONArray(p.categoryPath)).put("gender", p.gender ?: "")
        .put("colors", JSONArray(p.colors.map { JSONObject().put("hex", it.first).put("p", it.second.toDouble()) }))
        .put("price", p.price ?: -1.0).put("compareAt", p.compareAt ?: -1.0).put("currency", p.currency).put("store", p.store)
        .put("buyUrl", p.buyUrl ?: "")
        .put("attributes", JSONObject(p.attributes.mapValues { JSONArray(it.value) }))

    private fun productFrom(o: JSONObject): Product {
        fun arr(k: String) = o.optJSONArray(k)?.let { a -> (0 until a.length()).map { a.optString(it) } } ?: emptyList()
        val attrs = o.optJSONObject("attributes")?.let { s -> s.keys().asSequence().associateWith { k -> s.optJSONArray(k)?.let { a -> (0 until a.length()).map { a.optString(it) } } ?: emptyList() } } ?: emptyMap()
        return Product(
            o.getString("id"), o.optString("title"), o.optString("brand"), arr("images"), o.optString("sticker").ifBlank { null }, o.optBoolean("clean", true),
            o.optString("categoryTitle"), arr("categoryPath"), o.optString("gender").ifBlank { null },
            o.optJSONArray("colors")?.let { a -> (0 until a.length()).map { a.getJSONObject(it).let { c -> c.optString("hex") to c.optDouble("p").toFloat() } } } ?: emptyList(),
            o.optDouble("price", -1.0).takeIf { it >= 0 }, o.optDouble("compareAt", -1.0).takeIf { it >= 0 }, o.optString("currency", "USD"),
            o.optString("store"), o.optString("buyUrl").ifBlank { null }, attrs, null, emptyList(),
        )
    }

    private fun pieceJson(p: Piece): JSONObject = when (p) {
        is Piece.Shop -> JSONObject().put("type", "shop").put("product", productJson(p.p))
        is Piece.Closet -> JSONObject().put("type", "closet").put("item", p.item.id)
    }

    private fun pieceFrom(o: JSONObject): Piece? = when (o.optString("type")) {
        "shop" -> Piece.Shop(productFrom(o.getJSONObject("product")))
        "closet" -> Store.item(o.optString("item"))?.let { Piece.Closet(it) }
        else -> null
    }

    private fun load() {
        if (!file.exists()) return
        val j = runCatching { JSONObject(file.readText()) }.getOrNull() ?: return
        look.clear(); favorites.clear(); outfits.clear()
        j.optJSONObject("look")?.let { l -> l.keys().forEach { k -> runCatching { pieceFrom(l.getJSONObject(k))?.let { look[Kind.valueOf(k)] = it } } } }
        j.optJSONArray("favorites")?.let { a -> for (i in 0 until a.length()) runCatching { favorites += productFrom(a.getJSONObject(i)) } }
        j.optJSONArray("outfits")?.let { a ->
            for (i in 0 until a.length()) runCatching {
                val o = a.getJSONObject(i)
                val pieces = o.getJSONArray("pieces").let { p -> (0 until p.length()).mapNotNull { pieceFrom(p.getJSONObject(it)) } }
                outfits += Outfit(o.getString("id"), o.optString("name"), pieces, o.optLong("createdAt"), o.optBoolean("hasPhoto"))
            }
        }
    }

    private fun save() {
        val j = JSONObject()
        j.put("look", JSONObject().apply { look.forEach { (k, v) -> put(k.name, pieceJson(v)) } })
        j.put("favorites", JSONArray(favorites.map { productJson(it) }))
        j.put("outfits", JSONArray(outfits.map { o ->
            JSONObject().put("id", o.id).put("name", o.name).put("createdAt", o.createdAt).put("hasPhoto", o.hasPhoto)
                .put("pieces", JSONArray(o.pieces.map { pieceJson(it) }))
        }))
        file.writeText(j.toString())
    }
}
