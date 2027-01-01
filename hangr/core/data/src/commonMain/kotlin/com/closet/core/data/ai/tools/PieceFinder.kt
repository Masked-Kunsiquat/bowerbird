package com.closet.core.data.ai.tools

import com.closet.core.data.dao.ClothingDao
import com.closet.core.data.dao.LookupDao
import com.closet.core.data.model.ClothingItemDetail
import com.closet.core.data.model.ClothingStatus
import kotlinx.coroutines.flow.first

/**
 * Finds the clothes someone names in a few words: "black trousers", "watches", "leather jacket".
 *
 * Stricter than [SearchItemsTool], because no model reads the result before it is shown: every word has to
 * be a color, a material or a kind of clothes the closet knows, or the words have to be a piece's own name.
 */
class PieceFinder(private val clothingDao: ClothingDao, private val lookupDao: LookupDao) {

    /**
     * Empty when nothing like it is owned; null when [phrase] isn't understood, or it isn't sure. With
     * [onePiece], a piece with exactly that name comes before others like it.
     */
    suspend fun find(phrase: String, onePiece: Boolean = false): List<ClothingItemDetail>? {
        val words = stems(phrase).map(::oneSpelling)
        if (words.isEmpty()) return null
        val owned = clothingDao.getAllClothingItemDetails().first().filter { it.item.status == ClothingStatus.Active }
        val called = owned.filter { it.nameWords() == words }
        if (onePiece && called.isNotEmpty()) return called
        return ofAKind(words, owned)
            ?: called.ifEmpty { null }
            // "My Northline coat": part of a name is enough for one piece, but it can't say how many there are.
            ?: owned.filter { onePiece && words.size > 1 && it.nameWords().last() == words.last() && it.nameWords().containsAll(words) }.ifEmpty { null }
    }

    private suspend fun ofAKind(words: List<String>, owned: List<ClothingItemDetail>): List<ClothingItemDetail>? {
        // The kind comes last: "navy tank top", "black dress shoes".
        val (kindWords, kind) = (minOf(words.size, MAX_KIND_WORDS) downTo 1).firstNotNullOfOrNull { size ->
            val last = words.takeLast(size)
            kind(last.joinToString(" "))?.let { last to it }
        } ?: return null
        val checks = checks(words.dropLast(kindWords.size)) ?: return null

        val (sameKind, others) = owned.partition { kind.has(it) || (it.subcategory == null && it.nameWords().takeLast(kindWords.size) == kindWords) }
        val found = sameKind.filter { piece -> checks.all { it.says(piece, piece.nameWords()) } }
        // A description may say "leather" where no tag does, and a "rain jacket" may be filed under raincoats: then it
        // isn't sure that there is none.
        val maybe = found.isEmpty() &&
            (
                others.any { it.nameWords().takeLast(kindWords.size) == kindWords } ||
                    sameKind.any { piece ->
                        val text = stems(listOfNotNull(piece.item.semanticDescription, piece.item.imageCaption).joinToString(" ")).map(::oneSpelling)
                        checks.isNotEmpty() && checks.all { it.says(piece, piece.nameWords() + text) }
                    }
                )
        return found.takeUnless { maybe }
    }

    /** One color or material that was named, in [words]. */
    private class Check(val words: List<String>, val colors: Set<String>, val materials: Set<String>) {
        fun says(piece: ClothingItemDetail, text: List<String>) = piece.colors.any { it.name in colors } ||
            piece.materials.any { it.name in materials } ||
            // "Faux leather" in a name is no leather.
            text.windowed(words.size).withIndex().any { (at, said) -> said == words && (words == FAUX_LEATHER || text.getOrNull(at - 1) != "faux") }
    }

    /** Null when one of [described] is no color or material. Names of two words go first: "royal blue" is one color. */
    private suspend fun checks(described: List<String>): List<Check>? {
        val colors = lookupDao.getAllColors()
        val materials = lookupDao.getMaterials().first().map { it.name }.filter { it != "Other" }
        val checks = mutableListOf<Check>()
        var at = 0
        while (at < described.size) {
            val check = listOf(2, 1).filter { at + it <= described.size }.firstNotNullOfOrNull { size ->
                val said = described.subList(at, at + size)
                fun String.words() = stems(this).map(::oneSpelling)
                // "Blue" is every blue, "royal" alone is no color.
                val named = colors.filter { it.name.words() == said || it.name.words().takeLast(1) == said || it.basicTerm.words() == said }
                val made = materials.filter { it.words() == said }
                Check(said, named.map { it.name }.toSet(), made.toSet()).takeIf { named.isNotEmpty() || made.isNotEmpty() }
            } ?: return null
            checks += check
            at += check.words.size
        }
        return checks
    }

    private class Kind(val category: String? = null, val subcategories: Set<String> = emptySet()) {
        fun has(piece: ClothingItemDetail) =
            (category != null && piece.category?.name == category) || piece.subcategory?.name in subcategories
    }

    private suspend fun kind(words: String): Kind? {
        val categories = lookupDao.getCategories().first()
        categories.firstOrNull { saysName(words, it.name) }?.let { return Kind(it.name) }
        val subcategories = categories.flatMap { lookupDao.getSubcategories(it.id).first() }.map { it.name }.filter { saysName(words, it) }
        val also = SAME_KIND[words]
        return if (subcategories.isEmpty()) also else Kind(subcategories = subcategories.toSet() + also?.subcategories.orEmpty())
    }

    private fun ClothingItemDetail.nameWords(): List<String> = stems(item.name).map(::oneSpelling)

    private fun oneSpelling(word: String) = if (word == "grey") "gray" else word

    private companion object {
        const val MAX_KIND_WORDS = 3
        val FAUX_LEATHER = listOf("faux", "leather")

        /** Everyday words, in the singular, that mean exactly these. A wider one ("sportswear") would show the wrong clothes. */
        val SAME_KIND = mapOf(
            "shoe" to Kind("Footwear"),
            "handbag" to Kind("Bags"),
            "purse" to Kind("Bags"),
            "pant" to Kind(subcategories = setOf("Trousers/Slacks", "Chinos", "Jeans", "Joggers/Sweatpants")),
            "tee" to Kind(subcategories = setOf("T-Shirt")),
            "jumper" to Kind(subcategories = setOf("Sweater")),
            "trainer" to Kind(subcategories = setOf("Sneakers")),
            // These are kinds themselves, with more of them elsewhere.
            "coat" to Kind(subcategories = setOf("Trench Coat", "Raincoat")),
            "jacket" to Kind(subcategories = setOf("Track Jacket")),
            "short" to Kind(subcategories = setOf("Athletic Shorts")),
            "bra" to Kind(subcategories = setOf("Sports Bra")),
        )
    }
}
