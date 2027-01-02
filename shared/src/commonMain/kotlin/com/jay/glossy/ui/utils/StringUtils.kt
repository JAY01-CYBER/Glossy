/**
 * Metrolist Project (C) 2026
 * Licensed under GPL-3.0 | See git history for contributors
 */

package com.jay.glossy.ui.utils

fun numberFormatter(n: Int): String {
    val negative = n < 0
    val digits = if (negative) n.toString().removePrefix("-") else n.toString()
    val grouped =
        buildString {
            digits.forEachIndexed { index, char ->
                if (index > 0 && (digits.length - index) % 3 == 0) append('.')
                append(char)
            }
        }
    return if (negative) "-$grouped" else grouped
}
