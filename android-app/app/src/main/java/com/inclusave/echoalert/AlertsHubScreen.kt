package com.inclusave.echoalert

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

object AlertsHubLearningCatalog {
    fun storyForKey(key: String): NewsStory = when (key) {
        "weather" -> NewsStory(
            id = "alerts-learn-weather",
            category = "Weather",
            headline = "Weather Briefing (TSL): Understanding Rainfall & Flood Warnings",
            summary = "What does a heavy rainfall warning mean? Learn TSL signs for rain, floodwater, and higher ground.",
            body = "Heavy rainfall alerts warn of rising water in low-lying parishes. Watch the TSL interpreter demonstrate key weather and safety signs.",
            duration = "0:08", isLive = true, isBreaking = true, isLiveStream = true, tslApproved = true, sceneKind = "FLOOD",
            videoUrl = "/v1/media/stream/flooded_suburban_street_rising_w_acd54f5d.mp4",
            tslVideoUrl = "/v1/media/stream/signer_demonstrating_flood_safet_dd26218e.mp4",
            syncManifest = SyncManifest("TSL", "VERIFIED_STREAMABLE", 0, listOf(
                SyncCue("C_001", 0.0, 4.0, 0.0, 4.0, "Heavy rainfall warning: 90% chance of rain with 18 km/h east winds.", "Heavy rain coming today. Watch for rising flood water.", "HEAVY RAIN WARNING TODAY FLOOD WATER RISE", 0.96, "DEAF_PANEL_VERIFIED", true),
                SyncCue("C_002", 4.0, 8.0, 4.0, 8.0, "Move to higher ground and avoid crossing flooded roads or drains.", "Move to high ground now. Do not walk or drive in water.", "MOVE HIGH-GROUND NOW DO-NOT CROSS FLOOD ROAD", 0.95, "DEAF_PANEL_VERIFIED", true)
            ))
        )
        "traffic" -> NewsStory(
            id = "alerts-learn-traffic",
            category = "Roads",
            headline = "Road Closure & Detour Briefing (TSL)",
            summary = "Understand Road Closure, Heavy Traffic, and Flooded Road warnings with English captions and TSL signs.",
            body = "Learn the Trinidad & Tobago Sign Language vocabulary for road closures, detours, bridge inspections, and flooded bypasses.",
            duration = "0:08", isLive = false, isBreaking = false, isLiveStream = false, tslApproved = true, sceneKind = "CYCLONE",
            videoUrl = "/v1/media/stream/crews_inspecting_damaged_bridge_8f58720c.mp4",
            tslVideoUrl = "/v1/media/stream/sign_language_interpreter_report_1a49188c.mp4",
            syncManifest = SyncManifest("TSL", "VERIFIED_STREAMABLE", 0, listOf(
                SyncCue("C_001", 0.0, 4.0, 0.0, 4.0, "Confirmed road closure on Southern Main Road near Guapo.", "Road closed ahead near Guapo. Use another route.", "ROAD CLOSED CONFIRMED GUAPO DETOUR OTHER ROUTE", 0.94, "DEAF_PANEL_VERIFIED", true),
                SyncCue("C_002", 4.0, 8.0, 4.0, 8.0, "Heavy traffic reported eastbound; flooded road verified near La Brea By-Pass.", "Heavy traffic slow. Water covers La Brea road.", "TRAFFIC HEAVY SLOW WATER COVER LA-BREA ROAD", 0.93, "DEAF_PANEL_VERIFIED", true)
            ))
        )
        else -> NewsStory(
            id = "alerts-learn-utilities",
            category = "Utilities",
            headline = "Utility & Restoration Advisory (TSL)",
            summary = "Plain-language & TSL guide to Electricity, Water, Telecommunications, and Public Service status terms.",
            body = "Learn what Service Restored, Low Pressure, Minor Disruption, and Operating mean in TSL and plain English.",
            duration = "0:08", isLive = false, isBreaking = false, isLiveStream = false, tslApproved = true, sceneKind = "STUDIO",
            videoUrl = "/v1/media/stream/government_discussing_electricit_752fd81b.mp4",
            tslVideoUrl = "/v1/media/stream/sign_language_interpreter_translating_8d88f937.mp4",
            syncManifest = SyncManifest("TSL", "VERIFIED_STREAMABLE", 0, listOf(
                SyncCue("C_001", 0.0, 4.0, 0.0, 4.0, "Electricity service restored; water supply experiencing low pressure in Region 3.", "Power is back on. Water pressure is low in Region 3.", "ELECTRICITY POWER BACK ON WATER PRESSURE LOW REGION-3", 0.94, "DEAF_PANEL_VERIFIED", true),
                SyncCue("C_002", 4.0, 8.0, 4.0, 8.0, "Telecommunications minor disruption: mobile data may be slow; service centres operating.", "Phone data slow right now. Public offices remain open.", "PHONE INTERNET DATA SLOW PUBLIC OFFICE OPEN", 0.92, "DEAF_PANEL_VERIFIED", true)
            ))
        )
    }
}

private data class CalmAlertEntry(
    val id: String,
    val category: String,
    val severity: String, // ADVISORY | WATCH | INFO
    val title: String,
    val subtitle: String,
    val timeLabel: String,
    val learnKey: String,
    val headerTitle: String,
    val actions: List<Pair<String, String>> // label to accent ("amber" | "teal" | "sky")
)

private val CalmAlertsSeed = listOf(
    CalmAlertEntry(
        id = "a1",
        category = "Weather",
        severity = "ADVISORY",
        title = "Heavy Rainfall & Localized Street Flooding",
        subtitle = "Point Fortin & Siparia · Watch TSL Briefing ›",
        timeLabel = "18m ago",
        learnKey = "weather",
        headerTitle = "Weather Advisory",
        actions = listOf(
            "Move vehicles from low-lying drains" to "amber",
            "Keep power bank & flashlight charged" to "teal"
        )
    ),
    CalmAlertEntry(
        id = "a2",
        category = "Roads",
        severity = "WATCH",
        title = "Southern Main Road Closure Near Guapo",
        subtitle = "Diversion via Vance River bypass · TSL ›",
        timeLabel = "42m ago",
        learnKey = "traffic",
        headerTitle = "Road Watch",
        actions = listOf(
            "Plan detour via Vance River bypass" to "amber",
            "Avoid crossing standing floodwater" to "teal"
        )
    ),
    CalmAlertEntry(
        id = "a3",
        category = "Utilities",
        severity = "INFO",
        title = "WASA Low Pressure — Region 3 Restoration",
        subtitle = "Booster maintenance completing by 6:00 PM · TSL ›",
        timeLabel = "2h ago",
        learnKey = "utilities",
        headerTitle = "Utility Advisory",
        actions = listOf(
            "Store 24-hour drinking water reserve" to "amber",
            "Check restoration SMS relay notice" to "teal"
        )
    )
)

@Composable
fun AlertsHubScreen(
    notice: EmergencyNotice?,
    onOpenP2Study: (NewsStory) -> Unit,
    onBackHome: () -> Unit,
    serverUrl: String = "",
    timePeriod: String = "24h",
    onTimePeriod: (String) -> Unit = {},
    searchQuery: String = "",
    onSearchQuery: (String) -> Unit = {},
    onOpenAmbientListener: () -> Unit = {},
    onOpenSos: () -> Unit = {},
    onOpenProfile: () -> Unit = {},
    alertPanel: (@Composable () -> Unit)? = null
) {
    val context = LocalContext.current
    var selectedCat by remember { mutableStateOf("All") }
    var location by remember { mutableStateOf("South Trinidad") }
    var selectedAdvisory by remember { mutableStateOf<CalmAlertEntry?>(null) }
    val hasVerifiedEmergency = notice != null && notice.verified

    // =========================================================================
    // SCREEN 2 (Right Phone): Advisory Detail & TSL Preparedness Briefing
    // =========================================================================
    if (selectedAdvisory != null) {
        val adv = selectedAdvisory!!
        val story = remember(adv.learnKey) { AlertsHubLearningCatalog.storyForKey(adv.learnKey) }
        var isPaused by remember(adv.id) { mutableStateOf(false) }
        var ccOn by remember(adv.id) { mutableStateOf(true) }
        var checkedActions by remember(adv.id) { mutableStateOf(setOf(0, 1)) }
        var familyShared by remember(adv.id) { mutableStateOf(false) }
        var drillRunning by remember(adv.id) { mutableStateOf(false) }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(Color(0xFF0B101B))
                .statusBarsPadding()
        ) {
            // Top Bar: ← Weather Advisory | [ADVISORY]
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Icon(
                    Icons.Default.ArrowBack,
                    contentDescription = "Back to Alerts",
                    tint = Color(0xFFE2E8F0),
                    modifier = Modifier.size(22.dp).clickable { selectedAdvisory = null }
                )
                Text(
                    adv.headerTitle,
                    color = Color(0xFFF8FAFC),
                    fontSize = 17.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    letterSpacing = (-0.3).sp,
                    modifier = Modifier.weight(1f)
                )
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .background(Color(0xFF282113))
                        .border(0.9.dp, Color(0x88D97706), RoundedCornerShape(8.dp))
                        .padding(horizontal = 10.dp, vertical = 4.dp)
                ) {
                    Text(adv.severity, color = Color(0xFFFBBF24), fontSize = 10.5.sp, fontWeight = FontWeight.SemiBold, letterSpacing = 0.5.sp)
                }
            }

            LazyColumn(
                modifier = Modifier.weight(1f).fillMaxWidth(),
                contentPadding = PaddingValues(bottom = 18.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                // Unobstructed 50/50 Split-Screen Video + Borderless v3 Controls
                item {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(Color(0xFF141B2D))
                    ) {
                        UniversalDualVideoBox(
                            story = story,
                            serverUrl = serverUrl,
                            isPaused = isPaused,
                            onToggleMasterPlay = { isPaused = !isPaused },
                            modifier = Modifier
                                .fillMaxWidth()
                                .aspectRatio(1.50f)
                        )
                        // Exact Borderless v3 Control Strip
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Icon(
                                if (isPaused) Icons.Default.PlayArrow else Icons.Default.Pause,
                                contentDescription = "Play Pause",
                                tint = Color(0xFFF8FAFC),
                                modifier = Modifier.size(22.dp).clickable { isPaused = !isPaused }
                            )
                            CircularSeekIcon(forward = false, tint = Color(0xFFCBD5E1), modifier = Modifier.size(23.dp))
                            CircularSeekIcon(forward = true, tint = Color(0xFFCBD5E1), modifier = Modifier.size(23.dp))
                            Box(Modifier.weight(1f).height(16.dp), contentAlignment = Alignment.CenterStart) {
                                Box(Modifier.fillMaxWidth().height(3.dp).clip(RoundedCornerShape(99.dp)).background(Color(0xFF2B3A55)))
                                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                    Box(Modifier.fillMaxWidth(0.38f).height(3.dp).clip(RoundedCornerShape(99.dp)).background(Color(0xFFE2E8F0)))
                                    Box(Modifier.size(10.dp).clip(CircleShape).background(Color(0xFFF8FAFC)))
                                }
                            }
                            Box(
                                Modifier
                                    .clip(RoundedCornerShape(4.dp))
                                    .border(1.2.dp, if (ccOn) Color(0xFFCBD5E1) else Color(0xFF64748B), RoundedCornerShape(4.dp))
                                    .clickable { ccOn = !ccOn }
                                    .padding(horizontal = 5.dp, vertical = 1.5.dp)
                            ) {
                                Text("CC", color = if (ccOn) Color(0xFFE2E8F0) else Color(0xFF64748B), fontSize = 9.5.sp, fontWeight = FontWeight.Bold)
                            }
                            FullscreenCornerIcon(
                                tint = Color(0xFFCBD5E1),
                                modifier = Modifier.size(17.dp).clickable { onOpenP2Study(story) }
                            )
                        }
                    }
                }

                // Preparedness Actions (TSL) Card
                item {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp)
                            .clip(RoundedCornerShape(16.dp))
                            .background(Color(0xFF141B2D))
                            .border(0.8.dp, Color(0x2894A3B8), RoundedCornerShape(16.dp))
                            .padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Text(
                            "Preparedness Actions (TSL)",
                            color = Color(0xFFF8FAFC),
                            fontSize = 15.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            letterSpacing = (-0.2).sp
                        )
                        adv.actions.forEachIndexed { idx, (label, tone) ->
                            val isChecked = checkedActions.contains(idx)
                            val dotCol = if (tone == "amber") Color(0xFFF59E0B) else Color(0xFF2DD4BF)
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        checkedActions = if (isChecked) checkedActions - idx else checkedActions + idx
                                        EchoHaptics.play(context, "confirm")
                                    },
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Box(
                                    Modifier
                                        .size(20.dp)
                                        .clip(CircleShape)
                                        .background(if (isChecked) dotCol else Color(0xFF1E293B))
                                        .border(1.dp, dotCol, CircleShape),
                                    contentAlignment = Alignment.Center
                                ) {
                                    if (isChecked) Icon(Icons.Default.Check, contentDescription = null, tint = Color(0xFF0B101B), modifier = Modifier.size(13.dp))
                                }
                                Text(label, color = Color(0xFFE2E8F0), fontSize = 13.sp, modifier = Modifier.weight(1f))
                            }
                            HorizontalDivider(color = Color(0x1894A3B8), thickness = 0.7.dp)
                        }

                        // Share 'I Am Ready' Status Action Row
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Box(
                                Modifier.size(20.dp).clip(CircleShape).background(Color(0xFF38BDF8)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(Icons.Default.Check, contentDescription = null, tint = Color(0xFF0B101B), modifier = Modifier.size(13.dp))
                            }
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(if (familyShared) Color(0xFF13313B) else Color(0xFF1C2B42))
                                    .border(0.8.dp, if (familyShared) Color(0x662DD4BF) else Color(0x4538BDF8), RoundedCornerShape(10.dp))
                                    .clickable {
                                        familyShared = true
                                        EchoHaptics.play(context, "confirm")
                                    }
                                    .padding(horizontal = 12.dp, vertical = 9.dp)
                            ) {
                                Text(
                                    if (familyShared) "✓ 'I Am Ready' shared with 3 Family Contacts" else "Share 'I Am Ready' status with Family Circle",
                                    color = if (familyShared) Color(0xFF5EEAD4) else Color(0xFFE0F2FE),
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Medium
                                )
                            }
                        }
                    }
                }

                // Quick Safety Tools 2-Up Bento Cards
                item {
                    Column(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text("Quick Safety Tools", color = Color(0xFFF8FAFC), fontSize = 15.sp, fontWeight = FontWeight.SemiBold, letterSpacing = (-0.2).sp)
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            // Left Tile: Text 999 Relay (Salted Muted Amber-Gold)
                            Column(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(16.dp))
                                    .background(Brush.linearGradient(listOf(Color(0xFF2F2516), Color(0xFF171619))))
                                    .border(0.9.dp, Color(0x55D97706), RoundedCornerShape(16.dp))
                                    .clickable { onOpenSos() }
                                    .padding(14.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                TextRelayChatIcon(tint = Color(0xFFFBBF24), modifier = Modifier.size(22.dp))
                                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                    Text("Text 999 Relay", color = Color(0xFFF8FAFC), fontSize = 13.5.sp, fontWeight = FontWeight.SemiBold)
                                    Text("Silent two-way SOS ready", color = Color(0xFFCBD5E1), fontSize = 11.sp)
                                }
                            }
                            // Right Tile: Run 10s Haptic Drill (Calm Radar-Teal)
                            Column(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(16.dp))
                                    .background(Brush.linearGradient(listOf(Color(0xFF112F32), Color(0xFF131D29))))
                                    .border(0.9.dp, Color(0x552DD4BF), RoundedCornerShape(16.dp))
                                    .clickable {
                                        drillRunning = !drillRunning
                                        EchoHaptics.play(context, "confirm")
                                    }
                                    .padding(14.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                HapticPulseIcon(tint = Color(0xFF2DD4BF), modifier = Modifier.size(22.dp))
                                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                    Text(
                                        if (drillRunning) "Haptic Drill Active" else "Run 10s Haptic Drill",
                                        color = Color(0xFFF8FAFC),
                                        fontSize = 13.5.sp,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                    Text(
                                        if (drillRunning) "Feeling alert pulse..." else "Feel alert vibration pattern",
                                        color = Color(0xFFCBD5E1),
                                        fontSize = 11.sp
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
        return
    }

    // =========================================================================
    // SCREEN 1 (Left Phone): Alerts · Calm Vigilance & Readiness Hub (Zero Red)
    // =========================================================================
    val filtered = remember(selectedCat) {
        CalmAlertsSeed.filter { e -> selectedCat == "All" || e.category.equals(selectedCat, ignoreCase = true) }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFF0B101B))
            .statusBarsPadding()
    ) {
        // 1. Clean Dedicated Alerts Top Bar (Matches Approved Rendering 100%)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                "Alerts",
                color = Color(0xFFF8FAFC),
                fontSize = 20.sp,
                fontWeight = FontWeight.SemiBold,
                letterSpacing = (-0.35).sp
            )
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(99.dp))
                        .background(Color(0xFF141B2D))
                        .border(0.8.dp, Color(0x3094A3B8), RoundedCornerShape(99.dp))
                        .clickable {
                            location = when (location) {
                                "South Trinidad" -> "Port of Spain"
                                "Port of Spain" -> "San Fernando"
                                "San Fernando" -> "Tobago"
                                else -> "South Trinidad"
                            }
                        }
                        .padding(horizontal = 11.dp, vertical = 5.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Box(Modifier.size(7.dp).clip(CircleShape).background(Color(0xFF2DD4BF)))
                    Text("$location ▾", color = Color(0xFFE2E8F0), fontSize = 11.5.sp, fontWeight = FontWeight.Medium)
                }
                Box(
                    modifier = Modifier
                        .size(30.dp)
                        .clip(CircleShape)
                        .background(Color(0xFF1E293B))
                        .border(0.8.dp, Color(0x4594A3B8), CircleShape)
                        .clickable { onOpenProfile() },
                    contentAlignment = Alignment.Center
                ) {
                    Icon(Icons.Default.Person, contentDescription = "Profile", tint = Color(0xFFCBD5E1), modifier = Modifier.size(17.dp))
                }
            }
        }

        LazyColumn(
            modifier = Modifier.weight(1f).fillMaxWidth().padding(horizontal = 14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            contentPadding = PaddingValues(bottom = 18.dp)
        ) {
            // 2. Flagship "You Are Ready" Vigilance Hero Card with Subtle Radar Arcs & Topographic Grid
            item {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .background(
                            if (hasVerifiedEmergency)
                                Brush.linearGradient(listOf(Color(0xFF450A0A), Color(0xFF1F1118)))
                            else
                                Brush.linearGradient(listOf(Color(0xFF132232), Color(0xFF101927)))
                        )
                        .border(
                            0.9.dp,
                            if (hasVerifiedEmergency) Color(0x88EF4444) else Color(0x402DD4BF),
                            RoundedCornerShape(16.dp)
                        )
                ) {
                    // Subtle Concentric Radar Arcs & Grid Overlay (Calm Vigilance Signature Texture)
                    if (!hasVerifiedEmergency) {
                        Canvas(modifier = Modifier.matchParentSize()) {
                            val w = size.width
                            val h = size.height
                            val gridCol = Color(0x142DD4BF)
                            for (i in 1..6) {
                                val x = w * (i / 6f)
                                drawLine(gridCol, Offset(x, 0f), Offset(x, h), strokeWidth = 1f)
                            }
                            for (j in 1..4) {
                                val y = h * (j / 4f)
                                drawLine(gridCol, Offset(0f, y), Offset(w, y), strokeWidth = 1f)
                            }
                            val center = Offset(w * 0.90f, h * 0.85f)
                            listOf(0.22f, 0.38f, 0.56f, 0.74f).forEach { r ->
                                drawCircle(
                                    color = Color(0x1F2DD4BF),
                                    radius = w * r,
                                    center = center,
                                    style = Stroke(width = 1.2f)
                                )
                            }
                        }
                    }

                    Column(
                        modifier = Modifier.fillMaxWidth().padding(15.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            Row(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(99.dp))
                                    .background(if (hasVerifiedEmergency) Color(0x44EF4444) else Color(0xFF13313B))
                                    .padding(horizontal = 9.dp, vertical = 3.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp)
                            ) {
                                Box(Modifier.size(6.dp).clip(CircleShape).background(if (hasVerifiedEmergency) Color(0xFFEF4444) else Color(0xFF2DD4BF)))
                                Text(
                                    if (hasVerifiedEmergency) "ACTIVE EMERGENCY" else "NETWORK CLEAR · MONITORING",
                                    color = if (hasVerifiedEmergency) Color(0xFFFCA5A5) else Color(0xFF5EEAD4),
                                    fontSize = 9.5.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    letterSpacing = 0.5.sp
                                )
                            }
                            Text("TTMS · ODPM", color = Color(0xFF94A3B8), fontSize = 10.5.sp, fontWeight = FontWeight.Medium)
                        }

                        Text(
                            if (hasVerifiedEmergency) notice!!.title else "You Are Ready",
                            color = Color(0xFFF8FAFC),
                            fontSize = 21.sp,
                            fontWeight = FontWeight.SemiBold,
                            letterSpacing = (-0.35).sp
                        )
                        Text(
                            if (hasVerifiedEmergency) "${notice!!.region} · Tap below for live TSL emergency guidance."
                            else "CAP Broadcasts & Ambient Sentinel armed quietly.",
                            color = Color(0xFF94A3B8),
                            fontSize = 12.5.sp,
                            lineHeight = 16.5.sp
                        )

                        // 3 Live Readiness Telemetry Chips (Salted Teal, Sky, and Warm Amber-Gold)
                        Column(verticalArrangement = Arrangement.spacedBy(7.dp), modifier = Modifier.padding(top = 4.dp)) {
                            ReadinessChip(
                                label = "999 Text Relay · Online",
                                dotColor = Color(0xFF2DD4BF),
                                bgColor = Color(0xCC112A32),
                                borderColor = Color(0x502DD4BF),
                                onClick = onOpenSos
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                ReadinessChip(
                                    label = "Family Circle · 3 Ready",
                                    dotColor = Color(0xFF38BDF8),
                                    bgColor = Color(0xCC132338),
                                    borderColor = Color(0x4538BDF8),
                                    onClick = onOpenProfile
                                )
                                ReadinessChip(
                                    label = "Haptics · Armed",
                                    dotColor = Color(0xFFF59E0B),
                                    bgColor = Color(0xCC2A2112),
                                    borderColor = Color(0x66F59E0B),
                                    onClick = { EchoHaptics.play(context, "confirm") }
                                )
                            }
                        }
                    }
                }
            }

            if (alertPanel != null) {
                item { alertPanel() }
            }

            // 3. Interactive Echo Sound Listener Bar with Miniature Acoustic Radar & Test Pill
            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(Color(0xFF131D2B))
                        .border(0.8.dp, Color(0x302DD4BF), RoundedCornerShape(14.dp))
                        .clickable { onOpenAmbientListener() }
                        .padding(horizontal = 13.dp, vertical = 11.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    AmbientWaveformIcon(tint = Color(0xFF5EEAD4), modifier = Modifier.size(20.dp))
                    Row(Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically) {
                        Text("Echo Sound Listener", color = Color(0xFFF8FAFC), fontSize = 13.sp, fontWeight = FontWeight.Medium)
                        Text(" · Quiet", color = Color(0xFF94A3B8), fontSize = 13.sp)
                    }
                    // Miniature Radar Spectrum Box
                    Box(
                        Modifier
                            .size(width = 40.dp, height = 24.dp)
                            .clip(RoundedCornerShape(6.dp))
                            .background(Color(0xFF0E232B))
                            .border(0.7.dp, Color(0x402DD4BF), RoundedCornerShape(6.dp)),
                        contentAlignment = Alignment.Center
                    ) {
                        Canvas(Modifier.fillMaxSize().padding(3.dp)) {
                            val w = size.width; val h = size.height
                            drawCircle(Color(0x332DD4BF), radius = h * 0.65f, center = Offset(w * 0.5f, h * 0.9f), style = Stroke(1f))
                            drawCircle(Color(0x552DD4BF), radius = h * 0.35f, center = Offset(w * 0.5f, h * 0.9f), style = Stroke(1f))
                            listOf(0.25f to 0.3f, 0.42f to 0.65f, 0.58f to 0.85f, 0.75f to 0.45f).forEach { (fx, fh) ->
                                drawLine(Color(0xFF5EEAD4), Offset(w * fx, h), Offset(w * fx, h * (1f - fh)), strokeWidth = 2f, cap = StrokeCap.Round)
                            }
                        }
                    }
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .background(Color(0xFF1E293B))
                            .border(0.7.dp, Color(0x3894A3B8), RoundedCornerShape(8.dp))
                            .clickable { onOpenAmbientListener() }
                            .padding(horizontal = 11.dp, vertical = 5.dp)
                    ) {
                        Text("Test", color = Color(0xFFE2E8F0), fontSize = 11.5.sp, fontWeight = FontWeight.Medium)
                    }
                }
            }

            // 4. Salted Warm Amber-Gold Category Filter Pills
            item {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(listOf("All", "Weather", "Roads", "Utilities", "Preparedness")) { cat ->
                        val active = selectedCat == cat
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(99.dp))
                                .background(if (active) Color(0xFF2B2214) else Color(0xFF141B2D))
                                .border(0.9.dp, if (active) Color(0x88D97706) else Color(0x2894A3B8), RoundedCornerShape(99.dp))
                                .clickable { selectedCat = cat }
                                .padding(horizontal = 14.dp, vertical = 6.dp)
                        ) {
                            Text(
                                cat,
                                color = if (active) Color(0xFFFBBF24) else Color(0xFF94A3B8),
                                fontSize = 12.sp,
                                fontWeight = if (active) FontWeight.SemiBold else FontWeight.Medium
                            )
                        }
                    }
                }
            }

            // 5. Modern Salted Advisory Cards (Amber-Gold & Sky-Cyan, Zero Red)
            items(filtered, key = { it.id }) { entry ->
                val accentCol = when (entry.severity) {
                    "ADVISORY" -> Color(0xFFF59E0B)
                    "WATCH" -> Color(0xFF38BDF8)
                    else -> Color(0xFF2DD4BF)
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(Color(0xFF141B2D))
                        .border(0.8.dp, Color(0x2494A3B8), RoundedCornerShape(14.dp))
                        .clickable { selectedAdvisory = entry }
                        .padding(end = 13.dp, top = 12.dp, bottom = 12.dp, start = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Box(Modifier.width(3.5.dp).height(62.dp).clip(RoundedCornerShape(99.dp)).background(accentCol))
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                                Text(
                                    "${entry.category.uppercase()} · ${entry.severity}",
                                    color = accentCol,
                                    fontSize = 10.5.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    letterSpacing = 0.4.sp
                                )
                                Text("· ${entry.timeLabel}", color = Color(0xFF64748B), fontSize = 10.5.sp)
                            }
                            Box(
                                Modifier
                                    .clip(RoundedCornerShape(5.dp))
                                    .background(Color(0xFF1E293B))
                                    .padding(horizontal = 6.dp, vertical = 2.dp)
                            ) {
                                Text("TSL", color = Color(0xFFCBD5E1), fontSize = 9.5.sp, fontWeight = FontWeight.SemiBold)
                            }
                        }
                        Text(
                            entry.title,
                            color = Color(0xFFF8FAFC),
                            fontSize = 14.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            lineHeight = 19.sp,
                            letterSpacing = (-0.2).sp,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            entry.subtitle,
                            color = Color(0xFF94A3B8),
                            fontSize = 11.5.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }

            // 6. Regional Topographic Situation Card (Clean Vector Contours, No Legacy Clutter)
            item {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(82.dp)
                        .clip(RoundedCornerShape(15.dp))
                        .background(Color(0xFF131C2B))
                        .border(0.8.dp, Color(0x2894A3B8), RoundedCornerShape(15.dp))
                        .clickable { selectedAdvisory = CalmAlertsSeed.first() }
                ) {
                    Canvas(modifier = Modifier.matchParentSize()) {
                        val w = size.width; val h = size.height
                        val col = Color(0x1E94A3B8)
                        listOf(0.55f, 0.65f, 0.75f, 0.85f).forEachIndexed { idx, fx ->
                            val p = Path().apply {
                                moveTo(w * fx, 0f)
                                cubicTo(w * (fx - 0.12f), h * 0.35f, w * (fx + 0.10f), h * 0.68f, w * (fx - 0.05f), h)
                            }
                            drawPath(p, col, style = Stroke(width = 1.4f + idx * 0.2f))
                        }
                    }
                    Column(
                        modifier = Modifier.align(Alignment.CenterStart).padding(horizontal = 15.dp),
                        verticalArrangement = Arrangement.spacedBy(3.dp)
                    ) {
                        Text("$location Live Situation", color = Color(0xFFF8FAFC), fontSize = 14.5.sp, fontWeight = FontWeight.SemiBold, letterSpacing = (-0.2).sp)
                        Text("View Parish Readiness ›", color = Color(0xFF94A3B8), fontSize = 12.sp)
                    }
                }
            }
        }
    }
}

@Composable
private fun ReadinessChip(
    label: String,
    dotColor: Color,
    bgColor: Color,
    borderColor: Color,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(8.dp))
            .background(bgColor)
            .border(0.8.dp, borderColor, RoundedCornerShape(8.dp))
            .clickable { onClick() }
            .padding(horizontal = 9.dp, vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Box(
            Modifier.size(14.dp).clip(CircleShape).background(dotColor),
            contentAlignment = Alignment.Center
        ) {
            Icon(Icons.Default.Check, contentDescription = null, tint = Color(0xFF0B101B), modifier = Modifier.size(9.dp))
        }
        Text(label, color = Color(0xFFE2E8F0), fontSize = 11.sp, fontWeight = FontWeight.Medium)
    }
}

@Composable
private fun TextRelayChatIcon(tint: Color, modifier: Modifier = Modifier) {
    Canvas(modifier = modifier) {
        val w = size.width; val h = size.height
        val st = Stroke(width = w * 0.085f, cap = StrokeCap.Round, join = StrokeJoin.Round)
        val p = Path().apply {
            moveTo(w * 0.14f, h * 0.22f)
            lineTo(w * 0.86f, h * 0.22f)
            lineTo(w * 0.86f, h * 0.68f)
            lineTo(w * 0.36f, h * 0.68f)
            lineTo(w * 0.16f, h * 0.86f)
            lineTo(w * 0.16f, h * 0.68f)
            lineTo(w * 0.14f, h * 0.68f)
            close()
        }
        drawPath(p, tint, style = st)
        drawLine(tint, Offset(w * 0.30f, h * 0.40f), Offset(w * 0.70f, h * 0.40f), strokeWidth = w * 0.08f, cap = StrokeCap.Round)
        drawLine(tint, Offset(w * 0.30f, h * 0.54f), Offset(w * 0.56f, h * 0.54f), strokeWidth = w * 0.08f, cap = StrokeCap.Round)
    }
}

@Composable
private fun HapticPulseIcon(tint: Color, modifier: Modifier = Modifier) {
    Canvas(modifier = modifier) {
        val w = size.width; val h = size.height
        val st = Stroke(width = w * 0.085f, cap = StrokeCap.Round)
        drawCircle(tint, radius = w * 0.10f, center = Offset(w * 0.5f, h * 0.5f))
        drawArc(tint, startAngle = -45f, sweepAngle = 90f, useCenter = false, topLeft = Offset(w * 0.24f, h * 0.24f), size = Size(w * 0.52f, h * 0.52f), style = st)
        drawArc(tint, startAngle = 135f, sweepAngle = 90f, useCenter = false, topLeft = Offset(w * 0.24f, h * 0.24f), size = Size(w * 0.52f, h * 0.52f), style = st)
        drawArc(tint, startAngle = -50f, sweepAngle = 100f, useCenter = false, topLeft = Offset(w * 0.08f, h * 0.08f), size = Size(w * 0.84f, h * 0.84f), style = st)
        drawArc(tint, startAngle = 130f, sweepAngle = 100f, useCenter = false, topLeft = Offset(w * 0.08f, h * 0.08f), size = Size(w * 0.84f, h * 0.84f), style = st)
    }
}
