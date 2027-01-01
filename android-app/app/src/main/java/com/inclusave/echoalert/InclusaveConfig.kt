package com.inclusave.echoalert

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import org.json.JSONObject
import java.io.BufferedReader
import java.io.InputStreamReader
import java.net.HttpURLConnection
import java.net.URL

/**
 * Centralized Runtime Feature Flags & Server-Driven Configuration.
 *
 * Keeps Learn & Campaign modules preserved in the codebase while allowing
 * clean, non-destructive activation/deactivation from server config (/api/config)
 * or build-time defaults without erasing source code.
 */
object InclusaveConfig {
    private const val PREF_NAME = "inclusave_runtime_config_v1"

    // Current release defaults: Learn tab & Campaign material deactivated (preserved in codebase)
    var learnEnabled by mutableStateOf(false)
        private set
    var campaignsEnabled by mutableStateOf(false)
        private set
    var ambientCloudClassifyEnabled by mutableStateOf(true)
        private set
    var ambientZeroRetentionPolicy by mutableStateOf("spectral_first_zero_retention")
        private set
    var configVersion by mutableStateOf("local-default")
        private set
    // Mission-Control-managed External Media CDN (Cloudflare R2 / custom domain — zero egress)
    var mediaCdnBaseUrl by mutableStateOf("")
        private set
    var cdnProvider by mutableStateOf("cloudflare_r2")
        private set
    // Reversible HD Video Aspect-Lock setting (prevents stretching during split-slider resize & screen rotation)
    var lockVideoAspectRatio by mutableStateOf(true)
        private set

    fun setLockVideoAspectRatio(context: Context, enabled: Boolean) {
        lockVideoAspectRatio = enabled
        context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
            .edit().putBoolean("lock_video_aspect_ratio", enabled).apply()
    }

    fun hydrateFromLocal(context: Context) {
        val sp = context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
        // Respect explicit deactivation defaults unless server activates them
        learnEnabled = sp.getBoolean("learn_enabled", false)
        campaignsEnabled = sp.getBoolean("campaigns_enabled", false)
        ambientCloudClassifyEnabled = sp.getBoolean("ambient_cloud_classify_enabled", true)
        ambientZeroRetentionPolicy = sp.getString("ambient_retention_policy", "spectral_first_zero_retention")
            ?: "spectral_first_zero_retention"
        configVersion = sp.getString("config_version", "local-default") ?: "local-default"
        mediaCdnBaseUrl = sp.getString("media_cdn_base_url", "") ?: ""
        cdnProvider = sp.getString("cdn_provider", "cloudflare_r2") ?: "cloudflare_r2"
        lockVideoAspectRatio = sp.getBoolean("lock_video_aspect_ratio", true)
    }

    /**
     * Fetches server-driven runtime flags from GET /api/config without blocking UI.
     * Falls back safely to local defaults when offline.
     */
    fun refreshFromServer(context: Context, serverUrl: String): Boolean {
        return try {
            val base = serverUrl.trimEnd('/')
            if (!base.startsWith("http://") && !base.startsWith("https://")) return false
            val conn = (URL("$base/api/config").openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 3500
                readTimeout = 3500
                setRequestProperty("Accept", "application/json")
            }
            val code = conn.responseCode
            if (code !in 200..299) {
                conn.disconnect()
                return false
            }
            val body = BufferedReader(InputStreamReader(conn.inputStream)).use { it.readText() }
            conn.disconnect()
            val root = JSONObject(body)
            val flags = root.optJSONObject("feature_flags") ?: root
            val newLearn = flags.optBoolean("learn_enabled", false)
            val newCampaigns = flags.optBoolean("campaigns_enabled", false)
            val newAmbCloud = flags.optBoolean("ambient_cloud_classify_enabled", true)
            val newPolicy = root.optJSONObject("ambient_privacy")
                ?.optString("retention_policy", "spectral_first_zero_retention")
                ?: "spectral_first_zero_retention"
            val ver = root.optString("config_version", "server-live")
            val cdnObj = root.optJSONObject("media_cdn")
            val newCdnUrl = cdnObj?.optString("base_url", "")?.trim()?.trimEnd('/') ?: ""
            val newCdnProv = cdnObj?.optString("provider", "cloudflare_r2")?.trim().orEmpty().ifBlank { "cloudflare_r2" }

            learnEnabled = newLearn
            campaignsEnabled = newCampaigns
            ambientCloudClassifyEnabled = newAmbCloud
            ambientZeroRetentionPolicy = newPolicy
            configVersion = ver
            mediaCdnBaseUrl = newCdnUrl
            cdnProvider = newCdnProv

            context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE).edit()
                .putBoolean("learn_enabled", newLearn)
                .putBoolean("campaigns_enabled", newCampaigns)
                .putBoolean("ambient_cloud_classify_enabled", newAmbCloud)
                .putString("ambient_retention_policy", newPolicy)
                .putString("config_version", ver)
                .putString("media_cdn_base_url", newCdnUrl)
                .putString("cdn_provider", newCdnProv)
                .apply()
            true
        } catch (_: Exception) {
            false
        }
    }

    /**
     * Strict anti-spoofing host allowlist for public-facing Mission Control alert nodes:
     * Only accepts HTTPS `<node>.missioncontrol.inclusave.org` (or `missioncontrol.inclusave.org`).
     */
    private val TRUSTED_MC_NODE_REGEX = Regex("^https://([a-z0-9-]+\\.)?missioncontrol\\.inclusave\\.org(/.*)?$")

    fun isTrustedMissionControlNodeUrl(url: String): Boolean {
        val clean = url.trim().lowercase()
        return TRUSTED_MC_NODE_REGEX.matches(clean)
    }

    /**
     * Programmatically formats elapsed seconds as MM:SS (replaces hard-coded timer literals).
     */
    fun formatElapsedMmSs(elapsedSec: Int): String {
        val safe = elapsedSec.coerceAtLeast(0)
        val m = safe / 60
        val s = safe % 60
        return "%02d:%02d".format(m, s)
    }
}
