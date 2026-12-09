"""
CodeQuest Trusted Sandbox Orchestrator (Milestone 3 Phase 2).

Security boundaries:
- Only component with Docker CLI / socket access.
- Never executes untrusted student code in this process.
- Authenticates callers via X-Sandbox-Token using hmac.compare_digest.
- Spawns one ephemeral container per submission with hardcoded isolation flags:
  --rm --init --network=none --read-only --cap-drop=ALL
  --security-opt=no-new-privileges:true --user=65534:65534
- Fails closed with HTTP 503 if Docker execution is unavailable (no subprocess fallback).
"""
from __future__ import annotations

import base64
import hmac
import json
import os
import subprocess
import threading
import time
import uuid
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer
from typing import Any

RUNTIME_IMAGE = "codequest-runtime:latest"
ALLOWED_LANGUAGES = frozenset({"PYTHON", "JAVA"})

MAX_REQUEST_BYTES = 128 * 1024
MAX_SOURCE_BYTES = 32 * 1024
MAX_STDIN_BYTES = 8 * 1024
MAX_OUTPUT_BYTES = 16 * 1024

PYTHON_TIMEOUT_SEC = int(os.environ.get("SANDBOX_PYTHON_TIMEOUT_SEC", "5"))
JAVA_COMPILE_TIMEOUT_SEC = int(os.environ.get("SANDBOX_JAVA_COMPILE_TIMEOUT_SEC", "10"))
JAVA_RUN_TIMEOUT_SEC = int(os.environ.get("SANDBOX_JAVA_RUN_TIMEOUT_SEC", "5"))
HOST_GRACE_SEC = 4

CPU_LIMIT = os.environ.get("SANDBOX_CPU_LIMIT", "0.5")
MEMORY_LIMIT = os.environ.get("SANDBOX_MEMORY_LIMIT", "256m")
PIDS_LIMIT = os.environ.get("SANDBOX_PIDS_LIMIT", "48")
TMPFS_SPEC = os.environ.get("SANDBOX_TMPFS_SPEC", "/tmp:rw,noexec,nosuid,size=32m")
MAX_CONCURRENT_EXECUTIONS = max(1, int(os.environ.get("MAX_CONCURRENT_EXECUTIONS", "2")))

_SEMAPHORE = threading.BoundedSemaphore(MAX_CONCURRENT_EXECUTIONS)

# Bootstrapped inside the ephemeral container via python3 -I -c.
# Reads JSON {lang, sourceB64, stdinB64, marker, pyTimeout, javaCompileTimeout, javaRunTimeout}
# from stdin, writes files under /tmp, executes with isolated subprocesses, and emits a single
# unforgeable metadata line on stderr.
_CONTAINER_RUNNER = r"""
import base64, json, os, subprocess, sys

def _emit(marker, obj):
    sys.stderr.write(f"\n__CQ_META_{marker}__:{json.dumps(obj)}\n")
    sys.stderr.flush()

def main():
    raw = sys.stdin.buffer.read()
    payload = json.loads(raw.decode("utf-8"))
    lang = payload["lang"]
    marker = payload["marker"]
    source = base64.b64decode(payload["sourceB64"].encode("ascii"))
    stdin_bytes = base64.b64decode(payload["stdinB64"].encode("ascii"))

    stdin_path = "/tmp/stdin.txt"
    with open(stdin_path, "wb") as f:
        f.write(stdin_bytes)

    if lang == "PYTHON":
        src_path = "/tmp/main.py"
        with open(src_path, "wb") as f:
            f.write(source)
        with open(stdin_path, "rb") as fin:
            try:
                res = subprocess.run(
                    ["python3", "-I", src_path],
                    cwd="/tmp",
                    stdin=fin,
                    timeout=payload["pyTimeout"],
                )
                _emit(marker, {"stage": "RUN", "timedOut": False, "exitCode": res.returncode})
            except subprocess.TimeoutExpired:
                _emit(marker, {"stage": "RUN", "timedOut": True, "exitCode": -1})
    elif lang == "JAVA":
        src_path = "/tmp/Main.java"
        with open(src_path, "wb") as f:
            f.write(source)
        try:
            comp = subprocess.run(
                ["javac", "-d", "/tmp", src_path],
                cwd="/tmp",
                stdin=subprocess.DEVNULL,
                timeout=payload["javaCompileTimeout"],
            )
        except subprocess.TimeoutExpired:
            _emit(marker, {"stage": "COMPILE", "timedOut": True, "exitCode": -1})
            return
        if comp.returncode != 0:
            _emit(marker, {"stage": "COMPILE", "timedOut": False, "exitCode": comp.returncode})
            return
        with open(stdin_path, "rb") as fin:
            try:
                res = subprocess.run(
                    ["java", "-cp", "/tmp", "Main"],
                    cwd="/tmp",
                    stdin=fin,
                    timeout=payload["javaRunTimeout"],
                )
                _emit(marker, {"stage": "RUN", "timedOut": False, "exitCode": res.returncode})
            except subprocess.TimeoutExpired:
                _emit(marker, {"stage": "RUN", "timedOut": True, "exitCode": -1})

if __name__ == "__main__":
    main()
""".strip()


def _get_shared_secret() -> str:
    return os.environ.get("SANDBOX_SHARED_SECRET", "")


def _is_token_valid(provided: str | None) -> bool:
    expected = _get_shared_secret()
    if not expected or not provided:
        return False
    return hmac.compare_digest(provided.encode("utf-8"), expected.encode("utf-8"))


def _check_docker_available() -> bool:
    try:
        res = subprocess.run(
            ["docker", "info"],
            stdout=subprocess.DEVNULL,
            stderr=subprocess.DEVNULL,
            timeout=3,
        )
        return res.returncode == 0
    except (FileNotFoundError, OSError, subprocess.TimeoutExpired):
        return False


def _build_docker_run_command(container_name: str) -> list[str]:
    """Build hardened docker run command with strictly hardcoded flags."""
    return [
        "docker",
        "run",
        "--rm",
        "--init",
        "-i",
        "--name",
        container_name,
        "--network=none",
        "--read-only",
        "--cap-drop=ALL",
        "--security-opt=no-new-privileges:true",
        "--user=65534:65534",
        "--tmpfs",
        TMPFS_SPEC,
        f"--cpus={CPU_LIMIT}",
        f"--memory={MEMORY_LIMIT}",
        f"--memory-swap={MEMORY_LIMIT}",
        f"--pids-limit={PIDS_LIMIT}",
        "--ulimit",
        "fsize=1048576:1048576",
        "--ulimit",
        "nofile=64:64",
        RUNTIME_IMAGE,
        "python3",
        "-I",
        "-c",
        _CONTAINER_RUNNER,
    ]


def _read_bounded_stream(stream: Any, max_bytes: int, result: dict[str, Any], key: str) -> None:
    """Read stream in chunks, storing up to max_bytes and draining any excess safely."""
    chunks: list[bytes] = []
    collected = 0
    truncated = False
    try:
        while True:
            chunk = stream.read(4096)
            if not chunk:
                break
            if collected < max_bytes:
                remaining = max_bytes - collected
                if len(chunk) > remaining:
                    chunks.append(chunk[:remaining])
                    collected += remaining
                    truncated = True
                else:
                    chunks.append(chunk)
                    collected += len(chunk)
            else:
                truncated = True
    finally:
        try:
            stream.close()
        except OSError:
            pass
    result[key] = b"".join(chunks).decode("utf-8", errors="replace")
    result[f"{key}_truncated"] = truncated


def _force_cleanup_container(container_name: str) -> None:
    """Ensure ephemeral container and any child processes are terminated and removed."""
    for cmd in (["docker", "kill", container_name], ["docker", "rm", "-f", container_name]):
        try:
            subprocess.run(
                cmd,
                stdout=subprocess.DEVNULL,
                stderr=subprocess.DEVNULL,
                timeout=5,
            )
        except (FileNotFoundError, OSError, subprocess.TimeoutExpired):
            pass


def _extract_meta_and_clean_stderr(stderr_text: str, marker: str) -> tuple[str, dict[str, Any] | None]:
    token = f"__CQ_META_{marker}__:"
    idx = stderr_text.rfind(token)
    if idx == -1:
        return stderr_text, None
    line_start = stderr_text.rfind("\n", 0, idx)
    meta_raw = stderr_text[idx + len(token):].splitlines()[0].strip()
    cleaned = stderr_text[: max(0, line_start if line_start != -1 else idx)].rstrip()
    try:
        meta = json.loads(meta_raw)
    except json.JSONDecodeError:
        meta = None
    return cleaned, meta


def execute_in_sandbox(language: str, source_code: str, stdin_text: str) -> tuple[int, dict[str, Any]]:
    """Execute code in a fresh ephemeral Docker container and return (http_status, body)."""
    container_name = f"cq-run-{uuid.uuid4().hex[:16]}"
    marker = uuid.uuid4().hex
    cmd = _build_docker_run_command(container_name)

    container_payload = json.dumps({
        "lang": language,
        "marker": marker,
        "sourceB64": base64.b64encode(source_code.encode("utf-8")).decode("ascii"),
        "stdinB64": base64.b64encode(stdin_text.encode("utf-8")).decode("ascii"),
        "pyTimeout": PYTHON_TIMEOUT_SEC,
        "javaCompileTimeout": JAVA_COMPILE_TIMEOUT_SEC,
        "javaRunTimeout": JAVA_RUN_TIMEOUT_SEC,
    }).encode("utf-8")

    outer_timeout = (
        (JAVA_COMPILE_TIMEOUT_SEC + JAVA_RUN_TIMEOUT_SEC) if language == "JAVA" else PYTHON_TIMEOUT_SEC
    ) + HOST_GRACE_SEC

    started_at = time.monotonic()
    try:
        proc = subprocess.Popen(
            cmd,
            stdin=subprocess.PIPE,
            stdout=subprocess.PIPE,
            stderr=subprocess.PIPE,
        )
    except (FileNotFoundError, OSError):
        return 503, {
            "status": "SANDBOX_UNAVAILABLE",
            "stdout": "",
            "stderr": "",
            "compileError": None,
            "executionMs": 0,
            "error": "Isolated container execution is unavailable.",
        }

    stream_results: dict[str, Any] = {}
    t_out = threading.Thread(
        target=_read_bounded_stream,
        args=(proc.stdout, MAX_OUTPUT_BYTES, stream_results, "stdout"),
        daemon=True,
    )
    # Allow slightly more room on stderr for the tiny internal metadata line.
    t_err = threading.Thread(
        target=_read_bounded_stream,
        args=(proc.stderr, MAX_OUTPUT_BYTES + 512, stream_results, "stderr"),
        daemon=True,
    )
    t_out.start()
    t_err.start()

    host_timed_out = False
    try:
        if proc.stdin is not None:
            try:
                proc.stdin.write(container_payload)
                proc.stdin.close()
            except OSError:
                pass
        proc.wait(timeout=outer_timeout)
    except subprocess.TimeoutExpired:
        host_timed_out = True
        _force_cleanup_container(container_name)
        try:
            proc.kill()
            proc.wait(timeout=2)
        except (OSError, subprocess.TimeoutExpired):
            pass
    finally:
        t_out.join(timeout=2)
        t_err.join(timeout=2)
        if host_timed_out:
            _force_cleanup_container(container_name)

    elapsed_ms = int((time.monotonic() - started_at) * 1000)
    stdout_text = stream_results.get("stdout", "")
    raw_stderr = stream_results.get("stderr", "")
    stderr_text, meta = _extract_meta_and_clean_stderr(raw_stderr, marker)
    if len(stderr_text.encode("utf-8")) > MAX_OUTPUT_BYTES:
        stderr_text = stderr_text.encode("utf-8")[:MAX_OUTPUT_BYTES].decode("utf-8", errors="ignore")

    if stream_results.get("stdout_truncated"):
        stdout_text = f"{stdout_text}\n[output truncated at 16 KB]"
    if stream_results.get("stderr_truncated"):
        stderr_text = f"{stderr_text}\n[stderr truncated at 16 KB]"

    if host_timed_out or (meta and meta.get("timedOut")):
        return 200, {
            "status": "TIMEOUT",
            "stdout": stdout_text,
            "stderr": stderr_text,
            "compileError": None,
            "executionMs": elapsed_ms,
        }

    if meta is None:
        # Container failed to start or Docker daemon returned an error (never fall back to host).
        return 503, {
            "status": "SANDBOX_UNAVAILABLE",
            "stdout": "",
            "stderr": "",
            "compileError": None,
            "executionMs": elapsed_ms,
            "error": "Isolated container execution failed to start.",
        }

    if meta.get("stage") == "COMPILE" and meta.get("exitCode", 1) != 0:
        return 200, {
            "status": "COMPILE_ERROR",
            "stdout": "",
            "stderr": stderr_text,
            "compileError": stderr_text,
            "executionMs": elapsed_ms,
        }

    if meta.get("exitCode", 1) == 0:
        return 200, {
            "status": "SUCCESS",
            "stdout": stdout_text,
            "stderr": stderr_text,
            "compileError": None,
            "executionMs": elapsed_ms,
        }

    return 200, {
        "status": "RUNTIME_ERROR",
        "stdout": stdout_text,
        "stderr": stderr_text,
        "compileError": None,
        "executionMs": elapsed_ms,
    }


def validate_execute_payload(data: Any) -> tuple[bool, str | None, tuple[str, str, str] | None]:
    if not isinstance(data, dict):
        return False, "Request body must be a JSON object.", None

    language = data.get("language")
    if not isinstance(language, str) or language.upper() not in ALLOWED_LANGUAGES:
        return False, "language must be PYTHON or JAVA.", None
    normalized_lang = language.upper()

    source_code = data.get("sourceCode")
    if not isinstance(source_code, str) or not source_code.strip():
        return False, "sourceCode must be a non-empty string.", None
    if len(source_code.encode("utf-8")) > MAX_SOURCE_BYTES:
        return False, "sourceCode exceeds 32 KB limit.", None

    stdin_text = data.get("stdin", "")
    if stdin_text is None:
        stdin_text = ""
    if not isinstance(stdin_text, str):
        return False, "stdin must be a string.", None
    if len(stdin_text.encode("utf-8")) > MAX_STDIN_BYTES:
        return False, "stdin exceeds 8 KB limit.", None

    return True, None, (normalized_lang, source_code, stdin_text)


class SandboxHandler(BaseHTTPRequestHandler):
    protocol_version = "HTTP/1.1"

    def log_message(self, format: str, *args: Any) -> None:
        # Suppress default request logging to avoid leaking paths/headers; emit minimal safe info.
        pass

    def _send_json(self, status_code: int, payload: dict[str, Any]) -> None:
        body = json.dumps(payload).encode("utf-8")
        self.send_response(status_code)
        self.send_header("Content-Type", "application/json")
        self.send_header("Content-Length", str(len(body)))
        if status_code >= 400:
            self.send_header("Connection", "close")
            self.close_connection = True
        self.end_headers()
        self.wfile.write(body)

    def do_GET(self) -> None:
        if self.path == "/health":
            docker_ok = _check_docker_available()
            self._send_json(200, {
                "status": "UP" if docker_ok else "DEGRADED",
                "service": "code-sandbox",
                "dockerAvailable": docker_ok,
            })
            return
        self._send_json(404, {"error": "Not found"})

    def do_POST(self) -> None:
        if self.path != "/execute":
            self._send_json(404, {"error": "Not found"})
            return

        if not _get_shared_secret():
            self._send_json(503, {"status": "SANDBOX_UNAVAILABLE", "error": "Sandbox secret not configured."})
            return

        provided_token = self.headers.get("X-Sandbox-Token")
        if not _is_token_valid(provided_token):
            self._send_json(401, {"error": "Unauthorized"})
            return

        try:
            content_length = int(self.headers.get("Content-Length", "-1"))
        except ValueError:
            self._send_json(400, {"error": "Invalid Content-Length"})
            return

        if content_length <= 0:
            self._send_json(400, {"error": "Missing request body"})
            return
        if content_length > MAX_REQUEST_BYTES:
            self._send_json(413, {"error": "Request body exceeds limit"})
            return

        raw_body = self.rfile.read(content_length)
        try:
            data = json.loads(raw_body.decode("utf-8"))
        except (UnicodeDecodeError, json.JSONDecodeError):
            self._send_json(400, {"error": "Malformed JSON payload"})
            return

        valid, err_msg, parsed = validate_execute_payload(data)
        if not valid or parsed is None:
            self._send_json(400, {"error": err_msg})
            return

        if not _SEMAPHORE.acquire(blocking=False):
            self._send_json(429, {
                "status": "SANDBOX_UNAVAILABLE",
                "error": "Sandbox concurrency limit reached. Please retry shortly.",
            })
            return

        try:
            lang, source_code, stdin_text = parsed
            status_code, result = execute_in_sandbox(lang, source_code, stdin_text)
            self._send_json(status_code, result)
        finally:
            _SEMAPHORE.release()


if __name__ == "__main__":
    host = os.environ.get("SANDBOX_BIND_HOST", "0.0.0.0")
    port = int(os.environ.get("SANDBOX_PORT", "9000"))
    server = ThreadingHTTPServer((host, port), SandboxHandler)
    print(f"[code-sandbox] Listening on {host}:{port} (max_concurrent={MAX_CONCURRENT_EXECUTIONS})")
    server.serve_forever()
