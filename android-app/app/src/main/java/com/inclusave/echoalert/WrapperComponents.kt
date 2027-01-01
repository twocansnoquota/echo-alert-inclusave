package com.inclusave.echoalert

import android.net.Uri
import androidx.annotation.OptIn
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.ui.platform.LocalContext
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.GenericShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView

@Composable
fun SimulationModeBanner() {
    // Clean matte-obsidian masthead without top banner clutter (simulation status accessible in Settings)
    Spacer(Modifier.height(0.dp))
}

@Composable
fun LayerCSceneArt(kind: String, modifier: Modifier = Modifier) {
    val resId = when (kind) {
        "CYCLONE" -> R.drawable.img_story_cyclone
        "EDU" -> R.drawable.img_story_edu
        "POS" -> R.drawable.img_story_pos
        "ZOSO" -> R.drawable.img_story_zoso
        "STUDIO" -> R.drawable.img_studio_anchor
        "GAUGE" -> R.drawable.img_story_caroni_gauge
        else -> R.drawable.img_hero_flood
    }
    Image(
        painter = painterResource(id = resId),
        contentDescription = "$kind regional news visual",
        contentScale = ContentScale.Crop,
        modifier = modifier
    )
}

@OptIn(UnstableApi::class)
@Composable
fun InlineVideoSurface(
    streamUrl: String,
    serverUrl: String,
    isLooping: Boolean = true,
    muteAudio: Boolean = false,
    isPaused: Boolean = false,
    playbackSpeed: Float = 1.0f,
    syncTargetMs: Long? = null,
    syncNonce: Int = 0,
    onPositionMs: ((Long) -> Unit)? = null,
    onDurationMs: ((Long) -> Unit)? = null,
    fallbackSceneKind: String? = null,
    modifier: Modifier = Modifier
) {
    val ctx = LocalContext.current
    val fullUrl = remember(streamUrl, serverUrl, InclusaveConfig.mediaCdnBaseUrl) {
        InclusaveVideoCache.resolveStreamUrl(streamUrl, serverUrl)
    }
    var streamErr by remember(fullUrl) { mutableStateOf<String?>(null) }

    val exoPlayer = remember(fullUrl) {
        ExoPlayer.Builder(ctx)
            .setMediaSourceFactory(InclusaveVideoCache.mediaSourceFactory(ctx))
            .build().apply {
            repeatMode = if (isLooping) Player.REPEAT_MODE_ONE else Player.REPEAT_MODE_OFF
            volume = if (muteAudio) 0f else 1f
            setMediaItem(MediaItem.fromUri(Uri.parse(fullUrl)))
            addListener(object : Player.Listener {
                override fun onPlayerError(error: PlaybackException) {
                    streamErr = "Stream buffering (${error.errorCodeName}) — reconnecting..."
                }
            })
            prepare()
            playWhenReady = !isPaused
        }
    }

    DisposableEffect(exoPlayer) {
        onDispose { exoPlayer.release() }
    }

    LaunchedEffect(exoPlayer, muteAudio) {
        exoPlayer.volume = if (muteAudio) 0f else 1f
    }

    LaunchedEffect(exoPlayer, isPaused) {
        exoPlayer.playWhenReady = !isPaused
    }

    LaunchedEffect(exoPlayer, playbackSpeed) {
        val clamped = playbackSpeed.coerceIn(0.50f, 2.00f)
        exoPlayer.playbackParameters = PlaybackParameters(clamped)
    }

    LaunchedEffect(exoPlayer, syncTargetMs, syncNonce) {
        val target = syncTargetMs ?: return@LaunchedEffect
        val drift = kotlin.math.abs(exoPlayer.currentPosition - target)
        if (syncNonce > 0 || drift > 90L) {
            exoPlayer.seekTo(target.coerceAtLeast(0L))
        }
    }

    LaunchedEffect(exoPlayer, onPositionMs, onDurationMs, isPaused) {
        if (onPositionMs == null && onDurationMs == null) return@LaunchedEffect
        while (true) {
            val dur = exoPlayer.duration
            if (dur > 0L) onDurationMs?.invoke(dur)
            if (!isPaused && exoPlayer.isPlaying) {
                onPositionMs?.invoke(exoPlayer.currentPosition)
            }
            kotlinx.coroutines.delay(100L)
        }
    }

    Box(modifier = modifier.background(Color(0xFF04142B))) {
        if (streamErr == null) {
            val lockAspect = InclusaveConfig.lockVideoAspectRatio
            key(fullUrl) {
                AndroidView(
                    factory = { viewCtx ->
                        PlayerView(viewCtx).apply {
                            player = exoPlayer
                            useController = false
                            resizeMode = if (lockAspect) AspectRatioFrameLayout.RESIZE_MODE_FIT else AspectRatioFrameLayout.RESIZE_MODE_ZOOM
                            isClickable = false
                            isFocusable = false
                            setOnLongClickListener { true }
                        }
                    },
                    update = { pv ->
                        if (pv.player !== exoPlayer) pv.player = exoPlayer
                        val desiredMode = if (lockAspect) AspectRatioFrameLayout.RESIZE_MODE_FIT else AspectRatioFrameLayout.RESIZE_MODE_ZOOM
                        if (pv.resizeMode != desiredMode) pv.resizeMode = desiredMode
                    },
                    modifier = Modifier.fillMaxSize()
                )
            }
        } else {
            InclusaveVideoWatermarkPlaceholder(Modifier.fillMaxSize())
            Text(
                streamErr!!,
                color = InclusaveTokens.WarnYellow,
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(6.dp)
                    .background(Color(0xCC000000), RoundedCornerShape(4.dp))
                    .padding(horizontal = 6.dp, vertical = 2.dp)
            )
        }
    }
}

@Composable
fun ProtectedStreamVideoPlayer(
    story: NewsStory,
    serverUrl: String,
    isPlaying: Boolean,
    isPaused: Boolean = false,
    isLooping: Boolean = true,
    syncTargetMs: Long? = null,
    onPositionMs: ((Long) -> Unit)? = null,
    onTogglePlay: () -> Unit,
    showCenterPlayOverlay: Boolean = true,
    modifier: Modifier = Modifier
) {
    var userMuted by remember(story.id) { mutableStateOf(false) }
    var posMs by remember(story.id) { mutableStateOf(0L) }
    var localSeekMs by remember(story.id) { mutableStateOf<Long?>(null) }

    Box(modifier = modifier) {
        if (isPlaying && story.videoUrl != null) {
            InlineVideoSurface(
                streamUrl = story.videoUrl,
                serverUrl = serverUrl,
                isLooping = isLooping,
                muteAudio = userMuted,
                isPaused = isPaused,
                syncTargetMs = localSeekMs ?: syncTargetMs,
                onPositionMs = { p ->
                    posMs = p
                    if (localSeekMs != null) localSeekMs = null
                    onPositionMs?.invoke(p)
                },
                fallbackSceneKind = story.sceneKind,
                modifier = Modifier.fillMaxSize()
            )
        } else {
            InclusaveVideoWatermarkPlaceholder(Modifier.fillMaxSize())
        }
        // Top-most transparent Compose overlay captures tap-anywhere even over native PlayerView
        Box(
            modifier = Modifier
                .fillMaxSize()
                .clickable { onTogglePlay() },
            contentAlignment = Alignment.Center
        ) {
            if (showCenterPlayOverlay && (!isPlaying || isPaused) && story.videoUrl != null) {
                Box(
                    modifier = Modifier
                        .size(width = 56.dp, height = 40.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(Color(0xE00F766E))
                        .border(1.5.dp, Color.White, RoundedCornerShape(12.dp)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(Icons.Default.PlayArrow, contentDescription = if (isPaused) "Resume Video" else "Stream Video", tint = Color.White, modifier = Modifier.size(28.dp))
                }
            }
        }
        // Sleek 2-row glass video control bar: Row 1 = full-width timeline, Row 2 = Play, -5s, +5s, Mute, Fullscreen (Auto-Landscape)
        if (isPlaying && story.videoUrl != null) {
            val ctx = LocalContext.current
            val wideCtrl = EchoPrefs.get(ctx).wideVideoControls
            val isPortraitNow = ctx.resources.configuration.orientation == android.content.res.Configuration.ORIENTATION_PORTRAIT
            var isFsLandscape by remember(story.id) { mutableStateOf(false) }
            val sec = (posMs / 1000L).toInt().coerceAtLeast(0)
            val timeStr = "${sec / 60}:${(sec % 60).toString().padStart(2, '0')}"
            val btnPadV = if (wideCtrl) 6.dp else 3.dp
            val btnPadH = if (wideCtrl) 10.dp else 7.dp
            val txtSp = if (wideCtrl) 12.sp else 10.5.sp
            Column(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .background(Brush.verticalGradient(listOf(Color.Transparent, Color(0xE8040C18))))
                    .padding(horizontal = 8.dp, vertical = if (wideCtrl) 7.dp else 5.dp),
                verticalArrangement = Arrangement.spacedBy(if (wideCtrl) 6.dp else 4.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    LinearProgressIndicator(
                        progress = { ((posMs % 15000L).toFloat() / 15000f).coerceIn(0f, 1f) },
                        modifier = Modifier
                            .weight(1f)
                            .height(if (wideCtrl) 8.dp else 5.dp)
                            .clip(RoundedCornerShape(4.dp)),
                        color = Color(0xFF38BDF8),
                        trackColor = Color(0x5594A3B8)
                    )
                    Text(timeStr, color = Color(0xFFCBD5E1), fontSize = txtSp, fontWeight = FontWeight.SemiBold)
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(horizontalArrangement = Arrangement.spacedBy(if (wideCtrl) 7.dp else 5.dp)) {
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(6.dp))
                                .background(Color(0xCC0F1E33))
                                .border(1.dp, Color(0x4594C5FF), RoundedCornerShape(6.dp))
                                .clickable { onTogglePlay() }
                                .padding(horizontal = btnPadH, vertical = btnPadV)
                        ) {
                            Text(if (isPaused) "▶" else "❚❚", color = Color.White, fontSize = txtSp, fontWeight = FontWeight.Bold)
                        }
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(6.dp))
                                .background(Color(0xCC0F1E33))
                                .border(1.dp, Color(0x4594C5FF), RoundedCornerShape(6.dp))
                                .clickable { localSeekMs = (posMs - 5000L).coerceAtLeast(0L) }
                                .padding(horizontal = btnPadH, vertical = btnPadV)
                        ) {
                            Text("-5s", color = Color(0xFFE2E8F0), fontSize = txtSp, fontWeight = FontWeight.Bold)
                        }
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(6.dp))
                                .background(Color(0xCC0F1E33))
                                .border(1.dp, Color(0x4594C5FF), RoundedCornerShape(6.dp))
                                .clickable { localSeekMs = posMs + 5000L }
                                .padding(horizontal = btnPadH, vertical = btnPadV)
                        ) {
                            Text("+5s", color = Color(0xFFE2E8F0), fontSize = txtSp, fontWeight = FontWeight.Bold)
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(if (wideCtrl) 7.dp else 5.dp)) {
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(6.dp))
                                .background(if (userMuted) Color(0xCC334155) else Color(0xCC0F766E))
                                .border(1.dp, Color(0x4594C5FF), RoundedCornerShape(6.dp))
                                .clickable { userMuted = !userMuted }
                                .padding(horizontal = btnPadH, vertical = btnPadV)
                        ) {
                            Text(if (userMuted) "🔇" else "🔊", color = Color.White, fontSize = txtSp)
                        }
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(6.dp))
                                .background(if (isFsLandscape) Color(0xCC0284C7) else Color(0xCC0F1E33))
                                .border(1.dp, Color(0x4594C5FF), RoundedCornerShape(6.dp))
                                .clickable {
                                    val act = ctx as? android.app.Activity
                                    if (act != null) {
                                        if (!isFsLandscape && isPortraitNow) {
                                            isFsLandscape = true
                                            act.requestedOrientation = android.content.pm.ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
                                        } else {
                                            isFsLandscape = false
                                            act.requestedOrientation = android.content.pm.ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
                                        }
                                    }
                                }
                                .padding(horizontal = btnPadH, vertical = btnPadV)
                        ) {
                            Text("⛶", color = Color.White, fontSize = txtSp, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }
    }
}

/**
 * Dual-Pane Synchronized Subject + TTSL Signer Video Player (used by P2StudyScreen & Split Views).
 */
@Composable
fun SideBySideVideoPlayer(
    story: NewsStory,
    serverUrl: String,
    isPlaying: Boolean,
    isPaused: Boolean = false,
    tslUnavailable: Boolean = false,
    captionsEnabled: Boolean = true,
    signerCaptionMode: String = "dual_gloss",
    externalSeekMs: Long? = null,
    onTogglePlay: () -> Unit,
    modifier: Modifier = Modifier
) {
    val cues = story.syncManifest?.cues.orEmpty()
    val signLang = story.syncManifest?.signLanguage ?: "TTSL"
    var positionMs by remember(story.id) { mutableStateOf(0L) }
    val activeCue: SyncCue? = remember(cues, positionMs, externalSeekMs) {
        val effMs = externalSeekMs ?: positionMs
        if (cues.isEmpty()) null else {
            val maxEnd = cues.maxOfOrNull { it.subjectEnd }?.coerceAtLeast(0.1) ?: 4.0
            val sec = ((effMs / 1000.0) % maxEnd + maxEnd) % maxEnd
            cues.firstOrNull { sec >= it.subjectStart && sec < it.subjectEnd } ?: cues.last()
        }
    }
    val signerSeekMs: Long? = remember(externalSeekMs, activeCue) {
        val subjMs = externalSeekMs ?: return@remember null
        val c = activeCue ?: return@remember subjMs
        val s0 = c.subjectStart
        val s1 = (c.subjectEnd).coerceAtLeast(s0 + 0.1)
        val g0 = c.signerStart
        val g1 = (c.signerEnd).coerceAtLeast(g0 + 0.1)
        val frac = ((subjMs / 1000.0 - s0) / (s1 - s0)).coerceIn(0.0, 1.0)
        ((g0 + frac * (g1 - g0)) * 1000.0).toLong()
    }
    Box(modifier = modifier) {
        UniversalDualVideoBox(
            story = story,
            serverUrl = serverUrl,
            isPaused = isPaused,
            tslUnavailable = tslUnavailable,
            initialSplitPct = 0.56f,
            externalSeekMs = externalSeekMs,
            onPositionMs = { positionMs = it },
            onToggleMasterPlay = onTogglePlay,
            modifier = Modifier.fillMaxSize()
        )
    }
}

/**
 * HDR-001: Masthead with Inclusave logo matched cleanly to 2-row height + Avatar -> Collapses to Down Arrow when Drawer expanded.
 */
@Composable
fun RegionalNewsMasthead(
    focusDimmed: Boolean,
    drawerExpanded: Boolean = false,
    minimizedAlertTier: Int? = null,
    canAckMinimize: Boolean = false,
    isLandscape: Boolean = false,
    compactHeaderMode: Boolean = true,
    categories: List<String> = emptyList(),
    conditions: List<ConditionAlert> = emptyList(),
    onConditionTap: (ConditionAlert) -> Unit = {},
    selectedCategory: String = "Latest",
    onSelectCategory: (String) -> Unit = {},
    searchQuery: String = "",
    onSearchQueryChange: (String) -> Unit = {},
    searchExpanded: Boolean = false,
    onSearchExpandedChange: (Boolean) -> Unit = {},
    onUserInteraction: () -> Unit = {},
    onCollapseDrawer: () -> Unit = {},
    onRestoreMinimizedAlert: () -> Unit = {},
    onRequestAckMinimize: () -> Unit = {},
    hideCategoryTabs: Boolean = false,
    onLogoClick: () -> Unit = {},
    onOpenSettings: () -> Unit,
    onOpenProfile: () -> Unit
) {
    var menuExpanded by remember { mutableStateOf(false) }
    val collapsed = drawerExpanded && focusDimmed
    val useCompactInline = isLandscape && compactHeaderMode && !hideCategoryTabs

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(InclusaveDesignTokens.BgCanvas)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(
                    horizontal = if (isLandscape) 8.dp else 14.dp,
                    vertical = if (isLandscape || collapsed) 3.dp else 8.dp
                ),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                modifier = Modifier
                    .then(if (useCompactInline || isLandscape) Modifier.wrapContentWidth() else Modifier.weight(1f))
                    .alpha(if (focusDimmed) 0.28f else 1f)
                    .clickable { onLogoClick() },
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(7.dp)
            ) {
                Image(
                    painter = painterResource(id = R.drawable.logo_inclusave_mark),
                    contentDescription = "Inclusave Logo",
                    contentScale = ContentScale.Fit,
                    modifier = Modifier.size(if (isLandscape || collapsed) 26.dp else 36.dp)
                )
                Image(
                    painter = painterResource(id = R.drawable.wordmark_inclusave_byline),
                    contentDescription = "Inclusave News Safety Learn — Return Home",
                    contentScale = ContentScale.Fit,
                    alignment = Alignment.CenterStart,
                    modifier = Modifier
                        .height(if (isLandscape || collapsed) 24.dp else 32.dp)
                        .widthIn(max = if (isLandscape) 104.dp else 132.dp)
                )
            }

            ConditionIconRow(conditions, onConditionTap)

            if (useCompactInline) {
                Spacer(Modifier.width(8.dp))
                if (searchExpanded) {
                    Row(
                        modifier = Modifier
                            .weight(1f)
                            .height(32.dp)
                            .clip(RoundedCornerShape(99.dp))
                            .background(Color(0xFF0A1D33))
                            .border(1.dp, InclusaveTokens.AccentCyan, RoundedCornerShape(99.dp))
                            .padding(horizontal = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Default.Search, contentDescription = null, tint = InclusaveTokens.AccentCyan, modifier = Modifier.size(15.dp))
                        Spacer(Modifier.width(6.dp))
                        androidx.compose.foundation.text.BasicTextField(
                            value = searchQuery,
                            onValueChange = {
                                onUserInteraction()
                                onSearchQueryChange(it)
                            },
                            singleLine = true,
                            textStyle = androidx.compose.ui.text.TextStyle(color = Color.White, fontSize = 12.sp),
                            cursorBrush = androidx.compose.ui.graphics.SolidColor(InclusaveTokens.AccentCyan),
                            modifier = Modifier.weight(1f),
                            decorationBox = { innerTextField ->
                                if (searchQuery.isEmpty()) {
                                    Text("Search T&T news & alerts...", color = InclusaveTokens.TextMuted, fontSize = 12.sp)
                                }
                                innerTextField()
                            }
                        )
                        IconButton(
                            onClick = {
                                if (searchQuery.isNotEmpty()) onSearchQueryChange("")
                                onSearchExpandedChange(false)
                            },
                            modifier = Modifier.size(24.dp)
                        ) {
                            Icon(Icons.Default.Close, contentDescription = "Close Search", tint = Color.White, modifier = Modifier.size(15.dp))
                        }
                    }
                } else {
                    Row(
                        modifier = Modifier
                            .weight(1f)
                            .height(30.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(Brush.verticalGradient(listOf(Color(0xFF122942), Color(0xFF081628))))
                            .border(1.dp, Color(0x3893C5FD), RoundedCornerShape(10.dp))
                            .padding(horizontal = 3.dp, vertical = 2.dp)
                            .alpha(if (focusDimmed) 0.28f else 1f),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        categories.forEachIndexed { idx, cat ->
                            if (idx > 0) {
                                Box(Modifier.width(1.dp).height(12.dp).background(Color(0x5993C2DE)))
                            }
                            val isSel = cat == selectedCategory
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxHeight()
                                    .clip(RoundedCornerShape(7.dp))
                                    .background(
                                        if (isSel) Brush.verticalGradient(listOf(Color(0xFF0A6FC2), Color(0xFF055FA8)))
                                        else Brush.verticalGradient(listOf(Color.Transparent, Color.Transparent))
                                    )
                                    .clickable(enabled = !focusDimmed) {
                                        onUserInteraction()
                                        if (!focusDimmed) onSelectCategory(cat)
                                    }
                                    .padding(horizontal = 2.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = if (cat == "Latest") "• Latest" else cat,
                                    color = if (isSel) Color.White else Color(0xFFE2E8F0),
                                    fontWeight = if (isSel) FontWeight.ExtraBold else FontWeight.Bold,
                                    fontSize = 12.sp,
                                    maxLines = 1,
                                    textAlign = TextAlign.Center,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
                Spacer(Modifier.width(6.dp))
                Box(
                    modifier = Modifier
                        .size(30.dp)
                        .clip(CircleShape)
                        .background(if (searchExpanded) InclusaveTokens.AccentCyan.copy(alpha = 0.22f) else Color(0xFF0D2238))
                        .border(1.dp, if (searchExpanded) InclusaveTokens.AccentCyan else Color(0x5593C5FD), CircleShape)
                        .clickable {
                            onUserInteraction()
                            onSearchExpandedChange(!searchExpanded)
                        }
                        .semantics { contentDescription = "Toggle Search Bar" },
                    contentAlignment = Alignment.Center
                ) {
                    Icon(Icons.Default.Search, contentDescription = "Search", tint = Color.White, modifier = Modifier.size(16.dp))
                }
                Spacer(Modifier.width(6.dp))
            } else if (isLandscape) {
                Spacer(Modifier.width(10.dp))
                // Primary-position search bar in main header for Drawer / Expanded Mode
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .height(32.dp)
                        .clip(RoundedCornerShape(99.dp))
                        .background(Color(0xFF0A1D33))
                        .border(1.dp, Color(0x5593C5FD), RoundedCornerShape(99.dp))
                        .padding(horizontal = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Default.Search, contentDescription = null, tint = InclusaveTokens.AccentCyan, modifier = Modifier.size(15.dp))
                    Spacer(Modifier.width(6.dp))
                    androidx.compose.foundation.text.BasicTextField(
                        value = searchQuery,
                        onValueChange = {
                            onUserInteraction()
                            onSearchQueryChange(it)
                        },
                        singleLine = true,
                        textStyle = androidx.compose.ui.text.TextStyle(color = Color.White, fontSize = 12.sp),
                        cursorBrush = androidx.compose.ui.graphics.SolidColor(InclusaveTokens.AccentCyan),
                        modifier = Modifier.weight(1f),
                        decorationBox = { innerTextField ->
                            if (searchQuery.isEmpty()) {
                                Text("Search Trinidad & Tobago news, alerts...", color = InclusaveTokens.TextMuted, fontSize = 12.sp)
                            }
                            innerTextField()
                        }
                    )
                    if (searchQuery.isNotEmpty()) {
                        IconButton(onClick = { onSearchQueryChange("") }, modifier = Modifier.size(22.dp)) {
                            Icon(Icons.Default.Close, contentDescription = "Clear Search", tint = Color.White, modifier = Modifier.size(14.dp))
                        }
                    }
                }
                Spacer(Modifier.width(8.dp))
            }

            if (minimizedAlertTier != null) {
                Row(
                    modifier = Modifier
                        .padding(end = 6.dp)
                        .clip(RoundedCornerShape(99.dp))
                        .background(InclusaveTokens.AlertRed)
                        .border(1.5.dp, Color(0xFFFCA5A5), RoundedCornerShape(99.dp))
                        .clickable { onRestoreMinimizedAlert() }
                        .padding(horizontal = 8.dp, vertical = 5.dp)
                        .semantics { contentDescription = "Active Tier $minimizedAlertTier Emergency Status Chip. Tap to restore full alert banner" },
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Icon(Icons.Default.Warning, contentDescription = null, tint = InclusaveTokens.WarnYellow, modifier = Modifier.size(14.dp))
                    Text("${EchoCopy.severity(minimizedAlertTier ?: 3)} active", color = Color.White, fontWeight = FontWeight.Black, fontSize = 12.sp, maxLines = 1)
                }
            }
            if (!isLandscape) {
                if (searchExpanded) {
                    Row(
                        modifier = Modifier
                            .widthIn(min = 110.dp, max = 165.dp)
                            .height(32.dp)
                            .padding(end = 4.dp)
                            .clip(RoundedCornerShape(99.dp))
                            .background(Color(0xFF0A1D33))
                            .border(1.dp, InclusaveTokens.AccentCyan, RoundedCornerShape(99.dp))
                            .padding(horizontal = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        androidx.compose.foundation.text.BasicTextField(
                            value = searchQuery,
                            onValueChange = {
                                onUserInteraction()
                                onSearchQueryChange(it)
                            },
                            singleLine = true,
                            textStyle = androidx.compose.ui.text.TextStyle(color = Color.White, fontSize = 12.sp),
                            cursorBrush = androidx.compose.ui.graphics.SolidColor(InclusaveTokens.AccentCyan),
                            modifier = Modifier.weight(1f),
                            decorationBox = { innerTextField ->
                                if (searchQuery.isEmpty()) {
                                    Text("Search...", color = InclusaveTokens.TextMuted, fontSize = 12.sp)
                                }
                                innerTextField()
                            }
                        )
                        IconButton(
                            onClick = {
                                if (searchQuery.isNotEmpty()) onSearchQueryChange("")
                                onSearchExpandedChange(false)
                            },
                            modifier = Modifier.size(20.dp)
                        ) {
                            Icon(Icons.Default.Close, contentDescription = "Close Search", tint = Color.White, modifier = Modifier.size(13.dp))
                        }
                    }
                } else {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        modifier = Modifier.padding(end = 12.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(28.dp)
                                .clickable {
                                    onUserInteraction()
                                    onSearchExpandedChange(true)
                                }
                                .semantics { contentDescription = "Search" },
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(Icons.Default.Search, contentDescription = "Search", tint = Color(0xFFCBD5E1), modifier = Modifier.size(22.dp))
                        }
                        Box(
                            modifier = Modifier
                                .size(28.dp)
                                .clickable {
                                    onUserInteraction()
                                    onOpenSettings()
                                }
                                .semantics { contentDescription = "Notifications" },
                            contentAlignment = Alignment.Center
                        ) {
                            BottomNavGlyph("Alerts", isSelected = false, tint = Color(0xFFCBD5E1), modifier = Modifier.size(20.dp))
                        }
                    }
                }
            }
            Box {
                if (collapsed) {
                    Box(
                        modifier = Modifier
                            .size(width = 34.dp, height = 28.dp)
                            .clip(RoundedCornerShape(9.dp))
                            .background(Color(0xFF0D2238))
                            .border(1.5.dp, InclusaveTokens.AccentCyan, RoundedCornerShape(9.dp))
                            .clickable { onUserInteraction(); menuExpanded = true }
                            .semantics { contentDescription = "Expand Profile and Settings Menu" },
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(Icons.Default.KeyboardArrowDown, contentDescription = null, tint = Color.White, modifier = Modifier.size(20.dp))
                    }
                } else {
                    Box(
                        modifier = Modifier
                            .size(if (isLandscape) 30.dp else 30.dp)
                            .clip(CircleShape)
                            .background(Color(0xFF1E293B))
                            .border(1.dp, Color(0x5594A3B8), CircleShape)
                            .clickable { onUserInteraction(); menuExpanded = true }
                            .semantics { contentDescription = "User Profile & Settings Menu" },
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            Icons.Default.Person,
                            contentDescription = "User Profile",
                            tint = Color(0xFFE2E8F0),
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
                DropdownMenu(
                    expanded = menuExpanded,
                    onDismissRequest = { menuExpanded = false },
                    modifier = Modifier.background(Color(0xFF0D2238))
                ) {
                    if (collapsed) {
                        DropdownMenuItem(
                            text = { Text("Collapse Alert Drawer", color = InclusaveTokens.WarnYellow, fontWeight = FontWeight.Bold) },
                            leadingIcon = { Icon(Icons.Default.KeyboardArrowUp, contentDescription = null, tint = InclusaveTokens.WarnYellow) },
                            onClick = { menuExpanded = false; onCollapseDrawer() }
                        )
                    }
                    if (canAckMinimize) {
                        DropdownMenuItem(
                            text = { Text("Acknowledge & Minimize (Local)", color = Color(0xFFFCA5A5), fontWeight = FontWeight.ExtraBold) },
                            leadingIcon = { Icon(Icons.Default.VerifiedUser, contentDescription = null, tint = Color(0xFFFCA5A5)) },
                            onClick = { menuExpanded = false; onRequestAckMinimize() }
                        )
                    }
                    DropdownMenuItem(
                        text = { Text("Profile & Preferences", color = Color.White, fontWeight = FontWeight.SemiBold) },
                        leadingIcon = { Icon(Icons.Default.PersonOutline, contentDescription = null, tint = InclusaveTokens.AccentCyan) },
                        onClick = { menuExpanded = false; onOpenProfile() }
                    )
                    DropdownMenuItem(
                        text = { Text("Settings", color = Color.White, fontWeight = FontWeight.Bold) },
                        leadingIcon = { Icon(Icons.Default.Settings, contentDescription = null, tint = InclusaveTokens.AccentCyan) },
                        onClick = { menuExpanded = false; onOpenSettings() }
                    )
                }
            }
        }
        if (isLandscape && !compactHeaderMode && categories.isNotEmpty()) {
            EditorialCategoryCarousel(categories, selectedCategory, focusDimmed) { cat ->
                onUserInteraction()
                if (!focusDimmed) onSelectCategory(cat)
            }
        }
    }
}

/**
 * NAV-001: ui_navbar_navy container holding fits-on-screen categories with evenly placed hairline dividers.
 * Strictly blocks clicks when focusDimmed is true.
 */
@Composable
fun EditorialCategoryCarousel(
    categories: List<String>,
    selected: String,
    focusDimmed: Boolean,
    onSelect: (String) -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(Color(0xFF0B101B))
            .alpha(if (focusDimmed) 0.28f else 1f)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            categories.forEach { cat ->
                val isSel = cat == selected
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .clickable(enabled = !focusDimmed) { if (!focusDimmed) onSelect(cat) }
                        .padding(top = 8.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        text = cat,
                        color = if (isSel) Color(0xFFF8FAFC) else Color(0xFF94A3B8),
                        fontWeight = if (isSel) FontWeight.ExtraBold else FontWeight.SemiBold,
                        fontSize = 11.5.sp,
                        maxLines = 1,
                        textAlign = TextAlign.Center,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(bottom = 7.dp)
                    )
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(0.68f)
                            .height(2.5.dp)
                            .clip(RoundedCornerShape(99.dp))
                            .background(if (isSel) Color(0xFF38BDF8) else Color.Transparent)
                    )
                }
            }
        }
        Box(Modifier.fillMaxWidth().height(1.dp).background(Color(0x2494A3B8)))
    }
}

/**
 * Dual-Half Synchronized Caption & Provenance Overlay:
 * - Left Subject Half: standard Closed Caption
 * - Right Signer Half: coinciding Auto-Caption + Sign Gloss underneath
 * - Unsigned Cue: immediately shifts color to high-visibility Amber/Gold provenance warning flagged for Deaf Panel
 */
@Composable
fun SplitCaptionOverlayBar(
    cue: SyncCue?,
    signLanguage: String,
    isRightSignerHalf: Boolean,
    signerCaptionMode: String = "dual_gloss",
    modifier: Modifier = Modifier
) {
    if (cue == null) return
    val isUnsigned = !cue.signedVerified
    val bgColor = if (isUnsigned) Color(0xF078350F) else Color(0xDB040C18)
    val borderColor = if (isUnsigned) Color(0xFFF59E0B) else Color(0x7338BDF8)
    val badgeColor = if (isUnsigned) Color(0xFFFDE68A) else Color(0xFF7DD3FC)
    val mainTextColor = if (isUnsigned) Color(0xFFFEF3C7) else Color(0xFFF8FAFC)

    Column(
        modifier = modifier
            .clip(RoundedCornerShape(7.dp))
            .background(bgColor)
            .border(if (isUnsigned) 1.5.dp else 1.dp, borderColor, RoundedCornerShape(7.dp))
            .padding(horizontal = 6.dp, vertical = 3.dp)
    ) {
        Text(
            text = if (isUnsigned) {
                if (isRightSignerHalf) "⚠ UNSIGNED • FLAGGED FOR PANEL" else "⚠ UNSIGNED • PANEL REVIEW"
            } else {
                if (isRightSignerHalf) "✓ $signLanguage AUTO-CC & GLOSS" else "✓ CC • $signLanguage SYNCED"
            },
            color = badgeColor,
            fontSize = 12.sp,
            fontWeight = FontWeight.Black,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        val primaryText = if (!isRightSignerHalf || signerCaptionMode == "mirror") {
            cue.subjectCaption
        } else {
            cue.signerCaption.ifBlank { cue.subjectCaption }
        }
        Text(
            text = primaryText,
            color = mainTextColor,
            fontSize = 12.sp,
            lineHeight = 11.5.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )
        if (isRightSignerHalf && signerCaptionMode != "mirror" && cue.signerGloss.isNotBlank()) {
            Text(
                text = "$signLanguage GLOSS: ${cue.signerGloss}",
                color = if (isUnsigned) Color(0xFFFDE68A) else Color(0xFFBAE6FD),
                fontSize = 12.sp,
                fontWeight = FontWeight.ExtraBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(top = 1.dp)
            )
        }
        if (isUnsigned) {
            Text(
                text = cue.provenance,
                color = Color(0xFFFCD34D),
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(top = 1.dp)
            )
        }
    }
}

/**
 * HERO-001: Lead Story Card (Protected Streaming Player + Breaking overlay + Sign Zoom 1x/1.5x/Docked Below Video)
 */
@Composable
fun LeadStoryCard(
    stories: List<NewsStory>,
    activeIndex: Int,
    tslUnavailable: Boolean,
    signZoomMode: Int,
    serverUrl: String,
    isPlayingVideo: Boolean,
    isPausedVideo: Boolean = false,
    slidUpCompact: Boolean = false,
    isLandscape: Boolean = false,
    pipInlayMode: String = "off",
    heroSideBySide: Boolean = false,
    captionsEnabled: Boolean = true,
    signerCaptionMode: String = "dual_gloss",
    modifier: Modifier = Modifier,
    onCollapseDrawer: () -> Unit = {},
    onTogglePlay: () -> Unit,
    onEnterSideBySide: () -> Unit = {},
    onExitSideBySide: () -> Unit = {},
    onOpenSettings: () -> Unit,
    onSelectDot: (Int) -> Unit,
    onOpenStory: (NewsStory) -> Unit,
    onVideoStackedChanged: ((Boolean) -> Unit)? = null
) {
    val story = stories.getOrNull(activeIndex) ?: return
    val pipW = if (signZoomMode == 1) 152.dp else 104.dp
    val pipH = if (signZoomMode == 1) 104.dp else 70.dp
    val cues = story.syncManifest?.cues.orEmpty()
    val signLang = story.syncManifest?.signLanguage ?: "TTSL"
    var subjectPosMs by remember(story.id) { mutableStateOf(0L) }
    val activeCue: SyncCue? = remember(cues, subjectPosMs) {
        if (cues.isEmpty()) null else {
            val maxEnd = cues.maxOfOrNull { it.subjectEnd }?.coerceAtLeast(0.1) ?: 4.0
            val sec = ((subjectPosMs / 1000.0) % maxEnd + maxEnd) % maxEnd
            cues.firstOrNull { sec >= it.subjectStart && sec < it.subjectEnd } ?: cues.last()
        }
    }
    val signerRate: Float = remember(activeCue) {
        if (activeCue == null) 1.0f else {
            val sDur = (activeCue.subjectEnd - activeCue.subjectStart).coerceAtLeast(0.1)
            val gDur = (activeCue.signerEnd - activeCue.signerStart).coerceAtLeast(0.1)
            (gDur / sDur).toFloat().coerceIn(0.85f, 1.20f)
        }
    }
    val signerTargetMs: Long? = remember(activeCue, subjectPosMs) {
        if (activeCue == null) null else {
            val sDur = (activeCue.subjectEnd - activeCue.subjectStart).coerceAtLeast(0.1)
            val sec = subjectPosMs / 1000.0
            val frac = ((sec - activeCue.subjectStart) / sDur).coerceIn(0.0, 1.0)
            ((activeCue.signerStart + frac * (activeCue.signerEnd - activeCue.signerStart)) * 1000.0).toLong()
        }
    }

    Column(
        modifier = modifier
            .padding(
                horizontal = if (isLandscape) 4.dp else 10.dp,
                vertical = if (slidUpCompact || isLandscape) 2.dp else 6.dp
            )
            .clip(RoundedCornerShape(14.dp))
            .background(Color(0xFF070709))
            .border(0.8.dp, if (heroSideBySide) InclusaveTokens.AccentCyan else Color(0xFF222228), RoundedCornerShape(14.dp))
            .animateContentSize()
    ) {
        if (slidUpCompact) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(62.dp)
                    .clickable { onCollapseDrawer() },
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(Modifier.width(96.dp).fillMaxHeight()) {
                    LayerCSceneArt(story.sceneKind, Modifier.fillMaxSize())
                }
                Column(Modifier.weight(1f).padding(horizontal = 10.dp)) {
                    Text(story.headline, color = Color.White, fontWeight = FontWeight.Bold, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text("Tap banner or card to expand main broadcast", color = InclusaveTokens.AccentCyan, fontSize = 12.sp, maxLines = 1)
                }
            }
            return@Column
        }
        // Accessible Side-by-Side Dual Video Playback Mode (Subject Video + Same TTSL Interpreter Video Side-by-Side)
        if (heroSideBySide) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .then(if (isLandscape) Modifier.weight(1f) else Modifier.aspectRatio(16f / 9f))
                    .background(Color(0xFF030912))
            ) {
                UniversalDualVideoBox(
                    story = story,
                    serverUrl = serverUrl,
                    isPaused = isPausedVideo,
                    playbackSpeed = signerRate,
                    tslUnavailable = tslUnavailable,
                    onPositionMs = { subjectPosMs = it },
                    onToggleMasterPlay = onTogglePlay,
                    onLayoutModeChanged = onVideoStackedChanged,
                    modifier = Modifier.fillMaxSize()
                )
                Row(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(6.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (isLandscape) {
                        val act = LocalContext.current as? android.app.Activity
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(999.dp))
                                .background(Color(0xE00A243D))
                                .border(1.dp, InclusaveTokens.AccentCyan, RoundedCornerShape(999.dp))
                                .clickable {
                                    onExitSideBySide()
                                    act?.requestedOrientation = android.content.pm.ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
                                }
                                .padding(horizontal = 9.dp, vertical = 3.dp)
                        ) {
                            Text("⟳ Portrait", color = Color(0xFFE0F2FE), fontSize = 11.5.sp, fontWeight = FontWeight.ExtraBold)
                        }
                    }
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(999.dp))
                            .background(Color(0xE0050D18))
                            .border(1.dp, Color(0x66FFFFFF), RoundedCornerShape(999.dp))
                            .clickable { onExitSideBySide() }
                            .padding(horizontal = 9.dp, vertical = 3.dp)
                    ) {
                        Text("✕ Exit Split", color = Color.White, fontSize = 11.5.sp, fontWeight = FontWeight.ExtraBold)
                    }
                }
                Row(
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .fillMaxWidth()
                        .background(Brush.verticalGradient(listOf(Color.Transparent, Color(0xEB040B14))))
                        .clickable { onOpenStory(story) }
                        .padding(horizontal = 8.dp, vertical = 5.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(story.headline, color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.ExtraBold, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                    Spacer(Modifier.width(6.dp))
                    Text("CC ON", color = Color(0xFF7DD3FC), fontSize = 12.sp, fontWeight = FontWeight.Black)
                }
            }
            return@Column
        }
        // Default Dual-Feed Stage on Home: Portrait stacks Interpreter BELOW Subject (330.dp);
        // Landscape ALWAYS dedicates 100% of stage space to the live dual-video box (never wastes space on static TTSL Docked band)
        val useNormalSplit = isLandscape || signZoomMode != 2
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .then(if (isLandscape) Modifier.weight(1f) else Modifier.height(330.dp))
                .background(Color(0xFF050507))
        ) {
            if (useNormalSplit) {
                UniversalDualVideoBox(
                    story = story,
                    serverUrl = serverUrl,
                    isPaused = isPausedVideo,
                    tslUnavailable = tslUnavailable,
                    defaultVertical = !isLandscape,
                    onPositionMs = { subjectPosMs = it },
                    onToggleMasterPlay = onTogglePlay,
                    onLayoutModeChanged = onVideoStackedChanged,
                    modifier = Modifier.fillMaxSize()
                )
            } else {
                ProtectedStreamVideoPlayer(
                    story = story,
                    serverUrl = serverUrl,
                    isPlaying = isPlayingVideo,
                    isPaused = isPausedVideo,
                    onTogglePlay = onTogglePlay,
                    modifier = Modifier.fillMaxSize()
                )
            }
            if (story.showLiveBadge && isLandscape) {
                Box(
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(8.dp)
                        .clip(RoundedCornerShape(6.dp))
                        .background(EchoStyle.liveBrush())
                        .padding(horizontal = 8.dp, vertical = 3.dp)
                ) {
                    Text("• LIVE", color = EchoStyle.liveText, fontWeight = FontWeight.ExtraBold, fontSize = 12.sp)
                }
            }
            if (useNormalSplit && isLandscape) {
                val act = LocalContext.current as? android.app.Activity
                Row(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(8.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(999.dp))
                            .background(Color(0xD90A243D))
                            .border(1.dp, InclusaveTokens.AccentCyan, RoundedCornerShape(999.dp))
                            .clickable {
                                act?.requestedOrientation = android.content.pm.ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
                            }
                            .padding(horizontal = 9.dp, vertical = 3.dp)
                    ) {
                        Text("⟳ Portrait", color = Color(0xFFE0F2FE), fontSize = 11.sp, fontWeight = FontWeight.ExtraBold)
                    }
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(999.dp))
                            .background(Color(0xB80B101B))
                            .border(1.dp, Color(0x4094A3B8), RoundedCornerShape(999.dp))
                            .clickable { onEnterSideBySide() }
                            .padding(horizontal = 9.dp, vertical = 3.dp)
                    ) {
                        Text("⤢ Split", color = Color(0xFFE2E8F0), fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    }
                }
            } else if (!useNormalSplit && signZoomMode != 2) {
                Box(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(8.dp)
                        .size(width = pipW, height = pipH)
                        .clip(RoundedCornerShape(8.dp))
                        .background(Color(0xFF0B2239))
                        .border(2.dp, if (signZoomMode == 1) InclusaveTokens.AccentCyan else Color(0xFFE2E8F0), RoundedCornerShape(8.dp))
                        .clickable { onEnterSideBySide() }
                ) {
                    if (tslUnavailable || !story.tslApproved) {
                        Column(
                            modifier = Modifier.fillMaxSize().padding(5.dp),
                            verticalArrangement = Arrangement.SpaceBetween
                        ) {
                            Box(
                                modifier = Modifier
                                    .align(Alignment.End)
                                    .clip(RoundedCornerShape(3.dp))
                                    .background(Color(0xFF0284C7))
                                    .padding(horizontal = 4.dp, vertical = 1.dp)
                            ) {
                                Text("TTSL", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                            }
                            Text(
                                "TTSL Unavail\nCaptions On",
                                color = Color.White,
                                fontSize = 12.sp,
                                lineHeight = 12.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    } else {
                        Image(
                            painter = painterResource(id = R.drawable.img_pip_tsl_indo_trini),
                            contentDescription = "Simulated TTSL Sign Language Interpreter",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize()
                        )
                        Box(
                            modifier = Modifier
                                .align(Alignment.TopEnd)
                                .padding(3.dp)
                                .clip(RoundedCornerShape(4.dp))
                                .background(Color(0xCC0284C7))
                                .padding(horizontal = 4.dp, vertical = 1.dp)
                        ) {
                            Text(if (signZoomMode == 1) "TTSL 1.5x" else "TTSL", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
            // Landscape keeps compact bottom scrim; Portrait moves ALL text/controls BELOW the video into the dedicated Calm Deck!
            if (isLandscape) {
                Column(
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .fillMaxWidth()
                        .background(Brush.verticalGradient(listOf(Color.Transparent, Color(0xDC050D18), Color(0xF7050D18))))
                        .clickable { onOpenStory(story) }
                        .padding(horizontal = 10.dp, vertical = 7.dp)
                ) {
                    Text(story.headline, color = Color.White, fontWeight = FontWeight.ExtraBold, fontSize = 15.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }
        // PORTRAIT FLAGSHIP CALM DECK — 100% BELOW THE UNOBSTRUCTED SPLIT-SCREEN VIDEO & TTSL SIGNER
        if (!isLandscape) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(Color(0xFF070709))
                    .clickable { onOpenStory(story) }
                    .padding(horizontal = 14.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(999.dp))
                            .background(Color(0xFF17353D))
                            .padding(horizontal = 9.dp, vertical = 3.dp)
                    ) {
                        Text(
                            if (story.showLiveBadge) "● LIVE · TTSL" else "TTSL SIGNED",
                            color = Color(0xFF99F6E4),
                            fontSize = 10.sp,
                            fontWeight = FontWeight.SemiBold,
                            letterSpacing = 0.4.sp
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(5.dp), verticalAlignment = Alignment.CenterVertically) {
                        stories.indices.forEach { idx ->
                            Box(
                                modifier = Modifier
                                    .size(if (idx == activeIndex) 7.dp else 5.dp)
                                    .clip(CircleShape)
                                    .background(if (idx == activeIndex) Color(0xFF38BDF8) else Color(0x4494A3B8))
                                    .clickable { onSelectDot(idx) }
                            )
                        }
                    }
                }
                Text(
                    story.headline,
                    color = Color(0xFFF8FAFC),
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 16.5.sp,
                    lineHeight = 21.5.sp,
                    letterSpacing = (-0.3).sp,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(top = 2.dp)
                )
                Text(
                    story.summary,
                    color = Color(0xFF94A3B8),
                    fontWeight = FontWeight.Normal,
                    fontSize = 12.5.sp,
                    lineHeight = 17.sp,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                // Clean Borderless Single-Row Playback Bar (Exact v3 Showcase Fidelity)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(26.dp)
                            .clickable { onTogglePlay() },
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            if (isPlayingVideo && !isPausedVideo) Icons.Default.Pause else Icons.Default.PlayArrow,
                            contentDescription = "Play or Pause",
                            tint = Color(0xFFE2E8F0),
                            modifier = Modifier.size(22.dp)
                        )
                    }
                    Box(
                        modifier = Modifier
                            .size(26.dp)
                            .clickable { onTogglePlay() },
                        contentAlignment = Alignment.Center
                    ) {
                        CircularSeekIcon(forward = false, tint = Color(0xFFCBD5E1), modifier = Modifier.size(22.dp))
                    }
                    Box(
                        modifier = Modifier
                            .size(26.dp)
                            .clickable { onTogglePlay() },
                        contentAlignment = Alignment.Center
                    ) {
                        CircularSeekIcon(forward = true, tint = Color(0xFFCBD5E1), modifier = Modifier.size(22.dp))
                    }
                    // Sleek Scrubber with Crisp Circular Thumb Knob
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(16.dp),
                        contentAlignment = Alignment.CenterStart
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(3.dp)
                                .clip(RoundedCornerShape(99.dp))
                                .background(Color(0xFF2B3A55))
                        )
                        val liveLeadProgress = ((subjectPosMs / 60_000f).coerceIn(0.02f, 1f))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth(liveLeadProgress)
                                    .height(3.dp)
                                    .clip(RoundedCornerShape(99.dp))
                                    .background(Color(0xFF94A3B8))
                            )
                            Box(
                                modifier = Modifier
                                    .size(10.dp)
                                    .clip(CircleShape)
                                    .background(Color(0xFFE2E8F0))
                            )
                        }
                    }
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(4.dp))
                            .border(1.2.dp, Color(0xFF94A3B8), RoundedCornerShape(4.dp))
                            .clickable { onOpenStory(story) }
                            .padding(horizontal = 5.dp, vertical = 1.5.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text("💬", fontSize = 10.sp)
                    }
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(4.dp))
                            .border(1.2.dp, if (captionsEnabled) Color(0xFFCBD5E1) else Color(0xFF64748B), RoundedCornerShape(4.dp))
                            .clickable { onOpenSettings() }
                            .padding(horizontal = 5.dp, vertical = 1.5.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text("CC", color = if (captionsEnabled) Color(0xFFE2E8F0) else Color(0xFF64748B), fontSize = 9.5.sp, fontWeight = FontWeight.Bold)
                    }
                    Box(
                        modifier = Modifier
                            .size(24.dp)
                            .clickable { onEnterSideBySide() },
                        contentAlignment = Alignment.Center
                    ) {
                        FullscreenCornerIcon(tint = Color(0xFFCBD5E1), modifier = Modifier.size(17.dp))
                    }
                }
            }
        }
        // Landscape dedicates 100% of its height directly to the live Dual-Feed Interpreter Video (no static TTSL Docked band)
    }
}

/**
 * ALERT-001: Calm All-Clear Standby Strip when NO emergency active; Slanted Split Amber+Red during Active Alert
 */
@Composable
fun SplitEmergencyAlertBanner(
    amberState: AmberSegmentState,
    notice: EmergencyNotice?,
    emergencyActive: Boolean,
    isLandscape: Boolean = false,
    onAmberClick: () -> Unit,
    onRedClick: () -> Unit
) {
    val redVisible = emergencyActive && notice != null && notice.verified
    if (!redVisible || notice == null) {
        // Calm, borderless filmic glass standby bar (no high-contrast outline when no alert active)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = if (isLandscape) 2.dp else 4.dp)
                .clip(RoundedCornerShape(if (isLandscape) 9.dp else 12.dp))
                .background(Brush.verticalGradient(listOf(Color(0xB8122236), Color(0xDB0A1422))))
                .padding(horizontal = 12.dp, vertical = if (isLandscape) 5.dp else 9.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(Modifier.size(8.dp).clip(CircleShape).background(Color(0xCC34D399)))
            Spacer(Modifier.width(9.dp))
            Text(
                "Network Clear — No active T&T emergency warnings",
                color = Color(0xFF9FB1C6),
                fontSize = if (isLandscape) 11.sp else 12.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        return
    }

    val amberSlant = remember {
        GenericShape { size, _ ->
            moveTo(0f, 0f)
            lineTo(size.width, 0f)
            lineTo(size.width * 0.82f, size.height)
            lineTo(0f, size.height)
            close()
        }
    }
    val redSlant = remember {
        GenericShape { size, _ ->
            moveTo(size.height * 0.30f, 0f)
            lineTo(size.width, 0f)
            lineTo(size.width, size.height)
            lineTo(0f, size.height)
            close()
        }
    }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 8.dp, vertical = if (isLandscape) 2.dp else 3.dp)
            .clip(RoundedCornerShape(if (isLandscape) 9.dp else 11.dp))
            .border(1.dp, Color(0x4DFFFFFF), RoundedCornerShape(if (isLandscape) 9.dp else 11.dp))
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(if (isLandscape) 38.dp else 58.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (amberState.visible) {
                Row(
                    modifier = Modifier
                        .width(if (isLandscape) 86.dp else 96.dp)
                        .fillMaxHeight()
                        .clip(amberSlant)
                        .background(Brush.verticalGradient(listOf(Color(0xFFFDE047), Color(0xFFF59E0B))))
                        .clickable(onClick = onAmberClick)
                        .padding(start = 8.dp, end = if (isLandscape) 12.dp else 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Image(
                        painter = painterResource(id = R.drawable.ic_alert_triangle),
                        contentDescription = "Amber warning caution status (${amberState.severity})",
                        contentScale = ContentScale.Fit,
                        modifier = Modifier.size(if (isLandscape) 19.dp else 24.dp)
                    )
                    Text("ALERT", color = Color(0xFF7F1D1D), fontWeight = FontWeight.Black, fontSize = if (isLandscape) 10.sp else 11.sp, maxLines = 1)
                }
            }
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .offset(x = if (amberState.visible) (-16).dp else 0.dp)
                    .clip(if (amberState.visible) redSlant else RoundedCornerShape(10.dp))
                    .background(Brush.verticalGradient(listOf(Color(0xFFEF4444), Color(0xFFB91C1C))))
                    .clickable(onClick = onRedClick)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(start = if (amberState.visible) 24.dp else 12.dp, end = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    val titleLen = notice.title.length.coerceAtLeast(1)
                    val detailLen = notice.region.length.coerceAtLeast(1)
                    val baseHeadingSp = if (isLandscape) 14f else 18.5f
                    val headingSp = if (titleLen > 24) (baseHeadingSp * 24f / titleLen).coerceAtLeast(11.5f) else baseHeadingSp
                    val detailSp = (headingSp * (26f / 40f)).coerceAtLeast(9f).let { base ->
                        if (detailLen > 34) (base * 34f / detailLen).coerceAtLeast(9f) else base
                    }
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.Center) {
                        Text(
                            text = notice.title,
                            color = Color.White,
                            fontFamily = androidx.compose.ui.text.font.FontFamily.SansSerif,
                            fontWeight = FontWeight.ExtraBold,
                            fontSize = headingSp.sp,
                            letterSpacing = (-0.25).sp,
                            lineHeight = (headingSp + 2f).sp,
                            textAlign = TextAlign.Start,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = notice.region,
                            color = Color.White,
                            fontFamily = androidx.compose.ui.text.font.FontFamily.SansSerif,
                            fontWeight = FontWeight.Medium,
                            fontSize = detailSp.sp,
                            letterSpacing = 0.sp,
                            lineHeight = (detailSp + 2f).sp,
                            textAlign = TextAlign.Start,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Icon(Icons.Default.ChevronRight, contentDescription = "Open Alert", tint = Color.White)
                }
            }
        }
    }
}

/**
 * Lightly drawn horizontal demarcation line sitting immediately above the Quick Cards row.
 */
@Composable
fun QuickCardsDemarcationLine(focusDimmed: Boolean = false) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 3.dp)
            .height(1.dp)
            .alpha(if (focusDimmed) 0.28f else 1f)
            .background(
                Brush.horizontalGradient(
                    listOf(
                        Color(0x0A93C5FD),
                        Color(0x47BAE0FF),
                        Color(0x47BAE0FF),
                        Color(0x0A93C5FD)
                    )
                )
            )
    )
}

/**
 * QUICK-001: Anchored directly above the Alert Banner (with demarcation line above). Strictly blocked when focusDimmed is active.
 */
@Composable
fun TopicShortcutCarousel(
    shortcuts: List<ShortcutItem>,
    focusDimmed: Boolean = false,
    isLandscape: Boolean = false,
    onTap: (String) -> Unit
) {
    if (isLandscape) {
        val visibleShortcuts = shortcuts.take(3)
        val overflowShortcuts = shortcuts.drop(3)
        var overflowOpen by remember { mutableStateOf(false) }

        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 2.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally),
            verticalAlignment = Alignment.CenterVertically
        ) {
            visibleShortcuts.forEach { sc ->
                val icoRes = when (sc.key) {
                    "echo_alert" -> R.drawable.ico_echo_alert
                    "weather" -> R.drawable.ico_weather
                    "traffic" -> R.drawable.ico_traffic
                    "services", "utilities" -> R.drawable.ico_utilities
                    else -> R.drawable.ico_community
                }
                val shortLabel = when (sc.key) {
                    "echo_alert" -> "Echo Alert"
                    "weather" -> "Weather"
                    "traffic" -> "Traffic"
                    "services" -> "Utilities"
                    else -> "Community"
                }
                val bgBrush = if (sc.isAlert) {
                    Brush.verticalGradient(listOf(Color(0xFFEF4444), Color(0xFF991B1B)))
                } else {
                    Brush.verticalGradient(listOf(Color(0xFF173352), Color(0xFF0B1C30)))
                }
                val borderColor = if (sc.isAlert) Color(0x70FCA5A5) else Color(0x3D93C5FD)
                Row(
                    modifier = Modifier
                        .weight(1f, fill = false)
                        .widthIn(min = 78.dp, max = 108.dp)
                        .height(32.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(bgBrush)
                        .border(1.dp, borderColor, RoundedCornerShape(10.dp))
                        .clickable(enabled = !focusDimmed) { if (!focusDimmed) onTap(sc.key) }
                        .padding(horizontal = 8.dp)
                        .semantics { contentDescription = sc.label },
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center
                ) {
                    Image(
                        painter = painterResource(id = icoRes),
                        contentDescription = null,
                        contentScale = ContentScale.Fit,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(Modifier.width(4.dp))
                    Text(shortLabel, color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.ExtraBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
            if (overflowShortcuts.isNotEmpty()) {
                Box {
                    Box(
                        modifier = Modifier
                            .size(32.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(Brush.verticalGradient(listOf(Color(0xFF173352), Color(0xFF0B1C30))))
                            .border(1.dp, Color(0x5593C5FD), RoundedCornerShape(10.dp))
                            .clickable(enabled = !focusDimmed) { if (!focusDimmed) overflowOpen = true }
                            .semantics { contentDescription = "More community & service shortcuts" },
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(Icons.Default.MoreVert, contentDescription = "More shortcuts", tint = Color.White, modifier = Modifier.size(17.dp))
                    }
                    DropdownMenu(
                        expanded = overflowOpen,
                        onDismissRequest = { overflowOpen = false },
                        modifier = Modifier.background(Color(0xFF0D2238))
                    ) {
                        overflowShortcuts.forEach { sc ->
                            val icoRes = when (sc.key) {
                                "echo_alert" -> R.drawable.ico_echo_alert
                                "weather" -> R.drawable.ico_weather
                                "traffic" -> R.drawable.ico_traffic
                                "services", "utilities" -> R.drawable.ico_utilities
                                else -> R.drawable.ico_community
                            }
                            val shortLabel = when (sc.key) {
                                "echo_alert" -> "Echo Alert"
                                "weather" -> "Weather"
                                "traffic" -> "Traffic"
                                "services" -> "Utilities (T&TEC / WASA)"
                                else -> "Community News"
                            }
                            DropdownMenuItem(
                                text = { Text(shortLabel, color = Color.White, fontWeight = FontWeight.Bold, fontSize = 12.sp) },
                                leadingIcon = {
                                    Image(
                                        painter = painterResource(id = icoRes),
                                        contentDescription = null,
                                        contentScale = ContentScale.Fit,
                                        modifier = Modifier.size(18.dp)
                                    )
                                },
                                onClick = {
                                    overflowOpen = false
                                    onTap(sc.key)
                                }
                            )
                        }
                    }
                }
            }
        }
        return
    }
    LazyRow(
        modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp),
        contentPadding = PaddingValues(horizontal = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(7.dp)
    ) {
        items(shortcuts, key = { it.key }) { sc ->
            val icoRes = when (sc.key) {
                "echo_alert" -> R.drawable.ico_echo_alert
                "weather" -> R.drawable.ico_weather
                "traffic" -> R.drawable.ico_traffic
                "services", "utilities" -> R.drawable.ico_utilities
                else -> R.drawable.ico_community
            }
            val bgBrush = if (sc.isAlert) {
                Brush.verticalGradient(listOf(Color(0xFFEF4444), Color(0xFF991B1B)))
            } else {
                Brush.verticalGradient(listOf(Color(0xFF173352), Color(0xFF0B1C30)))
            }
            val borderColor = if (sc.isAlert) Color(0x70FCA5A5) else Color(0x3D93C5FD)
            Box(
                modifier = Modifier
                    .size(width = 78.dp, height = 62.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(bgBrush)
                    .border(1.2.dp, borderColor, RoundedCornerShape(12.dp))
                    .clickable(enabled = !focusDimmed) { if (!focusDimmed) onTap(sc.key) }
                    .semantics { contentDescription = sc.label },
                contentAlignment = Alignment.Center
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                    modifier = Modifier.padding(3.dp)
                ) {
                    val tileLabel = when (sc.key) {
                        "weather" -> "Weather"
                        "traffic" -> "Traffic"
                        "services" -> "Utilities"
                        else -> "Community"
                    }
                    Image(
                        painter = painterResource(id = icoRes),
                        contentDescription = null,
                        contentScale = ContentScale.Fit,
                        modifier = Modifier.size(26.dp)
                    )
                    Spacer(Modifier.height(2.dp))
                    Text(tileLabel, color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                }
            }
        }
    }
}

/**
 * Community News Section — Grassroots, local-interest & neighbourhood-worthy items (distinct from Broadcast News).
 */
@Composable
fun CommunityNewsSection(
    items: List<CommunityNewsItem>,
    selectedTopic: String,
    interestedIds: Set<String>,
    focusDimmed: Boolean = false,
    onSelectTopic: (String) -> Unit,
    onOpenPost: (CommunityNewsItem) -> Unit,
    onToggleInterest: (CommunityNewsItem) -> Unit,
    onOpenComposer: () -> Unit
) {
    val topics = remember(items) { listOf("All") + items.map { it.topicTag }.distinct() }
    val visibleItems = remember(items, selectedTopic) {
        if (selectedTopic == "All") items else items.filter { it.topicTag == selectedTopic }
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 10.dp, vertical = 10.dp)
            .alpha(if (focusDimmed) 0.28f else 1f),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 2.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                "Community News",
                color = Color(0xFFF8FAFC),
                fontSize = 16.sp,
                fontWeight = FontWeight.SemiBold,
                letterSpacing = (-0.25).sp,
                modifier = Modifier.weight(1f)
            )
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(999.dp))
                    .background(Color(0xFF141B2D))
                    .border(0.8.dp, Color(0x382DD4BF), RoundedCornerShape(999.dp))
                    .clickable(enabled = !focusDimmed) { if (!focusDimmed) onOpenComposer() }
                    .padding(horizontal = 10.dp, vertical = 5.dp)
                    .semantics { contentDescription = "Share a community note" }
            ) {
                Text("+ Share Note", color = Color(0xFF5EEAD4), fontSize = 11.5.sp, fontWeight = FontWeight.Medium)
            }
        }

        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            items(topics) { topic ->
                val isSel = topic == selectedTopic
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(999.dp))
                        .background(if (isSel) Color(0xFF17353D) else Color(0xFF141B2D))
                        .border(0.8.dp, if (isSel) Color(0x662DD4BF) else Color(0x2294A3B8), RoundedCornerShape(999.dp))
                        .clickable(enabled = !focusDimmed) { if (!focusDimmed) onSelectTopic(topic) }
                        .padding(horizontal = 11.dp, vertical = 4.dp)
                ) {
                    Text(
                        topic,
                        color = if (isSel) Color(0xFF99F6E4) else Color(0xFF94A3B8),
                        fontSize = 11.5.sp,
                        fontWeight = if (isSel) FontWeight.SemiBold else FontWeight.Medium
                    )
                }
            }
        }

        // Tight Editorial List-Row Feed (distinct from Hero split-video & distinct from Top Stories 2-up cards)
        visibleItems.forEach { post ->
            val liked = interestedIds.contains(post.id)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(13.dp))
                    .background(Color(0xFF141B2D))
                    .border(0.7.dp, Color(0x2294A3B8), RoundedCornerShape(13.dp))
                    .clickable(enabled = !focusDimmed) { if (!focusDimmed) onOpenPost(post) }
                    .padding(10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(11.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(72.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(Color(0xFF0B101B))
                ) {
                    LayerCSceneArt(post.sceneKind, Modifier.fillMaxSize())
                    Box(
                        modifier = Modifier
                            .align(Alignment.BottomStart)
                            .padding(4.dp)
                            .clip(RoundedCornerShape(4.dp))
                            .background(Color(0xCC0B101B))
                            .padding(horizontal = 4.dp, vertical = 1.dp)
                    ) {
                        Text("TTSL", color = Color(0xFF99F6E4), fontSize = 8.5.sp, fontWeight = FontWeight.SemiBold)
                    }
                }
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(3.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            "${post.parish} · ${post.topicTag}",
                            color = Color(0xFF5EEAD4),
                            fontSize = 10.5.sp,
                            fontWeight = FontWeight.Medium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        if (post.eventWhen.isNotEmpty()) {
                            Text(
                                post.eventWhen,
                                color = Color(0xFF64748B),
                                fontSize = 10.sp,
                                maxLines = 1
                            )
                        }
                    }
                    Text(
                        post.title,
                        color = Color(0xFFF8FAFC),
                        fontSize = 13.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        lineHeight = 17.5.sp,
                        letterSpacing = (-0.15).sp,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(top = 1.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            post.contributorName,
                            color = Color(0xFF94A3B8),
                            fontSize = 11.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(999.dp))
                                .background(if (liked) Color(0xFF17353D) else Color(0xFF1B253A))
                                .clickable(enabled = !focusDimmed) { if (!focusDimmed) onToggleInterest(post) }
                                .padding(horizontal = 8.dp, vertical = 2.dp)
                        ) {
                            Text(
                                "${if (liked) "★" else "☆"} ${post.interestedCount}",
                                color = if (liked) Color(0xFF5EEAD4) else Color(0xFFCBD5E1),
                                fontSize = 10.5.sp,
                                fontWeight = FontWeight.Medium
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun AlertCategoryBannerIcon(categoryIcon: String = "flood", modifier: Modifier = Modifier.size(44.dp)) {
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val strokeThin = Stroke(width = w * 0.055f, cap = StrokeCap.Round, join = StrokeJoin.Round)
        when (categoryIcon) {
            "cyclone" -> {
                drawCircle(Color.White, radius = w * 0.2f, style = strokeThin)
                drawArc(Color.White, startAngle = 200f, sweepAngle = 140f, useCenter = false, topLeft = Offset(w * 0.14f, h * 0.14f), size = Size(w * 0.72f, h * 0.72f), style = strokeThin)
                drawArc(Color.White, startAngle = 20f, sweepAngle = 140f, useCenter = false, topLeft = Offset(w * 0.14f, h * 0.14f), size = Size(w * 0.72f, h * 0.72f), style = strokeThin)
            }
            "utility" -> {
                val bolt = Path().apply {
                    moveTo(w * 0.56f, h * 0.12f)
                    lineTo(w * 0.28f, h * 0.54f)
                    lineTo(w * 0.50f, h * 0.54f)
                    lineTo(w * 0.43f, h * 0.88f)
                    lineTo(w * 0.74f, h * 0.44f)
                    lineTo(w * 0.52f, h * 0.44f)
                    close()
                }
                drawPath(bolt, color = Color(0x28FFFFFF))
                drawPath(bolt, color = Color.White, style = strokeThin)
            }
            else -> {
                // Default 'flood': White hazard triangle + signal arcs + two wave lines
                val tri = Path().apply {
                    moveTo(w * 0.46f, h * 0.18f)
                    lineTo(w * 0.74f, h * 0.64f)
                    lineTo(w * 0.18f, h * 0.64f)
                    close()
                }
                drawPath(tri, color = Color(0x28FFFFFF))
                drawPath(tri, color = Color.White, style = strokeThin)
                drawRoundRect(Color.White, topLeft = Offset(w * 0.435f, h * 0.32f), size = Size(w * 0.052f, h * 0.17f), cornerRadius = CornerRadius(w * 0.026f))
                drawCircle(Color.White, radius = w * 0.032f, center = Offset(w * 0.461f, h * 0.555f))
                // Broadcast signal arcs upper right
                drawArc(Color.White, startAngle = -68f, sweepAngle = 62f, useCenter = false, topLeft = Offset(w * 0.48f, h * 0.14f), size = Size(w * 0.30f, h * 0.30f), style = Stroke(w * 0.044f, cap = StrokeCap.Round))
                drawArc(Color.White, startAngle = -72f, sweepAngle = 68f, useCenter = false, topLeft = Offset(w * 0.50f, h * 0.06f), size = Size(w * 0.42f, h * 0.42f), style = Stroke(w * 0.044f, cap = StrokeCap.Round))
                // Two wave lines below triangle
                val w1 = Path().apply {
                    moveTo(w * 0.14f, h * 0.76f)
                    quadraticBezierTo(w * 0.25f, h * 0.70f, w * 0.36f, h * 0.76f)
                    quadraticBezierTo(w * 0.47f, h * 0.82f, w * 0.58f, h * 0.76f)
                    quadraticBezierTo(w * 0.69f, h * 0.70f, w * 0.80f, h * 0.76f)
                }
                val w2 = Path().apply {
                    moveTo(w * 0.19f, h * 0.87f)
                    quadraticBezierTo(w * 0.28f, h * 0.81f, w * 0.38f, h * 0.87f)
                    quadraticBezierTo(w * 0.48f, h * 0.93f, w * 0.58f, h * 0.87f)
                    quadraticBezierTo(w * 0.68f, h * 0.81f, w * 0.77f, h * 0.87f)
                }
                drawPath(w1, color = Color.White, style = Stroke(w * 0.048f, cap = StrokeCap.Round))
                drawPath(w2, color = Color.White, style = Stroke(w * 0.045f, cap = StrokeCap.Round))
            }
        }
    }
}

@Composable
fun SosBroadcastIcon(modifier: Modifier = Modifier.size(22.dp)) {
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val s = Stroke(width = w * 0.085f, cap = StrokeCap.Round)
        drawCircle(Color.White, radius = w * 0.11f)
        drawArc(Color.White, startAngle = 135f, sweepAngle = 90f, useCenter = false, topLeft = Offset(w * 0.24f, h * 0.24f), size = Size(w * 0.52f, h * 0.52f), style = s)
        drawArc(Color.White, startAngle = -45f, sweepAngle = 90f, useCenter = false, topLeft = Offset(w * 0.24f, h * 0.24f), size = Size(w * 0.52f, h * 0.52f), style = s)
        drawArc(Color.White, startAngle = 130f, sweepAngle = 100f, useCenter = false, topLeft = Offset(w * 0.08f, h * 0.08f), size = Size(w * 0.84f, h * 0.84f), style = s)
        drawArc(Color.White, startAngle = -50f, sweepAngle = 100f, useCenter = false, topLeft = Offset(w * 0.08f, h * 0.08f), size = Size(w * 0.84f, h * 0.84f), style = s)
    }
}

@Composable
fun InclusafeAlertDropdownPanel(
    notice: EmergencyNotice,
    panelSpec: AlertPanelSpec,
    serverUrl: String,
    tslUnavailable: Boolean,
    previewActionId: String?,
    panelActionId: String?,
    alertPanelPaused: Boolean = false,
    safeNotifiedMsg: String?,
    alertNewsIdx: Int = 0,
    playingStoryId: String? = null,
    pausedStoryId: String? = null,
    showCloseButton: Boolean = true,
    onSelectAlertNewsDot: (Int) -> Unit = {},
    onToggleStoryPlayPause: (NewsStory) -> Unit = {},
    onOpenStory: (NewsStory) -> Unit = {},
    onPreviewAction: (String?) -> Unit,
    onPlayActionInPanel: (AlertActionItem) -> Unit,
    onClearPanelAction: () -> Unit = {},
    onToggleAlertPanelPause: () -> Unit = {},
    onRequestAckMinimize: (() -> Unit)? = null,
    onOpenSos: () -> Unit,
    onCloseDrawer: () -> Unit
) {
    val activeAction = panelSpec.actions.find { it.id == panelActionId }
    val activePanelVideoUrl = activeAction?.videoUrl ?: panelSpec.defaultVideoUrl
    val activeCaption = if (activeAction != null) "${activeAction.label} (TTSL Alert Guide)" else "${notice.title} — TTSL Guide"
    val linkedList = panelSpec.linkedStories
    val newsStory = if (linkedList.isNotEmpty()) linkedList[alertNewsIdx % linkedList.size] else null

    Column(Modifier.fillMaxWidth()) {
        // Unified Alert Activity Frame with thinner, steady boundary (no overwhelming outer glow)
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 4.dp)
                .shadow(elevation = 6.dp, shape = RoundedCornerShape(18.dp))
                .clip(RoundedCornerShape(18.dp))
                .background(Brush.verticalGradient(listOf(Color(0xFF0C1421), Color(0xFF070B13))))
                .border(1.5.dp, Color(0xE0DC2626), RoundedCornerShape(18.dp))
        ) {
            // 1. Top Emergency Category Banner (CMS-driven title, region & category icon)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(Brush.verticalGradient(listOf(Color(0xFFDC141C), Color(0xFFAB0F16), Color(0xFF8B0A10))))
                    .clickable { onCloseDrawer() }
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                AlertCategoryBannerIcon(notice.categoryIcon, Modifier.size(44.dp))
                Spacer(Modifier.width(10.dp))
                Box(Modifier.width(1.5.dp).height(36.dp).background(Color(0x8CFFFFFF)))
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(
                        notice.title,
                        color = Color.White,
                        fontWeight = FontWeight.ExtraBold,
                        fontSize = 18.5.sp,
                        lineHeight = 20.5.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        notice.region,
                        color = Color(0xFFF8FAFC),
                        fontWeight = FontWeight.Medium,
                        fontSize = 13.5.sp,
                        lineHeight = 16.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Icon(Icons.Default.ChevronRight, contentDescription = "Toggle Alert Screen", tint = Color.White, modifier = Modifier.size(26.dp))
            }
            Box(Modifier.fillMaxWidth().height(1.dp).background(Color(0x29FFFFFF)))

            Column(
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                // 2. Immediately Below Banner: Linked Breaking/Emergency News Item (when available), OR TTSL Action Guide Player
                if (activeAction != null || newsStory == null) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .aspectRatio(16f / 9f)
                            .clip(RoundedCornerShape(14.dp))
                            .background(Color(0xFF041E4E))
                            .border(1.5.dp, Color(0xB8FFFFFF), RoundedCornerShape(14.dp))
                    ) {
                        if (tslUnavailable) {
                            Text(
                                "Sign Video Unavailable — Captions Active:\n${notice.actionText}",
                                color = Color.White,
                                fontWeight = FontWeight.Black,
                                fontSize = 13.sp,
                                modifier = Modifier.align(Alignment.Center).padding(12.dp)
                            )
                        } else {
                            InlineVideoSurface(
                                streamUrl = activePanelVideoUrl,
                                serverUrl = serverUrl,
                                isLooping = true,
                                muteAudio = false,
                                isPaused = alertPanelPaused,
                                fallbackSceneKind = null,
                                modifier = Modifier.fillMaxSize()
                            )
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .pointerInput(activePanelVideoUrl) {
                                        detectTapGestures(
                                            onTap = { onToggleAlertPanelPause() },
                                            onDoubleTap = { onToggleAlertPanelPause() }
                                        )
                                    },
                                contentAlignment = Alignment.Center
                            ) {
                                if (alertPanelPaused) {
                                    Box(
                                        modifier = Modifier
                                            .size(width = 56.dp, height = 40.dp)
                                            .clip(RoundedCornerShape(12.dp))
                                            .background(Color(0xEBDF141B))
                                            .border(1.5.dp, Color.White, RoundedCornerShape(12.dp)),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(Icons.Default.PlayArrow, contentDescription = "Resume Alert Video", tint = Color.White, modifier = Modifier.size(28.dp))
                                    }
                                }
                            }
                        }
                        if (activeAction != null && newsStory != null) {
                            Box(
                                modifier = Modifier
                                    .align(Alignment.TopStart)
                                    .padding(8.dp)
                                    .clip(RoundedCornerShape(999.dp))
                                    .background(Color(0xE0061428))
                                    .border(1.dp, Color(0xA693C5FD), RoundedCornerShape(999.dp))
                                    .clickable { onClearPanelAction() }
                                    .padding(horizontal = 10.dp, vertical = 4.dp)
                            ) {
                                Text("← News Item", color = Color(0xFFE0F2FE), fontWeight = FontWeight.ExtraBold, fontSize = 12.sp)
                            }
                        }
                        Box(
                            modifier = Modifier
                                .align(Alignment.TopEnd)
                                .padding(9.dp)
                                .clip(RoundedCornerShape(9.dp))
                                .background(Brush.verticalGradient(listOf(Color(0xFFBFDBFE), Color(0xFF60A5FA))))
                                .padding(horizontal = 10.dp, vertical = 3.dp)
                        ) {
                            Text("TTSL", color = Color(0xFF05162D), fontWeight = FontWeight.Black, fontSize = 12.sp)
                        }
                        Text(
                            activeCaption,
                            color = Color.White,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Black,
                            modifier = Modifier
                                .align(Alignment.BottomStart)
                                .padding(8.dp)
                                .background(Color(0xD9040F20), RoundedCornerShape(6.dp))
                                .padding(horizontal = 7.dp, vertical = 3.dp)
                        )
                    }
                } else {
                    // Actual Linked News Item Card (matches reference UI 100%)
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .aspectRatio(16f / 9f)
                            .clip(RoundedCornerShape(14.dp))
                            .background(Color(0xFF060F1D))
                            .border(1.5.dp, Color(0xB8FFFFFF), RoundedCornerShape(14.dp))
                    ) {
                        ProtectedStreamVideoPlayer(
                            story = newsStory,
                            serverUrl = serverUrl,
                            isPlaying = playingStoryId == newsStory.id,
                            isPaused = pausedStoryId == newsStory.id,
                            onTogglePlay = { onToggleStoryPlayPause(newsStory) },
                            modifier = Modifier.fillMaxSize()
                        )
                        if (newsStory.showLiveBadge) {
                            Box(
                                modifier = Modifier
                                    .align(Alignment.TopStart)
                                    .padding(9.dp)
                                    .clip(RoundedCornerShape(6.dp))
                                    .background(EchoStyle.liveBrush())
                                    .padding(horizontal = 9.dp, vertical = 3.dp)
                            ) {
                                Text("• LIVE", color = EchoStyle.liveText, fontWeight = FontWeight.ExtraBold, fontSize = 12.sp)
                            }
                        }
                        // Top-right TTSL PiP box
                        Box(
                            modifier = Modifier
                                .align(Alignment.TopEnd)
                                .padding(9.dp)
                                .size(width = 102.dp, height = 62.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(Color(0xFF0B2239))
                                .border(1.8.dp, Color(0xE6FFFFFF), RoundedCornerShape(10.dp))
                        ) {
                            if (tslUnavailable || !newsStory.tslApproved) {
                                Text(
                                    "TTSL Unavail\nCaptions On",
                                    color = Color.White,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.align(Alignment.Center).padding(4.dp)
                                )
                            } else {
                                Image(
                                    painter = painterResource(id = R.drawable.img_pip_tsl_indo_trini),
                                    contentDescription = "TTSL Sign Language Interpreter",
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.fillMaxSize()
                                )
                            }
                            Box(
                                modifier = Modifier
                                    .align(Alignment.TopEnd)
                                    .padding(4.dp)
                                    .clip(RoundedCornerShape(4.dp))
                                    .background(Color(0xFF38BDF8))
                                    .padding(horizontal = 5.dp, vertical = 1.dp)
                            ) {
                                Text("TTSL", color = Color(0xFF041428), fontSize = 12.sp, fontWeight = FontWeight.Black)
                            }
                        }
                        // Bottom Scrim + Headline + Summary + Dots
                        Column(
                            modifier = Modifier
                                .align(Alignment.BottomStart)
                                .fillMaxWidth()
                                .background(Brush.verticalGradient(listOf(Color.Transparent, Color(0xCC050D18), Color(0xF7050D18))))
                                .clickable { onOpenStory(newsStory) }
                                .padding(horizontal = 10.dp, vertical = 6.dp)
                        ) {
                            Text(
                                newsStory.headline,
                                color = Color.White,
                                fontWeight = FontWeight.ExtraBold,
                                fontSize = 16.5.sp,
                                lineHeight = 18.5.sp,
                                maxLines = 2
                            )
                            Text(
                                newsStory.summary,
                                color = Color(0xFFE2E8F0),
                                fontSize = 12.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            if (linkedList.size > 1) {
                                Spacer(Modifier.height(4.dp))
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.Center,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    linkedList.indices.forEach { idx ->
                                        val isCur = idx == (alertNewsIdx % linkedList.size)
                                        Box(
                                            modifier = Modifier
                                                .padding(horizontal = 4.dp)
                                                .size(if (isCur) 8.dp else 6.dp)
                                                .clip(CircleShape)
                                                .background(if (isCur) Color(0xFFEF4444) else Color(0x88FFFFFF))
                                                .clickable { onSelectAlertNewsDot(idx) }
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                if (safeNotifiedMsg != null) {
                    Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp)).background(InclusaveTokens.GreenOk).padding(8.dp)) {
                        Text(safeNotifiedMsg, color = Color.White, fontWeight = FontWeight.Black, fontSize = 12.sp)
                    }
                }

                // 3. Commanding 2x2 Video Action Tiles (CMS-driven)
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    panelSpec.actions.chunked(2).forEach { rowItems ->
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            rowItems.forEach { act ->
                                val isPreview = previewActionId == act.id
                                val isPanelPlaying = panelActionId == act.id
                                val icoRes = when (act.id) {
                                    "safety_actions" -> R.drawable.vec_safety_actions
                                    "i_am_safe" -> R.drawable.vec_i_am_safe
                                    "emergency_kit" -> R.drawable.vec_emergency_kit
                                    else -> R.drawable.vec_preparedness_guides
                                }
                                val tileBrush = when {
                                    isPreview -> Brush.verticalGradient(listOf(Color(0xFF041226), Color(0xFF020914)))
                                    act.isSafeGreen -> Brush.verticalGradient(listOf(Color(0xFFECFFF3), Color(0xFFB7F6CC), Color(0xFF7DE3A1)))
                                    else -> Brush.verticalGradient(listOf(Color(0xFFFFFFFF), Color(0xFFF3F8FF), Color(0xFFDCE9FA)))
                                }
                                val borderCol = when {
                                    isPreview -> InclusaveTokens.WarnYellow
                                    isPanelPlaying -> Color(0xFF38BDF8)
                                    act.isSafeGreen -> Color(0xFFC8FAD7)
                                    else -> Color(0xF2FFFFFF)
                                }
                                val borderWidth = if (isPreview || isPanelPlaying) 2.8.dp else 1.5.dp

                                val latestPreviewId by rememberUpdatedState(previewActionId)
                                val latestAct by rememberUpdatedState(act)

                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(126.dp)
                                        .shadow(elevation = 10.dp, shape = RoundedCornerShape(18.dp))
                                        .clip(RoundedCornerShape(18.dp))
                                        .background(tileBrush)
                                        .border(borderWidth, borderCol, RoundedCornerShape(18.dp))
                                        .semantics { contentDescription = "${act.label}. Single tap or long press to toggle TTSL video preview; double tap to play in alert panel" },
                                    contentAlignment = Alignment.Center
                                ) {
                                    if (isPreview) {
                                        InlineVideoSurface(
                                            streamUrl = act.videoUrl,
                                            serverUrl = serverUrl,
                                            isLooping = true,
                                            muteAudio = true,
                                            fallbackSceneKind = null,
                                            modifier = Modifier.fillMaxSize()
                                        )
                                        Box(
                                            modifier = Modifier
                                                .align(Alignment.TopEnd)
                                                .padding(6.dp)
                                                .clip(RoundedCornerShape(5.dp))
                                                .background(Color(0xFF60A5FA))
                                                .padding(horizontal = 6.dp, vertical = 1.dp)
                                        ) {
                                            Text("TTSL", color = Color(0xFF05162D), fontWeight = FontWeight.Black, fontSize = 12.sp)
                                        }
                                        Text(
                                            "SIGNING • 2x TAP FULL",
                                            color = InclusaveTokens.WarnYellow,
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.Black,
                                            modifier = Modifier
                                                .align(Alignment.BottomCenter)
                                                .padding(5.dp)
                                                .background(Color(0xD9020814), RoundedCornerShape(5.dp))
                                                .padding(horizontal = 6.dp, vertical = 2.dp)
                                        )
                                    } else {
                                        Box(
                                            Modifier
                                                .align(Alignment.TopCenter)
                                                .fillMaxWidth()
                                                .height(1.5.dp)
                                                .background(Color(0xE6FFFFFF))
                                        )
                                        if (isPanelPlaying) {
                                            Box(
                                                modifier = Modifier
                                                    .align(Alignment.TopEnd)
                                                    .padding(6.dp)
                                                    .clip(RoundedCornerShape(999.dp))
                                                    .background(Color(0xFF0284C7))
                                                    .padding(horizontal = 6.dp, vertical = 2.dp)
                                            ) {
                                                Text("IN PLAYER", color = Color.White, fontWeight = FontWeight.Black, fontSize = 12.sp)
                                            }
                                        }
                                        Column(
                                            horizontalAlignment = Alignment.CenterHorizontally,
                                            verticalArrangement = Arrangement.Center,
                                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 6.dp)
                                        ) {
                                            Image(
                                                painter = painterResource(id = icoRes),
                                                contentDescription = null,
                                                contentScale = ContentScale.Fit,
                                                modifier = Modifier.size(58.dp)
                                            )
                                            Spacer(Modifier.height(6.dp))
                                            Text(
                                                act.label,
                                                color = Color(0xFF060D18),
                                                fontWeight = FontWeight.Black,
                                                fontSize = 16.sp,
                                                maxLines = 2,
                                                lineHeight = 17.5.sp,
                                                letterSpacing = (-0.3).sp,
                                                textAlign = TextAlign.Center
                                            )
                                            if (act.subtitle.isNotEmpty()) {
                                                Spacer(Modifier.height(1.dp))
                                                Text(
                                                    act.subtitle,
                                                    color = Color(0xFF082914),
                                                    fontSize = 12.sp,
                                                    fontWeight = FontWeight.Bold
                                                )
                                            }
                                        }
                                    }
                                    Box(
                                        modifier = Modifier
                                            .fillMaxSize()
                                            .pointerInput(act.id) {
                                                detectTapGestures(
                                                    onTap = {
                                                        onPreviewAction(if (latestPreviewId == latestAct.id) null else latestAct.id)
                                                    },
                                                    onLongPress = {
                                                        onPreviewAction(if (latestPreviewId == latestAct.id) null else latestAct.id)
                                                    },
                                                    onDoubleTap = {
                                                        onPlayActionInPanel(latestAct)
                                                    }
                                                )
                                            }
                                    )
                                }
                            }
                        }
                    }
                }

                // 4. Pill-Shaped SOS & Close Action Row
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier
                            .weight(1f)
                            .height(46.dp)
                            .clip(RoundedCornerShape(999.dp))
                            .background(Brush.verticalGradient(listOf(Color(0xFFE11D2E), Color(0xFFB91C1C))))
                            .border(1.dp, Color(0x40FFFFFF), RoundedCornerShape(999.dp))
                            .clickable(onClick = onOpenSos)
                            .padding(horizontal = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center
                    ) {
                        SosBroadcastIcon(Modifier.size(21.dp))
                        Spacer(Modifier.width(7.dp))
                        Text(
                            panelSpec.sosButtonLabel,
                            color = Color.White,
                            fontWeight = FontWeight.ExtraBold,
                            fontSize = 13.5.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    if (showCloseButton) {
                        Box(
                            modifier = Modifier
                                .height(46.dp)
                                .defaultMinSize(minWidth = 104.dp)
                                .clip(RoundedCornerShape(999.dp))
                                .background(Color(0xFF0B121E))
                                .border(1.5.dp, Color(0xADFFFFFF), RoundedCornerShape(999.dp))
                                .clickable(onClick = onCloseDrawer)
                                .padding(horizontal = 16.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text("${panelSpec.closeButtonLabel} ▲", color = Color.White, fontWeight = FontWeight.ExtraBold, fontSize = 13.5.sp)
                        }
                    }
                }
            }
        }
        if (onRequestAckMinimize != null) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 10.dp, vertical = 2.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(Brush.verticalGradient(listOf(Color(0xD1142030), Color(0xE60A111C))))
                    .border(1.dp, Color(0x24FFFFFF), RoundedCornerShape(10.dp))
                    .clickable(onClick = onRequestAckMinimize)
                    .padding(vertical = 8.dp),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(Icons.Default.VerifiedUser, contentDescription = null, tint = Color(0xFFB8C7D9), modifier = Modifier.size(14.dp))
                Spacer(Modifier.width(6.dp))
                Text("Acknowledge & Minimize Banner (This Device Only)", color = Color(0xFFCBD5E1), fontWeight = FontWeight.Bold, fontSize = 12.sp)
            }
        }
    }
}

/**
 * Collapsible Section Header Bar for the Landscape Right Panel.
 * Collapsed sections sit at the top of the panel in a sombre muted tone; the expanded section is highlighted.
 */
@Composable
fun LandscapeCollapsibleSectionBar(
    title: String,
    metaText: String,
    isExpanded: Boolean,
    isCommunity: Boolean = false,
    focusDimmed: Boolean = false,
    trailingAction: (@Composable () -> Unit)? = null,
    onClick: () -> Unit
) {
    val bgBrush = when {
        !isExpanded -> Brush.horizontalGradient(listOf(Color(0xD1091422), Color(0xD907101B)))
        isCommunity -> Brush.horizontalGradient(listOf(Color(0xE00D3E40), Color(0xE609202A)))
        else -> Brush.horizontalGradient(listOf(Color(0xE00E3A66), Color(0xE60A1E36)))
    }
    val borderColor = when {
        !isExpanded -> Color(0x3D64748B)
        isCommunity -> Color(0x8C2DD4BF)
        else -> Color(0x8C38BDF8)
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 4.dp, vertical = 2.dp)
            .clip(RoundedCornerShape(9.dp))
            .background(bgBrush)
            .border(1.dp, borderColor, RoundedCornerShape(9.dp))
            .alpha(if (focusDimmed) 0.28f else 1f)
            .clickable(enabled = !focusDimmed) { if (!focusDimmed) onClick() }
            .padding(horizontal = 9.dp, vertical = if (isExpanded) 5.dp else 4.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.weight(1f)) {
            if (isExpanded) {
                Box(
                    modifier = Modifier
                        .size(7.dp)
                        .clip(CircleShape)
                        .background(if (isCommunity) Color(0xFF2DD4BF) else Color(0xFF38BDF8))
                )
            } else {
                Text("▸", color = Color(0xFF64748B), fontSize = 12.sp, fontWeight = FontWeight.Bold)
            }
            Text(
                text = title,
                color = when {
                    !isExpanded -> Color(0xFF7C90A8)
                    isCommunity -> Color(0xFFF0FDFA)
                    else -> Color.White
                },
                fontWeight = if (isExpanded) FontWeight.Black else FontWeight.SemiBold,
                fontSize = if (isExpanded) 14.5.sp else 11.5.sp,
                letterSpacing = if (isExpanded) (-0.25).sp else 0.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (isExpanded) {
                Text("▾", color = Color(0xFFBAE6FD), fontSize = 12.sp, fontWeight = FontWeight.Bold)
            }
        }
        if (isExpanded && trailingAction != null) {
            trailingAction()
        } else if (!isExpanded) {
            Text(metaText, color = Color(0xFF5E738C), fontSize = 12.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
        }
    }
}

@Composable
fun StoryListCard(
    story: NewsStory,
    tslUnavailable: Boolean,
    focusDimmed: Boolean = false,
    isLandscape: Boolean = false,
    isSideBySidePlaying: Boolean = false,
    serverUrl: String = "",
    pipInlayMode: String = "off",
    modifier: Modifier = Modifier.fillMaxWidth().padding(horizontal = 6.dp),
    onToggleSideBySide: (() -> Unit)? = null,
    onPromoteFullSplit: (() -> Unit)? = null,
    onClick: () -> Unit
) {
    if (isSideBySidePlaying) {
        // Inline Side-by-Side Accessible Play Mode inside the maintained story card:
        // Subtitle collapses away; Subject Video expands across card width minus right-side TTSL Interpreter video.
        Column(
            modifier = modifier
                .padding(horizontal = 4.dp, vertical = 3.dp)
                .clip(RoundedCornerShape(11.dp))
                .background(Brush.verticalGradient(listOf(Color(0xFF0E243E), Color(0xFF071424))))
                .border(1.4.dp, InclusaveTokens.AccentCyan, RoundedCornerShape(11.dp))
                .padding(5.dp)
                .animateContentSize(),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    story.headline,
                    color = Color.White,
                    fontWeight = FontWeight.ExtraBold,
                    fontSize = 12.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                Spacer(Modifier.width(6.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
                    if (isLandscape && onPromoteFullSplit != null) {
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(6.dp))
                                .background(Color(0xFF0284C7))
                                .border(1.dp, Color(0x8CBAE6FD), RoundedCornerShape(6.dp))
                                .clickable { onPromoteFullSplit() }
                                .padding(horizontal = 6.dp, vertical = 2.dp)
                        ) {
                            Text("⤢ Full Split", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.ExtraBold)
                        }
                    }
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .background(Color(0xFF10263A))
                            .border(1.dp, Color(0x7338BDF8), RoundedCornerShape(6.dp))
                            .clickable { onClick() }
                            .padding(horizontal = 6.dp, vertical = 2.dp)
                    ) {
                        Text("Article", color = Color(0xFF7DD3FC), fontSize = 12.sp, fontWeight = FontWeight.ExtraBold)
                    }
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .background(Color(0xCC334155))
                            .clickable { onToggleSideBySide?.invoke() }
                            .padding(horizontal = 7.dp, vertical = 2.dp)
                    ) {
                        Text("✕", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Black)
                    }
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth().height(if (isLandscape) 168.dp else 124.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Box(
                    modifier = Modifier
                        .weight(0.56f)
                        .fillMaxHeight()
                        .clip(RoundedCornerShape(8.dp))
                        .border(1.dp, Color(0x4DFFFFFF), RoundedCornerShape(8.dp))
                ) {
                    ProtectedStreamVideoPlayer(
                        story = story,
                        serverUrl = serverUrl,
                        isPlaying = true,
                        isPaused = false,
                        onTogglePlay = { onToggleSideBySide?.invoke() },
                        modifier = Modifier.fillMaxSize()
                    )
                }
                Box(
                    modifier = Modifier
                        .weight(0.44f)
                        .fillMaxHeight()
                        .clip(RoundedCornerShape(8.dp))
                        .background(Color(0xFF0A1E33))
                        .border(1.5.dp, InclusaveTokens.AccentCyan, RoundedCornerShape(8.dp)),
                    contentAlignment = Alignment.Center
                ) {
                    if (tslUnavailable || !story.tslApproved || story.tslVideoUrl.isNullOrBlank()) {
                        Text("CC\nOnly", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
                    } else {
                        InlineVideoSurface(
                            streamUrl = story.tslVideoUrl,
                            serverUrl = serverUrl,
                            isLooping = true,
                            muteAudio = true,
                            isPaused = false,
                            fallbackSceneKind = null,
                            modifier = Modifier.fillMaxSize()
                        )
                        Text(
                            "TTSL",
                            color = Color.White,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.ExtraBold,
                            modifier = Modifier
                                .align(Alignment.BottomEnd)
                                .padding(3.dp)
                                .background(Color(0xCC0284C7), RoundedCornerShape(3.dp))
                                .padding(horizontal = 4.dp)
                        )
                    }
                }
            }
        }
        return
    }
    if (!isLandscape) {
        // Portrait Flagship 2-Up Top Story Card (Matches v3 Showcase: clean photo + subtle TTSL pill + crisp 2-line title below)
        Column(
            modifier = modifier
                .clip(RoundedCornerShape(13.dp))
                .background(Color(0xFF141B2D))
                .border(0.7.dp, Color(0x2294A3B8), RoundedCornerShape(13.dp))
                .clickable(enabled = !focusDimmed) {
                    if (!focusDimmed) {
                        if (onToggleSideBySide != null) onToggleSideBySide() else onClick()
                    }
                }
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(98.dp)
                    .background(Color(0xFF0B101B))
            ) {
                LayerCSceneArt(story.sceneKind, Modifier.fillMaxSize())
                if (!tslUnavailable && story.tslApproved) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.TopStart)
                            .padding(7.dp)
                            .clip(RoundedCornerShape(6.dp))
                            .background(Color(0xCC0B101B))
                            .padding(horizontal = 6.dp, vertical = 2.dp)
                    ) {
                        Text("TTSL", color = Color(0xFFF8FAFC), fontSize = 9.5.sp, fontWeight = FontWeight.SemiBold, letterSpacing = 0.3.sp)
                    }
                }
                if (story.duration != null) {
                    Text(
                        story.duration,
                        color = Color(0xFFE2E8F0),
                        fontSize = 9.5.sp,
                        fontWeight = FontWeight.Medium,
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .padding(6.dp)
                            .clip(RoundedCornerShape(5.dp))
                            .background(Color(0xBF0B101B))
                            .padding(horizontal = 5.dp, vertical = 1.dp)
                    )
                }
            }
            Column(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Text(
                    story.headline,
                    color = Color(0xFFF8FAFC),
                    fontWeight = FontWeight.Medium,
                    fontSize = 12.5.sp,
                    lineHeight = 16.sp,
                    letterSpacing = (-0.15).sp,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
        return
    }
    Row(
        modifier = modifier
            .padding(horizontal = 4.dp, vertical = 3.dp)
            .then(if (isLandscape) Modifier.height(92.dp) else Modifier)
            .clip(RoundedCornerShape(11.dp))
            .background(Brush.horizontalGradient(listOf(Color(0xFF11243B), Color(0xFF0A1728))))
            .border(1.dp, Color(0x3893C5FD), RoundedCornerShape(11.dp))
            .clickable(enabled = !focusDimmed) {
                if (!focusDimmed) {
                    if (onToggleSideBySide != null) onToggleSideBySide() else onClick()
                }
            }
            .padding(if (isLandscape) 4.dp else 6.dp)
            .animateContentSize(),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            Modifier
                .then(
                    if (isLandscape) Modifier.width(154.dp).fillMaxHeight()
                    else Modifier.size(width = 100.dp, height = 56.dp)
                )
                .clip(RoundedCornerShape(7.dp))
                .border(1.dp, Color(0x3DFFFFFF), RoundedCornerShape(7.dp))
        ) {
            LayerCSceneArt(story.sceneKind, Modifier.fillMaxSize())
            if (story.duration != null) {
                Image(
                    painter = painterResource(id = R.drawable.ic_video_play),
                    contentDescription = null,
                    contentScale = ContentScale.Fit,
                    modifier = Modifier
                        .align(if (isLandscape) Alignment.TopStart else Alignment.BottomStart)
                        .padding(3.dp)
                        .size(if (isLandscape) 16.dp else 18.dp)
                )
                Text(
                    story.duration,
                    color = Color.White,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.ExtraBold,
                    modifier = Modifier
                        .align(if (isLandscape) Alignment.TopEnd else Alignment.BottomEnd)
                        .padding(3.dp)
                        .background(Color(0xDE000000), RoundedCornerShape(3.dp))
                        .padding(horizontal = 4.dp, vertical = 1.dp)
                )
            }
            if (isLandscape) {
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .fillMaxWidth()
                        .background(Brush.verticalGradient(listOf(Color.Transparent, Color(0xDC050D18), Color(0xF5050D18))))
                        .padding(horizontal = 5.dp, vertical = 4.dp)
                ) {
                    Text(
                        story.headline,
                        color = Color.White,
                        fontWeight = FontWeight.ExtraBold,
                        fontSize = 12.sp,
                        lineHeight = 13.sp,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
        Spacer(Modifier.width(8.dp))
        Column(
            modifier = if (isLandscape) Modifier.weight(1f).fillMaxHeight() else Modifier.weight(1f),
            verticalArrangement = Arrangement.Center
        ) {
            if (!isLandscape) {
                Text(story.headline, color = Color.White, fontWeight = FontWeight.ExtraBold, fontSize = 13.sp, lineHeight = 15.sp, maxLines = 2)
                Text(story.summary, color = InclusaveTokens.TextMuted, fontSize = 12.sp, lineHeight = 12.5.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
            } else {
                Text(
                    story.summary,
                    color = Color(0xFFCBD5E1),
                    fontSize = 12.sp,
                    lineHeight = 13.5.sp,
                    softWrap = true,
                    maxLines = 4,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
        Spacer(Modifier.width(6.dp))
        Box(
            modifier = Modifier
                .size(width = 86.dp, height = 56.dp)
                .clip(RoundedCornerShape(7.dp))
                .background(Color(0xFF0A1E33))
                .border(1.5.dp, Color(0xFF93C5FD), RoundedCornerShape(7.dp)),
            contentAlignment = Alignment.Center
        ) {
            if (tslUnavailable || !story.tslApproved) {
                Text("CC\nOnly", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold, lineHeight = 12.sp)
            } else {
                Image(
                    painter = painterResource(id = R.drawable.img_pip_tsl_indo_trini),
                    contentDescription = "TTSL PiP Interpreter",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize().alpha(if (pipInlayMode == "blur") 0.36f else 1f)
                )
                Text(
                    "TTSL",
                    color = Color.White,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(2.dp)
                        .background(Color(0xCC0284C7), RoundedCornerShape(3.dp))
                        .padding(horizontal = 3.dp)
                )
            }
        }
    }
}

@Composable
fun EdgeCollapsibleBottomBar(
    selectedTab: String,
    hasActiveAlert: Boolean,
    hasLiveWatch: Boolean = false,
    focusDimmed: Boolean,
    drawerOpen: Boolean,
    bottomNavRevealed: Boolean,
    isLandscape: Boolean = false,
    fullLandscapeNav: Boolean = true,
    showLabels: Boolean = EchoStyle.navLabels,
    alertsTrayOpen: Boolean = false,
    savedCount: Int = 0,
    onSetNavRevealed: (Boolean) -> Unit,
    onSelectTab: (String) -> Unit,
    onDoubleTapAlerts: () -> Unit = { onSelectTab("Alerts") },
    onOpenSos: () -> Unit = {},
    onOpenSaved: () -> Unit = {},
    onOpenSettings: () -> Unit = {},
    onOpenHamburger: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .pointerInput(drawerOpen) {
                detectVerticalDragGestures { _, dragAmount ->
                    if (drawerOpen && dragAmount < -8f) {
                        onSetNavRevealed(true)
                    } else if (drawerOpen && dragAmount > 10f) {
                        onSetNavRevealed(false)
                    }
                }
            }
    ) {
        if (drawerOpen && !bottomNavRevealed) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(24.dp)
                    .background(Color(0xFF06111E))
                    .clickable { onSetNavRevealed(true) },
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .width(44.dp)
                        .height(4.dp)
                        .clip(RoundedCornerShape(99.dp))
                        .background(Color(0xFF60A5FA))
                )
                Spacer(Modifier.width(8.dp))
                Text("Swipe up for Menu", color = InclusaveTokens.TextMuted, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
            }
        }
        AnimatedVisibility(visible = !drawerOpen || bottomNavRevealed) {
            PrimaryBottomBarWithHamburger(
                selectedTab = selectedTab,
                hasActiveAlert = hasActiveAlert,
                hasLiveWatch = hasLiveWatch,
                focusDimmed = focusDimmed && !(drawerOpen && bottomNavRevealed),
                isLandscape = isLandscape,
                fullLandscapeNav = fullLandscapeNav,
                showLabels = showLabels,
                alertsTrayOpen = alertsTrayOpen,
                savedCount = savedCount,
                onSelectTab = onSelectTab,
                onDoubleTapAlerts = onDoubleTapAlerts,
                onOpenSos = onOpenSos,
                onOpenSaved = onOpenSaved,
                onOpenSettings = onOpenSettings,
                onOpenHamburger = onOpenHamburger
            )
        }
    }
}

@Composable
fun CircularSeekIcon(forward: Boolean, tint: Color = Color(0xFFE2E8F0), modifier: Modifier = Modifier.size(24.dp)) {
    Box(modifier = modifier, contentAlignment = Alignment.Center) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height
            val sw = w * 0.072f
            val st = Stroke(width = sw, cap = StrokeCap.Round, join = StrokeJoin.Round)
            val pad = w * 0.10f
            val topY = pad + sw * 0.25f
            if (!forward) {
                // Counter-clockwise open circle ending at 12 o'clock with crisp left-pointing arrowhead
                drawArc(
                    color = tint,
                    startAngle = -82f,
                    sweepAngle = 292f,
                    useCenter = false,
                    topLeft = Offset(pad, pad),
                    size = Size(w - pad * 2f, h - pad * 2f),
                    style = st
                )
                val arrow = Path().apply {
                    moveTo(w * 0.56f, topY - h * 0.08f)
                    lineTo(w * 0.42f, topY + h * 0.03f)
                    lineTo(w * 0.56f, topY + h * 0.14f)
                }
                drawPath(arrow, color = tint, style = st)
            } else {
                // Clockwise open circle ending at 12 o'clock with crisp right-pointing arrowhead
                drawArc(
                    color = tint,
                    startAngle = -98f,
                    sweepAngle = -292f,
                    useCenter = false,
                    topLeft = Offset(pad, pad),
                    size = Size(w - pad * 2f, h - pad * 2f),
                    style = st
                )
                val arrow = Path().apply {
                    moveTo(w * 0.44f, topY - h * 0.08f)
                    lineTo(w * 0.58f, topY + h * 0.03f)
                    lineTo(w * 0.44f, topY + h * 0.14f)
                }
                drawPath(arrow, color = tint, style = st)
            }
        }
        Text(
            if (forward) "+5" else "-5",
            color = tint,
            fontSize = 6.8.sp,
            fontWeight = FontWeight.Bold,
            lineHeight = 7.sp,
            letterSpacing = (-0.3).sp,
            modifier = Modifier.padding(top = 2.dp)
        )
    }
}

@Composable
fun FullscreenCornerIcon(tint: Color = Color(0xFFCBD5E1), modifier: Modifier = Modifier.size(18.dp)) {
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val sw = w * 0.105f
        val st = Stroke(width = sw, cap = StrokeCap.Round, join = StrokeJoin.Round)
        val p = w * 0.14f
        val c = w * 0.34f
        // Top-left
        drawPath(Path().apply { moveTo(p, c); lineTo(p, p); lineTo(c, p) }, tint, style = st)
        // Top-right
        drawPath(Path().apply { moveTo(w - c, p); lineTo(w - p, p); lineTo(w - p, c) }, tint, style = st)
        // Bottom-left
        drawPath(Path().apply { moveTo(p, h - c); lineTo(p, h - p); lineTo(c, h - p) }, tint, style = st)
        // Bottom-right
        drawPath(Path().apply { moveTo(w - c, h - p); lineTo(w - p, h - p); lineTo(w - p, h - c) }, tint, style = st)
    }
}

@Composable
fun AmbientWaveformIcon(tint: Color = Color(0xFF5EEAD4), modifier: Modifier = Modifier.size(20.dp)) {
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val heights = listOf(0.28f, 0.56f, 0.88f, 0.48f, 0.72f, 0.32f)
        val barW = w * 0.095f
        val gap = (w - barW * heights.size) / (heights.size + 1)
        heights.forEachIndexed { idx, frac ->
            val bh = h * frac
            val x = gap + idx * (barW + gap)
            val y = (h - bh) / 2f
            drawLine(
                color = tint,
                start = Offset(x + barW / 2f, y),
                end = Offset(x + barW / 2f, y + bh),
                strokeWidth = barW,
                cap = StrokeCap.Round
            )
        }
    }
}

@Composable
fun BottomNavGlyph(kind: String, isSelected: Boolean, modifier: Modifier = Modifier.size(22.dp), tint: Color? = null) {
    val activeCol = tint ?: if (isSelected) Color(0xFF38BDF8) else Color(0xFF94A3B8)
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val sw = w * 0.085f
        val st = Stroke(width = sw, cap = StrokeCap.Round, join = StrokeJoin.Round)
        when (kind) {
            "Home" -> {
                val house = Path().apply {
                    moveTo(w * 0.16f, h * 0.46f)
                    lineTo(w * 0.50f, h * 0.16f)
                    lineTo(w * 0.84f, h * 0.46f)
                    lineTo(w * 0.84f, h * 0.84f)
                    lineTo(w * 0.60f, h * 0.84f)
                    lineTo(w * 0.60f, h * 0.61f)
                    lineTo(w * 0.40f, h * 0.61f)
                    lineTo(w * 0.40f, h * 0.84f)
                    lineTo(w * 0.16f, h * 0.84f)
                    close()
                }
                if (isSelected) drawPath(house, color = activeCol)
                else drawPath(house, color = activeCol, style = st)
            }
            "Alerts" -> {
                val bell = Path().apply {
                    moveTo(w * 0.24f, h * 0.68f)
                    lineTo(w * 0.24f, h * 0.46f)
                    cubicTo(w * 0.24f, h * 0.26f, w * 0.36f, h * 0.16f, w * 0.50f, h * 0.16f)
                    cubicTo(w * 0.64f, h * 0.16f, w * 0.76f, h * 0.26f, w * 0.76f, h * 0.46f)
                    lineTo(w * 0.76f, h * 0.68f)
                    lineTo(w * 0.85f, h * 0.76f)
                    lineTo(w * 0.15f, h * 0.76f)
                    close()
                }
                drawPath(bell, color = activeCol, style = st)
                drawArc(activeCol, startAngle = 15f, sweepAngle = 150f, useCenter = false, topLeft = Offset(w * 0.40f, h * 0.74f), size = Size(w * 0.20f, h * 0.14f), style = st)
            }
            "Learn" -> {
                val cap = Path().apply {
                    moveTo(w * 0.50f, h * 0.18f)
                    lineTo(w * 0.90f, h * 0.40f)
                    lineTo(w * 0.50f, h * 0.60f)
                    lineTo(w * 0.10f, h * 0.40f)
                    close()
                }
                drawPath(cap, color = activeCol, style = st)
                val base = Path().apply {
                    moveTo(w * 0.26f, h * 0.50f)
                    lineTo(w * 0.26f, h * 0.72f)
                    quadraticBezierTo(w * 0.50f, h * 0.86f, w * 0.74f, h * 0.72f)
                    lineTo(w * 0.74f, h * 0.50f)
                }
                drawPath(base, color = activeCol, style = st)
                drawLine(activeCol, Offset(w * 0.86f, h * 0.43f), Offset(w * 0.86f, h * 0.72f), strokeWidth = sw, cap = StrokeCap.Round)
            }
            "Watch" -> {
                drawRoundRect(
                    color = activeCol,
                    topLeft = Offset(w * 0.13f, h * 0.22f),
                    size = Size(w * 0.74f, h * 0.56f),
                    cornerRadius = CornerRadius(w * 0.15f, w * 0.15f),
                    style = st
                )
                val tri = Path().apply {
                    moveTo(w * 0.43f, h * 0.37f)
                    lineTo(w * 0.65f, h * 0.50f)
                    lineTo(w * 0.43f, h * 0.63f)
                    close()
                }
                drawPath(tri, color = activeCol)
            }
            "SOS" -> {
                val tri = Path().apply {
                    moveTo(w * 0.50f, h * 0.15f)
                    lineTo(w * 0.85f, h * 0.80f)
                    lineTo(w * 0.15f, h * 0.80f)
                    close()
                }
                drawPath(tri, color = Color(0xFF7DD3FC), style = st)
                drawLine(Color(0xFF7DD3FC), Offset(w * 0.50f, h * 0.38f), Offset(w * 0.50f, h * 0.58f), strokeWidth = sw * 1.1f, cap = StrokeCap.Round)
                drawCircle(Color(0xFF7DD3FC), radius = w * 0.055f, center = Offset(w * 0.50f, h * 0.69f))
            }
            "Saved" -> {
                val bm = Path().apply {
                    moveTo(w * 0.27f, h * 0.16f)
                    lineTo(w * 0.73f, h * 0.16f)
                    lineTo(w * 0.73f, h * 0.84f)
                    lineTo(w * 0.50f, h * 0.68f)
                    lineTo(w * 0.27f, h * 0.84f)
                    close()
                }
                drawPath(bm, color = activeCol, style = st)
            }
            "Settings" -> {
                drawCircle(activeCol, radius = w * 0.15f, style = st)
                drawCircle(activeCol, radius = w * 0.32f, style = Stroke(width = sw * 0.85f))
                for (i in 0 until 6) {
                    val ang = Math.toRadians(i * 60.0)
                    val sx = (w * 0.5f + Math.cos(ang) * w * 0.32f).toFloat()
                    val sy = (h * 0.5f + Math.sin(ang) * h * 0.32f).toFloat()
                    val ex = (w * 0.5f + Math.cos(ang) * w * 0.43f).toFloat()
                    val ey = (h * 0.5f + Math.sin(ang) * h * 0.43f).toFloat()
                    drawLine(activeCol, Offset(sx, sy), Offset(ex, ey), strokeWidth = sw * 1.05f, cap = StrokeCap.Round)
                }
            }
            else -> {
                drawLine(activeCol, Offset(w * 0.20f, h * 0.30f), Offset(w * 0.80f, h * 0.30f), strokeWidth = sw * 1.05f, cap = StrokeCap.Round)
                drawLine(activeCol, Offset(w * 0.20f, h * 0.50f), Offset(w * 0.80f, h * 0.50f), strokeWidth = sw * 1.05f, cap = StrokeCap.Round)
                drawLine(activeCol, Offset(w * 0.20f, h * 0.70f), Offset(w * 0.80f, h * 0.70f), strokeWidth = sw * 1.05f, cap = StrokeCap.Round)
            }
        }
    }
}

/**
 * BOTTOM-001: Portrait uses 3 Primary Tabs + Hamburger Menu.
 * Landscape supports either Full Navbar List (Home, Alerts, Watch, SOS, Saved, Settings)
 * or Original Mode with Hamburger Menu (configurable in Settings).
 */
@Composable
fun PrimaryBottomBarWithHamburger(
    selectedTab: String,
    hasActiveAlert: Boolean,
    hasLiveWatch: Boolean = false,
    focusDimmed: Boolean = false,
    isLandscape: Boolean = false,
    fullLandscapeNav: Boolean = true,
    showLabels: Boolean = EchoStyle.navLabels,
    alertsTrayOpen: Boolean = false,
    savedCount: Int = 0,
    onSelectTab: (String) -> Unit,
    onDoubleTapAlerts: () -> Unit = { onSelectTab("Alerts") },
    onOpenSos: () -> Unit = {},
    onOpenSaved: () -> Unit = {},
    onOpenSettings: () -> Unit = {},
    onOpenHamburger: () -> Unit
) {
    val showFullList = isLandscape && fullLandscapeNav
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 8.dp, end = 8.dp, top = if (showLabels) (if (isLandscape) 2.dp else 5.dp) else (if (isLandscape) 1.dp else 3.dp), bottom = if (showLabels) (if (isLandscape) 2.dp else 5.dp) else 1.dp)
            .shadow(elevation = 14.dp, shape = RoundedCornerShape(if (isLandscape) 14.dp else 20.dp))
            .clip(RoundedCornerShape(if (isLandscape) 14.dp else 20.dp))
            .background(Color(0xF50E1525))
            .border(1.dp, Color(0x2694A3B8), RoundedCornerShape(if (isLandscape) 14.dp else 20.dp))
            .alpha(if (focusDimmed && !isLandscape) 0.28f else 1f)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 6.dp, vertical = if (showLabels) (if (isLandscape) 3.dp else 5.dp) else 2.dp),
            horizontalArrangement = Arrangement.spacedBy(if (showFullList) 4.dp else 5.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            @Composable
            fun NavIconWithBadge(label: String, isSel: Boolean, badgeCount: Int, liveChip: Boolean) {
                Box(contentAlignment = Alignment.Center) {
                    val iconDp = (if (showLabels) (if (isLandscape) 19f else 22f) else (if (isLandscape) 24f else 30f)) * EchoStyle.iconScale
                    val iconTint: Color = if (label == "Alerts" && hasActiveAlert) Color(0xFFEF4444) else if (isSel) Color(0xFF38BDF8) else Color(0xFF94A3B8)
                    BottomNavGlyph(kind = label, isSelected = isSel, tint = iconTint, modifier = Modifier.size(iconDp.dp))
                    if (badgeCount > 0) {
                        val isEmergencyBadge = (label == "Alerts" && hasActiveAlert)
                        Box(
                            modifier = Modifier
                                .align(Alignment.TopEnd)
                                .offset(x = 7.dp, y = (-4).dp)
                                .clip(RoundedCornerShape(99.dp))
                                .background(
                                    if (isEmergencyBadge) Brush.verticalGradient(listOf(Color(0xFFFF3B3B), Color(0xFFB91C1C)))
                                    else Brush.verticalGradient(listOf(Color(0xFF0EA5E9), Color(0xFF0284C7)))
                                )
                                .border(0.8.dp, Color(0x73FFFFFF), RoundedCornerShape(99.dp))
                                .padding(horizontal = 4.dp, vertical = 0.5.dp)
                        ) {
                            Text("$badgeCount", color = Color.White, fontSize = if (isLandscape) 7.5.sp else 9.sp, fontWeight = FontWeight.Black)
                        }
                    } else if (liveChip) {
                        Box(
                            modifier = Modifier
                                .align(Alignment.TopEnd)
                                .offset(x = if (isLandscape) 10.dp else 13.dp, y = if (isLandscape) (-5).dp else (-4).dp)
                                .clip(RoundedCornerShape(6.dp))
                                .background(EchoStyle.liveBrush())
                                .border(0.8.dp, Color(0x66FFFFFF), RoundedCornerShape(6.dp))
                                .padding(horizontal = 4.dp, vertical = 1.dp)
                        ) {
                            Text("Live", color = EchoStyle.liveText, fontSize = if (isLandscape) 7.sp else 8.5.sp, fontWeight = FontWeight.ExtraBold)
                        }
                    }
                }
            }

            @Composable
            fun NavPill(
                label: String,
                isSel: Boolean,
                badgeCount: Int = 0,
                liveChip: Boolean = false,
                isAlertAccent: Boolean = false,
                alwaysEnabled: Boolean = false,
                onDoubleClick: (() -> Unit)? = null,
                onClick: () -> Unit
            ) {
                val enabled = alwaysEnabled || !focusDimmed
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(if (isLandscape) 10.dp else 15.dp))
                        .then(
                            when {
                                isSel -> Modifier
                                    .background(Color(0xFF1B253A))
                                    .border(1.dp, Color(0x3838BDF8), RoundedCornerShape(if (isLandscape) 10.dp else 14.dp))
                                isAlertAccent && hasActiveAlert -> Modifier
                                    .background(Color(0x457F1D1D))
                                    .border(1.dp, Color(0x66EF4444), RoundedCornerShape(if (isLandscape) 10.dp else 14.dp))
                                else -> Modifier
                            }
                        )
                        .alpha(if (enabled) 1f else 0.32f)
                        .semantics(mergeDescendants = true) { contentDescription = label }
                        .pointerInput(enabled, onClick, onDoubleClick) {
                            detectTapGestures(
                                onTap = { if (enabled) onClick() },
                                onDoubleTap = if (onDoubleClick != null) ({ if (enabled) onDoubleClick() }) else null
                            )
                        }
                        .padding(vertical = if (showLabels) (if (isLandscape) 5.dp else 7.dp) else (if (isLandscape) 5.dp else 8.dp)),
                    contentAlignment = Alignment.Center
                ) {
                    if (isLandscape) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(if (showFullList) 7.dp else 11.dp)
                        ) {
                            NavIconWithBadge(label, isSel, badgeCount, liveChip)
                            if (showLabels) Text(
                                label,
                                color = if (isSel) EchoStyle.nav.content else if (isAlertAccent && hasActiveAlert) Color(0xFFFECACA) else if (isAlertAccent) Color(0xFFBAE6FD) else if (label == "Learn") Color(0xFFBAE6FD) else Color(0xFFDCE8F7),
                                fontWeight = if (isSel || isAlertAccent || label == "Learn") FontWeight.Bold else FontWeight.SemiBold,
                                fontSize = if (showFullList) 10.5.sp else 11.5.sp,
                                maxLines = 1
                            )
                        }
                    } else {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            NavIconWithBadge(label, isSel, badgeCount, liveChip)
                            if (showLabels) {
                                Spacer(Modifier.height(3.dp))
                                Text(
                                    label,
                                    color = if (isSel) Color(0xFFF8FAFC) else Color(0xFF94A3B8),
                                    fontWeight = if (isSel) FontWeight.Bold else FontWeight.Medium,
                                    fontSize = 10.5.sp,
                                    maxLines = 1
                                )
                            }
                        }
                    }
                }
            }
            NavPill("Home", selectedTab == "Home") { onSelectTab("Home") }
            NavPill(
                "Alerts",
                selectedTab == "Alerts",
                badgeCount = if (hasActiveAlert) 1 else 0,
                alwaysEnabled = true,
                onDoubleClick = { onDoubleTapAlerts() }
            ) { onSelectTab("Alerts") }
            if (InclusaveConfig.learnEnabled) {
                NavPill("Learn", selectedTab == "Learn") { onSelectTab("Learn") }
            }
            if (showFullList) {
                NavPill("SOS", selectedTab == "SOS", isAlertAccent = true, alwaysEnabled = true) { onOpenSos() }
                NavPill("Saved", selectedTab == "Saved", badgeCount = savedCount) { onOpenSaved() }
                NavPill("Settings", selectedTab == "Settings", alwaysEnabled = true) { onOpenSettings() }
            } else {
                NavPill("Menu", selectedTab == "Watch" || selectedTab == "SOS" || selectedTab == "Saved" || selectedTab == "Settings") { onOpenHamburger() }
            }
        }
    }
}
