package com.ipvio.stream

import java.net.URLDecoder
import java.net.URLEncoder

/**
 * T-086: the app's own list of finished downloads. The download engine can lose finished downloads after a restart, so the
 * app keeps title, address and size itself and shows them until the user deletes them. Pure, no Android imports.
 * One line per download: id, bytes, address and title (tab-separated, address and title URL-encoded).
 */
object DoneListLogic {
    data class Item(val id: String, val title: String, val uri: String, val bytes: Long)

    private fun enc(s: String) = URLEncoder.encode(s, "UTF-8")
    private fun dec(s: String) = URLDecoder.decode(s, "UTF-8")

    fun encode(list: List<Item>): String =
        list.joinToString("\n") { listOf(it.id, it.bytes.toString(), enc(it.uri), enc(it.title)).joinToString("\t") }

    fun decode(text: String?): List<Item> {
        if (text.isNullOrBlank()) return emptyList()
        return text.lines().mapNotNull { line ->
            val p = line.split('\t')
            if (p.size != 4 || p[0].isEmpty()) null
            else runCatching { Item(p[0], dec(p[3]), dec(p[2]), p[1].toLongOrNull() ?: 0L) }.getOrNull()
        }
    }

    /** Adds [item]; an entry with the same id is replaced. */
    fun add(list: List<Item>, item: Item): List<Item> = list.filter { it.id != item.id } + item

    fun remove(list: List<Item>, id: String): List<Item> = list.filter { it.id != id }

    /** Entries that the engine does not know (anymore). */
    fun missingFrom(list: List<Item>, engineIds: Set<String>): List<Item> = list.filter { it.id !in engineIds }
}
