package com.lattice.core.data.tokens

/** A name in the texts that belongs to nobody yet, and the first place it has in each text that holds it. */
data class NewName(val name: String, val places: List<NewNamePlace>)

/** In the text at [text] in the list, from [start] until [end]. */
data class NewNamePlace(val text: Int, val start: Int, val end: Int)

/**
 * The names in [texts] that nobody was added for (#419), the most written first. Plain rules, so it works on every phone:
 * a word with a capital that isn't mostly written without one, in at least [least] texts, and with a clue that it is a
 * person ("told Tomas", "Tomas and I", "Aunt Carol"). "Mom" and the like need neither the capital nor the clue.
 *
 * It offers, and never decides: a pet or an app gets through now and then. [isKnown] says which names, in lowercase, are
 * somebody's already or were turned down.
 */
fun newNames(texts: List<String>, least: Int = 3, isKnown: (String) -> Boolean): List<NewName> {
    val words = texts.map(::wordsOf)
    val lowercase = HashMap<String, Int>()
    for (i in texts.indices) for (w in words[i]) if (texts[i][w.start].isLowerCase()) lowercase.increase(texts[i].substring(w.start, w.end))

    val seen = LinkedHashMap<String, Seen>()
    for (i in texts.indices) {
        for (found in namesIn(texts[i], words[i], lowercase)) {
            // Only where the one added for it is found again, so that there is something to link.
            if (!canBeLinked(texts[i], found.start, texts[i].substring(found.start, found.end))) continue
            // "Her Aunt Carol" is hers, and a nickname isn't looked for there. In "I told her Tomas called" it is still Tomas.
            if (found.name.substringBefore(' ') in RELATIVES && isNotMine(texts[i], found.start)) continue
            seen.getOrPut(found.name) { Seen() }.add(NewNamePlace(i, found.start, found.end), found)
        }
    }
    return seen.entries
        .filter { (name, s) -> s.places.size >= least && !isKnown(name.lowercase()) && s.isProbablySomeone(name, lowercase[name.lowercase()] ?: 0) }
        .map { (name, s) -> NewName(name, s.places) }
        .sortedWith(compareBy({ -it.places.size }, { it.name }))
}

private fun HashMap<String, Int>.increase(key: String) {
    this[key] = (this[key] ?: 0) + 1
}

private class Seen {
    val places = mutableListOf<NewNamePlace>()
    private var insideSentence = 0
    private var person = 0
    private var place = 0

    fun add(at: NewNamePlace, found: Found) {
        if (places.lastOrNull()?.text != at.text) places += at
        if (!found.startsSentence) insideSentence++
        person += found.person
        if (found.place) place++
    }

    fun isProbablySomeone(name: String, asWord: Int): Boolean = when {
        name.lowercase() in FAMILY -> true

        // Only ever the first word of a sentence: it takes a clear clue, and no such word.
        insideSentence == 0 -> asWord == 0 && name !in ALSO_WORDS && person >= CLEAR

        name in ALSO_WORDS && insideSentence < 2 -> false

        asWord >= maxOf(2, insideSentence) -> false

        else -> person >= CLEAR && person > place
    }
}

private const val CLEAR = 2

private class Word(val start: Int, val end: Int)

private class Found(val name: String, val start: Int, val end: Int, val startsSentence: Boolean, val person: Int, val place: Boolean)

/** The words outside tokens and links. "O'Neil" and "Jean-Luc" are one; "I've" and "Mira's" end at their mark. */
private fun wordsOf(text: String): List<Word> {
    val tokens = TokenParser.scan(text)
    val words = mutableListOf<Word>()
    var nextToken = 0
    var at = 0
    while (at < text.length) {
        while (nextToken < tokens.size && tokens[nextToken].endExclusive <= at) nextToken++
        val token = tokens.getOrNull(nextToken)
        if (token != null && at >= token.start) {
            at = token.endExclusive
            continue
        }
        if (!text[at].isLetter()) {
            at++
            continue
        }
        val start = at
        while (at < text.length && (text[at].isLetterOrDigit() || text[at].category in MARKS || joins(text, start, at))) at++
        val before = text.getOrNull(start - 1)
        val after = text.getOrNull(at)
        // Part of a link, a file or a mail address.
        val inOther = (before != null && before in "@/_.\\" && text.getOrNull(start - 2)?.isWhitespace() == false) ||
            (after != null && after in "@/_.\\" && text.getOrNull(at + 1)?.isLetterOrDigit() == true)
        if (!inOther) words += Word(start, at)
    }
    return words
}

private fun joins(text: String, start: Int, at: Int): Boolean = when (text[at]) {
    '-' -> text[start].isUpperCase() && text.getOrNull(at + 1)?.isUpperCase() == true && text.getOrNull(at + 2)?.isLowerCase() == true
    '\'', '’' -> at == start + 1 && text[start].isUpperCase() && text.getOrNull(at + 1)?.isUpperCase() == true
    else -> false
}

private fun namesIn(text: String, words: List<Word>, lowercase: Map<String, Int>): List<Found> {
    val found = mutableListOf<Found>()
    var i = 0
    while (i < words.size) {
        val first = text.substring(words[i].start, words[i].end)
        // "Grandma Rose" is a name of two words, below; "Mom Smith" is somebody's, but not the writer's mom.
        val next = words.getOrNull(i + 1)?.takeIf { isSameName(text, words[i], it) }?.let { text.substring(it.start, it.end) }
        val hasLastName = next != null && next !in DAYS && next.lowercase() !in FAMILY
        if (first.lowercase() in FAMILY && !(hasLastName && first in TITLES)) {
            if (!hasLastName && !isNotMine(text, words[i].start) && !isCapitals(first)) {
                found +=
                    Found(first.lowercase().replaceFirstChar { it.uppercaseChar() }, words[i].start, words[i].end, startsSentence = false, CLEAR, place = false)
            }
            i++
            continue
        }
        if (!isCapitalized(first)) {
            i++
            continue
        }
        var last = i
        while (last + 1 < words.size && isSameName(text, words[last], words[last + 1])) last++
        var startsSentence = startsSentence(text, words[i].start)
        // "Saw Priya": a sentence's first word is that word when it is known without its capital.
        val word = first.lowercase()
        val isThatWord = word in lowercase || first in ALSO_WORDS || word in CLUES_BEFORE || word in HALF_CLUES_BEFORE || word in PLACES_BEFORE
        if (startsSentence && last > i && first !in TITLES && isThatWord) {
            i++
            startsSentence = false
            // "Her Mom": read again from "Mom", which has rules of its own.
            if (text.substring(words[i].start, words[i].end).lowercase() in FAMILY) continue
        }
        val start = words[i].start
        val end = words[last].end
        val name = text.substring(start, end)
        val firstWord = text.substring(start, words[i].end)
        if (firstWord !in DAYS && firstWord !in NOBODY && name !in NOBODY) {
            val before = words.getOrNull(i - 1)?.takeIf { text.isOneSpace(it.end, start) }?.let { text.substring(it.start, it.end).lowercase() }
            val after = words.getOrNull(last + 1)?.takeIf { text.isOneSpace(end, it.start) }?.let { text.substring(it.start, it.end).lowercase() }
            val withMe = text.startsWith(" and I ", end) || text.startsWith("I and ", start - "I and ".length)
            val possessive = text.getOrNull(end)?.let { it in "'’" } == true && text.getOrNull(end + 1) == 's'
            val person = when {
                before in CLUES_BEFORE || after in CLUES_AFTER || withMe || (firstWord in TITLES && last > i) -> CLEAR
                possessive || before in HALF_CLUES_BEFORE -> 1
                else -> 0
            }
            found += Found(name, start, end, startsSentence, person, place = before in PLACES_BEFORE)
        }
        i = last + 1
    }
    return found
}

/** "Sam Lee", "Mr. Alvarez": the next word belongs to the same name. */
private fun isSameName(text: String, word: Word, next: Word): Boolean {
    if (!isCapitalized(text.substring(next.start, next.end))) return false
    return text.isOneSpace(word.end, next.start) ||
        (text.startsWith(". ", word.end) && next.start == word.end + 2 && text.substring(word.start, word.end) in SHORT_TITLES)
}

private fun String.isOneSpace(from: Int, until: Int) = until == from + 1 && this[from] == ' '

private fun isCapitalized(word: String) = word.length > 1 && word[0].isUpperCase() && !isCapitals(word)

private fun isCapitals(word: String) = word.length > 1 && word.none { it.isLowerCase() }

private fun startsSentence(text: String, at: Int): Boolean {
    var before = at - 1
    while (before >= 0 && text[before] != '\n' && (text[before].isWhitespace() || text[before] in "\"“”'‘’(*-•–—")) before--
    return before < 0 || text[before] in ".!?:…\n"
}

/** What many write without a capital, and as a name. */
internal val FAMILY = setOf("mom", "mum", "mama", "mommy", "mummy", "dad", "daddy", "papa", "grandma", "grandpa", "granny", "nana", "nan", "gran")
private val RELATIVES = setOf("Aunt", "Uncle", "Auntie", "Cousin", "Grandma", "Grandpa")

/** Written with a period, which ends no sentence. In "Called Grandma. She was tired" it does. */
private val SHORT_TITLES = setOf("Mr", "Mrs", "Ms", "Mx", "Dr", "Prof")
private val TITLES = RELATIVES + SHORT_TITLES + "Coach"

/** Languages, peoples, holidays, the best known apps and the like: capitals that are nobody's name. */
private val NOBODY = setOf("English", "Spanish", "French", "German", "Italian", "Portuguese", "Japanese", "Chinese", "Korean", "Dutch", "Russian") +
    setOf("Arabic", "Hindi", "American", "British", "Mexican", "Irish", "Indian", "God", "Jesus", "Lord", "Bible") +
    setOf("Christmas", "Easter", "Halloween", "Thanksgiving", "Hanukkah", "Ramadan", "Diwali", "Eid") +
    setOf("Google", "Gmail", "YouTube", "Netflix", "Spotify", "Instagram", "Facebook", "WhatsApp", "Amazon", "Uber", "Zoom", "Slack") +
    setOf("Covid", "Ibuprofen", "Tylenol", "Vet", "Doctor", "Dentist")

private val CLUES_BEFORE = setOf("met", "told", "asked", "texted", "hugged", "thanked", "visited", "helped", "miss", "missed")

/** Also said of things: "fought with Zoom". */
private val HALF_CLUES_BEFORE = setOf("with", "saw", "called")
private val CLUES_AFTER = setOf("said", "says", "called", "came", "texted", "told", "asked", "wants", "thinks", "loves", "hates", "helped") +
    setOf("cooked", "brought", "laughed", "cried", "smiled", "invited")
private val PLACES_BEFORE = setOf("in", "at", "near", "around", "through", "the")
