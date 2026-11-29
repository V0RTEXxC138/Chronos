package dev.veil.launcher

import dev.veil.launcher.ui.Lang
import dev.veil.launcher.ui.tr
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Test

class I18nTest {
    @After fun reset() { Lang.en = false }

    @Test fun spanishIsUntouched() {
        Lang.en = false
        assertEquals("Película", tr("Película"))
    }

    @Test fun englishTranslatesKnownTexts() {
        Lang.en = true
        assertEquals("Movie", tr("Película"))
        assertEquals("S2 E5", tr("T2 E5"))
        assertEquals("3 of 12", tr("3 de 12"))
        assertEquals("Sin traducción conocida zzz", tr("Sin traducción conocida zzz"))
    }

    @Test fun toggleSuffixes() {
        Lang.en = true
        assertEquals("x: on", tr("x: sí"))
        assertEquals("x: off", tr("x: no"))
    }
}
