# kw-klas-plus-notice

광운대학교 전체 공지와 학과·단과대학 공지를 주기적으로 조회하고, 새 글이 올라오면 FCM 토픽으로 [KLAS+](https://github.com/IceCream0910/kw-klas-plus) 앱에 푸시 알림을 보내는 서버입니다.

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
| `POLL_INTERVAL` | `15m` |
| `BOARDS_FILE` | 이미지 안의 `config/boards.json` |
| `QUIET_HOURS` | `true` (KST 00~08시에 찾은 글은 08시 이후 발송) |

FCM 서비스 계정 키, Discord webhook URL, 상태 파일은 커밋하지 않습니다.
