# Inclusave *(powered by Echo Alert)*

**Team:** Red dot  
**Challenge Track:** INCLUDE-TT (Accessibility & Public-Service Resilience — Trinidad & Tobago)  
**Version:** `2.0.0-cinematic`  
**Code License:** [Apache License 2.0](LICENSE)  
**Documentation License:** [CC BY 4.0](LICENSE-DOCS)  
**YouTube Demo Video (≤ 3 min):** *(Pending team review — link will be added prior to final submission)*

---

## Problem & Target Users
Deaf and Hard-of-Hearing (DHH) citizens in Trinidad & Tobago face acute barriers during emergencies (audio-only sirens, smoke alarms, radio broadcasts) and everyday civic news (lack of synchronized Trinidad & Tobago Sign Language [TSL] interpretation alongside plain-English captions). **Inclusave** (with its built-in **Echo Alert** life-safety engine) unites calm daily signed civic news with verified, multi-modal emergency alerting, a privacy-first on-device **Ambient** sound monitor, and a 10-screen Mission Control CMS.

- **Primary Users:** Deaf, Hard-of-Hearing, and late-deafened citizens of Trinidad & Tobago (and exportable to 32+ international territories via XML language packs) and their Trusted Family Circles.
- **Secondary Users:** Hearing citizens using calm multi-modal alerts; Emergency Curators and Editorial/Sign Producers (ODPM / TTMS workflows).

---

## Core Implemented Features
- **Universal Dual-Feed Video Player (Android Jetpack Compose + Mobile Web PWA):**
  - Synchronized **Subject Feed** + **TSL Interpreter** playback with smooth spring-animated transitions between **Stacked (Top/Bottom `↕`)** and **Side-by-Side (`↔`)**, draggable split slider across all screen sizes, and one-tap pane swap (`⇅`).
  - **Smart Landscape Workspace:** Dedicated full-width dual-video stage in side-by-side mode with auto-collapsing story rail and a **right-edge swipe drawer** to switch dual videos on the fly; keeps stories visible when stacked.
  - **Zero-Chop Drift Sync & Independent Controls:** `Media3` `DefaultLoadControl` + `SeekParameters.CLOSEST_SYNC` + smooth micro-rate drift nudging; tap either video to pause/resume independently and snap back into sync without lag.
  - **Sleek YouTube-Style Dark Controls & Below-Video Captions:** Non-obscuring captions with Show/Hide (`CC` / `✕`), `S`/`M`/`L` sizing, `TSL` / `Audio` / `Both` track, `Classic` vs. `Amber` contrast, `TSL Gloss`, contextual sign dictionary chips, Cinema Mode, and DHH-first Video Comments + Emoji Pack.
- **Calm-by-Default Echo Alert Engine & Alerts Hub:**
  - Emergency red strictly reserved for verified active emergencies; Photosensitivity Safe Mode (no rapid strobing).
  - Territory-aware emergency relay (`999`, `911`, `112`, etc. via `LanguagePackManager`), 4 Android notification channels, alarm-priority haptics, lock-screen Full-Screen Intent, `< 1s` SSE push (`/v1/events/stream`) with HMAC-SHA256 signatures, and two-way **SOS** with offline queueing + `I Am Safe` family check-in.
- **Privacy-by-Design Ambient Sound AI (`AmbientSoundListener.kt` + `/api/ambient/classify`):**
  - Runs **on-device first** (16 kHz PCM DSP + opt-in battery-aware **YAMNet / PANNs / Silero VAD + whisper.cpp**). Raw audio never leaves the device by default.
  - Optional user-assisted classification defaults to **Spectral Fingerprint Only (No Voice Recorded)** with explicit **per-submission consent** (auto-resets after every send) and a **zero-retention** server contract (`X-Inclusave-Retention: zero-retention`).
- **Internationalization, Server-Driven Config & Zero-State-Loss OTA:**
  - 4 bundled Android XML language packs (`en`, `es`, `fr`, `pt`) + 32+ territory profiles + runtime XML language-pack loader (`LanguagePackManager.kt`).
  - Server-driven feature flags via `GET /api/config` (`InclusaveConfig.kt`) — allowing non-destructive toggling of modules (e.g., Learn & Campaigns preserved in codebase, deactivated by default in the current streamlined release).
  - Background-staged OTA updates (`AppUpdater.kt`) with SHA-256 verification and atomic state preservation.
- **10-Screen Mission Control CMS (`backend/static/mission_control.html`) & Caption-Sync Worker (`backend/`):**
  - Full operational Command Center (`MC-00`–`MC-09`) backed by Python `ThreadingHTTPServer`, SQLite WAL (`PRAGMA foreign_keys = ON`, SHA-256 hash-chained `audit_event_log`), rate limiting, and protected byte-range MP4 streaming.

---

## Documentation & Submission Deliverables
- **Solution Brief (≤ 3 Pages):** [docs/solution-brief.pdf](docs/solution-brief.pdf)
- **Technical Note:** [docs/technical-note.md](docs/technical-note.md)
- **Responsible AI & Inclusion Statement:** [docs/responsible-ai.md](docs/responsible-ai.md)
- **Hard-Code, Security & Ambient AI Privacy Audit:** [docs/INCLUSAVE_HARDCODE_SECURITY_AUDIT.md](docs/INCLUSAVE_HARDCODE_SECURITY_AUDIT.md)
- **Device Battery & Efficiency Telemetry Baseline:** [docs/DEVICE_EFFICIENCY_TELEMETRY_BASELINE.md](docs/DEVICE_EFFICIENCY_TELEMETRY_BASELINE.md)
- **Adversarial Backend Security Audit:** [docs/ADVERSARIAL_BACKEND_AUDIT_REPORT.md](docs/ADVERSARIAL_BACKEND_AUDIT_REPORT.md)
- **Localization & XML Language Pack Guide:** [docs/LOCALIZATION_GUIDE.md](docs/LOCALIZATION_GUIDE.md)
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
