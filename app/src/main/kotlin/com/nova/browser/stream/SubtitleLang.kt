package com.nova.browser.stream

import com.nova.browser.R
import com.nova.browser.UiText

/**
 * Pure: guesses a subtitle's language from its URL (path/query/filename — never the host),
 * so the player can show a real name ("English", "Persian") instead of a generic label.
 * Side-loaded subtitles carry no metadata, so this is a best-effort heuristic; callers fall
 * back to a generic "Subtitle N" when [detect] returns null.
 */
object SubtitleLang {

    /** A detected language: BCP-47 [code] for the track tag, human [label] for display. */
    data class Detected(val code: String, val label: String)

    private data class Lang(val code: String, val labelRes: Int, val tokens: List<String>)

    // Tokens are matched whole (between non-alphanumerics), lowercased — so "es" matches a
    // bare "es" segment but never the "es" inside "files".
    private val LANGS = listOf(
        Lang("en", R.string.lang_english, listOf("en", "eng", "english")),
        Lang("fa", R.string.lang_persian, listOf("fa", "far", "fas", "persian", "farsi", "pes")),
        Lang("ar", R.string.lang_arabic, listOf("ar", "ara", "arabic")),
        Lang("fr", R.string.lang_french, listOf("fr", "fra", "fre", "french")),
        Lang("es", R.string.lang_spanish, listOf("es", "spa", "spanish", "espanol")),
        Lang("de", R.string.lang_german, listOf("de", "deu", "ger", "german")),
        Lang("it", R.string.lang_italian, listOf("it", "ita", "italian")),
        Lang("tr", R.string.lang_turkish, listOf("tr", "tur", "turkish")),
        Lang("ru", R.string.lang_russian, listOf("ru", "rus", "russian")),
        Lang("pt", R.string.lang_portuguese, listOf("pt", "por", "portuguese")),
        Lang("hi", R.string.lang_hindi, listOf("hi", "hin", "hindi")),
        Lang("zh", R.string.lang_chinese, listOf("zh", "zho", "chinese")),
        Lang("ja", R.string.lang_japanese, listOf("ja", "jpn", "japanese")),
        Lang("ko", R.string.lang_korean, listOf("ko", "kor", "korean"))
    )

    fun detect(url: String): Detected? {
        // Path + query only — drop the scheme://host so a host like "en.cdn.com" isn't misread.
        val tail = url.substringAfter("://", "").substringAfter('/', "").ifEmpty { url }
        val tokens = tail.lowercase().split(Regex("[^a-z0-9]+")).filterTo(HashSet()) { it.isNotEmpty() }
        return LANGS.firstOrNull { lang -> lang.tokens.any { it in tokens } }
            ?.let { Detected(it.code, UiText.get(it.labelRes)) }
    }
}
