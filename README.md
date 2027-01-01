# Inclusave

**Team:** Red dot  
**Challenge Track:** INCLUDE-TT (Accessibility & Public-Service Resilience — Trinidad and Tobago)  
**Version:** `2.0.0-cinematic`  
**Code License:** [Apache License 2.0](LICENSE)  
**Documentation License:** [CC BY 4.0](LICENSE-DOCS)  
**YouTube Demo Video (≤ 3 min):** *(Pending team review — link will be added prior to final submission)*

---

## Overview

*Inclusave* is an accessibility-focused civic communication and emergency alert mobile application designed for Trinidad and Tobago, particularly the Deaf and hard-of-hearing community.

The platform provides access to daily news, civic information and emergency notifications through synchronised video feeds featuring Trinidad and Tobago Sign Language (TTSL) interpreters and plain English captions. It also incorporates contextual TTSL learning, helping users become more familiar with sign language through everyday news and information.

Its built-in *Echo Alert* emergency notification system delivers verified safety alerts, supported by clear visual notifications and location-based maps to help users understand potential hazards and respond appropriately.

Ultimately, Inclusave seeks to bridge communication gaps, improve access to critical information and strengthen public safety by making civic communication more inclusive and accessible.

> ***In a nutshell:*** *Inclusave is more than a news or emergency alert app. It is an inclusive communication platform that helps ensure Deaf and hard-of-hearing citizens are informed, empowered and included in the everyday life and safety of the nation.*

### Who Inclusave Serves
- **Primary Community:** Deaf, hard-of-hearing and late-deafened citizens of Trinidad and Tobago (and exportable to 32+ territories via XML language packs), alongside their trusted family circles.
- **Broader Public & Civic Partners:** Hearing citizens seeking calm multi-modal safety alerts and everyday TTSL familiarity, as well as emergency curators and sign-language producers (ODPM / TTMS workflows).

---

## Core Implemented Capabilities

- **Synchronised Dual-Feed TTSL Video Player (Android Jetpack Compose + Media3 + Mobile Web PWA):**
  - Synchronised **Subject Feed** and **TTSL Interpreter** playback with smooth animated transitions between **Stacked (`↕`)** and **Side-by-Side (`↔`)** layouts, a branded split-slider control, reversible **HD Aspect-Lock** (preserving native video clarity without stretching on resize or rotation), and a calm desaturated logo placeholder while streams buffer.
  - **150 MB On-Device Media3 `SimpleCache` & Smooth Drift Sync:** Local flash caching (`InclusaveVideoCache.kt`) and micro-rate `±4%` sync adjustments deliver smooth playback across everyday mobile devices.
  - **Flexible Landscape & Portrait Ergonomics:** Full-width side-by-side landscape viewing with an auto-collapsing story rail, right-edge swipe drawer for switching videos, and an always-visible **`⟳ Portrait`** return button.
  - **Non-Obscuring Below-Video Captions & Community Voice:** Clear plain-English captions (`CC` / `✕`, `S`/`M`/`L`, `TTSL`/`Audio`/`Both`, high-contrast `Amber`, and optional `TTSL Gloss`) placed below the video so signing hands are never covered, paired with Cinema Mode and a **`💬` DHH Community Comments Overlay** (Signed Video Replies + Emoji Pack) available across all playback modes.

- **Built-In *Echo Alert* Emergency Notification System:**
  - Calm-by-default visual design that reserves high-contrast red exclusively for verified active emergencies, with permanent Photosensitivity Safe Mode (no rapid strobing).
  - **Global Floating Red Emergency Banner & Zero-Scroll TTSL Modal (`EmergencyOverlaySystem.kt`):** Automatically drops down when a verified emergency arrives and stays pinned across every screen (except the Alerts Hub) until properly acknowledged—presenting a live TTSL interpreter video panel and clear safety guidance with zero scrolling in both Portrait and Landscape.
  - Territory-aware emergency relay — **Trinidad and Tobago (`999` Police, `990` Fire, `811` Ambulance/EHS, `511` ODPM / `211` TEMA)** plus international export (`911`, `112`), 4 Android notification channels, alarm-priority haptics, lock-screen alerts, `< 1s` HMAC-signed SSE push (`/v1/events/stream`), OASIS CAP 1.2 XML parsing, `< 50 ms` Offline TTSL Emergency Vector retrieval, and offline-queued two-way **SOS**.

- **Privacy-First On-Device Ambient Sound Awareness (`AmbientSoundListener.kt` + `/api/ambient/classify`):**
  - Runs **on-device first** (16 kHz PCM DSP plus opt-in, battery-gated **YAMNet**, **PANNs**, and **Silero VAD + whisper.cpp**). Continuous microphone audio stays strictly in volatile RAM and never leaves the phone.
  - Optional sound classification defaults to **Spectral Fingerprint Only (No Voice Recorded)** with one-time auto-resetting consent and a **zero-retention** server contract (`X-Inclusave-Retention: zero-retention`).

- **Inclusave Mission Control CMS, Cloudflare R2 CDN & Anti-Spoofing Public Nodes:**
  - Password-protected 10-screen Command Center (`mission_control.html`) wired to live SQLite + `< 1s` SSE alert dispatch, centrally managed **Cloudflare R2** zero-egress media CDN routing (`/api/config`, `/api/mc/config`), and cryptographically verified public alert nodes (`<node>.missioncontrol.inclusave.org` using HMAC-SHA256, ±120s timestamp checks, and single-use nonces).
  - 4 bundled Android XML language packs (`en`, `es`, `fr`, `pt`) across 32+ territory profiles, server-driven feature flags (`GET /api/config`), and background-staged SHA-256 OTA updates.

---

## Documentation & Submission Deliverables
- **Solution Brief (≤ 3 Pages):** [docs/solution-brief.pdf](docs/solution-brief.pdf)
- **Technical Note:** [docs/technical-note.md](docs/technical-note.md)
- **Responsible AI & Inclusion Statement:** [docs/responsible-ai.md](docs/responsible-ai.md)
- **Third-Party Dependencies & Licences:** [THIRD_PARTY_LICENSES.md](THIRD_PARTY_LICENSES.md)
- **Code & Documentation Licences:** [LICENSE](LICENSE) (Apache 2.0) · [LICENSE-DOCS](LICENSE-DOCS) (CC BY 4.0)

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
- All bundled news stories, alerts and media streams run in **`SIMULATED` demonstration mode**; live ODPM/TTMS CAP 1.2 feeds (`LIVE_AUTHORIZED_ENABLED`) remain locked `False` pending formal agency MOUs.
- Contextual TTSL Learn and Community Campaigns modules are built and preserved in the codebase behind server-driven feature flags (`GET /api/config`), intentionally deactivated in the streamlined hackathon build to keep evaluation focused on daily signed civic media, Echo Alert emergency notifications, Ambient sound awareness and Mission Control.
- `POST /v1/auth/demo-token` is provided for local/hackathon evaluation only and must be replaced with OIDC/OAuth2 + MFA before public deployment.
- Opt-in neural model weight files (`yamnet_int8.tflite`, `panns_mobilenetv2.onnx`, `silero_vad.onnx`, `ggml-tiny.en-q5_1.bin`) are excluded from Git to keep the repository lightweight.
