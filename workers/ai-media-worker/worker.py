"""
CodeQuest Async AI & Media Worker (Milestone 1 Skeleton).
In Milestone 5, this worker will poll queued jobs from the backend,
run yt-dlp / faster-whisper / Piper TTS / FFmpeg, and upload outputs to object storage.
"""
import os
import time

POLL_INTERVAL_SECONDS = int(os.getenv("WORKER_POLL_INTERVAL", "10"))
BACKEND_URL = os.getenv("BACKEND_INTERNAL_URL", "http://backend:8080")


def main() -> None:
    print(f"[ai-media-worker] Initialized. Target backend: {BACKEND_URL}")
    while True:
        # Milestone 5 will implement job claiming and media processing here.
        time.sleep(POLL_INTERVAL_SECONDS)


if __name__ == "__main__":
    main()
