package com.foliopdf.studio.onboarding

/**
 * Strict, human-first name validator for Folio Onboarding:
 * - Allows ONLY Unicode letters (A-Z, a-z, international letters) and single spaces between words.
 * - Strictly rejects digits (0-9), emojis, symbols, punctuation (@, #, $, _, -, ., !, etc.),
 *   leading spaces, and repeated spaces.
 * - Enforces a clean 24-character limit and auto-capitalizes words cleanly.
 */
object FolioNameValidator {

    const val MAX_LENGTH: Int = 24
    const val INVALID_HINT: String = "Letters only, please"

    data class FilterResult(
        val cleaned: String,
        val rejectedInvalidChars: Boolean,
        val hint: String? = if (rejectedInvalidChars) INVALID_HINT else null,
    )

    fun filterLiveInput(raw: String): FilterResult {
        val sb = StringBuilder()
        var rejected = false
        var idx = 0
        while (idx < raw.length) {
            val cp = raw.codePointAt(idx)
            val charCount = Character.charCount(cp)
            when {
                Character.isLetter(cp) -> {
                    if (sb.length + charCount <= MAX_LENGTH) {
                        sb.appendCodePoint(cp)
                    }
                }
                cp == ' '.code -> {
                    // Allow single space ONLY between words (never leading, never consecutive)
                    if (sb.isNotEmpty() && sb.last() != ' ' && sb.length < MAX_LENGTH) {
                        sb.append(' ')
                    }
                }
                else -> {
                    // Strictly reject digits, emojis, punctuation, and special characters
                    rejected = true
                }
            }
            idx += charCount
        }
        return FilterResult(
            cleaned = sb.toString(),
            rejectedInvalidChars = rejected,
        )
    }

    fun normalizeForSubmission(raw: String): String {
        val cleaned = filterLiveInput(raw).cleaned.trim()
        if (cleaned.isEmpty()) return ""
        return cleaned.split(' ')
            .filter { it.isNotEmpty() }
            .joinToString(" ") { word ->
                val firstCp = word.codePointAt(0)
                val firstLen = Character.charCount(firstCp)
                val upperFirst = String(Character.toChars(Character.toTitleCase(firstCp)))
                upperFirst + word.substring(firstLen)
            }
    }

    fun isValid(raw: String): Boolean = normalizeForSubmission(raw).isNotEmpty()
}
