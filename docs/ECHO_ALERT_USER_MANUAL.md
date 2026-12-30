# Echo Alert × Inclusave — User's Manual & Alert Enrichment Guide

*Licensed under Creative Commons Attribution 4.0 International (CC BY 4.0).*

---

## Part 1: Using Echo Alert (As Currently Built)

Echo Alert × Inclusave is a Deaf and Hard-of-Hearing (DHH)-first emergency alerting, signed news, and contextual Trinidad & Tobago Sign Language (TSL) learning application available on **Android (Jetpack Compose)** and **Mobile Web Preview** (`http://127.0.0.1:8121/`).

### 1. Calm Visual Design Philosophy
- **Emergency Red is Reserved Strictly for Active Emergencies**: During normal everyday operation, navigation icons, video play buttons, Saved badges, and SOS menu entries use calm dark slate, teal, and sky-blue tones. Bright red appears **only** when a verified emergency alert is active—preventing alert fatigue and preserving immediate visual urgency.
- **Photosensitivity Safe Mode**: Rapid flashing/strobing is permanently disabled. Visual cues use high-contrast banners, steady borders, and optional slow camera flashlight pulses (`650 ms` on / `550 ms` off).

### 2. Home Screen & Inclusave Dual-Feed Story View
- **Top Header**: Displays Inclusave branding, active weather/utility condition icons (tap any icon for guidance), search, and profile/settings access.
- **Breaking / Lead Story & Dual-Feed Player**:
  - Tapping any story opens the **Inclusave Dual-Feed Experience** with a synchronized **Subject Feed (left)** and **TSL Interpreter (right)** connected by a draggable split-screen slider (**drag left → more Signer**, **drag right → more Subject**), plus one-tap presets: **Subject Focus (`70/30`)**, **Balanced (`50/50`)**, **Sign Focus (`30/70`)**, **Subject Only**, and **Signer Only**.
  - **Readability Guards & Portrait Top/Bottom Mode**: Configurable minimum interpreter width (`110px` / `140px` / `180px`) and automatic **Top & Bottom Vertical Stack** in portrait orientation (or `< 460px`), with **Side-by-Side** in landscape. Tap **`⇅ Swap Top/Bottom`** (or tap/drag either pane badge) to choose whether the Subject Feed or TSL Interpreter appears on top.
  - **Literal Below-Video Closed Captions**: Captions appear as clean, literal closed-caption text **below** the video stage (never covering the Subject or TSL Signer). Tap **`CC`** or the inline **`×`** button to hide/show them anytime, or tap **`CC ▾`** (or open **Details**) to customize **Size (`S`/`M`/`L`)**, **Track (`TSL` / `Audio` / `Both`)**, **Theme (`Classic` White-on-Black / `Amber`-on-Black)**, and **TSL Gloss**.
  - **Before/After Upres Comparison Slider**: Tap **Upres** in the player bar to compare **Original (`360p`)** vs. **HD Upres-ed (`1080p`)**—using a side-by-side swipe in landscape and a top/bottom swipe in portrait—with touch-anywhere dragging and a **`⇅ Swap Top/Bottom`** / **`⇅ Swap Sides`** toggle.
  - **Master-Follower Sync & Cinema Mode**: Unified timeline (`▶`/`❚❚`, `-10s`/`+10s`, scrubber, `0.75×`–`1.5×` speed), per-story **Interpreter Sync Offset (`±ms`)** in **Details**, and full-viewport **Cinema Mode** with a collapsible **Comments Drawer**.
  - **DHH-First Commentary & Signed Video Replies**: Post text comments, attach **`@ mm:ss`** timestamp jump links, filter by *All / Signed Video / Timestamped*, and record or attach isolated **Signed Video Replies** that play inside their own comment card without interrupting the main interpreter.
- **Top Stories & `See All ›`**: Tap **`See All ›`** to expand all stories into a full vertical list (toggles to **`Compact ‹`**).
- **Community News**: Browse neighbourhood updates filtered by topic, mark interest, or tap the share icon to post a community note.

### 3. Alerts Hub & Verified Emergency Broadcasts
- **Calm Standby**: When no verified emergency is active, the app stays calm with zero red distractions.
- **Active Verified Emergency**: When an authorized agency (e.g., ODPM/TTMS in live mode, or CMS Supervisor in demo mode) publishes an alert:
  - Devices connected via **Real-Time SSE (`/v1/events/stream`)** receive the alert in `< 1 second`.
  - **Multi-Modal DHH Delivery**: Distinct alarm-usage vibration patterns (Extreme: 3 long pulses; Severe: 2 strong pulses; Moderate: 3 short pulses), Android Lock-Screen / Full-Screen Intent notification (`echo_emergency` channel), and high-contrast Alert Panel with TSL emergency briefing video.
  - **Quick Action Tiles**: *Safety Actions*, *Emergency Kit*, *Preparedness Guides*, and **`I Am Safe`** (sends an `I_AM_SAFE` check-in to the CMS / Trusted Family Circle).
- **Alerts Hub Categories**: View Weather, Traffic, Utilities, and Community advisories with TSL signed briefings.

### 4. Ambient Environmental Sound Listener (DHH Daily Companion)
- Open via **Menu → Ambient Sound Listener** (Android & Web).
- Tap **Start Listening** (grants microphone permission) to monitor your surroundings in real time for:
  - **Smoke / Fire Alarms** (`2800–3800 Hz` sustained/beeping tone — urgent alert)
  - **Emergency Sirens** (`650–1800 Hz` wailing/sweep — urgent alert)
  - **Vehicle Horns / Loud Hazards** (`350–600 Hz`)
  - **Doorbells / Knocks / Chimes** (sharp transient impulse)
  - **Loud Calls / Shouts Nearby**
- Displays a live **dB & Hz meter**, adjustable **Trigger Threshold**, optional **Slow Camera Flashlight Pulse** (Android), **Self-Test buttons** (*Smoke*, *Siren*, *Doorbell*), and a **Detected Sound Log**.

### 5. Learn Activity (Contextual TSL Study — `/p2`)
- Synchronized **News Video (left)** + **TSL Signer (right)** dual-pane player.
- **Enhanced Learning Controls Dock**:
  - **Play/Pause**, **`-5s`**, **`+5s`**, **Playback Speed** (`0.5×`, `0.75×`, `1.0×`, `1.25×` synced to both videos), **Full-Video Loop (`🔁 Loop`)**, **Captions (`CC`)**, **Mute/Unmute**, and **Fullscreen (`⛶`)**.
  - Videos play continuously from start to end with **no forced predefined marker loops**.
- **Study Modes**: *Play Together*, *Study Sign*, and *Study Video*.
- **Interactive Learning Tabs**: *Meaning*, *English*, *TSL*, and *More* — tap any keyword card to jump straight to that sign's timestamp, or tap **Add to My Learning** to save segments to your **Saved** tab.

### 6. Two-Way SOS (`Menu → SOS`)
- Enter your location/landmark, toggle *Notify Trusted Family Circle* and optional photo consent, and tap **Send SOS**.
- **Offline Queueing**: If there is no signal, Android saves the SOS locally and automatically retries when online—and offers a one-tap **Open a text message (SMS)** fallback with pre-filled text.

### 7. Settings & Accessibility (`Menu → Settings`)
- **Video Playback Control Surface**: Switch between *Compact Floating Controls* and ***Wider Control Surface*** (larger touch targets + thicker timeline scrubber across both Home and Learn).
- **TSL Sign Display**: Side-by-Side (Recommended), Blurred Corner Cue, or Classic Corner PiP.
- **Captions, Text Size, Sign Language (`TSL`/`TTSL`/`NONE`), Haptics, Bottom Bar Highlight** (defaults to calm *Dark slate*).

### 8. Editorial CMS Studio (`/studio`)
- Manage news stories, Deaf Panel Caption-Sync Review Queue, **Open-Source Auto-Sync Pipeline**, active condition icons, **Approve & Publish / Takedown**, **Cancel Active Alert**, and **Remote Devices & Production Config Push** (pushes stream links & broadcasts live via SSE to connected Android and Web devices).

---

## Part 2: Making Echo Alert Even Better — Especially the Alert Section

To elevate Echo Alert from a strong prototype to a life-saving national civic utility for Trinidad & Tobago's DHH community:

1. **CAP 1.2 Native Ingestion & Cryptographic Verification**:
   - Ingest official **Common Alerting Protocol (CAP 1.2 XML)** feeds directly from ODPM and TTMS, verifying agency digital signatures (Ed25519/X.509) on-device so spoofed alerts can never display a "Verified" badge.
2. **Pre-Cached Offline TSL Emergency Sign Library**:
   - Bundle a compact (~15 MB) set of **Deaf-panel-approved TSL emergency action clips** (*Flash Flood — Move to Higher Ground*, *Hurricane Warning — Shelter Indoors*, *Tsunami — Evacuate Coast*, *Earthquake — Drop, Cover, Hold*, *All Clear*) inside the APK/PWA cache so even when mobile towers fail during a storm, the TSL emergency briefing still plays immediately offline.
3. **Geofenced Parish & Polygon Targeting**:
   - Filter alerts by the user's selected parish(es) + optional GPS polygon intersection (e.g., Caroni River Basin vs. Tobago) so users only get High-Urgency wakeups for hazards affecting them or their saved family parishes.
4. **Two-Way Visual Emergency Check-In & Shelter Map**:
   - Upgrade *I Am Safe* into a **Family Circle Status Board** (green/amber/needs-help visual tiles) and add an offline-cached **Accessible Emergency Shelter Directory** showing which ODPM shelters have TSL interpreters, wheelchair ramps, and backup power.
5. **Wearable & Smart-Home Visual Bridge**:
   - Mirror urgent Echo Alert & Ambient Sound Listener events to Wear OS watches (wrist vibration while sleeping) and smart bulbs (slow red/amber room illumination for Deaf households at night).
6. **Persistent Background Foreground Service + FCM / Web Push**:
   - Pair the SSE live stream with Firebase Cloud Messaging (high-priority data messages) on Android and VAPID Web Push on mobile browsers so alerts wake locked phones even when the app is completely closed, with an onboarding wizard for Android 14+ *Full-Screen Intent* and *DND Bypass* permissions.
7. **Alert-to-Learn Continuity ("Preparedness Between Storms")**:
   - Link every non-emergency Weather/Traffic/Utility advisory directly to a 30-second contextual TSL micro-lesson so users build disaster vocabulary *before* an emergency strikes.
