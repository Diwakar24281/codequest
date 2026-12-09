"""
Live Docker Benchmark Script for CodeQuest Sandbox (Milestone 3 Phase 2/5).
Run this after Docker Desktop is installed and `codequest-runtime:latest` is built:
    docker build -t codequest-runtime:latest workers/code-sandbox/runtime
    python workers/code-sandbox/benchmark.py
"""
from __future__ import annotations

import os
import statistics
import time

import server

BENCHMARKS = [
    ("PYTHON", "Hello World", "print('hello')", ""),
    ("PYTHON", "Loop + List", "s = sum(i * i for i in range(100000))\nprint(s)", ""),
    (
        "JAVA",
        "Hello World",
        "public class Main { public static void main(String[] args) { System.out.println(\"hello\"); } }",
        "",
    ),
    (
        "JAVA",
        "Collections + Stdin",
        (
            "import java.util.*;\n"
            "public class Main {\n"
            "  public static void main(String[] args) {\n"
            "    Scanner sc = new Scanner(System.in);\n"
            "    List<Integer> list = new ArrayList<>();\n"
            "    for (int i = 0; i < 10000; i++) list.add(i);\n"
            "    System.out.println(sc.nextLine() + \":\" + list.size());\n"
            "  }\n"
            "}\n"
        ),
        "ok\n",
    ),
]


def main() -> None:
    if not server._check_docker_available():
        print("ERROR: Docker daemon is not available. Start Docker Desktop first.")
        raise SystemExit(1)

    print(f"Benchmarking with MEMORY_LIMIT={os.environ.get('SANDBOX_MEMORY_LIMIT', server.MEMORY_LIMIT)}, CPU_LIMIT={server.CPU_LIMIT}")
    for lang, label, code, stdin_text in BENCHMARKS:
        timings: list[int] = []
        statuses: list[str] = []
        for _ in range(3):
            t0 = time.monotonic()
            http_status, body = server.execute_in_sandbox(lang, code, stdin_text)
            timings.append(int((time.monotonic() - t0) * 1000))
            statuses.append(f"{http_status}:{body.get('status')}")
        print(f"[{lang}] {label}: statuses={statuses}, min={min(timings)}ms, median={int(statistics.median(timings))}ms, max={max(timings)}ms")


if __name__ == "__main__":
    main()
