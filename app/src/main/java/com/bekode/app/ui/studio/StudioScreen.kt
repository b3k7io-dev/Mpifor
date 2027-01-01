package com.bekode.app.ui.studio

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color as AndroidColor
import android.graphics.Rect
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import android.view.ViewGroup
import android.webkit.WebSettings
import android.webkit.WebView
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.OptIn
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionScope
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.AttachFile
import androidx.compose.material.icons.rounded.CameraAlt
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.CloudUpload
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.CropFree
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.FolderZip
import androidx.compose.material.icons.rounded.Fullscreen
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Science
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.Undo
import androidx.compose.material.icons.rounded.VideoLibrary
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.coroutines.resume
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.MediaItem
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import coil.compose.AsyncImage
import com.bekode.app.R
import com.bekode.app.agent.AgentLiveState
import com.bekode.app.core.CloudRenderRequest
import com.bekode.app.core.CompositionLintIssue
import com.bekode.app.core.RenderEngineMode
import com.bekode.app.core.Role
import com.bekode.app.core.TimelineScene
import com.bekode.app.core.TranscriptResult
import com.bekode.app.core.VideoProject
import com.bekode.app.engine.HyperFramesLinter
import com.bekode.app.plugins.InstallState
import com.bekode.app.plugins.PluginId
import com.bekode.app.ui.StudioMessageUi
import com.bekode.app.ui.components.GlassCard
import com.bekode.app.ui.components.ShimmerBox
import com.bekode.app.ui.components.agentBorderBeam
import com.bekode.app.ui.components.formatTimecode
import com.bekode.app.ui.theme.MpiforColors
import com.bekode.app.ui.theme.MpiforMono
import com.bekode.app.ui.theme.MpiforRadii
import com.bekode.app.ui.theme.MpiforSpacing
import java.io.File

private enum class StudioTab { CHAT, TRANSCRIPT, CODE, SCENE }

@OptIn(UnstableApi::class)
@kotlin.OptIn(ExperimentalSharedTransitionApi::class)
@Composable
fun StudioScreen(
    project: VideoProject,
    messages: List<StudioMessageUi>,
    agentState: AgentLiveState,
    compositionHtml: String,
    previewReloadVersion: Int,
    lintIssues: List<CompositionLintIssue>,
    transcript: TranscriptResult?,
    isTranscribing: Boolean,
    waveformBars: List<Float>,
    currentTimeSec: Double,
    isPlaying: Boolean,
    scenes: List<TimelineScene>,
    activeSkills: Set<String>,
    pluginStates: Map<String, InstallState>,
    allowWebMedia: Boolean,
    hasApiKey: Boolean,
    modelSelected: Boolean,
    previewQuality: String,
    activeStyleName: String?,
    isInspectingPreview: Boolean = false,
    pendingCloudRender: CloudRenderRequest? = null,
    sharedTransitionScope: SharedTransitionScope,
    animatedVisibilityScope: AnimatedVisibilityScope,
    onBack: () -> Unit,
    onTogglePlay: () -> Unit,
    onSeek: (Double) -> Unit,
    onOpenExport: () -> Unit,
    onToggleSkill: (String) -> Unit,
    onInstallPlugin: (PluginId) -> Unit,
    onToggleWebMedia: (Boolean) -> Unit,
    onSendPrompt: (String) -> Unit,
    onStopAgent: () -> Unit,
    onSaveCode: (String) -> Unit,
    onUndoLastEdit: () -> Unit,
    onTranscribe: () -> Unit,
    onCaptureFrame: () -> Unit,
    onResolveCloudRender: (Boolean) -> Unit = {},
    onImportMedia: (Uri) -> Unit,
    onBindFrameCapture: ((suspend (Double) -> File?)?) -> Unit,
) {
    BackHandler(onBack = onBack)

    val context = LocalContext.current
    var activeTab by remember { mutableStateOf(StudioTab.CHAT) }
    var showSafeZones by remember { mutableStateOf(false) }
    var isFullscreen by remember { mutableStateOf(false) }
    var composerText by remember { mutableStateOf("") }
    var composerFocused by remember { mutableStateOf(false) }
    var codeDraft by remember(compositionHtml) { mutableStateOf(compositionHtml) }
    var webViewRef by remember { mutableStateOf<WebView?>(null) }

    val mediaPicker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) onImportMedia(uri)
    }

    val sourceVideoFile = remember(project.sourceVideoPath) {
        project.sourceVideoPath?.let { File(it) }?.takeIf { it.exists() }
    }

    val exoPlayer = remember(sourceVideoFile) {
        sourceVideoFile?.let { file ->
            ExoPlayer.Builder(context).build().apply {
                setMediaItem(MediaItem.fromUri(Uri.fromFile(file)))
                prepare()
                volume = 1f
            }
        }
    }

    val lifecycleOwner = LocalLifecycleOwner.current
    val latestHtml by rememberUpdatedState(compositionHtml)
    val latestQuality by rememberUpdatedState(previewQuality)

    DisposableEffect(exoPlayer, lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_PAUSE || event == Lifecycle.Event.ON_STOP) {
                exoPlayer?.pause()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            exoPlayer?.release()
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            onBindFrameCapture(null)
            webViewRef?.let { wv ->
                (wv.parent as? ViewGroup)?.removeView(wv)
                wv.stopLoading()
                wv.webViewClient = android.webkit.WebViewClient()
                wv.loadUrl("about:blank")
                wv.clearHistory()
                wv.removeAllViews()
                wv.destroy()
            }
            webViewRef = null
        }
    }

    val latestSourceVideo by rememberUpdatedState(sourceVideoFile)

    LaunchedEffect(webViewRef, project.id) {
        onBindFrameCapture { timeSec ->
            val wv = webViewRef ?: return@onBindFrameCapture null
            val compId = HyperFramesLinter.extractCompositionId(latestHtml) ?: "main"
            val quality = latestQuality
            val srcVideo = latestSourceVideo
            val w = if (quality == "540p") 270 else 360
            val h = if (quality == "540p") 480 else 640

            // Extract real source video frame on IO thread so the agent sees video + overlay together
            val videoFrame: Bitmap? = if (srcVideo != null && srcVideo.exists()) {
                withContext(Dispatchers.IO) {
                    val mmr = MediaMetadataRetriever()
                    try {
                        mmr.setDataSource(srcVideo.absolutePath)
                        val timeUs = (timeSec * 1_000_000.0).toLong().coerceAtLeast(0L)
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
                            mmr.getScaledFrameAtTime(timeUs, MediaMetadataRetriever.OPTION_CLOSEST_SYNC, w, h)
                        } else {
                            mmr.getFrameAtTime(timeUs, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
                        }
                    } catch (_: Exception) {
                        null
                    } finally {
                        runCatching { mmr.release() }
                    }
                }
            } else null

            val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
            try {
                withContext(Dispatchers.Main) {
                    // Seek and pause timeline, then wait for JS callback + visual state paint
                    withTimeoutOrNull(500L) {
                        suspendCancellableCoroutine<Unit> { cont ->
                            wv.evaluateJavascript(
                                "(function(){var tl=window.__timelines&&window.__timelines['$compId'];if(tl){if(tl.pause)tl.pause();if(tl.seek)tl.seek($timeSec);}return 1;})();"
                            ) {
                                if (cont.isActive) cont.resume(Unit)
                            }
                        }
                    }
                    withTimeoutOrNull(450L) {
                        suspendCancellableCoroutine<Unit> { cont ->
                            val reqId = System.nanoTime()
                            wv.postVisualStateCallback(
                                reqId,
                                object : WebView.VisualStateCallback() {
                                    override fun onComplete(requestId: Long) {
                                        if (cont.isActive) cont.resume(Unit)
                                    }
                                },
                            )
                            wv.invalidate()
                        }
                    }

                    val canvas = Canvas(bmp)
                    canvas.drawColor(AndroidColor.rgb(6, 10, 20))
                    if (videoFrame != null && !videoFrame.isRecycled) {
                        val vw = videoFrame.width.toFloat()
                        val vh = videoFrame.height.toFloat()
                        val scale = maxOf(w / vw, h / vh)
                        val sw = (w / scale).toInt().coerceAtLeast(1)
                        val sh = (h / scale).toInt().coerceAtLeast(1)
                        val sx = ((videoFrame.width - sw) / 2).coerceAtLeast(0)
                        val sy = ((videoFrame.height - sh) / 2).coerceAtLeast(0)
                        canvas.drawBitmap(videoFrame, Rect(sx, sy, sx + sw, sy + sh), Rect(0, 0, w, h), null)
                    }
                    if (wv.width > 0 && wv.height > 0) {
                        canvas.save()
                        canvas.scale(w.toFloat() / wv.width, h.toFloat() / wv.height)
                        wv.draw(canvas)
                        canvas.restore()
                    }
                }
                withContext(Dispatchers.IO) {
                    val dir = File(context.cacheDir, "frames").apply { mkdirs() }
                    val uniq = (System.nanoTime() and 0xFFFFL)
                    val out = File(dir, "inspect_${(timeSec * 1000).toLong()}_$uniq.jpg")
                    out.outputStream().use { bmp.compress(Bitmap.CompressFormat.JPEG, 76, it) }
                    out
                }
            } finally {
                videoFrame?.recycle()
                bmp.recycle()
            }
        }
    }

    LaunchedEffect(currentTimeSec, isPlaying, previewReloadVersion) {
        exoPlayer?.let { p ->
            if (isPlaying && !p.isPlaying) p.play()
            else if (!isPlaying && p.isPlaying) p.pause()
            val targetMs = (currentTimeSec * 1000).toLong()
            if (kotlin.math.abs(p.currentPosition - targetMs) > 220) {
                p.seekTo(targetMs)
            }
        }
        val compId = HyperFramesLinter.extractCompositionId(compositionHtml) ?: "main"
        webViewRef?.evaluateJavascript(
            "(function(){var tl=window.__timelines&&window.__timelines['$compId'];if(tl&&tl.seek){tl.seek($currentTimeSec);}})();",
            null,
        )
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .windowInsetsPadding(WindowInsets.statusBars)
            .imePadding()
            .padding(horizontal = MpiforSpacing.Outer),
    ) {
        // Header bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.weight(1f),
            ) {
                IconButton(
                    onClick = onBack,
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(MpiforColors.GlassPanel)
                        .testTag("studio_back_button"),
                ) {
                    Icon(Icons.AutoMirrored.Rounded.ArrowBack, stringResource(R.string.action_back), tint = MpiforColors.TextPrimary, modifier = Modifier.size(20.dp))
                }
                Text(
                    text = project.name,
                    style = MaterialTheme.typography.titleLarge,
                    color = MpiforColors.TextPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                IconButton(
                    onClick = { showSafeZones = !showSafeZones },
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(if (showSafeZones) MpiforColors.AntigravityBlue.copy(alpha = 0.26f) else MpiforColors.GlassPanel),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.CropFree,
                        contentDescription = stringResource(R.string.studio_safe_zone_toggle),
                        tint = if (showSafeZones) MpiforColors.SkyAccent else MpiforColors.TextSecondary,
                        modifier = Modifier.size(18.dp),
                    )
                }
                IconButton(
                    onClick = onUndoLastEdit,
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(MpiforColors.GlassPanel),
                ) {
                    Icon(Icons.Rounded.Undo, stringResource(R.string.studio_scene_undo), tint = MpiforColors.TextSecondary, modifier = Modifier.size(18.dp))
                }
            }
        }

        // Video Preview (shared element from ProjectsScreen)
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .then(if (isFullscreen) Modifier.weight(1f) else Modifier.height(248.dp))
                .padding(vertical = 4.dp),
            contentAlignment = Alignment.Center,
        ) {
            with(sharedTransitionScope) {
                Box(
                    modifier = Modifier
                        .sharedElement(
                            state = rememberSharedContentState(key = "project_preview_${project.id}"),
                            animatedVisibilityScope = animatedVisibilityScope,
                        )
                        .fillMaxHeight()
                        .aspectRatio(9f / 16f)
                        .clip(RoundedCornerShape(MpiforRadii.Card))
                        .background(Brush.verticalGradient(listOf(MpiforColors.StudioNavy, MpiforColors.DeepBase))),
                ) {
                    if (exoPlayer != null) {
                        AndroidView(
                            factory = { ctx ->
                                PlayerView(ctx).apply {
                                    useController = false
                                    resizeMode = AspectRatioFrameLayout.RESIZE_MODE_ZOOM
                                    player = exoPlayer
                                    layoutParams = ViewGroup.LayoutParams(
                                        ViewGroup.LayoutParams.MATCH_PARENT,
                                        ViewGroup.LayoutParams.MATCH_PARENT,
                                    )
                                }
                            },
                            modifier = Modifier.fillMaxSize(),
                        )
                    } else {
                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .clickable { mediaPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.VideoOnly)) }
                                .padding(12.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center,
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.VideoLibrary,
                                contentDescription = null,
                                tint = MpiforColors.SkyAccent.copy(alpha = 0.55f),
                                modifier = Modifier.size(28.dp),
                            )
                            Spacer(Modifier.height(6.dp))
                            Text(
                                text = stringResource(R.string.studio_no_video_yet),
                                style = MaterialTheme.typography.labelSmall,
                                color = MpiforColors.TextMuted,
                                maxLines = 2,
                            )
                        }
                    }

                    AndroidView(
                        factory = { ctx ->
                            WebView(ctx).apply {
                                setBackgroundColor(AndroidColor.TRANSPARENT)
                                settings.javaScriptEnabled = true
                                settings.domStorageEnabled = false
                                settings.cacheMode = WebSettings.LOAD_NO_CACHE
                                settings.allowFileAccess = false
                                settings.allowContentAccess = false
                                setLayerType(WebView.LAYER_TYPE_HARDWARE, null)
                                webViewRef = this
                                loadDataWithBaseURL("https://appassets.androidplatform.net/", compositionHtml, "text/html", "UTF-8", null)
                            }
                        },
                        update = { wv ->
                            val tag = wv.tag as? Int ?: -1
                            if (tag != previewReloadVersion) {
                                wv.tag = previewReloadVersion
                                wv.loadDataWithBaseURL("https://appassets.androidplatform.net/", compositionHtml, "text/html", "UTF-8", null)
                            }
                        },
                        modifier = Modifier.fillMaxSize(),
                    )

                    if (showSafeZones) {
                        Canvas(modifier = Modifier.fillMaxSize()) {
                            val insetX = size.width * 0.08f
                            val insetTop = size.height * 0.08f
                            val insetBot = size.height * 0.14f
                            drawRoundRect(
                                color = MpiforColors.SkyAccent.copy(alpha = 0.30f),
                                topLeft = Offset(insetX, insetTop),
                                size = Size(size.width - insetX * 2, size.height - insetTop - insetBot),
                                cornerRadius = CornerRadius(14.dp.toPx()),
                                style = Stroke(width = 1.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(8f, 8f))),
                            )
                        }
                    }

                    if (isInspectingPreview) {
                        Row(
                            modifier = Modifier
                                .align(Alignment.BottomCenter)
                                .padding(8.dp)
                                .clip(RoundedCornerShape(MpiforRadii.Pill))
                                .background(Color(0xB8060A14))
                                .border(0.5.dp, MpiforColors.SelectedHairline, RoundedCornerShape(MpiforRadii.Pill))
                                .padding(horizontal = 10.dp, vertical = 5.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Visibility,
                                contentDescription = null,
                                tint = MpiforColors.SkyAccent,
                                modifier = Modifier.size(13.dp),
                            )
                            Text(
                                text = stringResource(R.string.studio_agent_inspecting_preview),
                                style = MaterialTheme.typography.labelSmall,
                                color = MpiforColors.SkyAccent,
                                maxLines = 1,
                            )
                        }
                    }

                    IconButton(
                        onClick = { isFullscreen = !isFullscreen },
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(4.dp)
                            .clip(CircleShape)
                            .background(Color(0x80060A14)),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Fullscreen,
                            contentDescription = stringResource(R.string.studio_fullscreen_toggle),
                            tint = MpiforColors.TextPrimary,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }
            }
        }

        if (!isFullscreen) {
            // Transport & real waveform bar
            GlassCard(cornerRadius = MpiforRadii.Card, modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        IconButton(
                            onClick = onTogglePlay,
                            enabled = project.durationSec > 0.0,
                            modifier = Modifier
                                .clip(CircleShape)
                                .background(MpiforColors.GlassNested)
                                .testTag("studio_play_button"),
                        ) {
                            Icon(
                                imageVector = if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                                contentDescription = stringResource(R.string.studio_play_pause),
                                tint = if (project.durationSec > 0.0) MpiforColors.TextPrimary else MpiforColors.TextMuted,
                                modifier = Modifier.size(20.dp),
                            )
                        }

                        Text(
                            text = "${formatTimecode(currentTimeSec, true)} / ${formatTimecode(project.durationSec, true)}",
                            style = MaterialTheme.typography.labelLarge.copy(fontFamily = MpiforMono),
                            color = MpiforColors.TextPrimary,
                        )

                        Box(
                            modifier = Modifier
                                .height(40.dp)
                                .clip(RoundedCornerShape(MpiforRadii.Pill))
                                .background(Brush.horizontalGradient(listOf(MpiforColors.AntigravityBlue, MpiforColors.SkyAccent)))
                                .clickable(onClick = onOpenExport)
                                .padding(horizontal = 16.dp)
                                .testTag("studio_export_button"),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = stringResource(R.string.action_export),
                                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                                color = MpiforColors.DeepBase,
                            )
                        }
                    }

                    if (waveformBars.isNotEmpty() && project.durationSec > 0.0) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(24.dp)
                                .clickable {
                                    val next = (currentTimeSec + 4.0) % project.durationSec
                                    onSeek(next)
                                },
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            val ratio = (currentTimeSec / project.durationSec).coerceIn(0.0, 1.0)
                            waveformBars.forEachIndexed { idx, amp ->
                                val barRatio = idx.toDouble() / waveformBars.size.coerceAtLeast(1)
                                val played = barRatio <= ratio
                                Box(
                                    modifier = Modifier
                                        .width(4.dp)
                                        .height((4 + amp * 18).dp)
                                        .clip(RoundedCornerShape(MpiforRadii.Pill))
                                        .background(if (played) MpiforColors.AntigravityBlue else Color(0x40FFFFFF))
                                )
                            }
                        }
                    }

                    if (scenes.isNotEmpty()) {
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            scenes.forEach { scene ->
                                val active = currentTimeSec >= scene.startSec && currentTimeSec < scene.endSec
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .clip(RoundedCornerShape(MpiforRadii.Pill))
                                        .background(
                                            if (active) MpiforColors.AntigravityBlue.copy(alpha = 0.24f) else MpiforColors.GlassNested
                                        )
                                        .clickable { onSeek(scene.startSec) }
                                        .padding(horizontal = 10.dp, vertical = 6.dp),
                                    contentAlignment = Alignment.CenterStart,
                                ) {
                                    Text(
                                        text = scene.label,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (active) MpiforColors.SkyAccent else MpiforColors.TextSecondary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                            }
                        }
                    }
                }
            }

            Spacer(Modifier.height(10.dp))

            // Segmented Tabs
            GlassCard(cornerRadius = MpiforRadii.Pill, nested = true, blurEnabled = false, modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(4.dp),
                ) {
                    listOf(
                        StudioTab.CHAT to R.string.studio_tab_chat,
                        StudioTab.TRANSCRIPT to R.string.studio_tab_transcript,
                        StudioTab.CODE to R.string.studio_tab_code,
                        StudioTab.SCENE to R.string.studio_tab_scene,
                    ).forEach { (tab, labelRes) ->
                        val selected = tab == activeTab
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .height(38.dp)
                                .clip(RoundedCornerShape(MpiforRadii.Pill))
                                .background(if (selected) MpiforColors.AntigravityBlue.copy(alpha = 0.24f) else Color.Transparent)
                                .then(
                                    if (selected) Modifier.border(0.5.dp, MpiforColors.SelectedHairline, RoundedCornerShape(MpiforRadii.Pill))
                                    else Modifier
                                )
                                .clickable { activeTab = tab }
                                .testTag("studio_tab_${tab.name.lowercase()}"),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = stringResource(labelRes),
                                style = MaterialTheme.typography.labelMedium,
                                color = if (selected) MpiforColors.SkyAccent else MpiforColors.TextSecondary,
                                maxLines = 1,
                            )
                        }
                    }
                }
            }

            Spacer(Modifier.height(10.dp))

            // Tab Content with AnimatedContent
            Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                AnimatedContent(
                    targetState = activeTab,
                    transitionSpec = { fadeIn(tween(180)) togetherWith fadeOut(tween(120)) },
                    label = "studioTabContent",
                ) { tab ->
                    when (tab) {
                        StudioTab.CHAT -> ChatTabContent(
                            messages = messages,
                            agentState = agentState,
                            modelSelected = modelSelected,
                            hasApiKey = hasApiKey,
                        )
                        StudioTab.TRANSCRIPT -> TranscriptTabContent(
                            transcript = transcript,
                            isTranscribing = isTranscribing,
                            onRunTranscribe = onTranscribe,
                            onSeek = onSeek,
                        )
                        StudioTab.CODE -> CodeTabContent(
                            code = codeDraft,
                            lintIssues = lintIssues,
                            onCodeChange = { codeDraft = it },
                            onSaveReload = { onSaveCode(codeDraft) },
                        )
                        StudioTab.SCENE -> SceneTabContent(
                            project = project,
                            activeStyleName = activeStyleName,
                            allowWebMedia = allowWebMedia,
                            onToggleWebMedia = onToggleWebMedia,
                            onCaptureFrame = onCaptureFrame,
                            onUndo = onUndoLastEdit,
                        )
                    }
                }
            }

            // Floating Composer with AGSL running blue BorderBeam while agent is working
            GlassCard(
                cornerRadius = MpiforRadii.Card,
                focused = composerFocused && !agentState.isRunning,
                modifier = Modifier
                    .fillMaxWidth()
                    .windowInsetsPadding(WindowInsets.navigationBars)
                    .padding(vertical = 8.dp)
                    .agentBorderBeam(active = agentState.isRunning, cornerRadius = MpiforRadii.Card),
            ) {
                Column(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        PluginId.entries.forEach { plugin ->
                            val state = pluginStates[plugin.id] ?: InstallState.NotInstalled
                            val installed = state is InstallState.Installed
                            val active = installed && plugin.id in activeSkills
                            PluginChip(
                                label = "@${plugin.id}",
                                installed = installed,
                                installing = state is InstallState.Downloading || state is InstallState.Extracting,
                                active = active,
                                onClick = {
                                    if (installed) onToggleSkill(plugin.id) else onInstallPlugin(plugin)
                                },
                            )
                        }
                        SkillChip("@stickman", "stickman" in activeSkills) { onToggleSkill("stickman") }
                        SkillChip("@captions", "captions" in activeSkills) { onToggleSkill("captions") }

                        Row(
                            modifier = Modifier
                                .height(32.dp)
                                .clip(RoundedCornerShape(MpiforRadii.Pill))
                                .background(if (allowWebMedia) MpiforColors.Success.copy(alpha = 0.16f) else MpiforColors.GlassNested)
                                .clickable { onToggleWebMedia(!allowWebMedia) }
                                .padding(horizontal = 10.dp)
                                .testTag("composer_web_media_toggle"),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Public,
                                contentDescription = null,
                                tint = if (allowWebMedia) MpiforColors.Success else MpiforColors.TextMuted,
                                modifier = Modifier.size(13.dp),
                            )
                            Text(
                                text = stringResource(if (allowWebMedia) R.string.studio_web_media_on else R.string.studio_web_media_off),
                                style = MaterialTheme.typography.labelSmall,
                                color = if (allowWebMedia) MpiforColors.Success else MpiforColors.TextMuted,
                                maxLines = 1,
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        IconButton(
                            onClick = { mediaPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageAndVideo)) },
                        ) {
                            Icon(Icons.Rounded.AttachFile, stringResource(R.string.studio_attach_media), tint = MpiforColors.TextSecondary, modifier = Modifier.size(20.dp))
                        }

                        Box(modifier = Modifier.weight(1f)) {
                            if (composerText.isEmpty()) {
                                Text(
                                    text = stringResource(R.string.studio_composer_hint),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MpiforColors.TextMuted,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                            BasicTextField(
                                value = composerText,
                                onValueChange = { composerText = it },
                                singleLine = true,
                                textStyle = MaterialTheme.typography.bodyMedium.copy(color = MpiforColors.TextPrimary),
                                cursorBrush = SolidColor(MpiforColors.SkyAccent),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .onFocusChanged { composerFocused = it.isFocused }
                                    .testTag("studio_composer_input"),
                            )
                        }

                        IconButton(onClick = onTranscribe) {
                            Icon(Icons.Rounded.Mic, stringResource(R.string.studio_voice_transcribe), tint = MpiforColors.TextSecondary, modifier = Modifier.size(20.dp))
                        }

                        val running = agentState.isRunning
                        IconButton(
                            onClick = {
                                if (running) onStopAgent()
                                else if (composerText.isNotBlank()) {
                                    onSendPrompt(composerText)
                                    composerText = ""
                                }
                            },
                            modifier = Modifier
                                .clip(CircleShape)
                                .background(if (running) MpiforColors.Error else MpiforColors.AntigravityBlue)
                                .testTag("studio_send_button"),
                        ) {
                            Icon(
                                imageVector = if (running) Icons.Rounded.Stop else Icons.Rounded.ArrowUpward,
                                contentDescription = stringResource(if (running) R.string.action_stop else R.string.action_send),
                                tint = MpiforColors.DeepBase,
                                modifier = Modifier.size(20.dp),
                            )
                        }
                    }
                }
            }
        }
    }

    if (pendingCloudRender != null) {
        CloudRenderApprovalDialog(
            request = pendingCloudRender,
            onApprove = { onResolveCloudRender(true) },
            onDeny = { onResolveCloudRender(false) },
        )
    }
}

@Composable
private fun PluginChip(
    label: String,
    installed: Boolean,
    installing: Boolean,
    active: Boolean,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .height(32.dp)
            .clip(RoundedCornerShape(MpiforRadii.Pill))
            .background(
                when {
                    active -> MpiforColors.AntigravityBlue.copy(alpha = 0.28f)
                    installed -> MpiforColors.GlassNested
                    else -> Color(0x18FFFFFF)
                }
            )
            .then(
                if (active) Modifier.border(0.5.dp, MpiforColors.SelectedHairline, RoundedCornerShape(MpiforRadii.Pill))
                else Modifier
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        if (installing) {
            CircularProgressIndicator(modifier = Modifier.size(12.dp), strokeWidth = 1.5.dp, color = MpiforColors.SkyAccent)
        } else if (!installed) {
            Icon(Icons.Rounded.Download, null, tint = MpiforColors.TextMuted, modifier = Modifier.size(12.dp))
        }
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = when {
                active -> MpiforColors.SkyAccent
                installed -> MpiforColors.TextSecondary
                else -> MpiforColors.TextMuted
            },
            maxLines = 1,
        )
    }
}

@Composable
private fun SkillChip(label: String, active: Boolean, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .height(32.dp)
            .clip(RoundedCornerShape(MpiforRadii.Pill))
            .background(if (active) MpiforColors.AntigravityBlue.copy(alpha = 0.24f) else MpiforColors.GlassNested)
            .then(
                if (active) Modifier.border(0.5.dp, MpiforColors.SelectedHairline, RoundedCornerShape(MpiforRadii.Pill))
                else Modifier
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = if (active) MpiforColors.SkyAccent else MpiforColors.TextSecondary,
            maxLines = 1,
        )
    }
}

@Composable
private fun ChatTabContent(
    messages: List<StudioMessageUi>,
    agentState: AgentLiveState,
    modelSelected: Boolean,
    hasApiKey: Boolean,
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(10.dp),
        contentPadding = PaddingValues(bottom = 8.dp),
    ) {
        if (agentState.isRunning) {
            item {
                GlassCard(
                    cornerRadius = MpiforRadii.Control,
                    modifier = Modifier
                        .fillMaxWidth()
                        .agentBorderBeam(active = true, cornerRadius = MpiforRadii.Control),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp, color = MpiforColors.SkyAccent)
                        Text(
                            text = agentState.statusText.ifBlank { stringResource(R.string.studio_agent_idle) },
                            style = MaterialTheme.typography.labelLarge,
                            color = MpiforColors.TextPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        }

        if (messages.isEmpty() && !agentState.isRunning) {
            item {
                GlassCard(cornerRadius = MpiforRadii.Card, nested = true, blurEnabled = false, modifier = Modifier.fillMaxWidth()) {
                    Text(
                        text = when {
                            !modelSelected -> stringResource(R.string.studio_no_model_hint)
                            !hasApiKey -> stringResource(R.string.studio_no_api_key_hint)
                            else -> stringResource(R.string.studio_chat_empty)
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = MpiforColors.TextSecondary,
                        modifier = Modifier.padding(16.dp),
                    )
                }
            }
        }

        items(messages, key = { it.id }) { msg ->
            when (msg.role) {
                Role.TOOL -> ToolCallCard(msg)
                Role.USER -> Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.CenterEnd) {
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(MpiforRadii.Control))
                            .background(MpiforColors.AntigravityBlue.copy(alpha = 0.24f))
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                    ) {
                        Text(text = msg.text, style = MaterialTheme.typography.bodyMedium, color = MpiforColors.TextPrimary)
                    }
                }
                else -> Text(
                    text = msg.text,
                    style = MaterialTheme.typography.bodyMedium,
                    color = if (msg.isError) MpiforColors.Error else MpiforColors.TextPrimary,
                    modifier = Modifier.padding(horizontal = 4.dp),
                )
            }
        }

        if (agentState.streamingText.isNotBlank()) {
            item {
                Text(
                    text = agentState.streamingText,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MpiforColors.TextPrimary,
                    modifier = Modifier.padding(horizontal = 4.dp),
                )
            }
        }
    }
}

@Composable
private fun ToolCallCard(msg: StudioMessageUi) {
    var expanded by remember { mutableStateOf(msg.thumbnailPaths.isNotEmpty() || msg.toolName == "request_cloud_render") }
    val icon = when (msg.toolName) {
        "capture_frame" -> Icons.Rounded.CameraAlt
        "inspect_preview" -> Icons.Rounded.Visibility
        "request_cloud_render", "get_cloud_render_status" -> Icons.Rounded.CloudUpload
        "transcribe_audio" -> Icons.Rounded.GraphicEq
        else -> Icons.Rounded.Code
    }
    GlassCard(
        cornerRadius = MpiforRadii.Control,
        nested = true,
        blurEnabled = false,
        modifier = Modifier
            .fillMaxWidth()
            .animateContentSize()
            .clickable { expanded = !expanded },
    ) {
        Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f),
                ) {
                    Icon(icon, null, tint = if (msg.isError) MpiforColors.Error else MpiforColors.SkyAccent, modifier = Modifier.size(16.dp))
                    Text(
                        text = msg.toolName ?: stringResource(R.string.studio_tool_label),
                        style = MaterialTheme.typography.labelLarge.copy(fontFamily = MpiforMono),
                        color = if (msg.isError) MpiforColors.Error else MpiforColors.TextPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    if (msg.thumbnailPaths.isNotEmpty() && !expanded) {
                        AsyncImage(
                            model = File(msg.thumbnailPaths.first()),
                            contentDescription = null,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .size(24.dp)
                                .clip(RoundedCornerShape(6.dp)),
                        )
                    }
                    Icon(
                        imageVector = if (expanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                        contentDescription = null,
                        tint = MpiforColors.TextMuted,
                        modifier = Modifier.size(18.dp),
                    )
                }
            }
            AnimatedVisibility(visible = expanded) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 8.dp)) {
                    if (msg.thumbnailPaths.isNotEmpty()) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            msg.thumbnailPaths.forEach { path ->
                                AsyncImage(
                                    model = File(path),
                                    contentDescription = stringResource(R.string.studio_agent_preview_frame),
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier
                                        .width(64.dp)
                                        .height(112.dp)
                                        .clip(RoundedCornerShape(10.dp))
                                        .border(0.5.dp, Color(0x33FFFFFF), RoundedCornerShape(10.dp)),
                                )
                            }
                        }
                    }
                    Text(
                        text = msg.text.take(600),
                        style = MaterialTheme.typography.bodySmall.copy(fontFamily = MpiforMono),
                        color = MpiforColors.TextSecondary,
                    )
                }
            }
        }
    }
}

@Composable
private fun CloudRenderApprovalDialog(
    request: CloudRenderRequest,
    onApprove: () -> Unit,
    onDeny: () -> Unit,
) {
    val targetIcon = when (request.target) {
        RenderEngineMode.GITHUB_ACTIONS -> Icons.Rounded.Code
        RenderEngineMode.GOOGLE_COLAB -> Icons.Rounded.Science
        RenderEngineMode.EXPORT_ZIP -> Icons.Rounded.FolderZip
        else -> Icons.Rounded.CloudUpload
    }
    val targetTitle = when (request.target) {
        RenderEngineMode.GITHUB_ACTIONS -> stringResource(R.string.export_engine_gh_actions)
        RenderEngineMode.GOOGLE_COLAB -> stringResource(R.string.export_engine_colab)
        RenderEngineMode.EXPORT_ZIP -> stringResource(R.string.export_engine_zip)
        RenderEngineMode.REMOTE_PRODUCER -> stringResource(R.string.export_engine_remote)
        RenderEngineMode.ON_DEVICE -> stringResource(R.string.export_engine_device)
    }

    androidx.compose.ui.window.Dialog(onDismissRequest = onDeny) {
        GlassCard(
            cornerRadius = MpiforRadii.Card,
            focused = true,
            modifier = Modifier
                .fillMaxWidth()
                .testTag("cloud_render_approval_dialog"),
        ) {
            Column(
                modifier = Modifier.padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(MpiforColors.AntigravityBlue.copy(alpha = 0.24f)),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(targetIcon, null, tint = MpiforColors.SkyAccent, modifier = Modifier.size(22.dp))
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = stringResource(R.string.cloud_approval_title),
                            style = MaterialTheme.typography.titleMedium,
                            color = MpiforColors.TextPrimary,
                        )
                        Text(
                            text = targetTitle,
                            style = MaterialTheme.typography.bodySmall,
                            color = MpiforColors.SkyAccent,
                        )
                    }
                }

                if (request.reason.isNotBlank()) {
                    Text(
                        text = request.reason,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MpiforColors.TextPrimary,
                    )
                }

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(MpiforRadii.Control))
                        .background(MpiforColors.GlassNested)
                        .padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    SceneRow(stringResource(R.string.export_res_fps), request.preset.displayLabel)
                    SceneRow(
                        stringResource(R.string.studio_scene_active_style),
                        stringResource(if (request.withGraphics) R.string.export_mode_graphics else R.string.export_mode_original),
                    )
                    if (request.target == RenderEngineMode.GITHUB_ACTIONS && request.githubRepo.isNotBlank()) {
                        SceneRow("Repo", "${request.githubRepo} (${request.githubBranch})")
                    }
                    if (request.target == RenderEngineMode.REMOTE_PRODUCER && request.remoteUrl.isNotBlank()) {
                        SceneRow("URL", request.remoteUrl.take(36))
                    }
                }

                Text(
                    text = stringResource(R.string.cloud_approval_note),
                    style = MaterialTheme.typography.labelSmall,
                    color = MpiforColors.TextMuted,
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .clip(RoundedCornerShape(MpiforRadii.Pill))
                            .background(MpiforColors.GlassNested)
                            .border(0.5.dp, Color(0x33FFFFFF), RoundedCornerShape(MpiforRadii.Pill))
                            .clickable(onClick = onDeny)
                            .testTag("cloud_render_deny_button"),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = stringResource(R.string.cloud_approval_deny),
                            style = MaterialTheme.typography.labelLarge,
                            color = MpiforColors.TextSecondary,
                        )
                    }
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .clip(RoundedCornerShape(MpiforRadii.Pill))
                            .background(Brush.horizontalGradient(listOf(MpiforColors.AntigravityBlue, MpiforColors.SkyAccent)))
                            .clickable(onClick = onApprove)
                            .testTag("cloud_render_approve_button"),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = stringResource(R.string.cloud_approval_allow),
                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                            color = MpiforColors.DeepBase,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun TranscriptTabContent(
    transcript: TranscriptResult?,
    isTranscribing: Boolean,
    onRunTranscribe: () -> Unit,
    onSeek: (Double) -> Unit,
) {
    Column(modifier = Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = transcript?.let { "${it.engine} · ${it.language.uppercase()}" } ?: "TinyASR",
                style = MaterialTheme.typography.labelLarge,
                color = MpiforColors.SkyAccent,
            )
            Box(
                modifier = Modifier
                    .height(36.dp)
                    .clip(RoundedCornerShape(MpiforRadii.Pill))
                    .background(MpiforColors.AntigravityBlue.copy(alpha = 0.22f))
                    .clickable(enabled = !isTranscribing, onClick = onRunTranscribe)
                    .padding(horizontal = 14.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = stringResource(R.string.studio_transcript_run),
                    style = MaterialTheme.typography.labelSmall,
                    color = MpiforColors.SkyAccent,
                )
            }
        }
        if (isTranscribing) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                repeat(3) {
                    ShimmerBox(modifier = Modifier.fillMaxWidth().height(20.dp), cornerRadius = 8.dp)
                }
            }
        } else if (transcript == null) {
            GlassCard(cornerRadius = MpiforRadii.Control, nested = true, blurEnabled = false, modifier = Modifier.fillMaxWidth()) {
                Text(
                    text = stringResource(R.string.studio_transcript_empty),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MpiforColors.TextSecondary,
                    modifier = Modifier.padding(16.dp),
                )
            }
        } else {
            GlassCard(cornerRadius = MpiforRadii.Control, nested = true, blurEnabled = false, modifier = Modifier.fillMaxWidth().weight(1f)) {
                Column(
                    modifier = Modifier
                        .padding(14.dp)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(transcript.text, style = MaterialTheme.typography.bodyMedium, color = MpiforColors.TextPrimary)
                    transcript.words.forEach { w ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onSeek(w.start) }
                                .padding(vertical = 4.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Text(w.word, style = MaterialTheme.typography.bodySmall, color = MpiforColors.TextPrimary)
                            Text(formatTimecode(w.start, true), style = MaterialTheme.typography.labelSmall.copy(fontFamily = MpiforMono), color = MpiforColors.SkyAccent)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CodeTabContent(
    code: String,
    lintIssues: List<CompositionLintIssue>,
    onCodeChange: (String) -> Unit,
    onSaveReload: () -> Unit,
) {
    Column(modifier = Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                val hasErr = lintIssues.any { it.severity == CompositionLintIssue.Severity.ERROR }
                Icon(
                    imageVector = if (hasErr) Icons.Rounded.Warning else Icons.Rounded.CheckCircle,
                    contentDescription = null,
                    tint = if (hasErr) MpiforColors.Warning else MpiforColors.Success,
                    modifier = Modifier.size(16.dp),
                )
                Text(
                    text = if (lintIssues.isEmpty()) stringResource(R.string.studio_lint_ok) else stringResource(R.string.studio_lint_issues, lintIssues.size),
                    style = MaterialTheme.typography.labelSmall,
                    color = if (lintIssues.isEmpty()) MpiforColors.Success else MpiforColors.Warning,
                )
            }
            Row(
                modifier = Modifier
                    .height(36.dp)
                    .clip(RoundedCornerShape(MpiforRadii.Pill))
                    .background(MpiforColors.AntigravityBlue.copy(alpha = 0.22f))
                    .clickable(onClick = onSaveReload)
                    .padding(horizontal = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Icon(Icons.Rounded.Refresh, null, tint = MpiforColors.SkyAccent, modifier = Modifier.size(14.dp))
                Text(stringResource(R.string.studio_code_reload), style = MaterialTheme.typography.labelSmall, color = MpiforColors.SkyAccent)
            }
        }
        GlassCard(cornerRadius = MpiforRadii.Control, nested = true, blurEnabled = false, modifier = Modifier.fillMaxWidth().weight(1f)) {
            BasicTextField(
                value = code,
                onValueChange = onCodeChange,
                textStyle = MaterialTheme.typography.bodySmall.copy(fontFamily = MpiforMono, color = MpiforColors.TextPrimary, lineHeight = 16.sp),
                cursorBrush = SolidColor(MpiforColors.SkyAccent),
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(12.dp),
            )
        }
    }
}

@Composable
private fun SceneTabContent(
    project: VideoProject,
    activeStyleName: String?,
    allowWebMedia: Boolean,
    onToggleWebMedia: (Boolean) -> Unit,
    onCaptureFrame: () -> Unit,
    onUndo: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        GlassCard(cornerRadius = MpiforRadii.Card, nested = true, blurEnabled = false, modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                SceneRow(stringResource(R.string.studio_scene_resolution), "${project.width}×${project.height}")
                SceneRow(stringResource(R.string.studio_scene_fps), "${project.fps} fps")
                SceneRow(stringResource(R.string.studio_scene_duration), formatTimecode(project.durationSec, true))
                SceneRow(stringResource(R.string.studio_scene_active_style), activeStyleName ?: stringResource(R.string.studio_scene_none))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(stringResource(R.string.studio_scene_web_media), style = MaterialTheme.typography.bodyMedium, color = MpiforColors.TextPrimary)
                    Switch(
                        checked = allowWebMedia,
                        onCheckedChange = onToggleWebMedia,
                        colors = SwitchDefaults.colors(checkedTrackColor = MpiforColors.AntigravityBlue, checkedThumbColor = Color.White),
                    )
                }
            }
        }
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            GlassCard(
                cornerRadius = MpiforRadii.Control,
                nested = true,
                blurEnabled = false,
                modifier = Modifier.weight(1f).clickable(onClick = onCaptureFrame),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(12.dp),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(Icons.Rounded.CameraAlt, null, tint = MpiforColors.SkyAccent, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(stringResource(R.string.studio_scene_capture), style = MaterialTheme.typography.labelLarge, color = MpiforColors.TextPrimary)
                }
            }
            GlassCard(
                cornerRadius = MpiforRadii.Control,
                nested = true,
                blurEnabled = false,
                modifier = Modifier.weight(1f).clickable(onClick = onUndo),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(12.dp),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(Icons.Rounded.Undo, null, tint = MpiforColors.SkyAccent, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(stringResource(R.string.studio_scene_undo), style = MaterialTheme.typography.labelLarge, color = MpiforColors.TextPrimary)
                }
            }
        }
    }
}

@Composable
private fun SceneRow(label: String, value: String) {
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(label, style = MaterialTheme.typography.bodyMedium, color = MpiforColors.TextSecondary)
        Text(value, style = MaterialTheme.typography.labelLarge.copy(fontFamily = MpiforMono), color = MpiforColors.TextPrimary)
    }
}
