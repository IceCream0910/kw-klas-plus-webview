# KLAS+ Agent API

Cloudflare Workers에서 OpenAI Responses API를 호출하고, 정규화된 SSE 이벤트를 웹 UI로 내려주는 독립 런타임입니다.

- Rybbit UUID 해시를 대화 소유자 식별자이자 OpenAI safety identifier로 사용합니다.
- 요청마다 서울 기준 현재 시각을 prompt에 추가합니다.
- 이미지와 문서 첨부 원본은 Responses API 입력에만 전달하고, Durable Object에는 파일명과 MIME 타입만 남깁니다.
- KLAS 세션은 웹 클라이언트가 `localStorage.klasSessionToken`에서 먼저 읽은 뒤 `window.receiveToken`으로 보완하며, Worker로는 보내지 않습니다.
- 실제 KLAS 호출은 WebView 안에서 미리 정의된 endpoint와 payload 변환기로 처리하고, Worker에는 도구 결과만 전달합니다.

## 로컬 실행

1. `.dev.vars.example`을 `.dev.vars`로 복사하고 `OPENAI_API_KEY`를 설정합니다.
2. 저장소 루트에서 `npm run agent:dev`를 실행합니다.
3. 웹 앱 `.env.local`에 `NEXT_PUBLIC_AGENT_API_URL=http://localhost:8788`을 설정합니다.

## 배포

```sh
npx wrangler secret put OPENAI_API_KEY --config workers/agent-api/wrangler.jsonc
npm run agent:deploy
```

배포가 끝나면 웹 앱의 `NEXT_PUBLIC_AGENT_API_URL`을 Worker 주소로 바꾸고, `ALLOWED_ORIGINS`에는 실제 웹 앱 origin만 남겨둡니다. 긴 연결을 유지하면서 OpenAI 응답을 버퍼링하지 않고 바로 전달하기 때문에 전체 요청 timeout 영향을 덜 받습니다.

## 요청 및 호출 제한

- **Worker Rate Limiting binding**: 브라우저별 익명 ID와 Cloudflare가 제공한 접속 IP마다 각각 분당 30회까지 요청할 수 있습니다. IP가 없는 로컬 요청은 공통 버킷을 쓰며, 도구 호출 뒤 모델을 다시 이어가는 요청도 이 횟수에 포함됩니다.
- **전역 모델 호출 제한**: 별도의 전용 Durable Object가 전체 배포 기준으로 모델 호출을 원자적으로 제한하므로, 사용자 ID나 접속 위치를 바꿔도 한도가 초기화되지 않습니다.
  - `AGENT_MODEL_CALLS_PER_MINUTE`(기본 `120`)와 `AGENT_MODEL_CALLS_PER_DAY`(기본 `1000`)는 채팅과 제목 생성 호출 모두에 적용됩니다.
  - UTC 분/일 경계에서 초기화되며, 실패한 upstream 요청도 한도에 포함됩니다.
  - 한도에 도달하면 채팅은 `429`를 반환하고, 제목은 로컬 대체값을 씁니다.
  - 금액이 아니라 호출 횟수 기준 한도입니다. 공개 서비스라면 추가 WAF나 서비스 로그인 기반의 서명된 사용자 ID를 함께 적용하는 것을 권장합니다.

## 상태 검증과 실행 제어

- 모델을 호출하기 전에 Durable Object에서 대화 소유자와 저장된 응답 ID를 확인합니다. 클라이언트가 다른 응답 ID를 보내거나 저장 상태가 사라진 대화를 재개하려 하면 `409`를 반환합니다.
- 도구 결과는 저장된 pending call ID와 일치해야 합니다.
- 한 대화에는 실행 하나만 예약할 수 있으며, 실패하면 예약을 해제합니다. 중간에 끊긴 실행 예약은 5분 뒤에 다시 시도할 수 있습니다.
- 기존 대화 기록의 owner key와 latest response ID는 그대로 사용합니다.

## 대화 저장과 제목 생성

- 대화 맥락은 OpenAI `previous_response_id`로 이어가고, 질문과 최종 답변은 대화별 SQLite Durable Object에 최대 60개까지 저장해 화면에 다시 진입할 때 복원합니다.
- `OPENAI_TITLE_MODEL`(기본 `gpt-5-nano`)이 첫 턴과 이후 10턴마다 제목을 생성하며, 사용자가 직접 바꾼 제목은 자동으로 갱신하지 않습니다.
- 대화 이름 변경과 삭제는 소유자 해시를 검증한 뒤 처리합니다.
- 저장된 대화는 마지막으로 사용한 지 30일이 지나면 자동으로 만료됩니다.
- KLAS SESSION과 원본 도구 응답은 저장하지 않습니다.

## 쓰기 도구 승인

쓰기 도구는 `requiresApproval` 이벤트로 클라이언트에 전달합니다. 개인 일정 추가·수정·삭제는 클라이언트 승인 카드에서 사용자가 허용한 뒤에만 고정된 KLAS 일정 payload로 실행됩니다.
