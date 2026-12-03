package com.ipvio.stream

/**
 * T-099: the language versions of every movie and series that exists in more than one language ([LangMergeLogic.versions]),
 * for the current list. Built once per list in the background (MainActivity). Lists show one version per title
 * ([LangMergeLogic.merge]); the detail page and the language filter of Movies/Series reach the others through this index.
 */
object LangVersions {
    @Volatile private var index: Map<String, List<Item>> = emptyMap()
    @Volatile private var builtFor: List<Item>? = null

    /** Call off the main thread. Does nothing when the index was already built for this list object. */
    fun build(all: List<Item>) {
        if (builtFor === all) return
        val vod = all.filter { it.kind != Kind.LIVE }
        index = LangMergeLogic.versions(vod, { it.mk }, { it.lang })
        builtFor = all
    }

    /** Languages preferred for the shown version: the app language. */
    fun pref(): List<String> = LangMergeLogic.pref(Lang.code())

    /** Merges the language versions of a list for display (one entry per title, see [LangMergeLogic.merge]). */
    fun merge(list: List<Item>): List<Item> = LangMergeLogic.merge(list, { it.mk }, { it.lang }, pref())

    /** The same title in the other languages (not [i]'s language), one entry per language. */
    fun others(i: Item): List<Item> = index[i.mk]?.filter { it.lang != i.lang } ?: emptyList()

    /** The version of [i] in [lang], or null when there is none. */
    fun inLang(i: Item, lang: String): Item? = if (i.lang == lang) i else index[i.mk]?.firstOrNull { it.lang == lang }

    /** Every language [i] exists in (its own when it has no other version). */
    fun langsOf(i: Item): List<String> = index[i.mk]?.map { it.lang } ?: listOf(i.lang)
}
