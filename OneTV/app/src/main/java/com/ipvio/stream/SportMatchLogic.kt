package com.ipvio.stream

import java.text.Normalizer
import java.util.Locale

/**
 * T-101: matches a game of the Sports Hub (team names from ESPN, mostly English) with TV guide shows and channel names of the
 * playlist (often German or other languages). Pure logic, no Android imports, covered by JVM tests.
 *
 * Before, both team names had to appear as whole words, spelled as ESPN spells them. Shows such as
 * "1. FC Köln – Bayern München" did not match the game "FC Cologne – Bayern Munich", "Man Utd" did not match
 * "Manchester United", "Muenchen" did not match "München". Now:
 *  - text and names are folded the same way (accents, ß, ae/oe/ue),
 *  - each team also gets its core name without club words ("1. FC Köln" → "koln") and known other names
 *    (city names in other languages, common short forms),
 *  - a show at the same start time (within [SAME_START_SEC]) that names one team with a strong key is enough,
 *    because a team never plays two games at the same time.
 *
 * Only used for matching. The stored keys of favorite teams (`SportData.norm`) are not changed.
 */
object SportMatchLogic {
    /** Show start and game start this close together: one clearly named team is enough. */
    const val SAME_START_SEC = 20 * 60L

    private val RX_MARKS = Regex("\\p{M}+")
    private val RX_NONALNUM = Regex("[^a-z0-9 ]")
    private val RX_SPACES = Regex("\\s+")

    /** Lower case, ß → ss, accents removed, other signs → space, German ae/oe/ue folded (both sides the same way). */
    fun norm(s: String): String {
        val t = Normalizer.normalize(s.lowercase(Locale.ROOT).replace("ß", "ss"), Normalizer.Form.NFD).replace(RX_MARKS, "")
            .replace(RX_NONALNUM, " ").replace(RX_SPACES, " ").trim()
        return t.replace("ae", "a").replace("oe", "o").replace("ue", "u")
    }

    fun has(text: String, key: String): Boolean = key.isNotEmpty() && (" $text ").contains(" $key ")

    /** Club words and other parts of a name that say nothing about the team. */
    private val CLUB = setOf(
        "fc", "sc", "afc", "cf", "sv", "vfb", "vfl", "tsg", "fsv", "bsc", "ssv", "ac", "as", "ss", "us", "rc", "sk", "fk", "bk",
        "if", "cd", "ud", "sd", "ca", "cs", "kv", "krc", "rsc", "psv", "spvgg", "sg", "tsv", "fk", "nk", "hnk", "gnk", "ks",
        "club", "de", "da", "do", "del", "la", "le", "les", "the", "calcio", "futbol", "football", "fussball", "1899", "04", "05"
    )
    /** Words too common to name a team on their own. */
    private val GENERIC = setOf(
        "real", "city", "united", "borussia", "athletic", "atletico", "sporting", "inter", "new", "los", "san", "the",
        "eintracht", "union", "dynamo", "racing", "olympique", "rapid", "young", "boys", "stade", "royal", "national"
    )

    /** Other names of a city or a team (folded with [norm]); each group is one team or place. */
    private val ALIASES: List<Set<String>> = listOf(
        setOf("munich", "munchen", "monaco di baviera"), setOf("cologne", "koln", "colonia"), setOf("milan", "mailand", "milano"),
        setOf("rome", "rom", "roma"), setOf("naples", "neapel", "napoli"), setOf("turin", "torino"), setOf("florence", "florenz", "fiorentina"),
        setOf("genoa", "genua", "genova"), setOf("venice", "venedig", "venezia"), setOf("lisbon", "lissabon", "lisboa"),
        setOf("seville", "sevilla"), setOf("belgrade", "belgrad", "beograd"), setOf("prague", "prag", "praha"),
        setOf("vienna", "wien"), setOf("zurich", "zuerich"), setOf("geneva", "genf", "geneve"), setOf("moscow", "moskau", "moskva"),
        setOf("kyiv", "kiew", "kiev"), setOf("athens", "athen"), setOf("copenhagen", "kopenhagen", "kobenhavn"),
        setOf("brussels", "brussel", "bruxelles"), setOf("warsaw", "warschau", "warszawa"), setOf("bruges", "brugge"),
        setOf("gothenburg", "goteborg"), setOf("nuremberg", "nurnberg"), setOf("hanover", "hannover"),
        setOf("monchengladbach", "gladbach", "mgladbach"), setOf("dusseldorf", "fortuna dusseldorf"),
        setOf("manchester united", "man utd", "man united"), setOf("manchester city", "man city"),
        setOf("paris saint germain", "paris sg", "psg", "paris st germain"), setOf("tottenham hotspur", "tottenham", "spurs"),
        setOf("wolverhampton wanderers", "wolverhampton", "wolves"), setOf("brighton hove albion", "brighton"),
        setOf("west ham united", "west ham"), setOf("newcastle united", "newcastle"), setOf("nottingham forest", "nottingham"),
        setOf("internazionale", "inter milan", "inter mailand"), setOf("ac milan", "ac mailand"),
        setOf("borussia dortmund", "dortmund", "bvb"), setOf("bayer leverkusen", "leverkusen"), setOf("rb leipzig", "leipzig"),
        setOf("hamburger sv", "hamburg sv", "hsv"), setOf("eintracht frankfurt", "frankfurt"), setOf("vfb stuttgart", "stuttgart"),
        setOf("atletico madrid", "atletico de madrid", "atleti"), setOf("athletic club", "athletic bilbao", "bilbao"),
        setOf("red star belgrade", "crvena zvezda", "roter stern belgrad"), setOf("bayern munich", "bayern munchen", "fc bayern", "bayern"),
        setOf("olympique marseille", "marseille", "om"), setOf("olympique lyonnais", "olympique lyon", "lyon"),
        setOf("sporting cp", "sporting lissabon", "sporting lisbon"), setOf("benfica", "sl benfica", "benfica lissabon"),
        setOf("galatasaray", "galatasaray istanbul"), setOf("fenerbahce", "fenerbahce istanbul"), setOf("besiktas", "besiktas istanbul")
    ).map { g -> g.map { norm(it) }.toSet() }

    private val aliasOf: Map<String, Set<String>> = HashMap<String, Set<String>>().also { m ->
        for (g in ALIASES) for (a in g) m[a] = (m[a] ?: emptySet()) + g
    }

    /** Team name without club words and numbers ("1. FC Köln" → "koln"); empty when nothing meaningful is left. */
    fun core(name: String): String {
        val words = norm(name).split(" ").filter { it.isNotEmpty() && it !in CLUB && !it.all(Char::isDigit) }
        val c = words.joinToString(" ")
        return if (c.length >= 4 && c !in GENERIC) c else ""
    }

    /** Keys that clearly name the team: full and short name, core name and their other names. */
    fun strongKeys(name: String, short: String): List<String> {
        val base = listOf(norm(name), norm(short), core(name), core(short)).filter { it.length >= 3 && it !in GENERIC }
        val out = LinkedHashSet<String>(base)
        for (b in base) {
            aliasOf[b]?.let { out.addAll(it) }
            // A city inside the name ("bayern munich" → also "bayern munchen")
            for ((a, group) in aliasOf) if (a.length >= 4 && has(b, a)) for (o in group) out.add(b.replace(a, o))
        }
        return out.filter { it.length >= 3 }
    }

    /** All keys: the strong ones plus the first and the last word of the name when they are specific enough. */
    fun keys(name: String, short: String): List<String> {
        val out = LinkedHashSet(strongKeys(name, short))
        val words = norm(name).split(" ").filter { it.isNotEmpty() && it !in CLUB }
        words.lastOrNull()?.takeIf { it.length >= 5 && it !in GENERIC }?.let { out.add(it) }
        words.firstOrNull()?.takeIf { it.length >= 5 && it !in GENERIC }?.let { out.add(it) }
        return out.toList()
    }

    /** Both teams are named in the (normalized) [text]. */
    fun both(text: String, home: List<String>, away: List<String>): Boolean =
        home.any { has(text, it) } && away.any { has(text, it) }

    /**
     * Both teams named, or (show at the same start time, see [SAME_START_SEC]) one team named with a strong key.
     * [startDiffSec] = |show start − game start|; null when the time is not known (channel names).
     */
    fun matches(text: String, home: List<String>, away: List<String>, homeStrong: List<String>, awayStrong: List<String>, startDiffSec: Long?): Boolean {
        if (both(text, home, away)) return true
        if (startDiffSec == null || startDiffSec > SAME_START_SEC) return false
        return homeStrong.any { has(text, it) } || awayStrong.any { has(text, it) }
    }
}
