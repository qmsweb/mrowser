package com.ipvio.stream

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** T-106: every text of the home screen choice is translated into every language of the app. */
class DictT106Test {
    private fun keys(block: String) = block.lineSequence().filter { it.contains('¦') }.map { it.substringBefore('¦') }.toList()

    @Test
    fun everyLanguageHasEveryRow() {
        val main = keys(DictT106)
        assertEquals(3, main.size)
        for (line in DictT106.lineSequence().filter { it.contains('¦') }) assertEquals(line.substringBefore('¦'), 9, line.split('¦').size)
        for (col in listOf(DictT106Nl, DictT106Ar, DictT106Pl, DictT106Zh, DictT106Pt)) assertEquals(main, keys(col))
    }

    @Test
    fun textsAreTranslated() {
        I18nCore.load(DictT106)
        for ((code, col) in listOf("nl" to DictT106Nl, "ar" to DictT106Ar, "pl" to DictT106Pl, "zh" to DictT106Zh, "pt" to DictT106Pt))
            I18nCore.loadColumn(I18nCore.CODES.indexOf(code), col)
        assertEquals("Big preview", I18nCore.translate("Große Vorschau", 1))
        assertEquals("Classic", I18nCore.translate("Klassisch", 1))
        for (li in 1 until I18nCore.CODES.size) for (k in keys(DictT106)) {
            val t = I18nCore.translate(k, li)
            assertTrue(I18nCore.CODES[li] + ": " + k, t.isNotBlank())
            assertNotEquals(I18nCore.CODES[li] + ": " + k, k, t)
        }
    }
}
