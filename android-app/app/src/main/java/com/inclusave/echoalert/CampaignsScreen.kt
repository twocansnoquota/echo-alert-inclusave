package com.inclusave.echoalert

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

data class TtslCampaign(
    val id: String,
    val title: String,
    val desc: String,
    val done: Int,
    val total: Int,
    val weeks: Int,
    val iconKind: String,
    val badgeBg: Color
)

data class TtslCampaignWord(
    val id: String,
    val word: String,
    val meaning: String,
    val status: String,
    val iconKind: String,
    val badgeBg: Color,
    val examples: List<String>
)

@Composable
fun BuildTtslCampaignsScreen(
    onBack: () -> Unit,
    onOpenLearn: () -> Unit
) {
    val ctx = androidx.compose.ui.platform.LocalContext.current
    val prefs = remember { ctx.getSharedPreferences("inclusave_campaigns", android.content.Context.MODE_PRIVATE) }
    var step by remember { mutableStateOf(prefs.getInt("step", 2).coerceIn(1, 12)) }
    var jumpOpen by remember { mutableStateOf(false) }
    LaunchedEffect(step) { prefs.edit().putInt("step", step).apply() }
    var campaigns by remember {
        mutableStateOf(
            listOf(
                TtslCampaign("everyday-1", "Everyday Words – Phase 1", "Help define, document and agree on common TTSL expressions.", 128, 250, 3, "target", Color(0xFF0E5A7A)),
                TtslCampaign("greetings", "Greetings & Courtesy", "Polite everyday greetings across Trinidad & Tobago.", 12, 20, 2, "handshake", Color(0xFF0E5A7A)),
                TtslCampaign("family", "Family & People", "Community, relatives, and classroom roles in TTSL.", 34, 50, 4, "group", Color(0xFF6D28D9)),
                TtslCampaign("food", "Food & Everyday Life", "Local dishes, market terms, and home routines.", 30, 40, 2, "food", Color(0xFFD97706))
            )
        )
    }
    val words = remember {
        listOf(
            TtslCampaignWord("rainfall", "Rainfall", "The act of rain falling from the sky.", "Pending", "rain", Color(0x2838BDF8), listOf("Heavy rainfall.", "Rainfall may cause flooding.", "The rainfall will continue today.")),
            TtslCampaignWord("family", "Family", "A group of related people.", "Accepted", "group", Color(0x337C3AED), listOf("My family lives in Arima.", "Notify family during alerts.")),
            TtslCampaignWord("school", "School", "A place for learning.", "Pending", "school", Color(0x2E10B981), listOf("New school opens for Deaf students in Port of Spain.")),
            TtslCampaignWord("help", "Help", "Support or assistance.", "In Review", "handshake", Color(0x2E0EA5E9), listOf("Request emergency help via Text 999 Relay.")),
            TtslCampaignWord("flooding", "Flooding", "Water covering normally dry land.", "Pending", "waves", Color(0x2838BDF8), listOf("Move to higher ground during flash flooding."))
        )
    }

    var activeCampaignId by remember { mutableStateOf("everyday-1") }
    var activeWordId by remember { mutableStateOf("rainfall") }
    var wordFilter by remember { mutableStateOf("All") }
    var searchQuery by remember { mutableStateOf("") }
    var showNewCampaign by remember { mutableStateOf(false) }
    var newTitle by remember { mutableStateOf("") }
    var newDesc by remember { mutableStateOf("") }
    var isRecording by remember { mutableStateOf(false) }
    var submissionIdx by remember { mutableStateOf(0) }
    var supportPct by remember { mutableStateOf(62) }

    val camp = campaigns.firstOrNull { it.id == activeCampaignId } ?: campaigns.first()
    val w = words.firstOrNull { it.id == activeWordId } ?: words.first()
    val pct = ((camp.done * 100f) / camp.total.coerceAtLeast(1)).toInt().coerceIn(0, 100)

    val stepTitles = listOf(
        "Learn & Contribute", "Build TTSL", "Current Campaign", "Word List",
        "Word Details", "Record Contribution", "Review & Submit", "Community Vote",
        "Consensus Result", "Linguistic Review", "Dictionary Entry", "From Community to AI"
    )

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFF0B101B))
    ) {
        // Aurora Texture Backgrounds on First (Step 1) and Last (Step 12) Campaign Screens
        if (step == 1 || step == 12) {
            Image(
                painter = painterResource(id = if (step == 1) R.drawable.bg_campaign_first else R.drawable.bg_campaign_last),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
            // Subtle dark scrim so foreground typography stays WCAG AAA crisp while aurora bleeds through
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color(0x4D090D18))
            )
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
        ) {
            // Translucent Campaign Header using codified InclusaveCampaignTheme typography
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(if (step == 1 || step == 12) Color(0x660B101B) else Color(0xFF0B101B))
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Icon(
                    Icons.Default.ArrowBack,
                    contentDescription = "Back",
                    tint = InclusaveCampaignTheme.HeadlineColor,
                    modifier = Modifier
                        .size(22.dp)
                        .clickable { if (step > 1) step -= 1 else onBack() }
                )
                Column(Modifier.weight(1f)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(7.dp)
                    ) {
                        Text(
                            stepTitles[(step - 1).coerceIn(0, 11)],
                            style = InclusaveCampaignTheme.HeadlineStyle.copy(fontSize = 18.sp, lineHeight = 20.sp)
                        )
                        if (step == 1 || step == 2) {
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(InclusaveCampaignTheme.CapsuleBg)
                                    .padding(horizontal = 9.dp, vertical = 2.dp)
                            ) {
                                Text(
                                    "Campaigns",
                                    color = InclusaveCampaignTheme.CapsuleText,
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }
                    Text(
                        if (step == 1) "Record signs, vote on consensus & grow the TTSL Dictionary"
                        else "Inclusave Learn · ${campaigns.size} active campaigns",
                        style = InclusaveCampaignTheme.BodyStyle.copy(fontSize = 11.sp, lineHeight = 14.5.sp)
                    )
                }
            // Sleek Obsidian Step Indicator (replaces chunky Step X/12 Jump pill)
            Column(
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .background(Color(0xFF0F0F0F))
                    .border(0.8.dp, Color(0xFF2A2A2A), RoundedCornerShape(8.dp))
                    .clickable { jumpOpen = !jumpOpen }
                    .padding(horizontal = 10.dp, vertical = 5.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(3.dp)
            ) {
                Text(
                    "$step / 12 ▾",
                    color = InclusaveDesignTokens.TextPrimary,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold
                )
                Box(
                    modifier = Modifier
                        .width(38.dp)
                        .height(2.dp)
                        .clip(RoundedCornerShape(99.dp))
                        .background(Color(0xFF27272A))
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxHeight()
                            .fillMaxWidth((step / 12f).coerceIn(0.08f, 1f))
                            .background(InclusaveDesignTokens.AccentCyan)
                    )
                }
            }
        }
        if (jumpOpen) {
            Column(
                modifier = Modifier.fillMaxWidth().background(Color(0xFF0E1525)).padding(horizontal = 12.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text("TTSL Dictionary & AI Dataset · Auto-Saved (Resume Ready)", color = Color(0xFF6EE7B7), fontSize = 11.sp, fontWeight = FontWeight.Medium)
                stepTitles.chunked(3).forEachIndexed { rIdx, rowTitles ->
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        rowTitles.forEachIndexed { cIdx, title ->
                            val sNum = rIdx * 3 + cIdx + 1
                            val isCur = sNum == step
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(if (isCur) Color(0xFF6D28D9) else Color(0xFF141B2D))
                                    .border(0.8.dp, if (isCur) Color(0xFFC084FC) else Color(0x2894A3B8), RoundedCornerShape(8.dp))
                                    .clickable { step = sNum; jumpOpen = false }
                                    .padding(horizontal = 6.dp, vertical = 6.dp)
                            ) {
                                Text("$sNum. $title", color = if (isCur) Color.White else Color(0xFFCBD5E1), fontSize = 10.sp, maxLines = 1)
                            }
                        }
                    }
                }
            }
        }

        LazyColumn(
            modifier = Modifier.weight(1f).fillMaxWidth(),
            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            when (step) {
                1 -> {
                    item {
                        // Expanded Female Interpreter Bust in Portrait Mode (242.dp) over luminous aurora backdrop
                        Box(
                            Modifier
                                .fillMaxWidth()
                                .height(242.dp)
                                .clip(RoundedCornerShape(20.dp))
                                .background(
                                    Brush.radialGradient(
                                        listOf(Color(0x558420CF), Color(0x33220747), Color(0xCC0B101B))
                                    )
                                )
                                .border(1.4.dp, InclusaveCampaignTheme.BeveledRimBrush, RoundedCornerShape(20.dp)),
                            contentAlignment = Alignment.BottomCenter
                        ) {
                            Image(
                                painter = painterResource(id = R.drawable.img_campaign_female_signer),
                                contentDescription = "TTSL Female Interpreter Guide",
                                contentScale = ContentScale.Fit,
                                alignment = Alignment.BottomCenter,
                                modifier = Modifier
                                    .fillMaxSize()
                                    .padding(top = 8.dp)
                            )
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .background(
                                        Brush.verticalGradient(
                                            listOf(Color.Transparent, Color.Transparent, Color(0x88160A2E))
                                        )
                                    )
                            )
                        }
                    }
                    item {
                        val activeCountLabel = "${campaigns.size} active ${if (campaigns.size == 1) "campaign" else "campaigns"}"
                        // Exact requested 2x2 order using the 4 cut-out glowing icon-ed button tiles:
                        // Top: Learn TTSL | Campaign   Bottom: Build TTSL | Contribute
                        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                CampaignHubTile("Learn TTSL", "News sign lessons", R.drawable.btn_tile_learn_ttsl, false, Modifier.weight(1f)) { onOpenLearn() }
                                CampaignHubTile("Campaign", activeCountLabel, R.drawable.btn_tile_campaign, true, Modifier.weight(1f)) { step = 2 }
                            }
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                CampaignHubTile("Build TTSL", "Community consensus", R.drawable.btn_tile_build_ttsl, false, Modifier.weight(1f)) { step = 2 }
                                CampaignHubTile("Contribute", "Record & submit signs", R.drawable.btn_tile_contribute, false, Modifier.weight(1f)) { step = 6 }
                            }
                        }
                    }
                }
                2 -> {
                    item {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                            CampaignSegPill("Campaigns", true) {}
                            CampaignSegPill("Mine", false) { step = 7 }
                            CampaignSegPill("Results", false) { step = 9 }
                            Spacer(Modifier.weight(1f))
                            Box(
                                Modifier
                                    .clip(RoundedCornerShape(99.dp))
                                    .background(Color(0xFF13313B))
                                    .border(0.8.dp, Color(0x552DD4BF), RoundedCornerShape(99.dp))
                                    .clickable { showNewCampaign = !showNewCampaign }
                                    .padding(horizontal = 10.dp, vertical = 5.dp)
                            ) { Text("+ New", color = Color(0xFF5EEAD4), fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold) }
                        }
                    }
                    if (showNewCampaign) {
                        item {
                            Column(
                                Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(Color(0xFF141B2D)).border(1.dp, Color(0x552DD4BF), RoundedCornerShape(16.dp)).padding(14.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text("Launch Community Campaign", color = Color(0xFF5EEAD4), fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                                OutlinedTextField(value = newTitle, onValueChange = { newTitle = it }, label = { Text("Campaign Title") }, modifier = Modifier.fillMaxWidth())
                                OutlinedTextField(value = newDesc, onValueChange = { newDesc = it }, label = { Text("Goal Description") }, modifier = Modifier.fillMaxWidth())
                                Button(
                                    onClick = {
                                        if (newTitle.isNotBlank()) {
                                            val nc = TtslCampaign("camp-${System.currentTimeMillis()}", newTitle.trim(), newDesc.trim().ifBlank { "Community-led TTSL collection." }, 0, 50, 3, "group", Color(0xFF6D28D9))
                                            campaigns = listOf(nc) + campaigns
                                            activeCampaignId = nc.id
                                            newTitle = ""; newDesc = ""; showNewCampaign = false
                                            step = 3
                                        }
                                    },
                                    modifier = Modifier.fillMaxWidth(),
                                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF7C3AED))
                                ) { Text("Create & Open Campaign", color = Color.White, fontWeight = FontWeight.SemiBold) }
                            }
                        }
                    }
                    // Featured Landscape Hero Campaign Card
                    val featured = campaigns.first()
                    val fPct = ((featured.done * 100f) / featured.total.coerceAtLeast(1)).toInt().coerceIn(0, 100)
                    item {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(205.dp)
                                .clip(RoundedCornerShape(16.dp))
                                .border(0.8.dp, Color(0x3894A3B8), RoundedCornerShape(16.dp))
                                .clickable { activeCampaignId = featured.id; step = 3 }
                        ) {
                            Image(
                                painter = painterResource(id = R.drawable.img_hero_flood),
                                contentDescription = "Trinidad Campaign Landscape",
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize()
                            )
                            Box(
                                Modifier.fillMaxSize().background(
                                    Brush.verticalGradient(listOf(Color(0x220B101B), Color(0xBA0B101B), Color(0xF50B101B)))
                                )
                            )
                            Column(
                                modifier = Modifier.align(Alignment.BottomStart).fillMaxWidth().padding(14.dp),
                                verticalArrangement = Arrangement.spacedBy(5.dp)
                            ) {
                                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                    Column(Modifier.weight(1f)) {
                                        Text("Current Campaign", color = Color(0xFF5EEAD4), fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                                        Text(featured.title, color = Color(0xFFF8FAFC), fontSize = 16.sp, fontWeight = FontWeight.SemiBold, letterSpacing = (-0.25).sp)
                                    }
                                    Box(Modifier.size(28.dp).clip(CircleShape).background(Color(0xE8F8FAFC)), contentAlignment = Alignment.Center) {
                                        Icon(Icons.Default.ChevronRight, contentDescription = null, tint = Color(0xFF0B101B), modifier = Modifier.size(18.dp))
                                    }
                                }
                                Text(featured.desc, color = Color(0xFFCBD5E1), fontSize = 11.5.sp, lineHeight = 15.sp, maxLines = 2)
                                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                    Text("${featured.done} of ${featured.total} words", color = Color(0xFFE2E8F0), fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold)
                                    Text("$fPct%", color = Color(0xFF5EEAD4), fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold)
                                }
                                LinearProgressIndicator(
                                    progress = { fPct / 100f },
                                    modifier = Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(99.dp)),
                                    color = Color(0xFF10B981),
                                    trackColor = Color(0x33FFFFFF)
                                )
                            }
                        }
                    }
                    item {
                        Text("Other Campaigns", color = Color(0xFFCBD5E1), fontSize = 13.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(top = 2.dp))
                    }
                    items(campaigns.drop(1)) { c ->
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(14.dp))
                                .background(Color(0xFF141B2D))
                                .border(0.8.dp, Color(0x2894A3B8), RoundedCornerShape(14.dp))
                                .clickable { activeCampaignId = c.id; step = 3 }
                                .padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Box(Modifier.size(38.dp).clip(RoundedCornerShape(11.dp)).background(c.badgeBg), contentAlignment = Alignment.Center) {
                                CampaignVectorGlyph(c.iconKind, Color.White, Modifier.size(20.dp))
                            }
                            Column(Modifier.weight(1f)) {
                                Text(c.title, color = Color(0xFFF8FAFC), fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                                Text("${c.done} words · Active", color = Color(0xFF94A3B8), fontSize = 11.5.sp)
                            }
                            Icon(Icons.Default.ChevronRight, contentDescription = null, tint = Color(0xFF64748B), modifier = Modifier.size(18.dp))
                        }
                    }
                }
                3 -> {
                    item {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            Box(Modifier.size(40.dp).clip(RoundedCornerShape(11.dp)).background(Color(0x26F87171)), contentAlignment = Alignment.Center) {
                                CampaignVectorGlyph("target", Color(0xFFF87171), Modifier.size(22.dp))
                            }
                            Column {
                                Text(camp.title, color = Color(0xFFF8FAFC), fontWeight = FontWeight.SemiBold, fontSize = 16.sp)
                                Text("${camp.total} words · ${camp.weeks} weeks · $pct% complete", color = Color(0xFF94A3B8), fontSize = 12.sp)
                            }
                        }
                    }
                    item {
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            CampaignSegPill("Overview", true) {}
                            CampaignSegPill("Word List", false) { step = 4 }
                            CampaignSegPill("Progress", false) { step = 9 }
                        }
                    }
                    item {
                        Column(
                            Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(Color(0xFF141B2D)).border(0.8.dp, Color(0x2894A3B8), RoundedCornerShape(16.dp)).padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Text("Campaign Goal", color = Color(0xFFF8FAFC), fontWeight = FontWeight.SemiBold, fontSize = 14.5.sp)
                            Text("Capture community usage of key everyday expressions in TTSL, reach consensus, and add them to the Inclusave TTSL Dictionary.", color = Color(0xFFCBD5E1), fontSize = 12.5.sp, lineHeight = 18.sp)
                            Text("Your Role", color = Color(0xFFF8FAFC), fontWeight = FontWeight.SemiBold, fontSize = 14.5.sp)
                            CampaignCheckRow("Record clear TTSL expressions")
                            CampaignCheckRow("Vote on community submissions")
                            CampaignCheckRow("Help refine meanings and regional usage")
                            Button(
                                onClick = { step = 4 },
                                modifier = Modifier.fillMaxWidth().height(46.dp),
                                shape = RoundedCornerShape(13.dp),
                                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF7C3AED))
                            ) { Text("Browse Word List ›", color = Color.White, fontWeight = FontWeight.SemiBold, fontSize = 14.sp) }
                        }
                    }
                }
                4 -> {
                    item {
                        OutlinedTextField(
                            value = searchQuery,
                            onValueChange = { searchQuery = it },
                            placeholder = { Text("Search words or meaning", color = Color(0xFF64748B), fontSize = 13.sp) },
                            trailingIcon = { Icon(Icons.Default.Search, contentDescription = null, tint = Color(0xFF94A3B8)) },
                            singleLine = true,
                            shape = RoundedCornerShape(99.dp),
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                    item {
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            listOf("All", "Pending", "In Review", "Accepted").forEach { f ->
                                CampaignSegPill(f, f == wordFilter) { wordFilter = f }
                            }
                        }
                    }
                    items(words.filter { (wordFilter == "All" || it.status == wordFilter) && (searchQuery.isBlank() || it.word.contains(searchQuery, true) || it.meaning.contains(searchQuery, true)) }) { item ->
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(14.dp))
                                .background(Color(0xFF141B2D))
                                .border(0.8.dp, Color(0x2894A3B8), RoundedCornerShape(14.dp))
                                .clickable { activeWordId = item.id; step = 5 }
                                .padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(11.dp)
                        ) {
                            Box(Modifier.size(38.dp).clip(RoundedCornerShape(11.dp)).background(item.badgeBg), contentAlignment = Alignment.Center) {
                                CampaignVectorGlyph(item.iconKind, Color(0xFFE2E8F0), Modifier.size(20.dp))
                            }
                            Column(Modifier.weight(1f)) {
                                Text(item.word, color = Color(0xFFF8FAFC), fontWeight = FontWeight.SemiBold, fontSize = 14.5.sp)
                                Text(item.meaning, color = Color(0xFF94A3B8), fontSize = 11.5.sp, maxLines = 1)
                            }
                            val (pillBg, pillFg) = when (item.status) {
                                "Accepted" -> Color(0x3310B981) to Color(0xFF6EE7B7)
                                "In Review" -> Color(0x3394A3B8) to Color(0xFFCBD5E1)
                                else -> Color(0x33F59E0B) to Color(0xFFFCD34D)
                            }
                            Box(Modifier.clip(RoundedCornerShape(99.dp)).background(pillBg).padding(horizontal = 9.dp, vertical = 3.dp)) {
                                Text(item.status, color = pillFg, fontSize = 10.5.sp, fontWeight = FontWeight.SemiBold)
                            }
                            Icon(Icons.Default.ChevronRight, contentDescription = null, tint = Color(0xFF64748B), modifier = Modifier.size(16.dp))
                        }
                    }
                }
                5 -> {
                    item {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            Box(Modifier.size(40.dp).clip(RoundedCornerShape(11.dp)).background(w.badgeBg), contentAlignment = Alignment.Center) {
                                CampaignVectorGlyph(w.iconKind, Color(0xFFE2E8F0), Modifier.size(21.dp))
                            }
                            Column {
                                Text(w.word, color = Color(0xFFF8FAFC), fontWeight = FontWeight.SemiBold, fontSize = 17.sp)
                                Text(w.meaning, color = Color(0xFF94A3B8), fontSize = 12.sp)
                            }
                        }
                    }
                    item { ViewfinderSignerFrame(heightDp = 185, isRecording = false) }
                    item {
                        Column(
                            Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(Color(0xFF141B2D)).border(0.8.dp, Color(0x2894A3B8), RoundedCornerShape(16.dp)).padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text("Example Usage", color = Color(0xFFF8FAFC), fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                            w.examples.forEach { ex -> Text("• $ex", color = Color(0xFFCBD5E1), fontSize = 12.5.sp) }
                            Spacer(Modifier.height(6.dp))
                            Button(
                                onClick = { step = 6 },
                                modifier = Modifier.fillMaxWidth().height(46.dp),
                                shape = RoundedCornerShape(13.dp),
                                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF7C3AED))
                            ) { Text("Contribute Your Version ›", color = Color.White, fontWeight = FontWeight.SemiBold) }
                        }
                    }
                }
                6 -> {
                    item { CampaignThreeStepBar(activeStep = 1) }
                    item { ViewfinderSignerFrame(heightDp = 215, isRecording = isRecording) }
                    item {
                        Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), horizontalArrangement = Arrangement.SpaceEvenly, verticalAlignment = Alignment.CenterVertically) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.clickable { isRecording = false }) {
                                Box(Modifier.size(40.dp).clip(CircleShape).border(1.2.dp, Color(0x6694A3B8), CircleShape), contentAlignment = Alignment.Center) {
                                    CircularSeekIcon(forward = false, tint = Color(0xFFE2E8F0), modifier = Modifier.size(20.dp))
                                }
                                Text("Retake", color = Color(0xFF94A3B8), fontSize = 11.sp, modifier = Modifier.padding(top = 4.dp))
                            }
                            Box(
                                Modifier
                                    .size(62.dp)
                                    .clip(CircleShape)
                                    .background(Color(0xFFEF4444))
                                    .border(3.dp, Color.White, CircleShape)
                                    .clickable { isRecording = !isRecording },
                                contentAlignment = Alignment.Center
                            ) {
                                Box(Modifier.size(20.dp).clip(RoundedCornerShape(if (isRecording) 4.dp else 99.dp)).background(Color.White))
                            }
                            Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.clickable { isRecording = false; step = 7 }) {
                                Box(Modifier.size(40.dp).clip(CircleShape).border(1.2.dp, Color(0x6694A3B8), CircleShape), contentAlignment = Alignment.Center) {
                                    Icon(Icons.Default.PlayArrow, contentDescription = "Preview", tint = Color(0xFFE2E8F0), modifier = Modifier.size(20.dp))
                                }
                                Text("Preview", color = Color(0xFF94A3B8), fontSize = 11.sp, modifier = Modifier.padding(top = 4.dp))
                            }
                        }
                    }
                    item {
                        Column(
                            Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(Color(0xFF141B2D)).border(0.8.dp, Color(0x2894A3B8), RoundedCornerShape(16.dp)).padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text("Recording Tips", color = Color(0xFFF8FAFC), fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                            CampaignCheckRow("Good lighting and a plain background")
                            CampaignCheckRow("Keep hands, face and upper body in view")
                            CampaignCheckRow("Sign naturally as you would in everyday use")
                        }
                    }
                }
                7 -> {
                    item { CampaignThreeStepBar(activeStep = 2) }
                    item { ViewfinderSignerFrame(heightDp = 180, isRecording = false) }
                    item {
                        Column(
                            Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(Color(0xFF141B2D)).border(0.8.dp, Color(0x2894A3B8), RoundedCornerShape(16.dp)).padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text("Is your recording ready?", color = Color(0xFFF8FAFC), fontWeight = FontWeight.SemiBold, fontSize = 14.5.sp)
                            CampaignCheckRow("The signing is clear and natural")
                            CampaignCheckRow("The meaning matches \"${w.word}\"")
                            CampaignCheckRow("I consent to its use for TTSL Dictionary & AI training")
                            Button(
                                onClick = { step = 8 },
                                modifier = Modifier.fillMaxWidth().height(46.dp),
                                shape = RoundedCornerShape(13.dp),
                                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF7C3AED))
                            ) { Text("Submit Contribution ›", color = Color.White, fontWeight = FontWeight.SemiBold) }
                        }
                    }
                }
                8 -> {
                    item { ViewfinderSignerFrame(heightDp = 185, isRecording = false) }
                    item {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            CampaignSegPill("‹ Prev", false) { submissionIdx = (submissionIdx + 2) % 3 }
                            Text("Submission ${listOf("A", "B", "C")[submissionIdx]} (${submissionIdx + 1} of 3)", color = Color(0xFFE2E8F0), fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                            CampaignSegPill("Next ›", false) { submissionIdx = (submissionIdx + 1) % 3 }
                        }
                    }
                    item {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            Button(onClick = { supportPct = (supportPct + 2).coerceAtMost(96); step = 9 }, modifier = Modifier.weight(1f).height(46.dp), shape = RoundedCornerShape(13.dp), colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF059669))) {
                                Text("Support", color = Color.White, fontWeight = FontWeight.SemiBold)
                            }
                            Button(onClick = { step = 9 }, modifier = Modifier.weight(1f).height(46.dp), shape = RoundedCornerShape(13.dp), colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFDC2626))) {
                                Text("Not Preferred", color = Color.White, fontWeight = FontWeight.SemiBold)
                            }
                        }
                    }
                }
                9 -> {
                    item {
                        Row(
                            Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(Color(0x2410B981)).border(1.dp, Color(0x6610B981), RoundedCornerShape(16.dp)).padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Box(Modifier.size(26.dp).clip(CircleShape).background(Color(0xFF10B981)), contentAlignment = Alignment.Center) {
                                Icon(Icons.Default.Check, contentDescription = null, tint = Color(0xFF052E16), modifier = Modifier.size(16.dp))
                            }
                            Column {
                                Text("Consensus Achieved", color = Color(0xFF6EE7B7), fontWeight = FontWeight.SemiBold, fontSize = 15.sp)
                                Text("Submission A accepted ($supportPct% community support)", color = Color(0xFFE2E8F0), fontSize = 12.sp)
                            }
                        }
                    }
                    item {
                        Column(
                            Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(Color(0xFF141B2D)).border(0.8.dp, Color(0x2894A3B8), RoundedCornerShape(16.dp)).padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Text("Vote Breakdown — ${w.word}", color = Color(0xFFF8FAFC), fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                            ConsensusBarRow("A", supportPct, Color(0xFF10B981), "Accepted")
                            ConsensusBarRow("B", 20, Color(0xFF38BDF8), null)
                            ConsensusBarRow("C", 10, Color(0xFF64748B), null)
                            Button(onClick = { step = 10 }, modifier = Modifier.fillMaxWidth().height(46.dp), shape = RoundedCornerShape(13.dp), colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF7C3AED))) {
                                Text("Proceed to Linguistic Review ›", color = Color.White, fontWeight = FontWeight.SemiBold)
                            }
                        }
                    }
                }
                10 -> {
                    item {
                        Column(
                            Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(Color(0xFF141B2D)).border(0.8.dp, Color(0x2894A3B8), RoundedCornerShape(16.dp)).padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Box(Modifier.clip(RoundedCornerShape(99.dp)).background(Color(0xFF7C3AED)).padding(horizontal = 12.dp, vertical = 4.dp)) {
                                Text("In Linguistic Review", color = Color.White, fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold)
                            }
                            Text("Now being reviewed by the TTSL Language Panel for:", color = Color(0xFFCBD5E1), fontSize = 12.5.sp)
                            CampaignCheckRow("Meaning and everyday usage accuracy")
                            CampaignCheckRow("Linguistic & grammatical consistency")
                            CampaignCheckRow("Regional variation notes (Trinidad & Tobago)")
                            CampaignCheckRow("Educational & broadcast suitability")
                            Button(onClick = { step = 11 }, modifier = Modifier.fillMaxWidth().height(46.dp), shape = RoundedCornerShape(13.dp), colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF7C3AED))) {
                                Text("View Official Dictionary Entry ›", color = Color.White, fontWeight = FontWeight.SemiBold)
                            }
                        }
                    }
                }
                11 -> {
                    item {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            Text(w.word, color = Color(0xFFF8FAFC), fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
                            Box(Modifier.clip(RoundedCornerShape(99.dp)).background(Color(0x3310B981)).padding(horizontal = 10.dp, vertical = 4.dp)) {
                                Text("Added to Dictionary", color = Color(0xFF6EE7B7), fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                            }
                        }
                    }
                    item { ViewfinderSignerFrame(heightDp = 175, isRecording = false) }
                    item {
                        Column(
                            Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(Color(0xFF141B2D)).border(0.8.dp, Color(0x2894A3B8), RoundedCornerShape(16.dp)).padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            listOf("Meaning & Usage", "Example Sentences", "Related Words", "Regional Variations").forEach { rowTitle ->
                                Row(
                                    Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).background(Color(0xFF1B253A)).padding(horizontal = 12.dp, vertical = 10.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(rowTitle, color = Color(0xFFE2E8F0), fontSize = 13.sp, fontWeight = FontWeight.Medium)
                                    Icon(Icons.Default.ChevronRight, contentDescription = null, tint = Color(0xFF94A3B8), modifier = Modifier.size(16.dp))
                                }
                            }
                            Button(onClick = { step = 12 }, modifier = Modifier.fillMaxWidth().height(46.dp), shape = RoundedCornerShape(13.dp), colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF7C3AED))) {
                                Text("See AI Dataset Impact ›", color = Color.White, fontWeight = FontWeight.SemiBold)
                            }
                        }
                    }
                }
                else -> {
                    item {
                        Column(
                            Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(Brush.verticalGradient(listOf(Color(0x556D28D9), Color(0xFF141B2D)))).border(0.8.dp, Color(0x45A855F7), RoundedCornerShape(18.dp)).padding(18.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            CampaignVectorGlyph("layers", Color(0xFFC084FC), Modifier.size(32.dp))
                            Text("Contributes to the TTSL AI Model", color = Color(0xFFF8FAFC), fontSize = 17.sp, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center)
                            Text("Every validated community sign strengthens open Trinidad & Tobago Sign Language recognition.", color = Color(0xFFCBD5E1), fontSize = 12.sp, textAlign = TextAlign.Center)
                        }
                    }
                    item {
                        Column(
                            Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(Color(0xFF141B2D)).border(0.8.dp, Color(0x2894A3B8), RoundedCornerShape(16.dp)).padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            CampaignCheckRow("Community consensus achieved")
                            CampaignCheckRow("Linguistic panel verification")
                            CampaignCheckRow("Added to Official TTSL Dictionary")
                            CampaignCheckRow("Included in open training dataset")
                            CampaignCheckRow("Improves real-time sign understanding")
                            Button(onClick = { step = 2 }, modifier = Modifier.fillMaxWidth().height(46.dp), shape = RoundedCornerShape(13.dp), colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF7C3AED))) {
                                Text("Back to Active Campaigns", color = Color.White, fontWeight = FontWeight.SemiBold)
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
private fun CampaignSegPill(label: String, active: Boolean, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(99.dp))
            .background(if (active) Color(0xFF7C3AED) else Color(0xFF141B2D))
            .border(0.8.dp, if (active) Color(0xFFA855F7) else Color(0x2894A3B8), RoundedCornerShape(99.dp))
            .clickable { onClick() }
            .padding(horizontal = 12.dp, vertical = 6.dp)
    ) {
        Text(label, color = if (active) Color.White else Color(0xFF94A3B8), fontSize = 11.5.sp, fontWeight = if (active) FontWeight.SemiBold else FontWeight.Medium)
    }
}

@Composable
private fun CampaignThreeStepBar(activeStep: Int) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        listOf(1 to "1 Record", 2 to "2 Review", 3 to "3 Submit").forEach { (n, label) ->
            val sel = n == activeStep
            Box(
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(99.dp))
                    .background(if (sel) Color(0xFF7C3AED) else Color(0xFF141B2D))
                    .border(0.8.dp, if (sel) Color(0xFFA855F7) else Color(0x2894A3B8), RoundedCornerShape(99.dp))
                    .padding(vertical = 6.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(label, color = if (sel) Color.White else Color(0xFF94A3B8), fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold)
            }
        }
    }
}

@Composable
private fun CampaignCheckRow(text: String) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(9.dp)) {
        Box(Modifier.size(18.dp).clip(CircleShape).background(Color(0xFF10B981)), contentAlignment = Alignment.Center) {
            Icon(Icons.Default.Check, contentDescription = null, tint = Color(0xFF052E16), modifier = Modifier.size(12.dp))
        }
        Text(text, color = Color(0xFFE2E8F0), fontSize = 12.5.sp)
    }
}

@Composable
private fun ConsensusBarRow(letter: String, pct: Int, color: Color, badge: String?) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Box(Modifier.size(24.dp).clip(CircleShape).background(Color(0xFF1B253A)), contentAlignment = Alignment.Center) {
            Text(letter, color = Color.White, fontSize = 11.5.sp, fontWeight = FontWeight.Bold)
        }
        LinearProgressIndicator(
            progress = { (pct / 100f).coerceIn(0f, 1f) },
            modifier = Modifier.weight(1f).height(8.dp).clip(RoundedCornerShape(99.dp)),
            color = color,
            trackColor = Color(0xFF0B101B)
        )
        Text("$pct%", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
        if (badge != null) {
            Box(Modifier.clip(RoundedCornerShape(99.dp)).background(Color(0x3310B981)).padding(horizontal = 7.dp, vertical = 2.dp)) {
                Text(badge, color = Color(0xFF6EE7B7), fontSize = 10.sp, fontWeight = FontWeight.SemiBold)
            }
        }
    }
}

@Composable
private fun ViewfinderSignerFrame(heightDp: Int, isRecording: Boolean) {
    Box(
        Modifier
            .fillMaxWidth()
            .height(heightDp.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(Brush.verticalGradient(listOf(Color(0xFF151226), Color(0xFF050810)))),
        contentAlignment = Alignment.BottomCenter
    ) {
        Image(
            painter = painterResource(id = R.drawable.img_campaign_female_signer),
            contentDescription = "TTSL Female Interpreter",
            contentScale = ContentScale.Fit,
            alignment = Alignment.BottomCenter,
            modifier = Modifier.fillMaxSize().padding(top = 6.dp)
        )
        FullscreenCornerIcon(tint = Color(0xCCF8FAFC), modifier = Modifier.fillMaxSize().padding(12.dp))
        if (isRecording) {
            var elapsedSec by remember { mutableStateOf(0) }
            LaunchedEffect(isRecording) {
                while (isRecording) {
                    kotlinx.coroutines.delay(1000L)
                    elapsedSec += 1
                }
            }
            Row(
                Modifier.align(Alignment.TopEnd).padding(10.dp).clip(RoundedCornerShape(99.dp)).background(Color(0xCC0B101B)).padding(horizontal = 9.dp, vertical = 3.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                Box(Modifier.size(7.dp).clip(CircleShape).background(Color(0xFFEF4444)))
                Text(InclusaveConfig.formatElapsedMmSs(elapsedSec), color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
            }
        }
    }
}

@Composable
private fun CampaignHubTile(
    title: String,
    subtitle: String,
    iconRes: Int,
    highlighted: Boolean,
    modifier: Modifier,
    onClick: () -> Unit
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(20.dp))
            .background(Color(0x990A0D18))
            .border(
                if (highlighted) 1.5.dp else 1.dp,
                if (highlighted) InclusaveCampaignTheme.BeveledRimBrush else Color(0x40D7A5FF).let { Brush.linearGradient(listOf(it, Color(0x227C3AED))) },
                RoundedCornerShape(20.dp)
            )
            .clickable { onClick() }
            .padding(10.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(7.dp)
    ) {
        Image(
            painter = painterResource(id = iconRes),
            contentDescription = title,
            contentScale = ContentScale.Crop,
            modifier = Modifier
                .fillMaxWidth(0.74f)
                .aspectRatio(1f)
                .clip(RoundedCornerShape(18.dp))
        )
        Text(
            text = title,
            style = InclusaveCampaignTheme.ButtonTitleStyle.copy(fontSize = 15.sp),
            textAlign = TextAlign.Center,
            maxLines = 1
        )
        Text(
            text = subtitle,
            style = InclusaveCampaignTheme.BodyStyle.copy(fontSize = 11.sp, lineHeight = 14.sp),
            textAlign = TextAlign.Center,
            maxLines = 1
        )
    }
}

@Composable
private fun CampaignVectorGlyph(kind: String, tint: Color, modifier: Modifier = Modifier.size(20.dp)) {
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val sw = w * 0.09f
        val st = Stroke(width = sw, cap = StrokeCap.Round, join = StrokeJoin.Round)
        when (kind) {
            "target" -> {
                drawCircle(tint, radius = w * 0.40f, style = st)
                drawCircle(tint, radius = w * 0.22f, style = st)
                drawCircle(tint, radius = w * 0.08f)
            }
            "group" -> {
                drawCircle(tint, radius = w * 0.14f, center = Offset(w * 0.38f, h * 0.34f), style = st)
                drawArc(tint, startAngle = 190f, sweepAngle = 160f, useCenter = false, topLeft = Offset(w * 0.12f, h * 0.56f), size = androidx.compose.ui.geometry.Size(w * 0.52f, h * 0.42f), style = st)
                drawCircle(tint, radius = w * 0.11f, center = Offset(w * 0.72f, h * 0.40f), style = st)
                drawArc(tint, startAngle = 210f, sweepAngle = 130f, useCenter = false, topLeft = Offset(w * 0.52f, h * 0.60f), size = androidx.compose.ui.geometry.Size(w * 0.38f, h * 0.36f), style = st)
            }
            "layers" -> {
                val p1 = Path().apply { moveTo(w * 0.5f, h * 0.14f); lineTo(w * 0.88f, h * 0.34f); lineTo(w * 0.5f, h * 0.54f); lineTo(w * 0.12f, h * 0.34f); close() }
                drawPath(p1, tint, style = st)
                val p2 = Path().apply { moveTo(w * 0.14f, h * 0.54f); lineTo(w * 0.5f, h * 0.72f); lineTo(w * 0.86f, h * 0.54f) }
                drawPath(p2, tint, style = st)
                val p3 = Path().apply { moveTo(w * 0.14f, h * 0.72f); lineTo(w * 0.5f, h * 0.90f); lineTo(w * 0.86f, h * 0.72f) }
                drawPath(p3, tint, style = st)
            }
            "book" -> {
                val p = Path().apply {
                    moveTo(w * 0.12f, h * 0.24f); lineTo(w * 0.48f, h * 0.24f); lineTo(w * 0.48f, h * 0.80f); lineTo(w * 0.12f, h * 0.80f); close()
                    moveTo(w * 0.52f, h * 0.24f); lineTo(w * 0.88f, h * 0.24f); lineTo(w * 0.88f, h * 0.80f); lineTo(w * 0.52f, h * 0.80f); close()
                }
                drawPath(p, tint, style = st)
            }
            "rain" -> {
                drawArc(tint, startAngle = 180f, sweepAngle = 180f, useCenter = false, topLeft = Offset(w * 0.16f, h * 0.18f), size = androidx.compose.ui.geometry.Size(w * 0.68f, h * 0.44f), style = st)
                drawLine(tint, Offset(w * 0.16f, h * 0.54f), Offset(w * 0.84f, h * 0.54f), strokeWidth = sw, cap = StrokeCap.Round)
                listOf(0.32f, 0.52f, 0.72f).forEach { x ->
                    drawLine(tint, Offset(w * x, h * 0.68f), Offset(w * (x - 0.06f), h * 0.86f), strokeWidth = sw, cap = StrokeCap.Round)
                }
            }
            else -> {
                // Clean diamond/badge fallback for handshake, school, food, waves
                val p = Path().apply { moveTo(w * 0.20f, h * 0.52f); lineTo(w * 0.44f, h * 0.74f); lineTo(w * 0.82f, h * 0.28f) }
                drawPath(p, tint, style = st)
            }
        }
    }
}
