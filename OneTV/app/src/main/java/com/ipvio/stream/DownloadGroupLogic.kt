package com.ipvio.stream

/**
 * T-085: the Downloads page shows one row per series (its episodes open below it) and one row per movie.
 * Episodes are recognised by their title "Name S<season>E<episode>" (see [DownloadLogic.episodeItem]). Pure, no Android.
 */
object DownloadGroupLogic {
    private val EPISODE = Regex("""^(.+?) S(\d+)E(\d+)$""")

    /** Series name of an episode title, or null for a movie. */
    fun seriesName(title: String): String? = EPISODE.find(title)?.groupValues?.get(1)

    /** Season and episode as one number for sorting (movies sort as 0). */
    fun order(title: String): Int {
        val m = EPISODE.find(title) ?: return 0
        return m.groupValues[2].toInt() * 10_000 + m.groupValues[3].toInt()
    }

    /** Groups by series name (episodes) or by title (movies), in the order of the first occurrence. */
    fun <T> group(items: List<T>, titleOf: (T) -> String): List<Pair<String, List<T>>> {
        val map = LinkedHashMap<String, MutableList<T>>()
        for (i in items) map.getOrPut(seriesName(titleOf(i)) ?: titleOf(i)) { mutableListOf() }.add(i)
        return map.map { it.key to it.value.toList() }
    }
}
