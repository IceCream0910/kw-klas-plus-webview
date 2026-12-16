# syntax=docker/dockerfile:1
# 서버(OCI A1, linux/arm64)의 self-hosted runner가 직접 빌드합니다. 테스트는 CI에서 돌립니다.
FROM eclipse-temurin:21-jdk-noble AS build
WORKDIR /src
COPY gradlew settings.gradle.kts build.gradle.kts gradle.properties ./
COPY gradle ./gradle
RUN --mount=type=cache,target=/root/.gradle ./gradlew --no-daemon dependencies -q > /dev/null
COPY config ./config
COPY src ./src
RUN --mount=type=cache,target=/root/.gradle ./gradlew --no-daemon installDist -x test

# JRE 전체를 씁니다. 영어산업학과의 CP949(x-windows-949)는 jdk.charsets 모듈에 있습니다.
FROM eclipse-temurin:21-jre-noble
COPY --from=build /src/build/install/kw-klas-plus-notice /app
COPY deploy/healthcheck.sh /app/healthcheck.sh
ENV TZ=Asia/Seoul \
    STATE_DIR=/data
EXPOSE 8080
USER 10001
ENTRYPOINT ["/app/bin/kw-klas-plus-notice"]
