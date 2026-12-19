# kw-klas-plus-notice 계획

광운대학교 전체 공지와 학과·단과대학 공지를 주기적으로 수집해 DB에 쌓고, 새 글과 수정된 글을 FCM 토픽으로 KLAS+ 앱에 알리며, 쌓은 공지를 KLAS+ 피드·공지 목록·검색에 API로 제공하는 서버입니다.

- 기능 제안 이슈: [IceCream0910/kw-klas-plus#133](https://github.com/IceCream0910/kw-klas-plus/issues/133)
- 앱: [IceCream0910/kw-klas-plus](https://github.com/IceCream0910/kw-klas-plus), 웹: [IceCream0910/kw-klas-plus-webview](https://github.com/IceCream0910/kw-klas-plus-webview)

이 문서에서 **(제안)**으로 표시한 것은 아직 메인테이너와 합의하지 않은 설계입니다. 표시가 없는 결정은 #133의 메인테이너 답변([2026-12-14](https://github.com/IceCream0910/kw-klas-plus/issues/133#issuecomment-7692665154), [2026-12-15](https://github.com/IceCream0910/kw-klas-plus/issues/133#issuecomment-7722870047), [2026-12-16](https://github.com/IceCream0910/kw-klas-plus/issues/133#issuecomment-7758074813))을 따릅니다. 남은 결정은 [정할 것](#정할-것)에 있습니다.

## 목표와 범위

- **수집**: 전체 공지와 학과·단과대학 게시판 27곳을 게시판별 주기로 조회해 공지 목록을 DB에 쌓습니다(아래 [게시판 목록](#게시판-목록)).
- **알림**: 새 글은 FCM 토픽으로 보냅니다. 전체 공지의 수정된 글은 수정 알림 토픽으로 따로 보내서 사용자가 골라 구독합니다. 알림은 글 하나에 하나씩 보내고, 여러 알림을 묶어 보이는 것은 OS 알림 그룹에 맡깁니다(2026-12-16 결정).
- **조회 API**: 피드 카드, KLAS+ 자체 공지 목록 페이지(학교·학과·단과대 통합), 게시판 목록, 검색에 쓸 REST API를 제공합니다. 쓰기는 키워드 등록 하나뿐입니다. 웹뷰 백엔드(`pages/api/crawler/kwNotice.js`)가 학교 사이트를 따로 크롤링하는 중복을 없앱니다.
- **키워드 알림**: 제목에 사용자가 고른 키워드(예: `수강신청`)가 들어간 글만 받는 알림을 이번 범위에 넣습니다(2026-12-16 결정, [#133](https://github.com/IceCream0910/kw-klas-plus/issues/133) yjyoon-dev 님 제안). 사용자가 키워드를 직접 입력하고, 서버는 키워드 문자열만 저장합니다(2026-12-17 결정, 아래 [키워드 알림](#키워드-알림)).
- 서버는 사용자 정보를 저장하지 않습니다. 구독 관리는 FCM 토픽에 맡깁니다. API에는 로그인이 없습니다.
- 배포 환경(CI/CD, 리버스 프록시, 도메인, 컨테이너 네트워크)은 메인테이너가 VPS에 배포하면서 정합니다. 이 저장소는 특정 배포 환경에 묶이지 않게 `Dockerfile`과 환경변수·설정 명세까지만 제공합니다(2026-12-16 결정).

범위에 넣지 않는 것:
- 공지 본문과 첨부파일 수집. 목록 페이지에 있는 정보만 저장하므로 검색도 제목·작성 부서만 합니다.
- 사용자별 설정 저장, 로그인
- 게시판이 없는 학과(9곳)

스포츠융합과학과(`sports`)는 OCI 오사카 서버에서 해외 IP 차단으로 뺐지만, 운영 서버가 국내 VPS로 바뀌므로 다시 포함합니다(2026-12-15 결정, 아래 [스포츠융합과학과](#스포츠융합과학과)).

## 구조

**(제안)** 프로세스 하나 안에 수집 루프와 API 서버를 함께 둡니다. 쓰기는 수집 루프만 하고 API는 읽기만 하므로, SQLite WAL 모드로 동시에 읽고 쓸 수 있습니다. 컨테이너를 둘로 나누면 DB 파일을 공유해야 해서 오히려 복잡해집니다.

```
[국내 VPS: kw-klas-plus-notice 컨테이너, TZ=Asia/Seoul]
  수집 루프 ── 게시판별 주기가 된 게시판만 차례로 조회 (봇 UA)
     └ 파싱 → DB의 공지와 비교
          ├ 없던 글 → 새 글 이벤트 (작성일 가드)
          └ 수정일이 바뀐 글 → 수정 이벤트
               └ 한 트랜잭션으로 notices·outbox에 기록
                    └ outbox 발송(글마다 1건) ── 토픽 notice-<boardId> / notice-kw-<category>[-updated]
                                       ├ FCM ── Android
                                       └ APNs ── iOS
  API 서버(Ktor Server) ── GET /v1/boards, /v1/notices, /v1/notices/search, POST /v1/keywords
     └ 웹뷰(피드 카드, 공지 목록 페이지, 검색)
  SQLite (/data/notice.db, WAL)
[앱] Native 공지 알림 설정 화면에서 토픽 구독/해제와 키워드 등록을 수행(웹뷰 설정에는 진입점만)
```

```
src/main/kotlin/
├─ Main.kt              설정 읽기 → DB 열기·마이그레이션 → 수집 루프와 API 서버 시작
├─ board/               (기존) Board, BoardConfig, Notice, 파서, 페이지 주소
│  └─ Notice.kt         + author, modifiedAt, hasAttachment, views (게시판이 주지 않으면 null)
├─ fetch/               (기존) Fetcher, Pacing, Sleeper
├─ collect/             (detect/를 바꿈)
│  ├─ Schedule.kt       게시판별 다음 조회 시각, aicon 묶음
│  ├─ PageWalker.kt     페이지 넘김(수정일 순 게시판 처리)
│  ├─ ChangeDetector.kt DB의 공지와 비교해 새 글·수정 이벤트 판정(수정은 전체 공지만), 작성일 가드
│  ├─ Overlap.kt        aicon 겹침 제외
│  └─ Backfill.kt       목록 제공용 초기 적재
├─ db/
│  ├─ Database.kt       연결, WAL, 마이그레이션(PRAGMA user_version), 쓰기 직렬화
│  ├─ Migrations.kt     스키마 버전별 SQL(앞으로만)
│  ├─ NoticeRepository.kt   공지 upsert·조회·커서·검색·보관 정리·게시판별 제공 필드
│  ├─ BoardStateRepository.kt  수집 상태, backoff
│  ├─ OutboxRepository.kt   발송 대기열
│  └─ StatsRepository.kt    하루 통계, meta(마지막 요약·정리 날짜)
├─ api/
│  ├─ Routes.kt         Ktor Server 라우트
│  └─ Dto.kt            API 응답 모델(계약)
├─ run/
│  ├─ CollectRunner.kt  조회 → 판정 → 기록 → 발송 → 정리 → 하루 요약
│  └─ LastRunFile.kt    healthcheck·`/health`용 마지막 실행 시각
├─ push/                (기존) PushSender, MessageBuilder, TitleCleaner, QuietHours
├─ alert/Alerter.kt     (기존) Discord 경고, 하루 요약
└─ time/                (기존) Clock, NoticeDates
config/boards.json      게시판 설정 (+ 게시판별 조회 주기)
```

`state/`(JSON 상태 파일)와 `SeenIds`는 DB로 옮기며 없앴습니다(M4). 본 ID 집합의 역할은 `notices` 테이블이 맡습니다.

## 스택

| 역할 | 선택 | 비고 |
|---|---|---|
| 언어/런타임 | Kotlin 2.4.0, JDK 21 toolchain | kw-klas-plus 버전 카탈로그와 맞춤 |
| HTTP 클라이언트 | Ktor Client 3.5.0, Java 엔진 | 기존과 같음 |
| API 서버 | Ktor Server 3.5.0, Netty 또는 CIO 엔진, ContentNegotiation(kotlinx.serialization) | 메인테이너 제안. 클라이언트와 같은 Ktor 버전 |
| DB | SQLite, `org.xerial:sqlite-jdbc` **(제안)** | 파일 하나, 별도 DB 서버 없음. 테스트는 임시 파일 DB로 실제 SQL을 실행 |
| DB 접근 | JDBC와 작은 Repository 계층 **(제안)** | 테이블이 3~4개라 ORM(Exposed 등) 없이 SQL을 직접 씁니다. 커지면 다시 검토 |
| 검색 | SQL `LIKE` | 제목·작성 부서 검색. 예상 데이터 규모에서는 FTS5·trigram 토크나이저가 과하고, trigram은 세 글자 미만 검색어를 따로 처리해야 합니다. 성능 문제가 생기면 다시 검토합니다(2026-12-16 결정) |
| HTML 파싱 | Jsoup | 기존과 같음 |
| 직렬화 | kotlinx.serialization | `boards.json`, API 응답 |
| 푸시 | Firebase Admin SDK (Java) | 기존과 같음 |
| 테스트 | kotlin-test, 저장한 HTML fixture, Ktor `testApplication` | |
| 빌드 | Gradle (Kotlin DSL) | |
| 포맷 | Spotless 8.12.0 + ktlint 1.8.0 (`intellij_idea`, 140자) | 규칙은 `.editorconfig`. `check`에 `spotlessCheck`가 걸려 있어 CI에서 포맷이 어긋나면 실패합니다(2026-12-18 결정) |

조사 기준(2026-12-13): `english`를 제외한 게시판은 UTF-8입니다. `english`는 `<meta charset=utf-8>`을 선언하지만 실제로는 CP949로 보내므로 `boards.json`에 `"charset": "x-windows-949"`를 둡니다. 그래서 `Fetcher`는 HTTP 헤더나 `<meta>`가 아니라 게시판 설정의 `charset`으로 디코딩하고, 파서는 디코딩된 문자열을 받습니다. `archi`, `elcomm`은 게시판 표 밖의 주석·메뉴에만 CP949 바이트가 섞여 있어 UTF-8로 읽습니다. `chemng`을 제외한 게시판은 인증서 체인이 정상입니다. 컨테이너 JRE를 jlink로 줄일 때는 `x-windows-949`가 들어 있는 `jdk.charsets` 모듈을 넣습니다.

## 설정

| 환경변수 | 내용 | 기본값 |
|---|---|---|
| `DRY_RUN` | `true`이면 발송하지 않고 로그만 남깁니다 | `true` |
| `GOOGLE_APPLICATION_CREDENTIALS` | FCM 서비스 계정 키 파일 경로 | 없음 (`DRY_RUN=false`일 때 필수) |
| `DISCORD_WEBHOOK_URL` | 경고·요약 webhook | 없음 (없으면 로그만) |
| `STATE_DIR` | DB 파일(`notice.db`), 마지막 실행 시각 파일 위치 | `/data` |
| `BOARDS_FILE` | 게시판 설정 파일 | 이미지 안의 `config/boards.json` |
| `QUIET_HOURS` | `true`이면 KST 00~08시에 찾은 글을 08시 이후에 보냅니다 | `false` (2026-12-15 결정) |
| `API_PORT` | API 서버 포트 **(제안)** | `8080` |
| `CORS_ORIGINS` | API를 부를 수 있는 웹뷰 origin 목록(쉼표 구분) **(제안)** | 없음 (없으면 CORS 헤더를 두지 않음) |
| `RETENTION` | 공지 보관 기간 | `365d` (2026-12-16 결정) |
| `API_DOCS` | `true`이면 `/docs`에 Swagger UI와 명세 파일(`/docs/openapi.yaml`)을 엽니다 | `false` |

이 표가 배포에 넘기는 환경변수 명세입니다. 배포하는 쪽은 `Dockerfile`로 이미지를 만들고, 이 환경변수와 `/data` 볼륨, `API_PORT`만 맞추면 됩니다.

`POLL_INTERVAL`(전체 15분)은 게시판별 주기(`boards.json`의 `pollInterval`, 예: `"30m"`)로 바꿨습니다(M5). 옛 설정이 남아 조용히 무시되지 않도록 `POLL_INTERVAL`이 있으면 시작하지 않습니다. 학교 서버 보호를 위해 5분 미만은 거부하는 규칙은 그대로 둡니다. `DRY_RUN`, `QUIET_HOURS`, `API_DOCS`는 `true`·`false`가 아니면 시작하지 않습니다.

## 동작 규칙

### 조회
- **게시판별 주기**: 게시판마다 다음 조회 시각을 DB에 두고, 수집 루프는 1분마다 깨어나 시각이 된 게시판만 차례로 조회합니다. 값(2026-12-16 결정):

  | 대상 | 주기 | 하루 실행 수 |
  |---|---|---|
  | 전체 공지 `kw` | 10분 | 144 |
  | 학과·단과대 26곳 | 60분 | 24 |
  | 미디어커뮤니케이션학부 `kwmedia`(사이트맵) | 60분 | 24 |

  15분 일괄 조회(하루 약 2,900건)에서 하루 약 1,100~1,300건으로 줄어듭니다(`kw` 실행마다 2~3페이지, 학과 실행마다 대개 1페이지, `kwmedia` 실행마다 사이트맵 2건으로 어림). 학과·단과대는 학교 전체 공지보다 게시 주기가 훨씬 느리다는 메인테이너 의견에 따른 값입니다. 운영하면서 공지 등록 빈도와 요청량을 보고 메인테이너가 조정합니다.
  - 다음 조회 시각은 그 실행의 시작 시각에 주기를 더한 값입니다. 1분마다 깨어나므로 실제 간격은 주기보다 1~2분 길 수 있습니다.
  - 시각이 된 게시판도 남은 backfill도 없으면 학교 사이트를 부르지 않고 `last-run`만 남깁니다.
  - 조회 순서는 전체 공지, 학과, 단과대 순이고 같은 종류는 `boards.json` 순서입니다.
- **aicon 묶음**: aicon을 조회하는 실행에서는 학과 게시판 4곳(`ce`, `cs`, `ic`, `cni`)을 항상 먼저 조회합니다. 학과 게시판이 같은 실행에서 글을 먼저 기록해야 aicon 목록에 섞인 학과 글을 거를 수 있기 때문입니다.
  - 다섯 곳은 같은 주기(60분)라 평소에는 다음 조회 시각이 같이 움직입니다. `boards.json` 검증에서 `excludeIdsFrom`으로 묶인 게시판의 주기가 다르면 거부합니다.
  - 학과 게시판의 backfill 실패 등으로 시각이 어긋나 aicon만 조회 시각이 된 경우에는, 아직 시각이 안 된 학과 게시판도 그 실행에서 먼저 조회합니다.
  - 학과 게시판이 연속 실패로 backoff 중이면 앞당기지 않고, 그 실행에서는 aicon도 미룹니다. 학과 게시판이 다시 성공한 뒤 함께 조회합니다.
  - 2026-12-19 고침: 미룰 때 aicon의 다음 조회 시각을 실패한 학과 게시판의 다음 조회 시각으로 옮기고, 미룬 것을 aicon의 연속 실패로 셉니다. 이전에는 aicon 상태를 바꾸지 않아 학과 게시판이 계속 실패하면 aicon이 매분 조회 시각이 된 채로 지터만 기다리고, 조회되지 않는다는 경고도 하루 요약 항목도 없었습니다. 이제 3번 연속 미루면 한 번 경고하고, 하루 요약의 실패 게시판에도 나옵니다.
- 같은 호스트에 동시 요청을 보내지 않습니다. 요청마다 1~3초 무작위 지연, 시각이 된 게시판 묶음의 시작에 0~60초 지터를 둡니다.
- 요청 타임아웃 20초, 재시도 2회(5xx와 네트워크 오류만). 연속 실패한 게시판은 그 게시판의 주기를 기준으로 2배씩 늘립니다(최대 2시간, 60분 주기 게시판은 최대 4시간 **(제안)**). 성공하면 되돌립니다. backoff도 다음 조회 시각(`next_poll_at`)으로 다룹니다.
- User-Agent: `KLASPlusNoticeBot/1.0`. URL을 함께 적는 것이 관례지만 우선 이름과 버전만 씁니다(2026-12-16 결정).
- 주소는 HTTPS와 포트 없는 주소를 씁니다.

### 페이지 넘김
- 페이지 파라미터(2026-12-13, 2페이지가 다른 글을 돌려주는 것을 확인):

  | 유형 | 파라미터 |
  |---|---|
  | 전체 공지 | `tpage=N` (2페이지부터는 고정 공지가 다시 나오지 않음) |
  | A | `CURRENT_PAGE=N` |
  | B | `page=N&site_type=n` |
  | aicon | `page=N&site_type=` |
  | B' (`chemng`) | `page=N` |
  | 화학과 | `page=N` |
  | 건축학과 RSS, 미디어커뮤니케이션학부 사이트맵 | 페이지 없음 |

  1페이지는 파라미터 없이 게시판 주소를 씁니다. B 유형은 `site_type=n`만 붙입니다.
- **작성 순 게시판**(전체 공지를 뺀 게시판): 지금처럼 고정 공지를 뺀 **이미 아는 일반 글이 나오면 멈추고, 최대 3페이지**까지 봅니다. 새 글은 항상 위에 쌓이므로 이 규칙으로 충분합니다.
- **수정일 순 게시판**(전체 공지 `kw`): 일반 글이 수정일 순으로 정렬됩니다(fixture 1·2페이지 일반 글 20건 확인: `2026-11-13` 작성 글이 수정일 `2026-12-10`으로 3번째에 있음). 그래서 이미 아는 글이 위에 있어도 그 아래에 새 글이 있을 수 있습니다. 예를 들어 새 글 X를 올린 뒤 옛 글 10건이 수정되면 1페이지가 모두 아는 글이 되고 X는 2페이지로 밀려, 지금 규칙으로는 놓칩니다(메인테이너 지적). **(제안)** 멈춤 기준을 "**아는 글이면서 DB의 수정일과 목록의 수정일이 같은 일반 글**"로 바꿉니다. 수정되어 올라온 글은 멈춤 기준이 되지 않으므로 그 아래 새 글까지 읽습니다. 최대 페이지는 5로 늘립니다.
  - 2026-12-18 고침: 수정일이 날짜 단위라 같은 날짜 안의 순서를 믿을 수 없습니다. 오늘 이미 본 글이 1페이지에 있고 같은 날짜의 새 글이 2페이지로 밀리면, 그 글 하나만 보고 멈춰 새 글을 놓쳤습니다. 그래서 **페이지의 일반 글이 모두** 아는 글이면서 수정일도 같을 때만 멈춥니다. 새 글이 늘 위에 오는 ID 순 게시판은 아는 일반 글이 하나라도 있으면 멈추는 규칙을 그대로 씁니다.
- **기준선**(DB에 그 게시판의 글이 없을 때)은 최대 페이지까지 모두 읽습니다.

### 초기 적재 (backfill)
알림용 증분 수집은 최근 몇 페이지만 보므로, 목록 API에 충분한 글을 채우려면 처음에 더 깊게 읽어야 합니다(메인테이너 지적: 카테고리별로 충분한 글 확보).

- 게시판을 처음 수집할 때(기준선) 증분 수집과 별도로 backfill을 한 번 돌립니다. 깊이는 2026-12-16에 정했고, 운영하며 조정합니다.
  - 전체 공지: 카테고리별 목록(`srCategoryId=0~10`)을 각각 최대 5페이지 읽습니다(55회). "전체" 목록만 깊게 읽으면 글이 적은 카테고리(병무, 국제교류)가 충분히 채워지지 않습니다.
  - 학과·단과대: 최대 5페이지 읽습니다(약 130회). 페이지가 없는 건축학과 RSS와 미디어커뮤니케이션학부 사이트맵은 한 번 읽은 것이 전부입니다.
- backfill은 알림을 만들지 않고, 요청 사이 지연과 지터를 그대로 지킵니다. 실행(1분)마다 최대 5페이지씩 나눠 읽습니다 **(제안)**. 28곳 기준 약 185페이지라 40분 남짓 걸립니다.
- backfill 진행 상황(다음에 읽을 카테고리·페이지)은 게시판별로 `boards.backfill_cursor`에 기록해 중간에 멈춰도 이어서 합니다. 빈 페이지가 나오면 그 카테고리(학과는 그 게시판)의 남은 페이지를 건너뜁니다.
- **backfill은 DB에 없고 작성일이 3일 넘게 지난 글만 저장합니다.** 최근 글이나 이미 아는 글을 backfill이 먼저 저장하면 증분 수집이 그 글을 아는 글로 보아 새 글·수정 알림을 놓치기 때문입니다(누락 불허 원칙). 그런 글은 증분 수집이 판정합니다.
- 조회에 실패하면 증분 수집과 같은 연속 실패·backoff로 기록하고, 그 게시판의 backfill은 증분 수집이 다시 성공할 때까지 쉽니다.
- aicon은 학과 게시판 4곳의 backfill이 끝난 뒤에 합니다. 학과 글을 먼저 쌓아야 aicon 목록의 학과 글을 거를 수 있습니다.
- 전체 공지 카테고리 목록 주소는 `?tpage=N&srCategoryId=X`입니다(1페이지는 `tpage` 없음). 학교 사이트의 페이지 링크가 이 두 파라미터를 함께 쓰는 것을 fixture에서 확인했고, 실제 응답은 M7 dry-run에서 확인합니다.

### 판정 (새 글·수정)
- **새 글**: DB에 없는(`board_id`, `notice_id`) 글입니다. ID는 문자열입니다(미디어커뮤니케이션학부는 상세 주소, 건축학과 RSS는 guid).
- **수정**: 전체 공지 `kw`에서 DB에 있는 글의 **수정일이 바뀐** 경우만 수정 이벤트를 만듭니다. 목록에 수정일이 있는 게시판이 전체 공지뿐이기 때문입니다(아래 [게시판별 제공 필드](#게시판별-제공-필드), 2026-12-16 결정).
  - 전체 공지는 수정일이 날짜 단위(`YYYY-MM-DD`)라 같은 날 여러 번 고쳐도 수정 이벤트는 그날 한 번입니다.
  - 학과·단과대 게시판에서 제목 등이 바뀌면 DB만 갱신하고 이벤트는 만들지 않습니다. `kwmedia`의 `lastmod`가 바뀐 경우도 같습니다.
  - 전체 공지에서 수정일은 그대로이고 제목만 바뀐 경우도 DB만 갱신합니다. 본문만 바뀐 경우는 목록으로 알 수 없어 감지하지 않습니다.
  - 같은 글의 수정 이벤트가 아직 발송 대기열에 있으면 새로 넣지 않고 합칩니다.
- **작성일 가드**: 새 글이어도 작성일이 3일 넘게 지났으면 보내지 않고 저장만 합니다. 보관 기간이 지나 DB에서 지워진 옛 글이 수정으로 다시 올라오는 경우를 막습니다. 수정 이벤트에는 작성일 가드를 쓰지 않습니다(옛 글의 수정이 바로 알리려는 대상).
- **기준선과 backfill**은 이벤트를 만들지 않습니다.
- **고정 공지**도 판정 대상입니다. 같은 글이 고정 공지와 일반 목록에 함께 나오면 파서가 하나로 합칩니다(기존 규칙).
- **aicon**: 학과 게시판 4곳의 DB에 있는 `no`와 같은 글은 aicon 글로 저장하지 않습니다. 학과 게시판 중 하나라도 이번 묶음에서 실패하면 aicon 조회를 미룹니다.
- **게시판을 설정에서 빼면** 그 게시판의 수집 상태와 발송 대기열 항목을 지웁니다. 이미 쌓인 공지는 보관 기간 동안 남기되 API에는 내보내지 않습니다 **(제안)**.
- 파싱 결과가 0건이면 DB를 바꾸지 않고 경고합니다.
- 파서가 예외를 던지면(날짜 형식이 바뀐 경우 등) 그 게시판만 조회 실패로 기록하고 첫 실패에 경고합니다. backoff도 같습니다(2026-12-19). 이전에는 예외가 실행 전체를 멈춰 뒤 게시판 조회, 발송, `last-run` 기록이 모두 건너뛰어지고, 그 게시판을 매분 다시 요청했습니다.
- 공지 하나를 저장할 때 `notices` 갱신과 `outbox` 기록은 한 트랜잭션입니다. 중복 발송은 허용하고 누락은 허용하지 않는 원칙을 지킵니다.

### 보관 정책
- 보관 기간은 365일입니다(2026-12-16 결정). **(제안)** 목록에서 마지막으로 본 시각(`last_seen_at`)과 작성일이 모두 보관 기간(`RETENTION`)보다 오래된 글을 하루 한 번 지웁니다. 계속 목록에 보이는 오래된 고정 공지는 지워지지 않습니다.
- 지운 글이 다시 목록에 나오면 새 글로 저장하되, 작성일 가드로 알림은 보내지 않습니다.

### 발송
- 새 글 토픽: 학과·단과대 `notice-<boardId>`, 전체 공지 `notice-kw-<category>`(기존과 같음).
- 수정 토픽 **(제안)**: 전체 공지 카테고리 토픽 뒤에 `-updated`를 붙입니다(`notice-kw-academic-updated`). 수정 감지는 전체 공지만 하므로 학과·단과대에는 수정 토픽이 없습니다. 앱은 새 글을 구독한 카테고리의 수정 토픽만 함께 구독합니다(아래 「기본 구독」).
- 단과대 토픽에는 단과대 자체 글만 보냅니다. 학과와 단과대를 함께 구독해도 같은 글이 두 번 가지 않습니다.
- **글마다 발송**(2026-12-16 결정): 이벤트 하나를 알림 하나로 보냅니다. "OOO 외 N건"처럼 묶으면 나머지 제목을 보려고 앱에 들어가야 해서, 앱에 들어가지 않고도 새 공지를 확인한다는 취지가 흐려지기 때문입니다. 여러 알림을 묶어 보이는 것은 OS 알림 그룹(iOS `thread-id`, Android 채널과 OS 자동 묶음)에 맡깁니다.
- **(제안)** 같은 글의 알림이 중복 발송되어도 겹쳐 쌓이지 않게 Android `tag`, iOS `apns-collapse-id`를 글 단위 키(`boardId`와 `noticeId`로 만든 64바이트 이하 해시)와 이벤트로 둡니다.
- 야간 보류는 기본으로 끕니다(`QUIET_HOURS=false`). 켜면 KST 00~08시에 찾은 글을 보류했다가 08시 이후 첫 실행에서 글마다 보냅니다.
- TTL 1일, iOS `apns-expiration` 동일.
- 발송 대기열(`outbox` 테이블)은 알림 하나를 보낼 때마다 그 항목을 지우고 커밋합니다. 일시적 오류는 남겨 다음 실행에서 다시 보내고, 영구 오류는 경고하고 지웁니다(기존 규칙).
  - 인증·설정 오류(HTTP 401·403, `SENDER_ID_MISMATCH`, `THIRD_PARTY_AUTH_ERROR`)는 일시적 오류로 봅니다(2026-12-19). 서비스 계정 키나 APNs 인증서 문제는 모든 발송에 걸리므로, 영구 오류로 보면 고칠 때까지 쌓인 알림을 모두 지워 누락이 생깁니다. 영구 오류는 그 메시지 자체가 잘못된 경우(`INVALID_ARGUMENT`, 그 밖의 4xx)만 남습니다.
- `DRY_RUN=true`이면 발송 대신 로그만 남기고 대기열은 보낸 것처럼 지웁니다.

### 키워드 알림
이번 범위에 넣고, 아래 후보 중 "서버가 키워드 문자열만 저장"하는 방식으로 정했습니다(2026-12-17 결정). 검사 대상은 제목뿐입니다(본문을 수집하지 않음). 게시판 토픽 구조와 payload `v1`은 그대로 둡니다. 후보:

| 방식 | 내용 | 한계 |
|---|---|---|
| 정해 둔 키워드 토픽 | 서버 설정의 키워드 목록과 제목을 맞춰 `notice-keyword-<key>`로도 보냄. 목록은 API로 제공 | 사용자가 키워드를 직접 넣을 수 없음 |
| 서버가 키워드 문자열만 저장 | 앱이 정규화한 키워드의 해시로 토픽(`notice-keyword-<hash>`)을 구독하고, 키워드 문자열만 서버에 등록(기기 토큰·계정 없음). 서버는 등록된 키워드와 제목을 맞춰 그 토픽으로 보냄 | 쓰기 API와 남용 방지(길이·개수·요청 제한)가 필요함. 구독자 수를 알 수 없어 앱이 주기적으로 다시 등록하고 오래 등록되지 않은 키워드를 지워야 함. 등록 뒤의 글부터만 알림 |
| 기기에서 거르기 | 게시판 토픽을 구독하고 앱이 제목을 보고 표시 여부를 정함 | Android는 data-only 메시지로 바꿔야 하고, 표시하지 않는 high priority 메시지가 많으면 FCM이 우선순위를 낮출 수 있음. iOS는 알림을 숨기려면 Apple 승인이 필요한 `com.apple.developer.usernotifications.filtering` 권한이 있어야 하고, silent push는 전달이 보장되지 않음 |

#### 채택한 설계: 서버가 키워드 문자열만 저장 (2026-12-17 결정)
사용자가 키워드를 직접 정하는 경우를 기준으로, 위 후보 세 가지에 서버가 기기 토큰과 키워드를 함께 저장하는 방식까지 넣어 비교했습니다.

| 기준 | 정해 둔 키워드 토픽 | 서버가 키워드 문자열만 저장 | 기기에서 거르기 | 서버가 기기 토큰·키워드 저장 |
|---|---|---|---|---|
| 사용자가 키워드를 직접 입력 | 안 됨(목록에서 고름) | 됨 | 됨 | 됨 |
| 서버가 저장하는 사용자 정보 | 없음 | 없음(키워드 문자열만, 누가 썼는지 모름) | 없음 | 기기 토큰과 그 기기의 키워드 |
| Android·iOS 동작이 같은지 | 같음 | 같음(일반 알림) | 다름. iOS는 알림을 숨기려면 Apple 승인이 필요한 `com.apple.developer.usernotifications.filtering` 권한이 있어야 함 | 같음 |
| 누락 위험 | 낮음 | 키워드 만료를 짧게 두면 생김(365일로 둬 줄임) | 높음. Android는 표시하지 않는 high priority 메시지가 많으면 FCM이 우선순위를 낮춰 Doze에서 늦어지고, iOS silent push는 전달이 보장되지 않음 | 낮음. 토큰 오류 응답으로 죽은 기기를 알 수 있음 |
| 받는 양 | 고른 키워드의 글만 | 등록한 키워드의 글만 | 키워드가 나올 수 있는 게시판의 모든 새 글을 받은 뒤 버림 | 맞는 글만 |
| 서버 변경 | 작음(설정의 키워드 목록, 매칭, 토픽 발송) | 중간(위에 더해 등록 API, 키워드 테이블, 만료, 상한) | payload를 data-only로 바꿈 | 큼(토큰 등록·해제 API, 기기별 발송, 토큰 정리, 개인정보 보호) |
| 앱 변경 | 토픽 구독 | 등록 요청과 토픽 구독, 다시 등록 | 메시지 수신 처리와 알림 직접 생성, 플랫폼별 거르기 | 토큰과 키워드 등록, 토큰 갱신 |
| 앱과의 계약 | 새 토픽 종류 | 새 토픽 종류, 등록 API | payload와 알림 처리 계약이 바뀜 | 토픽 대신 기기 발송으로 구조가 바뀜 |
| 지금 원칙과 맞는지 | 맞음 | 맞음 | 누락 불가 원칙과 충돌 | "사용자 정보를 저장하지 않는다"는 원칙이 바뀜 |

채택 이유:
- 사용자가 키워드를 직접 입력해야 하므로 정해 둔 키워드 토픽은 목표를 채우지 못합니다. 다만 서버가 키워드 문자열만 저장하는 방식은 이 방식의 매칭·토픽 발송을 그대로 포함하므로, 나중에 추천 키워드 목록을 함께 제공하기도 쉽습니다.
- 기기에서 거르기는 iOS에서 권한 승인 여부에 따라 기능 자체가 될지 갈리고, Android도 전달이 늦어질 수 있어 두 플랫폼에 같은 기능을 약속할 수 없습니다.
- 서버가 기기 토큰을 저장하면 가장 정확하지만, 사용자별 데이터를 다루게 되어 지금 구조(토픽 발송, 로그인 없는 읽기 전용 서버)를 크게 바꾸고 토큰 보호·삭제 책임이 생깁니다.
- 서버가 키워드 문자열만 저장하는 방식은 자유 입력을 지원하면서도 토픽 발송과 "사용자 정보 없음"을 유지합니다. 대가는 처음 생기는 쓰기 API와 키워드 만료·상한 관리이며, 아래처럼 만료를 길게 두고 자주 다시 등록해 누락 위험을 줄입니다.

흐름:
1. 앱이 `POST /v1/keywords {keyword}`로 키워드를 등록합니다. 기기 토큰과 계정은 보내지 않습니다.
2. 서버가 키워드를 정규화(유니코드 NFC, 영문 소문자, 공백을 모두 지움)하고 해시로 토픽 접두사(`notice-q-<hash>`)를 만들어 돌려줍니다. FCM 토픽 이름에 한글을 쓸 수 없어 해시를 쓰고, 정규화와 해시를 서버 한 곳에서만 해서 앱·웹이 같은 규칙을 따로 구현하지 않게 합니다.
3. 앱이 적용 범위의 게시판마다 `notice-q-<hash>-<boardId>` 토픽을 FCM에서 구독합니다(아래 적용 범위).
4. 수집 루프가 새 글을 기록할 때 제목에 등록된 키워드가 있으면 키워드 발송도 outbox에 같은 트랜잭션으로 쌓습니다. 발송할 때는 그 글의 게시판·카테고리 토픽과 맞는 키워드 토픽 `notice-q-<hash>-<boardId>`를 FCM 조건식(`'a' in topics || 'b' in topics`) 하나로 묶어 보냅니다(아래 「게시판 알림과의 중복」). 기준선·backfill·사흘 가드에 걸린 글은 게시판 발송과 같이 보내지 않습니다.

매칭 규칙(2026-12-17 결정):
- 제목을 정리(`TitleCleaner`)한 뒤 키워드와 같은 규칙으로 정규화하고, 키워드가 들어 있으면 맞는 것으로 봅니다(부분 일치). 띄어쓰기를 무시하므로 `수강신청`은 `수강 신청 안내`에도 맞습니다.
- 정규화한 키워드는 2~20자여야 합니다. 제어 문자·방향 제어 같은 서식 문자는 받지 않고, 정규화 전 입력은 100자까지만 받습니다.
- 새 글에만 적용합니다. 수정 알림에는 키워드 알림을 보내지 않습니다.

게시판 알림과의 중복(2026-12-18 결정, [PR #138 리뷰](https://github.com/kw-service/kw-klas-plus/pull/138#issuecomment-7836741959)): 게시판 구독과 키워드는 서로 독립으로 설정합니다. 예를 들어 학사는 모두 받으면서 다른 카테고리에서는 "장학금"이 든 글만 받을 수 있습니다. 같은 글이 여러 토픽에 해당하면 서버가 FCM 조건 발송으로 한 번에 보내, 여러 토픽을 구독한 기기도 메시지를 한 번만 받습니다(소리·진동도 한 번). 이전 결정(게시판마다 "모든 글 / 키워드만" 중 하나를 고름)은 설정이 복잡하고 독립 구독을 막아 바꿨습니다.
- 대상 토픽은 그 글의 게시판·카테고리 토픽과 제목에 맞는 키워드 토픽입니다. 1개면 토픽 발송, 2~5개면 조건 하나, 6개 이상이면 5개씩 나눠 보냅니다(FCM 조건식은 토픽 5개까지). 게시판·카테고리 토픽을 첫 묶음에 둡니다.
- outbox는 지금처럼 게시판 발송 1행과 키워드마다 1행을 쌓고, 발송할 때 같은 글의 행을 묶습니다. 성공한 묶음의 행만 지우므로 일부 묶음만 실패하면 다음 실행에서 남은 묶음만 다시 보냅니다. DB 스키마는 바뀌지 않습니다.
- 알림 제목은 게시판·카테고리 기준("학사 새 공지")으로 통일하고 payload에 `keyword`를 넣지 않습니다. 조건 발송에서는 어느 토픽으로 받았는지 기기마다 다르고, 사용자에게는 어떤 글이 올라왔는지가 더 중요하기 때문입니다. `thread-id`와 collapse key는 게시판 발송과 같습니다.
- 묶음을 나눠 보내거나 일시적 오류로 다시 보낼 때는 여전히 중복이 생길 수 있어 Android `tag`와 `apns-collapse-id`를 유지합니다.
- 하루 요약의 키워드 발송 수는 보낸 키워드 토픽 수(묶음 안의 키워드 행 수)입니다.

적용 범위(2026-12-17 결정, 2026-12-18 고침, [PR #138 리뷰](https://github.com/kw-service/kw-klas-plus/pull/138#issuecomment-7836741959)): 키워드마다 적용 범위가 있고, **기본값**은 전체 공지(`kw`)와 구독 중인 학과·단과대 게시판입니다. 전체 공지는 사용자가 구독한 카테고리와 관계없이 **모든 카테고리**입니다. 키워드 토픽은 게시판 단위(`notice-q-<hash>-kw`)라 카테고리를 나누지 않으므로, 키워드를 일부 카테고리에만 적용할 수는 없습니다. 사용자는 키워드를 입력하는 것만으로 등록을 마치고, 적용 범위는 필요할 때만 설정에서 바꿉니다. 앱은 적용 범위의 게시판마다 키워드 토픽을 구독하고, 게시판 구독을 켜거나 끌 때 **기본 범위를 쓰는** 키워드의 토픽도 함께 구독·해제합니다. 서버는 범위를 모르고 바뀌지 않습니다. 글의 게시판 키워드 토픽으로 보낼 뿐입니다.
- 기본 범위에서 학과·단과대 키워드 토픽은 그 게시판 구독과 대상이 겹칩니다. 그 게시판의 모든 글을 이미 받고, 조건 발송으로 한 번만 오므로 더 받는 글이 없습니다. 기본 범위에서 키워드가 더해 주는 것은 구독하지 않은 전체 공지 카테고리의 글이고, 구독하지 않은 학과·단과대 게시판의 키워드 글을 받으려면 적용 범위에 그 게시판을 더합니다.
- 학과·단과대 게시판 구독은 기본 구독과 같은 학과 대응(`/v1/boards`의 `departments`, `departmentsWithoutBoard`)으로 정합니다. 게시판 없는 학과는 적어 둔 단과대 게시판을, 학과를 찾지 못한 사용자는 설정에서 학과를 직접 고르게 합니다.
- 키워드 하나의 토픽 수는 적용 범위의 게시판 수와 같습니다. 기본 범위(전체 공지와 학과·단과대)면 3개 안팎이라 키워드 10개면 기기당 30개 안팎입니다. FCM의 앱 인스턴스당 토픽 구독 한도(2,000개)보다 훨씬 적습니다. 기기당 키워드 수 상한은 정하지 않았습니다(「정할 것」).
- 사용자의 학과가 바뀌면(전과, 학과 개편, 계정 전환) 앱이 이전 학과·단과대 게시판의 새 글·키워드 토픽을 해제하고 새 게시판의 토픽을 구독합니다. 게시판 기본 구독을 다시 정할 때와 같은 시점입니다.

등록 유지와 만료:
- 키워드 등록과 다시 등록은 앱(Native)이 합니다(2026-12-18 결정). 공지 알림 설정을 Native 화면으로 만들고 FCM 구독도 Native가 하므로, 키워드 문자열과 공지 서버 API도 Native가 다뤄야 상태 동기화와 Bridge가 단순해집니다. 앱은 포그라운드로 올 때 마지막 등록이 하루 넘게 지났으면 저장한 키워드를 모두 다시 등록합니다. 하루 한 번은 요청 횟수의 상한이며 만료 기준이 아닙니다. 이전 결정(2026-12-17, 웹이 다시 등록)은 설정 UI가 웹에 있다는 전제였습니다.
- 서버는 365일 동안 다시 등록되지 않은 키워드를 지웁니다. 키워드는 그것을 쓰는 모든 기기가 함께 쓰므로, 짧게 만료하면 앱을 한동안 열지 않은 사용자의 알림이 신호 없이 끊깁니다. FCM 토큰 관리 가이드의 30일은 기기 하나만 영향받고 금방 복구되는 토큰 기록 기준이라 쓰지 않습니다. Android는 270일 동안 활동이 없으면 FCM이 토큰을, 그와 함께 토픽 구독을 만료시키므로, 그보다 긴 365일(보관 기간과 같음)이면 서버가 지워서 새로 생기는 누락이 거의 없습니다. iOS 토큰에 같은 규칙이 있는지는 확인하지 못했습니다.
- 남아 있는 키워드의 비용은 제목 맞춤과 구독자 없는 토픽으로의 발송뿐이라 작습니다. 대신 전체 키워드 수에 상한(예: 1만 개)을 두고, 가까워지면 Discord로 경고하며, 넘으면 새 키워드 등록만 거부합니다. 앱은 등록 실패를 사용자에게 보여줍니다.
- 서버 DB를 잃으면 백업으로 되돌리고, 그 사이 빠진 키워드는 앱을 열 때 다시 등록되어 복구됩니다.

바뀌는 곳:

| 위치 | 변경 |
|---|---|
| DB | `keywords` 테이블(`keyword` PK, `last_registered_at`). outbox에 `keyword` 열(게시판 발송은 빈 문자열)을 더하고 유니크 키를 (`board_id`, `notice_id`, `event`, `keyword`)로 넓힘. `daily_stats`에 `sent_keyword` |
| 판정·기록 | 새 글 이벤트를 기록할 때 등록된 키워드와 제목을 맞춰 키워드 outbox도 함께 기록. 제목은 글마다 한 번만 정규화하고 키워드와 비교만 반복(2026-12-18) |
| 메시지 | 토픽 `notice-q-<hash>-<boardId>`. 게시판·카테고리 토픽과 함께 FCM 조건식으로 묶어 보냄. 제목과 data는 게시판 발송과 같음(2026-12-18, 처음 넣었던 키워드 제목과 data `keyword`는 뺌) |
| API | `POST /v1/keywords`(길이 2~20자, 같은 키워드는 다시 등록해도 같은 결과). 처음 생기는 쓰기 API |
| 하루 정리 | 365일 동안 다시 등록되지 않은 키워드 삭제 |
| 하루 요약 | 키워드 발송 수, 등록 키워드 수와 상한. 상한의 90% 이상이면 ⚠️ |
| 설정 | 없음. 처음부터 들어가는 기능이라 켜고 끄는 플래그를 두지 않고, 상한 1만 개는 코드 상수(`Keywords.LIMIT`)로 둠(2026-12-17 결정) |
| 문서·테스트 | `openapi.yaml`, 매칭·만료·상한·중복 테스트 |

서버 쪽은 위 표대로 구현했습니다(2026-12-17). 아직 배포 전이라 마이그레이션은 새 버전을 두지 않고 v1에 합쳤습니다. 새 토픽 종류(`notice-q-<hash>-<boardId>`)와 등록 API는 앱과의 계약이므로 kw-klas-plus ADR에 함께 적습니다.

요청 제한(2026-12-17 결정): 등록 API의 요청 제한은 리버스 프록시에서 합니다. 서버는 요청 제한을 두지 않고 전체 키워드 상한만 지킵니다. 대신 서버도 받는 본문을 제한합니다(2026-12-18): `Content-Type`이 `application/json`이 아니면 415, 본문이 1024바이트(`Keywords.MAX_BODY_BYTES`)를 넘으면 413으로 거부하고, `Content-Length`가 없거나 거짓이어도 상한 + 1바이트까지만 읽습니다. 작은 요청을 많이 보내 전체 상한(1만 개)을 채우는 남용은 본문 제한으로 막을 수 없어 프록시 요청 제한에 기댑니다. 상한이 찬 뒤 그 키워드들은 365일 동안 남으므로, 하루 요약의 상한 경고(90%)를 보고 대응합니다. 등록 경로는 로그를 남기지 않아 IP와 키워드가 함께 남지 않습니다. 프록시도 이 경로의 접근 로그에 요청 본문을 남기지 않게 합니다.

한계: 키워드를 등록한 뒤에 올라온 글부터 알림이 갑니다. 그 전 글은 검색 API로 찾습니다. FCM은 토픽 구독자 수를 알려주지 않아, 앱에서 지운 키워드도 만료 전까지는 서버가 계속 맞춰 봅니다.

### 메시지 형식
- notification과 data를 함께 보냅니다.
- data payload **(제안)**: `{v, event, boardId, category, noticeId, title, url, external}`
  - `v`: 계약 버전 `1`. 아직 앱에 반영 전이므로 `event`를 더해도 `1`로 시작합니다.
  - `event`: `new` 또는 `updated`.
  - `category`: 전체 공지의 카테고리 키(`academic` 등). 학과·단과대는 빈 문자열.
  - `noticeId`, `url`: 그 글의 ID와 상세 주소. 글마다 보내므로 항상 값이 있습니다.
  - `title`: 정리한 글 제목.
  - `external`: `*.kw.ac.kr`이 아닌 주소(`kwmedia.info`, `kwuarchitecture.com`)이면 `true`. 앱은 이 주소를 **Bridge를 연결하지 않은 별도 인앱 WebView**로 엽니다(2026-12-15 결정). 앱이 도메인으로 다시 검사하는 것과 함께 씁니다.
- Android 알림 채널: 새 글 `notice`, 수정 `notice-updated` **(제안)**. 사용자가 OS 설정에서 수정 알림만 끌 수 있습니다.
- iOS `thread-id`: 게시판·카테고리 토픽 이름(수정 알림은 수정 토픽). 키워드 토픽과 묶어 보내도 같습니다.
- 보내는 대상: 토픽 하나 또는 FCM 조건식(토픽 2~5개의 OR). 같은 글의 게시판 발송과 키워드 발송을 묶습니다(「키워드 알림」).
- 알림 문구:
  - 새 글: 제목 "컴퓨터정보공학부 새 공지", 본문은 글 제목. 전체 공지는 게시판 이름 자리에 카테고리를 씁니다("학사 새 공지").
  - 수정: 제목 "학사 공지 수정", 본문은 글 제목.
- 제목 정리와 100자 자르기는 기존 규칙과 같습니다.

### 조회 API
**(제안)** 로그인 없음, JSON. 쓰기는 키워드 등록 하나뿐입니다. 경로에 `/v1`을 붙여 계약을 버전으로 관리하고, 응답 모델은 `openapi.yaml`에 적습니다(아래 「API 문서」).

| 메서드·경로 | 내용 |
|---|---|
| `GET /v1/boards` | `{boards: [...], departmentsWithoutBoard: [...]}`. 게시판마다 `boardId`, `name`, `kind`(`main`·`department`·`college`), `college`, `topic`, `external`, 전체 공지 `categories`(`key`, `name`, `topic`, `updatedTopic`, `defaultSubscribed`), 학과 게시판 `departments`(그 게시판을 쓰는 학과 이름), `fields`(`author`, `modifiedAt`, `hasAttachment`, `views`). `departmentsWithoutBoard`는 게시판 없는 학과의 `name`과 대신 구독할 단과대 `college`(없으면 `null`). 웹뷰 설정 화면, 공지 목록 필터, 학과 기본 구독이 씁니다 |
| `GET /v1/notices?boards=kw,ce&category=academic&cursor=…&limit=20&pinned=first` | `{items: [...], nextCursor}`. 여러 게시판을 합쳐 최신 순(`coalesce(modifiedAt, postedAt)` 내림차순, 같으면 `postedAt`, `boardId`, `noticeId`)으로 돌려줍니다. `boards`를 빼면 설정의 모든 게시판, `category`는 전체 공지 카테고리 키, `limit`은 1~100(기본 20), `pinned=first`이면 고정 공지를 먼저. 마지막 페이지면 `nextCursor`가 `null` |
| `GET /v1/notices/search?q=…&boards=…` | 목록과 같은 응답. 제목·작성 부서 검색(`LIKE`, 1~100자). DB에 쌓인(보관 기간 안의) 글만 찾습니다 |
| `POST /v1/keywords` | 본문 `{keyword}` → `{keyword, topicPrefix}`. 규칙에 맞지 않으면 400, 상한에 닿으면 새 키워드만 503. `Cache-Control: no-store`. 자세한 규칙은 [키워드 알림](#키워드-알림) |
| `GET /health` | `{status, lastRunAt}`. DB를 읽을 수 있고 마지막 실행이 45분 안이면 200 `ok`, 아니면 503 `stale`·`db_error`. `Cache-Control: no-store` |

- 공지 항목: `boardId`, `noticeId`, `title`, `url`, `category`(이름, 예: `학사`), `categoryKey`(예: `academic`), `author`, `postedAt`, `modifiedAt`, `hasAttachment`, `views`, `isPinned`, `external`. 게시판이 주지 않는 필드는 `null`로 항상 내보냅니다.
- `fields`는 설정이 아니라 DB에 쌓인 글로 정합니다. 그 게시판 글 중 하나라도 값이 있으면 `true`입니다. 수집 전에는 모두 `false`입니다.
- 설정에서 뺀 게시판의 글은 DB에 남아도 내보내지 않습니다. 모르는 게시판·카테고리, 잘못된 `limit`·`cursor`·`pinned`·`q`는 400 `{error}`입니다.
- 웹뷰 `kwNotice.js` 필드와의 대응: `category` → `category`(대괄호 없음), `title` → `title`, `link` → `url`, `hasAttachment`·`views`·`author` → 같은 이름, `createdDate` → `postedAt`, `modifiedDate` → `modifiedAt`, 페이지별 `more` → `nextCursor`가 있는지. `number`(목록의 행 번호)는 대체하지 않고 글 ID `noticeId`를 씁니다.
- 검색 API는 이 서버의 데이터로 검색하는 기능까지만 제공합니다. 웹뷰 통합 검색이 이 API를 쓸지, 지금처럼 학교 사이트 검색을 쓸지, 둘을 합칠지는 웹뷰 구현 단계에서 따로 정합니다(2026-12-16).
- `LIKE` 검색어의 `%`, `_`는 이스케이프합니다. 검색어 최소 길이는 1자이고, 결과는 목록과 같은 순서·커서로 돌려줍니다 **(제안)**.
- 응답에 `Cache-Control: public, max-age=60`을 둡니다. CORS는 `CORS_ORIGINS`에 둔 웹뷰 origin만 허용합니다.
- 외부 공개 방식(리버스 프록시, 도메인)은 메인테이너가 VPS에 배포하면서 정합니다. `POST /v1/keywords`의 요청 제한은 리버스 프록시에서 합니다(2026-12-17 결정).
- **API 문서**: OpenAPI 3.1 명세를 `src/main/resources/openapi.yaml`에 직접 씁니다. 엔드포인트가 4개뿐이라 코드에서 명세를 생성하는 라이브러리보다 가볍고, 명세가 코드와 떨어져 있어 계약 문서로 읽기 좋습니다.
  - 코드와 어긋나지 않도록 `OpenApiTest`가 명세의 경로가 실제 라우트와 같은지, 실제 응답(200·400·503)이 명세 스키마에 맞는지 확인합니다. 스키마는 모든 필드를 `required`, `additionalProperties: false`로 두어 필드를 더하거나 빼면 명세도 함께 고쳐야 테스트가 통과합니다.
  - Swagger UI는 Ktor `ktor-server-swagger`로 `/docs`에 띄우고, `API_DOCS=true`일 때만 엽니다(기본 꺼짐). 페이지가 Swagger UI 스크립트를 CDN(`unpkg.com`)에서 받습니다.
  - 응답 모델의 기준 문서는 이 명세입니다(2026-12-17 결정). 문서끼리 다르면 이 명세를 따르고, kw-klas-plus ADR·`docs/ARCHITECTURE.md`에는 필드 목록을 다시 적지 않고 경로 요약과 명세 링크만 둡니다. 다섯 곳(코드, 명세, PLAN, ADR, ARCHITECTURE) 중 코드와 어긋나면 테스트가 잡는 문서가 이 명세뿐이기 때문입니다. 웹뷰 저장소로 이관하면 링크를 새 경로로 고칩니다.

### DB 스키마
SQLite, WAL 모드, `PRAGMA user_version`으로 마이그레이션 버전을 관리합니다. 코드보다 새 버전의 DB는 열지 않습니다. 정렬 키 `sort_date`는 `coalesce(modified_at, posted_at)` 생성 열입니다. 아래 열 구성은 **(제안)**입니다.

| 테이블 | 주요 열 | 비고 |
|---|---|---|
| `boards` | `board_id` PK, `next_poll_at`, `consecutive_failures`, `failure_alerted`, `baseline_at`, `backfill_cursor`, `last_success_at` | 기존 `BoardState`. 게시판 설정 자체는 `boards.json`에 두고 DB에는 수집 상태만 둡니다. backoff도 `next_poll_at`으로 다룹니다(M5에서 `retry_after`를 합침. 아직 배포 전이라 v1 마이그레이션을 고쳤습니다) |
| `notices` | PK(`board_id`, `notice_id`), `title`, `url`, `category`, `author`, `posted_at`, `modified_at`, `has_attachment`, `views`, `is_pinned`, `first_seen_at`, `last_seen_at` | 인덱스: (`board_id`, 정렬 키), (`category`, 정렬 키). 검색은 `LIKE '%검색어%'`라 인덱스를 쓰지 못하지만, 보관 기간 안의 글 수(수천 건 규모)에서는 전체 스캔으로 충분합니다 |
| `outbox` | `id` PK, `board_id`, `notice_id`, `event`, `keyword`, `created_at`, `attempts`, `last_error` | 유니크(`board_id`, `notice_id`, `event`, `keyword`)로 같은 이벤트를 합침. 게시판 발송은 `keyword`가 빈 문자열 |
| `keywords` | `keyword` PK, `last_registered_at` | 정규화한 키워드만. 누가 등록했는지는 저장하지 않음 |
| `daily_stats` | `board_id` PK, `successes`, `failures`, `sent_new`, `sent_updated`, `sent_keyword` | 마지막 요약 뒤로 쌓고, 하루 요약을 보내면 비웁니다(기존 `State.stats`와 같은 방식) |
| `meta` | `key` PK, `value` | `last_summary_date`, `last_purge_date` |

`views`는 실행마다 바뀌므로 갱신만 하고 수정 판정에는 쓰지 않습니다. 지금 피드·검색 화면은 조회수를 쓰지 않지만, 디자인이 바뀔 수 있어 저장하고 API로 제공합니다(2026-12-15 결정).

### 게시판별 제공 필드
목록 페이지에서 얻을 수 있는 필드입니다(2026-12-15, 저장한 fixture로 확인). 본문·상세 페이지를 열지 않는 한 이 범위가 API와 수정 감지의 한계입니다.

| 게시판 | 작성일 | 수정일 | 작성 부서·작성자 | 첨부 표시 | 조회수 |
|---|---|---|---|---|---|
| 전체 공지 `kw` | 있음 | **있음**(날짜 단위) | 있음(예: `글로벌전략팀`) | 있음(`span.ico-file`) | 있음 |
| A 유형(17곳) | 있음(`등록일`) | 없음 | 17곳 모두 있음. `글쓴이`(`td.d_ck`, 등록일 앞) 또는 `작성자`(`td.d_na`, 등록일 뒤). 대부분 `관리자`이고 `english`·`law`는 `관리****`처럼 가려져 있음 | 없음 | 있음 |
| B·B' 유형(`ce`, `cs`, `ic`, `cni`, `aicon`, `chemng`) | 있음 | 없음 | 없음(열: 번호·제목·작성일·조회수) | 없음 | 있음 |
| 스포츠융합과학과 `sports`(B') | 있음 | 없음 | 없음 | 있음(`clip_icon.png`) | 있음 |
| 화학과 `chem` | 있음 | 없음 | 있음(`작성자`) | 없음 | 있음 |
| 미디어커뮤니케이션학부 `kwmedia` | 사이트맵 `lastmod`(수정일) | `lastmod` | 없음 | 없음 | 없음 |
| 건축학과 `kwuarch` | RSS `pubDate` | 없음 | 없음 | 없음 | 없음 |

- 이 결과에 따라 수정 감지는 전체 공지만 지원합니다(2026-12-16 결정). `kwmedia`는 `lastmod`가 수정일이지만 작성일이 따로 없어 새 글과 수정을 구분하기 어려우므로 수정 알림을 보내지 않습니다.
- A·B 유형의 첨부 표시는 목록에 없습니다(fixture에서 첨부 아이콘을 찾지 못함). 해당 필드는 `null`입니다. `sports`만 제목 칸에 첨부 아이콘이 있어 `true`·`false`로 읽습니다(2026-12-16 M4 구현 때 확인).

### 경고와 상태 확인 (Discord)
기존 규칙을 유지합니다.
- HTTP 4xx·5xx는 첫 실패에, 타임아웃·네트워크 오류는 3번 연속일 때 경고. 연속 실패 동안 한 번만.
- 파싱 결과 0건, DB 열기·마이그레이션 실패, FCM 발송 실패, 매핑에 없는 카테고리.
- 하루 1회 요약(오전 9시 이후 첫 실행): 새 글·수정 발송 수, 대기열, 게시판별 실패, backfill 진행 상황.
- Discord webhook이 없으면 로그만 남깁니다. 운영 VPS의 모니터링 구성에 따라 메인테이너가 webhook을 쓸지 정합니다.
- Discord 메시지 2000자 제한, `allowed_mentions` 비움, webhook 주소는 로그에 남기지 않음.
- 수집 묶음이 끝날 때마다 시각을 `last-run` 파일과 `/health`에 남깁니다. healthcheck는 이 시각이 45분 넘게 지나면 unhealthy입니다(가장 짧은 주기 10분 기준).

## 게시판 목록

`boards.json`에 게시판 설정을 둡니다. 게시판마다 `boardId`, URL, 유형, 토픽과 함께 학과 게시판에는 소속 단과대(`college`), aicon에는 겹침을 거를 학과 게시판 목록(`excludeIdsFrom`)을 둡니다. 서버는 이 파일을 설정으로 읽고, 앱·웹에는 `GET /v1/boards`로 UI에 필요한 필드만 제공합니다(2026-12-15 결정). 게시판별 조회 주기(`pollInterval`)도 이 파일에 둡니다.

유형:
- **A**: `?BoardMode=view&UID=<id>`, 한 페이지 20건(법학부는 100건), 고정 표시 `icon_notice.gif`, `<tr class="notice_tr">` 또는 `<td class="d_no">공지</td>`. 작성일은 `td.d_dt`
- **B**: `/department_office/lecture.php?admin_mode=read&no=<id>&site_type=<n>`, 한 페이지 10건, 고정 표시 `ico_nt.gif`. 작성일은 `td.w_date`
- **B'**: B와 같은 형식, 경로 `/community/notice.php` 등. `site_type`이 없습니다. 스포츠융합과학과는 고정 표시가 `<span class="notice">공지</span>`이고 작성일은 `td.date`입니다

| boardId | 대상 | URL | 유형 |
|---|---|---|---|
| `kw` | 전체 공지 | https://www.kw.ac.kr/ko/life/notice.jsp | 전체 공지 (`DUID`, `li.top-notice`) |
| `ei` | 전자정보공과대학 (단과대) | https://ei.kw.ac.kr/community/notice.php | A |
| `ee` | 전자공학과 | https://ee.kw.ac.kr/HTML/department/undergrad_info.php | A |
| `elcomm` | 전자통신공학과 | https://elcomm.kw.ac.kr/department/office_notice.php | A |
| `radiowave` | 전자융합공학과 | https://radiowave.kw.ac.kr/community/s_notice.php | A |
| `electric` | 전기공학과 | https://electric.kw.ac.kr/community/s_notice.php | A |
| `snme` | 전자재료공학과 | https://snme.kw.ac.kr/college/college_notice.php | A |
| `semicon` | 반도체시스템공학부 | https://semicon.kw.ac.kr/HTML/community/notice.php | A |
| `aicon` | 인공지능융합대학 (단과대) | https://aicon.kw.ac.kr/administration/notice.php | B' (학과 글 제외) |
| `cni` | 로봇학부 | https://cni.kw.ac.kr/department_office/lecture.php | B (`site_type=7`) |
| `ce` | 컴퓨터정보공학부 | https://ce.kw.ac.kr/department_office/lecture.php | B (`site_type=2`) |
| `cs` | 소프트웨어학부 | https://cs.kw.ac.kr/department_office/lecture.php | B (`site_type=3`) |
| `ic` | 정보융합학부 | https://ic.kw.ac.kr/department_office/lecture.php | B (`site_type=4`) |
| `archi` | 건축공학과 | https://archi.kw.ac.kr/community/notice.php | A |
| `chemng` | 화학공학과 | https://chemng.kw.ac.kr/community/notice.php | B' (인증서 체인 불완전, 로컬 JDK 21 `HttpClient`로는 열림) |
| `kwuarch` | 건축학과 | https://www.kwuarchitecture.com/blog-feed.xml | Wix 블로그 RSS (`공지` 카테고리, 외부 도메인) |
| `chem` | 화학과 | https://chem.kw.ac.kr/board/department | 자체 CMS (`viewMode=view&idx=`, 상세 경로 `/kor/board/department`, 마지막 글 2024-02) |
| `sports` | 스포츠융합과학과 | https://sports.kw.ac.kr/community/notice.php | B' (해외 IP 차단, 국내 VPS에서만 조회) |
| `chss` | 인문사회과학대학 (단과대) | https://chss.kw.ac.kr/notice/news.php | A |
| `korean` | 국어국문학과 | https://korean.kw.ac.kr/community/notice.php | A |
| `english` | 영어산업학과 | https://english.kw.ac.kr/new/bulletin/notice.php | A (CP949) |
| `kwmedia` | 미디어커뮤니케이션학부 | https://www.kwmedia.info/sitemap.xml → `dynamic-notices-<연도>…-sitemap.xml` | Wix 사이트맵 (외부 도메인) |
| `psy` | 산업심리학과 | https://psy.kw.ac.kr/community/notice.php | A |
| `kwpa` | 행정학과 | https://kwpa.kw.ac.kr/notice/faculty.php | A |
| `law` | 법학부 | https://law.kw.ac.kr/bulletin/notice.php | A (`<tr>` 누락 HTML) |
| `biz` | 경영학부, 국제통상학부 | https://biz.kw.ac.kr/community/notice.php | A |
| `kwlife` | 참빛인재대학 | https://kwlife.kw.ac.kr/notice/notice.php | A |
| `ingenium` | 인제니움대학 | https://ingenium.kw.ac.kr/inform/notice.php | A |

조사일은 2026-12-13입니다. 표의 B' 형식 설명과 파서 테스트는 `sports` fixture를 계속 씁니다. 학교 안내 페이지에는 `sports`, `kwpa`, `kwlife`가 `http://`로 링크되어 있지만 HTTPS로도 공지 페이지가 열립니다(200). 학과별 상세 내용(최근 글, 고정 공지 비율, 게시판이 없는 9곳)은 이슈 #133에 있습니다.

### 스포츠융합과학과

`sports.kw.ac.kr`(114.203.87.122, 이 게시판만 쓰는 KT 회선)은 해외에서 오는 연결을 받지 않습니다. 그래서 OCI 오사카 서버에서 조회할 수 없어 `boards.json`에서 뺐습니다(2026-12-13). 운영 서버가 국내 VPS로 바뀌어 다시 넣었습니다(2026-12-15 결정, M6). 연결은 M7 첫 배포에서 확인합니다.

- 서버: TCP 443·80 모두 응답 없이 타임아웃. TCP traceroute는 KT 망(58.120.224.214)까지 가고 그 뒤로 응답이 없습니다. 같은 서버에서 다른 학교 서버(61.111.6.200 등)는 정상입니다.
- check-host.net 12개국 노드(일본, 홍콩, 싱가포르, 베트남, 인도네시아, 인도, 미국, 캐나다, 독일, 영국, 프랑스, 네덜란드): `sports`는 모두 타임아웃. 같은 노드에서 `korean.kw.ac.kr`은 네덜란드를 뺀 11곳이 연결됨.
- 국내 가정망(로컬)에서는 0.07초에 200으로 열립니다.
- 국내 클라우드 IP도 막는지는 확인하지 않았습니다. 국내 VPS에서는 열릴 것으로 보고 `boards.json`에 다시 넣었고, 첫 배포 때 연결되는지 확인합니다. 그 VPS에서도 연결되지 않으면 다시 빼고 이 절에 결과를 적습니다. 게시판 전체 글은 19건(2026-12-13)입니다.
- 다시 넣을 때 `BoardConfigTest`의 「스포츠융합과학과는 조회하지 않는다」 테스트를 「포함한다」로 먼저 바꿔 실패를 확인하고, `BoardConfigTest`·`AppConfigTest`의 게시판 수 기대값을 27에서 28로 바꿨습니다(M6). 파서는 B' fixture 테스트가 이미 `sports` fixture를 씁니다.

### 미디어커뮤니케이션학부 (Wix)

목록 페이지 [`notices-2026`](https://www.kwmedia.info/notices-2026)은 1.3MB이고, 글마다 상세 링크 대신 버튼만 있습니다. 상세 페이지는 `/notices-2026/{제목 slug}`로 있지만 목록에 보이는 제목으로 주소를 만들면 틀릴 수 있습니다(목록 "2026학년도 입학생 세부전공 선택" → 실제 `…/2026학년도-학부제-입학생-세부전공-선택-안내`). 목록 제목은 `…`로 잘리기도 합니다. 그래서 글 사이트맵을 씁니다.

- `sitemap.xml` 목차에서 `dynamic-notices-*` 항목을 찾습니다. 해가 바뀌어 새 컬렉션(`notices-2027`)이 생기면 자동으로 따라갑니다. 여러 개면 모두 조회합니다.
- 글 사이트맵에는 글마다 상세 주소와 `lastmod`가 있습니다(2026-12-13 기준 86건, 최신 항목은 목록 최신 글과 같음).
- 글 ID는 상세 주소, 날짜는 `lastmod`(수정일)입니다.
- 새 글일 때만 상세 페이지를 열어 `<title>`에서 제목을 읽고 끝의 ` | 광운대학교 미디어커뮤니케이션학부`를 뺍니다(새 글 1건당 요청 1번). 상세 페이지를 열기 전이나 열지 못했을 때는 주소 slug를 풀어 만든 제목을 씁니다.
- 글을 올린 뒤 사이트맵이 얼마나 빨리 갱신되는지는 확인하지 못했습니다. M3에서 목록 페이지와 비교합니다.

### 단과대학 공지

단과대학 게시판은 학과 공지와 겹치는 방식이 다릅니다(2026-12-13, 각 게시판 1~2페이지 비교).

| 단과대 | 학과와의 관계 | 처리 |
|---|---|---|
| 인공지능융합대학 `aicon` | 학과 글을 모아 보여 줍니다. 최근 30건 중 24건이 학과 글이고, 제목 앞에 학과명이 붙고 `no`가 학과 게시판과 같습니다(ce `3596` = aicon `3596`). 6건이 단과대 자체 글입니다 | 같은 실행에서 조회한 `ce`·`cs`·`ic`·`cni`의 `no`와 같은 글을 뺍니다. 제목 앞 학과명으로 거르지 않습니다 |
| 전자정보공과대학 `ei` | 학과 게시판 6곳과 겹치는 글이 없습니다(44건) | 그대로 보냅니다 |
| 인문사회과학대학 `chss` | 학과 게시판과 겹치는 글이 없습니다(40건). 국어국문학과와 번호가 같은 글 11건은 제목이 다른 별개 글이었습니다 | 그대로 보냅니다. 번호로 겹침을 판단하는 방법은 같은 CMS(aicon과 학과 `lecture.php`)에서만 씁니다 |
| 경영대학 | 경영대학 사이트가 곧 `biz` 게시판입니다 | 추가 작업 없음 |

공과대학, 자연과학대학, 정책법학대학의 단과대 공지 게시판은 찾지 못했습니다.

학과와 단과대 연결(앱에서 학과를 고르면 소속 단과대 공지도 기본으로 켜고, 사용자가 끌 수 있게 함):
- 인공지능융합대학: `ce`, `cs`, `ic`, `cni` (로봇학부는 학교 안내에서 두 단과대에 모두 나오지만 aicon에 로봇학부 글이 올라오므로 여기에 연결)
- 전자정보공과대학: `ee`, `elcomm`, `radiowave`, `electric`, `snme`, `semicon`
- 인문사회과학대학: `korean`, `english`, `kwmedia`, `psy`

### 전체 공지 카테고리

목록의 모든 글에는 `<strong class='category'>[이름]</strong>`이 붙어 있습니다(2026-12-13 기준 1~2페이지 66건 모두). 화면의 카테고리 탭은 `srCategoryId`를 바꿔 다시 조회하는 방식이며, `srCategoryId=1`로 조회하면 `[학사]` 글만 나옵니다. 매핑은 `boards.json`에 둡니다.

| 카테고리 | `srCategoryId` | 토픽 | 앱 기본 구독 |
|---|---|---|---|
| 일반 | 0 | `notice-kw-general` | |
| 학사 | 1 | `notice-kw-academic` | 켜짐 |
| 학생 | 2 | `notice-kw-student` | |
| 봉사 | 3 | `notice-kw-volunteer` | |
| 등록/장학 | 4 | `notice-kw-scholarship` | |
| 입학 | 5 | `notice-kw-admission` | |
| 시설 | 6 | `notice-kw-facility` | |
| 병무 | 7 | `notice-kw-military` | |
| 외부 | 8 | `notice-kw-external` | |
| 국제교류 | 9 | `notice-kw-exchange` | |
| 국제학생 | 10 | `notice-kw-intl-student` | |

매핑에 없는 카테고리가 나오면 그 글은 보내지 않고 Discord로 경고만 보냅니다. 화면의 카테고리 탭이 11개로 고정되어 있고 조사 시점에 매핑 밖의 카테고리가 없었으므로 별도 토픽은 두지 않습니다.

**기본 구독**(2026-12-16 결정): 앱은 처음에 전체 공지 학사와 사용자의 학과·단과대 게시판만 구독하고, 나머지는 사용자가 설정에서 켭니다. 전체 공지는 글이 많아 일반 카테고리까지 켜 두면 알림이 부담스러울 수 있어 일반을 기본에서 뺐습니다(이전에는 일반·학사).

- 전체 공지 카테고리의 기본값은 `boards.json`의 `defaultSubscribed`로 두고 `/v1/boards`로 앱·웹에 제공합니다. 서버의 수집·발송에는 영향이 없습니다.
- 학과·단과대 기본 구독(2026-12-17): 학과 이름 데이터는 서버가 두고, 사용자 학과와 맞추는 일은 앱이 합니다(2026-12-18, 설정을 Native로 옮기며 웹에서 바꿈).
  - 서버: `boards.json`의 학과 게시판 `departments`(없으면 게시판 `name`)와 `departmentsWithoutBoard`(게시판 없는 학과 9곳과 대신 구독할 단과대)를 `/v1/boards`로 제공합니다. 학과 이름 중복, 학과가 아닌 게시판의 `departments`, 없는 단과대 참조는 시작할 때 거부합니다. 게시판을 더하거나 학과가 바뀌면 이 파일만 고칩니다.
  - 앱: KLAS 학적 정보의 `hakgwa`(예: `컴퓨터정보공학부 지능정보전공`)에서 첫 공백 앞까지를 학과 이름으로 보고 위 목록에서 찾습니다. 학과 게시판이 있으면 그 게시판과 소속 단과대 게시판을, 게시판 없는 학과는 적어 둔 단과대 게시판을 구독합니다. 찾지 못하거나 `gubun`이 `학부`가 아니면 학사만 구독하고 설정에서 직접 고르게 합니다.
  - 학과 코드는 쓰지 않습니다. 학적의 `hakgwaCode`(예: `3I02`)는 전체 목록을 구할 곳이 없고, 강의 개설 학과 목록의 `classCode`(예: `I020`)는 다른 체계입니다.
  - 학과 이름은 KLAS 강의 개설 학과 목록(2026년 2학기 `CmmnHakgwaList.do`의 `openMajorNameSub`, 36곳)으로 맞췄고 `src/test/resources/fixtures/klas/departments-2026-2.json`에 이름만 저장해 테스트합니다. 학적 이름과 같은지는 컴퓨터정보공학부 한 곳만 확인했습니다. 학과 개편 전 이름으로 학적이 남은 학생은 찾지 못할 수 있으며, 이때는 위의 학사만 구독하는 동작을 따릅니다.
  - 대응: 36곳 중 22곳은 게시판 이름과 같고, `biz`(경영학부·국제통상학부)와 `kwlife`(참빛인재대학 4개 학과)는 `departments`로 잇습니다. 게시판 없는 9곳은 환경공학과, 동북아문화산업학부(→ `chss`), 수학과, 전자바이오물리학과, 정보콘텐츠학과, 국제학부, 자산관리학과, 글로벌지속가능융합학과, 지능형로봇학과(→ `aicon`)입니다.
- 수정 알림(2026-12-17 결정): 설정에 "수정 알림" 스위치 하나를 두고 기본값은 켭니다. 켜져 있으면 새 글을 구독한 전체 공지 카테고리마다 `-updated` 토픽을 함께 구독하고, 카테고리 구독을 끄면 그 카테고리의 `-updated`도 해제합니다. 구독하지 않은 카테고리의 수정 알림은 오지 않습니다. 첫 구독에서 늘어나는 토픽은 `notice-kw-academic-updated` 하나입니다(학과·단과대에는 수정 토픽이 없음). 서버와 payload는 바뀌지 않으며, 앱의 구독 규칙입니다. 학사 공지는 일정·장소 정정이 잦아 쓸모가 크고, 알림이 많다고 느끼면 스위치나 Android 채널 `notice-updated`로 끌 수 있습니다. M7 dry-run에서 하루 요약의 수정 발송 수가 지나치게 많으면 기본값을 다시 봅니다.
- 로그아웃(2026-12-17 결정): 로그아웃해도 구독 원장과 FCM 구독을 유지합니다. 공개 공지는 계정과 무관한 기기 설정이라, 로그아웃 뒤에도 유지하는 앱 잠금 설정과 같게 다룹니다.
- 계정 전환(2026-12-17 결정): 다른 계정으로 로그인해 학과가 바뀌면 학과·단과대 토픽(새 글·키워드)만 새 학과의 것으로 바꿉니다. 앱은 학번을 저장하지 않고 학과로 정한 게시판 목록(`departmentBoards`)을 두어 비교하며, 같으면 바꾸지 않습니다. 전체 공지 카테고리, 수정 알림, 키워드, 사용자가 직접 더한 게시판은 그대로 둡니다. 새 학과를 찾지 못하면 이전 학과 게시판만 해제하고 설정에서 학과를 직접 고르게 합니다. 서버는 바뀌지 않습니다.
- 참고: KW 알리미(kw-service)는 전체 공지를 새 글·수정 토픽 두 개로만 나누고 첫 실행 때 모든 토픽을 구독했습니다. 학과 게시판 알림은 없었고 전체 공지, SW중심대학사업단, 기숙사만 다뤘습니다(2026-12-16, `kw-notice-android-v2`, `kw-notice-ios-v1`, `kw-notice-lambda` 코드로 확인).

## 배포

### 국내 VPS (운영 대상, 2026-12-15 결정)
메인테이너가 운영하는 국내 리전 VPS(KLAS+ 사용 데이터 수집·모니터링 서버)에 메인테이너가 배포합니다. CI/CD, 리버스 프록시, 도메인, 컨테이너 네트워크는 메인테이너가 기존 인프라에 맞춰 정합니다(2026-12-16 결정).

이 저장소가 제공하는 것:
- `Dockerfile`: 특정 배포 환경에 묶이지 않는 이미지. amd64/arm64 어느 쪽에서도 빌드됩니다.
- 환경변수·설정 명세: [설정](#설정)의 표, `config/boards.json`, 데이터 볼륨 `/data`(SQLite DB와 `last-run`), API 포트, healthcheck 명령(`last-run`이 45분 넘게 지나면 unhealthy).
- 실행에 참고할 사항: `TZ=Asia/Seoul`, 메모리 512MB면 충분(OCI 운영 기준 약 108MB, DB·API 추가 후 M7에서 다시 잼), FCM 키는 *Firebase Cloud Messaging API Admin* 권한만 가진 서비스 계정으로 메인테이너가 발급, 비밀은 git 밖에 둠.
- DB 백업은 필수가 아닙니다. 공지 데이터는 학교 사이트에서 다시 모을 수 있습니다(기준선부터 다시). 백업한다면 SQLite `.backup`으로 복사합니다.
- 첫 배포는 새 DB로 시작합니다. OCI 서버의 `state.json`은 옮기지 않습니다.

OCI 전용이던 `deploy.yml`, `deploy/`(compose, 배포 스크립트)는 지웠습니다(2026-12-16, M6). 환경과 무관한 healthcheck 스크립트는 `docker/`로 옮겨 이미지의 `HEALTHCHECK`로 씁니다. 실행 명세는 README 「배포 명세」에 있습니다.

### 저장소 이관 (2026-12-16 결정)
공지 서버는 웹뷰 공지 목록·설정 UI·API 계약과 함께 바뀌므로, 별도 저장소가 아니라 kw-service 그룹의 `kw-klas-plus-webview` 저장소 안에서 관리합니다(AI 에이전트 서버 `workers/agent-api`와 같은 모노레포 방식).
- 개발은 지금 저장소(`lmmh202/kw-klas-plus-notice`)에서 하고, 구현이 어느 정도 끝나면 커밋과 기여 이력을 보존해 웹뷰 저장소의 하위 폴더로 옮깁니다(예: `git filter-repo --to-subdirectory-filter`로 경로를 바꾼 뒤 병합).
- 이관 전에 OCI self-hosted runner를 해제하고 OCI 전용 배포 파일을 정리했습니다(2026-12-16).
- 이관 뒤에는 CI(`ci.yml`)를 하위 폴더 경로 기준으로 바꾸고(`paths` 필터, `working-directory`), `AGENTS.md`·`PLAN.md`도 그 폴더로 옮깁니다.
- 이관 시점과 폴더 위치는 [정할 것](#정할-것)입니다.

### OCI dry-run (1차 운영 기록, 2026-12-13~14)
작성자 OCI 서버(오사카, arm64)의 Dockge stack `/opt/stacks/kw-klas-plus-notice`에서 `DRY_RUN=true`로 운영했고, 2026-12-14 보류 결정으로 컨테이너를 멈추고 `deploy` 워크플로를 껐습니다(`gh workflow disable deploy.yml`).

- 이미지는 서버의 self-hosted runner가 직접 빌드했습니다(빌드 `eclipse-temurin:21-jdk-noble`, 실행 `eclipse-temurin:21-jre-noble`, 태그는 커밋 SHA 앞 12자리, 최근 4개 보관).
- compose: `restart: unless-stopped`, `mem_limit: 512m`, `cpus: 0.5`, `DRY_RUN: "true"`를 `environment`에 고정, `./data:/data`, 포트 없음. healthcheck는 `last-run`이 45분 넘게 지나면 unhealthy.
- 결과: 이미지 585MB, 메모리 약 108MB, 기준선 실행 약 4분 30초, 27곳 모두 조회 성공(`sports` 제외 후). `chemng` TLS 정상.
- 저장소는 public이며 fork PR 워크플로는 *Require approval for all external contributors*로 승인 후에만 돕니다. runner를 쓰던 `deploy.yml`은 같은 저장소의 main push 뒤에만 돌았습니다.
- 서버 정리(runner 해제, stack·DB 삭제)는 2026-12-16에 마쳤습니다(M6).

### TLS
- `chemng.kw.ac.kr`은 서버가 중간 인증서를 보내지 않습니다(`openssl` 검증 결과 20, 2026-12-13). 로컬 JDK 21 `HttpClient`와 OCI 컨테이너(Temurin 21 JRE, Ktor Java 엔진)에서 모두 열렸습니다. 국내 VPS에서도 첫 배포 때 확인합니다(M7).
- 열리지 않으면 `-Dcom.sun.security.enableAIAcaIssuers=true` 또는 해당 중간 인증서를 truststore에 추가하는 방법 중 하나를 씁니다. 인증서 검증을 끄지는 않습니다.

### 롤백
- 발송 중단: `DRY_RUN=true`로 바꾸고 재시작하거나 stack을 멈춥니다.
- 버전 롤백: 이전 이미지 태그로 다시 배포합니다. DB 마이그레이션은 앞으로만 가므로, 스키마를 바꾼 버전을 되돌릴 때는 백업한 DB를 함께 되돌립니다.

## 단계

M0~M3은 알림 전용 설계로 진행했고, 2026-12-15 범위 확장으로 M4부터 다시 짰습니다. 2026-12-16 결정(글마다 발송, `LIKE` 검색, 웹뷰 저장소 이관, 배포는 메인테이너)으로 M5~M9를 고쳤습니다.

구현은 TDD로 합니다. 테스트를 먼저 쓰고 실패를 확인한 뒤, 통과할 만큼만 구현하고 정리합니다. 커밋도 이 단위로 나눕니다. DB 테스트는 임시 파일 SQLite로 실제 SQL을 실행하고, API 테스트는 Ktor `testApplication`으로 합니다. 학교 사이트와 FCM은 테스트에서 호출하지 않습니다.

### M0. 저장소 골격
- [x] Gradle Kotlin JVM 프로젝트, `.gitignore`, README (Gradle 9.6.1 wrapper, 버전 카탈로그 `gradle/libs.versions.toml`)
- [x] CI: 빌드와 테스트 (`.github/workflows/ci.yml`, PR과 main push에서 `./gradlew build`. GitHub에서 아직 실행하지 않음)

### M1. 파서
각 항목은 fixture 테스트를 먼저 쓰고 실패를 확인한 뒤 구현합니다.
- [x] 게시판마다 HTML fixture를 한 번만 받아 저장합니다(현재 페이지 1~3개, 사이트맵·RSS 포함). 이후에는 학교 사이트를 다시 호출하지 않습니다.
  - 2026-12-13에 `src/test/resources/fixtures/<boardId>/`로 받았습니다. 게시판마다 1·2페이지, 건축학과 RSS, 미디어커뮤니케이션학부 사이트맵 목차·글 사이트맵·상세 1건으로 모두 56건입니다. 상세 페이지는 764KB라 `<title>`과 `og:` 메타만 남겼습니다.
  - 2026-12-14 정리: 2페이지는 페이지 넘김·고정 공지 반복·실행 시나리오 테스트에 쓰는 8곳(`kw`, `ee`, `ce`, `chem`, `cs`, `ic`, `cni`, `aicon`)만 남기고 지웠습니다. 남은 HTML은 `scripts/trim-fixtures.py`로 `<script>`, `<style>`, 주석, `<svg>`, 반복 공백을 지웠습니다(본문 구조는 그대로). 56건 2.1MB에서 38건 약 1MB가 됐습니다. fixture를 새로 받으면 같은 스크립트로 정리합니다.
- [x] 날짜 파싱 테스트 → 구현(KST): `YYYY-MM-DD`, `YY.MM.DD`, RFC 822, 사이트맵 `lastmod`
- [x] 전체 공지 파서 테스트 → 구현: 고정 공지, 수정일 순 정렬, 카테고리 추출과 매핑, 모르는 카테고리, 제목 정리(카테고리 `<strong>`, `신규게시글`·`Attachment` `<span>` 제거)
- [x] A 파서 테스트 → 구현: 고정 표시 두 방식, 모든 페이지에 반복되는 고정 공지, `<tr>` 누락 HTML(법학부)
- [x] B·B' 파서 테스트 → 구현: `site_type`, 공용 `no` 번호, aicon의 학과명 접두어
- [x] RSS 파서(건축학과) 테스트 → 구현: `공지` 카테고리만, guid, `pubDate`
- [x] Wix 사이트맵 파서(미디어커뮤니케이션학부) 테스트 → 구현: 사이트맵 목차에서 `dynamic-notices-*` 찾기, 상세 주소와 `lastmod`, 상세 `<title>`
- [x] 화학과 파서 테스트 → 구현
- [x] 페이지 주소 테스트 → 구현: 유형별 `tpage`, `CURRENT_PAGE`, `page`
- [x] `boards.json` 검증 테스트 → 구현: boardId 중복, 토픽 이름 규칙, `college`·`excludeIdsFrom` 참조

### M2. 판정, 상태, 발송
각 항목은 Fake(`FakePushSender`, `InMemoryStateStore`, Fake HTTP, 주입한 `Clock`)로 테스트를 먼저 쓰고 실패를 확인한 뒤 구현합니다.
- [x] 새 글 판정 테스트 → 구현: 게시판별 기준선, 고정 공지 포함, 작성일 가드(3일), 0건이면 상태 유지
- [x] 본 ID 집합 테스트 → 구현: 최대 500개, ID별 마지막으로 본 시각, 오래된 것부터 삭제, 매번 보이는 고정 공지는 남음
- [x] 페이지 넘김 테스트 → 구현: 고정 공지를 뺀 이미 본 일반 글이 나오면 멈춤, 최대 3페이지, 기준선은 3페이지 모두
- [x] aicon 겹침 제외 테스트 → 구현: 같은 실행의 학과 글과 학과 본 ID 집합에 있는 `no` 제외, 학과 조회 실패 시 aicon 발송·상태 갱신 미룸
- [x] `MessageBuilder` 테스트 → 구현: 1건/여러 건 문구와 탭 주소, 카테고리 묶음(묶음 발송은 M5에서 글마다 발송으로 바꿈), payload `v`·`external`, Android 채널, iOS `thread-id`, 4KB 제한
- [x] 야간 보류 테스트 → 구현: KST 00~08시 보류, 08시 이후 첫 실행에서 묶어 발송, 켜고 끌 수 있는 설정
- [x] 발송 결과 처리 테스트 → 구현: 토픽 묶음별 상태 기록, 토픽 일부 실패, 일시적/영구 오류, DRY_RUN 상태 갱신
- [x] 조회 예의 테스트 → 구현: 지연·지터, 타임아웃, 재시도, 게시판별 backoff
- [x] `FileStateStore` 테스트 → 구현: 원자적 쓰기(임시 파일 후 rename), 파일이 없거나 깨졌을 때 기준선으로 시작
- [x] 설정 테스트 → 구현: 환경변수 기본값, `config/boards.json`, `BOARDS_FILE`로 덮어쓰기
- [x] `DiscordAlerter` 테스트 → 구현: 경고 조건, 하루 요약, 비밀이 메시지에 들어가지 않음
- [x] `FcmPushSender`: Firebase Admin SDK를 감싸는 얇은 어댑터입니다. 메시지 내용은 `MessageBuilder` 테스트로 검증하고, 실제 발송은 M9에서 확인합니다. FCM 오류를 일시적·영구로 나누는 부분은 단위 테스트를 둡니다
- [x] 실행 1회(`NoticeRunner`) 시나리오 테스트 → 구현: fixture를 돌려주는 Fake HTTP로 기준선부터 하루 요약까지 확인합니다. 게시판 목록을 비운 설정으로 로컬에서 실행해 상태 파일과 `last-run`이 남는 것도 확인했습니다

### M3. 서버에서 dry-run 운영
- [x] Dockerfile, 서버 빌드 워크플로(`deploy.yml`), compose, healthcheck, 배포 스크립트, 로거(`slf4j-simple`, warn 이상)
  - healthcheck 스크립트는 로컬에서 최근·45분 초과·파일 없음 세 경우를 확인했습니다. 이미지 빌드는 서버에서 처음 확인합니다
- [x] self-hosted runner 등록(`infra`의 `scripts/install-runner.sh lmmh202/kw-klas-plus-notice kw-klas-plus-notice`), `/opt/stacks/kw-klas-plus-notice` 준비(`github-runner` 소유, 750), `secrets.env`, GitHub push와 첫 배포
  - 2026-12-13 첫 배포: 이미지 585MB, 메모리 약 108MB, 첫 실행(기준선) 약 4분 30초, 28곳 중 27곳 성공. 실패한 `sports`는 해외 IP 차단으로 확인해 뺐습니다.
- [x] 컨테이너에서 TLS 확인(`chemng` 포함): 첫 실행에서 `chemng` 기준선 30건을 읽었습니다. 추가 설정 없이 열립니다
- [x] ~~`DRY_RUN=true`로 2주 이상 운영합니다.~~ 2026-12-14 보류 결정으로 하루 만에 멈췄습니다(아래 항목은 M7 국내 VPS dry-run에서 확인). 이 기간에 아래를 확인합니다.
  - 게시판별 오탐(옛 글을 새 글로 판정)과 누락, 작성일 가드에 걸린 글
  - 예약 게시처럼 늦게 보이는 글이 있는지
  - 미디어커뮤니케이션학부 사이트맵이 목록 페이지보다 늦게 갱신되는지
  - 실행 시간, 메모리, 네트워크 사용량, 학교 서버 오류 빈도

### M4. DB와 조회 API
- [x] `Notice`에 `author`, `modifiedAt`, `hasAttachment`, `views` 추가: 전체 공지, A 유형, B·B' 유형(조회수, `sports` 첨부), 화학과 파서 fixture 테스트 → 구현(게시판이 주지 않는 필드는 `null`)
- [x] `Database`: 연결, WAL, `user_version` 마이그레이션, 트랜잭션 롤백, 새 버전 DB 거부 테스트 → 구현(`org.xerial:sqlite-jdbc` 3.55.0.0)
- [x] `NoticeRepository`: upsert(처음 본 시각·마지막으로 본 시각), 게시판·카테고리별 목록, 커서 페이지네이션, 고정 공지 먼저, `LIKE` 검색(`%`·`_` 이스케이프), 보관 정리 테스트 → 구현
- [x] `BoardStateRepository`, `OutboxRepository`, `StatsRepository`: 기존 `State`의 수집 상태·backoff·대기열·하루 통계를 테이블로 옮김. 같은 이벤트는 대기열에서 합치고, 실패한 항목은 시도 횟수와 오류를 남김
- [x] `ChangeDetector`: DB 기반 새 글 판정, 기준선(`boards.baseline_at`이 없을 때), 작성일 가드, aicon 겹침. 학과 글과 겹치는 aicon 글은 aicon 글로 저장하지 않고, 페이지 넘김에서는 아는 글로 봅니다
- [x] `CollectRunner`: 기존 `NoticeRunner` 시나리오 테스트를 DB 기반으로 옮김. 공지 저장·대기열·수집 상태·통계를 게시판마다 한 트랜잭션으로. `kwmedia`는 새 글 때 읽은 상세 페이지 제목을 계속 유지. 보관 정리는 하루 한 번
- [x] API: `/v1/boards`, `/v1/notices`, `/v1/notices/search`, `/health` 테스트 → 구현(Ktor Server 3.5.0, CIO 엔진). 응답 모델을 웹뷰 `kwNotice.js` 필드와 대조. `CORS_ORIGINS`, `Cache-Control`
- [x] 설정: `RETENTION`, `API_PORT`, `CORS_ORIGINS` 추가, 코드에 남아 있던 `QUIET_HOURS` 기본값 `true`를 PLAN대로 `false`로 고침. `boards.json` 카테고리에 `defaultSubscribed`(일반·학사, 2026-12-17에 학사만으로 바꿈)
- [x] `state/`, `SeenIds` 제거. last-run 기록은 `LastRunFile`로 분리
- [x] 로컬 실행 확인: 빈 게시판 설정으로 `installDist` 실행 파일을 띄워 `notice.db`·`last-run` 생성, `/health` 200, `/v1/boards`, 잘못된 `limit`의 400을 확인. 조회 주기는 M5 전까지 기존 `POLL_INTERVAL`(전체 15분 일괄)을 씁니다

### M5. 수정 감지, 글마다 발송, 게시판별 주기, 페이지 넘김, backfill
- [x] 수정 판정 테스트 → 구현: 전체 공지만 수정 이벤트, 수정일이 늦어진 경우만(없거나 앞당겨지면 아님), 작성일 가드 없음, 대기열에서 합치기, 기준선·backfill에서는 이벤트 없음. 학과·단과대와 `kwmedia`는 제목·`lastmod`가 바뀌어도 DB만 갱신
- [x] 글마다 발송 테스트 → 구현: 이벤트 하나에 알림 하나, 묶음 문구·목록 탭 주소 제거, payload `noticeId`·`url` 항상 채움, 대기열 항목 단위 커밋, 야간 보류 뒤에도 글마다 발송. 일시적 오류가 난 토픽은 그 실행에서 더 보내지 않고 다음 실행에서 다시 보냄
- [x] 수정 토픽(전체 공지 카테고리만)·payload `event`·알림 문구·Android 채널 `notice-updated`·Android `tag`/iOS `apns-collapse-id`(`boardId`·`noticeId`·이벤트의 SHA-256 앞 16바이트, 32자) 테스트 → 구현. `NoticeEvent`는 `board` 패키지로 옮김
- [x] `Schedule`: 게시판별 다음 조회 시각(전체 공지 10분, 나머지 60분, `boards.json`의 `pollInterval`로 바꿀 수 있음), aicon 묶음, 주기 기준 backoff(60분 주기는 최대 4시간) 테스트 → 구현. 수집 루프는 1분마다 깨어나고 할 일이 있을 때만 0~60초 지터. `POLL_INTERVAL`과 `retry_after` 제거
- [x] `PageWalker`: 수정일 순 게시판의 멈춤 기준(아는 글이면서 수정일이 같은 일반 글), 최대 5페이지 테스트 → 구현. 수정된 옛 글 10건 아래로 밀린 새 글을 찾는 시나리오 포함. 2026-12-18에 페이지의 일반 글이 모두 그럴 때만 멈추도록 고침(같은 날짜 새 글이 다음 페이지로 밀린 시나리오 재현 테스트 먼저)
- [x] `Backfill`: 전체 공지 카테고리별 5페이지·학과 4~5페이지(1~3페이지는 기준선이 읽음), 이벤트 없음, 모르는 옛 글만 저장, 진행 상황 저장과 이어하기, 실행마다 5페이지씩, 실패 시 backoff, aicon은 학과 다음 테스트 → 구현
- [x] 하루 요약에 새 글·수정 발송 수와 backfill 진행 중인 게시판 추가. `/v1/boards` 카테고리에 `updatedTopic`
- [x] 로컬 실행 확인: 빈 게시판 설정으로 `installDist` 실행 파일을 띄워 `/health` 200, `/v1/boards`, `notice.db`·`last-run` 생성, `POLL_INTERVAL`이 있으면 시작하지 않는 것을 확인

### M6. 배포 명세 정리와 웹뷰 저장소 이관
- [x] `Dockerfile`이 환경에 묶이지 않는지 확인하고, 환경변수·볼륨·포트·healthcheck 명세를 README 「배포 명세」에 정리
  - healthcheck 스크립트를 OCI 전용 `deploy/`에서 `docker/`로 옮기고 Dockerfile에 `HEALTHCHECK`를 둠(이미지 안 경로 `/app/healthcheck.sh`는 그대로)
  - 이름 있는 볼륨을 `/data`에 붙이면 root 소유로 만들어져 uid 10001이 DB를 열지 못하던 문제를 로컬 Docker에서 재현하고, 이미지에 `/data`를 uid 10001 소유로 만들어 고침
  - 로컬 Docker(arm64)에서 빈 게시판 설정으로 실행: `healthy`, `/health` 200, `/docs` 기본 404, 메모리 약 106MB
- [x] 첫 배포 전 `sports`를 `boards.json`에 다시 넣기(설정 테스트 먼저 갱신). 예전 항목 그대로 `chem` 다음에 두었고, `RoutesTest`에서 `sports`를 설정에 없는 게시판 예로 쓰던 것은 가상의 ID로 바꿈
- [x] OCI 정리: self-hosted runner 해제, stack·DB 삭제, `deploy.yml`과 `deploy/`의 OCI 전용 파일 제거
  - 2026-12-16: `deploy` 워크플로는 12-14부터 수동으로 꺼져 있었습니다. 서버(`oci-osaka`)에서 runner 서비스를 멈추고 GitHub 등록을 해제한 뒤 `/opt/actions-runner/kw-klas-plus-notice`를 지웠습니다. 멈춰 있던 컨테이너, 이미지 4개(각 585MB), `/opt/stacks/kw-klas-plus-notice`(M3의 `state.json`, `last-run`, `secrets.env` 포함)도 지웠습니다. 같은 서버의 다른 stack과 runner는 그대로입니다
- [ ] 커밋 이력을 보존해 `kw-klas-plus-webview`의 하위 폴더로 이관(시점과 위치는 메인테이너와 정함), CI 경로 조정

### M7. 국내 VPS 배포와 dry-run (메인테이너 배포)
- [ ] 메인테이너가 기존 인프라에 맞춰 배포(CI/CD, 리버스 프록시, 도메인, 컨테이너 네트워크, 비밀). 프록시에서 `POST /v1/keywords` 요청 제한
- [ ] 첫 배포: 새 DB, `chemng` TLS, `sports` 연결 확인(연결되지 않으면 다시 뺌)
- [ ] `DRY_RUN=true`로 2주 이상 운영: 오탐·누락, 수정 감지, backfill 결과, API 응답 속도, 메모리·DB 크기, 학교 서버 오류 빈도. 조회 주기·보관 기간·backfill 깊이는 이 결과로 조정

### M8. 앱·웹 연동 (kw-klas-plus, kw-klas-plus-webview)
- [ ] 새 ADR: 공개 공지 서버 푸시(토픽, payload `v1`, 수정 알림, 글마다 발송). ADR-011("서버 푸시 미도입", 마감 할 일 알림)은 그대로 둡니다. `docs/ARCHITECTURE.md`에 payload 계약과 API 경로 요약(응답 모델은 `openapi.yaml` 링크)
- [ ] Firebase 프로젝트, Android/iOS 앱 등록, APNs 키(메인테이너)
- [ ] 앱: Native 공지 알림 설정 화면(웹뷰 설정에는 진입점만)과 토픽 구독/해제, 알림 탭으로 공지 열기(학교 공지는 기존 인앱 화면, `external`이면 Bridge 없는 별도 인앱 WebView), Android 채널 `notice`·`notice-updated`, iOS `thread-id`
- [ ] 기본 구독: 전체 공지 학사 + 사용자의 학과·단과대. 서버 쪽(일반 `defaultSubscribed` 끔, 학과 이름·게시판 없는 학과 제공)은 반영함(2026-12-17). 앱의 `hakgwa` 맞추기와 첫 구독이 남음
- [ ] 키워드 알림: 서버(매칭·토픽·등록 API·만료·상한, 2026-12-18 조건 발송·본문 제한)는 구현함. 앱의 키워드 설정(입력만으로 등록, 적용 범위는 필요할 때만 바꿈), 적용 범위 게시판의 키워드 토픽 구독(기본 범위는 게시판 구독을 따라감), 하루 한 번 다시 등록이 남음. 계약은 kw-klas-plus ADR-018에 적음
- [ ] 웹뷰: 설정 화면에 공지 알림 진입점, 피드 학교 공지 카드 데이터 소스를 `/v1/notices`로 교체, KLAS+ 자체 공지 목록 페이지
- [ ] 웹뷰 통합 검색과 `/v1/notices/search` 연동 방식 결정(서버 API / 현행 학교 사이트 검색 / 결합)과 적용
- [ ] 웹뷰 `pages/api/crawler/kwNotice.js`의 학교 사이트 크롤링 제거

### M9. 발송 시작
- [ ] `DRY_RUN=false`로 전환
- [ ] Android, iOS 실기기에서 수신, OS 알림 묶음 표시, 탭 동작(학교 도메인, 외부 도메인), 수정 알림 확인

## 정할 것

2026-12-16 답변으로 User-Agent, 수정 감지 범위, 조회 주기, 보관 기간, backfill 깊이, 검색 방식, 묶음 알림(글마다 발송으로 바꿔 탭 주소 문제가 없어짐), 배포 환경, 저장소 위치가 정해졌습니다.

| 항목 | 상태 |
|---|---|
| 웹뷰 저장소 이관 시점(어느 단계까지 마친 뒤)과 모노레포 안 폴더 위치 | 이관 방식(이력 보존, webview 하위 폴더)에 동의하는 답변을 #133에 남겼습니다(2026-12-16). 구현을 마치고 이관할 수 있는 시점에 알리고 정합니다 |
| 웹뷰 통합 검색에서 서버 검색 API를 쓸지, 학교 사이트 검색을 유지할지, 둘을 합칠지 | 웹뷰 구현 단계(M8)에서 따로 논의합니다. 서버는 그 전에 검색 API만 제공합니다 |
| API 문서를 OpenAPI 명세(`openapi.yaml`)와 Swagger UI(기본 꺼짐)로 둘지, 응답 모델의 기준 문서를 이 명세로 할지 | 결정함(2026-12-17). 명세와 Swagger UI(기본 꺼짐)를 두고, 응답 모델의 기준 문서는 이 명세. kw-klas-plus 문서는 링크만 둠 |
| 키워드 알림 방식(정해 둔 키워드 토픽 / 서버가 키워드 문자열만 저장 / 기기에서 거르기) | 서버가 키워드 문자열만 저장하는 방식으로 결정함(2026-12-17). 띄어쓰기 무시, 새 글만. 2026-12-18에 게시판 구독과 독립으로 바꾸고 조건 발송으로 중복을 줄임 |
| 앱 쪽 남은 결정: 설정 화면을 여는 Bridge 메서드 이름, 기기당 키워드 수 상한, 첫 기본 구독을 켜는 시점 | kw-klas-plus ADR-018(PR #138) 「정하지 않은 것」에 (제안)과 함께 남겼습니다. 앱·웹 구현 전에 메인테이너 리뷰로 정합니다 |
| 수정 알림 토픽을 처음부터 구독할지 | 결정함(2026-12-17). 구독한 카테고리를 따라가는 "수정 알림" 스위치 하나, 기본값 켬(「기본 구독」) |
