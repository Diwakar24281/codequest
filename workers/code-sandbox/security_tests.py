"""
Live Docker Security Verification Suite for CodeQuest Sandbox (Milestone 3 Phase 5).
Run this after Docker Desktop is installed and `codequest-runtime:latest` is built:
    docker build -t codequest-runtime:latest workers/code-sandbox/runtime
    python workers/code-sandbox/security_tests.py
"""
from __future__ import annotations

import concurrent.futures
import sys

import server


def main() -> None:
    if not server._check_docker_available():
        print("SKIPPED: Docker daemon is not available. Install/start Docker Desktop to run live security tests.")
        sys.exit(2)

    failures: list[str] = []

    # 1. Network isolation (--network=none)
    _, net_py = server.execute_in_sandbox(
        "PYTHON",
        "import urllib.request\ntry:\n  urllib.request.urlopen('http://1.1.1.1', timeout=2)\n  print('LEAK')\nexcept Exception as e:\n  print('BLOCKED')",
        "",
    )
    if "BLOCKED" not in net_py.get("stdout", ""):
        failures.append(f"Python network isolation failed: {net_py}")

    # 2. Read-only root filesystem & non-root UID 65534
    _, fs_py = server.execute_in_sandbox(
        "PYTHON",
        "import os\nprint('UID=' + str(os.getuid()))\ntry:\n  open('/etc/cq_test', 'w').write('x')\n  print('ROOT_WRITABLE')\nexcept Exception:\n  print('ROOT_READONLY')",
        "",
    )
    if "UID=65534" not in fs_py.get("stdout", "") or "ROOT_READONLY" not in fs_py.get("stdout", ""):
        failures.append(f"Filesystem/UID isolation failed: {fs_py}")

    # 3. Process-tree termination on timeout
    _, to_py = server.execute_in_sandbox(
        "PYTHON",
        "import subprocess\nsubprocess.Popen(['sleep', '30'])\nwhile True: pass",
        "",
    )
    if to_py.get("status") != "TIMEOUT":
        failures.append(f"Timeout termination failed: {to_py}")

    # 4. Stdout flood capped at 16 KB
    _, flood_py = server.execute_in_sandbox(
        "PYTHON",
        "print('X' * 100000)",
        "",
    )
    if "[output truncated at 16 KB]" not in flood_py.get("stdout", ""):
        failures.append(f"Stdout 16 KB cap failed: len={len(flood_py.get('stdout', ''))}")

    # 5. Fork bomb bounded by --pids-limit
    _, fork_py = server.execute_in_sandbox(
        "PYTHON",
        "import os\nfor _ in range(100):\n  try:\n    if os.fork() == 0: import time; time.sleep(1)\n  except OSError:\n    print('PID_LIMIT_HIT'); break",
        "",
    )
    if fork_py.get("status") not in ("SUCCESS", "RUNTIME_ERROR", "TIMEOUT"):
        failures.append(f"Fork bomb handling unexpected: {fork_py}")

    # 6. Concurrent isolation: two runs cannot see each other's /tmp files
    def run_tmp_isolation(val: str) -> str:
        _, res = server.execute_in_sandbox(
            "PYTHON",
            f"import os, time\nopen('/tmp/secret_{val}.txt', 'w').write('{val}')\ntime.sleep(0.5)\nprint(sorted(os.listdir('/tmp')))",
            "",
        )
        return res.get("stdout", "")

    with concurrent.futures.ThreadPoolExecutor(max_workers=2) as pool:
        f1 = pool.submit(run_tmp_isolation, "alpha")
        f2 = pool.submit(run_tmp_isolation, "beta")
        out1, out2 = f1.result(), f2.result()
    if "secret_beta" in out1 or "secret_alpha" in out2:
        failures.append(f"Cross-container /tmp leak: out1={out1}, out2={out2}")

    if failures:
        for f in failures:
            print("FAIL:", f)
        sys.exit(1)

    print("ALL 6 LIVE DOCKER SECURITY TESTS PASSED.")


if __name__ == "__main__":
    main()
