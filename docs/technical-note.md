# Echo Alert × Inclusave — Technical Note

**Team:** Red dot | **Track:** INCLUDE-TT | **Code License:** Apache 2.0 | **Docs License:** CC BY 4.0

---

## 1. System Architecture & Technology Stack
**Echo Alert × Inclusave** is an open-source, Deaf and Hard-of-Hearing (DHH)-first emergency alerting, environmental sound listening, and dual-feed Trinidad & Tobago Sign Language (TSL) platform built on three decoupled layers:

1. **Android Native Client (`android-app/`, Kotlin + Jetpack Compose + Material 3 + AndroidX Media3):**
   - `DualFeedPlayer.kt` (`DualFeedStoryReader` + `UniversalDualVideoBox`): Clipped `TextureView` dual-video Media3 `ExoPlayer` rendering across Home, Story Reader, Learn (`/p2`), and Alerts Hub. Supports portrait Top & Bottom stacking, landscape immediate Side-by-Side display, arbitrary pane ordering (`⇅ Swap`), independent tap-to-pause/replay with zero-lag `syncNonce` resync, shared timeline controls, literal below-video closed captions (`S`/`M`/`L`, `TSL`/`Audio`/`Both`, `Classic`/`Amber`, `Gloss`), Cinema Mode, and Before/After `Upres` comparison slider.
   - `AmbientSoundListener.kt`: On-device 16 kHz PCM (`AudioRecord`) Goertzel DSP listener for smoke alarms (`2800–3800 Hz`), sirens (`650–1800 Hz`), horns, doorbells, and loud shouts—100% in volatile RAM with zero cloud audio upload.
   - `OpenSourceAiEngines.kt`: Opt-in, battery-gated adapters for **YAMNet (TFLite)**, **PANNs (CNN14-MobileNetV2 ONNX)**, **Silero VAD + whisper.cpp** offline shout-to-caption, **OASIS CAP 1.2 XML** parser, **Offline TSL Emergency Sign Vector Index** (`< 50 ms` local lookup), and live `DeviceTelemetryProfiler`.
   - `EchoCore.kt` / `EchoUi.kt`: 4 Android notification channels (`echo_emergency`, `echo_weather_traffic`, `echo_community_news`, `echo_ambient_listener`), alarm-usage haptic patterns, lock-screen Full-Screen Intent, photosensitivity-safe slow torch pulse, offline SOS queue + SMS fallback, and `network_security_config.xml`.

2. **Mobile Web Preview & Editorial CMS (`backend/static/`):**
   - Vanilla HTML5/CSS3/ES6 JS (`index.html`, `emulator.js`, `dual_feed.js`, `dual_feed.css`, `p2.html`, `p2.js`, `alerts_hub.html`, `studio.html`), collapsible preview sidebar, container-aware pointer/touch slider (`attachSharedSliderDrag`), in-place zero-reload UI updates (`syncUiInPlace`), Web `AudioContext` ambient listener, `MediaRecorder` Signed Video Replies, and `EventSource` SSE client.

3. **Backend API & Caption-Sync Worker (`backend/server.py`, `backend/caption_sync_worker.py`):**
   - Python 3.13 `ThreadingHTTPServer` (`daemon_threads = True`, `allow_reuse_address = True`), SQLite WAL (`PRAGMA foreign_keys = ON`, `busy_timeout = 5000`, composite indexes including `story_comments` and `story_sync_settings`), SHA-256 hash-chained `audit_event_log`, HMAC-SHA256 bearer tokens with `exp` claims, `X-Echo-Signature` response signing, `< 1s` SSE push (`/v1/events/stream`), and protected RFC 9110 byte-range MP4 streaming (`/v1/media/stream/<slug>`).
   - Optional local AI Caption-Sync Worker (`caption_sync_worker.py`) chaining `ffmpeg` (90s timeout), `faster-whisper` (ASR), `MediaPipe` (pose/hand segmentation), Dynamic Time Warping (DTW), and local `Ollama` (`qwen2.5vl:7b`) with a mandatory **Deaf Panel Review Queue** before publication.

---

## 2. Data Sources & Truthful Disclosure
- All news stories, weather advisories, alerts, community posts, and sample videos in the hackathon build are **synthetic demonstration data** (`mode = SIMULATED`).
- No personal citizen data and no live ODPM or TTMS emergency feeds are connected (`LIVE_AUTHORIZED_ENABLED = False` by design until formal agency MOUs and security gates are completed).

---

## 3. Evaluation & Hardware Device Efficiency Telemetry
Evaluated live on a physical mid-range Android device (**Samsung Galaxy A12 `SM_A125M`**, ARM64, Wi-Fi):
- **Active Dual-Video Playback (Opt-In AI OFF):** `89.6%` CPU across cores, `15 ms` GPU frame time (50th/90th/99th percentile — steady `60 fps`), `148.0 MB` TOTAL PSS (`24.4 MB` Graphics/GL+EGL), `8` attached Views.
- **Idle / Baseline Launch:** `106.8 MB` TOTAL PSS, `-43 mA` current draw, `31.4 °C` battery temperature.
- **Battery Protection Policy:** Heavy neural models (`YAMNet`, `PANNs`, `Silero VAD + whisper.cpp`) default to **OFF** and require explicit user opt-in via a Battery Usage Notice dialog disclosing estimated hourly drain (`~2.5%–3.4%/hr`). Full benchmark details are in `docs/DEVICE_EFFICIENCY_TELEMETRY_BASELINE.md`.

---

## 4. Security Hardening & Known Limitations
- **Verified Hardenings (Adversarial Audit — `docs/ADVERSARIAL_BACKEND_AUDIT_REPORT.md`):** Per-connection SQLite `PRAGMA foreign_keys = ON`, 6+ composite indexes, malformed JSON `400 ERR_BAD_JSON` handling, invalid token `401` guard, Windows case-insensitive stream download block (`403`), `realpath` + `commonpath` static traversal guard, RFC 9110 suffix byte-range support, `ffmpeg` 90s timeout, and `--push-url` `http/https` SSRF guard.
- **Known Limitations (Clearly Disclosed for Production Rollout):**
  1. `POST /v1/auth/demo-token` is open for local/hackathon evaluation only and must be replaced with agency OIDC/OAuth2 + MFA before production.
  2. Default HMAC fallback secrets must be replaced with fail-closed vault/environment secrets in production.
  3. Closed-app background wakeup requires FCM (Android) and VAPID Web Push (Web) alongside the current foreground SSE stream.
  4. Optional neural model weights are not committed to Git; users/deployments load quantized open-source weights locally.
