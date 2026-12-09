FROM eclipse-temurin:17-jdk-jammy

# Minimal untrusted execution runtime: Python 3 + OpenJDK 17 only.
# Runs as unprivileged user 65534:65534 with --network=none and --read-only at runtime.
RUN apt-get update && apt-get install -y --no-install-recommends python3 \
    && rm -rf /var/lib/apt/lists/*

WORKDIR /tmp
USER 65534:65534
