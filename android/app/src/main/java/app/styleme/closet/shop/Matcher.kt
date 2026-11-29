package app.styleme.closet.shop

import android.graphics.Color
import app.styleme.closet.data.Item
import app.styleme.closet.data.Store
import kotlin.math.abs
import kotlin.math.min

/** One piece of a look: either something from a store or something already in your closet. */
sealed interface Piece {
    val key: String
    val kind: Kind
    val title: String
    val subtitle: String
    val colors: List<Int>
    val styleText: String
    val price: Double?

    data class Shop(val p: Product) : Piece {
        override val key get() = "shop:${p.id}"
        override val kind get() = p.kind
        override val title get() = p.title
        override val subtitle get() = p.brand.ifBlank { p.store }
        override val colors get() = p.colors.sortedByDescending { it.second }.mapNotNull { runCatching { Color.parseColor(it.first) }.getOrNull() }
        override val styleText get() = (listOf(p.title, p.categoryTitle) + p.categoryPath + p.attributes.values.flatten()).joinToString(" ")
        override val price get() = p.price
    }

    data class Closet(val item: Item) : Piece {
        override val key get() = "closet:${item.id}"
        override val kind get() = when {
            item.category == "Outerwear" -> Kind.Outer
            item.isTop -> Kind.Top
            else -> Kind.Bottom
        }
        override val title get() = item.name
        override val subtitle get() = "Your closet"
        override val colors get() = listOf(item.color)
        override val styleText get() = "${item.name} ${item.category}"
        override val price: Double? get() = null
    }
}

enum class Style(val label: String) { Street("Streetwear"), Formal("Tailored"), Smart("Smart casual"), Sport("Sporty"), Casual("Casual") }

data class Match(val piece: Piece, val score: Double, val reasons: List<String>)

/**
 * Outfit matching: "I picked this tee — which pants suit it?" Scores colour harmony
 * (neutrals, tonal, analogous, complementary, clashes), style compatibility and
 * pattern balance, then searches the stores for the best partners.
 */
object Matcher {
    private val styleWords = mapOf(
        Style.Street to listOf("hoodie", "graphic", "oversized", "cargo", "baggy", "skate", "varsity", "bomber", "puffer", "boxy", "wide-leg", "wide leg", "jordan", "dunk", "trucker", "work jacket", "carpenter"),
        Style.Formal to listOf("blazer", "suit", "tailored", "trouser", "oxford", "loafer", "derby", "pleated", "wool coat", "chelsea", "dress shirt", "formal", "silk"),
        Style.Smart to listOf("polo", "chino", "knit", "merino", "overshirt", "cardigan", "linen", "quarter-zip", "half-zip", "button-down", "suede"),
        Style.Sport to listOf("running", "training", "track", "gym", "performance", "legging", "tech fleece", "athletic", "dri-fit", "sport", "jogger", "yoga"),
        Style.Casual to listOf("t-shirt", "tee", "denim", "jeans", "crewneck", "sweatshirt", "sweater", "shorts", "sneaker"),
    )

    fun style(p: Piece): Style {
        val t = p.styleText.lowercase()
        return styleWords.entries.maxByOrNull { e -> e.value.count { it in t } * (if (e.key == Style.Casual) 1.0 else 1.3) }
            ?.takeIf { e -> e.value.any { it in t } }?.key ?: Style.Casual
    }

    private fun patterned(p: Piece): Boolean {
        val t = p.styleText.lowercase()
        return listOf("graphic", "stripe", "check", "plaid", "print", "floral", "camo", "logo", "pattern").any { it in t } && "solid" !in t
    }

    private val styleFit = mapOf(
        setOf(Style.Street, Style.Casual) to 0.85, setOf(Style.Smart, Style.Casual) to 0.85, setOf(Style.Formal, Style.Smart) to 0.9,
        setOf(Style.Sport, Style.Street) to 0.65, setOf(Style.Sport, Style.Casual) to 0.65, setOf(Style.Street, Style.Smart) to 0.55,
        setOf(Style.Formal, Style.Casual) to 0.45, setOf(Style.Formal, Style.Street) to 0.3, setOf(Style.Formal, Style.Sport) to 0.1,
        setOf(Style.Smart, Style.Sport) to 0.3,
    )

    private fun hsl(c: Int): FloatArray = FloatArray(3).also { androidx.core.graphics.ColorUtils.colorToHSL(c, it) }

    /** Black, white, greys, navy, denim, beige, khaki and olive go with almost anything. */
    fun neutral(c: Int): Boolean {
        val (h, s, l) = hsl(c).let { Triple(it[0], it[1], it[2]) }
        return s < 0.16f || l < 0.13f || l > 0.92f ||
            (h in 200f..235f && s < 0.55f && l < 0.55f) || // navy / denim
            (h in 25f..55f && s < 0.45f) || // beige, khaki, camel, tan
            (h in 55f..95f && s < 0.35f && l < 0.45f) // olive
    }

    private fun colorScore(a: Piece, b: Piece): Pair<Double, String?> {
        val ca = a.colors.firstOrNull() ?: return 0.6 to null
        val cb = b.colors.firstOrNull() ?: return 0.6 to null
        val ha = hsl(ca); val hb = hsl(cb)
        val contrast = abs(ha[2] - hb[2])
        val na = neutral(ca); val nb = neutral(cb)
        var (score, why) = when {
            na && nb -> if (contrast < 0.07f && ha[2] in 0.15f..0.85f) 0.62 to "Tonal" else 0.86 to "Neutral base"
            na || nb -> 0.84 to "Neutral base"
            else -> {
                val d = abs(ha[0] - hb[0]).let { min(it, 360 - it) }
                when {
                    d < 30 -> 0.74 to "Analogous colours"
                    d in 150f..180f -> 0.7 to "Complementary colours"
                    d < 60 -> 0.55 to null
                    else -> 0.32 to "Colours may clash"
                }
            }
        }
        if (!na && !nb && ha[1] > 0.6f && hb[1] > 0.6f) score -= 0.15
        if (contrast > 0.25f && why != "Colours may clash") { score += 0.08; if (why == null) why = "Good contrast" }
        return score.coerceIn(0.0, 1.0) to why
    }

    fun score(picked: Piece, other: Piece): Match {
        val reasons = ArrayList<String>()
        val (c, why) = colorScore(picked, other)
        why?.let { reasons += it }
        val sa = style(picked); val sb = style(other)
        val s = if (sa == sb) 1.0 else styleFit[setOf(sa, sb)] ?: 0.5
        if (s >= 0.85) reasons += if (sa == sb) "Same vibe: ${sa.label.lowercase()}" else "${sa.label} + ${sb.label.lowercase()}"
        var total = 0.55 * c + 0.45 * s
        if (patterned(picked) && patterned(other)) { total -= 0.15; reasons += "Two patterns" }
        else if (patterned(picked) xor patterned(other)) reasons += "One statement piece"
        val pa = picked.price; val pb = other.price
        if (pa != null && pb != null && pa > 0 && pb > 0) { val r = pa / pb; if (r > 4 || r < 0.25) total -= 0.05 }
        return Match(other, total.coerceIn(0.0, 1.0), reasons.take(2))
    }

    /** Which other kinds complete a look around [k]. */
    fun partnersFor(k: Kind): List<Kind> = when (k) {
        Kind.Top -> listOf(Kind.Bottom, Kind.Shoes, Kind.Outer)
        Kind.Bottom -> listOf(Kind.Top, Kind.Shoes, Kind.Outer)
        Kind.Outer -> listOf(Kind.Top, Kind.Bottom, Kind.Shoes)
        Kind.Shoes -> listOf(Kind.Top, Kind.Bottom)
        Kind.Dress -> listOf(Kind.Shoes, Kind.Outer)
        Kind.Other -> listOf(Kind.Top, Kind.Bottom)
    }

    /** A store query for partners of [picked], in its style and with a colour that should work. */
    fun queryFor(picked: Piece, target: Kind, female: Boolean): String {
        val st = style(picked)
        val noun = when (target) {
            Kind.Bottom -> when (st) {
                Style.Street -> "baggy cargo pants"; Style.Formal -> "tailored trousers"; Style.Smart -> "chinos"
                Style.Sport -> "joggers"; Style.Casual -> if (female) "wide leg jeans" else "straight jeans"
            }
            Kind.Top -> when (st) {
                Style.Street -> "oversized graphic t-shirt"; Style.Formal -> if (female) "silk blouse" else "oxford shirt"
                Style.Smart -> "knit polo"; Style.Sport -> "training t-shirt"; Style.Casual -> "cotton t-shirt"
            }
            Kind.Shoes -> when (st) {
                Style.Street -> "chunky sneakers"; Style.Formal -> "leather loafers"; Style.Smart -> "leather sneakers"
                Style.Sport -> "running shoes"; Style.Casual -> "white sneakers"
            }
            Kind.Outer -> when (st) {
                Style.Street -> "bomber jacket"; Style.Formal -> "wool coat"; Style.Smart -> "overshirt"
                Style.Sport -> "track jacket"; Style.Casual -> "denim jacket"
            }
            else -> "outfit"
        }
        val c = picked.colors.firstOrNull()
        val tone = when {
            c == null -> ""
            !neutral(c) -> "black " // a colourful piece wants a neutral partner
            hsl(c)[2] > 0.6f -> "dark "
            hsl(c)[2] < 0.25f -> if (target == Kind.Shoes) "white " else "grey "
            else -> ""
        }
        return tone + noun
    }

    /** Best store partners of a given kind, ranked. */
    suspend fun storeMatches(picked: Piece, target: Kind): List<Match> {
        val female = (picked as? Piece.Shop)?.p?.gender == "female" || Catalog.gender == "female"
        val found = Catalog.search(queryFor(picked, target, female), gender = if (female) "female" else "male", limit = 20)
        return found.map { Piece.Shop(it) }
            .filter { it.kind == target && it.key != picked.key }
            .map { score(picked, it) }
            // clean product shots look better in a look and work better for AI try-on
            .sortedByDescending { it.score + if ((it.piece as Piece.Shop).p.clean) 0.04 else 0.0 }
    }

    /** Your own clothes that go with [picked]. */
    fun closetMatches(picked: Piece, target: Kind): List<Match> =
        Store.items.filter { it.owned }.map { Piece.Closet(it) }
            .filter { it.kind == target && it.key != picked.key }
            .map { score(picked, it) }
            .sortedByDescending { it.score }

    /** How well a whole look hangs together (0..1) — the average of every pair. */
    fun lookScore(pieces: List<Piece>): Double {
        if (pieces.size < 2) return 1.0
        val pairs = pieces.indices.flatMap { i -> (i + 1 until pieces.size).map { pieces[i] to pieces[it] } }
        return pairs.map { (a, b) -> score(a, b).score }.average()
    }
}
