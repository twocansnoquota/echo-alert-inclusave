# Inclusave (with Echo Alert) — Competition Pitch Deck & Demo Script

**Target Format:** 5-Minute Live Hackathon Pitch + 3-Minute Demo Video + Q&A (AIIC Open-Source AI Hackathon, The UWI St. Augustine, Trinidad & Tobago — Track: `INCLUDE-TT`, Team: **Red dot**)

---

## Demo Intro & Punchy Outro Scripts (Judges & 3-Minute Video)

### Demo Intro (~20–25 Seconds — Inclusave-First)
> *"Good day, judges. Think about the last time you heard a breaking news bulletin, a smoke alarm, or a siren down the street—you reacted in seconds without thinking twice. For Deaf and Hard-of-Hearing citizens in Trinidad & Tobago, that entire world is silent, and even daily news rarely speaks their native language: Trinidad & Tobago Sign Language.*
>
> *We built **Inclusave**—an open-source, Deaf-first civic media, contextual TSL learning, and life-safety platform, powered by our built-in **Echo Alert** emergency engine. Let me show you Inclusave running live on an everyday Android phone."*

### Punchy Outro (~15–20 Seconds — Inclusave-First)
> *"Accessibility isn't a toggle buried in a settings menu—it's how a nation communicates with all of its citizens. **Inclusave** turns everyday signed news and contextual TSL learning into a calm daily habit—so when **Echo Alert** fires in a real emergency, nobody is left behind.*
>
> *100% open-source. Apache 2.0. Built for Trinidad & Tobago, ready for the Caribbean. **Inclusave**—because inclusion saves lives. Thank you."*

---

## Slide-by-Slide Pitch Script & Visual Blueprint

### Slide 1 — Title & The Hook (0:00–0:35)
- **Visual Spec:** Split dark-slate hero slide. Left: Calm **Inclusave** mobile screen showing dual-feed signed Trinidad & Tobago news with literal below-video captions. Right: **Inclusave's Echo Alert** mode activating with a high-contrast verified Flood Alert, TSL safety briefing, and haptic pulse ripples.
- **Speaker Script:** Deliver the **Demo Intro** above.

### Slide 2 — The Problem in Trinidad & Tobago (0:35–1:15)
- **Visual Spec:** Three stark, high-contrast cards:
  1. **Audio-Only Exclusion:** Sirens, smoke alarms, and radio broadcasts fail DHH citizens during flash floods, tropical waves, and household hazards.
  2. **Broken Video Ergonomics:** Tiny corner PiP interpreters and floating captions that cover a signer's hands make standard news players unusable for Deaf viewers.
  3. **The TSL Gap & Alert Fatigue:** Constant red badges dull urgency, and US-centric auto-captions miss Trinidad & Tobago Sign Language (TSL) grammar and local Creole place names.

### Slide 3 — Our Solution: Inclusave (One Calm App, Three Pillars) (1:15–2:00)
```mermaid
flowchart LR
  CMS["Inclusave Editorial CMS\n(Apache 2.0 / SQLite WAL / SSE)"] -->|"< 1s Real-Time Push\n+ HMAC Signature"| APP["Inclusave Mobile App\n(Android Compose + Media3 + Web PWA)"]
  MIC["On-Device Sound Listener\n(16kHz DSP + Opt-In YAMNet/PANNs/Whisper)"] -->|"Alarms, Sirens,\nShouts (0 Cloud Audio)"| APP
  APP -->|"1. Dual-Feed Signed News\n& Contextual TSL Learn"| U1["Daily Civic Habit"]
  APP -->|"2. Echo Alert Engine\nVerified Red + Haptics + CAP 1.2"| U2["Life-Safety Action"]
  APP -->|"3. Two-Way SOS\n& I Am Safe Check-In"| CMS
```
- **Speaker Script:**
  > *"**Inclusave** unites three capabilities in one calm app: first, a **Universal Dual-Feed Player** where every news and learning screen puts the TSL interpreter on equal footing with the broadcast; second, **Echo Alert**, our calm-by-default emergency engine where red is strictly reserved for verified emergencies; and third, a privacy-first **On-Device Sound Listener** that hears smoke alarms, sirens, and urgent shouts on the user's behalf with zero cloud audio upload."*

### Slide 4 — Live Demo Walkthrough (2:00–3:30)
- **Exact 90-Second Live Demo Beats (Verified on Physical Samsung Galaxy A12 `SM_A125M` + Web Preview):**
  1. **Home & Universal Dual-Feed Controls (20s):** Show calm **Inclusave** Home screen. Tap the TSL Interpreter video directly to pause/replay independently while the Subject feed continues, then drag the `↔` split slider right on the Home card.
  2. **Story Reader, Portrait Stacking & Below-Video Captions (25s):** Tap the story to open the full Dual-Feed view. Show **Portrait Top & Bottom stacking**, tap **`⇅ Swap Top/Bottom`** to put the TSL Interpreter on top, rotate to **Landscape** for immediate side-by-side split screen, toggle **`Upres`** (`360p` vs. `1080p` swipe), and customize **Literal Below-Video Captions** (`CC ▾`: `S/M/L`, `TSL/Audio/Both`, high-contrast `Amber`, `Gloss`)—never covering a single pixel of the signer's hands.
  3. **On-Device Sound Listener, Opt-In AI & Battery Telemetry (25s):** Open *Settings → On-Device Open-Source AI (Opt-In)* to show **YAMNet (TFLite)**, **PANNs (ONNX)**, and **Silero VAD + whisper.cpp** gated by a **Battery Usage Notice** dialog, alongside live hardware telemetry (`15 ms` GPU / `60 fps`, `89.6%` dual-video CPU, `148 MB` PSS on a mid-range Galaxy A12).
  4. **Echo Alert & CMS Live SSE Push (20s):** Show `/studio` pushing a verified alert in `< 1s` via SSE + HMAC signature, backed by our **OASIS CAP 1.2 XML parser** and `< 50 ms` **Offline TSL Emergency Vector Index**.

### Slide 5 — Responsible Open-Source AI & Deaf Community Leadership (3:30–4:15)
- **Visual Spec:** `faster-whisper` → `MediaPipe Pose/Hands` → `DTW Alignment` → `Ollama Qwen2.5-VL Gloss` → **Mandatory Deaf Panel Review Gate** (`DEAF_PANEL_APPROVED`).
- **Speaker Script:**
  > *"Everything in **Inclusave** is 100% open-source with zero proprietary AI lock-in. All microphone audio stays in volatile RAM on the user's phone, heavy AI models require explicit battery opt-in, and AI never publishes alone—every TSL gloss passes through a **Deaf Panel Review Queue**, and offline emergency fallback retrieves only Deaf-approved TSL clips."*

### Slide 6 — Audited, Benchmarked & Ready for Trinidad & Tobago (4:15–5:00)
- **Visual Spec:** Two-column card: **Built & Verified Today** (Native Android APK + Web PWA, `60 fps` dual-video verified on Galaxy A12, adversarial backend security audit, Apache 2.0 / CC BY 4.0) vs. **National Rollout Gates** (ODPM/TTMS CAP 1.2 MOUs, OIDC agency auth, Deaf Community Panel governance, FCM/Web Push).
- **Closing Line:** Deliver the **Punchy Outro** above.

---

## Judge Q&A Defense Cheat Sheet (100% Truthful)
- **Q: Is Inclusave connected to live ODPM/TTMS feeds right now?**
  - *A: No—by design, `LIVE_AUTHORIZED_ENABLED` is locked `False` until formal agency MOUs and security gates are signed. We built a real OASIS CAP 1.2 XML parser and run in realistic `SIMULATED` mode with real SQLite persistence, SSE push, and Android/Web clients.*
- **Q: How does the Ambient Sound Listener protect privacy and battery life?**
  - *A: 100% on-device in volatile RAM—zero cloud audio upload. By default, only ultra-low-power Goertzel DSP runs (`-43 mA` idle baseline). Heavy neural models (YAMNet, PANNs, Silero VAD + whisper.cpp) are strictly opt-in behind a Battery Usage Notice dialog.*
- **Q: How does Inclusave perform on affordable phones common in Trinidad & Tobago?**
  - *A: We benchmarked live on a physical Samsung Galaxy A12 (`SM_A125M`): active dual-video runs at `15 ms` GPU (`60 fps`), `89.6%` CPU, and `148 MB` PSS with zero video bleed across panes.*
