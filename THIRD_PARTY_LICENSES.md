# Third-Party Dependencies, Models & Licenses

All newly developed source code in **Echo Alert × Inclusave** is licensed under **Apache License 2.0** (`LICENSE`), and all documentation is licensed under **CC BY 4.0** (`LICENSE-DOCS`). Below are all third-party open-source libraries, AI models, and standards used or supported by the platform.

| Name & Source | Version / Release | Licence | Use / Redistribution Restrictions | Required Attribution |
|---|---|---|---|---|
| **Python Standard Library** (`python.org`) | 3.13.x | PSF License 2.0 | Permissive; retain PSF notice in source redistributions | Python Software Foundation |
| **SQLite** (`sqlite.org`) | 3.x (bundled with Python) | Public Domain | None | SQLite Consortium |
| **Kotlin & Coroutines** (`github.com/JetBrains/kotlin`) | 1.9.x | Apache License 2.0 | Retain copyright/license notices and state modifications | JetBrains s.r.o. |
| **AndroidX Jetpack Compose & Material 3** (`developer.android.com/jetpack`) | Compose BOM 2024.x | Apache License 2.0 | Retain Apache 2.0 license notice | The Android Open Source Project (Google) |
| **AndroidX Media3 / ExoPlayer** (`github.com/androidx/media`) | 1.3.x | Apache License 2.0 | Retain Apache 2.0 license notice | The Android Open Source Project (Google) |
| **faster-whisper** (`github.com/SYSTRAN/faster-whisper`) | 1.x (optional worker) | MIT License | Retain copyright and permission notice | SYSTRAN & OpenAI Whisper contributors |
| **MediaPipe** (`github.com/google-ai-edge/mediapipe`) | 0.10.x (optional worker) | Apache License 2.0 | Retain Apache 2.0 license notice | Google LLC |
| **FFmpeg** (`ffmpeg.org`) | 6.x / 7.x (CLI subprocess) | LGPL 2.1+ / GPL 2+ | Invoked as external CLI subprocess; not statically linked | FFmpeg Developers |
| **Ollama / Qwen2.5-VL** (`ollama.com` / `Qwen/Qwen2.5-VL-7B-Instruct`) | `qwen2.5vl:7b` (optional local VLM) | MIT (Ollama) / Apache 2.0 (Qwen2.5-VL) | Model weights are not committed to this repository; user pulls locally | Ollama & Qwen Team |
| **YAMNet (AudioSet TFLite)** (`github.com/tensorflow/models/tree/master/research/audioset/yamnet`) | INT8 TFLite (opt-in adapter) | Apache License 2.0 | Model weights not committed; opt-in on-device inference with battery notice | TensorFlow Authors |
| **PANNs (CNN14-MobileNetV2)** (`github.com/qiuqiangkong/audioset_tagging_cnn`) | ONNX (opt-in adapter) | MIT License | Model weights not committed; retain MIT license notice | Qiuqiang Kong et al. |
| **Silero VAD** (`github.com/snakers4/silero-vad`) | v5 ONNX (opt-in adapter) | MIT License | Model weights not committed; retain MIT license notice | Silero Team |
| **whisper.cpp** (`github.com/ggerganov/whisper.cpp`) | ggml-tiny (opt-in adapter) | MIT License | Model weights not committed; retain MIT license notice | Georgi Gerganov & contributors |
| **OASIS CAP 1.2 Standard** (`docs.oasis-open.org/emergency/cap/v1.2`) | CAP 1.2 XML | OASIS Open / Apache 2.0 parser | Standard XML schema for ODPM/TTMS emergency feeds | OASIS Emergency Management TC |
| **Synthetic Demonstration Media & Seed Data** (`backend/server.py`) | Hackathon Build (`SIMULATED`) | CC BY 4.0 | Synthetic demo alerts, stories, and clips; no personal or live agency data | Team Red dot (Echo Alert × Inclusave) |
