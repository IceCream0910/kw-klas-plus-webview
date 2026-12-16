# syntax=docker/dockerfile:1
# 배포 환경에 묶이지 않는 이미지입니다(linux/amd64·arm64). 테스트는 CI에서 돌립니다.
# 실행 명세(환경변수, /data 볼륨, 포트, healthcheck)는 README의 「배포 명세」를 봅니다.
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
COPY docker/healthcheck.sh /app/healthcheck.sh
ENV TZ=Asia/Seoul \
    STATE_DIR=/data
EXPOSE 8080
# 이름 있는 볼륨은 이미지의 /data 소유자를 물려받습니다. 호스트 디렉터리를 붙이면 그 디렉터리를 uid 10001이 쓸 수 있어야 하고,
# 다른 uid로 실행하려면 docker run --user나 compose의 user로 바꿉니다.
RUN mkdir /data && chown 10001:10001 /data
USER 10001
# 수집 루프가 1분마다 남기는 last-run이 45분 넘게 지나면 unhealthy입니다. 첫 실행은 기준선을 잡느라 몇 분 걸립니다.
HEALTHCHECK --interval=1m --timeout=5s --start-period=15m --retries=3 CMD ["/app/healthcheck.sh"]
ENTRYPOINT ["/app/bin/kw-klas-plus-notice"]
