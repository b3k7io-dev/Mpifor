package com.bekode.app.ui.chat.components

import androidx.compose.runtime.CompositionLocalProvider
import com.bekode.app.ui.theme.LocalHarnessGlassBackdrop
import com.bekode.app.ui.theme.LocalHarnessGlassChromeBackdrop
import com.bekode.app.ui.theme.harnessGlassChrome
import com.bekode.app.ui.theme.harnessGlass
import com.bekode.app.data.SteeringMode
import com.bekode.app.ui.theme.LocalHarnessGlass
import com.bekode.app.ui.theme.HarnessGlassMode
import com.bekode.app.ui.common.ExpressiveDropdownMenu as DropdownMenu
import com.bekode.app.ui.common.ExpressiveDropdownMenuItem as DropdownMenuItem

import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.input.key.isShiftPressed
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.Key

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.foundation.indication
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.content.MediaType
import androidx.compose.foundation.content.consume
import androidx.compose.foundation.content.contentReceiver
import androidx.compose.foundation.content.hasMediaType
import androidx.compose.foundation.text.input.TextFieldDecorator
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.text.TextRange
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AltRoute
import androidx.compose.material.icons.rounded.HourglassTop
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.EditNote
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import com.bekode.app.ui.theme.HarnessGlassSurface as Surface
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.layoutId
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.res.painterResource
import com.bekode.app.R
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.bekode.app.ui.theme.defaultEffectsSpec
import com.bekode.app.ui.common.ExpressiveIconButton
import com.bekode.app.ui.theme.expressiveEffectsSpec
import com.bekode.app.ui.theme.expressiveSpatialSpec

/**
 * The message composer with a floating mobile pill that gently opens on focus:
 * - Theme-colored Send/Stop button
 * - Soft-square leading button for attachments, skills, context ring, and scheduling
 * - Prompt improver and /btw side-question controls
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class, androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
internal fun MessageComposer(
    busy: Boolean,
    value: TextFieldValue,
    attachedSkills: List<String>,
    onValueChange: (TextFieldValue) -> Unit,
    onRemoveSkill: (String) -> Unit,
    onSend: () -> Unit,
    onStop: () -> Unit,
    onAttachImage: () -> Unit,
    onAttachFile: () -> Unit,
    hasAttachments: Boolean = false,
    sendAllowed: Boolean = true,
    onSchedule: (() -> Unit)? = null,
    scheduleUnavailableReason: String? = null,
    chatOnly: Boolean = false,
    /** Shown beside the queue button while busy: ask the typed text as a /btw side question. */
    onAskAside: (() -> Unit)? = null,
    /** Rewrites the typed draft for review; null hides the button beside the field. */
    onImprovePrompt: (() -> Unit)? = null,
    /** Coding-only context ring drawn around the + button; long-press opens its details. */
    contextRing: ContextRing? = null,
    /** Coding-only permission mode control, anchored immediately to the left of the text field. */
    permissionControl: (@Composable () -> Unit)? = null,
    modifier: Modifier = Modifier,
    attachments: @Composable () -> Unit = {},
    /** Images pasted or inserted from the keyboard; null leaves image paste off. */
    onPasteImages: ((List<android.net.Uri>) -> Unit)? = null,
    /** Coding-only: holding send while the agent works picks when this one message is read. */
    onSendSteered: ((SteeringMode) -> Unit)? = null,
    /** Optional compact status strip rendered inside the top of the floating composer card. */
    statusStrip: (@Composable () -> Unit)? = null,
) {
    val uiContext = androidx.compose.ui.platform.LocalContext.current
    val desktop = com.bekode.app.ui.LocalDesktopLayout.current
    val desktopInput = com.bekode.app.ui.LocalDesktopInput.current
    val inputFocus = com.bekode.app.ui.LocalComposerFocus.current
    val focusManager = LocalFocusManager.current
    var focused by remember { mutableStateOf(false) }
    var inputLineCount by remember { mutableIntStateOf(1) }
    // A draft that wraps moves above the buttons, so a narrow phone keeps more than two
    // words per line. It moves back only once the text clearly fits beside them again.
    var stacked by remember { mutableStateOf(false) }
    var besideButtonsWidth by remember { mutableFloatStateOf(0f) }
    val inputAlignment = if (inputLineCount > 1) Alignment.Bottom else Alignment.CenterVertically

    // The field keeps its own TextFieldState (the only kind that can receive pasted
    // images), mirrored to the caller's TextFieldValue in both directions.
    val fieldState = rememberTextFieldState(value.text, value.selection)
    // The improve button waits until typing pauses and hides again on the next keystroke.
    val liveText = fieldState.text.toString()
    var settledText by remember { mutableStateOf(liveText) }
    LaunchedEffect(liveText) {
        kotlinx.coroutines.delay(IMPROVE_BUTTON_PAUSE_MS)
        settledText = liveText
    }
    val typingPaused = settledText == liveText
    val improveShown by animateFloatAsState(
        if (typingPaused) 1f else 0f,
        if (typingPaused) androidx.compose.animation.core.spring(
            dampingRatio = 0.5f,
            stiffness = androidx.compose.animation.core.Spring.StiffnessMediumLow,
        ) else tween(120),
        label = "improveShown",
    )
    val echo = remember { arrayOf(value) }
    val latestOnValueChange by rememberUpdatedState(onValueChange)
    SideEffect {
        val last = echo[0]
        if (value.text != last.text || value.selection != last.selection) {
            echo[0] = value
            if (fieldState.text.toString() != value.text || fieldState.selection != value.selection) {
                fieldState.edit {
                    replace(0, length, value.text)
                    selection = TextRange(value.selection.start.coerceIn(0, length), value.selection.end.coerceIn(0, length))
                }
            }
        }
    }
    LaunchedEffect(fieldState) {
        snapshotFlow { TextFieldValue(fieldState.text.toString(), fieldState.selection, fieldState.composition) }
            .collect { next ->
                val last = echo[0]
                if (next.text != last.text || next.selection != last.selection) {
                    echo[0] = next
                    latestOnValueChange(next)
                }
            }
    }

    val density = LocalDensity.current
    val canSend = value.text.isNotBlank() || attachedSkills.isNotEmpty() || hasAttachments
    val showQueueSend = busy && canSend
    val showStopOnly = busy && !canSend

    val ringAlpha by animateFloatAsState(
        targetValue = if (focused) 1f else 0f,
        animationSpec = defaultEffectsSpec(),
        label = "composerRing",
    )

    val scheme = MaterialTheme.colorScheme
    val buttonColor by animateColorAsState(
        targetValue = when {
            showStopOnly -> scheme.surfaceContainerHighest
            canSend -> scheme.primary
            else -> scheme.surfaceContainerHigh
        },
        animationSpec = expressiveEffectsSpec(),
        label = "sendColor",
    )
    val iconColor by animateColorAsState(
        targetValue = when {
            showStopOnly -> scheme.onSurface
            canSend -> scheme.onPrimary
            else -> scheme.onSurfaceVariant
        },
        animationSpec = expressiveEffectsSpec(),
        label = "sendIconColor",
    )

    val actionSize = if (desktopInput) 34.dp else if (desktop) 40.dp else 34.dp
    val slotSize = if (desktopInput) 38.dp else if (desktop) 44.dp else 40.dp
    val leading: @Composable () -> Unit = {
        ComposerLeadingButton(
            onPickImage = onAttachImage,
            onPickFile = onAttachFile,
            onSchedule = onSchedule,
            scheduleUnavailableReason = scheduleUnavailableReason,
            size = actionSize,
            contextRing = if (chatOnly) null else contextRing,
        )
    }

    val field: @Composable () -> Unit = {
        Box(
            modifier = Modifier.fillMaxWidth(),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = if (!desktop || desktopInput) 4.dp else 12.dp),
            ) {
                val inputTextStyle = MaterialTheme.typography.bodyLarge.copy(
                    color = MaterialTheme.colorScheme.onSurface,
                    platformStyle = PlatformTextStyle(includeFontPadding = false),
                    lineHeightStyle = LineHeightStyle(LineHeightStyle.Alignment.Center, LineHeightStyle.Trim.None),
                )
                val inputPadding = if (desktop && !desktopInput) 12.dp else 10.dp
                val heightLimit = if (desktopInput || !desktop) 140.dp else 180.dp
                var measuredLineHeight by remember(density, inputTextStyle) { mutableStateOf<Dp?>(null) }
                val lineHeight = measuredLineHeight ?: with(density) { inputTextStyle.lineHeight.toDp() }
                val visibleLines = ((heightLimit - inputPadding * 2) / lineHeight).toInt().coerceIn(1, 6)
                BasicTextField(
                    state = fieldState,
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(max = lineHeight * visibleLines + inputPadding * 2)
                        .then(inputFocus?.let { Modifier.focusRequester(it) } ?: Modifier)
                        .semantics { contentDescription = uiContext.getString(R.string.ui_message_input) }
                        .onFocusChanged { focused = it.isFocused }
                        .then(if (onPasteImages == null) Modifier else Modifier.contentReceiver { content ->
                            if (!content.hasMediaType(MediaType.Image)) content
                            else {
                                val uris = mutableListOf<android.net.Uri>()
                                val rest = content.consume { item -> item.uri?.also { uris += it } != null }
                                if (uris.isNotEmpty()) onPasteImages(uris)
                                rest
                            }
                        })
                        .onPreviewKeyEvent { event ->
                            if (desktopInput && !event.isCtrlPressed && event.key == Key.Tab) {
                                if (event.type == KeyEventType.KeyDown) focusManager.moveFocus(
                                    if (event.isShiftPressed) FocusDirection.Previous else FocusDirection.Next,
                                )
                                true
                            } else if (desktop && event.isCtrlPressed && (event.key == Key.Enter || event.key == Key.NumPadEnter)) {
                                if (event.type == KeyEventType.KeyUp && canSend && sendAllowed) onSend()
                                true
                            } else false
                        },
                    textStyle = inputTextStyle,
                    onTextLayout = { getResult ->
                        getResult()?.let { result ->
                            inputLineCount = result.lineCount
                            if (!stacked) besideButtonsWidth = result.size.width.toFloat()
                            stacked = !desktop && if (!stacked) result.lineCount > 1 else
                                !(result.lineCount == 1 && result.getLineRight(0) < besideButtonsWidth * 0.85f)
                            if (result.lineCount > 0) measuredLineHeight =
                                (result.getLineBottom(0) - result.getLineTop(0)).toDp()
                        }
                    },
                    lineLimits = TextFieldLineLimits.MultiLine(minHeightInLines = 1, maxHeightInLines = visibleLines),
                    cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                    keyboardOptions = KeyboardOptions(
                        capitalization = KeyboardCapitalization.Sentences,
                        imeAction = ImeAction.Default,
                    ),
                    decorator = TextFieldDecorator { innerTextField ->
                        Box(
                            Modifier.fillMaxWidth()
                                .heightIn(min = if (desktop && !desktopInput) 72.dp else 44.dp)
                                .padding(vertical = inputPadding),
                            contentAlignment = Alignment.CenterStart,
                        ) {
                            if (fieldState.text.isEmpty()) Text(
                                text = when {
                                    attachedSkills.isNotEmpty() -> uiContext.getString(R.string.ui_add_a_note_or_send)
                                    busy -> uiContext.getString(R.string.ui_queue_message)
                                    desktop && !chatOnly -> uiContext.getString(R.string.ui_describe_a_task)
                                    else -> uiContext.getString(R.string.ui_message)
                                },
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                style = inputTextStyle,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Layout(content = { innerTextField() }, modifier = Modifier.fillMaxWidth()) { measurables, constraints ->
                                val width = if (constraints.hasBoundedWidth) constraints.maxWidth else constraints.minWidth
                                val placeable = measurables.firstOrNull()?.measure(
                                    constraints.copy(minWidth = width, maxWidth = width),
                                )
                                layout(width, placeable?.height ?: 0) { placeable?.place(0, 0) }
                            }
                        }
                    },
                )
            }
        }
    }

    val trailing: @Composable () -> Unit = {
        when {
            showQueueSend && onSendSteered != null -> QueueSendButton(
                size = actionSize,
                enabled = sendAllowed,
                onSend = onSend,
                onSendSteered = onSendSteered,
            )

            showQueueSend -> {
                ExpressiveIconButton(
                    preserveFill = true,
                    onClick = { if (sendAllowed) onSend() },
                    enabled = sendAllowed,
                    modifier = Modifier.size(actionSize)
                        .semantics { contentDescription = uiContext.getString(R.string.ui_queue_message) },
                    shape = CircleShape,
                    colors = IconButtonDefaults.iconButtonColors(
                        containerColor = scheme.primary,
                        contentColor = scheme.onPrimary,
                    ),
                ) {
                    Icon(painterResource(R.drawable.ic_chat_arrow_up), null, Modifier.size(18.dp))
                }
            }

            showStopOnly -> {
                ExpressiveIconButton(
                    preserveFill = true,
                    onClick = { onStop() },
                    modifier = Modifier.size(actionSize)
                        .semantics { contentDescription = uiContext.getString(R.string.settings_action_stop) },
                    shape = CircleShape,
                    colors = IconButtonDefaults.iconButtonColors(containerColor = buttonColor, contentColor = iconColor),
                ) {
                    StopGlyph(color = iconColor, size = 18.dp)
                }
            }

            canSend -> {
                ExpressiveIconButton(
                    preserveFill = true,
                    onClick = { if (sendAllowed) onSend() },
                    enabled = sendAllowed,
                    modifier = Modifier.size(actionSize)
                        .semantics { contentDescription = uiContext.getString(R.string.ui_send_message) },
                    shape = CircleShape,
                    colors = IconButtonDefaults.iconButtonColors(containerColor = buttonColor, contentColor = iconColor),
                ) {
                    Icon(painterResource(R.drawable.ic_chat_arrow_up), null, Modifier.size(18.dp))
                }
            }

            else -> {
                ExpressiveIconButton(
                    preserveFill = true,
                    onClick = {},
                    enabled = false,
                    modifier = Modifier.size(actionSize)
                        .semantics { contentDescription = uiContext.getString(R.string.ui_send_message) },
                    shape = CircleShape,
                    colors = IconButtonDefaults.iconButtonColors(
                        disabledContainerColor = scheme.surfaceContainerHigh,
                        disabledContentColor = scheme.onSurfaceVariant.copy(alpha = 0.65f),
                    ),
                ) {
                    Icon(painterResource(R.drawable.ic_chat_arrow_up), null, Modifier.size(18.dp))
                }
            }
        }
    }

    val askAsideShown = showQueueSend && onAskAside != null
    val composerContent: @Composable () -> Unit = {
        CompositionLocalProvider(
            LocalHarnessGlassBackdrop provides (LocalHarnessGlassChromeBackdrop.current ?: LocalHarnessGlassBackdrop.current),
        ) {
            Column(
                Modifier.animateContentSize(
                    animationSpec = expressiveSpatialSpec(),
                    alignment = Alignment.BottomCenter,
                ),
            ) {
                statusStrip?.invoke()
                if (attachedSkills.isNotEmpty()) AttachedSkillsRow(attachedSkills, onRemoveSkill)
                attachments()
                ComposerInputLayout(
                    stacked = stacked && !desktop,
                    bottomAligned = inputAlignment == Alignment.Bottom,
                    modifier = Modifier.fillMaxWidth().padding(
                        horizontal = 8.dp,
                        vertical = 4.dp,
                    ),
                ) {
                    Box(Modifier.layoutId(ComposerSlot.LEADING).width(slotSize), contentAlignment = Alignment.Center) { leading() }
                    if (!chatOnly) permissionControl?.let { control ->
                        Box(Modifier.layoutId(ComposerSlot.PERMISSION).width(38.dp), contentAlignment = Alignment.Center) { control() }
                    }
                    Box(Modifier.layoutId(ComposerSlot.FIELD)) { field() }
                    if (onImprovePrompt != null && value.text.isNotBlank() && !busy && !value.text.trimStart().startsWith("/")) {
                        Box(Modifier.layoutId(ComposerSlot.IMPROVE).size(48.dp, actionSize), contentAlignment = Alignment.Center) {
                            if (improveShown > 0f) ImprovePromptButton(
                                modifier = Modifier.graphicsLayer {
                                    alpha = improveShown.coerceIn(0f, 1f)
                                    scaleX = .4f + .6f * improveShown
                                    scaleY = .4f + .6f * improveShown
                                    rotationZ = (1f - improveShown) * -90f
                                },
                                onClick = { if (typingPaused) onImprovePrompt() },
                            )
                        }
                    }
                    if (askAsideShown && onAskAside != null) {
                        Box(Modifier.layoutId(ComposerSlot.ASIDE).width(slotSize), contentAlignment = Alignment.Center) {
                            AskAsideButton(actionSize, onAskAside)
                        }
                    }
                    Box(Modifier.layoutId(ComposerSlot.SEND).width(slotSize), contentAlignment = Alignment.Center) {
                        trailing()
                    }
                }
            }
        }
    }

    val darkComposer = com.bekode.app.ui.common.isLiquidDarkTheme()
    val focusedRing = ringAlpha.coerceIn(0f, 1f)
    val glassFill = com.bekode.app.ui.common.LiquidGlassTokens.fillBrush(darkComposer, elevated = true)
    val outlineBrush = if (focusedRing > 0.05f) {
        androidx.compose.ui.graphics.SolidColor(
            androidx.compose.ui.graphics.lerp(
                scheme.outlineVariant,
                scheme.primary.copy(alpha = 0.78f),
                focusedRing,
            )
        )
    } else {
        com.bekode.app.ui.common.LiquidGlassTokens.borderBrush(darkComposer, strong = true)
    }
    val pillShape = RoundedCornerShape(26.dp)
    if (!desktop) {
        Column(
            modifier.fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 8.dp)
                .testTag("message-composer")
                .shadow(elevation = 6.dp, shape = pillShape, clip = false)
                .clip(pillShape)
                .background(glassFill, pillShape)
                .border(1.dp, outlineBrush, pillShape),
        ) { composerContent() }
    } else {
        val desktopShape = RoundedCornerShape(22.dp)
        Column(
            modifier.fillMaxWidth()
                .padding(horizontal = if (desktopInput) 12.dp else 16.dp, vertical = if (desktopInput) 6.dp else 8.dp)
                .clip(desktopShape)
                .background(glassFill, desktopShape)
                .border(1.dp, outlineBrush, desktopShape),
        ) { composerContent() }
    }
}

/** The skills going with this message, on their own line so the text field keeps its width. Tap one to remove it. */
@Composable
private fun AttachedSkillsRow(skills: List<String>, onRemove: (String) -> Unit) {
    val removeLabel = androidx.compose.ui.res.stringResource(R.string.ui_remove_skill)
    val scroll = rememberScrollState()
    LaunchedEffect(skills.size, scroll.maxValue) { scroll.animateScrollTo(scroll.maxValue) }
    Row(
        Modifier.fillMaxWidth().horizontalScroll(scroll).padding(start = 12.dp, end = 12.dp, top = 4.dp).testTag("composer-skills"),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        skills.forEach { skill ->
            androidx.compose.runtime.key(skill) {
                Surface(
                    shape = RoundedCornerShape(6.dp),
                    color = MaterialTheme.colorScheme.secondaryContainer,
                    contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    onClick = { onRemove(skill) },
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                        modifier = Modifier.padding(start = 12.dp, end = 8.dp, top = 6.dp, bottom = 6.dp),
                    ) {
                        Text(
                            skill,
                            style = MaterialTheme.typography.labelMedium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.widthIn(max = 180.dp),
                        )
                        Icon(Icons.Filled.Close, contentDescription = removeLabel, modifier = Modifier.size(14.dp))
                    }
                }
            }
        }
    }
}

@Composable
private fun ImprovePromptButton(modifier: Modifier = Modifier, onClick: () -> Unit) {
    val uiContext = androidx.compose.ui.platform.LocalContext.current
    Box(
        modifier = modifier
            .padding(start = 2.dp)
            .size(36.dp)
            .clip(CircleShape)
            .clickable { onClick() }
            .semantics { contentDescription = uiContext.getString(R.string.prompt_improve_action) }
            .testTag("composer-improve-prompt"),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            Icons.Outlined.EditNote,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(19.dp),
        )
    }
}

@Composable
private fun AskAsideButton(size: Dp, onClick: () -> Unit) {
    val uiContext = androidx.compose.ui.platform.LocalContext.current
    ExpressiveIconButton(
        preserveFill = true,
        onClick = { onClick() },
        modifier = Modifier.size(size).testTag("composer-ask-aside")
            .semantics { contentDescription = uiContext.getString(R.string.btw_composer_action) },
        shape = RoundedCornerShape(size / 2),
        colors = IconButtonDefaults.iconButtonColors(
            containerColor = MaterialTheme.colorScheme.tertiaryContainer,
            contentColor = MaterialTheme.colorScheme.onTertiaryContainer,
        ),
    ) {
        Icon(painterResource(R.drawable.ic_chat_btw), null, Modifier.size(19.dp))
    }
}

// ---------------------------------------------------------------------------
// Leading Attachment Button
// ---------------------------------------------------------------------------

@Composable
private fun ComposerLeadingButton(
    onPickImage: () -> Unit,
    onPickFile: () -> Unit,
    onSchedule: (() -> Unit)?,
    scheduleUnavailableReason: String?,
    size: Dp = 52.dp,
    contextRing: ContextRing? = null,
) {
    val uiContext = androidx.compose.ui.platform.LocalContext.current
    var expanded by remember { mutableStateOf(false) }
    var contextOpen by remember { mutableStateOf(false) }

    Box {
        if (contextRing != null) ContextRingPlusButton(
            meter = contextRing.meter,
            active = expanded || contextOpen,
            size = size,
            onClick = { expanded = true },
            onLongClick = { contextOpen = true },
        ) else ExpressiveIconButton(
            onClick = { expanded = true },
            glassDecoration = false,
            modifier = Modifier.size(size)
                .semantics { contentDescription = uiContext.getString(R.string.ui_message_actions) },
            shape = if (LocalHarnessGlass.current.mode != HarnessGlassMode.OFF) CircleShape else RoundedCornerShape(17.dp),
            colors = IconButtonDefaults.iconButtonColors(
                containerColor = if (expanded) MaterialTheme.colorScheme.secondaryContainer else Color.Transparent,
                contentColor = if (expanded) MaterialTheme.colorScheme.onSecondaryContainer else MaterialTheme.colorScheme.onSurfaceVariant,
            ),
        ) {
            Icon(painterResource(R.drawable.ic_chat_plus), null, Modifier.size(18.dp))
        }

        DropdownMenu(
            expanded = expanded,
            onDismissRequest = { expanded = false },
        ) {
            if (contextRing != null) {
                DropdownMenuItem(
                    text = {
                        Column {
                            Text(uiContext.getString(R.string.ui_context_and_usage))
                            Text(
                                contextRing.meter.summary,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    },
                    leadingIcon = { ContextRingGlyph(contextRing.meter) },
                    onClick = { expanded = false; contextOpen = true },
                    modifier = Modifier.testTag("composer-context-item"),
                )
                androidx.compose.material3.HorizontalDivider()
            }
            DropdownMenuItem(
                text = { Text(uiContext.getString(R.string.ui_photo_or_image)) },
                leadingIcon = { ImageGlyph(color = MaterialTheme.colorScheme.onSurfaceVariant, size = 18.dp) },
                onClick = {
                    expanded = false
                    onPickImage()
                },
            )
            DropdownMenuItem(
                text = { Text(uiContext.getString(R.string.ui_any_file)) },
                leadingIcon = {
                    Icon(
                        Icons.Outlined.Description,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(18.dp),
                    )
                },
                onClick = {
                    expanded = false
                    onPickFile()
                },
            )
            if (onSchedule != null) {
                androidx.compose.material3.HorizontalDivider()
                DropdownMenuItem(
                    text = {
                        Column {
                            Text(uiContext.getString(R.string.ui_schedule_message))
                            scheduleUnavailableReason?.let { Text(it, style = MaterialTheme.typography.labelSmall) }
                        }
                    },
                    leadingIcon = { Icon(Icons.Outlined.Schedule, null) },
                    enabled = scheduleUnavailableReason == null,
                    onClick = { expanded = false; onSchedule() },
                )
            }
        }
        contextRing?.popover?.invoke(contextOpen) { contextOpen = false }
    }
}

@Composable
private fun ContextRingPlusButton(
    meter: ContextMeter,
    active: Boolean,
    size: Dp,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
) {
    val uiContext = androidx.compose.ui.platform.LocalContext.current
    val scheme = MaterialTheme.colorScheme
    val interactions = remember { MutableInteractionSource() }
    val pressed by interactions.collectIsPressedAsState()
    val scale by animateFloatAsState(if (pressed) .88f else 1f, expressiveSpatialSpec(), label = "plusRingScale")
    val container by animateColorAsState(if (active) scheme.secondaryContainer else Color.Transparent, expressiveEffectsSpec(), label = "plusRingContainer")
    val glyph by animateColorAsState(if (active) scheme.onSecondaryContainer else scheme.onSurfaceVariant, expressiveEffectsSpec(), label = "plusRingGlyph")
    val actions = uiContext.getString(R.string.ui_message_actions)
    val contextLabel = uiContext.getString(R.string.ui_context_and_usage)
    Box(
        Modifier.size(size)
            .combinedClickable(
                interactionSource = interactions,
                indication = null,
                onClickLabel = actions,
                role = androidx.compose.ui.semantics.Role.Button,
                onLongClickLabel = contextLabel,
                onLongClick = onLongClick,
                onClick = onClick,
            )
            .semantics {
                contentDescription = actions
                stateDescription = "$contextLabel: ${meter.summary}"
            }
            .testTag("composer-plus"),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            Modifier.size(34.dp)
                .graphicsLayer { scaleX = scale; scaleY = scale }
                .clip(CircleShape)
                .background(container)
                .indication(interactions, ripple()),
            contentAlignment = Alignment.Center,
        ) {
            Icon(painterResource(R.drawable.ic_chat_plus), null, Modifier.size(19.dp), tint = glyph)
        }
    }
}

@Composable
private fun QueueSendButton(
    size: Dp,
    enabled: Boolean,
    onSend: () -> Unit,
    onSendSteered: (SteeringMode) -> Unit,
) {
    val uiContext = androidx.compose.ui.platform.LocalContext.current
    val scheme = MaterialTheme.colorScheme
    var menuOpen by remember { mutableStateOf(false) }
    val interactions = remember { MutableInteractionSource() }
    val pressed by interactions.collectIsPressedAsState()
    val shape = CircleShape
    val fill = if (enabled) scheme.primary else scheme.primary.copy(alpha = .38f)
    val sendLabel = uiContext.getString(R.string.ui_queue_message)
    val chooseLabel = uiContext.getString(R.string.steering_send_menu_label)
    Box {
        Box(
            Modifier.size(size)
                .combinedClickable(
                    interactionSource = interactions,
                    indication = null,
                    enabled = enabled,
                    role = androidx.compose.ui.semantics.Role.Button,
                    onClickLabel = sendLabel,
                    onLongClickLabel = chooseLabel,
                    onLongClick = { menuOpen = true },
                    onClick = { onSend() },
                )
                .semantics { contentDescription = sendLabel }
                .testTag("composer-queue-send"),
            contentAlignment = Alignment.Center,
        ) {
            Box(
                Modifier.size(size.coerceAtMost(36.dp))
                    .clip(shape)
                    .background(fill)
                    .indication(interactions, ripple(color = scheme.onPrimary)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(painterResource(R.drawable.ic_chat_arrow_up), null, Modifier.size(18.dp), tint = scheme.onPrimary)
            }
        }
        DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
            Text(
                chooseLabel,
                style = MaterialTheme.typography.labelLarge,
                color = scheme.onSurfaceVariant,
                modifier = Modifier.padding(start = 18.dp, end = 18.dp, top = 8.dp, bottom = 4.dp),
            )
            SteerMenuItem(
                icon = Icons.Rounded.AltRoute,
                title = uiContext.getString(R.string.steering_send_steer),
                detail = uiContext.getString(R.string.steering_send_steer_desc),
                container = scheme.primaryContainer,
                content = scheme.onPrimaryContainer,
                tag = "composer-steer-next-step",
            ) { menuOpen = false; onSendSteered(SteeringMode.AH_AUTO) }
            SteerMenuItem(
                icon = Icons.Rounded.HourglassTop,
                title = uiContext.getString(R.string.steering_send_after),
                detail = uiContext.getString(R.string.steering_send_after_desc),
                container = scheme.tertiaryContainer,
                content = scheme.onTertiaryContainer,
                tag = "composer-steer-after-task",
            ) { menuOpen = false; onSendSteered(SteeringMode.AFTER_TASK) }
        }
    }
}

@Composable
private fun SteerMenuItem(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    detail: String,
    container: Color,
    content: Color,
    tag: String,
    onClick: () -> Unit,
) {
    DropdownMenuItem(
        text = {
            Column(Modifier.padding(vertical = 8.dp)) {
                Text(title, style = MaterialTheme.typography.titleSmall)
                Text(detail, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        },
        leadingIcon = {
            Box(Modifier.size(36.dp).clip(RoundedCornerShape(12.dp)).background(container), contentAlignment = Alignment.Center) {
                Icon(icon, null, Modifier.size(20.dp), tint = content)
            }
        },
        onClick = onClick,
        modifier = Modifier.testTag(tag),
    )
}

// ---------------------------------------------------------------------------
// Glyphs (Cleanly drawn with round-capped strokes)
// ---------------------------------------------------------------------------

@Composable
fun SendGlyph(color: Color, modifier: Modifier = Modifier, size: Dp = 22.dp) {
    Canvas(modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        val weight = w * 0.115f
        val tip = Offset(w / 2f, h * 0.16f)

        drawLine(color, Offset(w / 2f, h * 0.86f), tip, weight, StrokeCap.Round)
        drawLine(color, Offset(w * 0.20f, h * 0.48f), tip, weight, StrokeCap.Round)
        drawLine(color, Offset(w * 0.80f, h * 0.48f), tip, weight, StrokeCap.Round)
    }
}

@Composable
fun StopGlyph(color: Color, modifier: Modifier = Modifier, size: Dp = 22.dp) {
    Canvas(modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        val weight = w * 0.115f
        val inset = w * 0.22f

        drawRoundRect(
            color = color,
            topLeft = Offset(inset, inset),
            size = Size(w - inset * 2f, h - inset * 2f),
            cornerRadius = CornerRadius(w * 0.16f),
            style = Stroke(width = weight, join = StrokeJoin.Round),
        )
    }
}

@Composable
fun PlusGlyph(color: Color, modifier: Modifier = Modifier, size: Dp = 20.dp) {
    Canvas(modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        val weight = w * 0.115f

        drawLine(color, Offset(w * 0.5f, h * 0.22f), Offset(w * 0.5f, h * 0.78f), weight, StrokeCap.Round)
        drawLine(color, Offset(w * 0.22f, h * 0.5f), Offset(w * 0.78f, h * 0.5f), weight, StrokeCap.Round)
    }
}

@Composable
fun ImageGlyph(color: Color, modifier: Modifier = Modifier, size: Dp = 20.dp) {
    Canvas(modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        val weight = w * 0.1f

        drawRoundRect(
            color = color,
            topLeft = Offset(w * 0.16f, h * 0.2f),
            size = Size(w * 0.68f, h * 0.6f),
            cornerRadius = CornerRadius(w * 0.1f, w * 0.1f),
            style = Stroke(width = weight, join = StrokeJoin.Round),
        )
        drawCircle(color, w * 0.06f, Offset(w * 0.36f, h * 0.38f))
        val ridge = Path().apply {
            moveTo(w * 0.2f, h * 0.72f)
            lineTo(w * 0.42f, h * 0.52f)
            lineTo(w * 0.56f, h * 0.62f)
            lineTo(w * 0.72f, h * 0.44f)
            lineTo(w * 0.8f, h * 0.52f)
        }
        drawPath(ridge, color, style = Stroke(width = weight, cap = StrokeCap.Round, join = StrokeJoin.Round))
    }
}

/** How long typing must pause before the improve button appears. */
private const val IMPROVE_BUTTON_PAUSE_MS = 1_200L

private enum class ComposerSlot { LEADING, PERMISSION, FIELD, IMPROVE, ASIDE, SEND }

@Composable
private fun ComposerInputLayout(
    stacked: Boolean,
    bottomAligned: Boolean,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    Layout(content, modifier) { measurables, constraints ->
        val loose = constraints.copy(minWidth = 0, minHeight = 0)
        fun slot(id: ComposerSlot) = measurables.firstOrNull { it.layoutId == id }
        val start = listOfNotNull(slot(ComposerSlot.LEADING), slot(ComposerSlot.PERMISSION)).map { it.measure(loose) }
        val end = listOfNotNull(slot(ComposerSlot.IMPROVE), slot(ComposerSlot.ASIDE), slot(ComposerSlot.SEND)).map { it.measure(loose) }
        val width = constraints.maxWidth
        val startWidth = start.sumOf { it.width }
        val endWidth = end.sumOf { it.width }
        val fieldWidth = if (stacked) width else (width - startWidth - endWidth).coerceAtLeast(0)
        val field = slot(ComposerSlot.FIELD)?.measure(loose.copy(minWidth = fieldWidth, maxWidth = fieldWidth))
        val buttonsHeight = (start + end).maxOfOrNull { it.height } ?: 0
        val fieldHeight = field?.height ?: 0
        val height = (if (stacked) fieldHeight + buttonsHeight else maxOf(fieldHeight, buttonsHeight))
            .coerceIn(constraints.minHeight, constraints.maxHeight)
        layout(width, height) {
            if (stacked) {
                field?.place(0, 0)
                val rowTop = height - buttonsHeight
                var x = 0
                start.forEach { it.place(x, rowTop + (buttonsHeight - it.height) / 2); x += it.width }
                x = width - endWidth
                end.forEach { it.place(x, rowTop + (buttonsHeight - it.height) / 2); x += it.width }
            } else {
                fun y(h: Int) = if (bottomAligned) height - h else (height - h) / 2
                var x = 0
                start.forEach { it.place(x, y(it.height)); x += it.width }
                field?.let { it.place(x, y(it.height)); x += it.width }
                end.forEach { it.place(x, y(it.height)); x += it.width }
            }
        }
    }
}
