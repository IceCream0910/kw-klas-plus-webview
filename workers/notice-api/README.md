# 공지 알림 서버 (notice-api)

광운대학교 전체 공지와 학과·단과대학 공지를 주기적으로 조회해 SQLite에 쌓고, 새 글이 올라오면 FCM 토픽으로 [KLAS+](https://github.com/kw-service/kw-klas-plus) 앱에 푸시 알림을 보내며, 쌓은 공지를 REST API(`/v1/boards`, `/v1/notices`, `/v1/notices/search`, `/health`)로 제공하는 서버입니다. 제목에 키워드가 들어간 새 글을 따로 알리는 키워드 알림도 보내며, 키워드는 `POST /v1/keywords`로 등록합니다.

웹뷰 저장소의 `workers/` 아래에 있지만 Cloudflare Worker가 아닙니다. 국내 VPS에 Docker로 배포하는 Kotlin(JVM) 서버이고 Next.js 빌드와 npm workspace와는 따로 빌드합니다. 아래 명령은 모두 이 폴더(`workers/notice-api`)에서 실행합니다. 2026-12-19에 `lmmh202/kw-klas-plus-notice`에서 커밋 이력과 함께 옮겨 왔습니다.

API 명세는 [`src/main/resources/openapi.yaml`](src/main/resources/openapi.yaml)(OpenAPI 3.1)에 있습니다. `API_DOCS=true`로 실행하면 `/docs`에서 Swagger UI로 볼 수 있습니다.

- 기능 제안: [kw-klas-plus#133](https://github.com/kw-service/kw-klas-plus/issues/133)
- 구조와 설계 결정, 남은 일: [`docs/ARCHITECTURE.md`](docs/ARCHITECTURE.md)
- 작업 규칙: [`AGENTS.md`](AGENTS.md)

## 요구 사항

- JDK 21

## 빌드와 테스트

```sh
./gradlew build           # 컴파일, 포맷 검사, 테스트
./gradlew spotlessApply   # ktlint 포맷 적용
./gradlew test            # 테스트만
./gradlew run             # 로컬 실행
```

포맷 규칙은 `.editorconfig`에 있습니다. Gradle 데몬이 이 파일을 캐시하므로 바꾼 뒤에는 `./gradlew --stop`으로 데몬을 내리고 다시 실행합니다.

## 설정

환경변수로 설정합니다. `DRY_RUN`, `API_DOCS`는 `true`나 `false`가 아니면 시작하지 않습니다.

| 환경변수 | 기본값 |
|---|---|
| `DRY_RUN` | `true` |
| `GOOGLE_APPLICATION_CREDENTIALS` | 없음 (`DRY_RUN=false`일 때 필수) |
| `DISCORD_WEBHOOK_URL` | 없음 |
| `STATE_DIR` | `/data` |
| `BOARDS_FILE` | 이미지 안의 `config/boards.json` |
| `RETENTION` | `365d` |
| `API_PORT` | `8080` |
| `CORS_ORIGINS` | 없음 (쉼표로 구분한 웹뷰 origin) |
| `API_DOCS` | `false` (`true`이면 `/docs`에 Swagger UI) |

게시판별 조회 주기는 `config/boards.json`의 `pollInterval`로 정합니다(기본: 전체 공지 `10m`, 나머지 `60m`, 5분 미만은 거부). 옛 `POLL_INTERVAL` 환경변수가 있으면 시작하지 않습니다.

FCM 서비스 계정 키, Discord webhook URL, 상태 파일은 커밋하지 않습니다.

## 배포 명세

배포 환경(CI/CD, 리버스 프록시, 도메인, 비밀 전달)은 운영하는 쪽에서 정합니다. 이 폴더는 이미지와 아래 실행 명세만 제공합니다.

```sh
docker build -t kw-klas-plus-notice .
docker run -d --name kw-klas-plus-notice -p 8080:8080 -v notice-data:/data kw-klas-plus-notice
```

| 항목 | 내용 |
|---|---|
| 이미지 | `Dockerfile` 하나로 빌드합니다(JRE 21, linux/amd64·arm64). 시간대는 `TZ=Asia/Seoul`로 둡니다 |
| 환경변수 | 위 [설정](#설정) 표. 기본값은 발송하지 않는 `DRY_RUN=true`입니다. 실제 발송에는 `DRY_RUN=false`와 FCM 서비스 계정 키 파일(읽기 전용으로 마운트하고 `GOOGLE_APPLICATION_CREDENTIALS`로 경로 지정)이 필요합니다 |
| 볼륨 | `/data`에 SQLite DB(`notice.db`와 `-wal`·`-shm`)와 `last-run`을 둡니다. 컨테이너는 uid 10001로 실행합니다. 이름 있는 볼륨은 그대로 쓰면 되고, 호스트 디렉터리를 붙이면 uid 10001이 쓸 수 있어야 합니다(또는 `--user`로 바꿈) |
| 포트 | `API_PORT`(기본 `8080`)에서 HTTP로 API를 엽니다. TLS와 외부 공개는 리버스 프록시에서 합니다. 서버에는 요청 제한이 없으므로 `POST /v1/keywords`의 IP별 요청 제한을 프록시에 두고, 이 경로의 요청 본문은 로그에 남기지 않습니다 |
| 상태 확인 | 이미지에 `HEALTHCHECK`가 있습니다(1분마다, 마지막 수집 루프가 45분 넘게 지나면 unhealthy, 시작 유예 15분). 프록시나 모니터링에서는 `GET /health`(200 `ok`, 503 `stale`·`db_error`)를 씁니다 |
| 나가는 요청 | 학교 사이트(`*.kw.ac.kr`, `kwmedia.info`, `kwuarchitecture.com`)에 HTTPS. 국내 IP여야 합니다(`sports`는 해외 IP를 막음). 실제 발송 시 FCM, 설정 시 Discord webhook |
| 자원 | 메모리 약 110MB를 썼습니다(2026-12-13 OCI 배포, 2026-12-16 로컬). 512MB 제한이면 충분합니다 |
| 인스턴스 | **하나만** 띄웁니다. 수집 루프가 DB에 쓰고 발송하므로 여러 개를 띄우면 같은 알림이 여러 번 갑니다 |
| 첫 실행 | 새 DB면 게시판마다 기준선(최근 글)을 알림 없이 저장하고(몇 분), 이어서 backfill로 깊은 페이지를 실행마다 5페이지씩 채웁니다(40분 남짓) |
| 백업 | 컨테이너를 멈춘 뒤 `/data`의 `notice.db`, `notice.db-wal`, `notice.db-shm`을 함께 복사합니다. DB를 잃으면 다음 시작에서 기준선부터 다시 쌓으며, 그 사이 올라온 글은 알림 없이 저장됩니다 |
| 로그 | 표준 출력. 경고와 하루 요약은 `DISCORD_WEBHOOK_URL`이 있으면 Discord로도 보냅니다 |
