import http.client
import json
import threading
import zipfile
from pathlib import Path

import pytest

from tools.pc_clipper.clipper_core import build_zip_pack, export_clip, validate_lineup_item
from tools.pc_clipper.ffmpeg_locator import locate_ffmpeg, probe_capabilities, save_ffmpeg_path
from tools.pc_clipper.lan_server import ClipperAppState, rank_lan_ipv4, start_server

SAMPLE_VIDEO = Path("30106520206-1-192.mp4")

def test_ffmpeg_locator_config_override_and_invalid_probe(tmp_path: Path):
    fake_bin = tmp_path / "ffmpeg.exe"
    fake_bin.write_bytes(b"not-a-real-binary")
    cfg = tmp_path / "clipper_config.json"
    save_ffmpeg_path(cfg, str(fake_bin))

    found = locate_ffmpeg(config_path=cfg)
    assert found == str(fake_bin)

    bad = probe_capabilities(str(tmp_path / "missing.exe"))
    assert bad["ok"] is False
    assert bad["hasLibx264"] is False

def test_validate_lineup_item_checks_coords_wall_and_aim_offset():
    base = {
        "mapUuid": "m1",
        "agentUuid": "a1",
        "abilityId": "a1_Ability2",
        "side": "ATTACK",
        "startSec": 10.0,
        "endSec": 18.0,
        "aimOffsetSec": 3.5,
        "targetType": "WALL",
        "standX": 0.4,
        "standY": 0.8,
        "landX": 0.35,
        "landY": 0.5,
        "wallEndX": 0.55,
        "wallEndY": 0.3,
    }
    valid = validate_lineup_item(base)
    assert valid["durationSec"] == 8.0
    assert valid["targetType"] == "WALL"

    # WALL missing wallEnd must fail
    bad_wall = dict(base, wallEndX=None, wallEndY=None)
    with pytest.raises(ValueError, match="WALL"):
        validate_lineup_item(bad_wall)

    # Coord out of [0, 1] must fail
    bad_coord = dict(base, landX=1.2)
    with pytest.raises(ValueError, match="归一化"):
        validate_lineup_item(bad_coord)

    # aimOffsetSec out of range must fail
    bad_aim = dict(base, aimOffsetSec=12.0)
    with pytest.raises(ValueError, match="aimOffsetSec"):
        validate_lineup_item(bad_aim)

def test_rank_lan_ipv4_demotes_virtual_adapters():
    ranked = rank_lan_ipv4(
        [
            "198.18.0.1",      # accelerator TUN
            "172.24.112.1",    # WSL
            "192.168.56.1",    # VirtualBox
            "169.254.12.34",   # link-local
            "192.168.31.105",  # real LAN
            "127.0.0.1",       # loopback excluded
        ]
    )
    ips = [r["ip"] for r in ranked]
    assert "127.0.0.1" not in ips
    assert ips[0] == "192.168.31.105"
    assert ranked[0]["preferred"] is True
    assert ranked[-1]["preferred"] is False

def test_lan_server_range_206_416_download_404_and_localhost_guard(tmp_path: Path):
    dummy_vid = tmp_path / "sample.mp4"
    dummy_vid.write_bytes(bytes(range(256)) * 4)  # 1024 bytes

    state = ClipperAppState(exports_dir=tmp_path / "exports", config_path=tmp_path / "cfg.json")
    reg = state.register_video_path(str(dummy_vid))
    vid = reg["videoId"]

    srv, port = start_server(state=state, host="127.0.0.1", port_start=18765, port_end=18799)
    t = threading.Thread(target=srv.serve_forever, daemon=True)
    t.start()
    try:
        conn = http.client.HTTPConnection("127.0.0.1", port, timeout=5)
        # Valid 206 Range request
        conn.request("GET", f"/api/video?id={vid}", headers={"Range": "bytes=10-19"})
        resp = conn.getresponse()
        body = resp.read()
        assert resp.status == 206
        assert resp.getheader("Content-Range") == "bytes 10-19/1024"
        assert len(body) == 10

        # Out-of-bounds 416 Range request
        conn.request("GET", f"/api/video?id={vid}", headers={"Range": "bytes=5000-6000"})
        resp = conn.getresponse()
        resp.read()
        assert resp.status == 416

        # Unknown packId returns 404
        conn.request("GET", "/download/not_registered.zip")
        resp = conn.getresponse()
        resp.read()
        assert resp.status == 404

        # Path traversal returns 404
        conn.request("GET", "/download/..%2Fsecret.zip")
        resp = conn.getresponse()
        resp.read()
        assert resp.status == 404
    finally:
        srv.shutdown()
        srv.server_close()

    # Verify non-localhost client guard logic directly
    from tools.pc_clipper.lan_server import LOCALHOST_ADDRS
    assert "192.168.1.50" not in LOCALHOST_ADDRS
    assert "127.0.0.1" in LOCALHOST_ADDRS

@pytest.mark.skipif(
    not SAMPLE_VIDEO.is_file() or not probe_capabilities(locate_ffmpeg())["ok"],
    reason="Requires local sample video 30106520206-1-192.mp4 and libx264 ffmpeg",
)
def test_real_sample_clip_export_and_schema_v2_zip(tmp_path: Path):
    ffmpeg_bin = locate_ffmpeg()
    assert ffmpeg_bin is not None
    cap = probe_capabilities(ffmpeg_bin)
    assert cap["ok"] is True

    item = validate_lineup_item(
        {
            "title": "A大 → 中路+A点双封毒幕",
            "mapUuid": "7eaecc1b-4337-bbf6-6ab9-04b8f06b3319",
            "agentUuid": "707eab51-4836-f488-046a-cda6bf494859",
            "abilityId": "707eab51-4836-f488-046a-cda6bf494859_Ability2",
            "side": "ATTACK",
            "areaTag": "A点",
            "actionTags": ["站投", "左键"],
            "note": "准星贴屋檐左上角裂缝",
            "startSec": 18.0,
            "endSec": 22.0,
            "aimOffsetSec": 1.5,
            "aimFocusX": 0.52,
            "aimFocusY": 0.44,
            "targetType": "WALL",
            "standX": 0.412,
            "standY": 0.785,
            "landX": 0.365,
            "landY": 0.520,
            "wallEndX": 0.540,
            "wallEndY": 0.310,
        }
    )

    out_dir = tmp_path / item["uuid"]
    res = export_clip(
        ffmpeg_path=ffmpeg_bin,
        input_path=SAMPLE_VIDEO,
        start_sec=item["startSec"],
        duration_sec=item["durationSec"],
        aim_offset_sec=item["aimOffsetSec"],
        out_dir=out_dir,
        encoder=cap["encoder"],
    )
    assert res["ok"] is True
    assert res["exitCode"] == 0
    assert res["clipPath"].stat().st_size > 10_000
    assert res["aimPath"].stat().st_size > 5_000

    pack = build_zip_pack(
        entries=[{"item": item, "clipPath": res["clipPath"], "aimPath": res["aimPath"]}],
        snapshot_revision="2026-12-18",
        exports_dir=tmp_path / "exports",
        scope="MAP_ASCENT",
    )
    assert pack["zipPath"].is_file()
    assert len(pack["sha256"]) == 64

    with zipfile.ZipFile(pack["zipPath"], "r") as zf:
        names = set(zf.namelist())
        assert "manifest.json" in names
        assert f"media/{item['uuid']}/clip.mp4" in names
        assert f"media/{item['uuid']}/aim.jpg" in names
        manifest = json.loads(zf.read("manifest.json").decode("utf-8"))
        assert manifest["schemaVersion"] == 2
        assert len(manifest["lineups"]) == 1
        lu = manifest["lineups"][0]
        assert lu["targetType"] == "WALL"
        assert lu["wallEndX"] == 0.54
        assert lu["aimTimestampMs"] == 1500
