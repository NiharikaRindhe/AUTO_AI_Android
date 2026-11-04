package com.vega.actions

/**
 * Turns a spoken destination into the form Maps finds. Maps navigates to its top match, and for
 * "the railway station of Pune" that is the city itself; "Pune railway station" finds the station.
 */
object PlaceName {
    // Generic place types only, so names like "Gateway of India" or "Statue of Unity" stay as they are.
    private const val KIND =
        """(?:main\s+|central\s+|city\s+)?(?:railway station|train station|railway junction|station|bus stand|bus station|bus depot|""" +
            """st stand|airport|metro station|hospital|civil hospital|university|college|police station|court|district court|""" +
            """collector office|municipal corporation|zoo|stadium|market|mall|temple|museum|fort|lake|beach|bus terminal)"""

    private val ARTICLE = Regex("""^(?:the|a|an)\s+""", RegexOption.IGNORE_CASE)
    private val KIND_OF_CITY = Regex("""($KIND)\s+(?:of|in|at)\s+(?:the\s+)?(.+)""", RegexOption.IGNORE_CASE)

    fun tidy(spoken: String): String {
        val place = spoken.trim().replace(ARTICLE, "")
        val m = KIND_OF_CITY.matchEntire(place) ?: return place
        return "${m.groupValues[2].replaceFirstChar { it.uppercase() }} ${m.groupValues[1]}"
    }
}
