package com.foliopdf.feature.ai

import com.foliopdf.core.data.model.AiProviderType
import com.foliopdf.core.data.model.UserPreferences
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton

data class AiRequest(
    val systemPrompt: String,
    val userPrompt: String,
    val maxTokens: Int = 1200,
    val temperature: Float = 0.2f,
)

data class AiResponse(
    val text: String,
    val providerLabel: String,
    val usedOfflineFallback: Boolean = false,
)

@Serializable
data class StudyFlashcard(
    val front: String,
    val back: String,
    val pageCitation: Int? = null,
)

@Serializable
data class StudyQuizQuestion(
    val question: String,
    val options: List<String>,
    val correctIndex: Int,
    val explanation: String,
    val pageCitation: Int? = null,
)

data class AiChatMessage(
    val id: String,
    val isUser: Boolean,
    val content: String,
    val citedPages: List<Int> = emptyList(),
    val providerLabel: String = "",
)

/**
 * Clean modular provider interface supporting OpenAI, Gemini, Anthropic, and Local OpenAI-Compatible endpoints.
 */
interface AiProvider {
    suspend fun complete(request: AiRequest, prefs: UserPreferences): AiResponse
}

@Singleton
class MultiVendorAiProvider @Inject constructor() : AiProvider {

    private val json = Json { ignoreUnknownKeys = true }
    private val jsonMediaType = "application/json; charset=utf-8".toMediaType()
    private val httpClient = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .writeTimeout(30, TimeUnit.SECONDS)
        .build()

    override suspend fun complete(request: AiRequest, prefs: UserPreferences): AiResponse =
        withContext(Dispatchers.IO) {
            val apiKey = prefs.activeApiKey()
            val model = prefs.activeModel()

            val requiresKey = prefs.aiProvider != AiProviderType.LOCAL_COMPATIBLE
            if (requiresKey && apiKey.isBlank()) {
                return@withContext AiResponse(
                    text = OfflineExtractiveAssistant.respond(request.userPrompt),
                    providerLabel = "Creatrix AI (On-Device)",
                    usedOfflineFallback = true,
                )
            }

            try {
                when (prefs.aiProvider) {
                    AiProviderType.OPENAI -> callOpenAiCompatible(
                        baseUrl = AiProviderType.OPENAI.defaultBaseUrl,
                        apiKey = apiKey,
                        model = model,
                        request = request,
                        label = "Creatrix AI · OpenAI ($model)",
                    )
                    AiProviderType.LOCAL_COMPATIBLE -> callOpenAiCompatible(
                        baseUrl = prefs.localEndpointUrl.ifBlank { AiProviderType.LOCAL_COMPATIBLE.defaultBaseUrl },
                        apiKey = apiKey,
                        model = model,
                        request = request,
                        label = "Creatrix AI · Local ($model)",
                    )
                    AiProviderType.GEMINI -> callGemini(
                        apiKey = apiKey,
                        model = model,
                        request = request,
                    )
                    AiProviderType.ANTHROPIC -> callAnthropic(
                        apiKey = apiKey,
                        model = model,
                        request = request,
                    )
                }
            } catch (err: Exception) {
                AiResponse(
                    text = "Cloud provider unavailable (${err.message ?: "network error"}).\n\n" +
                        OfflineExtractiveAssistant.respond(request.userPrompt),
                    providerLabel = "Creatrix AI (On-Device Fallback)",
                    usedOfflineFallback = true,
                )
            }
        }

    private fun callOpenAiCompatible(
        baseUrl: String,
        apiKey: String,
        model: String,
        request: AiRequest,
        label: String,
    ): AiResponse {
        val cleanBase = baseUrl.trimEnd('/')
        val url = if (cleanBase.endsWith("/chat/completions")) cleanBase else "$cleanBase/chat/completions"

        val bodyObj = buildJsonObject {
            put("model", JsonPrimitive(model))
            put("temperature", JsonPrimitive(request.temperature))
            put("max_tokens", JsonPrimitive(request.maxTokens))
            put(
                "messages",
                buildJsonArray {
                    add(buildJsonObject {
                        put("role", JsonPrimitive("system"))
                        put("content", JsonPrimitive(request.systemPrompt))
                    })
                    add(buildJsonObject {
                        put("role", JsonPrimitive("user"))
                        put("content", JsonPrimitive(request.userPrompt))
                    })
                }
            )
        }

        val builder = Request.Builder()
            .url(url)
            .post(bodyObj.toString().toRequestBody(jsonMediaType))
            .header("Content-Type", "application/json")
        if (apiKey.isNotBlank()) {
            builder.header("Authorization", "Bearer $apiKey")
        }

        httpClient.newCall(builder.build()).execute().use { resp ->
            val raw = resp.body?.string().orEmpty()
            if (!resp.isSuccessful) {
                throw IllegalStateException("HTTP ${resp.code}: ${raw.take(200)}")
            }
            val parsed = json.parseToJsonElement(raw).jsonObject
            val content = parsed["choices"]?.jsonArray?.firstOrNull()?.jsonObject
                ?.get("message")?.jsonObject?.get("content")?.jsonPrimitive?.contentOrNull
                ?: throw IllegalStateException("Empty completion response")
            return AiResponse(text = content.trim(), providerLabel = label)
        }
    }

    private fun callGemini(
        apiKey: String,
        model: String,
        request: AiRequest,
    ): AiResponse {
        val url = "https://generativelanguage.googleapis.com/v1beta/models/$model:generateContent?key=$apiKey"
        val bodyObj = buildJsonObject {
            put(
                "systemInstruction",
                buildJsonObject {
                    put("parts", buildJsonArray { add(buildJsonObject { put("text", JsonPrimitive(request.systemPrompt)) }) })
                }
            )
            put(
                "contents",
                buildJsonArray {
                    add(buildJsonObject {
                        put("role", JsonPrimitive("user"))
                        put("parts", buildJsonArray { add(buildJsonObject { put("text", JsonPrimitive(request.userPrompt)) }) })
                    })
                }
            )
            put(
                "generationConfig",
                buildJsonObject {
                    put("temperature", JsonPrimitive(request.temperature))
                    put("maxOutputTokens", JsonPrimitive(request.maxTokens))
                }
            )
        }

        val httpReq = Request.Builder()
            .url(url)
            .post(bodyObj.toString().toRequestBody(jsonMediaType))
            .build()

        httpClient.newCall(httpReq).execute().use { resp ->
            val raw = resp.body?.string().orEmpty()
            if (!resp.isSuccessful) {
                throw IllegalStateException("Gemini HTTP ${resp.code}: ${raw.take(200)}")
            }
            val parsed = json.parseToJsonElement(raw).jsonObject
            val parts = parsed["candidates"]?.jsonArray?.firstOrNull()?.jsonObject
                ?.get("content")?.jsonObject?.get("parts")?.jsonArray
            val text = parts?.mapNotNull { it.jsonObject["text"]?.jsonPrimitive?.contentOrNull }
                ?.joinToString("\n")
                ?: throw IllegalStateException("Empty Gemini response")
            return AiResponse(text = text.trim(), providerLabel = "Gemini ($model)")
        }
    }

    private fun callAnthropic(
        apiKey: String,
        model: String,
        request: AiRequest,
    ): AiResponse {
        val url = "https://api.anthropic.com/v1/messages"
        val bodyObj = buildJsonObject {
            put("model", JsonPrimitive(model))
            put("max_tokens", JsonPrimitive(request.maxTokens))
            put("system", JsonPrimitive(request.systemPrompt))
            put(
                "messages",
                buildJsonArray {
                    add(buildJsonObject {
                        put("role", JsonPrimitive("user"))
                        put("content", JsonPrimitive(request.userPrompt))
                    })
                }
            )
        }

        val httpReq = Request.Builder()
            .url(url)
            .header("x-api-key", apiKey)
            .header("anthropic-version", "2023-06-01")
            .header("Content-Type", "application/json")
            .post(bodyObj.toString().toRequestBody(jsonMediaType))
            .build()

        httpClient.newCall(httpReq).execute().use { resp ->
            val raw = resp.body?.string().orEmpty()
            if (!resp.isSuccessful) {
                throw IllegalStateException("Anthropic HTTP ${resp.code}: ${raw.take(200)}")
            }
            val parsed = json.parseToJsonElement(raw).jsonObject
            val blocks: JsonArray = parsed["content"]?.jsonArray ?: JsonArray(emptyList())
            val text = blocks.mapNotNull { (it as? JsonObject)?.get("text")?.jsonPrimitive?.contentOrNull }
                .joinToString("\n")
            if (text.isBlank()) throw IllegalStateException("Empty Anthropic response")
            return AiResponse(text = text.trim(), providerLabel = "Anthropic ($model)")
        }
    }
}

/**
 * Deterministic offline extractive engine used when no external API key is configured,
 * ranking page sentences by term overlap and preserving [Page N] citations.
 */
object OfflineExtractiveAssistant {

    private val stopWords = setOf(
        "the", "and", "for", "that", "this", "with", "from", "have", "are", "was", "were",
        "been", "will", "what", "when", "where", "which", "about", "into", "their", "there",
        "your", "they", "them", "than", "then", "also", "more", "some", "such", "only", "very",
        "question", "document", "context", "provide", "concise", "summary", "structured", "using",
        "please", "cite", "page", "pages", "citations", "throughout", "generate", "extract",
    )

    fun extractPageCitations(text: String): List<Int> {
        return Regex("\\[Page\\s+(\\d+)\\]", RegexOption.IGNORE_CASE)
            .findAll(text)
            .mapNotNull { it.groupValues[1].toIntOrNull() }
            .distinct()
            .toList()
    }

    fun respond(promptWithContext: String): String {
        val contextBody = if (promptWithContext.contains("--- DOCUMENT CONTEXT ---")) {
            promptWithContext.substringAfter("--- DOCUMENT CONTEXT ---")
        } else {
            promptWithContext
        }

        // Split safely by lookahead so brackets like [1] or [Figure 2] inside text never truncate a page!
        val pageBlocks = contextBody
            .split(Regex("(?=\\[Page\\s+\\d+\\])"))
            .mapNotNull { chunk ->
                val m = Regex("^\\[Page\\s+(\\d+)\\]\\s*(.*)$", RegexOption.DOT_MATCHES_ALL).find(chunk.trim())
                    ?: return@mapNotNull null
                val p = m.groupValues[1].toIntOrNull() ?: return@mapNotNull null
                val body = m.groupValues[2].trim()
                if (body.isNotEmpty()) p to body else null
            }

        if (pageBlocks.isEmpty()) {
            return "No readable text layer found in this file yet. Run On-Device OCR from Tools to index scanned pages, or open another document."
        }

        val querySection = promptWithContext.substringBefore("--- DOCUMENT CONTEXT ---").lowercase()
        val wantsTablesOrData = querySection.contains("table") || querySection.contains("figure") ||
            querySection.contains("number") || querySection.contains("date") || querySection.contains("metric")
        val wantsSummary = querySection.contains("summary") || querySection.contains("summarize") ||
            querySection.contains("overview") || querySection.contains("takeaway") || querySection.contains("key point")

        val queryTerms = Regex("[a-z0-9]{3,}").findAll(querySection)
            .map { it.value }
            .filter { it !in stopWords }
            .toSet()

        if (wantsTablesOrData) {
            val dataLines = mutableListOf<Pair<Int, String>>()
            val dataPattern = Regex("(\\d+([.,]\\d+)?%?|\\$\\d+|20\\d{2}|\\|)")
            for ((page, body) in pageBlocks) {
                body.lines().map { it.trim() }.filter { it.length in 8..240 && dataPattern.containsMatchIn(it) }
                    .forEach { line -> dataLines.add(page to line) }
            }
            if (dataLines.isNotEmpty()) {
                return buildString {
                    appendLine("Extracted figures, dates & structured rows:")
                    appendLine()
                    dataLines.distinctBy { it.second }.take(8).forEach { (p, line) ->
                        appendLine("- $line [Page $p]")
                    }
                }.trim()
            }
        }

        data class ScoredSentence(val page: Int, val sentence: String, val score: Int)
        val scored = mutableListOf<ScoredSentence>()
        for ((page, body) in pageBlocks) {
            val chunks = body.split(Regex("(?<=[.!?])\\s+|\\n+"))
                .map { it.trim() }
                .filter { it.length in 18..360 }
            for (s in chunks) {
                val lower = s.lowercase()
                val overlap = queryTerms.count { lower.contains(it) }
                val baseScore = if (wantsSummary || queryTerms.isEmpty()) {
                    val infoBonus = if (s.contains(":") || s.firstOrNull()?.isUpperCase() == true) 3 else 1
                    (s.length / 35) + infoBonus
                } else {
                    overlap * 6 + if (s.length > 50) 1 else 0
                }
                scored.add(ScoredSentence(page, s, baseScore))
            }
        }

        val top = if (wantsSummary) {
            // Diverse highlights across pages
            scored.sortedByDescending { it.score }.distinctBy { it.sentence }.take(6)
        } else {
            scored.sortedByDescending { it.score }.distinctBy { it.sentence }.take(5)
        }

        if (top.isEmpty()) {
            val first = pageBlocks.first()
            return "${first.second.take(320)} [Page ${first.first}]"
        }

        val totalWords = pageBlocks.sumOf { it.second.split(Regex("\\s+")).size }
        return buildString {
            if (wantsSummary) {
                appendLine("Document Overview (${pageBlocks.size} page(s), ~$totalWords words):")
            } else {
                appendLine("Key relevant passages from your document:")
            }
            appendLine()
            top.forEach { item ->
                appendLine("- ${item.sentence} [Page ${item.page}]")
            }
        }.trim()
    }

    fun generateLocalFlashcards(pages: List<Pair<Int, String>>): List<StudyFlashcard> {
        val cards = mutableListOf<StudyFlashcard>()
        for ((idx, text) in pages) {
            val sentences = text.split(Regex("(?<=[.!?])\\s+")).map { it.trim() }.filter { it.length in 35..260 }
            for (s in sentences) {
                if (cards.size >= 8) break
                val colonIdx = s.indexOf(':')
                if (colonIdx in 6..64) {
                    cards.add(
                        StudyFlashcard(
                            front = "What is ${s.substring(0, colonIdx).trim()}?",
                            back = s.substring(colonIdx + 1).trim(),
                            pageCitation = idx + 1,
                        )
                    )
                } else if (s.contains(" is ") || s.contains(" are ")) {
                    val splitToken = if (s.contains(" is ")) " is " else " are "
                    val subject = s.substringBefore(splitToken).trim()
                    if (subject.length in 4..60) {
                        cards.add(
                            StudyFlashcard(
                                front = "Explain: $subject",
                                back = s,
                                pageCitation = idx + 1,
                            )
                        )
                    }
                }
            }
            if (cards.size >= 8) break
        }
        if (cards.isEmpty() && pages.isNotEmpty()) {
            val firstNonEmpty = pages.firstOrNull { it.second.isNotBlank() }
            if (firstNonEmpty != null) {
                cards.add(
                    StudyFlashcard(
                        front = "Primary topic on Page ${firstNonEmpty.first + 1}",
                        back = firstNonEmpty.second.take(220),
                        pageCitation = firstNonEmpty.first + 1,
                    )
                )
            }
        }
        return cards
    }

    fun generateLocalQuiz(pages: List<Pair<Int, String>>): List<StudyQuizQuestion> {
        val allSentences = pages.flatMap { (idx, txt) ->
            txt.split(Regex("(?<=[.!?])\\s+")).map { it.trim() }.filter { it.length in 40..220 }.map { idx + 1 to it }
        }
        if (allSentences.isEmpty()) return emptyList()

        val questions = mutableListOf<StudyQuizQuestion>()
        val step = (allSentences.size / 4).coerceAtLeast(1)
        var cursor = 0
        while (cursor < allSentences.size && questions.size < 4) {
            val (pageNum, stmt) = allSentences[cursor]
            val words = stmt.split(' ').filter { it.length >= 6 && it.all(Char::isLetter) }
            val keyword = words.maxByOrNull { it.length } ?: "document"
            val masked = stmt.replaceFirst(keyword, "________", ignoreCase = true)
            val distractors = allSentences
                .flatMap { it.second.split(' ') }
                .filter { it.length >= 6 && it.all(Char::isLetter) && !it.equals(keyword, ignoreCase = true) }
                .distinct()
                .take(3)
                .ifEmpty { listOf("Archive", "Section", "Summary") }
            val options = (listOf(keyword) + distractors.take(3)).distinct().toMutableList()
            while (options.size < 4) options.add("Option ${options.size + 1}")
            options.sort()
            val correctIdx = options.indexOf(keyword).coerceAtLeast(0)
            questions.add(
                StudyQuizQuestion(
                    question = "Complete the statement from Page $pageNum:\n\"$masked\"",
                    options = options,
                    correctIndex = correctIdx,
                    explanation = "Source passage on Page $pageNum: $stmt",
                    pageCitation = pageNum,
                )
            )
            cursor += step
        }
        return questions
    }
}
