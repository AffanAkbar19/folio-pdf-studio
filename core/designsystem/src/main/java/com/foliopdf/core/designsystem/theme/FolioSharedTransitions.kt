package com.foliopdf.core.designsystem.theme

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier

/**
 * Stable modifier hook retained for API compatibility; navigation uses crisp spring slide+fade
 * transitions without experimental LookaheadScope conflicts inside LazyColumn/Scaffold.
 */
@Composable
fun Modifier.folioSharedDocumentBounds(documentId: String): Modifier = this
