# weather-alert API (안드로이드 앱용)

- 기준 주소
  - 에뮬레이터 → PC 서버: `http://10.0.2.2:8080`
  - 실제 기기(같은 와이파이): `http://{PC IP}:8080`
- 모든 요청/응답은 JSON (UTF-8), 필드명은 camelCase
- 날짜/시각
  - `Instant`(토큰 만료)는 UTC `2026-12-11T00:30:00Z`
  - 그 외 날짜/시각은 서버 시간대(Asia/Seoul) 기준 `2026-12-10T07:00:00`, `2026-12-10`, `07:00:00`
- 상세 명세와 직접 호출: 서버 local 실행 후 `http://localhost:8080/swagger-ui.html`

## 1. 인증 흐름

```
로그인 POST /api/v1/auth/login
  → accessToken(30분), refreshToken(14일) 저장 (EncryptedSharedPreferences / DataStore)
API 호출: Authorization: Bearer {accessToken}
  → 401 + code=TOKEN_EXPIRED 이면
      POST /api/v1/auth/refresh {refreshToken} → 새 accessToken, 새 refreshToken 저장 → 원래 요청 재시도
      재발급도 401(INVALID_REFRESH_TOKEN)이면 로그인 화면으로
  → 401 + code=UNAUTHORIZED / INVALID_TOKEN 이면 로그인 화면으로
로그아웃 POST /api/v1/auth/logout {refreshToken} → 저장한 토큰 모두 삭제
```

- refreshToken은 **한 번 쓰면 바뀝니다**(rotation). 재발급 응답의 새 값을 꼭 저장하세요.
- 동시에 여러 요청이 401을 받아도 재발급은 **한 번만** 하도록 앱에서 잠금(Mutex)을 거세요. 같은 refreshToken으로 두 번 재발급하면(동시에 보내도) 하나만 성공하고 나머지는 401 `INVALID_REFRESH_TOKEN`입니다. 이 경우 로그인이 풀리므로 잠금이 필요합니다.
- `/api/v1/auth/**`는 Authorization 헤더를 무시합니다. 만료된 토큰이 붙어 있어도 됩니다.
- OkHttp를 쓴다면 `Interceptor`(헤더 추가) + `Authenticator`(401 시 재발급)가 일반적인 구성입니다.

## 2. 엔드포인트

| 메서드 | 경로 | 인증 | 설명 | 성공 |
|---|---|---|---|---|
| POST | `/api/v1/auth/signup` | - | 회원가입 (인증 메일 발송) | 201 회원 |
| POST | `/api/v1/auth/login` | - | 로그인 | 200 토큰 |
| POST | `/api/v1/auth/refresh` | - | 토큰 재발급 | 200 토큰 |
| POST | `/api/v1/auth/logout` | - | 로그아웃 | 204 |
| GET | `/api/v1/members/me` | Bearer | 내 정보 | 200 회원 |
| POST | `/api/v1/members/me/verification-email` | Bearer | 인증 메일 다시 보내기 (1분 간격) | 202 |
| GET | `/api/v1/regions` | - | 지역 목록 | 200 |
| GET | `/api/v1/forecasts?regionId=1[&date=2026-12-11]` | - | 하루(0~23시) 전체 기준 예보. 지난 시간은 어젯밤 예보 값(관측값 아님). date를 빼면 오늘 (23:10 이후에는 내일, 응답의 `date`로 확인) | 200 |
| GET | `/api/v1/forecasts/dates?regionId=1` | - | 하루 예보를 볼 수 있는 날짜 배열 (오늘부터 약 3~4일, 발표 시각마다 다름). 날짜 이동 버튼의 범위로 사용 | 200 |
| GET | `/api/v1/forecasts/hourly?regionId=1` | - | 지금부터 24시간의 시간별 예보. 자정을 넘으므로 항목마다 `date`와 `time`이 있음 | 200 |
| GET | `/api/v1/subscriptions` | Bearer | 내 알림 목록 | 200 배열 |
| GET | `/api/v1/subscriptions/{id}` | Bearer | 알림 하나 | 200 |
| POST | `/api/v1/subscriptions` | Bearer | 알림 등록 | 201 (Location 헤더) |
| PUT | `/api/v1/subscriptions/{id}` | Bearer | 알림 수정 (전체 값) | 200 |
| PATCH | `/api/v1/subscriptions/{id}/enabled` | Bearer | 켜기/끄기 | 200 |
| DELETE | `/api/v1/subscriptions/{id}` | Bearer | 삭제 | 204 |
| GET | `/api/v1/notifications?page=0&size=20` | Bearer | 발송 이력 (최신순, size 최대 50, 최근 30일만 보관) | 200 페이지 |

## 3. 요청/응답 예시

### 회원가입
```http
POST /api/v1/auth/signup
{ "email": "me@example.com", "password": "password123", "nickname": "나" }
```
```json
{ "id": 1, "email": "me@example.com", "nickname": "나", "role": "USER",
  "createdAt": "2026-12-11T09:00:00", "emailVerified": false }
```
- email: 이메일 형식, 100자 이하 (서버가 소문자로 저장)
- password: 8~64자
- nickname: 2~20자

### 로그인 / 재발급
```http
POST /api/v1/auth/login
{ "email": "me@example.com", "password": "password123" }

POST /api/v1/auth/refresh
{ "refreshToken": "q3J...43자" }
```
```json
{ "tokenType": "Bearer",
  "accessToken": "eyJhbGciOiJIUzI1NiJ9...",
  "accessTokenExpiresAt": "2026-12-11T00:30:00Z",
  "refreshToken": "q3J...",
  "refreshTokenExpiresAt": "2026-12-25T00:00:00Z" }
```

### 알림 등록 / 수정
```http
POST /api/v1/subscriptions
Authorization: Bearer eyJ...
{ "regionId": 1, "notifyTime": "07:00",
  "rainProbabilityThreshold": 60, "minTempBelow": null, "maxTempAbove": null,
  "channel": "LOG" }
```
```json
{ "id": 5, "regionId": 1, "regionName": "서울특별시 종로구", "notifyTime": "07:00:00",
  "rainProbabilityThreshold": 60, "minTempBelow": null, "maxTempAbove": null,
  "channel": "LOG", "enabled": true, "lastSentDate": null }
```
- 조건(강수확률 0~100, 최저/최고기온 -50~50)은 **하나 이상**이고, 하나라도 맞으면 발송합니다.
- 알림 시각이 12시 전이면 오늘 예보, 12시 이후면 내일 예보로 판정합니다.
- channel
  - `LOG`: 개발용
  - `EMAIL`: 이메일 인증한 회원만
  - `PUSH`: Phase 8 전까지 선택 불가
- 같은 회원·지역·시각·채널은 하나만 둘 수 있습니다. 같은 시각의 여러 지역 알림은 한 통으로 묶여 발송됩니다.
- PUT은 모든 값을 보냅니다. 보내지 않은 조건은 지워집니다.

### 켜기/끄기
```http
PATCH /api/v1/subscriptions/5/enabled
{ "enabled": false }
```

### 발송 이력
```json
{ "content": [
    { "id": 10, "subscriptionId": 5, "regionName": "서울특별시 종로구", "forecastDate": "2026-12-11",
      "channel": "LOG", "message": "[날씨 알림] 오늘(12/11 금) 서울특별시 종로구\n...",
      "success": true, "failReason": null, "test": false,
      "sentAt": "2026-12-11T07:00:00", "bundleSize": 1 } ],
  "page": 0, "size": 20, "totalElements": 1, "hasNext": false }
```

## 4. 오류 응답 (ProblemDetail, RFC 9457)

```json
{ "type": "about:blank", "title": "Conflict", "status": 409,
  "detail": "같은 지역, 같은 시각, 같은 채널의 알림이 이미 있습니다. 기존 알림에 조건을 추가해 주세요.",
  "instance": "/api/v1/subscriptions",
  "code": "DUPLICATE_SUBSCRIPTION", "existingSubscriptionId": 3 }
```
- **`code`로 분기**하고, `detail`은 사용자에게 그대로 보여 줘도 되는 문장입니다.
- 입력값 오류(400 INVALID_INPUT)에는 칸별 `errors`가 붙습니다.
  ```json
  "errors": [ { "field": "regionId", "message": "지역을 선택해 주세요." },
              { "field": "anyConditionPresent", "message": "알림 조건을 하나 이상 입력해 주세요." } ]
  ```

| HTTP | code | 언제 / 앱에서 할 일 |
|---|---|---|
| 400 | INVALID_INPUT | 입력값 오류. `errors`를 입력칸 아래에 표시 |
| 400 | CHANNEL_NOT_SUPPORTED | 선택할 수 없는 채널 (PUSH) |
| 400 | SUBSCRIPTION_CONDITION_REQUIRED | 조건 없음 |
| 401 | UNAUTHORIZED | 토큰 없음 → 로그인 화면 |
| 401 | TOKEN_EXPIRED | Access Token 만료 → refresh 후 재시도 |
| 401 | INVALID_TOKEN | 손상/위조 토큰 → 로그인 화면 |
| 401 | INVALID_CREDENTIALS | 이메일 또는 비밀번호 틀림 |
| 401 | INVALID_REFRESH_TOKEN | 재발급 불가(만료/폐기/재사용) → 로그인 화면 |
| 403 | EMAIL_NOT_VERIFIED | EMAIL 채널은 이메일 인증 후 |
| 403 | ACCESS_DENIED | 권한 부족 |
| 404 | SUBSCRIPTION_NOT_FOUND | 없거나 다른 회원의 알림 |
| 404 | REGION_NOT_FOUND / MEMBER_NOT_FOUND | 없는 리소스 |
| 404 | NOT_FOUND | 없는 API 경로 (토큰이 없으면 401이 먼저) |
| 404 | FORECAST_NOT_AVAILABLE | 해당 날짜 예보 없음 |
| 405 | METHOD_NOT_ALLOWED | 잘못된 HTTP 메서드 (`Allow` 헤더에 쓸 수 있는 메서드) |
| 409 | DUPLICATE_EMAIL | 이미 가입된 이메일 |
| 409 | DUPLICATE_SUBSCRIPTION | 같은 지역·시각·채널 알림 있음 (`existingSubscriptionId`) |
| 409 | EMAIL_ALREADY_VERIFIED | 이미 인증됨 |
| 429 | TOO_MANY_REQUESTS | 호출 제한. `Retry-After`(초) 뒤에 재시도 |
| 429 | VERIFICATION_EMAIL_TOO_FREQUENT | 인증 메일은 1분에 한 번 |
| 500 | INTERNAL_ERROR | 서버 오류 |
| 503 | WEATHER_API_UNAVAILABLE | 기상청 일시 오류, 잠시 후 재시도 |
| 503 | VERIFICATION_EMAIL_SEND_FAILED | 메일 발송 실패 |

## 5. 호출 횟수 제한

| 대상 | 기준 | 한도 |
|---|---|---|
| `/api/v1/auth/**` | IP | 1분에 10번 |
| 그 외 `/api/**` | 로그인 회원(없으면 IP) | 1분에 60번 |

- 모든 응답에 `X-RateLimit-Limit`, `X-RateLimit-Remaining` 헤더가 붙습니다.
- 초과하면 429 + `Retry-After: 초` 헤더가 옵니다. 그 시간만큼 기다렸다가 재시도하세요.
- 토큰 버킷 방식이라 한도가 정각에 한꺼번에 초기화되지 않고 조금씩 다시 찹니다 (60번/분 = 1초에 1번씩).

## 6. 요청 ID (X-Request-Id)

- 모든 응답에 `X-Request-Id` 헤더가 붙는다 (예: `1a2b3c4d`). 서버 로그의 각 줄에도 같은 ID가 찍힌다.
- 앱에서 오류를 보여 줄 때 이 값을 함께 기록해 두면, 서버 로그에서 그 요청을 바로 찾을 수 있다.
- 앱이 직접 요청에 `X-Request-Id`(영문/숫자/하이픈 36자 이하)를 넣어 보내면 서버가 그 값을 그대로 쓴다.
