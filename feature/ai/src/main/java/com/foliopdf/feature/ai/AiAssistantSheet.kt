package com.foliopdf.feature.ai

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Send
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Flip
import androidx.compose.material.icons.outlined.School
import androidx.compose.material.icons.outlined.Summarize
import androidx.compose.material.icons.outlined.Translate
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import com.foliopdf.core.data.model.DocumentItem
import com.foliopdf.core.designsystem.components.FolioHairlineDivider
import com.foliopdf.core.designsystem.components.FolioPrimaryButton
import com.foliopdf.core.designsystem.components.FolioSecondaryButton
import com.foliopdf.core.designsystem.components.FolioSegmentedControl
import com.foliopdf.core.designsystem.components.FolioSheetHeader
import com.foliopdf.core.designsystem.components.FolioSurfaceCard
import com.foliopdf.core.designsystem.components.FolioTabularPill
import com.foliopdf.core.designsystem.theme.FolioTheme
import com.foliopdf.core.designsystem.theme.tabular
import kotlinx.coroutines.launch
import java.io.File
import java.util.UUID

private enum class AiAssistantTab(val label: String) {
    CHAT("Chat"),
    SUMMARY("Summary"),
    TRANSLATE("Translate"),
    STUDY("Study"),
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AiAssistantSheetContent(
    aiService: AiDocumentService,
    documentFile: File,
    documentTitle: String,
    currentPageIndex: Int,
    password: String?,
    spaceDocuments: List<DocumentItem> = emptyList(),
    onJumpToPage: (Int) -> Unit,
    onDismiss: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    var activeTab by remember { mutableStateOf(AiAssistantTab.CHAT) }
    var isLoading by remember { mutableStateOf(false) }

    // Chat state
    var queryText by remember { mutableStateOf("") }
    var chatMessages by remember { mutableStateOf<List<AiChatMessage>>(emptyList()) }
    var useSpaceScope by remember { mutableStateOf(false) }

    // Summary state
    var summaryDepth by remember { mutableStateOf(SummaryDepth.EXECUTIVE) }
    var summaryResult by remember { mutableStateOf<AiResponse?>(null) }

    // Translate state
    var selectedLanguage by remember { mutableStateOf("Spanish") }
    var translateCurrentPageOnly by remember { mutableStateOf(true) }
    var translationResult by remember { mutableStateOf<AiResponse?>(null) }

    // Study state
    var takeawaysResult by remember { mutableStateOf<AiResponse?>(null) }
    var flashcards by remember { mutableStateOf<List<StudyFlashcard>>(emptyList()) }
    var flippedCards = remember { mutableStateMapOf<Int, Boolean>() }
    var quizQuestions by remember { mutableStateOf<List<StudyQuizQuestion>>(emptyList()) }
    var selectedAnswers = remember { mutableStateMapOf<Int, Int>() }
    var studyMode by remember { mutableIntStateOf(0) } // 0 = Takeaways, 1 = Flashcards, 2 = Quiz

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(FolioTheme.colors.surface)
            .padding(bottom = 16.dp),
    ) {
        FolioSheetHeader(
            title = "Folio AI",
            subtitle = "powered by Creatrix Technologies · $documentTitle",
            onDismiss = onDismiss,
        )

        Spacer(modifier = Modifier.height(12.dp))

        FolioSegmentedControl(
            options = AiAssistantTab.entries.map { it to it.label },
            selected = activeTab,
            onSelect = { activeTab = it },
            modifier = Modifier.padding(horizontal = 16.dp),
        )

        Spacer(modifier = Modifier.height(12.dp))

        if (isLoading) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                CircularProgressIndicator(
                    modifier = Modifier.size(16.dp),
                    strokeWidth = 2.dp,
                    color = FolioTheme.colors.accent,
                )
                Text(
                    text = "Analyzing document...",
                    style = MaterialTheme.typography.bodySmall,
                    color = FolioTheme.colors.inkSecondary,
                )
            }
        }

        when (activeTab) {
            AiAssistantTab.CHAT -> {
                if (spaceDocuments.size > 1) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 4.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        FolioSegmentedControl(
                            options = listOf(false to "This Document", true to "Space (${spaceDocuments.size} PDFs)"),
                            selected = useSpaceScope,
                            onSelect = { useSpaceScope = it },
                        )
                    }
                }

                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 200.dp, max = 360.dp)
                        .padding(horizontal = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    if (chatMessages.isEmpty()) {
                        item {
                            FolioSurfaceCard(containerColor = FolioTheme.colors.surfaceSecondary) {
                                Column(modifier = Modifier.padding(14.dp)) {
                                    Text(
                                        text = "Ask questions grounded in this document",
                                        style = MaterialTheme.typography.titleSmall,
                                        color = FolioTheme.colors.inkPrimary,
                                    )
                                    Spacer(modifier = Modifier.height(4.dp))
                                    Text(
                                        text = "Responses include tappable page citations that jump directly to the referenced page.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = FolioTheme.colors.inkSecondary,
                                    )
                                    Spacer(modifier = Modifier.height(10.dp))
                                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                        listOf(
                                            "What are the main conclusions?",
                                            "List key dates and figures",
                                            "Identify any risks or obligations",
                                        ).forEach { suggestion ->
                                            Box(
                                                modifier = Modifier
                                                    .clip(RoundedCornerShape(8.dp))
                                                    .background(FolioTheme.colors.surface)
                                                    .border(1.dp, FolioTheme.colors.hairline, RoundedCornerShape(8.dp))
                                                    .clickable { queryText = suggestion }
                                                    .padding(horizontal = 10.dp, vertical = 6.dp),
                                            ) {
                                                Text(
                                                    text = suggestion,
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = FolioTheme.colors.inkPrimary,
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    items(chatMessages, key = { it.id }) { msg ->
                        FolioSurfaceCard(
                            containerColor = if (msg.isUser) FolioTheme.colors.accentSubtle else FolioTheme.colors.surfaceSecondary,
                            borderColor = if (msg.isUser) FolioTheme.colors.accent.copy(alpha = 0.25f) else FolioTheme.colors.hairline,
                        ) {
                            Column(modifier = Modifier.padding(12.dp)) {
                                Text(
                                    text = if (msg.isUser) "You" else msg.providerLabel.ifBlank { "Assistant" },
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (msg.isUser) FolioTheme.colors.accent else FolioTheme.colors.inkSecondary,
                                )
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(
                                    text = msg.content,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = FolioTheme.colors.inkPrimary,
                                )
                                if (msg.citedPages.isNotEmpty()) {
                                    Spacer(modifier = Modifier.height(8.dp))
                                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                        msg.citedPages.forEach { pageNum ->
                                            FolioTabularPill(
                                                text = "Page $pageNum",
                                                highlighted = true,
                                                modifier = Modifier.clickable {
                                                    onJumpToPage((pageNum - 1).coerceAtLeast(0))
                                                },
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    OutlinedTextField(
                        value = queryText,
                        onValueChange = { queryText = it },
                        modifier = Modifier.weight(1f),
                        placeholder = { Text("Ask about this document...") },
                        singleLine = true,
                        shape = RoundedCornerShape(10.dp),
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    IconButton(
                        enabled = queryText.isNotBlank() && !isLoading,
                        onClick = {
                            val prompt = queryText.trim()
                            queryText = ""
                            chatMessages = chatMessages + AiChatMessage(
                                id = UUID.randomUUID().toString(),
                                isUser = true,
                                content = prompt,
                            )
                            scope.launch {
                                isLoading = true
                                val resp = if (useSpaceScope && spaceDocuments.size > 1) {
                                    aiService.askMultiDocumentSpaceQuestion(spaceDocuments, prompt)
                                } else {
                                    aiService.askDocumentQuestion(documentFile, prompt, password)
                                }
                                chatMessages = chatMessages + AiChatMessage(
                                    id = UUID.randomUUID().toString(),
                                    isUser = false,
                                    content = resp.text,
                                    citedPages = OfflineExtractiveAssistant.extractPageCitations(resp.text),
                                    providerLabel = resp.providerLabel,
                                )
                                isLoading = false
                            }
                        },
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Outlined.Send,
                            contentDescription = "Send",
                            tint = FolioTheme.colors.accent,
                        )
                    }
                }
            }

            AiAssistantTab.SUMMARY -> {
                Column(modifier = Modifier.padding(horizontal = 16.dp)) {
                    FolioSegmentedControl(
                        options = SummaryDepth.entries.map { it to it.label },
                        selected = summaryDepth,
                        onSelect = { summaryDepth = it },
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    FolioPrimaryButton(
                        text = "Generate Summary",
                        icon = Icons.Outlined.Summarize,
                        enabled = !isLoading,
                        modifier = Modifier.fillMaxWidth(),
                        onClick = {
                            scope.launch {
                                isLoading = true
                                summaryResult = aiService.summarizeDocument(documentFile, summaryDepth, password)
                                isLoading = false
                            }
                        },
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    summaryResult?.let { resp ->
                        val cited = OfflineExtractiveAssistant.extractPageCitations(resp.text)
                        LazyColumn(modifier = Modifier.heightIn(max = 300.dp)) {
                            item {
                                FolioSurfaceCard(containerColor = FolioTheme.colors.surfaceSecondary) {
                                    Column(modifier = Modifier.padding(14.dp)) {
                                        Text(resp.providerLabel, style = MaterialTheme.typography.labelSmall, color = FolioTheme.colors.inkSecondary)
                                        Spacer(modifier = Modifier.height(6.dp))
                                        Text(resp.text, style = MaterialTheme.typography.bodyMedium, color = FolioTheme.colors.inkPrimary)
                                        if (cited.isNotEmpty()) {
                                            Spacer(modifier = Modifier.height(10.dp))
                                            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                                cited.forEach { p ->
                                                    FolioTabularPill(
                                                        text = "Page $p",
                                                        highlighted = true,
                                                        modifier = Modifier.clickable { onJumpToPage((p - 1).coerceAtLeast(0)) },
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            AiAssistantTab.TRANSLATE -> {
                val languages = listOf("Spanish", "French", "German", "Arabic", "Chinese", "Japanese", "Urdu", "Portuguese", "Italian")
                Column(modifier = Modifier.padding(horizontal = 16.dp)) {
                    FolioSegmentedControl(
                        options = listOf(true to "Current Page (${currentPageIndex + 1})", false to "Document Overview"),
                        selected = translateCurrentPageOnly,
                        onSelect = { translateCurrentPageOnly = it },
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        languages.forEach { lang ->
                            val selected = lang == selectedLanguage
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(if (selected) FolioTheme.colors.accentSubtle else FolioTheme.colors.surfaceSecondary)
                                    .border(1.dp, if (selected) FolioTheme.colors.accent else FolioTheme.colors.hairline, RoundedCornerShape(8.dp))
                                    .clickable { selectedLanguage = lang }
                                    .padding(horizontal = 10.dp, vertical = 6.dp),
                            ) {
                                Text(
                                    text = lang,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = if (selected) FolioTheme.colors.accent else FolioTheme.colors.inkPrimary,
                                )
                            }
                        }
                    }
                    Spacer(modifier = Modifier.height(12.dp))
                    FolioPrimaryButton(
                        text = "Translate to $selectedLanguage",
                        icon = Icons.Outlined.Translate,
                        enabled = !isLoading,
                        modifier = Modifier.fillMaxWidth(),
                        onClick = {
                            scope.launch {
                                isLoading = true
                                translationResult = aiService.translateContent(
                                    file = documentFile,
                                    pageIndex = if (translateCurrentPageOnly) currentPageIndex else null,
                                    customSelection = null,
                                    targetLanguage = selectedLanguage,
                                    password = password,
                                )
                                isLoading = false
                            }
                        },
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    translationResult?.let { resp ->
                        LazyColumn(modifier = Modifier.heightIn(max = 260.dp)) {
                            item {
                                FolioSurfaceCard(containerColor = FolioTheme.colors.surfaceSecondary) {
                                    Column(modifier = Modifier.padding(14.dp)) {
                                        Text(resp.providerLabel, style = MaterialTheme.typography.labelSmall, color = FolioTheme.colors.inkSecondary)
                                        Spacer(modifier = Modifier.height(6.dp))
                                        Text(resp.text, style = MaterialTheme.typography.bodyMedium, color = FolioTheme.colors.inkPrimary)
                                    }
                                }
                            }
                        }
                    }
                }
            }

            AiAssistantTab.STUDY -> {
                Column(modifier = Modifier.padding(horizontal = 16.dp)) {
                    FolioSegmentedControl(
                        options = listOf(0 to "Takeaways", 1 to "Flashcards", 2 to "Quiz"),
                        selected = studyMode,
                        onSelect = { studyMode = it },
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    when (studyMode) {
                        0 -> {
                            FolioPrimaryButton(
                                text = "Extract Key Takeaways",
                                icon = Icons.Outlined.AutoAwesome,
                                enabled = !isLoading,
                                modifier = Modifier.fillMaxWidth(),
                                onClick = {
                                    scope.launch {
                                        isLoading = true
                                        takeawaysResult = aiService.generateStudyTakeaways(documentFile, password)
                                        isLoading = false
                                    }
                                },
                            )
                            Spacer(modifier = Modifier.height(10.dp))
                            takeawaysResult?.let { resp ->
                                LazyColumn(modifier = Modifier.heightIn(max = 280.dp)) {
                                    item {
                                        FolioSurfaceCard(containerColor = FolioTheme.colors.surfaceSecondary) {
                                            Column(modifier = Modifier.padding(14.dp)) {
                                                Text(resp.text, style = MaterialTheme.typography.bodyMedium, color = FolioTheme.colors.inkPrimary)
                                            }
                                        }
                                    }
                                }
                            }
                        }
                        1 -> {
                            FolioPrimaryButton(
                                text = "Generate Flashcards",
                                icon = Icons.Outlined.Flip,
                                enabled = !isLoading,
                                modifier = Modifier.fillMaxWidth(),
                                onClick = {
                                    scope.launch {
                                        isLoading = true
                                        flippedCards.clear()
                                        flashcards = aiService.generateFlashcards(documentFile, password)
                                        isLoading = false
                                    }
                                },
                            )
                            Spacer(modifier = Modifier.height(10.dp))
                            LazyColumn(
                                modifier = Modifier.heightIn(max = 290.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                items(flashcards.indices.toList()) { idx ->
                                    val card = flashcards[idx]
                                    val flipped = flippedCards[idx] == true
                                    FolioSurfaceCard(
                                        containerColor = if (flipped) FolioTheme.colors.accentSubtle else FolioTheme.colors.surfaceSecondary,
                                        onClick = { flippedCards[idx] = !flipped },
                                    ) {
                                        Column(modifier = Modifier.padding(14.dp)) {
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.SpaceBetween,
                                                verticalAlignment = Alignment.CenterVertically,
                                            ) {
                                                Text(
                                                    text = if (flipped) "Answer" else "Prompt ${idx + 1} (Tap to flip)",
                                                    style = MaterialTheme.typography.labelSmall.tabular(),
                                                    color = FolioTheme.colors.inkSecondary,
                                                )
                                                card.pageCitation?.let { p ->
                                                    FolioTabularPill(
                                                        text = "Page $p",
                                                        highlighted = true,
                                                        modifier = Modifier.clickable { onJumpToPage((p - 1).coerceAtLeast(0)) },
                                                    )
                                                }
                                            }
                                            Spacer(modifier = Modifier.height(6.dp))
                                            Text(
                                                text = if (flipped) card.back else card.front,
                                                style = MaterialTheme.typography.bodyMedium,
                                                color = FolioTheme.colors.inkPrimary,
                                            )
                                        }
                                    }
                                }
                            }
                        }
                        2 -> {
                            FolioPrimaryButton(
                                text = "Build Comprehension Quiz",
                                icon = Icons.Outlined.School,
                                enabled = !isLoading,
                                modifier = Modifier.fillMaxWidth(),
                                onClick = {
                                    scope.launch {
                                        isLoading = true
                                        selectedAnswers.clear()
                                        quizQuestions = aiService.generateQuiz(documentFile, password)
                                        isLoading = false
                                    }
                                },
                            )
                            Spacer(modifier = Modifier.height(10.dp))
                            LazyColumn(
                                modifier = Modifier.heightIn(max = 290.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                items(quizQuestions.indices.toList()) { qIdx ->
                                    val q = quizQuestions[qIdx]
                                    val picked = selectedAnswers[qIdx]
                                    FolioSurfaceCard(containerColor = FolioTheme.colors.surfaceSecondary) {
                                        Column(modifier = Modifier.padding(14.dp)) {
                                            Text(
                                                text = "Question ${qIdx + 1}",
                                                style = MaterialTheme.typography.labelSmall.tabular(),
                                                color = FolioTheme.colors.inkSecondary,
                                            )
                                            Spacer(modifier = Modifier.height(4.dp))
                                            Text(
                                                text = q.question,
                                                style = MaterialTheme.typography.bodyMedium,
                                                color = FolioTheme.colors.inkPrimary,
                                            )
                                            Spacer(modifier = Modifier.height(8.dp))
                                            q.options.forEachIndexed { optIdx, optText ->
                                                val isPicked = picked == optIdx
                                                val isCorrect = optIdx == q.correctIndex
                                                val borderCol = when {
                                                    picked == null -> FolioTheme.colors.hairline
                                                    isCorrect -> FolioTheme.colors.success
                                                    isPicked -> FolioTheme.colors.destructive
                                                    else -> FolioTheme.colors.hairline
                                                }
                                                Row(
                                                    modifier = Modifier
                                                        .fillMaxWidth()
                                                        .padding(vertical = 3.dp)
                                                        .clip(RoundedCornerShape(8.dp))
                                                        .background(FolioTheme.colors.surface)
                                                        .border(1.dp, borderCol, RoundedCornerShape(8.dp))
                                                        .clickable { selectedAnswers[qIdx] = optIdx }
                                                        .padding(horizontal = 12.dp, vertical = 8.dp),
                                                    verticalAlignment = Alignment.CenterVertically,
                                                ) {
                                                    Text(
                                                        text = "${('A' + optIdx)}. $optText",
                                                        style = MaterialTheme.typography.bodySmall,
                                                        color = FolioTheme.colors.inkPrimary,
                                                        modifier = Modifier.weight(1f),
                                                    )
                                                    if (picked != null && isCorrect) {
                                                        Icon(
                                                            imageVector = Icons.Outlined.CheckCircle,
                                                            contentDescription = null,
                                                            tint = FolioTheme.colors.success,
                                                            modifier = Modifier.size(16.dp),
                                                        )
                                                    }
                                                }
                                            }
                                            AnimatedVisibility(visible = picked != null) {
                                                Column {
                                                    Spacer(modifier = Modifier.height(8.dp))
                                                    FolioHairlineDivider()
                                                    Spacer(modifier = Modifier.height(6.dp))
                                                    Text(
                                                        text = q.explanation,
                                                        style = MaterialTheme.typography.bodySmall,
                                                        color = FolioTheme.colors.inkSecondary,
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
