"""Locate local ffmpeg executable and verify libx264 encoding capability."""

from __future__ import annotations

import json
import os
import shutil
import subprocess
from pathlib import Path
from typing import Any

COMMON_WINDOWS_FFMPEG_CANDIDATES = [
    r"C:\Program Files\Softdeluxe\Free Download Manager\ffmpeg.exe",
    r"C:\Program Files\Topaz Labs LLC\Topaz Video AI\ffmpeg.exe",
    r"C:\Delta Force\launcher\icreate\recorder-release\ffmpeg.exe",
    r"C:\Program Files (x86)\ACLOS\Cross\recorder-release\ffmpeg.exe",
    r"C:\ffmpeg\bin\ffmpeg.exe",
]

def load_saved_ffmpeg_path(config_path: Path) -> str | None:
    if not config_path.exists():
        return None
    try:
        data = json.loads(config_path.read_text(encoding="utf-8"))
        saved = data.get("ffmpegPath")
        if isinstance(saved, str) and saved.strip() and Path(saved).is_file():
            return saved.strip()
    except Exception:
        return None
    return None

def save_ffmpeg_path(config_path: Path, ffmpeg_path: str) -> None:
    config_path.parent.mkdir(parents=True, exist_ok=True)
    payload: dict[str, Any] = {}
    if config_path.exists():
        try:
            payload = json.loads(config_path.read_text(encoding="utf-8"))
        except Exception:
            payload = {}
    payload["ffmpegPath"] = ffmpeg_path
    config_path.write_text(json.dumps(payload, ensure_ascii=False, indent=2), encoding="utf-8")

def locate_ffmpeg(
    config_path: Path | None = None,
    extra_candidates: list[str] | None = None,
) -> str | None:
    """Resolve ffmpeg binary path in priority order: config -> PATH -> known Windows install dirs."""
    if config_path is not None:
        saved = load_saved_ffmpeg_path(config_path)
        if saved:
            return saved

    in_path = shutil.which("ffmpeg")
    if in_path:
        return in_path

    candidates = list(extra_candidates or []) + COMMON_WINDOWS_FFMPEG_CANDIDATES
    env_override = os.environ.get("ZVAL_FFMPEG_PATH")
    if env_override:
        candidates.insert(0, env_override)

    for cand in candidates:
        if cand and Path(cand).is_file():
            return str(Path(cand))
    return None

H264_ENCODER_PRIORITY = ["libx264", "h264_nvenc", "h264_mf", "h264_qsv", "h264_amf"]

def _select_best_h264_encoder(encoders_stdout: str) -> str | None:
    for enc in H264_ENCODER_PRIORITY:
        if enc in encoders_stdout:
            return enc
    return None

def probe_capabilities(ffmpeg_path: str | None) -> dict[str, Any]:
    """Verify ffmpeg exists, fetch version line, and select best H.264 encoder (libx264 preferred, HW/MF fallback)."""
    if not ffmpeg_path or not Path(ffmpeg_path).is_file():
        return {
            "ok": False,
            "path": ffmpeg_path or "",
            "version": "",
            "hasLibx264": False,
            "encoder": "",
            "error": "未找到有效的 ffmpeg 可执行文件",
        }
    try:
        ver_proc = subprocess.run(
            [ffmpeg_path, "-version"],
            capture_output=True,
            text=True,
            encoding="utf-8",
            errors="replace",
            timeout=10,
        )
        first_line = (ver_proc.stdout or ver_proc.stderr or "").splitlines()[0:1]
        version_str = first_line[0] if first_line else ""
        if ver_proc.returncode != 0:
            return {
                "ok": False,
                "path": ffmpeg_path,
                "version": version_str,
                "hasLibx264": False,
                "encoder": "",
                "error": f"ffmpeg -version 退出码非零: {ver_proc.returncode}",
            }

        enc_proc = subprocess.run(
            [ffmpeg_path, "-hide_banner", "-encoders"],
            capture_output=True,
            text=True,
            encoding="utf-8",
            errors="replace",
            timeout=10,
        )
        enc_out = enc_proc.stdout or ""
        has_x264 = "libx264" in enc_out
        best_enc = _select_best_h264_encoder(enc_out)
        return {
            "ok": bool(best_enc),
            "path": ffmpeg_path,
            "version": version_str,
            "hasLibx264": has_x264,
            "encoder": best_enc or "",
            "error": "" if best_enc else "当前 ffmpeg 不含任何 H.264 编码器 (libx264/h264_nvenc/h264_mf)",
        }
    except Exception as exc:
        return {
            "ok": False,
            "path": ffmpeg_path,
            "version": "",
            "hasLibx264": False,
            "encoder": "",
            "error": str(exc),
        }
