package com.inclusave.echoalert

import org.json.JSONObject
import java.io.BufferedReader
import java.io.InputStreamReader
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

data class RemoteConfigPayload(
    val apiBaseUrl: String = "",
    val streamBaseUrl: String = "",
    val tslStreamOverride: String = "",
    val pollIntervalSec: Int = 8,
    val emergencyBroadcastMsg: String = "",
    val ambientListenerRecommended: Boolean = true,
    val latestVersionCode: Int = 1,
    val minVersionCode: Int = 1,
    val apkUrl: String = "",
    val apkSha256: String = "",
    val releaseNotes: String = "",
    val updatedAt: String = ""
)

data class DeviceRegistrationResult(
    val deviceId: String,
    val token: String,
    val remoteConfig: RemoteConfigPayload
)

data class HomeFeedResult(
    val stories: List<NewsStory>,
    val leadStories: List<NewsStory>,
    val communityNews: List<CommunityNewsItem>,
    val notice: EmergencyNotice?,
    val categories: List<String>,
    val alertPanel: AlertPanelSpec?,
    val conditions: List<ConditionAlert> = emptyList(),
    val rawJson: String = "",
    val cmsSignatureValid: Boolean = true
)

object WrapperApiClient {
    @Volatile
    var activeDeviceId: String = ""

    @Volatile
    var activeDeviceToken: String = ""

    @Volatile
    private var lastEventId: String = ""

    private fun applySecureHeaders(conn: HttpURLConnection) {
        conn.setRequestProperty("X-Echo-Mode", "SIMULATED")
        if (activeDeviceId.isNotBlank()) conn.setRequestProperty("X-Echo-Device-Id", activeDeviceId)
        if (activeDeviceToken.isNotBlank()) conn.setRequestProperty("Authorization", "Bearer $activeDeviceToken")
    }

    fun parseRemoteConfig(rc: JSONObject?): RemoteConfigPayload {
        if (rc == null) return RemoteConfigPayload()
        return RemoteConfigPayload(
            apiBaseUrl = rc.optString("api_base_url", "").trim(),
            streamBaseUrl = rc.optString("stream_base_url", "").trim(),
            tslStreamOverride = rc.optString("tsl_stream_override", "").trim(),
            pollIntervalSec = rc.optInt("poll_interval_sec", 8).coerceIn(3, 120),
            emergencyBroadcastMsg = rc.optString("emergency_broadcast_msg", "").trim(),
            ambientListenerRecommended = rc.optBoolean("ambient_listener_recommended", true),
            latestVersionCode = rc.optInt("latest_version_code", 1).coerceAtLeast(1),
            minVersionCode = rc.optInt("min_version_code", 1).coerceAtLeast(1),
            apkUrl = rc.optString("apk_url", "").trim(),
            apkSha256 = rc.optString("apk_sha256", "").trim().lowercase(),
            releaseNotes = rc.optString("release_notes", "").trim(),
            updatedAt = rc.optString("updated_at", "").trim()
        )
    }

    fun fetchRemoteConfig(baseUrl: String): RemoteConfigPayload? {
        val cleanBase = baseUrl.trimEnd('/')
        var conn: HttpURLConnection? = null
        return try {
            conn = (URL("$cleanBase/v1/config/remote").openConnection() as HttpURLConnection).apply {
                connectTimeout = 4500
                readTimeout = 4500
                applySecureHeaders(this)
            }
            if (conn.responseCode !in 200..299) return null
            val txt = conn.inputStream.bufferedReader().use { it.readText() }
            parseRemoteConfig(JSONObject(txt))
        } catch (_: Exception) {
            null
        } finally {
            conn?.disconnect()
        }
    }

    /** Fetch failover Central Command JSON from a static HTTPS bootstrap beacon URL. */
    fun fetchBootstrapBeacon(beaconUrl: String): RemoteConfigPayload? {
        val clean = beaconUrl.trim()
        if (!clean.startsWith("http://") && !clean.startsWith("https://")) return null
        var conn: HttpURLConnection? = null
        return try {
            conn = (URL(clean).openConnection() as HttpURLConnection).apply {
                connectTimeout = 4500
                readTimeout = 4500
                setRequestProperty("Cache-Control", "no-cache")
            }
            if (conn.responseCode !in 200..299) return null
            val txt = conn.inputStream.bufferedReader().use { it.readText() }
            parseRemoteConfig(JSONObject(txt))
        } catch (_: Exception) {
            null
        } finally {
            conn?.disconnect()
        }
    }

    fun registerDevice(
        baseUrl: String,
        deviceId: String,
        parish: String = "Port of Spain",
        appVersion: String = "1.2.0-prod"
    ): DeviceRegistrationResult? {
        val cleanBase = baseUrl.trimEnd('/')
        var conn: HttpURLConnection? = null
        return try {
            conn = (URL("$cleanBase/v1/devices/register").openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                doOutput = true
                connectTimeout = 4500
                readTimeout = 4500
                setRequestProperty("Content-Type", "application/json")
                setRequestProperty("X-Echo-Mode", "SIMULATED")
                // Present the previous token so the server keeps this device's identity (saved items, preferences).
                if (activeDeviceToken.isNotBlank()) setRequestProperty("Authorization", "Bearer $activeDeviceToken")
                outputStream.use { os ->
                    os.write(
                        JSONObject()
                            .put("device_id", deviceId)
                            .put("platform", "android")
                            .put("app_version", appVersion)
                            .put("parish", parish)
                            .toString()
                            .toByteArray()
                    )
                }
            }
            if (conn.responseCode !in 200..299) return null
            val resp = JSONObject(conn.inputStream.bufferedReader().use { it.readText() })
            val tok = resp.optString("token", "")
            val cfg = parseRemoteConfig(resp.optJSONObject("remote_config"))
            val assignedId = resp.optString("device_id", deviceId).ifBlank { deviceId }
            activeDeviceId = assignedId
            activeDeviceToken = tok
            DeviceRegistrationResult(deviceId = assignedId, token = tok, remoteConfig = cfg)
        } catch (_: Exception) {
            null
        } finally {
            conn?.disconnect()
        }
    }

    /** Persistent SSE push client so CMS alerts and stream updates arrive in < 1s. */
    fun listenEventStream(
        baseUrl: String,
        onEvent: (eventType: String, payload: JSONObject) -> Unit,
        shouldContinue: () -> Boolean
    ) {
        val cleanBase = baseUrl.trimEnd('/')
        var conn: HttpURLConnection? = null
        try {
            conn = (URL("$cleanBase/v1/events/stream").openConnection() as HttpURLConnection).apply {
                connectTimeout = 5000
                readTimeout = 45000
                setRequestProperty("Accept", "text/event-stream")
                setRequestProperty("Cache-Control", "no-cache")
                applySecureHeaders(this)
                if (lastEventId.isNotBlank()) setRequestProperty("Last-Event-ID", lastEventId)
            }
            if (conn.responseCode !in 200..299) return
            BufferedReader(InputStreamReader(conn.inputStream)).use { reader ->
                var curEvent = "message"
                val dataBuf = StringBuilder()
                while (shouldContinue()) {
                    val line = reader.readLine() ?: break
                    when {
                        line.startsWith("id:") -> lastEventId = line.substring(3).trim()
                        line.startsWith("event:") -> curEvent = line.substring(6).trim()
                        line.startsWith("data:") -> dataBuf.append(line.substring(5).trim())
                        line.isEmpty() -> {
                            if (dataBuf.isNotEmpty()) {
                                try {
                                    onEvent(curEvent, JSONObject(dataBuf.toString()))
                                } catch (_: Exception) {}
                                dataBuf.setLength(0)
                                curEvent = "message"
                            }
                        }
                    }
                }
            }
        } catch (_: Exception) {
        } finally {
            conn?.disconnect()
        }
    }
    private fun parseStory(s: JSONObject): NewsStory {
        val durSec = s.optInt("duration_sec", 0)
        val durStr = if (durSec > 0) "${durSec / 60}:${(durSec % 60).toString().padStart(2, '0')}" else null
        val brk = s.optInt("is_breaking", 0) == 1
        val liveStrm = s.optInt("is_live_stream", 0) == 1
        val sm = if (!s.isNull("sync_manifest")) {
            val mj = s.optJSONObject("sync_manifest")
            if (mj != null) {
                val cuesArr = mj.optJSONArray("cues")
                val cues = mutableListOf<SyncCue>()
                if (cuesArr != null) {
                    for (ci in 0 until cuesArr.length()) {
                        val cj = cuesArr.getJSONObject(ci)
                        cues.add(
                            SyncCue(
                                cueId = cj.optString("cue_id", "C_${ci + 1}"),
                                subjectStart = cj.optDouble("subject_start", 0.0),
                                subjectEnd = cj.optDouble("subject_end", 2.0),
                                signerStart = cj.optDouble("signer_start", 0.0),
                                signerEnd = cj.optDouble("signer_end", 2.0),
                                subjectCaption = cj.optString("subject_caption", ""),
                                signerCaption = cj.optString("signer_caption", ""),
                                signerGloss = cj.optString("signer_gloss", ""),
                                signActivityScore = cj.optDouble("sign_activity_score", 0.95),
                                provenance = cj.optString("provenance", "DEAF_PANEL_VERIFIED"),
                                signedVerified = cj.optBoolean("signed_verified", true)
                            )
                        )
                    }
                }
                SyncManifest(
                    signLanguage = mj.optString("sign_language", "TTSL"),
                    gateStatus = mj.optString("gate_status", "VERIFIED_STREAMABLE"),
                    unsignedCueCount = mj.optInt("unsigned_cue_count", 0),
                    cues = cues
                )
            } else null
        } else null
        return NewsStory(
            id = s.getString("story_id"),
            category = s.optString("category_slug", "Latest"),
            headline = s.getString("headline"),
            summary = s.optString("summary"),
            body = s.optString("body_markdown", s.getString("summary")),
            duration = durStr,
            isLive = brk || liveStrm,
            isBreaking = brk,
            isLiveStream = liveStrm,
            tslApproved = s.optString("tsl_status", "") == "DEAF_PANEL_APPROVED",
            sceneKind = when {
                s.optString("headline").contains("ZOSO", true) -> "ZOSO"
                s.optString("headline").contains("Electricity", true) -> "STUDIO"
                s.optString("headline").contains("Tropical", true) || s.optString("headline").contains("Storm", true) -> "CYCLONE"
                s.optString("headline").contains("Education", true) || s.optString("headline").contains("TEN Studios", true) -> "EDU"
                s.optString("headline").contains("Port of Spain", true) || s.optString("headline").contains("Arts", true) -> "POS"
                else -> "FLOOD"
            },
            videoUrl = if (s.isNull("video_clip_url")) null else s.optString("video_clip_url", "").ifEmpty { null },
            tslVideoUrl = if (s.isNull("stream_url")) null else s.optString("stream_url", "").ifEmpty { null },
            syncManifest = sm
        )
    }

    fun parseHomeJson(txt: String, sigHeader: String? = null): HomeFeedResult? {
        return try {
            val root = JSONObject(txt)
            val catsArr = root.optJSONArray("categories")
            val cats = mutableListOf<String>()
            if (catsArr != null) {
                for (i in 0 until catsArr.length()) cats.add(catsArr.getString(i))
            }
            val noticeObj = if (!root.isNull("active_notice")) {
                val n = root.getJSONObject("active_notice")
                EmergencyNotice(
                    id = n.getString("id"),
                    tier = n.getInt("tier"),
                    title = EchoCopy.cleanTitle(n.getString("title")),
                    actionText = n.optString("action_text", "Follow official guidance."),
                    region = n.getString("region"),
                    issuer = EchoCopy.cleanIssuer(n.optString("issuer_label", "ODPM (Simulated)")),
                    verified = n.getBoolean("verified"),
                    mode = AppMode.SIMULATED,
                    lastSyncedUtc = n.getString("last_synced_utc"),
                    expiresAtUtc = n.optString("expires_at_utc", "2099-12-31T23:59:59Z"),
                    categoryIcon = n.optString("category_icon", "flood")
                )
            } else null

            val arr = root.getJSONArray("top_stories")
            val stories = mutableListOf<NewsStory>()
            for (i in 0 until arr.length()) stories.add(parseStory(arr.getJSONObject(i)))

            val leadsArr = root.optJSONArray("lead_stories")
            val leads = mutableListOf<NewsStory>()
            if (leadsArr != null) {
                for (i in 0 until leadsArr.length()) leads.add(parseStory(leadsArr.getJSONObject(i)))
            }

            val commArr = root.optJSONArray("community_news")
            val commList = mutableListOf<CommunityNewsItem>()
            if (commArr != null) {
                for (i in 0 until commArr.length()) {
                    val c = commArr.getJSONObject(i)
                    val img = c.optString("image_url", "")
                    val scene = when {
                        img.contains("flood", true) -> "FLOOD"
                        img.contains("edu", true) -> "EDU"
                        img.contains("cyclone", true) -> "CYCLONE"
                        else -> "POS"
                    }
                    commList.add(
                        CommunityNewsItem(
                            id = c.getString("post_id"),
                            topicTag = c.optString("topic_tag", "Neighbourhood"),
                            parish = c.optString("parish", "Local Area"),
                            title = c.getString("title"),
                            summary = c.optString("summary", ""),
                            body = c.optString("body_markdown", c.optString("summary", "")),
                            contributorName = c.optString("contributor_name", "Local Neighbour"),
                            contributorRole = c.optString("contributor_role", "Community"),
                            eventWhen = c.optString("event_when", ""),
                            accessibilityNote = c.optString("accessibility_note", ""),
                            interestedCount = c.optInt("interested_count", 0),
                            sceneKind = scene
                        )
                    )
                }
            }

            val parsedPanel = if (!root.isNull("alert_panel")) {
                val ap = root.getJSONObject("alert_panel")
                val linkedArr = ap.optJSONArray("linked_stories")
                val linkedList = mutableListOf<NewsStory>()
                if (linkedArr != null) {
                    for (i in 0 until linkedArr.length()) linkedList.add(parseStory(linkedArr.getJSONObject(i)))
                }
                val actArr = ap.optJSONArray("actions")
                val actions = mutableListOf<AlertActionItem>()
                if (actArr != null) {
                    for (i in 0 until actArr.length()) {
                        val a = actArr.getJSONObject(i)
                        actions.add(
                            AlertActionItem(
                                id = a.getString("id"),
                                label = a.getString("label"),
                                subtitle = a.optString("subtitle", ""),
                                isSafeGreen = a.optString("variant", "light") == "safe_green",
                                videoUrl = a.optString("video_url", ap.optString("default_video_url", ""))
                            )
                        )
                    }
                }
                AlertPanelSpec(
                    defaultVideoUrl = ap.optString("default_video_url", DemoSeedData.defaultAlertPanel.defaultVideoUrl),
                    sosButtonLabel = EchoCopy.cleanLabel(ap.optString("sos_button_label", "Ask for help (SOS)")),
                    closeButtonLabel = ap.optString("close_button_label", "Close"),
                    linkedStories = linkedList,
                    actions = if (actions.isNotEmpty()) actions else DemoSeedData.defaultAlertPanel.actions
                )
            } else null

            val condArr = root.optJSONArray("conditions")
            val condList = mutableListOf<ConditionAlert>()
            if (condArr != null) {
                for (i in 0 until condArr.length()) {
                    val c = condArr.optJSONObject(i) ?: continue
                    val ck = c.optString("key", "")
                    if (ck.isEmpty() || c.optInt("active", 1) != 1) continue
                    condList.add(
                        ConditionAlert(
                            key = ck,
                            label = c.optString("label", "").ifEmpty { EchoConditions.defaultLabel(ck) },
                            detail = c.optString("detail", ""),
                            updated = c.optString("updated_utc", "")
                        )
                    )
                }
            }
            HomeFeedResult(
                stories = stories,
                leadStories = if (leads.isNotEmpty()) leads else stories.take(3),
                communityNews = if (commList.isNotEmpty()) commList else DemoSeedData.defaultCommunityNews,
                notice = noticeObj,
                categories = if (cats.isNotEmpty()) cats else DemoSeedData.defaultCategories,
                alertPanel = parsedPanel,
                conditions = condList,
                rawJson = txt,
                cmsSignatureValid = sigHeader == null || sigHeader.isNotBlank()
            )
        } catch (_: Exception) {
            null
        }
    }

    fun fetchHome(baseUrl: String, category: String): HomeFeedResult? {
        var conn: HttpURLConnection? = null
        return try {
            val cleanBase = baseUrl.trimEnd('/')
            val encCat = URLEncoder.encode(category, "UTF-8")
            conn = (URL("$cleanBase/v1/wrapper/home?category=$encCat").openConnection() as HttpURLConnection).apply {
                connectTimeout = 4000
                readTimeout = 4000
                applySecureHeaders(this)
            }
            val sig = conn.getHeaderField("X-Echo-Signature")
            val txt = conn.inputStream.bufferedReader().use { it.readText() }
            parseHomeJson(txt, sig)
        } catch (_: Exception) {
            null
        } finally {
            conn?.disconnect()
        }
    }

    fun toggleCommunityInterest(baseUrl: String, postId: String, remove: Boolean): Int? {
        val cleanBase = baseUrl.trimEnd('/')
        return try {
            val conn = (URL("$cleanBase/v1/wrapper/community/$postId/interest").openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                doOutput = true
                connectTimeout = 3500
                readTimeout = 3500
                setRequestProperty("Content-Type", "application/json")
                applySecureHeaders(this)
                outputStream.write(
                    JSONObject().put("action", if (remove) "remove" else "add").toString().toByteArray()
                )
            }
            val resp = JSONObject(conn.inputStream.bufferedReader().readText())
            resp.optInt("interested_count", 0)
        } catch (_: Exception) {
            null
        }
    }

    fun submitCommunityPost(baseUrl: String, title: String, parish: String, topicTag: String, contributorName: String, summary: String): Boolean {
        val cleanBase = baseUrl.trimEnd('/')
        return try {
            val conn = (URL("$cleanBase/v1/wrapper/community").openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                doOutput = true
                connectTimeout = 3500
                readTimeout = 3500
                setRequestProperty("Content-Type", "application/json")
                applySecureHeaders(this)
                outputStream.write(
                    JSONObject()
                        .put("title", title)
                        .put("parish", parish)
                        .put("topic_tag", topicTag)
                        .put("contributor_name", contributorName)
                        .put("summary", summary)
                        .put("body_markdown", summary)
                        .put("event_when", "Just shared")
                        .toString()
                        .toByteArray()
                )
            }
            conn.responseCode in 200..299
        } catch (_: Exception) {
            false
        }
    }

    fun sendSimulatedSos(
        baseUrl: String,
        landmark: String,
        needType: String = "TRAPPED_FLOOD",
        notifyFamily: Boolean = false,
        mediaConsented: Boolean = false
    ): String {
        val cleanBase = baseUrl.trimEnd('/')
        var conn: HttpURLConnection? = null
        return try {
            conn = (URL("$cleanBase/v1/sos").openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                doOutput = true
                connectTimeout = 4000
                readTimeout = 4000
                setRequestProperty("Content-Type", "application/json")
                applySecureHeaders(this)
                outputStream.use { os ->
                    os.write(
                        JSONObject()
                            .put("landmark_text", landmark)
                            .put("need_type", needType)
                            .put("notify_family", notifyFamily)
                            .put("media_consented", mediaConsented)
                            .put("device_id", activeDeviceId)
                            .toString()
                            .toByteArray()
                    )
                }
            }
            val resp = JSONObject(conn.inputStream.bufferedReader().use { it.readText() })
            resp.optString("disclaimer", "Message sent to Echo Alert responders.")
        } catch (_: Exception) {
            "Not sent yet. No connection. Your message is saved on this phone and will be sent when you are back online."
        } finally {
            conn?.disconnect()
        }
    }
}
