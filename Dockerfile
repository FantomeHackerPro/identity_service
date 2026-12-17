# syntax=docker/dockerfile:1
# ASPEN Identity Service — image de production (ASP-ID-INC-20-025..027, WP-ID-076).
# Build : docker build -t aspen-identity-service:<tag> .
# Images de base épinglées par digest (versions figées, INC-20-026) — renouvellement
# documenté dans docs/VULNERABILITY_EXCEPTIONS.md (revue trimestrielle).

# ---------- Stage 1 : build Maven ----------
FROM maven:3.9-eclipse-temurin-25@sha256:93b8a14ea2f412782e4e842651273b4d903e35cc496284f178fbbe2d67d00976 AS build
WORKDIR /build
COPY pom.xml .
RUN mvn -B -q dependency:go-offline || true
COPY src ./src
# Tests exécutés par la CI (mvnw verify) — le package dans l'image reste rapide.
RUN mvn -B -Dmaven.test.skip=true package

# ---------- Stage 2 : runtime minimal non-root ----------
FROM eclipse-temurin:25-jre-noble@sha256:4d4dcd22a86e89648ddee73ca484ae307df38d26c33a7475fe0b0458d2da2c0e AS runtime
ARG APP_VERSION=dev

RUN groupadd --system --gid 10001 aspen \
 && useradd --system --uid 10001 --gid aspen --home-dir /app --shell /usr/sbin/nologin aspen \
 && mkdir -p /app && chown aspen:aspen /app

WORKDIR /app
COPY --from=build --chown=aspen:aspen /build/target/identity-service-*.jar app.jar

ENV APP_VERSION=${APP_VERSION} \
    JAVA_TOOL_OPTIONS="-XX:MaxRAMPercentage=75.0 -XX:+UseContainerSupport -Djava.security.egd=file:/dev/./urandom"

USER aspen
EXPOSE 8080

# Sonde de vivacité applicative (probe Kubernetes/Docker) — bash /dev/tcp, aucune
# dépendance supplémentaire dans l'image.
HEALTHCHECK --interval=30s --timeout=5s --start-period=90s --retries=3 \
  CMD bash -c 'exec 3<>/dev/tcp/127.0.0.1/8080 && printf "GET /actuator/health/liveness HTTP/1.0\r\nHost: localhost\r\n\r\n" >&3 && grep -q "200" <&3' || exit 1

# Forme exec : java est PID 1 → SIGTERM propagé pour l'arrêt gracieux (INC-20-030).
ENTRYPOINT ["java", "-jar", "/app/app.jar"]
