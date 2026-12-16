FROM eclipse-temurin:21-jdk-alpine AS builder
WORKDIR /workspace

COPY gradlew settings.gradle.kts build.gradle.kts gradle.properties ./
COPY gradle ./gradle
COPY shared/common-java ./shared/common-java
COPY shared/protobuf ./shared/protobuf
COPY services/navigation-service ./services/navigation-service

RUN chmod +x gradlew && ./gradlew :services:navigation-service:bootJar --no-daemon

FROM eclipse-temurin:21-jre-alpine
WORKDIR /app

RUN addgroup -S locator && adduser -S locator -G locator
USER locator

COPY --from=builder /workspace/services/navigation-service/build/libs/*.jar app.jar

ENV JAVA_TOOL_OPTIONS="-Xms128m -Xmx512m"
EXPOSE 8088

HEALTHCHECK --interval=15s --timeout=5s --retries=5 --start-period=25s \
  CMD wget -qO- http://127.0.0.1:8088/actuator/health >/dev/null || exit 1

ENTRYPOINT ["java", "-jar", "/app/app.jar"]
