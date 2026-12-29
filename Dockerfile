# Multi-stage build for Smart Exam Seat Finder
FROM maven:3.9-eclipse-temurin-21 AS builder
WORKDIR /app

COPY backend/pom.xml backend/pom.xml
COPY backend/src backend/src
COPY frontend frontend

RUN mvn -f backend/pom.xml -DskipTests clean package

FROM eclipse-temurin:21-jre-jammy
WORKDIR /app

# Install Tesseract OCR and English traineddata for image/scanned PDF processing
RUN apt-get update && apt-get install -y --no-install-recommends \
    tesseract-ocr \
    tesseract-ocr-eng \
    libtesseract-dev \
    && rm -rf /var/lib/apt/lists/*

ENV TESSDATA_PREFIX=/usr/share/tesseract-ocr/5/tessdata \
    UPLOAD_STORAGE_DIR=/app/data/uploads \
    SERVER_PORT=8080

RUN useradd -r -s /bin/false appuser \
    && mkdir -p /app/data/uploads/pdfs /app/data/uploads/batches \
    && chown -R appuser:appuser /app

COPY --from=builder --chown=appuser:appuser /app/backend/target/smart-exam-seat-finder-*.jar app.jar
USER appuser

EXPOSE 8080
# Container-tuned JVM limits for 512 MB free-tier hosts (e.g., Render) + PORT/SERVER_PORT support
ENTRYPOINT ["sh", "-c", "exec java -Xmx350m -Xss256k -XX:+UseContainerSupport -Dpdfbox.fontcache=/tmp -Dserver.port=${PORT:-${SERVER_PORT:-8080}} -jar /app/app.jar"]
