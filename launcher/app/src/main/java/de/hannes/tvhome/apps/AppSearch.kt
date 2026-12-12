package de.hannes.tvhome.apps

import java.text.Normalizer

/** Pure search logic of the app menu (unit tested). */
object AppSearch {
    private val marks = Regex("\\p{Mn}+")
    private val spaces = Regex("\\s+")

    /** Lower case, accents removed ("Ä" → "a"), whitespace collapsed. */
    fun normalize(s: String): String =
        Normalizer.normalize(s.lowercase(), Normalizer.Form.NFD).replace(marks, "").replace(spaces, " ").trim()

    fun matches(label: String, pkg: String, query: String): Boolean {
        val q = normalize(query)
        return q.isEmpty() || normalize(label).contains(q) || pkg.lowercase().contains(q)
    }

    /**
     * Picks the search text for a voice result. Speech often adds words ("YouTube öffnen"), so an
     * app also matches when its whole name occurs in the spoken phrase. Returns the app label of
     * the first hit, else the first spoken alternative, else null.
     */
    fun fromSpeech(results: List<String>, labels: List<String>): String? {
        for (r in results) {
            val spoken = normalize(r)
            if (spoken.isEmpty()) continue
            labels.firstOrNull { val l = normalize(it); l.contains(spoken) || (l.length >= 3 && spoken.contains(l)) }
                ?.let { return it }
        }
        return results.firstOrNull { it.isNotBlank() }?.trim()
    }
}
