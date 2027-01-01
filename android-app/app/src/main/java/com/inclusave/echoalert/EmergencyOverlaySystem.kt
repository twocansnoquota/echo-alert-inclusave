package com.inclusave.echoalert

import android.content.res.Configuration
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.zIndex

/**
 * Global Persistent Floating Red Emergency Banner.
 * - Drops down automatically and remains fixed at the top of EVERY screen (except Alerts Hub)
 *   until the user completes the proper clear/acknowledge procedure or Mission Control clears it.
 * - Tapping anywhere on the banner drops down the zero-scroll Emergency Particulars Modal.
 * - Tapping the trailing menu arrow (`›`) navigates directly to the Alerts Hub screen.
 */
@Composable
fun GlobalFloatingEmergencyBanner(
    notice: EmergencyNotice,
    visible: Boolean,
    onOpenEmergencyModal: () -> Unit,
    onNavigateToAlertsHub: () -> Unit,
    modifier: Modifier = Modifier
) {
    AnimatedVisibility(
        visible = visible,
        enter = slideInVertically(animationSpec = tween(260)) { -it } + fadeIn(tween(220)),
        exit = slideOutVertically(animationSpec = tween(200)) { -it } + fadeOut(tween(180)),
        modifier = modifier
            .fillMaxWidth()
            .zIndex(90f)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(horizontal = 8.dp, vertical = 6.dp)
                .shadow(16.dp, RoundedCornerShape(14.dp), ambientColor = Color(0xFFEF4444), spotColor = Color(0xFFDC2626))
                .clip(RoundedCornerShape(14.dp))
                .background(
                    Brush.horizontalGradient(
                        listOf(Color(0xFF991B1B), Color(0xFFDC2626), Color(0xFF7F1D1D))
                    )
                )
                .border(1.8.dp, Color(0xFFFCA5A5), RoundedCornerShape(14.dp))
                .clickable { onOpenEmergencyModal() }
                .padding(start = 12.dp, end = 6.dp, top = 9.dp, bottom = 9.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // Unmistakable high-contrast emergency beacon badge (steady, zero rapid strobing — Photosensitivity Safe)
            Box(
                modifier = Modifier
                    .size(34.dp)
                    .clip(CircleShape)
                    .background(Color(0xFF450A0A))
                    .border(1.5.dp, Color(0xFFFECACA), CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Text("⚠", color = Color(0xFFFEF08A), fontSize = 17.sp, fontWeight = FontWeight.Black)
            }

            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(4.dp))
                            .background(Color(0xFF450A0A))
                            .padding(horizontal = 5.dp, vertical = 1.dp)
                    ) {
                        Text(
                            "EMERGENCY · TIER ${notice.tier}",
                            color = Color(0xFFFEF08A),
                            fontSize = 9.5.sp,
                            fontWeight = FontWeight.Black,
                            letterSpacing = 0.5.sp
                        )
                    }
                    Text(
                        notice.region,
                        color = Color(0xFFFECACA),
                        fontSize = 10.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Text(
                    notice.title,
                    color = Color.White,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.ExtraBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    "Tap banner for TTSL video & details · Tap › for Alerts Hub",
                    color = Color(0xFFFEE2E2),
                    fontSize = 10.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            // Dedicated Menu Arrow -> navigates directly to Alerts Hub
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(Color(0x66450A0A))
                    .border(1.dp, Color(0x88FECACA), RoundedCornerShape(10.dp))
                    .clickable { onNavigateToAlertsHub() },
                contentAlignment = Alignment.Center
            ) {
                Text("›", color = Color.White, fontSize = 24.sp, fontWeight = FontWeight.ExtraBold)
            }
        }
    }
}

/**
 * Zero-Scroll, All-Layout, All-Orientation Emergency Particulars Modal.
 * - Portrait: Live TTSL Sign Interpreter video panel on top + all emergency particulars & action buttons below (0 scrolling).
 * - Landscape: Side-by-side (52% TTSL Video Left / 48% Emergency Particulars & Actions Right) — 0 scrolling.
 */
@Composable
fun EmergencyParticularsModal(
    notice: EmergencyNotice,
    serverUrl: String,
    tslUnavailable: Boolean,
    onDismissToBanner: () -> Unit,
    onClearAlertProcedure: () -> Unit,
    onOpenAlertsHub: () -> Unit,
    onOpenSos: () -> Unit
) {
    val cfg = LocalConfiguration.current
    val isLandscape = cfg.orientation == Configuration.ORIENTATION_LANDSCAPE

    // Construct a verified emergency dual-feed story with TTSL interpreter video
    val emergencyStory = remember(notice.id, notice.title, notice.actionText) {
        NewsStory(
            id = "emg-${notice.id}",
            category = "Emergency",
            headline = notice.title,
            summary = notice.actionText,
            body = notice.actionText,
            duration = "LIVE",
            isLive = true,
            isBreaking = true,
            isLiveStream = true,
            tslApproved = true,
            sceneKind = "FLOOD",
            videoUrl = "/v1/media/stream/flooded_suburban_street_rising_w_acd54f5d.mp4",
            tslVideoUrl = "/v1/media/stream/signing_severe_flooding_safety_a_e1d54f5d.mp4",
            syncManifest = null
        )
    }

    Dialog(
        onDismissRequest = onDismissToBanner,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            dismissOnBackPress = true,
            dismissOnClickOutside = true
        )
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color(0xCC1A0404))
                .padding(horizontal = if (isLandscape) 12.dp else 10.dp, vertical = if (isLandscape) 8.dp else 18.dp),
            contentAlignment = Alignment.Center
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth(if (isLandscape) 0.96f else 0.98f)
                    .fillMaxHeight(if (isLandscape) 0.94f else 0.88f)
                    .shadow(24.dp, RoundedCornerShape(20.dp), ambientColor = Color(0xFFEF4444), spotColor = Color(0xFFDC2626))
                    .clip(RoundedCornerShape(20.dp))
                    .background(
                        Brush.verticalGradient(
                            listOf(Color(0xFF450A0A), Color(0xFF28070B), Color(0xFF14050A))
                        )
                    )
                    .border(2.dp, Color(0xFFEF4444), RoundedCornerShape(20.dp))
                    .padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                // Compact Red Alert Header Bar
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(6.dp))
                                .background(Color(0xFFDC2626))
                                .padding(horizontal = 8.dp, vertical = 3.dp)
                        ) {
                            Text(
                                "⚠ VERIFIED CAP 1.2 · TIER ${notice.tier}",
                                color = Color.White,
                                fontSize = 10.5.sp,
                                fontWeight = FontWeight.Black,
                                letterSpacing = 0.5.sp
                            )
                        }
                        Text(
                            notice.issuer,
                            color = Color(0xFFFCA5A5),
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Box(
                        modifier = Modifier
                            .size(28.dp)
                            .clip(CircleShape)
                            .background(Color(0x55000000))
                            .border(1.dp, Color(0x88FCA5A5), CircleShape)
                            .clickable { onDismissToBanner() },
                        contentAlignment = Alignment.Center
                    ) {
                        Text("✕", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    }
                }

                // Responsive Body: Zero scrolling in BOTH Landscape (Side-by-Side) and Portrait (Stacked)
                val videoPanel: @Composable (Modifier) -> Unit = { mod ->
                    Box(
                        modifier = mod
                            .clip(RoundedCornerShape(14.dp))
                            .background(Color(0xFF060913))
                            .border(1.5.dp, Color(0x99F87171), RoundedCornerShape(14.dp))
                    ) {
                        UniversalDualVideoBox(
                            story = emergencyStory,
                            serverUrl = serverUrl,
                            isPaused = false,
                            tslUnavailable = tslUnavailable,
                            defaultVertical = false,
                            modifier = Modifier.fillMaxSize()
                        )
                        Box(
                            modifier = Modifier
                                .align(Alignment.TopStart)
                                .padding(6.dp)
                                .clip(RoundedCornerShape(6.dp))
                                .background(Color(0xD9991B1B))
                                .padding(horizontal = 7.dp, vertical = 2.dp)
                        ) {
                            Text("● LIVE TTSL EMERGENCY SIGNING", color = Color.White, fontSize = 9.5.sp, fontWeight = FontWeight.ExtraBold)
                        }
                    }
                }

                val particularsPanel: @Composable (Modifier) -> Unit = { mod ->
                    Column(
                        modifier = mod,
                        verticalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(
                                notice.title,
                                color = Color.White,
                                fontSize = if (isLandscape) 16.sp else 17.5.sp,
                                lineHeight = if (isLandscape) 20.sp else 22.sp,
                                fontWeight = FontWeight.ExtraBold,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(6.dp))
                                        .background(Color(0x44EF4444))
                                        .border(0.8.dp, Color(0x88FCA5A5), RoundedCornerShape(6.dp))
                                        .padding(horizontal = 7.dp, vertical = 2.dp)
                                ) {
                                    Text("Area: ${notice.region}", color = Color(0xFFFEE2E2), fontSize = 11.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                                }
                                Text(
                                    "Synced: ${notice.lastSyncedUtc.take(16)}",
                                    color = Color(0xFFFCA5A5),
                                    fontSize = 10.sp,
                                    maxLines = 1
                                )
                            }
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(Color(0x55000000))
                                    .border(0.8.dp, Color(0x55FCA5A5), RoundedCornerShape(10.dp))
                                    .padding(10.dp)
                            ) {
                                Text(
                                    notice.actionText,
                                    color = Color(0xFFFEF2F2),
                                    fontSize = if (isLandscape) 12.5.sp else 13.5.sp,
                                    lineHeight = if (isLandscape) 17.sp else 18.5.sp,
                                    fontWeight = FontWeight.Medium,
                                    maxLines = 4,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }

                        // Action Controls Row (Always visible, zero scroll!)
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(Color(0xFFDC2626))
                                        .border(1.dp, Color(0xFFFCA5A5), RoundedCornerShape(10.dp))
                                        .clickable { onOpenSos() }
                                        .padding(vertical = 10.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text("🆘 Open SOS / 999", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.ExtraBold)
                                }
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(Color(0xFF1E293B))
                                        .border(1.dp, Color(0x6694A3B8), RoundedCornerShape(10.dp))
                                        .clickable { onOpenAlertsHub() }
                                        .padding(vertical = 10.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text("Alerts Hub ›", color = Color(0xFFE2E8F0), fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                }
                            }
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(Color(0xFF0F172A))
                                    .border(1.dp, Color(0x88FDE047), RoundedCornerShape(10.dp))
                                    .clickable { onClearAlertProcedure() }
                                    .padding(vertical = 10.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    "✓ Acknowledge & Clear Alert Banner",
                                    color = Color(0xFFFEF08A),
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.ExtraBold
                                )
                            }
                        }
                    }
                }

                if (isLandscape) {
                    Row(
                        modifier = Modifier.fillMaxWidth().weight(1f),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        videoPanel(Modifier.weight(0.52f).fillMaxHeight())
                        particularsPanel(Modifier.weight(0.48f).fillMaxHeight())
                    }
                } else {
                    Column(
                        modifier = Modifier.fillMaxWidth().weight(1f),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        videoPanel(Modifier.fillMaxWidth().weight(0.48f))
                        particularsPanel(Modifier.fillMaxWidth().weight(0.52f))
                    }
                }
            }
        }
    }
}
