# kw-klas-plus-notice 계획

광운대학교 전체 공지와 학과·단과대학 공지를 주기적으로 수집해 DB에 쌓고, 새 글과 수정된 글을 FCM 토픽으로 KLAS+ 앱에 알리며, 쌓은 공지를 KLAS+ 피드·공지 목록·검색에 API로 제공하는 서버입니다.

- 기능 제안 이슈: [IceCream0910/kw-klas-plus#133](https://github.com/IceCream0910/kw-klas-plus/issues/133)
- 앱: [IceCream0910/kw-klas-plus](https://github.com/IceCream0910/kw-klas-plus), 웹: [IceCream0910/kw-klas-plus-webview](https://github.com/IceCream0910/kw-klas-plus-webview)

이 문서에서 **(제안)**으로 표시한 것은 아직 메인테이너와 합의하지 않은 설계입니다. 표시가 없는 결정은 #133의 메인테이너 답변([2026-12-14](https://github.com/IceCream0910/kw-klas-plus/issues/133#issuecomment-7692665154), [2026-12-15](https://github.com/IceCream0910/kw-klas-plus/issues/133#issuecomment-7722870047))을 따릅니다. 남은 결정은 [정할 것](#정할-것)에 있습니다.

## 목표와 범위

- **수집**: 전체 공지와 학과·단과대학 게시판 27곳을 게시판별 주기로 조회해 공지 목록을 DB에 쌓습니다(아래 [게시판 목록](#게시판-목록)).
- **알림**: 새 글은 FCM 토픽으로 보냅니다. 수정된 글은 수정 알림 토픽으로 따로 보내서 사용자가 골라 구독합니다.
- **조회 API**: 피드 카드, KLAS+ 자체 공지 목록 페이지(학교·학과·단과대 통합), 게시판 목록, 검색에 쓸 읽기 전용 REST API를 제공합니다. 웹뷰 백엔드(`pages/api/crawler/kwNotice.js`)가 학교 사이트를 따로 크롤링하는 중복을 없앱니다.
- 서버는 사용자 정보를 저장하지 않습니다. 구독 관리는 FCM 토픽에 맡깁니다. API에는 로그인이 없습니다.

범위에 넣지 않는 것:
- 공지 본문과 첨부파일 수집. 목록 페이지에 있는 정보만 저장합니다(본문 검색은 [정할 것](#정할-것)).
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
                    └ outbox 발송 ── 토픽 notice-<boardId>[-updated] / notice-kw-<category>[-updated]
                                       ├ FCM ── Android
                                       └ APNs ── iOS
  API 서버(Ktor Server) ── GET /v1/boards, /v1/notices, /v1/notices/search (읽기 전용)
     └ 웹뷰(피드 카드, 공지 목록 페이지, 검색)
  SQLite (/data/notice.db, WAL)
[앱] 웹뷰 설정 화면에서 고른 토픽을 Bridge로 받아 구독/해제만 수행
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
│  ├─ ChangeDetector.kt DB의 공지와 비교해 새 글·수정 이벤트 판정, 작성일 가드
│  ├─ Overlap.kt        aicon 겹침 제외
│  └─ Backfill.kt       목록 제공용 초기 적재
├─ db/
│  ├─ Database.kt       연결, WAL, 마이그레이션(PRAGMA user_version)
│  ├─ NoticeRepository.kt   공지 upsert·조회·검색·보관 정리
│  ├─ BoardStateRepository.kt  수집 상태, backoff
│  └─ OutboxRepository.kt   발송 대기열
├─ api/
│  ├─ Routes.kt         Ktor Server 라우트
│  └─ Dto.kt            API 응답 모델(계약)
├─ run/CollectRunner.kt 조회 → 판정 → 기록 → 발송 → 정리 → 하루 요약
├─ push/                (기존) PushSender, MessageBuilder, TitleCleaner, QuietHours
├─ alert/Alerter.kt     (기존) Discord 경고, 하루 요약
└─ time/                (기존) Clock, NoticeDates
config/boards.json      게시판 설정 (+ 게시판별 조회 주기)
```

`state/`(JSON 상태 파일)와 `SeenIds`는 DB로 옮기며 없앱니다. 본 ID 집합의 역할은 `notices` 테이블이 맡습니다.

## 스택

| 역할 | 선택 | 비고 |
|---|---|---|
| 언어/런타임 | Kotlin 2.4.0, JDK 21 toolchain | kw-klas-plus 버전 카탈로그와 맞춤 |
| HTTP 클라이언트 | Ktor Client 3.5.0, Java 엔진 | 기존과 같음 |
| API 서버 | Ktor Server 3.5.0, Netty 또는 CIO 엔진, ContentNegotiation(kotlinx.serialization) | 메인테이너 제안. 클라이언트와 같은 Ktor 버전 |
| DB | SQLite, `org.xerial:sqlite-jdbc` **(제안)** | 파일 하나, 별도 DB 서버 없음. 테스트는 임시 파일 DB로 실제 SQL을 실행 |
| DB 접근 | JDBC와 작은 Repository 계층 **(제안)** | 테이블이 3~4개라 ORM(Exposed 등) 없이 SQL을 직접 씁니다. 커지면 다시 검토 |
| 검색 | SQLite FTS5 **(제안)** | 제목·작성 부서 검색. 한국어는 trigram 토크나이저 |
| HTML 파싱 | Jsoup | 기존과 같음 |
| 직렬화 | kotlinx.serialization | `boards.json`, API 응답 |
| 푸시 | Firebase Admin SDK (Java) | 기존과 같음 |
| 테스트 | kotlin-test, 저장한 HTML fixture, Ktor `testApplication` | |
| 빌드 | Gradle (Kotlin DSL) | |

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
| `RETENTION` | 공지 보관 기간 **(제안, 값은 정할 것)** | `365d` |

`POLL_INTERVAL`(전체 15분)은 게시판별 주기(`boards.json`의 `pollInterval`)로 바꿉니다. 학교 서버 보호를 위해 5분 미만은 거부하는 규칙은 그대로 둡니다. `DRY_RUN`, `QUIET_HOURS`는 `true`·`false`가 아니면 시작하지 않습니다.

## 동작 규칙

### 조회
- **게시판별 주기**: 게시판마다 다음 조회 시각을 DB에 두고, 수집 루프는 1분마다 깨어나 시각이 된 게시판만 차례로 조회합니다. **(제안)** 값:

  | 대상 | 주기 | 하루 실행 수 |
  |---|---|---|
  | 전체 공지 `kw` | 10분 | 144 |
  | 학과·단과대 26곳 | 60분 | 24 |
  | 미디어커뮤니케이션학부 `kwmedia`(사이트맵) | 60분 | 24 |

  15분 일괄 조회(하루 약 2,900건)에서 하루 약 1,100~1,300건으로 줄어듭니다(`kw` 실행마다 2~3페이지, 학과 실행마다 대개 1페이지, `kwmedia` 실행마다 사이트맵 2건으로 어림). 학과·단과대는 학교 전체 공지보다 게시 주기가 훨씬 느리다는 메인테이너 의견에 따른 값이며, 정확한 값은 [정할 것](#정할-것)입니다.
- **aicon 묶음**: aicon과 학과 게시판 4곳(`ce`, `cs`, `ic`, `cni`)은 같은 주기로 묶어 한 번에 조회하고, aicon은 항상 그 4곳 다음에 조회합니다. 학과 게시판이 먼저 글을 기록해야 aicon에서 그 글을 거를 수 있습니다.
- 같은 호스트에 동시 요청을 보내지 않습니다. 요청마다 1~3초 무작위 지연, 시각이 된 게시판 묶음의 시작에 0~60초 지터를 둡니다.
- 요청 타임아웃 20초, 재시도 2회(5xx와 네트워크 오류만). 연속 실패한 게시판은 그 게시판의 주기를 기준으로 2배씩 늘립니다(최대 2시간, 60분 주기 게시판은 최대 4시간 **(제안)**). 성공하면 되돌립니다.
- User-Agent: `KLASPlusNoticeBot/1.0 (+https://github.com/IceCream0910/kw-klas-plus)`. KLAS+ 명칭이나 저장소 URL로 외부 시스템에 접근할 때는 메인테이너와 미리 협의하기로 했으므로(2026-12-14), 운영 재개 전에 확인합니다([정할 것](#정할-것)).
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
- **기준선**(DB에 그 게시판의 글이 없을 때)은 최대 페이지까지 모두 읽습니다.

### 초기 적재 (backfill)
알림용 증분 수집은 최근 몇 페이지만 보므로, 목록 API에 충분한 글을 채우려면 처음에 더 깊게 읽어야 합니다(메인테이너 지적: 카테고리별로 충분한 글 확보).

- **(제안)** 게시판을 처음 수집할 때(기준선) 증분 수집과 별도로 backfill을 한 번 돌립니다.
  - 전체 공지: 카테고리별 목록(`srCategoryId=0~10`)을 각각 최대 N페이지 읽습니다. "전체" 목록만 깊게 읽으면 글이 적은 카테고리(병무, 국제교류)가 충분히 채워지지 않습니다.
  - 학과·단과대: 최대 N페이지 읽습니다.
  - N은 [정할 것](#정할-것)입니다(예: 전체 공지 카테고리별 5페이지 = 55회, 학과 5페이지 × 26곳 = 130회).
- backfill은 알림을 만들지 않고, 요청 사이 지연과 지터를 그대로 지킵니다. 여러 실행에 나눠 돌려(예: 실행마다 게시판 몇 곳) 학교 서버에 몰리지 않게 합니다.
- backfill 진행 상황은 게시판별로 DB에 기록해 중간에 멈춰도 이어서 합니다.

### 판정 (새 글·수정)
- **새 글**: DB에 없는(`board_id`, `notice_id`) 글입니다. ID는 문자열입니다(미디어커뮤니케이션학부는 상세 주소, 건축학과 RSS는 guid).
- **수정**: DB에 있는 글의 **수정일이 바뀐** 경우입니다. 목록에 수정일이 있는 게시판만 지원합니다(아래 [게시판별 제공 필드](#게시판별-제공-필드)).
  - 전체 공지는 수정일이 날짜 단위(`YYYY-MM-DD`)라 같은 날 여러 번 고쳐도 수정 이벤트는 그날 한 번입니다.
  - 제목만 바뀐 경우(수정일이 없는 게시판 포함)를 수정으로 볼지는 [정할 것](#정할-것)입니다. 본문만 바뀐 경우는 목록으로 알 수 없어 감지하지 않습니다.
  - 같은 글의 수정 이벤트가 아직 발송 대기열에 있으면 새로 넣지 않고 합칩니다.
- **작성일 가드**: 새 글이어도 작성일이 3일 넘게 지났으면 보내지 않고 저장만 합니다. 보관 기간이 지나 DB에서 지워진 옛 글이 수정으로 다시 올라오는 경우를 막습니다. 수정 이벤트에는 작성일 가드를 쓰지 않습니다(옛 글의 수정이 바로 알리려는 대상).
- **기준선과 backfill**은 이벤트를 만들지 않습니다.
- **고정 공지**도 판정 대상입니다. 같은 글이 고정 공지와 일반 목록에 함께 나오면 파서가 하나로 합칩니다(기존 규칙).
- **aicon**: 학과 게시판 4곳의 DB에 있는 `no`와 같은 글은 aicon 글로 저장하지 않습니다. 학과 게시판 중 하나라도 이번 묶음에서 실패하면 aicon 조회를 미룹니다.
- **게시판을 설정에서 빼면** 그 게시판의 수집 상태와 발송 대기열 항목을 지웁니다. 이미 쌓인 공지는 보관 기간 동안 남기되 API에는 내보내지 않습니다 **(제안)**.
- 파싱 결과가 0건이면 DB를 바꾸지 않고 경고합니다.
- 공지 하나를 저장할 때 `notices` 갱신과 `outbox` 기록은 한 트랜잭션입니다. 중복 발송은 허용하고 누락은 허용하지 않는 원칙을 지킵니다.

### 보관 정책
- **(제안)** 목록에서 마지막으로 본 시각(`last_seen_at`)과 작성일이 모두 보관 기간(`RETENTION`)보다 오래된 글을 하루 한 번 지웁니다. 계속 목록에 보이는 오래된 고정 공지는 지워지지 않습니다.
- 지운 글이 다시 목록에 나오면 새 글로 저장하되, 작성일 가드로 알림은 보내지 않습니다.

### 발송
- 새 글 토픽: 학과·단과대 `notice-<boardId>`, 전체 공지 `notice-kw-<category>`(기존과 같음).
- 수정 토픽 **(제안)**: 새 글 토픽 뒤에 `-updated`를 붙입니다(`notice-kw-academic-updated`). 수정 감지를 지원하는 게시판에만 있습니다. 사용자는 새 글과 수정 알림을 따로 구독합니다.
- 단과대 토픽에는 단과대 자체 글만 보냅니다. 학과와 단과대를 함께 구독해도 같은 글이 두 번 가지 않습니다.
- 같은 토픽의 이벤트 여러 건은 알림 하나로 묶습니다.
- 야간 보류는 기본으로 끕니다(`QUIET_HOURS=false`). 켜면 기존 규칙(KST 00~08시 보류, 08시 이후 첫 실행에서 발송)대로 동작합니다.
- TTL 1일, iOS `apns-expiration` 동일.
- 발송 대기열(`outbox` 테이블)은 토픽 묶음 하나를 보낼 때마다 그 묶음만 지우고 커밋합니다. 일시적 오류는 남겨 다음 실행에서 다시 보내고, 영구 오류는 경고하고 지웁니다(기존 규칙).
- `DRY_RUN=true`이면 발송 대신 로그만 남기고 대기열은 보낸 것처럼 지웁니다.

### 메시지 형식
- notification과 data를 함께 보냅니다.
- data payload **(제안)**: `{v, event, boardId, category, noticeId, title, url, external}`
  - `v`: 계약 버전 `1`. 아직 앱에 반영 전이므로 `event`를 더해도 `1`로 시작합니다.
  - `event`: `new` 또는 `updated`.
  - `category`: 전체 공지의 카테고리 키(`academic` 등). 학과·단과대는 빈 문자열.
  - `noticeId`, `url`: 1건이면 그 글, 여러 건이면 `noticeId`는 빈 문자열이고 `url`은 게시판 목록 주소입니다. 목록 주소를 KLAS+ 자체 공지 목록 페이지로 바꿀지는 [정할 것](#정할-것)입니다.
  - `title`: 정리한 최신 글 제목.
  - `external`: `*.kw.ac.kr`이 아닌 주소(`kwmedia.info`, `kwuarchitecture.com`)이면 `true`. 앱은 이 주소를 **Bridge를 연결하지 않은 별도 인앱 WebView**로 엽니다(2026-12-15 결정). 앱이 도메인으로 다시 검사하는 것과 함께 씁니다.
- Android 알림 채널: 새 글 `notice`, 수정 `notice-updated` **(제안)**. 사용자가 OS 설정에서 수정 알림만 끌 수 있습니다.
- iOS `thread-id`: 토픽 이름.
- 알림 문구:
  - 새 글 1건: 제목 "컴퓨터정보공학부 새 공지", 본문은 글 제목.
  - 새 글 여러 건: "컴퓨터정보공학부 새 공지 3건", 본문 "최신 글 제목 외 2건".
  - 수정 1건: 제목 "학사 공지 수정", 본문은 글 제목. 여러 건: "학사 공지 수정 2건".
  - 전체 공지는 게시판 이름 자리에 카테고리를 씁니다.
- 제목 정리와 100자 자르기는 기존 규칙과 같습니다.

### 조회 API
**(제안)** 읽기 전용, 로그인 없음, JSON. 경로에 `/v1`을 붙여 계약을 버전으로 관리하고, 응답 모델은 kw-klas-plus `docs/ARCHITECTURE.md`에 적습니다.

| 메서드·경로 | 내용 |
|---|---|
| `GET /v1/boards` | 게시판 목록: `boardId`, `name`, `kind`, `college`, `topic`, `updatedTopic`(지원할 때만), 전체 공지 `categories`(키, 이름, 기본 구독 여부), `fields`(제공 필드: `author`, `modifiedAt`, `hasAttachment`). 웹뷰 설정 화면과 공지 목록 필터가 씁니다 |
| `GET /v1/notices?boards=kw,ce&category=academic&cursor=…&limit=20` | 공지 목록. 여러 게시판을 합쳐 최신 순(`coalesce(modifiedAt, postedAt)` 내림차순, 같으면 `postedAt`, `noticeId`)으로 돌려줍니다. 커서 기반 페이지네이션. `pinned=first`이면 고정 공지를 먼저 |
| `GET /v1/notices/search?q=…&boards=…` | 제목·작성 부서 검색(FTS5). 보관 기간 안의 글만 찾습니다 |
| `GET /health` | 마지막 수집 완료 시각, DB 상태 |

- 공지 항목: `boardId`, `noticeId`, `title`, `url`, `category`, `author`, `postedAt`, `modifiedAt`, `hasAttachment`, `views`, `isPinned`, `external`. 게시판이 주지 않는 필드는 `null`입니다.
- 지금 웹뷰 `kwNotice.js`가 돌려주는 필드(`number`, `category`, `title`, `link`, `hasAttachment`, `views`, `createdDate`, `modifiedDate`, `author`, 페이지별 `more`)를 모두 대체할 수 있게 합니다.
- 응답에 `Cache-Control: public, max-age=60`을 둡니다. CORS는 웹뷰 도메인만 허용합니다.
- 외부 공개 방식(VPS의 리버스 프록시, 도메인, 요청 제한)은 메인테이너 VPS 구성에 맞춥니다([정할 것](#정할-것)).

### DB 스키마
**(제안)** SQLite, WAL 모드, `PRAGMA user_version`으로 마이그레이션 버전을 관리합니다.

| 테이블 | 주요 열 | 비고 |
|---|---|---|
| `boards` | `board_id` PK, `next_poll_at`, `consecutive_failures`, `retry_after`, `failure_alerted`, `baseline_at`, `backfill_cursor`, `last_success_at` | 기존 `BoardState`. 게시판 설정 자체는 `boards.json`에 두고 DB에는 수집 상태만 둡니다 |
| `notices` | PK(`board_id`, `notice_id`), `title`, `url`, `category`, `author`, `posted_at`, `modified_at`, `has_attachment`, `views`, `is_pinned`, `first_seen_at`, `last_seen_at` | 인덱스: (`board_id`, 정렬 키), (`category`, 정렬 키). FTS5 가상 테이블 `notices_fts(title, author)` |
| `outbox` | `id` PK, `board_id`, `notice_id`, `event`, `created_at`, `attempts`, `last_error` | 유니크(`board_id`, `notice_id`, `event`)로 같은 이벤트를 합침 |
| `daily_stats` | `date`, `board_id`, `successes`, `failures`, `sent_new`, `sent_updated` | 하루 요약 |

`views`는 실행마다 바뀌므로 갱신만 하고 수정 판정에는 쓰지 않습니다. 지금 피드·검색 화면은 조회수를 쓰지 않지만, 디자인이 바뀔 수 있어 저장하고 API로 제공합니다(2026-12-15 결정).

### 게시판별 제공 필드
목록 페이지에서 얻을 수 있는 필드입니다(2026-12-15, 저장한 fixture로 확인). 본문·상세 페이지를 열지 않는 한 이 범위가 API와 수정 감지의 한계입니다.

| 게시판 | 작성일 | 수정일 | 작성 부서·작성자 | 첨부 표시 | 조회수 |
|---|---|---|---|---|---|
| 전체 공지 `kw` | 있음 | **있음**(날짜 단위) | 있음(예: `글로벌전략팀`) | 있음(`span.ico-file`) | 있음 |
| A 유형(17곳) | 있음(`등록일`) | 없음 | 확인한 `ee`·`biz`·`kwpa`는 `글쓴이`, `law`는 `작성자`. 나머지는 구현 때 fixture로 확인 | 없음 | 있음 |
| B·B' 유형(`ce`, `cs`, `ic`, `cni`, `aicon`, `chemng`) | 있음 | 없음 | 없음(열: 번호·제목·작성일·조회수) | 없음 | 있음 |
| 화학과 `chem` | 있음 | 없음 | 있음(`작성자`) | 없음 | 있음 |
| 미디어커뮤니케이션학부 `kwmedia` | 사이트맵 `lastmod`(수정일) | `lastmod` | 없음 | 없음 | 없음 |
| 건축학과 `kwuarch` | RSS `pubDate` | 없음 | 없음 | 없음 | 없음 |

- 수정 감지는 전체 공지만 확실히 지원합니다. `kwmedia`는 `lastmod`가 수정일이지만 작성일이 따로 없어 새 글과 수정을 구분하기 어렵습니다.
- A·B 유형의 첨부 표시는 목록에 없습니다(fixture에서 첨부 아이콘을 찾지 못함). 해당 필드는 `null`입니다.

### 경고와 상태 확인 (Discord)
기존 규칙을 유지합니다.
- HTTP 4xx·5xx는 첫 실패에, 타임아웃·네트워크 오류는 3번 연속일 때 경고. 연속 실패 동안 한 번만.
- 파싱 결과 0건, DB 열기·마이그레이션 실패, FCM 발송 실패, 매핑에 없는 카테고리.
- 하루 1회 요약(오전 9시 이후 첫 실행): 새 글·수정 발송 수, 대기열, 게시판별 실패, backfill 진행 상황.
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

`sports.kw.ac.kr`(114.203.87.122, 이 게시판만 쓰는 KT 회선)은 해외에서 오는 연결을 받지 않습니다. 그래서 OCI 오사카 서버에서 조회할 수 없어 `boards.json`에서 뺐습니다(2026-12-13). 운영 서버가 국내 VPS로 바뀌어 다시 포함합니다(2026-12-15 결정).

- 서버: TCP 443·80 모두 응답 없이 타임아웃. TCP traceroute는 KT 망(58.120.224.214)까지 가고 그 뒤로 응답이 없습니다. 같은 서버에서 다른 학교 서버(61.111.6.200 등)는 정상입니다.
- check-host.net 12개국 노드(일본, 홍콩, 싱가포르, 베트남, 인도네시아, 인도, 미국, 캐나다, 독일, 영국, 프랑스, 네덜란드): `sports`는 모두 타임아웃. 같은 노드에서 `korean.kw.ac.kr`은 네덜란드를 뺀 11곳이 연결됨.
- 국내 가정망(로컬)에서는 0.07초에 200으로 열립니다.
- 국내 클라우드 IP도 막는지는 확인하지 않았습니다. 국내 VPS에서는 열릴 것으로 보고 `boards.json`에 다시 넣고, 첫 배포 때 연결되는지 확인합니다. 그 VPS에서도 연결되지 않으면 다시 빼고 이 절에 결과를 적습니다. 게시판 전체 글은 19건(2026-12-13)입니다.
- 다시 넣을 때는 `BoardConfigTest`의 「스포츠융합과학과는 조회하지 않는다」 테스트를 「포함한다」로 먼저 바꿔 실패를 확인하고, `BoardConfigTest`·`AppConfigTest`의 게시판 수 기대값을 27에서 28로 바꿉니다. 파서는 B' fixture 테스트가 이미 `sports` fixture를 씁니다.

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
| 일반 | 0 | `notice-kw-general` | 켜짐 |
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

앱은 처음에 일반·학사만 구독하고, 나머지 카테고리는 사용자가 설정에서 켤 수 있게 합니다. 기본 구독은 앱 설정이라 서버 동작에는 영향이 없습니다.

## 배포

### 국내 VPS (운영 대상, 2026-12-15 결정)
메인테이너가 운영하는 국내 리전 VPS(KLAS+ 사용 데이터 수집·모니터링 서버)에 배포합니다. 구성은 VPS에 맞춰 정하며, 아래는 **(제안)**입니다.

- 이미지는 지금 `Dockerfile`을 그대로 씁니다. VPS 아키텍처(amd64/arm64)에 맞춰 빌드합니다.
- compose: `restart: unless-stopped`, 메모리·CPU 제한, `TZ=Asia/Seoul`, `./data:/data`(SQLite DB와 `last-run`), API 포트는 VPS의 리버스 프록시 네트워크에만 엽니다.
- 비밀(`DISCORD_WEBHOOK_URL`, FCM 서비스 계정 키)은 VPS의 git 밖 파일로 둡니다. FCM 키는 *Firebase Cloud Messaging API Admin* 권한만 가진 서비스 계정으로 메인테이너가 발급합니다.
- DB 백업: `data/notice.db`를 하루 한 번 SQLite `.backup`으로 복사합니다. 공지 데이터는 학교 사이트에서 다시 모을 수 있으므로 백업이 없어도 복구는 가능합니다(기준선부터 다시).
- CI/CD 방식(self-hosted runner, 레지스트리 경유 등), 저장소를 메인테이너 계정으로 옮길지는 [정할 것](#정할-것)입니다.
- 첫 배포는 새 DB로 시작합니다. OCI 서버의 `state.json`은 옮기지 않습니다.

### OCI dry-run (1차 운영 기록, 2026-12-13~14)
작성자 OCI 서버(오사카, arm64)의 Dockge stack `/opt/stacks/kw-klas-plus-notice`에서 `DRY_RUN=true`로 운영했고, 2026-12-14 보류 결정으로 컨테이너를 멈추고 `deploy` 워크플로를 껐습니다(`gh workflow disable deploy.yml`).

- 이미지는 서버의 self-hosted runner가 직접 빌드했습니다(빌드 `eclipse-temurin:21-jdk-noble`, 실행 `eclipse-temurin:21-jre-noble`, 태그는 커밋 SHA 앞 12자리, 최근 4개 보관).
- compose: `restart: unless-stopped`, `mem_limit: 512m`, `cpus: 0.5`, `DRY_RUN: "true"`를 `environment`에 고정, `./data:/data`, 포트 없음. healthcheck는 `last-run`이 45분 넘게 지나면 unhealthy.
- 결과: 이미지 585MB, 메모리 약 108MB, 기준선 실행 약 4분 30초, 27곳 모두 조회 성공(`sports` 제외 후). `chemng` TLS 정상.
- 저장소는 public이며 fork PR 워크플로는 *Require approval for all external contributors*로 승인 후에만 돕니다. runner를 쓰는 `deploy.yml`은 같은 저장소의 main push 뒤에만 돕니다. 외부 PR을 승인하기 전에 `.github/workflows/` 변경 여부를 확인합니다.
- 서버 정리(runner 해제, stack·DB 삭제)는 국내 VPS 배포가 정해진 뒤 합니다.

### TLS
- `chemng.kw.ac.kr`은 서버가 중간 인증서를 보내지 않습니다(`openssl` 검증 결과 20, 2026-12-13). 로컬 JDK 21 `HttpClient`와 OCI 컨테이너(Temurin 21 JRE, Ktor Java 엔진)에서 모두 열렸습니다. 국내 VPS에서도 첫 배포 때 확인합니다.
- 열리지 않으면 `-Dcom.sun.security.enableAIAcaIssuers=true` 또는 해당 중간 인증서를 truststore에 추가하는 방법 중 하나를 씁니다. 인증서 검증을 끄지는 않습니다.

### 롤백
- 발송 중단: `DRY_RUN=true`로 바꾸고 재시작하거나 stack을 멈춥니다.
- 버전 롤백: 이전 이미지 태그로 다시 배포합니다. DB 마이그레이션은 앞으로만 가므로, 스키마를 바꾼 버전을 되돌릴 때는 백업한 DB를 함께 되돌립니다.

## 단계

M0~M3은 알림 전용 설계로 진행했고, 2026-12-15 범위 확장으로 M4부터 다시 짰습니다.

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
- [x] `MessageBuilder` 테스트 → 구현: 1건/여러 건 문구와 탭 주소, 카테고리 묶음, payload `v`·`external`, Android 채널, iOS `thread-id`, 4KB 제한
- [x] 야간 보류 테스트 → 구현: KST 00~08시 보류, 08시 이후 첫 실행에서 묶어 발송, 켜고 끌 수 있는 설정
- [x] 발송 결과 처리 테스트 → 구현: 토픽 묶음별 상태 기록, 토픽 일부 실패, 일시적/영구 오류, DRY_RUN 상태 갱신
- [x] 조회 예의 테스트 → 구현: 지연·지터, 타임아웃, 재시도, 게시판별 backoff
- [x] `FileStateStore` 테스트 → 구현: 원자적 쓰기(임시 파일 후 rename), 파일이 없거나 깨졌을 때 기준선으로 시작
- [x] 설정 테스트 → 구현: 환경변수 기본값, `config/boards.json`, `BOARDS_FILE`로 덮어쓰기
- [x] `DiscordAlerter` 테스트 → 구현: 경고 조건, 하루 요약, 비밀이 메시지에 들어가지 않음
- [x] `FcmPushSender`: Firebase Admin SDK를 감싸는 얇은 어댑터입니다. 메시지 내용은 `MessageBuilder` 테스트로 검증하고, 실제 발송은 M5에서 확인합니다. FCM 오류를 일시적·영구로 나누는 부분은 단위 테스트를 둡니다
- [x] 실행 1회(`NoticeRunner`) 시나리오 테스트 → 구현: fixture를 돌려주는 Fake HTTP로 기준선부터 하루 요약까지 확인합니다. 게시판 목록을 비운 설정으로 로컬에서 실행해 상태 파일과 `last-run`이 남는 것도 확인했습니다

### M3. 서버에서 dry-run 운영
- [x] Dockerfile, 서버 빌드 워크플로(`deploy.yml`), compose, healthcheck, 배포 스크립트, 로거(`slf4j-simple`, warn 이상)
  - healthcheck 스크립트는 로컬에서 최근·45분 초과·파일 없음 세 경우를 확인했습니다. 이미지 빌드는 서버에서 처음 확인합니다
- [x] self-hosted runner 등록(`infra`의 `scripts/install-runner.sh lmmh202/kw-klas-plus-notice kw-klas-plus-notice`), `/opt/stacks/kw-klas-plus-notice` 준비(`github-runner` 소유, 750), `secrets.env`, GitHub push와 첫 배포
  - 2026-12-13 첫 배포: 이미지 585MB, 메모리 약 108MB, 첫 실행(기준선) 약 4분 30초, 28곳 중 27곳 성공. 실패한 `sports`는 해외 IP 차단으로 확인해 뺐습니다.
- [x] 컨테이너에서 TLS 확인(`chemng` 포함): 첫 실행에서 `chemng` 기준선 30건을 읽었습니다. 추가 설정 없이 열립니다
- [x] ~~`DRY_RUN=true`로 2주 이상 운영합니다.~~ 2026-12-14 보류 결정으로 하루 만에 멈췄습니다(아래 항목은 M6 국내 VPS dry-run에서 확인). 이 기간에 아래를 확인합니다.
  - 게시판별 오탐(옛 글을 새 글로 판정)과 누락, 작성일 가드에 걸린 글
  - 예약 게시처럼 늦게 보이는 글이 있는지
  - 미디어커뮤니케이션학부 사이트맵이 목록 페이지보다 늦게 갱신되는지
  - 실행 시간, 메모리, 네트워크 사용량, 학교 서버 오류 빈도

### M4. DB와 조회 API
- [ ] `Notice`에 `author`, `modifiedAt`, `hasAttachment`, `views` 추가: 전체 공지와 A 유형·화학과 파서 fixture 테스트 → 구현(게시판이 주지 않는 필드는 `null`)
- [ ] `Database`: 연결, WAL, `user_version` 마이그레이션 테스트 → 구현
- [ ] `NoticeRepository`: upsert(처음 본 시각·마지막으로 본 시각), 게시판·카테고리별 목록, 커서 페이지네이션, FTS5 검색, 보관 정리 테스트 → 구현
- [ ] `BoardStateRepository`, `OutboxRepository`: 기존 `State`의 수집 상태·backoff·대기열을 테이블로 옮김
- [ ] `ChangeDetector`: DB 기반 새 글 판정, 기준선, 작성일 가드, aicon 겹침(기존 `NewNoticeDetector` 테스트를 DB 기반으로 옮김)
- [ ] `CollectRunner`: 기존 `NoticeRunner` 시나리오 테스트를 DB 기반으로 옮김. 공지 저장과 대기열 기록을 한 트랜잭션으로
- [ ] API: `/v1/boards`, `/v1/notices`, `/v1/notices/search`, `/health` 테스트 → 구현. 응답 모델을 웹뷰 `kwNotice.js` 필드와 대조
- [ ] `state/`, `SeenIds` 제거

### M5. 수정 감지, 게시판별 주기, 페이지 넘김, backfill
- [ ] 수정 판정 테스트 → 구현: 수정일 변경, 같은 날 여러 번 수정, 대기열에서 합치기, 기준선·backfill에서는 이벤트 없음
- [ ] 수정 토픽·payload `event`·알림 문구·Android 채널 `notice-updated` 테스트 → 구현
- [ ] `Schedule`: 게시판별 다음 조회 시각, aicon 묶음, 주기 기준 backoff 테스트 → 구현
- [ ] `PageWalker`: 수정일 순 게시판의 멈춤 기준(아는 글이면서 수정일이 같은 일반 글), 최대 5페이지 테스트 → 구현. 수정된 옛 글 10건 아래로 밀린 새 글을 찾는 시나리오 포함
- [ ] `Backfill`: 전체 공지 카테고리별·학과 N페이지, 이벤트 없음, 진행 상황 저장과 이어하기, 실행마다 나눠 돌리기 테스트 → 구현
- [ ] 하루 요약에 수정 발송 수와 backfill 진행 상황 추가

### M6. 국내 VPS 배포와 dry-run
- [ ] VPS 배포 구성(compose, 비밀, 리버스 프록시, CI/CD)을 메인테이너와 정해 적용
- [ ] 첫 배포 전 `sports`를 `boards.json`에 다시 넣기(설정 테스트 먼저 갱신)
- [ ] 첫 배포: 새 DB, `chemng` TLS, `sports` 연결 확인(연결되지 않으면 다시 뺌)
- [ ] `DRY_RUN=true`로 2주 이상 운영: 오탐·누락, 수정 감지, backfill 결과, API 응답 속도, 메모리·DB 크기, 학교 서버 오류 빈도

### M7. 앱·웹 연동 (kw-klas-plus, kw-klas-plus-webview)
- [ ] 새 ADR: 공개 공지 서버 푸시(토픽, payload `v1`, 수정 알림). ADR-011("서버 푸시 미도입", 마감 할 일 알림)은 그대로 둡니다. `docs/ARCHITECTURE.md`에 API 응답 모델과 payload 계약
- [ ] Firebase 프로젝트, Android/iOS 앱 등록, APNs 키(메인테이너)
- [ ] 앱: 토픽 구독/해제 Bridge, 알림 탭으로 공지 열기(학교 공지는 기존 인앱 화면, `external`이면 Bridge 없는 별도 인앱 WebView), Android 채널 `notice`·`notice-updated`, iOS `thread-id`
- [ ] 웹뷰: 설정 화면(게시판·카테고리·수정 알림 선택, `/v1/boards`), 피드 학교 공지 카드 데이터 소스를 `/v1/notices`로 교체, KLAS+ 자체 공지 목록 페이지, 검색 연결
- [ ] 웹뷰 `pages/api/crawler/kwNotice.js`의 학교 사이트 크롤링 제거

### M8. 발송 시작
- [ ] `DRY_RUN=false`로 전환
- [ ] Android, iOS 실기기에서 수신, 묶음 표시, 탭 동작(학교 도메인, 외부 도메인), 수정 알림 확인

## 정할 것

| 항목 | 상태 |
|---|---|
| User-Agent에 KLAS+ 명칭(`KLASPlusNoticeBot`)과 kw-klas-plus 저장소 URL을 그대로 쓸지 | 메인테이너 확인 필요. 수집 재개 전에 정합니다 |
| 수정 감지 범위: 전체 공지만(수정일 있음) / 제목 변경까지 수정으로 볼지 / `kwmedia` 포함 여부 | 목록에 수정일이 있는 곳은 전체 공지뿐입니다. 메인테이너와 정합니다 |
| 게시판별 조회 주기(제안: 전체 공지 10분, 학과·단과대 60분) | 메인테이너와 정합니다 |
| 공지 보관 기간(제안: 365일) | 메인테이너와 정합니다 |
| backfill 깊이(제안: 전체 공지 카테고리별 5페이지, 학과 5페이지) | 피드·목록 페이지에 필요한 양에 맞춰 정합니다 |
| 검색 범위: 보관 기간 안의 제목·작성 부서만 / 지금처럼 학교 사이트 검색으로 전체 기간을 찾을지 | 지금 웹뷰는 학교 사이트 검색(`searchKey` 1~4)을 그대로 씁니다. DB 검색으로 바꾸면 보관 기간 밖의 글은 찾지 못합니다 |
| 여러 건 묶음 알림의 탭 주소: 학교 게시판 목록 / KLAS+ 자체 공지 목록 페이지 | 자체 목록 페이지가 생기면 그쪽이 자연스럽습니다 |
| API 공개 방식: 도메인, 리버스 프록시, CORS 허용 도메인, 요청 제한 | 메인테이너 VPS 구성에 맞춥니다 |
| VPS 배포 방식(CI/CD, 이미지 빌드 위치, 비밀 전달)과 저장소를 메인테이너 계정으로 옮길지 | 메인테이너와 정합니다. 옮기기 전에 OCI self-hosted runner를 뗍니다 |
