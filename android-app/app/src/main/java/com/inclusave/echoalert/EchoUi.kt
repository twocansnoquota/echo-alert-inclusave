package com.inclusave.echoalert

import android.Manifest
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties

/** One colour scheme for every default Material control, so buttons, fields and dialogs match the app. */
object EchoTheme {
    val colors = darkColorScheme(
        primary = Color(0xFF0A6FC2),
        onPrimary = Color.White,
        primaryContainer = InclusaveTokens.SelectedFill,
        onPrimaryContainer = Color.White,
        secondary = Color(0xFF93C5FD),
        onSecondary = Color(0xFF04121F),
        background = InclusaveTokens.BgNavy,
        onBackground = Color.White,
        surface = InclusaveTokens.PanelNavy,
        onSurface = Color.White,
        surfaceVariant = Color(0xFF1B253A),
        onSurfaceVariant = InclusaveTokens.TextMuted,
        outline = Color(0xFF475569),
        error = Color(0xFFFF9B9B),
        onError = Color(0xFF3B0D12)
    )
}

private val CardShape = RoundedCornerShape(10.dp)
private val ChipSelectedFill = Color(0xFF27272A)
private val ChipIdleFill = Color(0xFF141416)

@Composable
fun EchoSection(title: String, subtitle: String? = null, content: @Composable ColumnScope.() -> Unit) {
    Column(
        Modifier
            .fillMaxWidth()
            .clip(CardShape)
            .background(Color(0xFF0F0F0F))
            .border(0.8.dp, Color(0xFF262626), CardShape)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Text(title, color = Color(0xFFF4F4F5), fontSize = 13.sp, fontWeight = FontWeight.Bold, letterSpacing = (-0.1).sp)
        if (subtitle != null) {
            Text(subtitle, color = Color(0xFFA1A1AA), fontSize = 11.sp, lineHeight = 15.sp)
        }
        HorizontalDivider(color = Color(0xFF222222), thickness = 0.6.dp)
        content()
    }
}

@Composable
fun EchoToggleRow(title: String, detail: String?, checked: Boolean, enabled: Boolean = true, onChange: (Boolean) -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = 42.dp)
            .alpha(if (enabled) 1f else 0.5f)
            .toggleable(value = checked, enabled = enabled, role = Role.Switch, onValueChange = onChange)
            .padding(vertical = 3.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, color = Color(0xFFF4F4F5), fontSize = 12.5.sp, fontWeight = FontWeight.Medium)
            if (detail != null) Text(detail, color = Color(0xFF9CA3AF), fontSize = 11.sp, lineHeight = 14.sp)
        }
        Text(if (checked) "On" else "Off", color = if (checked) InclusaveDesignTokens.AccentCyan else Color(0xFF71717A), fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
        Switch(
            checked = checked,
            onCheckedChange = null,
            colors = SwitchDefaults.colors(
                checkedThumbColor = Color.White,
                checkedTrackColor = Color(0xFF10B981),
                uncheckedThumbColor = Color(0xFFA1A1AA),
                uncheckedTrackColor = Color(0xFF27272A)
            )
        )
    }
}

@Composable
fun EchoChoice(label: String, detail: String? = null, selected: Boolean, onSelect: () -> Unit) {
    val shape = RoundedCornerShape(8.dp)
    Row(
        Modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = 40.dp)
            .clip(shape)
            .background(if (selected) ChipSelectedFill else ChipIdleFill)
            .border(0.8.dp, if (selected) InclusaveDesignTokens.AccentCyan else Color(0xFF262626), shape)
            .selectable(selected = selected, role = Role.RadioButton, onClick = onSelect)
            .padding(horizontal = 10.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Column(Modifier.weight(1f)) {
            Text(label, color = if (selected) Color.White else Color(0xFFD4D4D8), fontSize = 12.sp, fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium)
            if (detail != null) Text(detail, color = Color(0xFF9CA3AF), fontSize = 10.5.sp)
        }
        if (selected) {
            Text("✓", color = InclusaveDesignTokens.AccentCyan, fontSize = 13.sp, fontWeight = FontWeight.ExtraBold)
        }
    }
}

@Composable
fun EchoNotice(text: String, title: String? = null, tone: String = "info", live: Boolean = false) {
    val bg = when (tone) {
        "warn" -> Color(0xFF3A2A05)
        "bad" -> Color(0xFF3B0D12)
        "good" -> Color(0xFF053B2A)
        else -> Color(0xFF0B2239)
    }
    val edge = when (tone) {
        "warn" -> InclusaveTokens.WarnYellow
        "bad" -> Color(0xFFF87171)
        "good" -> Color(0xFF4ADE80)
        else -> InclusaveTokens.AccentCyan
    }
    val shape = RoundedCornerShape(12.dp)
    val base = Modifier
        .fillMaxWidth()
        .clip(shape)
        .background(bg)
        .border(1.5.dp, edge, shape)
        .padding(14.dp)
    Column(
        if (live) base.semantics { liveRegion = LiveRegionMode.Polite } else base,
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        if (title != null) Text(title, color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.Bold)
        Text(text, color = Color(0xFFE2E8F0), fontSize = 14.sp)
    }
}

@Composable
fun EchoButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, danger: Boolean = false, enabled: Boolean = true) {
    Button(
        onClick = onClick,
        enabled = enabled,
        modifier = modifier.fillMaxWidth().defaultMinSize(minHeight = 52.dp),
        shape = RoundedCornerShape(14.dp),
        colors = ButtonDefaults.buttonColors(
            containerColor = if (danger) InclusaveTokens.AlertRed else Color(0xFF0A6FC2),
            contentColor = Color.White
        )
    ) {
        Text(text, fontSize = 16.sp, fontWeight = FontWeight.Bold)
    }
}

@Composable
fun EchoGhostButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
    OutlinedButton(
        onClick = onClick,
        modifier = modifier.defaultMinSize(minHeight = 48.dp),
        shape = RoundedCornerShape(14.dp)
    ) {
        Text(text, color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
    }
}

private fun openSms(context: Context, body: String) {
    try {
        val i = Intent(Intent.ACTION_SENDTO, Uri.parse("smsto:"))
        i.putExtra("sms_body", body)
        i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        context.startActivity(i)
    } catch (_: Exception) {
        try {
            val send = Intent(Intent.ACTION_SEND)
            send.type = "text/plain"
            send.putExtra(Intent.EXTRA_TEXT, body)
            val chooser = Intent.createChooser(send, "Share your SOS")
            chooser.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(chooser)
        } catch (_: Exception) {
        }
    }
}

/** Ask for help. Works with or without a connection, never tells the user to phone. */
@Composable
fun EchoSosScreen(
    landmark: String,
    onLandmark: (String) -> Unit,
    mediaAttached: Boolean,
    onToggleMedia: () -> Unit,
    mediaConsented: Boolean,
    onMediaConsent: (Boolean) -> Unit,
    familyConsented: Boolean,
    onFamilyConsent: (Boolean) -> Unit,
    statusText: String?,
    online: Boolean,
    alertTitle: String?,
    onSend: () -> Unit,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val notSent = EchoCopy.isNotSent(statusText)
    val smsBody = "SOS. I need help. I am at: " + landmark + ". Please send help."
    LazyColumn(
        Modifier.fillMaxSize().padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    androidx.compose.foundation.Image(
                        painter = androidx.compose.ui.res.painterResource(id = R.drawable.logo_inclusave_mark),
                        contentDescription = "Inclusave",
                        contentScale = androidx.compose.ui.layout.ContentScale.Fit,
                        modifier = Modifier.size(28.dp)
                    )
                    Text("Ask for help", color = Color.White, fontSize = 26.sp, fontWeight = FontWeight.ExtraBold)
                }
                EchoGhostButton("←", onBack)
            }
        }
        item {
            EchoNotice(
                title = "Test mode",
                text = "This SOS goes to the Echo Alert test platform. It does not contact emergency services. In a real emergency, send a text to someone you trust or ask a person nearby.",
                tone = "warn"
            )
        }
        if (alertTitle != null) {
            item { EchoNotice(title = "Active alert", text = alertTitle + ". Your SOS stays here. Nothing is lost.", tone = "bad") }
        }
        if (statusText != null) {
            item {
                if (notSent) {
                    EchoNotice(title = "Not sent yet", text = statusText.removePrefix("Not sent yet.").trim() + " You can also text it below.", tone = "warn", live = true)
                } else {
                    EchoNotice(title = "Sent", text = statusText, tone = "good", live = true)
                }
            }
        } else if (!online) {
            item { EchoNotice(title = "You are offline", text = "If it cannot send, your message is saved on this phone and sent when you are back online. You can also text it below.", tone = "warn", live = true) }
        }
        item {
            EchoSection("Where are you?", "A landmark or a floor is enough. Your phone location is added when available.") {
                OutlinedTextField(
                    value = landmark,
                    onValueChange = onLandmark,
                    label = { Text("Location or landmark") },
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }
        item {
            EchoSection("What to include") {
                EchoToggleRow("Attach a photo", "Kept on this phone until you choose to send it.", mediaAttached) { onToggleMedia() }
                EchoToggleRow("Send the photo with my SOS", "Only if a photo is attached.", mediaConsented, enabled = mediaAttached, onChange = onMediaConsent)
                EchoToggleRow("Tell my family circle", "They get a text that you asked for help.", familyConsented, onChange = onFamilyConsent)
            }
        }
        item { EchoButton("Send SOS", onSend, danger = (alertTitle != null), modifier = Modifier.defaultMinSize(minHeight = 60.dp)) }
        item {
            EchoSection("No signal? Send it as a text", "Opens your messages with the words already written. Choose who to send it to.") {
                Text(smsBody, color = Color(0xFFE2E8F0), fontSize = 15.sp)
                EchoButton("Open a text message", { openSms(context, smsBody) })
            }
        }
        item { Spacer(Modifier.height(24.dp)) }
    }
}

/** A calm, readable settings page. Large targets, plain words, one setting per row. */
@Composable
fun EchoSettingsScreen(
    onDone: () -> Unit,
    signCode: String, onSignCode: (String) -> Unit,
    captionsEnabled: Boolean, onCaptions: (Boolean) -> Unit,
    hapticsEnabled: Boolean, onHaptics: (Boolean) -> Unit,
    autoplay: Boolean, onAutoplay: (Boolean) -> Unit,
    signZoomMode: Int, onSignZoom: (Int) -> Unit,
    pipInlayMode: String, onPipInlay: (String) -> Unit,
    signerCaptionMode: String, onSignerCaption: (String) -> Unit,
    textScale: Float, onTextScale: (Float) -> Unit,
    fullLandscapeNav: Boolean, onFullLandscapeNav: (Boolean) -> Unit,
    navLabels: Boolean, onNavLabels: (Boolean) -> Unit,
    compactHeaderMode: Boolean, onCompactHeader: (Boolean) -> Unit,
    defaultRightSection: String, onDefaultRightSection: (String) -> Unit,
    online: Boolean,
    serverUrl: String, onServerUrl: (String) -> Unit,
    bootstrapBeaconUrl: String = "", onBootstrapBeaconUrl: (String) -> Unit = {},
    effectiveStreamBaseUrl: String = serverUrl,
    remoteConfig: RemoteConfigPayload = RemoteConfigPayload(),
    updateStatusText: String? = null,
    onInstallUpdate: (() -> Unit)? = null,
    onSync: () -> Unit,
    emergencyActive: Boolean, onEmergencyActive: (Boolean) -> Unit,
    amberVisible: Boolean, onAmberVisible: (Boolean) -> Unit,
    systemLive: Boolean, onSystemLive: (Boolean) -> Unit,
    simulateOffline: Boolean, onSimulateOffline: (Boolean) -> Unit,
    simulateTslUnavailable: Boolean, onSimulateTsl: (Boolean) -> Unit
) {
    val context = LocalContext.current
    var notifOk by remember { mutableStateOf(EchoNotify.canPost(context)) }
    val permLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { _ ->
        notifOk = EchoNotify.canPost(context)
    }
    val hasVibrator = remember { EchoHaptics.hasVibrator(context) }

    LazyColumn(
        Modifier.fillMaxSize().padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    androidx.compose.foundation.Image(
                        painter = androidx.compose.ui.res.painterResource(id = R.drawable.logo_inclusave_mark),
                        contentDescription = "Inclusave",
                        contentScale = androidx.compose.ui.layout.ContentScale.Fit,
                        modifier = Modifier.size(28.dp)
                    )
                    Text("Settings", color = Color.White, fontSize = 26.sp, fontWeight = FontWeight.ExtraBold)
                }
                EchoGhostButton("Done", onDone)
            }
        }
        item {
            EchoSection("Video clarity & framing", "Prevent video stretching during split-slider resize or screen rotation.") {
                EchoToggleRow(
                    title = "Lock video aspect ratio (No stretch)",
                    detail = "Preserves native HD video proportions when resizing panes or rotating. Turn off to roll back to full-frame fill.",
                    checked = InclusaveConfig.lockVideoAspectRatio,
                    onChange = { InclusaveConfig.setLockVideoAspectRatio(context, it) }
                )
            }
        }
        item {
            EchoSection("Emergency readiness", "Check that an alert can reach you.") {
                EchoNotice(
                    title = if (online) "Connected" else "Offline",
                    text = if (online) "Alerts and news are updating." else "Showing saved items. Alerts cannot be checked until you are back online.",
                    tone = if (online) "good" else "warn",
                    live = true
                )
                if (notifOk) {
                    EchoNotice(title = "Emergency alerts are on", text = "Your phone can show an alert on the lock screen.", tone = "good")
                } else {
                    EchoNotice(title = "Emergency alerts are off", text = "Your phone will not buzz or show an alert when the app is closed.", tone = "bad")
                    EchoButton("Turn on emergency alerts", {
                        if (Build.VERSION.SDK_INT >= 33) permLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                        else EchoNotify.openSystemSettings(context)
                    })
                    EchoGhostButton("Open phone settings", { EchoNotify.openSystemSettings(context) }, Modifier.fillMaxWidth())
                }
                if (!hasVibrator) {
                    EchoNotice(title = "No vibration on this device", text = "Alerts will use the screen and notifications only.", tone = "warn")
                }
                Text("Feel the alerts", color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    EchoGhostButton("Extreme", { EchoHaptics.preview(context, "extreme") }, Modifier.weight(1f))
                    EchoGhostButton("Severe", { EchoHaptics.preview(context, "severe") }, Modifier.weight(1f))
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    EchoGhostButton("Moderate", { EchoHaptics.preview(context, "moderate") }, Modifier.weight(1f))
                    EchoGhostButton("Done / sent", { EchoHaptics.preview(context, "confirm") }, Modifier.weight(1f))
                }
            }
        }
        item {
            EchoSection("Sign language", "Choose how signed video is shown.") {
                EchoChoice("Trinidad and Tobago Sign Language (TTSL)", null, signCode == "TTSL") { onSignCode("TTSL") }
                EchoChoice("Tobago Regional Variant (TTSL)", null, signCode == "TTSL_TOBAGO") { onSignCode("TTSL_TOBAGO") }
                EchoChoice("Off", "Text and captions only.", signCode == "NONE") { onSignCode("NONE") }
            }
        }
        item {
            EchoSection("Captions and playback") {
                EchoToggleRow("Captions", "Show words on every video.", captionsEnabled, onChange = onCaptions)
                EchoToggleRow("Play videos when opened", "Start a story as soon as you open it.", autoplay, onChange = onAutoplay)
                var wideCtrl by remember { mutableStateOf(EchoPrefs.get(context).wideVideoControls) }
                EchoToggleRow("Wider video control surface", "Larger playback buttons and thicker timeline.", wideCtrl) {
                    wideCtrl = it
                    EchoPrefs.get(context).wideVideoControls = it
                }
            }
        }
        item {
            EchoSection("Text size", "Makes words larger across the whole app.") {
                EchoChoice("Standard", null, textScale < 1.05f) { onTextScale(1f) }
                EchoChoice("Large", null, textScale >= 1.05f && textScale < 1.2f) { onTextScale(1.15f) }
                EchoChoice("Larger", null, textScale >= 1.2f && textScale < 1.4f) { onTextScale(1.3f) }
                EchoChoice("Largest", null, textScale >= 1.4f) { onTextScale(1.5f) }
            }
        }
        item {
            EchoSection("Alerts and vibration") {
                EchoToggleRow("Vibration feedback", "Severe and Extreme alerts always vibrate. This controls lighter feedback such as confirmations.", hapticsEnabled, onChange = onHaptics)
                Text("This app never flashes or strobes.", color = InclusaveTokens.TextMuted, fontSize = 14.sp)
            }
        }
        item {
            EchoSection("Sign window", "Where the interpreter appears on a story.") {
                EchoChoice("Small, in the corner", null, signZoomMode == 0) { onSignZoom(0) }
                EchoChoice("Larger, in the corner", "Shows fewer stories below.", signZoomMode == 1) { onSignZoom(1) }
                EchoChoice("Below the video", "Largest view. Shows one story below.", signZoomMode == 2) { onSignZoom(2) }
            }
        }
        item {
            EchoSection("Side-by-side video") {
                EchoChoice("Side by side", "Recommended. No corner window.", pipInlayMode == "off") { onPipInlay("off") }
                EchoChoice("Blurred corner hint", "Tap to open side by side.", pipInlayMode == "blur") { onPipInlay("blur") }
                EchoChoice("Corner window", "Classic picture-in-picture.", pipInlayMode == "classic") { onPipInlay("classic") }
            }
        }
        item {
            EchoSection("Signer captions") {
                EchoChoice("Captions with sign gloss", "Default.", signerCaptionMode == "dual_gloss") { onSignerCaption("dual_gloss") }
                EchoChoice("Same captions as the video", null, signerCaptionMode == "mirror") { onSignerCaption("mirror") }
                EchoChoice("Compact captions and gloss", null, signerCaptionMode == "gloss_only") { onSignerCaption("gloss_only") }
            }
        }
        item {
            EchoSection("Navigation bar") {
                EchoToggleRow("Show names under icons", "Names are hidden to save space. Screen readers still announce each button.", navLabels, onChange = onNavLabels)
            }
        }
        item { EchoStyleChoices("Bottom bar highlight", "The colour behind the button you are on.", EchoStyle.navSchemes.map { it.key to it.label }, EchoStyle.navKey) { EchoStyle.navKey = it } }
        item { EchoStyleChoices("Bottom bar icons", "Pick the look of the icons.", EchoStyle.iconSets, EchoStyle.iconSet) { EchoStyle.iconSet = it } }
        item { EchoStyleChoices("Bottom bar icon size", null, EchoStyle.iconSizes, EchoStyle.iconSize) { EchoStyle.iconSize = it } }
        item { EchoStyleChoices("Bottom bar icon colour", "Applies to the buttons you are not on.", EchoStyle.iconColors.map { it.key to it.label }, EchoStyle.iconColor) { EchoStyle.iconColor = it } }
        item { EchoStyleChoices("LIVE and BREAKING colour", "The tags on videos and stories.", EchoStyle.liveSchemes.map { it.key to it.label }, EchoStyle.liveKey) { EchoStyle.liveKey = it } }
        item {
            EchoSection("Landscape layout") {
                EchoToggleRow("Full navigation bar", "Home, Alerts, Watch, SOS, Saved and Settings in landscape.", fullLandscapeNav, onChange = onFullLandscapeNav)
                EchoToggleRow("Compact header", "Categories and search share one line.", compactHeaderMode, onChange = onCompactHeader)
                EchoChoice("Top stories open first", null, defaultRightSection == "top_stories") { onDefaultRightSection("top_stories") }
                EchoChoice("Community news opens first", null, defaultRightSection == "community") { onDefaultRightSection("community") }
            }
        }
        item {
            val a11yCtx = androidx.compose.ui.platform.LocalContext.current
            val a11yPrefs = remember { a11yCtx.getSharedPreferences("inclusave_a11y_prefs", android.content.Context.MODE_PRIVATE) }
            var highContrastAaa by remember { mutableStateOf(a11yPrefs.getBoolean("high_contrast_aaa", false)) }
            var reducedMotion by remember { mutableStateOf(a11yPrefs.getBoolean("reduced_motion", false)) }
            var enlargedTargets by remember { mutableStateOf(a11yPrefs.getBoolean("enlarged_targets_64dp", false)) }
            EchoSection(
                "Universal Accessibility (WCAG 2.2 AAA)",
                "Configurable without disclosing disability. Persists across OTA upgrades."
            ) {
                EchoToggleRow("High-Contrast AAA Mode (14:1+)", "Maximizes caption and border contrast for bright sunlight or low vision.", highContrastAaa) {
                    highContrastAaa = it
                    a11yPrefs.edit().putBoolean("high_contrast_aaa", it).apply()
                }
                EchoToggleRow("Reduced Motion", "Disables spring transitions and ambient pulses (prefers-reduced-motion).", reducedMotion) {
                    reducedMotion = it
                    a11yPrefs.edit().putBoolean("reduced_motion", it).apply()
                }
                EchoToggleRow("Enlarged Touch Targets (64×64 dp)", "Expands interactive controls above the 48dp WCAG 2.2 SC 2.5.8 baseline.", enlargedTargets) {
                    enlargedTargets = it
                    a11yPrefs.edit().putBoolean("enlarged_targets_64dp", it).apply()
                }
            }
        }
        item {
            TerritoryAndLanguagePackCard(ctx = androidx.compose.ui.platform.LocalContext.current)
        }
        item {
            OpenSourceAiAndTelemetryCard(ctx = androidx.compose.ui.platform.LocalContext.current)
        }
        item {
            EchoSection("Cloud & Media CDN", "Managed centrally by Inclusave Mission Control.") {
                val curVer = remember { AppUpdater.currentVersionCode(context) }
                val cdnActive = InclusaveConfig.mediaCdnBaseUrl.isNotBlank()
                EchoNotice(
                    title = if (cdnActive) "Cloudflare R2 Edge CDN Active" else "Primary Inclusave Origin Active",
                    text = if (cdnActive) {
                        "Streaming dual-feed TTSL videos via Mission Control CDN (${InclusaveConfig.cdnProvider.uppercase()}) with 150 MB on-device cache."
                    } else {
                        "Connected to Inclusave core servers with 150 MB on-device media cache. External CDN can be switched centrally in Mission Control."
                    },
                    tone = "good"
                )
                Text(
                    "Config: ${InclusaveConfig.configVersion} · Poll: ${remoteConfig.pollIntervalSec}s · App vCode $curVer",
                    color = InclusaveTokens.TextMuted,
                    fontSize = 11.sp
                )
                if (!updateStatusText.isNullOrBlank()) {
                    Text(updateStatusText, color = Color(0xFFFDE047), fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                }
                if (onInstallUpdate != null && remoteConfig.latestVersionCode > curVer && remoteConfig.apkUrl.isNotBlank()) {
                    EchoButton("Install Mission Control Update (v${remoteConfig.latestVersionCode})", onInstallUpdate)
                }
                EchoButton(if (simulateOffline) "Offline. Using saved items" else "Sync Now", onSync)
            }
        }
        item {
            EchoSection("Test controls", "For demonstrations and testing only.") {
                EchoToggleRow("Show the test emergency", "Shows the red emergency alert.", emergencyActive, onChange = onEmergencyActive)
                EchoToggleRow("Show the amber caution bar", null, amberVisible, onChange = onAmberVisible)
                EchoToggleRow("Show the live badge on Watch", null, systemLive, onChange = onSystemLive)
                EchoToggleRow("Pretend to be offline", "Shows how the app looks with no connection.", simulateOffline, onChange = onSimulateOffline)
                EchoToggleRow("Pretend sign video is unavailable", "Shows captions only.", simulateTslUnavailable, onChange = onSimulateTsl)
            }
        }
        item { Spacer(Modifier.height(24.dp)) }
    }
}

/** First-run welcome: pick how you like to read and be alerted, and turn on emergency alerts. */
@Composable
fun EchoOnboarding(onFinish: (String) -> Unit) {
    val context = LocalContext.current
    var profile by remember { mutableStateOf("deaf") }
    var notifOk by remember { mutableStateOf(EchoNotify.canPost(context)) }
    val permLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { _ ->
        notifOk = EchoNotify.canPost(context)
    }
    Dialog(
        onDismissRequest = { },
        properties = DialogProperties(dismissOnBackPress = false, dismissOnClickOutside = false, usePlatformDefaultWidth = false)
    ) {
        Column(
            Modifier
                .fillMaxSize()
                .background(InclusaveTokens.BgNavy)
                .systemBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Text("Welcome to Echo Alert", color = Color.White, fontSize = 28.sp, fontWeight = FontWeight.ExtraBold)
            Text(
                "Signed news and emergency alerts, made for Deaf and hard of hearing people. Choose what suits you. You can change it any time in Settings.",
                color = InclusaveTokens.TextMuted, fontSize = 16.sp
            )
            EchoSection("How do you like to use it?") {
                EchoChoice("Deaf. Sign language first", "Sign video large, captions on, strong vibration.", profile == "deaf") { profile = "deaf" }
                EchoChoice("Hard of hearing. Captions first", "Captions on, sign video off, strong vibration.", profile == "hoh") { profile = "hoh" }
                EchoChoice("Deaf-blind or low vision", "Larger text, screen reader friendly, strong vibration.", profile == "db") { profile = "db" }
                EchoChoice("I will set it up myself", "Keeps the standard settings.", profile == "custom") { profile = "custom" }
            }
            EchoSection("Emergency alerts", "So an alert can reach you even when you are not looking at the app.") {
                if (notifOk) {
                    EchoNotice(title = "Emergency alerts are on", text = "Your phone can show an alert on the lock screen.", tone = "good", live = true)
                } else {
                    EchoButton("Turn on emergency alerts", {
                        if (Build.VERSION.SDK_INT >= 33) permLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                        else EchoNotify.openSystemSettings(context)
                    })
                }
                EchoGhostButton("Feel a Severe alert", { EchoHaptics.preview(context, "severe") }, Modifier.fillMaxWidth())
            }
            EchoButton("Get started", { onFinish(profile) }, modifier = Modifier.defaultMinSize(minHeight = 58.dp))
            Spacer(Modifier.height(12.dp))
        }
    }
}


@Composable
private fun EchoStyleChoices(title: String, subtitle: String?, options: List<Pair<String, String>>, current: String, onPick: (String) -> Unit) {
    val ctx = LocalContext.current
    EchoSection(title, subtitle) {
        options.forEach { (key, label) ->
            EchoChoice(label, null, current == key) { onPick(key); EchoStyle.persist(EchoPrefs.get(ctx)) }
        }
    }
}

/** Look and feel the user can change in Settings: bottom bar highlight and icons, plus the LIVE and BREAKING colour. */
object EchoStyle {
    class NavScheme(val key: String, val label: String, val stops: List<Color>, val border: Color, val content: Color)
    class LiveScheme(val key: String, val label: String, val top: Color, val bottom: Color, val text: Color)
    class IconColor(val key: String, val label: String, val color: Color?)

    val navSchemes = listOf(
        NavScheme("midnight", "Dark slate (Calm)", listOf(Color(0xFF163354), Color(0xFF0E223B), Color(0xFF09172A)), Color(0x857DD3FC), Color(0xFFE0F2FE)),
        NavScheme("chrome", "Chrome", listOf(Color(0xFFF8FAFC), Color(0xFFC3CBD5), Color(0xFF8D98A5), Color(0xFFD5DBE2), Color(0xFFEFF2F6)), Color(0xFFF1F5F9), Color(0xFF0B1B2E)),
        NavScheme("ocean", "Ocean blue", listOf(Color(0xFF0EA5E9), Color(0xFF0C7CD6), Color(0xFF05478E)), Color(0xFF67E8F9), Color.White),
        NavScheme("emerald", "Emerald", listOf(Color(0xFF16A34A), Color(0xFF15803D), Color(0xFF14532D)), Color(0xFFBBF7D0), Color.White),
        NavScheme("sunset", "Sunset", listOf(Color(0xFFEA580C), Color(0xFFC2410C), Color(0xFF9A3412)), Color(0xFFFED7AA), Color.White),
        NavScheme("violet", "Violet", listOf(Color(0xFF8B5CF6), Color(0xFF6D28D9), Color(0xFF4C1D95)), Color(0xFFDDD6FE), Color.White),
        NavScheme("gold", "Gold", listOf(Color(0xFFFDE68A), Color(0xFFFBBF24), Color(0xFFD97706)), Color(0xFFFEF3C7), Color(0xFF1F1300))
    )
    val liveSchemes = listOf(
        LiveScheme("green", "Lively green", Color(0xFF2BD96B), Color(0xFF12A150), Color(0xFF05260F)),
        LiveScheme("blue", "Ocean blue", Color(0xFF0A6FC2), Color(0xFF055FA8), Color.White),
        LiveScheme("teal", "Teal", Color(0xFF2DD4BF), Color(0xFF0F9E8E), Color(0xFF03211D)),
        LiveScheme("amber", "Amber", Color(0xFFFBBF24), Color(0xFFD97706), Color(0xFF2A1500)),
        LiveScheme("violet", "Violet", Color(0xFF8B5CF6), Color(0xFF6D28D9), Color.White)
    )
    val iconSets = listOf("classic" to "Classic line icons", "emoji" to "Colour emoji", "symbols" to "Simple symbols")
    val iconSizes = listOf("s" to "Small", "m" to "Normal", "l" to "Large", "xl" to "Extra large")
    val iconColors = listOf(
        IconColor("auto", "Automatic", null),
        IconColor("white", "White", Color(0xFFFFFFFF)),
        IconColor("cyan", "Cyan", Color(0xFF67E8F9)),
        IconColor("gold", "Gold", Color(0xFFFBBF24)),
        IconColor("mint", "Mint", Color(0xFF6EE7B7)),
        IconColor("pink", "Pink", Color(0xFFF9A8D4))
    )

    private val navKeyState = mutableStateOf("midnight")
    private val liveKeyState = mutableStateOf("green")
    private val iconSetState = mutableStateOf("classic")
    private val iconSizeState = mutableStateOf("m")
    private val iconColorState = mutableStateOf("auto")
    private val labelsState = mutableStateOf(false)

    var navKey: String
        get() = navKeyState.value
        set(v) { navKeyState.value = v }
    var liveKey: String
        get() = liveKeyState.value
        set(v) { liveKeyState.value = v }
    var iconSet: String
        get() = iconSetState.value
        set(v) { iconSetState.value = v }
    var iconSize: String
        get() = iconSizeState.value
        set(v) { iconSizeState.value = v }
    var iconColor: String
        get() = iconColorState.value
        set(v) { iconColorState.value = v }
    var navLabels: Boolean
        get() = labelsState.value
        set(v) { labelsState.value = v }

    val nav: NavScheme get() = navSchemes.firstOrNull { it.key == navKey } ?: navSchemes[0]
    val live: LiveScheme get() = liveSchemes.firstOrNull { it.key == liveKey } ?: liveSchemes[0]
    val liveText: Color get() = live.text
    val iconScale: Float get() = when (iconSize) { "s" -> 0.85f; "l" -> 1.2f; "xl" -> 1.4f; else -> 1f }
    val iconTint: Color? get() = iconColors.firstOrNull { it.key == iconColor }?.color

    fun liveBrush(): androidx.compose.ui.graphics.Brush = androidx.compose.ui.graphics.Brush.verticalGradient(listOf(live.top, live.bottom))
    fun navBrush(): androidx.compose.ui.graphics.Brush = androidx.compose.ui.graphics.Brush.verticalGradient(nav.stops)

    fun glyph(kind: String, set: String): String =
        if (set == "emoji") when (kind) {
            "Home" -> "🏠"; "Alerts" -> "🔔"; "Learn" -> "🎓"; "Watch" -> "▶️"; "SOS" -> "🆘"; "Saved" -> "🔖"; "Settings" -> "⚙️"; else -> "☰"
        } else when (kind) {
            "Home" -> "⌂"; "Alerts" -> "⚠"; "Learn" -> "✎"; "Watch" -> "▶"; "SOS" -> "✚"; "Saved" -> "☆"; "Settings" -> "⚙"; else -> "☰"
        }

    fun load(p: EchoPrefs) {
        navKey = p.navScheme; liveKey = p.liveScheme; iconSet = p.navIconSet
        iconSize = p.navIconSize; iconColor = p.navIconColor; navLabels = p.navLabels
    }

    fun persist(p: EchoPrefs) {
        p.navScheme = navKey; p.liveScheme = liveKey; p.navIconSet = iconSet
        p.navIconSize = iconSize; p.navIconColor = iconColor; p.navLabels = navLabels
    }
}
