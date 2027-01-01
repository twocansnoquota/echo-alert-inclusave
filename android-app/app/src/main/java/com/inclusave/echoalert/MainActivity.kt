package com.inclusave.echoalert

import android.Manifest
import android.app.Activity
import android.app.KeyguardManager
import android.content.Context
import android.content.res.Configuration
import android.os.Bundle
import kotlinx.coroutines.isActive
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class MainActivity : ComponentActivity() {
    override fun onStart() {
        super.onStart()
        EchoAlertFx.foreground = true
    }
    override fun onStop() {
        super.onStop()
        EchoAlertFx.foreground = false
    }

    @OptIn(ExperimentalMaterial3Api::class)
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.O_MR1) {
            setShowWhenLocked(true)
            setTurnScreenOn(true)
            getSystemService(android.app.KeyguardManager::class.java)?.requestDismissKeyguard(this, null)
        } else {
            @Suppress("DEPRECATION")
            window.addFlags(
                android.view.WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED or
                    android.view.WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON
            )
        }
        // Enforce dark Inclusave matte-obsidian v4 system bars
        window.statusBarColor = android.graphics.Color.parseColor("#0B101B")
        window.navigationBarColor = android.graphics.Color.parseColor("#0E1525")
        androidx.core.view.WindowCompat.getInsetsController(window, window.decorView).apply {
            isAppearanceLightStatusBars = false
            isAppearanceLightNavigationBars = false
        }
        setContent {
            var textScale by remember { mutableStateOf(EchoPrefs.get(this@MainActivity).textScale) }
            var showSplash by remember { mutableStateOf(true) }
            var showOnboarding by remember { mutableStateOf(!EchoPrefs.get(this@MainActivity).onboarded) }
            MaterialTheme(colorScheme = InclusaveDarkColorScheme, typography = InclusaveTypography) {
                if (showSplash) {
                    InclusaveSplashOverlay(onFinished = { showSplash = false })
                    return@MaterialTheme
                }
                val baseDensity = LocalDensity.current
                CompositionLocalProvider(LocalDensity provides Density(baseDensity.density, baseDensity.fontScale * textScale)) {
                val scope = rememberCoroutineScope()
                var serverUrl by remember { mutableStateOf(EchoPrefs.get(this@MainActivity).serverUrl) }
                var bootstrapBeaconUrl by remember { mutableStateOf(EchoPrefs.get(this@MainActivity).bootstrapBeaconUrl) }
                var savedStreamOverride by remember { mutableStateOf(EchoPrefs.get(this@MainActivity).streamBaseUrlOverride) }
                var selectedCategory by remember { mutableStateOf("Latest") }
                var selectedTab by remember { mutableStateOf("Home") }
                var currentRoute by remember { mutableStateOf("Main") }
                var p2ReturnRoute by remember { mutableStateOf("Main") }
                var activeStory by remember { mutableStateOf<NewsStory?>(null) }
                var leadIdx by remember { mutableStateOf(0) }

                var signZoomMode by remember { mutableStateOf(EchoPrefs.get(this@MainActivity).signZoomMode) } // 0 = 1x PiP, 1 = 1.5x PiP, 2 = Docked Below Video
                var storiesHorizontal by remember { mutableStateOf(true) }
                var emergencyActive by remember { mutableStateOf(false) }
                var showAmbientListener by remember { mutableStateOf(false) }
                var showCategoriesDialog by remember { mutableStateOf(false) }
                var remoteConfig by remember { mutableStateOf(RemoteConfigPayload(streamBaseUrl = savedStreamOverride)) }
                var dismissedBroadcastMsg by remember { mutableStateOf<String?>(null) }
                var updateStatusMsg by remember { mutableStateOf<String?>(null) }
                var isDownloadingUpdate by remember { mutableStateOf(false) }
                val currentVersionCode = remember { AppUpdater.currentVersionCode(this@MainActivity) }
                val effectiveStreamBaseUrl = remoteConfig.streamBaseUrl
                    .ifBlank { savedStreamOverride }
                    .ifBlank { serverUrl }
                val micPermissionLauncher = rememberLauncherForActivityResult(
                    ActivityResultContracts.RequestPermission()
                ) { granted ->
                    if (granted) AmbientListenerService.begin(this@MainActivity)
                }
                var amberState by remember { mutableStateOf(AmberSegmentState()) }
                var showAmberModal by remember { mutableStateOf(false) }
                var categoriesList by remember { mutableStateOf(DemoSeedData.defaultCategories) }
                var playingStoryId by remember { mutableStateOf<String?>(if (EchoPrefs.get(this@MainActivity).autoplay) "3f9a1102-1122-4455-8899-abcdef010000" else null) }
                var pausedStoryId by remember { mutableStateOf<String?>(null) }
                var autoplayMainVideo by remember { mutableStateOf(EchoPrefs.get(this@MainActivity).autoplay) }
                var alertDrawerExpanded by remember { mutableStateOf(false) }
                var previewActionId by remember { mutableStateOf<String?>(null) }
                var panelActionId by remember { mutableStateOf<String?>(null) }
                var alertPanelPaused by remember { mutableStateOf(false) }
                var bottomNavRevealed by remember { mutableStateOf(false) }
                var safeNotifiedMsg by remember { mutableStateOf<String?>(null) }

                // Landscape Header Mode, Auto-Dismiss Bottom Navbar, Full vs Original Navbar Setting, & Alerts Slide-Up Tray
                val isLandscape = LocalConfiguration.current.orientation == Configuration.ORIENTATION_LANDSCAPE
                var compactHeaderMode by remember { mutableStateOf(true) }
                var fullLandscapeNav by remember { mutableStateOf(EchoPrefs.get(this@MainActivity).fullLandscapeNav) } // true = Full Navbar List; false = Original 3 Tabs + Hamburger Menu
                var navLabels by remember { mutableStateOf(EchoPrefs.get(this@MainActivity).navLabels) }
                val styleLoaded = remember { EchoStyle.load(EchoPrefs.get(this@MainActivity)); true }
                var pipInlayMode by remember { mutableStateOf(EchoPrefs.get(this@MainActivity).pipInlayMode) } // "off" (accessible default) | "blur" | "classic"
                var signerCaptionMode by remember { mutableStateOf(EchoPrefs.get(this@MainActivity).signerCaptionMode) } // "dual_gloss" | "mirror" | "gloss_only"
                var defaultRightSection by remember { mutableStateOf("top_stories") } // "top_stories" | "community"
                var expandedRightSection by remember { mutableStateOf("top_stories") } // "top_stories" | "community" | "none"
                var sideBySideStoryId by remember { mutableStateOf<String?>(null) }
                var heroSideBySide by remember { mutableStateOf(false) }
                var heroSplitStoryId by remember { mutableStateOf<String?>(null) }
                var landscapeNavVisible by remember { mutableStateOf(true) }
                var landscapeNavTick by remember { mutableStateOf(0) }
                var alertsTrayOpen by remember { mutableStateOf(false) } // Default CLOSED in both Portrait & Landscape; single-tap Alerts slides open/closed
                var systemLiveTriggered by remember { mutableStateOf(false) } // Watch "Live" label hidden until System Live Trigger is initiated
                var alertsPlaylistCard by remember { mutableStateOf("all") }
                var alertsTimePeriod by remember { mutableStateOf("24h") }
                var alertsSearchQuery by remember { mutableStateOf("") }
                var searchQuery by remember { mutableStateOf("") }
                var searchExpanded by remember { mutableStateOf(false) }
                var headerDrawerVisible by remember { mutableStateOf(true) }
                var headerInteractionTick by remember { mutableStateOf(0) }

                LaunchedEffect(isLandscape, compactHeaderMode, headerDrawerVisible, headerInteractionTick, searchExpanded, searchQuery) {
                    if (isLandscape && !compactHeaderMode && headerDrawerVisible && !searchExpanded && searchQuery.isBlank()) {
                        delay(4500)
                        headerDrawerVisible = false
                    }
                }
                LaunchedEffect(isLandscape, compactHeaderMode) {
                    if (!isLandscape || compactHeaderMode) {
                        headerDrawerVisible = true
                    } else {
                        headerInteractionTick++
                    }
                }
                LaunchedEffect(isLandscape, currentRoute, selectedTab, landscapeNavVisible, landscapeNavTick, alertsTrayOpen, alertDrawerExpanded) {
                    if (isLandscape && currentRoute == "Main" && selectedTab == "Home" && !alertDrawerExpanded && landscapeNavVisible && !alertsTrayOpen) {
                        delay(4000)
                        landscapeNavVisible = false
                    }
                }
                LaunchedEffect(isLandscape, currentRoute, selectedTab) {
                    if (isLandscape && currentRoute == "Main" && selectedTab == "Home") {
                        alertsTrayOpen = false
                        landscapeNavVisible = true
                        landscapeNavTick++
                    } else {
                        alertsTrayOpen = false
                        landscapeNavVisible = true
                    }
                }

                fun openStoryReader(st: NewsStory) {
                    playingStoryId = if (autoplayMainVideo && st.videoUrl != null) st.id else null
                    pausedStoryId = null
                    activeStory = st
                    currentRoute = "StoryReader"
                }

                fun toggleStoryPlayPause(st: NewsStory) {
                    if (playingStoryId != st.id) {
                        playingStoryId = st.id
                        pausedStoryId = null
                    } else {
                        pausedStoryId = if (pausedStoryId == st.id) null else st.id
                    }
                }

                var signCode by remember { mutableStateOf(EchoPrefs.get(this@MainActivity).signCode) }
                var captionsEnabled by remember { mutableStateOf(EchoPrefs.get(this@MainActivity).captionsEnabled) }
                var hapticsEnabled by remember { mutableStateOf(EchoPrefs.get(this@MainActivity).hapticsEnabled) }
                var simulateOffline by remember { mutableStateOf(false) }
                var simulateTslUnavailable by remember { mutableStateOf(false) }

                val cachedInit = remember {
                    EchoPrefs.get(this@MainActivity).cachedHomeJson?.let { WrapperApiClient.parseHomeJson(it) }
                }
                var notice by remember { mutableStateOf<EmergencyNotice?>(cachedInit?.notice) }
                var conditions by remember { mutableStateOf(cachedInit?.conditions ?: listOf<ConditionAlert>()) }
                var conditionDetail by remember { mutableStateOf<ConditionAlert?>(null) }
                var networkClearExpanded by remember { mutableStateOf(false) }
                var stories by remember { mutableStateOf(cachedInit?.stories ?: DemoSeedData.defaultTopStories) }
                var leadStories by remember { mutableStateOf(cachedInit?.leadStories ?: DemoSeedData.defaultLeadStories) }
                var communityNews by remember { mutableStateOf(cachedInit?.communityNews ?: DemoSeedData.defaultCommunityNews) }
                var selectedCommunityTopic by remember { mutableStateOf("All") }
                var interestedCommunityIds by remember { mutableStateOf(setOf<String>()) }
                var activeCommunityPost by remember { mutableStateOf<CommunityNewsItem?>(null) }
                var showCommunityComposer by remember { mutableStateOf(false) }
                var commDraftTitle by remember { mutableStateOf("") }
                var commDraftParish by remember { mutableStateOf("Port of Spain") }
                var commDraftTopic by remember { mutableStateOf("Neighbourhood") }
                var commDraftBy by remember { mutableStateOf("Local Residents Circle") }
                var commDraftSummary by remember { mutableStateOf("") }
                val homeListState = rememberLazyListState()
                var alertPanelSpec by remember { mutableStateOf(cachedInit?.alertPanel ?: DemoSeedData.defaultAlertPanel) }
                var alertNewsIdx by remember { mutableStateOf(0) }
                var savedIds by remember { mutableStateOf(EchoPrefs.get(this@MainActivity).savedStoryIds) }
                var savedLearningKeys by remember { mutableStateOf(EchoPrefs.get(this@MainActivity).savedLearningKeys) }

                var showHamburger by remember { mutableStateOf(false) }
                var activeUtilityModal by remember { mutableStateOf<String?>(null) }

                // Local-only Primary-User Two-Step Acknowledge & Minimize state (never clears across network)
                var locallyMinimizedAlertId by remember { mutableStateOf<String?>(null) }
                var showAckStep1Dialog by remember { mutableStateOf(false) }
                var ackStep1Checked by remember { mutableStateOf(false) }
                var showAckStep2FallbackDialog by remember { mutableStateOf(false) }

                val context = LocalContext.current

                val netOnline = rememberNetworkOnline()
                LaunchedEffect(netOnline) { simulateOffline = !netOnline }
                LaunchedEffect(Unit) { EchoNotify.ensureChannels(context) }
                LaunchedEffect(signCode, captionsEnabled, hapticsEnabled, signZoomMode, autoplayMainVideo, pipInlayMode, signerCaptionMode, serverUrl, bootstrapBeaconUrl, fullLandscapeNav, navLabels, textScale) {
                    val savedPrefs = EchoPrefs.get(context)
                    savedPrefs.signCode = signCode
                    savedPrefs.captionsEnabled = captionsEnabled
                    savedPrefs.hapticsEnabled = hapticsEnabled
                    savedPrefs.signZoomMode = signZoomMode
                    savedPrefs.autoplay = autoplayMainVideo
                    savedPrefs.pipInlayMode = pipInlayMode
                    savedPrefs.signerCaptionMode = signerCaptionMode
                    savedPrefs.serverUrl = serverUrl
                    savedPrefs.bootstrapBeaconUrl = bootstrapBeaconUrl
                    savedPrefs.fullLandscapeNav = fullLandscapeNav
                    savedPrefs.navLabels = navLabels
                    savedPrefs.textScale = textScale
                }
                LaunchedEffect(serverUrl) {
                    InclusaveConfig.hydrateFromLocal(context)
                    withContext(Dispatchers.IO) {
                        InclusaveConfig.refreshFromServer(context, serverUrl)
                    }
                }
                val deviceCredentialLauncher = rememberLauncherForActivityResult(
                    ActivityResultContracts.StartActivityForResult()
                ) { result ->
                    if (result.resultCode == Activity.RESULT_OK) {
                        locallyMinimizedAlertId = notice?.id
                        alertDrawerExpanded = false
                        previewActionId = null
                        bottomNavRevealed = false
                    }
                }

                fun launchAckMinimizeStep1() {
                    // One tap: minimise to the pinned strip. The alert stays until the agency ends it.
                    locallyMinimizedAlertId = notice?.id
                    alertDrawerExpanded = false
                    previewActionId = null
                    bottomNavRevealed = false
                    EchoHaptics.cancel(context)
                }

                fun proceedAckMinimizeStep2() {
                    showAckStep1Dialog = false
                    val km = context.getSystemService(Context.KEYGUARD_SERVICE) as KeyguardManager
                    if (km.isDeviceSecure) {
                        @Suppress("DEPRECATION")
                        val intent = km.createConfirmDeviceCredentialIntent(
                            "Primary User Verification (Step 2 of 2)",
                            "Authenticate to locally minimize the Tier ${notice?.tier ?: 3} emergency banner on this device only."
                        )
                        if (intent != null) {
                            deviceCredentialLauncher.launch(intent)
                        } else {
                            showAckStep2FallbackDialog = true
                        }
                    } else {
                        showAckStep2FallbackDialog = true
                    }
                }

                fun applyRemoteConfig(cfg: RemoteConfigPayload) {
                    remoteConfig = cfg
                    savedStreamOverride = cfg.streamBaseUrl
                    EchoPrefs.get(context).streamBaseUrlOverride = cfg.streamBaseUrl
                    val redirectedApi = cfg.apiBaseUrl.trim().trimEnd('/')
                    if ((redirectedApi.startsWith("https://") || redirectedApi.startsWith("http://")) &&
                        redirectedApi != serverUrl.trim().trimEnd('/')
                    ) {
                        serverUrl = redirectedApi
                        EchoPrefs.get(context).serverUrl = redirectedApi
                    }
                }

                fun triggerInAppUpdate() {
                    if (isDownloadingUpdate) return
                    val apkUrl = remoteConfig.apkUrl
                    if (apkUrl.isBlank()) return
                    isDownloadingUpdate = true
                    updateStatusMsg = "Downloading Central Command update (0%)..."
                    scope.launch {
                        val result = withContext(Dispatchers.IO) {
                            AppUpdater.downloadAndVerify(
                                ctx = context,
                                apkUrl = apkUrl,
                                serverUrl = serverUrl,
                                expectedSha256 = remoteConfig.apkSha256,
                                onProgress = { pct ->
                                    updateStatusMsg = "Downloading Central Command update ($pct%)..."
                                }
                            )
                        }
                        isDownloadingUpdate = false
                        when (result) {
                            is ApkUpdateResult.Ready -> {
                                val installNote = AppUpdater.installApk(context, result.apkFile)
                                updateStatusMsg = installNote ?: "Update verified (SHA-256 OK). Follow Android prompt to install."
                            }
                            is ApkUpdateResult.Failed -> {
                                updateStatusMsg = "Update failed: ${result.reason}"
                            }
                        }
                    }
                }

                // Secure remote device registration + persistent SSE real-time push stream from CMS
                LaunchedEffect(serverUrl, bootstrapBeaconUrl, simulateOffline) {
                    if (simulateOffline) return@LaunchedEffect
                    val prefs = EchoPrefs.get(context)
                    WrapperApiClient.activeDeviceId = prefs.deviceId
                    WrapperApiClient.activeDeviceToken = prefs.deviceToken
                    val reg = withContext(Dispatchers.IO) {
                        WrapperApiClient.registerDevice(serverUrl, prefs.deviceId, appVersion = "1.0.0-v$currentVersionCode")
                    }
                    if (reg != null) {
                        prefs.deviceToken = reg.token
                        applyRemoteConfig(reg.remoteConfig)
                    } else if (bootstrapBeaconUrl.isNotBlank()) {
                        val beaconCfg = withContext(Dispatchers.IO) {
                            WrapperApiClient.fetchBootstrapBeacon(bootstrapBeaconUrl)
                        }
                        if (beaconCfg != null) {
                            applyRemoteConfig(beaconCfg)
                        }
                    }
                    var backoffMs = 2000L
                    while (isActive && !simulateOffline) {
                        withContext(Dispatchers.IO) {
                            WrapperApiClient.listenEventStream(
                                baseUrl = serverUrl,
                                onEvent = { evt, payload ->
                                    if (evt == "config_updated") {
                                        val inlineRc = payload.optJSONObject("remote_config")
                                        val nextCfg = if (inlineRc != null) {
                                            WrapperApiClient.parseRemoteConfig(inlineRc)
                                        } else {
                                            WrapperApiClient.fetchRemoteConfig(serverUrl)
                                        }
                                        if (nextCfg != null) {
                                            applyRemoteConfig(nextCfg)
                                        }
                                    }
                                    if (evt in listOf("alert_published", "alert_cancelled", "config_updated", "story_published", "conditions_updated")) {
                                        val res = WrapperApiClient.fetchHome(serverUrl, selectedCategory)
                                        if (res != null) {
                                            if (res.rawJson.isNotBlank()) prefs.cachedHomeJson = res.rawJson
                                            stories = res.stories
                                            leadStories = res.leadStories
                                            communityNews = res.communityNews
                                            categoriesList = res.categories
                                            conditions = res.conditions
                                            res.alertPanel?.let { alertPanelSpec = it }
                                            if (res.notice != null) {
                                                emergencyActive = true
                                                if (notice?.id != res.notice.id) {
                                                    locallyMinimizedAlertId = null
                                                    EchoAlertFx.onNewAlert(context, res.notice, hapticsEnabled)
                                                }
                                                notice = res.notice
                                            } else {
                                                if (notice != null) EchoAlertFx.onAlertCleared(context)
                                                notice = null
                                                emergencyActive = false
                                                alertDrawerExpanded = false
                                                locallyMinimizedAlertId = null
                                            }
                                        }
                                    }
                                },
                                shouldContinue = { isActive && !simulateOffline }
                            )
                        }
                        delay(backoffMs)
                        backoffMs = (backoffMs * 2).coerceAtMost(30000L)
                    }
                }

                // Resilient polling fallback when online (respects Central Command pollIntervalSec + bootstrap beacon failover)
                LaunchedEffect(serverUrl, bootstrapBeaconUrl, simulateOffline, selectedCategory, remoteConfig.pollIntervalSec) {
                    var consecutiveFailures = 0
                    while (true) {
                        val intervalMs = (remoteConfig.pollIntervalSec.coerceIn(3, 120) * 1000L)
                        delay(intervalMs)
                        if (!simulateOffline) {
                            val res = withContext(Dispatchers.IO) { WrapperApiClient.fetchHome(serverUrl, selectedCategory) }
                            if (res != null) {
                                consecutiveFailures = 0
                                if (res.rawJson.isNotBlank()) EchoPrefs.get(context).cachedHomeJson = res.rawJson
                                stories = res.stories
                                leadStories = res.leadStories
                                communityNews = res.communityNews
                                val oldKeys = conditions.map { it.key }.toSet()
                                val newConds = res.conditions.filter { !oldKeys.contains(it.key) }
                                if (newConds.isNotEmpty()) {
                                    if (hapticsEnabled) EchoHaptics.play(context, "moderate")
                                    newConds.firstOrNull()?.let { EchoNotify.postConditionAlert(context, it) }
                                }
                                categoriesList = res.categories
                                conditions = res.conditions
                                res.alertPanel?.let { alertPanelSpec = it }
                                if (res.notice != null) {
                                    emergencyActive = true
                                    if (notice?.id != res.notice.id) { locallyMinimizedAlertId = null; EchoAlertFx.onNewAlert(context, res.notice, hapticsEnabled) }
                                    notice = res.notice
                                } else {
                                    if (notice != null) EchoAlertFx.onAlertCleared(context)
                                    notice = null
                                    emergencyActive = false
                                    alertDrawerExpanded = false
                                    locallyMinimizedAlertId = null
                                    previewActionId = null
                                    bottomNavRevealed = false
                                }
                            } else {
                                consecutiveFailures++
                                if (consecutiveFailures >= 2 && bootstrapBeaconUrl.isNotBlank()) {
                                    val beaconCfg = withContext(Dispatchers.IO) {
                                        WrapperApiClient.fetchBootstrapBeacon(bootstrapBeaconUrl)
                                    }
                                    if (beaconCfg != null) {
                                        applyRemoteConfig(beaconCfg)
                                        consecutiveFailures = 0
                                    }
                                }
                            }
                        }
                    }
                }

                val hasVerifiedEmergency = emergencyActive && notice?.verified == true
                val isAlertLocallyMinimized = hasVerifiedEmergency && (locallyMinimizedAlertId == notice?.id)

                val drawerOpen = (hasVerifiedEmergency && !isAlertLocallyMinimized && alertDrawerExpanded)
                // Only dim Home chrome when the emergency alert plate is actually open & visible (never hide why Home is dimmed)
                val focusDimmed = (currentRoute == "Main" && selectedTab == "Home" && drawerOpen)

                // Which bottom-bar button matches the screen the user is really on
                val activeNavTab = when (currentRoute) {
                    "P2Study" -> "Learn"
                    "AlertsHub" -> "Alerts"
                    "SOS" -> "SOS"
                    "Saved" -> "Saved"
                    "Settings" -> "Settings"
                    else -> selectedTab
                }

                // Swipe order follows active tabs (Learn excluded when deactivated in InclusaveConfig)
                val swipePages = remember(InclusaveConfig.learnEnabled) {
                    if (InclusaveConfig.learnEnabled) listOf("Home", "Alerts", "Learn", "Watch", "Saved", "Settings")
                    else listOf("Home", "Alerts", "Watch", "Saved", "Settings")
                }
                fun navigateToPage(page: String) {
                    alertsTrayOpen = false
                    showHamburger = false
                    when (page) {
                        "Learn" -> {
                            if (InclusaveConfig.learnEnabled) {
                                activeStory = leadStories.firstOrNull() ?: DemoSeedData.defaultLeadStories.first()
                                currentRoute = "P2Study"
                            } else {
                                selectedTab = "Home"
                                currentRoute = "Main"
                            }
                        }
                        "Saved" -> currentRoute = "Saved"
                        "Settings" -> currentRoute = "Settings"
                        else -> {
                            selectedTab = page
                            currentRoute = "Main"
                        }
                    }
                }

                // SOS Screen B State (A19 truthful receipt — no hard-coded street landmark)
                var sosLandmark by remember { mutableStateOf("") }
                var sosMediaAttachedLocal by remember { mutableStateOf(false) }
                var sosMediaConsented by remember { mutableStateOf(false) }
                var sosFamilyConsented by remember { mutableStateOf(true) }
                var showSosConfirmModal by remember { mutableStateOf(false) }
                var sosStatusBanner by remember { mutableStateOf<String?>(null) }

                // An SOS that could not be sent is kept on the phone and retried automatically
                LaunchedEffect(serverUrl, simulateOffline) {
                    while (true) {
                        delay(10000)
                        val pendingSos = EchoPrefs.get(context).pendingSos
                        if (pendingSos != null && !simulateOffline) {
                            val retryMsg = withContext(Dispatchers.IO) { WrapperApiClient.sendSimulatedSos(serverUrl, pendingSos) }
                            if (!EchoCopy.isNotSent(retryMsg)) {
                                EchoPrefs.get(context).pendingSos = null
                                sosStatusBanner = "Your saved SOS was sent. " + retryMsg
                                EchoHaptics.play(context, "confirm")
                            }
                        }
                    }
                }

                // P2 and any inheriting alternate layout fully override the default News masthead & bottom navbar
                val overridesDefaultChrome = currentRoute == "P2Study"

                Scaffold(
                    containerColor = InclusaveTokens.BgNavy,
                    topBar = {
                        val hideForAlerts = (currentRoute == "Main" && selectedTab == "Alerts") || currentRoute == "AlertsHub"
                        if (!overridesDefaultChrome && !hideForAlerts) {
                        Column(Modifier.statusBarsPadding()) {
                            if (!isLandscape) SimulationModeBanner()
                            if (remoteConfig.emergencyBroadcastMsg.isNotBlank() && dismissedBroadcastMsg != remoteConfig.emergencyBroadcastMsg) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .background(Color(0xFF0F766E))
                                        .padding(horizontal = 12.dp, vertical = 6.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = androidx.compose.ui.Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = remoteConfig.emergencyBroadcastMsg,
                                        color = Color.White,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        modifier = Modifier.weight(1f)
                                    )
                                    Text(
                                        text = "✕",
                                        color = Color(0xFFCCFBF1),
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.Bold,
                                        modifier = Modifier
                                            .clickable { dismissedBroadcastMsg = remoteConfig.emergencyBroadcastMsg }
                                            .padding(start = 10.dp)
                                    )
                                }
                            }
                            if (remoteConfig.latestVersionCode > currentVersionCode && remoteConfig.apkUrl.isNotBlank()) {
                                val isMandatory = remoteConfig.minVersionCode > currentVersionCode
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .background(if (isMandatory) Color(0xFF991B1B) else Color(0xFF1E3A8A))
                                        .clickable(enabled = !isDownloadingUpdate) { triggerInAppUpdate() }
                                        .padding(horizontal = 12.dp, vertical = 7.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = androidx.compose.ui.Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = updateStatusMsg ?: (
                                            if (isMandatory) "Required update v${remoteConfig.latestVersionCode} — tap to install"
                                            else "App update v${remoteConfig.latestVersionCode} ready — tap to install"
                                        ),
                                        color = Color.White,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Bold,
                                        modifier = Modifier.weight(1f)
                                    )
                                    Text(
                                        text = if (isDownloadingUpdate) "..." else "Update ›",
                                        color = Color(0xFFFDE047),
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.ExtraBold,
                                        modifier = Modifier.padding(start = 8.dp)
                                    )
                                }
                            }
                            val showMasthead = !isLandscape || compactHeaderMode || headerDrawerVisible
                            AnimatedVisibility(visible = showMasthead) {
                                RegionalNewsMasthead(
                                    focusDimmed = focusDimmed,
                                    drawerExpanded = drawerOpen || isLandscape,
                                    minimizedAlertTier = if (isAlertLocallyMinimized) notice?.tier else null,
                                    canAckMinimize = hasVerifiedEmergency && !isAlertLocallyMinimized,
                                    isLandscape = isLandscape,
                                    compactHeaderMode = compactHeaderMode,
                                    conditions = conditions,
                                    onConditionTap = { conditionDetail = it },
                                    categories = categoriesList,
                                    selectedCategory = selectedCategory,
                                    onSelectCategory = { cat -> if (!focusDimmed) selectedCategory = cat },
                                    searchQuery = searchQuery,
                                    onSearchQueryChange = { searchQuery = it },
                                    searchExpanded = searchExpanded,
                                    onSearchExpandedChange = { searchExpanded = it },
                                    onUserInteraction = { headerInteractionTick++ },
                                    onCollapseDrawer = { alertDrawerExpanded = false; previewActionId = null; bottomNavRevealed = false },
                                    onRestoreMinimizedAlert = {
                                        locallyMinimizedAlertId = null
                                        selectedTab = "Home"
                                        currentRoute = "Main"
                                    },
                                    onRequestAckMinimize = { launchAckMinimizeStep1() },
                                    hideCategoryTabs = (currentRoute == "Settings"),
                                    onLogoClick = {
                                        activeStory = null
                                        currentRoute = "Main"
                                        selectedTab = "Home"
                                    },
                                    onOpenSettings = { currentRoute = "Settings" },
                                    onOpenProfile = { currentRoute = "Settings" }
                                )
                            }
                            if (hasVerifiedEmergency) {
                                NetworkClearStrip(
                                    label = EchoCopy.severity(notice?.tier ?: 3) + " alert active · Network clear",
                                    expanded = networkClearExpanded,
                                    onToggle = { networkClearExpanded = !networkClearExpanded }
                                ) {
                                    if (isAlertLocallyMinimized && notice != null) {
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(horizontal = 12.dp, vertical = 6.dp)
                                                .clickable { locallyMinimizedAlertId = null },
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = androidx.compose.ui.Alignment.CenterVertically
                                        ) {
                                            Text("Minimised · " + EchoCopy.severity(notice!!.tier) + " alert still active", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                                            Text("Restore ›", color = Color(0xFFF5C451), fontWeight = FontWeight.ExtraBold, fontSize = 12.sp)
                                        }
                                    } else {
                                        SplitEmergencyAlertBanner(
                                            amberState = amberState,
                                            notice = notice,
                                            emergencyActive = emergencyActive,
                                            isLandscape = isLandscape,
                                            onAmberClick = { showAmberModal = true },
                                            onRedClick = {
                                                networkClearExpanded = false
                                                alertDrawerExpanded = !alertDrawerExpanded
                                                if (alertDrawerExpanded) {
                                                    bottomNavRevealed = false
                                                    alertPanelPaused = false
                                                } else {
                                                    previewActionId = null
                                                    bottomNavRevealed = false
                                                }
                                            }
                                        )
                                    }
                                }
                            }
                            if (isLandscape && !compactHeaderMode && !headerDrawerVisible) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(18.dp)
                                        .background(Color(0xD6060F1B))
                                        .clickable {
                                            headerDrawerVisible = true
                                            headerInteractionTick++
                                        },
                                    horizontalArrangement = Arrangement.Center,
                                    verticalAlignment = androidx.compose.ui.Alignment.CenterVertically
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .width(40.dp)
                                            .height(3.dp)
                                            .clip(RoundedCornerShape(99.dp))
                                            .background(InclusaveTokens.AccentCyan.copy(alpha = 0.7f))
                                    )
                                    Spacer(Modifier.width(6.dp))
                                    Text("Show Header & Search ▾", color = InclusaveTokens.TextMuted, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                                }
                            }
                        }
                        }
                    },
                    bottomBar = {
                        // On Landscape Home (when full alert screen is closed), the navbar floats as an auto-dismissing overlay
                        // inside the Home Box so the focal Video Panel reclaims 100% foot room when dismissed.
                        val useOverlayLandscapeNav = isLandscape && currentRoute == "Main" && selectedTab == "Home" && !drawerOpen
                        if (!overridesDefaultChrome && !useOverlayLandscapeNav) {
                            Box(Modifier.navigationBarsPadding()) {
                                EdgeCollapsibleBottomBar(
                                    selectedTab = activeNavTab,
                                    hasActiveAlert = emergencyActive && notice?.verified == true,
                                    hasLiveWatch = systemLiveTriggered,
                                    focusDimmed = focusDimmed,
                                    drawerOpen = drawerOpen,
                                    bottomNavRevealed = bottomNavRevealed,
                                    isLandscape = isLandscape,
                                    fullLandscapeNav = fullLandscapeNav,
                                    showLabels = navLabels,
                                    alertsTrayOpen = alertsTrayOpen,
                                    savedCount = savedIds.size,
                                    onSetNavRevealed = { bottomNavRevealed = it },
                                    onSelectTab = { tab ->
                                        if (tab == "Alerts") {
                                         alertsTrayOpen = false
                                         selectedTab = "Alerts"
                                         currentRoute = "Main"
                                     } else if (tab == "Learn" && InclusaveConfig.learnEnabled) {
                                            alertsTrayOpen = false
                                            activeStory = leadStories.firstOrNull() ?: DemoSeedData.defaultLeadStories.first()
                                            currentRoute = "P2Study"
                                        } else if (!focusDimmed || (drawerOpen && bottomNavRevealed)) {
                                            alertsTrayOpen = false
                                            selectedTab = if (tab == "Learn") "Home" else tab
                                            currentRoute = "Main"
                                        }
                                    },
                                    onDoubleTapAlerts = {
                                        alertsTrayOpen = false
                                        selectedTab = "Alerts"; currentRoute = "Main"
                                    },
                                    onOpenSos = { currentRoute = "SOS" },
                                    onOpenSaved = { currentRoute = "Saved" },
                                    onOpenSettings = { currentRoute = "Settings" },
                                    onOpenHamburger = {
                                        if (!focusDimmed || (drawerOpen && bottomNavRevealed)) showHamburger = true
                                    }
                                )
                            }
                        }
                    }
                ) { padding ->
                    Box(
                        Modifier
                            .fillMaxSize()
                            .background(
                                androidx.compose.ui.graphics.Brush.verticalGradient(
                                    listOf(Color(0xFF0A192B), Color(0xFF050E19), Color(0xFF02060C))
                                )
                            )
                            .padding(padding)
                            .pointerInput(activeNavTab, isLandscape, drawerOpen) {
                                val swipeThreshold = 64.dp.toPx()
                                var swipeTotal = 0f
                                detectHorizontalDragGestures(
                                    onDragStart = { swipeTotal = 0f },
                                    onDragCancel = { swipeTotal = 0f },
                                    onDragEnd = {
                                        if (!isLandscape && !drawerOpen) {
                                            val pageIdx = swipePages.indexOf(activeNavTab)
                                            if (pageIdx >= 0) {
                                                if (swipeTotal < -swipeThreshold && pageIdx < swipePages.lastIndex) navigateToPage(swipePages[pageIdx + 1])
                                                else if (swipeTotal > swipeThreshold && pageIdx > 0) navigateToPage(swipePages[pageIdx - 1])
                                            }
                                        }
                                        swipeTotal = 0f
                                    },
                                    onHorizontalDrag = { _, dragAmount -> swipeTotal += dragAmount }
                                )
                            }
                    ) {
                        when {
                            currentRoute == "CommunityReader" && activeCommunityPost != null -> {
                                val post = communityNews.find { it.id == activeCommunityPost!!.id } ?: activeCommunityPost!!
                                val liked = interestedCommunityIds.contains(post.id)
                                LazyColumn(Modifier.fillMaxSize().padding(12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                    item {
                                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                                            Button(onClick = { currentRoute = "Main" }) { Text("← Back") }
                                            Text("${post.parish} • ${post.topicTag}", color = Color(0xFF99F6E4), fontWeight = FontWeight.ExtraBold, fontSize = 12.sp)
                                        }
                                    }
                                    item {
                                        Box(Modifier.fillMaxWidth().height(176.dp).clip(RoundedCornerShape(12.dp))) {
                                            LayerCSceneArt(post.sceneKind, Modifier.fillMaxSize())
                                        }
                                    }
                                    item { Text(post.title, color = Color(0xFFF0FDFA), fontSize = 20.sp, fontWeight = FontWeight.ExtraBold) }
                                    if (post.eventWhen.isNotEmpty()) {
                                        item { Text(post.eventWhen, color = Color(0xFFFDE68A), fontSize = 12.5.sp, fontWeight = FontWeight.Bold) }
                                    }
                                    item { Text(post.body, color = InclusaveTokens.TextMuted, fontSize = 15.sp, lineHeight = 22.sp) }
                                    if (post.accessibilityNote.isNotEmpty()) {
                                        item {
                                            Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp)).background(InclusaveTokens.GreenOk).padding(10.dp)) {
                                                Text("Community Access Note: ${post.accessibilityNote}", color = Color.White, fontSize = 12.5.sp, fontWeight = FontWeight.Bold)
                                            }
                                        }
                                    }
                                    item {
                                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                                            Text("Shared by ${post.contributorName}", color = Color(0xFF9EC3CD), fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                                            Button(onClick = {
                                                val wasLiked = interestedCommunityIds.contains(post.id)
                                                interestedCommunityIds = if (wasLiked) interestedCommunityIds - post.id else interestedCommunityIds + post.id
                                                communityNews = communityNews.map {
                                                    if (it.id == post.id) it.copy(interestedCount = (it.interestedCount + if (wasLiked) -1 else 1).coerceAtLeast(0)) else it
                                                }
                                                scope.launch {
                                                    val updated = withContext(Dispatchers.IO) { WrapperApiClient.toggleCommunityInterest(serverUrl, post.id, wasLiked) }
                                                    if (updated != null) {
                                                        communityNews = communityNews.map { if (it.id == post.id) it.copy(interestedCount = updated) else it }
                                                    }
                                                }
                                            }) {
                                                Text("${if (liked) "★ Interested" else "☆ Interested"} (${post.interestedCount})")
                                            }
                                        }
                                    }
                                }
                            }
                            currentRoute == "StoryReader" && activeStory != null -> {
                                val st = activeStory!!
                                LazyColumn(Modifier.fillMaxSize()) {
                                    item {
                                        DualFeedStoryReader(
                                            story = st,
                                            serverUrl = effectiveStreamBaseUrl,
                                            isSaved = savedIds.contains(st.id),
                                            initialCaptionsEnabled = captionsEnabled,
                                            tslUnavailable = simulateTslUnavailable,
                                            onBack = { currentRoute = "Main" },
                                            onToggleSave = { savedIds = if (savedIds.contains(st.id)) savedIds - st.id else savedIds + st.id },
                                            onOpenStudy = { p2ReturnRoute = "StoryReader"; currentRoute = "P2Study" },
                                            onCaptionsPrefChange = { captionsEnabled = it }
                                        )
                                    }
                                }
                            }
                            currentRoute == "Campaigns" && InclusaveConfig.campaignsEnabled -> {
                                BuildTtslCampaignsScreen(
                                    onBack = { currentRoute = "Main" },
                                    onOpenLearn = {
                                        if (InclusaveConfig.learnEnabled) {
                                            p2ReturnRoute = "Campaigns"; currentRoute = "P2Study"
                                        } else {
                                            currentRoute = "Main"
                                        }
                                    }
                                )
                            }
                            currentRoute == "AlertsHub" -> {
                                AlertsHubScreen(
                                    notice = notice,
                                    serverUrl = effectiveStreamBaseUrl,
                                    onOpenP2Study = { st ->
                                        if (InclusaveConfig.learnEnabled) {
                                            activeStory = st
                                            p2ReturnRoute = "AlertsHub"
                                            currentRoute = "P2Study"
                                        } else {
                                            openStoryReader(st)
                                        }
                                    },
                                    onBackHome = {
                                        selectedTab = "Home"
                                        currentRoute = "Main"
                                    },
                                    onOpenAmbientListener = { showAmbientListener = true },
                                    onOpenSos = { currentRoute = "SOS" },
                                    onOpenProfile = { currentRoute = "Settings" }
                                )
                            }
                            currentRoute == "P2Study" && InclusaveConfig.learnEnabled -> {
                                val st = activeStory ?: leadStories.firstOrNull() ?: DemoSeedData.defaultLeadStories.first()
                                P2StudyScreen(
                                    story = st,
                                    serverUrl = effectiveStreamBaseUrl,
                                    hasActiveAlert = emergencyActive && notice?.verified == true,
                                    savedLearningKeys = savedLearningKeys,
                                    onToggleSaveSegment = { k ->
                                        savedLearningKeys = if (savedLearningKeys.contains(k)) savedLearningKeys - k else savedLearningKeys + k
                                        EchoPrefs.get(context).savedLearningKeys = savedLearningKeys
                                    },
                                    onBack = { currentRoute = p2ReturnRoute },
                                    onOpenAlerts = { selectedTab = "Alerts"; currentRoute = "Main" },
                                    onOpenSos = { currentRoute = "SOS" },
                                    onOpenSaved = { currentRoute = "Saved" },
                                    onOpenSettings = { currentRoute = "Settings" }
                                )
                            }
                            currentRoute == "SOS" -> {
                                    EchoSosScreen(
                                        landmark = sosLandmark, onLandmark = { sosLandmark = it },
                                        mediaAttached = sosMediaAttachedLocal, onToggleMedia = { sosMediaAttachedLocal = !sosMediaAttachedLocal; if (!sosMediaAttachedLocal) sosMediaConsented = false },
                                        mediaConsented = sosMediaConsented, onMediaConsent = { sosMediaConsented = it },
                                        familyConsented = sosFamilyConsented, onFamilyConsent = { sosFamilyConsented = it },
                                        statusText = sosStatusBanner,
                                        online = !simulateOffline,
                                        alertTitle = if (hasVerifiedEmergency) notice?.title else null,
                                        onSend = { showSosConfirmModal = true },
                                        onBack = { currentRoute = "Main" }
                                    )
                            }
                            currentRoute == "Saved" -> {
                                val savedList = stories.filter { savedIds.contains(it.id) }
                                LazyColumn(Modifier.fillMaxSize().padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    item { Text("Saved Stories (${savedList.size})", color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.Bold) }
                                    if (savedList.isEmpty()) {
                                        item { Text("No saved stories yet.", color = InclusaveTokens.TextMuted) }
                                    } else {
                                        items(savedList) { st -> StoryListCard(st, simulateTslUnavailable || signCode == "NONE") { openStoryReader(st) } }
                                    }
                                    item {
                                        Spacer(Modifier.height(10.dp))
                                        Text("Saved Learning Segments (${savedLearningKeys.size})", color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                                    }
                                    if (savedLearningKeys.isEmpty()) {
                                        item { Text("No saved sign-learning segments yet.", color = InclusaveTokens.TextMuted, fontSize = 13.sp) }
                                    } else {
                                        items(savedLearningKeys.toList()) { key ->
                                            Row(
                                                modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).background(Color(0xFF0F1E33)).padding(12.dp),
                                                horizontalArrangement = Arrangement.SpaceBetween,
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Text(key, color = Color(0xFFBAE6FD), fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                                                TextButton(onClick = {
                                                    savedLearningKeys = savedLearningKeys - key
                                                    EchoPrefs.get(context).savedLearningKeys = savedLearningKeys
                                                }) { Text("Remove", color = Color(0xFF94A3B8), fontSize = 12.sp) }
                                            }
                                        }
                                    }
                                }
                            }
                            currentRoute == "Settings" -> {
                                EchoSettingsScreen(
                                    onDone = { currentRoute = "Main" },
                                    signCode = signCode, onSignCode = { signCode = it },
                                    captionsEnabled = captionsEnabled, onCaptions = { captionsEnabled = it },
                                    hapticsEnabled = hapticsEnabled, onHaptics = { hapticsEnabled = it },
                                    autoplay = autoplayMainVideo, onAutoplay = { autoplayMainVideo = it },
                                    signZoomMode = signZoomMode, onSignZoom = { signZoomMode = it },
                                    pipInlayMode = pipInlayMode, onPipInlay = { pipInlayMode = it },
                                    signerCaptionMode = signerCaptionMode, onSignerCaption = { signerCaptionMode = it },
                                    textScale = textScale, onTextScale = { textScale = it },
                                    fullLandscapeNav = fullLandscapeNav, onFullLandscapeNav = { fullLandscapeNav = it },
                                    navLabels = navLabels, onNavLabels = { navLabels = it; EchoStyle.navLabels = it; EchoStyle.persist(EchoPrefs.get(this@MainActivity)) },
                                    compactHeaderMode = compactHeaderMode, onCompactHeader = { compactHeaderMode = it; headerDrawerVisible = true; if (!it) headerInteractionTick++ },
                                    defaultRightSection = defaultRightSection, onDefaultRightSection = { defaultRightSection = it; expandedRightSection = it },
                                    online = !simulateOffline,
                                    serverUrl = effectiveStreamBaseUrl, onServerUrl = { serverUrl = it },
                                    bootstrapBeaconUrl = bootstrapBeaconUrl, onBootstrapBeaconUrl = { bootstrapBeaconUrl = it },
                                    effectiveStreamBaseUrl = effectiveStreamBaseUrl,
                                    remoteConfig = remoteConfig,
                                    updateStatusText = updateStatusMsg,
                                    onInstallUpdate = { triggerInAppUpdate() },
                                    onSync = {
                                                                            if (simulateOffline) {
                                                                                currentRoute = "Main"
                                                                            } else {
                                                                                scope.launch {
                                                                                    val rc = withContext(Dispatchers.IO) {
                                                                                        WrapperApiClient.fetchRemoteConfig(serverUrl)
                                                                                            ?: if (bootstrapBeaconUrl.isNotBlank()) WrapperApiClient.fetchBootstrapBeacon(bootstrapBeaconUrl) else null
                                                                                    }
                                                                                    if (rc != null) applyRemoteConfig(rc)
                                                                                    val res = withContext(Dispatchers.IO) { WrapperApiClient.fetchHome(serverUrl, selectedCategory) }
                                                                                    if (res != null) {
                                                                                        stories = res.stories
                                                                                        leadStories = res.leadStories
                                                                                        communityNews = res.communityNews
                                                                                        categoriesList = res.categories
                                                                                        conditions = res.conditions
                                                                                        res.alertPanel?.let { alertPanelSpec = it }
                                                                                        if (res.notice != null) {
                                                                                            if (notice?.id != res.notice.id) { locallyMinimizedAlertId = null; EchoAlertFx.onNewAlert(context, res.notice, hapticsEnabled) }
                                                                                            notice = res.notice
                                                                                        } else {
                                                                                            if (notice != null) EchoAlertFx.onAlertCleared(context)
                                                                                            notice = null
                                                                                            alertDrawerExpanded = false
                                                                                            locallyMinimizedAlertId = null
                                                                                            previewActionId = null
                                                                                            bottomNavRevealed = false
                                                                                        }
                                                                                        currentRoute = "Main"
                                                                                    }
                                                                                }
                                                                            }
                                    },
                                    emergencyActive = emergencyActive, onEmergencyActive = { emergencyActive = it },
                                    amberVisible = amberState.visible, onAmberVisible = { amberState = amberState.copy(visible = it) },
                                    systemLive = systemLiveTriggered, onSystemLive = { systemLiveTriggered = it },
                                    simulateOffline = simulateOffline, onSimulateOffline = { simulateOffline = it },
                                    simulateTslUnavailable = simulateTslUnavailable, onSimulateTsl = { simulateTslUnavailable = it }
                                )
                            }
                            selectedTab == "Alerts" -> {
                                AlertsHubScreen(
                                    notice = if (emergencyActive) notice else null,
                                    serverUrl = effectiveStreamBaseUrl,
                                    onOpenP2Study = { st ->
                                        activeStory = st
                                        p2ReturnRoute = "Main"
                                        currentRoute = "P2Study"
                                    },
                                    onBackHome = { selectedTab = "Home"; currentRoute = "Main" },
                                    timePeriod = alertsTimePeriod,
                                    onTimePeriod = { alertsTimePeriod = it },
                                    searchQuery = alertsSearchQuery,
                                    onSearchQuery = { alertsSearchQuery = it },
                                    onOpenAmbientListener = { showAmbientListener = true },
                                    onOpenSos = { currentRoute = "SOS" },
                                    onOpenProfile = { currentRoute = "Settings" },
                                    alertPanel = if (notice != null && emergencyActive) {
                                        {
                                            InclusafeAlertDropdownPanel(
                                                notice = notice!!,
                                                panelSpec = alertPanelSpec,
                                                serverUrl = effectiveStreamBaseUrl,
                                                tslUnavailable = simulateTslUnavailable,
                                                previewActionId = previewActionId,
                                                panelActionId = panelActionId,
                                                alertPanelPaused = alertPanelPaused,
                                                safeNotifiedMsg = safeNotifiedMsg,
                                                alertNewsIdx = alertNewsIdx,
                                                playingStoryId = playingStoryId,
                                                pausedStoryId = pausedStoryId,
                                                showCloseButton = true,
                                                onSelectAlertNewsDot = { alertNewsIdx = it },
                                                onToggleStoryPlayPause = { toggleStoryPlayPause(it) },
                                                onOpenStory = { openStoryReader(it) },
                                                onPreviewAction = { previewActionId = it },
                                                onPlayActionInPanel = { act ->
                                                    previewActionId = null
                                                    panelActionId = act.id
                                                    alertPanelPaused = false
                                                    if (act.id == "i_am_safe") {
                                                        safeNotifiedMsg = "Sending I AM SAFE check-in to Trusted Family Circle..."
                                                        scope.launch(Dispatchers.IO) {
                                                            val ack = WrapperApiClient.sendSimulatedSos(serverUrl, "I AM SAFE Check-in", needType = "I_AM_SAFE", notifyFamily = true)
                                                            withContext(Dispatchers.Main) {
                                                                safeNotifiedMsg = "I AM SAFE sent: $ack"
                                                            }
                                                        }
                                                    } else {
                                                        safeNotifiedMsg = null
                                                    }
                                                },
                                                onClearPanelAction = { panelActionId = null },
                                                onToggleAlertPanelPause = { alertPanelPaused = !alertPanelPaused },
                                                onRequestAckMinimize = if (!isAlertLocallyMinimized) ({ launchAckMinimizeStep1() }) else null,
                                                onOpenSos = { currentRoute = "SOS" },
                                                onCloseDrawer = { selectedTab = "Home"; alertDrawerExpanded = false; bottomNavRevealed = false }
                                            )
                                        }
                                    } else null
                                )
                            }
                            selectedTab == "Watch" -> {
                                LazyColumn(Modifier.fillMaxSize().padding(vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    item { Text("Watch — Signed TTSL Video Feed", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 16.sp, modifier = Modifier.padding(horizontal = 12.dp)) }
                                    items(stories) { st -> StoryListCard(st, simulateTslUnavailable) { openStoryReader(st) } }
                                }
                            }
                            else -> {
                                // HOME FEED (InclusaveNewsHomeScreen) — Bottom-docked stack: Demarcation Line -> Quick Cards -> Alert Banner -> Bottom Navbar
                                Column(Modifier.fillMaxSize()) {
                                    if (simulateOffline) {
                                        Box(Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 4.dp).clip(RoundedCornerShape(8.dp)).background(InclusaveTokens.AmberBg).padding(8.dp)) {
                                            Text("Saved alert from ${notice?.lastSyncedUtc ?: "UNKNOWN"} · Offline. Cannot check if it was cancelled.", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                                        }
                                    }
                                    if (drawerOpen && notice != null) {
                                        LazyColumn(Modifier.fillMaxWidth().weight(1f)) {
                                            item {
                                                InclusafeAlertDropdownPanel(
                                                    notice = notice!!,
                                                    panelSpec = alertPanelSpec,
                                                    serverUrl = effectiveStreamBaseUrl,
                                                    tslUnavailable = simulateTslUnavailable,
                                                    previewActionId = previewActionId,
                                                    panelActionId = panelActionId,
                                                    alertPanelPaused = alertPanelPaused,
                                                    safeNotifiedMsg = safeNotifiedMsg,
                                                    alertNewsIdx = alertNewsIdx,
                                                    playingStoryId = playingStoryId,
                                                    pausedStoryId = pausedStoryId,
                                                    showCloseButton = true,
                                                    onSelectAlertNewsDot = { alertNewsIdx = it },
                                                    onToggleStoryPlayPause = { toggleStoryPlayPause(it) },
                                                    onOpenStory = { openStoryReader(it) },
                                                    onPreviewAction = { previewActionId = it },
                                                    onPlayActionInPanel = { act ->
                                                        previewActionId = null
                                                        panelActionId = act.id
                                                        alertPanelPaused = false
                                                        safeNotifiedMsg = if (act.id == "i_am_safe") "Check-in ready: Trusted Family Circle marked I AM SAFE (consent active)." else null
                                                    },
                                                    onClearPanelAction = { panelActionId = null },
                                                    onToggleAlertPanelPause = { alertPanelPaused = !alertPanelPaused },
                                                    onRequestAckMinimize = { launchAckMinimizeStep1() },
                                                    onOpenSos = { currentRoute = "SOS" },
                                                    onCloseDrawer = { alertDrawerExpanded = false; previewActionId = null; bottomNavRevealed = false }
                                                )
                                            }
                                        }
                                    } else {
                                        val q = searchQuery.trim().lowercase()
                                        val baseCat = if (selectedCategory == "Latest") stories else stories.filter { it.category == selectedCategory }
                                        val baseFiltered = if (q.isEmpty()) baseCat else baseCat.filter {
                                            it.headline.lowercase().contains(q) || it.summary.lowercase().contains(q) || it.category.lowercase().contains(q)
                                        }
                                        val filteredLeadStories = if (q.isEmpty()) leadStories else {
                                            val matched = leadStories.filter { it.headline.lowercase().contains(q) || it.summary.lowercase().contains(q) }
                                            if (matched.isNotEmpty()) matched else leadStories
                                        }
                                                        val visibleTopStories = baseFiltered
                                        if (isLandscape) {
                                            // Landscape intelligent collapse:
                                            // - Side-by-side video (default in Landscape) -> collapse Top Stories / Community News panel to 0% so dual video takes full stage.
                                            // - Stacked video (top/bottom) -> keep right-hand Top Stories & Community News panel visible.
                                            // - Swiping right-to-left along the right edge slides out the temporary panel to switch dual videos.
                                            var landscapeVideoStacked by remember { mutableStateOf(false) }
                                            var landscapeEdgeDrawerOpen by remember { mutableStateOf(false) }
                                            var edgeDrawerTab by remember { mutableStateOf("stories") }
                                            val collapseRightPanel = !landscapeVideoStacked || heroSideBySide

                                            Box(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .weight(1f)
                                                    .navigationBarsPadding()
                                            ) {
                                                // Main stage: tapping anywhere outside dismisses open search or auto-hiding navbar
                                                Row(
                                                    modifier = Modifier
                                                        .fillMaxSize()
                                                        .animateContentSize(animationSpec = tween(280))
                                                        .pointerInput(Unit) {
                                                            awaitPointerEventScope {
                                                                while (true) {
                                                                    val ev = awaitPointerEvent(PointerEventPass.Initial)
                                                                    if (ev.changes.any { it.pressed && !it.previousPressed }) {
                                                                        if (searchExpanded && compactHeaderMode) searchExpanded = false
                                                                        if (landscapeNavVisible && !alertsTrayOpen) landscapeNavVisible = false
                                                                    }
                                                                }
                                                            }
                                                        }
                                                        .padding(horizontal = 4.dp, vertical = 2.dp),
                                                    horizontalArrangement = Arrangement.spacedBy(if (collapseRightPanel) 0.dp else 6.dp)
                                                ) {
                                                    // LEFT PANEL: Dedicated focal-point Dual Video Stage (100% width when Side-by-Side; 65% when Stacked)
                                                    Box(
                                                        Modifier
                                                            .weight(1f)
                                                            .fillMaxHeight()
                                                            .animateContentSize(animationSpec = tween(280))
                                                    ) {
                                                        val safeLeadIdx = leadIdx.coerceIn(0, (filteredLeadStories.size - 1).coerceAtLeast(0))
                                                        val promotedStory = if (heroSplitStoryId != null) {
                                                            (filteredLeadStories + visibleTopStories).firstOrNull { it.id == heroSplitStoryId }
                                                        } else null
                                                        val heroListForCard = if (promotedStory != null) listOf(promotedStory) else filteredLeadStories
                                                        val heroIdxForCard = if (promotedStory != null) 0 else safeLeadIdx
                                                        val activeLead = heroListForCard.getOrNull(heroIdxForCard)
                                                        LeadStoryCard(
                                                            stories = heroListForCard,
                                                            activeIndex = heroIdxForCard,
                                                            tslUnavailable = simulateTslUnavailable,
                                                            signZoomMode = signZoomMode,
                                                            serverUrl = effectiveStreamBaseUrl,
                                                            isPlayingVideo = (activeLead != null && playingStoryId == activeLead.id),
                                                            isPausedVideo = (activeLead != null && pausedStoryId == activeLead.id),
                                                            slidUpCompact = false,
                                                            isLandscape = true,
                                                            pipInlayMode = pipInlayMode,
                                                            heroSideBySide = heroSideBySide,
                                                            captionsEnabled = captionsEnabled,
                                                            signerCaptionMode = signerCaptionMode,
                                                            modifier = Modifier.fillMaxSize(),
                                                            onCollapseDrawer = { alertDrawerExpanded = false; previewActionId = null; bottomNavRevealed = false },
                                                            onTogglePlay = {
                                                                if (activeLead != null) toggleStoryPlayPause(activeLead)
                                                            },
                                                            onEnterSideBySide = {
                                                                sideBySideStoryId = null
                                                                heroSideBySide = true
                                                                landscapeVideoStacked = false
                                                                if (activeLead != null) {
                                                                    heroSplitStoryId = activeLead.id
                                                                    playingStoryId = activeLead.id
                                                                    pausedStoryId = null
                                                                }
                                                            },
                                                            onExitSideBySide = {
                                                                heroSideBySide = false
                                                            },
                                                            onOpenSettings = { currentRoute = "Settings" },
                                                            onSelectDot = { leadIdx = it },
                                                            onOpenStory = { st -> openStoryReader(st) },
                                                            onVideoStackedChanged = { isVert ->
                                                                landscapeVideoStacked = isVert
                                                                if (isVert) landscapeEdgeDrawerOpen = false
                                                            }
                                                        )
                                                    }
                                                    // RIGHT PANEL: Visible when videos are STACKED; collapses smoothly when Side-by-Side
                                                    AnimatedVisibility(
                                                        visible = !collapseRightPanel,
                                                        enter = expandHorizontally(animationSpec = tween(280)) + fadeIn(tween(220)),
                                                        exit = shrinkHorizontally(animationSpec = tween(240)) + fadeOut(tween(160)),
                                                        modifier = Modifier.fillMaxHeight()
                                                    ) {
                                                    Column(Modifier.fillMaxWidth(0.36f).fillMaxHeight()) {
                                                        val topExp = expandedRightSection == "top_stories"
                                                        val commExp = expandedRightSection == "community"
                                                        if (!topExp) {
                                                            LandscapeCollapsibleSectionBar(
                                                                title = "Top Stories",
                                                                metaText = "${visibleTopStories.size} stories • Expand",
                                                                isExpanded = false,
                                                                isCommunity = false,
                                                                focusDimmed = focusDimmed
                                                            ) { expandedRightSection = "top_stories" }
                                                        }
                                                        if (!commExp) {
                                                            LandscapeCollapsibleSectionBar(
                                                                title = "Community News",
                                                                metaText = "${communityNews.size} notes • Expand",
                                                                isExpanded = false,
                                                                isCommunity = true,
                                                                focusDimmed = focusDimmed
                                                            ) { expandedRightSection = "community" }
                                                        }
                                                        if (topExp) {
                                                            LandscapeCollapsibleSectionBar(
                                                                title = "Top Stories",
                                                                metaText = "",
                                                                isExpanded = true,
                                                                isCommunity = false,
                                                                focusDimmed = focusDimmed,
                                                                trailingAction = {
                                                                    Text("See All ›", color = InclusaveTokens.AccentCyan, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                                                                }
                                                            ) { expandedRightSection = "none" }
                                                            LazyColumn(state = homeListState, modifier = Modifier.fillMaxWidth().weight(1f)) {
                                                                items(visibleTopStories, key = { it.id }) { st ->
                                                                    StoryListCard(
                                                                        story = st,
                                                                        tslUnavailable = simulateTslUnavailable,
                                                                        focusDimmed = focusDimmed,
                                                                        isLandscape = true,
                                                                        isSideBySidePlaying = sideBySideStoryId == st.id,
                                                                        serverUrl = effectiveStreamBaseUrl,
                                                                        pipInlayMode = pipInlayMode,
                                                                        modifier = Modifier.fillMaxWidth().alpha(if (focusDimmed) 0.28f else 1f),
                                                                        onToggleSideBySide = {
                                                                            heroSideBySide = false
                                                                            heroSplitStoryId = st.id
                                                                            playingStoryId = st.id
                                                                            pausedStoryId = null
                                                                        },
                                                                        onPromoteFullSplit = {
                                                                            sideBySideStoryId = null
                                                                            heroSideBySide = true
                                                                            heroSplitStoryId = st.id
                                                                            playingStoryId = st.id
                                                                            pausedStoryId = null
                                                                        }
                                                                    ) { if (!focusDimmed) openStoryReader(st) }
                                                                }
                                                            }
                                                        }
                                                        if (commExp) {
                                                            LandscapeCollapsibleSectionBar(
                                                                title = "Community News",
                                                                metaText = "",
                                                                isExpanded = true,
                                                                isCommunity = true,
                                                                focusDimmed = focusDimmed,
                                                                trailingAction = {
                                                                    Box(
                                                                        modifier = Modifier
                                                                            .clip(RoundedCornerShape(999.dp))
                                                                            .background(Color(0x2914B8A6))
                                                                            .border(1.dp, Color(0x612DD4BF), RoundedCornerShape(999.dp))
                                                                            .clickable(enabled = !focusDimmed) { if (!focusDimmed) showCommunityComposer = true }
                                                                            .padding(horizontal = 8.dp, vertical = 2.dp)
                                                                    ) {
                                                                        Text("+ Share Note", color = Color(0xFF99F6E4), fontSize = 12.sp, fontWeight = FontWeight.ExtraBold)
                                                                    }
                                                                }
                                                            ) { expandedRightSection = "none" }
                                                            LazyColumn(state = homeListState, modifier = Modifier.fillMaxWidth().weight(1f)) {
                                                                item {
                                                                    CommunityNewsSection(
                                                                        items = communityNews,
                                                                        selectedTopic = selectedCommunityTopic,
                                                                        interestedIds = interestedCommunityIds,
                                                                        focusDimmed = focusDimmed,
                                                                        onSelectTopic = { selectedCommunityTopic = it },
                                                                        onOpenPost = { post ->
                                                                            activeCommunityPost = post
                                                                            currentRoute = "CommunityReader"
                                                                        },
                                                                        onToggleInterest = { post ->
                                                                            val wasLiked = interestedCommunityIds.contains(post.id)
                                                                            interestedCommunityIds = if (wasLiked) interestedCommunityIds - post.id else interestedCommunityIds + post.id
                                                                            communityNews = communityNews.map {
                                                                                if (it.id == post.id) it.copy(interestedCount = (it.interestedCount + if (wasLiked) -1 else 1).coerceAtLeast(0)) else it
                                                                            }
                                                                            scope.launch {
                                                                                val updated = withContext(Dispatchers.IO) { WrapperApiClient.toggleCommunityInterest(serverUrl, post.id, wasLiked) }
                                                                                if (updated != null) {
                                                                                    communityNews = communityNews.map { if (it.id == post.id) it.copy(interestedCount = updated) else it }
                                                                                }
                                                                            }
                                                                        },
                                                                        onOpenComposer = { showCommunityComposer = true }
                                                                    )
                                                                }
                                                            }
                                                        }
                                                    }
                                                    }
                                                }

                                                // RIGHT-EDGE SWIPE ZONE (when collapsed in Side-by-Side):
                                                // Swiping right-to-left along the right edge smoothly animates out the temporary story switcher panel
                                                if (collapseRightPanel && !landscapeEdgeDrawerOpen) {
                                                    Box(
                                                        modifier = Modifier
                                                            .align(Alignment.CenterEnd)
                                                            .fillMaxHeight()
                                                            .width(30.dp)
                                                            .zIndex(24f)
                                                            .pointerInput(Unit) {
                                                                detectHorizontalDragGestures { change, dragAmount ->
                                                                    if (dragAmount < -14f) {
                                                                        change.consume()
                                                                        landscapeEdgeDrawerOpen = true
                                                                    }
                                                                }
                                                            }
                                                            .clickable { landscapeEdgeDrawerOpen = true },
                                                        contentAlignment = Alignment.CenterEnd
                                                    ) {
                                                        Box(
                                                            modifier = Modifier
                                                                .padding(end = 3.dp)
                                                                .width(4.dp)
                                                                .height(54.dp)
                                                                .clip(RoundedCornerShape(99.dp))
                                                                .background(
                                                                    Brush.verticalGradient(
                                                                        listOf(Color(0xAA67E8F9), Color(0xCC22D3EE), Color(0xAA67E8F9))
                                                                    )
                                                                )
                                                        )
                                                    }
                                                }

                                                // Click-away scrim when temporary right-edge drawer is open
                                                if (collapseRightPanel && landscapeEdgeDrawerOpen) {
                                                    Box(
                                                        modifier = Modifier
                                                            .fillMaxSize()
                                                            .zIndex(25f)
                                                            .background(Color(0x5502060C))
                                                            .clickable(
                                                                interactionSource = remember { androidx.compose.foundation.interaction.MutableInteractionSource() },
                                                                indication = null
                                                            ) { landscapeEdgeDrawerOpen = false }
                                                    )
                                                }

                                                // Temporary Slide-Out Top Stories & Community News Drawer (Right-to-Left Swipe Reveal)
                                                androidx.compose.animation.AnimatedVisibility(
                                                    visible = collapseRightPanel && landscapeEdgeDrawerOpen,
                                                    enter = slideInHorizontally(animationSpec = tween(260)) { it } + fadeIn(tween(200)),
                                                    exit = slideOutHorizontally(animationSpec = tween(220)) { it } + fadeOut(tween(160)),
                                                    modifier = Modifier
                                                        .align(Alignment.CenterEnd)
                                                        .zIndex(28f)
                                                        .fillMaxWidth(0.42f)
                                                        .fillMaxHeight()
                                                ) {
                                                    Column(
                                                        modifier = Modifier
                                                            .fillMaxSize()
                                                            .shadow(20.dp, RoundedCornerShape(topStart = 16.dp, bottomStart = 16.dp))
                                                            .clip(RoundedCornerShape(topStart = 16.dp, bottomStart = 16.dp))
                                                            .background(Color(0xF5090D16))
                                                            .border(1.dp, Color(0x5522D3EE), RoundedCornerShape(topStart = 16.dp, bottomStart = 16.dp))
                                                            .pointerInput(Unit) {
                                                                detectHorizontalDragGestures { change, dragAmount ->
                                                                    if (dragAmount > 18f) {
                                                                        change.consume()
                                                                        landscapeEdgeDrawerOpen = false
                                                                    }
                                                                }
                                                            }
                                                            .padding(8.dp),
                                                        verticalArrangement = Arrangement.spacedBy(6.dp)
                                                    ) {
                                                        Row(
                                                            modifier = Modifier.fillMaxWidth(),
                                                            horizontalArrangement = Arrangement.SpaceBetween,
                                                            verticalAlignment = Alignment.CenterVertically
                                                        ) {
                                                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                                                Box(
                                                                    modifier = Modifier
                                                                        .clip(RoundedCornerShape(8.dp))
                                                                        .background(if (edgeDrawerTab == "stories") Color(0xFF0E3A54) else Color(0xFF141B2D))
                                                                        .border(1.dp, if (edgeDrawerTab == "stories") InclusaveTokens.AccentCyan else Color(0x3394A3B8), RoundedCornerShape(8.dp))
                                                                        .clickable { edgeDrawerTab = "stories" }
                                                                        .padding(horizontal = 8.dp, vertical = 4.dp)
                                                                ) {
                                                                    Text("Top Stories (${visibleTopStories.size})", color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                                                }
                                                                Box(
                                                                    modifier = Modifier
                                                                        .clip(RoundedCornerShape(8.dp))
                                                                        .background(if (edgeDrawerTab == "community") Color(0xFF0E3A54) else Color(0xFF141B2D))
                                                                        .border(1.dp, if (edgeDrawerTab == "community") InclusaveTokens.AccentCyan else Color(0x3394A3B8), RoundedCornerShape(8.dp))
                                                                        .clickable { edgeDrawerTab = "community" }
                                                                        .padding(horizontal = 8.dp, vertical = 4.dp)
                                                                ) {
                                                                    Text("Community", color = Color(0xFFCBD5E1), fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                                                }
                                                            }
                                                            Text(
                                                                "✕",
                                                                color = Color(0xFF94A3B8),
                                                                fontSize = 14.sp,
                                                                fontWeight = FontWeight.Bold,
                                                                modifier = Modifier.clickable { landscapeEdgeDrawerOpen = false }.padding(4.dp)
                                                            )
                                                        }
                                                        if (edgeDrawerTab == "stories") {
                                                            LazyColumn(
                                                                modifier = Modifier.fillMaxWidth().weight(1f),
                                                                verticalArrangement = Arrangement.spacedBy(6.dp)
                                                            ) {
                                                                items(visibleTopStories, key = { "edge-${it.id}" }) { st ->
                                                                    val isCur = heroSplitStoryId == st.id || playingStoryId == st.id
                                                                    Row(
                                                                        modifier = Modifier
                                                                            .fillMaxWidth()
                                                                            .clip(RoundedCornerShape(10.dp))
                                                                            .background(if (isCur) Color(0xFF0D2842) else Color(0xFF111827))
                                                                            .border(1.dp, if (isCur) InclusaveTokens.AccentCyan else Color(0x2894A3B8), RoundedCornerShape(10.dp))
                                                                            .clickable {
                                                                                heroSplitStoryId = st.id
                                                                                playingStoryId = st.id
                                                                                pausedStoryId = null
                                                                                landscapeEdgeDrawerOpen = false
                                                                            }
                                                                            .padding(6.dp),
                                                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                                                        verticalAlignment = Alignment.CenterVertically
                                                                    ) {
                                                                        Box(Modifier.size(width = 64.dp, height = 42.dp).clip(RoundedCornerShape(6.dp))) {
                                                                            LayerCSceneArt(st.sceneKind, Modifier.fillMaxSize())
                                                                        }
                                                                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                                                            Text(st.headline, color = Color.White, fontSize = 11.5.sp, fontWeight = FontWeight.Bold, maxLines = 2, overflow = TextOverflow.Ellipsis)
                                                                            Text(if (isCur) "● Playing Dual Feed" else "Tap to switch dual video", color = if (isCur) InclusaveTokens.AccentCyan else Color(0xFF94A3B8), fontSize = 10.sp)
                                                                        }
                                                                    }
                                                                }
                                                            }
                                                        } else {
                                                            LazyColumn(modifier = Modifier.fillMaxWidth().weight(1f)) {
                                                                item {
                                                                    CommunityNewsSection(
                                                                        items = communityNews,
                                                                        selectedTopic = selectedCommunityTopic,
                                                                        interestedIds = interestedCommunityIds,
                                                                        focusDimmed = focusDimmed,
                                                                        onSelectTopic = { selectedCommunityTopic = it },
                                                                        onOpenPost = { post ->
                                                                            landscapeEdgeDrawerOpen = false
                                                                            activeCommunityPost = post
                                                                            currentRoute = "CommunityReader"
                                                                        },
                                                                        onToggleInterest = { post ->
                                                                            val wasLiked = interestedCommunityIds.contains(post.id)
                                                                            interestedCommunityIds = if (wasLiked) interestedCommunityIds - post.id else interestedCommunityIds + post.id
                                                                            communityNews = communityNews.map {
                                                                                if (it.id == post.id) it.copy(interestedCount = (it.interestedCount + if (wasLiked) -1 else 1).coerceAtLeast(0)) else it
                                                                            }
                                                                        },
                                                                        onOpenComposer = {
                                                                            landscapeEdgeDrawerOpen = false
                                                                            showCommunityComposer = true
                                                                        }
                                                                    )
                                                                }
                                                            }
                                                        }
                                                    }
                                                }

                                                // Click-away overlay when Alerts Slide-Up Drawer is open: any outside tap gracefully dismisses it
                                                if (alertsTrayOpen) {
                                                    Box(
                                                        modifier = Modifier
                                                            .fillMaxSize()
                                                            .zIndex(20f)
                                                            .background(Color(0x2E02060C))
                                                            .clickable(
                                                                interactionSource = remember { androidx.compose.foundation.interaction.MutableInteractionSource() },
                                                                indication = null
                                                            ) {
                                                                alertsTrayOpen = false
                                                                landscapeNavVisible = false
                                                            }
                                                    )
                                                }

                                                // SINGLE Landscape Quick Cards + Emergency/Network-Clear Slide-Up Drawer
                                                // Default CLOSED; revealed from bottom-up when Alerts button is pressed (~56% width, elevated over right panel)
                                                androidx.compose.animation.AnimatedVisibility(
                                                    visible = alertsTrayOpen,
                                                    enter = slideInVertically(initialOffsetY = { it }) + fadeIn(),
                                                    exit = slideOutVertically(targetOffsetY = { it }) + fadeOut(),
                                                    modifier = Modifier
                                                        .align(Alignment.BottomEnd)
                                                        .zIndex(30f)
                                                        .padding(end = 10.dp, bottom = 50.dp)
                                                        .fillMaxWidth(0.56f)
                                                ) {
                                                    Column(
                                                        modifier = Modifier
                                                            .fillMaxWidth()
                                                            .shadow(elevation = 18.dp, shape = RoundedCornerShape(16.dp))
                                                            .clip(RoundedCornerShape(16.dp))
                                                            .background(
                                                                androidx.compose.ui.graphics.Brush.verticalGradient(
                                                                    listOf(Color(0xF50B1D33), Color(0xFA061120))
                                                                )
                                                            )
                                                            .border(1.dp, Color(0x5293C5FD), RoundedCornerShape(16.dp))
                                                            .padding(top = 4.dp, bottom = 5.dp)
                                                    ) {
                                                        QuickCardsDemarcationLine(focusDimmed = focusDimmed)
                                                        Box(Modifier.alpha(if (focusDimmed) 0.28f else 1f)) {
                                                            TopicShortcutCarousel(
                                                                shortcuts = DemoSeedData.shortcutsForState(hasVerifiedEmergency),
                                                                focusDimmed = focusDimmed,
                                                                isLandscape = true
                                                            ) { key ->
                                                                if (!focusDimmed) {
                                                                    alertsTrayOpen = false
                                                                    when (key) {
                                                                        "echo_alert" -> { selectedTab = "Alerts"; currentRoute = "Main" }
                                                                        "community" -> {
                                                                            expandedRightSection = "community"
                                                                        }
                                                                    }
                                                                }
                                                            }
                                                        }
                                                        if (isAlertLocallyMinimized && notice != null) {
                                                            Row(
                                                                modifier = Modifier
                                                                    .fillMaxWidth()
                                                                    .padding(horizontal = 8.dp, vertical = 2.dp)
                                                                    .clip(RoundedCornerShape(9.dp))
                                                                    .background(
                                                                        androidx.compose.ui.graphics.Brush.verticalGradient(
                                                                            listOf(Color(0xE02C0C12), Color(0xF016060A))
                                                                        )
                                                                    )
                                                                    .border(1.dp, Color(0x52DC2626), RoundedCornerShape(9.dp))
                                                                    .clickable { locallyMinimizedAlertId = null }
                                                                    .padding(horizontal = 10.dp, vertical = 6.dp),
                                                                horizontalArrangement = Arrangement.SpaceBetween,
                                                                verticalAlignment = Alignment.CenterVertically
                                                            ) {
                                                                Text("Minimised · ${EchoCopy.severity(notice!!.tier)} alert active", color = Color(0xFFF8FAFC), fontWeight = FontWeight.Bold, fontSize = 12.sp, modifier = Modifier.weight(1f))
                                                                Text("Restore ›", color = Color(0xFFF5C451), fontWeight = FontWeight.ExtraBold, fontSize = 12.sp)
                                                            }
                                                        } else {
                                                            SplitEmergencyAlertBanner(
                                                                amberState = amberState,
                                                                notice = notice,
                                                                emergencyActive = emergencyActive,
                                                                isLandscape = true,
                                                                onAmberClick = { alertsTrayOpen = false; showAmberModal = true },
                                                                onRedClick = {
                                                                    alertsTrayOpen = false
                                                                    alertDrawerExpanded = !alertDrawerExpanded
                                                                    if (alertDrawerExpanded) {
                                                                        bottomNavRevealed = false
                                                                        alertPanelPaused = false
                                                                    } else {
                                                                        previewActionId = null
                                                                        bottomNavRevealed = false
                                                                    }
                                                                }
                                                            )
                                                        }
                                                    }
                                                }

                                                // Subtle bottom-edge reveal handle when Landscape Bottom Navbar is gracefully hidden
                                                if (!landscapeNavVisible && !alertsTrayOpen) {
                                                    Box(
                                                        modifier = Modifier
                                                            .align(Alignment.BottomCenter)
                                                            .zIndex(35f)
                                                            .fillMaxWidth(0.32f)
                                                            .height(18.dp)
                                                            .pointerInput(Unit) {
                                                                detectVerticalDragGestures { _, dragAmount ->
                                                                    if (dragAmount < -6f) {
                                                                        landscapeNavVisible = true
                                                                        landscapeNavTick++
                                                                    }
                                                                }
                                                            }
                                                            .clickable(
                                                                interactionSource = remember { androidx.compose.foundation.interaction.MutableInteractionSource() },
                                                                indication = null
                                                            ) {
                                                                landscapeNavVisible = true
                                                                landscapeNavTick++
                                                            },
                                                        contentAlignment = Alignment.BottomCenter
                                                    ) {
                                                        Box(
                                                            modifier = Modifier
                                                                .padding(bottom = 3.dp)
                                                                .width(48.dp)
                                                                .height(3.5.dp)
                                                                .clip(RoundedCornerShape(99.dp))
                                                                .background(Color(0x9960A5FA))
                                                        )
                                                    }
                                                }

                                                // Floating Auto-Dismissing Landscape Bottom Navbar
                                                androidx.compose.animation.AnimatedVisibility(
                                                    visible = landscapeNavVisible || alertsTrayOpen,
                                                    enter = slideInVertically(initialOffsetY = { it }) + fadeIn(),
                                                    exit = slideOutVertically(targetOffsetY = { it }) + fadeOut(),
                                                    modifier = Modifier
                                                        .align(Alignment.BottomCenter)
                                                        .zIndex(40f)
                                                        .fillMaxWidth()
                                                ) {
                                                    PrimaryBottomBarWithHamburger(
                                                        selectedTab = activeNavTab,
                                                        hasActiveAlert = emergencyActive && notice?.verified == true,
                                                        hasLiveWatch = systemLiveTriggered,
                                                        focusDimmed = focusDimmed,
                                                        isLandscape = true,
                                                        fullLandscapeNav = fullLandscapeNav,
                                                        showLabels = navLabels,
                                                        alertsTrayOpen = alertsTrayOpen,
                                                        savedCount = savedIds.size,
                                                        onSelectTab = { tab ->
                                                            landscapeNavTick++
                                                            if (tab == "Alerts") {
                                                                 alertsTrayOpen = false
                                                                 selectedTab = "Alerts"
                                                                 currentRoute = "Main"
                                                                 landscapeNavVisible = true
                                                             } else if (tab == "Learn" && InclusaveConfig.learnEnabled) {
                                                                alertsTrayOpen = false
                                                                activeStory = leadStories.firstOrNull() ?: DemoSeedData.defaultLeadStories.first()
                                                                currentRoute = "P2Study"
                                                            } else {
                                                                alertsTrayOpen = false
                                                                selectedTab = if (tab == "Learn") "Home" else tab
                                                                currentRoute = "Main"
                                                            }
                                                        },
                                                        onDoubleTapAlerts = {
                                                            alertsTrayOpen = false
                                                            selectedTab = "Alerts"; currentRoute = "Main"
                                                        },
                                                        onOpenSos = { alertsTrayOpen = false; currentRoute = "SOS" },
                                                        onOpenSaved = { alertsTrayOpen = false; currentRoute = "Saved" },
                                                        onOpenSettings = { alertsTrayOpen = false; currentRoute = "Settings" },
                                                        onOpenHamburger = { landscapeNavTick++; alertsTrayOpen = false; showHamburger = true }
                                                    )
                                                }
                                            }
                                        } else {
                                        LazyColumn(state = homeListState, modifier = Modifier.fillMaxWidth().weight(1f)) {
                                            item {
                                                // Category Tabs Hidden by Default -> Smooth Accordion In (240ms), Faster Out (120ms)
                                                var showCategoryAccordion by remember { mutableStateOf(false) }
                                                Column(modifier = Modifier.fillMaxWidth()) {
                                                    Row(
                                                        modifier = Modifier
                                                            .fillMaxWidth()
                                                            .clickable { showCategoryAccordion = !showCategoryAccordion }
                                                            .padding(horizontal = 14.dp, vertical = 7.dp),
                                                        horizontalArrangement = Arrangement.SpaceBetween,
                                                        verticalAlignment = androidx.compose.ui.Alignment.CenterVertically
                                                    ) {
                                                        Text(
                                                            text = "Category · $selectedCategory",
                                                            color = InclusaveDesignTokens.TextSecondary,
                                                            fontSize = 12.sp,
                                                            fontWeight = FontWeight.SemiBold
                                                        )
                                                        Text(
                                                            text = if (showCategoryAccordion) "Hide ▲" else "Browse ▾",
                                                            color = InclusaveDesignTokens.AccentCyan,
                                                            fontSize = 11.5.sp,
                                                            fontWeight = FontWeight.Bold
                                                        )
                                                    }
                                                    androidx.compose.animation.AnimatedVisibility(
                                                        visible = showCategoryAccordion,
                                                        enter = androidx.compose.animation.expandVertically(
                                                            animationSpec = androidx.compose.animation.core.tween(240)
                                                        ) + androidx.compose.animation.fadeIn(
                                                            animationSpec = androidx.compose.animation.core.tween(200)
                                                        ),
                                                        exit = androidx.compose.animation.shrinkVertically(
                                                            animationSpec = androidx.compose.animation.core.tween(120)
                                                        ) + androidx.compose.animation.fadeOut(
                                                            animationSpec = androidx.compose.animation.core.tween(100)
                                                        )
                                                    ) {
                                                        EditorialCategoryCarousel(categoriesList, selectedCategory, focusDimmed) { cat ->
                                                            if (!focusDimmed) {
                                                                selectedCategory = cat
                                                                leadIdx = 0
                                                                showCategoryAccordion = false
                                                            }
                                                        }
                                                    }
                                                }
                                            }
                                            item {
                                                val catLeadStories = remember(leadStories, stories, selectedCategory) {
                                                    if (selectedCategory.equals("Latest", ignoreCase = true)) {
                                                        leadStories
                                                    } else {
                                                        (leadStories + stories)
                                                            .distinctBy { it.id }
                                                            .filter { it.category.equals(selectedCategory, ignoreCase = true) && !it.videoUrl.isNullOrBlank() }
                                                    }
                                                }
                                                val activeLead = catLeadStories.getOrNull(leadIdx.coerceIn(0, (catLeadStories.size - 1).coerceAtLeast(0)))
                                                if (catLeadStories.isEmpty()) {
                                                    Column(
                                                        modifier = Modifier
                                                            .fillMaxWidth()
                                                            .padding(horizontal = 12.dp, vertical = 8.dp)
                                                            .inclusaveGlassCard(16.dp)
                                                            .padding(18.dp),
                                                        horizontalAlignment = androidx.compose.ui.Alignment.CenterHorizontally,
                                                        verticalArrangement = Arrangement.spacedBy(8.dp)
                                                    ) {
                                                        Text(
                                                            "No videos available in $selectedCategory yet",
                                                            color = InclusaveDesignTokens.TextPrimary,
                                                            fontSize = 15.sp,
                                                            fontWeight = FontWeight.Bold
                                                        )
                                                        Text(
                                                            "Verified dual-feed broadcasts for $selectedCategory will appear here as soon as they are published.",
                                                            color = InclusaveDesignTokens.TextSecondary,
                                                            fontSize = 12.sp,
                                                            textAlign = androidx.compose.ui.text.style.TextAlign.Center
                                                        )
                                                        Box(
                                                            modifier = Modifier
                                                                .clip(RoundedCornerShape(8.dp))
                                                                .background(InclusaveDesignTokens.AccentBlue)
                                                                .clickable { selectedCategory = "Latest"; leadIdx = 0 }
                                                                .padding(horizontal = 14.dp, vertical = 7.dp)
                                                        ) {
                                                            Text("Return to Latest", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                                        }
                                                    }
                                                } else {
                                                    LeadStoryCard(
                                                        stories = catLeadStories,
                                                        activeIndex = leadIdx.coerceIn(0, (catLeadStories.size - 1).coerceAtLeast(0)),
                                                        tslUnavailable = simulateTslUnavailable || signCode == "NONE",
                                                        signZoomMode = signZoomMode,
                                                        serverUrl = effectiveStreamBaseUrl,
                                                        isPlayingVideo = (activeLead != null && playingStoryId == activeLead.id),
                                                        isPausedVideo = (activeLead != null && pausedStoryId == activeLead.id),
                                                        slidUpCompact = false,
                                                        pipInlayMode = pipInlayMode,
                                                        captionsEnabled = captionsEnabled,
                                                        signerCaptionMode = signerCaptionMode,
                                                        heroSideBySide = heroSideBySide,
                                                        onCollapseDrawer = { alertDrawerExpanded = false; previewActionId = null; bottomNavRevealed = false },
                                                        onTogglePlay = {
                                                            if (activeLead != null) toggleStoryPlayPause(activeLead)
                                                        },
                                                        onEnterSideBySide = {
                                                            heroSideBySide = true
                                                            if (activeLead != null) {
                                                                playingStoryId = activeLead.id
                                                                pausedStoryId = null
                                                            }
                                                        },
                                                        onExitSideBySide = { heroSideBySide = false },
                                                        onOpenSettings = { currentRoute = "Settings" },
                                                        onSelectDot = { leadIdx = it },
                                                        onOpenStory = { st -> openStoryReader(st) }
                                                    )
                                                }
                                            }
                                            item {
                                                // Retracted Left-Tagged Animated Ambient Pill (auto-expands full-width on alert!)
                                                val homeAmbState by AmbientSoundListener.state.collectAsState()
                                                val hasAmbAlert = homeAmbState.activeAlert != null || hasVerifiedEmergency
                                                val homeAmbientStatus = when {
                                                    homeAmbState.activeAlert != null -> homeAmbState.activeAlert!!.type.label
                                                    hasVerifiedEmergency -> notice?.title ?: "Alert Active"
                                                    homeAmbState.isListening -> "Listening"
                                                    else -> "Quiet"
                                                }
                                                val homeAmbientColor = when {
                                                    hasAmbAlert -> InclusaveDesignTokens.AccentRedText
                                                    homeAmbState.isListening -> InclusaveDesignTokens.AccentEmeraldText
                                                    else -> InclusaveDesignTokens.TextSecondary
                                                }
                                                val pulseTransition = androidx.compose.animation.core.rememberInfiniteTransition(label = "ambPulse")
                                                val iconPulseAlpha by pulseTransition.animateFloat(
                                                    initialValue = 0.45f,
                                                    targetValue = 1.0f,
                                                    animationSpec = androidx.compose.animation.core.infiniteRepeatable(
                                                        animation = androidx.compose.animation.core.tween(850),
                                                        repeatMode = androidx.compose.animation.core.RepeatMode.Reverse
                                                    ),
                                                    label = "ambAlpha"
                                                )
                                                Box(
                                                    modifier = Modifier
                                                        .fillMaxWidth()
                                                        .padding(horizontal = 10.dp, vertical = 5.dp),
                                                    contentAlignment = Alignment.CenterStart
                                                ) {
                                                    Row(
                                                        modifier = Modifier
                                                            .then(if (hasAmbAlert) Modifier.fillMaxWidth() else Modifier.wrapContentWidth())
                                                            .clip(RoundedCornerShape(14.dp))
                                                            .background(if (hasAmbAlert) Color(0xE63F151D) else Color(0xE60B1220))
                                                            .border(
                                                                1.dp,
                                                                if (hasAmbAlert) Color(0x99F87171) else if (homeAmbState.isListening) Color(0x881AD1A8) else Color(0x44344B63),
                                                                RoundedCornerShape(14.dp)
                                                            )
                                                            .clickable { showAmbientListener = true }
                                                            .padding(horizontal = 10.dp, vertical = 7.dp),
                                                        verticalAlignment = Alignment.CenterVertically,
                                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                                    ) {
                                                        Box(
                                                            modifier = Modifier
                                                                .size(28.dp)
                                                                .clip(RoundedCornerShape(8.dp))
                                                                .background(if (hasAmbAlert) Color(0xFF7F1D1D) else InclusaveDesignTokens.AccentTealSurface)
                                                                .alpha(if (homeAmbState.isListening || hasAmbAlert) iconPulseAlpha else 1f),
                                                            contentAlignment = Alignment.Center
                                                        ) {
                                                            AmbientWaveformIcon(
                                                                tint = if (hasAmbAlert) Color(0xFFFCA5A5) else InclusaveDesignTokens.AccentTealText,
                                                                modifier = Modifier.size(16.dp)
                                                            )
                                                        }
                                                        Column(verticalArrangement = Arrangement.spacedBy(1.dp)) {
                                                            Text(
                                                                "Ambient",
                                                                color = InclusaveDesignTokens.TextPrimary,
                                                                fontSize = 12.sp,
                                                                fontWeight = FontWeight.Bold,
                                                                maxLines = 1
                                                            )
                                                            Text(
                                                                homeAmbientStatus,
                                                                color = homeAmbientColor,
                                                                fontSize = 10.5.sp,
                                                                fontWeight = FontWeight.SemiBold,
                                                                maxLines = if (hasAmbAlert) 2 else 1
                                                            )
                                                        }
                                                    }
                                                }
                                            }
                                            item {
                                                Column(Modifier.fillMaxWidth().alpha(if (focusDimmed) 0.28f else 1f)) {
                                                    Row(
                                                        Modifier.fillMaxWidth().padding(start = 12.dp, end = 12.dp, top = 8.dp, bottom = 4.dp),
                                                        horizontalArrangement = Arrangement.SpaceBetween,
                                                        verticalAlignment = androidx.compose.ui.Alignment.CenterVertically
                                                    ) {
                                                        Text(
                                                            "Top Stories",
                                                            color = Color(0xFFF8FAFC),
                                                            fontWeight = FontWeight.SemiBold,
                                                            fontSize = 16.sp,
                                                            letterSpacing = (-0.25).sp,
                                                            lineHeight = 20.sp
                                                        )
                                                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                                                            Text(
                                                                if (storiesHorizontal) "See All ›" else "Compact ‹",
                                                                color = Color(0xFF38BDF8),
                                                                fontWeight = FontWeight.Medium,
                                                                fontSize = 13.sp,
                                                                modifier = Modifier.clickable { storiesHorizontal = !storiesHorizontal }
                                                            )
                                                        }
                                                    }
                                                }
                                            }
                                            if (storiesHorizontal) {
                                                item {
                                                    androidx.compose.foundation.lazy.LazyRow(
                                                        modifier = Modifier.fillMaxWidth().alpha(if (focusDimmed) 0.28f else 1f),
                                                        contentPadding = PaddingValues(horizontal = 10.dp),
                                                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                                                    ) {
                                                        items(visibleTopStories, key = { it.id }) { st ->
                                                            StoryListCard(
                                                                story = st,
                                                                tslUnavailable = simulateTslUnavailable,
                                                                focusDimmed = focusDimmed,
                                                                modifier = Modifier.width(172.dp)
                                                            ) { if (!focusDimmed) openStoryReader(st) }
                                                        }
                                                    }
                                                }
                                            } else {
                                                items(visibleTopStories, key = { it.id }) { st ->
                                                    StoryListCard(
                                                        story = st,
                                                        tslUnavailable = simulateTslUnavailable,
                                                        focusDimmed = focusDimmed,
                                                        modifier = Modifier.fillMaxWidth().padding(horizontal = 6.dp).alpha(if (focusDimmed) 0.28f else 1f)
                                                    ) { if (!focusDimmed) openStoryReader(st) }
                                                }
                                            }
                                            // Community News section (distinct community-interest feed, not broadcast news)
                                            item {
                                                CommunityNewsSection(
                                                    items = communityNews,
                                                    selectedTopic = selectedCommunityTopic,
                                                    interestedIds = interestedCommunityIds,
                                                    focusDimmed = focusDimmed,
                                                    onSelectTopic = { selectedCommunityTopic = it },
                                                    onOpenPost = { post ->
                                                        activeCommunityPost = post
                                                        currentRoute = "CommunityReader"
                                                    },
                                                    onToggleInterest = { post ->
                                                        val wasLiked = interestedCommunityIds.contains(post.id)
                                                        interestedCommunityIds = if (wasLiked) interestedCommunityIds - post.id else interestedCommunityIds + post.id
                                                        communityNews = communityNews.map {
                                                            if (it.id == post.id) it.copy(interestedCount = (it.interestedCount + if (wasLiked) -1 else 1).coerceAtLeast(0)) else it
                                                        }
                                                        scope.launch {
                                                            val updated = withContext(Dispatchers.IO) { WrapperApiClient.toggleCommunityInterest(serverUrl, post.id, wasLiked) }
                                                            if (updated != null) {
                                                                communityNews = communityNews.map { if (it.id == post.id) it.copy(interestedCount = updated) else it }
                                                            }
                                                        }
                                                    },
                                                    onOpenComposer = { showCommunityComposer = true }
                                                )
                                            }
                                        }
                                        }

                                        // Portrait Quick Cards + Emergency/Network-Clear Collapsed into Slide-Up Drawer (toggled by Alerts button!)
                                        if (!isLandscape && alertsTrayOpen) {
                                        Box(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .background(
                                                    androidx.compose.ui.graphics.Brush.verticalGradient(
                                                        listOf(Color(0xF50B1D33), Color(0xFC040A13))
                                                    )
                                                )
                                                .border(1.dp, Color(0x5293C5FD), RoundedCornerShape(topStart = 14.dp, topEnd = 14.dp))
                                                .padding(top = 3.dp, bottom = 3.dp)
                                        ) {
                                        Column(modifier = Modifier.fillMaxWidth()) {
                                            QuickCardsDemarcationLine(focusDimmed = focusDimmed)
                                            Box(Modifier.alpha(if (focusDimmed) 0.28f else 1f)) {
                                                TopicShortcutCarousel(
                                                    shortcuts = DemoSeedData.shortcutsForState(hasVerifiedEmergency),
                                                    focusDimmed = focusDimmed,
                                                    isLandscape = false
                                                ) { key ->
                                                    if (!focusDimmed) {
                                                        when (key) {
                                                            "echo_alert" -> { selectedTab = "Alerts"; currentRoute = "Main" }
                                                            "community" -> {
                                                                val targetIdx = if (storiesHorizontal) 4 else 3 + visibleTopStories.size
                                                                scope.launch { homeListState.animateScrollToItem(targetIdx) }
                                                            }
                                                        }
                                                    }
                                                }
                                            }
                                            if (isAlertLocallyMinimized && notice != null) {
                                                Row(
                                                    modifier = Modifier
                                                        .fillMaxWidth()
                                                        .padding(horizontal = 10.dp, vertical = 3.dp)
                                                        .clip(RoundedCornerShape(10.dp))
                                                        .background(
                                                            androidx.compose.ui.graphics.Brush.verticalGradient(
                                                                listOf(Color(0xE02C0C12), Color(0xF016060A))
                                                            )
                                                        )
                                                        .border(1.dp, Color(0x52DC2626), RoundedCornerShape(10.dp))
                                                        .clickable { locallyMinimizedAlertId = null }
                                                        .padding(horizontal = 12.dp, vertical = 8.dp),
                                                    horizontalArrangement = Arrangement.SpaceBetween,
                                                    verticalAlignment = Alignment.CenterVertically
                                                ) {
                                                    Text("Minimised · ${EchoCopy.severity(notice!!.tier)} alert still active", color = Color(0xFFF8FAFC), fontWeight = FontWeight.Bold, fontSize = 12.sp, modifier = Modifier.weight(1f))
                                                    Text("Restore ›", color = Color(0xFFF5C451), fontWeight = FontWeight.ExtraBold, fontSize = 12.sp)
                                                }
                                            } else {
                                                SplitEmergencyAlertBanner(
                                                    amberState = amberState,
                                                    notice = notice,
                                                    emergencyActive = emergencyActive,
                                                    isLandscape = false,
                                                    onAmberClick = { showAmberModal = true },
                                                    onRedClick = {
                                                        alertsTrayOpen = false
                                                        alertDrawerExpanded = !alertDrawerExpanded
                                                        if (alertDrawerExpanded) {
                                                            bottomNavRevealed = false
                                                            alertPanelPaused = false
                                                        } else {
                                                            previewActionId = null
                                                            bottomNavRevealed = false
                                                        }
                                                    }
                                                )
                                            }
                                        }
                                        }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                // Share a Community Note Composer Dialog
                if (showCommunityComposer) {
                    AlertDialog(
                        onDismissRequest = { showCommunityComposer = false },
                        title = { Text("Share a Community Note", fontWeight = FontWeight.ExtraBold) },
                        text = {
                            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text("Post neighbourhood events, volunteer drives, or local-interest notices.", fontSize = 12.sp)
                                OutlinedTextField(value = commDraftTitle, onValueChange = { commDraftTitle = it }, label = { Text("Headline") }, singleLine = true)
                                OutlinedTextField(value = commDraftParish, onValueChange = { commDraftParish = it }, label = { Text("Area / Parish") }, singleLine = true)
                                OutlinedTextField(value = commDraftBy, onValueChange = { commDraftBy = it }, label = { Text("Group or Neighbour Name") }, singleLine = true)
                                OutlinedTextField(value = commDraftSummary, onValueChange = { commDraftSummary = it }, label = { Text("Community Details") }, maxLines = 3)
                            }
                        },
                        confirmButton = {
                            Button(
                                enabled = commDraftTitle.isNotBlank() && commDraftSummary.isNotBlank(),
                                onClick = {
                                    val t = commDraftTitle.trim()
                                    val p = commDraftParish.trim().ifEmpty { "Local Area" }
                                    val b = commDraftBy.trim().ifEmpty { "Local Neighbour" }
                                    val s = commDraftSummary.trim()
                                    val localItem = CommunityNewsItem(
                                        id = "comm-local-${System.currentTimeMillis()}",
                                        topicTag = commDraftTopic,
                                        parish = p,
                                        title = t,
                                        summary = s,
                                        body = s,
                                        contributorName = b,
                                        contributorRole = "Resident",
                                        eventWhen = "Just shared",
                                        interestedCount = 1
                                    )
                                    communityNews = listOf(localItem) + communityNews
                                    commDraftTitle = ""
                                    commDraftSummary = ""
                                    showCommunityComposer = false
                                    scope.launch {
                                        val ok = withContext(Dispatchers.IO) {
                                            WrapperApiClient.submitCommunityPost(serverUrl, t, p, commDraftTopic, b, s)
                                        }
                                        if (ok) {
                                            val refreshed = withContext(Dispatchers.IO) { WrapperApiClient.fetchHome(serverUrl, selectedCategory) }
                                            if (refreshed != null) communityNews = refreshed.communityNews
                                        }
                                    }
                                }
                            ) { Text("Publish Note") }
                        },
                        dismissButton = { TextButton(onClick = { showCommunityComposer = false }) { Text("Cancel") } }
                    )
                }

                // Right-Aligned Hamburger Overflow Sheet (inherits Bottom Navbar dark-glass style)
                if (showHamburger) {
                    ModalBottomSheet(
                        onDismissRequest = { showHamburger = false },
                        containerColor = Color(0xFF0B101B),
                        contentColor = Color(0xFFF8FAFC),
                        dragHandle = {
                            Box(
                                Modifier
                                    .padding(top = 10.dp, bottom = 6.dp)
                                    .width(40.dp)
                                    .height(4.dp)
                                    .clip(RoundedCornerShape(99.dp))
                                    .background(Color(0xFF334155))
                            )
                        }
                    ) {
                        Column(
                            Modifier
                                .fillMaxWidth()
                                .background(Color(0xFF0B101B))
                                .navigationBarsPadding()
                                .padding(horizontal = 16.dp, vertical = 8.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            // 1. Modern DHH Profile & Status Header Card
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(16.dp))
                                    .background(Color(0xFF141B2D))
                                    .border(0.8.dp, Color(0x2894A3B8), RoundedCornerShape(16.dp))
                                    .clickable { showHamburger = false; currentRoute = "Settings" }
                                    .padding(14.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Box(
                                    Modifier.size(42.dp).clip(androidx.compose.foundation.shape.CircleShape).background(Color(0xFF1E3A5F)).border(1.dp, Color(0x5538BDF8), androidx.compose.foundation.shape.CircleShape),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text("IN", color = Color(0xFF7DD3FC), fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                                }
                                Column(Modifier.weight(1f)) {
                                    Text("Inclusave Command", color = Color(0xFFF8FAFC), fontWeight = FontWeight.SemiBold, fontSize = 15.5.sp, letterSpacing = (-0.2).sp)
                                    Text("DHH Mode · $signCode Active · CC ${if (captionsEnabled) "On" else "Off"}", color = Color(0xFF94A3B8), fontSize = 11.5.sp)
                                }
                                Box(
                                    Modifier.clip(RoundedCornerShape(99.dp)).background(Color(0xFF13313B)).padding(horizontal = 9.dp, vertical = 4.dp)
                                ) {
                                    Text("Quiet", color = Color(0xFF5EEAD4), fontSize = 10.5.sp, fontWeight = FontWeight.SemiBold)
                                }
                            }

                            // 2. Cutting-Edge 2x2 Bento Action Grid
                            @Composable
                            fun BentoMenuTile(
                                title: String,
                                subtitle: String,
                                grad: List<Color>,
                                borderCol: Color,
                                modifier: Modifier,
                                icon: @Composable () -> Unit,
                                onClick: () -> Unit
                            ) {
                                Column(
                                    modifier = modifier
                                        .clip(RoundedCornerShape(16.dp))
                                        .background(Brush.linearGradient(grad))
                                        .border(0.8.dp, borderCol, RoundedCornerShape(16.dp))
                                        .clickable(onClick = onClick)
                                        .padding(13.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Box(
                                        Modifier.size(34.dp).clip(RoundedCornerShape(10.dp)).background(Color(0x330B101B)),
                                        contentAlignment = Alignment.Center
                                    ) { icon() }
                                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                        Text(title, color = Color(0xFFF8FAFC), fontWeight = FontWeight.SemiBold, fontSize = 13.5.sp, letterSpacing = (-0.15).sp)
                                        Text(subtitle, color = Color(0xFFCBD5E1), fontSize = 11.sp, maxLines = 1)
                                    }
                                }
                            }

                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                BentoMenuTile(
                                    title = "Echo Listener",
                                    subtitle = "Ambient radar",
                                    grad = listOf(Color(0xFF113842), Color(0xFF141B2D)),
                                    borderCol = Color(0x452DD4BF),
                                    modifier = Modifier.weight(1f),
                                    icon = { AmbientWaveformIcon(tint = Color(0xFF5EEAD4), modifier = Modifier.size(19.dp)) }
                                ) { showHamburger = false; showAmbientListener = true }
                                BentoMenuTile(
                                    title = "SOS & 999 Relay",
                                    subtitle = "Two-way text SOS",
                                    grad = if (hasVerifiedEmergency) listOf(Color(0xFF5A1219), Color(0xFF1F1118)) else listOf(Color(0xFF2B2418), Color(0xFF141B2D)),
                                    borderCol = if (hasVerifiedEmergency) Color(0x66EF4444) else Color(0x40F59E0B),
                                    modifier = Modifier.weight(1f),
                                    icon = { BottomNavGlyph("Alerts", isSelected = false, tint = if (hasVerifiedEmergency) Color(0xFFFCA5A5) else Color(0xFFFCD34D), modifier = Modifier.size(18.dp)) }
                                ) { showHamburger = false; currentRoute = "SOS" }
                            }
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                BentoMenuTile(
                                    title = "Watch TTSL",
                                    subtitle = "Signed broadcasts",
                                    grad = listOf(Color(0xFF132D4F), Color(0xFF141B2D)),
                                    borderCol = Color(0x4038BDF8),
                                    modifier = Modifier.weight(1f),
                                    icon = { BottomNavGlyph("Home", isSelected = true, tint = Color(0xFF7DD3FC), modifier = Modifier.size(18.dp)) }
                                ) { showHamburger = false; selectedTab = "Watch"; currentRoute = "Main" }
                                BentoMenuTile(
                                    title = "Saved Library",
                                    subtitle = "${savedIds.size + savedLearningKeys.size} items offline",
                                    grad = listOf(Color(0xFF232042), Color(0xFF141B2D)),
                                    borderCol = Color(0x40A855F7),
                                    modifier = Modifier.weight(1f),
                                    icon = { BottomNavGlyph("Learn", isSelected = false, tint = Color(0xFFD8B4FE), modifier = Modifier.size(18.dp)) }
                                ) { showHamburger = false; currentRoute = "Saved" }
                            }

                            // 3. Modern Grouped Inset Exploration List
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(16.dp))
                                    .background(Color(0xFF141B2D))
                                    .border(0.8.dp, Color(0x2294A3B8), RoundedCornerShape(16.dp))
                            ) {
                                @Composable
                                fun InsetExploreRow(title: String, subtitle: String, pill: String? = null, showDivider: Boolean = true, onClick: () -> Unit) {
                                    Column(Modifier.fillMaxWidth().clickable(onClick = onClick)) {
                                        Row(
                                            Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 12.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                                        ) {
                                            Column(Modifier.weight(1f)) {
                                                Text(title, color = Color(0xFFF8FAFC), fontSize = 13.5.sp, fontWeight = FontWeight.Medium)
                                                Text(subtitle, color = Color(0xFF94A3B8), fontSize = 11.sp)
                                            }
                                            if (pill != null) {
                                                Box(Modifier.clip(RoundedCornerShape(99.dp)).background(Color(0xFF1B253A)).padding(horizontal = 8.dp, vertical = 3.dp)) {
                                                    Text(pill, color = Color(0xFF7DD3FC), fontSize = 10.5.sp, fontWeight = FontWeight.Medium)
                                                }
                                            }
                                            Text("›", color = Color(0xFF64748B), fontSize = 18.sp, fontWeight = FontWeight.Medium)
                                        }
                                        if (showDivider) {
                                            HorizontalDivider(color = Color(0x1F94A3B8), thickness = 0.7.dp, modifier = Modifier.padding(horizontal = 14.dp))
                                        }
                                    }
                                }
                                InsetExploreRow("Explore News Topics", "Latest, Politics, Sports, Lifestyle, Business", pill = selectedCategory) { showHamburger = false; showCategoriesDialog = true }
                                InsetExploreRow("Accessibility & Settings", "Language packs, contrast, captions & alerts", pill = signCode) { showHamburger = false; currentRoute = "Settings" }
                                InsetExploreRow("Settings & Diagnostics", "Server connection, privacy & test mode", showDivider = false) { showHamburger = false; currentRoute = "Settings" }
                            }
                            Spacer(Modifier.height(10.dp))
                        }
                    }
                }

                if (showAmbientListener) {
                    AmbientListenerSheet(
                        context = this@MainActivity,
                        serverUrl = effectiveStreamBaseUrl,
                        onRequestMicPermission = { micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO) },
                        onOpenSos = { currentRoute = "SOS" },
                        onClose = { showAmbientListener = false }
                    )
                }

                if (showCategoriesDialog) {
                    AlertDialog(
                        onDismissRequest = { showCategoriesDialog = false },
                        title = { Text("News Categories") },
                        text = {
                            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                categoriesList.forEach { cat ->
                                    TextButton(
                                        onClick = {
                                            selectedCategory = cat
                                            selectedTab = "Home"
                                            currentRoute = "Main"
                                            showCategoriesDialog = false
                                        },
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Text(
                                            if (cat == selectedCategory) "✓ $cat" else cat,
                                            fontWeight = if (cat == selectedCategory) FontWeight.Bold else FontWeight.Normal
                                        )
                                    }
                                }
                            }
                        },
                        confirmButton = { TextButton(onClick = { showCategoriesDialog = false }) { Text("Close") } }
                    )
                }

                // Programmatically Independent Amber Caution Status Modal
                if (showAmberModal) {
                    AlertDialog(
                        onDismissRequest = { showAmberModal = false },
                        title = { Text("Amber Caution Segment (${amberState.severity})") },
                        text = {
                            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text("Decoupled from the Red Emergency Plate: tracks TTMS watch status & telemetry independently.")
                                TextButton(onClick = { amberState = amberState.copy(visible = true, severity = "ADVISORY"); showAmberModal = false }) { Text("Set Amber to Advisory Watch") }
                                TextButton(onClick = { amberState = amberState.copy(visible = true, severity = "EMERGENCY"); showAmberModal = false }) { Text("Sync Amber to Active Emergency") }
                                TextButton(onClick = { amberState = amberState.copy(visible = false); showAmberModal = false }) { Text("Hide Amber Caution Segment") }
                            }
                        },
                        confirmButton = { TextButton(onClick = { showAmberModal = false }) { Text("Close") } }
                    )
                }

                // Utility Modal (CC / Vibrate)
                if (activeUtilityModal != null) {
                    AlertDialog(
                        onDismissRequest = { activeUtilityModal = null },
                        title = { Text("Accessibility: ${activeUtilityModal!!.uppercase()}") },
                        text = {
                            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                if (activeUtilityModal == "sign") {
                                    TextButton(onClick = { signCode = "TTSL"; activeUtilityModal = null }) { Text("TTSL (Trinidad & Tobago Sign Language)") }
                                    TextButton(onClick = { signCode = "TTSL"; activeUtilityModal = null }) { Text("TTSL (Tobago Variant)") }
                                    TextButton(onClick = { signCode = "NONE"; activeUtilityModal = null }) { Text("Off (Text & Captions Only)") }
                                } else if (activeUtilityModal == "cc") {
                                    TextButton(onClick = { captionsEnabled = !captionsEnabled; activeUtilityModal = null }) { Text("Toggle Captions (Currently ${if (captionsEnabled) "ON" else "OFF"})") }
                                } else {
                                    Text("Flash-free: this app never flashes or strobes.")
                                    TextButton(onClick = { hapticsEnabled = !hapticsEnabled; activeUtilityModal = null }) { Text("Toggle Haptics (Currently ${if (hapticsEnabled) "ON" else "OFF"})") }
                                }
                            }
                        },
                        confirmButton = { TextButton(onClick = { activeUtilityModal = null }) { Text("Close") } }
                    )
                }

                // Condition details (rain, wind, lightning, hot spell, Saharan dust, traffic, utilities) switched on by the CMS
                conditionDetail?.let { cd ->
                    AlertDialog(
                        onDismissRequest = { conditionDetail = null },
                        title = { Text(cd.label, fontWeight = FontWeight.Bold) },
                        text = { Text(if (cd.detail.isNotBlank()) cd.detail else "Check official sources for updates.") },
                        confirmButton = { TextButton(onClick = { conditionDetail = null }, modifier = Modifier.defaultMinSize(minHeight = 48.dp)) { Text("Close") } }
                    )
                }

                // Confirm SOS: plain words, one clear action
                if (showSosConfirmModal) {
                    AlertDialog(
                        onDismissRequest = { showSosConfirmModal = false },
                        title = { Text("Send SOS?", fontWeight = FontWeight.Bold) },
                        text = { Text("This is a test. Your message and location go to the Echo Alert test platform. It does not contact emergency services.") },
                        confirmButton = {
                            Button(
                                onClick = {
                                    showSosConfirmModal = false
                                    scope.launch {
                                        val sosMsg = withContext(Dispatchers.IO) { WrapperApiClient.sendSimulatedSos(serverUrl, sosLandmark) }
                                        sosStatusBanner = sosMsg
                                        if (EchoCopy.isNotSent(sosMsg)) {
                                            EchoPrefs.get(context).pendingSos = sosLandmark
                                            EchoHaptics.play(context, "error")
                                        } else {
                                            EchoPrefs.get(context).pendingSos = null
                                            EchoHaptics.play(context, "confirm")
                                        }
                                    }
                                },
                                modifier = Modifier.defaultMinSize(minHeight = 48.dp),
                                colors = ButtonDefaults.buttonColors(containerColor = InclusaveTokens.AlertRed, contentColor = Color.White)
                            ) { Text("Send SOS", fontWeight = FontWeight.ExtraBold) }
                        },
                        dismissButton = { TextButton(onClick = { showSosConfirmModal = false }, modifier = Modifier.defaultMinSize(minHeight = 48.dp)) { Text("Cancel") } }
                    )
                }

                // First-run welcome and profile choice
                if (showOnboarding) {
                    EchoOnboarding { chosen ->
                        when (chosen) {
                            "deaf" -> { signCode = "TTSL"; captionsEnabled = true; hapticsEnabled = true; signZoomMode = 2 }
                            "hoh" -> { signCode = "NONE"; captionsEnabled = true; hapticsEnabled = true; signZoomMode = 0 }
                            "db" -> { signCode = "NONE"; captionsEnabled = true; hapticsEnabled = true; textScale = 1.3f }
                            else -> { }
                        }
                        EchoPrefs.get(context).onboarded = true
                        showOnboarding = false
                    }
                }

                // Global Persistent Emergency Banner & Zero-Scroll Emergency Particulars Modal
                var emergencyModalOpen by remember { mutableStateOf(false) }
                var lastAutoEmergencyId by remember { mutableStateOf<String?>(null) }
                val isOnAlertsScreen = (currentRoute == "AlertsHub") || (currentRoute == "Main" && selectedTab == "Alerts")

                // Automatically drop down the Emergency Particulars Modal when a NEW verified emergency arrives
                LaunchedEffect(hasVerifiedEmergency, notice?.id, isAlertLocallyMinimized, isOnAlertsScreen) {
                    val nid = notice?.id
                    if (hasVerifiedEmergency && nid != null && !isAlertLocallyMinimized && nid != lastAutoEmergencyId) {
                        lastAutoEmergencyId = nid
                        if (!isOnAlertsScreen) {
                            emergencyModalOpen = true
                        }
                    } else if (!hasVerifiedEmergency) {
                        emergencyModalOpen = false
                        lastAutoEmergencyId = null
                    }
                }

                if (notice != null) {
                    Box(
                        modifier = Modifier.fillMaxSize().zIndex(90f),
                        contentAlignment = Alignment.TopCenter
                    ) {
                        GlobalFloatingEmergencyBanner(
                            notice = notice!!,
                            visible = hasVerifiedEmergency && !isAlertLocallyMinimized && !isOnAlertsScreen && !emergencyModalOpen,
                            onOpenEmergencyModal = { emergencyModalOpen = true },
                            onNavigateToAlertsHub = {
                                emergencyModalOpen = false
                                selectedTab = "Alerts"
                                currentRoute = "Main"
                            }
                        )
                    }
                }

                if (emergencyModalOpen && hasVerifiedEmergency && notice != null && !isAlertLocallyMinimized) {
                    EmergencyParticularsModal(
                        notice = notice!!,
                        serverUrl = effectiveStreamBaseUrl,
                        tslUnavailable = simulateTslUnavailable,
                        onDismissToBanner = { emergencyModalOpen = false },
                        onClearAlertProcedure = {
                            emergencyModalOpen = false
                            ackStep1Checked = false
                            showAckStep1Dialog = true
                        },
                        onOpenAlertsHub = {
                            emergencyModalOpen = false
                            selectedTab = "Alerts"
                            currentRoute = "Main"
                        },
                        onOpenSos = {
                            emergencyModalOpen = false
                            currentRoute = "SOS"
                        }
                    )
                }

                // Step 1 of 2: Deliberate Acknowledge & Local Minimize Confirmation
                if (showAckStep1Dialog) {
                    AlertDialog(
                        onDismissRequest = { showAckStep1Dialog = false },
                        title = { Text("Step 1 of 2: Acknowledge & Minimize", fontWeight = FontWeight.Black) },
                        text = {
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text("LOCAL DEVICE ONLY: This minimizes the emergency overlay only on THIS unlocked device. It does NOT cancel or affect any other citizen's alert or agency broadcast.", fontWeight = FontWeight.SemiBold)
                                Text("A compact persistent Status Chip will remain in the header & Alerts tab until the issuing agency broadcasts a signed All-Clear or the alert window expires.")
                                Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                                    Checkbox(checked = ackStep1Checked, onCheckedChange = { ackStep1Checked = it })
                                    Text("I acknowledge this Tier ${notice?.tier ?: 3} emergency notice for ${notice?.region ?: "my area"}.", fontWeight = FontWeight.Bold, fontSize = 13.sp)
                                }
                            }
                        },
                        confirmButton = {
                            Button(
                                enabled = ackStep1Checked,
                                onClick = { proceedAckMinimizeStep2() },
                                colors = ButtonDefaults.buttonColors(containerColor = InclusaveTokens.AlertRed)
                            ) { Text("Continue to Primary-User Check") }
                        },
                        dismissButton = { TextButton(onClick = { showAckStep1Dialog = false }) { Text("Cancel") } }
                    )
                }

                // Step 2 Fallback when device has no PIN/Pattern/Biometric screen lock enrolled
                if (showAckStep2FallbackDialog) {
                    AlertDialog(
                        onDismissRequest = { showAckStep2FallbackDialog = false },
                        title = { Text("Step 2 of 2: Primary User Confirmation", fontWeight = FontWeight.Black) },
                        text = {
                            Text("No OS PIN/biometric screen lock is configured on this test device. Confirm intentionally that the primary user on this unlocked session is authorizing local banner minimization.")
                        },
                        confirmButton = {
                            Button(
                                onClick = {
                                    showAckStep2FallbackDialog = false
                                    locallyMinimizedAlertId = notice?.id
                                    alertDrawerExpanded = false
                                    previewActionId = null
                                    bottomNavRevealed = false
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = InclusaveTokens.AlertRed)
                            ) { Text("Confirm Local Minimize Only") }
                        },
                        dismissButton = { TextButton(onClick = { showAckStep2FallbackDialog = false }) { Text("Cancel") } }
                    )
                }
            }
            }
        }
    }
}
