package de.hannes.tvhome.content

/**
 * Builds the Android-TV-style rows "Fortsetzen" and "Für dich empfohlen" from the providers' own
 * rows (pure, unit tested). Android TV's system "Watch Next" row cannot be read by a normal app
 * (needs a privileged permission), so these rows come from the providers configured in TV Home.
 */
object RowMixer {
    const val CONTINUE = "mix:continue"
    const val FOR_YOU = "mix:foryou"
    private val continueKinds = listOf("resume", "ondeck", "nextup")
    private val forYouKinds = listOf("suggestions", "followed", "live", "subs", "recommended", "latest", "recent", "popular", "top", "recshorts")

    private fun kind(key: String) = key.substringAfter(':')
    private fun source(key: String) = key.substringBefore(':')

    fun mix(rows: List<ContentRow>, kinds: List<String>, limit: Int): List<ContentItem> {
        // per source: its matching rows in the order of `kinds`, concatenated
        val perSource = rows.filter { kind(it.key) in kinds }
            .groupBy { source(it.key) }
            .map { (_, rs) -> rs.sortedBy { kinds.indexOf(kind(it.key)) }.flatMap { it.items } }
        // round robin across sources so no provider fills the row alone
        val out = LinkedHashMap<String, ContentItem>()
        var i = 0
        while (out.size < limit && perSource.any { i < it.size }) {
            for (list in perSource) if (i < list.size && out.size < limit) out.putIfAbsent(list[i].id, list[i])
            i++
        }
        return out.values.toList()
    }

    /** Rows to show: optional mixed rows first, then (optionally) the providers' own rows. */
    fun arrange(rows: List<ContentRow>, continueRow: Boolean, forYouRow: Boolean, providerRows: Boolean,
                limit: Int = 20): List<ContentRow> = buildList {
        if (continueRow) mix(rows, continueKinds, limit).takeIf { it.isNotEmpty() }?.let { add(ContentRow(CONTINUE, "Fortsetzen", it)) }
        if (forYouRow) mix(rows, forYouKinds, limit).takeIf { it.isNotEmpty() }?.let { add(ContentRow(FOR_YOU, "Für dich empfohlen", it)) }
        if (providerRows) addAll(rows)
    }
}
