package com.jay.glossy.eq.data

/**
 * Pure path, index and ranking helpers for the GitHub-backed AutoEq catalog.
 * Network access, disk cache and logging stay in the app repository.
 */

data class AutoEqPath(
    val source: String,
    val headphoneName: String,
    val formDirectory: String,
    val form: String,
    val rigFromDirectory: String,
)

/**
 * Parses a tree path shaped like
 * `results/{source}/{formRig}/{headphoneName}/{headphoneName} ParametricEQ.txt`.
 */
fun parseAutoEqPath(path: String): AutoEqPath? {
    val parts = path.split("/")
    if (parts.size < 5) return null
    val formRigDir = parts[2]
    val (rigFromDir, parsedForm) = parseAutoEqFormAndRig(formRigDir)
    return AutoEqPath(
        source = parts[1],
        headphoneName = parts[3],
        formDirectory = formRigDir,
        form = parsedForm,
        rigFromDirectory = rigFromDir,
    )
}

fun buildAutoEqEntry(path: AutoEqPath, rigFromIndex: String? = null): Entry =
    Entry(
        label = path.headphoneName,
        form = path.form,
        rig = resolveAutoEqRig(path.rigFromDirectory, rigFromIndex, path.source),
        source = path.source,
        formDirectory = path.formDirectory,
    )

fun resolveAutoEqRig(rigFromDirectory: String, rigFromIndex: String?, source: String): String {
    if (rigFromDirectory != "unknown" && rigFromDirectory.isNotBlank()) {
        return rigFromDirectory
    }
    if (rigFromIndex != null && rigFromIndex != "unknown") {
        return rigFromIndex
    }
    return when (source) {
        "Headphone.com Legacy", "Innerfidelity" -> "HMS II.3"
        else -> "unknown"
    }
}

fun parseAutoEqFormAndRig(formRig: String): Pair<String, String> {
    val formKeywords = listOf("in-ear", "over-ear", "earbud")
    val foundForm = formKeywords.firstOrNull { formRig.contains(it, ignoreCase = true) } ?: "unknown"
    val rig = formRig.replace(foundForm, "", ignoreCase = true).trim()
    return Pair(rig.ifEmpty { "unknown" }, foundForm)
}

fun parseAutoEqNameIndex(content: String): Map<String, String> {
    val rigMap = mutableMapOf<String, String>()
    content.lines().drop(1).forEach { line ->
        val columns = line.split("\t")
        if (columns.size >= 5) {
            val name = columns[2].trim()
            val rig = columns[4].trim()
            if (name.isNotBlank() && rig.isNotBlank() && rig != "ignore") {
                rigMap[name] = rig
            }
        }
    }
    return rigMap
}

fun normalizeAutoEqModelName(modelName: String): String =
    modelName.replace(Regex("""\s*\([^)]*\)\s*"""), "").trim()

/**
 * Groups matching entries by normalized model name, ordered by relevance:
 * exact match, then prefix match, then substring match.
 */
fun searchAutoEqEntries(
    entries: List<Entry>,
    query: String,
    maxResults: Int = 100,
): Map<String, List<Entry>> {
    val lowerQuery = query.lowercase().trim()
    val filtered =
        if (lowerQuery.isBlank()) {
            entries
        } else {
            entries.filter { normalizeAutoEqModelName(it.label).lowercase().contains(lowerQuery) }
        }
    val grouped = filtered.groupBy { normalizeAutoEqModelName(it.label) }
    val sortedNames =
        grouped.keys
            .sortedWith(
                compareByDescending<String> { name ->
                    val lower = name.lowercase()
                    when {
                        lowerQuery.isEmpty() -> 0
                        lower == lowerQuery -> 2000
                        lower.startsWith(lowerQuery) -> 1000
                        else -> 100
                    }
                }.thenBy { it },
            ).take(maxResults)
    return sortedNames.associateWith { grouped.getValue(it) }
}

fun filterAutoEqVariants(entries: List<Entry>, modelName: String): List<Entry> {
    val normalizedSearch = normalizeAutoEqModelName(modelName)
    return entries.filter {
        normalizeAutoEqModelName(it.label).equals(normalizedSearch, ignoreCase = true)
    }
}

fun autoEqPathForEntry(entry: Entry): String =
    "results/${entry.source}/${entry.formDirectory}/${entry.label}/${entry.label} ParametricEQ.txt"
