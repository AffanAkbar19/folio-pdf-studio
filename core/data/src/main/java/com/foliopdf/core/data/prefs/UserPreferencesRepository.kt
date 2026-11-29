package com.foliopdf.core.data.prefs

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.foliopdf.core.data.model.AiProviderType
import com.foliopdf.core.data.model.PageViewMode
import com.foliopdf.core.data.model.ReadingTheme
import com.foliopdf.core.data.model.ReflowFontFamily
import com.foliopdf.core.data.model.UserPreferences
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import javax.inject.Singleton

private val Context.folioPrefsDataStore: DataStore<Preferences> by preferencesDataStore(name = "folio_user_prefs")

@Singleton
class UserPreferencesRepository @Inject constructor(
    @ApplicationContext private val context: Context,
) {
    private object Keys {
        val APP_THEME = stringPreferencesKey("app_theme")
        val READING_THEME = stringPreferencesKey("reading_theme")
        val VIEW_MODE = stringPreferencesKey("view_mode")
        val TWO_PAGE_COVER = booleanPreferencesKey("two_page_cover")
        val KEEP_SCREEN_ON = booleanPreferencesKey("keep_screen_on")
        val READER_BRIGHTNESS = floatPreferencesKey("reader_brightness")
        val REFLOW_FONT_SIZE = floatPreferencesKey("reflow_font_size")
        val REFLOW_FONT_FAMILY = stringPreferencesKey("reflow_font_family")
        val REFLOW_LINE_HEIGHT = floatPreferencesKey("reflow_line_height")
        val REFLOW_LETTER_SPACING = floatPreferencesKey("reflow_letter_spacing")
        val TTS_RATE = floatPreferencesKey("tts_rate")
        val TTS_VOICE = stringPreferencesKey("tts_voice")
        val AUTO_SCROLL_SPEED = floatPreferencesKey("auto_scroll_speed")
        val MEASURE_PAGE_CM = floatPreferencesKey("measure_page_cm")
        val MEASURE_REAL_PER_CM = floatPreferencesKey("measure_real_per_cm")
        val MEASURE_UNIT = stringPreferencesKey("measure_unit")
        val AUTHOR_NAME = stringPreferencesKey("author_name")
        val USER_FULL_NAME = stringPreferencesKey("user_full_name")
        val USER_EMAIL = stringPreferencesKey("user_email")
        val USER_PHONE = stringPreferencesKey("user_phone")
        val USER_ROLE = stringPreferencesKey("user_role")
        val USER_ORG = stringPreferencesKey("user_org")
        val USER_AVATAR_PATH = stringPreferencesKey("user_avatar_path")
        val CUSTOM_GREETING_HOUR = intPreferencesKey("custom_greeting_hour")
        val CUSTOM_GREETING_MINUTE = intPreferencesKey("custom_greeting_minute")
        val HAS_ACCEPTED_TERMS = booleanPreferencesKey("has_accepted_terms")
        val AI_ENABLED = booleanPreferencesKey("ai_assistant_enabled")
        val AI_PROVIDER = stringPreferencesKey("ai_provider")
        val OPENAI_KEY = stringPreferencesKey("openai_api_key")
        val GEMINI_KEY = stringPreferencesKey("gemini_api_key")
        val ANTHROPIC_KEY = stringPreferencesKey("anthropic_api_key")
        val LOCAL_ENDPOINT = stringPreferencesKey("local_endpoint_url")
        val LOCAL_API_KEY = stringPreferencesKey("local_api_key")
        val AI_CUSTOM_MODEL = stringPreferencesKey("ai_custom_model")
        val SAF_TREE_URI = stringPreferencesKey("saf_tree_uri")
        val HAS_COMPLETED_INTRO = booleanPreferencesKey("has_completed_intro")
        val HAS_COMPLETED_HOME_TOUR = booleanPreferencesKey("has_completed_home_tour")
        val FOLIO_AI_NOTIFY = booleanPreferencesKey("folio_ai_notify")
        val DEFAULT_OPEN_MODE = stringPreferencesKey("default_open_mode")
        val HAPTICS_ENABLED = booleanPreferencesKey("haptics_enabled")
    }

    val preferences: Flow<UserPreferences> = context.folioPrefsDataStore.data.map { p ->
        UserPreferences(
            appThemeMode = p[Keys.APP_THEME] ?: "SYSTEM",
            readingTheme = p[Keys.READING_THEME]?.let { runCatching { ReadingTheme.valueOf(it) }.getOrNull() } ?: ReadingTheme.LIGHT,
            pageViewMode = p[Keys.VIEW_MODE]?.let { runCatching { PageViewMode.valueOf(it) }.getOrNull() } ?: PageViewMode.CONTINUOUS_VERTICAL,
            twoPageCoverPage = p[Keys.TWO_PAGE_COVER] ?: true,
            keepScreenOn = p[Keys.KEEP_SCREEN_ON] ?: false,
            readerBrightness = p[Keys.READER_BRIGHTNESS] ?: -1f,
            reflowFontSizeSp = p[Keys.REFLOW_FONT_SIZE] ?: 17f,
            reflowFontFamily = p[Keys.REFLOW_FONT_FAMILY]?.let { runCatching { ReflowFontFamily.valueOf(it) }.getOrNull() } ?: ReflowFontFamily.SANS,
            reflowLineHeightMultiplier = p[Keys.REFLOW_LINE_HEIGHT] ?: 1.55f,
            reflowLetterSpacingSp = p[Keys.REFLOW_LETTER_SPACING] ?: 0f,
            ttsSpeechRate = p[Keys.TTS_RATE] ?: 1.0f,
            ttsVoiceName = p[Keys.TTS_VOICE] ?: "",
            autoScrollSpeedPxPerSec = p[Keys.AUTO_SCROLL_SPEED] ?: 45f,
            measurementPageUnitsPerCm = p[Keys.MEASURE_PAGE_CM] ?: 1.0f,
            measurementRealWorldPerCm = p[Keys.MEASURE_REAL_PER_CM] ?: 1.0f,
            measurementUnit = p[Keys.MEASURE_UNIT] ?: "m",
            defaultAuthorName = p[Keys.AUTHOR_NAME] ?: "Reviewer",
            userFullName = p[Keys.USER_FULL_NAME] ?: "",
            userEmail = p[Keys.USER_EMAIL] ?: "",
            userPhone = p[Keys.USER_PHONE] ?: "",
            userRole = p[Keys.USER_ROLE] ?: "",
            userOrganization = p[Keys.USER_ORG] ?: "",
            userAvatarPath = p[Keys.USER_AVATAR_PATH] ?: "",
            customGreetingHour = p[Keys.CUSTOM_GREETING_HOUR] ?: -1,
            customGreetingMinute = p[Keys.CUSTOM_GREETING_MINUTE] ?: 0,
            hasAcceptedTerms = p[Keys.HAS_ACCEPTED_TERMS] ?: false,
            aiAssistantEnabled = p[Keys.AI_ENABLED] ?: true,
            aiProvider = p[Keys.AI_PROVIDER]?.let { runCatching { AiProviderType.valueOf(it) }.getOrNull() } ?: AiProviderType.OPENAI,
            openAiApiKey = p[Keys.OPENAI_KEY] ?: "",
            geminiApiKey = p[Keys.GEMINI_KEY] ?: "",
            anthropicApiKey = p[Keys.ANTHROPIC_KEY] ?: "",
            localEndpointUrl = p[Keys.LOCAL_ENDPOINT] ?: "http://127.0.0.1:11434/v1",
            localApiKey = p[Keys.LOCAL_API_KEY] ?: "",
            aiCustomModel = p[Keys.AI_CUSTOM_MODEL] ?: "",
            safTreeUri = p[Keys.SAF_TREE_URI] ?: "",
            hasCompletedIntro = p[Keys.HAS_COMPLETED_INTRO] ?: false,
            hasCompletedHomeTour = p[Keys.HAS_COMPLETED_HOME_TOUR] ?: false,
            folioAiNotifySubscribed = p[Keys.FOLIO_AI_NOTIFY] ?: false,
            defaultDocumentOpenMode = p[Keys.DEFAULT_OPEN_MODE] ?: "VIEWER",
            hapticsEnabled = p[Keys.HAPTICS_ENABLED] ?: true,
        )
    }

    suspend fun setAppThemeMode(mode: String) {
        context.folioPrefsDataStore.edit { it[Keys.APP_THEME] = mode }
    }

    suspend fun setReadingTheme(theme: ReadingTheme) {
        context.folioPrefsDataStore.edit { it[Keys.READING_THEME] = theme.name }
    }

    suspend fun setPageViewMode(mode: PageViewMode) {
        context.folioPrefsDataStore.edit { it[Keys.VIEW_MODE] = mode.name }
    }

    suspend fun setTwoPageCoverPage(enabled: Boolean) {
        context.folioPrefsDataStore.edit { it[Keys.TWO_PAGE_COVER] = enabled }
    }

    suspend fun setKeepScreenOn(enabled: Boolean) {
        context.folioPrefsDataStore.edit { it[Keys.KEEP_SCREEN_ON] = enabled }
    }

    suspend fun setReaderBrightness(value: Float) {
        context.folioPrefsDataStore.edit { it[Keys.READER_BRIGHTNESS] = value }
    }

    suspend fun updateReflowSettings(
        fontSizeSp: Float,
        fontFamily: ReflowFontFamily,
        lineHeight: Float,
        letterSpacing: Float,
    ) {
        context.folioPrefsDataStore.edit {
            it[Keys.REFLOW_FONT_SIZE] = fontSizeSp
            it[Keys.REFLOW_FONT_FAMILY] = fontFamily.name
            it[Keys.REFLOW_LINE_HEIGHT] = lineHeight
            it[Keys.REFLOW_LETTER_SPACING] = letterSpacing
        }
    }

    suspend fun setTtsSettings(rate: Float, voiceName: String) {
        context.folioPrefsDataStore.edit {
            it[Keys.TTS_RATE] = rate
            it[Keys.TTS_VOICE] = voiceName
        }
    }

    suspend fun setAutoScrollSpeed(speed: Float) {
        context.folioPrefsDataStore.edit { it[Keys.AUTO_SCROLL_SPEED] = speed }
    }

    suspend fun setMeasurementCalibration(pageCm: Float, realPerCm: Float, unit: String) {
        context.folioPrefsDataStore.edit {
            it[Keys.MEASURE_PAGE_CM] = pageCm
            it[Keys.MEASURE_REAL_PER_CM] = realPerCm
            it[Keys.MEASURE_UNIT] = unit
        }
    }

    suspend fun setAuthorName(name: String) {
        context.folioPrefsDataStore.edit { it[Keys.AUTHOR_NAME] = name }
    }

    suspend fun saveUserProfile(
        fullName: String,
        email: String,
        phone: String,
        role: String,
        organization: String,
    ) {
        context.folioPrefsDataStore.edit {
            val cleanName = fullName.trim()
            it[Keys.USER_FULL_NAME] = cleanName
            it[Keys.USER_EMAIL] = email.trim()
            it[Keys.USER_PHONE] = phone.trim()
            it[Keys.USER_ROLE] = role.trim()
            it[Keys.USER_ORG] = organization.trim()
            if (cleanName.isNotBlank()) {
                it[Keys.AUTHOR_NAME] = cleanName
            }
        }
    }

    suspend fun setAiAssistantEnabled(enabled: Boolean) {
        context.folioPrefsDataStore.edit { it[Keys.AI_ENABLED] = enabled }
    }

    suspend fun updateAiConfiguration(
        provider: AiProviderType,
        openAiKey: String,
        geminiKey: String,
        anthropicKey: String,
        localUrl: String,
        localKey: String,
        customModel: String,
    ) {
        context.folioPrefsDataStore.edit {
            it[Keys.AI_PROVIDER] = provider.name
            it[Keys.OPENAI_KEY] = openAiKey.trim()
            it[Keys.GEMINI_KEY] = geminiKey.trim()
            it[Keys.ANTHROPIC_KEY] = anthropicKey.trim()
            it[Keys.LOCAL_ENDPOINT] = localUrl.trim()
            it[Keys.LOCAL_API_KEY] = localKey.trim()
            it[Keys.AI_CUSTOM_MODEL] = customModel.trim()
        }
    }

    suspend fun setSafTreeUri(uriString: String) {
        context.folioPrefsDataStore.edit { it[Keys.SAF_TREE_URI] = uriString }
    }

    suspend fun setHasCompletedIntro(completed: Boolean) {
        context.folioPrefsDataStore.edit { it[Keys.HAS_COMPLETED_INTRO] = completed }
    }

    suspend fun setHasCompletedHomeTour(completed: Boolean) {
        context.folioPrefsDataStore.edit { it[Keys.HAS_COMPLETED_HOME_TOUR] = completed }
    }

    suspend fun setUserAvatarPath(path: String) {
        context.folioPrefsDataStore.edit { it[Keys.USER_AVATAR_PATH] = path }
    }

    suspend fun setCustomGreetingTime(hour: Int, minute: Int) {
        context.folioPrefsDataStore.edit {
            it[Keys.CUSTOM_GREETING_HOUR] = hour
            it[Keys.CUSTOM_GREETING_MINUTE] = minute
        }
    }

    suspend fun setHasAcceptedTerms(accepted: Boolean) {
        context.folioPrefsDataStore.edit { it[Keys.HAS_ACCEPTED_TERMS] = accepted }
    }

    suspend fun setFolioAiNotifySubscribed(subscribed: Boolean) {
        context.folioPrefsDataStore.edit { it[Keys.FOLIO_AI_NOTIFY] = subscribed }
    }

    suspend fun setDefaultDocumentOpenMode(mode: String) {
        context.folioPrefsDataStore.edit { it[Keys.DEFAULT_OPEN_MODE] = mode }
    }

    suspend fun setHapticsEnabled(enabled: Boolean) {
        context.folioPrefsDataStore.edit { it[Keys.HAPTICS_ENABLED] = enabled }
    }
}
