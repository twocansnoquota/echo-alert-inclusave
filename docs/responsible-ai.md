# Inclusave — Responsible AI & Inclusion Statement

**Team:** Red dot | **Track:** INCLUDE-TT | **License:** CC BY 4.0

---

## 1. Why AI Is Appropriate (and Where It Is Deliberately Constrained)
AI is appropriate for Inclusave because it can expand the availability, reach, and responsiveness of accessible communication. In a country where access to qualified sign language interpreters may be limited, AI can help bridge some of those gaps by supporting the translation and presentation of everyday civic information and emergency communications.

However, we recognise that sign language is a complex, fully developed language, and AI is not a substitute for human linguistic expertise or cultural understanding.

Our approach is to use AI as an assistive technology, not an autonomous authority. We deliberately retain human oversight, particularly for critical information, and recognise the importance of involving the Deaf community and qualified TTSL specialists in developing and validating the system.

Ultimately, we are not using AI simply because it is innovative. We are exploring how it can serve a meaningful social purpose: making information more accessible, strengthening public safety and ensuring that no citizen is excluded from communication because of a disability.

## 2. What AI Does in Inclusave
- **On-Device Environmental Sound Assistance (Opt-In):** Low-power deterministic Goertzel DSP runs by default. Users may optionally enable open-source on-device models—**YAMNet (TFLite)**, **PANNs (CNN14-MobileNetV2 ONNX)**, and **Silero VAD + whisper.cpp**—to classify alarms, sirens, knocks, and urgent nearby shouts into high-contrast visual + haptic alerts.
- **Editorial Caption-Sync Acceleration (Human-in-the-Loop):** An optional local worker (`caption_sync_worker.py`) uses **faster-whisper**, **MediaPipe** pose/hand motion segmentation, Dynamic Time Warping (DTW), and local **Ollama (`qwen2.5vl:7b`)** to draft TSL caption alignments and gloss hints.
- **Offline Emergency Sign Retrieval (Zero Generative Hallucination):** When networks fail during a storm, `OfflineTslVectorIndex` retrieves the closest **Deaf-Panel-approved** TSL emergency video clip locally in `< 50 ms`—never generating unvetted synthetic sign gestures.

## 3. Limitations & Failure Modes
- **Acoustic False Positives/Negatives:** Deterministic frequency-band DSP can trigger on loud music or appliances in noisy rooms; opt-in neural classifiers reduce false positives at the cost of higher CPU/battery usage (`~2.5%–3.4%/hr`), which is explicitly disclosed via an opt-in Battery Usage Notice dialog before activation.
- **Creole & Local Place-Name ASR Errors:** Standard Whisper weights can mis-transcribe Trinidadian English Creole and local place names (*Caroni, Chaguanas, Guapo, ODPM, WASA, T&TEC*), which is why human review is mandatory before publication.
- **Connectivity & Closed-App Push:** Current SSE push requires an active foreground/background connection; production deployment pairs this with FCM / Web Push and pre-cached offline TSL clips.

## 4. Bias, Linguistic Sovereignty & Affected Groups
Commercial speech and sign AI models are overwhelmingly trained on US English and ASL, risking linguistic erasure of Trinidad & Tobago Sign Language (TSL / TTSL) and local Creole. By keeping the entire pipeline 100% open-source, locally runnable, and governed by a **Deaf Panel Review Queue**, local Deaf reviewers retain authority over TSL glosses, non-manual markers, and cultural accuracy.

## 5. Privacy-by-Design & User Data Rights
- **On-Device First (Zero Continuous Cloud Audio):** All microphone PCM frames in the Ambient monitor and opt-in YAMNet/PANNs/Silero VAD/whisper.cpp modules are processed strictly in volatile RAM on the user's device. Continuous audio is never written to disk or streamed to any server.
- **Spectral-Fingerprint-First Classification & Zero-Retention Contract:** When a user opts in to identify an unknown household sound via `POST /api/ambient/classify`, the app defaults to sending **non-reconstructible acoustic summary features** (dominant frequency, RMS dB) rather than voice audio, enforces explicit **one-time per-submission consent** that automatically resets after every send, and honors a strict `X-Inclusave-Retention: zero-retention` server contract with immediate local buffer purge.
- **Server-Driven Governance & No Personal Data in Demo Build:** Feature flags (`GET /api/config`) cleanly gate optional modules (e.g. `Learn` & `Campaigns` preserved in code but deactivated in the streamlined demo build), and all bundled stories, alerts, and user records are synthetic demonstration fixtures.

## 6. Transparency & Human Oversight
- **Mandatory Human Authority:** AI cannot publish emergency alerts or TSL captions autonomously. Emergency issuance is restricted to authorized human `CURATOR`/`SUPERVISOR` roles, and every editorial/alert mutation is recorded in a tamper-evident SHA-256 hash-chained `audit_event_log`.
- **Explicit Provenance:** Every simulated alert and caption cue carries clear status metadata (`SIMULATED` badge, `FLAGGED_PANEL_REVIEW` vs. `DEAF_PANEL_APPROVED`).

## 7. Accessibility, Sensory Safety & Lived-Experience Grounding
- **Calm-by-Default Visual Hierarchy:** Bright red is strictly reserved for verified active emergencies to prevent visual fatigue and sensory dulling.
- **Permanent Photosensitivity Safe Mode:** Rapid strobing is permanently disabled; visual alerts use steady high-contrast banners and slow, safe torch pulses (`650 ms` on / `550 ms` off).
- **Flexible DHH Video Ergonomics:** Resizable split-screen and Top/Bottom stacking in any order, independent tap-to-pause/replay with zero-lag resync, and **literal below-video closed captions** (never covering the signer's hands or face) with customizable size, track, high-contrast amber theme, and optional TSL gloss.
- **Community Partnership Path:** Prior to national production rollout, formal co-design and sign-vetting governance with Trinidad & Tobago's Deaf community organizations (including TSL interpreters and Deaf educators) is an explicit deployment gate.
