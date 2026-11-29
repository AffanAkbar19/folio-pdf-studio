package com.foliopdf.core.data.model

import kotlinx.serialization.Serializable

enum class ReadingTheme(val label: String) {
    LIGHT("Light"),
    DARK("Dark"),
    SEPIA("Sepia"),
    AMOLED("True Black"),
    SMART_INVERT("Smart Invert"),
}

enum class PageViewMode(val label: String) {
    CONTINUOUS_VERTICAL("Continuous"),
    SINGLE_PAGE("Single Page"),
    HORIZONTAL_SWIPE("Horizontal"),
    TWO_PAGE_SPREAD("Two-Page"),
}

enum class ReflowFontFamily(val label: String) {
    SANS("Sans"),
    SERIF("Serif"),
    MONO("Mono"),
}

enum class AiProviderType(val label: String, val defaultModel: String, val defaultBaseUrl: String) {
    OPENAI("OpenAI", "gpt-4o-mini", "https://api.openai.com/v1"),
    GEMINI("Google Gemini", "gemini-2.0-flash", "https://generativelanguage.googleapis.com/v1beta"),
    ANTHROPIC("Anthropic Claude", "claude-3-5-haiku-latest", "https://api.anthropic.com/v1"),
    LOCAL_COMPATIBLE("Local / Custom OpenAI-Compatible", "llama3.2", "http://127.0.0.1:11434/v1"),
}

enum class AnnotationKind(val label: String) {
    HIGHLIGHT("Highlight"),
    UNDERLINE("Underline"),
    STRIKETHROUGH("Strikethrough"),
    SQUIGGLY("Squiggly"),
    INK("Freehand Ink"),
    INK_HIGHLIGHTER("Ink Highlighter"),
    STICKY_NOTE("Sticky Note"),
    CALLOUT("Callout"),
    FREE_TEXT("Typewriter Text"),
    RECTANGLE("Rectangle"),
    OVAL("Oval"),
    LINE("Line"),
    ARROW("Arrow"),
    POLYGON("Polygon"),
    CLOUD("Cloud"),
    STAMP("Stamp"),
    AUDIO_ATTACHMENT("Audio Note"),
    FILE_ATTACHMENT("File Pin"),
    MEASURE_DISTANCE("Distance"),
    MEASURE_PERIMETER("Perimeter"),
    MEASURE_AREA("Area"),
    REDACTION_MARK("Redaction"),
}

@Serializable
data class NormalizedPoint(
    val x: Float,
    val y: Float,
    val pressure: Float = 0.5f,
)

@Serializable
data class NormalizedRect(
    val left: Float,
    val top: Float,
    val right: Float,
    val bottom: Float,
)

data class DocumentItem(
    val id: String,
    val title: String,
    val filePath: String,
    val sourceUri: String? = null,
    val pageCount: Int = 0,
    val fileSizeBytes: Long = 0L,
    val lastOpenedAt: Long = System.currentTimeMillis(),
    val modifiedAt: Long = System.currentTimeMillis(),
    val lastReadPage: Int = 0,
    val isStarred: Boolean = false,
    val isEncrypted: Boolean = false,
    val thumbnailPath: String? = null,
    val deletedAt: Long? = null,
)

data class SpaceCollection(
    val id: String,
    val name: String,
    val description: String = "",
    val createdAt: Long = System.currentTimeMillis(),
    val documentCount: Int = 0,
)

data class BookmarkItem(
    val id: String,
    val documentId: String,
    val pageIndex: Int,
    val title: String,
    val sortOrder: Int = 0,
    val createdAt: Long = System.currentTimeMillis(),
)

data class CachedAnnotation(
    val id: String,
    val documentId: String,
    val pageIndex: Int,
    val kind: AnnotationKind,
    val author: String = "Reviewer",
    val colorArgb: Long = 0xFFF6D55CL,
    val opacity: Float = 0.85f,
    val strokeWidth: Float = 3f,
    val textContent: String = "",
    val bounds: NormalizedRect = NormalizedRect(0f, 0f, 0f, 0f),
    val points: List<NormalizedPoint> = emptyList(),
    val attachmentPath: String? = null,
    val measurementLabel: String? = null,
    val createdAt: Long = System.currentTimeMillis(),
    val resolved: Boolean = false,
)

data class SavedSignature(
    val id: String,
    val label: String,
    val isInitials: Boolean = false,
    val imagePath: String,
    val createdAt: Long = System.currentTimeMillis(),
)

data class AutofillProfile(
    val id: String = "default",
    val fullName: String = "",
    val email: String = "",
    val title: String = "",
    val company: String = "",
    val phone: String = "",
)

data class OpenTabItem(
    val documentId: String,
    val title: String,
    val filePath: String,
    val currentPage: Int = 0,
    val openedAt: Long = System.currentTimeMillis(),
)

data class SafFileEntry(
    val name: String,
    val uriString: String,
    val isDirectory: Boolean,
    val sizeBytes: Long,
    val lastModified: Long,
    val mimeType: String?,
)

data class UserPreferences(
    val appThemeMode: String = "SYSTEM",
    val readingTheme: ReadingTheme = ReadingTheme.LIGHT,
    val pageViewMode: PageViewMode = PageViewMode.CONTINUOUS_VERTICAL,
    val twoPageCoverPage: Boolean = true,
    val keepScreenOn: Boolean = false,
    val readerBrightness: Float = -1f, // -1f = follow system
    val reflowFontSizeSp: Float = 17f,
    val reflowFontFamily: ReflowFontFamily = ReflowFontFamily.SANS,
    val reflowLineHeightMultiplier: Float = 1.55f,
    val reflowLetterSpacingSp: Float = 0f,
    val ttsSpeechRate: Float = 1.0f,
    val ttsVoiceName: String = "",
    val autoScrollSpeedPxPerSec: Float = 45f,
    val measurementPageUnitsPerCm: Float = 1.0f,
    val measurementRealWorldPerCm: Float = 1.0f,
    val measurementUnit: String = "m",
    val defaultAuthorName: String = "Reviewer",
    val userFullName: String = "",
    val userEmail: String = "",
    val userPhone: String = "",
    val userRole: String = "",
    val userOrganization: String = "",
    val userAvatarPath: String = "",
    val customGreetingHour: Int = -1, // -1 = Auto (Device Time), 0..23 = User-selected hour
    val customGreetingMinute: Int = 0,
    val hasAcceptedTerms: Boolean = false,
    // AI Assistant Settings (with explicit Master Toggle)
    val aiAssistantEnabled: Boolean = true,
    val aiProvider: AiProviderType = AiProviderType.OPENAI,
    val openAiApiKey: String = "",
    val geminiApiKey: String = "",
    val anthropicApiKey: String = "",
    val localEndpointUrl: String = "http://127.0.0.1:11434/v1",
    val localApiKey: String = "",
    val aiCustomModel: String = "",
    val safTreeUri: String = "",
    val hasCompletedIntro: Boolean = false,
    val hasCompletedHomeTour: Boolean = false,
    val folioAiNotifySubscribed: Boolean = false,
    val defaultDocumentOpenMode: String = "VIEWER", // "VIEWER", "ASK", "EDITOR"
    val hapticsEnabled: Boolean = true,
) {
    fun activeApiKey(): String = when (aiProvider) {
        AiProviderType.OPENAI -> openAiApiKey
        AiProviderType.GEMINI -> geminiApiKey
        AiProviderType.ANTHROPIC -> anthropicApiKey
        AiProviderType.LOCAL_COMPATIBLE -> localApiKey
    }

    fun activeModel(): String = aiCustomModel.ifBlank { aiProvider.defaultModel }
}
