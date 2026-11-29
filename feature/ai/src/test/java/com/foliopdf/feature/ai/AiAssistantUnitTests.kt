package com.foliopdf.feature.ai

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class AiAssistantUnitTests {

    @Test
    fun extractPageCitations_parsesUniquePageNumbers() {
        val answer = "Revenue grew 14% [Page 2] and margins expanded [Page 5] as noted again [Page 2]."
        assertEquals(listOf(2, 5), OfflineExtractiveAssistant.extractPageCitations(answer))
    }

    @Test
    fun offlineAssistant_returnsCitedPassageForMatchingQuery() {
        val prompt = """
            Question: What is the AES encryption standard?
            --- DOCUMENT CONTEXT ---
            [Page 1] Folio supports reading modes and typography controls for long PDF documents.
            [Page 3] Folio protects confidential files using AES-256 encryption with owner permissions.
        """.trimIndent()

        val resp = OfflineExtractiveAssistant.respond(prompt)
        assertTrue(resp.contains("[Page 3]"))
        assertTrue(resp.contains("AES-256"))
    }

    @Test
    fun localFlashcardsAndQuiz_generateStudyItems() {
        val pages = listOf(
            0 to "Redaction: Permanent removal of underlying PDF content stream operators and overlapping image pixels.",
            1 to "Compression reduces document payload sizes by downsampling embedded raster images cleanly.",
        )
        val cards = OfflineExtractiveAssistant.generateLocalFlashcards(pages)
        val quiz = OfflineExtractiveAssistant.generateLocalQuiz(pages)
        assertTrue(cards.isNotEmpty())
        assertTrue(quiz.isNotEmpty())
    }

    @Test
    fun offlineAssistant_doesNotTruncateOnBracketedReferences() {
        val prompt = """
            Question: What happens to security compliance?
            --- DOCUMENT CONTEXT ---
            [Page 2] As illustrated in [Figure 1] and [Table 4], security compliance mandates AES-256 encryption across archives.
        """.trimIndent()

        val resp = OfflineExtractiveAssistant.respond(prompt)
        assertTrue(resp.contains("AES-256"))
        assertTrue(resp.contains("[Page 2]"))
    }

    @Test
    fun offlineAssistant_extractsTablesFiguresAndSummaries() {
        val prompt = """
            Extract all tables, figures, dates, and numerical metrics from this document.
            --- DOCUMENT CONTEXT ---
            [Page 1] Q4 Revenue | 2026 | $4.8M (+18.5%)
            [Page 2] Headcount grew from 42 to 68 engineers in 2026.
        """.trimIndent()

        val resp = OfflineExtractiveAssistant.respond(prompt)
        assertTrue(resp.contains("4.8M") || resp.contains("18.5%"))
        assertTrue(resp.contains("[Page 1]"))
    }
}
