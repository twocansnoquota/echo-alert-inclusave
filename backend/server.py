"""
Echo Alert x Inclusave Iteration 1 Unified Backend (SQLite WAL).
Combines Bounded PoC Life-Safety Core (BC-2 Alerts, BC-5 SOS, BC-6 Audit/Consent)
with BC-7 Editorial News Wrapper & Inclusave Studio HUD CMS.
"""
import base64
import binascii
import collections
import hashlib
import hmac
import json
import os
import re
import sqlite3
import threading
import uuid
from contextlib import contextmanager
from datetime import datetime, timedelta, timezone
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer
import mimetypes
import time
from http.cookies import SimpleCookie
from urllib.parse import parse_qs, urlparse

LIVE_AUTHORIZED_ENABLED = False
ALLOWED_MODES = ("SIMULATED", "SANDBOX")
def _require_secret(name: str, min_len: int = 32) -> str:
    """Fail closed: a missing or short secret stops the server at startup."""
    v = os.environ.get(name, "")
    if len(v) < min_len:
        raise SystemExit("FATAL: environment variable %s must be set (>= %d chars). Run dev_env.ps1." % (name, min_len))
    return v


KNOWN_ROLES = {"CITIZEN_USER", "DEVICE_CLIENT", "WRITER", "SIGN_PRODUCER", "CHIEF_EDITOR",
               "CMS_ADMIN", "CURATOR", "SUPERVISOR", "RESPONDER"}

MODE_SECRETS = {
    "SIMULATED": _require_secret("ECHO_SIM_SECRET"),
    "SANDBOX": _require_secret("ECHO_SBX_SECRET"),
}
ANEESA_COOKIE_NAME = "echo_aneesa_preview"
ANEESA_PREVIEW_PASSWORD = _require_secret("ANEESA_PREVIEW_PASSWORD", 12)
ANEESA_SESSION_SECRET = _require_secret("ANEESA_SESSION_SECRET")
ANEESA_SESSION_TTL_SEC = 7 * 24 * 3600
DEFAULT_DB = os.path.join(os.path.dirname(__file__), "iteration1.db")
STATIC_DIR = os.path.join(os.path.dirname(__file__), "static")
RELEASES_DIR = os.path.join(os.path.dirname(__file__), "releases")
LATEST_APK_FILENAME = "echo-alert-latest.apk"
DB_LOCK = threading.Lock()
SCRUB_CACHE_LOCK = threading.Lock()
SCRUB_FRAME_CACHE: dict[tuple[str, int, int], bytes] = {}
SCRUB_SEM = threading.BoundedSemaphore(4)  # at most 4 concurrent frame decodes

SCHEMA_SQL = """
PRAGMA journal_mode = WAL;
PRAGMA synchronous = FULL;
PRAGMA foreign_keys = ON;

CREATE TABLE IF NOT EXISTS alerts (
    alert_id TEXT PRIMARY KEY,
    mode TEXT NOT NULL CHECK (mode IN ('SIMULATED', 'SANDBOX')),
    publish_seq INTEGER NOT NULL,
    revision_seq INTEGER NOT NULL,
    lifecycle_state TEXT NOT NULL CHECK (lifecycle_state IN ('ACTIVE', 'CANCELED', 'EXPIRED')),
    severity_tier INTEGER NOT NULL CHECK (severity_tier BETWEEN 1 AND 4),
    verified INTEGER NOT NULL DEFAULT 1,
    trust_tier TEXT NOT NULL,
    issuer_label TEXT NOT NULL,
    title TEXT NOT NULL,
    action_text TEXT NOT NULL,
    region TEXT NOT NULL,
    issued_at_utc TEXT NOT NULL,
    expires_at_utc TEXT NOT NULL,
    category_icon TEXT NOT NULL DEFAULT 'flood',
    linked_story_id TEXT
);

CREATE TABLE IF NOT EXISTS cms_alert_panel_config (
    config_key TEXT PRIMARY KEY,
    default_video_url TEXT NOT NULL,
    linked_story_mode TEXT NOT NULL DEFAULT 'AUTO',
    linked_story_id TEXT,
    sos_button_label TEXT NOT NULL DEFAULT 'Two-Way SOS (Screen B)',
    close_button_label TEXT NOT NULL DEFAULT 'Close'
);

CREATE TABLE IF NOT EXISTS cms_alert_actions (
    action_id TEXT PRIMARY KEY,
    sort_order INTEGER NOT NULL,
    label TEXT NOT NULL,
    subtitle TEXT NOT NULL DEFAULT '',
    variant TEXT NOT NULL DEFAULT 'light',
    icon_key TEXT NOT NULL,
    icon_url TEXT NOT NULL,
    video_url TEXT NOT NULL,
    visible INTEGER NOT NULL DEFAULT 1
);

CREATE TABLE IF NOT EXISTS sos_packets (
    sos_id TEXT PRIMARY KEY,
    mode TEXT NOT NULL CHECK (mode IN ('SIMULATED', 'SANDBOX')),
    citizen_id TEXT NOT NULL,
    need_type TEXT NOT NULL,
    landmark_text TEXT NOT NULL,
    media_attached_local INTEGER NOT NULL DEFAULT 0,
    media_consented INTEGER NOT NULL DEFAULT 0,
    family_consented INTEGER NOT NULL DEFAULT 1,
    sos_state TEXT NOT NULL,
    revision_seq INTEGER NOT NULL DEFAULT 1,
    created_at_utc TEXT NOT NULL
);

CREATE TABLE IF NOT EXISTS media_assets (
    asset_id TEXT PRIMARY KEY,
    media_type TEXT NOT NULL,
    cdn_url TEXT NOT NULL,
    alt_text_en TEXT NOT NULL,
    sha256_hex TEXT NOT NULL,
    has_baked_overlays INTEGER NOT NULL DEFAULT 0 CHECK (has_baked_overlays = 0),
    scan_status TEXT NOT NULL CHECK (scan_status IN ('QUARANTINED', 'CLEAN_VERIFIED', 'INFECTED_REJECTED')),
    created_at_utc TEXT NOT NULL
);

CREATE TABLE IF NOT EXISTS tsl_sign_tracks (
    tsl_track_id TEXT PRIMARY KEY,
    language_code TEXT NOT NULL,
    signer_id TEXT NOT NULL,
    stream_url TEXT,
    captions_vtt_url TEXT NOT NULL,
    comprehension_status TEXT NOT NULL CHECK (comprehension_status IN ('DRAFT_UNVETTED', 'DEAF_PANEL_APPROVED'))
);

CREATE TABLE IF NOT EXISTS cms_categories (
    slug TEXT PRIMARY KEY,
    label TEXT NOT NULL,
    sort_order INTEGER NOT NULL,
    visible INTEGER NOT NULL DEFAULT 1
);

CREATE TABLE IF NOT EXISTS cms_conditions (
    condition_key TEXT PRIMARY KEY,
    label TEXT NOT NULL,
    detail TEXT NOT NULL DEFAULT '',
    active INTEGER NOT NULL DEFAULT 0,
    updated_utc TEXT
);

CREATE TABLE IF NOT EXISTS cms_media_catalog (
    media_id TEXT PRIMARY KEY,
    title TEXT NOT NULL,
    media_role TEXT NOT NULL CHECK (media_role IN ('NEWS_VIDEO', 'TSL_SIGN_VIDEO', 'ALERT_SIGN_VIDEO', 'POSTER_IMAGE')),
    stream_slug TEXT NOT NULL,
    stream_url TEXT NOT NULL,
    default_category TEXT NOT NULL DEFAULT 'Latest',
    suggested_poster TEXT NOT NULL DEFAULT '/assets/story_studio_anchor.jpg',
    duration_sec INTEGER NOT NULL DEFAULT 60
);

CREATE TABLE IF NOT EXISTS news_stories (
    story_id TEXT PRIMARY KEY,
    mode TEXT NOT NULL CHECK (mode IN ('SIMULATED', 'SANDBOX')),
    category_slug TEXT NOT NULL,
    headline TEXT NOT NULL,
    summary TEXT NOT NULL,
    body_markdown TEXT NOT NULL,
    image_url TEXT,
    image_alt_text TEXT NOT NULL,
    duration_sec INTEGER NOT NULL DEFAULT 0,
    tsl_track_id TEXT REFERENCES tsl_sign_tracks(tsl_track_id),
    is_lead_carousel INTEGER NOT NULL DEFAULT 0,
    lead_rank INTEGER NOT NULL DEFAULT 99,
    is_live INTEGER NOT NULL DEFAULT 0,
    is_breaking INTEGER NOT NULL DEFAULT 0,
    lifecycle_state TEXT NOT NULL CHECK (lifecycle_state IN ('DRAFT', 'A11Y_REVIEW', 'PUBLISHED', 'TAKEDOWN')),
    revision_seq INTEGER NOT NULL DEFAULT 1,
    published_at_utc TEXT NOT NULL,
    video_clip_url TEXT,
    is_live_stream INTEGER NOT NULL DEFAULT 0
);

CREATE TABLE IF NOT EXISTS community_news (
    post_id TEXT PRIMARY KEY,
    mode TEXT NOT NULL CHECK (mode IN ('SIMULATED', 'SANDBOX')),
    topic_tag TEXT NOT NULL,
    parish TEXT NOT NULL,
    title TEXT NOT NULL,
    summary TEXT NOT NULL,
    body_markdown TEXT NOT NULL,
    contributor_name TEXT NOT NULL,
    contributor_role TEXT NOT NULL DEFAULT 'Community Group',
    image_url TEXT,
    image_alt_text TEXT NOT NULL,
    event_when TEXT NOT NULL DEFAULT '',
    accessibility_note TEXT NOT NULL DEFAULT '',
    interested_count INTEGER NOT NULL DEFAULT 0,
    status TEXT NOT NULL DEFAULT 'PUBLISHED',
    created_at_utc TEXT NOT NULL
);

CREATE TABLE IF NOT EXISTS user_preferences (
    user_id TEXT PRIMARY KEY,
    sign_language_code TEXT NOT NULL DEFAULT 'TSL',
    captions_enabled INTEGER NOT NULL DEFAULT 1,
    haptics_enabled INTEGER NOT NULL DEFAULT 1,
    reduced_motion INTEGER NOT NULL DEFAULT 0,
    caption_scale_pct INTEGER NOT NULL DEFAULT 100
);

CREATE TABLE IF NOT EXISTS user_saved_stories (
    user_id TEXT NOT NULL,
    story_id TEXT NOT NULL REFERENCES news_stories(story_id) ON DELETE CASCADE,
    saved_at_utc TEXT NOT NULL,
    PRIMARY KEY (user_id, story_id)
);

CREATE TABLE IF NOT EXISTS user_learning_collection (
    item_id TEXT PRIMARY KEY,
    user_id TEXT NOT NULL,
    story_id TEXT NOT NULL,
    cue_id TEXT NOT NULL,
    sign_language TEXT NOT NULL DEFAULT 'TSL',
    headline TEXT NOT NULL,
    segment_label TEXT NOT NULL,
    meaning_text TEXT NOT NULL,
    gloss_text TEXT NOT NULL DEFAULT '',
    keyword_focus TEXT NOT NULL DEFAULT '',
    saved_at_utc TEXT NOT NULL,
    UNIQUE(user_id, story_id, cue_id)
);

CREATE TABLE IF NOT EXISTS registered_devices (
    device_id TEXT PRIMARY KEY,
    platform TEXT NOT NULL DEFAULT 'android',
    app_version TEXT NOT NULL DEFAULT '1.0.0',
    parish TEXT NOT NULL DEFAULT 'Port of Spain',
    push_token TEXT NOT NULL DEFAULT '',
    token_hash TEXT NOT NULL DEFAULT '',
    last_seen_utc TEXT NOT NULL,
    created_at_utc TEXT NOT NULL
);

CREATE TABLE IF NOT EXISTS remote_config (
    config_key TEXT PRIMARY KEY,
    value_json TEXT NOT NULL,
    updated_at_utc TEXT NOT NULL,
    updated_by TEXT NOT NULL DEFAULT 'system'
);

CREATE TABLE IF NOT EXISTS curator_queue (
    hypothesis_id TEXT PRIMARY KEY,
    mode TEXT NOT NULL,
    source_family_id TEXT NOT NULL,
    parish TEXT NOT NULL,
    raw_text TEXT NOT NULL,
    has_negation INTEGER NOT NULL,
    negated_spans_json TEXT NOT NULL,
    status TEXT NOT NULL DEFAULT 'PENDING_REVIEW',
    created_at_utc TEXT NOT NULL
);

CREATE TABLE IF NOT EXISTS utility_notices (
    asset_code TEXT PRIMARY KEY,
    mode TEXT NOT NULL,
    utility TEXT NOT NULL,
    title TEXT NOT NULL,
    parish TEXT NOT NULL,
    status TEXT NOT NULL,
    updated_at_utc TEXT NOT NULL
);

CREATE TABLE IF NOT EXISTS api_idempotency_ledger (
    idempotency_key TEXT NOT NULL,
    endpoint TEXT NOT NULL,
    actor_id TEXT NOT NULL,
    request_sha256 TEXT NOT NULL,
    response_status INTEGER NOT NULL,
    response_body_json TEXT NOT NULL,
    PRIMARY KEY (idempotency_key, endpoint, actor_id)
);

CREATE TABLE IF NOT EXISTS caption_sync_manifests (
    story_id TEXT PRIMARY KEY REFERENCES news_stories(story_id) ON DELETE CASCADE,
    sign_language TEXT NOT NULL DEFAULT 'TSL',
    gate_status TEXT NOT NULL DEFAULT 'VERIFIED_STREAMABLE',
    caption_coverage_pct REAL NOT NULL DEFAULT 100.0,
    signed_cue_coverage_pct REAL NOT NULL DEFAULT 100.0,
    unsigned_cue_count INTEGER NOT NULL DEFAULT 0,
    cues_json TEXT NOT NULL DEFAULT '[]',
    updated_at_utc TEXT NOT NULL
);

CREATE TABLE IF NOT EXISTS caption_panel_review_queue (
    review_id TEXT PRIMARY KEY,
    story_id TEXT NOT NULL,
    cue_id TEXT NOT NULL,
    sign_language TEXT NOT NULL DEFAULT 'TSL',
    subject_caption TEXT NOT NULL,
    signer_caption TEXT NOT NULL DEFAULT '',
    signer_gloss TEXT NOT NULL DEFAULT '',
    sign_activity_score REAL NOT NULL DEFAULT 0.0,
    provenance TEXT NOT NULL DEFAULT 'ASR_ONLY_UNSIGNED',
    status TEXT NOT NULL DEFAULT 'PENDING_PANEL_REVIEW',
    flagged_at_utc TEXT NOT NULL,
    reviewed_by TEXT,
    reviewed_at_utc TEXT,
    UNIQUE(story_id, cue_id)
);

CREATE TABLE IF NOT EXISTS audit_event_log (
    seq_no INTEGER PRIMARY KEY AUTOINCREMENT,
    event_id TEXT NOT NULL UNIQUE,
    domain TEXT NOT NULL,
    mode TEXT NOT NULL,
    actor_id TEXT NOT NULL,
    actor_role TEXT NOT NULL,
    action TEXT NOT NULL,
    target_id TEXT NOT NULL,
    payload_sha256 TEXT NOT NULL,
    prev_hash TEXT NOT NULL,
    entry_hash TEXT NOT NULL,
    created_at_utc TEXT NOT NULL
);
CREATE INDEX IF NOT EXISTS idx_alerts_mode_state ON alerts(mode, lifecycle_state, publish_seq DESC);
CREATE INDEX IF NOT EXISTS idx_stories_mode_state ON news_stories(mode, lifecycle_state, published_at_utc DESC);
CREATE INDEX IF NOT EXISTS idx_sos_mode_created ON sos_packets(mode, created_at_utc DESC);
CREATE INDEX IF NOT EXISTS idx_comm_mode_created ON community_news(mode, created_at_utc DESC);
CREATE INDEX IF NOT EXISTS idx_util_mode_updated ON utility_notices(mode, updated_at_utc DESC);
CREATE INDEX IF NOT EXISTS idx_devices_seen ON registered_devices(last_seen_utc DESC);

CREATE TABLE IF NOT EXISTS story_comments (
    comment_id TEXT PRIMARY KEY,
    story_id TEXT NOT NULL,
    parent_id TEXT,
    author_name TEXT NOT NULL,
    author_initials TEXT NOT NULL,
    comment_type TEXT NOT NULL DEFAULT 'text' CHECK (comment_type IN ('text', 'signed_video')),
    body_text TEXT NOT NULL DEFAULT '',
    signed_video_url TEXT NOT NULL DEFAULT '',
    timestamp_sec REAL,
    likes_count INTEGER NOT NULL DEFAULT 0,
    dislikes_count INTEGER NOT NULL DEFAULT 0,
    created_utc TEXT NOT NULL
);
CREATE INDEX IF NOT EXISTS idx_story_comments_sid ON story_comments(story_id, created_utc DESC);

CREATE TABLE IF NOT EXISTS story_sync_settings (
    story_id TEXT PRIMARY KEY,
    sync_offset_ms INTEGER NOT NULL DEFAULT 0,
    likes_count INTEGER NOT NULL DEFAULT 128,
    dislikes_count INTEGER NOT NULL DEFAULT 6,
    updated_utc TEXT NOT NULL
);
"""


def utc_now(offset_sec: int = 0) -> str:
    return (datetime.now(timezone.utc) + timedelta(seconds=offset_sec)).strftime("%Y-%m-%dT%H:%M:%SZ")


def get_conn(db_path: str) -> sqlite3.Connection:
    c = sqlite3.connect(db_path, timeout=5.0, check_same_thread=False)
    c.row_factory = sqlite3.Row
    c.execute("PRAGMA foreign_keys = ON;")
    c.execute("PRAGMA busy_timeout = 5000;")
    return c


@contextmanager
def db(db_path: str):
    """Connection that is always closed, and rolled back if the handler raises."""
    conn = get_conn(db_path)
    try:
        yield conn
    except BaseException:
        try:
            conn.rollback()
        except sqlite3.Error:
            pass
        raise
    finally:
        try:
            conn.close()
        except sqlite3.Error:
            pass


def ensure_user(conn: sqlite3.Connection, user_id: str) -> None:
    """Every authenticated device/user gets its own preferences row on first use."""
    conn.execute("INSERT OR IGNORE INTO user_preferences (user_id) VALUES (?)", (user_id,))


CONDITION_DEFAULTS = (
    ("rain", "Heavy rain", "Heavy rainfall expected. Watch for flooding in low-lying areas."),
    ("wind", "Strong winds", "Gusty winds expected. Secure loose items and take care when driving."),
    ("lightning", "Lightning", "Lightning in your area. Stay indoors and away from windows."),
    ("heat", "Hot spell", "Very hot conditions. Drink water, rest in the shade and check on older neighbours."),
    ("dust", "Saharan dust", "Saharan dust haze. Limit time outdoors if you have breathing problems."),
    ("traffic", "Traffic and roads", "Major road disruption. Allow extra travel time."),
    ("utilities", "Utilities", "Water or electricity service disruption in some areas."),
)


def ensure_conditions(conn: sqlite3.Connection) -> None:
    for ckey, clabel, cdetail in CONDITION_DEFAULTS:
        conn.execute(
            "INSERT OR IGNORE INTO cms_conditions (condition_key, label, detail, active, updated_utc) VALUES (?,?,?,0,NULL)",
            (ckey, clabel, cdetail),
        )


def append_audit(conn: sqlite3.Connection, domain: str, mode: str, actor: str, role: str, action: str, target: str, payload: dict) -> None:
    row = conn.execute("SELECT entry_hash FROM audit_event_log ORDER BY seq_no DESC LIMIT 1").fetchone()
    prev = row["entry_hash"] if row else "0" * 64
    p_sha = hashlib.sha256(json.dumps(payload, sort_keys=True).encode("utf-8")).hexdigest()
    now = utc_now()
    eid = str(uuid.uuid4())
    ehash = hashlib.sha256(f"{prev}|{eid}|{domain}|{mode}|{actor}|{action}|{target}|{p_sha}|{now}".encode("utf-8")).hexdigest()
    conn.execute(
        """INSERT INTO audit_event_log (event_id, domain, mode, actor_id, actor_role, action, target_id, payload_sha256, prev_hash, entry_hash, created_at_utc)
           VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)""",
        (eid, domain, mode, actor, role, action, target, p_sha, prev, ehash, now),
    )


def verify_audit_chain(conn: sqlite3.Connection) -> dict:
    rows = conn.execute("SELECT * FROM audit_event_log ORDER BY seq_no ASC").fetchall()
    prev = "0" * 64
    for r in rows:
        expected = hashlib.sha256(
            f"{prev}|{r['event_id']}|{r['domain']}|{r['mode']}|{r['actor_id']}|{r['action']}|{r['target_id']}|{r['payload_sha256']}|{r['created_at_utc']}".encode("utf-8")
        ).hexdigest()
        if r["prev_hash"] != prev or r["entry_hash"] != expected:
            return {"valid": False, "broken_seq_no": r["seq_no"], "total": len(rows)}
        prev = r["entry_hash"]
    return {"valid": True, "total": len(rows), "head_hash": prev}


MEDIA_CATALOG_SEED = [
    ("vid-flood-street", "Flooded Suburban Street Rising Waters", "NEWS_VIDEO", "flooded_suburban_street_rising_w_acd54f5d.mp4", "Latest", "/assets/hero_flood.jpg", 42),
    ("vid-anchor-broadcast", "Anchor Signing Live News Broadcast", "NEWS_VIDEO", "anchor_signing_news_broadcast_video_4f67fc62.mp4", "Politics", "/assets/story_zoso_breaking.jpg", 58),
    ("vid-govt-elec", "Government Discussing Electricity Policy", "NEWS_VIDEO", "government_discussing_electricit_752fd81b.mp4", "Politics", "/assets/story_studio_anchor.jpg", 64),
    ("vid-ten-studios", "TEN Studios Signs Landmark Accessibility Deal", "NEWS_VIDEO", "ten_studios_signs_landmark_deal_e2492689.mp4", "Business", "/assets/story_edu.jpg", 48),
    ("vid-coastal-storm", "News Broadcast of Coastal Storm", "NEWS_VIDEO", "news_broadcast_of_coastal_storm_afb06211.mp4", "Latest", "/assets/story_cyclone.jpg", 72),
    ("vid-bridge-crews", "Crews Inspecting Damaged Bridge Infrastructure", "NEWS_VIDEO", "crews_inspecting_damaged_bridge_8f58720c.mp4", "Sports", "/assets/story_trini_nature.jpg", 54),
    ("vid-wildfire-heli", "Helicopter Flying Over Smoky Valley", "NEWS_VIDEO", "helicopter_flying_over_smoky_valley_789e564f.mp4", "Latest", "/assets/story_cyclone.jpg", 50),
    ("vid-relief-supplies", "Volunteers Unloading Emergency Relief Supplies", "NEWS_VIDEO", "volunteers_unloading_relief_supp_3c036def.mp4", "Lifestyle", "/assets/hero_flood.jpg", 61),
    ("vid-arts-festival", "Diverse Crowd Enjoying Community Arts Festival", "NEWS_VIDEO", "diverse_crowd_enjoying_arts_fest_389305ac.mp4", "Lifestyle", "/assets/story_trini_nature.jpg", 46),
    ("vid-community-garden", "Community Garden Uniting Neighbourhoods", "NEWS_VIDEO", "community_garden_bringing_neighb_5fd09998.mp4", "Lifestyle", "/assets/story_trini_nature.jpg", 52),
    ("tsl-stream-flood", "TSL Interpreter: Flooding News Update (Man)", "TSL_SIGN_VIDEO", "man_signing_flooding_news_update_25c43c17.mp4", "Latest", "/assets/pip_tsl_indo_trini.jpg", 45),
    ("tsl-stream-damage", "TSL Interpreter: Infrastructure Damage (Man)", "TSL_SIGN_VIDEO", "man_signing_news_about_damage_b61ce407.mp4", "Sports", "/assets/pip_tsl_indo_trini.jpg", 45),
    ("tsl-stream-wildfire", "TSL Interpreter: Wildfire & Smoke Update (Man)", "TSL_SIGN_VIDEO", "man_signing_news_about_wildfire_5b73ad25.mp4", "Latest", "/assets/pip_tsl_indo_trini.jpg", 45),
    ("tsl-stream-man-report", "TSL Interpreter: General News Report (Man)", "TSL_SIGN_VIDEO", "man_signing_news_report_b257daff.mp4", "Politics", "/assets/pip_tsl_indo_trini.jpg", 45),
    ("tsl-stream-man-update", "TSL Interpreter: Rapid News Update (Man)", "TSL_SIGN_VIDEO", "man_signing_news_update_df1e2d21.mp4", "Business", "/assets/pip_tsl_indo_trini.jpg", 45),
    ("tsl-stream-woman-news", "TSL Interpreter: Studio News Update (Woman)", "TSL_SIGN_VIDEO", "woman_signing_news_57667ee5.mp4", "Lifestyle", "/assets/story_edu.jpg", 45),
    ("tsl-stream-woman-studio", "TSL Interpreter: Live Broadcast Desk (Woman)", "TSL_SIGN_VIDEO", "woman_signing_news_in_studio_91db2e19.mp4", "Politics", "/assets/story_edu.jpg", 45),
    ("tsl-stream-woman-uplift", "TSL Interpreter: Uplifting Community Story (Woman)", "TSL_SIGN_VIDEO", "woman_signing_uplifting_news_story_028cf223.mp4", "Business", "/assets/story_edu.jpg", 45),
    # 6 New Dedicated Sign Language Interpreter Broadcast Videos (Ingested Dec 22)
    ("tsl-stream-interp-signing", "TSL Interpreter: Live Sign Language News Desk (fb7a)", "TSL_SIGN_VIDEO", "sign_language_interpreter_signing_fb7a696b.mp4", "Latest", "/assets/pip_tsl_indo_trini.jpg", 48),
    ("tsl-stream-interp-translating", "TSL Interpreter: Real-Time News Translation (8d88)", "TSL_SIGN_VIDEO", "sign_language_interpreter_translating_8d88f937.mp4", "Politics", "/assets/pip_tsl_indo_trini.jpg", 52),
    ("tsl-stream-interp-news-report", "TSL Interpreter: Interpreting News Report (f726)", "TSL_SIGN_VIDEO", "signer_interpreting_news_report_f7262b13.mp4", "Business", "/assets/story_edu.jpg", 50),
    ("tsl-stream-news-broadcast", "TSL Interpreter: Sign Language News Broadcast (0f62)", "TSL_SIGN_VIDEO", "sign_language_news_broadcast_0f6231b7.mp4", "Latest", "/assets/pip_tsl_indo_trini.jpg", 54),
    ("tsl-stream-interp-report-a", "TSL Interpreter: Evening News Report A (1a49)", "TSL_SIGN_VIDEO", "sign_language_interpreter_report_1a49188c.mp4", "Sports", "/assets/story_edu.jpg", 49),
    ("tsl-stream-interp-report-b", "TSL Interpreter: Evening News Report B (f3d3)", "TSL_SIGN_VIDEO", "sign_language_interpreter_report_f3d3b201.mp4", "Lifestyle", "/assets/story_edu.jpg", 56),
    # 4 Synchronized Split-Panel Landing Streams (Exact 50/50 Split from Latest Two-Panel Downloads)
    ("vid-landing-school-pos-subj", "Landing Split-Panel 1 (Subject): Port of Spain New Deaf School", "NEWS_VIDEO", "landing_school_pos_subject_f3d3b201.mp4", "Latest", "/assets/story_landing_school_pos.jpg", 4),
    ("tsl-landing-school-pos-sign", "Landing Split-Panel 1 (TSL Signer): Port of Spain New Deaf School", "TSL_SIGN_VIDEO", "landing_school_pos_signer_f3d3b201.mp4", "Latest", "/assets/story_landing_school_pos.jpg", 4),
    ("vid-landing-school-carib-subj", "Landing Split-Panel 2 (Subject): Caribbean News Deaf School Opens", "NEWS_VIDEO", "landing_school_carib_subject_1a49188c.mp4", "Latest", "/assets/story_landing_school_carib.jpg", 4),
    ("tsl-landing-school-carib-sign", "Landing Split-Panel 2 (TSL Signer): Caribbean News Deaf School Opens", "TSL_SIGN_VIDEO", "landing_school_carib_signer_1a49188c.mp4", "Latest", "/assets/story_landing_school_carib.jpg", 4),
    # 6 Dedicated Alert Activity TSL Videos
    ("alert-flood-overview", "Inclusafe Alert: Demonstrating Flood Safety Overview", "ALERT_SIGN_VIDEO", "signer_demonstrating_flood_safet_dd26218e.mp4", "Latest", "/assets/pip_tsl_indo_trini.jpg", 32),
    ("alert-safety-actions", "Inclusafe Alert: Severe Flooding Safety Actions", "ALERT_SIGN_VIDEO", "signing_severe_flooding_safety_a_e1d5408d.mp4", "Latest", "/assets/pip_tsl_indo_trini.jpg", 34),
    ("alert-emergency-kit", "Inclusafe Alert: Emergency Kit Instructions", "ALERT_SIGN_VIDEO", "person_signing_emergency_kit_ins_631f8013.mp4", "Latest", "/assets/pip_tsl_indo_trini.jpg", 36),
    ("alert-emergency-kit-alt", "Inclusafe Alert: Emergency Kit Variant (Signer)", "ALERT_SIGN_VIDEO", "signer_signing_emergency_kit_74e1af7a.mp4", "Latest", "/assets/pip_tsl_indo_trini.jpg", 34),
    ("alert-preparedness-guides", "Inclusafe Alert: Preparedness Guides Walkthrough", "ALERT_SIGN_VIDEO", "person_signing_preparedness_guides_56ac4744.mp4", "Latest", "/assets/pip_tsl_indo_trini.jpg", 36),
    ("alert-preparedness-alt", "Inclusafe Alert: Preparedness Guides Variant (Signer)", "ALERT_SIGN_VIDEO", "signer_signing_preparedness_guides_c1e494cf.mp4", "Latest", "/assets/pip_tsl_indo_trini.jpg", 34),
]

DEFAULT_CATEGORIES = [
    ("Latest", "Latest", 1, 1),
    ("Politics", "Politics", 2, 1),
    ("Sports", "Sports", 3, 1),
    ("Lifestyle", "Lifestyle", 4, 1),
    ("Business", "Business", 5, 1),
]

DEFAULT_COMMUNITY_NEWS = [
    (
        "comm-post-001", "SIMULATED", "Volunteer", "Arima",
        "Weekend Dry-Goods & Hot Meal Drive at Arima Town Hall",
        "Neighbours are pooling bottled water, baby supplies, and warm meals for foothill households affected by heavy showers.",
        "Local volunteers and church kitchens along Queen Street are coordinating a neighbour-to-neighbour supply table at the Arima Town Hall courtyard.\n\nDrop-offs are welcome from 8:00 AM to 3:00 PM. Certified TSL volunteers will be stationed at the main welcome desk all morning so Deaf residents can coordinate pickups or volunteer shifts comfortably.",
        "Arima Civic Volunteers", "Neighbourhood Group",
        "/assets/hero_flood.jpg", "Community relief supply gathering in Arima",
        "This Saturday • 8:00 AM – 3:00 PM", "TSL volunteers on site at welcome desk", 34, "PUBLISHED",
    ),
    (
        "comm-post-002", "SIMULATED", "Neighbourhood", "St. Augustine",
        "Saturday Harvest & Seed Swap at the Valley Community Garden",
        "Over 120 lbs of fresh pak choi, chive, and tomatoes were shared with senior residents — bring seedlings or jars to swap.",
        "The St. Augustine Growers Circle wrapped up its best wet-season harvest yet, packing produce baskets for 28 elderly households across Curepe and Tunapuna.\n\nThis Saturday morning, the garden gates open to everyone for a relaxed seed swap, composting tips for small yards, and freshly brewed lemongrass tea.",
        "St. Augustine Growers Circle", "Community Co-op",
        "/assets/story_trini_nature.jpg", "Lush community garden harvest in St. Augustine",
        "Sat 7:30 AM • Valley Rd Plot", "Step-free paved garden paths", 48, "PUBLISHED",
    ),
    (
        "comm-post-003", "SIMULATED", "Local Access", "Port of Spain",
        "Free TSL Coffee & Conversational Circle for Shopkeepers",
        "A welcoming evening meetup teaching everyday Trinidad & Tobago Sign Language greetings for market vendors and neighbours.",
        "Want to greet Deaf customers and neighbours with confidence? Join the T&T Deaf Youth Collective for an informal 60-minute conversational circle at the Woodford Square library annex.\n\nNo prior signing experience is needed — we cover everyday greetings, numbers, directions, and local food phrases over coffee and bake.",
        "T&T Deaf Youth Collective", "Community Circle",
        "/assets/story_edu.jpg", "Community TSL conversational workshop",
        "Thu 5:30 PM • Woodford Sq Annex", "Deaf-led session • Visual cards provided", 61, "PUBLISHED",
    ),
    (
        "comm-post-004", "SIMULATED", "Culture", "San Fernando",
        "Pan on the Promenade: Youth Steelband & Artisan Corner",
        "Six neighbourhood youth ensembles and local craft makers bring Sunday afternoon music and shaded seating to Harris Promenade.",
        "Come out and support young panists from Pleasantville, Marabella, and Cocoyea as they perform acoustic sets along Harris Promenade.\n\nLocal woodworkers, pepper-sauce makers, and crocheters will line the upper walkway, with shaded seating reserved near the bandstand and live visual song lyrics on screen.",
        "South Coast Arts Guild", "Civic Collective",
        "/assets/story_trini_nature.jpg", "Open-air community arts and steelpan showcase",
        "Sun 2:00 PM • Harris Promenade", "Visual lyric screen & priority seating", 52, "PUBLISHED",
    ),
    (
        "comm-post-005", "SIMULATED", "Local Notice", "Scarborough",
        "School-Run Footbridge & Trail Cleanup — Extra Gloves Welcome",
        "Residents are clearing mud and fallen branches from the recreation ground shortcut ahead of Monday morning classes.",
        "Heavy gusts left branches and slick mud along the pedestrian bridge linking the recreation ground to the primary school.\n\nA small crew of parents and trail stewards will meet at 9:00 AM Sunday with rakes and wheelbarrows. Bring sturdy boots if you can lend an hour — fresh coconut bake and water provided by Auntie Merle's bakery.",
        "Coastal Trail Stewards", "Resident Initiative",
        "/assets/story_cyclone.jpg", "Coastal neighbourhood footpath and bridge",
        "Sun 9:00 AM • Recreation Ground", "Visual map posted at gate", 27, "PUBLISHED",
    ),
]


DEFAULT_SYNC_MANIFESTS = {
    "3f9a1102-1122-4455-8899-abcdef010000": {
        "sign_language": "TSL",
        "cues": [
            {
                "cue_id": "C_001",
                "subject_start": 0.0, "subject_end": 2.0,
                "signer_start": 0.0, "signer_end": 2.0,
                "subject_caption": "A new school opens today in Trinidad and Tobago.",
                "signer_caption": "New Deaf school opens in Port of Spain today.",
                "signer_gloss": "NEW SCHOOL OPENS TODAY TRINIDAD TOBAGO",
                "sign_activity_score": 0.99,
                "provenance": "FASTER_WHISPER_TINY.EN + POSE_SYNC + DEAF_PANEL_VERIFIED",
                "signed_verified": True,
            },
            {
                "cue_id": "C_002",
                "subject_start": 2.0, "subject_end": 4.2,
                "signer_start": 2.0, "signer_end": 4.2,
                "subject_caption": "Teachers and students celebrate bilingual TSL learning in every classroom.",
                "signer_caption": "Teachers and children signing together in TSL classrooms.",
                "signer_gloss": "TEACHER STUDENT SIGN TSL TOGETHER CLASSROOM",
                "sign_activity_score": 0.94,
                "provenance": "WHISPER_VTT + POSE_SYNC + DEAF_PANEL_VERIFIED",
                "signed_verified": True,
            },
        ],
    },
    "3f9a1102-1122-4455-8899-abcdef010007": {
        "sign_language": "TSL",
        "cues": [
            {
                "cue_id": "C_001",
                "subject_start": 0.0, "subject_end": 2.0,
                "signer_start": 0.0, "signer_end": 2.1,
                "subject_caption": "Caribbean News: Officials greet the first cohort at the new Deaf campus.",
                "signer_caption": "Education leaders welcome students at the new Deaf school.",
                "signer_gloss": "CARIBBEAN LEADER WELCOME STUDENT NEW DEAF SCHOOL",
                "sign_activity_score": 0.92,
                "provenance": "WHISPER_VTT + POSE_SYNC + DEAF_PANEL_VERIFIED",
                "signed_verified": True,
            },
            {
                "cue_id": "C_002",
                "subject_start": 2.0, "subject_end": 4.2,
                "signer_start": 2.1, "signer_end": 4.2,
                "subject_caption": "Enrollment opens Monday for regional primary students across Trinidad & Tobago.",
                "signer_caption": "[Auto-Caption Pending Sign Verification]",
                "signer_gloss": "AWAITING_SIGN_VERIFY (Activity 0.14)",
                "sign_activity_score": 0.14,
                "provenance": "ASR_ONLY_UNSIGNED · Sign Activity 0.14 · Flagged for Deaf Panel",
                "signed_verified": False,
            },
        ],
    },
    "3f9a1102-1122-4455-8899-abcdef010001": {
        "sign_language": "TSL",
        "cues": [
            {
                "cue_id": "C_001",
                "subject_start": 0.0, "subject_end": 4.0,
                "signer_start": 0.0, "signer_end": 4.2,
                "subject_caption": "Severe flooding reported across North Trinidad and the East-West Corridor.",
                "signer_caption": "Heavy flood water rising in North Trinidad.",
                "signer_gloss": "NORTH-TRINIDAD FLOOD WATER RISE WARNING",
                "sign_activity_score": 0.95,
                "provenance": "WHISPER_VTT + POSE_SYNC + DEAF_PANEL_VERIFIED",
                "signed_verified": True,
            },
            {
                "cue_id": "C_002",
                "subject_start": 4.0, "subject_end": 12.0,
                "signer_start": 4.2, "signer_end": 12.0,
                "subject_caption": "Authorities urge residents in low-lying areas to move to higher ground immediately.",
                "signer_caption": "Move to high ground now. Do not cross floodwater.",
                "signer_gloss": "MOVE HIGH-GROUND NOW DO-NOT WALK DRIVE WATER",
                "sign_activity_score": 0.97,
                "provenance": "WHISPER_VTT + POSE_SYNC + DEAF_PANEL_VERIFIED",
                "signed_verified": True,
            },
        ],
    },
    "3f9a1102-1122-4455-8899-abcdef010002": {
        "sign_language": "TSL",
        "cues": [
            {
                "cue_id": "C_001",
                "subject_start": 0.0, "subject_end": 6.0,
                "signer_start": 0.0, "signer_end": 6.2,
                "subject_caption": "TTPS Special Operations delivers a live Maloney ZOSO security briefing.",
                "signer_caption": "Police security update live for Maloney community.",
                "signer_gloss": "POLICE SECURITY UPDATE LIVE MALONEY AREA",
                "sign_activity_score": 0.93,
                "provenance": "WHISPER_VTT + POSE_SYNC + DEAF_PANEL_VERIFIED",
                "signed_verified": True,
            },
        ],
    },
    "3f9a1102-1122-4455-8899-abcdef010003": {
        "sign_language": "TSL",
        "cues": [
            {
                "cue_id": "C_001",
                "subject_start": 0.0, "subject_end": 8.0,
                "signer_start": 0.0, "signer_end": 8.4,
                "subject_caption": "Parliamentary energy briefing outlines national electricity tariff protections.",
                "signer_caption": "Government explains electricity rate plan and consumer support.",
                "signer_gloss": "GOVERNMENT ELECTRICITY RATE PLAN PROTECT CITIZEN",
                "sign_activity_score": 0.91,
                "provenance": "WHISPER_VTT + POSE_SYNC + DEAF_PANEL_VERIFIED",
                "signed_verified": True,
            },
        ],
    },
    "3f9a1102-1122-4455-8899-abcdef010004": {
        "sign_language": "ASL",
        "cues": [
            {
                "cue_id": "C_001",
                "subject_start": 0.0, "subject_end": 8.0,
                "signer_start": 0.0, "signer_end": 7.6,
                "subject_caption": "TEN Studios signs a landmark accessible broadcast deal for Deaf audiences.",
                "signer_caption": "TEN Studios expands signed evening news across the Caribbean.",
                "signer_gloss": "TEN-STUDIOS SIGN DEAL EXPAND DEAF NEWS BROADCAST",
                "sign_activity_score": 0.94,
                "provenance": "WHISPER_VTT + POSE_SYNC + DEAF_PANEL_VERIFIED (ASL)",
                "signed_verified": True,
            },
        ],
    },
    "3f9a1102-1122-4455-8899-abcdef010005": {
        "sign_language": "TSL",
        "cues": [
            {
                "cue_id": "C_001",
                "subject_start": 0.0, "subject_end": 8.0,
                "signer_start": 0.0, "signer_end": 8.0,
                "subject_caption": "Ministry engineers complete arterial bridge safety checks ahead of weekend fixtures.",
                "signer_caption": "Bridge inspection finished safely before weekend games.",
                "signer_gloss": "ENGINEER CHECK BRIDGE SAFE BEFORE WEEKEND SPORTS",
                "sign_activity_score": 0.90,
                "provenance": "WHISPER_VTT + POSE_SYNC + DEAF_PANEL_VERIFIED",
                "signed_verified": True,
            },
        ],
    },
    "3f9a1102-1122-4455-8899-abcdef010006": {
        "sign_language": "TSL",
        "cues": [
            {
                "cue_id": "C_001",
                "subject_start": 0.0, "subject_end": 8.0,
                "signer_start": 0.0, "signer_end": 8.2,
                "subject_caption": "Accessible urban gardens and arts festivals unite neighbourhoods across T&T.",
                "signer_caption": "Community garden and arts festival bring neighbours together.",
                "signer_gloss": "COMMUNITY GARDEN ARTS FESTIVAL NEIGHBOUR TOGETHER",
                "sign_activity_score": 0.92,
                "provenance": "WHISPER_VTT + POSE_SYNC + DEAF_PANEL_VERIFIED",
                "signed_verified": True,
            },
        ],
    },
}


def _format_vtt_ts(sec: float) -> str:
    sec = max(0.0, float(sec))
    h = int(sec // 3600)
    m = int((sec % 3600) // 60)
    s = sec % 60
    return f"{h:02d}:{m:02d}:{s:06.3f}"


def _build_vtt_tracks(cues: list) -> tuple:
    subj_lines = ["WEBVTT", ""]
    sign_lines = ["WEBVTT", ""]
    for c in cues:
        cid = c.get("cue_id", "C_000")
        subj_lines.append(f"{cid}")
        subj_lines.append(f"{_format_vtt_ts(c.get('subject_start', 0))} --> {_format_vtt_ts(c.get('subject_end', 0))}")
        subj_lines.append(str(c.get("subject_caption") or ""))
        subj_lines.append("")

        sign_lines.append(f"{cid}")
        sign_lines.append(f"{_format_vtt_ts(c.get('signer_start', c.get('subject_start', 0)))} --> {_format_vtt_ts(c.get('signer_end', c.get('subject_end', 0)))}")
        sign_txt = str(c.get("signer_caption") or c.get("subject_caption") or "")
        gloss = str(c.get("signer_gloss") or "")
        sign_lines.append(f"{sign_txt}" + (f"\n[GLOSS] {gloss}" if gloss else ""))
        sign_lines.append("")
    return "\n".join(subj_lines), "\n".join(sign_lines)


def _upsert_sync_manifest(conn: sqlite3.Connection, story_id: str, sign_language: str, cues: list, actor: str = "system", role: str = "SYSTEM", mode: str = "SIMULATED", write_audit: bool = False) -> dict:
    norm_cues = []
    for idx, raw in enumerate(cues or [], 1):
        s0 = float(raw.get("subject_start", 0.0))
        s1 = max(s0 + 0.1, float(raw.get("subject_end", s0 + 2.0)))
        g0 = float(raw.get("signer_start", s0))
        g1 = max(g0 + 0.1, float(raw.get("signer_end", s1)))
        signed_ok = bool(raw.get("signed_verified", False))
        act_score = round(float(raw.get("sign_activity_score", 0.9 if signed_ok else 0.0)), 3)
        prov = str(raw.get("provenance") or ("WHISPER_VTT + POSE_SYNC + DEAF_PANEL_VERIFIED" if signed_ok else f"ASR_ONLY_UNSIGNED · Sign Activity {act_score:.2f} · Flagged for Deaf Panel"))
        norm_cues.append({
            "cue_id": str(raw.get("cue_id") or f"C_{idx:03d}"),
            "subject_start": round(s0, 3),
            "subject_end": round(s1, 3),
            "signer_start": round(g0, 3),
            "signer_end": round(g1, 3),
            "subject_caption": str(raw.get("subject_caption") or "").strip(),
            "signer_caption": str(raw.get("signer_caption") or "").strip(),
            "signer_gloss": str(raw.get("signer_gloss") or "").strip(),
            "sign_activity_score": act_score,
            "provenance": prov,
            "signed_verified": signed_ok,
        })
    total = len(norm_cues)
    signed_cnt = sum(1 for c in norm_cues if c["signed_verified"])
    unsigned_cnt = total - signed_cnt
    cap_cov = 100.0 if total > 0 else 0.0
    sign_cov = round((signed_cnt / total) * 100.0, 1) if total > 0 else 0.0
    if total == 0:
        gate_status = "BLOCKED_UNCAPTIONED"
    elif unsigned_cnt > 0:
        gate_status = "FLAGGED_PANEL_REVIEW"
    else:
        gate_status = "VERIFIED_STREAMABLE"
    now = utc_now()
    conn.execute(
        """INSERT INTO caption_sync_manifests (
               story_id, sign_language, gate_status, caption_coverage_pct,
               signed_cue_coverage_pct, unsigned_cue_count, cues_json, updated_at_utc
           ) VALUES (?,?,?,?,?,?,?,?)
           ON CONFLICT(story_id) DO UPDATE SET
               sign_language=excluded.sign_language,
               gate_status=excluded.gate_status,
               caption_coverage_pct=excluded.caption_coverage_pct,
               signed_cue_coverage_pct=excluded.signed_cue_coverage_pct,
               unsigned_cue_count=excluded.unsigned_cue_count,
               cues_json=excluded.cues_json,
               updated_at_utc=excluded.updated_at_utc""",
        (story_id, sign_language or "TSL", gate_status, cap_cov, sign_cov, unsigned_cnt, json.dumps(norm_cues), now),
    )
    for c in norm_cues:
        if not c["signed_verified"]:
            conn.execute(
                """INSERT INTO caption_panel_review_queue (
                       review_id, story_id, cue_id, sign_language, subject_caption,
                       signer_caption, signer_gloss, sign_activity_score, provenance,
                       status, flagged_at_utc
                   ) VALUES (?,?,?,?,?,?,?,?,?,'PENDING_PANEL_REVIEW',?)
                   ON CONFLICT(story_id, cue_id) DO UPDATE SET
                       sign_language=excluded.sign_language,
                       subject_caption=excluded.subject_caption,
                       signer_caption=excluded.signer_caption,
                       signer_gloss=excluded.signer_gloss,
                       sign_activity_score=excluded.sign_activity_score,
                       provenance=excluded.provenance,
                       status='PENDING_PANEL_REVIEW',
                       flagged_at_utc=excluded.flagged_at_utc""",
                (
                    f"rev-{story_id[-6:]}-{c['cue_id']}", story_id, c["cue_id"], sign_language or "TSL",
                    c["subject_caption"], c["signer_caption"], c["signer_gloss"],
                    c["sign_activity_score"], c["provenance"], now,
                ),
            )
        else:
            conn.execute(
                """UPDATE caption_panel_review_queue
                   SET status='APPROVED_SIGNED', reviewed_by=COALESCE(reviewed_by, ?), reviewed_at_utc=COALESCE(reviewed_at_utc, ?)
                   WHERE story_id=? AND cue_id=? AND status='PENDING_PANEL_REVIEW'""",
                (actor, now, story_id, c["cue_id"]),
            )
    if write_audit:
        append_audit(
            conn, "BC-7", mode, actor, role, "CAPTION_SYNC_MANIFEST_UPDATED", story_id,
            {"sign_language": sign_language, "gate_status": gate_status, "cues": total, "unsigned": unsigned_cnt},
        )
    vtt_subj, vtt_sign = _build_vtt_tracks(norm_cues)
    return {
        "story_id": story_id,
        "sign_language": sign_language or "TSL",
        "gate_status": gate_status,
        "caption_coverage_pct": cap_cov,
        "signed_cue_coverage_pct": sign_cov,
        "unsigned_cue_count": unsigned_cnt,
        "cues": norm_cues,
        "vtt_subject": vtt_subj,
        "vtt_signer": vtt_sign,
        "updated_at_utc": now,
    }


def _load_sync_manifest_map(conn: sqlite3.Connection) -> dict:
    rows = conn.execute("SELECT * FROM caption_sync_manifests").fetchall()
    out = {}
    for r in rows:
        try:
            cues = json.loads(r["cues_json"] or "[]")
        except Exception:
            cues = []
        out[r["story_id"]] = {
            "story_id": r["story_id"],
            "sign_language": r["sign_language"],
            "gate_status": r["gate_status"],
            "caption_coverage_pct": r["caption_coverage_pct"],
            "signed_cue_coverage_pct": r["signed_cue_coverage_pct"],
            "unsigned_cue_count": r["unsigned_cue_count"],
            "cues": cues,
            "updated_at_utc": r["updated_at_utc"],
        }
    return out


def _ensure_migrations(conn: sqlite3.Connection) -> None:
    al_cols = {r["name"] for r in conn.execute("PRAGMA table_info(alerts)").fetchall()}
    if "category_icon" not in al_cols:
        conn.execute("ALTER TABLE alerts ADD COLUMN category_icon TEXT NOT NULL DEFAULT 'flood'")
    if "linked_story_id" not in al_cols:
        conn.execute("ALTER TABLE alerts ADD COLUMN linked_story_id TEXT")
    cols = {r["name"] for r in conn.execute("PRAGMA table_info(news_stories)").fetchall()}
    if "video_clip_url" not in cols:
        conn.execute("ALTER TABLE news_stories ADD COLUMN video_clip_url TEXT")
    if "is_live_stream" not in cols:
        conn.execute("ALTER TABLE news_stories ADD COLUMN is_live_stream INTEGER NOT NULL DEFAULT 0")
    # Ensure cms_media_catalog supports ALERT_SIGN_VIDEO in existing DBs
    row_sql = conn.execute("SELECT sql FROM sqlite_master WHERE type='table' AND name='cms_media_catalog'").fetchone()
    if row_sql and "ALERT_SIGN_VIDEO" not in (row_sql["sql"] or ""):
        conn.execute("DROP TABLE cms_media_catalog")
        conn.execute(
            """CREATE TABLE cms_media_catalog (
                media_id TEXT PRIMARY KEY,
                title TEXT NOT NULL,
                media_role TEXT NOT NULL CHECK (media_role IN ('NEWS_VIDEO', 'TSL_SIGN_VIDEO', 'ALERT_SIGN_VIDEO', 'POSTER_IMAGE')),
                stream_slug TEXT NOT NULL,
                stream_url TEXT NOT NULL,
                default_category TEXT NOT NULL DEFAULT 'Latest',
                suggested_poster TEXT NOT NULL DEFAULT '/assets/story_studio_anchor.jpg',
                duration_sec INTEGER NOT NULL DEFAULT 60
            )"""
        )
    if conn.execute("SELECT COUNT(*) AS c FROM cms_categories").fetchone()["c"] == 0:
        conn.executemany("INSERT INTO cms_categories VALUES (?,?,?,?)", DEFAULT_CATEGORIES)
    if conn.execute("SELECT COUNT(*) AS c FROM cms_alert_panel_config").fetchone()["c"] == 0:
        conn.execute(
            """INSERT INTO cms_alert_panel_config
               (config_key, default_video_url, linked_story_mode, linked_story_id, sos_button_label, close_button_label)
               VALUES ('default', '/v1/media/stream/signer_demonstrating_flood_safet_dd26218e.mp4', 'AUTO', NULL, 'Two-Way SOS (Screen B)', 'Close')"""
        )
    if conn.execute("SELECT COUNT(*) AS c FROM cms_alert_actions").fetchone()["c"] == 0:
        default_actions = [
            ("safety_actions", 1, "Safety Actions", "", "light", "safety_actions", "/assets/icons/safety_actions.svg", "/v1/media/stream/signing_severe_flooding_safety_a_e1d5408d.mp4", 1),
            ("i_am_safe", 2, "I Am Safe", "Notify Contacts", "safe_green", "i_am_safe", "/assets/icons/i_am_safe.svg", "/v1/media/stream/woman_signing_uplifting_news_story_028cf223.mp4", 1),
            ("emergency_kit", 3, "Emergency Kit", "", "light", "emergency_kit", "/assets/icons/emergency_kit.svg", "/v1/media/stream/person_signing_emergency_kit_ins_631f8013.mp4", 1),
            ("preparedness_guides", 4, "Preparedness Guides", "", "light", "preparedness_guides", "/assets/icons/preparedness_guides.svg", "/v1/media/stream/person_signing_preparedness_guides_56ac4744.mp4", 1),
        ]
        conn.executemany("INSERT INTO cms_alert_actions VALUES (?,?,?,?,?,?,?,?,?)", default_actions)
    for mid, title, role, slug, dcat, poster, dur in MEDIA_CATALOG_SEED:
        url = f"/v1/media/stream/{slug}"
        conn.execute(
            "INSERT OR IGNORE INTO cms_media_catalog VALUES (?,?,?,?,?,?,?,?)",
            (mid, title, role, slug, url, dcat, poster, dur),
        )
        if role == "TSL_SIGN_VIDEO":
            conn.execute(
                "INSERT OR IGNORE INTO tsl_sign_tracks VALUES (?, 'TSL', ?, ?, '/static/sample_captions.vtt', 'DEAF_PANEL_APPROVED')",
                (mid, f"ttaha-{mid}", url),
            )
    if conn.execute("SELECT COUNT(*) AS c FROM community_news").fetchone()["c"] == 0:
        for idx, row in enumerate(DEFAULT_COMMUNITY_NEWS):
            conn.execute(
                """INSERT OR IGNORE INTO community_news (
                       post_id, mode, topic_tag, parish, title, summary, body_markdown,
                       contributor_name, contributor_role, image_url, image_alt_text,
                       event_when, accessibility_note, interested_count, status, created_at_utc
                   ) VALUES (?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?)""",
                (*row, utc_now(-900 * (idx + 1))),
            )
    if conn.execute("SELECT COUNT(*) AS c FROM story_comments").fetchone()["c"] == 0:
        seed_sid = "3f9a1102-1122-4455-8899-abcdef010000"
        seed_rows = [
            ("cmt-seed-1", seed_sid, None, "Karen D.", "KD", "text", "Great to see more inclusive updates across Trinidad and Tobago! Having the interpreter side-by-side makes every detail clear.", "", 14.0, 24, 0, utc_now(-7200)),
            ("cmt-seed-2", seed_sid, None, "Marcus J.", "MJ", "signed_video", "Signed TTSL reply: Will there be more live-interpreted broadcasts for regional briefings too?", "/v1/media/stream/signer_demonstrating_flood_safet_dd26218e.mp4", 42.0, 12, 0, utc_now(-3600)),
            ("cmt-seed-3", seed_sid, "cmt-seed-2", "Shanna B.", "SB", "text", "The interpreter was clear and easy to follow. Well done!", "", None, 18, 0, utc_now(-2700)),
        ]
        for cr in seed_rows:
            conn.execute(
                """INSERT OR IGNORE INTO story_comments (
                       comment_id, story_id, parent_id, author_name, author_initials,
                       comment_type, body_text, signed_video_url, timestamp_sec,
                       likes_count, dislikes_count, created_utc
                   ) VALUES (?,?,?,?,?,?,?,?,?,?,?,?)""",
                cr,
            )


def seed_db(db_path: str) -> None:
    conn = get_conn(db_path)
    conn.executescript(SCHEMA_SQL)
    _ensure_migrations(conn)
    if conn.execute("SELECT COUNT(*) AS c FROM alerts").fetchone()["c"] == 0:
        now = utc_now()
        exp = utc_now(14400)
        conn.execute(
            """INSERT INTO alerts (
                   alert_id, mode, publish_seq, revision_seq, lifecycle_state, severity_tier, verified,
                   trust_tier, issuer_label, title, action_text, region, issued_at_utc, expires_at_utc,
                   category_icon, linked_story_id
               ) VALUES (?, 'SIMULATED', 1, 1, 'ACTIVE', 3, 1, 'TIER_1_OFFICIAL',
               'ODPM (Simulated PoC)', 'Flood Emergency - T3',
               'Move to higher ground immediately. Do NOT walk or drive through floodwaters.',
               'Heavy Rainfall - Regions 3, 4, 5', ?, ?, 'flood', NULL)""",
            ("8c1f2a10-7b12-4c9a-9a11-000000000001", now, exp),
        )
        conn.execute(
            """INSERT INTO tsl_sign_tracks VALUES
               ('tsl-tt-approved-001', 'TSL', 'ttaha-signer-01', '/assets/tsl_signer_sim.jpg', '/static/sample_captions.vtt', 'DEAF_PANEL_APPROVED')"""
        )
        conn.execute(
            """INSERT INTO tsl_sign_tracks VALUES
               ('tsl-tt-approved-indo-003', 'TSL', 'ttaha-signer-02', '/assets/pip_tsl_indo_trini.jpg', '/static/sample_captions.vtt', 'DEAF_PANEL_APPROVED')"""
        )
        conn.execute(
            """INSERT INTO tsl_sign_tracks VALUES
               ('tsl-tt-unvetted-002', 'TSL', 'draft-signer-02', NULL, '/static/sample_captions.vtt', 'DRAFT_UNVETTED')"""
        )
        stories = [
            (
                "3f9a1102-1122-4455-8899-abcdef010000", "SIMULATED", "Latest",
                "Port of Spain: New School Opens for Deaf Students",
                "Dedicated bilingual TSL & inclusive learning campus opens in Port of Spain",
                "Educators, families, and Deaf community advocates celebrated the opening of a new inclusive primary school campus in Port of Spain featuring native Trinidad & Tobago Sign Language instruction in every classroom.",
                "/assets/story_landing_school_pos.jpg", "Students and teacher signing at new Port of Spain school opening", 4, "tsl-landing-school-pos-sign", 1, 1, 1, 1, "PUBLISHED", 1, utc_now(-60),
                "/v1/media/stream/landing_school_pos_subject_f3d3b201.mp4", 1
            ),
            (
                "3f9a1102-1122-4455-8899-abcdef010007", "SIMULATED", "Latest",
                "Caribbean News: Inclusive Deaf School Welcomes Students",
                "Regional education leaders greet first cohort of Deaf & hard-of-hearing students",
                "Students in bright school uniforms welcomed education officials at the opening of the newly equipped Deaf school campus, expanding accessible primary education across the region.",
                "/assets/story_landing_school_carib.jpg", "Official greeting students at new Deaf school entrance", 4, "tsl-landing-school-carib-sign", 1, 2, 1, 0, "PUBLISHED", 1, utc_now(-120),
                "/v1/media/stream/landing_school_carib_subject_1a49188c.mp4", 1
            ),
            (
                "3f9a1102-1122-4455-8899-abcdef010001", "SIMULATED", "Latest",
                "Severe Flooding in North Trinidad",
                "Authorities urge residents to move to higher ground",
                "Heavy rainfall across the Northern Range has caused flash flooding along the East-West Corridor.\n\nResidents in low-lying communities near Arima and Arouca should monitor verified Echo Alert updates, avoid flooded roadways, and ensure household emergency kits are accessible.",
                "/assets/hero_flood.jpg", "Layer C clean view of flooded street in North Trinidad", 42, "tsl-stream-news-broadcast", 1, 3, 1, 1, "PUBLISHED", 1, utc_now(-300),
                "/v1/media/stream/flooded_suburban_street_rising_w_acd54f5d.mp4", 1
            ),
            (
                "3f9a1102-1122-4455-8899-abcdef010002", "SIMULATED", "Politics",
                "Maloney ZOSO Security Brief — Signed Live",
                "TTPS Special Operations deployment update with real-time signing",
                "A live security Zone of Special Operations briefing covering Maloney and surrounding East-West communities with certified TSL broadcast interpretation.",
                "/assets/story_zoso_breaking.jpg", "TT News broadcast covering ZOSO deployment in Maloney", 58, "tsl-stream-interp-signing", 1, 4, 1, 1, "PUBLISHED", 1, utc_now(-600),
                "/v1/media/stream/anchor_signing_news_broadcast_video_4f67fc62.mp4", 1
            ),
            (
                "3f9a1102-1122-4455-8899-abcdef010003", "SIMULATED", "Politics",
                "Government Addresses National Electricity Tariff Framework",
                "Parliamentary energy briefing with full TSL & caption coverage",
                "Cabinet ministers and technical advisors outline grid resilience upgrades and utility consumer protections.",
                "/assets/story_studio_anchor.jpg", "Studio broadcast discussing national electricity infrastructure", 64, "tsl-stream-interp-translating", 0, 99, 0, 0, "PUBLISHED", 1, utc_now(-1100),
                "/v1/media/stream/government_discussing_electricit_752fd81b.mp4", 0
            ),
            (
                "3f9a1102-1122-4455-8899-abcdef010004", "SIMULATED", "Business",
                "TEN Studios Signs Landmark Accessible Broadcast Deal",
                "Multi-year commitment expands Deaf & HoH media programming",
                "TEN Studios partners with Caribbean Deaf advocacy groups to mandate native sign interpretation across prime evening broadcasts.",
                "/assets/story_edu.jpg", "Indo-Trinidadian presenter signing news broadcast", 48, "tsl-stream-interp-news-report", 0, 99, 0, 0, "PUBLISHED", 1, utc_now(-1500),
                "/v1/media/stream/ten_studios_signs_landmark_deal_e2492689.mp4", 0
            ),
            (
                "3f9a1102-1122-4455-8899-abcdef010005", "SIMULATED", "Sports",
                "Coastal Storm & Stadium Access Bridge Inspection",
                "Ministry crews inspect arterial crossings ahead of weekend fixtures",
                "Civil engineers and emergency crews completed rapid structural checks on regional feeder bridges so sporting fans and buses can transit safely.",
                "/assets/story_cyclone.jpg", "Coastal storm system and bridge engineering assessment", 54, "tsl-stream-interp-report-a", 0, 99, 0, 0, "PUBLISHED", 1, utc_now(-1900),
                "/v1/media/stream/crews_inspecting_damaged_bridge_8f58720c.mp4", 0
            ),
            (
                "3f9a1102-1122-4455-8899-abcdef010006", "SIMULATED", "Lifestyle",
                "Arts Festival & Community Garden Bring Neighbours Together",
                "Accessible community spaces flourish from Port of Spain to San Fernando",
                "Volunteers, artists, and Deaf youth clubs launched weekend accessible urban gardens and open-air arts showcases.",
                "/assets/story_trini_nature.jpg", "Trinidad waterfall and lush community landscape", 52, "tsl-stream-interp-report-b", 0, 99, 0, 0, "PUBLISHED", 1, utc_now(-2400),
                "/v1/media/stream/community_garden_bringing_neighb_5fd09998.mp4", 0
            ),
        ]
        conn.executemany(
            """INSERT INTO news_stories VALUES (?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?)""",
            stories,
        )
        conn.execute("INSERT INTO user_preferences (user_id) VALUES ('demo-citizen-01')")
        append_audit(conn, "SYSTEM", "SIMULATED", "system", "SYSTEM", "ITERATION1_SEEDED", "iteration1", {"stories": len(stories)})
        conn.commit()
    else:
        # Migrate legacy category slugs / SVGs / streams into updated R3+ catalog
        conn.execute("INSERT OR IGNORE INTO tsl_sign_tracks VALUES ('tsl-tt-approved-indo-003', 'TSL', 'ttaha-signer-02', '/assets/pip_tsl_indo_trini.jpg', '/static/sample_captions.vtt', 'DEAF_PANEL_APPROVED')")
        conn.execute("UPDATE news_stories SET image_url='/assets/hero_flood.jpg', video_clip_url=COALESCE(video_clip_url, '/v1/media/stream/flooded_suburban_street_rising_w_acd54f5d.mp4'), is_live_stream=1 WHERE story_id='3f9a1102-1122-4455-8899-abcdef010001'")
        conn.execute("UPDATE news_stories SET image_url='/assets/story_cyclone.jpg', category_slug='Sports', is_live=0, is_breaking=0, is_live_stream=0 WHERE story_id='3f9a1102-1122-4455-8899-abcdef010002'")
        conn.execute("UPDATE news_stories SET image_url='/assets/story_edu.jpg', category_slug='Business', is_live=0, is_breaking=0, is_live_stream=0 WHERE story_id='3f9a1102-1122-4455-8899-abcdef010003'")
        conn.execute("UPDATE news_stories SET image_url='/assets/story_trini_nature.jpg', category_slug='Lifestyle', is_live=0, is_breaking=0, is_live_stream=0 WHERE story_id='3f9a1102-1122-4455-8899-abcdef010004'")
        extra_seed = [
            (
                "3f9a1102-1122-4455-8899-abcdef010002", "SIMULATED", "Politics",
                "Maloney ZOSO Security Brief — Signed Live",
                "TTPS Special Operations deployment update with real-time signing",
                "A live security Zone of Special Operations briefing covering Maloney and surrounding East-West communities with certified TSL broadcast interpretation.",
                "/assets/story_zoso_breaking.jpg", "TT News broadcast covering ZOSO deployment in Maloney", 58, "tsl-stream-woman-studio", 1, 2, 1, 1, "PUBLISHED", 1, utc_now(-600),
                "/v1/media/stream/anchor_signing_news_broadcast_video_4f67fc62.mp4", 1
            ),
            (
                "3f9a1102-1122-4455-8899-abcdef010005", "SIMULATED", "Sports",
                "Coastal Storm & Stadium Access Bridge Inspection",
                "Ministry crews inspect arterial crossings ahead of weekend fixtures",
                "Civil engineers and emergency crews completed rapid structural checks on regional feeder bridges.",
                "/assets/story_cyclone.jpg", "Coastal storm system and bridge engineering assessment", 54, "tsl-stream-damage", 0, 99, 0, 0, "PUBLISHED", 1, utc_now(-1900),
                "/v1/media/stream/crews_inspecting_damaged_bridge_8f58720c.mp4", 0
            ),
            (
                "3f9a1102-1122-4455-8899-abcdef010006", "SIMULATED", "Lifestyle",
                "Arts Festival & Community Garden Bring Neighbours Together",
                "Accessible community spaces flourish from Port of Spain to San Fernando",
                "Volunteers, artists, and Deaf youth clubs launched weekend accessible urban gardens.",
                "/assets/story_trini_nature.jpg", "Trinidad waterfall and lush community landscape", 52, "tsl-stream-woman-news", 0, 99, 0, 0, "PUBLISHED", 1, utc_now(-2400),
                "/v1/media/stream/community_garden_bringing_neighb_5fd09998.mp4", 0
            ),
        ]
        conn.executemany("INSERT OR IGNORE INTO news_stories VALUES (?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?)", extra_seed)
        conn.execute("UPDATE news_stories SET category_slug='Politics' WHERE category_slug='Local'")
        conn.execute("UPDATE news_stories SET category_slug='Latest' WHERE category_slug IN ('Weather', 'Caribbean', 'World')")
        # Ensure the two latest two-panel landing videos lead the carousel on existing DBs too
        landing_seed = [
            (
                "3f9a1102-1122-4455-8899-abcdef010000", "SIMULATED", "Latest",
                "Port of Spain: New School Opens for Deaf Students",
                "Dedicated bilingual TSL & inclusive learning campus opens in Port of Spain",
                "Educators, families, and Deaf community advocates celebrated the opening of a new inclusive primary school campus in Port of Spain featuring native Trinidad & Tobago Sign Language instruction in every classroom.",
                "/assets/story_landing_school_pos.jpg", "Students and teacher signing at new Port of Spain school opening", 4, "tsl-landing-school-pos-sign", 1, 1, 1, 1, "PUBLISHED", 1, utc_now(-60),
                "/v1/media/stream/landing_school_pos_subject_f3d3b201.mp4", 1
            ),
            (
                "3f9a1102-1122-4455-8899-abcdef010007", "SIMULATED", "Latest",
                "Caribbean News: Inclusive Deaf School Welcomes Students",
                "Regional education leaders greet first cohort of Deaf & hard-of-hearing students",
                "Students in bright school uniforms welcomed education officials at the opening of the newly equipped Deaf school campus, expanding accessible primary education across the region.",
                "/assets/story_landing_school_carib.jpg", "Official greeting students at new Deaf school entrance", 4, "tsl-landing-school-carib-sign", 1, 2, 1, 0, "PUBLISHED", 1, utc_now(-120),
                "/v1/media/stream/landing_school_carib_subject_1a49188c.mp4", 1
            ),
        ]
        conn.executemany("INSERT OR IGNORE INTO news_stories VALUES (?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?)", landing_seed)
        conn.execute("UPDATE news_stories SET is_lead_carousel=1, lead_rank=1, image_url='/assets/story_landing_school_pos.jpg', video_clip_url='/v1/media/stream/landing_school_pos_subject_f3d3b201.mp4', tsl_track_id='tsl-landing-school-pos-sign' WHERE story_id='3f9a1102-1122-4455-8899-abcdef010000'")
        conn.execute("UPDATE news_stories SET is_lead_carousel=1, lead_rank=2, image_url='/assets/story_landing_school_carib.jpg', video_clip_url='/v1/media/stream/landing_school_carib_subject_1a49188c.mp4', tsl_track_id='tsl-landing-school-carib-sign' WHERE story_id='3f9a1102-1122-4455-8899-abcdef010007'")
        conn.execute("UPDATE news_stories SET lead_rank=3 WHERE story_id='3f9a1102-1122-4455-8899-abcdef010001'")
        conn.execute("UPDATE news_stories SET lead_rank=4 WHERE story_id='3f9a1102-1122-4455-8899-abcdef010002'")
        # Assign newly ingested high-clarity TSL sign interpreter tracks to seeded stories on existing DBs
        for sid, tid in [
            ("3f9a1102-1122-4455-8899-abcdef010001", "tsl-stream-news-broadcast"),
            ("3f9a1102-1122-4455-8899-abcdef010002", "tsl-stream-interp-signing"),
            ("3f9a1102-1122-4455-8899-abcdef010003", "tsl-stream-interp-translating"),
            ("3f9a1102-1122-4455-8899-abcdef010004", "tsl-stream-interp-news-report"),
            ("3f9a1102-1122-4455-8899-abcdef010005", "tsl-stream-interp-report-a"),
            ("3f9a1102-1122-4455-8899-abcdef010006", "tsl-stream-interp-report-b"),
        ]:
            conn.execute("UPDATE news_stories SET tsl_track_id=? WHERE story_id=?", (tid, sid))
        conn.commit()
    for sid, mspec in DEFAULT_SYNC_MANIFESTS.items():
        if conn.execute("SELECT 1 FROM news_stories WHERE story_id=?", (sid,)).fetchone():
            if not conn.execute("SELECT 1 FROM caption_sync_manifests WHERE story_id=?", (sid,)).fetchone():
                _upsert_sync_manifest(conn, sid, mspec["sign_language"], mspec["cues"], write_audit=False)
    conn.commit()
    conn.close()


def issue_aneesa_session_token() -> str:
    import base64
    payload = json.dumps(
        {"sub": "aneesa", "scope": "mobile_preview_only", "exp": int(time.time()) + ANEESA_SESSION_TTL_SEC},
        separators=(",", ":"),
        sort_keys=True,
    )
    b64 = base64.urlsafe_b64encode(payload.encode("utf-8")).decode("ascii").rstrip("=")
    sig = hmac.new(ANEESA_SESSION_SECRET.encode("utf-8"), b64.encode("ascii"), hashlib.sha256).hexdigest()
    return f"{b64}.{sig}"


def verify_aneesa_session_cookie(cookie_header: str) -> bool:
    if not cookie_header:
        return False
    jar = SimpleCookie()
    try:
        jar.load(cookie_header)
    except Exception:
        return False
    morsel = jar.get(ANEESA_COOKIE_NAME)
    if not morsel or "." not in morsel.value:
        return False
    try:
        import base64
        b64, sig = morsel.value.split(".", 1)
        expected = hmac.new(ANEESA_SESSION_SECRET.encode("utf-8"), b64.encode("ascii"), hashlib.sha256).hexdigest()
        if not hmac.compare_digest(sig, expected):
            return False
        raw = base64.urlsafe_b64decode(b64 + "=" * (-len(b64) % 4)).decode("utf-8")
        claims = json.loads(raw)
        return (
            claims.get("sub") == "aneesa"
            and claims.get("scope") == "mobile_preview_only"
            and int(claims.get("exp", 0)) > int(time.time())
        )
    except Exception:
        return False


ANEESA_LOCK_HTML = """<!DOCTYPE html>
<html lang="en">
<head>
  <meta charset="UTF-8" />
  <meta name="viewport" content="width=device-width, initial-scale=1.0" />
  <meta name="robots" content="noindex, nofollow" />
  <title>Echo Alert — Private Mobile Preview</title>
  <style>
    * { box-sizing: border-box; }
    body {
      margin: 0;
      min-height: 100vh;
      display: flex;
      align-items: center;
      justify-content: center;
      padding: 20px;
      background: radial-gradient(circle at 50% 0%, #10253f 0%, #050d18 55%, #02060c 100%);
      color: #f8fafc;
      font-family: system-ui, -apple-system, Roboto, sans-serif;
    }
    .gate-card {
      width: 100%;
      max-width: 360px;
      background: rgba(13, 29, 49, 0.94);
      border: 1px solid rgba(147, 197, 253, 0.28);
      border-radius: 18px;
      padding: 26px 22px;
      box-shadow: 0 24px 60px rgba(0, 0, 0, 0.72);
      display: flex;
      flex-direction: column;
      gap: 14px;
    }
    .gate-head {
      display: flex;
      align-items: center;
      gap: 12px;
    }
    .gate-mark {
      width: 40px;
      height: 40px;
      object-fit: contain;
    }
    .gate-head h1 {
      margin: 0;
      font-size: 1.08rem;
      font-weight: 900;
      letter-spacing: -0.02em;
    }
    .gate-head p {
      margin: 2px 0 0;
      font-size: 0.78rem;
      color: #94a3b8;
    }
    .gate-label {
      display: flex;
      flex-direction: column;
      gap: 6px;
      font-size: 0.78rem;
      font-weight: 700;
      color: #cbd5e1;
    }
    .gate-input {
      width: 100%;
      padding: 11px 12px;
      border-radius: 10px;
      border: 1px solid rgba(147, 197, 253, 0.32);
      background: #071321;
      color: #ffffff;
      font-size: 0.95rem;
      outline: none;
    }
    .gate-input:focus {
      border-color: #38bdf8;
      box-shadow: 0 0 0 2px rgba(56, 189, 248, 0.22);
    }
    .gate-btn {
      width: 100%;
      min-height: 44px;
      border: none;
      border-radius: 10px;
      background: linear-gradient(180deg, #0ea5e9 0%, #0369a1 100%);
      color: #ffffff;
      font-size: 0.9rem;
      font-weight: 800;
      cursor: pointer;
    }
    .gate-btn:disabled { opacity: 0.6; cursor: wait; }
    .gate-err {
      min-height: 18px;
      font-size: 0.78rem;
      font-weight: 700;
      color: #fca5a5;
    }
  </style>
</head>
<body>
  <form class="gate-card" id="gateForm" autocomplete="off">
    <div class="gate-head">
      <img class="gate-mark" src="./assets/inclusave_mark.png" alt="Echo Alert" onerror="this.style.display='none'" />
      <div>
        <h1>Echo Alert Mobile Preview</h1>
        <p>Private access for Aneesa</p>
      </div>
    </div>
    <label class="gate-label">
      Access Password
      <input id="gatePass" class="gate-input" type="password" placeholder="Enter password..." autofocus required />
    </label>
    <div id="gateErr" class="gate-err" role="alert"></div>
    <button type="submit" id="gateBtn" class="gate-btn">Open Mobile Preview</button>
  </form>
  <script>
    const ECHO_BASE = window.location.pathname.startsWith("/echo-alert") ? "/echo-alert" : "";
    const form = document.getElementById("gateForm");
    const passEl = document.getElementById("gatePass");
    const errEl = document.getElementById("gateErr");
    const btn = document.getElementById("gateBtn");
    form.addEventListener("submit", async (e) => {
      e.preventDefault();
      errEl.textContent = "";
      btn.disabled = true;
      try {
        const res = await fetch(`${ECHO_BASE}/v1/aneesa/unlock`, {
          method: "POST",
          headers: { "Content-Type": "application/json" },
          body: JSON.stringify({ password: passEl.value }),
        });
        const data = await res.json();
        if (!res.ok) {
          errEl.textContent = data.detail || "Incorrect password";
          passEl.select();
          btn.disabled = false;
          return;
        }
        window.location.reload();
      } catch (_) {
        errEl.textContent = "Unable to verify password. Please try again.";
        btn.disabled = false;
      }
    });
  </script>
</body>
</html>
"""

ANEESA_PREVIEW_HTML = """<!DOCTYPE html>
<html lang="en">
<head>
  <meta charset="UTF-8" />
  <meta name="viewport" content="width=device-width, initial-scale=1.0" />
  <meta name="robots" content="noindex, nofollow" />
  <title>Echo Alert × Inclusave — Mobile Preview</title>
  <link rel="stylesheet" href="./styles.css?v=20261222n" />
</head>
<body class="desktop-workbench embedded-clean aneesa-locked">
  <button type="button" id="aneesa-lock-btn" class="aneesa-lock-btn" title="Lock preview">Lock</button>
  <main class="emu-stage">
    <div class="stage-orient-bar" role="group" aria-label="Portrait and Landscape Orientation Toggle">
      <button type="button" class="stage-orient-btn active" data-orient-btn="portrait" onclick="setEmulatorOrientation('portrait')">&#128241; Portrait</button>
      <button type="button" class="stage-orient-btn" data-orient-btn="landscape" onclick="setEmulatorOrientation('landscape')">&#128250; Landscape (A12m)</button>
      <button type="button" class="stage-rotate-btn" id="btn-stage-rotate" onclick="toggleEmulatorOrientation()" title="Switch between Portrait and Landscape">&#8635; Rotate</button>
    </div>
    <div id="phone-frame" class="phone-bezel w360">
      <div class="sys-bar">
        <span>10:24</span>
        <span class="sys-sim-chip">DEMO</span>
        <span>&#9679;&#9679;&#9679; 92%</span>
      </div>
      <div id="app-viewport" class="app-viewport"></div>
      <div id="nav-pull-handle" class="nav-pull-handle hidden" title="Swipe upward to show navigation bar" aria-label="Swipe upward to pull bottom navigation bar into view">
        <span class="pull-pill"></span>
        <span class="pull-hint">Swipe up for Menu</span>
      </div>
      <button type="button" id="land-nav-edge-pill" class="land-nav-edge-pill hidden" aria-label="Show navigation bar" title="Tap or swipe up for navigation bar">
        <span></span>
      </button>
      <nav id="bottom-nav" class="bottom-nav" aria-label="Primary Bottom Navigation">
        <button type="button" class="bnav-item active" data-tab="Home">
          <span class="bnav-ico" aria-hidden="true">
            <svg class="ico-solid" viewBox="0 0 28 28" width="29" height="29" fill="none"><path d="M4.5 12.6L14 4.5l9.5 8.1v10.2a1.7 1.7 0 0 1-1.7 1.7h-4.7v-6.2a1.2 1.2 0 0 0-1.2-1.2h-3.8a1.2 1.2 0 0 0-1.2 1.2v6.2H6.2a1.7 1.7 0 0 1-1.7-1.7V12.6z" fill="#FFFFFF"/></svg>
            <svg class="ico-outline" viewBox="0 0 28 28" width="29" height="29" fill="none"><path d="M4.8 12.6L14 4.8l9.2 7.8v9.9a1.6 1.6 0 0 1-1.6 1.6h-4.6v-6a1.1 1.1 0 0 0-1.1-1.1h-3.8a1.1 1.1 0 0 0-1.1 1.1v6H6.4a1.6 1.6 0 0 1-1.6-1.6v-9.9z" stroke="#E6F1FF" stroke-width="2.1" stroke-linejoin="round"/></svg>
          </span>
          <span>Home</span>
        </button>
        <button type="button" class="bnav-item" data-tab="Alerts">
          <span class="bnav-ico" aria-hidden="true">
            <svg viewBox="0 0 28 28" width="29" height="29" fill="none">
              <circle cx="14" cy="12" r="2.1" fill="#FFFFFF"/>
              <path d="M14 14.5l-3.6 9.5M14 14.5l3.6 9.5M11.6 20.5h4.8" stroke="#E6F1FF" stroke-width="2" stroke-linecap="round" stroke-linejoin="round"/>
              <path d="M9.6 8.3a6.2 6.2 0 0 0 0 7.4M18.4 8.3a6.2 6.2 0 0 1 0 7.4" stroke="#E6F1FF" stroke-width="2" stroke-linecap="round"/>
              <path d="M6.4 5.5a10.4 10.4 0 0 0 0 13M21.6 5.5a10.4 10.4 0 0 1 0 13" stroke="#E6F1FF" stroke-width="2" stroke-linecap="round"/>
            </svg>
            <span id="alert-nav-dot" class="nav-badge">1</span>
          </span>
          <span>Alerts</span>
        </button>
        <button type="button" class="bnav-item bnav-learn-item" data-tab="Learn" aria-label="Learn — P2 Contextual Learning">
          <span class="bnav-ico" aria-hidden="true">
            <svg viewBox="0 0 28 28" width="29" height="29" fill="none">
              <defs>
                <linearGradient id="learn-rect-grad" x1="2.5" y1="4" x2="25.5" y2="24" gradientUnits="userSpaceOnUse">
                  <stop offset="0%" stop-color="#38BDF8"/>
                  <stop offset="55%" stop-color="#818CF8"/>
                  <stop offset="100%" stop-color="#C084FC"/>
                </linearGradient>
              </defs>
              <rect x="2.6" y="4.2" width="22.8" height="19.6" rx="5" fill="none" stroke="url(#learn-rect-grad)" stroke-width="2"/>
              <path d="M14 9.2v9.6M14 9.2c-1.8-1-3.8-1.2-5.5-.5v8.8c1.7-.7 3.7-.5 5.5.5M14 9.2c1.8-1 3.8-1.2 5.5-.5v8.8c-1.7-.7-3.7-.5-5.5.5" stroke="#E6F1FF" stroke-width="1.65" stroke-linecap="round" stroke-linejoin="round"/>
            </svg>
          </span>
          <span class="bnav-learn-lbl">Learn</span>
        </button>
        <button type="button" class="bnav-item bnav-full-only bnav-sos-accent" data-tab="sos">
          <span class="bnav-ico" aria-hidden="true">
            <svg viewBox="0 0 28 28" width="26" height="26" fill="none">
              <path d="M14 4.5L24 22.5H4L14 4.5Z" stroke="#FCA5A5" stroke-width="2.1" stroke-linejoin="round"/>
              <path d="M14 11v5.5" stroke="#FCA5A5" stroke-width="2.2" stroke-linecap="round"/>
              <circle cx="14" cy="19.3" r="1.4" fill="#FCA5A5"/>
            </svg>
          </span>
          <span>SOS</span>
        </button>
        <button type="button" class="bnav-item bnav-full-only" data-tab="saved">
          <span class="bnav-ico" aria-hidden="true">
            <svg viewBox="0 0 28 28" width="26" height="26" fill="none">
              <path d="M7.5 4.8h13v18.6L14 18.8l-6.5 4.6V4.8z" stroke="#E6F1FF" stroke-width="2.1" stroke-linejoin="round"/>
            </svg>
            <span id="saved-nav-dot" class="nav-badge" style="display:none">0</span>
          </span>
          <span>Saved</span>
        </button>
        <button type="button" class="bnav-item bnav-full-only" data-tab="settings">
          <span class="bnav-ico" aria-hidden="true">
            <svg viewBox="0 0 28 28" width="26" height="26" fill="none">
              <circle cx="14" cy="14" r="3.6" stroke="#E6F1FF" stroke-width="2"/>
              <circle cx="14" cy="14" r="8.2" stroke="#E6F1FF" stroke-width="1.8" stroke-dasharray="3.2 2.4"/>
            </svg>
          </span>
          <span>Settings</span>
        </button>
        <button type="button" class="bnav-item bnav-compact-only" id="btn-hamburger" aria-label="More destinations menu">
          <span class="bnav-ico" aria-hidden="true">
            <svg viewBox="0 0 28 28" width="29" height="29" fill="none">
              <path d="M5.5 8.5h17M5.5 14h17M5.5 19.5h17" stroke="#E6F1FF" stroke-width="2.2" stroke-linecap="round"/>
            </svg>
          </span>
          <span>Menu</span>
        </button>
      </nav>
      <div id="hamburger-sheet" class="modal-sheet hidden" role="dialog" aria-modal="true" aria-label="Menu">
        <div class="sheet-card">
          <div class="sheet-head">
            <strong>Menu</strong>
            <button type="button" id="btn-close-sheet" class="icon-close" aria-label="Close menu">&times;</button>
          </div>
          <button type="button" class="sheet-row sheet-row-sos" data-route="sos">
            <span class="sheet-ico" aria-hidden="true"><svg viewBox="0 0 24 24" width="20" height="20" fill="none"><path d="M12 3.8L21 19.8H3L12 3.8Z" stroke="#FCA5A5" stroke-width="1.9" stroke-linejoin="round"/><path d="M12 9.6v4.6" stroke="#FCA5A5" stroke-width="2" stroke-linecap="round"/><circle cx="12" cy="16.9" r="1.15" fill="#FCA5A5"/></svg></span>
            <span class="sheet-lbl">SOS</span>
          </button>
          <button type="button" class="sheet-row" data-route="Watch">
            <span class="sheet-ico" aria-hidden="true"><svg viewBox="0 0 24 24" width="20" height="20" fill="none"><rect x="3" y="5" width="18" height="14" rx="3.8" stroke="#E6F1FF" stroke-width="1.85"/><path d="M10.2 9l5.2 3-5.2 3V9z" fill="#E6F1FF"/></svg></span>
            <span class="sheet-lbl">Watch</span>
          </button>
          <button type="button" class="sheet-row" data-route="categories">
            <span class="sheet-ico" aria-hidden="true"><svg viewBox="0 0 24 24" width="20" height="20" fill="none"><rect x="3.5" y="3.5" width="7" height="7" rx="1.6" stroke="#E6F1FF" stroke-width="1.8"/><rect x="13.5" y="3.5" width="7" height="7" rx="1.6" stroke="#E6F1FF" stroke-width="1.8"/><rect x="3.5" y="13.5" width="7" height="7" rx="1.6" stroke="#E6F1FF" stroke-width="1.8"/><rect x="13.5" y="13.5" width="7" height="7" rx="1.6" stroke="#E6F1FF" stroke-width="1.8"/></svg></span>
            <span class="sheet-lbl">Categories</span>
          </button>
          <button type="button" class="sheet-row" data-route="saved">
            <span class="sheet-ico" aria-hidden="true"><svg viewBox="0 0 24 24" width="20" height="20" fill="none"><path d="M6.5 4h11v16l-5.5-3.8L6.5 20V4z" stroke="#E6F1FF" stroke-width="1.85" stroke-linejoin="round"/></svg></span>
            <span class="sheet-lbl">Saved</span>
            <span id="saved-cnt" class="sheet-count">0</span>
          </button>
          <button type="button" class="sheet-row" data-route="you">
            <span class="sheet-ico" aria-hidden="true"><svg viewBox="0 0 24 24" width="20" height="20" fill="none"><circle cx="12" cy="5.5" r="2" stroke="#E6F1FF" stroke-width="1.8"/><path d="M5.5 9.5h13M12 9.5v5.2m0 0-3 5.3m3-5.3 3 5.3" stroke="#E6F1FF" stroke-width="1.85" stroke-linecap="round" stroke-linejoin="round"/></svg></span>
            <span class="sheet-lbl">Accessibility</span>
          </button>
          <button type="button" class="sheet-row" data-route="settings">
            <span class="sheet-ico" aria-hidden="true"><svg viewBox="0 0 24 24" width="20" height="20" fill="none"><circle cx="12" cy="12" r="3" stroke="#E6F1FF" stroke-width="1.8"/><path d="M12 4.2v2.1M12 17.7v2.1M4.2 12h2.1M17.7 12h2.1M6.5 6.5l1.5 1.5M16 16l1.5 1.5M17.5 6.5 16 8M8 16l-1.5 1.5" stroke="#E6F1FF" stroke-width="1.8" stroke-linecap="round"/></svg></span>
            <span class="sheet-lbl">Settings</span>
          </button>
        </div>
      </div>
      <div id="utility-sheet" class="modal-sheet hidden" role="dialog" aria-modal="true" aria-label="Accessibility Quick Settings">
        <div id="utility-sheet-body" class="sheet-card"></div>
      </div>
    </div>
  </main>
  <script src="./emulator.js?v=20261223e"></script>
  <script>
    const lockBtn = document.getElementById("aneesa-lock-btn");
    if (lockBtn) {
      lockBtn.addEventListener("click", async () => {
        await fetch(echoUrl("/v1/aneesa/lock"), { method: "POST" });
        window.location.reload();
      });
    }
  </script>
</body>
</html>
"""


ALERTS_HUB_LEARN_STORIES = {
    "alerts-learn-weather": {
        "story_id": "alerts-learn-weather",
        "mode": "SIMULATED",
        "category_slug": "Weather",
        "headline": "Weather Briefing (TSL): Understanding Rainfall & Flood Warnings",
        "summary": "What does a heavy rainfall warning mean? Learn TSL signs for rain, floodwater, wind, and moving to higher ground.",
        "body_markdown": "Heavy rainfall alerts warn of rising water in low-lying parishes. Watch the TSL interpreter demonstrate key weather and safety signs.",
        "image_url": "/assets/alerts/ah_weather_tsl_presenter.jpg",
        "image_alt_text": "TSL interpreter presenting weather briefing",
        "duration_sec": 12,
        "tsl_track_id": "tsl-alerts-weather",
        "tsl_status": "DEAF_PANEL_APPROVED",
        "stream_url": "/v1/media/stream/signer_demonstrating_flood_safet_dd26218e.mp4",
        "video_clip_url": "/v1/media/stream/flooded_suburban_street_rising_w_acd54f5d.mp4",
        "captions_vtt_url": "/assets/sample_captions.vtt",
        "is_breaking": 1,
        "is_live": 1,
        "is_live_stream": 1,
        "show_live_badge": True,
        "sync_manifest": {
            "sign_language": "TSL",
            "gate_status": "VERIFIED_STREAMABLE",
            "cues": [
                {
                    "cue_id": "C_001",
                    "subject_start": 0.0,
                    "subject_end": 4.0,
                    "signer_start": 0.0,
                    "signer_end": 4.0,
                    "subject_caption": "Heavy rainfall warning: 90% chance of rain with 18 km/h east winds.",
                    "signer_caption": "Heavy rain coming today. Watch for rising flood water.",
                    "signer_gloss": "HEAVY RAIN WARNING TODAY FLOOD WATER RISE",
                    "sign_activity_score": 0.96,
                    "provenance": "DEAF_PANEL_VERIFIED",
                    "signed_verified": True,
                },
                {
                    "cue_id": "C_002",
                    "subject_start": 4.0,
                    "subject_end": 8.0,
                    "signer_start": 4.0,
                    "signer_end": 8.0,
                    "subject_caption": "Move to higher ground and avoid crossing flooded roads or drains.",
                    "signer_caption": "Move to high ground now. Do not walk or drive in water.",
                    "signer_gloss": "MOVE HIGH-GROUND NOW DO-NOT CROSS FLOOD ROAD",
                    "sign_activity_score": 0.95,
                    "provenance": "DEAF_PANEL_VERIFIED",
                    "signed_verified": True,
                },
            ],
        },
    },
    "alerts-learn-traffic": {
        "story_id": "alerts-learn-traffic",
        "mode": "SIMULATED",
        "category_slug": "Traffic",
        "headline": "Learn & Know: Reading Road & Traffic Signs (English & TSL)",
        "summary": "Understand Road Closure, Heavy Traffic, and Flooded Road warnings with English captions and TSL signs.",
        "body_markdown": "Learn the Trinidad & Tobago Sign Language vocabulary for road closures, detours, bridge inspections, and flooded bypasses.",
        "image_url": "/assets/story_cyclone.jpg",
        "image_alt_text": "Crews inspecting road and bridge access",
        "duration_sec": 10,
        "tsl_track_id": "tsl-alerts-traffic",
        "tsl_status": "DEAF_PANEL_APPROVED",
        "stream_url": "/v1/media/stream/sign_language_interpreter_report_1a49188c.mp4",
        "video_clip_url": "/v1/media/stream/crews_inspecting_damaged_bridge_8f58720c.mp4",
        "captions_vtt_url": "/assets/sample_captions.vtt",
        "is_breaking": 0,
        "is_live": 0,
        "is_live_stream": 0,
        "show_live_badge": False,
        "sync_manifest": {
            "sign_language": "TSL",
            "gate_status": "VERIFIED_STREAMABLE",
            "cues": [
                {
                    "cue_id": "C_001",
                    "subject_start": 0.0,
                    "subject_end": 4.0,
                    "signer_start": 0.0,
                    "signer_end": 4.0,
                    "subject_caption": "Confirmed road closure on Southern Main Road near Guapo.",
                    "signer_caption": "Road closed ahead near Guapo. Use another route.",
                    "signer_gloss": "ROAD CLOSED CONFIRMED GUAPO DETOUR OTHER ROUTE",
                    "sign_activity_score": 0.94,
                    "provenance": "DEAF_PANEL_VERIFIED",
                    "signed_verified": True,
                },
                {
                    "cue_id": "C_002",
                    "subject_start": 4.0,
                    "subject_end": 8.0,
                    "signer_start": 4.0,
                    "signer_end": 8.0,
                    "subject_caption": "Heavy traffic reported eastbound; flooded road verified near La Brea By-Pass.",
                    "signer_caption": "Heavy traffic slow. Water covers La Brea road.",
                    "signer_gloss": "TRAFFIC HEAVY SLOW WATER COVER LA-BREA ROAD",
                    "sign_activity_score": 0.93,
                    "provenance": "DEAF_PANEL_VERIFIED",
                    "signed_verified": True,
                },
            ],
        },
    },
    "alerts-learn-utilities": {
        "story_id": "alerts-learn-utilities",
        "mode": "SIMULATED",
        "category_slug": "Utilities",
        "headline": "Understand Utility Terms: Outage, Low Pressure & Service Restoration",
        "summary": "Plain-language & TSL guide to Electricity, Water, Telecommunications, and Public Service status terms.",
        "body_markdown": "Learn what Service Restored, Low Pressure, Minor Disruption, and Operating mean in TSL and plain English.",
        "image_url": "/assets/story_studio_anchor.jpg",
        "image_alt_text": "Public utility service briefing",
        "duration_sec": 10,
        "tsl_track_id": "tsl-alerts-utilities",
        "tsl_status": "DEAF_PANEL_APPROVED",
        "stream_url": "/v1/media/stream/sign_language_interpreter_translating_8d88f937.mp4",
        "video_clip_url": "/v1/media/stream/government_discussing_electricit_752fd81b.mp4",
        "captions_vtt_url": "/assets/sample_captions.vtt",
        "is_breaking": 0,
        "is_live": 0,
        "is_live_stream": 0,
        "show_live_badge": False,
        "sync_manifest": {
            "sign_language": "TSL",
            "gate_status": "VERIFIED_STREAMABLE",
            "cues": [
                {
                    "cue_id": "C_001",
                    "subject_start": 0.0,
                    "subject_end": 4.0,
                    "signer_start": 0.0,
                    "signer_end": 4.0,
                    "subject_caption": "Electricity service restored; water supply experiencing low pressure in Region 3.",
                    "signer_caption": "Power is back on. Water pressure is low in Region 3.",
                    "signer_gloss": "ELECTRICITY POWER BACK ON WATER PRESSURE LOW REGION-3",
                    "sign_activity_score": 0.94,
                    "provenance": "DEAF_PANEL_VERIFIED",
                    "signed_verified": True,
                },
                {
                    "cue_id": "C_002",
                    "subject_start": 4.0,
                    "subject_end": 8.0,
                    "signer_start": 4.0,
                    "signer_end": 8.0,
                    "subject_caption": "Telecommunications minor disruption: mobile data may be slow; service centres operating.",
                    "signer_caption": "Phone data slow right now. Public offices remain open.",
                    "signer_gloss": "PHONE INTERNET DATA SLOW PUBLIC OFFICE OPEN",
                    "sign_activity_score": 0.92,
                    "provenance": "DEAF_PANEL_VERIFIED",
                    "signed_verified": True,
                },
            ],
        },
    },
}


def _build_p2_learning_pack(story: dict, manifest: dict | None) -> dict:
    sid = story.get("story_id") or ""
    sign_lang = (manifest or {}).get("sign_language") or "TSL"
    cues = list((manifest or {}).get("cues") or [])
    if not cues:
        cues = [{
            "cue_id": "C_001",
            "subject_start": 0.0,
            "subject_end": float(story.get("duration_sec") or 12.0),
            "signer_start": 0.0,
            "signer_end": float(story.get("duration_sec") or 12.0),
            "subject_caption": story.get("headline") or "",
            "signer_caption": story.get("summary") or story.get("headline") or "",
            "signer_gloss": " ".join(re.findall(r"[A-Za-z0-9]+", (story.get("headline") or "").upper())[:8]),
            "sign_activity_score": 0.92,
            "provenance": f"{sign_lang}_VERIFIED",
            "signed_verified": True,
        }]

    is_pos_school = (sid == "3f9a1102-1122-4455-8899-abcdef010000") or ("school opens for deaf" in (story.get("headline") or "").lower())

    def _kw_for_cue(cue_idx: int, cue: dict) -> list[dict]:
        s0 = float(cue.get("signer_start", cue.get("subject_start", 0.0)) or 0.0)
        s1 = max(s0 + 0.4, float(cue.get("signer_end", cue.get("subject_end", 2.0)) or 2.0))
        span = s1 - s0
        if is_pos_school and cue_idx == 0:
            return [
                {
                    "word": "new",
                    "gloss": "NEW",
                    "poster": "/assets/p2/kw_new.png",
                    "start": round(s0, 2),
                    "end": round(s0 + span * 0.28, 2),
                    "meaning": "Recently opened or newly built (dominant curved hand scoops across non-dominant palm).",
                    "english_note": "Adjective modifying 'school' — placed right before the noun in TSL here.",
                    "handshape": "Curved-B hand sweeping upward from open palm",
                },
                {
                    "word": "school",
                    "gloss": "SCHOOL",
                    "poster": "/assets/p2/kw_school.png",
                    "start": round(s0 + span * 0.24, 2),
                    "end": round(s0 + span * 0.54, 2),
                    "meaning": "Place of learning (two flat open hands clap lightly twice).",
                    "english_note": "Core subject noun of the breaking announcement.",
                    "handshape": "Flat B-hands clapping twice at chest level",
                },
                {
                    "word": "Deaf",
                    "gloss": "DEAF",
                    "poster": "/assets/p2/kw_deaf.png",
                    "start": round(s0 + span * 0.48, 2),
                    "end": round(s0 + span * 0.78, 2),
                    "meaning": "Deaf community & cultural identity (index finger touches ear then cheek/chin).",
                    "english_note": "Capitalized 'Deaf' honors Deaf linguistic and cultural identity.",
                    "handshape": "1-hand touching near ear, moving smoothly to lower cheek",
                },
                {
                    "word": "open",
                    "gloss": "OPEN",
                    "poster": "/assets/p2/kw_open.png",
                    "start": round(s0 + span * 0.72, 2),
                    "end": round(s1, 2),
                    "meaning": "Officially opens its doors (both B-hands start touching and swing outward like doors).",
                    "english_note": "Action verb anchored to the present announcement ('has opened').",
                    "handshape": "Paired flat B-hands parting outward symmetrically",
                },
            ]
        stop = {"THE", "AND", "FOR", "WITH", "THAT", "THIS", "FROM", "INTO", "ARE", "HAS", "HAVE", "IN", "ON", "OF", "TO", "A", "AN", "AT", "BY"}
        gloss_tokens = [w for w in re.findall(r"[A-Za-z0-9-]+", cue.get("signer_gloss") or "") if w.upper() not in stop]
        subj_tokens = [w for w in re.findall(r"[A-Za-z0-9-]+", cue.get("subject_caption") or "") if w.upper() not in stop]
        picks = []
        for tok in (subj_tokens + gloss_tokens):
            clean = tok.strip("-")
            if len(clean) >= 3 and clean.lower() not in [p.lower() for p in picks]:
                picks.append(clean)
            if len(picks) >= 4:
                break
        while len(picks) < 4:
            picks.append(["sign", "news", "learn", "today"][len(picks)])
        posters = ["/assets/p2/kw_new.png", "/assets/p2/kw_school.png", "/assets/p2/kw_deaf.png", "/assets/p2/kw_open.png"]
        out_kw = []
        for idx, word in enumerate(picks[:4]):
            w_s = round(s0 + (span * idx / 4.0), 2)
            w_e = round(s0 + (span * (idx + 1) / 4.0), 2)
            out_kw.append({
                "word": word if word.lower() == "deaf" else word.lower(),
                "gloss": word.upper(),
                "poster": posters[idx % len(posters)],
                "start": w_s,
                "end": max(w_s + 0.35, w_e),
                "meaning": f"Key signed concept '{word}' inside this {sign_lang} news segment.",
                "english_note": f"Corresponds to '{word}' in the coinciding closed-caption cue.",
                "handshape": f"{sign_lang} contextual lexical sign (watch 0.7x Study Sign mode)",
            })
        return out_kw

    segments = []
    for idx, c in enumerate(cues):
        meaning_txt = (
            "The signer is explaining that a new school for Deaf students has opened."
            if (is_pos_school and idx == 0)
            else (
                "The signer describes teachers and Deaf students celebrating bilingual TSL learning across every classroom."
                if (is_pos_school and idx == 1)
                else f"The signer is explaining: {c.get('signer_caption') or c.get('subject_caption') or story.get('summary') or ''}"
            )
        )
        segments.append({
            "cue_id": c.get("cue_id") or f"C_{idx+1:03d}",
            "index": idx,
            "subject_start": float(c.get("subject_start") or 0.0),
            "subject_end": float(c.get("subject_end") or 2.0),
            "signer_start": float(c.get("signer_start") or 0.0),
            "signer_end": float(c.get("signer_end") or 2.0),
            "signed_verified": bool(c.get("signed_verified", True)),
            "provenance": c.get("provenance") or f"{sign_lang}_VERIFIED",
            "sign_activity_score": float(c.get("sign_activity_score") or 0.95),
            "meaning_title": "What does this mean?",
            "meaning_text": meaning_txt,
            "english_caption": c.get("subject_caption") or story.get("headline") or "",
            "english_plain": c.get("signer_caption") or c.get("subject_caption") or "",
            "tsl_gloss": c.get("signer_gloss") or "",
            "tsl_grammar_note": (
                f"{sign_lang} Topic-Comment structure: establishes the subject clearly before the action verb, paired with affirmative facial grammar."
                if c.get("signed_verified", True)
                else "Flagged for Deaf Panel review: low signer activity detected — verify handshape & mouthing before publishing."
            ),
            "cultural_note": (
                "Trinidad & Tobago Sign Language (TSL) uses distinct local lexical signs and expressive non-manual markers (eyebrow raise & head nod) for announcements."
                if sign_lang == "TSL"
                else f"{sign_lang} regional signing conventions apply; toggle Study Sign (0.7x) to inspect palm orientation and facial grammar."
            ),
            "preview_poster": "/assets/p2/meaning_signer_poster.png",
            "keywords": _kw_for_cue(idx, c),
        })

    return {
        "story_id": sid,
        "sign_language": sign_lang,
        "gate_status": (manifest or {}).get("gate_status") or "VERIFIED_STREAMABLE",
        "segment_count": len(segments),
        "segments": segments,
    }


import queue as _queue

class _EventBus:
    """In-memory pub/sub for live push: scoped by mode, capped, with a replay ring for reconnects."""
    MAX_SUBS = 500
    RING = 256

    def __init__(self):
        self._lock = threading.Lock()
        self._subs = {}  # queue -> mode
        self._seq = 0
        self._ring = collections.deque(maxlen=self.RING)  # (id, mode, type, payload)

    def current_seq(self) -> int:
        with self._lock:
            return self._seq

    def subscribe(self, mode: str, last_id: int = 0):
        """Returns a queue, or None when the connection cap is reached."""
        with self._lock:
            if len(self._subs) >= self.MAX_SUBS:
                return None
            q = _queue.Queue(maxsize=self.RING + 64)
            for eid, m, et, pl in self._ring:
                if eid > last_id and m == mode:
                    q.put_nowait((eid, et, pl))
            self._subs[q] = mode
            return q

    def alive(self, q) -> bool:
        with self._lock:
            return q in self._subs

    def unsubscribe(self, q) -> None:
        with self._lock:
            self._subs.pop(q, None)

    def publish(self, mode: str, event_type: str, payload: dict) -> int:
        with self._lock:
            self._seq += 1
            eid = self._seq
            self._ring.append((eid, mode, event_type, payload))
            targets = [q for q, m in self._subs.items() if m == mode]
        delivered = 0
        for q in targets:
            try:
                q.put_nowait((eid, event_type, payload))
                delivered += 1
            except _queue.Full:
                self.unsubscribe(q)  # slow client: drop it so it reconnects and replays via Last-Event-ID
        return delivered


SSE_EVENT_BUS = _EventBus()
MAX_BODY_BYTES = 2 * 1024 * 1024  # 2 MB request body guard

DEVICE_ROLES = ("DEVICE_CLIENT", "CITIZEN_USER")
STREAM_ROLES = DEVICE_ROLES + ("WRITER", "SIGN_PRODUCER", "CHIEF_EDITOR", "CMS_ADMIN", "CURATOR", "SUPERVISOR", "RESPONDER")
ANON_PROFILE_ID = "demo-citizen-01"  # seeded default-preferences row shown to signed-out visitors

SECURITY_HEADERS = (
    ("X-Content-Type-Options", "nosniff"),
    ("X-Frame-Options", "SAMEORIGIN"),
    ("Referrer-Policy", "strict-origin-when-cross-origin"),
    ("Permissions-Policy", "microphone=(self), camera=(self), geolocation=(self)"),
    ("Content-Security-Policy", (
        "default-src 'self'; script-src 'self' 'unsafe-inline'; "
        "style-src 'self' 'unsafe-inline' https://fonts.googleapis.com; "
        "font-src 'self' https://fonts.gstatic.com data:; "
        "img-src 'self' data: blob: https:; media-src 'self' blob: data:; "
        "connect-src 'self' http://127.0.0.1:* http://localhost:*; "
        "frame-ancestors 'self'; base-uri 'self'; object-src 'none'"
    )),
)


class RateLimiter:
    """Small in-process sliding-window limiter. Use Redis when running more than one process."""
    def __init__(self):
        self._hits = {}
        self._lock = threading.Lock()

    def allow(self, key, limit: int, per: float) -> bool:
        now = time.monotonic()
        with self._lock:
            hits = [t for t in self._hits.get(key, ()) if now - t < per]
            allowed = len(hits) < limit
            if allowed:
                hits.append(now)
            self._hits[key] = hits
            if len(self._hits) > 20000:
                stale = [k for k, v in self._hits.items() if not v or now - v[-1] > per][:5000]
                for k in stale:
                    self._hits.pop(k, None)
            return allowed


RATE = RateLimiter()

MAX_UPLOAD_BYTES = 1_400_000
MAX_UPLOAD_FILES = 300
_UPLOAD_RE = re.compile(r"data:video/(webm|mp4)((?:;[A-Za-z0-9=._,+ -]+)*);base64,([A-Za-z0-9+/=]+)")


class UploadError(Exception):
    def __init__(self, status: int, code: str, message: str):
        super().__init__(message)
        self.status = status
        self.code = code


def store_signed_video(vdata: str) -> str:
    """Validate a signed-video data URL and store it. Returns the public URL path."""
    m = _UPLOAD_RE.fullmatch(vdata)
    if not m:
        raise UploadError(400, "ERR_VALIDATION_FAILED", "Unsupported video upload")
    ext = m.group(1)
    try:
        blob = base64.b64decode(m.group(3), validate=True)
    except (binascii.Error, ValueError):
        raise UploadError(400, "ERR_VALIDATION_FAILED", "Video data is not valid base64")
    if len(blob) > MAX_UPLOAD_BYTES:
        raise UploadError(413, "ERR_TOO_LARGE", "Video is too large")
    magic_ok = blob[:4] == b"\x1a\x45\xdf\xa3" if ext == "webm" else blob[4:8] == b"ftyp"
    if not magic_ok:
        raise UploadError(400, "ERR_VALIDATION_FAILED", "File content does not match its declared type")
    up_dir = os.path.join(STATIC_DIR, "uploads", "signed_comments")
    os.makedirs(up_dir, exist_ok=True)
    if len(os.listdir(up_dir)) >= MAX_UPLOAD_FILES:
        raise UploadError(507, "ERR_QUOTA", "Upload storage is full")
    fname = "scmt-%s.%s" % (uuid.uuid4().hex[:16], ext)
    with open(os.path.join(up_dir, fname), "wb") as fh:
        fh.write(blob)
    return "/uploads/signed_comments/" + fname


def _default_remote_config() -> dict:
    return {
        "api_base_url": "",
        "stream_base_url": "",
        "tsl_stream_override": "",
        "poll_interval_sec": 8,
        "emergency_broadcast_msg": "",
        "ambient_listener_recommended": True,
        "feature_flags": {},
        "latest_version_code": 1,
        "min_version_code": 1,
        "apk_url": "",
        "apk_sha256": "",
        "release_notes": "",
        "updated_at": utc_now(),
        "updated_by": "system",
    }


def _load_remote_config(conn) -> dict:
    base = _default_remote_config()
    row = conn.execute("SELECT value_json, updated_at_utc, updated_by FROM remote_config WHERE config_key='global'").fetchone()
    if row:
        try:
            data = json.loads(row["value_json"])
            if isinstance(data, dict):
                base.update(data)
            base["updated_at"] = row["updated_at_utc"]
            base["updated_by"] = row["updated_by"]
            return base
        except Exception:
            pass
    return base


def _local_release_apk_info() -> dict:
    full = os.path.join(RELEASES_DIR, LATEST_APK_FILENAME)
    if not os.path.isfile(full):
        return {"available": False, "filename": LATEST_APK_FILENAME, "apk_url": "", "size_bytes": 0, "sha256": ""}
    h = hashlib.sha256()
    with open(full, "rb") as fh:
        while True:
            chunk = fh.read(65536)
            if not chunk:
                break
            h.update(chunk)
    st = os.stat(full)
    return {
        "available": True,
        "filename": LATEST_APK_FILENAME,
        "apk_url": "/v1/releases/latest.apk",
        "size_bytes": st.st_size,
        "sha256": h.hexdigest(),
        "modified_utc": datetime.fromtimestamp(st.st_mtime, tz=timezone.utc).isoformat().replace("+00:00", "Z"),
    }


def sign_payload_hmac(raw_bytes: bytes, mode: str = "SIMULATED") -> str:
    secret = MODE_SECRETS.get(mode)
    if secret is None:
        raise ValueError("ERR_MODE_MISMATCH")
    return hmac.new(secret.encode("utf-8"), raw_bytes, hashlib.sha256).hexdigest()


def issue_demo_token(actor_id: str, role: str, mode: str = "SIMULATED", ttl_sec: int = 86400) -> str:
    if mode == "LIVE_AUTHORIZED" and not LIVE_AUTHORIZED_ENABLED:
        raise PermissionError("ERR_LIVE_NOT_AUTHORIZED: External MOUs & Gate G0-G7 signoffs pending")
    if mode not in ALLOWED_MODES:
        raise ValueError("ERR_MODE_MISMATCH")
    exp_ts = int(time.time()) + max(300, int(ttl_sec))
    body = json.dumps({"sub": actor_id, "role": role, "mode": mode, "exp": exp_ts}, separators=(",", ":"), sort_keys=True)
    sig = hmac.new(MODE_SECRETS[mode].encode("utf-8"), body.encode("utf-8"), hashlib.sha256).hexdigest()
    import base64
    b64 = base64.urlsafe_b64encode(body.encode("utf-8")).decode("ascii").rstrip("=")
    return f"{mode}.{b64}.{sig}"


def verify_token_raw(token: str, allowed_roles: tuple | None = None, hdr_mode: str | None = None) -> dict:
    parts = token.strip().split(".")
    if len(parts) != 3:
        raise PermissionError("ERR_INVALID_TOKEN")
    mode, b64, sig = parts
    if mode == "LIVE_AUTHORIZED" and not LIVE_AUTHORIZED_ENABLED:
        raise PermissionError("ERR_LIVE_NOT_AUTHORIZED")
    if mode not in ALLOWED_MODES:
        raise PermissionError("ERR_MODE_MISMATCH")
    if hdr_mode and hdr_mode != mode:
        raise PermissionError(f"ERR_MODE_MISMATCH: header {hdr_mode} != token {mode}")
    import base64
    try:
        raw_body = base64.urlsafe_b64decode(b64 + "=" * (-len(b64) % 4)).decode("utf-8")
        exp_sig = hmac.new(MODE_SECRETS[mode].encode("utf-8"), raw_body.encode("utf-8"), hashlib.sha256).hexdigest()
        if not hmac.compare_digest(exp_sig, sig):
            raise PermissionError("ERR_INVALID_SIGNATURE")
        claims = json.loads(raw_body)
        if not isinstance(claims, dict):
            raise PermissionError("ERR_INVALID_TOKEN")
        if "exp" in claims and int(claims["exp"]) < int(time.time()):
            raise PermissionError("ERR_TOKEN_EXPIRED")
    except PermissionError:
        raise
    except Exception:
        raise PermissionError("ERR_INVALID_TOKEN")
    if allowed_roles is not None and claims.get("role") not in allowed_roles:
        raise PermissionError(f"ERR_INSUFFICIENT_SCOPE: role {claims.get('role')} denied")
    return claims


def verify_auth(headers, allowed_roles: tuple) -> dict:
    auth = headers.get("Authorization", "")
    if not auth.startswith("Bearer "):
        raise PermissionError("ERR_UNAUTHENTICATED: Missing Bearer token")
    return verify_token_raw(auth[7:], allowed_roles=allowed_roles, hdr_mode=headers.get("X-Echo-Mode"))


class Iteration1Server(ThreadingHTTPServer):
    daemon_threads = True
    allow_reuse_address = True

    def __init__(self, addr, HandlerClass, db_path: str = DEFAULT_DB):
        self.db_path = db_path
        seed_db(db_path)
        super().__init__(addr, HandlerClass)


class Iteration1Handler(BaseHTTPRequestHandler):
    protocol_version = "HTTP/1.1"

    def log_message(self, fmt, *args):
        pass

    def _security_headers(self) -> None:
        for k, v in SECURITY_HEADERS:
            self.send_header(k, v)

    def _optional_user_id(self):
        """Signed-in device/user id if a valid token was sent, else None (never raises)."""
        auth = self.headers.get("Authorization", "")
        if not auth.startswith("Bearer "):
            return None
        try:
            return str(verify_token_raw(auth[7:], allowed_roles=DEVICE_ROLES, hdr_mode=self.headers.get("X-Echo-Mode"))["sub"])
        except PermissionError:
            return None

    def _send_html(self, status: int, html: str, extra_headers: dict | None = None) -> None:
        raw = html.encode("utf-8")
        self.send_response(status)
        self.send_header("Content-Type", "text/html; charset=utf-8")
        self.send_header("Content-Length", str(len(raw)))
        self.send_header("Cache-Control", "no-store, no-cache, must-revalidate")
        self.send_header("X-Robots-Tag", "noindex, nofollow")
        self.send_header("X-Echo-Mode", "SIMULATED")
        for k, v in (extra_headers or {}).items():
            self.send_header(k, v)
        self._security_headers()
        self.end_headers()
        self.wfile.write(raw)

    def _send_json(self, status: int, body: dict, mode: str = "SIMULATED", extra_headers: dict | None = None) -> None:
        raw = json.dumps(body).encode("utf-8")
        self.send_response(status)
        self.send_header("Content-Type", "application/json; charset=utf-8")
        self.send_header("Content-Length", str(len(raw)))
        self.send_header("Cache-Control", "no-store")
        self.send_header("X-Echo-Mode", mode)
        self.send_header("X-Echo-Signature", sign_payload_hmac(raw, mode))
        for k, v in (extra_headers or {}).items():
            self.send_header(k, v)
        self._security_headers()
        self.end_headers()
        self.wfile.write(raw)

    def _send_err(self, status: int, code: str, detail: str, mode: str = "SIMULATED") -> None:
        self._send_json(status, {"error_code": code, "detail": detail, "retryable": status >= 500, "mode": mode}, mode=mode)

    def _read_json(self):
        try:
            ln = int(self.headers.get("Content-Length", "0"))
        except ValueError:
            raise ValueError("Invalid Content-Length")
        if ln < 0 or ln > MAX_BODY_BYTES:
            raise ValueError("Payload size invalid or exceeds 2MB limit")
        raw = self.rfile.read(ln) if ln > 0 else b"{}"
        try:
            data = json.loads(raw.decode("utf-8"))
        except (UnicodeDecodeError, json.JSONDecodeError) as exc:
            raise ValueError(f"Malformed JSON body: {exc}")
        if not isinstance(data, dict):
            raise ValueError("JSON body must be an object")
        return data, raw

    def _serve_static(self, req_path: str) -> None:
        if req_path in ("", "/"):
            rel = "index.html"
        elif req_path == "/studio":
            rel = "studio.html"
        elif req_path in ("/p2", "/p2/"):
            rel = "p2.html"
        elif req_path in ("/alerts-hub", "/alerts-hub/"):
            rel = "alerts_hub.html"
        elif req_path in ("/ttsl-sprites", "/ttsl-sprites/"):
            rel = "ttsl_sprites.html"
        elif req_path in ("/simulator", "/simulator/"):
            rel = "simulator.html"
        elif req_path.endswith("/echo_auth.js"):
            rel = "echo_auth.js"
        else:
            rel = os.path.normpath(req_path).lstrip("\\/")
        # Case-insensitive block on direct raw MP4 download (Windows-safe)
        if rel.replace("\\", "/").lower().startswith("assets/streams/"):
            return self._send_err(403, "ERR_DIRECT_DOWNLOAD_DISABLED", "Use /v1/media/stream/<slug> for protected inline streaming")
        static_root = os.path.realpath(STATIC_DIR)
        full = os.path.realpath(os.path.join(static_root, rel))
        try:
            in_root = os.path.commonpath([static_root, full]) == static_root
        except ValueError:
            in_root = False
        if not in_root or not os.path.isfile(full):
            return self._send_err(404, "ERR_NOT_FOUND", "Static asset not found")
        with open(full, "rb") as fh:
            data = fh.read()
        ctype, _ = mimetypes.guess_type(full)
        if full.lower().endswith(".svg"):
            ctype = "image/svg+xml"
        elif full.lower().endswith(".webmanifest"):
            ctype = "application/manifest+json"
        elif full.lower().endswith("sw.js"):
            ctype = "application/javascript; charset=utf-8"
        elif ctype and ctype.startswith("text/"):
            ctype = f"{ctype}; charset=utf-8"
        self.send_response(200)
        self.send_header("Content-Type", ctype or "application/octet-stream")
        if full.lower().endswith("sw.js"):
            self.send_header("Service-Worker-Allowed", "/")
            self.send_header("Cache-Control", "no-cache")
        self.send_header("Content-Length", str(len(data)))
        self.send_header("X-Echo-Mode", "SIMULATED")
        self._security_headers()
        self.end_headers()
        self.wfile.write(data)

    def _serve_scrub_frame(self, slug: str, t_sec: float, width: int = 320) -> None:
        width = max(120, min(int(width), 640))
        width -= width % 40
        t_sec = max(0.0, min(float(t_sec), 4 * 3600.0))
        safe_slug = os.path.basename(slug)
        if not safe_slug.endswith(".mp4"):
            return self._send_err(404, "ERR_NOT_FOUND", "Invalid stream identifier")
        full = os.path.join(STATIC_DIR, "assets", "streams", safe_slug)
        if not os.path.isfile(full):
            return self._send_err(404, "ERR_NOT_FOUND", "Stream not found")
        # 50ms bucket key so rapid drags hit cache instantly like Zoom's GOP keyframe cache
        bucket_ms = int(round(t_sec * 20.0)) * 50
        cache_key = (safe_slug, bucket_ms, width)
        with SCRUB_CACHE_LOCK:
            cached = SCRUB_FRAME_CACHE.get(cache_key)
        if cached is not None:
            self.send_response(200)
            self.send_header("Content-Type", "image/jpeg")
            self.send_header("Content-Length", str(len(cached)))
            self.send_header("Cache-Control", "public, max-age=3600")
            self.send_header("X-Scrub-Cache", "HIT")
            self._security_headers()
            self.end_headers()
            self.wfile.write(cached)
            return

        if not SCRUB_SEM.acquire(blocking=False):
            return self._send_err(503, "ERR_BUSY", "Frame decoder busy; try again")
        container = None
        try:
            import io
            import av
            container = av.open(full)
            stream = container.streams.video[0]
            dur_sec = float(stream.duration * stream.time_base) if stream.duration else 10.0
            target_t = min(max(0.0, t_sec), max(0.0, dur_sec - 0.04))
            if target_t > 0.05:
                container.seek(int(target_t / float(stream.time_base)), stream=stream)
            chosen = None
            for frame in container.decode(stream):
                pts_sec = float(frame.pts * stream.time_base) if frame.pts is not None else 0.0
                chosen = frame
                if pts_sec >= target_t - 0.04:
                    break
            if chosen is None:
                container.close()
                return self._send_err(404, "ERR_NO_FRAME", "No video frame at timestamp")
            im = chosen.to_image()
            im.thumbnail((width, width))
            buf = io.BytesIO()
            im.save(buf, format="JPEG", quality=76)
            jpg_bytes = buf.getvalue()
            container.close()
        except Exception:
            return self._send_err(500, "ERR_SCRUB_DECODE", "Could not decode frame")
        finally:
            if container is not None:
                try:
                    container.close()
                except Exception:
                    pass
            SCRUB_SEM.release()

        with SCRUB_CACHE_LOCK:
            if len(SCRUB_FRAME_CACHE) >= 360:
                SCRUB_FRAME_CACHE.pop(next(iter(SCRUB_FRAME_CACHE)))
            SCRUB_FRAME_CACHE[cache_key] = jpg_bytes

        self.send_response(200)
        self.send_header("Content-Type", "image/jpeg")
        self.send_header("Content-Length", str(len(jpg_bytes)))
        self.send_header("Cache-Control", "public, max-age=3600")
        self.send_header("X-Scrub-Cache", "MISS")
        self._security_headers()
        self.end_headers()
        self.wfile.write(jpg_bytes)

    def _serve_video_stream(self, slug: str, send_body: bool = True) -> None:
        safe_slug = os.path.basename(slug)
        if not safe_slug.endswith(".mp4"):
            return self._send_err(404, "ERR_NOT_FOUND", "Invalid stream identifier")
        full = os.path.join(STATIC_DIR, "assets", "streams", safe_slug)
        if not os.path.isfile(full):
            return self._send_err(404, "ERR_NOT_FOUND", "Stream not found")
        fsize = os.path.getsize(full)
        rng = self.headers.get("Range")
        start, end = 0, fsize - 1
        status = 200
        if rng and rng.startswith("bytes="):
            spec = rng[6:].strip()
            if "," in spec or "-" not in spec:
                return self._send_err(416, "ERR_INVALID_RANGE", "Single byte range required")
            parts = spec.split("-", 1)
            try:
                if parts[0] == "" and parts[1]:
                    # RFC 9110 suffix-byte-range-spec (e.g. bytes=-500)
                    suffix = int(parts[1])
                    start = max(0, fsize - suffix)
                    end = fsize - 1
                else:
                    start = int(parts[0]) if parts[0] else 0
                    end = int(parts[1]) if parts[1] else fsize - 1
            except ValueError:
                return self._send_err(416, "ERR_INVALID_RANGE", "Malformed byte range")
            end = min(end, fsize - 1)
            if start < 0 or start >= fsize or start > end:
                self.send_response(416)
                self.send_header("Content-Range", f"bytes */{fsize}")
                self.send_header("Content-Length", "0")
                self._security_headers()
                self.end_headers()
                return
            status = 206
        length = (end - start) + 1
        self.send_response(status)
        self.send_header("Content-Type", "video/mp4")
        self.send_header("Accept-Ranges", "bytes")
        self.send_header("Content-Disposition", "inline")
        self.send_header("Cache-Control", "no-store, private")
        if status == 206:
            self.send_header("Content-Range", f"bytes {start}-{end}/{fsize}")
        self.send_header("Content-Length", str(length))
        self._security_headers()
        self.end_headers()
        if not send_body:
            return
        try:
            with open(full, "rb") as fh:
                fh.seek(start)
                rem = length
                while rem > 0:
                    buf = fh.read(min(65536, rem))
                    if not buf:
                        break
                    self.wfile.write(buf)
                    rem -= len(buf)
        except (BrokenPipeError, ConnectionResetError, ConnectionAbortedError):
            pass

    def _serve_release_apk(self, send_body: bool = True) -> None:
        full = os.path.join(RELEASES_DIR, LATEST_APK_FILENAME)
        if not os.path.isfile(full):
            return self._send_err(404, "ERR_NOT_FOUND", "No release APK published yet")
        info = _local_release_apk_info()
        self.send_response(200)
        self.send_header("Content-Type", "application/vnd.android.package-archive")
        self.send_header("Content-Disposition", f'attachment; filename="{LATEST_APK_FILENAME}"')
        self.send_header("Content-Length", str(info["size_bytes"]))
        self.send_header("X-Apk-Sha256", info["sha256"])
        self.send_header("Cache-Control", "no-store, private")
        self._security_headers()
        self.end_headers()
        if not send_body:
            return
        try:
            with open(full, "rb") as fh:
                while True:
                    buf = fh.read(65536)
                    if not buf:
                        break
                    self.wfile.write(buf)
        except (BrokenPipeError, ConnectionResetError, ConnectionAbortedError):
            pass

    def do_HEAD(self):
        parsed = urlparse(self.path)
        m_stream = re.fullmatch(r"/v1/media/stream/([^/]+)", parsed.path)
        if m_stream:
            return self._serve_video_stream(m_stream.group(1), send_body=False)
        if parsed.path == "/v1/releases/latest.apk":
            return self._serve_release_apk(send_body=False)
        self.send_response(200)
        self.send_header("Content-Length", "0")
        self._security_headers()
        self.end_headers()

    def _require(self, roles: tuple):
        try:
            return verify_auth(self.headers, roles)
        except PermissionError as exc:
            msg = str(exc)
            code = msg.split(":", 1)[0]
            st = 401 if code in ("ERR_UNAUTHENTICATED", "ERR_INVALID_TOKEN", "ERR_INVALID_SIGNATURE") else 403
            self._send_err(st, code, msg, self.headers.get("X-Echo-Mode") or "SIMULATED")
            return None

    def _mc_secret(self) -> str:
        return os.environ.get("MISSION_CONTROL_PASSWORD") or ANEESA_PREVIEW_PASSWORD

    def _issue_mc_token(self) -> str:
        exp = int(time.time()) + 43200
        payload = f"mc_admin|{exp}"
        sig = hmac.new(MODE_SECRETS["SIMULATED"].encode("utf-8"), payload.encode("utf-8"), hashlib.sha256).hexdigest()
        return f"{payload}|{sig}"

    def _mc_session_valid(self) -> bool:
        raw_cookie = self.headers.get("Cookie", "")
        tok = ""
        for part in raw_cookie.split(";"):
            k, _, v = part.strip().partition("=")
            if k == "inclusave_mc_session":
                tok = v.strip()
                break
        if not tok:
            return False
        parts = tok.split("|")
        if len(parts) != 3:
            return False
        role, exp_s, sig = parts
        try:
            if int(exp_s) < int(time.time()):
                return False
        except ValueError:
            return False
        expected = hmac.new(MODE_SECRETS["SIMULATED"].encode("utf-8"), f"{role}|{exp_s}".encode("utf-8"), hashlib.sha256).hexdigest()
        return hmac.compare_digest(sig, expected)

    def _mc_lock_html(self) -> str:
        return """<!DOCTYPE html><html lang="en"><head><meta charset="utf-8"/><meta name="viewport" content="width=device-width,initial-scale=1"/>
<title>Inclusave Mission Control — Sign In</title>
<style>
  body{margin:0;min-height:100vh;display:flex;align-items:center;justify-content:center;background:radial-gradient(circle at 50% 30%,#0c2038,#030712 70%);font-family:system-ui,-apple-system,sans-serif;color:#f8fafc}
  .card{width:min(380px,92vw);padding:28px 24px;border-radius:18px;background:rgba(11,16,27,.88);border:1px solid rgba(56,189,248,.35);box-shadow:0 24px 60px rgba(0,0,0,.6);text-align:center}
  .logo{width:230px;max-width:85%;height:auto;margin:0 auto 14px;display:block}
  p{font-size:13px;color:#94a3b8;margin:0 0 18px}
  input{width:100%;box-sizing:border-box;padding:12px 14px;border-radius:10px;border:1px solid #334155;background:#070d19;color:#fff;font-size:14px;margin-bottom:12px;outline:none}
  input:focus{border-color:#22d3ee}
  button{width:100%;padding:12px;border-radius:10px;border:0;background:linear-gradient(90deg,#059669,#0284c7);color:#fff;font-weight:700;font-size:14px;cursor:pointer}
  .err{color:#fca5a5;font-size:12px;min-height:18px;margin-top:10px}
</style></head><body><div class="card">
  <img class="logo" src="./assets/mc_icons/lockup_mission_control.png" alt="Inclusave Mission Control"/>
  <p>Authorized Operators Only · Self-Hosted Session Lock</p>
  <form id="f"><input id="pw" type="password" placeholder="Mission Control Password" autocomplete="current-password" required/>
  <button type="submit">Unlock Mission Control</button></form>
  <div id="err" class="err"></div>
</div><script>
document.getElementById('f').addEventListener('submit',async e=>{
  e.preventDefault();const err=document.getElementById('err');err.textContent='Verifying...';
  const r=await fetch('/api/mc/login',{method:'POST',headers:{'Content-Type':'application/json'},body:JSON.stringify({password:document.getElementById('pw').value})});
  const j=await r.json().catch(()=>({}));
  if(r.ok&&j.ok){location.replace('/mission_control.html');}else{err.textContent=j.detail||'Invalid password';}
});
</script></body></html>"""

    def do_GET(self):
        parsed = urlparse(self.path)
        path = parsed.path
        if path in ("/mission_control.html", "/mission_control", "/mc"):
            if not self._mc_session_valid():
                return self._send_html(200, self._mc_lock_html())
            return self._serve_static("/mission_control.html")
        if path == "/aneesa/":
            self.send_response(302)
            self.send_header("Location", "../aneesa")
            self._security_headers()
            self.end_headers()
            return
        if path == "/aneesa":
            if verify_aneesa_session_cookie(self.headers.get("Cookie", "")):
                return self._send_html(200, ANEESA_PREVIEW_HTML)
            return self._send_html(200, ANEESA_LOCK_HTML)
        if path == "/api/config":
            mc_cfg_path = os.path.join(os.path.dirname(os.path.abspath(__file__)), "mc_runtime_config.json")
            mc_cfg = {"media_cdn_base_url": os.environ.get("INCLUSAVE_CDN_BASE_URL", ""), "cdn_provider": "cloudflare_r2", "learn_enabled": False, "campaigns_enabled": False}
            if os.path.isfile(mc_cfg_path):
                try:
                    with open(mc_cfg_path, "r", encoding="utf-8") as fh:
                        mc_cfg.update(json.load(fh))
                except Exception:
                    pass
            return self._send_json(200, {
                "config_version": mc_cfg.get("config_version", "2027.01.01-r2"),
                "feature_flags": {
                    "learn_enabled": bool(mc_cfg.get("learn_enabled", False)),
                    "campaigns_enabled": bool(mc_cfg.get("campaigns_enabled", False)),
                    "ambient_cloud_classify_enabled": True,
                },
                "media_cdn": {
                    "provider": mc_cfg.get("cdn_provider", "cloudflare_r2"),
                    "base_url": str(mc_cfg.get("media_cdn_base_url", "") or "").strip().rstrip("/"),
                },
                "ambient_privacy": {
                    "mode": "on_device_first",
                    "retention_policy": "spectral_first_zero_retention",
                    "voice_stripping": True,
                    "max_clip_sec": 5,
                    "consent_resets_per_submission": True,
                },
            })
        if path == "/api/ttsl-sprites/db":
            with DB_LOCK, db(self.server.db_path) as conn:
                screens = [dict(r) for r in conn.execute("SELECT * FROM spritesheet_screens ORDER BY screen_id")]
                images = [dict(r) for r in conn.execute("SELECT * FROM spritesheet_images ORDER BY screen_id, sprite_id")]
                texts = [dict(r) for r in conn.execute("SELECT * FROM spritesheet_texts ORDER BY screen_id, text_id")]
                conn.close()
            return self._send_json(200, {"screens": screens, "images": images, "texts": texts})

        if not path.startswith("/v1/"):
            return self._serve_static(path)

        if path == "/v1/events/stream":
            qs = parse_qs(parsed.query)
            ticket = (qs.get("ticket", [""])[0] or "").strip()
            if ticket:
                try:
                    claims = verify_token_raw(ticket, allowed_roles=("SSE_TICKET",))
                except PermissionError as exc:
                    return self._send_err(401, "ERR_UNAUTHENTICATED", str(exc))
            else:
                claims = self._require(STREAM_ROLES)
                if not claims:
                    return
            raw_last = self.headers.get("Last-Event-ID") or (qs.get("last_event_id", [""])[0] or "")
            try:
                last_id = int(raw_last) if raw_last else SSE_EVENT_BUS.current_seq()
            except ValueError:
                last_id = SSE_EVENT_BUS.current_seq()
            q = SSE_EVENT_BUS.subscribe(claims["mode"], last_id)
            if q is None:
                return self._send_err(503, "ERR_BUSY", "Too many live connections", claims["mode"])
            self.send_response(200)
            self.send_header("Content-Type", "text/event-stream; charset=utf-8")
            self.send_header("Cache-Control", "no-cache")
            self.send_header("Connection", "keep-alive")
            self.send_header("X-Accel-Buffering", "no")
            self._security_headers()
            self.end_headers()
            try:
                self.wfile.write(f"retry: 3000\nevent: connected\ndata: {json.dumps({'server_now_utc': utc_now()})}\n\n".encode("utf-8"))
                self.wfile.flush()
                while SSE_EVENT_BUS.alive(q):
                    try:
                        eid, evt_type, payload = q.get(timeout=15.0)
                        self.wfile.write(f"id: {eid}\nevent: {evt_type}\ndata: {json.dumps(payload)}\n\n".encode("utf-8"))
                    except _queue.Empty:
                        self.wfile.write(b": keepalive\n\n")
                    self.wfile.flush()
            except (BrokenPipeError, ConnectionResetError, OSError):
                pass
            finally:
                SSE_EVENT_BUS.unsubscribe(q)
            return

        if path == "/v1/config/remote":
            with DB_LOCK, db(self.server.db_path) as conn:
                cfg = _load_remote_config(conn)
                conn.close()
            return self._send_json(200, cfg)

        if path == "/v1/releases/info":
            return self._send_json(200, _local_release_apk_info())

        if path == "/v1/releases/latest.apk":
            return self._serve_release_apk(send_body=True)

        if path == "/v1/devices":
            claims = self._require(("CHIEF_EDITOR", "CMS_ADMIN", "CURATOR", "SUPERVISOR"))
            if not claims:
                return
            with DB_LOCK, db(self.server.db_path) as conn:
                rows = conn.execute("SELECT device_id, platform, app_version, parish, last_seen_utc, created_at_utc FROM registered_devices ORDER BY last_seen_utc DESC LIMIT 200").fetchall()
                conn.close()
            return self._send_json(200, {"count": len(rows), "items": [dict(r) for r in rows]}, mode=claims["mode"])

        m_stream = re.fullmatch(r"/v1/media/stream/([^/]+)", path)
        if m_stream:
            return self._serve_video_stream(m_stream.group(1))

        m_scrub = re.fullmatch(r"/v1/media/scrub-frame/([^/]+)", path)
        if m_scrub:
            qs = parse_qs(parsed.query)
            try:
                t_sec = max(0.0, float(qs.get("t", ["0"])[0]))
            except ValueError:
                t_sec = 0.0
            try:
                width = min(480, max(120, int(qs.get("w", ["320"])[0])))
            except ValueError:
                width = 320
            return self._serve_scrub_frame(m_scrub.group(1), t_sec, width)

        m_sync = re.fullmatch(r"/v1/media/sync/([^/]+)", path)
        if m_sync:
            sid = m_sync.group(1)
            with DB_LOCK, db(self.server.db_path) as conn:
                row = conn.execute("SELECT * FROM caption_sync_manifests WHERE story_id=?", (sid,)).fetchone()
                conn.close()
            if not row:
                return self._send_err(404, "ERR_UNCAPTIONED_VIDEO", "No caption sync manifest exists for this video")
            cues = json.loads(row["cues_json"] or "[]")
            vtt_subj, vtt_sign = _build_vtt_tracks(cues)
            return self._send_json(200, {
                "story_id": sid,
                "sign_language": row["sign_language"],
                "gate_status": row["gate_status"],
                "caption_coverage_pct": row["caption_coverage_pct"],
                "signed_cue_coverage_pct": row["signed_cue_coverage_pct"],
                "unsigned_cue_count": row["unsigned_cue_count"],
                "cues": cues,
                "vtt_subject": vtt_subj,
                "vtt_signer": vtt_sign,
                "updated_at_utc": row["updated_at_utc"],
            })

        if path == "/v1/cms/panel-review":
            claims = self._require(("SIGN_PRODUCER", "CHIEF_EDITOR", "CMS_ADMIN"))
            if not claims:
                return
            with DB_LOCK, db(self.server.db_path) as conn:
                rows = conn.execute(
                    """SELECT q.*, s.headline, s.category_slug
                       FROM caption_panel_review_queue q
                       LEFT JOIN news_stories s ON q.story_id=s.story_id
                       ORDER BY CASE WHEN q.status='PENDING_PANEL_REVIEW' THEN 0 ELSE 1 END, q.flagged_at_utc DESC"""
                ).fetchall()
                conn.close()
            items = [dict(r) for r in rows]
            pending = sum(1 for x in items if x["status"] == "PENDING_PANEL_REVIEW")
            return self._send_json(200, {"items": items, "pending_count": pending})

        if path == "/v1/cms/media":
            claims = self._require(("WRITER", "SIGN_PRODUCER", "CHIEF_EDITOR", "CMS_ADMIN"))
            if not claims:
                return
            with DB_LOCK, db(self.server.db_path) as conn:
                media = [dict(r) for r in conn.execute("SELECT * FROM cms_media_catalog ORDER BY media_role, title").fetchall()]
                cats = [dict(r) for r in conn.execute("SELECT * FROM cms_categories WHERE visible=1 ORDER BY sort_order ASC").fetchall()]
                conn.close()
            return self._send_json(200, {"media": media, "categories": cats})

        if path == "/v1/cms/conditions":
            claims = self._require(("CHIEF_EDITOR", "CMS_ADMIN", "SUPERVISOR"))
            if not claims:
                return
            with DB_LOCK, db(self.server.db_path) as conn:
                ensure_conditions(conn)
                conn.commit()
                crow = [dict(r) for r in conn.execute("SELECT * FROM cms_conditions ORDER BY condition_key").fetchall()]
                conn.close()
            return self._send_json(200, {"conditions": crow})

        if path == "/v1/cms/categories":
            claims = self._require(("CHIEF_EDITOR", "CMS_ADMIN", "SUPERVISOR"))
            if not claims:
                return
            with DB_LOCK, db(self.server.db_path) as conn:
                cats = [dict(r) for r in conn.execute("SELECT * FROM cms_categories ORDER BY sort_order ASC").fetchall()]
                conn.close()
            return self._send_json(200, {"categories": cats})

        if path == "/v1/cms/alert-panel":
            claims = self._require(("CHIEF_EDITOR", "CMS_ADMIN", "SUPERVISOR"))
            if not claims:
                return
            with DB_LOCK, db(self.server.db_path) as conn:
                cfg = dict(conn.execute("SELECT * FROM cms_alert_panel_config WHERE config_key='default'").fetchone())
                acts = [dict(r) for r in conn.execute("SELECT * FROM cms_alert_actions ORDER BY sort_order ASC").fetchall()]
                pub_stories = [
                    {"story_id": r["story_id"], "headline": r["headline"], "category_slug": r["category_slug"], "is_breaking": r["is_breaking"]}
                    for r in conn.execute(
                        "SELECT story_id, headline, category_slug, is_breaking FROM news_stories WHERE lifecycle_state='PUBLISHED' ORDER BY is_breaking DESC, lead_rank ASC, published_at_utc DESC LIMIT 30"
                    ).fetchall()
                ]
                sign_vids = [
                    dict(r) for r in conn.execute(
                        "SELECT media_id, title, media_role, stream_url FROM cms_media_catalog WHERE media_role IN ('ALERT_SIGN_VIDEO','TSL_SIGN_VIDEO') ORDER BY media_role, title"
                    ).fetchall()
                ]
                active_al = conn.execute(
                    "SELECT alert_id, title, region, action_text, severity_tier, category_icon, linked_story_id FROM alerts WHERE lifecycle_state='ACTIVE' ORDER BY severity_tier DESC, publish_seq DESC LIMIT 1"
                ).fetchone()
                conn.close()
            return self._send_json(200, {
                "config": cfg,
                "actions": acts,
                "published_stories": pub_stories,
                "sign_videos": sign_vids,
                "active_alert": dict(active_al) if active_al else None,
            })

        if path == "/v1/wrapper/home":
            qs = parse_qs(parsed.query)
            cat = qs.get("category", ["Latest"])[0]
            mode = self.headers.get("X-Echo-Mode") or "SIMULATED"
            if mode == "LIVE_AUTHORIZED" and not LIVE_AUTHORIZED_ENABLED:
                return self._send_err(403, "ERR_LIVE_NOT_AUTHORIZED", "LIVE_AUTHORIZED disabled in Iteration 1 PoC", mode)
            with DB_LOCK, db(self.server.db_path) as conn:
                now_utc = utc_now()
                expired_rows = conn.execute(
                    "SELECT alert_id, revision_seq FROM alerts WHERE mode=? AND lifecycle_state='ACTIVE' AND expires_at_utc <= ?",
                    (mode, now_utc),
                ).fetchall()
                for er in expired_rows:
                    new_rev = er["revision_seq"] + 1
                    conn.execute(
                        "UPDATE alerts SET lifecycle_state='EXPIRED', revision_seq=? WHERE alert_id=?",
                        (new_rev, er["alert_id"]),
                    )
                    append_audit(conn, "BC-2", mode, "system-ttl-enforcer", "SYSTEM", "ALERT_EXPIRED", er["alert_id"], {"expired_at": now_utc, "rev": new_rev})
                if expired_rows:
                    conn.commit()
                alert = conn.execute(
                    "SELECT * FROM alerts WHERE mode=? AND lifecycle_state='ACTIVE' AND verified=1 ORDER BY severity_tier DESC, publish_seq DESC LIMIT 1",
                    (mode,),
                ).fetchone()
                leads = conn.execute(
                    """SELECT s.*, t.comprehension_status AS tsl_status, t.stream_url, t.captions_vtt_url
                       FROM news_stories s LEFT JOIN tsl_sign_tracks t ON s.tsl_track_id=t.tsl_track_id
                       WHERE s.mode=? AND s.lifecycle_state='PUBLISHED' AND s.is_lead_carousel=1
                       ORDER BY s.lead_rank ASC, s.published_at_utc DESC LIMIT 5""",
                    (mode,),
                ).fetchall()
                if cat == "Latest":
                    stories = conn.execute(
                        """SELECT s.*, t.comprehension_status AS tsl_status, t.stream_url, t.captions_vtt_url
                           FROM news_stories s LEFT JOIN tsl_sign_tracks t ON s.tsl_track_id=t.tsl_track_id
                           WHERE s.mode=? AND s.lifecycle_state='PUBLISHED'
                           ORDER BY s.published_at_utc DESC LIMIT 20""",
                        (mode,),
                    ).fetchall()
                else:
                    stories = conn.execute(
                        """SELECT s.*, t.comprehension_status AS tsl_status, t.stream_url, t.captions_vtt_url
                           FROM news_stories s LEFT JOIN tsl_sign_tracks t ON s.tsl_track_id=t.tsl_track_id
                           WHERE s.mode=? AND s.lifecycle_state='PUBLISHED' AND s.category_slug=?
                           ORDER BY s.published_at_utc DESC LIMIT 20""",
                        (mode, cat),
                    ).fetchall()
                cat_rows = conn.execute(
                    "SELECT label FROM cms_categories WHERE visible=1 ORDER BY sort_order ASC"
                ).fetchall()
                cond_rows = [dict(r) for r in conn.execute("SELECT condition_key, label, detail, updated_utc FROM cms_conditions WHERE active=1 ORDER BY condition_key").fetchall()]
                panel_cfg_row = conn.execute("SELECT * FROM cms_alert_panel_config WHERE config_key='default'").fetchone()
                panel_actions_rows = conn.execute("SELECT * FROM cms_alert_actions WHERE visible=1 ORDER BY sort_order ASC").fetchall()
                _uid = self._optional_user_id()
                _prow = conn.execute("SELECT * FROM user_preferences WHERE user_id=?", (_uid or ANON_PROFILE_ID,)).fetchone()
                if _prow is None:
                    _prow = conn.execute("SELECT * FROM user_preferences WHERE user_id=?", (ANON_PROFILE_ID,)).fetchone()
                prefs = dict(_prow)
                saved_ids = [r["story_id"] for r in conn.execute("SELECT story_id FROM user_saved_stories WHERE user_id=?", (_uid,)).fetchall()] if _uid else []
                util_outages = conn.execute("SELECT COUNT(*) AS c FROM utility_notices WHERE mode=? AND status!='NORMAL'", (mode,)).fetchone()["c"]
                breaking_rows = conn.execute(
                    """SELECT s.*, t.comprehension_status AS tsl_status, t.stream_url, t.captions_vtt_url
                       FROM news_stories s LEFT JOIN tsl_sign_tracks t ON s.tsl_track_id=t.tsl_track_id
                       WHERE s.mode=? AND s.lifecycle_state='PUBLISHED'
                       ORDER BY s.is_breaking DESC, s.is_lead_carousel DESC, s.lead_rank ASC, s.published_at_utc DESC LIMIT 10""",
                    (mode,),
                ).fetchall()
                community_rows = conn.execute(
                    """SELECT * FROM community_news
                       WHERE mode=? AND status='PUBLISHED'
                       ORDER BY created_at_utc DESC LIMIT 20""",
                    (mode,),
                ).fetchall()
                sync_map = _load_sync_manifest_map(conn)
                panel_pending_cnt = conn.execute(
                    "SELECT COUNT(*) AS c FROM caption_panel_review_queue WHERE status='PENDING_PANEL_REVIEW'"
                ).fetchone()["c"]
                conn.close()
            notice_obj = None
            if alert:
                notice_obj = {
                    "id": alert["alert_id"], "tier": alert["severity_tier"], "title": alert["title"],
                    "action_text": alert["action_text"], "region": alert["region"], "verified": bool(alert["verified"]),
                    "mode": alert["mode"], "issuer_label": alert["issuer_label"],
                    "category_icon": alert["category_icon"] if "category_icon" in alert.keys() and alert["category_icon"] else "flood",
                    "linked_story_id": alert["linked_story_id"] if "linked_story_id" in alert.keys() else None,
                    "issued_at_utc": alert["issued_at_utc"], "expires_at_utc": alert["expires_at_utc"],
                    "last_synced_utc": utc_now(),
                }
            def _normalize_story_flags(rows):
                out = []
                for r in rows:
                    d = dict(r)
                    # LIVE invariant: LIVE badge only permissible on breaking news or real-time signed stream
                    is_live_perm = bool(d.get("is_breaking") or d.get("is_live_stream"))
                    d["is_live"] = 1 if is_live_perm else 0
                    d["show_live_badge"] = is_live_perm
                    d["sync_manifest"] = sync_map.get(d["story_id"])
                    out.append(d)
                return out

            norm_leads = _normalize_story_flags(leads)
            norm_stories = _normalize_story_flags(stories)
            norm_breaking = _normalize_story_flags(breaking_rows)
            shortcuts = []
            if notice_obj and notice_obj.get("verified"):
                shortcuts.append({
                    "key": "echo_alert", "label": "Echo Alert", "icon_url": "/assets/icons/siren.svg",
                    "tile_url": "/assets/ui_tile_red.png", "show_label": False,
                    "highlight": "ALERT_RED", "badge_count": 1,
                })
            shortcuts.extend([
                {
                    "key": "weather", "label": "Weather Updates", "icon_url": "/assets/icons/rain.svg",
                    "tile_url": "/assets/ui_tile_navy.png", "show_label": False,
                    "highlight": "DEFAULT", "badge_count": 0,
                },
                {
                    "key": "traffic", "label": "Traffic & Roads", "icon_url": "/assets/icons/car.svg",
                    "tile_url": "/assets/ui_tile_navy.png", "show_label": False,
                    "highlight": "DEFAULT", "badge_count": 0,
                },
                {
                    "key": "services", "label": "Services", "icon_url": "/assets/icons/lightning.svg",
                    "tile_url": "/assets/ui_tile_navy.png", "show_label": True,
                    "highlight": "DEFAULT", "badge_count": util_outages,
                },
                {
                    "key": "community", "label": "Community Reports", "icon_url": "/assets/icons/group.svg",
                    "tile_url": "/assets/ui_tile_navy.png", "show_label": False,
                    "highlight": "DEFAULT", "badge_count": 0,
                },
            ])
            banner_segments = {
                "amber_status": {
                    "visible": bool(notice_obj),
                    "caution_level": "EMERGENCY" if notice_obj else "CLEAR",
                    "icon_url": "/assets/ic_alert_triangle.png",
                    "summary": f"Tier {notice_obj['tier']} Telemetry Active" if notice_obj else "All-Clear Standby",
                },
                "red_alert": {
                    "visible": bool(notice_obj and notice_obj.get("verified")),
                    "title": notice_obj["title"] if notice_obj else None,
                    "region": notice_obj["region"] if notice_obj else None,
                    "category_icon": notice_obj["category_icon"] if notice_obj else "flood",
                    "verified": bool(notice_obj and notice_obj.get("verified")),
                    "tier": notice_obj["tier"] if notice_obj else 0,
                },
            }

            panel_cfg = dict(panel_cfg_row) if panel_cfg_row else {
                "default_video_url": "/v1/media/stream/signer_demonstrating_flood_safet_dd26218e.mp4",
                "linked_story_mode": "AUTO",
                "linked_story_id": None,
                "sos_button_label": "Two-Way SOS (Screen B)",
                "close_button_label": "Close",
            }
            link_mode = panel_cfg.get("linked_story_mode") or "AUTO"
            override_sid = (notice_obj.get("linked_story_id") if notice_obj else None) or panel_cfg.get("linked_story_id")
            if link_mode == "NONE" or override_sid == "NONE":
                alert_linked_stories = []
            elif override_sid:
                pinned = next((x for x in norm_breaking if x["story_id"] == override_sid), None)
                if pinned:
                    alert_linked_stories = [pinned] + [x for x in norm_breaking if x["story_id"] != override_sid][:4]
                else:
                    alert_linked_stories = norm_breaking[:5]
            else:
                # Auto-pick published breaking or lead news items for immediate display below alert banner
                breaking_first = [x for x in norm_breaking if x.get("is_breaking") or x.get("is_lead_carousel")]
                alert_linked_stories = breaking_first[:5]

            panel_actions = [
                {
                    "id": r["action_id"], "label": r["label"], "subtitle": r["subtitle"],
                    "variant": r["variant"], "icon_url": r["icon_url"], "video_url": r["video_url"],
                }
                for r in panel_actions_rows
            ]
            alert_panel = {
                "default_video_url": panel_cfg["default_video_url"],
                "linked_story_mode": link_mode,
                "linked_story_id": panel_cfg.get("linked_story_id"),
                "sos_button_label": panel_cfg.get("sos_button_label") or "Two-Way SOS (Screen B)",
                "close_button_label": panel_cfg.get("close_button_label") or "Close",
                "linked_story": alert_linked_stories[0] if alert_linked_stories else None,
                "linked_stories": alert_linked_stories,
                "actions": panel_actions,
            }

            categories_list = [r["label"] for r in cat_rows if r["label"].lower() != "weather"] or ["Latest", "Politics", "Sports", "Lifestyle", "Business"]
            return self._send_json(200, {
                "mode": mode, "server_now_utc": utc_now(), "edition": "TRINIDAD & TOBAGO",
                "categories": categories_list,
                "conditions": [
                    {"key": r["condition_key"], "label": r["label"], "detail": r["detail"], "active": 1, "updated_utc": r["updated_utc"]}
                    for r in cond_rows
                ],
                "panel_review_pending_count": panel_pending_cnt,
                "active_notice": notice_obj,
                "banner_segments": banner_segments,
                "alert_panel": alert_panel,
                "focus_dim_active": bool(notice_obj and notice_obj.get("verified") and notice_obj.get("tier", 0) >= 3),
                "lead_stories": norm_leads,
                "top_stories": norm_stories,
                "community_news": [dict(r) for r in community_rows],
                "shortcuts": shortcuts,
                "preferences": prefs,
                "saved_ids": saved_ids,
            }, mode=mode)

        m_story_cmts = re.fullmatch(r"/v1/wrapper/stories/([^/]+)/comments", path)
        if m_story_cmts:
            sid = m_story_cmts.group(1)
            with DB_LOCK, db(self.server.db_path) as conn:
                rows = conn.execute(
                    """SELECT * FROM story_comments WHERE story_id=?
                       ORDER BY CASE WHEN parent_id IS NULL THEN 0 ELSE 1 END, created_utc DESC""",
                    (sid,),
                ).fetchall()
                conn.close()
            items = [dict(r) for r in rows]
            return self._send_json(200, {"story_id": sid, "comments": items, "count": len(items)})

        m_story = re.fullmatch(r"/v1/wrapper/stories/([^/]+)", path)
        if m_story:
            sid = m_story.group(1)
            if sid in ALERTS_HUB_LEARN_STORIES:
                sd = dict(ALERTS_HUB_LEARN_STORIES[sid])
                sd["learning_pack"] = _build_p2_learning_pack(sd, sd.get("sync_manifest"))
                return self._send_json(200, sd, mode="SIMULATED")
            with DB_LOCK, db(self.server.db_path) as conn:
                row = conn.execute(
                    """SELECT s.*, t.comprehension_status AS tsl_status, t.stream_url, t.captions_vtt_url
                       FROM news_stories s LEFT JOIN tsl_sign_tracks t ON s.tsl_track_id=t.tsl_track_id
                       WHERE s.story_id=? AND s.lifecycle_state='PUBLISHED'""",
                    (sid,),
                ).fetchone()
                sync_map = _load_sync_manifest_map(conn) if row else {}
                sync_row = conn.execute("SELECT * FROM story_sync_settings WHERE story_id=?", (sid,)).fetchone() if row else None
                cmt_cnt = conn.execute("SELECT COUNT(*) AS c FROM story_comments WHERE story_id=?", (sid,)).fetchone()["c"] if row else 0
                conn.close()
            if not row:
                return self._send_err(404, "ERR_NOT_FOUND", "Story not found")
            sd = dict(row)
            is_live_perm = bool(sd.get("is_breaking") or sd.get("is_live_stream"))
            sd["is_live"] = 1 if is_live_perm else 0
            sd["show_live_badge"] = is_live_perm
            sd["sync_manifest"] = sync_map.get(sid)
            sd["learning_pack"] = _build_p2_learning_pack(sd, sd["sync_manifest"])
            sd["sync_offset_ms"] = int(sync_row["sync_offset_ms"]) if sync_row else 0
            sd["likes_count"] = int(sync_row["likes_count"]) if sync_row else 128
            sd["dislikes_count"] = int(sync_row["dislikes_count"]) if sync_row else 6
            sd["comments_count"] = int(cmt_cnt)
            return self._send_json(200, sd, mode=row["mode"])

        if path == "/v1/wrapper/learning":
            claims = self._require(("DEVICE_CLIENT", "CITIZEN_USER"))
            if not claims:
                return
            with DB_LOCK, db(self.server.db_path) as conn:
                rows = conn.execute(
                    """SELECT * FROM user_learning_collection
                       WHERE user_id=?
                       ORDER BY saved_at_utc DESC""",
                    (claims["sub"],),
                ).fetchall()
                conn.close()
            return self._send_json(200, {"items": [dict(r) for r in rows], "count": len(rows)})

        if path == "/v1/wrapper/community":
            qs = parse_qs(parsed.query)
            topic = qs.get("topic", ["All"])[0]
            mode = self.headers.get("X-Echo-Mode") or "SIMULATED"
            if mode == "LIVE_AUTHORIZED" and not LIVE_AUTHORIZED_ENABLED:
                return self._send_err(403, "ERR_LIVE_NOT_AUTHORIZED", "LIVE_AUTHORIZED disabled in Iteration 1 PoC", mode)
            with DB_LOCK, db(self.server.db_path) as conn:
                if topic and topic != "All":
                    rows = conn.execute(
                        "SELECT * FROM community_news WHERE mode=? AND status='PUBLISHED' AND topic_tag=? ORDER BY created_at_utc DESC LIMIT 30",
                        (mode, topic),
                    ).fetchall()
                else:
                    rows = conn.execute(
                        "SELECT * FROM community_news WHERE mode=? AND status='PUBLISHED' ORDER BY created_at_utc DESC LIMIT 30",
                        (mode,),
                    ).fetchall()
                conn.close()
            return self._send_json(200, {"mode": mode, "items": [dict(r) for r in rows]}, mode=mode)

        m_comm = re.fullmatch(r"/v1/wrapper/community/([^/]+)", path)
        if m_comm:
            pid = m_comm.group(1)
            with DB_LOCK, db(self.server.db_path) as conn:
                row = conn.execute(
                    "SELECT * FROM community_news WHERE post_id=? AND status='PUBLISHED'",
                    (pid,),
                ).fetchone()
                conn.close()
            if not row:
                return self._send_err(404, "ERR_NOT_FOUND", "Community post not found")
            return self._send_json(200, dict(row), mode=row["mode"])

        if path == "/v1/cms/stories":
            claims = self._require(("WRITER", "SIGN_PRODUCER", "CHIEF_EDITOR", "CMS_ADMIN"))
            if not claims:
                return
            with DB_LOCK, db(self.server.db_path) as conn:
                rows = conn.execute(
                    """SELECT s.*, t.comprehension_status AS tsl_status
                       FROM news_stories s LEFT JOIN tsl_sign_tracks t ON s.tsl_track_id=t.tsl_track_id
                       WHERE s.mode=? ORDER BY s.published_at_utc DESC""",
                    (claims["mode"],),
                ).fetchall()
                conn.close()
            return self._send_json(200, {"mode": claims["mode"], "stories": [dict(r) for r in rows]}, mode=claims["mode"])

        if path == "/v1/alerts/hub":
            qs = parse_qs(parsed.query)
            loc = qs.get("location", ["Point Fortin"])[0]
            mode = self.headers.get("X-Echo-Mode") or "SIMULATED"
            with DB_LOCK, db(self.server.db_path) as conn:
                alert = conn.execute(
                    "SELECT * FROM alerts WHERE mode=? AND lifecycle_state='ACTIVE' AND verified=1 ORDER BY severity_tier DESC, publish_seq DESC LIMIT 1",
                    (mode,),
                ).fetchone()
                utils = [dict(r) for r in conn.execute("SELECT * FROM utility_notices WHERE mode=? ORDER BY updated_at_utc DESC", (mode,)).fetchall()]
                comm = [dict(r) for r in conn.execute("SELECT * FROM community_news WHERE mode=? AND status='PUBLISHED' ORDER BY created_at_utc DESC LIMIT 10", (mode,)).fetchall()]
                conn.close()
            return self._send_json(200, {
                "mode": mode,
                "location": loc,
                "locations": ["Point Fortin", "Port of Spain", "San Fernando", "Arima", "South Trinidad"],
                "emergency": dict(alert) if alert else None,
                "weather": {
                    "temp_c": 27,
                    "condition": "Heavy Rainfall",
                    "feels_like_c": 29,
                    "humidity_pct": 88,
                    "wind": "18 km/h E",
                    "rain_chance_pct": 90,
                    "hourly": [
                        {"time": "Now", "temp": "27°", "kind": "rain"},
                        {"time": "3 PM", "temp": "26°", "kind": "rain"},
                        {"time": "6 PM", "temp": "25°", "kind": "storm"},
                        {"time": "9 PM", "temp": "24°", "kind": "rain"},
                    ],
                    "three_day": [
                        {"time": "Today", "temp": "27°", "kind": "rain"},
                        {"time": "Thu", "temp": "28°", "kind": "rain"},
                        {"time": "Fri", "temp": "30°", "kind": "sun"},
                    ],
                    "seven_day": [
                        {"time": "Wk 1", "temp": "27°", "kind": "rain"},
                        {"time": "Wk 2", "temp": "29°", "kind": "sun"},
                        {"time": "Wk 3", "temp": "28°", "kind": "rain"},
                        {"time": "Wk 4", "temp": "30°", "kind": "sun"},
                    ],
                    "learning_story_id": "alerts-learn-weather",
                },
                "traffic": {
                    "items": [
                        {"id": "tr-1", "title": "Road Closure", "detail": "Southern Main Road (near Guapo)", "status": "CONFIRMED", "icon": "/assets/alerts/ah_ico_road_closure.png"},
                        {"id": "tr-2", "title": "Heavy Traffic", "detail": "S.S. Erin Road (eastbound)", "status": "REPORTED", "icon": "/assets/alerts/ah_ico_heavy_traffic.png"},
                        {"id": "tr-3", "title": "Flooded Road", "detail": "La Brea By-Pass (near beach)", "status": "VERIFIED", "icon": "/assets/alerts/ah_ico_flooded_road.png"},
                    ],
                    "learning_story_id": "alerts-learn-traffic",
                },
                "utilities": {
                    "items": [
                        {"id": "ut-1", "title": "Electricity", "state": "Service Restored", "detail": "", "updated": "Last Update: 12:50 PM", "status": "OK", "icon": "/assets/alerts/ah_ico_electricity.png"},
                        {"id": "ut-2", "title": "Water", "state": "Low Pressure", "detail": "Some areas in Region 3", "updated": "Last Update: 12:32 PM", "status": "WARN", "icon": "/assets/alerts/ah_ico_water.png"},
                        {"id": "ut-3", "title": "Telecommunications", "state": "Minor Disruption", "detail": "Mobile data may be slow", "updated": "Last Update: 12:45 PM", "status": "WARN", "icon": "/assets/alerts/ah_ico_telecom.png"},
                        {"id": "ut-4", "title": "Public Services", "state": "Operating", "detail": "Service centres open", "updated": "Last Update: 11:30 AM", "status": "OK", "icon": "/assets/alerts/ah_ico_public_svc.png"},
                    ],
                    "db_notices": utils,
                    "learning_story_id": "alerts-learn-utilities",
                },
                "community_reports": comm,
            }, mode=mode)

        if path == "/v1/alerts/sync":
            mode = self.headers.get("X-Echo-Mode") or "SIMULATED"
            with DB_LOCK, db(self.server.db_path) as conn:
                rows = conn.execute("SELECT * FROM alerts WHERE mode=? ORDER BY severity_tier DESC, publish_seq DESC", (mode,)).fetchall()
                conn.close()
            return self._send_json(200, {"mode": mode, "server_now_utc": utc_now(), "items": [dict(r) for r in rows]}, mode=mode)

        if path == "/v1/sos":
            claims = self._require(("RESPONDER", "SUPERVISOR"))
            if not claims:
                return
            mode = claims["mode"]
            with DB_LOCK, db(self.server.db_path) as conn:
                rows = conn.execute("SELECT * FROM sos_packets WHERE mode=? ORDER BY created_at_utc DESC", (mode,)).fetchall()
                conn.close()
            return self._send_json(200, {"mode": mode, "items": [dict(r) for r in rows]}, mode=mode)

        if path == "/v1/curator/queue":
            claims = self._require(("CURATOR", "SUPERVISOR"))
            if not claims:
                return
            mode = claims["mode"]
            with DB_LOCK, db(self.server.db_path) as conn:
                rows = conn.execute("SELECT * FROM curator_queue WHERE mode=? ORDER BY created_at_utc DESC LIMIT 40", (mode,)).fetchall()
                conn.close()
            return self._send_json(200, {"mode": mode, "items": [dict(r) for r in rows]}, mode=mode)

        if path == "/v1/utilities/outages":
            mode = self.headers.get("X-Echo-Mode") or "SIMULATED"
            with DB_LOCK, db(self.server.db_path) as conn:
                rows = conn.execute("SELECT * FROM utility_notices WHERE mode=? ORDER BY updated_at_utc DESC", (mode,)).fetchall()
                conn.close()
            return self._send_json(200, {"mode": mode, "items": [dict(r) for r in rows]}, mode=mode)

        if path == "/v1/audit/verify":
            claims = self._require(("CMS_ADMIN", "SUPERVISOR"))
            if not claims:
                return
            if not RATE.allow(("audit", claims["sub"]), 6, 60):
                return self._send_err(429, "ERR_RATE_LIMITED", "Audit verification is limited to 6 per minute", claims["mode"])
            with DB_LOCK, db(self.server.db_path) as conn:
                res = verify_audit_chain(conn)
                conn.close()
            return self._send_json(200, res)

        return self._send_err(404, "ERR_NOT_FOUND", "Unknown endpoint")

    def do_PUT(self):
        path = urlparse(self.path).path
        if path == "/v1/cms/conditions":
            claims = self._require(("CHIEF_EDITOR", "CMS_ADMIN"))
            if not claims:
                return
            body, _ = self._read_json()
            items = body.get("conditions") or []
            allowed = {d[0] for d in CONDITION_DEFAULTS}
            with DB_LOCK, db(self.server.db_path) as conn:
                ensure_conditions(conn)
                changed = []
                for it in items:
                    ckey = str(it.get("key") or "").strip()
                    if ckey not in allowed:
                        continue
                    cactive = 1 if it.get("active") else 0
                    cdetail = str(it.get("detail") or "").strip()[:240]
                    conn.execute(
                        "UPDATE cms_conditions SET active=?, detail=CASE WHEN ?<>'' THEN ? ELSE detail END, updated_utc=? WHERE condition_key=?",
                        (cactive, cdetail, cdetail, utc_now(), ckey),
                    )
                    changed.append({"key": ckey, "active": cactive})
                append_audit(conn, "BC-7", claims["mode"], claims["sub"], claims["role"], "CMS_CONDITIONS_UPDATED", "cms_conditions", {"changed": changed})
                conn.commit()
                crow = [dict(r) for r in conn.execute("SELECT * FROM cms_conditions ORDER BY condition_key").fetchall()]
                conn.close()
            return self._send_json(200, {"conditions": crow, "mode": claims["mode"]}, mode=claims["mode"])

        if path == "/v1/cms/categories":
            claims = self._require(("CHIEF_EDITOR", "CMS_ADMIN"))
            if not claims:
                return
            body, _ = self._read_json()
            cats = body.get("categories") or []
            filtered = [c.strip() for c in cats if c.strip() and c.strip().lower() != "weather"]
            if not filtered:
                return self._send_err(400, "ERR_VALIDATION_FAILED", "At least one category required", claims["mode"])
            with DB_LOCK, db(self.server.db_path) as conn:
                conn.execute("DELETE FROM cms_categories")
                for idx, lbl in enumerate(filtered, 1):
                    conn.execute("INSERT INTO cms_categories VALUES (?,?,?,1)", (lbl, lbl, idx))
                append_audit(conn, "BC-7", claims["mode"], claims["sub"], claims["role"], "CMS_CATEGORIES_UPDATED", "cms_categories", {"categories": filtered})
                conn.commit()
                conn.close()
            return self._send_json(200, {"categories": filtered, "mode": claims["mode"]}, mode=claims["mode"])

        if path == "/v1/cms/alert-panel":
            claims = self._require(("CHIEF_EDITOR", "CMS_ADMIN", "SUPERVISOR"))
            if not claims:
                return
            body, _ = self._read_json()
            with DB_LOCK, db(self.server.db_path) as conn:
                cur_cfg = dict(conn.execute("SELECT * FROM cms_alert_panel_config WHERE config_key='default'").fetchone())
                def_vid = body.get("default_video_url") or cur_cfg["default_video_url"]
                l_mode = body.get("linked_story_mode") or cur_cfg["linked_story_mode"]
                if l_mode not in ("AUTO", "SPECIFIC", "NONE"):
                    l_mode = "AUTO"
                l_sid = body.get("linked_story_id") if "linked_story_id" in body else cur_cfg.get("linked_story_id")
                sos_lbl = (body.get("sos_button_label") or cur_cfg["sos_button_label"]).strip()
                cls_lbl = (body.get("close_button_label") or cur_cfg["close_button_label"]).strip()
                conn.execute(
                    """UPDATE cms_alert_panel_config
                       SET default_video_url=?, linked_story_mode=?, linked_story_id=?, sos_button_label=?, close_button_label=?
                       WHERE config_key='default'""",
                    (def_vid, l_mode, l_sid or None, sos_lbl, cls_lbl),
                )
                for act in (body.get("actions") or []):
                    aid = act.get("action_id") or act.get("id")
                    if not aid:
                        continue
                    conn.execute(
                        """UPDATE cms_alert_actions
                           SET label=?, subtitle=?, variant=?, video_url=?, visible=?
                           WHERE action_id=?""",
                        (
                            (act.get("label") or "").strip(),
                            (act.get("subtitle") or "").strip(),
                            act.get("variant") or "light",
                            act.get("video_url") or def_vid,
                            1 if act.get("visible", True) else 0,
                            aid,
                        ),
                    )
                append_audit(conn, "BC-7", claims["mode"], claims["sub"], claims["role"], "CMS_ALERT_PANEL_UPDATED", "cms_alert_panel_config", {"linked_story_mode": l_mode, "linked_story_id": l_sid})
                conn.commit()
                conn.close()
            return self._send_json(200, {"status": "UPDATED", "linked_story_mode": l_mode, "linked_story_id": l_sid, "mode": claims["mode"]}, mode=claims["mode"])

        if path == "/v1/wrapper/preferences":
            claims = self._require(("DEVICE_CLIENT", "CITIZEN_USER"))
            if not claims:
                return
            try:
                body, _ = self._read_json()
            except ValueError as exc:
                return self._send_err(400, "ERR_BAD_JSON", str(exc))
            with DB_LOCK, db(self.server.db_path) as conn:
                ensure_user(conn, claims["sub"])
                conn.execute(
                    """UPDATE user_preferences
                       SET sign_language_code=?, captions_enabled=?, haptics_enabled=?, reduced_motion=?, caption_scale_pct=?
                       WHERE user_id=?""",
                    (
                        body.get("sign_language_code", "TSL"),
                        1 if body.get("captions_enabled", True) else 0,
                        1 if body.get("haptics_enabled", True) else 0,
                        1 if body.get("reduced_motion", False) else 0,
                        max(50, min(300, int(body.get("caption_scale_pct", 100)))),
                        claims["sub"],
                    ),
                )
                conn.commit()
                conn.close()
            return self._send_json(200, {"status": "UPDATED", "mode": "SIMULATED"})
        m_sync_put = re.fullmatch(r"/v1/cms/sync/([^/]+)", path)
        if m_sync_put:
            claims = self._require(("SIGN_PRODUCER", "CHIEF_EDITOR", "CMS_ADMIN"))
            if not claims:
                return
            body, _ = self._read_json()
            sid = m_sync_put.group(1)
            sign_lang = str(body.get("sign_language") or "TSL").strip().upper()
            cues = body.get("cues") or []
            with DB_LOCK, db(self.server.db_path) as conn:
                if not conn.execute("SELECT 1 FROM news_stories WHERE story_id=?", (sid,)).fetchone():
                    conn.close()
                    return self._send_err(404, "ERR_NOT_FOUND", "Story not found", claims["mode"])
                manifest = _upsert_sync_manifest(conn, sid, sign_lang, cues, claims["sub"], claims["role"], claims["mode"], write_audit=True)
                conn.commit()
                conn.close()
            return self._send_json(200, manifest, mode=claims["mode"])
        if path == "/v1/cms/remote-config":
            claims = self._require(("CHIEF_EDITOR", "CMS_ADMIN", "SUPERVISOR"))
            if not claims:
                return
            body, _ = self._read_json()
            now_utc = utc_now()
            with DB_LOCK, db(self.server.db_path) as conn:
                cur = _load_remote_config(conn)
                str_keys = (
                    "api_base_url",
                    "stream_base_url",
                    "tsl_stream_override",
                    "emergency_broadcast_msg",
                    "apk_url",
                    "apk_sha256",
                    "release_notes",
                )
                for k in str_keys:
                    if k in body and body[k] is not None:
                        val = str(body[k]).strip()
                        if k == "apk_sha256":
                            val = val.lower()
                        cur[k] = val
                if "poll_interval_sec" in body and body["poll_interval_sec"] is not None:
                    try:
                        cur["poll_interval_sec"] = max(3, min(120, int(body["poll_interval_sec"])))
                    except (TypeError, ValueError):
                        pass
                for ik in ("latest_version_code", "min_version_code"):
                    if ik in body and body[ik] is not None:
                        try:
                            cur[ik] = max(1, int(body[ik]))
                        except (TypeError, ValueError):
                            pass
                if "ambient_listener_recommended" in body:
                    cur["ambient_listener_recommended"] = bool(body["ambient_listener_recommended"])
                if "feature_flags" in body and isinstance(body["feature_flags"], dict):
                    cur["feature_flags"] = {str(fk): bool(fv) for fk, fv in body["feature_flags"].items()}
                cur["updated_at"] = now_utc
                cur["updated_by"] = claims["sub"]
                conn.execute(
                    """INSERT INTO remote_config (config_key, value_json, updated_at_utc, updated_by)
                       VALUES ('global', ?, ?, ?)
                       ON CONFLICT(config_key) DO UPDATE SET value_json=excluded.value_json, updated_at_utc=excluded.updated_at_utc, updated_by=excluded.updated_by""",
                    (json.dumps(cur), now_utc, claims["sub"]),
                )
                append_audit(conn, "BC-7", claims["mode"], claims["sub"], claims["role"], "REMOTE_CONFIG_UPDATED", "global", cur)
                conn.commit()
                conn.close()
            pushed = SSE_EVENT_BUS.publish(claims["mode"], "config_updated", {"updated_at": now_utc, "remote_config": cur})
            return self._send_json(200, {"ok": True, "remote_config": cur, "pushed_clients": pushed}, mode=claims["mode"])

        return self._send_err(404, "ERR_NOT_FOUND", "Unknown PUT")

    def do_DELETE(self):
        p = urlparse(self.path).path
        m = re.fullmatch(r"/v1/wrapper/saved/([^/]+)", p)
        if m:
            claims = self._require(("DEVICE_CLIENT", "CITIZEN_USER"))
            if not claims:
                return
            with DB_LOCK, db(self.server.db_path) as conn:
                conn.execute("DELETE FROM user_saved_stories WHERE user_id=? AND story_id=?", (claims["sub"], m.group(1)))
                conn.commit()
                conn.close()
            return self._send_json(200, {"saved": False, "mode": "SIMULATED"})
        m_learn = re.fullmatch(r"/v1/wrapper/learning/([^/]+)", p)
        if m_learn:
            claims = self._require(("DEVICE_CLIENT", "CITIZEN_USER"))
            if not claims:
                return
            with DB_LOCK, db(self.server.db_path) as conn:
                conn.execute("DELETE FROM user_learning_collection WHERE user_id=? AND item_id=?", (claims["sub"], m_learn.group(1)))
                cnt = conn.execute("SELECT COUNT(*) AS c FROM user_learning_collection WHERE user_id=?", (claims["sub"],)).fetchone()["c"]
                conn.commit()
                conn.close()
            return self._send_json(200, {"removed": True, "item_id": m_learn.group(1), "count": cnt, "mode": "SIMULATED"})
        return self._send_err(404, "ERR_NOT_FOUND", "Unknown DELETE")

    def do_POST(self):
        path = urlparse(self.path).path
        try:
            body, raw_bytes = self._read_json()
        except ValueError as exc:
            return self._send_err(400, "ERR_BAD_JSON", str(exc))

        # Anti-Spoofing Public Signed Node Dispatch: https://<node>.missioncontrol.inclusave.org/api/public/node/<node>/dispatch
        m_pub_node = re.fullmatch(r"/api/public/node/([a-z0-9-]{2,32})/(dispatch|clear)", path)
        if m_pub_node:
            node_id = m_pub_node.group(1)
            action_kind = m_pub_node.group(2)
            if not RATE.allow(("pub_node", self.client_address[0], node_id), 30, 300):
                return self._send_err(429, "ERR_RATE_LIMITED", "Too many signed node requests")
            ts_hdr = (self.headers.get("X-Inclusave-Timestamp") or "").strip()
            nonce_hdr = (self.headers.get("X-Inclusave-Nonce") or "").strip()
            sig_hdr = (self.headers.get("X-Inclusave-Signature") or "").strip().lower()
            try:
                req_ts = int(ts_hdr)
            except ValueError:
                return self._send_err(401, "ERR_INVALID_TIMESTAMP", "Missing or invalid X-Inclusave-Timestamp")
            now_epoch = int(time.time())
            if abs(now_epoch - req_ts) > 120:
                return self._send_err(401, "ERR_TIMESTAMP_EXPIRED", "Signed node request expired (>120s skew)")
            if not nonce_hdr or len(nonce_hdr) < 8:
                return self._send_err(401, "ERR_MISSING_NONCE", "Missing X-Inclusave-Nonce")
            if not hasattr(self.server, "_used_node_nonces"):
                self.server._used_node_nonces = {}
            # Evict expired nonces (>180s) & reject replay attacks
            self.server._used_node_nonces = {k: v for k, v in self.server._used_node_nonces.items() if now_epoch - v <= 180}
            if nonce_hdr in self.server._used_node_nonces:
                return self._send_err(409, "ERR_REPLAY_DETECTED", "Single-use nonce already consumed")
            node_secret = os.environ.get(f"INCLUSAVE_NODE_SECRET_{node_id.upper().replace('-', '_')}", MODE_SECRETS["SIMULATED"])
            canonical = f"{node_id}|{req_ts}|{nonce_hdr}|".encode("utf-8") + raw_bytes
            expected_sig = hmac.new(node_secret.encode("utf-8"), canonical, hashlib.sha256).hexdigest()
            if not sig_hdr or not hmac.compare_digest(sig_hdr, expected_sig):
                return self._send_err(403, "ERR_INVALID_SIGNATURE", "Anti-spoofing HMAC-SHA256 verification failed")
            self.server._used_node_nonces[nonce_hdr] = now_epoch
            node_fqdn = f"{node_id}.missioncontrol.inclusave.org"
            if action_kind == "clear":
                with DB_LOCK, db(self.server.db_path) as conn:
                    rows = conn.execute("SELECT alert_id, revision_seq FROM alerts WHERE mode='SIMULATED' AND lifecycle_state='ACTIVE'").fetchall()
                    cleared = [r["alert_id"] for r in rows]
                    for r in rows:
                        conn.execute("UPDATE alerts SET lifecycle_state='CANCELED', revision_seq=? WHERE alert_id=?", (int(r["revision_seq"]) + 1, r["alert_id"]))
                    append_audit(conn, "BC-2", "SIMULATED", node_fqdn, "PUBLIC_NODE", "ALERT_CANCELED", "all_active", {"cleared": cleared})
                    conn.commit()
                    conn.close()
                pushed = SSE_EVENT_BUS.publish("SIMULATED", "alert_cancelled", {"cleared_ids": cleared, "node": node_fqdn})
                return self._send_json(200, {"ok": True, "node": node_fqdn, "cleared_count": len(cleared), "sse_notified": pushed})
            title = str(body.get("title") or f"Verified Alert via {node_fqdn}").strip()[:160]
            action_text = str(body.get("action_text") or "Follow official TSL guidance immediately.").strip()[:300]
            region = str(body.get("region") or "Trinidad & Tobago").strip()[:80]
            tier = max(1, min(4, int(body.get("severity_tier", 3))))
            aid = f"node-{node_id}-{uuid.uuid4().hex[:8]}"
            with DB_LOCK, db(self.server.db_path) as conn:
                seq = conn.execute("SELECT COALESCE(MAX(publish_seq),0)+1 AS s FROM alerts").fetchone()["s"]
                conn.execute(
                    """INSERT INTO alerts (
                           alert_id, mode, publish_seq, revision_seq, lifecycle_state, severity_tier, verified,
                           trust_tier, issuer_label, title, action_text, region, issued_at_utc, expires_at_utc,
                           category_icon, linked_story_id
                       ) VALUES (?,?,?,1,'ACTIVE',?,1,'TIER_1_SIGNED_NODE',?,?,?,?,?,?,?,?)""",
                    (aid, "SIMULATED", seq, tier, node_fqdn, title, action_text, region, utc_now(), utc_now(14400), str(body.get("category_icon") or "flood")[:32], None),
                )
                append_audit(conn, "BC-2", "SIMULATED", node_fqdn, "PUBLIC_NODE", "ALERT_PUBLISHED", aid, {"title": title, "tier": tier})
                conn.commit()
                conn.close()
            pushed = SSE_EVENT_BUS.publish("SIMULATED", "alert_published", {"alert_id": aid, "title": title, "severity_tier": tier, "region": region, "node": node_fqdn})
            return self._send_json(201, {"ok": True, "node": node_fqdn, "alert_id": aid, "sse_notified": pushed})

        if path == "/api/mc/login":
            if not RATE.allow(("mc_login", self.client_address[0]), 8, 300):
                return self._send_err(429, "ERR_RATE_LIMITED", "Too many login attempts; wait 5 minutes")
            pw = str(body.get("password") or "").strip()
            if not pw or not hmac.compare_digest(pw, self._mc_secret()):
                time.sleep(0.35)
                return self._send_err(401, "ERR_INVALID_PASSWORD", "Incorrect Mission Control password")
            tok = self._issue_mc_token()
            sec_flag = "; Secure" if (self.headers.get("X-Forwarded-Proto") == "https" or os.environ.get("ECHO_COOKIE_SECURE") == "1") else ""
            cookie_val = f"inclusave_mc_session={tok}; HttpOnly; SameSite=Lax; Path=/; Max-Age=43200{sec_flag}"
            return self._send_json(200, {"ok": True}, extra_headers={"Set-Cookie": cookie_val})

        if path == "/api/mc/logout":
            return self._send_json(200, {"ok": True}, extra_headers={"Set-Cookie": "inclusave_mc_session=; HttpOnly; SameSite=Lax; Path=/; Max-Age=0"})

        if path.startswith("/api/mc/") and not self._mc_session_valid():
            return self._send_err(401, "ERR_MC_AUTH_REQUIRED", "Mission Control operator sign-in required")

        if path == "/api/mc/generate-node-link":
            raw_node = re.sub(r"[^a-z0-9-]", "", str(body.get("node_id") or "tt-odpm").lower())[:32] or "tt-odpm"
            fqdn = f"{raw_node}.missioncontrol.inclusave.org"
            sample_body = json.dumps({"title": "CAP 1.2 Flash Flood Warning", "action_text": "Move to higher ground and watch live TSL briefing.", "region": "Central Trinidad", "severity_tier": 4})
            now_ts = int(time.time())
            nonce = uuid.uuid4().hex
            node_secret = os.environ.get(f"INCLUSAVE_NODE_SECRET_{raw_node.upper().replace('-', '_')}", MODE_SECRETS["SIMULATED"])
            sig = hmac.new(node_secret.encode("utf-8"), f"{raw_node}|{now_ts}|{nonce}|".encode("utf-8") + sample_body.encode("utf-8"), hashlib.sha256).hexdigest()
            return self._send_json(200, {
                "ok": True,
                "node_id": raw_node,
                "public_dispatch_url": f"https://{fqdn}/api/public/node/{raw_node}/dispatch",
                "public_clear_url": f"https://{fqdn}/api/public/node/{raw_node}/clear",
                "security": "HMAC-SHA256 + 120s Timestamp Window + Single-Use Nonce (Anti-Spoofing / Anti-Replay)",
                "sample_headers": {
                    "X-Inclusave-Node": raw_node,
                    "X-Inclusave-Timestamp": str(now_ts),
                    "X-Inclusave-Nonce": nonce,
                    "X-Inclusave-Signature": sig,
                },
            })

        if path == "/api/mc/config":
            mc_cfg_path = os.path.join(os.path.dirname(os.path.abspath(__file__)), "mc_runtime_config.json")
            cur = {"media_cdn_base_url": "", "cdn_provider": "cloudflare_r2", "learn_enabled": False, "campaigns_enabled": False}
            if os.path.isfile(mc_cfg_path):
                try:
                    with open(mc_cfg_path, "r", encoding="utf-8") as fh:
                        cur.update(json.load(fh))
                except Exception:
                    pass
            if "media_cdn_base_url" in body:
                url_val = str(body.get("media_cdn_base_url") or "").strip().rstrip("/")
                if url_val and not (url_val.startswith("https://") or url_val.startswith("http://")):
                    return self._send_err(400, "ERR_INVALID_CDN_URL", "CDN URL must start with https:// or http://")
                cur["media_cdn_base_url"] = url_val
            if "cdn_provider" in body:
                cur["cdn_provider"] = str(body.get("cdn_provider") or "cloudflare_r2").strip()[:40]
            if "learn_enabled" in body:
                cur["learn_enabled"] = bool(body["learn_enabled"])
            if "campaigns_enabled" in body:
                cur["campaigns_enabled"] = bool(body["campaigns_enabled"])
            cur["config_version"] = "mc-" + uuid.uuid4().hex[:8]
            with open(mc_cfg_path, "w", encoding="utf-8") as fh:
                json.dump(cur, fh, indent=2)
            SSE_EVENT_BUS.publish("SIMULATED", "config_updated", {"config_version": cur["config_version"], "media_cdn_base_url": cur["media_cdn_base_url"]})
            return self._send_json(200, {"ok": True, "config": cur})

        if path == "/api/mc/dispatch-alert":
            title = str(body.get("title") or "Flash Flood Watch — Central & South Trinidad").strip()[:160]
            action_text = str(body.get("action_text") or "Move to higher ground and follow verified TSL guidance.").strip()[:300]
            region = str(body.get("region") or "Central & South Trinidad").strip()[:80]
            tier = max(1, min(4, int(body.get("severity_tier", 3))))
            cat_icon = str(body.get("category_icon") or "flood").strip()[:32]
            aid = "mc-" + uuid.uuid4().hex[:10]
            with DB_LOCK, db(self.server.db_path) as conn:
                seq = conn.execute("SELECT COALESCE(MAX(publish_seq),0)+1 AS s FROM alerts").fetchone()["s"]
                conn.execute(
                    """INSERT INTO alerts (
                           alert_id, mode, publish_seq, revision_seq, lifecycle_state, severity_tier, verified,
                           trust_tier, issuer_label, title, action_text, region, issued_at_utc, expires_at_utc,
                           category_icon, linked_story_id
                       ) VALUES (?,?,?,1,'ACTIVE',?,1,'TIER_2_CURATED',?,?,?,?,?,?,?,?)""",
                    (aid, "SIMULATED", seq, tier, "Inclusave Mission Control", title, action_text, region, utc_now(), utc_now(14400), cat_icon, None),
                )
                append_audit(conn, "BC-2", "SIMULATED", "mission_control", "SUPERVISOR", "ALERT_PUBLISHED", aid, {"title": title, "tier": tier, "region": region})
                conn.commit()
                conn.close()
            pushed = SSE_EVENT_BUS.publish("SIMULATED", "alert_published", {"alert_id": aid, "title": title, "severity_tier": tier, "region": region})
            return self._send_json(201, {"ok": True, "alert_id": aid, "severity_tier": tier, "region": region, "sse_notified": pushed})

        if path == "/api/mc/clear-alert":
            with DB_LOCK, db(self.server.db_path) as conn:
                rows = conn.execute("SELECT alert_id, revision_seq FROM alerts WHERE mode='SIMULATED' AND lifecycle_state='ACTIVE'").fetchall()
                cleared = []
                for r in rows:
                    nrev = int(r["revision_seq"]) + 1
                    conn.execute("UPDATE alerts SET lifecycle_state='CANCELED', revision_seq=? WHERE alert_id=?", (nrev, r["alert_id"]))
                    cleared.append(r["alert_id"])
                append_audit(conn, "BC-2", "SIMULATED", "mission_control", "SUPERVISOR", "ALERT_CANCELED", "all_active", {"cleared": cleared})
                conn.commit()
                conn.close()
            pushed = SSE_EVENT_BUS.publish("SIMULATED", "alert_cancelled", {"cleared_ids": cleared})
            return self._send_json(200, {"ok": True, "cleared_count": len(cleared), "sse_notified": pushed})

        if path == "/api/ambient/classify":
            if not RATE.allow(("ambient_classify", self.client_address[0]), 20, 300):
                return self._send_err(429, "ERR_RATE_LIMITED", "Too many classification requests; wait a moment.")
            if not bool(body.get("consent_granted", False)):
                return self._send_err(403, "ERR_CONSENT_REQUIRED", "Explicit per-submission user consent is required.")
            dom_hz = float(body.get("dominant_hz") or 0.0)
            rms_db = float(body.get("rms_db") or -60.0)
            hint = str(body.get("user_hint") or "").strip()[:80]
            spectral_only = bool(body.get("spectral_only", True))
            # Zero-retention acoustic classification (no raw audio or device PII persisted)
            if dom_hz >= 2600.0:
                predicted, conf = "Smoke / High-Frequency Alarm", 0.91
            elif dom_hz >= 1400.0:
                predicted, conf = "Emergency Siren / Vehicle Horn", 0.87
            elif dom_hz >= 500.0:
                predicted, conf = "Doorbell / Intercom Chime", 0.84
            elif rms_db > -22.0:
                predicted, conf = "Loud Impact / Door Knock", 0.80
            else:
                predicted, conf = (hint if hint else "Ambient Background Sound"), 0.72
            receipt_id = "amb-" + uuid.uuid4().hex[:10]
            return self._send_json(
                200,
                {
                    "ok": True,
                    "receipt_id": receipt_id,
                    "predicted_class": predicted,
                    "confidence": conf,
                    "spectral_only": spectral_only,
                    "retained": False,
                    "policy": "zero-retention",
                },
                extra_headers={"X-Inclusave-Retention": "zero-retention"},
            )

        if path == "/v1/aneesa/unlock":
            pw = str(body.get("password") or "").strip()
            if not RATE.allow(("unlock", self.client_address[0]), 8, 300):
                return self._send_err(429, "ERR_RATE_LIMITED", "Too many attempts; try again in a few minutes")
            if not pw or not hmac.compare_digest(pw, ANEESA_PREVIEW_PASSWORD):
                time.sleep(0.35)
                return self._send_err(401, "ERR_INVALID_PASSWORD", "Incorrect password")
            tok = issue_aneesa_session_token()
            cookie_val = f"{ANEESA_COOKIE_NAME}={tok}; HttpOnly; SameSite=Lax; Path=/; Max-Age={ANEESA_SESSION_TTL_SEC}" + ("; Secure" if os.environ.get("ECHO_COOKIE_SECURE") == "1" else "")
            return self._send_json(200, {"ok": True}, extra_headers={"Set-Cookie": cookie_val})

        if path == "/v1/aneesa/lock":
            clear_cookie = f"{ANEESA_COOKIE_NAME}=; HttpOnly; SameSite=Lax; Path=/; Max-Age=0"
            return self._send_json(200, {"ok": True}, extra_headers={"Set-Cookie": clear_cookie})

        if path == "/v1/devices/register":
            if not RATE.allow(("register", self.client_address[0]), 60, 3600):
                return self._send_err(429, "ERR_RATE_LIMITED", "Too many device registrations from this address")
            mode = self.headers.get("X-Echo-Mode") or "SIMULATED"
            if mode not in ALLOWED_MODES:
                return self._send_err(400, "ERR_MODE_MISMATCH", "Unsupported mode")
            # A device keeps its identity by presenting its previous token; otherwise it gets a new server-generated id.
            dev_id = ""
            prev = self.headers.get("Authorization", "")
            if prev.startswith("Bearer "):
                try:
                    dev_id = str(verify_token_raw(prev[7:], allowed_roles=("DEVICE_CLIENT",), hdr_mode=mode)["sub"])
                except PermissionError:
                    dev_id = ""
            if not dev_id:
                dev_id = "dev-" + uuid.uuid4().hex
            platform = str(body.get("platform") or "android").strip().lower()[:16]
            app_ver = str(body.get("app_version") or "1.0.0").strip()[:20]
            parish = str(body.get("parish") or "Port of Spain").strip()[:40]
            push_tok = str(body.get("push_token") or "").strip()[:512]
            tok = issue_demo_token(dev_id, "DEVICE_CLIENT", mode=mode, ttl_sec=86400 * 30)
            tok_hash = hashlib.sha256(tok.encode("utf-8")).hexdigest()[:32]
            now_utc = utc_now()
            with DB_LOCK, db(self.server.db_path) as conn:
                conn.execute(
                    """INSERT INTO registered_devices (device_id, platform, app_version, parish, push_token, token_hash, last_seen_utc, created_at_utc)
                       VALUES (?,?,?,?,?,?,?,?)
                       ON CONFLICT(device_id) DO UPDATE SET
                         platform=excluded.platform, app_version=excluded.app_version,
                         parish=excluded.parish, push_token=excluded.push_token,
                         token_hash=excluded.token_hash, last_seen_utc=excluded.last_seen_utc""",
                    (dev_id, platform, app_ver, parish, push_tok, tok_hash, now_utc, now_utc),
                )
                cfg = _load_remote_config(conn)
                conn.commit()
                conn.close()
            return self._send_json(200, {"device_id": dev_id, "token": tok, "remote_config": cfg, "mode": mode}, mode=mode)

        if path == "/v1/devices/heartbeat":
            claims = self._require(("DEVICE_CLIENT", "CITIZEN_USER", "CHIEF_EDITOR", "CMS_ADMIN"))
            if not claims:
                return
            dev_id = claims["sub"]
            parish = str(body.get("parish") or "Port of Spain").strip()
            with DB_LOCK, db(self.server.db_path) as conn:
                conn.execute("UPDATE registered_devices SET last_seen_utc=?, parish=? WHERE device_id=?", (utc_now(), parish, dev_id))
                conn.commit()
                conn.close()
            return self._send_json(200, {"ok": True, "device_id": dev_id}, mode=claims["mode"])

        if path == "/v1/events/ticket":
            claims = self._require(STREAM_ROLES)
            if not claims:
                return
            ticket = issue_demo_token(claims["sub"], "SSE_TICKET", claims["mode"], ttl_sec=3600)
            return self._send_json(200, {"ticket": ticket, "expires_in_sec": 3600}, mode=claims["mode"])

        if path == "/v1/auth/demo-token":
            # Demo tokens are a development convenience only: opt-in, loopback-only, known roles only.
            if os.environ.get("ECHO_ALLOW_DEMO_TOKENS") != "1":
                return self._send_err(404, "ERR_NOT_FOUND", "Not found")
            if self.client_address[0] not in ("127.0.0.1", "::1"):
                return self._send_err(403, "ERR_AUTH_DENIED", "Loopback only")
            if str(body.get("role", "CITIZEN_USER")) not in KNOWN_ROLES:
                return self._send_err(400, "ERR_VALIDATION_FAILED", "Unknown role", str(body.get("mode", "SIMULATED")))
            try:
                tok = issue_demo_token(body.get("actor_id", "demo"), body.get("role", "CITIZEN_USER"), body.get("mode", "SIMULATED"))
                return self._send_json(200, {"token": tok, "mode": body.get("mode", "SIMULATED")}, mode=body.get("mode", "SIMULATED"))
            except (PermissionError, ValueError) as exc:
                return self._send_err(403, "ERR_AUTH_DENIED", str(exc), str(body.get("mode", "SIMULATED")))

        m_save = re.fullmatch(r"/v1/wrapper/saved/([^/]+)", path)
        if m_save:
            claims = self._require(("DEVICE_CLIENT", "CITIZEN_USER"))
            if not claims:
                return
            with DB_LOCK, db(self.server.db_path) as conn:
                conn.execute("INSERT OR IGNORE INTO user_saved_stories VALUES (?, ?, ?)", (claims["sub"], m_save.group(1), utc_now()))
                conn.commit()
                conn.close()
            return self._send_json(200, {"saved": True, "mode": "SIMULATED"})

        if path == "/v1/wrapper/learning":
            claims = self._require(("DEVICE_CLIENT", "CITIZEN_USER"))
            if not claims:
                return
            sid = str(body.get("story_id") or "").strip()
            cid = str(body.get("cue_id") or "C_001").strip()
            if not sid:
                return self._send_err(400, "ERR_VALIDATION_FAILED", "story_id is required")
            item_id = "lrn-" + hashlib.sha256(f"{claims['sub']}:{sid}:{cid}".encode("utf-8")).hexdigest()[:12]
            now = utc_now()
            with DB_LOCK, db(self.server.db_path) as conn:
                conn.execute(
                    """INSERT OR REPLACE INTO user_learning_collection
                       (item_id, user_id, story_id, cue_id, sign_language, headline, segment_label, meaning_text, gloss_text, keyword_focus, saved_at_utc)
                       VALUES (?,?,?,?,?,?,?,?,?,?,?)""",
                    (
                        item_id,
                        claims["sub"],
                        sid,
                        cid,
                        str(body.get("sign_language") or "TSL").upper(),
                        str(body.get("headline") or "Saved Segment"),
                        str(body.get("segment_label") or f"Segment {cid}"),
                        str(body.get("meaning_text") or ""),
                        str(body.get("gloss_text") or ""),
                        str(body.get("keyword_focus") or ""),
                        now,
                    ),
                )
                cnt = conn.execute("SELECT COUNT(*) AS c FROM user_learning_collection WHERE user_id=?", (claims["sub"],)).fetchone()["c"]
                conn.commit()
                conn.close()
            return self._send_json(201, {"saved": True, "item_id": item_id, "story_id": sid, "cue_id": cid, "count": cnt, "saved_at_utc": now})

        m_comm_int = re.fullmatch(r"/v1/wrapper/community/([^/]+)/interest", path)
        if m_comm_int:
            claims = self._require(("DEVICE_CLIENT", "CITIZEN_USER"))
            if not claims:
                return
            if not RATE.allow(("interest", claims["sub"]), 30, 60):
                return self._send_err(429, "ERR_RATE_LIMITED", "Too many requests")
            pid = m_comm_int.group(1)
            delta = -1 if body.get("action") == "remove" else 1
            with DB_LOCK, db(self.server.db_path) as conn:
                row = conn.execute("SELECT interested_count, mode FROM community_news WHERE post_id=? AND status='PUBLISHED'", (pid,)).fetchone()
                if not row:
                    conn.close()
                    return self._send_err(404, "ERR_NOT_FOUND", "Community post not found")
                new_cnt = max(0, int(row["interested_count"]) + delta)
                conn.execute("UPDATE community_news SET interested_count=? WHERE post_id=?", (new_cnt, pid))
                conn.commit()
                conn.close()
            return self._send_json(200, {"post_id": pid, "interested_count": new_cnt, "mode": row["mode"]}, mode=row["mode"])

        m_post_cmt = re.fullmatch(r"/v1/wrapper/stories/([^/]+)/comments", path)
        if m_post_cmt:
            claims = self._require(("DEVICE_CLIENT", "CITIZEN_USER"))
            if not claims:
                return
            if not RATE.allow(("comment", claims["sub"]), 20, 60):
                return self._send_err(429, "ERR_RATE_LIMITED", "Too many comments; slow down")
            sid = m_post_cmt.group(1)
            ctype = (body.get("comment_type") or "text").strip()
            if ctype not in ("text", "signed_video"):
                ctype = "text"
            btxt = str(body.get("body_text") or "").strip()[:2000]
            vurl = (body.get("signed_video_url") or "").strip()
            vdata = (body.get("signed_video_data_url") or "").strip()
            if vdata:
                try:
                    vurl = store_signed_video(vdata)
                except UploadError as exc:
                    return self._send_err(exc.status, exc.code, str(exc))
                ctype = "signed_video"
            if vurl and not re.match(r"^(/uploads/|/assets/|https://)", vurl):
                vurl = ""
            if ctype == "text" and not btxt:
                return self._send_err(400, "ERR_VALIDATION_FAILED", "Comment text is required")
            if ctype == "signed_video" and not vurl:
                return self._send_err(400, "ERR_VALIDATION_FAILED", "Signed video recording is required")
            aname = str(body.get("author_name") or "Anonymous").strip()[:40] or "Anonymous"
            initials = "".join(p[0].upper() for p in aname.split()[:2]) or "A"
            parent_id = (body.get("parent_id") or "").strip() or None
            ts_raw = body.get("timestamp_sec")
            try:
                ts_sec = float(ts_raw) if ts_raw is not None and str(ts_raw).strip() != "" else None
            except (TypeError, ValueError):
                return self._send_err(400, "ERR_VALIDATION_FAILED", "timestamp_sec must be a number")
            cid = f"cmt-{uuid.uuid4().hex[:10]}"
            now = utc_now()
            with DB_LOCK, db(self.server.db_path) as conn:
                conn.execute(
                    """INSERT INTO story_comments (
                           comment_id, story_id, parent_id, author_name, author_initials,
                           comment_type, body_text, signed_video_url, timestamp_sec,
                           likes_count, dislikes_count, created_utc
                       ) VALUES (?,?,?,?,?,?,?,?,?,0,0,?)""",
                    (cid, sid, parent_id, aname, initials, ctype, btxt, vurl, ts_sec, now),
                )
                conn.commit()
                created = dict(conn.execute("SELECT * FROM story_comments WHERE comment_id=?", (cid,)).fetchone())
                conn.close()
            return self._send_json(201, created)

        m_cmt_react = re.fullmatch(r"/v1/wrapper/comments/([^/]+)/react", path)
        if m_cmt_react:
            claims = self._require(("DEVICE_CLIENT", "CITIZEN_USER"))
            if not claims:
                return
            if not RATE.allow(("react", claims["sub"]), 60, 60):
                return self._send_err(429, "ERR_RATE_LIMITED", "Too many requests")
            cid = m_cmt_react.group(1)
            kind = (body.get("kind") or "like").strip()
            col = "dislikes_count" if kind == "dislike" else "likes_count"
            with DB_LOCK, db(self.server.db_path) as conn:
                conn.execute(f"UPDATE story_comments SET {col} = {col} + 1 WHERE comment_id=?", (cid,))
                row = conn.execute("SELECT * FROM story_comments WHERE comment_id=?", (cid,)).fetchone()
                conn.commit()
                conn.close()
            if not row:
                return self._send_err(404, "ERR_NOT_FOUND", "Comment not found")
            return self._send_json(200, dict(row))

        m_sync_set = re.fullmatch(r"/v1/wrapper/stories/([^/]+)/sync-offset", path)
        if m_sync_set:
            claims = self._require(("DEVICE_CLIENT", "CITIZEN_USER"))
            if not claims:
                return
            if not RATE.allow(("syncoffset", claims["sub"]), 60, 60):
                return self._send_err(429, "ERR_RATE_LIMITED", "Too many requests")
            sid = m_sync_set.group(1)
            offset_ms = max(-5000, min(5000, int(body.get("sync_offset_ms") or 0)))
            now = utc_now()
            with DB_LOCK, db(self.server.db_path) as conn:
                conn.execute(
                    """INSERT INTO story_sync_settings (story_id, sync_offset_ms, updated_utc)
                       VALUES (?, ?, ?)
                       ON CONFLICT(story_id) DO UPDATE SET sync_offset_ms=excluded.sync_offset_ms, updated_utc=excluded.updated_utc""",
                    (sid, offset_ms, now),
                )
                row = conn.execute("SELECT * FROM story_sync_settings WHERE story_id=?", (sid,)).fetchone()
                conn.commit()
                conn.close()
            return self._send_json(200, dict(row))

        if path == "/v1/wrapper/community":
            claims = self._require(("DEVICE_CLIENT", "CITIZEN_USER"))
            if not claims:
                return
            if not RATE.allow(("community", claims["sub"]), 5, 60):
                return self._send_err(429, "ERR_RATE_LIMITED", "Too many posts; slow down")
            mode = self.headers.get("X-Echo-Mode") or "SIMULATED"
            if mode not in ALLOWED_MODES:
                return self._send_err(400, "ERR_MODE_MISMATCH", "Unsupported mode", "SIMULATED")
            if mode == "LIVE_AUTHORIZED" and not LIVE_AUTHORIZED_ENABLED:
                return self._send_err(403, "ERR_LIVE_NOT_AUTHORIZED", "LIVE_AUTHORIZED disabled in Iteration 1 PoC", mode)
            title = str(body.get("title") or "").strip()[:120]
            summary = str(body.get("summary") or "").strip()[:600]
            if not title or not summary:
                return self._send_err(400, "ERR_VALIDATION_FAILED", "Title and summary are required for a community post", mode)
            pid = f"comm-{uuid.uuid4().hex[:10]}"
            parish = (body.get("parish") or "Local Area").strip()
            topic_tag = (body.get("topic_tag") or "Neighbourhood").strip()
            contributor = str(body.get("contributor_name") or "Local Neighbour").strip()[:40]
            contributor_role = (body.get("contributor_role") or "Resident").strip()
            body_md = str(body.get("body_markdown") or summary).strip()[:4000]
            event_when = (body.get("event_when") or "Community Note").strip()
            a11y_note = (body.get("accessibility_note") or "").strip()
            img_url = body.get("image_url") or "/assets/story_trini_nature.jpg"
            now = utc_now()
            with DB_LOCK, db(self.server.db_path) as conn:
                conn.execute(
                    """INSERT INTO community_news (
                           post_id, mode, topic_tag, parish, title, summary, body_markdown,
                           contributor_name, contributor_role, image_url, image_alt_text,
                           event_when, accessibility_note, interested_count, status, created_at_utc
                       ) VALUES (?,?,?,?,?,?,?,?,?,?,?,?,?,1,'PUBLISHED',?)""",
                    (pid, mode, topic_tag, parish, title, summary, body_md, contributor, contributor_role, img_url, f"Community post from {parish}", event_when, a11y_note, now),
                )
                append_audit(conn, "BC-7", mode, contributor, "CITIZEN_USER", "COMMUNITY_POST_CREATED", pid, {"parish": parish, "topic_tag": topic_tag, "title": title})
                conn.commit()
                created = dict(conn.execute("SELECT * FROM community_news WHERE post_id=?", (pid,)).fetchone())
                conn.close()
            return self._send_json(201, created, mode=mode)

        if path == "/v1/alerts":
            # Strictly BC-2 CURATOR/SUPERVISOR only — BC-7 CMS roles get 403! (TV-HUD-01)
            claims = self._require(("CURATOR", "SUPERVISOR"))
            if not claims:
                return
            aid = body.get("alert_id") or str(uuid.uuid4())
            with DB_LOCK, db(self.server.db_path) as conn:
                seq = conn.execute("SELECT COALESCE(MAX(publish_seq),0)+1 AS s FROM alerts").fetchone()["s"]
                conn.execute(
                    """INSERT INTO alerts (
                           alert_id, mode, publish_seq, revision_seq, lifecycle_state, severity_tier, verified,
                           trust_tier, issuer_label, title, action_text, region, issued_at_utc, expires_at_utc,
                           category_icon, linked_story_id
                       ) VALUES (?,?,?,1,'ACTIVE',?,1,'TIER_2_CURATED',?,?,?,?,?,?,?,?)""",
                    (
                        aid, claims["mode"], seq, int(body.get("severity_tier", 3)), claims["sub"],
                        body["title"], body["action_text"], body.get("region", "Trinidad & Tobago"),
                        utc_now(), utc_now(14400),
                        body.get("category_icon", "flood"), body.get("linked_story_id"),
                    ),
                )
                append_audit(conn, "BC-2", claims["mode"], claims["sub"], claims["role"], "ALERT_PUBLISHED", aid, body)
                conn.commit()
                conn.close()
            SSE_EVENT_BUS.publish(claims["mode"], "alert_published", {"alert_id": aid, "title": body["title"], "severity_tier": int(body.get("severity_tier", 3)), "region": body.get("region", "Trinidad & Tobago")})
            return self._send_json(201, {"alert_id": aid, "revision_seq": 1, "lifecycle_state": "ACTIVE", "mode": claims["mode"]}, mode=claims["mode"])

        m_cancel_al = re.fullmatch(r"/v1/alerts/([^/]+)/cancel", path)
        if m_cancel_al:
            claims = self._require(("CURATOR", "SUPERVISOR"))
            if not claims:
                return
            aid = m_cancel_al.group(1)
            with DB_LOCK, db(self.server.db_path) as conn:
                row = conn.execute("SELECT revision_seq FROM alerts WHERE alert_id=? AND mode=?", (aid, claims["mode"])).fetchone()
                if not row:
                    conn.close()
                    return self._send_err(404, "ERR_NOT_FOUND", "Alert not found", claims["mode"])
                exp_rev = body.get("expected_revision_seq")
                if exp_rev is not None:
                    try:
                        exp_rev = int(exp_rev)
                    except (TypeError, ValueError):
                        conn.close()
                        return self._send_err(400, "ERR_VALIDATION_FAILED", "expected_revision_seq must be an integer", claims["mode"])
                    if exp_rev != row["revision_seq"]:
                        conn.close()
                        return self._send_err(409, "ERR_STALE_REVISION", "Alert changed since you loaded it; reload and retry", claims["mode"])
                new_rev = row["revision_seq"] + 1
                conn.execute("UPDATE alerts SET lifecycle_state='CANCELED', revision_seq=? WHERE alert_id=? AND revision_seq=?", (new_rev, aid, row["revision_seq"]))
                append_audit(conn, "BC-2", claims["mode"], claims["sub"], claims["role"], "ALERT_CANCELED", aid, {"rev": new_rev})
                conn.commit()
                conn.close()
            SSE_EVENT_BUS.publish(claims["mode"], "alert_cancelled", {"alert_id": aid, "revision_seq": new_rev})
            return self._send_json(200, {"alert_id": aid, "lifecycle_state": "CANCELED", "revision_seq": new_rev, "mode": claims["mode"]}, mode=claims["mode"])

        m_rep = re.fullmatch(r"/v1/responder/sos/([^/]+)/reply", path)
        if m_rep:
            claims = self._require(("RESPONDER",))
            if not claims:
                return
            sid = m_rep.group(1)
            target_state = body.get("target_state", "RESPONDER_ACK")
            eta = body.get("eta_minutes")
            cad_verified = bool(body.get("cad_feed_verified", False))
            note = body.get("reply_text", "Responder reviewing incident.")
            if eta and not cad_verified:
                note = f"{note} [Ungrounded manual ETA stripped per CON-22]"
            with DB_LOCK, db(self.server.db_path) as conn:
                row = conn.execute("SELECT revision_seq, sos_state FROM sos_packets WHERE sos_id=? AND mode=?", (sid, claims["mode"])).fetchone()
                if not row:
                    conn.close()
                    return self._send_err(404, "ERR_NOT_FOUND", "SOS not found", claims["mode"])
                if row["sos_state"] == "CANCELED":
                    conn.close()
                    return self._send_err(409, "ERR_STALE_REVISION", "SOS already CANCELED", claims["mode"])
                exp_rev = body.get("expected_revision_seq")
                if exp_rev is not None:
                    try:
                        exp_rev = int(exp_rev)
                    except (TypeError, ValueError):
                        conn.close()
                        return self._send_err(400, "ERR_VALIDATION_FAILED", "expected_revision_seq must be an integer", claims["mode"])
                    if exp_rev != row["revision_seq"]:
                        conn.close()
                        return self._send_err(409, "ERR_STALE_REVISION", "SOS changed since you loaded it; reload and retry", claims["mode"])
                new_rev = row["revision_seq"] + 1
                conn.execute("UPDATE sos_packets SET sos_state=?, revision_seq=? WHERE sos_id=? AND revision_seq=?", (target_state, new_rev, sid, row["revision_seq"]))
                append_audit(conn, "BC-5", claims["mode"], claims["sub"], claims["role"], f"SOS_{target_state}", sid, {"note": note})
                conn.commit()
                conn.close()
            return self._send_json(200, {"sos_id": sid, "sos_state": target_state, "revision_seq": new_rev, "reply_text": note, "mode": claims["mode"]}, mode=claims["mode"])

        if path == "/v1/curator/ingest":
            claims = self._require(("CURATOR", "SUPERVISOR"))
            if not claims:
                return
            mode = claims["mode"]
            raw_text = str(body.get("raw_text", ""))[:2000]
            neg = any(w in raw_text.lower() for w in ("not ", "no ", "ain't", "false alarm", "wait no"))
            hid = str(uuid.uuid4())
            with DB_LOCK, db(self.server.db_path) as conn:
                conn.execute(
                    "INSERT INTO curator_queue VALUES (?,?,?,?,?,?,?,?,?)",
                    (hid, mode, body.get("source_family_id", "whatsapp-sim"), body.get("parish", "POS"), raw_text, 1 if neg else 0, json.dumps(["negation"] if neg else []), "PENDING_REVIEW", utc_now()),
                )
                conn.commit()
                conn.close()
            return self._send_json(201, {"hypothesis_id": hid, "has_negation": neg, "mode": mode}, mode=mode)

        if path == "/v1/utilities/outages":
            claims = self._require(("CURATOR", "SUPERVISOR"))
            if not claims:
                return
            mode = claims["mode"]
            ac = body["asset_code"]
            with DB_LOCK, db(self.server.db_path) as conn:
                conn.execute(
                    "INSERT OR REPLACE INTO utility_notices VALUES (?,?,?,?,?,?,?)",
                    (ac, mode, body["utility"], body["title"], body["parish"], body["status"], utc_now()),
                )
                conn.commit()
                conn.close()
            return self._send_json(200, {"asset_code": ac, "status": body["status"], "mode": mode}, mode=mode)

        if path == "/v1/sos":
            hdr_mode = self.headers.get("X-Echo-Mode") or "SIMULATED"
            if hdr_mode == "LIVE_AUTHORIZED":
                return self._send_err(403, "ERR_LIVE_NOT_AUTHORIZED", "LIVE_AUTHORIZED disabled", hdr_mode)
            claims = self._require(("DEVICE_CLIENT", "CITIZEN_USER"))
            if not claims:
                return
            if not RATE.allow(("sos", claims["sub"]), 5, 60):
                return self._send_err(429, "ERR_RATE_LIMITED", "Too many SOS requests; call or text 999 directly if this is urgent", claims["mode"])
            mode = claims["mode"]
            user_id = claims["sub"]
            ikey = self.headers.get("Idempotency-Key") or str(uuid.uuid4())
            req_sha = hashlib.sha256(raw_bytes).hexdigest()
            with DB_LOCK, db(self.server.db_path) as conn:
                existing = conn.execute("SELECT response_body_json, request_sha256 FROM api_idempotency_ledger WHERE idempotency_key=? AND endpoint='/v1/sos' AND actor_id=?", (ikey, user_id)).fetchone()
                if existing:
                    conn.close()
                    if existing["request_sha256"] != req_sha:
                        return self._send_err(422, "ERR_IDEMPOTENCY_KEY_REUSED", "This Idempotency-Key was already used with a different request", mode)
                    return self._send_json(202, json.loads(existing["response_body_json"]), mode=mode)
                sid = str(uuid.uuid4())
                conn.execute(
                    "INSERT INTO sos_packets VALUES (?, ?, ?, ?, ?, ?, ?, ?, 'PLATFORM_RECEIVED', 1, ?)",
                    (sid, mode, user_id, str(body.get("need_type", "TRAPPED_FLOOD"))[:60], str(body.get("landmark_text", ""))[:300], 1 if body.get("media_attached_local") else 0, 1 if body.get("media_consented") else 0, 1 if body.get("family_consented", True) else 0, utc_now()),
                )
                resp = {"sos_id": sid, "mode": mode, "sos_state": "PLATFORM_RECEIVED", "disclaimer": "LOGGED BY PLATFORM — NO RESPONDER YET. Call/SMS 999 directly if able."}
                conn.execute("INSERT INTO api_idempotency_ledger VALUES (?, '/v1/sos', ?, ?, 202, ?)", (ikey, user_id, req_sha, json.dumps(resp)))
                append_audit(conn, "BC-5", mode, user_id, "CITIZEN_USER", "SOS_PLATFORM_RECEIVED", sid, resp)
                conn.commit()
                conn.close()
            return self._send_json(202, resp, mode=mode)

        if path == "/v1/cms/categories":
            claims = self._require(("CHIEF_EDITOR", "CMS_ADMIN"))
            if not claims:
                return
            cats = body.get("categories") or []
            filtered = [c.strip() for c in cats if c.strip() and c.strip().lower() != "weather"]
            if not filtered:
                return self._send_err(400, "ERR_VALIDATION_FAILED", "At least one category required", claims["mode"])
            with DB_LOCK, db(self.server.db_path) as conn:
                conn.execute("DELETE FROM cms_categories")
                for idx, lbl in enumerate(filtered, 1):
                    conn.execute("INSERT INTO cms_categories VALUES (?,?,?,1)", (lbl, lbl, idx))
                append_audit(conn, "BC-7", claims["mode"], claims["sub"], claims["role"], "CMS_CATEGORIES_UPDATED", "cms_categories", {"categories": filtered})
                conn.commit()
                conn.close()
            return self._send_json(200, {"categories": filtered, "mode": claims["mode"]}, mode=claims["mode"])

        if path == "/v1/cms/stories":
            claims = self._require(("WRITER", "SIGN_PRODUCER", "CHIEF_EDITOR"))
            if not claims:
                return
            sid = str(uuid.uuid4())
            tsl_id = body.get("tsl_track_id")
            if body.get("has_baked_overlays"):
                return self._send_err(422, "ERR_BAKED_OVERLAY_DETECTED", "Layer C images must contain zero baked-in overlays (Gate 2)", claims["mode"])
            is_brk = 1 if body.get("is_breaking") else 0
            is_live_strm = 1 if body.get("is_live_stream") else 0
            is_live_eff = 1 if (is_brk or is_live_strm) else 0
            with DB_LOCK, db(self.server.db_path) as conn:
                conn.execute(
                    """INSERT INTO news_stories VALUES (?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,1,?,?,?)""",
                    (
                        sid, claims["mode"], body.get("category_slug", "Politics"),
                        body["headline"], body["summary"], body.get("body_markdown", body["summary"]),
                        body.get("image_url", "/assets/story_studio_anchor.jpg"),
                        body.get("image_alt_text", "Clean Layer C editorial photo"),
                        int(body.get("duration_sec", 60)), tsl_id,
                        1 if body.get("is_lead_carousel") else 0, int(body.get("lead_rank", 1)),
                        is_live_eff, is_brk,
                        "A11Y_REVIEW", utc_now(),
                        body.get("video_clip_url"), is_live_strm,
                    ),
                )
                append_audit(conn, "BC-7", claims["mode"], claims["sub"], claims["role"], "CMS_STORY_CREATED", sid, {"headline": body["headline"]})
                conn.commit()
                conn.close()
            return self._send_json(201, {"story_id": sid, "lifecycle_state": "A11Y_REVIEW", "revision_seq": 1, "mode": claims["mode"]}, mode=claims["mode"])

        m_sync_put = re.fullmatch(r"/v1/cms/sync/([^/]+)", path)
        if m_sync_put:
            claims = self._require(("SIGN_PRODUCER", "CHIEF_EDITOR", "CMS_ADMIN"))
            if not claims:
                return
            sid = m_sync_put.group(1)
            sign_lang = str(body.get("sign_language") or "TSL").strip().upper()
            cues = body.get("cues") or []
            with DB_LOCK, db(self.server.db_path) as conn:
                if not conn.execute("SELECT 1 FROM news_stories WHERE story_id=?", (sid,)).fetchone():
                    conn.close()
                    return self._send_err(404, "ERR_NOT_FOUND", "Story not found", claims["mode"])
                manifest = _upsert_sync_manifest(conn, sid, sign_lang, cues, claims["sub"], claims["role"], claims["mode"], write_audit=True)
                conn.commit()
                conn.close()
            return self._send_json(200, manifest, mode=claims["mode"])

        m_sync_auto = re.fullmatch(r"/v1/cms/sync/([^/]+)/auto-generate", path)
        if m_sync_auto:
            claims = self._require(("SIGN_PRODUCER", "CHIEF_EDITOR", "CMS_ADMIN"))
            if not claims:
                return
            sid = m_sync_auto.group(1)
            sign_lang = str(body.get("sign_language") or "TSL").strip().upper()
            use_ollama = bool(body.get("use_ollama_vlm", False))
            ollama_model = str(body.get("ollama_model") or "qwen2.5vl:7b").strip()
            with DB_LOCK, db(self.server.db_path) as conn:
                row = conn.execute(
                    """SELECT s.story_id, s.headline, s.summary, s.video_clip_url, t.stream_url
                       FROM news_stories s LEFT JOIN tsl_sign_tracks t ON s.tsl_track_id=t.tsl_track_id
                       WHERE s.story_id=?""",
                    (sid,),
                ).fetchone()
                conn.close()
            if not row:
                return self._send_err(404, "ERR_NOT_FOUND", "Story not found", claims["mode"])
            subj_slug = os.path.basename(row["video_clip_url"] or "")
            sign_slug = os.path.basename(row["stream_url"] or "")
            streams_dir = os.path.join(STATIC_DIR, "assets", "streams")
            subj_path = os.path.join(streams_dir, subj_slug) if subj_slug else ""
            sign_path = os.path.join(streams_dir, sign_slug) if sign_slug else ""
            if not (subj_path and os.path.isfile(subj_path) and sign_path and os.path.isfile(sign_path)):
                return self._send_err(422, "ERR_MISSING_STREAM_PAIR", "Both Subject MP4 and Signer MP4 are required for auto-sync", claims["mode"])
            import subprocess, sys, tempfile
            venv_py = os.environ.get("INCLUSAVE_SYNC_PYTHON", "").strip()
            py_exe = venv_py if (venv_py and os.path.isfile(venv_py)) else sys.executable
            worker_py = os.path.join(os.path.dirname(os.path.abspath(__file__)), "caption_sync_worker.py")
            with tempfile.TemporaryDirectory() as tmpd:
                cmd = [
                    py_exe, worker_py,
                    "--subject", subj_path,
                    "--signer", sign_path,
                    "--sign-lang", sign_lang,
                    "--story-id", sid,
                    "--fallback-caption", f"{row['headline']}. {row['summary']}",
                    "--out-dir", tmpd,
                ]
                if use_ollama:
                    cmd += ["--ollama-vlm", ollama_model]
                proc = subprocess.run(cmd, capture_output=True, text=True, timeout=180)
                if proc.returncode != 0:
                    return self._send_err(500, "ERR_SYNC_WORKER_FAILED", (proc.stderr or proc.stdout or "Worker failed")[-400:], claims["mode"])
                prefix = re.sub(r"[^a-zA-Z0-9_-]+", "_", sid)
                m_file = os.path.join(tmpd, f"{prefix}_sync_manifest.json")
                if not os.path.isfile(m_file):
                    return self._send_err(500, "ERR_SYNC_WORKER_NO_OUTPUT", "Worker produced no manifest", claims["mode"])
                with open(m_file, "r", encoding="utf-8") as mf:
                    generated = json.load(mf)
            with DB_LOCK, db(self.server.db_path) as conn:
                saved = _upsert_sync_manifest(conn, sid, generated.get("sign_language") or sign_lang, generated.get("cues") or [], claims["sub"], claims["role"], claims["mode"], write_audit=True)
                conn.commit()
                conn.close()
            saved["asr_method"] = generated.get("asr_method")
            saved["segmentation_method"] = generated.get("segmentation_method")
            saved["signer_caption_method"] = generated.get("signer_caption_method")
            saved["pose_file_bytes"] = generated.get("pose_file_bytes", 0)
            return self._send_json(200, saved, mode=claims["mode"])

        m_cue_appr = re.fullmatch(r"/v1/cms/sync/([^/]+)/cues/([^/]+)/approve", path)
        if m_cue_appr:
            claims = self._require(("SIGN_PRODUCER", "CHIEF_EDITOR", "CMS_ADMIN"))
            if not claims:
                return
            sid, cid = m_cue_appr.group(1), m_cue_appr.group(2)
            signer_caption = str(body.get("signer_caption") or "").strip()
            signer_gloss = str(body.get("signer_gloss") or "").strip()
            with DB_LOCK, db(self.server.db_path) as conn:
                row = conn.execute("SELECT * FROM caption_sync_manifests WHERE story_id=?", (sid,)).fetchone()
                if not row:
                    conn.close()
                    return self._send_err(404, "ERR_NOT_FOUND", "Sync manifest not found", claims["mode"])
                cues = json.loads(row["cues_json"] or "[]")
                matched = False
                for c in cues:
                    if c.get("cue_id") == cid:
                        c["signed_verified"] = True
                        if signer_caption:
                            c["signer_caption"] = signer_caption
                        if signer_gloss:
                            c["signer_gloss"] = signer_gloss
                        c["sign_activity_score"] = max(float(c.get("sign_activity_score") or 0.0), 0.95)
                        c["provenance"] = f"DEAF_PANEL_VERIFIED ({claims['sub']})"
                        matched = True
                        break
                if not matched:
                    conn.close()
                    return self._send_err(404, "ERR_NOT_FOUND", "Cue not found", claims["mode"])
                manifest = _upsert_sync_manifest(conn, sid, row["sign_language"], cues, claims["sub"], claims["role"], claims["mode"], write_audit=True)
                conn.commit()
                conn.close()
            return self._send_json(200, manifest, mode=claims["mode"])

        m_trans = re.fullmatch(r"/v1/cms/stories/([^/]+)/transition", path)
        if m_trans:
            claims = self._require(("CHIEF_EDITOR", "SIGN_PRODUCER", "CMS_ADMIN"))
            if not claims:
                return
            sid = m_trans.group(1)
            action = body.get("action")
            exp_rev = int(body.get("expected_revision_seq", 1))
            with DB_LOCK, db(self.server.db_path) as conn:
                row = conn.execute(
                    """SELECT s.*, t.comprehension_status AS tsl_status
                       FROM news_stories s LEFT JOIN tsl_sign_tracks t ON s.tsl_track_id=t.tsl_track_id
                       WHERE s.story_id=? AND s.mode=?""",
                    (sid, claims["mode"]),
                ).fetchone()
                if not row:
                    conn.close()
                    return self._send_err(404, "ERR_NOT_FOUND", "Story not found", claims["mode"])
                if row["revision_seq"] != exp_rev:
                    conn.close()
                    return self._send_err(409, "ERR_STALE_REVISION", f"Expected rev {exp_rev}, got {row['revision_seq']}", claims["mode"])
                if action == "APPROVE_AND_PUBLISH":
                    if claims["role"] not in ("CHIEF_EDITOR",):
                        conn.close()
                        return self._send_err(403, "ERR_INSUFFICIENT_SCOPE", "Only CHIEF_EDITOR may publish", claims["mode"])
                    if row["tsl_track_id"] and row["tsl_status"] != "DEAF_PANEL_APPROVED":
                        conn.close()
                        return self._send_err(422, "ERR_TSL_UNVETTED", "TSL clip must be DEAF_PANEL_APPROVED before publishing (A15)", claims["mode"])
                    if row["video_clip_url"]:
                        mrow = conn.execute("SELECT cues_json, gate_status FROM caption_sync_manifests WHERE story_id=?", (sid,)).fetchone()
                        mcues = json.loads(mrow["cues_json"] or "[]") if mrow else []
                        if not mcues:
                            conn.close()
                            return self._send_err(422, "ERR_UNCAPTIONED_VIDEO", "No video streams unless captioned: upload or auto-generate synced captions first", claims["mode"])
                        if mrow["gate_status"] != "VERIFIED_STREAMABLE":
                            conn.close()
                            return self._send_err(422, "ERR_CAPTION_GATE", f"Caption gate is {mrow['gate_status']}: every cue must be signed and verified by the Deaf panel before publishing", claims["mode"])
                    new_state = "PUBLISHED"
                elif action == "EMERGENCY_TAKEDOWN":
                    new_state = "TAKEDOWN"
                else:
                    conn.close()
                    return self._send_err(400, "ERR_VALIDATION_FAILED", f"Unknown action {action}", claims["mode"])
                new_rev = exp_rev + 1
                conn.execute("UPDATE news_stories SET lifecycle_state=?, revision_seq=?, published_at_utc=? WHERE story_id=?", (new_state, new_rev, utc_now(), sid))
                append_audit(conn, "BC-7", claims["mode"], claims["sub"], claims["role"], f"CMS_{new_state}", sid, {"rev": new_rev})
                conn.commit()
                conn.close()
            SSE_EVENT_BUS.publish(claims["mode"], "story_published", {"story_id": sid, "lifecycle_state": new_state, "revision_seq": new_rev})
            return self._send_json(200, {"story_id": sid, "lifecycle_state": new_state, "revision_seq": new_rev, "mode": claims["mode"]}, mode=claims["mode"])

        return self._send_err(404, "ERR_NOT_FOUND", "Unknown POST")
