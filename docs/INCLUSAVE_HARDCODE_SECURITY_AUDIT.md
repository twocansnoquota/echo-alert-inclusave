# Inclusave — Hard-Coded Values, Data Ownership, Robustness & Ambient AI Privacy Audit

> **Scope:** Full-stack audit of `android-app` (Jetpack Compose / Media3) and `backend` (`server.py` / Mission Control CMS).
> **Date:** 2027-01-01 · **Version Audited:** `2.0.0-cinematic` (`versionCode=2`)

---

## 1. Classification Matrix: Hard-Coded Values → Target Architecture

Every hard-coded literal found in the codebase has been classified into its proper architectural tier:

### A. Must Be Programmatically Generated (Runtime / Dynamic)

| Current Hard-Code | Location | Issue | Remediation |
|---|---|---|---|
| `0.38f` scrubber bar width | `WrapperComponents.kt` (`LeadStoryCard`), `AlertsHubScreen.kt` | Fake static progress bar never reflects real playback | Compute `(subjectPosMs.toFloat() / durationMs.coerceAtLeast(1L)).coerceIn(0f, 1f)` live from ExoPlayer state |
| `"00:24"` recording timer | `CampaignsScreen.kt:829` | Static string during recording preview | Drive from live `LaunchedEffect(isRecording)` elapsed-seconds ticker formatted `MM:SS` |
| `"999 - Online"` chip | `AlertsHubScreen.kt:579` | Hard-coded T&T emergency number & static `"Online"` status | Derive number dynamically from `LanguagePackManager.activeTerritory().emergencyNumber` + real connectivity state (`!simulateOffline`) |
| `"Arima Main Rd, Upper Floor"` | `MainActivity.kt:521` | Hard-coded default SOS landmark | Load from user's on-device saved profile (`EchoPrefs`) or reverse-geocoded GPS; default to empty prompt if unset |
| `"8m ago"`, `"22m ago"`, `"1h ago"` | `AlertsHubScreen.kt` | Static relative timestamps on alerts | Store ISO-8601 UTC `publishedAtUtc` and compute relative age dynamically (`formatRelativeAge(publishedAtUtc)`) |
| Session/Request IDs & Nonces | `WrapperApiClient.kt` | Missing idempotency / correlation IDs | Generate `UUID.randomUUID()` per SOS / ambient classification request |

---

### B. Must Live in On-Device Local Database (Encrypted SQLite / Room / `EncryptedSharedPreferences`)

| Data Domain | Current State | Target Local Store | Why On-Device |
|---|---|---|---|
| Saved Stories & Offline Captions | `SharedPreferences` string set (`savedIds`) | Local SQLite / Room table `saved_stories` | Full offline reading & TSL caption access during network/power outages |
| Emergency Contacts & SOS Profile | `SharedPreferences` plaintext | `EncryptedSharedPreferences` (Android Keystore AES-256-GCM) | Protects PII (home address, medical notes, family phone numbers) |
| Offline CAP Alert Queue & Pending SOS | Single `pendingSos` string | Local transactional queue (`pending_sos_queue`) | Zero-loss retry with exponential backoff when cellular/Wi-Fi drops |
| Ambient Alert History & User Consent Ledger | In-memory `MutableStateFlow` (lost on restart) | Local DB table `ambient_events` + `consent_ledger` | Auditable user consent history + persistent DHH visual alert log |
| Cached Home Feed & Territory Language Packs | In-memory + single JSON cache | Local SQLite cache with TTL & ETag | Instant cold-start rendering even with zero connectivity |

---

### C. Must Be Server-Driven (Inclusave Backend `/api/*` & Mission Control CMS)

| Data Domain | Current State | Target Server Endpoint | Benefit |
|---|---|---|---|
| **Feature Flags** (`learn_enabled`, `campaigns_enabled`, `ambient_ai_upload_enabled`) | Hard-coded in Kotlin UI | `GET /api/config` (with safe local fallback in `InclusaveConfig.kt`) | Instant kill-switch or phased rollout without forcing an APK rebuild |
| **Server Base URL & Environment Presets** | `EchoCore.kt:194` (`192.168.100.143:8121`), `EchoUi.kt` | `BuildConfig` + `GET /api/config` + signed bootstrap beacon | Eliminates LAN IP leakage in production builds |
| **Alerts Hub Entries** (Weather, Roads, Utilities, Community) | 22 hard-coded `CalmAlertEntry` objects in `AlertsHubScreen.kt` | `GET /api/alerts/hub?territory=TT` | Real-time moderation, expiration, and multi-territory localization |
| **Verified News Stories, TSL Streams & Sync Manifests** | `DemoSeedData` fallback + `/api/home` | `GET /api/home` with `If-None-Match` ETag + HMAC signature | Ensures only Deaf-Panel-approved TSL streams reach users |
| **Ambient Sound Classifier Queue** | Simulated UI string in `AmbientSoundListener.kt` | `POST /api/ambient/classify` (zero-retention, spectral-first) | Real AI/human-in-the-loop classification pipeline |
| **OTA App Update Manifest** | Hard-coded path `/api/ota/latest` | Signed `GET /api/ota/latest` with SHA-256 + Ed25519 signature check | Prevents supply-chain APK tampering |

---

### D. Must Come From External Third-Party Authorities (Ingested & Verified by Backend)

| Signal / Feed | External Authority (T&T / Global) | Ingestion Pattern |
|---|---|---|
| Severe Weather & Tropical Cyclone Alerts | **TTMS (Trinidad & Tobago Meteorological Service)** / WMO CAP XML | Backend polls CAP 1.2 XML feed every 60s → verifies schema → signs & broadcasts to Inclusave clients |
| National Disaster & Flood Bulletins | **ODPM (Office of Disaster Preparedness & Management)** / FEMA IPAWS / GDACS | Backend CAP aggregator with automatic geofence matching |
| Power & Water Outages | **T&TEC** / **WASA** official outage feeds | Scheduled backend adapter → normalized `Utilities` alert category |
| Seismic / Tsunami Warnings | **UWI Seismic Research Centre** / **PTWC** | Webhook / GeoJSON feed → immediate Tier-4 Echo Alert trigger |
| Emergency 999 / 911 Relay | **National E999 / Twilio Programmable SMS / NG911 RTT** | Server-side authenticated relay with delivery receipts |

---

## 2. Robustness & Security Hardening Audit

| Area | Current Gap | Recommended & Implemented Hardening |
|---|---|---|
| **Transport Security** | Cleartext HTTP (`http://192.168...`) permitted globally | Enforce HTTPS + TLS 1.3 in release builds via `network_security_config.xml`; allow cleartext only for `debug` LAN/emulator builds |
| **API Authentication & Rate Limiting** | Public POST endpoints lack per-device rate limits & HMAC verification | Add `X-Inclusave-Signature` verification, per-IP token bucket rate limiting, and strict JSON payload size caps (`<= 64 KB` for metadata) |
| **HTTP Security Headers** | Basic CORS/JSON headers | Emit `X-Content-Type-Options: nosniff`, `X-Frame-Options: DENY`, `Referrer-Policy: no-referrer`, and `Cache-Control: no-store` on sensitive endpoints |
| **OTA Update Integrity** | SHA-256 verified if provided | Require mandatory SHA-256 + APK signing certificate match before `PackageInstaller.Session` commit |
| **PII & Log Hygiene** | Risk of logging landmarks/audio metadata in debug logs | Strip PII from `Log.*` in release builds; zero out temporary audio buffers immediately after inference |
| **Resilient Offline State** | Feature flags / config fail silently if offline | Persist last-known-good `InclusaveConfig` snapshot locally so offline restarts preserve safe defaults |

---

## 3. Privacy-by-Design Ambient AI Architecture (Protecting User Data Rights)

Because Inclusave's **Ambient** sound monitor runs continuously for Deaf & Hard-of-Hearing users, **microphone data rights are non-negotiable**:

1. **On-Device AI First (Zero Cloud Dependency for Detection):**
   - Run lightweight on-device acoustic inference (**YAMNet / Silero VAD / TFLite Audio Classifier** + Goertzel emergency-frequency guard) entirely inside volatile RAM.
   - **Raw continuous audio is NEVER written to disk and NEVER streamed to any server.**
2. **Spectral-Fingerprint-First Classification (Data Minimization):**
   - When a user wants Inclusave to identify an unknown sound, extract a **non-reconstructible acoustic feature vector** (dominant frequency bands, RMS envelope, zero-crossing rate, spectral centroid, duration) on-device. Speech cannot be reconstructed from these summary features!
3. **Explicit, Granular, Per-Submission Opt-In Consent:**
   - Default consent is **OFF** (`false`) and resets after every single submission (never silently re-used).
   - User can choose between **Spectral Fingerprint Only (Recommended — No Voice)** or **5s Zero-Retention Clip** (explicitly warned that speech may be present).
4. **Zero-Retention Server Contract & Right to Erasure:**
   - Server endpoint `POST /api/ambient/classify` enforces `X-Inclusave-Retention: zero-retention`, strips IP/device identifiers, returns a classification receipt ID, and purges raw payloads immediately after inference.
   - On-device RAM buffer is overwritten (`Arrays.fill(buf, 0)`) the instant classification completes or is cancelled.
5. **Visual Transparency Indicator:**
   - Whenever the microphone is active, the pulsing **Ambient** badge remains visibly anchored on screen so the user always knows listening state at a glance.

---

## 4. Immediate Remediations Applied in This Pass

1. **New `InclusaveConfig.kt`** — Centralizes feature flags (`learnEnabled = false`, `campaignsEnabled = false`, `ambientCloudClassifyEnabled = true`), server-driven `/api/config` hydration with safe offline persistence, and removes hard-coded LAN assumptions from UI logic.
2. **Privacy-Hardened `AmbientSoundListener.kt`** — Implements `AmbientPrivacyGuard` (real acoustic spectral-feature extraction, zero-retention consent contract, automatic RAM wipe, live POST to `/api/ambient/classify` with graceful local fallback, and per-submission consent reset).
3. **Dynamic UI Remediations** — Replaced hard-coded `0.38f` scrubber in `LeadStoryCard` & `AlertsHubScreen` with live playback progress; replaced `"999 - Online"` with territory-aware `${territory.emergencyNumber} - ${onlineStatus}`; replaced `"00:24"` with live elapsed timer; renamed `"Listener"` → **`"Ambient"`** in `AlertsHubScreen`.
4. **Backend Hardening (`backend/server.py`)** — Added `GET /api/config`, `POST /api/ambient/classify` (zero-retention acoustic classifier), and standard HTTP security headers (`X-Content-Type-Options`, `X-Frame-Options`, `Referrer-Policy`).
5. **Non-Destructive Deactivation of Learn & Campaigns** — Preserved `P2StudyScreen.kt` and `CampaignsScreen.kt` intact in the repository while cleanly deactivating the **Learn** nav tab, swipe route, and all **Campaign** entry points via `InclusaveConfig`.
