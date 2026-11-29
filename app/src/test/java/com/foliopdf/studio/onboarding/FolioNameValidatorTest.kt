package com.foliopdf.studio.onboarding

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class FolioNameValidatorTest {

    @Test
    fun validLettersAndSingleSpaces_areAcceptedAndAutoCapitalized() {
        val res = FolioNameValidator.filterLiveInput("affan akbar")
        assertFalse(res.rejectedInvalidChars)
        assertNull(res.hint)
        assertEquals("affan akbar", res.cleaned)
        assertEquals("Affan Akbar", FolioNameValidator.normalizeForSubmission(res.cleaned))
        assertTrue(FolioNameValidator.isValid("affan akbar"))
    }

    @Test
    fun digitsEmojisAndSymbols_areStrictlyRejectedWithCalmHint() {
        val withDigits = FolioNameValidator.filterLiveInput("Affan123")
        assertTrue(withDigits.rejectedInvalidChars)
        assertEquals(FolioNameValidator.INVALID_HINT, withDigits.hint)
        assertEquals("Affan", withDigits.cleaned)

        val withSymbols = FolioNameValidator.filterLiveInput("A@f#f\$a_n-!")
        assertTrue(withSymbols.rejectedInvalidChars)
        assertEquals("Affan", withSymbols.cleaned)

        val withEmoji = FolioNameValidator.filterLiveInput("Affan \uD83D\uDE80")
        assertTrue(withEmoji.rejectedInvalidChars)
        assertEquals("Affan ", withEmoji.cleaned)
        assertEquals("Affan", FolioNameValidator.normalizeForSubmission(withEmoji.cleaned))
    }

    @Test
    fun leadingAndDoubleSpaces_areCollapsedAndBlankIsInvalid() {
        val spaced = FolioNameValidator.filterLiveInput("   affan    akbar   ")
        assertFalse(spaced.rejectedInvalidChars)
        assertEquals("affan akbar ", spaced.cleaned)
        assertEquals("Affan Akbar", FolioNameValidator.normalizeForSubmission(spaced.cleaned))
        assertFalse(FolioNameValidator.isValid("   "))
        assertFalse(FolioNameValidator.isValid("12345"))
    }

    @Test
    fun maxLengthAndUnicodeLetters_areRespected() {
        val longName = "AbcdefghijklmnopqrstuvwxyzExtra"
        assertEquals(FolioNameValidator.MAX_LENGTH, FolioNameValidator.filterLiveInput(longName).cleaned.length)

        val unicode = FolioNameValidator.filterLiveInput("josé élise")
        assertFalse(unicode.rejectedInvalidChars)
        assertEquals("José Élise", FolioNameValidator.normalizeForSubmission(unicode.cleaned))
    }
}
