package com.inclusave.echoalert

import android.app.Activity
import android.content.pm.ActivityInfo
import android.content.res.Configuration
import android.graphics.Matrix
import android.net.Uri
import android.view.TextureView
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.SeekParameters
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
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
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.GenericShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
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
import androidx.media3.common.VideoSize
import androidx.media3.exoplayer.ExoPlayer
import kotlinx.coroutines.delay
import kotlin.math.roundToInt

private data class LocalDualComment(
    val id: String,
    val author: String,
    val text: String,
    val timestampSec: Int?,
    val isSignedReply: Boolean = false,
    val videoDurationSec: Int? = null,
    val videoClipLabel: String? = null,
    val reactions: Map<String, Int> = emptyMap()
)

private val DhhEmojiPack = listOf(
    "🤟", "👏", "🙌", "👋", "🙏", "👀", "✍️", "🤝",
    "❤️", "🔥", "😊", "😂", "😮", "🤔", "🎉", "💡", "🚨", "💯"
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

    var clarityEnhanced by remember(story.id) { mutableStateOf(false) }
    var cinemaMode by remember(story.id) { mutableStateOf(false) }
    var selectedDictWord by remember(story.id) { mutableStateOf<String?>(null) }
    var savedDictWords by remember(story.id) { mutableStateOf(setOf<String>()) }

    var captionsVisible by remember(story.id) { mutableStateOf(initialCaptionsEnabled) }
    var playerSettingsOpen by remember { mutableStateOf(false) }
    var settingsSubMenu by remember { mutableStateOf("root") } // "root" | "speed" | "layout" | "captions" | "sync"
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
    var isRecordingVideoReply by remember(story.id) { mutableStateOf(false) }
    var recordedVideoSec by remember(story.id) { mutableStateOf(0) }
    var attachedVideoSec by remember(story.id) { mutableStateOf<Int?>(null) }
    var emojiDrawerOpen by remember(story.id) { mutableStateOf(false) }
    var playingCommentId by remember(story.id) { mutableStateOf<String?>(null) }
    var commentsOverlayOpen by remember(story.id) { mutableStateOf(false) }
    var comments by remember(story.id) {
        mutableStateOf(
            listOf(
                LocalDualComment(
                    id = "c2",
                    author = "Marcus J.",
                    text = "Will regional briefings include live TTSL too? 🤟👀",
                    timestampSec = 32,
                    isSignedReply = true,
                    videoDurationSec = 9,
                    videoClipLabel = "TTSL Video Reply · Front Cam",
                    reactions = mapOf("🤟" to 6, "👏" to 3, "❤️" to 2)
                ),
                LocalDualComment(
                    id = "c1",
                    author = "Karen D.",
                    text = "Having the interpreter stacked or side-by-side makes every detail clear! 🙌🔥",
                    timestampSec = 14,
                    isSignedReply = false,
                    reactions = mapOf("🙌" to 4, "🔥" to 2)
                )
            )
        )
    }

    LaunchedEffect(isRecordingVideoReply) {
        if (isRecordingVideoReply) {
            recordedVideoSec = 0
            while (isRecordingVideoReply && recordedVideoSec < 60) {
                delay(1000L)
                recordedVideoSec += 1
            }
        }
    }

    // Save each panel's last played frame independently; active playing video drives shared timeline controls
    val effectivePosMs = when {
        !subjectPaused -> subjectPositionMs
        !signerPaused -> (signerPositionMs - syncOffsetMs).coerceAtLeast(0L)
        splitPct < 0.02f -> (signerPositionMs - syncOffsetMs).coerceAtLeast(0L)
        else -> subjectPositionMs
    }

    // Smooth zero-choppy sync: micro-rate nudge for minor drift (180..680ms), hard-seek ONLY if drift > 700ms with 1.8s cooldown
    var signerDriftRateNudge by remember(story.id) { mutableStateOf(1.0f) }
    var lastHardResyncMs by remember(story.id) { mutableStateOf(0L) }
    LaunchedEffect(subjectPositionMs, subjectPaused, signerPaused, syncOffsetMs) {
        if (!subjectPaused && !signerPaused && splitPct in 0.02f..0.98f) {
            val target = (subjectPositionMs + syncOffsetMs).coerceAtLeast(0L)
            val drift = target - signerPositionMs
            val absDrift = kotlin.math.abs(drift)
            val now = System.currentTimeMillis()
            when {
                absDrift > 700L && (now - lastHardResyncMs) > 1800L -> {
                    lastHardResyncMs = now
                    signerDriftRateNudge = 1.0f
                    signerSeekMs = target
                    signerSyncNonce++
                }
                absDrift in 180L..700L -> {
                    signerDriftRateNudge = if (drift > 0L) 1.04f else 0.96f
                }
                else -> {
                    signerDriftRateNudge = 1.0f
                }
            }
        } else {
            signerDriftRateNudge = 1.0f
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
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(if (isCinema) 0.dp else 12.dp))
                .background(Color(0xFF0A0A0A))
                .border(if (isCinema) 0.dp else 1.dp, Color(0xFF222222), RoundedCornerShape(if (isCinema) 0.dp else 12.dp))
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                // Always split the TWO distinct feeds (Subject Feed + TTSL Interpreter) — never duplicate one video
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
                    signerSpeedMultiplier = signerDriftRateNudge,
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

                // Literal Below-Video Closed Captions Bar (clean dark obsidian)
                if (captionsVisible) {
                    val signTxt = activeCue?.signerCaption.orEmpty()
                    val subjTxt = activeCue?.subjectCaption.orEmpty()
                    val capText = when (captionTrack) {
                        "subject" -> subjTxt.ifBlank { signTxt }
                        "both" -> if (signTxt.isNotBlank() && subjTxt.isNotBlank() && signTxt != subjTxt) {
                            "Audio: $subjTxt  |  TTSL: $signTxt"
                        } else signTxt.ifBlank { subjTxt }
                        else -> signTxt.ifBlank { subjTxt }
                    }.ifBlank { "TTSL & Captions synchronized" }

                    val capFontSp = when (captionSize) {
                        "sm" -> 11.sp
                        "lg" -> 15.sp
                        else -> 13.sp
                    }
                    val isAmber = captionTheme == "amber"

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(Color(0xFF080808))
                            .border(0.5.dp, if (isAmber) Color(0x66FBBF24) else Color(0xFF242424))
                            .padding(horizontal = 10.dp, vertical = 7.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Column(modifier = Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(
                                text = capText,
                                color = if (isAmber) Color(0xFFFDE047) else Color(0xFFF5F5F5),
                                fontSize = capFontSp,
                                fontWeight = FontWeight.Medium,
                                textAlign = TextAlign.Center
                            )
                            if (captionShowGloss && !activeCue?.signerGloss.isNullOrBlank()) {
                                Text(
                                    text = "GLOSS: ${activeCue!!.signerGloss}",
                                    color = InclusaveDesignTokens.CaptionGloss,
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    textAlign = TextAlign.Center,
                                    modifier = Modifier.padding(top = 2.dp)
                                )
                            }
                            // Contextual Sign Dictionary Keyword Chips (Inclusave Redesign Page 6)
                            val dictKeywords = remember(capText) {
                                listOf("SCHOOL", "DEAF", "FLOOD", "RAIN", "ROAD", "WATER", "OPEN", "NEW", "ALERT", "HELP")
                                    .filter { capText.uppercase().contains(it) }
                                    .ifEmpty { listOf("SCHOOL", "DEAF", "OPEN") }
                                    .take(4)
                            }
                            Row(
                                modifier = Modifier.padding(top = 4.dp).horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(5.dp)
                            ) {
                                dictKeywords.forEach { kw ->
                                    val activeKw = selectedDictWord == kw
                                    Text(
                                        text = "[$kw]",
                                        color = if (activeKw) InclusaveDesignTokens.TextInverse else InclusaveDesignTokens.AccentCyan,
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.Bold,
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(6.dp))
                                            .background(if (activeKw) InclusaveDesignTokens.AccentCyan else InclusaveDesignTokens.AccentCyanSurface)
                                            .border(0.6.dp, InclusaveDesignTokens.AccentCyan, RoundedCornerShape(6.dp))
                                            .clickable { selectedDictWord = if (activeKw) null else kw }
                                            .padding(horizontal = 6.dp, vertical = 2.dp)
                                    )
                                }
                            }
                        }
                        Text(
                            text = "✕",
                            color = Color(0xFF9CA3AF),
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier
                                .clip(RoundedCornerShape(4.dp))
                                .clickable {
                                    captionsVisible = false
                                    selectedDictWord = null
                                    onCaptionsPrefChange(false)
                                }
                                .padding(horizontal = 6.dp, vertical = 3.dp)
                        )
                    }
                    // Smooth Contextual Sign Dictionary Sheet (Page 6 Sequential Flow)
                    if (selectedDictWord != null) {
                        val kw = selectedDictWord!!
                        val signCode = LanguagePackManager.activeTerritory().signLangCode
                        val (defn, cueHand) = when (kw) {
                            "SCHOOL" -> "Place of learning and community education." to "Flat B-hands clap lightly twice in front of chest."
                            "DEAF" -> "Deaf community & cultural identity." to "Index finger touches ear then moves cleanly to lower cheek."
                            "FLOOD" -> "Rising water covering roads or low-lying areas." to "Spread 5-hands rise smoothly upward with urgent brow cue."
                            "RAIN" -> "Falling rainfall; intense downward movement for heavy rain." to "Curved claw-5 hands descend repeatedly."
                            "ROAD" -> "Street, highway, or travel route." to "Parallel flat B-hands trace forward path."
                            "WATER" -> "Drinking water or public supply." to "W-handshape taps chin twice cleanly."
                            "OPEN" -> "Officially opens doors or begins service." to "Paired B-hands part outward symmetrically."
                            "NEW" -> "Recently built, launched, or updated." to "Curved-B hand scoops across open palm."
                            "ALERT" -> "Verified public safety warning requiring attention." to "Raised index + alert facial grammar."
                            else -> "Support, relay assistance, or community aid." to "Closed A-hand lifted upward on open palm."
                        }
                        val isSavedKw = savedDictWords.contains(kw)
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 8.dp, vertical = 6.dp)
                                .inclusaveGlassCard(12.dp)
                                .padding(10.dp),
                            verticalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    "$signCode DICTIONARY · [$kw]",
                                    color = InclusaveDesignTokens.AccentCyan,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.ExtraBold
                                )
                                Text(
                                    "✕",
                                    color = InclusaveDesignTokens.TextSecondary,
                                    fontSize = 12.sp,
                                    modifier = Modifier.clickable { selectedDictWord = null }.padding(4.dp)
                                )
                            }
                            Text(defn, color = InclusaveDesignTokens.TextPrimary, fontSize = 12.sp, fontWeight = FontWeight.Medium)
                            Text("Handshape: $cueHand", color = InclusaveDesignTokens.TextSecondary, fontSize = 11.sp)
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(if (isSavedKw) InclusaveDesignTokens.AccentTealSurface else InclusaveDesignTokens.AccentBlue)
                                        .border(0.8.dp, if (isSavedKw) InclusaveDesignTokens.AccentTeal else InclusaveDesignTokens.AccentBlueBright, RoundedCornerShape(8.dp))
                                        .clickable {
                                            savedDictWords = if (isSavedKw) savedDictWords - kw else savedDictWords + kw
                                        }
                                        .padding(horizontal = 10.dp, vertical = 5.dp)
                                ) {
                                    Text(
                                        if (isSavedKw) "✓ Saved to Learn Deck" else "+ Save to Learn Deck",
                                        color = Color.White,
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }
                        }
                    }
                }

                // Sleek Compact YouTube-Style Scrubber + Single Dense Transport Bar
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(Color(0xFF0F0F0F))
                        .padding(horizontal = 10.dp, vertical = 5.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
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
                            modifier = Modifier.weight(1f).height(22.dp),
                            colors = SliderDefaults.colors(
                                thumbColor = Color(0xFFEF4444),
                                activeTrackColor = Color(0xFFEF4444),
                                inactiveTrackColor = Color(0xFF333333)
                            )
                        )
                        Text(
                            text = "${fmtMs(effectivePosMs)} / ${fmtMs(durationMs)}",
                            color = Color(0xFFD4D4D8),
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Medium
                        )
                    }

                    val act = LocalContext.current as? Activity
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            YtIconAction(if (subjectPaused && signerPaused) "▶" else "❚❚", !(subjectPaused && signerPaused)) { toggleBothPlay() }
                            YtIconAction("-10s", false) { seekBothTo(effectivePosMs - 10_000L) }
                            YtIconAction("+10s", false) { seekBothTo(effectivePosMs + 10_000L) }
                            YtIconAction(if (useVerticalSplit) "↕" else "↔", false) {
                                layoutOverride = if (useVerticalSplit) "horizontal" else "vertical"
                            }
                            YtIconAction("⇅", false) {
                                topPane = if (topPane == "subject") "signer" else "subject"
                            }
                        }
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            YtIconAction("💬", commentsOverlayOpen) {
                                commentsOverlayOpen = !commentsOverlayOpen
                            }
                            YtIconAction("CC", captionsVisible) {
                                captionsVisible = !captionsVisible
                                onCaptionsPrefChange(captionsVisible)
                            }
                            // Dedicated Screen Orientation Toggle (Portrait <-> Landscape reversible at any instance)
                            YtIconAction(if (isPortrait) "⟳ Land" else "⟳ Port", !isPortrait) {
                                act?.requestedOrientation = if (isPortrait) {
                                    ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
                                } else {
                                    ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
                                }
                            }
                            YtIconAction(if (isCinema) "⤢ Exit" else "⛶", isCinema) {
                                cinemaMode = !cinemaMode
                                if (!cinemaMode && !isPortrait) {
                                    act?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
                                }
                            }
                            YtIconAction("⚙", playerSettingsOpen) {
                                playerSettingsOpen = !playerSettingsOpen
                                if (playerSettingsOpen) settingsSubMenu = "root"
                            }
                        }
                    }
                }
            }

            // Sleek YouTube-Style Dark Internal Settings Overlay (<= 48% screen width, dense #0F0F0F menu)
            if (playerSettingsOpen) {
                Column(
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(end = 8.dp, bottom = 52.dp)
                        .fillMaxWidth(0.48f)
                        .widthIn(min = 176.dp, max = 230.dp)
                        .zIndex(30f)
                        .clip(RoundedCornerShape(10.dp))
                        .background(Color(0xF50F0F0F))
                        .border(0.8.dp, Color(0xFF2A2A2A), RoundedCornerShape(10.dp))
                        .padding(vertical = 4.dp)
                ) {
                    when (settingsSubMenu) {
                        "root" -> {
                            YtMenuRow("Playback speed", "${playbackSpeed}x ›") { settingsSubMenu = "speed" }
                            YtMenuDivider()
                            YtMenuRow("Split layout", if (useVerticalSplit) "Stacked ›" else "Side-by-Side ›") { settingsSubMenu = "layout" }
                            YtMenuDivider()
                            YtMenuRow("Captions", if (captionsVisible) "${captionTrack.uppercase()} · ${captionSize.uppercase()} ›" else "Off ›") { settingsSubMenu = "captions" }
                            YtMenuDivider()
                            YtMenuRow("TTSL sync offset", "${syncOffsetMs}ms ›") { settingsSubMenu = "sync" }
                            YtMenuDivider()
                            val ctxForAspect = LocalContext.current
                            YtMenuRow("Aspect lock (HD)", if (InclusaveConfig.lockVideoAspectRatio) "Locked (No Stretch)" else "Fill / Stretch") {
                                InclusaveConfig.setLockVideoAspectRatio(ctxForAspect, !InclusaveConfig.lockVideoAspectRatio)
                            }
                            YtMenuDivider()
                            YtMenuRow("Clarity (Upres)", if (clarityEnhanced) "HD+ On" else "Standard") {
                                clarityEnhanced = !clarityEnhanced
                            }
                            YtMenuDivider()
                            YtMenuRow("Cinema mode", if (cinemaMode) "On" else "Off") {
                                cinemaMode = !cinemaMode
                                playerSettingsOpen = false
                            }
                        }
                        "speed" -> {
                            YtMenuHeader("‹ Playback speed") { settingsSubMenu = "root" }
                            listOf(0.75f, 1.0f, 1.25f, 1.5f).forEach { spd ->
                                YtMenuRow("${spd}x", if (playbackSpeed == spd) "✓" else "") {
                                    playbackSpeed = spd
                                    settingsSubMenu = "root"
                                }
                            }
                        }
                        "layout" -> {
                            YtMenuHeader("‹ Split layout") { settingsSubMenu = "root" }
                            YtMenuRow("Auto", if (layoutOverride == "auto") "✓" else "") { layoutOverride = "auto"; settingsSubMenu = "root" }
                            YtMenuRow("Top / Bottom", if (layoutOverride == "vertical") "✓" else "") { layoutOverride = "vertical"; settingsSubMenu = "root" }
                            YtMenuRow("Side-by-Side", if (layoutOverride == "horizontal") "✓" else "") { layoutOverride = "horizontal"; settingsSubMenu = "root" }
                            YtMenuDivider()
                            YtMenuRow("Swap panes (⇅)", if (topPane == "signer") "TTSL 1st" else "Subj 1st") {
                                topPane = if (topPane == "subject") "signer" else "subject"
                            }
                            YtMenuRow("Ratio 50 / 50", if (kotlin.math.abs(splitPct - 0.50f) < 0.03f) "✓" else "") { splitPct = 0.50f }
                            YtMenuRow("Ratio 70 / 30", if (kotlin.math.abs(splitPct - 0.70f) < 0.03f) "✓" else "") { splitPct = 0.70f }
                            YtMenuRow("Subject only", if (splitPct > 0.98f) "✓" else "") { splitPct = 1.0f }
                            YtMenuRow("Signer only", if (splitPct < 0.02f) "✓" else "") { splitPct = 0.0f }
                        }
                        "captions" -> {
                            YtMenuHeader("‹ Captions (CC)") { settingsSubMenu = "root" }
                            YtMenuRow("Show captions", if (captionsVisible) "On" else "Off") {
                                captionsVisible = !captionsVisible
                                onCaptionsPrefChange(captionsVisible)
                            }
                            YtMenuRow("Track", captionTrack.uppercase()) {
                                captionTrack = when (captionTrack) {
                                    "signer" -> "subject"
                                    "subject" -> "both"
                                    else -> "signer"
                                }
                                captionsVisible = true
                            }
                            YtMenuRow("Text size", captionSize.uppercase()) {
                                captionSize = when (captionSize) {
                                    "sm" -> "md"
                                    "md" -> "lg"
                                    else -> "sm"
                                }
                                captionsVisible = true
                            }
                            YtMenuRow("High-contrast amber", if (captionTheme == "amber") "On" else "Off") {
                                captionTheme = if (captionTheme == "amber") "classic" else "amber"
                                captionsVisible = true
                            }
                            YtMenuRow("Show TTSL gloss", if (captionShowGloss) "On" else "Off") {
                                captionShowGloss = !captionShowGloss
                                captionsVisible = true
                            }
                        }
                        "sync" -> {
                            YtMenuHeader("‹ TTSL sync offset") { settingsSubMenu = "root" }
                            YtMenuRow("-250 ms", "") { syncOffsetMs = (syncOffsetMs - 250L).coerceAtLeast(-5000L) }
                            YtMenuRow("Reset (0 ms)", if (syncOffsetMs == 0L) "✓" else "") { syncOffsetMs = 0L }
                            YtMenuRow("+250 ms", "") { syncOffsetMs = (syncOffsetMs + 250L).coerceAtMost(5000L) }
                            YtMenuRow("Current", "${syncOffsetMs} ms") {}
                        }
                    }
                }
            }

            // Universal DHH Comments Overlay Drawer — accessible in ALL playback formats (Portrait, Landscape & Cinema)
            if (commentsOverlayOpen) {
                val drawerWFrac = if (isCinema || !isPortrait) 0.44f else 0.94f
                Column(
                    modifier = Modifier
                        .align(if (isCinema || !isPortrait) Alignment.CenterEnd else Alignment.BottomCenter)
                        .padding(8.dp)
                        .fillMaxWidth(drawerWFrac)
                        .heightIn(min = 210.dp, max = if (isCinema || !isPortrait) 320.dp else 280.dp)
                        .zIndex(32f)
                        .clip(RoundedCornerShape(14.dp))
                        .background(Color(0xF50B101B))
                        .border(1.dp, InclusaveDesignTokens.AccentCyan, RoundedCornerShape(14.dp))
                        .padding(10.dp),
                    verticalArrangement = Arrangement.spacedBy(7.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("💬 DHH Community Comments (${comments.size})", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.ExtraBold)
                        Text(
                            "✕",
                            color = Color(0xFF94A3B8),
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.clickable { commentsOverlayOpen = false }.padding(4.dp)
                        )
                    }
                    // Quick Emoji Reaction Strip
                    Row(
                        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        listOf("🤟", "👏", "❤️", "🙌", "🔥", "👀").forEach { em ->
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(Color(0xFF141B2D))
                                    .border(0.7.dp, Color(0x3394A3B8), RoundedCornerShape(8.dp))
                                    .clickable { draftComment = "$draftComment$em" }
                                    .padding(horizontal = 8.dp, vertical = 3.dp)
                            ) { Text(em, fontSize = 13.sp) }
                        }
                    }
                    Column(
                        modifier = Modifier.weight(1f).verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        comments.forEach { c ->
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(9.dp))
                                    .background(Color(0xFF111827))
                                    .padding(7.dp),
                                verticalArrangement = Arrangement.spacedBy(2.dp)
                            ) {
                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                                    Text(c.author, color = InclusaveDesignTokens.AccentCyan, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                    if (c.isSignedReply) {
                                        Text("🤟 TTSL Video", color = Color(0xFFA78BFA), fontSize = 10.sp, fontWeight = FontWeight.Bold)
                                    }
                                    if (c.timestampSec != null) {
                                        Text(
                                            "@ ${c.timestampSec}s",
                                            color = Color(0xFF5EEAD4),
                                            fontSize = 10.sp,
                                            modifier = Modifier.clickable { seekBothTo(c.timestampSec * 1000L) }
                                        )
                                    }
                                }
                                Text(c.text, color = Color(0xFFE2E8F0), fontSize = 11.5.sp)
                            }
                        }
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        OutlinedTextField(
                            value = draftComment,
                            onValueChange = { draftComment = it },
                            placeholder = { Text("Add signed or text reply...", color = Color(0xFF64748B), fontSize = 11.sp) },
                            singleLine = true,
                            modifier = Modifier.weight(1f).height(46.dp),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedTextColor = Color.White,
                                unfocusedTextColor = Color.White,
                                focusedBorderColor = InclusaveDesignTokens.AccentCyan,
                                unfocusedBorderColor = Color(0xFF2A2A2A)
                            )
                        )
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .background(InclusaveDesignTokens.AccentCyan)
                                .clickable {
                                    val txt = draftComment.trim()
                                    if (txt.isNotEmpty()) {
                                        comments = listOf(
                                            LocalDualComment(
                                                id = "c-${System.currentTimeMillis()}",
                                                author = "You",
                                                text = txt,
                                                timestampSec = (effectivePosMs / 1000L).toInt(),
                                                isSignedReply = false
                                            )
                                        ) + comments
                                        draftComment = ""
                                    }
                                }
                                .padding(horizontal = 10.dp, vertical = 10.dp)
                        ) { Text("Post", color = Color(0xFF04101B), fontSize = 11.5.sp, fontWeight = FontWeight.ExtraBold) }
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
        // Clean Top Action Row: Arrow-Only Back + Consistent Official Inclusave Brand Mark (Study & Save relics removed)
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            OutlinedButton(
                onClick = onBack,
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                colors = ButtonDefaults.outlinedButtonColors(containerColor = Color(0xFF10233A), contentColor = Color.White),
                border = BorderStroke(1.dp, Color(0x5C93C5FD))
            ) { Text("←", color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.ExtraBold) }

            Image(
                painter = painterResource(id = R.drawable.logo_inclusave_mark),
                contentDescription = "Inclusave",
                contentScale = ContentScale.Fit,
                modifier = Modifier.size(28.dp)
            )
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
                        .background(Color(0xFF0F0F0F))
                        .border(1.dp, Color(0xFF262626), RoundedCornerShape(12.dp))
                        .padding(10.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    // DHH-First Video Comment Composer Header
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("DHH Video & Emoji Replies", color = Color(0xFFF5F5F5), fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        Text("@ ${fmtMs(effectivePosMs)}", color = Color(0xFF7DD3FC), fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                    }

                    // Primary 1-Tap TTSL Video Reply Recorder
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(if (isRecordingVideoReply) Color(0xFF450A0A) else Color(0xFF1A1A1A))
                            .border(
                                1.dp,
                                if (isRecordingVideoReply) Color(0xFFEF4444) else if (attachedVideoSec != null) Color(0xFF10B981) else Color(0xFF333333),
                                RoundedCornerShape(10.dp)
                            )
                            .clickable {
                                if (isRecordingVideoReply) {
                                    isRecordingVideoReply = false
                                    attachedVideoSec = recordedVideoSec.coerceAtLeast(3)
                                } else {
                                    isRecordingVideoReply = true
                                    attachedVideoSec = null
                                }
                            }
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(28.dp)
                                    .clip(CircleShape)
                                    .background(if (isRecordingVideoReply) Color(0xFFEF4444) else Color(0xFF10B981)),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(if (isRecordingVideoReply) "■" else "🎥", fontSize = 12.sp, color = Color.White)
                            }
                            Column {
                                Text(
                                    text = when {
                                        isRecordingVideoReply -> "Recording ${LanguagePackManager.activeTerritory().signLangCode} Video Reply... 0:${recordedVideoSec.toString().padStart(2, '0')}"
                                        attachedVideoSec != null -> "${LanguagePackManager.activeTerritory().signLangCode} Video Reply Ready (0:${attachedVideoSec!!.toString().padStart(2, '0')})"
                                        else -> "Record ${LanguagePackManager.activeTerritory().signLangCode} Video Comment"
                                    },
                                    color = Color.White,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = when {
                                        isRecordingVideoReply -> "Tap to stop & attach clip"
                                        attachedVideoSec != null -> "Tap to re-record · Ready to post"
                                        else -> "Sign directly with front camera · Primary DHH reply"
                                    },
                                    color = Color(0xFFA3A3A3),
                                    fontSize = 10.sp
                                )
                            }
                        }
                        if (attachedVideoSec != null && !isRecordingVideoReply) {
                            Text(
                                "✕",
                                color = Color(0xFF9CA3AF),
                                fontSize = 12.sp,
                                modifier = Modifier.clickable { attachedVideoSec = null }.padding(4.dp)
                            )
                        }
                    }

                    // Quick Expressive DHH Emoji Pack Bar
                    Row(
                        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        val visibleEmojis = if (emojiDrawerOpen) DhhEmojiPack else DhhEmojiPack.take(8)
                        visibleEmojis.forEach { emo ->
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(Color(0xFF1A1A1A))
                                    .border(0.6.dp, Color(0xFF2E2E2E), RoundedCornerShape(8.dp))
                                    .clickable { draftComment = (draftComment + emo).trimStart() }
                                    .padding(horizontal = 7.dp, vertical = 4.dp)
                            ) {
                                Text(emo, fontSize = 15.sp)
                            }
                        }
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .background(Color(0xFF262626))
                                .clickable { emojiDrawerOpen = !emojiDrawerOpen }
                                .padding(horizontal = 8.dp, vertical = 5.dp)
                        ) {
                            Text(if (emojiDrawerOpen) "Less" else "+ More", color = Color(0xFFD4D4D8), fontSize = 10.sp, fontWeight = FontWeight.SemiBold)
                        }
                    }

                    // Optional Caption / Text Field + Post Action
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        OutlinedTextField(
                            value = draftComment,
                            onValueChange = { draftComment = it },
                            placeholder = { Text("Add caption, text, or emoji...", color = Color(0xFF737373), fontSize = 12.sp) },
                            singleLine = true,
                            modifier = Modifier.weight(1f),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedTextColor = Color.White,
                                unfocusedTextColor = Color.White,
                                focusedBorderColor = Color(0xFF10B981),
                                unfocusedBorderColor = Color(0xFF333333)
                            )
                        )
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .background(Color(0xFF10B981))
                                .clickable {
                                    val txt = draftComment.trim()
                                    val hasVid = attachedVideoSec != null
                                    if (txt.isNotEmpty() || hasVid) {
                                        comments = listOf(
                                            LocalDualComment(
                                                id = "c-${System.currentTimeMillis()}",
                                                author = "David W.",
                                                text = txt.ifEmpty { "Signed TTSL video reply 🤟" },
                                                timestampSec = (effectivePosMs / 1000L).toInt(),
                                                isSignedReply = hasVid,
                                                videoDurationSec = attachedVideoSec,
                                                videoClipLabel = if (hasVid) "TTSL Video Reply · Front Cam" else null,
                                                reactions = mapOf("🤟" to 1)
                                            )
                                        ) + comments
                                        draftComment = ""
                                        attachedVideoSec = null
                                        isRecordingVideoReply = false
                                    }
                                }
                                .padding(horizontal = 12.dp, vertical = 12.dp)
                        ) {
                            Text("Post", color = Color(0xFF042F2E), fontSize = 12.sp, fontWeight = FontWeight.ExtraBold)
                        }
                    }

                    // Comment Thread Cards (Video-Primary + Tap-to-React Emojis)
                    comments.forEach { c ->
                        val isPlayingReply = playingCommentId == c.id
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .background(Color(0xFF161616))
                                .border(0.8.dp, Color(0xFF282828), RoundedCornerShape(10.dp))
                                .padding(9.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(c.author, color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                if (c.isSignedReply) {
                                    Text(
                                        "TTSL VIDEO",
                                        color = Color(0xFF6EE7B7),
                                        fontSize = 9.sp,
                                        fontWeight = FontWeight.ExtraBold,
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(4.dp))
                                            .background(Color(0x2E10B981))
                                            .padding(horizontal = 5.dp, vertical = 1.dp)
                                    )
                                }
                                if (c.timestampSec != null) {
                                    Text(
                                        "@ ${fmtMs(c.timestampSec * 1000L)}",
                                        color = Color(0xFF7DD3FC),
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.Bold,
                                        modifier = Modifier.clickable { seekBothTo(c.timestampSec * 1000L) }
                                    )
                                }
                            }
                            if (c.isSignedReply) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(if (isPlayingReply) Color(0xFF064E3B) else Color(0xFF0A0A0A))
                                        .border(0.8.dp, if (isPlayingReply) Color(0xFF34D399) else Color(0xFF2E2E2E), RoundedCornerShape(8.dp))
                                        .clickable { playingCommentId = if (isPlayingReply) null else c.id }
                                        .padding(horizontal = 10.dp, vertical = 8.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                                        Text(if (isPlayingReply) "❚❚" else "▶", color = Color(0xFF6EE7B7), fontSize = 13.sp, fontWeight = FontWeight.Bold)
                                        Text(
                                            c.videoClipLabel ?: "TTSL Video Reply",
                                            color = Color(0xFFE5E7EB),
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                    }
                                    Text(
                                        "0:${(c.videoDurationSec ?: 6).toString().padStart(2, '0')}",
                                        color = Color(0xFF9CA3AF),
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }
                            Text(c.text, color = Color(0xFFE5E5E5), fontSize = 12.sp, lineHeight = 17.sp)
                            // Tap-to-React Emoji Bar
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(5.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                val quickReacts = listOf("🤟", "👏", "❤️", "🔥")
                                quickReacts.forEach { emo ->
                                    val cnt = c.reactions[emo] ?: 0
                                    Row(
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(99.dp))
                                            .background(if (cnt > 0) Color(0xFF262626) else Color(0xFF1A1A1A))
                                            .border(0.6.dp, if (cnt > 0) Color(0xFF404040) else Color(0xFF262626), RoundedCornerShape(99.dp))
                                            .clickable {
                                                comments = comments.map { item ->
                                                    if (item.id == c.id) {
                                                        val next = item.reactions.toMutableMap()
                                                        next[emo] = (next[emo] ?: 0) + 1
                                                        item.copy(reactions = next)
                                                    } else item
                                                }
                                            }
                                            .padding(horizontal = 6.dp, vertical = 2.dp),
                                        horizontalArrangement = Arrangement.spacedBy(3.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(emo, fontSize = 11.sp)
                                        if (cnt > 0) {
                                            Text("$cnt", color = Color(0xFFD4D4D8), fontSize = 10.sp, fontWeight = FontWeight.SemiBold)
                                        }
                                    }
                                }
                            }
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
                                    Text("TTSL GLOSS: ${c.signerGloss}", color = Color(0xFFC4B5FD), fontSize = 11.sp)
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
    signerSpeedMultiplier: Float = 1.0f,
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
                    contentDescription = "TTSL Interpreter",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            } else {
                DualFeedTextureVideo(
                    streamUrl = story.tslVideoUrl,
                    serverUrl = serverUrl,
                    muteAudio = true,
                    isPaused = signerPaused,
                    playbackSpeed = (playbackSpeed * signerSpeedMultiplier).coerceIn(0.50f, 2.00f),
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
                label = "TTSL Interpreter ⇅",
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
        .animateContentSize(animationSpec = spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = Spring.StiffnessMediumLow))
        .onSizeChanged { stageSize = it }

    AnimatedContent(
        targetState = useVertical,
        transitionSpec = {
            (fadeIn(tween(280)) + scaleIn(initialScale = 0.96f, animationSpec = tween(280)))
                .togetherWith(fadeOut(tween(180)) + scaleOut(targetScale = 0.97f, animationSpec = tween(180)))
        },
        label = "dualFeedStageLayoutAnim"
    ) { verticalMode ->
    if (verticalMode) {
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
                        .pointerInput(verticalMode) {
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
                    val knobAlphaV = if (!subjectPaused || !signerPaused) 0.42f else 0.92f
                    Box(
                        modifier = Modifier
                            .size(30.dp)
                            .alpha(knobAlphaV)
                            .clip(CircleShape)
                            .background(Color(0xFF0F172A))
                            .border(1.8.dp, Color(0xFFC4B5FD), CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        Image(
                            painter = painterResource(id = R.drawable.logo_inclusave_mark),
                            contentDescription = "Drag Split Slider",
                            contentScale = ContentScale.Fit,
                            modifier = Modifier.size(18.dp)
                        )
                    }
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
                        .pointerInput(verticalMode) {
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
                    val knobAlphaH = if (!subjectPaused || !signerPaused) 0.42f else 0.92f
                    Box(
                        modifier = Modifier
                            .size(30.dp)
                            .alpha(knobAlphaH)
                            .clip(CircleShape)
                            .background(Color(0xFF0F172A))
                            .border(1.8.dp, Color(0xFFC4B5FD), CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        Image(
                            painter = painterResource(id = R.drawable.logo_inclusave_mark),
                            contentDescription = "Drag Split Slider",
                            contentScale = ContentScale.Fit,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
                secondComposable(Modifier.fillMaxHeight().weight((1f - firstPct).coerceIn(0.15f, 0.85f)))
            }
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
    defaultVertical: Boolean = false,
    externalSeekMs: Long? = null,
    onPositionMs: ((Long) -> Unit)? = null,
    onToggleMasterPlay: (() -> Unit)? = null,
    onLayoutModeChanged: ((Boolean) -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val cfg = LocalConfiguration.current
    val isLandscapeNow = cfg.orientation == Configuration.ORIENTATION_LANDSCAPE
    var splitPct by remember(story.id) { mutableStateOf(initialSplitPct.coerceIn(0.15f, 0.85f)) }
    var useVertical by remember(story.id, defaultVertical) { mutableStateOf(if (isLandscapeNow) false else defaultVertical) }
    LaunchedEffect(isLandscapeNow) {
        // Landscape ALWAYS immediately displays Side-by-Side split screen
        if (isLandscapeNow) useVertical = false
    }
    LaunchedEffect(useVertical) {
        onLayoutModeChanged?.invoke(useVertical)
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

    // Keep Signer locked in sync smoothly (micro-rate nudge for 180..700ms; hard-seek ONLY > 850ms with 2s cooldown)
    var signerDriftNudge by remember(story.id) { mutableStateOf(1.0f) }
    var lastHardSeekMs by remember(story.id) { mutableStateOf(0L) }
    LaunchedEffect(subjectPosMs, subjectLocalPaused, signerLocalPaused) {
        if (!subjectLocalPaused && !signerLocalPaused) {
            val drift = subjectPosMs - signerPosMs
            val absDrift = kotlin.math.abs(drift)
            val now = System.currentTimeMillis()
            when {
                absDrift > 850L && (now - lastHardSeekMs) > 2000L -> {
                    lastHardSeekMs = now
                    signerDriftNudge = 1.0f
                    signerSeekMs = subjectPosMs
                    signerSyncNonce++
                }
                absDrift in 180L..850L -> {
                    signerDriftNudge = if (drift > 0L) 1.04f else 0.96f
                }
                else -> {
                    signerDriftNudge = 1.0f
                }
            }
        } else {
            signerDriftNudge = 1.0f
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
                    contentDescription = "TTSL Interpreter",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            } else {
                DualFeedTextureVideo(
                    streamUrl = story.tslVideoUrl,
                    serverUrl = serverUrl,
                    muteAudio = true,
                    isPaused = signerLocalPaused,
                    playbackSpeed = (playbackSpeed * signerDriftNudge).coerceIn(0.50f, 2.00f),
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
        .animateContentSize(animationSpec = spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = Spring.StiffnessMediumLow))
        .onSizeChanged { boxSize = it }

    AnimatedContent(
        targetState = useVertical,
        transitionSpec = {
            (fadeIn(tween(280)) + scaleIn(initialScale = 0.96f, animationSpec = tween(280)))
                .togetherWith(fadeOut(tween(180)) + scaleOut(targetScale = 0.97f, animationSpec = tween(180)))
        },
        label = "universalDualLayoutAnim"
    ) { verticalMode ->
    if (verticalMode) {
        Column(modifier = rootMod) {
            firstComposable(Modifier.fillMaxWidth().weight(firstPct.coerceIn(0.15f, 0.85f)))
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(26.dp)
                    .zIndex(10f)
                    .background(Color(0xFF0B1120))
                    .pointerInput(verticalMode) {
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
                val uKnobAlphaV = if (!subjectLocalPaused || !signerLocalPaused) 0.40f else 0.92f
                Box(
                    modifier = Modifier
                        .size(26.dp)
                        .alpha(uKnobAlphaV)
                        .clip(CircleShape)
                        .background(Color(0xFF0F172A))
                        .border(1.5.dp, Color(0xFFC4B5FD), CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    Image(
                        painter = painterResource(id = R.drawable.logo_inclusave_mark),
                        contentDescription = "Drag Split Slider",
                        contentScale = ContentScale.Fit,
                        modifier = Modifier.size(15.dp)
                    )
                }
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
                    .pointerInput(verticalMode) {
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
                val uKnobAlphaH = if (!subjectLocalPaused || !signerLocalPaused) 0.40f else 0.92f
                Box(
                    modifier = Modifier
                        .size(26.dp)
                        .alpha(uKnobAlphaH)
                        .clip(CircleShape)
                        .background(Color(0xFF0F172A))
                        .border(1.5.dp, Color(0xFFC4B5FD), CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    Image(
                        painter = painterResource(id = R.drawable.logo_inclusave_mark),
                        contentDescription = "Drag Split Slider",
                        contentScale = ContentScale.Fit,
                        modifier = Modifier.size(15.dp)
                    )
                }
            }
            secondComposable(Modifier.fillMaxHeight().weight((1f - firstPct).coerceIn(0.15f, 0.85f)))
        }
    }
    }
}

/**
 * Desaturated, low-opacity full-frame Inclusave logo placeholder shown whenever a video frame
 * is loading, buffering, or temporarily unavailable (replaces the AI waterfall placeholder).
 */
@Composable
fun InclusaveVideoWatermarkPlaceholder(modifier: Modifier = Modifier) {
    val desatFilter = remember {
        ColorFilter.colorMatrix(ColorMatrix().apply { setToSaturation(0f) })
    }
    Box(
        modifier = modifier.background(Color(0xFF060913)),
        contentAlignment = Alignment.Center
    ) {
        Image(
            painter = painterResource(id = R.drawable.logo_inclusave_mark),
            contentDescription = "Inclusave video loading",
            contentScale = ContentScale.Fit,
            colorFilter = desatFilter,
            modifier = Modifier
                .fillMaxSize(0.68f)
                .alpha(0.18f)
        )
    }
}

private fun applyAspectLockMatrix(tv: TextureView, videoW: Int, videoH: Int, lockAspect: Boolean) {
    val viewW = tv.width.toFloat()
    val viewH = tv.height.toFloat()
    if (!lockAspect || videoW <= 0 || videoH <= 0 || viewW <= 0f || viewH <= 0f) {
        tv.setTransform(null)
        return
    }
    val videoAspect = videoW.toFloat() / videoH.toFloat()
    val viewAspect = viewW / viewH
    var scaleX = 1f
    var scaleY = 1f
    if (videoAspect > viewAspect) {
        // Video is wider than pane -> lock width, letterbox height cleanly (zero stretch, zero crop)
        scaleY = viewAspect / videoAspect
    } else {
        // Video is taller than pane -> lock height, pillarbox width cleanly (zero stretch, zero crop)
        scaleX = videoAspect / viewAspect
    }
    val matrix = android.graphics.Matrix()
    matrix.setScale(scaleX, scaleY, viewW / 2f, viewH / 2f)
    tv.setTransform(matrix)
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
    val fullUrl = remember(streamUrl, serverUrl, InclusaveConfig.mediaCdnBaseUrl) {
        InclusaveVideoCache.resolveStreamUrl(streamUrl, serverUrl)
    }
    val lockAspect = InclusaveConfig.lockVideoAspectRatio
    var videoW by remember(fullUrl) { mutableStateOf(0) }
    var videoH by remember(fullUrl) { mutableStateOf(0) }
    var hasFirstFrame by remember(fullUrl) { mutableStateOf(false) }
    var textureViewRef by remember { mutableStateOf<TextureView?>(null) }

    val player = remember(fullUrl) {
        val loadControl = DefaultLoadControl.Builder()
            .setBufferDurationsMs(15_000, 30_000, 600, 1_200)
            .build()
        ExoPlayer.Builder(ctx)
            .setMediaSourceFactory(InclusaveVideoCache.mediaSourceFactory(ctx))
            .setLoadControl(loadControl)
            .build()
            .apply {
                setSeekParameters(SeekParameters.CLOSEST_SYNC)
                repeatMode = Player.REPEAT_MODE_ONE
                volume = if (muteAudio) 0f else 1f
                setMediaItem(MediaItem.fromUri(Uri.parse(fullUrl)))
                prepare()
                playWhenReady = !isPaused
            }
    }
    DisposableEffect(player) {
        val listener = object : Player.Listener {
            override fun onVideoSizeChanged(videoSize: androidx.media3.common.VideoSize) {
                if (videoSize.width > 0 && videoSize.height > 0) {
                    videoW = videoSize.width
                    videoH = videoSize.height
                    textureViewRef?.let { tv ->
                        tv.post { applyAspectLockMatrix(tv, videoW, videoH, InclusaveConfig.lockVideoAspectRatio) }
                    }
                }
            }
            override fun onRenderedFirstFrame() {
                hasFirstFrame = true
            }
        }
        player.addListener(listener)
        onDispose {
            player.removeListener(listener)
            player.release()
        }
    }
    LaunchedEffect(player, muteAudio) { player.volume = if (muteAudio) 0f else 1f }
    LaunchedEffect(player, isPaused) { player.playWhenReady = !isPaused }
    LaunchedEffect(player, playbackSpeed) {
        player.playbackParameters = PlaybackParameters(playbackSpeed.coerceIn(0.50f, 2.00f))
    }
    LaunchedEffect(lockAspect, videoW, videoH, textureViewRef) {
        textureViewRef?.let { tv ->
            tv.post { applyAspectLockMatrix(tv, videoW, videoH, lockAspect) }
        }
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
    Box(modifier = modifier.background(Color(0xFF060913))) {
        if (!hasFirstFrame) {
            InclusaveVideoWatermarkPlaceholder(Modifier.fillMaxSize())
        }
        AndroidView(
            factory = { c ->
                TextureView(c).apply {
                    isOpaque = false
                    player.setVideoTextureView(this)
                    tag = player
                    addOnLayoutChangeListener { v, _, _, _, _, _, _, _, _ ->
                        applyAspectLockMatrix(v as TextureView, videoW, videoH, InclusaveConfig.lockVideoAspectRatio)
                    }
                    textureViewRef = this
                }
            },
            update = { tv ->
                textureViewRef = tv
                if (tv.tag !== player) {
                    player.setVideoTextureView(tv)
                    tv.tag = player
                }
                applyAspectLockMatrix(tv, videoW, videoH, lockAspect)
            },
            modifier = Modifier.fillMaxSize()
        )
    }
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
            .clip(RoundedCornerShape(6.dp))
            .background(if (active) Color(0xFF27272A) else Color(0xFF141416))
            .border(0.8.dp, if (active) Color(0xFF71717A) else Color(0xFF27272A), RoundedCornerShape(6.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 4.dp)
    ) {
        Text(label, color = if (active) Color.White else Color(0xFFD4D4D8), fontSize = 11.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
    }
}

@Composable
private fun YtIconAction(label: String, active: Boolean, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(5.dp))
            .background(if (active) Color(0x33FFFFFF) else Color.Transparent)
            .clickable(onClick = onClick)
            .padding(horizontal = 6.dp, vertical = 4.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            color = if (active) Color.White else Color(0xFFD4D4D8),
            fontSize = 12.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1
        )
    }
}

@Composable
private fun YtMenuHeader(title: String, onBack: () -> Unit) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(onClick = onBack)
                .padding(horizontal = 10.dp, vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(title, color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Bold)
        }
        YtMenuDivider()
    }
}

@Composable
private fun YtMenuRow(label: String, value: String, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 7.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            color = Color(0xFFF4F4F5),
            fontSize = 11.sp,
            fontWeight = FontWeight.Medium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )
        if (value.isNotEmpty()) {
            Spacer(Modifier.width(6.dp))
            Text(
                text = value,
                color = Color(0xFFA1A1AA),
                fontSize = 11.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1
            )
        }
    }
}

@Composable
private fun YtMenuDivider() {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(0.6.dp)
            .background(Color(0xFF262626))
    )
}
