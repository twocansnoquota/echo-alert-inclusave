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
            headline = "Weather Briefing (TTSL): Understanding Rainfall & Flood Warnings",
            summary = "What does a heavy rainfall warning mean? Learn TTSL signs for rain, floodwater, and higher ground.",
            body = "Heavy rainfall alerts warn of rising water in low-lying parishes. Watch the TTSL interpreter demonstrate key weather and safety signs.",
            duration = "0:08", isLive = true, isBreaking = true, isLiveStream = true, tslApproved = true, sceneKind = "FLOOD",
            videoUrl = "/v1/media/stream/flooded_suburban_street_rising_w_acd54f5d.mp4",
            tslVideoUrl = "/v1/media/stream/signer_demonstrating_flood_safet_dd26218e.mp4",
            syncManifest = SyncManifest("TTSL", "VERIFIED_STREAMABLE", 0, listOf(
                SyncCue("C_001", 0.0, 4.0, 0.0, 4.0, "Heavy rainfall warning: 90% chance of rain with 18 km/h east winds.", "Heavy rain coming today. Watch for rising flood water.", "HEAVY RAIN WARNING TODAY FLOOD WATER RISE", 0.96, "DEAF_PANEL_VERIFIED", true),
                SyncCue("C_002", 4.0, 8.0, 4.0, 8.0, "Move to higher ground and avoid crossing flooded roads or drains.", "Move to high ground now. Do not walk or drive in water.", "MOVE HIGH-GROUND NOW DO-NOT CROSS FLOOD ROAD", 0.95, "DEAF_PANEL_VERIFIED", true)
            ))
        )
        "traffic" -> NewsStory(
            id = "alerts-learn-traffic",
            category = "Roads",
            headline = "Road Closure & Detour Briefing (TTSL)",
            summary = "Understand Road Closure, Heavy Traffic, and Flooded Road warnings with English captions and TTSL signs.",
            body = "Learn the Trinidad & Tobago Sign Language vocabulary for road closures, detours, bridge inspections, and flooded bypasses.",
            duration = "0:08", isLive = false, isBreaking = false, isLiveStream = false, tslApproved = true, sceneKind = "CYCLONE",
            videoUrl = "/v1/media/stream/crews_inspecting_damaged_bridge_8f58720c.mp4",
            tslVideoUrl = "/v1/media/stream/sign_language_interpreter_report_1a49188c.mp4",
            syncManifest = SyncManifest("TTSL", "VERIFIED_STREAMABLE", 0, listOf(
                SyncCue("C_001", 0.0, 4.0, 0.0, 4.0, "Confirmed road closure on Southern Main Road near Guapo.", "Road closed ahead near Guapo. Use another route.", "ROAD CLOSED CONFIRMED GUAPO DETOUR OTHER ROUTE", 0.94, "DEAF_PANEL_VERIFIED", true),
                SyncCue("C_002", 4.0, 8.0, 4.0, 8.0, "Heavy traffic reported eastbound; flooded road verified near La Brea By-Pass.", "Heavy traffic slow. Water covers La Brea road.", "TRAFFIC HEAVY SLOW WATER COVER LA-BREA ROAD", 0.93, "DEAF_PANEL_VERIFIED", true)
            ))
        )
        else -> NewsStory(
            id = "alerts-learn-utilities",
            category = "Utilities",
            headline = "Utility & Restoration Advisory (TTSL)",
            summary = "Plain-language & TTSL guide to Electricity, Water, Telecommunications, and Public Service status terms.",
            body = "Learn what Service Restored, Low Pressure, Minor Disruption, and Operating mean in TTSL and plain English.",
            duration = "0:08", isLive = false, isBreaking = false, isLiveStream = false, tslApproved = true, sceneKind = "STUDIO",
            videoUrl = "/v1/media/stream/government_discussing_electricit_752fd81b.mp4",
            tslVideoUrl = "/v1/media/stream/sign_language_interpreter_translating_8d88f937.mp4",
            syncManifest = SyncManifest("TTSL", "VERIFIED_STREAMABLE", 0, listOf(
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
    // Weather (6 entries)
    CalmAlertEntry("w1", "Weather", "ADVISORY", "Heavy Rainfall & Localized Street Flooding", "Point Fortin & Siparia · Watch TTSL Briefing ›", "12m ago", "weather", "Weather Advisory", listOf("Move vehicles from low-lying drains" to "amber", "Keep power bank & flashlight charged" to "teal")),
    CalmAlertEntry("w2", "Weather", "WATCH", "Caroni River Basin Gauge Watch (4.2m)", "St. Helena & Kelly Village · TTSL ›", "28m ago", "weather", "River Basin Watch", listOf("Monitor river gauge updates hourly" to "amber", "Prepare elevated safe-room kit" to "teal")),
    CalmAlertEntry("w3", "Weather", "ADVISORY", "Gusty Winds & Thunderstorms (55 km/h)", "North Coast & Maracas · TTSL ›", "45m ago", "weather", "Wind Advisory", listOf("Secure loose outdoor roofs & awnings" to "amber", "Avoid open coastal overlooks" to "teal")),
    CalmAlertEntry("w4", "Weather", "INFO", "Saharan Dust Plume — Moderate Haze", "Port of Spain & Chaguanas · TTSL ›", "1h ago", "weather", "Air Quality Notice", listOf("Keep asthma inhalers accessible" to "amber", "Close windward louvers during peak haze" to "teal")),
    CalmAlertEntry("w5", "Weather", "WATCH", "Coastal Swell & High-Tide Surge Notice", "Mayaro, Manzanilla & Tobago East · TTSL ›", "2h ago", "weather", "Coastal Swell Watch", listOf("Avoid shoreline fishing & bathing" to "amber", "Check ferry schedule before travel" to "teal")),
    CalmAlertEntry("w6", "Weather", "INFO", "Afternoon Heat Index Advisory (34°C)", "San Fernando & Princes Town · TTSL ›", "3h ago", "weather", "Heat Advisory", listOf("Hydrate every 30 minutes outdoors" to "amber", "Check on elderly & Deaf neighbours" to "teal")),

    // Roads (6 entries)
    CalmAlertEntry("r1", "Roads", "WATCH", "Southern Main Road Closure Near Guapo", "Diversion via Vance River bypass · TTSL ›", "18m ago", "traffic", "Road Watch", listOf("Plan detour via Vance River bypass" to "amber", "Avoid crossing standing floodwater" to "teal")),
    CalmAlertEntry("r2", "Roads", "ADVISORY", "Flooded Lanes — Uriah Butler Highway Southbound", "Near Grand Bazaar / Bamboo #2 · TTSL ›", "34m ago", "traffic", "Highway Advisory", listOf("Use Churchill-Roosevelt alternate route" to "amber", "Expect 25 min delay southbound" to "teal")),
    CalmAlertEntry("r3", "Roads", "WATCH", "Bridge Structural Inspection — Manzanilla Stretch", "Single-lane alternating traffic · TTSL ›", "52m ago", "traffic", "Bridge Inspection", listOf("Follow flag-officer hand signals" to "amber", "Heavy trucks rerouted via Sangre Grande" to "teal")),
    CalmAlertEntry("r4", "Roads", "ADVISORY", "Landslip Clearance — Lady Young Road", "Crews clearing debris near Lookout · TTSL ›", "1h ago", "traffic", "Slope Clearance", listOf("Use Saddle Road or Morvant bypass" to "amber", "Watch for wet road signage" to "teal")),
    CalmAlertEntry("r5", "Roads", "INFO", "Port of Spain Ferry Terminal Boarding Queue", "Accessible boarding lane open · TTSL ›", "2h ago", "traffic", "Transit Advisory", listOf("Use visual boarding displays at Gate 2" to "amber", "Arrive 30 min prior to sailing" to "teal")),
    CalmAlertEntry("r6", "Roads", "INFO", "Priority Bus Route Wet-Weather Speed Limit", "Maxi-taxi & PTSC visual alerts active · TTSL ›", "3h ago", "traffic", "Transit Notice", listOf("Allow extra commute buffer" to "amber", "Check visual stop indicators" to "teal")),

    // Utilities (5 entries)
    CalmAlertEntry("u1", "Utilities", "INFO", "WASA Low Pressure — Region 3 Restoration", "Booster maintenance in progress · TTSL ›", "22m ago", "utilities", "Utility Advisory", listOf("Store 24-hour drinking water reserve" to "amber", "Check restoration SMS relay notice" to "teal")),
    CalmAlertEntry("u2", "Utilities", "ADVISORY", "T&TEC Scheduled Feeder Maintenance — Arima", "Visual outage notice for Sector 4 · TTSL ›", "48m ago", "utilities", "Power Advisory", listOf("Charge phones & visual flash alert hubs" to "amber", "Unplug sensitive electronics" to "teal")),
    CalmAlertEntry("u3", "Utilities", "INFO", "Mobile Data Congestion — South Trinidad", "High rainfall load; SMS 999 Relay unaffected · TTSL ›", "1h ago", "utilities", "Telecom Notice", listOf("Use offline TTSL Emergency Vector if needed" to "amber", "Prefer Text 999 Relay over video calls" to "teal")),
    CalmAlertEntry("u4", "Utilities", "INFO", "San Fernando General — Visual Triage Desk Active", "On-site TTSL interpreter video kiosk online · TTSL ›", "2h ago", "utilities", "Public Service", listOf("Present Inclusave Medical ID card at desk" to "amber", "Text relay kiosk available in lobby" to "teal")),
    CalmAlertEntry("u5", "Utilities", "ADVISORY", "WASA Desalcott Line Flushing — Point Lisas", "Temporary reduced flow in Couva · TTSL ›", "4h ago", "utilities", "Water Advisory", listOf("Run tap briefly once pressure returns" to "amber", "Check official WASA schedule" to "teal"))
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
    var draftReportKind by remember { mutableStateOf("Flood") }
    var draftReportText by remember { mutableStateOf("") }
    var draftReportConsent by remember { mutableStateOf(true) }
    var communityReports by remember {
        mutableStateOf(
            listOf(
                Triple("Flood", "Standing water building near Guapo junction — caution for low vehicles.", "Corroborated (4) · 12m ago"),
                Triple("Accessibility", "Emergency shelter ramp at Arima Town Hall is clear and well-lit.", "Community Verified · 38m ago"),
                Triple("Road", "Fallen branch partially blocking eastbound lane on Southern Main Road.", "Unverified · 51m ago")
            )
        )
    }
    val hasVerifiedEmergency = notice != null && notice.verified

    // =========================================================================
    // SCREEN 2 (Right Phone): Advisory Detail & TTSL Preparedness Briefing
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
                Image(
                    painter = painterResource(id = R.drawable.logo_inclusave_mark),
                    contentDescription = "Inclusave",
                    contentScale = ContentScale.Fit,
                    modifier = Modifier.size(24.dp)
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
                        var alertVideoPosMs by remember(story.id) { mutableStateOf(0L) }
                        UniversalDualVideoBox(
                            story = story,
                            serverUrl = serverUrl,
                            isPaused = isPaused,
                            onPositionMs = { alertVideoPosMs = it },
                            onToggleMasterPlay = { isPaused = !isPaused },
                            modifier = Modifier
                                .fillMaxWidth()
                                .aspectRatio(1.50f)
                        )
                        // Exact Borderless v3 Control Strip
                        val liveAlertProgress = ((alertVideoPosMs / 60_000f).coerceIn(0.02f, 1f))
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
                                    Box(Modifier.fillMaxWidth(liveAlertProgress).height(3.dp).clip(RoundedCornerShape(99.dp)).background(Color(0xFFE2E8F0)))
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

                // Preparedness Actions (TTSL) Card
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
                            "Preparedness Actions (TTSL)",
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
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Image(
                    painter = painterResource(id = R.drawable.logo_inclusave_mark),
                    contentDescription = "Inclusave",
                    contentScale = ContentScale.Fit,
                    modifier = Modifier.size(26.dp)
                )
                Text(
                    "Alerts",
                    color = Color(0xFFF8FAFC),
                    fontSize = 20.sp,
                    fontWeight = FontWeight.SemiBold,
                    letterSpacing = (-0.35).sp
                )
            }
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
            // 2. Flagship "You Are Ready" Vigilance Hero Card — Splash-Style Glass + Off-White-to-Orange Multiply Concentric Glow
            item {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(18.dp))
                        .background(
                            if (hasVerifiedEmergency)
                                InclusaveDesignTokens.EmergencyHeroBrush
                            else
                                Brush.linearGradient(
                                    listOf(Color(0xFF14243A), Color(0xFF1A2233), Color(0xFF281D18))
                                )
                        )
                        .border(
                            1.dp,
                            if (hasVerifiedEmergency) androidx.compose.ui.graphics.SolidColor(Color(0x99EF4444)) else InclusaveDesignTokens.SpecularCardBorderBrush,
                            RoundedCornerShape(18.dp)
                        )
                ) {
                    // Off-White -> Warm Orange Multiply Gradient Overlay + Popping Concentric Radar Circles
                    if (!hasVerifiedEmergency) {
                        Canvas(modifier = Modifier.matchParentSize()) {
                            val w = size.width
                            val h = size.height
                            drawRect(
                                brush = Brush.linearGradient(
                                    colors = listOf(Color(0x38FFF8ED), Color(0x52FB923C), Color(0x3DE86F1C)),
                                    start = Offset(0f, 0f),
                                    end = Offset(w, h)
                                ),
                                blendMode = androidx.compose.ui.graphics.BlendMode.Multiply
                            )
                            val center = Offset(w * 0.86f, h * 0.72f)
                            drawCircle(
                                brush = Brush.radialGradient(
                                    colors = listOf(Color(0x40FDBA74), Color(0x222CC8F2), Color.Transparent),
                                    center = center,
                                    radius = w * 0.75f
                                ),
                                center = center,
                                radius = w * 0.75f
                            )
                            listOf(0.20f, 0.35f, 0.50f, 0.66f).forEach { r ->
                                drawCircle(
                                    color = Color(0x4DFDBA74),
                                    radius = w * r,
                                    center = center,
                                    style = Stroke(width = 1.6f)
                                )
                            }
                        }
                    }

                    Column(
                        modifier = Modifier.fillMaxWidth().padding(15.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            Row(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(99.dp))
                                    .background(if (hasVerifiedEmergency) Color(0x44EF4444) else InclusaveDesignTokens.AccentTealSurface)
                                    .padding(horizontal = 9.dp, vertical = 3.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp)
                            ) {
                                Box(Modifier.size(6.dp).clip(CircleShape).background(if (hasVerifiedEmergency) Color(0xFFEF4444) else InclusaveDesignTokens.AccentTeal))
                                Text(
                                    if (hasVerifiedEmergency) "ACTIVE EMERGENCY" else "NETWORK CLEAR · MONITORING",
                                    color = if (hasVerifiedEmergency) Color(0xFFFCA5A5) else InclusaveDesignTokens.AccentTealText,
                                    fontSize = 9.5.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    letterSpacing = 0.5.sp
                                )
                            }
                            Text("TTMS · ODPM", color = InclusaveDesignTokens.TextSecondary, fontSize = 10.5.sp, fontWeight = FontWeight.Medium)
                        }

                        Text(
                            if (hasVerifiedEmergency) notice!!.title else "You Are Ready",
                            color = InclusaveDesignTokens.TextPrimary,
                            fontSize = 22.sp,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = (-0.4).sp
                        )
                        if (hasVerifiedEmergency) {
                            Text(
                                "${notice!!.region} · Tap below for live TTSL emergency guidance.",
                                color = InclusaveDesignTokens.AccentRedText,
                                fontSize = 12.5.sp
                            )
                        }

                        // Compact 2-Button Readiness Row (Territory-derived emergency number, icons always kept!)
                        val activeEmgNum = LanguagePackManager.activeTerritory().emergencyRelay
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                            ReadinessChip(
                                label = "$activeEmgNum - Online",
                                dotColor = InclusaveDesignTokens.AccentTeal,
                                bgColor = Color(0xD90D2B33),
                                borderColor = Color(0x661AD1A8),
                                onClick = onOpenSos
                            )
                            ReadinessChip(
                                label = "Family - Ready",
                                dotColor = InclusaveDesignTokens.AccentCyan,
                                bgColor = Color(0xD910243C),
                                borderColor = Color(0x662CC8F2),
                                onClick = onOpenProfile
                            )
                        }
                    }
                }
            }

            if (alertPanel != null) {
                item { alertPanel() }
            }

            // 3. Renovated Cinematic "Ambient" Card — Consistent with Home, Label & Dynamic Status Stacked Cleanly
            item {
                val ambState by AmbientSoundListener.state.collectAsState()
                val dynamicStatus = when {
                    ambState.activeAlert != null -> ambState.activeAlert!!.type.label
                    hasVerifiedEmergency -> "Alert Active"
                    ambState.isListening -> "Listening"
                    else -> "Quiet"
                }
                val statusColor = when {
                    ambState.activeAlert != null || hasVerifiedEmergency -> InclusaveDesignTokens.AccentRedText
                    ambState.isListening -> InclusaveDesignTokens.AccentEmeraldText
                    else -> InclusaveDesignTokens.TextSecondary
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .inclusaveGlassCard(16.dp)
                        .clickable { onOpenAmbientListener() }
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(38.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(InclusaveDesignTokens.AccentTealSurface)
                            .border(0.8.dp, Color(0x551AD1A8), RoundedCornerShape(10.dp)),
                        contentAlignment = Alignment.Center
                    ) {
                        AmbientWaveformIcon(tint = InclusaveDesignTokens.AccentTealText, modifier = Modifier.size(20.dp))
                    }
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            "Ambient",
                            color = InclusaveDesignTokens.TextPrimary,
                            fontSize = 14.5.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1
                        )
                        Text(
                            dynamicStatus,
                            color = statusColor,
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1
                        )
                    }
                    // Miniature Radar Spectrum Box
                    Box(
                        Modifier
                            .size(width = 42.dp, height = 26.dp)
                            .clip(RoundedCornerShape(7.dp))
                            .background(Color(0xFF0E232B))
                            .border(0.7.dp, Color(0x451AD1A8), RoundedCornerShape(7.dp)),
                        contentAlignment = Alignment.Center
                    ) {
                        Canvas(Modifier.fillMaxSize().padding(3.dp)) {
                            val w = size.width; val h = size.height
                            drawCircle(Color(0x331AD1A8), radius = h * 0.65f, center = Offset(w * 0.5f, h * 0.9f), style = Stroke(1f))
                            drawCircle(Color(0x551AD1A8), radius = h * 0.35f, center = Offset(w * 0.5f, h * 0.9f), style = Stroke(1f))
                            listOf(0.25f to 0.3f, 0.42f to 0.65f, 0.58f to 0.85f, 0.75f to 0.45f).forEach { (fx, fh) ->
                                drawLine(Color(0xFF5EEAD4), Offset(w * fx, h), Offset(w * fx, h * (1f - fh)), strokeWidth = 2f, cap = StrokeCap.Round)
                            }
                        }
                    }
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .background(InclusaveDesignTokens.SurfaceElevated)
                            .border(0.8.dp, InclusaveDesignTokens.BorderInteractive, RoundedCornerShape(8.dp))
                            .clickable { onOpenAmbientListener() }
                            .padding(horizontal = 12.dp, vertical = 6.dp)
                    ) {
                        Text("Test", color = InclusaveDesignTokens.TextPrimary, fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold)
                    }
                }
            }

            // 4. Clean Borderless Category Tabs with Silver-White Underline (Zero Pill Shapes)
            item {
                LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(20.dp),
                    modifier = Modifier.fillMaxWidth().padding(top = 2.dp)
                ) {
                    items(listOf("All", "Weather", "Roads", "Utilities", "Community")) { cat ->
                        val active = selectedCat == cat
                        Column(
                            modifier = Modifier
                                .clickable { selectedCat = cat }
                                .padding(vertical = 6.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = if (cat == "All") "Overview" else cat,
                                color = if (active) Color(0xFFF8FAFC) else InclusaveDesignTokens.TextSecondary,
                                fontSize = 13.sp,
                                fontWeight = if (active) FontWeight.Bold else FontWeight.Medium
                            )
                            Box(
                                modifier = Modifier
                                    .width(if (active) 36.dp else 0.dp)
                                    .height(2.5.dp)
                                    .clip(RoundedCornerShape(99.dp))
                                    .background(if (active) Color(0xFFE2E8F0) else Color.Transparent)
                            )
                        }
                    }
                }
            }

            // 4b. Community Reports Screen (Clearly Distinguished from Official CAP 1.2 Alerts)
            if (selectedCat == "Community") {
                item {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .inclusaveGlassCard(14.dp)
                            .padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("Community Observations", color = InclusaveDesignTokens.TextPrimary, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                            Text(
                                "NON-OFFICIAL",
                                color = InclusaveDesignTokens.AccentAmberText,
                                fontSize = 9.5.sp,
                                fontWeight = FontWeight.ExtraBold,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(6.dp))
                                    .background(InclusaveDesignTokens.AccentAmberSurface)
                                    .padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }
                        Text(
                            "Submit local flood, road, utility, or accessibility observations. Community reports are moderated separately from official CAP 1.2 alerts.",
                            color = InclusaveDesignTokens.TextSecondary,
                            fontSize = 11.5.sp
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            listOf("Flood", "Road", "Accessibility", "Utility").forEach { kind ->
                                val sel = draftReportKind == kind
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(if (sel) InclusaveDesignTokens.AccentBlue else InclusaveDesignTokens.SurfaceElevated)
                                        .clickable { draftReportKind = kind }
                                        .padding(horizontal = 9.dp, vertical = 5.dp)
                                ) {
                                    Text(kind, color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                                }
                            }
                        }
                        OutlinedTextField(
                            value = draftReportText,
                            onValueChange = { draftReportText = it },
                            placeholder = { Text("Describe what you see in $location...", color = InclusaveDesignTokens.TextTertiary, fontSize = 12.sp) },
                            modifier = Modifier.fillMaxWidth(),
                            singleLine = true,
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedTextColor = Color.White,
                                unfocusedTextColor = Color.White,
                                focusedBorderColor = InclusaveDesignTokens.AccentCyan,
                                unfocusedBorderColor = InclusaveDesignTokens.BorderInteractive
                            )
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.clickable { draftReportConsent = !draftReportConsent }
                            ) {
                                Text(
                                    if (draftReportConsent) "☑ Share area ($location)" else "☐ Share area",
                                    color = InclusaveDesignTokens.TextSecondary,
                                    fontSize = 11.sp
                                )
                            }
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(InclusaveDesignTokens.AccentTeal)
                                    .clickable {
                                        val txt = draftReportText.trim()
                                        if (txt.isNotEmpty()) {
                                            communityReports = listOf(Triple(draftReportKind, txt, "Submitted · Pending Review")) + communityReports
                                            draftReportText = ""
                                            EchoHaptics.play(context, "confirm")
                                        }
                                    }
                                    .padding(horizontal = 12.dp, vertical = 7.dp)
                            ) {
                                Text("Submit Report", color = InclusaveDesignTokens.TextInverse, fontSize = 11.5.sp, fontWeight = FontWeight.ExtraBold)
                            }
                        }
                    }
                }
                items(communityReports) { (kind, msg, status) ->
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .inclusaveGlassCard(12.dp)
                            .padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(kind.uppercase(), color = InclusaveDesignTokens.AccentCyan, fontSize = 10.sp, fontWeight = FontWeight.ExtraBold)
                            Text(status, color = InclusaveDesignTokens.AccentAmberText, fontSize = 10.sp, fontWeight = FontWeight.SemiBold)
                        }
                        Text(msg, color = InclusaveDesignTokens.TextPrimary, fontSize = 12.5.sp)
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
                                Text("TTSL", color = Color(0xFFCBD5E1), fontSize = 9.5.sp, fontWeight = FontWeight.SemiBold)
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
