/**
 * Metrolist Project (C) 2026
 * Licensed under GPL-3.0 | See git history for contributors
 */

package com.jay.glossy.extensions

private val COMBINING_DIACRITICAL_MARKS_REGEX = "\\p{Mn}+".toRegex()

// Lowercase precomposed Latin characters and their diacritic-free spelling.
// Kept aligned so normalizeForSearch can fold accents without java.text.Normalizer.
private const val DIACRITIC_FOLD_SOURCE =
    "àáâãäåçèéêëìíîïñòóôõöùúûüýÿāăąćĉċčďēĕėęěĝğġģĥĩīĭįĵķĺļľńņňōŏőŕŗřśŝşšţťũūŭůűųŵŷźżžơưǎǐǒǔǖǘǚǜǟǡǣǧǩǫǭǯǰǵǹǻǽǿȁȃȅȇȉȋȍȏȑȓȕȗșțȟȧȩȫȭȯȱȳḁḃḅḇḉḋḍḏḑḓḕḗḙḛḝḟḡḣḥḧḩḫḭḯḱḳḵḷḹḻḽḿṁṃṅṇṉṋṍṏṑṓṕṗṙṛṝṟṡṣṥṧṩṫṭṯṱṳṵṷṹṻṽṿẁẃẅẇẉẋẍẏẑẓẕẖẗẘẙẛạảấầẩẫậắằẳẵặẹẻẽếềểễệỉịọỏốồổỗộớờởỡợụủứừửữựỳỵỷỹ"

private const val DIACRITIC_FOLD_TARGET =
    "aaaaaaceeeeiiiinooooouuuuyyaaaccccdeeeeegggghiiiijklllnnnooorrrssssttuuuuuuwyzzzouaiouuuuuaaægkooʒjgnaæøaaeeiioorruusthaeooooyabbbcdddddeeeeefghhhhhiikkkllllmmmnnnnoooopprrrrsssssttttuuuuuvvwwwwwxxyzzzhtwyſaaaaaaaaaaaaeeeeeeeeiioooooooooooouuuuuuuyyyy"

private val DIACRITIC_FOLDS: Map<Char, Char> =
    DIACRITIC_FOLD_SOURCE.zip(DIACRITIC_FOLD_TARGET).toMap()

fun String.normalizeForSearch(): String =
    trim()
        .lowercase()
        .map { char -> DIACRITIC_FOLDS[char] ?: char }
        .joinToString("")
        .replace(COMBINING_DIACRITICAL_MARKS_REGEX, "")

fun matchesNormalizedQuery(normalizedQuery: String, vararg values: String?): Boolean {
    val q = normalizedQuery.trim()
    if (q.isBlank()) return true
    return values.any { value ->
        value?.normalizeForSearch()?.contains(q) == true
    }
}
