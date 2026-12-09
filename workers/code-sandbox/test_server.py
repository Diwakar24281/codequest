"""Unit tests for the CodeQuest hardened sandbox orchestrator (server.py)."""
from __future__ import annotations

import io
import json
import os
import subprocess
import threading
import unittest
from http.client import HTTPConnection
from http.server import ThreadingHTTPServer
from unittest.mock import MagicMock, patch

import server


class _FakeProcess:
    def __init__(
        self,
        stdout_bytes: bytes = b"",
        stderr_bytes: bytes = b"",
        raise_timeout: bool = False,
    ) -> None:
        self.stdin = io.BytesIO()
        self.stdout = io.BytesIO(stdout_bytes)
        self.stderr = io.BytesIO(stderr_bytes)
        self._raise_timeout = raise_timeout
        self.killed = False

    def wait(self, timeout: float | None = None) -> int:
        if self._raise_timeout and not self.killed:
            raise subprocess.TimeoutExpired(cmd="docker", timeout=timeout or 1)
        return 0

    def kill(self) -> None:
        self.killed = True


class SandboxValidationAndCommandTests(unittest.TestCase):
    def test_validate_payload_accepts_python_and_java(self) -> None:
        ok, err, parsed = server.validate_execute_payload({
            "language": "python",
            "sourceCode": "print(1)",
            "stdin": "abc",
        })
        self.assertTrue(ok)
        self.assertIsNone(err)
        self.assertEqual(parsed, ("PYTHON", "print(1)", "abc"))

        ok2, _, parsed2 = server.validate_execute_payload({
            "language": "JAVA",
            "sourceCode": "public class Main { public static void main(String[] a) {} }",
        })
        self.assertTrue(ok2)
        self.assertEqual(parsed2[0], "JAVA")
        self.assertEqual(parsed2[2], "")

    def test_validate_payload_rejects_bad_inputs(self) -> None:
        for bad in (
            [],
            {"language": "BASH", "sourceCode": "ls"},
            {"language": "PYTHON", "sourceCode": "   "},
            {"language": "PYTHON", "sourceCode": "a" * (server.MAX_SOURCE_BYTES + 1)},
            {"language": "PYTHON", "sourceCode": "print(1)", "stdin": "x" * (server.MAX_STDIN_BYTES + 1)},
        ):
            ok, _, _ = server.validate_execute_payload(bad)
            self.assertFalse(ok)

    def test_docker_command_has_all_hardening_flags(self) -> None:
        cmd = server._build_docker_run_command("cq-run-test1234")
        self.assertEqual(cmd[:2], ["docker", "run"])
        for required in (
            "--rm",
            "--init",
            "--network=none",
            "--read-only",
            "--cap-drop=ALL",
            "--security-opt=no-new-privileges:true",
            "--user=65534:65534",
            server.RUNTIME_IMAGE,
        ):
            self.assertIn(required, cmd)
        for forbidden in ("-v", "--volume", "--privileged", "--net=host", "--network=host"):
            self.assertNotIn(forbidden, cmd)


class SandboxHttpHandlerTests(unittest.TestCase):
    @classmethod
    def setUpClass(cls) -> None:
        cls.httpd = ThreadingHTTPServer(("127.0.0.1", 0), server.SandboxHandler)
        cls.port = cls.httpd.server_address[1]
        cls.thread = threading.Thread(target=cls.httpd.serve_forever, daemon=True)
        cls.thread.start()

    @classmethod
    def tearDownClass(cls) -> None:
        cls.httpd.shutdown()
        cls.httpd.server_close()

    def _request(self, method: str, path: str, body: dict | None = None, token: str | None = None) -> tuple[int, dict]:
        conn = HTTPConnection("127.0.0.1", self.port, timeout=5)
        headers: dict[str, str] = {}
        raw = b""
        if body is not None:
            raw = json.dumps(body).encode("utf-8")
            headers["Content-Type"] = "application/json"
            headers["Content-Length"] = str(len(raw))
        if token is not None:
            headers["X-Sandbox-Token"] = token
        conn.request(method, path, body=raw if body is not None else None, headers=headers)
        resp = conn.getresponse()
        data = json.loads(resp.read().decode("utf-8"))
        conn.close()
        return resp.status, data

    def test_health_endpoint(self) -> None:
        with patch.object(server, "_check_docker_available", return_value=False):
            status, data = self._request("GET", "/health")
        self.assertEqual(status, 200)
        self.assertEqual(data["service"], "code-sandbox")
        self.assertFalse(data["dockerAvailable"])

    def test_execute_fails_closed_when_secret_missing(self) -> None:
        with patch.dict(os.environ, {"SANDBOX_SHARED_SECRET": ""}, clear=False):
            status, data = self._request(
                "POST",
                "/execute",
                {"language": "PYTHON", "sourceCode": "print(1)"},
                token="anything",
            )
        self.assertEqual(status, 503)
        self.assertEqual(data["status"], "SANDBOX_UNAVAILABLE")

    def test_execute_rejects_missing_or_wrong_token(self) -> None:
        with patch.dict(os.environ, {"SANDBOX_SHARED_SECRET": "top-secret"}, clear=False):
            status1, _ = self._request("POST", "/execute", {"language": "PYTHON", "sourceCode": "print(1)"})
            status2, _ = self._request(
                "POST",
                "/execute",
                {"language": "PYTHON", "sourceCode": "print(1)"},
                token="wrong-secret",
            )
        self.assertEqual(status1, 401)
        self.assertEqual(status2, 401)

    def test_execute_fails_closed_when_docker_missing(self) -> None:
        with patch.dict(os.environ, {"SANDBOX_SHARED_SECRET": "top-secret"}, clear=False), \
             patch.object(server.subprocess, "Popen", side_effect=FileNotFoundError("docker not found")):
            status, data = self._request(
                "POST",
                "/execute",
                {"language": "PYTHON", "sourceCode": "print(1)"},
                token="top-secret",
            )
        self.assertEqual(status, 503)
        self.assertEqual(data["status"], "SANDBOX_UNAVAILABLE")

    def test_execute_returns_429_when_semaphore_saturated(self) -> None:
        fake_sem = MagicMock()
        fake_sem.acquire.return_value = False
        with patch.dict(os.environ, {"SANDBOX_SHARED_SECRET": "top-secret"}, clear=False), \
             patch.object(server, "_SEMAPHORE", fake_sem):
            status, data = self._request(
                "POST",
                "/execute",
                {"language": "PYTHON", "sourceCode": "print(1)"},
                token="top-secret",
            )
        self.assertEqual(status, 429)
        self.assertEqual(data["status"], "SANDBOX_UNAVAILABLE")

    def test_execute_python_success_and_output_cap(self) -> None:
        captured_payload: dict = {}

        def fake_popen(cmd, **kwargs):
            proc = _FakeProcess(
                stdout_bytes=b"A" * (server.MAX_OUTPUT_BYTES + 100),
                stderr_bytes=b"",
            )
            orig_close = proc.stdin.close

            def capture_and_close():
                captured_payload["raw"] = proc.stdin.getvalue()
                orig_close()

            proc.stdin.close = capture_and_close  # type: ignore[method-assign]
            # Wait until write finishes; return proc and let _extract_meta read marker
            return proc

        # Inject marker dynamically by wrapping json.loads or patching uuid.uuid4
        fixed_uuid = MagicMock()
        fixed_uuid.hex = "1234567890abcdef1234567890abcdef"
        meta_line = b'\n__CQ_META_1234567890abcdef1234567890abcdef__:{"stage":"RUN","timedOut":false,"exitCode":0}\n'

        def fake_popen_with_meta(cmd, **kwargs):
            return _FakeProcess(
                stdout_bytes=b"A" * (server.MAX_OUTPUT_BYTES + 100),
                stderr_bytes=meta_line,
            )

        with patch.dict(os.environ, {"SANDBOX_SHARED_SECRET": "top-secret"}, clear=False), \
             patch.object(server.uuid, "uuid4", return_value=fixed_uuid), \
             patch.object(server.subprocess, "Popen", side_effect=fake_popen_with_meta):
            status, data = self._request(
                "POST",
                "/execute",
                {"language": "PYTHON", "sourceCode": "print('A'*20000)"},
                token="top-secret",
            )

        self.assertEqual(status, 200)
        self.assertEqual(data["status"], "SUCCESS")
        self.assertIn("[output truncated at 16 KB]", data["stdout"])
        self.assertEqual(data["stderr"], "")

    def test_execute_java_compile_error(self) -> None:
        fixed_uuid = MagicMock()
        fixed_uuid.hex = "abcdef1234567890abcdef1234567890"
        stderr_bytes = (
            b"/tmp/Main.java:1: error: ';' expected\n"
            b'__CQ_META_abcdef1234567890abcdef1234567890__:{"stage":"COMPILE","timedOut":false,"exitCode":1}\n'
        )
        with patch.dict(os.environ, {"SANDBOX_SHARED_SECRET": "top-secret"}, clear=False), \
             patch.object(server.uuid, "uuid4", return_value=fixed_uuid), \
             patch.object(server.subprocess, "Popen", return_value=_FakeProcess(stderr_bytes=stderr_bytes)):
            status, data = self._request(
                "POST",
                "/execute",
                {"language": "JAVA", "sourceCode": "public class Main {}"},
                token="top-secret",
            )

        self.assertEqual(status, 200)
        self.assertEqual(data["status"], "COMPILE_ERROR")
        self.assertIn("error: ';' expected", data["compileError"])

    def test_execute_timeout_triggers_force_cleanup(self) -> None:
        with patch.dict(os.environ, {"SANDBOX_SHARED_SECRET": "top-secret"}, clear=False), \
             patch.object(server.subprocess, "Popen", return_value=_FakeProcess(raise_timeout=True)), \
             patch.object(server, "_force_cleanup_container") as mock_cleanup:
            status, data = self._request(
                "POST",
                "/execute",
                {"language": "PYTHON", "sourceCode": "while True: pass"},
                token="top-secret",
            )

        self.assertEqual(status, 200)
        self.assertEqual(data["status"], "TIMEOUT")
        self.assertTrue(mock_cleanup.called)


if __name__ == "__main__":
    unittest.main()
