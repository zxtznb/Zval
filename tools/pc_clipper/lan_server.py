#!/usr/bin/env python3
"""Zero-dependency local HTTP server for Zval PC batch clipper and LAN .zip download."""

from __future__ import annotations

import ipaddress
import json
import mimetypes
import re
import shutil
import socket
import subprocess
import sys
import tempfile
import threading
import urllib.parse
import uuid
import webbrowser
from http import HTTPStatus
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer
from pathlib import Path
from typing import Any

_REPO_ROOT = str(Path(__file__).resolve().parents[2])
if _REPO_ROOT not in sys.path:
    sys.path.insert(0, _REPO_ROOT)

from tools.pc_clipper.clipper_core import build_zip_pack, export_clip, validate_lineup_item
from tools.pc_clipper.ffmpeg_locator import locate_ffmpeg, probe_capabilities, save_ffmpeg_path

TOOL_DIR = Path(__file__).resolve().parent
REPO_ROOT = TOOL_DIR.parent.parent
SHARED_SNAPSHOT_DIR = REPO_ROOT / "shared" / "valorant_snapshot"
PRESETS_PATH = REPO_ROOT / "shared" / "presets.json"
STATIC_INDEX = TOOL_DIR / "static" / "index.html"
EXPORTS_DIR = TOOL_DIR / "exports"
CONFIG_PATH = TOOL_DIR / "clipper_config.json"

LOCALHOST_ADDRS = {"127.0.0.1", "::1"}

def _ip_priority_score(ip_str: str) -> tuple[int, str]:
    """Lower score = higher priority physical LAN IP; virtual adapters are demoted."""
    try:
        addr = ipaddress.IPv4Address(ip_str)
    except ValueError:
        return (99, ip_str)
    if addr.is_loopback:
        return (95, ip_str)
    if ip_str.startswith("169.254."):
        return (90, ip_str)
    if ip_str.startswith("198.18.") or ip_str.startswith("198.19."):  # Game accelerator TUN
        return (80, ip_str)
    if ip_str.startswith("192.168.56."):  # VirtualBox host-only
        return (75, ip_str)
    if ip_str.startswith("172."):  # WSL / Docker / Hyper-V
        second = int(ip_str.split(".")[1])
        if 16 <= second <= 31:
            return (70, ip_str)
    if ip_str.startswith("192.168."):
        return (10, ip_str)
    if ip_str.startswith("10."):
        return (20, ip_str)
    return (50, ip_str)

def rank_lan_ipv4(raw_ips: list[str]) -> list[dict[str, Any]]:
    unique = {ip.strip() for ip in raw_ips if ip and ip.strip()}
    valid: list[str] = []
    for ip in unique:
        try:
            addr = ipaddress.IPv4Address(ip)
            if not addr.is_loopback:
                valid.append(ip)
        except ValueError:
            continue
    ordered = sorted(valid, key=_ip_priority_score)
    result: list[dict[str, Any]] = []
    for ip in ordered:
        score = _ip_priority_score(ip)[0]
        tag = "物理局域网" if score <= 20 else "虚拟/备选网卡"
        result.append({"ip": ip, "tag": tag, "preferred": score <= 20})
    return result

def list_lan_ipv4() -> list[dict[str, Any]]:
    """Enumerate Windows IPv4 adapters via ipconfig/PowerShell with virtual adapters demoted."""
    ips: list[str] = []
    try:
        proc = subprocess.run(
            ["ipconfig"],
            capture_output=True,
            text=True,
            encoding="gbk",
            errors="replace",
            timeout=5,
        )
        for m in re.finditer(r"IPv4[^:]*:\s*([0-9]+\.[0-9]+\.[0-9]+\.[0-9]+)", proc.stdout or ""):
            ips.append(m.group(1))
    except Exception:
        pass

    if not ips:
        try:
            for info in socket.getaddrinfo(socket.gethostname(), None, socket.AF_INET):
                ips.append(info[4][0])
        except Exception:
            pass
    return rank_lan_ipv4(ips)

class ClipperAppState:
    def __init__(
        self,
        snapshot_dir: Path = SHARED_SNAPSHOT_DIR,
        presets_path: Path = PRESETS_PATH,
        exports_dir: Path = EXPORTS_DIR,
        config_path: Path = CONFIG_PATH,
    ) -> None:
        self.snapshot_dir = snapshot_dir
        self.presets_path = presets_path
        self.exports_dir = exports_dir
        self.config_path = config_path
        self.lock = threading.Lock()
        self.registered_videos: dict[str, Path] = {}
        self.download_whitelist: dict[str, Path] = {}
        self.export_jobs: dict[str, dict[str, Any]] = {}
        self.ffmpeg_path: str | None = locate_ffmpeg(config_path)

    def register_video_path(self, path_str: str) -> dict[str, Any]:
        p = Path(path_str.strip().strip('"')).expanduser()
        if not p.is_file():
            raise ValueError(f"视频文件不存在: {p}")
        vid = uuid.uuid4().hex[:12]
        with self.lock:
            self.registered_videos[vid] = p.resolve()
        return {
            "videoId": vid,
            "fileName": p.name,
            "sizeBytes": p.stat().st_size,
            "path": str(p.resolve()),
        }

    def pick_video_via_dialog(self) -> dict[str, Any]:
        import tkinter as tk
        from tkinter import filedialog

        root = tk.Tk()
        root.withdraw()
        try:
            root.attributes("-topmost", True)
        except Exception:
            pass
        selected = filedialog.askopenfilename(
            title="选择待切分的无畏契约教学视频",
            filetypes=[("Video files", "*.mp4 *.mkv *.mov *.webm"), ("All files", "*.*")],
        )
        root.destroy()
        if not selected:
            raise ValueError("已取消选择视频")
        return self.register_video_path(selected)

    def start_export_job(self, video_id: str, scope: str, raw_items: list[dict[str, Any]]) -> str:
        with self.lock:
            video_path = self.registered_videos.get(video_id)
        if not video_path or not video_path.is_file():
            raise ValueError("无效的 videoId，请重新选择本地视频")
        if not raw_items:
            raise ValueError("待切队列为空，请至少添加 1 条点位")

        cap = probe_capabilities(self.ffmpeg_path)
        if not cap["ok"]:
            raise ValueError(cap.get("error") or "ffmpeg 不可用，请先配置正确路径")

        validated = [validate_lineup_item(it) for it in raw_items]
        job_id = uuid.uuid4().hex[:12]
        with self.lock:
            self.export_jobs[job_id] = {
                "jobId": job_id,
                "status": "running",
                "total": len(validated),
                "completed": 0,
                "logs": [],
                "packId": None,
                "sha256": None,
                "zipSizeBytes": 0,
                "downloadPath": None,
                "error": "",
            }

        selected_encoder = cap.get("encoder") or "libx264"
        def worker() -> None:
            tmp_root = Path(tempfile.mkdtemp(prefix="zval_clip_"))
            packed_entries: list[dict[str, Any]] = []
            try:
                for idx, item in enumerate(validated):
                    out_dir = tmp_root / item["uuid"]
                    res = export_clip(
                        ffmpeg_path=str(self.ffmpeg_path),
                        input_path=video_path,
                        start_sec=item["startSec"],
                        duration_sec=item["durationSec"],
                        aim_offset_sec=item["aimOffsetSec"],
                        out_dir=out_dir,
                        encoder=selected_encoder,
                    )
                    log_entry = {
                        "index": idx + 1,
                        "uuid": item["uuid"],
                        "title": item["title"],
                        "ok": res["ok"],
                        "exitCode": res["exitCode"],
                        "stderrTail": res["stderrTail"],
                        "warnings": res["warnings"],
                        "clipBytes": res["clipBytes"],
                    }
                    with self.lock:
                        job = self.export_jobs[job_id]
                        job["logs"].append(log_entry)
                        job["completed"] = idx + 1
                    if not res["ok"]:
                        raise RuntimeError(f"第 {idx + 1} 条切片失败 (exit={res['exitCode']})")
                    packed_entries.append(
                        {"item": item, "clipPath": res["clipPath"], "aimPath": res["aimPath"]}
                    )

                meta_file = self.snapshot_dir / "meta.json"
                snapshot_rev = "unknown"
                if meta_file.exists():
                    snapshot_rev = json.loads(meta_file.read_text(encoding="utf-8")).get(
                        "snapshotRevision", "unknown"
                    )
                pack = build_zip_pack(
                    entries=packed_entries,
                    snapshot_revision=snapshot_rev,
                    exports_dir=self.exports_dir,
                    scope=scope or "PC_BATCH",
                )
                with self.lock:
                    self.download_whitelist[pack["packId"]] = pack["zipPath"]
                    job = self.export_jobs[job_id]
                    job["status"] = "done"
                    job["packId"] = pack["packId"]
                    job["sha256"] = pack["sha256"]
                    job["zipSizeBytes"] = pack["zipSizeBytes"]
                    job["downloadPath"] = f"/download/{pack['packId']}.zip"
            except Exception as exc:
                with self.lock:
                    job = self.export_jobs[job_id]
                    job["status"] = "failed"
                    job["error"] = str(exc)
            finally:
                shutil.rmtree(tmp_root, ignore_errors=True)

        threading.Thread(target=worker, daemon=True).start()
        return job_id

def create_handler(state: ClipperAppState):
    class ClipperRequestHandler(BaseHTTPRequestHandler):
        protocol_version = "HTTP/1.1"

        def log_message(self, format: str, *args: Any) -> None:
            return  # Keep terminal output concise

        def _is_localhost(self) -> bool:
            return self.client_address[0] in LOCALHOST_ADDRS

        def _send_json(self, code: int, payload: Any) -> None:
            body = json.dumps(payload, ensure_ascii=False).encode("utf-8")
            self.send_response(code)
            self.send_header("Content-Type", "application/json; charset=utf-8")
            self.send_header("Content-Length", str(len(body)))
            self.send_header("Cache-Control", "no-store")
            self.end_headers()
            self.wfile.write(body)

        def _read_json_body(self) -> dict[str, Any]:
            length = int(self.headers.get("Content-Length", "0"))
            raw = self.rfile.read(length) if length > 0 else b"{}"
            return json.loads(raw.decode("utf-8"))

        def _serve_file_range(self, file_path: Path, content_type: str, download_name: str | None = None) -> None:
            total_size = file_path.stat().st_size
            range_header = self.headers.get("Range")
            start = 0
            end = total_size - 1
            status = HTTPStatus.OK

            if range_header:
                m = re.match(r"bytes=(\d*)-(\d*)", range_header.strip())
                if not m:
                    self.send_response(HTTPStatus.REQUESTED_RANGE_NOT_SATISFIABLE)
                    self.send_header("Content-Range", f"bytes */{total_size}")
                    self.send_header("Content-Length", "0")
                    self.end_headers()
                    return
                raw_start, raw_end = m.group(1), m.group(2)
                if raw_start == "" and raw_end == "":
                    self.send_response(HTTPStatus.REQUESTED_RANGE_NOT_SATISFIABLE)
                    self.send_header("Content-Range", f"bytes */{total_size}")
                    self.send_header("Content-Length", "0")
                    self.end_headers()
                    return
                if raw_start == "":
                    suffix = int(raw_end)
                    start = max(0, total_size - suffix)
                else:
                    start = int(raw_start)
                    if raw_end:
                        end = min(total_size - 1, int(raw_end))
                if start >= total_size or start > end:
                    self.send_response(HTTPStatus.REQUESTED_RANGE_NOT_SATISFIABLE)
                    self.send_header("Content-Range", f"bytes */{total_size}")
                    self.send_header("Content-Length", "0")
                    self.end_headers()
                    return
                status = HTTPStatus.PARTIAL_CONTENT

            chunk_len = end - start + 1
            self.send_response(status)
            self.send_header("Content-Type", content_type)
            self.send_header("Accept-Ranges", "bytes")
            self.send_header("Content-Length", str(chunk_len))
            if status == HTTPStatus.PARTIAL_CONTENT:
                self.send_header("Content-Range", f"bytes {start}-{end}/{total_size}")
            if download_name:
                self.send_header("Content-Disposition", f'attachment; filename="{download_name}"')
            self.end_headers()

            try:
                with file_path.open("rb") as f:
                    f.seek(start)
                    remaining = chunk_len
                    while remaining > 0:
                        buf = f.read(min(65536, remaining))
                        if not buf:
                            break
                        self.wfile.write(buf)
                        remaining -= len(buf)
            except (ConnectionAbortedError, ConnectionResetError, BrokenPipeError):
                return

        def do_GET(self) -> None:
            parsed = urllib.parse.urlsplit(self.path)
            path = parsed.path

            # Public LAN route: strict whitelisted packId only
            if path.startswith("/download/"):
                raw_name = path[len("/download/"):]
                if "/" in raw_name or "\\" in raw_name or ".." in raw_name or not raw_name.endswith(".zip"):
                    self._send_json(HTTPStatus.NOT_FOUND, {"error": "invalid packId"})
                    return
                pack_id = raw_name[:-4]
                with state.lock:
                    zip_path = state.download_whitelist.get(pack_id)
                if not zip_path or not zip_path.is_file():
                    self._send_json(HTTPStatus.NOT_FOUND, {"error": "pack not found"})
                    return
                self._serve_file_range(zip_path, "application/zip", download_name=f"{pack_id}.zip")
                return

            # All other routes strictly localhost-only
            if not self._is_localhost():
                self._send_json(HTTPStatus.FORBIDDEN, {"error": "localhost only"})
                return

            if path == "/" or path == "/index.html":
                if not STATIC_INDEX.is_file():
                    self._send_json(HTTPStatus.NOT_FOUND, {"error": "index.html missing"})
                    return
                body = STATIC_INDEX.read_bytes()
                self.send_response(HTTPStatus.OK)
                self.send_header("Content-Type", "text/html; charset=utf-8")
                self.send_header("Content-Length", str(len(body)))
                self.end_headers()
                self.wfile.write(body)
                return

            if path == "/api/snapshot":
                meta = {}
                agents = []
                maps = []
                presets = {"areas": [], "actions": []}
                if (state.snapshot_dir / "meta.json").is_file():
                    meta = json.loads((state.snapshot_dir / "meta.json").read_text(encoding="utf-8"))
                if (state.snapshot_dir / "agents.json").is_file():
                    agents = json.loads((state.snapshot_dir / "agents.json").read_text(encoding="utf-8"))
                if (state.snapshot_dir / "maps.json").is_file():
                    maps = json.loads((state.snapshot_dir / "maps.json").read_text(encoding="utf-8"))
                if state.presets_path.is_file():
                    presets = json.loads(state.presets_path.read_text(encoding="utf-8"))
                self._send_json(
                    HTTPStatus.OK,
                    {
                        "meta": meta,
                        "agents": agents,
                        "maps": maps,
                        "presets": presets,
                        "ffmpeg": probe_capabilities(state.ffmpeg_path),
                        "lanIps": list_lan_ipv4(),
                        "port": self.server.server_port,
                    },
                )
                return

            if path.startswith("/api/snapshot/images/"):
                rel = urllib.parse.unquote(path[len("/api/snapshot/images/"):])
                images_root = (state.snapshot_dir / "images").resolve()
                target = (images_root / rel).resolve()
                if not str(target).startswith(str(images_root)) or not target.is_file():
                    self._send_json(HTTPStatus.FORBIDDEN, {"error": "forbidden image path"})
                    return
                ctype = mimetypes.guess_type(str(target))[0] or "image/webp"
                self._serve_file_range(target, ctype)
                return

            if path == "/api/video":
                qs = urllib.parse.parse_qs(parsed.query)
                vid = (qs.get("id") or [""])[0]
                with state.lock:
                    vpath = state.registered_videos.get(vid)
                if not vpath or not vpath.is_file():
                    self._send_json(HTTPStatus.NOT_FOUND, {"error": "video not registered"})
                    return
                ctype = mimetypes.guess_type(str(vpath))[0] or "video/mp4"
                self._serve_file_range(vpath, ctype)
                return

            if path.startswith("/api/export/"):
                job_id = path[len("/api/export/"):]
                with state.lock:
                    job = state.export_jobs.get(job_id)
                if not job:
                    self._send_json(HTTPStatus.NOT_FOUND, {"error": "job not found"})
                    return
                self._send_json(HTTPStatus.OK, job)
                return

            self._send_json(HTTPStatus.NOT_FOUND, {"error": "not found"})

        def do_POST(self) -> None:
            if not self._is_localhost():
                self._send_json(HTTPStatus.FORBIDDEN, {"error": "localhost only"})
                return
            parsed = urllib.parse.urlsplit(self.path)
            path = parsed.path
            try:
                body = self._read_json_body()
            except Exception as exc:
                self._send_json(HTTPStatus.BAD_REQUEST, {"error": f"invalid JSON: {exc}"})
                return

            if path == "/api/config/ffmpeg":
                new_path = str(body.get("path") or "").strip().strip('"')
                cap = probe_capabilities(new_path)
                if not cap["ok"]:
                    self._send_json(HTTPStatus.BAD_REQUEST, cap)
                    return
                state.ffmpeg_path = new_path
                save_ffmpeg_path(state.config_path, new_path)
                self._send_json(HTTPStatus.OK, cap)
                return

            if path == "/api/video/register":
                mode = body.get("mode", "path")
                try:
                    if mode == "dialog":
                        res = state.pick_video_via_dialog()
                    else:
                        res = state.register_video_path(str(body.get("path") or ""))
                    self._send_json(HTTPStatus.OK, res)
                except ValueError as exc:
                    self._send_json(HTTPStatus.BAD_REQUEST, {"error": str(exc)})
                return

            if path == "/api/export":
                try:
                    job_id = state.start_export_job(
                        video_id=str(body.get("videoId") or ""),
                        scope=str(body.get("scope") or "PC_BATCH"),
                        raw_items=list(body.get("items") or []),
                    )
                    self._send_json(HTTPStatus.ACCEPTED, {"jobId": job_id})
                except ValueError as exc:
                    self._send_json(HTTPStatus.BAD_REQUEST, {"error": str(exc)})
                return

            self._send_json(HTTPStatus.NOT_FOUND, {"error": "not found"})

    return ClipperRequestHandler

def start_server(
    state: ClipperAppState | None = None,
    host: str = "0.0.0.0",
    port_start: int = 8765,
    port_end: int = 8799,
) -> tuple[ThreadingHTTPServer, int]:
    app_state = state or ClipperAppState()
    handler_cls = create_handler(app_state)
    last_err: Exception | None = None
    for port in range(port_start, port_end + 1):
        try:
            server = ThreadingHTTPServer((host, port), handler_cls)
            return server, port
        except OSError as exc:
            last_err = exc
    raise RuntimeError(f"无法绑定端口 {port_start}-{port_end}: {last_err}")

if __name__ == "__main__":
    srv, actual_port = start_server()
    url = f"http://127.0.0.1:{actual_port}/"
    print(f"Zval PC Clipper running at {url}")
    print("Press Ctrl+C to stop.")
    webbrowser.open(url)
    try:
        srv.serve_forever()
    except KeyboardInterrupt:
        pass
    finally:
        srv.server_close()
