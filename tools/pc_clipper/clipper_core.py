"""Core ffmpeg batch clipping, aim.jpg extraction, validation, and schemaVersion=2 .zip packing."""

from __future__ import annotations

import datetime as dt
import hashlib
import json
import subprocess
import time
import uuid
import zipfile
from pathlib import Path
from typing import Any

MAX_RECOMMENDED_BYTES = 10 * 1024 * 1024
MAX_RECOMMENDED_DURATION_SEC = 30.0
VALID_SIDES = {"ATTACK", "DEFENSE", "ANY"}
VALID_TARGET_TYPES = {"POINT", "WALL"}

def _check_norm_coord(val: Any, name: str) -> float | None:
    if val is None:
        return None
    fval = float(val)
    if not (0.0 <= fval <= 1.0):
        raise ValueError(f"字段 {name} 超出归一化范围 [0, 1]: {fval}")
    return round(fval, 6)

def validate_lineup_item(item: dict[str, Any]) -> dict[str, Any]:
    """Validate and normalize a PC clipper lineup queue entry before running ffmpeg."""
    map_uuid = str(item.get("mapUuid") or "").strip()
    agent_uuid = str(item.get("agentUuid") or "").strip()
    ability_id = str(item.get("abilityId") or "").strip()
    side = str(item.get("side") or "ANY").upper()
    target_type = str(item.get("targetType") or "POINT").upper()

    if not map_uuid or not agent_uuid or not ability_id:
        raise ValueError("mapUuid、agentUuid 与 abilityId 为必填项")
    if side not in VALID_SIDES:
        raise ValueError(f"非法阵营 side: {side}")
    if target_type not in VALID_TARGET_TYPES:
        raise ValueError(f"非法标点类型 targetType: {target_type}")

    start_sec = float(item.get("startSec", 0.0))
    end_sec = float(item.get("endSec", 0.0))
    duration_sec = round(end_sec - start_sec, 3)
    if start_sec < 0.0 or duration_sec <= 0.0:
        raise ValueError(f"非法时间区间: startSec={start_sec}, endSec={end_sec}")

    if item.get("aimOffsetSec") is not None:
        aim_offset_sec = float(item["aimOffsetSec"])
    elif item.get("aimAbsSec") is not None:
        aim_offset_sec = float(item["aimAbsSec"]) - start_sec
    else:
        aim_offset_sec = min(1.0, duration_sec / 2.0)

    if not (0.0 <= aim_offset_sec <= duration_sec + 1e-6):
        raise ValueError(
            f"瞄点偏移 aimOffsetSec={aim_offset_sec} 超出切片时长 [0, {duration_sec}]"
        )
    aim_offset_sec = max(0.0, min(aim_offset_sec, max(0.0, duration_sec - 0.05)))

    aim_focus_x = _check_norm_coord(item.get("aimFocusX", 0.5), "aimFocusX")
    aim_focus_y = _check_norm_coord(item.get("aimFocusY", 0.5), "aimFocusY")
    stand_x = _check_norm_coord(item.get("standX"), "standX")
    stand_y = _check_norm_coord(item.get("standY"), "standY")
    land_x = _check_norm_coord(item.get("landX"), "landX")
    land_y = _check_norm_coord(item.get("landY"), "landY")
    wall_end_x = _check_norm_coord(item.get("wallEndX"), "wallEndX")
    wall_end_y = _check_norm_coord(item.get("wallEndY"), "wallEndY")

    if (stand_x is None) != (stand_y is None):
        raise ValueError("standX 与 standY 必须成对提供")
    if (land_x is None) != (land_y is None):
        raise ValueError("landX 与 landY 必须成对提供")
    if (wall_end_x is None) != (wall_end_y is None):
        raise ValueError("wallEndX 与 wallEndY 必须成对提供")
    if target_type == "WALL":
        if land_x is None or land_y is None or wall_end_x is None or wall_end_y is None:
            raise ValueError("WALL 墙体模式必须同时提供墙起点 (landX/Y) 与墙终点 (wallEndX/Y)")

    action_tags = [str(t).strip() for t in (item.get("actionTags") or []) if str(t).strip()]
    lineup_uuid = str(item.get("uuid") or uuid.uuid4())

    return {
        "uuid": lineup_uuid,
        "title": str(item.get("title") or "").strip(),
        "mapUuid": map_uuid,
        "agentUuid": agent_uuid,
        "abilityId": ability_id,
        "side": side,
        "areaTag": (str(item.get("areaTag")).strip() or None) if item.get("areaTag") else None,
        "actionTags": action_tags,
        "note": str(item.get("note") or "").strip(),
        "sourceUrl": (str(item.get("sourceUrl")).strip() or None) if item.get("sourceUrl") else None,
        "startSec": round(start_sec, 3),
        "durationSec": duration_sec,
        "aimOffsetSec": round(aim_offset_sec, 3),
        "aimFocusX": 0.5 if aim_focus_x is None else aim_focus_x,
        "aimFocusY": 0.5 if aim_focus_y is None else aim_focus_y,
        "targetType": target_type,
        "standX": stand_x,
        "standY": stand_y,
        "landX": land_x,
        "landY": land_y,
        "wallEndX": wall_end_x if target_type == "WALL" else None,
        "wallEndY": wall_end_y if target_type == "WALL" else None,
    }

def _build_encoder_args(encoder: str) -> list[str]:
    if encoder == "libx264":
        return [
            "-c:v", "libx264",
            "-profile:v", "high",
            "-level", "4.1",
            "-pix_fmt", "yuv420p",
            "-g", "15",
            "-keyint_min", "15",
            "-sc_threshold", "0",
            "-crf", "18",
        ]
    if encoder == "h264_nvenc":
        return [
            "-c:v", "h264_nvenc",
            "-pix_fmt", "yuv420p",
            "-g", "15",
            "-cq", "20",
        ]
    # MediaFoundation (h264_mf) / QSV / AMF universal dense-keyframe H.264 baseline
    return [
        "-c:v", encoder,
        "-pix_fmt", "yuv420p",
        "-g", "15",
        "-b:v", "3500k",
    ]

def export_clip(
    ffmpeg_path: str,
    input_path: Path,
    start_sec: float,
    duration_sec: float,
    aim_offset_sec: float,
    out_dir: Path,
    timeout: int = 180,
    encoder: str = "libx264",
) -> dict[str, Any]:
    """Re-encode silent H.264 clip with dense keyframes (-g 15) and extract high-res aim.jpg."""
    out_dir.mkdir(parents=True, exist_ok=True)
    clip_path = out_dir / "clip.mp4"
    aim_path = out_dir / "aim.jpg"

    encoders_to_try = [encoder]
    if encoder != "h264_mf":
        encoders_to_try.append("h264_mf")

    proc = None
    stderr_tail = ""
    for enc in encoders_to_try:
        clip_cmd = [
            ffmpeg_path,
            "-y",
            "-ss",
            f"{start_sec:.3f}",
            "-i",
            str(input_path),
            "-t",
            f"{duration_sec:.3f}",
            *_build_encoder_args(enc),
            "-movflags",
            "+faststart",
            "-an",
            str(clip_path),
        ]
        proc = subprocess.run(
            clip_cmd,
            capture_output=True,
            text=True,
            encoding="utf-8",
            errors="replace",
            timeout=timeout,
        )
        stderr_lines = (proc.stderr or "").splitlines()
        stderr_tail = "\n".join(stderr_lines[-8:])
        if proc.returncode == 0 and clip_path.exists() and clip_path.stat().st_size > 0:
            break

    if proc is None or proc.returncode != 0 or not clip_path.exists() or clip_path.stat().st_size == 0:
        return {
            "ok": False,
            "exitCode": proc.returncode if proc else -1,
            "stderrTail": stderr_tail,
            "warnings": [],
            "clipPath": None,
            "aimPath": None,
            "clipBytes": 0,
        }

    # Extract exact static aim frame from the freshly re-encoded clip
    safe_offset = max(0.0, min(aim_offset_sec, max(0.0, duration_sec - 0.05)))
    aim_cmd = [
        ffmpeg_path,
        "-y",
        "-ss",
        f"{safe_offset:.3f}",
        "-i",
        str(clip_path),
        "-frames:v",
        "1",
        "-q:v",
        "2",
        str(aim_path),
    ]
    aim_proc = subprocess.run(
        aim_cmd,
        capture_output=True,
        text=True,
        encoding="utf-8",
        errors="replace",
        timeout=60,
    )
    # Fallback to frame 0 if offset landed past EOF on short clip
    if aim_proc.returncode != 0 or not aim_path.exists() or aim_path.stat().st_size == 0:
        aim_fallback_cmd = [
            ffmpeg_path,
            "-y",
            "-i",
            str(clip_path),
            "-frames:v",
            "1",
            "-q:v",
            "2",
            str(aim_path),
        ]
        aim_proc = subprocess.run(
            aim_fallback_cmd,
            capture_output=True,
            text=True,
            encoding="utf-8",
            errors="replace",
            timeout=60,
        )

    if aim_proc.returncode != 0 or not aim_path.exists() or aim_path.stat().st_size == 0:
        aim_tail = "\n".join((aim_proc.stderr or "").splitlines()[-6:])
        return {
            "ok": False,
            "exitCode": aim_proc.returncode,
            "stderrTail": aim_tail,
            "warnings": [],
            "clipPath": None,
            "aimPath": None,
            "clipBytes": 0,
        }

    clip_bytes = clip_path.stat().st_size
    warnings: list[str] = []
    if duration_sec > MAX_RECOMMENDED_DURATION_SEC:
        warnings.append(f"片段时长 {duration_sec:.1f}s 超过建议上限 30s")
    if clip_bytes > MAX_RECOMMENDED_BYTES:
        warnings.append(f"片段体积 {clip_bytes / (1024 * 1024):.1f}MB 超过建议上限 10MB")

    return {
        "ok": True,
        "exitCode": 0,
        "stderrTail": stderr_tail,
        "warnings": warnings,
        "clipPath": clip_path,
        "aimPath": aim_path,
        "clipBytes": clip_bytes,
    }

def build_zip_pack(
    entries: list[dict[str, Any]],
    snapshot_revision: str,
    exports_dir: Path,
    scope: str = "PC_BATCH",
    app_version: str = "1.0.0",
) -> dict[str, Any]:
    """Assemble schemaVersion=2 UTF-8 .zip archive and compute SHA-256."""
    exports_dir.mkdir(parents=True, exist_ok=True)
    ts = dt.datetime.now().strftime("%Y%m%d_%H%M%S")
    pack_id = f"zval_pack_{ts}_{uuid.uuid4().hex[:6]}"
    zip_path = exports_dir / f"{pack_id}.zip"

    now_ms = int(time.time() * 1000)
    manifest_lineups: list[dict[str, Any]] = []

    with zipfile.ZipFile(zip_path, mode="w", compression=zipfile.ZIP_DEFLATED) as zf:
        for entry in entries:
            item = entry["item"]
            clip_path: Path = entry["clipPath"]
            aim_path: Path = entry["aimPath"]
            lu_uuid = item["uuid"]

            zf.write(clip_path, arcname=f"media/{lu_uuid}/clip.mp4")
            zf.write(aim_path, arcname=f"media/{lu_uuid}/aim.jpg")

            manifest_lineups.append(
                {
                    "uuid": lu_uuid,
                    "title": item["title"],
                    "mapUuid": item["mapUuid"],
                    "agentUuid": item["agentUuid"],
                    "abilityId": item["abilityId"],
                    "side": item["side"],
                    "areaTag": item["areaTag"],
                    "actionTags": item["actionTags"],
                    "note": item["note"],
                    "sourceUrl": item["sourceUrl"],
                    "mediaType": "VIDEO",
                    "mediaFiles": [
                        {"file": "clip.mp4", "role": "CLIP"},
                        {"file": "aim.jpg", "role": "AIM_FRAME"},
                    ],
                    "durationMs": int(round(item["durationSec"] * 1000)),
                    "aimTimestampMs": int(round(item["aimOffsetSec"] * 1000)),
                    "aimFocusX": item["aimFocusX"],
                    "aimFocusY": item["aimFocusY"],
                    "targetType": item["targetType"],
                    "standX": item["standX"],
                    "standY": item["standY"],
                    "landX": item["landX"],
                    "landY": item["landY"],
                    "wallEndX": item["wallEndX"],
                    "wallEndY": item["wallEndY"],
                    "createdAt": now_ms,
                    "updatedAt": now_ms,
                }
            )

        manifest = {
            "schemaVersion": 2,
            "snapshotRevision": snapshot_revision,
            "exportedAt": now_ms,
            "appVersion": app_version,
            "scope": scope,
            "lineups": manifest_lineups,
        }
        zf.writestr("manifest.json", json.dumps(manifest, ensure_ascii=False, indent=2).encode("utf-8"))

    digest = hashlib.sha256()
    with zip_path.open("rb") as f:
        for chunk in iter(lambda: f.read(65536), b""):
            digest.update(chunk)

    return {
        "packId": pack_id,
        "zipPath": zip_path,
        "zipSizeBytes": zip_path.stat().st_size,
        "sha256": digest.hexdigest(),
        "lineupCount": len(manifest_lineups),
    }
