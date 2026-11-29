package com.foliopdf.feature.ai

import com.foliopdf.core.data.model.DocumentItem
import com.foliopdf.core.data.prefs.UserPreferencesRepository
import com.foliopdf.core.pdfengine.PdfTextAndSearchEngine
import kotlinx.coroutines.flow.first
import kotlinx.serialization.json.Json
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton

enum class SummaryDepth(val label: String, val instruction: String) {
    BRIEF("Brief", "Provide a concise 4-bullet executive summary with [Page N] citations."),
    EXECUTIVE("Executive", "Provide a structured summary with Overview, Key Points, and Action Items, citing [Page N] throughout."),
    DETAILED("Detailed", "Provide a thorough section-by-section synthesis with exact [Page N] references."),
}

@Singleton
class AiDocumentService @Inject constructor(
    private val aiProvider: MultiVendorAiProvider,
    private val textEngine: PdfTextAndSearchEngine,
    private val prefsRepo: UserPreferencesRepository,
) {
    private val json = Json { ignoreUnknownKeys = true }

    private fun buildContextWindow(pages: List<Pair<Int, String>>, maxChars: Int = 24000): String {
        val sb = StringBuilder()
        for ((idx, text) in pages) {
            if (text.isBlank()) continue
            val chunk = "[Page ${idx + 1}]\n${text.trim()}\n\n"
            if (sb.length + chunk.length > maxChars) break
            sb.append(chunk)
        }
        return sb.toString()
    }

    suspend fun summarizeDocument(
        file: File,
        depth: SummaryDepth,
        password: String? = null,
    ): AiResponse {
        val prefs = prefsRepo.preferences.first()
        val pages = textEngine.extractPageTexts(file, password, maxPages = 80)
        val context = buildContextWindow(pages)
        return aiProvider.complete(
            AiRequest(
                systemPrompt = "You are a precise document analyst inside Folio PDF Studio. Always cite exact page numbers in the format [Page N]. Never use emojis.",
                userPrompt = "${depth.instruction}\n\n--- DOCUMENT CONTEXT ---\n$context",
            ),
            prefs,
        )
    }

    suspend fun askDocumentQuestion(
        file: File,
        question: String,
        password: String? = null,
    ): AiResponse {
        val prefs = prefsRepo.preferences.first()
        val pages = textEngine.extractPageTexts(file, password, maxPages = 100)
        val context = buildContextWindow(pages)
        return aiProvider.complete(
            AiRequest(
                systemPrompt = "Answer accurately using only the provided PDF excerpts. Cite supporting pages inline as [Page N]. Be direct and avoid emojis.",
                userPrompt = "Question: $question\n\n--- DOCUMENT CONTEXT ---\n$context",
            ),
            prefs,
        )
    }

    suspend fun askMultiDocumentSpaceQuestion(
        documents: List<DocumentItem>,
        question: String,
    ): AiResponse {
        val prefs = prefsRepo.preferences.first()
        val combined = StringBuilder()
        val budgetPerDoc = (26000 / documents.size.coerceAtLeast(1)).coerceAtLeast(2000)

        for (doc in documents.take(10)) {
            val f = File(doc.filePath)
            if (!f.exists()) continue
            val pages = runCatching { textEngine.extractPageTexts(f, maxPages = 25) }.getOrDefault(emptyList())
            combined.append("=== DOCUMENT: ${doc.title} ===\n")
            var used = 0
            for ((idx, text) in pages) {
                if (text.isBlank()) continue
                val chunk = "[Page ${idx + 1}] ${text.take(800)}\n"
                if (used + chunk.length > budgetPerDoc) break
                combined.append(chunk)
                used += chunk.length
            }
            combined.append("\n")
        }

        return aiProvider.complete(
            AiRequest(
                systemPrompt = "You are analyzing a multi-document Space in Folio PDF Studio. Cite both document title and [Page N] in your answer. Never use emojis.",
                userPrompt = "Question across collection: $question\n\n--- DOCUMENT CONTEXT ---\n$combined",
            ),
            prefs,
        )
    }

    suspend fun translateContent(
        file: File,
        pageIndex: Int?,
        customSelection: String?,
        targetLanguage: String,
        password: String? = null,
    ): AiResponse {
        val prefs = prefsRepo.preferences.first()
        val sourceText = when {
            !customSelection.isNullOrBlank() -> customSelection
            pageIndex != null -> "[Page ${pageIndex + 1}]\n" + textEngine.extractPageText(file, pageIndex, password)
            else -> buildContextWindow(textEngine.extractPageTexts(file, password, maxPages = 12), maxChars = 12000)
        }
        return aiProvider.complete(
            AiRequest(
                systemPrompt = "Translate faithfully into $targetLanguage while preserving headings, lists, and technical accuracy. Return only the translation.",
                userPrompt = "Translate the following content into $targetLanguage:\n\n--- DOCUMENT CONTEXT ---\n$sourceText",
            ),
            prefs,
        )
    }

    suspend fun generateStudyTakeaways(
        file: File,
        password: String? = null,
    ): AiResponse {
        val prefs = prefsRepo.preferences.first()
        val pages = textEngine.extractPageTexts(file, password, maxPages = 60)
        val context = buildContextWindow(pages)
        return aiProvider.complete(
            AiRequest(
                systemPrompt = "You are Folio AI by Creatrix AI. Extract 6 to 8 high-signal key takeaways and core definitions from the document with [Page N] citations. No emojis.",
                userPrompt = "Generate structured study takeaways and key points.\n\n--- DOCUMENT CONTEXT ---\n$context",
            ),
            prefs,
        )
    }

    suspend fun extractTablesAndFigures(
        file: File,
        password: String? = null,
    ): AiResponse {
        val prefs = prefsRepo.preferences.first()
        val pages = textEngine.extractPageTexts(file, password, maxPages = 60)
        val context = buildContextWindow(pages)
        return aiProvider.complete(
            AiRequest(
                systemPrompt = "You are Folio AI by Creatrix AI. Extract structured tables, figures, key dates, and numerical metrics clearly with [Page N] citations. No emojis.",
                userPrompt = "Extract all tables, figures, dates, and numerical metrics from this document.\n\n--- DOCUMENT CONTEXT ---\n$context",
            ),
            prefs,
        )
    }

    suspend fun generateFlashcards(
        file: File,
        password: String? = null,
    ): List<StudyFlashcard> {
        val prefs = prefsRepo.preferences.first()
        val pages = textEngine.extractPageTexts(file, password, maxPages = 50)
        if (prefs.activeApiKey().isBlank() && prefs.aiProvider != com.foliopdf.core.data.model.AiProviderType.LOCAL_COMPATIBLE) {
            return OfflineExtractiveAssistant.generateLocalFlashcards(pages)
        }
        val context = buildContextWindow(pages, maxChars = 16000)
        val resp = aiProvider.complete(
            AiRequest(
                systemPrompt = "Return ONLY a valid JSON array of objects with fields: front (string), back (string), pageCitation (integer). Generate 6 study flashcards.",
                userPrompt = "Create 6 concise flashcards from this document.\n\n--- DOCUMENT CONTEXT ---\n$context",
            ),
            prefs,
        )
        return parseJsonArray(resp.text) ?: OfflineExtractiveAssistant.generateLocalFlashcards(pages)
    }

    suspend fun generateQuiz(
        file: File,
        password: String? = null,
    ): List<StudyQuizQuestion> {
        val prefs = prefsRepo.preferences.first()
        val pages = textEngine.extractPageTexts(file, password, maxPages = 50)
        if (prefs.activeApiKey().isBlank() && prefs.aiProvider != com.foliopdf.core.data.model.AiProviderType.LOCAL_COMPATIBLE) {
            return OfflineExtractiveAssistant.generateLocalQuiz(pages)
        }
        val context = buildContextWindow(pages, maxChars = 16000)
        val resp = aiProvider.complete(
            AiRequest(
                systemPrompt = "Return ONLY a valid JSON array of 4 multiple-choice questions with fields: question (string), options (array of 4 strings), correctIndex (0..3), explanation (string), pageCitation (integer).",
                userPrompt = "Generate a 4-question comprehension quiz.\n\n--- DOCUMENT CONTEXT ---\n$context",
            ),
            prefs,
        )
        return parseJsonArray(resp.text) ?: OfflineExtractiveAssistant.generateLocalQuiz(pages)
    }

    private inline fun <reified T> parseJsonArray(raw: String): List<T>? {
        val start = raw.indexOf('[')
        val end = raw.lastIndexOf(']')
        if (start < 0 || end <= start) return null
        return runCatching {
            json.decodeFromString<List<T>>(raw.substring(start, end + 1))
        }.getOrNull()
    }
}
