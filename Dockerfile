# Stage 1: build the React + Vite frontend (including pinned local Tesseract OCR assets)
FROM node:24-slim AS web-build
WORKDIR /web
COPY web/package.json web/package-lock.json ./
RUN npm ci --no-audit --no-fund
COPY web/ ./
RUN npm run build

# Stage 2: package the Spring Boot jar with web/dist bundled under static/
FROM eclipse-temurin:25-jdk AS java-build
WORKDIR /build
COPY .mvn .mvn
COPY mvnw pom.xml ./
RUN chmod +x mvnw && ./mvnw -B -DskipTests dependency:resolve
COPY src src
COPY --from=web-build /web/dist src/main/resources/static
RUN ./mvnw -B -DskipTests package \
    && find target -maxdepth 1 -name '*.jar' ! -name '*.original' -exec cp {} /build/app.jar \;

# Stage 3: minimal Java 25 runtime tuned for Render's 512 MB Free tier
FROM eclipse-temurin:25-jre
RUN groupadd --system kaaj && useradd --system --gid kaaj --home-dir /app kaaj
WORKDIR /app
COPY --from=java-build --chown=kaaj:kaaj /build/app.jar /app/app.jar
USER kaaj

ENV SPRING_PROFILES_ACTIVE=prod
ENV TZ=Asia/Dhaka
# SerialGC + capped heap/metaspace keep JVM RSS safely under Render Free's 512 MB limit.
# Override JAVA_TOOL_OPTIONS in Render's Environment tab if upgrading to a larger instance.
ENV JAVA_TOOL_OPTIONS="-XX:MaxRAMPercentage=60.0 -XX:InitialRAMPercentage=25.0 -XX:MaxMetaspaceSize=160m -Xss256k -XX:+UseSerialGC"

EXPOSE 10000
ENTRYPOINT ["java", "-jar", "/app/app.jar"]
