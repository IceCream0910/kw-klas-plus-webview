# kw-klas-plus-notice 계획

광운대학교 전체 공지와 학과·단과대학 공지를 주기적으로 조회하고, 새 글이 올라오면 FCM 토픽으로 KLAS+ 앱에 푸시 알림을 보내는 서버입니다.

- 기능 제안 이슈: [IceCream0910/kw-klas-plus#133](https://github.com/IceCream0910/kw-klas-plus/issues/133)
- 앱: [IceCream0910/kw-klas-plus](https://github.com/IceCream0910/kw-klas-plus), 웹: [IceCream0910/kw-klas-plus-webview](https://github.com/IceCream0910/kw-klas-plus-webview)

## 목표와 범위

- 사용자는 전체 공지, 학과 공지, 또는 둘 다를 골라 새 글 알림을 받습니다.
- 지원 범위는 전체 공지와 공지 게시판이 있는 학과·단과대학 26곳입니다(아래 [게시판 목록](#게시판-목록)). 게시판이 있는 27곳 중 스포츠융합과학과는 서버에서 접근할 수 없어 뺐습니다.
- 서버는 사용자 정보를 저장하지 않습니다. 구독 관리는 FCM 토픽에 맡깁니다.
- 받는 요청이 없는 구조입니다. 공개 포트, API, DNS는 두지 않습니다.

범위에 넣지 않는 것:
- 공지 본문 수집, 검색, 보관
- 사용자별 설정 저장, 로그인
- 게시판이 없는 학과(9곳)
- 스포츠융합과학과(`sports`): 게시판 서버가 해외 IP의 연결을 막습니다(아래 [스포츠융합과학과](#스포츠융합과학과-제외)).

## 구조

```
[cloud 서버: kw-klas-plus-notice 컨테이너, TZ=Asia/Seoul]
  15분 간격 ── 게시판 목록 조회 (봇 UA)
               └ 새 글 = 게시판별 "이미 본 ID 집합"에 없는 글 (+ 작성일 가드)
                    └ (KST 00~08시면 보류 후 08시에 발송)
                         └ FCM 발송 ── 토픽 notice-<boardId> / notice-kw-<category>
                                          ├ FCM ── Android
                                          └ APNs ── iOS
[앱] 설정에 따라 토픽 구독/해제만 수행
```

```
src/main/kotlin/
├─ Main.kt              설정 읽기 → 부품 연결 → 주기 루프(시작 지터, 예외가 나도 계속)
├─ board/
│  ├─ Board.kt          boardId, name, kind, type, url, listUrl, topic, siteType, charset, college, excludeIdsFrom, categories
│  ├─ BoardConfig.kt    boards.json 읽기와 검증
│  ├─ Notice.kt         boardId, id(String), title, url, postedAt, isPinned, category
│  ├─ NoticeParser.kt   interface: parse(html): List<Notice>
│  ├─ NoticeParsers.kt  유형에 맞는 파서 선택
│  ├─ PageUrls.kt       유형별 페이지 주소, 최대 페이지 수
│  └─ parser/           유형별 구현 (KwMain, TypeA, TypeB, WixRss, WixSitemap, ChemCms)
├─ config/AppConfig.kt  환경변수, boards.json 읽기
├─ fetch/
│  ├─ Fetcher.kt        Ktor Client(Java 엔진), UA, 타임아웃, 재시도, 게시판 charset으로 디코딩
│  ├─ Pacing.kt         요청 사이 지연, 실행 시작 지터, 게시판별 backoff
│  └─ Sleeper.kt        테스트에서 기다리지 않도록 주입
├─ detect/
│  ├─ SeenIds.kt        본 ID 집합(마지막으로 본 시각, 최대 500개)
│  ├─ NewNoticeDetector.kt  기준선, 작성일 가드, 제외 ID
│  ├─ PageWalker.kt     페이지 넘김
│  └─ Overlap.kt        aicon 겹침 제외 ID
├─ run/
│  ├─ PageSource.kt     게시판 조회·파싱(사이트맵 목차, 상세 제목 포함), 요청마다 지연
│  └─ NoticeRunner.kt   실행 1회: 조회 → 판정 → 대기열 → 발송 → 하루 요약 → 실행 시각 기록
├─ state/
│  ├─ State.kt          게시판별 본 ID·연속 실패·backoff, 발송 대기열, 하루 통계
│  └─ StateStore.kt     interface → FileStateStore / InMemoryStateStore(테스트)
├─ push/
│  ├─ PushSender.kt     interface → FcmPushSender / DryRunPushSender / FakePushSender(테스트)
│  ├─ MessageBuilder.kt 묶음 알림, payload
│  ├─ TitleCleaner.kt   제목 정리
│  └─ QuietHours.kt     KST 00~08시 보류
├─ alert/Alerter.kt     interface → DiscordAlerter / LogAlerter (경고, 하루 요약)
└─ time/
   ├─ Clock.kt          테스트에서 시각을 바꿀 수 있게 주입
   └─ NoticeDates.kt    게시판별 날짜 형식 → KST 날짜
config/boards.json      게시판 설정 (classpath 리소스로 이미지에 포함, BOARDS_FILE로 덮어쓰기 가능)
```

## 스택

| 역할 | 선택 | 비고 |
|---|---|---|
| 언어/런타임 | Kotlin 2.4.0, JDK 21 toolchain | kw-klas-plus 버전 카탈로그와 맞춤 |
| HTTP | Ktor Client 3.5.0, Java 엔진 | KLAS+ 앱과 같은 라이브러리. Java 엔진은 JDK `HttpClient`를 쓰며, 로컬에서 `chemng`까지 열린 구현입니다 |
| HTML 파싱 | Jsoup | `<tr>` 누락 같은 깨진 HTML도 처리 |
| XML | Jsoup XML 파서 | 건축학과 RSS, 미디어커뮤니케이션학부 사이트맵 |
| 직렬화 | kotlinx.serialization | 상태 파일, `boards.json` |
| 푸시 | Firebase Admin SDK (Java) | 이미지 크기나 메모리가 문제가 되면 FCM HTTP v1 직접 호출로 교체 |
| 테스트 | kotlin-test, 저장한 HTML fixture | |
| 빌드 | Gradle (Kotlin DSL) | arm64 이미지 |

Spring Boot는 쓰지 않습니다. API와 DB가 없고 주기 실행 하나뿐이라 순수 Kotlin으로 충분합니다. 나중에 API가 필요해지면 다시 검토합니다.

조사 기준(2026-12-13): `english`를 제외한 게시판은 UTF-8입니다. `english`는 `<meta charset=utf-8>`을 선언하지만 실제로는 CP949로 보내므로 `boards.json`에 `"charset": "x-windows-949"`를 둡니다. 그래서 `Fetcher`는 HTTP 헤더나 `<meta>`가 아니라 게시판 설정의 `charset`으로 디코딩하고, 파서는 디코딩된 문자열을 받습니다. `archi`, `elcomm`은 게시판 표 밖의 주석·메뉴에만 CP949 바이트가 섞여 있어 UTF-8로 읽습니다. `chemng`을 제외한 게시판은 인증서 체인이 정상입니다. 컨테이너 JRE를 jlink로 줄일 때는 `x-windows-949`가 들어 있는 `jdk.charsets` 모듈을 넣습니다.

## 설정

| 환경변수 | 내용 | 기본값 |
|---|---|---|
| `DRY_RUN` | `true`이면 발송하지 않고 로그만 남깁니다 | `true` |
| `GOOGLE_APPLICATION_CREDENTIALS` | FCM 서비스 계정 키 파일 경로 | 없음 (`DRY_RUN=false`일 때 필수) |
| `DISCORD_WEBHOOK_URL` | 경고·요약 webhook | 없음 (없으면 로그만) |
| `STATE_DIR` | 상태 파일, 마지막 실행 시각 파일 위치 | `/data` |
| `POLL_INTERVAL` | 조회 간격(Kotlin `Duration` 형식, 예: `15m`, `1h`). 학교 서버 보호를 위해 5분 미만은 거부합니다 | `15m` |
| `BOARDS_FILE` | 게시판 설정 파일 | 이미지 안의 `config/boards.json` |
| `QUIET_HOURS` | `true`이면 KST 00~08시에 찾은 글을 08시 이후에 보냅니다 | `true` |

`DRY_RUN`, `QUIET_HOURS`는 `true`·`false`가 아니면 시작하지 않습니다. 오타로 발송이 켜지거나 꺼지지 않게 합니다.

## 동작 규칙

### 조회
- 기본 간격은 15분입니다. 게시판을 하나씩 차례로 조회하고, 같은 호스트에는 요청을 동시에 보내지 않습니다.
- 조회 순서는 전체 공지 → 학과 → 단과대입니다. aicon은 항상 학과 게시판 다음에 조회됩니다.
- 요청마다(게시판 사이, 페이지 사이, 사이트맵·상세 요청 포함) 1~3초 무작위 지연을 둡니다. 한 실행의 시작 시각에도 0~60초 지터를 둡니다.
- 요청 타임아웃은 20초, 재시도는 2회입니다(5xx와 네트워크 오류만, 4xx는 재시도하지 않음). 같은 게시판이 연속으로 실패하면 그 게시판만 조회 간격을 15분, 30분, 1시간, 2시간으로 늘립니다(최대 2시간). 성공하면 되돌립니다.
- 15분 간격이면 하루 약 2,900건을 요청합니다.
- User-Agent는 `KLASPlusNoticeBot/1.0 (+https://github.com/IceCream0910/kw-klas-plus)`입니다. `www.kw.ac.kr`은 `curl`, `python-requests` 기본 UA를 HTTP 400으로 거부합니다.
- 페이지는 **이미 본 일반 글이 나올 때까지, 최대 3페이지**까지 조회합니다. 고정 공지는 이 판단에서 뺍니다. A 유형은 고정 공지가 모든 페이지에 반복되기 때문입니다(전자공학과 2페이지에도 같은 고정 공지 22건). 고정 공지가 많아 1페이지에 일반 글이 적은 게시판(예: 컴퓨터정보공학부는 10건 중 9건이 고정)과, 짧은 시간에 글이 많이 올라온 경우를 함께 처리합니다.
- 기준선을 잡을 때(본 ID 집합이 빈 게시판)는 멈출 기준이 없으므로 3페이지를 모두 읽습니다.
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
- 주소는 HTTPS와 포트 없는 주소를 씁니다(학교 안내 페이지의 `http://`, `:501` 포트는 쓰지 않음).

### 새 글 판정
- 게시판마다 **이미 본 ID 집합**(최대 500개)을 저장하고, 집합에 없는 글을 새 글로 봅니다. ID는 문자열로 다룹니다. 미디어커뮤니케이션학부는 상세 주소, 건축학과 RSS는 문자열 guid라 숫자 비교를 쓸 수 없습니다. 이 방식은 "ID가 작성 순서대로 커진다"는 가정에도 기대지 않습니다.
- 집합의 각 ID에는 **목록에서 마지막으로 본 시각**을 기록하고, 실행마다 목록에 보인 글은 이 시각을 갱신합니다. 500개를 넘으면 이 시각이 가장 오래된 것부터 지웁니다. 매번 보이는 오래된 고정 공지가 지워졌다가 새 글로 다시 잡히는 일을 막습니다.
- **고정 공지도 판정 대상입니다.** 새 글이 곧바로 고정되는 경우가 많습니다.
- 한 페이지에 같은 글이 고정 공지와 일반 목록에 함께 나오면(인문사회과학대학 1페이지의 고정 5건) 파서가 글 하나로 합치고 일반 글로 봅니다. 페이지 넘김에서 멈출 곳을 일반 글로 정하기 때문입니다.
- **작성일 가드**: 새 글로 판정되어도 작성일이 3일 넘게 지났으면 보내지 않고 집합에만 넣습니다. 수정으로 위로 올라온 옛 글(전체 공지는 수정일 순), 상태 파일 손상을 막습니다. 날짜는 KST 기준이며 형식이 게시판마다 다릅니다: 대부분 `YYYY-MM-DD`, 화학과 `YY.MM.DD`, 건축학과 RSS는 RFC 822 `pubDate`, 미디어커뮤니케이션학부는 사이트맵 `lastmod`(수정일).
- **기준선은 게시판별로 잡습니다.** 처음 실행할 때, 상태 파일이 없을 때, 게시판을 새로 추가했을 때는 그 게시판의 현재 글을 모두 집합에 넣고 알림을 보내지 않습니다.
- **게시판을 설정에서 빼면** 다음 실행에서 상태를 불러올 때 그 게시판의 본 ID·실패 기록과 하루 통계를 지웁니다. 하루 요약에도 나오지 않습니다. 대기열에 남은 그 게시판의 글은 보내지 않고 뺍니다. 다시 넣으면 기준선부터 잡습니다.
- 파싱 결과가 0건이면 상태를 바꾸지 않고 경고를 보냅니다.
- 인공지능융합대학(`aicon`)은 학과 게시판 4곳(`ce`, `cs`, `ic`, `cni`)을 조회한 뒤에 조회합니다. 같은 실행에서 받은 학과 글의 `no`와 **학과 게시판의 본 ID 집합**을 합쳐, 여기에 있는 `no`는 뺍니다. 학과 게시판 중 하나라도 조회에 실패하면 그 실행에서는 aicon의 발송과 상태 갱신을 모두 미룹니다.
- 전체 공지는 "전체" 목록을 한 번만 조회하고, 글마다 `<strong class='category'>[학사]</strong>`에서 카테고리를 읽습니다. 카테고리별로 따로 조회하지 않습니다.

### 발송
- 학과·단과대 게시판의 토픽은 `notice-<boardId>`입니다(예: `notice-ce`, `notice-aicon`). 여러 전공이 같이 쓰는 게시판은 토픽 하나로 묶습니다.
- 단과대 토픽에는 단과대 자체 글만 보냅니다(아래 [단과대학 공지](#단과대학-공지)). 학과와 단과대를 함께 구독해도 같은 글이 두 번 가지 않습니다.
- 전체 공지는 카테고리마다 토픽을 둡니다(`notice-kw-<category>`, 아래 [전체 공지 카테고리](#전체-공지-카테고리)). 글 하나는 자기 카테고리 토픽 하나로만 나갑니다. "전체" 전용 토픽은 두지 않으므로, 앱이 여러 카테고리를 구독해도 같은 글이 두 번 가지 않습니다.
- 같은 토픽에 새 글이 여러 개면 알림 하나로 묶습니다. 학과는 게시판 단위(예: "컴퓨터정보공학부 새 공지 3건"), 전체 공지는 카테고리 단위(예: "학사 새 공지 2건")입니다.
- **야간 보류**: KST 00~08시에 찾은 새 글은 상태에 보류해 두었다가 08시 이후 첫 실행에서 토픽별로 묶어 보냅니다. 마감 알림의 야간 발송 제한(kw-klas-plus ADR-011)과 같은 시간대입니다.
- 메시지 보관 기간(TTL)은 1일로 둡니다. 오래된 공지 알림은 의미가 없습니다.
- 새 글은 찾은 즉시 본 ID 집합에 넣고 **발송 대기열**(상태 파일의 `outbox`)에 넣은 뒤 상태를 저장합니다. 발송은 대기열을 토픽별로 묶어 보내고, **토픽 묶음 하나를 보낼 때마다** 그 묶음만 대기열에서 빼고 저장합니다. 한 토픽이 실패해도 다른 토픽의 결과는 유지됩니다. 보내기 전에 글이 목록에서 밀려나도(야간 보류, 일시적 오류) 대기열에 남아 있어 누락되지 않습니다. 저장 직후 멈추면 다음 실행에서 다시 보낼 수 있습니다. 중복 발송은 허용하고 누락은 허용하지 않습니다.
- FCM 오류는 두 가지로 나눕니다.
  - 일시적 오류(`UNAVAILABLE`, `INTERNAL`, `QUOTA_EXCEEDED`, 코드가 없는 HTTP 429·5xx·네트워크 오류): 경고하고 대기열에 남겨 다음 실행에서 다시 보냅니다.
  - 영구 오류(`INVALID_ARGUMENT` 등): Discord로 경고하고 대기열에서 뺍니다. 같은 글에 묶여 계속 실패하지 않게 합니다.
- `DRY_RUN=true`이면 발송 대신 로그만 남기고, **상태는 실제로 보낸 것처럼 갱신합니다.** 그래야 같은 글을 매번 새 글로 보지 않고, `DRY_RUN=false`로 바꿀 때 쌓인 글이 한꺼번에 나가지 않습니다.

### 메시지 형식
- notification과 data를 함께 보냅니다. notification은 OS가 바로 표시하고, data는 앱이 탭 처리에 씁니다.
- data payload: `{v, boardId, category, noticeId, title, url, external}`
  - `v`: 계약 버전(처음은 `1`). 앱과 서버가 함께 지키는 계약이므로 kw-klas-plus의 `docs/ARCHITECTURE.md`와 ADR에 적습니다.
  - `category`: 전체 공지에만 있습니다.
  - `category`: 카테고리 키(`academic` 등)입니다.
  - `noticeId`, `url`: 1건이면 그 글의 ID와 상세 주소입니다. 여러 건을 묶으면 `noticeId`는 빈 문자열이고 `url`은 게시판 목록 주소입니다. 목록 주소는 전체 공지는 `notice.jsp?srCategoryId=<n>`, B 유형은 `site_type`을 붙인 주소, 건축학과는 `boards.json`의 `listUrl`(`/blank-1`), 미디어커뮤니케이션학부는 최신 글 주소의 상위 경로(`/notices-2026`, 해가 바뀌어도 따라감)입니다.
  - `title`: 정리한 최신 글 제목입니다.
  - `external`: `*.kw.ac.kr`이 아닌 주소(`kwmedia.info`, `kwuarchitecture.com`)이면 `true`입니다. 앱은 이 주소를 외부 브라우저로 열고 브리지를 노출하지 않습니다. 앱이 도메인으로 다시 검사하는 것과 함께 씁니다.
- Android: 알림 채널 ID `notice`.
- iOS: `thread-id`를 토픽 이름으로 두어 게시판·카테고리별로 묶어 표시합니다.
- 알림 문구:
  - 1건: 제목 "컴퓨터정보공학부 새 공지", 본문은 글 제목. 탭하면 그 글을 엽니다.
  - 여러 건: 제목 "컴퓨터정보공학부 새 공지 3건", 본문 "최신 글 제목 외 2건". 탭하면 게시판 목록을 엽니다.
  - 전체 공지는 게시판 이름 자리에 카테고리를 씁니다(예: "학사 새 공지").
- 제목 정리: `★`, `★중요★`, 앞쪽 `[공지]`, aicon의 학과명 접두어, HTML 엔티티, 연속 공백을 정리합니다. 전체 공지는 제목 링크 안의 카테고리 `<strong>`과 `신규게시글`·`Attachment` `<span>`을 뺍니다. 카테고리·학과명은 알림 제목에 따로 넣습니다.
- payload는 FCM 제한(4KB) 안에 들어가도록 글 제목을 100자로 자릅니다(`…`).
- iOS 메시지에는 TTL과 같은 `apns-expiration`을 넣습니다.

### 경고와 상태 확인 (Discord)
- 응답이 400/403/5xx(4xx·5xx)이면 첫 실패에, 타임아웃·네트워크 오류는 3번 연속 실패했을 때 경고합니다. 한 번 연속 실패가 이어지는 동안에는 한 번만 경고하고, 성공하면 다시 경고할 수 있게 됩니다.
- 파싱 결과가 0건일 때(첫 번째에 경고, 실패로 셈)
- 상태 파일이 깨졌을 때(파일을 `state.json.corrupt-<시각>`으로 옮기고 모든 게시판의 기준선을 다시 잡음)
- FCM 발송이 실패할 때
- 전체 공지에서 매핑에 없는 카테고리가 나올 때
- **하루 1회 요약**(오전 9시 이후 첫 실행): 발송 수, 대기열에 남은 수, 정상 게시판 수, 실패가 있었던 게시판별 성공/실패. 보낸 뒤 통계를 비웁니다
- Discord 메시지는 2000자로 자르고, 공지 제목의 `@everyone` 등이 멘션되지 않게 `allowed_mentions`를 비웁니다. 전송 실패 로그에는 webhook 주소를 남기지 않습니다.
- 로그(stdout)에는 기준선, 새 글, 작성일 가드에 걸린 글(ID, 작성일, 제목, 주소)과 실행 요약을 남깁니다. M3 dry-run 점검에 씁니다.
- 경고 내용에는 공지 제목과 URL만 넣고, 키나 토큰은 넣지 않습니다.
- 실행이 끝까지 돌 때마다 그 시각을 파일에 남깁니다. 일부 게시판이 실패하거나 backoff 중이어도 실행이 끝나면 기록합니다. Docker healthcheck는 이 시각이 45분 넘게 지나면 unhealthy로 봅니다. 게시판별 실패는 경고와 하루 요약으로 따로 봅니다. 컨테이너나 루프가 멈춘 경우는 Dockge의 상태 표시와 하루 요약이 오지 않는 것으로 알 수 있습니다.

## 게시판 목록

`boards.json`에 게시판 설정을 둡니다. 게시판마다 `boardId`, URL, 유형, 토픽과 함께 학과 게시판에는 소속 단과대(`college`), aicon에는 겹침을 거를 학과 게시판 목록(`excludeIdsFrom`)을 둡니다. 크롤러는 이 파일을 설정으로 읽습니다. 앱/웹이 같은 파일로 학과 선택 목록을 그리는 방안은 메인테이너와 정합니다.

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
| ~~`sports`~~ | 스포츠융합과학과 | https://sports.kw.ac.kr/community/notice.php | B' (제외: 해외 IP 차단, `boards.json`에 없음) |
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

### 스포츠융합과학과 (제외)

`sports.kw.ac.kr`(114.203.87.122, 이 게시판만 쓰는 KT 회선)은 해외에서 오는 연결을 받지 않습니다. 그래서 OCI 오사카 서버에서 조회할 수 없어 `boards.json`에서 뺐습니다(2026-12-13).

- 서버: TCP 443·80 모두 응답 없이 타임아웃. TCP traceroute는 KT 망(58.120.224.214)까지 가고 그 뒤로 응답이 없습니다. 같은 서버에서 다른 학교 서버(61.111.6.200 등)는 정상입니다.
- check-host.net 12개국 노드(일본, 홍콩, 싱가포르, 베트남, 인도네시아, 인도, 미국, 캐나다, 독일, 영국, 프랑스, 네덜란드): `sports`는 모두 타임아웃. 같은 노드에서 `korean.kw.ac.kr`은 네덜란드를 뺀 11곳이 연결됨.
- 국내 가정망(로컬)에서는 0.07초에 200으로 열립니다.
- 국내 클라우드 IP도 막는지는 확인하지 않았습니다. 다시 넣으려면 국내 IP에서 조회해야 하며(예: Azure Korea Central), 먼저 그 IP에서 연결되는지 시험합니다. 게시판 전체 글이 19건(2026-12-13)으로 활동이 적어 지금은 빼 둡니다.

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

- **서버**: 작성자 cloud 서버의 Dockge stack `/opt/stacks/kw-klas-plus-notice`
- **이미지**: 서버의 self-hosted runner가 **서버에서 직접 빌드**합니다(arm64, `Dockerfile`). 빌드 단계는 `eclipse-temurin:21-jdk-noble`에서 `installDist`, 실행 단계는 `eclipse-temurin:21-jre-noble`입니다. JRE 전체를 써서 CP949(`jdk.charsets`)가 들어 있습니다. 레지스트리를 거치지 않아 GHCR 토큰이 필요 없습니다. 태그는 커밋 SHA 앞 12자리이고, 사용 중인 것을 포함해 최근 4개를 남겨 롤백에 씁니다.
- **compose**(`deploy/compose.yaml` → `/opt/stacks/kw-klas-plus-notice/compose.yaml`): `restart: unless-stopped`, `mem_limit: 512m`, `cpus: 0.5`, JVM `-XX:MaxRAMPercentage=75`(시작 스크립트 기본값), `TZ=Asia/Seoul`, `./data:/data` 상태 볼륨, 포트와 네트워크 없음.
  - 컨테이너는 runner 사용자와 같은 uid로 실행해 `data/`에 씁니다. `deploy/deploy.sh`가 `IMAGE_TAG`, `APP_UID`, `APP_GID`를 `.env`에 씁니다.
  - healthcheck는 `last-run`이 45분 넘게 지나면 unhealthy입니다. 처음 실행은 기준선을 잡느라 오래 걸리므로 `start_period`를 15분으로 둡니다.
  - `DRY_RUN: "true"`를 compose의 `environment`에 직접 적습니다. `environment`가 `env_file`보다 우선하므로 비밀 파일로는 발송을 켤 수 없고, M5에서 compose를 바꾸는 커밋으로만 켭니다.
- **비밀**: `/opt/stacks/kw-klas-plus-notice/secrets.env`(git 밖, 권한 600, compose `env_file`, 없어도 시작)
  - `DISCORD_WEBHOOK_URL`
  - M5부터 FCM 서비스 계정 키 파일과 `GOOGLE_APPLICATION_CREDENTIALS` (권한은 *Firebase Cloud Messaging API Admin*만, 파일 권한 600)
- **CI/CD**: GitHub Actions. 테스트는 GitHub 호스팅 runner(`ci.yml`), 이미지 빌드와 배포는 서버의 self-hosted runner(`deploy.yml`, 라벨 `kw-klas-plus-notice`). 배포는 main push의 CI가 성공한 뒤, 또는 `workflow_dispatch`로 돕니다.
- **공개 저장소와 self-hosted runner**: 저장소는 메인테이너 확인을 위해 public으로 공개합니다. runner는 docker 그룹이라 서버에서 root와 같은 권한이므로, 외부 코드가 runner에서 돌지 않게 합니다.
  - `deploy.yml`만 runner를 쓰고, `workflow_run` 이벤트가 `push`이며 같은 저장소(`head_repository`)일 때만 돕니다. PR은 GitHub 호스팅 runner의 `ci.yml`만 돕니다.
  - `pull_request`는 PR에 들어 있는 워크플로 파일을 실행하므로, fork PR이 runner 라벨을 쓰는 워크플로를 추가하면 runner에서 돌 수 있습니다. 그래서 fork PR 워크플로는 사람이 승인한 뒤에만 돌게 합니다.
    - private인 동안: Settings → Actions → General의 *Run workflows from fork pull requests*를 끈 채로 둡니다(fork PR 워크플로가 돌지 않음).
    - public으로 바꿀 때: 같은 화면의 *Approval for running fork pull request workflows from contributors*에서 *Require approval for all external contributors*를 고릅니다. 승인 전에 PR이 `.github/workflows/`를 바꿨는지 확인합니다.
    - *Workflow permissions*는 읽기 전용, *Allow GitHub Actions to create and approve pull requests*는 끈 채로 둡니다.
- **인프라 레포**: 공개 포트와 DNS가 필요 없어서 `infra` README의 stack 목록에만 추가합니다.

### TLS
- `chemng.kw.ac.kr`은 서버가 중간 인증서를 보내지 않습니다(`openssl` 검증 결과 20, 2026-12-13). 로컬 JDK 21 `HttpClient`와 서버 컨테이너(Temurin 21 JRE, Ktor Java 엔진, 2026-12-13 첫 배포)에서 모두 열렸습니다.
- 앞으로 열리지 않게 되면 `-Dcom.sun.security.enableAIAcaIssuers=true` 또는 해당 중간 인증서를 truststore에 추가하는 방법 중 하나를 씁니다. 인증서 검증을 끄지는 않습니다.

### 롤백
- 발송 중단: `DRY_RUN=true`로 바꾸고 재시작하거나 stack을 멈춥니다.
- 버전 롤백: `deploy` 워크플로를 `tag` 입력(서버에 남아 있는 이전 태그)으로 실행하거나, 서버에서 `./deploy/deploy.sh <이전 태그>`를 실행합니다. 이전 태그는 `.deployed-tag`와 `docker images kw-klas-plus-notice`로 확인합니다.

## 단계

M0~M3은 Firebase 없이 진행할 수 있어서 메인테이너 답변을 기다리지 않고 시작합니다. M4부터 메인테이너 결정이 필요합니다.

구현은 TDD로 합니다. 테스트를 먼저 쓰고 실패를 확인한 뒤, 통과할 만큼만 구현하고 정리합니다. 커밋도 이 단위로 나눕니다. 학교 사이트의 실제 응답, FCM 실제 발송, Docker·서버 배포는 단위 테스트 대신 M3 dry-run과 M5 실기기 확인으로 검증합니다.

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
- [ ] `DRY_RUN=true`로 2주 이상 운영합니다. 이 기간에 아래를 확인합니다.
  - 게시판별 오탐(옛 글을 새 글로 판정)과 누락, 작성일 가드에 걸린 글
  - 예약 게시처럼 늦게 보이는 글이 있는지
  - 미디어커뮤니케이션학부 사이트맵이 목록 페이지보다 늦게 갱신되는지
  - 실행 시간, 메모리, 네트워크 사용량, 학교 서버 오류 빈도

### M4. 앱 연동 (kw-klas-plus, kw-klas-plus-webview)
메인테이너 결정 이후에 진행합니다.
- [ ] Firebase 프로젝트, Android/iOS 앱 등록, APNs 키 등록
- [ ] 앱: 토픽 구독/해제, 알림 탭으로 공지 열기(`external`이면 외부 브라우저, 브리지 비노출)
- [ ] 설정 UI와 Bridge 메서드, 학과명과 boardId를 잇는 표, 소속 단과대 공지 기본 구독, 전체 공지 카테고리 선택(기본 일반·학사)
- [ ] Android 알림 채널 `notice`, iOS `thread-id` 묶음 표시
- [ ] ADR과 `docs/ARCHITECTURE.md` 갱신(토픽, payload `v1`, 야간 보류)

### M5. 발송 시작
- [ ] `DRY_RUN=false`로 전환
- [ ] Android, iOS 실기기에서 수신, 묶음 표시, 탭 동작(학교 도메인, 외부 도메인) 확인

## 정할 것

| 항목 | 상태 |
|---|---|
| ADR-011 "서버 푸시 미도입" 결정 변경 | 메인테이너 답변 대기 (#133) |
| Firebase 프로젝트 소유와 서비스 계정 키 전달 방식 | 메인테이너 답변 대기 (#133) |
| 야간 보류(KST 00~08시)를 공지 알림에도 적용할지 | 이 계획은 적용으로 작성했습니다. 마감 알림 정책과 맞추는 것이라 메인테이너와 확인합니다 |
| 외부 도메인 공지를 앱이 어떻게 열지(외부 브라우저, payload `external`과 도메인 검사) | 메인테이너와 정합니다 |
| `boards.json`을 앱/웹과 공유할지, 어떤 주소로 내려줄지 | 미정 |
| 조회 간격 15분, 작성일 가드 3일, 본 ID 보관 500개가 적당한지 | M3 dry-run 결과로 정합니다 |
| 저장소를 메인테이너 계정으로 옮길지 | 필요할 때 transfer. 옮기기 전에 self-hosted runner를 뗍니다 |
