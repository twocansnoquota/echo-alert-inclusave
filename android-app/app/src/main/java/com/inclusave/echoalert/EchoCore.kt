package com.inclusave.echoalert

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.media.AudioAttributes
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.os.Build
import android.os.VibrationAttributes
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.provider.Settings
import java.util.UUID
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat

/**
 * Echo Alert core services: saved preferences, plain-language wording, real vibration patterns,
 * emergency notifications and live connectivity. Everything here is defensive: a failure in any of
 * these helpers must never crash the app or block an alert from being shown on screen.
 */

/** Preferences that survive an app restart. */
class EchoPrefs private constructor(context: Context) {
    private val sp = context.applicationContext.getSharedPreferences("echo_alert_prefs", Context.MODE_PRIVATE)

    var signCode: String
        get() = sp.getString("signCode", "TTSL") ?: "TTSL"
        set(value) { sp.edit().putString("signCode", value).apply() }

    var captionsEnabled: Boolean
        get() = sp.getBoolean("captionsEnabled", true)
        set(value) { sp.edit().putBoolean("captionsEnabled", value).apply() }

    var hapticsEnabled: Boolean
        get() = sp.getBoolean("hapticsEnabled", true)
        set(value) { sp.edit().putBoolean("hapticsEnabled", value).apply() }

    var autoplay: Boolean
        get() = sp.getBoolean("autoplay", true)
        set(value) { sp.edit().putBoolean("autoplay", value).apply() }

    var fullLandscapeNav: Boolean
        get() = sp.getBoolean("fullLandscapeNav", true)
        set(value) { sp.edit().putBoolean("fullLandscapeNav", value).apply() }

    /** Names under the bottom navigation icons. Hidden by default, shown by user choice. */
    var navLabels: Boolean
        get() = sp.getBoolean("navLabels", false)
        set(value) { sp.edit().putBoolean("navLabels", value).apply() }

    var navScheme: String
        get() {
            val saved = sp.getString("navScheme", "midnight") ?: "midnight"
            return if (saved == "chrome") "midnight" else saved
        }
        set(value) { sp.edit().putString("navScheme", value).apply() }

    var liveScheme: String
        get() = sp.getString("liveScheme", "green") ?: "green"
        set(value) { sp.edit().putString("liveScheme", value).apply() }

    var navIconSet: String
        get() = sp.getString("navIconSet", "classic") ?: "classic"
        set(value) { sp.edit().putString("navIconSet", value).apply() }

    var navIconSize: String
        get() = sp.getString("navIconSize", "m") ?: "m"
        set(value) { sp.edit().putString("navIconSize", value).apply() }

    var navIconColor: String
        get() = sp.getString("navIconColor", "auto") ?: "auto"
        set(value) { sp.edit().putString("navIconColor", value).apply() }

    var onboarded: Boolean
        get() = sp.getBoolean("onboarded", false)
        set(value) { sp.edit().putBoolean("onboarded", value).apply() }

    var signZoomMode: Int
        get() = sp.getInt("signZoomMode", 0)
        set(value) { sp.edit().putInt("signZoomMode", value).apply() }

    var textScale: Float
        get() = sp.getFloat("textScale", 1f)
        set(value) { sp.edit().putFloat("textScale", value).apply() }

    var pipInlayMode: String
        get() = sp.getString("pipInlayMode", "off") ?: "off"
        set(value) { sp.edit().putString("pipInlayMode", value).apply() }

    var signerCaptionMode: String
        get() = sp.getString("signerCaptionMode", "dual_gloss") ?: "dual_gloss"
        set(value) { sp.edit().putString("signerCaptionMode", value).apply() }

    var serverUrl: String
        get() {
            val raw = sp.getString("serverUrl", DEFAULT_SERVER) ?: DEFAULT_SERVER
            return raw.trim().ifBlank { DEFAULT_SERVER }
        }
        set(value) { sp.edit().putString("serverUrl", value.trim()).apply() }

    /** Optional static HTTPS JSON beacon URL (e.g. Cloudflare Pages / GitHub Raw) for automatic failover if serverUrl is unreachable. */
    var bootstrapBeaconUrl: String
        get() = (sp.getString("bootstrapBeaconUrl", DEFAULT_BOOTSTRAP_BEACON) ?: DEFAULT_BOOTSTRAP_BEACON).trim()
        set(value) { sp.edit().putString("bootstrapBeaconUrl", value.trim()).apply() }

    /** Persisted remote_config stream_base_url override pushed by Central Command. */
    var streamBaseUrlOverride: String
        get() = (sp.getString("streamBaseUrlOverride", "") ?: "").trim()
        set(value) { sp.edit().putString("streamBaseUrlOverride", value.trim()).apply() }

    var enableYamNet: Boolean
        get() = sp.getBoolean("enableYamNet", false)
        set(value) { sp.edit().putBoolean("enableYamNet", value).apply() }

    var enablePanns: Boolean
        get() = sp.getBoolean("enablePanns", false)
        set(value) { sp.edit().putBoolean("enablePanns", value).apply() }

    var enableWhisperVad: Boolean
        get() = sp.getBoolean("enableWhisperVad", false)
        set(value) { sp.edit().putBoolean("enableWhisperVad", value).apply() }

    /** Stable anonymous device UUID for secure remote CMS registration & push sync. */
    var deviceId: String
        get() {
            val existing = sp.getString("deviceId", null)
            if (!existing.isNullOrBlank()) return existing
            val created = "and-" + UUID.randomUUID().toString().take(12)
            sp.edit().putString("deviceId", created).apply()
            return created
        }
        set(value) { sp.edit().putString("deviceId", value).apply() }

    /** Signed per-device Bearer token issued by CMS /v1/devices/register. */
    var deviceToken: String
        get() = sp.getString("deviceToken", "") ?: ""
        set(value) { sp.edit().putString("deviceToken", value).apply() }

    var savedStoryIds: Set<String>
        get() = sp.getStringSet("savedStoryIds", emptySet())?.toSet() ?: emptySet()
        set(value) { sp.edit().putStringSet("savedStoryIds", value.toSet()).apply() }

    var savedLearningKeys: Set<String>
        get() = sp.getStringSet("savedLearningKeys", emptySet())?.toSet() ?: emptySet()
        set(value) { sp.edit().putStringSet("savedLearningKeys", value.toSet()).apply() }

    var cachedHomeJson: String?
        get() = sp.getString("cachedHomeJson", null)
        set(value) {
            if (value == null) sp.edit().remove("cachedHomeJson").apply()
            else sp.edit().putString("cachedHomeJson", value).apply()
        }

    var torchPulseEnabled: Boolean
        get() = sp.getBoolean("torchPulseEnabled", false)
        set(value) { sp.edit().putBoolean("torchPulseEnabled", value).apply() }

    var wideVideoControls: Boolean
        get() = sp.getBoolean("wideVideoControls", false)
        set(value) { sp.edit().putBoolean("wideVideoControls", value).apply() }

    /** An SOS that could not be sent. It is kept on the phone and retried automatically. */
    var pendingSos: String?
        get() = sp.getString("pendingSos", null)
        set(value) {
            if (value == null) sp.edit().remove("pendingSos").apply()
            else sp.edit().putString("pendingSos", value).apply()
        }

    companion object {
        val DEFAULT_SERVER: String = BuildConfig.API_BASE_URL
        const val DEFAULT_BOOTSTRAP_BEACON = ""

        @Volatile
        private var instance: EchoPrefs? = null

        fun get(context: Context): EchoPrefs {
            return instance ?: synchronized(this) {
                instance ?: EchoPrefs(context).also { instance = it }
            }
        }
    }
}

/** Plain-language wording helpers. Internal codes never reach the screen. */
object EchoCopy {
    fun severity(tier: Int): String = when {
        tier >= 4 -> "Extreme"
        tier == 3 -> "Severe"
        tier == 2 -> "Moderate"
        else -> "Minor"
    }

    fun hapticKey(tier: Int): String = severity(tier).lowercase()

    fun cleanTitle(raw: String): String =
        raw.replace(Regex("\\s*[-\u2013\u2014]\\s*T[1-4]\\b"), "").trim()

    fun cleanIssuer(raw: String): String =
        raw.replace("Simulated PoC", "Test").replace("(Simulated)", "(Test)")

    fun cleanLabel(raw: String): String =
        raw.replace("Two-Way SOS (Screen B)", "Ask for help (SOS)").replace(" (Screen B)", "")

    fun isNotSent(text: String?): Boolean = text != null && text.startsWith("Not sent yet")
}

/** Distinct, learnable vibration patterns. Timings are milliseconds: pause, buzz, pause, buzz... */
object EchoHaptics {
    private val base: Map<String, LongArray> = mapOf(
        "severe" to longArrayOf(0, 500, 250, 500),
        "moderate" to longArrayOf(0, 200, 150, 200, 150, 200),
        "minor" to longArrayOf(0, 150),
        "confirm" to longArrayOf(0, 80, 80, 160),
        "reply" to longArrayOf(0, 120, 100, 120, 100, 400),
        "error" to longArrayOf(0, 60, 60, 60, 60, 60)
    )

    /** Extreme: three long buzzes, repeated every 20 seconds for up to 5 minutes, until cancelled. */
    private fun extremePattern(): LongArray {
        val out = ArrayList<Long>()
        out.add(0L)
        for (i in 0 until 15) {
            out.add(800L); out.add(200L); out.add(800L); out.add(200L); out.add(800L)
            if (i < 14) out.add(17200L)
        }
        return out.toLongArray()
    }

    private fun patternFor(key: String): LongArray? = if (key == "extreme") extremePattern() else base[key]

    @Suppress("DEPRECATION")
    private fun vibrator(context: Context): Vibrator? {
        return try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                (context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager)?.defaultVibrator
            } else {
                context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
            }
        } catch (_: Exception) {
            null
        }
    }

    fun hasVibrator(context: Context): Boolean = try { vibrator(context)?.hasVibrator() == true } catch (_: Exception) { false }

    @Suppress("DEPRECATION")
    private fun fireWaveform(v: Vibrator, p: LongArray, urgent: Boolean) {
        val effect = VibrationEffect.createWaveform(p, -1)
        if (urgent && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val attrs = VibrationAttributes.Builder()
                .setUsage(VibrationAttributes.USAGE_ALARM)
                .build()
            v.vibrate(effect, attrs)
        } else if (urgent && Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val attrs = AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_ALARM)
                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                .build()
            v.vibrate(effect, attrs)
        } else {
            v.vibrate(effect)
        }
    }

    fun play(context: Context, key: String) {
        val v = vibrator(context) ?: return
        val p = patternFor(key) ?: return
        try {
            v.cancel()
            fireWaveform(v, p, urgent = (key == "extreme" || key == "severe"))
        } catch (_: Exception) {
        }
    }

    fun vibrateCustom(context: Context, pattern: LongArray, urgent: Boolean = false) {
        val v = vibrator(context) ?: return
        try {
            v.cancel()
            fireWaveform(v, pattern, urgent = urgent)
        } catch (_: Exception) {
        }
    }

    /** One cycle only, for the "feel it" buttons in Settings. */
    fun preview(context: Context, key: String) {
        val v = vibrator(context) ?: return
        val p = if (key == "extreme") longArrayOf(0, 800, 200, 800, 200, 800) else (base[key] ?: return)
        try {
            v.cancel()
            fireWaveform(v, p, urgent = false)
        } catch (_: Exception) {
        }
    }

    fun cancel(context: Context) {
        try { vibrator(context)?.cancel() } catch (_: Exception) { }
    }
}

/** Photosensitivity-safe slow visual torch cue for DHH users who opt in (never rapid strobe). */
object EchoVisualAlert {
    fun pulseTorchSafe(context: Context, pulses: Int = 2) {
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val cm = context.getSystemService(Context.CAMERA_SERVICE) as? CameraManager ?: return@launch
                val camId = cm.cameraIdList.firstOrNull { id ->
                    cm.getCameraCharacteristics(id).get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true
                } ?: return@launch
                repeat(pulses.coerceIn(1, 3)) {
                    cm.setTorchMode(camId, true)
                    delay(650L)
                    cm.setTorchMode(camId, false)
                    delay(550L)
                }
            } catch (_: Exception) {
            }
        }
    }
}

/** Multi-channel DHH notification helper: Emergency, Weather/Traffic/Utilities, Community, and Ambient Sound. */
object EchoNotify {
    const val CHANNEL_EMERGENCY = "echo_emergency"
    const val CHANNEL_WEATHER_TRAFFIC = "echo_weather_traffic"
    const val CHANNEL_COMMUNITY = "echo_community_news"
    const val CHANNEL_AMBIENT = "echo_ambient_listener"
    private const val NOTICE_ID = 4001
    private const val CONDITION_ID = 4002
    private const val COMMUNITY_ID = 4003
    private const val AMBIENT_ID = 4004

    fun ensureChannels(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        try {
            val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            val chEmergency = NotificationChannel(CHANNEL_EMERGENCY, "Emergency alerts", NotificationManager.IMPORTANCE_HIGH).apply {
                description = "Verified emergency alerts. Strong repeating vibration and lock-screen display."
                enableVibration(true)
                vibrationPattern = longArrayOf(0, 800, 200, 800, 200, 800)
                lockscreenVisibility = Notification.VISIBILITY_PUBLIC
                setShowBadge(true)
                setBypassDnd(true)
            }
            val chWeatherTraffic = NotificationChannel(CHANNEL_WEATHER_TRAFFIC, "Weather, Traffic & Utilities", NotificationManager.IMPORTANCE_DEFAULT).apply {
                description = "Advisories for weather, road closures, water, electricity and telecoms."
                enableVibration(true)
                vibrationPattern = longArrayOf(0, 220, 140, 220)
                lockscreenVisibility = Notification.VISIBILITY_PUBLIC
                setShowBadge(true)
            }
            val chCommunity = NotificationChannel(CHANNEL_COMMUNITY, "Community & Signed News", NotificationManager.IMPORTANCE_DEFAULT).apply {
                description = "Verified community updates and new TTSL signed news bulletins."
                enableVibration(true)
                vibrationPattern = longArrayOf(0, 150)
                lockscreenVisibility = Notification.VISIBILITY_PUBLIC
            }
            val chAmbient = NotificationChannel(CHANNEL_AMBIENT, "Ambient Sound Listener Alerts", NotificationManager.IMPORTANCE_HIGH).apply {
                description = "Environmental sounds detected by your device microphone (alarms, sirens, doorbells)."
                enableVibration(true)
                vibrationPattern = longArrayOf(0, 400, 150, 400, 150, 400)
                lockscreenVisibility = Notification.VISIBILITY_PUBLIC
                setShowBadge(true)
                setBypassDnd(true)
            }
            nm.createNotificationChannel(chEmergency)
            nm.createNotificationChannel(chWeatherTraffic)
            nm.createNotificationChannel(chCommunity)
            nm.createNotificationChannel(chAmbient)
        } catch (_: Exception) {
        }
    }

    fun canUseFullScreenIntent(context: Context): Boolean {
        return try {
            if (Build.VERSION.SDK_INT >= 34) {
                val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
                nm.canUseFullScreenIntent()
            } else {
                true
            }
        } catch (_: Exception) {
            true
        }
    }

    fun openFullScreenIntentSettings(context: Context) {
        try {
            if (Build.VERSION.SDK_INT >= 34) {
                val i = Intent(Settings.ACTION_MANAGE_APP_USE_FULL_SCREEN_INTENT)
                    .setData(android.net.Uri.parse("package:${context.packageName}"))
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                context.startActivity(i)
            } else {
                openSystemSettings(context)
            }
        } catch (_: Exception) {
            openSystemSettings(context)
        }
    }

    fun canPost(context: Context): Boolean {
        return try {
            if (Build.VERSION.SDK_INT >= 33 &&
                ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
            ) {
                false
            } else {
                NotificationManagerCompat.from(context).areNotificationsEnabled()
            }
        } catch (_: Exception) {
            false
        }
    }

    fun postAlert(context: Context, notice: EmergencyNotice) {
        if (!canPost(context)) return
        ensureChannels(context)
        try {
            val intent = Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
            }
            val pi = PendingIntent.getActivity(
                context, 0, intent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            val title = EchoCopy.severity(notice.tier) + ": " + notice.title
            val n = NotificationCompat.Builder(context, CHANNEL_EMERGENCY)
                .setSmallIcon(R.drawable.ic_launcher)
                .setContentTitle(title)
                .setContentText(notice.actionText)
                .setStyle(NotificationCompat.BigTextStyle().bigText(notice.actionText + "\n" + notice.region))
                .setPriority(NotificationCompat.PRIORITY_MAX)
                .setCategory(NotificationCompat.CATEGORY_ALARM)
                .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
                .setContentIntent(pi)
                .setFullScreenIntent(pi, true)
                .setVibrate(longArrayOf(0, 800, 200, 800, 200, 800))
                .setOngoing(notice.tier >= 4)
                .setAutoCancel(notice.tier < 4)
                .build()
            NotificationManagerCompat.from(context).notify(NOTICE_ID, n)
        } catch (_: SecurityException) {
        } catch (_: Exception) {
        }
    }

    fun postConditionAlert(context: Context, condition: ConditionAlert) {
        if (!canPost(context)) return
        ensureChannels(context)
        try {
            val intent = Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
            }
            val pi = PendingIntent.getActivity(
                context, 1, intent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            val n = NotificationCompat.Builder(context, CHANNEL_WEATHER_TRAFFIC)
                .setSmallIcon(R.drawable.ic_launcher)
                .setContentTitle("Advisory: ${condition.label}")
                .setContentText(condition.detail.ifBlank { "Tap to view details and TTSL guidance." })
                .setPriority(NotificationCompat.PRIORITY_DEFAULT)
                .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
                .setContentIntent(pi)
                .setAutoCancel(true)
                .build()
            NotificationManagerCompat.from(context).notify(CONDITION_ID, n)
        } catch (_: Exception) {
        }
    }

    fun postCommunityAlert(context: Context, title: String, summary: String) {
        if (!canPost(context)) return
        ensureChannels(context)
        try {
            val intent = Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
            }
            val pi = PendingIntent.getActivity(
                context, 2, intent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            val n = NotificationCompat.Builder(context, CHANNEL_COMMUNITY)
                .setSmallIcon(R.drawable.ic_launcher)
                .setContentTitle(title)
                .setContentText(summary)
                .setPriority(NotificationCompat.PRIORITY_DEFAULT)
                .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
                .setContentIntent(pi)
                .setAutoCancel(true)
                .build()
            NotificationManagerCompat.from(context).notify(COMMUNITY_ID, n)
        } catch (_: Exception) {
        }
    }

    fun postAmbientAlert(context: Context, ev: AmbientSoundEvent) {
        if (!canPost(context)) return
        ensureChannels(context)
        try {
            val intent = Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
            }
            val pi = PendingIntent.getActivity(
                context, 3, intent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            val n = NotificationCompat.Builder(context, CHANNEL_AMBIENT)
                .setSmallIcon(R.drawable.ic_launcher)
                .setContentTitle("Sound Detected: ${ev.type.label} (${ev.peakDb} dB)")
                .setContentText(ev.type.guidance)
                .setStyle(NotificationCompat.BigTextStyle().bigText("${ev.type.guidance}\nPeak: ${ev.peakDb} dB @ ${ev.dominantHz} Hz"))
                .setPriority(if (ev.type.isUrgent) NotificationCompat.PRIORITY_MAX else NotificationCompat.PRIORITY_HIGH)
                .setCategory(if (ev.type.isUrgent) NotificationCompat.CATEGORY_ALARM else NotificationCompat.CATEGORY_EVENT)
                .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
                .setContentIntent(pi)
                .setVibrate(ev.type.vibrationPattern)
                .setAutoCancel(true)
                .build()
            NotificationManagerCompat.from(context).notify(AMBIENT_ID, n)
        } catch (_: Exception) {
        }
    }

    fun clear(context: Context) {
        try { NotificationManagerCompat.from(context).cancel(NOTICE_ID) } catch (_: Exception) { }
    }

    fun openSystemSettings(context: Context) {
        try {
            val i = Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                .putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(i)
        } catch (_: Exception) {
        }
    }
}

/** What happens when a new alert arrives or an alert ends. */
object EchoAlertFx {
    @Volatile
    var foreground: Boolean = false

    fun onNewAlert(context: Context, notice: EmergencyNotice, hapticsOn: Boolean) {
        // Severe and Extreme alerts always vibrate: the toggle only controls lighter feedback.
        if (hapticsOn || notice.tier >= 3) EchoHaptics.play(context, EchoCopy.hapticKey(notice.tier))
        if (!foreground) EchoNotify.postAlert(context, notice)
    }

    fun onAlertCleared(context: Context) {
        EchoNotify.clear(context)
        EchoHaptics.cancel(context)
    }
}

/** Live connectivity, so offline states are real and not only a demo switch. */
object EchoNet {
    fun isOnlineNow(context: Context): Boolean {
        return try {
            val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
            val caps = cm.getNetworkCapabilities(cm.activeNetwork)
            caps != null && caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
        } catch (_: Exception) {
            true
        }
    }
}

@Composable
fun rememberNetworkOnline(): Boolean {
    val context = LocalContext.current
    var online by remember { mutableStateOf(EchoNet.isOnlineNow(context)) }
    DisposableEffect(context) {
        val cm = try { context.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager } catch (_: Exception) { null }
        val callback = object : ConnectivityManager.NetworkCallback() {
            override fun onAvailable(network: Network) { online = true }
            override fun onLost(network: Network) { online = EchoNet.isOnlineNow(context) }
            override fun onCapabilitiesChanged(network: Network, networkCapabilities: NetworkCapabilities) {
                online = networkCapabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
            }
        }
        try { cm?.registerDefaultNetworkCallback(callback) } catch (_: Exception) { }
        onDispose {
            try { cm?.unregisterNetworkCallback(callback) } catch (_: Exception) { }
        }
    }
    return online
}
