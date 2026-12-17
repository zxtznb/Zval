#!/usr/bin/env python3
"""Fetch, filter, project, and compress valorant-api.com assets into Zval offline snapshots."""

from __future__ import annotations

import concurrent.futures
import datetime as dt
import io
import json
import shutil
import time
import urllib.error
import urllib.request
from pathlib import Path
from typing import Any

from PIL import Image

REPO_ROOT = Path(__file__).resolve().parent.parent
SHARED_DIR = REPO_ROOT / "shared"
SHARED_SNAPSHOT_DIR = SHARED_DIR / "valorant_snapshot"
ANDROID_SNAPSHOT_DIR = REPO_ROOT / "app" / "src" / "main" / "assets" / "valorant_snapshot"

AGENTS_ZH_URL = "https://valorant-api.com/v1/agents?isPlayableCharacter=true&language=zh-CN"
AGENTS_EN_URL = "https://valorant-api.com/v1/agents?isPlayableCharacter=true&language=en-US"
MAPS_ZH_URL = "https://valorant-api.com/v1/maps?language=zh-CN"
MAPS_EN_URL = "https://valorant-api.com/v1/maps?language=en-US"

SLOT_ORDER_AND_KEY: dict[str, tuple[int, str | None]] = {
    "Grenade": (0, "C"),
    "Ability1": (1, "Q"),
    "Ability2": (2, "E"),
    "Ultimate": (3, "X"),
    "GENERIC": (4, None),
    "Passive": (5, None),
}


def fetch_json(url: str, timeout: int = 25, retries: int = 3) -> dict[str, Any]:
    last_err: Exception | None = None
    for attempt in range(retries):
        try:
            req = urllib.request.Request(url, headers={"User-Agent": "ZvalSnapshotBuilder/1.0"})
            with urllib.request.urlopen(req, timeout=timeout) as resp:
                return json.loads(resp.read().decode("utf-8"))
        except Exception as exc:
            last_err = exc
            time.sleep(1.0 * (attempt + 1))
    raise RuntimeError(f"Failed to fetch {url}: {last_err}")


def download_and_compress_webp(
    url: str,
    dest_path: Path,
    max_size: int,
    quality: int = 86,
    timeout: int = 30,
    retries: int = 3,
) -> Path:
    dest_path.parent.mkdir(parents=True, exist_ok=True)
    if dest_path.exists() and dest_path.stat().st_size > 0:
        return dest_path
    last_err: Exception | None = None
    for attempt in range(retries):
        try:
            req = urllib.request.Request(url, headers={"User-Agent": "ZvalSnapshotBuilder/1.0"})
            with urllib.request.urlopen(req, timeout=timeout) as resp:
                raw = resp.read()
            with Image.open(io.BytesIO(raw)) as img:
                img = img.convert("RGBA")
                if max(img.size) > max_size:
                    img.thumbnail((max_size, max_size), Image.Resampling.LANCZOS)
                img.save(dest_path, format="WEBP", quality=quality, method=4)
            return dest_path
        except Exception as exc:
            last_err = exc
            time.sleep(1.0 * (attempt + 1))
    raise RuntimeError(f"Failed to download {url}: {last_err}")


def project_callout(
    location: dict[str, Any],
    x_multiplier: float,
    y_multiplier: float,
    x_scalar_to_add: float,
    y_scalar_to_add: float,
) -> tuple[float, float]:
    """Project Valorant Unreal 3D world coordinates to [0, 1] minimap space (X/Y axis swapped)."""
    wx = float(location.get("x", 0.0))
    wy = float(location.get("y", 0.0))
    norm_x = wy * float(x_multiplier) + float(x_scalar_to_add)
    norm_y = wx * float(y_multiplier) + float(y_scalar_to_add)
    return (round(norm_x, 6), round(norm_y, 6))


def parse_agents(
    zh_data: list[dict[str, Any]],
    en_data: list[dict[str, Any]] | None = None,
) -> tuple[list[dict[str, Any]], list[tuple[str, str, int]]]:
    """Parse playable agents, preserve Passive with nullable icon, attach GENERIC, and sort abilities."""
    en_by_uuid: dict[str, str] = {}
    for item in en_data or []:
        if item.get("uuid") and item.get("displayName"):
            en_by_uuid[item["uuid"]] = item["displayName"]

    agents_out: list[dict[str, Any]] = []
    image_jobs: list[tuple[str, str, int]] = []  # (url, rel_path, max_size)

    for item in zh_data:
        if not bool(item.get("isPlayableCharacter")):
            continue
        raw_abilities = item.get("abilities")
        if raw_abilities is None:
            continue
        uuid = item["uuid"]
        icon_url = item.get("displayIcon")
        icon_rel = f"images/agents/{uuid}.webp" if icon_url else ""
        if icon_url:
            image_jobs.append((icon_url, icon_rel, 256))

        abilities_out: list[dict[str, Any]] = []
        seen_slots: set[str] = set()
        for ab in raw_abilities:
            slot = ab.get("slot") or ""
            if not slot or slot in seen_slots:
                continue
            seen_slots.add(slot)
            sort_order, key_hint = SLOT_ORDER_AND_KEY.get(slot, (9, None))
            ab_icon_url = ab.get("displayIcon")
            ab_icon_rel = f"images/abilities/{uuid}_{slot}.webp" if ab_icon_url else None
            if ab_icon_url and ab_icon_rel:
                image_jobs.append((ab_icon_url, ab_icon_rel, 256))
            abilities_out.append(
                {
                    "id": f"{uuid}_{slot}",
                    "slot": slot,
                    "sortOrder": sort_order,
                    "keyHint": key_hint,
                    "displayName": ab.get("displayName") or slot,
                    "iconRelPath": ab_icon_rel,
                }
            )

        # Always attach virtual GENERIC ability slot
        abilities_out.append(
            {
                "id": f"{uuid}_GENERIC",
                "slot": "GENERIC",
                "sortOrder": SLOT_ORDER_AND_KEY["GENERIC"][0],
                "keyHint": None,
                "displayName": "通用 / 非技能",
                "iconRelPath": None,
            }
        )
        abilities_out.sort(key=lambda a: (a["sortOrder"], a["slot"]))

        agents_out.append(
            {
                "uuid": uuid,
                "displayName": item.get("displayName") or uuid,
                "englishName": en_by_uuid.get(uuid),
                "iconRelPath": icon_rel,
                "abilities": abilities_out,
            }
        )

    agents_out.sort(key=lambda a: a["displayName"])
    return agents_out, image_jobs


def parse_maps(
    zh_data: list[dict[str, Any]],
    en_data: list[dict[str, Any]] | None = None,
    callout_overrides: dict[str, dict[str, str]] | None = None,
) -> tuple[list[dict[str, Any]], list[tuple[str, str, int]]]:
    """Filter standard tactical plant/defuse maps and pre-project callouts with axis swap."""
    en_by_uuid: dict[str, str] = {}
    for item in en_data or []:
        if item.get("uuid") and item.get("displayName"):
            en_by_uuid[item["uuid"]] = item["displayName"]

    overrides = callout_overrides or {}
    maps_out: list[dict[str, Any]] = []
    image_jobs: list[tuple[str, str, int]] = []

    for item in zh_data:
        tactical_desc = (item.get("tacticalDescription") or "").strip()
        display_icon = item.get("displayIcon")
        x_mult = float(item.get("xMultiplier") or 0.0)
        y_mult = float(item.get("yMultiplier") or 0.0)
        x_add = float(item.get("xScalarToAdd") or 0.0)
        y_add = float(item.get("yScalarToAdd") or 0.0)

        if not (bool(tactical_desc) and display_icon is not None and x_mult != 0.0):
            continue

        uuid = item["uuid"]
        minimap_rel = f"images/maps/{uuid}.webp"
        image_jobs.append((display_icon, minimap_rel, 1536))

        map_overrides = overrides.get(uuid, {})
        callouts_out: list[dict[str, Any]] = []
        for c in item.get("callouts") or []:
            loc = c.get("location")
            if not loc:
                continue
            region_name = (c.get("regionName") or "").strip()
            super_region = (c.get("superRegion") or "").strip()
            super_region_name = (c.get("superRegionName") or "").strip()
            norm_x, norm_y = project_callout(loc, x_mult, y_mult, x_add, y_add)
            override_key = f"{super_region}::{region_name}"
            display_label = map_overrides.get(override_key) or region_name
            callouts_out.append(
                {
                    "regionName": region_name,
                    "superRegion": super_region,
                    "superRegionName": super_region_name,
                    "displayLabel": display_label,
                    "normX": norm_x,
                    "normY": norm_y,
                    "isSiteAnchor": region_name == "部署区",
                }
            )

        maps_out.append(
            {
                "uuid": uuid,
                "displayName": item.get("displayName") or uuid,
                "englishName": en_by_uuid.get(uuid),
                "minimapRelPath": minimap_rel,
                "callouts": callouts_out,
            }
        )

    maps_out.sort(key=lambda m: m["displayName"])
    return maps_out, image_jobs


def build_snapshot(
    output_dir: Path = SHARED_SNAPSHOT_DIR,
    android_assets_dir: Path | None = ANDROID_SNAPSHOT_DIR,
) -> dict[str, Any]:
    overrides_path = SHARED_DIR / "callout_overrides.json"
    callout_overrides = (
        json.loads(overrides_path.read_text(encoding="utf-8"))
        if overrides_path.exists()
        else {}
    )

    agents_zh = fetch_json(AGENTS_ZH_URL).get("data", [])
    try:
        agents_en = fetch_json(AGENTS_EN_URL).get("data", [])
    except Exception:
        agents_en = None

    maps_zh = fetch_json(MAPS_ZH_URL).get("data", [])
    try:
        maps_en = fetch_json(MAPS_EN_URL).get("data", [])
    except Exception:
        maps_en = None

    agents_out, agent_imgs = parse_agents(agents_zh, agents_en)
    maps_out, map_imgs = parse_maps(maps_zh, maps_en, callout_overrides)

    staging_dir = output_dir.parent / f".{output_dir.name}_staging"
    staging_dir.mkdir(parents=True, exist_ok=True)

    all_jobs = agent_imgs + map_imgs
    with concurrent.futures.ThreadPoolExecutor(max_workers=6) as pool:
        futures = [
            pool.submit(
                download_and_compress_webp,
                url,
                staging_dir / rel_path,
                max_size,
                82 if max_size >= 1024 else 86,
            )
            for url, rel_path, max_size in all_jobs
        ]
        for f in concurrent.futures.as_completed(futures):
            f.result()

    now_ms = int(time.time() * 1000)
    revision = dt.date.today().isoformat()
    meta = {
        "snapshotRevision": revision,
        "generatedAt": now_ms,
        "agentCount": len(agents_out),
        "mapCount": len(maps_out),
    }

    (staging_dir / "meta.json").write_text(
        json.dumps(meta, ensure_ascii=False, indent=2), encoding="utf-8"
    )
    (staging_dir / "agents.json").write_text(
        json.dumps(agents_out, ensure_ascii=False, indent=2), encoding="utf-8"
    )
    (staging_dir / "maps.json").write_text(
        json.dumps(maps_out, ensure_ascii=False, indent=2), encoding="utf-8"
    )

    presets_src = SHARED_DIR / "presets.json"
    if presets_src.exists():
        shutil.copy2(presets_src, staging_dir / "presets.json")

    if output_dir.exists():
        shutil.rmtree(output_dir)
    shutil.move(str(staging_dir), str(output_dir))

    if android_assets_dir is not None:
        if android_assets_dir.exists():
            shutil.rmtree(android_assets_dir)
        android_assets_dir.parent.mkdir(parents=True, exist_ok=True)
        shutil.copytree(output_dir, android_assets_dir)

    total_bytes = sum(p.stat().st_size for p in output_dir.rglob("*") if p.is_file())
    return {
        "meta": meta,
        "totalBytes": total_bytes,
        "totalMB": round(total_bytes / (1024 * 1024), 2),
        "imageCount": len(all_jobs),
    }


if __name__ == "__main__":
    summary = build_snapshot()
    print(json.dumps(summary, ensure_ascii=False, indent=2))
