package com.inclusave.echoalert

import android.content.res.Configuration
import android.net.Uri
import android.view.TextureView
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.GenericShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.zIndex
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import kotlinx.coroutines.delay
import kotlin.math.roundToInt

private data class LocalDualComment(
    val id: String,
    val author: String,
    val text: String,
    val timestampSec: Int?,
    val isSignedReply: Boolean = false
)

private fun fmtMs(ms: Long): String {
    val s = (ms / 1000L).coerceAtLeast(0L)
    val m = s / 60L
    val r = s % 60L
    return "$m:${r.toString().padStart(2, '0')}"
}

/**
 * Inclusave Dual-Feed Story Player (Jetpack Compose)
 * - Full parity: Portrait Top/Bottom + Landscape Side-by-Side + Stack in any order
 * - Independent play/pause per video with zero-lag resync via syncNonce
 * - Tap either video (transparent overlay above PlayerView) + per-pane controls
 * - Unified scrub bar + MM:SS timecode + Cinema Mode + DHH Comments & Transcript
 * - Literal Below-Video Closed Captions with Show/Hide & Size/Track/Theme/Gloss flexibility
 */
@Composable
fun DualFeedStoryReader(
    story: NewsStory,
    serverUrl: String,
    isSaved: Boolean,
    initialCaptionsEnabled: Boolean,
    tslUnavailable: Boolean,
    onBack: () -> Unit,
    onToggleSave: () -> Unit,
    onOpenStudy: () -> Unit,
    onCaptionsPrefChange: (Boolean) -> Unit
) {
    val cfg = LocalConfiguration.current
    val isPortrait = cfg.orientation != Configuration.ORIENTATION_LANDSCAPE

    var subjectPaused by remember(story.id) { mutableStateOf(false) }
    var signerPaused by remember(story.id) { mutableStateOf(false) }
    var subjectMuted by remember(story.id) { mutableStateOf(false) }
    var playbackSpeed by remember(story.id) { mutableStateOf(1.0f) }

    var splitPct by remember(story.id) { mutableStateOf(0.50f) }
    var topPane by remember(story.id) { mutableStateOf("subject") } // "subject" | "signer"
    var layoutOverride by remember(story.id) { mutableStateOf("auto") } // "auto" | "vertical" | "horizontal"

    var compareMode by remember(story.id) { mutableStateOf(false) }
    var comparePct by remember(story.id) { mutableStateOf(0.50f) }
    var compareTop by remember(story.id) { mutableStateOf("original") } // "original" | "upres"
    var cinemaMode by remember(story.id) { mutableStateOf(false) }

    var captionsVisible by remember(story.id) { mutableStateOf(initialCaptionsEnabled) }
    var captionMenuOpen by remember { mutableStateOf(false) }
    var captionSize by remember { mutableStateOf("md") } // "sm" | "md" | "lg"
    var captionTrack by remember { mutableStateOf("signer") } // "signer" | "subject" | "both"
    var captionTheme by remember { mutableStateOf("classic") } // "classic" | "amber"
    var captionShowGloss by remember { mutableStateOf(false) }

    var syncOffsetMs by remember(story.id) { mutableStateOf(0L) }
    var subjectPositionMs by remember(story.id) { mutableStateOf(0L) }
    var signerPositionMs by remember(story.id) { mutableStateOf(0L) }
    var durationMs by remember(story.id) { mutableStateOf(60_000L) }
    var subjectSeekMs by remember(story.id) { mutableStateOf<Long?>(null) }
    var signerSeekMs by remember(story.id) { mutableStateOf<Long?>(null) }
    var subjectSyncNonce by remember(story.id) { mutableStateOf(0) }
    var signerSyncNonce by remember(story.id) { mutableStateOf(0) }

    var activeTab by remember(story.id) { mutableStateOf("comments") } // "comments" | "details" | "transcript"
    var draftComment by remember(story.id) { mutableStateOf("") }
    var draftSigned by remember(story.id) { mutableStateOf(false) }
    var comments by remember(story.id) {
        mutableStateOf(
            listOf(
                LocalDualComment("c1", "Karen D.", "Having the interpreter stacked or side-by-side makes every detail clear.", 14, false),
                LocalDualComment("c2", "Marcus J.", "Signed TTSL reply: Will regional briefings include live TSL too?", 32, true)
            )
        )
    }

    // Save each panel's last played frame independently; active playing video drives shared timeline controls
    val effectivePosMs = when {
        !subjectPaused -> subjectPositionMs
        !signerPaused -> (signerPositionMs - syncOffsetMs).coerceAtLeast(0L)
        splitPct < 0.02f -> (signerPositionMs - syncOffsetMs).coerceAtLeast(0L)
        else -> subjectPositionMs
    }

    // Keep Signer locked to Subject whenever BOTH are playing together
    LaunchedEffect(subjectPositionMs, subjectPaused, signerPaused, syncOffsetMs) {
        if (!subjectPaused && !signerPaused && splitPct in 0.02f..0.98f) {
            val target = (subjectPositionMs + syncOffsetMs).coerceAtLeast(0L)
            if (kotlin.math.abs(signerPositionMs - target) > 120L) {
                signerSeekMs = target
                signerSyncNonce++
            }
        }
    }

    fun seekBothTo(targetMs: Long) {
        val clamped = targetMs.coerceIn(0L, durationMs.coerceAtLeast(1000L))
        subjectPositionMs = clamped
        subjectSeekMs = clamped
        subjectSyncNonce++
        val signTarget = (clamped + syncOffsetMs).coerceAtLeast(0L)
        signerPositionMs = signTarget
        signerSeekMs = signTarget
        signerSyncNonce++
    }

    fun toggleSubjectPlay() {
        if (subjectPaused) {
            // Resume from Subject's own saved frame (or snap to Signer if Signer is actively playing)
            val resumeTarget = if (!signerPaused) {
                (signerPositionMs - syncOffsetMs).coerceAtLeast(0L)
            } else {
                subjectPositionMs.coerceAtLeast(0L)
            }
            subjectSeekMs = resumeTarget
            subjectSyncNonce++
            subjectPaused = false
        } else {
            subjectPaused = true
        }
    }

    fun toggleSignerPlay() {
        if (signerPaused) {
            // Resume from Interpreter's own saved frame (or snap to Subject if Subject is actively playing)
            val resumeTarget = if (!subjectPaused) {
                (subjectPositionMs + syncOffsetMs).coerceAtLeast(0L)
            } else {
                signerPositionMs.coerceAtLeast(0L)
            }
            signerSeekMs = resumeTarget
            signerSyncNonce++
            signerPaused = false
        } else {
            signerPaused = true
        }
    }

    fun toggleBothPlay() {
        val isSubjectOnly = splitPct > 0.98f
        val isSignerOnly = splitPct < 0.02f
        if (isSubjectOnly) {
            toggleSubjectPlay()
            signerPaused = true
            return
        }
        if (isSignerOnly) {
            toggleSignerPlay()
            subjectPaused = true
            return
        }
        // Play Together mode: if both paused (or either paused), start both together in sync
        if (subjectPaused && signerPaused) {
            val anchor = subjectPositionMs.coerceAtLeast(0L)
            subjectSeekMs = anchor
            subjectSyncNonce++
            signerSeekMs = (anchor + syncOffsetMs).coerceAtLeast(0L)
            signerSyncNonce++
            subjectPaused = false
            signerPaused = false
        } else if (subjectPaused || signerPaused) {
            if (subjectPaused && !signerPaused) {
                subjectSeekMs = (signerPositionMs - syncOffsetMs).coerceAtLeast(0L)
                subjectSyncNonce++
            } else if (signerPaused && !subjectPaused) {
                signerSeekMs = (subjectPositionMs + syncOffsetMs).coerceAtLeast(0L)
                signerSyncNonce++
            }
            subjectPaused = false
            signerPaused = false
        } else {
            subjectPaused = true
            signerPaused = true
        }
    }

    val cues = story.syncManifest?.cues.orEmpty()
    val activeCue: SyncCue? = remember(cues, effectivePosMs) {
        if (cues.isEmpty()) null else {
            val maxEnd = cues.maxOfOrNull { it.subjectEnd }?.coerceAtLeast(0.1) ?: 4.0
            val sec = ((effectivePosMs / 1000.0) % maxEnd + maxEnd) % maxEnd
            cues.firstOrNull { sec >= it.subjectStart && sec < it.subjectEnd } ?: cues.last()
        }
    }

    // Landscape ALWAYS immediately displays Side-by-Side split screen unless user explicitly chose Vertical
    val useVerticalSplit = when {
        !isPortrait -> layoutOverride == "vertical"
        layoutOverride == "vertical" -> true
        layoutOverride == "horizontal" -> false
        else -> true
    }

    val playerCardContent: @Composable (Boolean) -> Unit = { isCinema ->
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(if (isCinema) 0.dp else 14.dp))
                .background(Color(0xFF060913))
                .border(if (isCinema) 0.dp else 1.dp, Color(0x738B5CF6), RoundedCornerShape(if (isCinema) 0.dp else 14.dp))
        ) {
            if (compareMode) {
                UpresComparisonStage(
                    story = story,
                    serverUrl = serverUrl,
                    useVertical = useVerticalSplit,
                    comparePct = comparePct,
                    compareTop = compareTop,
                    isPaused = subjectPaused && signerPaused,
                    playbackSpeed = playbackSpeed,
                    stageHeightDp = if (isCinema) 440 else if (useVerticalSplit) 340 else 230,
                    onComparePctChange = { comparePct = it },
                    onPositionMs = { subjectPositionMs = it },
                    onDurationMs = { if (it > 0L) durationMs = it },
                    onSwapOrder = { compareTop = if (compareTop == "original") "upres" else "original" }
                )
            } else {
                DualFeedSplitStage(
                    story = story,
                    serverUrl = serverUrl,
                    useVertical = useVerticalSplit,
                    splitPct = splitPct,
                    topPane = topPane,
                    subjectPaused = subjectPaused,
                    signerPaused = signerPaused,
                    subjectMuted = subjectMuted,
                    playbackSpeed = playbackSpeed,
                    tslUnavailable = tslUnavailable,
                    subjectSeekMs = subjectSeekMs,
                    signerSeekMs = signerSeekMs,
                    subjectSyncNonce = subjectSyncNonce,
                    signerSyncNonce = signerSyncNonce,
                    stageHeightDp = if (isCinema) 460 else if (useVerticalSplit) 380 else 240,
                    onSplitPctChange = { splitPct = it },
                    onSubjectPositionMs = { subjectPositionMs = it },
                    onSignerPositionMs = { signerPositionMs = it },
                    onDurationMs = { if (it > 0L) durationMs = it },
                    onToggleSubjectPlay = { toggleSubjectPlay() },
                    onToggleSignerPlay = { toggleSignerPlay() },
                    onToggleSubjectMute = { subjectMuted = !subjectMuted },
                    onSeekBy = { deltaMs -> seekBothTo(effectivePosMs + deltaMs) },
                    onCycleSpeed = {
                        val speeds = listOf(0.75f, 1.0f, 1.25f, 1.5f)
                        playbackSpeed = speeds[(speeds.indexOf(playbackSpeed) + 1) % speeds.size]
                    },
                    onResyncNow = {
                        signerSeekMs = (subjectPositionMs + syncOffsetMs).coerceAtLeast(0L)
                        signerSyncNonce++
                    },
                    onSwapPanes = { topPane = if (topPane == "subject") "signer" else "subject" }
                )
            }

            // Literal Below-Video Closed Captions Bar
            if (captionsVisible) {
                val signTxt = activeCue?.signerCaption.orEmpty()
                val subjTxt = activeCue?.subjectCaption.orEmpty()
                val capText = when (captionTrack) {
                    "subject" -> subjTxt.ifBlank { signTxt }
                    "both" -> if (signTxt.isNotBlank() && subjTxt.isNotBlank() && signTxt != subjTxt) {
                        "Audio: $subjTxt  |  TSL: $signTxt"
                    } else signTxt.ifBlank { subjTxt }
                    else -> signTxt.ifBlank { subjTxt }
                }.ifBlank { "TSL & Captions synchronized" }

                val capFontSp = when (captionSize) {
                    "sm" -> 12.sp
                    "lg" -> 16.sp
                    else -> 14.sp
                }
                val isAmber = captionTheme == "amber"

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(if (isAmber) Color.Black else Color(0xFF020617))
                        .border(0.5.dp, if (isAmber) Color(0x73FBBF24) else Color(0x4738BDF8))
                        .padding(horizontal = 10.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Column(modifier = Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(
                            text = capText,
                            color = if (isAmber) Color(0xFFFDE047) else Color.White,
                            fontSize = capFontSp,
                            fontWeight = FontWeight.SemiBold,
                            textAlign = TextAlign.Center
                        )
                        if (captionShowGloss && !activeCue?.signerGloss.isNullOrBlank()) {
                            Text(
                                text = "TSL GLOSS: ${activeCue!!.signerGloss}",
                                color = Color(0xFFC4B5FD),
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                textAlign = TextAlign.Center,
                                modifier = Modifier.padding(top = 2.dp)
                            )
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        SmallControlChip("⚙", captionMenuOpen) { captionMenuOpen = !captionMenuOpen }
                        SmallControlChip("✕", false) {
                            captionsVisible = false
                            captionMenuOpen = false
                            onCaptionsPrefChange(false)
                        }
                    }
                }
            }

            // Caption Flexibility Options Bar
            if (captionMenuOpen) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(Color(0xFF0F172A))
                        .padding(horizontal = 10.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Size:", color = InclusaveTokens.TextMuted, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                        listOf("sm" to "S", "md" to "M", "lg" to "L").forEach { (k, lbl) ->
                            SmallControlChip(lbl, captionSize == k) { captionSize = k; captionsVisible = true }
                        }
                        Spacer(Modifier.width(4.dp))
                        Text("Track:", color = InclusaveTokens.TextMuted, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                        listOf("signer" to "TSL", "subject" to "Audio", "both" to "Both").forEach { (k, lbl) ->
                            SmallControlChip(lbl, captionTrack == k) { captionTrack = k; captionsVisible = true }
                        }
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        SmallControlChip("Amber", captionTheme == "amber") {
                            captionTheme = if (captionTheme == "amber") "classic" else "amber"
                            captionsVisible = true
                        }
                        SmallControlChip("Gloss", captionShowGloss) {
                            captionShowGloss = !captionShowGloss
                            captionsVisible = true
                        }
                        SmallControlChip("Hide CC", false) {
                            captionsVisible = false
                            captionMenuOpen = false
                            onCaptionsPrefChange(false)
                        }
                    }
                }
            }

            // Unified Scrubber + Controls Bar
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(Color(0xFF0B1120))
                    .padding(horizontal = 10.dp, vertical = 6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    val safeDur = durationMs.coerceAtLeast(1000L).toFloat()
                    Slider(
                        value = (effectivePosMs.coerceIn(0L, durationMs.coerceAtLeast(1000L)) / safeDur),
                        onValueChange = { frac -> seekBothTo((frac * safeDur).toLong()) },
                        modifier = Modifier.weight(1f).height(26.dp),
                        colors = SliderDefaults.colors(
                            thumbColor = Color(0xFFA78BFA),
                            activeTrackColor = Color(0xFF8B5CF6),
                            inactiveTrackColor = Color(0xFF334155)
                        )
                    )
                    Text(
                        text = "${fmtMs(effectivePosMs)} / ${fmtMs(durationMs)}",
                        color = Color(0xFFCBD5E1),
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    SmallControlChip(if (subjectPaused && signerPaused) "▶" else "❚❚", !(subjectPaused && signerPaused)) { toggleBothPlay() }
                    SmallControlChip("-10s", false) { seekBothTo(effectivePosMs - 10_000L) }
                    SmallControlChip("+10s", false) { seekBothTo(effectivePosMs + 10_000L) }
                    SmallControlChip("${playbackSpeed}x", false) {
                        val speeds = listOf(0.75f, 1.0f, 1.25f, 1.5f)
                        playbackSpeed = speeds[(speeds.indexOf(playbackSpeed) + 1) % speeds.size]
                    }
                    SmallControlChip("CC", captionsVisible) {
                        captionsVisible = !captionsVisible
                        if (!captionsVisible) captionMenuOpen = false
                        onCaptionsPrefChange(captionsVisible)
                    }
                    SmallControlChip("CC ▾", captionMenuOpen) {
                        captionMenuOpen = !captionMenuOpen
                        if (captionMenuOpen && !captionsVisible) captionsVisible = true
                    }
                    SmallControlChip("Upres", compareMode) { compareMode = !compareMode }
                    SmallControlChip(if (isCinema) "Exit Cinema" else "Cinema", isCinema) { cinemaMode = !cinemaMode }
                }

                // Stack / Side-by-Side + Swap Order + Presets Row
                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    SmallControlChip(if (useVerticalSplit) "↕ Stacked" else "↔ Side-by-Side", useVerticalSplit) {
                        layoutOverride = if (useVerticalSplit) "horizontal" else "vertical"
                    }
                    if (compareMode) {
                        SmallControlChip(if (useVerticalSplit) "⇅ Swap Top/Bottom" else "⇅ Swap Sides", false) {
                            compareTop = if (compareTop == "original") "upres" else "original"
                        }
                        SmallControlChip("50/50", kotlin.math.abs(comparePct - 0.5f) < 0.03f) { comparePct = 0.50f }
                        SmallControlChip("Full Top", comparePct > 0.96f) { comparePct = 1.0f }
                        SmallControlChip("Full Bottom", comparePct < 0.04f) { comparePct = 0.0f }
                    } else {
                        SmallControlChip(if (useVerticalSplit) "⇅ Swap Top/Bottom" else "⇅ Swap Sides", false) {
                            topPane = if (topPane == "subject") "signer" else "subject"
                        }
                        SmallControlChip("70/30", kotlin.math.abs(splitPct - 0.70f) < 0.03f) { splitPct = 0.70f }
                        SmallControlChip("50/50", kotlin.math.abs(splitPct - 0.50f) < 0.03f) { splitPct = 0.50f }
                        SmallControlChip("30/70", kotlin.math.abs(splitPct - 0.30f) < 0.03f) { splitPct = 0.30f }
                        SmallControlChip("Subject Only", splitPct > 0.98f) { splitPct = 1.0f }
                        SmallControlChip("Signer Only", splitPct < 0.02f) { splitPct = 0.0f }
                    }
                }
            }
        }
    }

    if (cinemaMode) {
        Dialog(
            onDismissRequest = { cinemaMode = false },
            properties = DialogProperties(usePlatformDefaultWidth = false)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color(0xFF04070F)),
                contentAlignment = Alignment.Center
            ) {
                playerCardContent(true)
            }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        // Top Action Row
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            OutlinedButton(
                onClick = onBack,
                colors = ButtonDefaults.outlinedButtonColors(containerColor = Color(0xFF10233A), contentColor = Color.White),
                border = BorderStroke(1.dp, Color(0x5C93C5FD))
            ) { Text("← Back", color = Color.White, fontWeight = FontWeight.Bold) }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(
                    onClick = onOpenStudy,
                    colors = ButtonDefaults.outlinedButtonColors(containerColor = Color(0xFF3B0764), contentColor = Color.White),
                    border = BorderStroke(1.dp, Color(0xFFA78BFA))
                ) { Text("🎓 Study", color = Color.White, fontWeight = FontWeight.Bold) }

                OutlinedButton(
                    onClick = onToggleSave,
                    colors = ButtonDefaults.outlinedButtonColors(containerColor = Color(0xFF0C4A6E), contentColor = Color.White),
                    border = BorderStroke(1.dp, Color(0x8038BDF8))
                ) { Text(if (isSaved) "Saved ✓" else "Save", color = Color.White, fontWeight = FontWeight.Bold) }
            }
        }

        if (!cinemaMode) {
            playerCardContent(false)
        }

        // Story Headline & Summary
        Text(story.headline, color = Color.White, fontSize = 19.sp, fontWeight = FontWeight.ExtraBold)
        Text(story.summary, color = InclusaveTokens.TextMuted, fontSize = 13.sp, lineHeight = 18.sp)

        // Tabs (Comments / Details / Transcript)
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            SmallControlChip("Comments (${comments.size})", activeTab == "comments") { activeTab = "comments" }
            SmallControlChip("Details", activeTab == "details") { activeTab = "details" }
            SmallControlChip("Transcript (${cues.size})", activeTab == "transcript") { activeTab = "transcript" }
        }

        when (activeTab) {
            "comments" -> {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(Color(0xFF0F172A))
                        .border(1.dp, Color(0x3394A3B8), RoundedCornerShape(12.dp))
                        .padding(10.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedTextField(
                        value = draftComment,
                        onValueChange = { draftComment = it },
                        placeholder = { Text("Add a comment or signed reply...", color = InclusaveTokens.TextMuted, fontSize = 13.sp) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedTextColor = Color.White,
                            unfocusedTextColor = Color.White,
                            focusedBorderColor = Color(0xFFA78BFA),
                            unfocusedBorderColor = Color(0x4D94A3B8)
                        )
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        SmallControlChip(if (draftSigned) "✓ Signed Reply Tag" else "🎥 Attach Signed Reply", draftSigned) {
                            draftSigned = !draftSigned
                        }
                        SmallControlChip("Post @ ${fmtMs(effectivePosMs)}", true) {
                            val txt = draftComment.trim()
                            if (txt.isNotEmpty() || draftSigned) {
                                comments = listOf(
                                    LocalDualComment(
                                        id = "c-${System.currentTimeMillis()}",
                                        author = "David W.",
                                        text = txt.ifEmpty { "Signed TTSL reply attached" },
                                        timestampSec = (effectivePosMs / 1000L).toInt(),
                                        isSignedReply = draftSigned
                                    )
                                ) + comments
                                draftComment = ""
                                draftSigned = false
                            }
                        }
                    }
                    comments.forEach { c ->
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .background(Color(0xFF0B1120))
                                .border(1.dp, Color(0x2694A3B8), RoundedCornerShape(10.dp))
                                .padding(8.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(c.author, color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                if (c.isSignedReply) {
                                    Text(
                                        "Signed Reply",
                                        color = Color(0xFF6EE7B7),
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.Bold,
                                        modifier = Modifier.clip(RoundedCornerShape(999.dp)).background(Color(0x2610B981)).padding(horizontal = 6.dp, vertical = 1.dp)
                                    )
                                }
                                if (c.timestampSec != null) {
                                    Text(
                                        "@ ${fmtMs(c.timestampSec * 1000L)}",
                                        color = Color(0xFF7DD3FC),
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Bold,
                                        modifier = Modifier.clickable { seekBothTo(c.timestampSec * 1000L) }
                                    )
                                }
                            }
                            Text(c.text, color = Color(0xFFE2E8F0), fontSize = 13.sp, lineHeight = 18.sp)
                        }
                    }
                }
            }
            "details" -> {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(Color(0xFF0F172A))
                        .border(1.dp, Color(0x3394A3B8), RoundedCornerShape(12.dp))
                        .padding(10.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text("Layout Arrangement", color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        SmallControlChip("Auto", layoutOverride == "auto") { layoutOverride = "auto" }
                        SmallControlChip("Top / Bottom", layoutOverride == "vertical") { layoutOverride = "vertical" }
                        SmallControlChip("Side-by-Side", layoutOverride == "horizontal") { layoutOverride = "horizontal" }
                    }
                    Text("Interpreter Sync Offset: ${syncOffsetMs} ms", color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        SmallControlChip("-250ms", false) { syncOffsetMs = (syncOffsetMs - 250L).coerceAtLeast(-5000L) }
                        SmallControlChip("0ms", syncOffsetMs == 0L) { syncOffsetMs = 0L }
                        SmallControlChip("+250ms", false) { syncOffsetMs = (syncOffsetMs + 250L).coerceAtMost(5000L) }
                    }
                    Text(story.body, color = InclusaveTokens.TextMuted, fontSize = 14.sp, lineHeight = 20.sp)
                }
            }
            else -> {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    cues.forEach { c ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .background(if (activeCue?.cueId == c.cueId) Color(0x406D28D9) else Color(0xFF0F172A))
                                .border(1.dp, if (activeCue?.cueId == c.cueId) Color(0xFFA78BFA) else Color(0x2694A3B8), RoundedCornerShape(10.dp))
                                .clickable { seekBothTo((c.subjectStart * 1000.0).toLong()) }
                                .padding(10.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text("${c.subjectStart.toInt()}s", color = Color(0xFF7DD3FC), fontSize = 12.sp, fontWeight = FontWeight.Bold)
                            Column {
                                Text(c.signerCaption.ifBlank { c.subjectCaption }, color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                                if (c.signerGloss.isNotBlank()) {
                                    Text("TSL GLOSS: ${c.signerGloss}", color = Color(0xFFC4B5FD), fontSize = 11.sp)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun DualFeedSplitStage(
    story: NewsStory,
    serverUrl: String,
    useVertical: Boolean,
    splitPct: Float,
    topPane: String,
    subjectPaused: Boolean,
    signerPaused: Boolean,
    subjectMuted: Boolean,
    playbackSpeed: Float,
    tslUnavailable: Boolean,
    subjectSeekMs: Long?,
    signerSeekMs: Long?,
    subjectSyncNonce: Int,
    signerSyncNonce: Int,
    stageHeightDp: Int,
    onSplitPctChange: (Float) -> Unit,
    onSubjectPositionMs: (Long) -> Unit,
    onSignerPositionMs: (Long) -> Unit,
    onDurationMs: (Long) -> Unit,
    onToggleSubjectPlay: () -> Unit,
    onToggleSignerPlay: () -> Unit,
    onToggleSubjectMute: () -> Unit,
    onSeekBy: (Long) -> Unit,
    onCycleSpeed: () -> Unit,
    onResyncNow: () -> Unit,
    onSwapPanes: () -> Unit
) {
    var stageSize by remember { mutableStateOf(IntSize(1, 1)) }
    val firstPct = if (topPane == "signer") 1f - splitPct else splitPct
    val liveFirstPct by rememberUpdatedState(firstPct)
    val liveStageSize by rememberUpdatedState(stageSize)
    val liveTopPane by rememberUpdatedState(topPane)

    val subjectPane: @Composable (Modifier) -> Unit = { mod ->
        Box(modifier = mod.clipToBounds().background(Color(0xFF070D1B))) {
            val rawUrl = story.videoUrl ?: ""
            if (rawUrl.isNotBlank()) {
                DualFeedTextureVideo(
                    streamUrl = rawUrl,
                    serverUrl = serverUrl,
                    muteAudio = subjectMuted,
                    isPaused = subjectPaused,
                    playbackSpeed = playbackSpeed,
                    syncTargetMs = subjectSeekMs,
                    syncNonce = subjectSyncNonce,
                    onPositionMs = onSubjectPositionMs,
                    onDurationMs = onDurationMs,
                    modifier = Modifier.fillMaxSize()
                )
            } else {
                ProtectedStreamVideoPlayer(
                    story = story,
                    serverUrl = serverUrl,
                    isPlaying = true,
                    isPaused = subjectPaused,
                    syncTargetMs = subjectSeekMs,
                    onPositionMs = onSubjectPositionMs,
                    onTogglePlay = onToggleSubjectPlay,
                    modifier = Modifier.fillMaxSize()
                )
            }
            // Transparent tap-to-pause overlay above AndroidView so video never swallows taps
            Box(modifier = Modifier.fillMaxSize().clickable { onToggleSubjectPlay() })
            PaneSwapBadge(
                label = "Subject Feed ⇅",
                isSigner = false,
                onClick = onSwapPanes,
                modifier = Modifier.align(Alignment.TopStart).padding(8.dp)
            )
            if (subjectPaused) {
                PausedSyncPill(modifier = Modifier.align(Alignment.Center))
            }
            Row(
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .fillMaxWidth()
                    .padding(6.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(Color(0xC7020617))
                    .padding(horizontal = 6.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                SmallControlChip(if (subjectPaused) "▶" else "❚❚", !subjectPaused) { onToggleSubjectPlay() }
                SmallControlChip("-5s", false) { onSeekBy(-5_000L) }
                SmallControlChip("+5s", false) { onSeekBy(5_000L) }
                SmallControlChip(if (subjectMuted) "🔇" else "🔊", !subjectMuted) { onToggleSubjectMute() }
            }
        }
    }

    val signerPane: @Composable (Modifier) -> Unit = { mod ->
        Box(modifier = mod.clipToBounds().background(Color(0xFF0A1E33)), contentAlignment = Alignment.Center) {
            if (tslUnavailable || !story.tslApproved || story.tslVideoUrl.isNullOrBlank()) {
                Image(
                    painter = painterResource(id = R.drawable.img_pip_tsl_indo_trini),
                    contentDescription = "TSL Interpreter",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            } else {
                DualFeedTextureVideo(
                    streamUrl = story.tslVideoUrl,
                    serverUrl = serverUrl,
                    muteAudio = true,
                    isPaused = signerPaused,
                    playbackSpeed = playbackSpeed,
                    syncTargetMs = signerSeekMs,
                    syncNonce = signerSyncNonce,
                    onPositionMs = onSignerPositionMs,
                    onDurationMs = null,
                    modifier = Modifier.fillMaxSize()
                )
            }
            // Transparent tap-to-pause overlay above AndroidView
            Box(modifier = Modifier.fillMaxSize().clickable { onToggleSignerPlay() })
            PaneSwapBadge(
                label = "TSL Interpreter ⇅",
                isSigner = true,
                onClick = onSwapPanes,
                modifier = Modifier.align(Alignment.TopEnd).padding(8.dp)
            )
            if (signerPaused) {
                PausedSyncPill(modifier = Modifier.align(Alignment.Center))
            }
            Row(
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .fillMaxWidth()
                    .padding(6.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(Color(0xC7020617))
                    .padding(horizontal = 6.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                SmallControlChip(if (signerPaused) "▶" else "❚❚", !signerPaused) { onToggleSignerPlay() }
                SmallControlChip("${playbackSpeed}x", false) { onCycleSpeed() }
                SmallControlChip("⟳ Sync", false) { onResyncNow() }
            }
        }
    }

    val firstComposable = if (topPane == "signer") signerPane else subjectPane
    val secondComposable = if (topPane == "signer") subjectPane else signerPane

    val stageModifier = Modifier
        .fillMaxWidth()
        .height(stageHeightDp.dp)
        .onSizeChanged { stageSize = it }

    if (useVertical) {
        Column(modifier = stageModifier) {
            if (firstPct >= 0.98f) {
                firstComposable(Modifier.fillMaxSize())
            } else if (firstPct <= 0.02f) {
                secondComposable(Modifier.fillMaxSize())
            } else {
                firstComposable(Modifier.fillMaxWidth().weight(firstPct.coerceIn(0.15f, 0.85f)))
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(34.dp)
                        .zIndex(10f)
                        .background(Color(0xFF0B1120))
                        .pointerInput(useVertical) {
                            detectDragGestures { change, dragAmount ->
                                change.consume()
                                val h = liveStageSize.height.coerceAtLeast(1).toFloat()
                                val nextFirst = (liveFirstPct + dragAmount.y / h).coerceIn(0.15f, 0.85f)
                                onSplitPctChange(if (liveTopPane == "signer") 1f - nextFirst else nextFirst)
                            }
                        },
                    contentAlignment = Alignment.Center
                ) {
                    Box(Modifier.fillMaxWidth().height(4.dp).background(Brush.horizontalGradient(listOf(Color(0xFFA78BFA), Color(0xFF38BDF8)))))
                    Box(
                        modifier = Modifier.size(30.dp).clip(CircleShape).background(Color(0xFF0F172A)).border(2.dp, Color(0xFFC4B5FD), CircleShape),
                        contentAlignment = Alignment.Center
                    ) { Text("↕", color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.ExtraBold) }
                }
                secondComposable(Modifier.fillMaxWidth().weight((1f - firstPct).coerceIn(0.15f, 0.85f)))
            }
        }
    } else {
        Row(modifier = stageModifier) {
            if (firstPct >= 0.98f) {
                firstComposable(Modifier.fillMaxSize())
            } else if (firstPct <= 0.02f) {
                secondComposable(Modifier.fillMaxSize())
            } else {
                firstComposable(Modifier.fillMaxHeight().weight(firstPct.coerceIn(0.15f, 0.85f)))
                Box(
                    modifier = Modifier
                        .fillMaxHeight()
                        .width(34.dp)
                        .zIndex(10f)
                        .background(Color(0xFF0B1120))
                        .pointerInput(useVertical) {
                            detectDragGestures { change, dragAmount ->
                                change.consume()
                                val w = liveStageSize.width.coerceAtLeast(1).toFloat()
                                val nextFirst = (liveFirstPct + dragAmount.x / w).coerceIn(0.15f, 0.85f)
                                onSplitPctChange(if (liveTopPane == "signer") 1f - nextFirst else nextFirst)
                            }
                        },
                    contentAlignment = Alignment.Center
                ) {
                    Box(Modifier.fillMaxHeight().width(4.dp).background(Brush.verticalGradient(listOf(Color(0xFFA78BFA), Color(0xFF38BDF8)))))
                    Box(
                        modifier = Modifier.size(30.dp).clip(CircleShape).background(Color(0xFF0F172A)).border(2.dp, Color(0xFFC4B5FD), CircleShape),
                        contentAlignment = Alignment.Center
                    ) { Text("↔", color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.ExtraBold) }
                }
                secondComposable(Modifier.fillMaxHeight().weight((1f - firstPct).coerceIn(0.15f, 0.85f)))
            }
        }
    }
}

@Composable
private fun UpresComparisonStage(
    story: NewsStory,
    serverUrl: String,
    useVertical: Boolean,
    comparePct: Float,
    compareTop: String,
    isPaused: Boolean,
    playbackSpeed: Float,
    stageHeightDp: Int,
    onComparePctChange: (Float) -> Unit,
    onPositionMs: (Long) -> Unit,
    onDurationMs: (Long) -> Unit,
    onSwapOrder: () -> Unit
) {
    val rawUrl = story.videoUrl ?: story.tslVideoUrl ?: ""
    val cleanBase = serverUrl.trimEnd('/')
    val fullUrl = if (rawUrl.startsWith("http")) rawUrl else "$cleanBase$rawUrl"
    var boxSize by remember { mutableStateOf(IntSize(1, 1)) }
    val liveBoxSize by rememberUpdatedState(boxSize)
    var masterPosMs by remember(fullUrl) { mutableStateOf(0L) }

    val origFirst = compareTop == "original"
    val firstLabel = if (origFirst) "Original (360p)" else "HD Upres-ed (1080p)"
    val secondLabel = if (origFirst) "HD Upres-ed (1080p)" else "Original (360p)"

    val clipShape = remember(useVertical, comparePct) {
        GenericShape { size, _ ->
            if (useVertical) {
                val y = size.height * comparePct.coerceIn(0f, 1f)
                moveTo(0f, y)
                lineTo(size.width, y)
                lineTo(size.width, size.height)
                lineTo(0f, size.height)
                close()
            } else {
                val x = size.width * comparePct.coerceIn(0f, 1f)
                moveTo(x, 0f)
                lineTo(size.width, 0f)
                lineTo(size.width, size.height)
                lineTo(x, size.height)
                close()
            }
        }
    }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(stageHeightDp.dp)
            .background(Color(0xFF030712))
            .onSizeChanged { boxSize = it }
            .pointerInput(useVertical) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    down.consume()
                    val s = liveBoxSize
                    val initFrac = if (useVertical) {
                        down.position.y / s.height.coerceAtLeast(1).toFloat()
                    } else {
                        down.position.x / s.width.coerceAtLeast(1).toFloat()
                    }
                    onComparePctChange(initFrac.coerceIn(0f, 1f))
                    while (true) {
                        val event = awaitPointerEvent()
                        val change = event.changes.firstOrNull() ?: break
                        if (!change.pressed) break
                        change.consume()
                        val curSize = liveBoxSize
                        val frac = if (useVertical) {
                            change.position.y / curSize.height.coerceAtLeast(1).toFloat()
                        } else {
                            change.position.x / curSize.width.coerceAtLeast(1).toFloat()
                        }
                        onComparePctChange(frac.coerceIn(0f, 1f))
                    }
                }
            }
    ) {
        CompareTextureLayer(
            fullUrl = fullUrl,
            isOriginalSoft = origFirst,
            isPaused = isPaused,
            playbackSpeed = playbackSpeed,
            followPosMs = null,
            onPositionMs = { pos ->
                masterPosMs = pos
                onPositionMs(pos)
            },
            onDurationMs = onDurationMs,
            modifier = Modifier.fillMaxSize()
        )

        Box(modifier = Modifier.fillMaxSize().clip(clipShape)) {
            CompareTextureLayer(
                fullUrl = fullUrl,
                isOriginalSoft = !origFirst,
                isPaused = isPaused,
                playbackSpeed = playbackSpeed,
                followPosMs = masterPosMs,
                onPositionMs = null,
                onDurationMs = null,
                modifier = Modifier.fillMaxSize()
            )
        }

        if (useVertical) {
            val yPx = (boxSize.height * comparePct).roundToInt()
            Box(
                modifier = Modifier
                    .offset { IntOffset(0, (yPx - 16).coerceIn(0, (boxSize.height - 32).coerceAtLeast(0))) }
                    .fillMaxWidth()
                    .height(32.dp),
                contentAlignment = Alignment.Center
            ) {
                Box(Modifier.fillMaxWidth().height(3.dp).background(Color(0xFFA78BFA)))
                Box(
                    modifier = Modifier.size(32.dp).clip(CircleShape).background(Color(0xFF0F172A)).border(2.dp, Color(0xFFC4B5FD), CircleShape),
                    contentAlignment = Alignment.Center
                ) { Text("↕", color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.ExtraBold) }
            }
            PaneSwapBadge(
                label = "$firstLabel ⇅",
                isSigner = !origFirst,
                onClick = onSwapOrder,
                modifier = Modifier.align(Alignment.TopStart).padding(10.dp)
            )
            PaneSwapBadge(
                label = "$secondLabel ⇅",
                isSigner = origFirst,
                onClick = onSwapOrder,
                modifier = Modifier.align(Alignment.BottomStart).padding(10.dp)
            )
        } else {
            val xPx = (boxSize.width * comparePct).roundToInt()
            Box(
                modifier = Modifier
                    .offset { IntOffset((xPx - 16).coerceIn(0, (boxSize.width - 32).coerceAtLeast(0)), 0) }
                    .fillMaxHeight()
                    .width(32.dp),
                contentAlignment = Alignment.Center
            ) {
                Box(Modifier.fillMaxHeight().width(3.dp).background(Color(0xFFA78BFA)))
                Box(
                    modifier = Modifier.size(32.dp).clip(CircleShape).background(Color(0xFF0F172A)).border(2.dp, Color(0xFFC4B5FD), CircleShape),
                    contentAlignment = Alignment.Center
                ) { Text("↔", color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.ExtraBold) }
            }
            PaneSwapBadge(
                label = "$firstLabel ⇅",
                isSigner = !origFirst,
                onClick = onSwapOrder,
                modifier = Modifier.align(Alignment.BottomStart).padding(10.dp)
            )
            PaneSwapBadge(
                label = "$secondLabel ⇅",
                isSigner = origFirst,
                onClick = onSwapOrder,
                modifier = Modifier.align(Alignment.BottomEnd).padding(10.dp)
            )
        }
    }
}

@Composable
private fun CompareTextureLayer(
    fullUrl: String,
    isOriginalSoft: Boolean,
    isPaused: Boolean,
    playbackSpeed: Float,
    followPosMs: Long?,
    onPositionMs: ((Long) -> Unit)?,
    onDurationMs: ((Long) -> Unit)?,
    modifier: Modifier = Modifier
) {
    val ctx = LocalContext.current
    val player = remember(fullUrl) {
        ExoPlayer.Builder(ctx).build().apply {
            repeatMode = Player.REPEAT_MODE_ONE
            volume = if (onPositionMs != null) 1f else 0f
            setMediaItem(MediaItem.fromUri(Uri.parse(fullUrl)))
            prepare()
            playWhenReady = !isPaused
        }
    }
    DisposableEffect(player) { onDispose { player.release() } }
    LaunchedEffect(player, isPaused) { player.playWhenReady = !isPaused }
    LaunchedEffect(player, playbackSpeed) {
        player.playbackParameters = PlaybackParameters(playbackSpeed.coerceIn(0.50f, 2.00f))
    }
    LaunchedEffect(player, followPosMs) {
        val target = followPosMs ?: return@LaunchedEffect
        if (kotlin.math.abs(player.currentPosition - target) > 100L) {
            player.seekTo(target.coerceAtLeast(0L))
        }
    }
    LaunchedEffect(player, onPositionMs, onDurationMs, isPaused) {
        if (onPositionMs == null && onDurationMs == null) return@LaunchedEffect
        while (true) {
            val dur = player.duration
            if (dur > 0L) onDurationMs?.invoke(dur)
            if (!isPaused && player.isPlaying) onPositionMs?.invoke(player.currentPosition)
            delay(100L)
        }
    }
    Box(modifier = modifier) {
        AndroidView(
            factory = { c ->
                TextureView(c).apply {
                    player.setVideoTextureView(this)
                }
            },
            modifier = Modifier.fillMaxSize()
        )
        if (isOriginalSoft) {
            Box(Modifier.fillMaxSize().background(Color(0x280F172A)))
        }
    }
}

/**
 * Universal Dual-Video Box for ALL screens (Home LeadStoryCard, Learn P2StudyScreen, AlertsHubScreen, SideBySideVideoPlayer).
 * Guarantees:
 * - Tap Interpreter video (or Subject video) to pause/replay independently with zero-lag resync on restart
 * - Draggable split slider in ALL screen orientations regardless of screen size
 * - Optional Stack (Top/Bottom) & Swap order toggle right on the video
 * - Clipped TextureView rendering so video never bleeds across panes
 */
@Composable
fun UniversalDualVideoBox(
    story: NewsStory,
    serverUrl: String,
    isPaused: Boolean = false,
    playbackSpeed: Float = 1.0f,
    muteSubject: Boolean = false,
    tslUnavailable: Boolean = false,
    initialSplitPct: Float = 0.50f,
    externalSeekMs: Long? = null,
    onPositionMs: ((Long) -> Unit)? = null,
    onToggleMasterPlay: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val cfg = LocalConfiguration.current
    val isLandscapeNow = cfg.orientation == Configuration.ORIENTATION_LANDSCAPE
    var splitPct by remember(story.id) { mutableStateOf(initialSplitPct.coerceIn(0.15f, 0.85f)) }
    var useVertical by remember(story.id) { mutableStateOf(false) }
    LaunchedEffect(isLandscapeNow) {
        // Landscape ALWAYS immediately displays Side-by-Side split screen
        if (isLandscapeNow) useVertical = false
    }
    var swapped by remember(story.id) { mutableStateOf(false) }

    var subjectLocalPaused by remember(story.id) { mutableStateOf(isPaused) }
    var signerLocalPaused by remember(story.id) { mutableStateOf(isPaused) }
    LaunchedEffect(isPaused) {
        subjectLocalPaused = isPaused
        signerLocalPaused = isPaused
    }

    var subjectPosMs by remember(story.id) { mutableStateOf(0L) }
    var signerPosMs by remember(story.id) { mutableStateOf(0L) }
    var subjectSeekMs by remember(story.id) { mutableStateOf<Long?>(null) }
    var signerSeekMs by remember(story.id) { mutableStateOf<Long?>(null) }
    var subjectSyncNonce by remember(story.id) { mutableStateOf(0) }
    var signerSyncNonce by remember(story.id) { mutableStateOf(0) }

    LaunchedEffect(externalSeekMs) {
        val target = externalSeekMs ?: return@LaunchedEffect
        subjectSeekMs = target
        subjectSyncNonce++
        signerSeekMs = target
        signerSyncNonce++
    }

    // Keep Signer locked in sync with Subject whenever BOTH are playing
    LaunchedEffect(subjectPosMs, subjectLocalPaused, signerLocalPaused) {
        if (!subjectLocalPaused && !signerLocalPaused) {
            if (kotlin.math.abs(signerPosMs - subjectPosMs) > 120L) {
                signerSeekMs = subjectPosMs
                signerSyncNonce++
            }
        }
    }

    fun toggleSubject() {
        if (subjectLocalPaused) {
            if (!signerLocalPaused) {
                subjectSeekMs = signerPosMs.coerceAtLeast(0L)
                subjectSyncNonce++
            }
            subjectLocalPaused = false
        } else {
            subjectLocalPaused = true
        }
    }

    fun toggleSigner() {
        if (signerLocalPaused) {
            if (!subjectLocalPaused) {
                signerSeekMs = subjectPosMs.coerceAtLeast(0L)
                signerSyncNonce++
            }
            signerLocalPaused = false
        } else {
            signerLocalPaused = true
        }
    }

    var boxSize by remember { mutableStateOf(IntSize(1, 1)) }
    val firstPct = if (swapped) 1f - splitPct else splitPct
    val liveFirstPct by rememberUpdatedState(firstPct)
    val liveBoxSize by rememberUpdatedState(boxSize)
    val liveSwapped by rememberUpdatedState(swapped)

    val subjectPane: @Composable (Modifier) -> Unit = { mod ->
        Box(modifier = mod.clipToBounds().background(Color(0xFF070D1B))) {
            val rawUrl = story.videoUrl ?: ""
            if (rawUrl.isNotBlank()) {
                DualFeedTextureVideo(
                    streamUrl = rawUrl,
                    serverUrl = serverUrl,
                    muteAudio = muteSubject,
                    isPaused = subjectLocalPaused,
                    playbackSpeed = playbackSpeed,
                    syncTargetMs = subjectSeekMs,
                    syncNonce = subjectSyncNonce,
                    onPositionMs = { pos ->
                        subjectPosMs = pos
                        onPositionMs?.invoke(pos)
                    },
                    onDurationMs = null,
                    modifier = Modifier.fillMaxSize()
                )
            } else {
                ProtectedStreamVideoPlayer(
                    story = story,
                    serverUrl = serverUrl,
                    isPlaying = true,
                    isPaused = subjectLocalPaused,
                    syncTargetMs = subjectSeekMs,
                    onPositionMs = { pos ->
                        subjectPosMs = pos
                        onPositionMs?.invoke(pos)
                    },
                    onTogglePlay = { toggleSubject() },
                    modifier = Modifier.fillMaxSize()
                )
            }
            Box(modifier = Modifier.fillMaxSize().clickable { toggleSubject() })
            if (subjectLocalPaused) {
                PausedSyncPill(modifier = Modifier.align(Alignment.Center))
            }
        }
    }

    val signerPane: @Composable (Modifier) -> Unit = { mod ->
        Box(modifier = mod.clipToBounds().background(Color(0xFF0A1E33)), contentAlignment = Alignment.Center) {
            if (tslUnavailable || !story.tslApproved || story.tslVideoUrl.isNullOrBlank()) {
                Image(
                    painter = painterResource(id = R.drawable.img_pip_tsl_indo_trini),
                    contentDescription = "TSL Interpreter",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            } else {
                DualFeedTextureVideo(
                    streamUrl = story.tslVideoUrl,
                    serverUrl = serverUrl,
                    muteAudio = true,
                    isPaused = signerLocalPaused,
                    playbackSpeed = playbackSpeed,
                    syncTargetMs = signerSeekMs,
                    syncNonce = signerSyncNonce,
                    onPositionMs = { signerPosMs = it },
                    onDurationMs = null,
                    modifier = Modifier.fillMaxSize()
                )
            }
            Box(modifier = Modifier.fillMaxSize().clickable { toggleSigner() })
            if (signerLocalPaused) {
                PausedSyncPill(modifier = Modifier.align(Alignment.Center))
            }
            Row(
                modifier = Modifier.align(Alignment.TopEnd).padding(5.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                PaneSwapBadge(
                    label = if (useVertical) "↔" else "↕",
                    isSigner = true,
                    onClick = { useVertical = !useVertical }
                )
                PaneSwapBadge(
                    label = "⇅",
                    isSigner = true,
                    onClick = { swapped = !swapped }
                )
            }
        }
    }

    val firstComposable = if (swapped) signerPane else subjectPane
    val secondComposable = if (swapped) subjectPane else signerPane

    val rootMod = modifier
        .clipToBounds()
        .background(Color(0xFF060913))
        .onSizeChanged { boxSize = it }

    if (useVertical) {
        Column(modifier = rootMod) {
            firstComposable(Modifier.fillMaxWidth().weight(firstPct.coerceIn(0.15f, 0.85f)))
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(26.dp)
                    .zIndex(10f)
                    .background(Color(0xFF0B1120))
                    .pointerInput(useVertical) {
                        detectDragGestures { change, dragAmount ->
                            change.consume()
                            val h = liveBoxSize.height.coerceAtLeast(1).toFloat()
                            val nextFirst = (liveFirstPct + dragAmount.y / h).coerceIn(0.15f, 0.85f)
                            splitPct = if (liveSwapped) 1f - nextFirst else nextFirst
                        }
                    },
                contentAlignment = Alignment.Center
            ) {
                Box(Modifier.fillMaxWidth().height(3.dp).background(Brush.horizontalGradient(listOf(Color(0xFFA78BFA), Color(0xFF38BDF8)))))
                Box(
                    modifier = Modifier.size(24.dp).clip(CircleShape).background(Color(0xFF0F172A)).border(1.5.dp, Color(0xFFC4B5FD), CircleShape),
                    contentAlignment = Alignment.Center
                ) { Text("↕", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.ExtraBold) }
            }
            secondComposable(Modifier.fillMaxWidth().weight((1f - firstPct).coerceIn(0.15f, 0.85f)))
        }
    } else {
        Row(modifier = rootMod) {
            firstComposable(Modifier.fillMaxHeight().weight(firstPct.coerceIn(0.15f, 0.85f)))
            Box(
                modifier = Modifier
                    .fillMaxHeight()
                    .width(26.dp)
                    .zIndex(10f)
                    .background(Color(0xFF0B1120))
                    .pointerInput(useVertical) {
                        detectDragGestures { change, dragAmount ->
                            change.consume()
                            val w = liveBoxSize.width.coerceAtLeast(1).toFloat()
                            val nextFirst = (liveFirstPct + dragAmount.x / w).coerceIn(0.15f, 0.85f)
                            splitPct = if (liveSwapped) 1f - nextFirst else nextFirst
                        }
                    },
                contentAlignment = Alignment.Center
            ) {
                Box(Modifier.fillMaxHeight().width(3.dp).background(Brush.verticalGradient(listOf(Color(0xFFA78BFA), Color(0xFF38BDF8)))))
                Box(
                    modifier = Modifier.size(24.dp).clip(CircleShape).background(Color(0xFF0F172A)).border(1.5.dp, Color(0xFFC4B5FD), CircleShape),
                    contentAlignment = Alignment.Center
                ) { Text("↔", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.ExtraBold) }
            }
            secondComposable(Modifier.fillMaxHeight().weight((1f - firstPct).coerceIn(0.15f, 0.85f)))
        }
    }
}

@Composable
private fun DualFeedTextureVideo(
    streamUrl: String,
    serverUrl: String,
    muteAudio: Boolean,
    isPaused: Boolean,
    playbackSpeed: Float,
    syncTargetMs: Long?,
    syncNonce: Int,
    onPositionMs: ((Long) -> Unit)?,
    onDurationMs: ((Long) -> Unit)?,
    modifier: Modifier = Modifier
) {
    val ctx = LocalContext.current
    val cleanBase = serverUrl.trimEnd('/')
    val fullUrl = if (streamUrl.startsWith("http")) streamUrl else "$cleanBase$streamUrl"
    val player = remember(fullUrl) {
        ExoPlayer.Builder(ctx).build().apply {
            repeatMode = Player.REPEAT_MODE_ONE
            volume = if (muteAudio) 0f else 1f
            setMediaItem(MediaItem.fromUri(Uri.parse(fullUrl)))
            prepare()
            playWhenReady = !isPaused
        }
    }
    DisposableEffect(player) { onDispose { player.release() } }
    LaunchedEffect(player, muteAudio) { player.volume = if (muteAudio) 0f else 1f }
    LaunchedEffect(player, isPaused) { player.playWhenReady = !isPaused }
    LaunchedEffect(player, playbackSpeed) {
        player.playbackParameters = PlaybackParameters(playbackSpeed.coerceIn(0.50f, 2.00f))
    }
    LaunchedEffect(player, syncTargetMs, syncNonce) {
        val target = syncTargetMs ?: return@LaunchedEffect
        if (syncNonce > 0 && kotlin.math.abs(player.currentPosition - target) > 80L) {
            player.seekTo(target.coerceAtLeast(0L))
        }
    }
    LaunchedEffect(player, onPositionMs, onDurationMs, isPaused) {
        if (onPositionMs == null && onDurationMs == null) return@LaunchedEffect
        while (true) {
            val dur = player.duration
            if (dur > 0L) onDurationMs?.invoke(dur)
            if (!isPaused && player.isPlaying) onPositionMs?.invoke(player.currentPosition)
            delay(100L)
        }
    }
    AndroidView(
        factory = { c ->
            TextureView(c).apply {
                player.setVideoTextureView(this)
                tag = player
            }
        },
        update = { tv ->
            // Only re-attach if the ExoPlayer instance actually changed (never detach/reattach during slider resize!)
            if (tv.tag !== player) {
                player.setVideoTextureView(tv)
                tv.tag = player
            }
        },
        modifier = modifier
    )
}

@Composable
private fun PausedSyncPill(modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(999.dp))
            .background(Color(0xDB020617))
            .border(1.dp, Color(0xA6FBBF24), RoundedCornerShape(999.dp))
            .padding(horizontal = 10.dp, vertical = 4.dp)
    ) {
        Text(
            text = "PAUSED • TAP TO RESYNC",
            color = Color(0xFFFDE047),
            fontSize = 10.sp,
            fontWeight = FontWeight.ExtraBold
        )
    }
}

@Composable
private fun PaneSwapBadge(
    label: String,
    isSigner: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(999.dp))
            .background(Color(0xCC020617))
            .border(1.dp, if (isSigner) Color(0x8CA78BFA) else Color(0x4D94A3B8), RoundedCornerShape(999.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 9.dp, vertical = 4.dp)
    ) {
        Text(
            text = label,
            color = if (isSigner) Color(0xFFDDD6FE) else Color(0xFFE2E8F0),
            fontSize = 11.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun SmallControlChip(label: String, active: Boolean, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(8.dp))
            .background(if (active) Color(0xFF6D28D9) else Color(0xFF1E293B))
            .border(1.dp, if (active) Color(0xFFA78BFA) else Color(0x3894A3B8), RoundedCornerShape(8.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 6.dp)
    ) {
        Text(label, color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold, maxLines = 1)
    }
}
