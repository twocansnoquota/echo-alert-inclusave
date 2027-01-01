# Inclusave (with Echo Alert) — Official AIIC Open-Source AI Hackathon Submission Package

**Team:** Red dot (`@bushdev_`, `@farm-r`, `@DrTLynn`, `@Perseus`)  
**Challenge Track:** `INCLUDE-TT` (Accessibility & Public-Service Resilience — The UWI St. Augustine, Trinidad & Tobago)  
**Primary Brand:** **Inclusave** (with built-in **Echo Alert** emergency alerting engine)  
**GitHub Repository:** `https://github.com/twocansnoquota/echo-alert-inclusave` *(ready to mirror to official `github.com/aiic-org` repo upon Ticket `#49` provisioning)*  
**Code License:** Apache License 2.0 (`LICENSE`)  
**Documentation License:** Creative Commons Attribution 4.0 International (`LICENSE-DOCS` / CC BY 4.0)  
**Reporting Standard:** 100% truthful reporting of hardware-verified capabilities and known limitations; zero fabricated metrics or unbuilt claims.

---

## 1. Official AIIC Submission Checklist Mapping

| Official AIIC Deliverable | Status | Artifact / Location |
|---|---|---|
| **1. Working End-to-End Prototype** | **Verified Live (`v2.0.0-cinematic`)** | Native Android APK (`android-app/`, verified on Samsung Galaxy A12 `SM_A125M` with zero crashes) + Mobile Web PWA & 10-Screen Mission Control CMS (`backend/app.py`, `/mission_control.html`) |
| **2. Open-Source Git Repo + `README.md` + Apache 2.0 / CC BY 4.0** | **Pushed (`243cbfe`+)** | `https://github.com/twocansnoquota/echo-alert-inclusave` (`README.md`, `LICENSE`, `LICENSE-DOCS`, `THIRD_PARTY_LICENSES.md`) |
| **3. Solution Brief (Max 3 Pages)** | **Ready (2 Pages)** | [docs/solution-brief.pdf](solution-brief.pdf) + Section 3 below |
| **4. Technical Note & Security Audits** | **Ready (Updated v2.0)** | [docs/technical-note.md](technical-note.md) + [docs/INCLUSAVE_HARDCODE_SECURITY_AUDIT.md](INCLUSAVE_HARDCODE_SECURITY_AUDIT.md) + [docs/DEVICE_EFFICIENCY_TELEMETRY_BASELINE.md](DEVICE_EFFICIENCY_TELEMETRY_BASELINE.md) + [docs/ADVERSARIAL_BACKEND_AUDIT_REPORT.md](ADVERSARIAL_BACKEND_AUDIT_REPORT.md) |
| **5. Responsible AI & Inclusion Statement** | **Ready (Updated v2.0)** | [docs/responsible-ai.md](responsible-ai.md) + Section 5 below |
| **6. YouTube Demo Video (Max 3 Minutes)** | **Storyboard & Script Ready** | Section 6 below (Inclusave-first Intro + 90s live beats + Punchy Outro; link pending team recording) |
| **7. Live Pitch & Demo + v2.0 Visual Proofs** | **Ready** | [docs/ECHO_ALERT_PITCH_DECK_BLUEPRINT.md](ECHO_ALERT_PITCH_DECK_BLUEPRINT.md) + `v2.0` Home, Dual-Feed Player, Alerts Hub, and Mission Control CMS captures |
| **8. Submission Centre Draft (`aiicentre.com`)** | **Updated Draft** | Title, ~265-word v2.0 Explanation, GitHub URL, and all 6 repo checkboxes saved (YouTube URL left blank; final `Submit project` reserved for team review) |

---

## 2. Submission Centre Copy (Updated v2.0 Draft — Verified ≤ 300 Words)

- **Project Title (74/150 chars):**  
  `Inclusave — Accessible Dual-Feed TSL Media & Echo Alert Emergency Platform`
- **Project Explanation (~265/300 words):**
  > Inclusave (powered by Echo Alert) is an open-source, Deaf and Hard-of-Hearing (DHH)-first civic media, privacy-first Ambient AI, and emergency alerting platform built for Trinidad & Tobago and exportable to 32+ territories via XML language packs.
  >
  > Audio-only sirens, smoke alarms, and radio broadcasts routinely exclude DHH citizens during flash floods and household emergencies, while daily news rarely pairs synchronized Trinidad & Tobago Sign Language (TSL) with readable captions. Inclusave v2.0 unites both in a Cinematic Dark Glass Android app (Jetpack Compose + Media3), Mobile Web PWA, and 10-screen Mission Control CMS.
  >
  > Key Capabilities:
  > - Universal Dual-Feed Player: Smooth spring-animated transitions between Portrait Top/Bottom stacking and Landscape side-by-side split screen (with auto-collapsing story rail and a right-edge swipe drawer), draggable split sliders, independent tap-to-pause with micro-rate zero-chop sync, sleek YouTube-style dark settings, DHH-first Video Comments + Emoji Pack, and literal below-video captions (S/M/L, TSL/Audio/Both, Amber, TSL Gloss) that never obscure signing hands.
  > - Verified Echo Alert Engine: Calm-by-default UI reserving red strictly for verified emergencies, territory-aware emergency relay (999/911/112), Photosensitivity Safe Mode, < 1s HMAC-signed SSE push, alarm haptics, offline-queued SOS, and OASIS CAP 1.2 + < 50 ms Offline TSL Emergency Vector retrieval.
  > - Privacy-by-Design Ambient AI & Architecture: Runs on-device first (16 kHz DSP + opt-in battery-gated YAMNet, PANNs, Silero VAD + whisper.cpp). Optional sound classification defaults to non-reconstructible Spectral Fingerprints (no voice recorded), enforces per-submission auto-resetting consent and zero server retention (/api/ambient/classify), and supports server-driven feature flags (/api/config).
  > - Scope Disclosure: Contextual TSL Learn and Community Campaigns modules are built and preserved in the repo behind server-driven feature flags, intentionally deactivated in the streamlined judging build to focus evaluation on core Dual-Feed Media, Echo Alert, Ambient AI, and Mission Control CMS.

---

## 3. Solution Brief Summary (Full 2-Page PDF: `docs/solution-brief.pdf`)

### 3.1 Problem & Target Users
- **Problem:** Severe weather alerts, household smoke alarms, and emergency sirens in Trinidad & Tobago are audio-first, while daily civic news lacks synchronized TSL interpretation and non-obscuring captions.
- **Primary Users:** Deaf, Hard-of-Hearing, and late-deafened citizens of Trinidad & Tobago and their Trusted Family Circles.
- **Secondary Users:** Hearing citizens using calm multi-modal alerts or contextual TSL learning; Emergency Curators and Sign Producers (ODPM / TTMS workflows).

### 3.2 Core Solution — Inclusave (with Built-In Echo Alert)
1. **Universal Dual-Feed Player Across All Screens:** Clipped `TextureView` Media3 `ExoPlayer` rendering on Home, Story Reader, Learn (`/p2`), and Alerts Hub—supporting portrait Top & Bottom stacking, immediate landscape side-by-side, arbitrary pane order (`⇅ Swap`), independent tap-to-pause/replay with zero-lag resync, Before/After `Upres` comparison, Cinema Mode, DHH Signed Video Replies, and **literal below-video closed captions** that never cover signing hands.
2. **Echo Alert Emergency Engine:** Calm-by-default UI reserving bright red exclusively for verified emergencies; Photosensitivity Safe Mode; `< 1s` SSE push + HMAC-SHA256 signatures; 4 Android notification channels; alarm-priority haptics; offline-queued SOS + SMS fallback; **OASIS CAP 1.2 XML parser**; and `< 50 ms` **Offline TSL Emergency Vector Index**.
3. **On-Device Ambient Sound Listener & Opt-In Open-Source AI:** Default low-power 16 kHz PCM Goertzel DSP in volatile RAM (zero cloud audio upload), plus opt-in, battery-consented **YAMNet (TFLite)**, **PANNs (ONNX)**, and **Silero VAD + whisper.cpp** shout captioning.

### 3.3 National Production Deployment Requirements
1. Formal agency MOUs with ODPM and TTMS to authorize live CAP 1.2 ingestion (`LIVE_AUTHORIZED_ENABLED = True`).
2. Formal Trinidad & Tobago Deaf Community Panel governance for vetting TSL emergency sign assets.
3. Production infrastructure upgrade: agency OIDC/OAuth2 + MFA (replacing local demo tokens), TLS + vault secrets, PostgreSQL + ASGI/Redis pub/sub, and FCM / VAPID Web Push for closed-app wakeup.

---

## 4. Technical Note & Hardware Efficiency Summary (Full: `docs/technical-note.md`)
- **Measured on Physical Samsung Galaxy A12 (`SM_A125M`):**
  - *Baseline Idle:* `106.8 MB` TOTAL PSS, `-43 mA`, `31.4 °C`, `16 ms` GPU.
  - *Active Dual-Video (Opt-In AI OFF):* **`89.6%` CPU**, **`15 ms` GPU (`60 fps`)**, **`148.0 MB` TOTAL PSS**, **`8` attached Views**, zero video bleed across split panes.
- **Security Hardening (Verified via Adversarial Audit):** SQLite `PRAGMA foreign_keys = ON`, 6+ composite indexes, malformed JSON `400`, invalid token `401`, Windows case-bypass stream block `403`, `realpath`/`commonpath` traversal guard, RFC 9110 suffix byte-range support, `ffmpeg` 90s timeout, and `--push-url` SSRF check.
- **Truthful Data Disclosure:** All bundled news, alerts, and clips run in `SIMULATED` mode with zero personal citizen data and no live agency connections.

---

## 5. Responsible AI & Inclusion Summary (Full: `docs/responsible-ai.md`)
- **Zero Cloud Audio:** All microphone frames stay strictly in volatile RAM on-device.
- **Battery Transparency:** Heavy neural models (`YAMNet`, `PANNs`, `Silero VAD + whisper.cpp`) default to **OFF** and display an explicit Battery Usage Notice before opt-in.
- **Human & Deaf Community Oversight:** AI never publishes TSL captions or alerts autonomously; every AI-drafted caption/gloss passes through the **Deaf Panel Review Queue**, and offline emergency fallback retrieves only Deaf-approved clips (never hallucinated sign gestures).
- **Linguistic Inclusion:** Open-source local pipeline preserves Trinidad & Tobago Sign Language (TSL/TTSL) and Trinidadian English Creole rather than imposing US/ASL defaults.

---

## 6. 3-Minute Accessible YouTube Demo Video Storyboard (Inclusave-First)

*Recording Guidelines: Burn in high-contrast English captions (`CC`) and include a TSL interpreter inset. Upload as Unlisted or Public (not Private), include Team Red dot + Inclusave in the title, and link the official repository in the video description.*

- **0:00–0:25 — Intro (Judges & Hook):**
  > *"Good day, judges. Think about the last time you heard a breaking news bulletin, a smoke alarm, or a siren down the street—you reacted in seconds without thinking twice. For Deaf and Hard-of-Hearing citizens in Trinidad & Tobago, that entire world is silent, and even daily news rarely speaks their native language: Trinidad & Tobago Sign Language. We built **Inclusave**—an open-source, Deaf-first civic media, contextual TSL learning, and life-safety platform, powered by our built-in **Echo Alert** emergency engine. Let me show you **Inclusave** running live on an everyday Android phone."*
- **0:25–0:55 — Home Screen & Universal Dual-Feed Controls:** Show calm **Inclusave** Home screen on the phone. Tap the TSL Interpreter video to pause/replay independently while the Subject feed continues, and drag the `↔` split slider right on the Home card.
- **0:55–1:35 — Story Reader, Stacking, Landscape, `Upres` & Below-Video Captions:** Open the story. Show Portrait Top & Bottom stacking, tap `⇅ Swap Top/Bottom`, rotate to Landscape for immediate side-by-side split screen, swipe the `Upres` (`360p` vs. `1080p`) slider, and toggle **Literal Below-Video Captions** (`CC`, `CC ▾`: `S/M/L`, `TSL/Audio/Both`, `Amber`, `Gloss`)—highlighting that captions never cover the signer's hands.
- **1:35–2:15 — Contextual TSL Learn (`/p2`) & On-Device Sound Listener / Opt-In AI:** Show Learn speed/loop/keyword jump, then open *Settings → On-Device Open-Source AI (Opt-In)* to show YAMNet, PANNs, and Silero VAD + whisper.cpp behind the Battery Usage Notice dialog alongside live Galaxy A12 efficiency telemetry.
- **2:15–2:45 — Echo Alert Emergency Push & Deaf Panel CMS (`/studio`):** Push a verified alert live via SSE (`< 1s`), show the calm-to-emergency visual transition, CAP 1.2 + Offline TSL Vector Index readiness, and the Deaf Panel Caption-Sync Review Queue.
- **2:45–3:00 — Punchy Outro:**
  > *"Accessibility isn't a toggle buried in a settings menu—it's how a nation communicates with all of its citizens. **Inclusave** turns everyday signed news and contextual TSL learning into a calm daily habit—so when **Echo Alert** fires in a real emergency, nobody is left behind. 100% open-source. Apache 2.0. Built for Trinidad & Tobago, ready for the Caribbean. **Inclusave**—because inclusion saves lives. Thank you."*
