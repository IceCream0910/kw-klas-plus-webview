# kw-klas-plus-notice

광운대학교 전체 공지와 학과·단과대학 공지를 주기적으로 조회해 SQLite에 쌓고, 새 글이 올라오면 FCM 토픽으로 [KLAS+](https://github.com/IceCream0910/kw-klas-plus) 앱에 푸시 알림을 보내며, 쌓은 공지를 읽기 전용 REST API(`/v1/boards`, `/v1/notices`, `/v1/notices/search`, `/health`)로 제공하는 서버입니다.

API 명세는 [`src/main/resources/openapi.yaml`](src/main/resources/openapi.yaml)(OpenAPI 3.1)에 있습니다. `API_DOCS=true`로 실행하면 `/docs`에서 Swagger UI로 볼 수 있습니다.

- 기능 제안: [IceCream0910/kw-klas-plus#133](https://github.com/IceCream0910/kw-klas-plus/issues/133)
- 설계와 결정: [`PLAN.md`](PLAN.md)
- 작업 규칙: [`AGENTS.md`](AGENTS.md)

## 요구 사항

- JDK 21

## 빌드와 테스트

```sh
./gradlew build    # 컴파일과 테스트
./gradlew test     # 테스트만
./gradlew run      # 로컬 실행
```

## 설정

환경변수로 설정합니다. 자세한 내용은 [`PLAN.md`의 설정](PLAN.md#설정)을 봅니다.

| 환경변수 | 기본값 |
|---|---|
| `DRY_RUN` | `true` |
| `GOOGLE_APPLICATION_CREDENTIALS` | 없음 (`DRY_RUN=false`일 때 필수) |
| `DISCORD_WEBHOOK_URL` | 없음 |
| `STATE_DIR` | `/data` |
| `BOARDS_FILE` | 이미지 안의 `config/boards.json` |
| `QUIET_HOURS` | `false` (`true`이면 KST 00~08시에 찾은 글은 08시 이후 발송) |
| `RETENTION` | `365d` |
| `API_PORT` | `8080` |
| `CORS_ORIGINS` | 없음 (쉼표로 구분한 웹뷰 origin) |
| `API_DOCS` | `false` (`true`이면 `/docs`에 Swagger UI) |

게시판별 조회 주기는 `config/boards.json`의 `pollInterval`로 정합니다(기본: 전체 공지 `10m`, 나머지 `60m`, 5분 미만은 거부). 옛 `POLL_INTERVAL` 환경변수가 있으면 시작하지 않습니다.

FCM 서비스 계정 키, Discord webhook URL, 상태 파일은 커밋하지 않습니다.

## 배포

main에 push한 뒤 CI가 성공하면 서버의 self-hosted runner가 이미지를 빌드하고 Dockge stack `/opt/stacks/kw-klas-plus-notice`를 갱신합니다(`.github/workflows/deploy.yml`, `deploy/`). 받는 요청이 없어서 포트와 DNS는 없습니다.

- 비밀은 서버의 `/opt/stacks/kw-klas-plus-notice/secrets.env`(권한 600)에 둡니다. 예: `DISCORD_WEBHOOK_URL=...`
- 상태는 같은 디렉터리의 `data/`에 있습니다(SQLite DB `notice.db`, `last-run`).
- 롤백: `deploy` 워크플로를 `tag` 입력으로 실행하거나 서버에서 `./deploy/deploy.sh <이전 태그>`를 실행합니다.
- 로그: `docker logs -t kw-klas-plus-notice`
