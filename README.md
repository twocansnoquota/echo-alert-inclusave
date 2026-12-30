# Echo Alert × Inclusave

**Team:** Red dot  
**Challenge Track:** INCLUDE-TT (Accessibility & Public-Service Resilience — Trinidad & Tobago)  
**Code License:** [Apache License 2.0](LICENSE)  
**Documentation License:** [CC BY 4.0](LICENSE-DOCS)  
**YouTube Demo Video (≤ 3 min):** *(Pending team review — link will be added prior to final submission)*

---

## Problem & Target Users
Deaf and Hard-of-Hearing (DHH) citizens in Trinidad & Tobago face acute barriers during emergencies (audio-only sirens, smoke alarms, radio broadcasts) and everyday civic news (lack of synchronized Trinidad & Tobago Sign Language [TSL] interpretation alongside plain-English captions). **Echo Alert × Inclusave** unites calm daily signed civic news and contextual TSL learning with verified, multi-modal life-safety alerting and an on-device environmental sound listener.

- **Primary Users:** Deaf, Hard-of-Hearing, and late-deafened citizens of Trinidad & Tobago and their Trusted Family Circles.
- **Secondary Users:** Hearing citizens using calm multi-modal alerts or TSL learning; Emergency Curators and Editorial/Sign Producers (ODPM / TTMS workflows).

---

## Core Implemented Features
- **Universal Dual-Feed Video Player (Android Jetpack Compose + Mobile Web PWA):**
  - Synchronized **Subject Feed** + **TSL Interpreter** playback across Home, Story Reader, Learn (`/p2`), and Alerts Hub.
  - **Resizable Split Slider & Stacking in Any Order:** Side-by-side (`↔`) in landscape, stacked Top & Bottom (`↕`) in portrait, one-tap `↕ Stacked` / `↔ Side-by-Side` toggle, `⇅ Swap Top/Bottom` (`⇅ Swap Sides`), and presets (`70/30`, `50/50`, `30/70`, Subject Only, Signer Only).
  - **Independent Pause & Zero-Lag Resync:** Tap either video to pause/replay independently while the other continues; restarting a paused video snaps back into sync without lag, with shared timeline controls and per-panel saved state.
  - **Before/After Upres Comparison Slider (`Upres`):** Interactive swipe comparing Original (`360p`) vs. HD Upres-ed (`1080p`) in both portrait and landscape.
  - **Literal Below-Video Closed Captions:** Non-obscuring captions rendered below the video stage with one-tap Show/Hide (`CC` / `✕`) and flexibility controls (`S`/`M`/`L` size, `TSL` / `Audio` / `Both` track, `Classic` vs. `Amber` high-contrast theme, and `TSL Gloss` toggle).
  - **Cinema Mode & DHH-First Commentary:** Full-viewport Cinema Mode, synced transcript jump-links, `@ mm:ss` timestamped comments, and isolated Signed Video Replies.
- **Calm-by-Default Life-Safety Alerting:**
  - Emergency red strictly reserved for verified active emergencies; Photosensitivity Safe Mode (no rapid strobing).
  - 4 Android notification channels, alarm-priority haptic patterns, lock-screen Full-Screen Intent, and `< 1s` Server-Sent Events (`/v1/events/stream`) push with HMAC-SHA256 signed responses (`X-Echo-Signature`).
  - Two-way **SOS** with offline queueing and one-tap SMS fallback + `I Am Safe` family check-in.
- **On-Device Ambient Environmental Sound Listener & Opt-In Open-Source AI:**
  - Low-power default **Goertzel 16 kHz PCM DSP** detecting smoke alarms, sirens, horns, doorbells, and loud shouts with **zero cloud audio upload**.
  - **Opt-In Battery-Aware AI Modules** (`OpenSourceAiEngines.kt`, OFF by default with explicit Battery Usage Notice dialogs): **YAMNet (TFLite)**, **PANNs (CNN14-MobileNetV2 ONNX)**, and **Silero VAD + whisper.cpp** offline shout-to-caption.
  - **OASIS CAP 1.2 XML Parser** + **Offline TSL Emergency Sign Vector Index** (`< 50 ms` retrieval over Deaf-Panel-approved clips) + **Live Device Efficiency Telemetry** (Battery %, mA, °C, RAM/PSS).
- **Editorial CMS & Open-Source Caption-Sync Worker (`backend/`):**
  - Python 3.13 `ThreadingHTTPServer`, SQLite WAL (`PRAGMA foreign_keys = ON`, composite indexes, SHA-256 hash-chained `audit_event_log`), and protected byte-range MP4 streaming.
  - Optional local `caption_sync_worker.py` (`faster-whisper` + `MediaPipe` + DTW + local `Ollama qwen2.5vl:7b`) gated by a mandatory **Deaf Panel Review Queue**.

---

## Documentation & Submission Deliverables
- **Solution Brief (≤ 3 Pages):** [docs/solution-brief.pdf](docs/solution-brief.pdf)
- **Technical Note:** [docs/technical-note.md](docs/technical-note.md)
- **Responsible AI & Inclusion Statement:** [docs/responsible-ai.md](docs/responsible-ai.md)
- **Device Battery & Efficiency Telemetry Baseline:** [docs/DEVICE_EFFICIENCY_TELEMETRY_BASELINE.md](docs/DEVICE_EFFICIENCY_TELEMETRY_BASELINE.md)
- **Adversarial Backend Security Audit:** [docs/ADVERSARIAL_BACKEND_AUDIT_REPORT.md](docs/ADVERSARIAL_BACKEND_AUDIT_REPORT.md)
- **User Manual:** [docs/ECHO_ALERT_USER_MANUAL.md](docs/ECHO_ALERT_USER_MANUAL.md)
- **Third-Party Dependencies & Licences:** [THIRD_PARTY_LICENSES.md](THIRD_PARTY_LICENSES.md)

---

## Quick Start (Build, Run & Test)

### 1. Start the Backend, Mobile Web Preview & Editorial CMS
```bash
cd backend
python app.py
# Mobile Web Preview: http://127.0.0.1:8121/
# Learn Activity:     http://127.0.0.1:8121/p2
# Editorial CMS HUD:  http://127.0.0.1:8121/studio
```

### 2. Run Backend Integration Tests
```bash
cd backend
python -m pytest tests/test_iteration1.py -v
```

### 3. Build & Install the Android App (Requires Android SDK / Gradle 8.6)
```bash
cd android-app
gradle :app:assembleDebug
adb install -r app/build/outputs/apk/debug/app-debug.apk
```

---

## Truthful Disclosure & Known Limitations
- All bundled news stories, alerts, and media streams run in **`SIMULATED` demonstration mode**; live ODPM/TTMS CAP 1.2 feeds (`LIVE_AUTHORIZED_ENABLED`) remain locked `False` pending formal agency MOUs.
- `POST /v1/auth/demo-token` is provided for local/hackathon evaluation only and must be replaced with OIDC/OAuth2 + MFA before public deployment.
- Opt-in neural model weight files (`yamnet_int8.tflite`, `panns_mobilenetv2.onnx`, `silero_vad.onnx`, `ggml-tiny.en-q5_1.bin`) are intentionally excluded from Git to keep the repository lightweight and clean.
