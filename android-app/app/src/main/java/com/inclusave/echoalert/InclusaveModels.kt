package com.inclusave.echoalert

import androidx.compose.ui.graphics.Color

object InclusaveTokens {
    val BgNavy = InclusaveDesignTokens.BgCanvas
    val PanelNavy = InclusaveDesignTokens.SurfaceBase
    val TextWhite = InclusaveDesignTokens.TextPrimary
    val TextMuted = InclusaveDesignTokens.TextSecondary
    val AccentCyan = InclusaveDesignTokens.AccentCyan
    val SelectedFill = InclusaveDesignTokens.SurfaceElevated
    val AlertRed = InclusaveDesignTokens.AccentRed
    val WarnYellow = InclusaveDesignTokens.AccentAmber
    val StrokeLight = InclusaveDesignTokens.BorderSubtle
    val AmberBg = InclusaveDesignTokens.AccentAmberSurface
    val GreenOk = InclusaveDesignTokens.AccentTealSurface
}

enum class AppMode { SIMULATED, SANDBOX, LIVE_AUTHORIZED }

data class SyncCue(
    val cueId: String,
    val subjectStart: Double,
    val subjectEnd: Double,
    val signerStart: Double,
    val signerEnd: Double,
    val subjectCaption: String,
    val signerCaption: String = "",
    val signerGloss: String = "",
    val signActivityScore: Double = 0.95,
    val provenance: String = "DEAF_PANEL_VERIFIED",
    val signedVerified: Boolean = true
)

data class SyncManifest(
    val signLanguage: String = "TTSL",
    val gateStatus: String = "VERIFIED_STREAMABLE",
    val unsignedCueCount: Int = 0,
    val cues: List<SyncCue> = emptyList()
)

data class NewsStory(
    val id: String,
    val category: String,
    val headline: String,
    val summary: String,
    val body: String,
    val duration: String? = null,
    val isLive: Boolean = false,
    val isBreaking: Boolean = false,
    val isLiveStream: Boolean = false,
    val tslApproved: Boolean = true,
    val sceneKind: String = "FLOOD",
    val videoUrl: String? = null,
    val tslVideoUrl: String? = null,
    val syncManifest: SyncManifest? = null
) {
    // LIVE badge strictly permissible only on breaking news or real-time signed stream
    val showLiveBadge: Boolean get() = isBreaking || isLiveStream
}

data class EmergencyNotice(
    val id: String,
    val tier: Int,
    val title: String,
    val actionText: String,
    val region: String,
    val issuer: String,
    val verified: Boolean,
    val mode: AppMode,
    val lastSyncedUtc: String,
    val expiresAtUtc: String = "2099-12-31T23:59:59Z",
    val categoryIcon: String = "flood"
)

data class AmberSegmentState(
    val visible: Boolean = true,
    val severity: String = "EMERGENCY",
    val telemetrySummary: String = "ODPM & TTMS Caution Watch Synced"
)

data class ShortcutItem(
    val key: String,
    val label: String,
    val isAlert: Boolean = false,
    val showLabel: Boolean = false
)

data class AlertActionItem(
    val id: String,
    val label: String,
    val subtitle: String = "",
    val isSafeGreen: Boolean = false,
    val videoUrl: String
)

data class AlertPanelSpec(
    val defaultVideoUrl: String,
    val sosButtonLabel: String = "Ask for help (SOS)",
    val closeButtonLabel: String = "Close",
    val linkedStories: List<NewsStory> = emptyList(),
    val actions: List<AlertActionItem>
)

data class CommunityNewsItem(
    val id: String,
    val topicTag: String,
    val parish: String,
    val title: String,
    val summary: String,
    val body: String,
    val contributorName: String,
    val contributorRole: String = "Community Group",
    val eventWhen: String = "",
    val accessibilityNote: String = "",
    val interestedCount: Int = 0,
    val sceneKind: String = "POS"
)

object DemoSeedData {
    val defaultLeadStories = listOf(
        NewsStory(
            id = "3f9a1102-1122-4455-8899-abcdef010000",
            category = "Latest",
            headline = "Port of Spain: New School Opens for Deaf Students",
            summary = "Dedicated bilingual TTSL & inclusive learning campus opens in Port of Spain",
            body = "Educators, families, and Deaf community advocates celebrated the opening of a new inclusive primary school campus in Port of Spain featuring native Trinidad & Tobago Sign Language instruction.",
            duration = "0:04", isLive = true, isBreaking = true, isLiveStream = true, tslApproved = true, sceneKind = "EDU",
            videoUrl = "/v1/media/stream/landing_school_pos_subject_f3d3b201.mp4",
            tslVideoUrl = "/v1/media/stream/landing_school_pos_signer_f3d3b201.mp4",
            syncManifest = SyncManifest(
                signLanguage = "TTSL",
                gateStatus = "VERIFIED_STREAMABLE",
                unsignedCueCount = 0,
                cues = listOf(
                    SyncCue("C_001", 0.0, 2.0, 0.0, 2.0, "A new school opens today in Trinidad and Tobago.", "New Deaf school opens in Port of Spain today.", "NEW SCHOOL OPENS TODAY TRINIDAD TOBAGO", 0.99, "FASTER_WHISPER_TINY.EN + POSE_SYNC + DEAF_PANEL_VERIFIED", true),
                    SyncCue("C_002", 2.0, 4.2, 2.0, 4.2, "Teachers and students celebrate bilingual TTSL learning in every classroom.", "Teachers and children signing together in TTSL classrooms.", "TEACHER STUDENT SIGN TTSL TOGETHER CLASSROOM", 0.94, "WHISPER_VTT + POSE_SYNC + DEAF_PANEL_VERIFIED", true)
                )
            )
        ),
        NewsStory(
            id = "3f9a1102-1122-4455-8899-abcdef010007",
            category = "Latest",
            headline = "Caribbean News: Inclusive Deaf School Welcomes Students",
            summary = "Regional education leaders greet first cohort of Deaf & hard-of-hearing students",
            body = "Students welcomed education officials at the opening of the newly equipped Deaf school campus, expanding accessible primary education across the region.",
            duration = "0:04", isLive = true, isBreaking = false, isLiveStream = true, tslApproved = true, sceneKind = "POS",
            videoUrl = "/v1/media/stream/landing_school_carib_subject_1a49188c.mp4",
            tslVideoUrl = "/v1/media/stream/landing_school_carib_signer_1a49188c.mp4",
            syncManifest = SyncManifest(
                signLanguage = "TTSL",
                gateStatus = "FLAGGED_PANEL_REVIEW",
                unsignedCueCount = 1,
                cues = listOf(
                    SyncCue("C_001", 0.0, 2.0, 0.0, 2.1, "Caribbean News: Officials greet the first cohort at the new Deaf campus.", "Education leaders welcome students at the new Deaf school.", "CARIBBEAN LEADER WELCOME STUDENT NEW DEAF SCHOOL", 0.92, "WHISPER_VTT + POSE_SYNC + DEAF_PANEL_VERIFIED", true),
                    SyncCue("C_002", 2.0, 4.2, 2.1, 4.2, "Enrollment opens Monday for regional primary students across Trinidad & Tobago.", "[Auto-Caption Pending Sign Verification]", "AWAITING_SIGN_VERIFY (Activity 0.14)", 0.14, "ASR_ONLY_UNSIGNED • Sign Activity 0.14 • Flagged for Deaf Panel", false)
                )
            )
        ),
        NewsStory(
            id = "3f9a1102-1122-4455-8899-abcdef010001",
            category = "Latest",
            headline = "Severe Flooding in North Trinidad",
            summary = "Authorities urge residents to move to higher ground",
            body = "Heavy rainfall across the Northern Range caused flash flooding along the East-West Corridor. Monitor verified Echo Alert warnings and avoid flooded roadways.",
            isLive = true, isBreaking = true, isLiveStream = true, tslApproved = true, sceneKind = "FLOOD",
            videoUrl = "/v1/media/stream/flooded_suburban_street_rising_w_acd54f5d.mp4",
            tslVideoUrl = "/v1/media/stream/sign_language_news_broadcast_0f6231b7.mp4"
        ),
        NewsStory(
            id = "3f9a1102-1122-4455-8899-abcdef010002",
            category = "Politics",
            headline = "Maloney ZOSO Security Brief — Signed Live",
            summary = "TTPS Special Operations deployment update with live signing",
            body = "A live Zone of Special Operations briefing covering Maloney and East-West communities with certified TTSL interpretation.",
            duration = "0:58", isLive = true, isBreaking = true, isLiveStream = true, tslApproved = true, sceneKind = "ZOSO",
            videoUrl = "/v1/media/stream/anchor_signing_news_broadcast_video_4f67fc62.mp4",
            tslVideoUrl = "/v1/media/stream/sign_language_interpreter_signing_fb7a696b.mp4"
        )
    )
    val defaultAlertPanel = AlertPanelSpec(
        defaultVideoUrl = "/v1/media/stream/signer_demonstrating_flood_safet_dd26218e.mp4",
        sosButtonLabel = "Ask for help (SOS)",
        closeButtonLabel = "Close",
        linkedStories = listOf(defaultLeadStories[0]),
        actions = listOf(
            AlertActionItem("safety_actions", "Safety Actions", "", false, "/v1/media/stream/signing_severe_flooding_safety_a_e1d5408d.mp4"),
            AlertActionItem("i_am_safe", "I Am Safe", "Notify Contacts", true, "/v1/media/stream/woman_signing_uplifting_news_story_028cf223.mp4"),
            AlertActionItem("emergency_kit", "Emergency Kit", "", false, "/v1/media/stream/person_signing_emergency_kit_ins_631f8013.mp4"),
            AlertActionItem("preparedness_guides", "Preparedness Guides", "", false, "/v1/media/stream/person_signing_preparedness_guides_56ac4744.mp4")
        )
    )
    val defaultCategories = listOf("Latest", "Politics", "Sports", "Lifestyle", "Business")
    fun shortcutsForState(provenEmergencyActive: Boolean): List<ShortcutItem> {
        val list = mutableListOf<ShortcutItem>()
        if (provenEmergencyActive) {
            list.add(ShortcutItem("echo_alert", "Echo Alert", isAlert = true, showLabel = false))
        }
        list.addAll(
            listOf(
                ShortcutItem("weather", "Weather Updates", showLabel = false),
                ShortcutItem("traffic", "Traffic & Roads", showLabel = false),
                ShortcutItem("services", "Utilities", showLabel = true)
            )
        )
        return list
    }
    val defaultNotice = EmergencyNotice(
        id = "8c1f2a10-7b12-4c9a-9a11-000000000001",
        tier = 3,
        title = "Flood Emergency",
        actionText = "Move to higher ground immediately. Do NOT walk or drive through floodwaters.",
        region = "Heavy Rainfall - Regions 3, 4, 5",
        issuer = "ODPM (test alert)",
        verified = true,
        mode = AppMode.SIMULATED,
        lastSyncedUtc = "2026-12-20T09:15:00Z"
    )
    val defaultTopStories = listOf(
        defaultLeadStories[1],
        NewsStory(
            id = "3f9a1102-1122-4455-8899-abcdef010003",
            category = "Politics",
            headline = "Government Addresses National Electricity Tariff Framework",
            summary = "Parliamentary energy briefing with full TTSL & caption coverage",
            body = "Cabinet ministers and technical advisors outline grid resilience upgrades and utility consumer protections.",
            duration = "1:04", isLive = false, isBreaking = false, isLiveStream = false, tslApproved = true, sceneKind = "STUDIO",
            videoUrl = "/v1/media/stream/government_discussing_electricit_752fd81b.mp4",
            tslVideoUrl = "/v1/media/stream/sign_language_interpreter_translating_8d88f937.mp4"
        ),
        NewsStory(
            id = "3f9a1102-1122-4455-8899-abcdef010004",
            category = "Business",
            headline = "TEN Studios Signs Landmark Accessible Broadcast Deal",
            summary = "Multi-year commitment expands Deaf & HoH media programming",
            body = "TEN Studios partners with Caribbean Deaf advocacy groups to mandate native sign interpretation across prime evening broadcasts.",
            duration = "0:48", isLive = false, isBreaking = false, isLiveStream = false, tslApproved = true, sceneKind = "EDU",
            videoUrl = "/v1/media/stream/ten_studios_signs_landmark_deal_e2492689.mp4",
            tslVideoUrl = "/v1/media/stream/signer_interpreting_news_report_f7262b13.mp4"
        ),
        NewsStory(
            id = "3f9a1102-1122-4455-8899-abcdef010005",
            category = "Sports",
            headline = "Coastal Storm & Stadium Access Bridge Inspection",
            summary = "Ministry crews inspect arterial crossings ahead of weekend fixtures",
            body = "Civil engineers and emergency crews completed rapid structural checks on regional feeder bridges.",
            duration = "0:54", isLive = false, isBreaking = false, isLiveStream = false, tslApproved = true, sceneKind = "CYCLONE",
            videoUrl = "/v1/media/stream/crews_inspecting_damaged_bridge_8f58720c.mp4",
            tslVideoUrl = "/v1/media/stream/sign_language_interpreter_report_1a49188c.mp4"
        ),
        NewsStory(
            id = "3f9a1102-1122-4455-8899-abcdef010006",
            category = "Lifestyle",
            headline = "Arts Festival & Community Garden Bring Neighbours Together",
            summary = "Accessible community spaces flourish across Trinidad & Tobago",
            body = "Volunteers, artists, and Deaf youth clubs launched weekend accessible urban gardens and open-air arts showcases.",
            duration = "0:52", isLive = false, isBreaking = false, isLiveStream = false, tslApproved = true, sceneKind = "POS",
            videoUrl = "/v1/media/stream/community_garden_bringing_neighb_5fd09998.mp4",
            tslVideoUrl = "/v1/media/stream/sign_language_interpreter_report_f3d3b201.mp4"
        )
    )
    val defaultCommunityNews = listOf(
        CommunityNewsItem(
            id = "comm-post-001",
            topicTag = "Volunteer",
            parish = "Arima",
            title = "Weekend Dry-Goods & Hot Meal Drive at Arima Town Hall",
            summary = "Neighbours are pooling bottled water, baby supplies, and warm meals for foothill households affected by heavy showers.",
            body = "Local volunteers and church kitchens along Queen Street are coordinating a neighbour-to-neighbour supply table at the Arima Town Hall courtyard.\n\nDrop-offs are welcome from 8:00 AM to 3:00 PM. Certified TTSL volunteers will be stationed at the main welcome desk all morning.",
            contributorName = "Arima Civic Volunteers",
            contributorRole = "Neighbourhood Group",
            eventWhen = "This Saturday • 8:00 AM – 3:00 PM",
            accessibilityNote = "TTSL volunteers on site at welcome desk",
            interestedCount = 34,
            sceneKind = "FLOOD"
        ),
        CommunityNewsItem(
            id = "comm-post-002",
            topicTag = "Neighbourhood",
            parish = "St. Augustine",
            title = "Saturday Harvest & Seed Swap at the Valley Community Garden",
            summary = "Over 120 lbs of fresh pak choi, chive, and tomatoes were shared with senior residents — bring seedlings or jars to swap.",
            body = "The St. Augustine Growers Circle wrapped up its best wet-season harvest yet, packing produce baskets for 28 elderly households across Curepe and Tunapuna.\n\nThis Saturday morning, the garden gates open to everyone for a relaxed seed swap and composting tips.",
            contributorName = "St. Augustine Growers Circle",
            contributorRole = "Community Co-op",
            eventWhen = "Sat 7:30 AM • Valley Rd Plot",
            accessibilityNote = "Step-free paved garden paths",
            interestedCount = 48,
            sceneKind = "POS"
        ),
        CommunityNewsItem(
            id = "comm-post-003",
            topicTag = "Local Access",
            parish = "Port of Spain",
            title = "Free TTSL Coffee & Conversational Circle for Shopkeepers",
            summary = "A welcoming evening meetup teaching everyday Trinidad & Tobago Sign Language greetings for market vendors and neighbours.",
            body = "Join the T&T Deaf Youth Collective for an informal 60-minute conversational circle at the Woodford Square library annex.\n\nNo prior signing experience is needed — we cover everyday greetings, numbers, directions, and local food phrases over coffee and bake.",
            contributorName = "T&T Deaf Youth Collective",
            contributorRole = "Community Circle",
            eventWhen = "Thu 5:30 PM • Woodford Sq Annex",
            accessibilityNote = "Deaf-led session • Visual cards provided",
            interestedCount = 61,
            sceneKind = "EDU"
        ),
        CommunityNewsItem(
            id = "comm-post-004",
            topicTag = "Culture",
            parish = "San Fernando",
            title = "Pan on the Promenade: Youth Steelband & Artisan Corner",
            summary = "Six neighbourhood youth ensembles and local craft makers bring Sunday afternoon music and shaded seating to Harris Promenade.",
            body = "Support young panists from Pleasantville, Marabella, and Cocoyea as they perform acoustic sets along Harris Promenade with local artisans and shaded seating.",
            contributorName = "South Coast Arts Guild",
            contributorRole = "Civic Collective",
            eventWhen = "Sun 2:00 PM • Harris Promenade",
            accessibilityNote = "Visual lyric screen & priority seating",
            interestedCount = 52,
            sceneKind = "POS"
        ),
        CommunityNewsItem(
            id = "comm-post-005",
            topicTag = "Local Notice",
            parish = "Scarborough",
            title = "School-Run Footbridge & Trail Cleanup — Extra Gloves Welcome",
            summary = "Residents are clearing mud and fallen branches from the recreation ground shortcut ahead of Monday morning classes.",
            body = "A small crew of parents and trail stewards will meet at 9:00 AM Sunday with rakes and wheelbarrows to clear the pedestrian shortcut near the recreation ground.",
            contributorName = "Coastal Trail Stewards",
            contributorRole = "Resident Initiative",
            eventWhen = "Sun 9:00 AM • Recreation Ground",
            accessibilityNote = "Visual map posted at gate",
            interestedCount = 27,
            sceneKind = "CYCLONE"
        )
    )
}
