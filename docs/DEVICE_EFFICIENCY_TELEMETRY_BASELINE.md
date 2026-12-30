# Echo Alert × Inclusave — Device Battery & Efficiency Telemetry Baseline

**Device Under Test:** Samsung Galaxy A12 (`SM_A125M`, ARM64, Android, Wi-Fi ADB `192.168.100.233:35211`)  
**Timestamp (Baseline — Pre-Open-Source AI Models Enabled):** `2026-12-30T15:42-04:00`  
**Build Under Test:** `com.inclusave.echoalert` (Jetpack Compose + AndroidX Media3 `ExoPlayer` + Goertzel DSP Ambient Listener)

---

## 1. Hardware-Measured Baseline Metrics (Low-Power Default Mode)

| Telemetry Dimension | Baseline Value | Assessment |
|---|---:|---|
| **Battery Level** | `84%` (`4083 mV`, `4225 mAh` charge counter) | Discharging cleanly on battery (no AC/USB) |
| **Battery Temperature** | `31.4 °C` (`314` tenths °C) | Cool / normal thermal envelope |
| **Instantaneous Current Draw** | `-43 mA` | Low idle/foreground power draw |
| **Total Memory (PSS)** | `106.8 MB` (`106,846 KB`) | Lean for dual-video Compose + Media3 |
| **Resident Set Size (RSS)** | `151.7 MB` (`151,674 KB`) | Healthy on 3–4 GB mid-range Android devices |
| **Native Heap / Dalvik Heap** | `5.4 MB` / `4.4 MB` | Low heap pressure |
| **Graphics / GL mtrack** | `2.5 MB` (`2,506 KB`) | Efficient `TextureView` / Compose surface footprint |
| **GPU Frame Render Time (50th/90th/99th)** | `16 ms` | Steady 60 fps GPU budget |
| **Launch CPU Burst (Initial 5s)** | `191%` (multi-core spin-up) | Expected during cold launch + initial MP4 buffer decode |

---

## 2. Per-User Efficiency Budget for Opt-In Open-Source AI Upgrades

All heavy on-device neural models are **disabled by default** and require explicit user opt-in via a **Battery Usage Notice** dialog in Settings (`OpenSourceAiAndTelemetryCard`):

| Opt-In Module | Open-Source Upstream | License | Estimated Extra Battery Drain | Mitigation Built In |
|---|---|---|---:|---|
| **YAMNet (TFLite INT8)** | `tensorflow/models` (AudioSet YAMNet) | Apache 2.0 | `~2.8% / hr` | Opt-in only; INT8 quantization (~4 MB) |
| **PANNs (CNN14-MobileNetV2 ONNX)** | `qiuqiangkong/audioset_tagging_cnn` | MIT | `~3.4% / hr` | Opt-in only; optional ensemble verification |
| **Offline Shout STT** | `snakers4/silero-vad` + `ggerganov/whisper.cpp` | MIT | `~2.5% / hr` | **Silero VAD** gates `whisper.cpp` so ASR stays asleep during silence |
| **OASIS CAP 1.2 XML Parser** | OASIS CAP 1.2 standard | Apache 2.0 | `< 0.05% / hr` | Event-driven XML parsing only on alert arrival |
| **Offline TSL Vector Index** | `sqlite-vec` compatible cosine retrieval | MIT / Apache 2.0 | `< 0.05% / hr` | `< 50 ms` local lookup; zero continuous CPU |
| **Dual-Video Media3 (`ExoPlayer`)** | `androidx/media` | Apache 2.0 | Baseline | Fixed `TextureView` re-attach stall on slider resize |

---

## 3. Recommended Telemetry Dimensions to Track Per User
1. **Battery & Thermal:** `%` drop/hr, instantaneous `mA` (`BATTERY_PROPERTY_CURRENT_NOW`), `charge_counter` (`µAh`), and battery temperature (`°C` throttling threshold `> 40°C`).
2. **Memory & Graphics:** `TOTAL PSS`, `Native Heap` (critical for TFLite/ONNX/whisper.cpp C++ buffers), and `GL mtrack`.
3. **Frame & Video Sync Health:** `gfxinfo` janky frame %, Media3 dropped video frames, and Subject-to-Interpreter sync drift (`ms`).
4. **AI Duty Cycle:** `Silero VAD` trigger rate (% of minutes where `whisper.cpp` actually woke up) and per-inference latency (`ms`).
