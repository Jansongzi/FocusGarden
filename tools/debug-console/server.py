#!/usr/bin/env python3
"""Local Web Debug Console server for FocusGarden (松时) via ADB + FocusDebugProvider."""

from __future__ import annotations

import argparse
import base64
import json
import os
import re
import shutil
import subprocess
import sys
import threading
import time
import urllib.parse
import webbrowser
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer
from pathlib import Path
from typing import Any, Dict, List, Optional, Tuple

AUTHORITY = "com.focusgarden.app.debug"
PACKAGE_NAME = "com.focusgarden.app"
BASE_DIR = Path(__file__).resolve().parent
INDEX_HTML_PATH = BASE_DIR / "index.html"
SNAPSHOTS_DIR = BASE_DIR / "snapshots"
VALID_SNAPSHOT_NAME = re.compile(r"^[A-Za-z0-9_\-\u4e00-\u9fff]{1,48}$")
VALID_SERIAL = re.compile(r"^[A-Za-z0-9._:\-]+$")


def find_adb(explicit: Optional[str] = None) -> Optional[str]:
    candidates: List[Path] = []
    if explicit:
        candidates.append(Path(explicit).expanduser())
    for env_key in ("ANDROID_SDK_ROOT", "ANDROID_HOME"):
        val = os.environ.get(env_key)
        if val:
            candidates.append(Path(val).expanduser() / "platform-tools" / "adb")
    home = Path.home()
    candidates.append(home / ".local" / "share" / "focus-garden-dev" / "sdk" / "platform-tools" / "adb")
    candidates.append(home / "Library" / "Android" / "sdk" / "platform-tools" / "adb")

    for path in candidates:
        if path.is_file() and os.access(path, os.X_OK):
            return str(path)

    which_adb = shutil.which("adb")
    if which_adb:
        return which_adb
    return None


def validate_serial(serial: Optional[str]) -> Optional[str]:
    if not serial:
        return None
    s = serial.strip()
    if not s:
        return None
    if not VALID_SERIAL.match(s):
        raise ValueError(f"非法设备序列号: {s}")
    return s


def run_adb(
    adb_path: str,
    serial: Optional[str],
    *args: str,
    input_bytes: Optional[bytes] = None,
    timeout: float = 15.0,
) -> subprocess.CompletedProcess:
    cmd = [adb_path]
    if serial:
        cmd.extend(["-s", serial])
    cmd.extend(args)
    return subprocess.run(cmd, input=input_bytes, capture_output=True, timeout=timeout)


def list_devices(adb_path: str) -> List[Dict[str, str]]:
    res = subprocess.run([adb_path, "devices", "-l"], capture_output=True, timeout=8.0)
    text = res.stdout.decode("utf-8", errors="replace")
    devices: List[Dict[str, str]] = []
    for line in text.splitlines():
        line = line.strip()
        if not line or line.startswith("List of devices"):
            continue
        parts = line.split()
        if len(parts) < 2:
            continue
        serial, state = parts[0], parts[1]
        meta: Dict[str, str] = {}
        for token in parts[2:]:
            if ":" in token:
                k, v = token.split(":", 1)
                meta[k] = v
        devices.append(
            {
                "serial": serial,
                "state": state,
                "model": meta.get("model", "").replace("_", " "),
                "device": meta.get("device", ""),
            }
        )
    return devices


def diagnose_adb_error(stderr: str, stdout: str) -> str:
    combined = f"{stdout}\n{stderr}".strip()
    lower = combined.lower()
    if "could not find provider" in lower or "unknown provider" in lower or "no provider" in lower:
        return (
            "未检测到松时 Debug 调试通道：请先安装 debug 构建版本"
            "（sh ./build-local-apk.sh --debug 或 --emulator-debug），正式版不会暴露调试接口。"
        )
    if "securityexception" in lower:
        return "调试通道安全校验失败：仅 Debug 包且仅限 ADB Shell 本地访问。"
    if "no devices/emulators found" in lower or "device not found" in lower:
        return "未找到连接的 Android 设备或模拟器，请检查 USB 调试或模拟器状态。"
    if "device offline" in lower or "unauthorized" in lower:
        return "设备离线或未授权 USB 调试，请在手机上确认授权弹窗。"
    return combined or "ADB 执行失败"


def read_state(adb_path: str, serial: Optional[str]) -> Dict[str, Any]:
    res = run_adb(
        adb_path,
        serial,
        "shell",
        "content",
        "read",
        "--uri",
        f"content://{AUTHORITY}/state",
        timeout=15.0,
    )
    stdout = res.stdout.decode("utf-8", errors="replace")
    stderr = res.stderr.decode("utf-8", errors="replace")
    if res.returncode != 0:
        raise RuntimeError(diagnose_adb_error(stderr, stdout))
    stripped = stdout.strip()
    if not stripped.startswith("{"):
        raise RuntimeError(diagnose_adb_error(stderr, stdout))
    data = json.loads(stripped)
    if not data.get("ok"):
        raise RuntimeError(data.get("error") or "读取应用状态失败")
    return data


def parse_bundle_result(stdout: str, stderr: str) -> Tuple[bool, str]:
    ok_match = re.search(r"\bok=(true|false)\b", stdout)
    msg_match = re.search(r"\bmsg_b64=([A-Za-z0-9+/=_-]*)", stdout)
    if not ok_match:
        raise RuntimeError(diagnose_adb_error(stderr, stdout))
    ok = ok_match.group(1) == "true"
    msg = ""
    if msg_match and msg_match.group(1):
        b64 = msg_match.group(1)
        pad = (-len(b64)) % 4
        if pad:
            b64 += "=" * pad
        msg = base64.b64decode(b64).decode("utf-8", errors="replace")
    return ok, msg


def exec_provider_action(adb_path: str, serial: Optional[str], payload: Dict[str, Any]) -> Tuple[bool, str, Dict[str, Any]]:
    raw_bytes = json.dumps(payload, ensure_ascii=False, separators=(",", ":")).encode("utf-8")
    b64_arg = base64.b64encode(raw_bytes).decode("ascii")

    if len(b64_arg) <= 12000:
        res = run_adb(
            adb_path,
            serial,
            "shell",
            "content",
            "call",
            "--uri",
            f"content://{AUTHORITY}",
            "--method",
            "exec",
            "--arg",
            b64_arg,
            timeout=15.0,
        )
    else:
        wres = run_adb(
            adb_path,
            serial,
            "shell",
            "content",
            "write",
            "--uri",
            f"content://{AUTHORITY}/inbox",
            input_bytes=raw_bytes,
            timeout=20.0,
        )
        if wres.returncode != 0:
            raise RuntimeError(
                diagnose_adb_error(
                    wres.stderr.decode("utf-8", errors="replace"),
                    wres.stdout.decode("utf-8", errors="replace"),
                )
            )
        res = run_adb(
            adb_path,
            serial,
            "shell",
            "content",
            "call",
            "--uri",
            f"content://{AUTHORITY}",
            "--method",
            "exec_inbox",
            timeout=20.0,
        )

    stdout = res.stdout.decode("utf-8", errors="replace")
    stderr = res.stderr.decode("utf-8", errors="replace")
    if res.returncode != 0:
        raise RuntimeError(diagnose_adb_error(stderr, stdout))

    ok, msg = parse_bundle_result(stdout, stderr)
    snapshot = read_state(adb_path, serial)
    return ok, msg, snapshot


def safe_snapshot_path(name: str) -> Path:
    clean = (name or "").strip()
    if not VALID_SNAPSHOT_NAME.match(clean):
        raise ValueError("快照名称仅支持 1-48 位中英文、数字、下划线或连字符")
    SNAPSHOTS_DIR.mkdir(parents=True, exist_ok=True)
    target = (SNAPSHOTS_DIR / f"{clean}.json").resolve()
    if target.parent != SNAPSHOTS_DIR.resolve():
        raise ValueError("非法快照路径")
    return target


def list_snapshots() -> List[Dict[str, Any]]:
    if not SNAPSHOTS_DIR.is_dir():
        return []
    rows: List[Dict[str, Any]] = []
    for item in sorted(SNAPSHOTS_DIR.glob("*.json"), key=lambda p: p.stat().st_mtime, reverse=True):
        stat = item.stat()
        rows.append(
            {
                "name": item.stem,
                "size": stat.st_size,
                "updatedAt": int(stat.st_mtime * 1000),
            }
        )
    return rows


class DebugConsoleHandler(BaseHTTPRequestHandler):
    adb_override: Optional[str] = None

    def log_message(self, fmt: str, *args: Any) -> None:
        # Suppress noisy per-poll HTTP access logs; print only errors via stderr.
        return

    def _require_adb(self) -> str:
        adb_path = find_adb(self.adb_override)
        if not adb_path:
            raise RuntimeError("未找到 adb 可执行文件，请设置 ANDROID_SDK_ROOT 或传入 --adb 路径")
        return adb_path

    def _send_bytes(self, status: int, content_type: str, body: bytes) -> None:
        self.send_response(status)
        self.send_header("Content-Type", content_type)
        self.send_header("Content-Length", str(len(body)))
        self.send_header("Cache-Control", "no-store")
        self.end_headers()
        self.wfile.write(body)

    def _send_json(self, status: int, obj: Any) -> None:
        raw = json.dumps(obj, ensure_ascii=False).encode("utf-8")
        self._send_bytes(status, "application/json; charset=utf-8", raw)

    def _read_json_body(self) -> Dict[str, Any]:
        length = int(self.headers.get("Content-Length", "0") or "0")
        if length <= 0:
            return {}
        raw = self.rfile.read(length)
        data = json.loads(raw.decode("utf-8"))
        if not isinstance(data, dict):
            raise ValueError("请求体必须是 JSON 对象")
        return data

    def _query_params(self) -> Dict[str, str]:
        parsed = urllib.parse.urlparse(self.path)
        qs = urllib.parse.parse_qs(parsed.query, keep_blank_values=True)
        return {k: v[0] if v else "" for k, v in qs.items()}

    def do_GET(self) -> None:
        parsed = urllib.parse.urlparse(self.path)
        route = parsed.path
        params = self._query_params()
        try:
            if route in ("/", "/index.html"):
                html = INDEX_HTML_PATH.read_bytes()
                self._send_bytes(200, "text/html; charset=utf-8", html)
                return

            if route == "/api/devices":
                adb_path = self._require_adb()
                self._send_json(200, {"ok": True, "adbPath": adb_path, "devices": list_devices(adb_path)})
                return

            if route == "/api/state":
                adb_path = self._require_adb()
                serial = validate_serial(params.get("serial"))
                snapshot = read_state(adb_path, serial)
                self._send_json(200, snapshot)
                return

            if route == "/api/device/screenshot":
                adb_path = self._require_adb()
                serial = validate_serial(params.get("serial"))
                res = run_adb(adb_path, serial, "exec-out", "screencap", "-p", timeout=15.0)
                if res.returncode != 0 or not res.stdout.startswith(b"\x89PNG"):
                    err = res.stderr.decode("utf-8", errors="replace") or "截屏失败"
                    self._send_json(500, {"ok": False, "error": err})
                    return
                self._send_bytes(200, "image/png", res.stdout)
                return

            if route == "/api/device/logcat":
                adb_path = self._require_adb()
                serial = validate_serial(params.get("serial"))
                res = run_adb(
                    adb_path,
                    serial,
                    "logcat",
                    "-d",
                    "-t",
                    "200",
                    "AndroidRuntime:E",
                    "FocusStore:V",
                    "FocusDebugProvider:V",
                    "*:S",
                    timeout=10.0,
                )
                text = res.stdout.decode("utf-8", errors="replace")
                if res.returncode != 0:
                    raise RuntimeError(res.stderr.decode("utf-8", errors="replace") or "读取 logcat 失败")
                self._send_json(200, {"ok": True, "log": text})
                return

            if route == "/api/snapshots":
                self._send_json(200, {"ok": True, "snapshots": list_snapshots()})
                return

            self._send_json(404, {"ok": False, "error": f"Unknown endpoint: {route}"})
        except ValueError as e:
            self._send_json(400, {"ok": False, "error": str(e)})
        except Exception as e:
            self._send_json(500, {"ok": False, "error": str(e)})

    def do_POST(self) -> None:
        parsed = urllib.parse.urlparse(self.path)
        route = parsed.path
        try:
            body = self._read_json_body()
            if route == "/api/action":
                adb_path = self._require_adb()
                serial = validate_serial(body.get("serial"))
                payload = body.get("payload")
                if not isinstance(payload, dict):
                    raise ValueError("缺少 payload")
                ok, message, snapshot = exec_provider_action(adb_path, serial, payload)
                self._send_json(200, {"ok": ok, "message": message, "snapshot": snapshot})
                return

            if route == "/api/device/launch":
                adb_path = self._require_adb()
                serial = validate_serial(body.get("serial"))
                res = run_adb(
                    adb_path,
                    serial,
                    "shell",
                    "am",
                    "start",
                    "-n",
                    f"{PACKAGE_NAME}/.MainActivity",
                    timeout=10.0,
                )
                if res.returncode != 0:
                    raise RuntimeError(res.stderr.decode("utf-8", errors="replace") or "拉起应用失败")
                self._send_json(200, {"ok": True, "message": "已拉起松时主界面"})
                return

            if route == "/api/device/uimode":
                adb_path = self._require_adb()
                serial = validate_serial(body.get("serial"))
                mode = str(body.get("mode", "")).strip()
                if mode not in ("yes", "no", "auto"):
                    raise ValueError("uimode 仅支持 yes / no / auto")
                res = run_adb(adb_path, serial, "shell", "cmd", "uimode", "night", mode, timeout=10.0)
                if res.returncode != 0:
                    raise RuntimeError(res.stderr.decode("utf-8", errors="replace") or "切换系统夜间模式失败")
                self._send_json(200, {"ok": True, "message": f"系统夜间模式已设为 {mode}"})
                return

            if route == "/api/snapshots":
                adb_path = self._require_adb()
                serial = validate_serial(body.get("serial"))
                name = str(body.get("name", ""))
                target = safe_snapshot_path(name)
                snapshot = read_state(adb_path, serial)
                raw_state = snapshot.get("rawState")
                if not isinstance(raw_state, dict):
                    raise RuntimeError("设备返回的 rawState 无效")
                target.write_text(json.dumps(raw_state, ensure_ascii=False, indent=2), encoding="utf-8")
                self._send_json(200, {"ok": True, "message": f"已保存快照「{target.stem}」", "snapshots": list_snapshots()})
                return

            if route == "/api/snapshots/restore":
                adb_path = self._require_adb()
                serial = validate_serial(body.get("serial"))
                name = str(body.get("name", ""))
                target = safe_snapshot_path(name)
                if not target.is_file():
                    raise ValueError(f"快照不存在: {name}")
                raw_state = json.loads(target.read_text(encoding="utf-8"))
                ok, message, snapshot = exec_provider_action(
                    adb_path, serial, {"action": "replace_raw_state", "rawState": raw_state}
                )
                self._send_json(200, {"ok": ok, "message": message, "snapshot": snapshot})
                return

            self._send_json(404, {"ok": False, "error": f"Unknown endpoint: {route}"})
        except ValueError as e:
            self._send_json(400, {"ok": False, "error": str(e)})
        except Exception as e:
            self._send_json(500, {"ok": False, "error": str(e)})

    def do_DELETE(self) -> None:
        parsed = urllib.parse.urlparse(self.path)
        params = self._query_params()
        try:
            if parsed.path == "/api/snapshots":
                target = safe_snapshot_path(params.get("name", ""))
                if not target.is_file():
                    raise ValueError("快照不存在")
                target.unlink()
                self._send_json(200, {"ok": True, "message": f"已删除快照「{target.stem}」", "snapshots": list_snapshots()})
                return
            self._send_json(404, {"ok": False, "error": f"Unknown endpoint: {parsed.path}"})
        except ValueError as e:
            self._send_json(400, {"ok": False, "error": str(e)})
        except Exception as e:
            self._send_json(500, {"ok": False, "error": str(e)})


def main() -> int:
    parser = argparse.ArgumentParser(description="松时 (FocusGarden) 外部可视化调试控制台")
    parser.add_argument("--host", default="127.0.0.1", help="监听地址（默认 127.0.0.1）")
    parser.add_argument("--port", type=int, default=8765, help="监听端口（默认 8765）")
    parser.add_argument("--adb", default=None, help="手动指定 adb 可执行文件路径")
    parser.add_argument("--no-open", action="store_true", help="启动时不自动打开浏览器")
    args = parser.parse_args()

    DebugConsoleHandler.adb_override = args.adb
    adb_found = find_adb(args.adb)
    url = f"http://{args.host}:{args.port}"

    server = ThreadingHTTPServer((args.host, args.port), DebugConsoleHandler)
    print(f"松时外部调试控制台已启动: {url}", flush=True)
    print(f"ADB 路径: {adb_found or '未检测到（请在页面提示下配置 ANDROID_SDK_ROOT）'}", flush=True)
    print("按 Ctrl+C 停止服务", flush=True)

    if not args.no_open:
        def _open_later() -> None:
            time.sleep(0.3)
            try:
                webbrowser.open(url)
            except Exception:
                pass

        threading.Thread(target=_open_later, daemon=True).start()

    try:
        server.serve_forever()
    except KeyboardInterrupt:
        print("\n调试控制台已关闭", flush=True)
    finally:
        server.server_close()
    return 0


if __name__ == "__main__":
    sys.exit(main())
