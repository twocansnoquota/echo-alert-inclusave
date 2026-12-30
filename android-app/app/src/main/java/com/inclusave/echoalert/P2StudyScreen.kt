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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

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
    // Grafted top-level Learn Mode: "study" (v3 TSL Study Mode) | "campaigns" (Build TTSL Together 12-Step Workflow)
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
                showLabels = true,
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

    val signLang = story.syncManifest?.signLanguage ?: "TSL"
    var segIdx by remember(story.id) { mutableStateOf(0) }
    var focusMode by remember(story.id) { mutableStateOf("sign") } // together | sign | news
    var selectedKwIdx by remember(story.id, segIdx) { mutableStateOf<Int?>(null) }
    var isPlaying by remember(story.id) { mutableStateOf(true) }
    var isPaused by remember(story.id) { mutableStateOf(false) }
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
                    // Teal-Slate TSL Gloss Chips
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

                    Text("Key Signs", color = Color(0xFFF8FAFC), fontSize = 13.5.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(top = 2.dp))
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        keywords.forEachIndexed { idx, kw ->
                            val sel = selectedKwIdx == idx
                            Column(
                                modifier = Modifier
                                    .weight(1f)
                                    .clickable { selectedKwIdx = if (sel) null else idx },
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(5.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .aspectRatio(0.95f)
                                        .clip(RoundedCornerShape(10.dp))
                                        .border(if (sel) 1.5.dp else 0.7.dp, if (sel) Color(0xFF38BDF8) else Color(0x2894A3B8), RoundedCornerShape(10.dp))
                                ) {
                                    Image(
                                        painter = painterResource(id = kw.thumbRes),
                                        contentDescription = kw.gloss,
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier.fillMaxSize()
                                    )
                                }
                                Text(kw.gloss, color = Color(0xFFCBD5E1), fontSize = 10.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                        }
                    }
                }
            }

            // Grafted Build TTSL Together Campaign Banner inside Learn Activity
            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .background(Brush.horizontalGradient(listOf(Color(0xFF3B1A6E), Color(0xFF141B2D))))
                        .border(0.8.dp, Color(0x55A855F7), RoundedCornerShape(16.dp))
                        .clickable { learnMode = "campaigns" }
                        .padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        Text("COMMUNITY CAMPAIGNS · 12 STEPS", color = Color(0xFFD8B4FE), fontSize = 10.sp, fontWeight = FontWeight.SemiBold, letterSpacing = 0.6.sp)
                        Text("Build TTSL Together", color = Color(0xFFF8FAFC), fontSize = 15.5.sp, fontWeight = FontWeight.SemiBold)
                        Text("Everyday Words – Phase 1 · 128 of 250 words (51%)", color = Color(0xFFCBD5E1), fontSize = 12.sp)
                    }
                    Box(
                        Modifier.size(32.dp).clip(CircleShape).background(Color(0xFF7C3AED)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(Icons.Default.ChevronRight, contentDescription = "Open Campaigns", tint = Color.White, modifier = Modifier.size(18.dp))
                    }
                }
            }
        }

        // 3. Unified Matte-Obsidian Bottom Navbar (100% Match)
        PrimaryBottomBarWithHamburger(
            selectedTab = "Learn",
            hasActiveAlert = hasActiveAlert,
            hasLiveWatch = false,
            focusDimmed = false,
            isLandscape = false,
            fullLandscapeNav = false,
            showLabels = true,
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
