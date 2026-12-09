FROM python:3.11-slim

# Trusted sandbox orchestrator: only component with Docker CLI / socket access.
# Never executes untrusted student code inside this container.
RUN apt-get update && apt-get install -y --no-install-recommends docker.io \
    && rm -rf /var/lib/apt/lists/*

WORKDIR /sandbox
COPY server.py .

EXPOSE 9000

CMD ["python3", "server.py"]
