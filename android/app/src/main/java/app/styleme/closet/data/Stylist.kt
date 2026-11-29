package app.styleme.closet.data

import kotlin.random.Random

/**
 * The stylist: turns an occasion (or a free-text prompt) into ranked outfits
 * built only from what's in the closet.
 */
object Stylist {
    private val topFit = mapOf(
        "Work" to setOf("Shirts", "Sweaters", "Outerwear", "Longsleeves"),
        "Night Out" to setOf("Outerwear", "Shirts", "Longsleeves", "T-Shirts"),
        "Gym" to setOf("T-Shirts", "Tanks", "Hoodies"),
        "Vacation" to setOf("T-Shirts", "Shirts", "Tanks"),
        "School" to setOf("T-Shirts", "Hoodies", "Sweaters", "Outerwear"),
        "Church" to setOf("Shirts", "Sweaters", "Outerwear", "Longsleeves"),
        "Weekend" to setOf("T-Shirts", "Hoodies", "Sweaters", "Outerwear"),
        "Casual" to setOf("T-Shirts", "Hoodies", "Sweaters", "Outerwear", "Longsleeves"),
    )
    private val bottomFit = mapOf(
        "Work" to setOf("Pants", "Skirts", "Jeans"),
        "Night Out" to setOf("Jeans", "Pants", "Skirts"),
        "Gym" to setOf("Shorts", "Sweats", "Leggings"),
        "Vacation" to setOf("Shorts", "Skirts", "Jeans"),
        "School" to setOf("Jeans", "Sweats", "Pants"),
        "Church" to setOf("Pants", "Skirts", "Jeans"),
        "Weekend" to setOf("Jeans", "Shorts", "Sweats"),
        "Casual" to setOf("Jeans", "Shorts", "Sweats", "Pants"),
    )
    private val dark = setOf("Black", "Charcoal", "Navy", "Denim", "Brown")
    private val light = setOf("White", "Cream", "Beige", "Light Grey", "Sky", "Khaki", "Yellow")

    val keywords = listOf(
        "Work" to listOf("work", "office", "interview", "meeting", "job", "business"),
        "Gym" to listOf("gym", "run", "workout", "training", "sport", "yoga"),
        "Night Out" to listOf("party", "date", "night", "club", "dinner", "concert", "bar", "edgy"),
        "Vacation" to listOf("beach", "vacation", "holiday", "trip", "travel", "summer", "hot"),
        "School" to listOf("school", "class", "campus", "uni", "college", "lecture"),
        "Church" to listOf("church", "wedding", "service", "formal", "family"),
        "Weekend" to listOf("weekend", "brunch", "chill", "coffee", "errands", "sunday"),
    )

    fun occasionFor(prompt: String): String {
        val p = prompt.lowercase()
        return keywords.firstOrNull { (_, words) -> words.any { it in p } }?.first ?: "Casual"
    }

    private fun score(item: Item, occasion: String): Double {
        val fit = if (item.isTop) topFit[occasion] else bottomFit[occasion]
        var s = if (fit?.contains(item.category) == true) 2.0 else 0.0
        if (occasion == "Night Out" && item.colorName in dark) s += 1
        if (occasion == "Vacation" && item.colorName in light) s += 1
        if (occasion in setOf("Work", "Church") && item.colorName in dark) s += 0.5
        return s
    }

    /** All top × bottom pairs, best first for the occasion; ties shuffled by [seed]. */
    fun outfits(occasion: String, seed: Int = 0): List<Pair<Item, Item>> {
        val rnd = Random(seed)
        return Store.tops().flatMap { t -> Store.bottoms().map { b -> t to b } }
            .map { it to score(it.first, occasion) + score(it.second, occasion) + rnd.nextDouble() * 0.9 }
            .sortedByDescending { it.second }
            .map { it.first }
    }
}
