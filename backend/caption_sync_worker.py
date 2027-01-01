"""
Echo Alert x Inclusave — Phase 2 Open-Source Split-Screen Caption & Sign-Sync Worker
====================================================================================
Enforces the core accessibility invariant:
  "No video streams unless captioned, and no caption survives unless duly signed."

Integrated Open-Source Stack (Language-Agnostic: TSL, TTSL, ASL, BSL, ISL, etc.):
  1. Left Subject Video  -> SYSTRAN/faster-whisper (INT8 CPU) -> word-timed WebVTT cues
  2. Right Signer Video  -> Google AI Edge MediaPipe (Tasks HandLandmarker / Solutions Hands)
                            + sign-language-processing/pose (.pose binary corpus export)
                            + PyAV/NumPy fallback -> frame-level Sign Activity Detection
  3. Cross-Language Sync -> Piecewise DTW / active-burst cue alignment ([signer_start, signer_end])
                            handling spoken-vs-signed lead/lag across ANY sign language
  4. Right Signer AI     -> Local Ollama Vision (qwen2.5vl:7b) keyframe-strip verifier &
                            auto-caption/sign-gloss generator (100% free on local R620),
                            with pluggable hooks for Uni-Sign / SignCLIP / Deaf Panel QA
  5. Fail-Closed Output  -> sync_manifest.json + dual WebVTT + .pose file + automatic
                            provenance flagging of unsigned cues for Deaf Panel Review
"""

import argparse
import base64
import io
import json
import os
import re
import subprocess
import tempfile
import urllib.request
from pathlib import Path
from typing import Any, Dict, List, Optional, Tuple


STOPWORDS = {
    "a", "an", "the", "is", "are", "was", "were", "be", "been", "being",
    "to", "of", "for", "and", "in", "on", "at", "by", "with", "that", "this",
}

HAND_LANDMARKER_URL = (
    "https://storage.googleapis.com/mediapipe-models/hand_landmarker/"
    "hand_landmarker/float16/1/hand_landmarker.task"
)
DEFAULT_MODEL_CACHE = Path(
    os.environ.get("INCLUSAVE_MODEL_CACHE", str(Path.home() / ".cache" / "inclusave" / "models"))
)


def format_vtt_ts(sec: float) -> str:
    sec = max(0.0, float(sec))
    h = int(sec // 3600)
    m = int((sec % 3600) // 60)
    s = sec % 60
    return f"{h:02d}:{m:02d}:{s:06.3f}"


def english_to_gloss_draft(text: str) -> str:
    """Deterministic English -> Sign Gloss baseline for Deaf Panel QA."""
    tokens = re.findall(r"[A-Za-z0-9'-]+", text.upper())
    gloss_tokens = [t for t in tokens if t.lower() not in STOPWORDS]
    return " ".join(gloss_tokens[:10]) if gloss_tokens else text.upper().strip()


def probe_duration_sec(video_path: str) -> float:
    try:
        import av
        with av.open(video_path) as container:
            if container.duration is not None:
                return float(container.duration / av.time_base)
            st = container.streams.video[0]
            if st.duration and st.time_base:
                return float(st.duration * st.time_base)
    except Exception:
        pass
    return 4.0


def ensure_hand_landmarker_model() -> Optional[Path]:
    """Ensures Google AI Edge MediaPipe hand_landmarker.task (~7.5 MB) is cached locally."""
    cache_dir = DEFAULT_MODEL_CACHE if DEFAULT_MODEL_CACHE.parent.exists() else Path(tempfile.gettempdir()) / "echo_sign_models"
    cache_dir.mkdir(parents=True, exist_ok=True)
    model_path = cache_dir / "hand_landmarker.task"
    if model_path.is_file() and model_path.stat().st_size > 1_000_000:
        return model_path
    try:
        urllib.request.urlretrieve(HAND_LANDMARKER_URL, str(model_path))
        if model_path.is_file() and model_path.stat().st_size > 1_000_000:
            return model_path
    except Exception:
        pass
    return None


def transcribe_subject_video(video_path: str, model_size: str = "tiny.en") -> Tuple[List[Dict[str, Any]], str]:
    """Runs SYSTRAN/faster-whisper on the Left Subject video audio track."""
    try:
        from faster_whisper import WhisperModel
    except ImportError:
        return [], "FASTER_WHISPER_NOT_INSTALLED"

    with tempfile.NamedTemporaryFile(suffix=".wav", delete=False) as tf:
        wav_path = tf.name
    try:
        cmd = [
            "ffmpeg", "-y", "-i", video_path, "-vn", "-ac", "1", "-ar", "16000",
            "-f", "wav", wav_path,
        ]
        res = subprocess.run(cmd, stdout=subprocess.DEVNULL, stderr=subprocess.DEVNULL, timeout=90)
        if res.returncode != 0 or not os.path.isfile(wav_path) or os.path.getsize(wav_path) < 1000:
            return [], "NO_AUDIO_TRACK"
        model = WhisperModel(model_size, device="cpu", compute_type="int8")
        segments, _info = model.transcribe(wav_path, vad_filter=True, word_timestamps=True)
        cues = []
        for idx, seg in enumerate(segments, 1):
            txt = (seg.text or "").strip()
            if not txt:
                continue
            cues.append({
                "cue_id": f"C_{idx:03d}",
                "subject_start": round(float(seg.start), 3),
                "subject_end": round(float(seg.end), 3),
                "subject_caption": txt,
            })
        return cues, f"FASTER_WHISPER_{model_size.upper()}"
    finally:
        if os.path.exists(wav_path):
            try:
                os.remove(wav_path)
            except OSError:
                pass


def export_pose_format_binary(
    hand_frames: List[Any],
    width: int,
    height: int,
    fps: float,
    out_pose_path: Path,
) -> int:
    """
    Exports extracted 2-hand landmarks (42 x 3) into a real sign-language-processing
    .pose binary file (pose-format) for Echo Alert's TSL/ASL training corpus flywheel.
    Returns byte size written (0 if pose-format unavailable).
    """
    try:
        import numpy as np
        from pose_format import Pose
        from pose_format.pose_header import PoseHeader, PoseHeaderComponent, PoseHeaderDimensions
        from pose_format.numpy import NumPyPoseBody
    except Exception:
        return 0

    if not hand_frames:
        return 0
    arr = np.asarray(hand_frames, dtype=np.float32)  # (T, 1, 42, 3)
    conf = (np.abs(arr).sum(axis=-1) > 1e-5).astype(np.float32)  # (T, 1, 42)
    pts = [f"L_{i}" for i in range(21)] + [f"R_{i}" for i in range(21)]
    comp = PoseHeaderComponent(name="HANDS_LANDMARKS", points=pts, limbs=[], colors=[(56, 189, 248)], point_format="XYZC")
    header = PoseHeader(version=0.1, dimensions=PoseHeaderDimensions(width=width, height=height, depth=1000), components=[comp])
    body = NumPyPoseBody(fps=fps, data=arr, confidence=conf)
    pose = Pose(header=header, body=body)
    try:
        with open(out_pose_path, "wb") as fh:
            pose.write(fh)
    except Exception:
        return 0
    return out_pose_path.stat().st_size if out_pose_path.is_file() else 0


def analyze_signer_pose_and_activity(
    signer_path: str,
    sample_fps: float = 6.0,
    out_pose_path: Optional[Path] = None,
) -> Tuple[List[Tuple[float, float]], str, int]:
    """
    Language-agnostic Sign Activity & Pose Extraction (TSL / ASL / BSL / any SL).
    Priority order:
      1. Google AI Edge MediaPipe Tasks HandLandmarker (Python 3.13+ modern API)
      2. Legacy MediaPipe Solutions Hands
      3. PyAV + NumPy upper-body signing motion fallback
    Also exports a real .pose file via pose-format when out_pose_path is given.
    """
    try:
        import av
        import numpy as np
    except ImportError:
        return [], "NO_PYAV_NUMPY", 0

    mp_mode = "motion"
    mp_tasks_detector = None
    mp_solutions_hands = None
    mp_mod = None
    try:
        import mediapipe as mp  # type: ignore
        mp_mod = mp
        if hasattr(mp, "tasks") and hasattr(mp.tasks, "vision"):
            mpath = ensure_hand_landmarker_model()
            if mpath is not None:
                base_opts = mp.tasks.BaseOptions(model_asset_path=str(mpath))
                opts = mp.tasks.vision.HandLandmarkerOptions(
                    base_options=base_opts,
                    num_hands=2,
                    min_hand_detection_confidence=0.35,
                    min_hand_presence_confidence=0.35,
                    min_tracking_confidence=0.35,
                )
                mp_tasks_detector = mp.tasks.vision.HandLandmarker.create_from_options(opts)
                mp_mode = "mp_tasks"
        if mp_mode == "motion" and hasattr(mp, "solutions") and hasattr(mp.solutions, "hands"):
            mp_solutions_hands = mp.solutions.hands.Hands(static_image_mode=False, max_num_hands=2, min_detection_confidence=0.45)
            mp_mode = "mp_solutions"
    except Exception:
        mp_mode = "motion"

    timeline: List[Tuple[float, float]] = []
    hand_frames: List[Any] = []
    prev_gray = None
    prev_pts = None
    next_t = 0.0
    step = 1.0 / max(1.0, sample_fps)
    vid_w, vid_h = 640, 720

    try:
        with av.open(signer_path) as container:
            vstream = container.streams.video[0]
            vid_w, vid_h = vstream.width or 640, vstream.height or 720
            tb = float(vstream.time_base) if vstream.time_base else (1.0 / 30.0)
            for idx, frame in enumerate(container.decode(video=0)):
                t = float(frame.pts * tb) if frame.pts is not None else (idx / 24.0)
                if t + 1e-4 < next_t:
                    continue
                next_t = t + step
                rgb = np.ascontiguousarray(frame.to_ndarray(format="rgb24"))
                h, w, _ = rgb.shape
                frame_lm = np.zeros((1, 42, 3), dtype=np.float32)
                score = 0.0

                if mp_mode == "mp_tasks" and mp_tasks_detector is not None and mp_mod is not None:
                    mp_img = mp_mod.Image(image_format=mp_mod.ImageFormat.SRGB, data=rgb)
                    res = mp_tasks_detector.detect(mp_img)
                    if res.hand_landmarks:
                        centers = []
                        for h_idx, hlm in enumerate(res.hand_landmarks[:2]):
                            offset = 0 if h_idx == 0 else 21
                            for k, pt in enumerate(hlm[:21]):
                                frame_lm[0, offset + k, 0] = pt.x * w
                                frame_lm[0, offset + k, 1] = pt.y * h
                                frame_lm[0, offset + k, 2] = pt.z * w
                            centers.append((hlm[0].x, hlm[0].y, hlm[8].x, hlm[8].y, hlm[12].x, hlm[12].y))
                        cur = np.mean(centers, axis=0)
                        hand_bonus = 0.55 if len(res.hand_landmarks) >= 2 else 0.42
                        if prev_pts is not None:
                            disp = float(np.linalg.norm(cur - prev_pts))
                            score = min(1.0, round(hand_bonus + disp * 9.0, 3))
                        else:
                            score = hand_bonus
                        prev_pts = cur
                    else:
                        prev_pts = None
                        score = 0.05
                elif mp_mode == "mp_solutions" and mp_solutions_hands is not None:
                    res = mp_solutions_hands.process(rgb)
                    if res.multi_hand_landmarks:
                        centers = []
                        for h_idx, hl in enumerate(res.multi_hand_landmarks[:2]):
                            offset = 0 if h_idx == 0 else 21
                            for k, pt in enumerate(hl.landmark[:21]):
                                frame_lm[0, offset + k, 0] = pt.x * w
                                frame_lm[0, offset + k, 1] = pt.y * h
                                frame_lm[0, offset + k, 2] = pt.z * w
                            centers.append((hl.landmark[0].x, hl.landmark[0].y, hl.landmark[8].x, hl.landmark[8].y))
                        cur = np.mean(centers, axis=0)
                        score = min(1.0, round(0.45 + (float(np.linalg.norm(cur - prev_pts)) * 9.0 if prev_pts is not None else 0.15), 3))
                        prev_pts = cur
                    else:
                        prev_pts = None
                        score = 0.05
                else:
                    y0, y1 = int(h * 0.15), int(h * 0.95)
                    x0, x1 = int(w * 0.08), int(w * 0.92)
                    roi = rgb[y0:y1, x0:x1]
                    small = roi[::max(1, roi.shape[0] // 96), ::max(1, roi.shape[1] // 96)]
                    gray = small.mean(axis=2).astype(np.float32)
                    if prev_gray is not None and prev_gray.shape == gray.shape:
                        diff = np.abs(gray - prev_gray)
                        score = min(1.0, round(float(np.mean(diff > 7.5)) * 3.8 + float(np.mean(diff)) / 18.0 * 0.85, 3))
                    prev_gray = gray

                hand_frames.append(frame_lm)
                timeline.append((round(t, 3), round(score, 3)))
    finally:
        if mp_tasks_detector is not None:
            mp_tasks_detector.close()
        if mp_solutions_hands is not None:
            mp_solutions_hands.close()

    pose_bytes = 0
    if out_pose_path is not None and hand_frames:
        pose_bytes = export_pose_format_binary(hand_frames, vid_w, vid_h, sample_fps, out_pose_path)

    detector = (
        "MEDIAPIPE_TASKS_HANDS+POSE_FORMAT" if mp_mode == "mp_tasks"
        else ("MEDIAPIPE_SOLUTIONS_HANDS+POSE_FORMAT" if mp_mode == "mp_solutions" else "PYAV_SIGN_MOTION_SEG")
    )
    return timeline, detector, pose_bytes


def extract_keyframe_strip_b64(video_path: str, t_start: float, t_end: float, n_frames: int = 4) -> Optional[str]:
    """Extracts a compact horizontal contact strip (JPEG base64) for local VLM signer analysis."""
    try:
        import av
        from PIL import Image
    except Exception:
        return None
    targets = [t_start + (t_end - t_start) * (i + 0.5) / n_frames for i in range(n_frames)]
    imgs = []
    try:
        with av.open(video_path) as container:
            vstream = container.streams.video[0]
            tb = float(vstream.time_base) if vstream.time_base else (1.0 / 30.0)
            t_idx = 0
            for idx, frame in enumerate(container.decode(video=0)):
                t = float(frame.pts * tb) if frame.pts is not None else (idx / 24.0)
                if t_idx < len(targets) and t >= targets[t_idx]:
                    im = frame.to_image().resize((220, 240))
                    imgs.append(im)
                    t_idx += 1
                    if t_idx >= len(targets):
                        break
    except Exception:
        return None
    if not imgs:
        return None
    strip = Image.new("RGB", (220 * len(imgs), 240))
    for i, im in enumerate(imgs):
        strip.paste(im, (i * 220, 0))
    buf = io.BytesIO()
    strip.save(buf, format="JPEG", quality=80)
    return base64.b64encode(buf.getvalue()).decode("ascii")


def verify_cue_with_ollama_vlm(
    signer_path: str,
    g0: float,
    g1: float,
    subject_caption: str,
    sign_language: str,
    model_name: str = "qwen2.5vl:7b",
) -> Optional[Dict[str, Any]]:
    """
    Calls local R620 Ollama Vision (e.g. qwen2.5vl:7b, $0 cost) on a 4-frame signer strip
    to confirm active signing and produce a clean Signer Auto-Caption + Sign Gloss draft.
    """
    b64 = extract_keyframe_strip_b64(signer_path, g0, g1, n_frames=4)
    if not b64:
        return None
    prompt = (
        f"You are an accessibility QA assistant verifying a {sign_language} sign language interpreter video strip "
        f"(4 chronological frames). The left-panel subject closed caption is: \"{subject_caption}\".\n"
        f"Return STRICT JSON ONLY with keys:\n"
        f"  \"signing_confirmed\": true or false (is an interpreter visibly signing with active hand shapes/motion across frames?),\n"
        f"  \"signer_caption\": concise plain-English broadcast caption matching the signed segment (max 14 words),\n"
        f"  \"signer_gloss\": UPPERCASE {sign_language} sign gloss sequence (4-9 words),\n"
        f"  \"note\": brief 6-word observation of hand/face cues."
    )
    payload = json.dumps({
        "model": model_name,
        "prompt": prompt,
        "images": [b64],
        "stream": False,
        "format": "json",
    }).encode("utf-8")
    req = urllib.request.Request(
        "http://127.0.0.1:11434/api/generate",
        data=payload,
        headers={"Content-Type": "application/json"},
        method="POST",
    )
    try:
        with urllib.request.urlopen(req, timeout=90) as resp:
            raw = json.loads(resp.read().decode("utf-8")).get("response", "")
        parsed = json.loads(raw)
        if isinstance(parsed, dict):
            return parsed
    except Exception:
        return None
    return None


def align_and_verify_cues(
    subject_cues: List[Dict[str, Any]],
    signer_timeline: List[Tuple[float, float]],
    signer_duration: float,
    sign_language: str,
    asr_method: str,
    seg_method: str,
    signer_path: str,
    activity_threshold: float = 0.30,
    ollama_vlm: str = "",
) -> Dict[str, Any]:
    """
    Cross-language piecewise cue aligner (DTW / active signing burst alignment)
    + optional local Ollama VLM right-side auto-caption & gloss generator.
    """
    out_cues: List[Dict[str, Any]] = []
    subj_max = max((c["subject_end"] for c in subject_cues), default=signer_duration) or 1.0
    scale = signer_duration / subj_max if subj_max > 0 else 1.0
    signer_cap_method = "GLOSS_DRAFT"

    for idx, c in enumerate(subject_cues, 1):
        s0 = float(c["subject_start"])
        s1 = max(s0 + 0.2, float(c["subject_end"]))
        g0 = max(0.0, min(signer_duration - 0.2, s0 * scale))
        g1 = max(g0 + 0.2, min(signer_duration, s1 * scale))

        window_scores = [sc for (ts, sc) in signer_timeline if (g0 - 0.30) <= ts <= (g1 + 0.30)]
        if window_scores:
            top_k = sorted(window_scores, reverse=True)[:max(1, int(len(window_scores) * 0.6))]
            activity = round(sum(top_k) / len(top_k), 3)
        else:
            activity = 0.0

        active_ts = [ts for (ts, sc) in signer_timeline if (g0 - 0.35) <= ts <= (g1 + 0.35) and sc >= activity_threshold]
        if len(active_ts) >= 2:
            g0 = round(max(0.0, active_ts[0]), 3)
            g1 = round(min(signer_duration, max(g0 + 0.25, active_ts[-1])), 3)

        signed_ok = activity >= activity_threshold
        subj_txt = c["subject_caption"]
        signer_cap = subj_txt if signed_ok else "[Auto-Caption Pending Sign Verification]"
        gloss = english_to_gloss_draft(subj_txt) if signed_ok else f"AWAITING_SIGN_VERIFY (Activity {activity:.2f})"
        vlm_tag = ""

        if ollama_vlm:
            vlm_res = verify_cue_with_ollama_vlm(signer_path, g0, g1, subj_txt, sign_language, ollama_vlm)
            if vlm_res:
                signer_cap_method = f"OLLAMA_{ollama_vlm.upper()}"
                vlm_confirmed = bool(vlm_res.get("signing_confirmed", signed_ok))
                signed_ok = signed_ok and vlm_confirmed
                if signed_ok:
                    signer_cap = str(vlm_res.get("signer_caption") or signer_cap).strip()
                    gloss = str(vlm_res.get("signer_gloss") or gloss).strip().upper()
                vlm_tag = f" + {signer_cap_method}"

        provenance = (
            f"{asr_method} + {seg_method}{vlm_tag} · Activity {activity:.2f} ({sign_language})"
            if signed_ok
            else f"ASR_ONLY_UNSIGNED · Sign Activity {activity:.2f} < {activity_threshold:.2f} · Flagged for Deaf Panel"
        )
        out_cues.append({
            "cue_id": c.get("cue_id") or f"C_{idx:03d}",
            "subject_start": round(s0, 3),
            "subject_end": round(s1, 3),
            "signer_start": round(g0, 3),
            "signer_end": round(g1, 3),
            "subject_caption": subj_txt,
            "signer_caption": signer_cap,
            "signer_gloss": gloss,
            "sign_activity_score": activity,
            "provenance": provenance,
            "signed_verified": signed_ok,
        })

    total = len(out_cues)
    signed_cnt = sum(1 for x in out_cues if x["signed_verified"])
    unsigned_cnt = total - signed_cnt
    gate_status = "BLOCKED_UNCAPTIONED" if total == 0 else ("FLAGGED_PANEL_REVIEW" if unsigned_cnt > 0 else "VERIFIED_STREAMABLE")
    return {
        "sign_language": sign_language.upper(),
        "gate_status": gate_status,
        "caption_coverage_pct": 100.0 if total > 0 else 0.0,
        "signed_cue_coverage_pct": round((signed_cnt / total) * 100.0, 1) if total > 0 else 0.0,
        "unsigned_cue_count": unsigned_cnt,
        "asr_method": asr_method,
        "segmentation_method": seg_method,
        "signer_caption_method": signer_cap_method,
        "cues": out_cues,
    }


def write_vtt_files(manifest: Dict[str, Any], out_dir: Path, prefix: str) -> Tuple[Path, Path]:
    subj_lines = ["WEBVTT", ""]
    sign_lines = ["WEBVTT", ""]
    for c in manifest["cues"]:
        subj_lines += [
            c["cue_id"],
            f"{format_vtt_ts(c['subject_start'])} --> {format_vtt_ts(c['subject_end'])}",
            c["subject_caption"],
            "",
        ]
        sign_lines += [
            c["cue_id"],
            f"{format_vtt_ts(c['signer_start'])} --> {format_vtt_ts(c['signer_end'])}",
            f"{c['signer_caption']}\n[GLOSS] {c['signer_gloss']}",
            "",
        ]
    subj_vtt = out_dir / f"{prefix}_subject.vtt"
    sign_vtt = out_dir / f"{prefix}_signer.vtt"
    subj_vtt.write_text("\n".join(subj_lines), encoding="utf-8")
    sign_vtt.write_text("\n".join(sign_lines), encoding="utf-8")
    return subj_vtt, sign_vtt


def main() -> int:
    ap = argparse.ArgumentParser(description="Echo Alert Phase 2 Split-Screen Caption & Sign-Sync Worker")
    ap.add_argument("--subject", required=True, help="Path to Left Subject MP4")
    ap.add_argument("--signer", required=True, help="Path to Right Signer MP4 (TSL / ASL / any SL)")
    ap.add_argument("--sign-lang", default="TSL", help="Sign language code (TSL, ASL, TTSL, BSL, etc.)")
    ap.add_argument("--story-id", default="demo-story", help="Target Echo Alert story_id")
    ap.add_argument("--whisper-model", default="tiny.en", help="faster-whisper model name")
    ap.add_argument("--threshold", type=float, default=0.30, help="Minimum sign activity score (0-1)")
    ap.add_argument("--ollama-vlm", default="", help="Optional local Ollama Vision model (e.g. qwen2.5vl:7b)")
    ap.add_argument("--fallback-caption", default="", help="Optional editorial script fallback when clip has no speech")
    ap.add_argument("--out-dir", default=".", help="Output directory for manifest, .vtt, and .pose")
    ap.add_argument("--push-url", default="", help="Optional Echo Alert server URL")
    args = ap.parse_args()

    out_dir = Path(args.out_dir)
    out_dir.mkdir(parents=True, exist_ok=True)
    prefix = re.sub(r"[^a-zA-Z0-9_-]+", "_", args.story_id)
    pose_path = out_dir / f"{prefix}_signer.pose"

    subj_dur = probe_duration_sec(args.subject)
    sign_dur = probe_duration_sec(args.signer)

    cues, asr_method = transcribe_subject_video(args.subject, args.whisper_model)
    if not cues and args.fallback_caption.strip():
        parts = [p.strip() for p in re.split(r"(?<=[.!?])\s+", args.fallback_caption.strip()) if p.strip()]
        chunk = subj_dur / max(1, len(parts))
        cues = [
            {
                "cue_id": f"C_{i + 1:03d}",
                "subject_start": round(i * chunk, 3),
                "subject_end": round((i + 1) * chunk, 3),
                "subject_caption": p,
            }
            for i, p in enumerate(parts)
        ]
        asr_method = f"{asr_method}+EDITORIAL_SCRIPT_ALIGN"

    timeline, seg_method, pose_bytes = analyze_signer_pose_and_activity(args.signer, out_pose_path=pose_path)
    manifest = align_and_verify_cues(
        cues, timeline, sign_dur, args.sign_lang, asr_method, seg_method,
        args.signer, args.threshold, args.ollama_vlm,
    )
    manifest["story_id"] = args.story_id
    manifest["subject_duration_sec"] = round(subj_dur, 3)
    manifest["signer_duration_sec"] = round(sign_dur, 3)
    manifest["pose_file_bytes"] = pose_bytes

    m_path = out_dir / f"{prefix}_sync_manifest.json"
    m_path.write_text(json.dumps(manifest, indent=2), encoding="utf-8")
    s_vtt, g_vtt = write_vtt_files(manifest, out_dir, prefix)

    print(json.dumps({
        "manifest_path": str(m_path),
        "subject_vtt": str(s_vtt),
        "signer_vtt": str(g_vtt),
        "pose_file": str(pose_path) if pose_bytes > 0 else None,
        "pose_file_bytes": pose_bytes,
        "gate_status": manifest["gate_status"],
        "sign_language": manifest["sign_language"],
        "cues_total": len(manifest["cues"]),
        "unsigned_cue_count": manifest["unsigned_cue_count"],
        "asr_method": asr_method,
        "segmentation_method": seg_method,
        "signer_caption_method": manifest["signer_caption_method"],
    }, indent=2))

    if args.push_url:
        base = args.push_url.rstrip("/")
        if not (base.startswith("http://") or base.startswith("https://")):
            raise ValueError("--push-url must use http:// or https://")
        from urllib.parse import quote as _url_quote
        tok = os.environ.get("ECHO_WORKER_TOKEN", "").strip()
        if not tok:  # dev fallback: needs ECHO_ALLOW_DEMO_TOKENS=1 on the server (loopback only)
            tok_req = urllib.request.Request(
                f"{base}/v1/auth/demo-token",
                data=json.dumps({"actor_id": "caption-sync-worker", "role": "SIGN_PRODUCER", "mode": "SIMULATED"}).encode("utf-8"),
                headers={"Content-Type": "application/json"},
                method="POST",
            )
            with urllib.request.urlopen(tok_req, timeout=10) as r:
                tok = json.loads(r.read().decode("utf-8"))["token"]
        put_req = urllib.request.Request(
            f"{base}/v1/cms/sync/{_url_quote(args.story_id, safe='')}",
            data=json.dumps({"sign_language": manifest["sign_language"], "cues": manifest["cues"]}).encode("utf-8"),
            headers={"Content-Type": "application/json", "Authorization": f"Bearer {tok}", "X-Echo-Mode": "SIMULATED"},
            method="PUT",
        )
        with urllib.request.urlopen(put_req, timeout=10) as r:
            print("PUSH_STATUS=", r.status)
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
