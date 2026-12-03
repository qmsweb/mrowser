package com.ipvio.stream

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** 1.5.3: every text added after 1.5.2 has a real translation in all 13 other languages (before, the rows repeated English). */
class DictRel153Test {
    private val blocks = mapOf(
        "tr" to DictRel153Tr, "bs" to DictRel153Bs, "hr" to DictRel153Hr, "sr" to DictRel153Sr, "es" to DictRel153Es, "fr" to DictRel153Fr,
        "it" to DictRel153It, "nl" to DictRel153Nl, "ar" to DictRel153Ar, "pl" to DictRel153Pl, "zh" to DictRel153Zh, "pt" to DictRel153Pt,
    )

    private fun rows(block: String): Map<String, String> = block.lineSequence().filter { it.contains('¦') }
        .associate { it.substringBefore('¦').trim() to it.substringAfter('¦').trim() }

    private fun load() {
        I18nCore.load(DictT082, DictT083, DictT084, DictRel153)
        for ((code, b) in blocks) I18nCore.loadColumn(I18nCore.CODES.indexOf(code), b)
    }

    @Test fun every_language_block_has_the_same_keys_and_no_empty_text() {
        val base = rows(DictRel153Tr).keys
        assertEquals(34, base.size)
        for ((code, b) in blocks) {
            val r = rows(b)
            assertEquals("keys of $code", base, r.keys)
            assertTrue("empty text in $code", r.values.none { it.isBlank() })
        }
    }

    @Test fun placeholders_and_markup_are_not_used() {
        for (b in blocks.values) assertFalse(b.contains("{0}") || b.contains("\\n") || b.contains("<"))
    }

    @Test fun long_sentences_are_translated_not_copied_from_english() {
        val en = rows(DictRel153Tr).keys.filter { it.length > 25 && it != "Device ID 2 (optional)" }
        for ((code, b) in blocks) {
            val r = rows(b)
            val copied = en.filter { r[it].orEmpty().let { t -> t.startsWith("The ") || t.startsWith("This ") || t.startsWith("Moving ") || t.startsWith("Not enough") } }
            assertTrue("English text left in $code: $copied", copied.isEmpty())
        }
    }

    @Test fun the_two_texts_without_a_row_are_found_in_every_language() {
        load()
        val key = "Handy mit demselben WLAN verbinden wie dieses Gerät. Im Browser des Handys diese Adresse öffnen:"
        for (code in listOf("en", "tr", "bs", "hr", "sr", "es", "fr", "it", "nl", "ar", "pl", "zh", "pt"))
            assertTrue(code, I18nCore.translate(key, I18nCore.CODES.indexOf(code)) != key)
        for (code in listOf("en", "tr", "bs", "hr", "sr", "es", "fr", "it", "nl", "ar", "pl", "zh", "pt"))
            assertTrue(code, I18nCore.translate("Datei fehlt", I18nCore.CODES.indexOf(code)) != "Datei fehlt")
    }

    @Test fun spot_checks() {
        load()
        fun t(k: String, c: String) = I18nCore.translate(k, I18nCore.CODES.indexOf(c))
        assertEquals("Download location", t("Speicherort der Downloads", "en"))
        assertEquals("İndirme konumu", t("Speicherort der Downloads", "tr"))
        assertEquals("Ubicación de las descargas", t("Speicherort der Downloads", "es"))
        assertEquals("Emplacement des téléchargements", t("Speicherort der Downloads", "fr"))
        assertEquals("Posizione dei download", t("Speicherort der Downloads", "it"))
        assertEquals("Downloadlocatie", t("Speicherort der Downloads", "nl"))
        assertEquals("下载位置", t("Speicherort der Downloads", "zh"))
        assertEquals("Mjesto za preuzimanja", t("Speicherort der Downloads", "hr"))
        assertEquals("Mesto za preuzimanja", t("Speicherort der Downloads", "sr"))
        assertEquals("Mover e reiniciar", t("Verschieben und neu starten", "pt"))
        assertEquals("Przenieś i uruchom ponownie", t("Verschieben und neu starten", "pl"))
        assertEquals("نقل وإعادة التشغيل", t("Verschieben und neu starten", "ar"))
    }
}
