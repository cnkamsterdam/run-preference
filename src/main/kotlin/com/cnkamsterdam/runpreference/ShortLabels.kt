package com.cnkamsterdam.runpreference

private const val MAX_WORDS = 3
private val WORD = Regex("""\p{Lu}+(?!\p{Ll})|\p{Lu}?\p{Ll}+|\p{Lo}+|\d+""")

/**
 * Returns a short label for each name: its initials when those are unique in [names], otherwise the full name.
 */
internal fun shortLabels(names: List<String>): List<String> {
    val initials = names.map(::initials)
    return names.mapIndexed { index, name ->
        initials[index]?.takeIf { label -> initials.count { it == label } == 1 } ?: name
    }
}

private fun initials(name: String): String? {
    val words = WORD.findAll(name).map { it.value }.take(MAX_WORDS).toList()
    return when (words.size) {
        0 -> null
        1 -> words.single().take(2).replaceFirstChar(Char::uppercase)
        else -> words.joinToString("") { if (it[0].isDigit()) it else it.take(1).uppercase() }
    }
}
