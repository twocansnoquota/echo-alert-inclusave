# Inclusave — Technical Note

**Team:** Red dot | **Track:** INCLUDE-TT | **Version:** `2.0.0-cinematic` | **Code License:** Apache 2.0 | **Docs License:** CC BY 4.0

---

## 1. System Architecture & Technology Stack
**Inclusave** is an open-source, Deaf and Hard-of-Hearing (DHH)-first civic media, privacy-first Ambient AI, and emergency alerting platform built on three decoupled layers:

1. **Android Native Client (`android-app/`, Kotlin + Jetpack Compose + Material 3 + AndroidX Media3):**
   - `DualFeedPlayer.kt` & `InclusaveVideoCache.kt`: Clipped `TextureView` dual-video Media3 `ExoPlayer` rendering backed by a shared **150 MB LRU `SimpleCache`** (`CacheDataSource.Factory`) and **Cloudflare R2** CDN URL resolution (`resolveStreamUrl`) with automatic origin fallback. Supports smooth spring-animated transitions between Portrait Top/Bottom stacking (`↕`) and Landscape Side-by-Side (`↔`), reversible **HD Aspect-Lock** (`applyAspectLockMatrix` — zero stretching on resize/rotation), micro-rate `±4%` zero-chop drift sync, independent tap-to-pause/replay, literal below-video captions, Cinema Mode, and a **Universal `💬` DHH Comments Overlay** across all playback formats.
   - `EmergencyOverlaySystem.kt`: Global persistent floating red Emergency Banner across every user screen (except Alerts Hub) + **Zero-Scroll Emergency Particulars Modal** with live TSL Sign Interpreter video in both Portrait and Landscape, requiring deliberate 2-step acknowledgment to clear locally.
   - `AmbientSoundListener.kt` & `OpenSourceAiEngines.kt`: On-device 16 kHz PCM (`AudioRecord`) Goertzel DSP listener in volatile RAM + opt-in, battery-gated adapters for **YAMNet (TFLite)**, **PANNs (ONNX)**, **Silero VAD + whisper.cpp**, **OASIS CAP 1.2 XML** parser, **Offline TSL Emergency Sign Vector Index** (`< 50 ms` local lookup), and privacy-first spectral classification (`POST /api/ambient/classify`).
   - `InclusaveConfig.kt` & `LanguagePackManager.kt`: Hard-wired `BuildConfig.API_BASE_URL` (no user-entered server URL in consumer Settings), server-driven feature flags & Cloudflare R2 CDN config (`GET /api/config`), strict anti-spoofing `<node>.missioncontrol.inclusave.org` host allowlist, and 4 bundled Android XML language packs (`en`, `es`, `fr`, `pt`) across 32+ territory profiles.

2. **Mobile Web Preview & 10-Screen Mission Control CMS (`backend/static/`):**
   - Vanilla HTML5/CSS3/ES6 JS (`index.html`, `mission_control.html`, `mission_control.js`, `dual_feed.js`, `alerts_hub.html`) with live SQLite + SSE alert dispatch (`/api/mc/dispatch-alert`, `/api/mc/clear-alert`), Cloudflare R2 CDN manager (`MC-08`), and signed public alert node link generator.

3. **Backend API & Caption-Sync Worker (`backend/server.py`, `backend/caption_sync_worker.py`):**
   - Python `ThreadingHTTPServer`, SQLite WAL (`PRAGMA foreign_keys = ON`, `busy_timeout = 5000`, composite indexes), SHA-256 hash-chained `audit_event_log`, HMAC-SHA256 bearer tokens with `exp` claims, `X-Echo-Signature` response signing, `< 1s` SSE push (`/v1/events/stream`), protected RFC 9110 byte-range MP4 streaming, zero-retention `/api/ambient/classify`, and anti-spoofing public node endpoints (`/api/public/node/<node>/dispatch` & `/clear` enforcing HMAC-SHA256 + ±120s timestamp skew + single-use replay-blocking nonces).
   - Optional local Caption-Sync Worker (`caption_sync_worker.py`) chaining `ffmpeg` (90s timeout), `faster-whisper`, `MediaPipe`, DTW, and local `Ollama` (`qwen2.5vl:7b`) gated by a mandatory **Deaf Panel Review Queue**.

---

## 2. Data Sources & Truthful Disclosure
- All news stories, weather advisories, alerts, community posts, and sample videos in the hackathon build are **synthetic demonstration data** (`mode = SIMULATED`).
- No personal citizen data and no live ODPM or TTMS emergency feeds are connected (`LIVE_AUTHORIZED_ENABLED = False` pending formal agency MOUs).
- Contextual TSL Learn and Community Campaigns modules remain preserved in the codebase behind server-driven feature flags (`learn_enabled = false`, `campaigns_enabled = false` in `/api/config`) for focused judging.

---

## 3. Evaluation & Hardware Device Efficiency Telemetry
Evaluated live on a physical mid-range Android device (**Samsung Galaxy A12 `SM_A125M`**, ARM64, Wi-Fi):
- **Active Dual-Video Playback (Opt-In AI OFF):** `89.6%` CPU across cores, `15 ms` GPU frame time (`60 fps`), `148.0 MB` TOTAL PSS (`24.4 MB` Graphics/GL+EGL), `8` attached Views.
- **Idle / Baseline Launch:** `106.8 MB` TOTAL PSS, `-43 mA` current draw, `31.4 °C` battery temperature.
- **Battery Protection Policy:** Heavy neural models (`YAMNet`, `PANNs`, `Silero VAD + whisper.cpp`) default to **OFF** and require explicit user opt-in via a Battery Usage Notice dialog disclosing estimated hourly drain (`~2.5%–3.4%/hr`).

---

## 4. Security Hardening & Known Limitations
- **Verified Hardenings:** Per-connection SQLite `PRAGMA foreign_keys = ON`, composite indexes, malformed JSON `400 ERR_BAD_JSON` handling, invalid token `401` guard, Windows case-insensitive stream download block (`403`), `realpath` + `commonpath` static traversal guard, RFC 9110 suffix byte-range support, `ffmpeg` 90s timeout, `--push-url` SSRF guard, and HMAC-SHA256 + timestamp + single-use nonce verification on public `<node>.missioncontrol.inclusave.org` endpoints.
- **Known Limitations (Clearly Disclosed for Production Rollout):**
  1. `POST /v1/auth/demo-token` is open for local/hackathon evaluation only and must be replaced with agency OIDC/OAuth2 + MFA before production.
  2. Closed-app background wakeup requires FCM (Android) and VAPID Web Push (Web) alongside the current foreground SSE stream.
  3. Optional neural model weights are not committed to Git; deployments load quantized open-source weights locally.
