# Inclusave

**Team:** Red dot  
**Challenge Track:** INCLUDE-TT (Accessibility & Public-Service Resilience — Trinidad & Tobago)  
**Version:** `2.0.0-cinematic`  
**Code License:** [Apache License 2.0](LICENSE)  
**Documentation License:** [CC BY 4.0](LICENSE-DOCS)  
**YouTube Demo Video (≤ 3 min):** *(Pending team review — link will be added prior to final submission)*

---

## Problem & Target Users
Deaf and Hard-of-Hearing (DHH) citizens in Trinidad & Tobago face acute barriers during emergencies (audio-only sirens, smoke alarms, radio broadcasts) and everyday civic news (lack of synchronized Trinidad & Tobago Sign Language [TSL] interpretation alongside plain-English captions). **Inclusave** unites calm daily signed civic media with verified, multi-modal life-safety alerting, a privacy-first on-device **Ambient** sound monitor, and a 10-screen **Inclusave Mission Control** CMS.

- **Primary Users:** Deaf, Hard-of-Hearing, and late-deafened citizens of Trinidad & Tobago (and exportable to 32+ international territories via XML language packs) and their Trusted Family Circles.
- **Secondary Users:** Hearing citizens using calm multi-modal alerts; Emergency Curators and Editorial/Sign Producers (ODPM / TTMS workflows).

---

## Core Implemented Features
- **Universal Dual-Feed Video Player (Android Jetpack Compose + Media3 + Mobile Web PWA):**
  - Synchronized **Subject Feed** + **TSL Interpreter** playback with smooth spring-animated transitions between **Stacked (`↕`)** and **Side-by-Side (`↔`)**, branded split-slider handle, reversible **HD Aspect-Lock** (zero stretching during resize or rotation), and a desaturated low-opacity logo placeholder while streams buffer.
  - **150 MB On-Device Media3 `SimpleCache` & Zero-Chop Sync:** Local flash caching (`InclusaveVideoCache.kt`) + smooth `±4%` micro-rate drift nudging eliminate split-screen seek stutter and re-buffering.
  - **Smart Landscape Workspace:** Dedicated full-width dual-video stage in side-by-side mode with auto-collapsing story rail, **right-edge swipe drawer** to switch dual videos on the fly, and an always-visible **`⟳ Portrait`** return button.
  - **Universal DHH Comments & Below-Video Captions:** Non-obscuring captions (`CC` / `✕`, `S`/`M`/`L`, `TSL`/`Audio`/`Both`, `Amber` contrast, `TSL Gloss`), contextual sign dictionary chips, Cinema Mode, and a **`💬` DHH Comments Overlay** (Signed Video Replies + Emoji Pack) accessible in Portrait, Landscape, and Cinema Mode.
- **Calm-by-Default Life-Safety Alerting & Global Emergency Overlay:**
  - Emergency red strictly reserved for verified active emergencies; permanent Photosensitivity Safe Mode (no rapid strobing).
  - **Global Floating Red Emergency Banner & Zero-Scroll TSL Modal (`EmergencyOverlaySystem.kt`):** Automatically drops down on verified emergency arrival and remains pinned across every screen (except Alerts Hub) until properly acknowledged/cleared—featuring a live TSL Sign Interpreter video panel with zero scrolling in both Portrait and Landscape.
  - Territory-aware emergency relay — **Trinidad & Tobago (`999` Police, `990` Fire, `811` Ambulance/EHS, `511` ODPM / `211` TEMA)** plus international export (`911`, `112`), 4 Android notification channels, alarm-priority haptics, lock-screen Full-Screen Intent, `< 1s` HMAC-signed SSE push (`/v1/events/stream`), OASIS CAP 1.2 XML parser, `< 50 ms` Offline TSL Emergency Vector lookup, and offline-queued two-way **SOS**.
- **Privacy-by-Design Ambient Sound AI (`AmbientSoundListener.kt` + `/api/ambient/classify`):**
  - Runs **on-device first** (16 kHz PCM DSP + opt-in battery-aware **YAMNet / PANNs / Silero VAD + whisper.cpp**). Continuous audio never leaves the device.
  - Optional sound classification defaults to **Spectral Fingerprint Only (No Voice Recorded)** with explicit **one-time per-submission consent** (auto-resets after every send) and a **zero-retention** server contract (`X-Inclusave-Retention: zero-retention`).
- **Inclusave Mission Control CMS, Cloudflare R2 CDN & Anti-Spoofing Public Nodes:**
  - 10-screen operational Command Center (`backend/static/mission_control.html`) wired to live SQLite + `< 1s` SSE alert dispatch (`/api/mc/dispatch-alert`, `/api/mc/clear-alert`), centrally managed **Cloudflare R2** zero-egress media CDN routing (`/api/config`, `/api/mc/config`), and cryptographically verified public alert nodes (`<node>.missioncontrol.inclusave.org` with HMAC-SHA256, ±120s timestamp skew check, and single-use replay-blocking nonces).
  - 4 bundled Android XML language packs (`en`, `es`, `fr`, `pt`) + 32+ territory profiles, server-driven feature flags (`GET /api/config`), and background-staged SHA-256 OTA updates.

---

## Documentation & Submission Deliverables
- **Solution Brief (≤ 3 Pages):** [docs/solution-brief.pdf](docs/solution-brief.pdf)
- **Technical Note:** [docs/technical-note.md](docs/technical-note.md)
- **Responsible AI & Inclusion Statement:** [docs/responsible-ai.md](docs/responsible-ai.md)
- **Third-Party Dependencies & Licences:** [THIRD_PARTY_LICENSES.md](THIRD_PARTY_LICENSES.md)
- **Code & Documentation Licenses:** [LICENSE](LICENSE) (Apache 2.0) · [LICENSE-DOCS](LICENSE-DOCS) (CC BY 4.0)

---

## Quick Start (Build, Run & Test)

### 1. Start the Backend, Mobile Web Preview & Mission Control CMS
```bash
cd backend
python app.py
# Mobile Web Preview:  http://127.0.0.1:8121/
# Mission Control CMS: http://127.0.0.1:8121/mission_control.html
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

## Truthful Disclosure & Scope Notes
- All bundled news stories, alerts, and media streams run in **`SIMULATED` demonstration mode**; live ODPM/TTMS CAP 1.2 feeds (`LIVE_AUTHORIZED_ENABLED`) remain locked `False` pending formal agency MOUs.
- Contextual TSL Learn and Community Campaigns modules are implemented and preserved in the codebase behind server-driven feature flags (`GET /api/config`), intentionally deactivated in the streamlined hackathon build to focus evaluation on Dual-Feed Civic Media, Emergency Alerting, Ambient AI, and Mission Control.
- `POST /v1/auth/demo-token` is provided for local/hackathon evaluation only and must be replaced with OIDC/OAuth2 + MFA before public deployment.
- Opt-in neural model weight files (`yamnet_int8.tflite`, `panns_mobilenetv2.onnx`, `silero_vad.onnx`, `ggml-tiny.en-q5_1.bin`) are excluded from Git to keep the repository lightweight.
