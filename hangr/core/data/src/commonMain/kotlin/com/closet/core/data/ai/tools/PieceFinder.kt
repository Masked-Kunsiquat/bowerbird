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
            ?: owned.filter { words.size > 1 && it.nameWords().containsAll(words) }.ifEmpty { called }.ifEmpty { null }
    }

    private suspend fun ofAKind(words: List<String>, owned: List<ClothingItemDetail>): List<ClothingItemDetail>? {
        // The kind comes last: "navy tank top", "black dress shoes".
        val (kindWords, kind) = (minOf(words.size, MAX_KIND_WORDS) downTo 1).firstNotNullOfOrNull { size ->
            val last = words.takeLast(size)
            kind(last.joinToString(" "))?.let { last to it }
        } ?: return null

        val colors = lookupDao.getAllColors()
        val materials = lookupDao.getMaterials().first().map { it.name }
        val described = words.dropLast(kindWords.size)
        val checks: List<(ClothingItemDetail) -> Boolean> = described.map { word ->
            val colorNames = colors
                .filter { word in stems(it.name).map(::oneSpelling) || oneSpelling(it.basicTerm.lowercase()) == word }
                .map { it.name }.toSet()
            val materialNames = materials.filter { word in stems(it) }.toSet()
            if (colorNames.isEmpty() && materialNames.isEmpty()) return null
            { piece ->
                piece.colors.any { it.name in colorNames } || piece.materials.any { it.name in materialNames } || word in piece.nameWords()
            }
        }
        val sameKind = owned.filter { kind.has(it) || it.nameWords().takeLast(kindWords.size) == kindWords }
        val found = sameKind.filter { piece -> checks.all { it(piece) } }
        // A description may say "leather" where no tag does: then it isn't sure that there is none.
        val maybe = found.isEmpty() && sameKind.any { piece ->
            val text = stems(listOfNotNull(piece.item.semanticDescription, piece.item.imageCaption).joinToString(" ")).map(::oneSpelling)
            described.isNotEmpty() && described.all { it in text || it in piece.nameWords() }
        }
        return found.takeUnless { maybe }
    }

    private class Kind(val category: String? = null, val subcategories: Set<String> = emptySet()) {
        fun has(piece: ClothingItemDetail) =
            (category != null && piece.category?.name == category) || piece.subcategory?.name in subcategories
    }

    private suspend fun kind(words: String): Kind? {
        val categories = lookupDao.getCategories().first()
        categories.firstOrNull { saysName(words, it.name) }?.let { return Kind(it.name) }
        val subcategories = categories.flatMap { lookupDao.getSubcategories(it.id).first() }.map { it.name }
        subcategories.filter { saysName(words, it) }.ifEmpty { null }?.let { return Kind(subcategories = it.toSet()) }
        return SAME_KIND[words]
    }

    private fun ClothingItemDetail.nameWords(): List<String> = stems(item.name).map(::oneSpelling)

    private fun oneSpelling(word: String) = if (word == "grey") "gray" else word

    private companion object {
        const val MAX_KIND_WORDS = 3

        /** Everyday words, in the singular, that mean exactly these. A wider one ("sportswear") would show the wrong clothes. */
        val SAME_KIND = mapOf(
            "shoe" to Kind("Footwear"),
            "handbag" to Kind("Bags"),
            "purse" to Kind("Bags"),
            "pant" to Kind(subcategories = setOf("Trousers/Slacks", "Chinos", "Jeans", "Joggers/Sweatpants")),
            "tee" to Kind(subcategories = setOf("T-Shirt")),
            "jumper" to Kind(subcategories = setOf("Sweater")),
            "trainer" to Kind(subcategories = setOf("Sneakers")),
        )
    }
}
