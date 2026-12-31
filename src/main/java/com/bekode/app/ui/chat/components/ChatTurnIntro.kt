package com.bekode.app.ui.chat.components

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier

/**
 * Brand wordmark intro is disabled in the flat editorial UI: hand straight off
 * to the compact activity row without wasting vertical height or shimmering text.
 */
@Composable
internal fun ChatTurnIntro(
    started: Boolean,
    onFinished: () -> Unit,
    @Suppress("UNUSED_PARAMETER") modifier: Modifier = Modifier,
) {
    val finished by rememberUpdatedState(onFinished)
    LaunchedEffect(started) {
        finished()
    }
}
