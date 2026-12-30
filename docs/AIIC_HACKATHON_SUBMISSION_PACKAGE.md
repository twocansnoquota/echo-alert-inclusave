# AIIC Open-Source AI Hackathon (UWI St. Augustine, Trinidad & Tobago) — Official Submission Package

**Project:** Echo Alert × Inclusave — Accessible Emergency Alerting, Ambient Sound Listener & Contextual TSL News/Learning Platform  
**Code License:** Apache License 2.0  
**Documentation License:** Creative Commons Attribution 4.0 International (CC BY 4.0)  
**Reporting Standard:** 100% truthful reporting of verified capabilities and known limitations; zero fabricated metrics or unbuilt claims.

---

## 1. AIIC Submission Checklist Mapping

| Official AIIC Deliverable | Status | Artifact / Location |
|---|---|---|
| **1. Working Prototype** | **Ready** | Android APK (`android-app/`, builds via `gradle :app:assembleDebug`) + Mobile Web & CMS Server (`backend/app.py`, `http://127.0.0.1:8121/`) |
| **2. Open-Source Git Repo (`github.com/aiic-org`) + `README.md` + Apache 2.0 / CC BY 4.0** | **Ready to Push** | Section 2 below provides the exact `README.md` ready for the assigned repo |
| **3. Solution Brief (Max 3 Pages)** | **Included** | Section 3 below |
| **4. Technical Note** | **Included** | Section 4 below (backed by `ADVERSARIAL_BACKEND_AUDIT_REPORT.md`) |
| **5. Responsible AI & Inclusion Statement** | **Included** | Section 5 below |
| **6. YouTube Demo Video (Max 3 Minutes)** | **Script Ready** | Section 6 below (exact 3-minute storyboard with captions + TSL overlay guidance) |
| **7. Live Pitch & Demo** | **Ready** | `ECHO_ALERT_PITCH_DECK_BLUEPRINT.md` |

---

## 2. Repository `README.md` (Ready for `github.com/aiic-org`)

```markdown
# Echo Alert × Inclusave

**Challenge Track:** Accessibility & Public-Service Resilience (Trinidad & Tobago)  
**License:** Source code under [Apache License 2.0](LICENSE); documentation under [CC BY 4.0](LICENSE-DOCS).

## Problem & Target Users
Deaf and Hard-of-Hearing (DHH) citizens in Trinidad & Tobago face acute barriers during emergencies (audio-only sirens, smoke alarms, radio broadcasts) and everyday civic news (lack of synchronized Trinidad & Tobago Sign Language [TSL] interpretation).

## Core Implemented Features
- **DHH-First Mobile App (Android Jetpack Compose + Mobile Web Preview / Inclusave Dual-Feed PWA):**
  - Calm everyday palette (emergency red strictly reserved for verified active emergencies).
  - **Inclusave Dual-Feed Player (`dual_feed.js`):** Resizable split-screen News Subject + TSL Signer playback (`70/30`, `50/50`, `30/70`, Subject Only, Signer Only) with minimum signer-width readability guards (`110px`/`140px`/`180px`), automatic Vertical Stack fallback (`< 340px`), Master-Follower drift correction + per-story Sync Offset (`±ms`), full-viewport **Cinema Mode**, and a **Before/After Upres Comparison Slider** (`360p` vs `1080p`).
  - **Literal Below-Video Closed Captions:** Captions render cleanly below the video stage (never obscuring the signer or subject) with one-tap Show/Hide (`CC` / inline `×`) and flexible customization (`S`/`M`/`L` size, `TSL` / `Audio` / `Both` track, `Classic` vs `Amber` high-contrast theme, and optional `TSL Gloss` line).
  - **DHH-First Commentary & Signed Video Replies:** Threaded comments with `@ mm:ss` timestamp jump links, reactions, and isolated webcam/sample **Signed Video Replies** (`MediaRecorder` + SQLite persistence with `localStorage` fallback).
  - **Contextual TSL Learn Module (`/p2`):** Synchronized speed (`0.5×`–`1.25×`), full-video loop, keyword timestamp jump, and saved learning segments.
  - **Multi-Modal DHH Notifications:** 4 Android notification channels (`echo_emergency`, `echo_weather_traffic`, `echo_community_news`, `echo_ambient_listener`), alarm-usage vibration patterns, lock-screen Full-Screen Intent, and slow photosensitivity-safe camera torch pulse.
  - **On-Device Ambient Environmental Sound Listener:** Local 16 kHz PCM (`AudioRecord` / `AudioContext`) spectral analyzer detecting smoke alarms, sirens, horns, doorbells/knocks, and loud shouts with zero cloud audio upload.
  - **Two-Way SOS & Offline Queueing:** Landmark + family circle check-in (`I Am Safe`) with SMS fallback.
- **Editorial CMS & Real-Time Push Backend (`backend/server.py`):**
  - SQLite WAL database (`PRAGMA foreign_keys = ON`, 6 composite indexes) + hash-chained audit log.
  - Device registration (`/v1/devices/register`), HMAC-SHA256 signed responses (`X-Echo-Signature`), and sub-second Server-Sent Events (`/v1/events/stream`) push for alerts and remote config.
- **Open-Source Caption-Sync Worker (`backend/caption_sync_worker.py`):**
  - Integrates `faster-whisper` (ASR), `MediaPipe` (pose/hand motion segmentation), Dynamic Time Warping (DTW), and local `Ollama` (`qwen2.5vl:7b`) with a mandatory Deaf Panel Review Queue.

## Quick Start (Local Development)
```bash
# 1. Start Backend + Mobile Web Preview + CMS Studio
cd backend
python app.py
# Mobile Web Preview: http://127.0.0.1:8120/
# Learn Activity:     http://127.0.0.1:8120/p2
# Editorial CMS HUD:  http://127.0.0.1:8120/studio

# 2. Build Android Debug APK (requires Android SDK)
cd ../android-app
gradle :app:assembleDebug
```

## Third-Party Open-Source Acknowledgements
Python stdlib, SQLite, Jetpack Compose / AndroidX Media3 (Apache 2.0), faster-whisper (MIT), MediaPipe (Apache 2.0), FFmpeg (LGPL/GPL), Ollama / Qwen2.5-VL (Apache 2.0).
```

---

## 3. Solution Brief (Public-Service Overview — ≤ 3 Pages)

### 3.1 Problem Definition
In Trinidad & Tobago, severe weather events (flash flooding, tropical waves, utility outages) and everyday household hazards (smoke alarms, approaching emergency vehicles) rely heavily on auditory channels. For Deaf and Hard-of-Hearing (DHH) citizens, this creates two compounding failures:
1. **Delayed or missed life-safety alerts** when phones are locked or sirens sound nearby.
2. **Everyday exclusion from civic information**, because standard broadcast news rarely provides synchronized Trinidad & Tobago Sign Language (TSL) alongside plain-English captions—reducing trust and daily engagement with public-safety apps.

### 3.2 Target Users
- **Primary:** Deaf, Hard-of-Hearing, and late-deafened citizens of Trinidad & Tobago (and their families/Trusted Family Circles).
- **Secondary:** Hearing citizens who benefit from calm, verified multi-modal civic alerts and optional TSL learning; Editorial/Sign Producers and Emergency Curators (ODPM/TTMS) operating the CMS.

### 3.3 Proposed Solution
**Echo Alert × Inclusave** combines daily signed civic utility with life-safety alerting:
- **Calm-by-Default UX:** Reserves bright red exclusively for verified emergencies to prevent sensory dulling and alert fatigue; enforces Photosensitivity Safe Mode (no rapid strobing).
- **Real-Time Multi-Modal Alerting:** Pushes verified alerts from the CMS to registered Android and Web devices in `< 1 second` via SSE, triggering alarm-priority vibration patterns, lock-screen visual banners, and TSL safety briefings.
- **On-Device Ambient Sound Listener:** Continuously monitors ambient sound locally on the device (never uploading audio) to convert smoke alarms, sirens, horns, and doorbells into high-contrast visual + haptic alerts.
- **Contextual TSL Learning:** Embeds synchronized dual-pane News + TSL study tools (`0.5×`–`1.25×` speed, keyword seek, saved segments) so citizens stay engaged between emergencies.
- **Human-in-the-Loop Open-Source AI:** Uses `faster-whisper`, `MediaPipe`, DTW, and local `Ollama` (`qwen2.5vl:7b`) to accelerate TSL caption alignment while requiring Deaf Panel review before publication.

### 3.4 Public-Service Impact & Deployment Requirements
- **Immediate Civic Value:** Directly supports Trinidad & Tobago's national disability inclusion and disaster-preparedness mandates with zero proprietary AI lock-in.
- **What Is Needed for National Production Deployment:**
  1. Formal agency MOUs with ODPM and TTMS to authorize live CAP 1.2 ingestion (`LIVE_AUTHORIZED_ENABLED = True`).
  2. Migration from local demo tokens/SQLite to OIDC/OAuth2 agency authentication, TLS termination, PostgreSQL + Redis pub/sub, and FCM/Web Push for closed-app wakeup.
  3. Formal Deaf Community Panel governance for vetting TSL emergency sign assets.

---

## 4. Technical Note (True Architecture & Limitations)

### 4.1 Architecture & Tech Stack
- **Android Client (`android-app/`):** Kotlin + Jetpack Compose + Material 3 + Media3 ExoPlayer (`compileSdk 34`, `targetSdk 34`), `AudioRecord` 16 kHz PCM Goertzel DSP listener, `NotificationManager` 4-channel DHH engine, `network_security_config.xml` (HTTPS default, cleartext restricted to local dev hosts).
- **Mobile Web Preview & CMS (`backend/static/`):** Vanilla HTML5/CSS3/ES6 JS (`index.html`, `emulator.js`, `dual_feed.js`, `dual_feed.css`, `p2.html`, `p2.js`, `alerts_hub.html`, `studio.html`), shared pointer/touch/keyboard slider architecture (`attachSharedSliderDrag`), Web `AudioContext` + `AnalyserNode` ambient listener, `MediaRecorder` signed-reply capture, and `EventSource` SSE client.
- **Backend API (`backend/server.py`):** Python 3.13 `ThreadingHTTPServer` (`daemon_threads = True`), SQLite WAL (`PRAGMA foreign_keys = ON`, `busy_timeout = 5000`, 6+ composite/story indexes including `story_comments` and `story_sync_settings`), SHA-256 hash-chained `audit_event_log`, HMAC-SHA256 bearer tokens with `exp` claims, `X-Echo-Signature` response signing, DHH commentary/sync-offset endpoints, and protected byte-range MP4 streaming (`/v1/media/stream/<slug>`).
- **AI Caption-Sync Worker (`backend/caption_sync_worker.py`):** Optional local CLI invoking `ffmpeg` (90s timeout), `faster-whisper`, `MediaPipe` Hand/Pose Landmarker, DTW alignment, and local `Ollama` (`qwen2.5vl:7b`) VLM.

### 4.2 Data Sources (Truthful Disclosure)
- All currently bundled news stories, alerts, community posts, and sample videos in `iteration1.db` are **synthetic / simulated demonstration data** (`mode = SIMULATED`). No live personal data or live ODPM/TTMS emergency feeds are connected in this hackathon build.

### 4.3 Security & Known Limitations (Verified via Adversarial Audit)
- **Hardened in This Build:** SQLite FK enforcement, 6 composite indexes, malformed JSON `400` handling, token decode `401` handling, Windows case-insensitive stream download block (`403`), `realpath` + `commonpath` static traversal guard, RFC 9110 suffix byte-range support, `ffmpeg` timeout, and `--push-url` `http/https` scheme check.
- **Known Limitations (Clearly Disclosed):**
  1. `POST /v1/auth/demo-token` is now opt-in (`ECHO_ALLOW_DEMO_TOKENS=1`), loopback-only and limited to known roles. It **must** still be replaced by OIDC/MFA before public production. See `docs/SECURITY_SETUP.md`.
  2. Default HMAC secrets exist as env fallbacks for local ease of setup; production requires mandatory env/vault injection.
  3. Background closed-app push requires FCM (Android) and VAPID Web Push (Web); current build uses foreground/active SSE + polling.
  4. The current Ambient Sound Listener uses deterministic Goertzel frequency-band DSP (fast, zero-dependency, works offline) rather than a trained deep audio classifier; false positives can occur in noisy environments until upgraded to an on-device ML model (see Section 7).

---

## 5. Responsible AI & Inclusion Statement

1. **Privacy-by-Design (Zero Cloud Audio):** The Ambient Sound Listener processes all microphone PCM frames strictly in volatile RAM on the user's device. No raw audio is saved to disk or transmitted to any server.
2. **Human Oversight & Deaf Leadership:** AI never has unilateral authority to publish TSL captions or emergency alerts. Our workflow enforces a **Deaf Panel Review Queue** for AI-drafted sign glosses and reserves emergency alert issuance strictly for authorized human `CURATOR`/`SUPERVISOR` roles (with every action logged in a tamper-evident SHA-256 hash-chained audit table).
3. **Bias & Linguistic Inclusion:** Most commercial speech/sign AI models are trained on ASL/US English and fail on Trinidad & Tobago English Creole and TSL. By keeping the pipeline open-source and human-reviewed by local Deaf reviewers, we prevent ASL/foreign-sign erasure and build a clean, community-governed TSL provenance record.
4. **Accessibility & Sensory Safety:**
   - Strict reservation of red for verified emergencies (preventing visual fatigue).
   - Permanent Photosensitivity Safe Mode (no rapid strobing).
   - Configurable *Wider Video Control Surface*, scalable text, captions, and optional audio mute/unmute so both DHH and hearing users are served equitably.
5. **Transparency:** Every simulated alert and AI-generated caption carries explicit provenance metadata (`SIMULATED` mode badge, `FLAGGED_PANEL_REVIEW` vs `DEAF_PANEL_APPROVED` status).

---

## 6. 3-Minute Accessible YouTube Demo Video Storyboard

*Recording Guidelines: Burn in high-contrast English captions (`CC`) and include a TSL interpreter inset (or narrated + captioned dual view).*

- **0:00–0:25 — Problem & Calm Home Screen:** Open `http://127.0.0.1:8121/`. Highlight calm dark-slate/teal UI (no red clutter). Tap `See All ›` to expand Top Stories.
- **0:25–0:55 — Inclusave Dual-Feed Player, Below-Video Captions & Upres Slider:** Open a story to show the resizable Subject + TSL Signer split-screen slider (`70/30` / `50/50` / `30/70`), toggle **Literal Below-Video Captions** (`CC`, `CC ▾` size/theme/track options, and one-tap hide), toggle **Upres** for the `360p` vs `1080p` comparison slider, and enter **Cinema Mode** with the collapsible **Signed Video Reply** comments drawer.
- **0:55–1:35 — Contextual TSL Learn (`/p2`):** Play synchronized News + TSL Signer continuously from start to end, cycle speed (`1× → 0.5×`), toggle `Loop`, and jump to a keyword sign.
- **1:35–2:15 — On-Device Ambient Sound Listener:** Open *Menu → Ambient Sound Listener*, show live dB/Hz meter, trigger *Test Smoke* to demonstrate instant high-contrast visual alert card + detected sound log.
- **2:15–2:50 — Secure CMS → Live Device SSE Push (`/studio`):** Show connected Android & Web devices in Studio HUD, push a remote config / alert update live via SSE, and show the Deaf Panel Caption-Sync Review Queue.
- **2:50–3:00 — Open-Source Call to Action:** Show Apache 2.0 / CC BY 4.0 repo link and AIIC UWI St. Augustine credit.

---

## 7. Open-Source AI Integration Roadmap (Tailored to Echo Alert)

Because Echo Alert is built on an open-source Python + Android Compose architecture, the following **100% open-source AI models** can be integrated cleanly to dramatically enrich existing capabilities:

| Echo Alert Capability | Current Implementation | Recommended Open-Source AI Upgrade | License & Runtime | Concrete User Benefit |
|---|---|---|---|---|
| **1. Ambient Sound Listener** | Goertzel frequency-band DSP (`AmbientSoundListener.kt`, `emulator.js`) | **YAMNet (TFLite)** or **PANNs (CNN14-MobileNetV2)** quantized to INT8 (~4 MB) running via **LiteRT / ONNX Runtime Mobile** on Android & **ONNX Runtime Web (WASM)** in browser | Apache 2.0 / MIT (100% on-device) | Replaces threshold-only frequency checks with 521-class AudioSet recognition (distinguishing real smoke alarms, baby crying, glass breaking, dogs barking, sirens, and doorbells with far fewer false positives). |
| **2. Live Environmental Speech-to-Text** | Not yet enabled in Ambient Listener | **Whisper.cpp / Moonshine-Tiny (ONNX)** running on-device for short bursts when `LOUD_VOICE` is detected | MIT (100% on-device) | When someone shouts nearby (*"Fire!"*, *"Watch out!"*, *"Move your car!"*), converts the urgent shout into an instant on-screen visual caption card. |
| **3. Broadcast ASR & Trinidadian English Creole Accuracy** | `faster-whisper` (`caption_sync_worker.py`) | Fine-tune **Whisper-small / Whisper-large-v3-turbo (LoRA)** on Trinidad & Tobago English / Creole civic & weather vocabulary + **Silero VAD** | MIT (local GPU/CPU) | Eliminates mis-transcriptions of local place names (*Caroni, Guapo, Chaguanas, San Fernando, ODPM, WASA, T&TEC*) during breaking alerts. |
| **4. TSL Signer Pose & Boundary Alignment** | MediaPipe Hand/Pose + DTW (`caption_sync_worker.py`) | **MMPose / RTMPose** + **MediaPipe Holistic** (face + hands + body) + **Sign-Language-Focused Gloss Alignment** | Apache 2.0 | Captures non-manual markers (eyebrows, head tilt, mouthing—essential in TSL grammar) for far tighter synchronization between news video and TSL signer cues. |
| **5. Plain-English & TSL Gloss Simplification for Alerts** | Manual CMS entry + optional `Ollama qwen2.5vl:7b` | **Gemma 3 (4B/12B) or Llama-3.2 (3B/8B) via Ollama/vLLM** prompted with strict CAP 1.2 templates + human review gate | Apache 2.0 / Gemma Terms | Automatically drafts concise, Grade-6 plain-English emergency instructions and structured TSL gloss hints from verbose official meteorological bulletins—ready for 1-click Deaf Panel approval. |
| **6. Offline TSL Avatar / Video Retrieval Fallback** | Static fallback image when TSL stream unavailable | **Open-Source Vector Search (`sqlite-vec` + `bge-small-en-v1.5`)** over a Deaf-vetted TSL Emergency Sign Clip Library | MIT / Apache 2.0 | When a sudden emergency hits before a human interpreter can record a custom clip, semantically retrieves the closest **Deaf-approved** TSL safety clip offline in `< 50 ms`—never hallucinating unvetted AI-generated sign gestures. |
