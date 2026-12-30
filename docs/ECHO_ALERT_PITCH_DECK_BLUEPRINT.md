# Echo Alert × Inclusave — Competition Pitch Deck & Visual Blueprint

**Target Format:** 5-Minute Live Hackathon Pitch + 3-Minute Q&A (AIIC Open-Source AI Hackathon, The UWI St. Augustine, Trinidad & Tobago)

---

## Slide-by-Slide Pitch Script & Supplementary Visuals

### Slide 1 — Title & The Hook (0:00–0:35)
- **Visual Spec**: Split dark-slate hero slide. Left: A quiet, calm phone screen showing signed Trinidad & Tobago news. Right: The same screen transforming with a high-contrast verified Flood Alert, live TSL interpreter, and haptic pulse ripples.
- **Speaker Script**:
  > *"When a flash flood siren sounds at 2 a.m. in Port of Spain, or a smoke alarm goes off in an apartment, a hearing person wakes up in two seconds. A Deaf or Hard-of-Hearing citizen hears nothing. Today in Trinidad & Tobago, emergency alerts and breaking news are still built for ears first—and Deaf citizens are left waiting on text fragments or unverified social media. We built **Echo Alert × Inclusave**: an open-source, Deaf-first emergency alerting, environmental sound listening, and contextual TSL learning platform."*

### Slide 2 — The Problem in Trinidad & Tobago (0:35–1:15)
- **Visual Spec**: Three stark, uncluttered stat/pain-point cards (icon + 1-line truth):
  1. **Audio-Only Danger**: Sirens, radio bulletins, and smoke alarms fail DHH citizens.
  2. **Alert Fatigue & Unverified Noise**: Constant red UI badges dull urgency; unverified forwards cause panic.
  3. **The TSL Gap**: Standard auto-captions miss Trinidad & Tobago Sign Language (TSL) grammar, and Deaf citizens rarely get synchronized TSL alongside breaking civic news.
- **Speaker Script**:
  > *"Our design starts from three realities: First, alerts that rely on sound fail when a phone is locked or in a pocket. Second, slapping red icons everywhere dulls a user's senses so real emergencies blend in. Third, accessibility isn't an afterthought—captioned text alone is not equal to native TSL comprehension."*

### Slide 3 — Our Solution: Three Pillars in One Calm App (1:15–2:00)
- **Visual Spec**: Clean 3-column architectural diagram (can be rendered directly from Mermaid below):

```mermaid
flowchart LR
  CMS["Inclusave Editorial CMS\n(Apache 2.0 / SQLite WAL / SSE)"] -->|"< 1s Real-Time Push\n+ HMAC Signature"| APP["Echo Alert Mobile App\n(Android Compose + Web PWA)"]
  MIC["Ambient Sound Listener\n(16kHz PCM + Goertzel DSP)"] -->|"Alarms, Sirens,\nDoorbells"| APP
  APP -->|"1. Calm Signed News\n& Contextual TSL Learn"| U1["Daily Habit & Literacy"]
  APP -->|"2. Verified Emergency\nRed + Haptics + TSL"| U2["Life-Safety Action"]
  APP -->|"3. Two-Way SOS\n& I Am Safe Check-In"| CMS
```

- **Speaker Script**:
  > *"Echo Alert unites three capabilities in one calm, everyday app: **Signed News & Contextual TSL Learning** so people actually keep the app installed and open; **Verified Emergency Alerting** where red is strictly reserved for real emergencies, backed by alarm-override haptics and real-time SSE push; and an on-device **Ambient Sound Listener** that listens for smoke alarms, sirens, horns, and doorbells on the owner's behalf."*

### Slide 4 — Live Demo Walkthrough (2:00–3:30)
- **Visual Spec**: Live screen share of `http://127.0.0.1:8121/` (Mobile App) side-by-side with `/studio` (CMS) and `/p2` (Learn).
- **Exact 90-Second Demo Beats (100% Real, Verified Today)**:
  1. **Calm Everyday UI & Dual-Feed Story View (20s)**: Show Home screen—calm teal/slate palette, zero red clutter. Tap a story to open the **Inclusave Dual-Feed Player**: drag the Subject/TSL Signer split slider (`70/30`, `50/50`, `30/70`), toggle **Literal Below-Video Captions** (`CC` + `CC ▾` size/amber/track flexibility), swipe the **Upres (`360p` vs `1080p`)** comparison slider, and open **Cinema Mode** with a **Signed Video Reply** comment.
  2. **Learn Activity `/p2` (20s)**: Show side-by-side News + TSL Signer playback, cycle speed (`1× → 0.5× → 0.75×`), toggle full-video `Loop`, tap a keyword card to jump straight to the sign.
  3. **Ambient Sound Listener (25s)**: Open *Menu → Ambient Sound Listener*, trigger *Test Smoke*—show the instant high-contrast visual alert card (`86 dB • 3180 Hz`), haptic feedback, and Detected Sound Log.
  4. **CMS → Live Device Push (25s)**: Switch to `/studio` showing connected Android & Web devices in *Remote Devices & Production Config Push*, click *Push Remote Config to Devices*, and show instant SSE delivery.

### Slide 5 — Responsible Open-Source AI & "No Caption Survives Unless Duly Signed" (3:30–4:15)
- **Visual Spec**: Pipeline graphic showing `Whisper ASR` → `MediaPipe Pose/Hands` → `DTW Alignment` → `Ollama Qwen2.5-VL Gloss` → **Human Deaf Panel Review Gate** (`DEAF_PANEL_APPROVED`).
- **Speaker Script**:
  > *"Because this is an Open-Source AI hackathon, we didn't bolt on a black-box cloud API. Our caption-sync worker runs fully open-source: **faster-whisper** for speech transcription, **MediaPipe** for signer pose/hand motion segmentation, **DTW** for time alignment, and local **Ollama Qwen2.5-VL** for gloss drafting. Critically, AI never publishes alone—every unsigned or low-confidence cue is routed to our **Deaf Panel Review Queue** before publication."*

### Slide 6 — Production Readiness, Open-Source Licensing & Impact (4:15–5:00)
- **Visual Spec**: Two-column card: **Built & Verified Today** (Android APK compiling cleanly, SQLite WAL + FK + 6 indexes, SSE push, HMAC-signed responses, Apache 2.0 / CC BY 4.0) vs **Next 90 Days for National Rollout** (ODPM/TTMS CAP 1.2 integration, OIDC agency auth, YAMNet/PANNs on-device sound ML, offline TSL emergency pack).
- **Closing Line**:
  > *"Safety shouldn't depend on whether you can hear a siren. Echo Alert is open-source, audited, and ready to partner with Trinidad & Tobago's Deaf community and emergency agencies. Thank you."*

---

## Judge Q&A Defense Cheat Sheet (100% Truthful)
- **Q: Is this connected to live ODPM/TTMS feeds right now?**
  - *A: No—by design, `LIVE_AUTHORIZED_ENABLED` is locked `False` until formal agency MOUs and security gates are signed. Everything runs in a realistic `SIMULATED` mode with real SQLite persistence, real SSE push, and real Android/Web clients.*
- **Q: How does the Ambient Sound Listener work without sending private room audio to the cloud?**
  - *A: 100% on-device. Android (`AudioRecord`) and Web (`AudioContext`) analyze raw PCM frequency bands locally using Goertzel/FFT energy and never record or transmit microphone audio to any server.*
- **Q: What did your own security audit find?**
  - *A: We ran an adversarial audit of all 3,200+ lines of backend code: we immediately enforced SQLite foreign keys, added 6 composite indexes, closed Windows case-bypass stream downloads, fixed RFC 9110 range requests, and added malformed-JSON/token guards. We transparently document remaining production gates (OIDC auth replacing demo tokens, Postgres/Redis scaling) in our Technical Note.*
