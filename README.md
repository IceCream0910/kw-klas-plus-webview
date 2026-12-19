# KLAS+ WebView 페이지

KLAS+ 앱의 인앱 WebView 화면과 웹 페이지를 제공하는 Next.js 프로젝트입니다.

- 네이티브 앱(Android/iOS): [icecream0910/kw-klas-plus](https://github.com/icecream0910/kw-klas-plus)
- KLAS AI Worker: [`workers/agent-api/README.md`](workers/agent-api/README.md)
- 공지 알림 서버: [`workers/notice-api/README.md`](workers/notice-api/README.md) (Cloudflare Worker가 아니라 국내 VPS에 Docker로 배포하는 Kotlin 서버)

## 시작하기

### 설치 및 개발 서버 실행

1. **저장소 클론**
   ```bash
   git clone https://github.com/IceCream0910/kw-klas-plus-webview.git
   cd kw-klas-plus-webview
   ```

2. **의존성 설치**
   ```bash
   npm install
   # 또는
   yarn install
   ```

3. **환경 변수 설정**

   웹 앱 루트의 `.env.local`에 Agent API 주소를 지정합니다.
   ```env
   NEXT_PUBLIC_AGENT_API_URL=http://localhost:8788
   ```
   > Worker의 OpenAI secret 설정과 배포 방법은 [`workers/agent-api/README.md`](workers/agent-api/README.md)를 참고합니다.

4. **개발 서버 실행**
   ```bash
   npm run dev
   # 또는
   yarn dev
   ```

### 빌드 및 프로덕션 실행

```bash
# 프로덕션 빌드
npm run build
# 또는
yarn build

# 프로덕션 서버 실행
npm run start
# 또는
yarn start
```

### 타입 체크 및 테스트

```bash
npm run typecheck
npm run agent:typecheck
node --test tests/*test*
```

## 프로젝트 구조

```text
pages/                       # Next.js Pages Router 화면과 API 진입점
components/
  academic/                  # 성적·석차·장학 공용 로딩과 화면별 스타일
  lecturePlan/               # 강의계획서 검색·상세 컴포넌트와 스타일
  requireUpdate/             # 업데이트 안내 스타일과 이미지
  common/                    # 공용 UI
lib/                         # 도메인 로직, 데이터 조회, 네이티브 브리지
styles/                      # 전역 스타일과 Tailwind 진입점
service-worker/sw.ts         # 서비스 워커 원본
public/sw.js                 # 빌드 시 생성되는 서비스 워커
tests/                       # Node.js 테스트
workers/agent-api/           # KLAS AI Cloudflare Worker
workers/notice-api/          # 공지 수집·푸시 알림·조회 API 서버 (Kotlin, Docker)
```

### 스타일 및 서비스 워커

- **스타일 규칙**: 화면 전용 CSS Module은 해당 기능 폴더에 두고, 여러 하위 컴포넌트가 같은 화면에서 함께 쓰는 스타일은 화면 단위 모듈로 관리합니다. 전역 스타일과 `tw:` 접두사의 Tailwind 유틸리티는 `styles/globals.css`에서 불러옵니다.
- **서비스 워커**: `npm`으로 개발 서버나 빌드를 실행하면 서비스 워커가 먼저 컴파일됩니다. 서비스 워커만 따로 갱신할 때는 `npm run build:service-worker`를 실행하며, `service-worker/sw.ts` 원본과 생성된 `public/sw.js`를 함께 반영합니다.

## 프록시 및 보안 정책

- **KLAS 서버 프록시**: `https://klas.kw.ac.kr` 대상 `POST` 요청만 전달합니다. `Accept`, `Cookie`, `Content-Type` 외의 요청 헤더와 upstream 리다이렉트는 거부합니다.
- **허용 도메인 제한**: HTML 읽기 API와 AI 페이지 읽기 도구는 `kw.ac.kr`, `www.kw.ac.kr`, `klas.kw.ac.kr`의 HTTPS 기본 포트만 허용합니다. 다른 대학 하위 도메인이 필요하면 서버와 클라이언트의 허용 목록을 함께 갱신해야 합니다.
- **HTML 정화**: 게시글 HTML은 브라우저에서 DOMPurify로 정화한 뒤 렌더링하며, 스크립트·이벤트 핸들러·활성 임베드·인라인 스타일은 허용하지 않습니다.

## 네이티브 앱 브리지 연동

WebView 페이지는 [`lib/core/klasNativeBridge.ts`](lib/core/klasNativeBridge.ts)의 `KlasNativeBridge`만 사용해 Android/iOS 네이티브 기능을 호출합니다. 페이지나 컴포넌트에서 `window.Android.*`나 `window.KlasNativeBridgeNative.postMessage()`를 직접 호출하지 않습니다.

```javascript
import KlasNativeBridge from '../lib/core/klasNativeBridge';

KlasNativeBridge.openPage('https://klas.kw.ac.kr');
KlasNativeBridge.openLectureActivity(subj, subjName);

// 반환값이 필요한 Bridge v1 호출은 Promise를 기다립니다.
const settingsJson = await KlasNativeBridge.getAppLockSettings();
```

메서드명, 인자 순서, Native → Web callback 이름은 기존 Android 브리지 계약을 그대로 유지합니다. 별도의 기능별 helper는 두지 않으며, 모든 호출은 `KlasNativeBridge.<method>(...args)` 형태로 통일합니다.

### 경로 접근 제어 및 최소 버전

- **공개 경로**: 랜딩, 개인정보 처리방침, 이용약관, 변경 내역, 다운로드, 업데이트 안내 페이지는 일반 브라우저에서도 열 수 있습니다.
- **인앱 전용 경로**: 브리지가 없는 일반 브라우저에서 인앱 경로로 접근하면 홈으로 이동합니다.
- **최소 지원 버전**: 브리지가 있더라도 Native KLAS API 최소 버전(Android `34`, iOS `2`)을 충족하지 않으면 `/require-update`로 이동합니다. 업데이트 안내 화면의 버튼은 Android용 Google Play 페이지를 엽니다.

### Transport 선택과 호환성

`KlasNativeBridge`는 호출할 때마다 아래 순서대로 transport를 선택합니다.

1. **`window.KlasNativeBridgeNative` (Bridge v1)**
   - Android/iOS 앱이 제공하는 신규 브리지
   - `postMessage()`로 JSON request envelope를 전송하고, `onmessage` 응답을 Promise와 연결
2. **`window.Android` (Legacy Fallback)**
   - 구 Android 앱 호환용 인터페이스
   - 기존 JavaScript Interface를 동일한 메서드명과 인자 순서로 호출

#### 요청 / 응답 형식 (Bridge v1)

요청:
```json
{
  "version": 1,
  "id": "web-request-id",
  "method": "openPage",
  "arguments": ["https://klas.kw.ac.kr"]
}
```

성공 응답 (`id`로 요청과 매칭):
```json
{
  "version": 1,
  "id": "web-request-id",
  "ok": true,
  "result": null
}
```

실패 응답:
```json
{
  "version": 1,
  "id": "web-request-id",
  "ok": false,
  "error": { "code": "UNKNOWN_METHOD" }
}
```

#### 동작 규칙 및 브라우저 Fallback

- Bridge v1 응답 제한 시간은 `15초`입니다.
- 신규 transport가 없으면 legacy Android 브리지를 사용합니다.
- Bridge v1이 `UNKNOWN_METHOD`를 반환하고 동일한 legacy 메서드가 존재하면, 해당 메서드로 한 번 fallback합니다.
- 일반 브라우저에는 네이티브 transport가 없으므로, 호출 전 `KlasNativeBridge.isAvailable(methodName)`으로 확인하거나 UI 수준의 fallback을 구현합니다.

```javascript
if (KlasNativeBridge.isAvailable('openExternalLink')) {
  KlasNativeBridge.openExternalLink(url);
} else {
  window.open(url, '_blank');
}
```

### 다른 WebView 문서에서 호출

`evaluteKLASScript()`처럼 공식 KLAS 페이지 컨텍스트에서 실행되는 코드에는 이 모듈의 singleton이 존재하지 않습니다. 이 경우에만 `createInvocationScript()`로 독립 실행 가능한 호출 문자열을 생성합니다.

```javascript
KlasNativeBridge.evaluteKLASScript(`
  var link = getLinkFromKlasPage();
  ${KlasNativeBridge.createInvocationScript('openPage', ['link'])}
`);
```

> **주의**: `createInvocationScript()`의 두 번째 인자는 일반 값이 아니라 대상 문서에서 평가되는 JavaScript 표현식입니다. 사용자 입력을 직접 넣지 말고 코드에 고정된 신뢰 가능한 표현식만 전달해야 합니다.

### Native → Web Callback

네이티브에서 웹으로 데이터를 전달하는 기존 callback 이름은 변경하지 않으며, 각 페이지는 필요한 callback을 `window`에 등록해 사용합니다.

#### 공통
```javascript
window.receiveToken = function (receivedToken) {
  // 세션 토큰을 상태로 저장해 KLAS API 호출에 사용
};
```

#### 피드 (`/feed`)
```javascript
window.receiveDeadlineData = function (json) {
  // 마감 일정 데이터 수신 및 처리
};

window.receiveTimetableData = function (data) {
  // 시간표 데이터 수신 및 처리
};
```

#### 시간표 (`/timetableTab`)
```javascript
window.receiveTimetableData = function (data) {
  // data: 시간표 데이터
};
```

#### 강의 홈 (`/lectureHome`)
```javascript
window.receivedData = function (token, subj, yearHakgi) {
  // token: 세션 토큰
  // subj: 과목코드 (예: U202456789Y000012)
  // yearHakgi: 학년도/학기 (예: 2024,2)
};
```

#### 게시판 (`/boardList`, `/boardView`)
```javascript
window.receivedData = function (token, subj, yearHakgi, path) {
  // token: 세션 토큰
  // subj: 과목코드
  // yearHakgi: 학년도/학기
  // path: 게시판 경로
};
```

#### KLAS AI (`/agent`)
```javascript
window.receiveSubjList = function (receivedSubjList) {
  // receivedSubjList: 수신된 과목 리스트
};
```

#### 설정 (`/settings`)
```javascript
window.receiveTheme = function (theme) {
  // theme: 수신된 테마 (light | dark | system)
};

window.receiveYearHakgi = function (yearHakgi) {
  // 학년도 및 학기 데이터 수신 및 처리
};

window.receiveVersion = function (version) {
  // 앱 버전 데이터 수신 및 처리
};
```

## 기여하기

1. 저장소를 포크합니다.
2. 기능 브랜치를 생성합니다. (`git checkout -b feat/새기능`)
3. 변경 사항을 커밋합니다. (`git commit -m 'feat: 새 기능 추가'`)
4. 브랜치에 푸시합니다. (`git push origin feat/새기능`)
5. Pull Request를 생성합니다.
