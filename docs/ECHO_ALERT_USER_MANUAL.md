# Inclusave (with Echo Alert) — User's Manual & Platform Guide

*Licensed under Creative Commons Attribution 4.0 International (CC BY 4.0).*

---

## Part 1: Using Inclusave (As Currently Built)

**Inclusave** is a Deaf and Hard-of-Hearing (DHH)-first signed news, contextual Trinidad & Tobago Sign Language (TSL) learning, and life-safety alerting application (powered by its built-in **Echo Alert** engine), available on **Android (Jetpack Compose + Media3)** and **Mobile Web PWA** (`http://127.0.0.1:8121/`).

### 1. Calm Visual Design Philosophy
- **Emergency Red is Reserved Strictly for Active Emergencies:** Everyday news, learning, navigation, and menus use calm dark slate, teal, and violet accents. Bright red appears **only** when a verified **Echo Alert** emergency broadcast is active—preventing alert fatigue.
- **Photosensitivity Safe Mode:** Rapid flashing/strobing is permanently disabled. Visual alerts use high-contrast banners, steady borders, and optional slow camera torch pulses (`650 ms` on / `550 ms` off).

### 2. Universal Dual-Feed Video Player (Home, Story Reader, Learn & Alerts Hub)
Every screen that displays a TSL Interpreter uses **Inclusave's Universal Dual-Feed Player**:
- **Landscape Side-by-Side (Automatic):** Rotating to landscape immediately displays the **Subject Feed** and **TSL Interpreter** side-by-side (`↔`) unless single-video mode is explicitly selected in Settings.
- **Portrait Top & Bottom Stacking in Any Order:** In portrait, videos stack vertically (`↕`). Tap **`↕ Stacked` / `↔ Side-by-Side`** anytime to switch layouts, and tap **`⇅ Swap Top/Bottom`** (or tap/drag the `Subject Feed ⇅` / `TSL Interpreter ⇅` badge) to put whichever video you prefer on top.
- **Resizable Split Slider & Presets:** Drag the purple/cyan divider smoothly in any orientation or screen size, or tap presets: **Subject Focus (`70/30`)**, **Balanced (`50/50`)**, **Sign Focus (`30/70`)**, **Subject Only**, or **Signer Only**.
- **Shared Timeline, Independent Tap-to-Pause & Zero-Lag Resync:**
  - Tap either the **Subject** or **TSL Interpreter** video directly to pause/replay it independently while the other continues playing (`PAUSED • TAP TO RESYNC`).
  - Each panel remembers its last played frame; the actively playing video drives the shared timeline controls. Resuming a paused video snaps it cleanly back into sync without lag.
  - Pressing Master Play (`▶`) when both videos are paused starts **both together** in Play-Together mode, or starts only the chosen feed in Single-Play mode.
- **Per-Pane Controls:** Subject pane provides `▶/❚❚`, `-5s`, `+5s`, and `🔊/🔇`; Interpreter pane provides `▶/❚❚`, playback speed (`0.75×`–`1.5×`), and manual **`⟳ Sync`**.
- **Literal Below-Video Closed Captions:** Captions appear as clean literal text **below** the video stage (never covering signing hands). Tap **`CC`** or inline **`✕`** to hide/show anytime, or tap **`CC ▾`** / **`⚙`** to customize **Size (`S`/`M`/`L`)**, **Track (`TSL` / `Audio` / `Both`)**, **Theme (`Classic` White-on-Black / `Amber`-on-Black)**, and **TSL Gloss**.
- **Before/After `Upres` Comparison Slider:** Tap **`Upres`** to swipe between **Original (`360p`)** and **HD Upres-ed (`1080p`)** (top/bottom in portrait, side-by-side in landscape).
- **Cinema Mode, Synced Transcript & DHH Commentary:** Tap **`Cinema`** for full-viewport viewing; use the **Transcript** tab to jump to any cue; post text comments, **`@ mm:ss`** timestamp jump links, and isolated **Signed Video Replies** in the **Comments** tab.

### 3. Echo Alert — Verified Emergency Broadcasts & Alerts Hub
- **Calm Standby:** Zero red distractions when no verified emergency is active.
- **Active Verified Emergency:** Authorized broadcasts deliver in `< 1 second` via **Real-Time SSE (`/v1/events/stream`)** with HMAC-SHA256 signatures, distinct alarm-priority vibration patterns, Android Lock-Screen Full-Screen Intent (`echo_emergency`), TSL safety briefings, and **`I Am Safe`** family check-in.
- **Offline Emergency Resilience:** Built-in **OASIS CAP 1.2 XML parser** and `< 50 ms` **Offline TSL Emergency Sign Vector Index** retrieve Deaf-Panel-approved safety clips even when networks fail.

### 4. On-Device Ambient Sound Listener & Opt-In Open-Source AI
- Open via **Menu → Ambient Sound Listener** (monitors smoke alarms, sirens, horns, doorbells/knocks, and loud shouts locally in volatile RAM with **zero cloud audio upload**).
- **Opt-In Battery-Aware AI Upgrades (`Menu → Settings → On-Device Open-Source AI`):**
  - Disabled by default to protect battery life.
  - Users can opt in—after reviewing an explicit **Battery Usage Notice**—to **YAMNet (TFLite)**, **PANNs (CNN14-MobileNetV2 ONNX)**, and **Offline Shout STT (`Silero VAD + whisper.cpp`)**.
  - View live **Device Efficiency Telemetry** (Battery %, Voltage mV, Current mA, Temp °C, App/Native RAM MB, and estimated hourly AI drain) right inside Settings.

### 5. Learn Activity (`/p2`) & Two-Way SOS
- **Learn (`/p2`):** Study news alongside TSL at `0.5×`–`1.25×` speed, full-video loop, keyword timestamp jump, and saved learning segments.
- **Two-Way SOS (`Menu → SOS`):** Share your landmark, notify your Trusted Family Circle, and rely on automatic offline queueing + one-tap **SMS fallback** when signal drops.

### 6. Editorial CMS Studio (`/studio`) & Mobile Preview Workbench
- **CMS Studio (`/studio`):** Manage stories, Deaf Panel Caption-Sync Review Queue, open-source Auto-Sync Pipeline, active weather/utility icons, and live SSE device push.
- **Browser Mobile Preview (`http://127.0.0.1:8121/`):** Use **`☰ Hide Panel`** to collapse the preview sidebar for full-phone viewing, and switch Portrait / Landscape (A12m) / Rotate in place without interrupting video playback.

---

## Part 2: Production Roadmap for Trinidad & Tobago
1. **Live ODPM & TTMS CAP 1.2 Integration:** Formal agency MOUs + cryptographic signature verification (`Ed25519`/`X.509`).
2. **Pre-Cached Offline TSL Emergency Pack:** Bundle ~15 MB of Deaf-Panel-approved TSL disaster action clips inside the APK/PWA cache.
3. **Geofenced Parish & Polygon Targeting:** Filter urgent wakeups by user/family parishes (e.g., Caroni River Basin vs. Tobago).
4. **Closed-App Wakeup & Wearables:** Pair SSE with FCM (Android), VAPID Web Push (Web), Wear OS wrist haptics, and smart-home visual lighting alerts.
