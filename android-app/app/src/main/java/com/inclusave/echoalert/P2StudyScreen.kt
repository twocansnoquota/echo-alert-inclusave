package com.inclusave.echoalert

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Repeat
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties

data class P2KeywordItem(
    val word: String,
    val gloss: String,
    val meaning: String,
    val handshape: String,
    val startSec: Double,
    val endSec: Double,
    val thumbRes: Int
)

@Composable
fun P2StudyScreen(
    story: NewsStory,
    serverUrl: String,
    hasActiveAlert: Boolean,
    savedLearningKeys: Set<String>,
    onToggleSaveSegment: (String) -> Unit,
    onBack: () -> Unit,
    onOpenAlerts: () -> Unit,
    onOpenSos: () -> Unit,
    onOpenSaved: () -> Unit,
    onOpenSettings: () -> Unit
) {
    // Grafted top-level Learn Mode: "study" (v3 TTSL Study Mode) | "campaigns" (Build TTSL Together 12-Step Workflow)
    var learnMode by remember { mutableStateOf("study") }

    if (learnMode == "campaigns") {
        Column(modifier = Modifier.fillMaxSize().background(Color(0xFF0B101B))) {
            Box(Modifier.weight(1f).fillMaxWidth()) {
                BuildTtslCampaignsScreen(
                    onBack = { learnMode = "study" },
                    onOpenLearn = { learnMode = "study" }
                )
            }
            PrimaryBottomBarWithHamburger(
                selectedTab = "Learn",
                hasActiveAlert = hasActiveAlert,
                hasLiveWatch = false,
                focusDimmed = false,
                isLandscape = false,
                fullLandscapeNav = false,
                showLabels = EchoStyle.navLabels,
                alertsTrayOpen = false,
                savedCount = savedLearningKeys.size,
                onSelectTab = { tab ->
                    when (tab) {
                        "Home" -> onBack()
                        "Alerts" -> onOpenAlerts()
                        "Learn" -> learnMode = "study"
                    }
                },
                onDoubleTapAlerts = onOpenAlerts,
                onOpenSos = onOpenSos,
                onOpenSaved = onOpenSaved,
                onOpenSettings = onOpenSettings,
                onOpenHamburger = onOpenSettings
            )
        }
        return
    }

    val cues = remember(story.id, story.syncManifest) {
        story.syncManifest?.cues?.takeIf { it.isNotEmpty() } ?: listOf(
            SyncCue(
                cueId = "C_001",
                subjectStart = 0.0,
                subjectEnd = 4.2,
                signerStart = 0.0,
                signerEnd = 4.2,
                subjectCaption = story.headline,
                signerCaption = story.summary,
                signerGloss = "NEW SCHOOL OPEN DEAF",
                signActivityScore = 0.95,
                provenance = "DEAF_PANEL_VERIFIED",
                signedVerified = true
            )
        )
    }

    val signLang = story.syncManifest?.signLanguage ?: "TTSL"
    var segIdx by remember(story.id) { mutableStateOf(0) }
    var focusMode by remember(story.id) { mutableStateOf("sign") } // together | sign | news
    var selectedKwIdx by remember(story.id, segIdx) { mutableStateOf<Int?>(null) }
    var isPlaying by remember(story.id) { mutableStateOf(false) }
    var isPaused by remember(story.id) { mutableStateOf(true) }
    var slowSpeed by remember(story.id) { mutableStateOf(true) }
    var loopOn by remember(story.id) { mutableStateOf(true) }
    var ccOn by remember(story.id) { mutableStateOf(true) }
    var sliderFrac by remember(story.id) { mutableStateOf(0.36f) }

    val activeCue = cues[segIdx.coerceIn(0, cues.lastIndex)]
    val keywords = remember(story.id, segIdx) {
        listOf(
            P2KeywordItem("NEW", "NEW", "Recently opened or newly built.", "Curved-B hand scoops across open palm", 0.0, 0.56, R.drawable.p2_kw_new),
            P2KeywordItem("SCHOOL", "SCHOOL", "Place of learning.", "Flat B-hands clap lightly twice", 0.48, 1.08, R.drawable.p2_kw_school),
            P2KeywordItem("OPEN", "OPEN", "Officially opens its doors.", "Paired B-hands part outward symmetrically", 0.96, 1.56, R.drawable.p2_kw_open),
            P2KeywordItem("DEAF", "DEAF", "Deaf community & cultural identity.", "Index touches ear then lower cheek", 1.44, 2.0, R.drawable.p2_kw_deaf)
        )
    }
    val activeKw = selectedKwIdx?.let { keywords.getOrNull(it) }
    val saveKey = "${story.id}:${activeCue.cueId}"
    val isSaved = savedLearningKeys.contains(saveKey)

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFF0B101B))
            .statusBarsPadding()
    ) {
        // 1. Clean Matte-Obsidian Learn Header (Matches v3 Right Phone + Grafted Campaigns Switcher)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(Color(0xFF0B101B))
                .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Icon(
                Icons.Default.ArrowBack,
                contentDescription = "Back",
                tint = Color(0xFFE2E8F0),
                modifier = Modifier.size(22.dp).clickable { onBack() }
            )
            Text(
                "Inclusave Learn",
                color = Color(0xFFF8FAFC),
                fontSize = 17.sp,
                fontWeight = FontWeight.SemiBold,
                letterSpacing = (-0.3).sp,
                modifier = Modifier.weight(1f)
            )
            // Compact Segmented Switcher: Study | Campaigns (Grafted into Learn!)
            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(99.dp))
                    .background(Color(0xFF141B2D))
                    .border(0.8.dp, Color(0x2894A3B8), RoundedCornerShape(99.dp))
                    .padding(2.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    Modifier
                        .clip(RoundedCornerShape(99.dp))
                        .background(Color(0xFF1E3A5F))
                        .padding(horizontal = 10.dp, vertical = 4.dp)
                ) {
                    Text("Study", color = Color(0xFF7DD3FC), fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                }
                Box(
                    Modifier
                        .clip(RoundedCornerShape(99.dp))
                        .clickable { learnMode = "campaigns" }
                        .padding(horizontal = 10.dp, vertical = 4.dp)
                ) {
                    Text("Campaigns", color = Color(0xFFC084FC), fontSize = 11.sp, fontWeight = FontWeight.Medium)
                }
            }
        }

        // 2. Scrollable Study Canvas
        LazyColumn(
            modifier = Modifier.weight(1f).fillMaxWidth(),
            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Unobstructed Split Video + Sleek Control Deck (Exact v3 Right Phone Match)
            item {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(Color(0xFF141B2D))
                        .border(0.8.dp, Color(0x2294A3B8), RoundedCornerShape(14.dp))
                ) {
                    val leftW = when (focusMode) {
                        "sign" -> 0.42f
                        "news" -> 0.62f
                        else -> 0.50f
                    }
                    UniversalDualVideoBox(
                        story = story,
                        serverUrl = serverUrl,
                        isPaused = isPaused,
                        playbackSpeed = if (slowSpeed) 0.7f else 1.0f,
                        initialSplitPct = leftW,
                        onToggleMasterPlay = { isPaused = !isPaused },
                        modifier = Modifier
                            .fillMaxWidth()
                            .aspectRatio(1.52f)
                    )

                    // Control Deck
                    Column(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        // Full-width scrubber with crisp white thumb knob
                        Box(
                            modifier = Modifier.fillMaxWidth().height(16.dp),
                            contentAlignment = Alignment.CenterStart
                        ) {
                            Box(Modifier.fillMaxWidth().height(3.dp).clip(RoundedCornerShape(99.dp)).background(Color(0xFF2B3A55)))
                            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                Box(Modifier.fillMaxWidth(sliderFrac).height(3.dp).clip(RoundedCornerShape(99.dp)).background(Color(0xFF94A3B8)))
                                Box(Modifier.size(11.dp).clip(CircleShape).background(Color(0xFFF8FAFC)))
                            }
                        }

                        // Borderless Transport Row: Play, -5s, +5s, [0.7x], Loop, [CC]
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                                Icon(
                                    if (isPlaying && !isPaused) Icons.Default.Pause else Icons.Default.PlayArrow,
                                    contentDescription = "Play Pause",
                                    tint = Color(0xFFF8FAFC),
                                    modifier = Modifier.size(24.dp).clickable { isPaused = !isPaused }
                                )
                                CircularSeekIcon(
                                    forward = false,
                                    tint = Color(0xFFCBD5E1),
                                    modifier = Modifier.size(24.dp).clickable { sliderFrac = (sliderFrac - 0.12f).coerceIn(0.05f, 0.95f) }
                                )
                                CircularSeekIcon(
                                    forward = true,
                                    tint = Color(0xFFCBD5E1),
                                    modifier = Modifier.size(24.dp).clickable { sliderFrac = (sliderFrac + 0.12f).coerceIn(0.05f, 0.95f) }
                                )
                            }
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(99.dp))
                                        .background(if (slowSpeed) Color(0xFF1E293B) else Color.Transparent)
                                        .border(0.8.dp, if (slowSpeed) Color(0x5538BDF8) else Color(0x3894A3B8), RoundedCornerShape(99.dp))
                                        .clickable { slowSpeed = !slowSpeed }
                                        .padding(horizontal = 10.dp, vertical = 3.dp)
                                ) {
                                    Text(if (slowSpeed) "0.7×" else "1.0×", color = Color(0xFFE2E8F0), fontSize = 11.5.sp, fontWeight = FontWeight.Medium)
                                }
                                Icon(
                                    Icons.Default.Repeat,
                                    contentDescription = "Loop",
                                    tint = if (loopOn) Color(0xFF38BDF8) else Color(0xFF94A3B8),
                                    modifier = Modifier.size(20.dp).clickable { loopOn = !loopOn }
                                )
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(4.dp))
                                        .border(1.2.dp, if (ccOn) Color(0xFFCBD5E1) else Color(0xFF64748B), RoundedCornerShape(4.dp))
                                        .clickable { ccOn = !ccOn }
                                        .padding(horizontal = 5.dp, vertical = 1.5.dp)
                                ) {
                                    Text("CC", color = if (ccOn) Color(0xFFE2E8F0) else Color(0xFF64748B), fontSize = 9.5.sp, fontWeight = FontWeight.Bold)
                                }
                            }
                        }

                        // 3-Segment Focus Selector (Together | Sign Focus | News)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(99.dp))
                                .background(Color(0xFF1B253A))
                                .padding(3.dp),
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            listOf("together" to "Together", "sign" to "Sign Focus", "news" to "News").forEach { (key, label) ->
                                val active = focusMode == key
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .clip(RoundedCornerShape(99.dp))
                                        .background(if (active) Color(0xFF60A5FA) else Color.Transparent)
                                        .clickable { focusMode = key }
                                        .padding(vertical = 7.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        label,
                                        color = if (active) Color(0xFF0B101B) else Color(0xFFCBD5E1),
                                        fontSize = 12.sp,
                                        fontWeight = if (active) FontWeight.SemiBold else FontWeight.Medium
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Learn This Segment Card (Exact v3 Right Phone Match)
            item {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .background(Color(0xFF141B2D))
                        .border(0.8.dp, Color(0x2294A3B8), RoundedCornerShape(16.dp))
                        .padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text("Learn This Segment", color = Color(0xFFF8FAFC), fontSize = 15.5.sp, fontWeight = FontWeight.SemiBold, letterSpacing = (-0.2).sp)
                        Text(
                            if (isSaved) "★ Saved" else "☆ Save",
                            color = if (isSaved) Color(0xFF5EEAD4) else Color(0xFF94A3B8),
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium,
                            modifier = Modifier.clickable { onToggleSaveSegment(saveKey) }
                        )
                    }
                    Text(
                        activeCue.subjectCaption,
                        color = Color(0xFFCBD5E1),
                        fontSize = 13.sp,
                        lineHeight = 18.sp
                    )
                    // Teal-Slate TTSL Gloss Chips
                    Row(horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                        keywords.forEachIndexed { idx, kw ->
                            val sel = selectedKwIdx == idx
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(99.dp))
                                    .background(if (sel) Color(0xFF0E7490) else Color(0xFF1E3A4A))
                                    .clickable { selectedKwIdx = if (sel) null else idx }
                                    .padding(horizontal = 10.dp, vertical = 4.dp)
                            ) {
                                Text(kw.gloss, color = Color(0xFFE0F2FE), fontSize = 10.5.sp, fontWeight = FontWeight.SemiBold, letterSpacing = 0.4.sp)
                            }
                        }
                    }

                    if (activeKw != null) {
                        Column(
                            Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(11.dp))
                                .background(Color(0xFF1B253A))
                                .padding(10.dp),
                            verticalArrangement = Arrangement.spacedBy(3.dp)
                        ) {
                            Text("${activeKw.gloss} · $signLang Sign Note", color = Color(0xFF5EEAD4), fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold)
                            Text(activeKw.meaning, color = Color(0xFFF8FAFC), fontSize = 12.5.sp)
                            Text(activeKw.handshape, color = Color(0xFF94A3B8), fontSize = 11.5.sp)
                        }
                    }

                    Text("Key Signs · Tap frame to inspect enlarged", color = Color(0xFFF8FAFC), fontSize = 13.5.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(top = 2.dp))
                    var popoutKwIdx by remember(story.id) { mutableStateOf<Int?>(null) }
                    var popoutSlowMo by remember { mutableStateOf(false) }

                    // Complementary Luminous Electric Cyan-Teal 3D Beveled Rim (mirrors Build TTSL purple glass aesthetic in Learn-screen palette)
                    val keySignLuminousRim = remember {
                        Brush.linearGradient(
                            listOf(
                                Color(0xFFCCFBF1),
                                Color(0xFF22D3EE),
                                Color(0xFF0284C7),
                                Color(0xFF5EEAD4)
                            )
                        )
                    }
                    val keySignInnerHighlight = remember {
                        Brush.verticalGradient(
                            listOf(Color(0x55E0F2FE), Color.Transparent, Color(0x66064E63))
                        )
                    }

                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        keywords.forEachIndexed { idx, kw ->
                            val sel = selectedKwIdx == idx
                            Column(
                                modifier = Modifier
                                    .weight(1f)
                                    .clickable {
                                        selectedKwIdx = idx
                                        popoutKwIdx = idx
                                    },
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(5.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .aspectRatio(0.95f)
                                        .then(
                                            if (sel) {
                                                Modifier
                                                    .shadow(
                                                        elevation = 10.dp,
                                                        shape = RoundedCornerShape(12.dp),
                                                        ambientColor = Color(0xFF22D3EE),
                                                        spotColor = Color(0xFF06B6D4)
                                                    )
                                                    .clip(RoundedCornerShape(12.dp))
                                                    .border(2.4.dp, keySignLuminousRim, RoundedCornerShape(12.dp))
                                            } else {
                                                Modifier
                                                    .clip(RoundedCornerShape(12.dp))
                                                    .border(0.8.dp, Color(0x3394A3B8), RoundedCornerShape(12.dp))
                                            }
                                        )
                                ) {
                                    Image(
                                        painter = painterResource(id = kw.thumbRes),
                                        contentDescription = kw.gloss,
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier.fillMaxSize()
                                    )
                                    if (sel) {
                                        // Luminous beveled inner specular glow
                                        Box(
                                            modifier = Modifier
                                                .fillMaxSize()
                                                .padding(2.dp)
                                                .clip(RoundedCornerShape(10.dp))
                                                .border(0.8.dp, Color(0x88E0F2FE), RoundedCornerShape(10.dp))
                                                .background(keySignInnerHighlight)
                                        )
                                    }
                                    Box(
                                        modifier = Modifier
                                            .align(Alignment.TopEnd)
                                            .padding(4.dp)
                                            .clip(RoundedCornerShape(5.dp))
                                            .background(Color(0xB808111F))
                                            .padding(horizontal = 4.dp, vertical = 1.dp)
                                    ) {
                                        Text("⤢", color = if (sel) Color(0xFF67E8F9) else Color(0xFFCBD5E1), fontSize = 9.sp, fontWeight = FontWeight.Bold)
                                    }
                                }
                                Text(
                                    kw.gloss,
                                    color = if (sel) Color(0xFF67E8F9) else Color(0xFFCBD5E1),
                                    fontSize = 10.sp,
                                    fontWeight = if (sel) FontWeight.Bold else FontWeight.Medium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }

                    // Maximized Key Sign Inspection Popout Frame (enlarged for DHH sign articulation review)
                    val popKw = popoutKwIdx?.let { keywords.getOrNull(it) }
                    if (popKw != null) {
                        Dialog(
                            onDismissRequest = { popoutKwIdx = null },
                            properties = DialogProperties(usePlatformDefaultWidth = false)
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth(0.92f)
                                    .shadow(
                                        elevation = 22.dp,
                                        shape = RoundedCornerShape(22.dp),
                                        ambientColor = Color(0xFF22D3EE),
                                        spotColor = Color(0xFF06B6D4)
                                    )
                                    .clip(RoundedCornerShape(22.dp))
                                    .background(
                                        Brush.verticalGradient(
                                            listOf(Color(0xFF0D2238), Color(0xFF091322), Color(0xFF060B14))
                                        )
                                    )
                                    .border(2.5.dp, keySignLuminousRim, RoundedCornerShape(22.dp))
                                    .padding(14.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Row(
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            popKw.gloss,
                                            color = Color.White,
                                            fontSize = 20.sp,
                                            fontWeight = FontWeight.ExtraBold,
                                            letterSpacing = (-0.3).sp
                                        )
                                        Box(
                                            modifier = Modifier
                                                .clip(RoundedCornerShape(99.dp))
                                                .background(Color(0xFF164E63))
                                                .border(0.8.dp, Color(0xFF67E8F9), RoundedCornerShape(99.dp))
                                                .padding(horizontal = 9.dp, vertical = 3.dp)
                                        ) {
                                            Text("$signLang KEY SIGN", color = Color(0xFFCFFAFE), fontSize = 10.sp, fontWeight = FontWeight.Bold)
                                        }
                                    }
                                    Box(
                                        modifier = Modifier
                                            .size(30.dp)
                                            .clip(CircleShape)
                                            .background(Color(0xFF141E30))
                                            .border(1.dp, Color(0x4467E8F9), CircleShape)
                                            .clickable { popoutKwIdx = null },
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text("✕", color = Color(0xFFE2E8F0), fontSize = 13.sp, fontWeight = FontWeight.Bold)
                                    }
                                }

                                // Enlarged Sign Action Inspection Frame with Luminous Beveled Rim
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(265.dp)
                                        .clip(RoundedCornerShape(16.dp))
                                        .background(Color(0xFF060B14))
                                        .border(2.dp, keySignLuminousRim, RoundedCornerShape(16.dp))
                                ) {
                                    Image(
                                        painter = painterResource(id = popKw.thumbRes),
                                        contentDescription = "${popKw.gloss} enlarged sign frame",
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier.fillMaxSize()
                                    )
                                    Box(
                                        modifier = Modifier
                                            .fillMaxSize()
                                            .background(
                                                Brush.verticalGradient(
                                                    listOf(Color(0x2867E8F9), Color.Transparent, Color(0x99060B14))
                                                )
                                            )
                                    )
                                    Row(
                                        modifier = Modifier
                                            .align(Alignment.BottomStart)
                                            .fillMaxWidth()
                                            .padding(10.dp),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .clip(RoundedCornerShape(8.dp))
                                                .background(if (popoutSlowMo) Color(0xFF0E7490) else Color(0xCC0B1120))
                                                .border(1.dp, Color(0x8867E8F9), RoundedCornerShape(8.dp))
                                                .clickable { popoutSlowMo = !popoutSlowMo }
                                                .padding(horizontal = 10.dp, vertical = 5.dp)
                                        ) {
                                            Text(
                                                if (popoutSlowMo) "● Inspect 0.5x Slow" else "Inspect 1.0x",
                                                color = Color(0xFFE0F2FE),
                                                fontSize = 11.sp,
                                                fontWeight = FontWeight.Bold
                                            )
                                        }
                                        Text(
                                            "${popKw.startSec}s – ${popKw.endSec}s",
                                            color = Color(0xFF99F6E4),
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                    }
                                }

                                // Articulation & Meaning Guide
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(Color(0xFF0D1726))
                                        .border(0.8.dp, Color(0x3322D3EE), RoundedCornerShape(12.dp))
                                        .padding(11.dp),
                                    verticalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Text("Meaning: ${popKw.meaning}", color = Color(0xFFF8FAFC), fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                                    Text("Handshape & Motion: ${popKw.handshape}", color = Color(0xFFCBD5E1), fontSize = 12.sp, lineHeight = 16.sp)
                                }

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .weight(1f)
                                            .clip(RoundedCornerShape(12.dp))
                                            .background(if (isSaved) Color(0xFF134E4A) else Color(0xFF0E7490))
                                            .border(1.dp, Color(0xFF5EEAD4), RoundedCornerShape(12.dp))
                                            .clickable { onToggleSaveSegment(saveKey) }
                                            .padding(vertical = 10.dp),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text(
                                            if (isSaved) "★ Saved to Deck" else "☆ Save Sign",
                                            color = Color.White,
                                            fontSize = 12.5.sp,
                                            fontWeight = FontWeight.Bold
                                        )
                                    }
                                    Box(
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(12.dp))
                                            .background(Color(0xFF141B2D))
                                            .border(1.dp, Color(0x4494A3B8), RoundedCornerShape(12.dp))
                                            .clickable { popoutKwIdx = null }
                                            .padding(horizontal = 18.dp, vertical = 10.dp),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text("Close", color = Color(0xFFE2E8F0), fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold)
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Build TTSL Together · Campaigns Official Luminous Banner Button (Image 1)
            item {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(20.dp))
                        .clickable { learnMode = "campaigns" }
                ) {
                    Image(
                        painter = painterResource(id = R.drawable.btn_build_ttsl_campaigns),
                        contentDescription = "Build TTSL Together · Campaigns — Record signs, vote on consensus & grow the TTSL Dictionary",
                        contentScale = ContentScale.FillWidth,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        }

        // 3. Unified Matte-Obsidian Bottom Navbar (Icon-Only by Default, Controlled by Settings)
        PrimaryBottomBarWithHamburger(
            selectedTab = "Learn",
            hasActiveAlert = hasActiveAlert,
            hasLiveWatch = false,
            focusDimmed = false,
            isLandscape = false,
            fullLandscapeNav = false,
            showLabels = EchoStyle.navLabels,
            alertsTrayOpen = false,
            savedCount = savedLearningKeys.size,
            onSelectTab = { tab ->
                when (tab) {
                    "Home" -> onBack()
                    "Alerts" -> onOpenAlerts()
                    "Learn" -> {}
                }
            },
            onDoubleTapAlerts = onOpenAlerts,
            onOpenSos = onOpenSos,
            onOpenSaved = onOpenSaved,
            onOpenSettings = onOpenSettings,
            onOpenHamburger = onOpenSettings
        )
    }
}
