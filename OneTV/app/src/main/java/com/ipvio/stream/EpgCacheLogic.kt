package com.ipvio.stream

import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.InputStream
import java.io.OutputStream

/**
 * T-093: stored copy of the parsed XMLTV guide, so the TV guide is there right after a start and the guide file
 * (often tens of MB) is not downloaded and parsed again at every start. Before, [Xmltv.start] downloaded and parsed the
 * whole file 6 s after every start, on the same CPU and network as the first screens and the live stream.
 *
 * The file lives in the app's cache folder: Android may delete it at any time, and the app then loads the guide from the
 * network as before. No user data is in it. Pure logic (no Android), covered by EpgCacheLogicTest.
 */
object EpgCacheLogic {
    /** File name in the cache folder. */
    const val FILE = "xmltv_guide.bin"
    private const val MAGIC = 0x45504731   // "EPG1"
    const val VERSION = 1

    /** Guide data older than this is loaded again from the network (it holds shows from −1 h to +36 h). */
    const val MAX_AGE_MS = 12 * 3_600_000L

    /** What [Xmltv.start] does with the stored copy. */
    enum class Use {
        /** Stored copy is for these addresses and channels and is fresh: no download. */
        ONLY_CACHE,
        /** Stored copy is shown at once, then the guide is loaded from the network (old, or channels changed). */
        CACHE_THEN_NETWORK,
        /** No usable copy (other addresses, missing, damaged, or a reload asked for by the user). */
        NETWORK
    }

    class Data(
        val urlsKey: Long,
        val channelSig: Long,
        val savedAt: Long,
        val progs: Map<String, List<EpgEntry>>,
        val redirect: Map<String, String>,
        val byItem: Map<String, String>,
        val truncated: Boolean
    )

    /** Key of the guide addresses (order does not matter). */
    fun urlsKey(urls: List<String>): Long {
        var h = 1125899906842597L
        for (u in urls.map { it.trim() }.distinct().sorted()) for (ch in u) h = 31 * h + ch.code
        return h
    }

    /** Key of the live channels the guide is wanted for (ID, name, tvg-id); a different set means matching again. */
    fun channelSig(chans: List<EpgMatchLogic.Channel>): Long {
        var h = 1125899906842597L
        val parts = chans.map { it.id + "\u0001" + it.name + "\u0001" + (it.tvgId?.lowercase() ?: "") + "\u0001" + (it.lang ?: "") }.sorted()
        for (p in parts) for (ch in p) h = 31 * h + ch.code
        return h * 31 + chans.size
    }

    /** [header] = (addresses key, channels key, save time) from [readHeader], null if there is no stored copy. */
    fun decide(header: Triple<Long, Long, Long>?, urlsKey: Long, channelSig: Long, nowMs: Long, force: Boolean): Use {
        if (force || header == null || header.first != urlsKey) return Use.NETWORK
        val age = nowMs - header.third
        if (age < 0 || age >= MAX_AGE_MS) return Use.CACHE_THEN_NETWORK
        return if (header.second == channelSig) Use.ONLY_CACHE else Use.CACHE_THEN_NETWORK
    }

    // ------------------------------------------------------------------------------------------------------------ file

    fun write(out: OutputStream, d: Data) {
        val o = DataOutputStream(out)
        o.writeInt(MAGIC); o.writeInt(VERSION)
        o.writeLong(d.urlsKey); o.writeLong(d.channelSig); o.writeLong(d.savedAt); o.writeBoolean(d.truncated)
        o.writeInt(d.redirect.size); for ((k, v) in d.redirect) { o.writeUTF(k); o.writeUTF(v) }
        o.writeInt(d.byItem.size); for ((k, v) in d.byItem) { o.writeUTF(clip(k)); o.writeUTF(v) }
        o.writeInt(d.progs.size)
        for ((k, list) in d.progs) {
            o.writeUTF(k); o.writeInt(list.size)
            for (e in list) { o.writeUTF(clip(e.title)); o.writeUTF(clip(e.desc)); o.writeLong(e.start); o.writeLong(e.end) }
        }
        o.flush()
    }

    /** Header only: (addresses key, channels key) and the save time, or null if the file is not a guide copy of this version. */
    fun readHeader(inp: InputStream): Triple<Long, Long, Long>? = try {
        val i = DataInputStream(inp)
        if (i.readInt() != MAGIC || i.readInt() != VERSION) null else Triple(i.readLong(), i.readLong(), i.readLong())
    } catch (e: Exception) { null }

    /**
     * Whole file, or null if it is damaged. [stop] is asked every 2,000 shows: true ends the read early (memory tight) and
     * keeps what was read, marked as truncated.
     */
    fun read(inp: InputStream, stop: () -> Boolean = { false }): Data? = try {
        val i = DataInputStream(inp)
        if (i.readInt() != MAGIC || i.readInt() != VERSION) null else {
            val uk = i.readLong(); val cs = i.readLong(); val at = i.readLong(); var trunc = i.readBoolean()
            val red = HashMap<String, String>()
            repeat(i.readInt()) { red[i.readUTF()] = i.readUTF() }
            val bi = HashMap<String, String>()
            repeat(i.readInt()) { bi[i.readUTF()] = i.readUTF() }
            val pool = HashMap<String, String>()
            val progs = HashMap<String, List<EpgEntry>>()
            val n = i.readInt()
            var seen = 0
            for (c in 0 until n) {
                val k = i.readUTF()
                val m = i.readInt()
                val l = ArrayList<EpgEntry>(m)
                for (j in 0 until m) {
                    val t = i.readUTF()
                    l.add(EpgEntry(pool.getOrPut(t) { t }, i.readUTF(), i.readLong(), i.readLong()))
                }
                progs[k] = l
                seen += m
                if (seen >= 2_000) { seen = 0; if (stop()) { trunc = true; break } }
            }
            Data(uk, cs, at, progs, red, bi, trunc)
        }
    } catch (e: Exception) { null }

    /** writeUTF takes at most 65,535 bytes; titles and descriptions are far shorter ([Xmltv] cuts descriptions at 400). */
    private fun clip(s: String): String = if (s.length <= 8_000) s else s.substring(0, 8_000)
}
