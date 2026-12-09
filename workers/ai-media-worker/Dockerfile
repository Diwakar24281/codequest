FROM python:3.11-slim

WORKDIR /app

# Install FFmpeg (open-source media processing for future milestones)
RUN apt-get update && apt-get install -y --no-install-recommends ffmpeg \
    && rm -rf /var/lib/apt/lists/*

COPY requirements.txt .
RUN pip install --no-cache-dir -r requirements.txt

COPY worker.py .

# Run as non-root user
RUN useradd --create-home appuser
USER appuser

CMD ["python", "worker.py"]
