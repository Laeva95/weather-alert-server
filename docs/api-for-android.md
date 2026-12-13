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
| GET | `/api/v1/regions` | - | 전국 시·군·구 256곳. 서울이 맨 앞, 나머지는 시도·시군구 가나다순 | 200 |
| GET | `/api/v1/forecasts?regionId=1[&date=2026-12-11]` | - | 하루(0~23시) 전체 기준 예보. 지난 시간은 어젯밤 예보 값(관측값 아님). date를 빼면 오늘 (23:10 이후에는 내일, 응답의 `date`로 확인) | 200 |
| GET | `/api/v1/forecasts/dates?regionId=1` | - | 하루 예보를 볼 수 있는 날짜 배열 (오늘부터 약 3~4일, 발표 시각마다 다름). 날짜 이동 버튼의 범위로 사용 | 200 |
| GET | `/api/v1/subscriptions` | Bearer | 내 알림 목록 | 200 배열 |
| GET | `/api/v1/subscriptions/{id}` | Bearer | 알림 하나 | 200 |
| POST | `/api/v1/subscriptions` | Bearer | 알림 등록 | 201 (Location 헤더) |
| PUT | `/api/v1/subscriptions/{id}` | Bearer | 알림 수정 (전체 값) | 200 |
| PATCH | `/api/v1/subscriptions/{id}/enabled` | Bearer | 켜기/끄기 | 200 |
| DELETE | `/api/v1/subscriptions/{id}` | Bearer | 삭제 | 204 |
| GET | `/api/v1/notifications?page=0&size=20` | Bearer | 발송 이력 (최신순, size 최대 50, 최근 30일만 보관) | 200 페이지 |
| POST | `/api/v1/devices` | Bearer | 푸시를 받을 기기 등록/갱신 | 204 |
| DELETE | `/api/v1/devices/{installationId}` | Bearer | 기기 해제 (내 기기만, 없어도 204) | 204 |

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

### 지역 목록
```json
[ { "id": 2, "sido": "서울특별시", "sigungu": "강남구", "fullName": "서울특별시 강남구",
    "latitude": 37.5172, "longitude": 127.0473, "nx": 61, "ny": 126 }, ... ]
```
- 256곳이라 목록 하나로 고르기에는 깁니다. `sido`로 묶어 **시도 → 시군구** 두 단계로 고르게 하는 것을 권장합니다.
- 순서는 바뀔 수 있으니 저장은 항상 `id`로 하세요. `id`는 바뀌지 않지만 이름은 행정구역 개편으로 바뀔 수 있습니다. (예: 6번 `광주광역시 서구` → `전남광주통합특별시 서구`)
- 화면에는 `fullName`을 쓰세요. 세종은 `sido`와 `sigungu`가 모두 `세종특별자치시`이고 `fullName`에는 한 번만 나옵니다.
- 일반구가 있는 시는 구 단위로만 있습니다. (예: `수원시 장안구`)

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
  - `PUSH`: 회원이 등록한 모든 기기로 앱 푸시. 등록된 기기가 없어도 선택할 수 있지만, 발송은 실패로 기록됩니다 (아래 "푸시 기기 등록")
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

### 푸시 기기 등록 / 해제
```http
POST /api/v1/devices
Authorization: Bearer eyJ...
{ "installationId": "cH4nG3-m3_FID0123456789", "platform": "ANDROID" }

DELETE /api/v1/devices/cH4nG3-m3_FID0123456789
Authorization: Bearer eyJ...
```
- `installationId`는 **Firebase Installation ID(FID)** 입니다 (200자 이하). 지원이 중단된 FCM 등록 토큰을 보내면 발송되지 않습니다.
- `platform`: `ANDROID` / `WEB`(웹 푸시용, 아직 사용하지 않음)
- 보내는 때: **로그인 직후**, FCM이 새 ID를 알려 줄 때, 로그인한 상태로 **앱을 시작할 때**. 같은 값을 다시 보내면 갱신만 하므로 여러 번 보내도 됩니다.
- 다른 회원이 쓰던 기기였다면 지금 회원의 기기로 바뀝니다.
- 로그아웃할 때는 **토큰을 지우기 전에** DELETE를 먼저 부릅니다. (부르지 않으면 로그아웃한 뒤에도 푸시가 옵니다)
- 앱을 지운 기기는 다음 발송 때 서버가 알아서 삭제합니다.

### 서버가 보내는 푸시
| 항목 | 값 |
|---|---|
| 종류 | 알림 메시지(`notification`의 `title`, `body`). 아래 `data`가 항상 함께 들어감 |
| `data.regionId` | 지역 id. 예: `"1"` |
| `data.forecastDate` | 예보 날짜(yyyy-MM-dd). 예: `"2026-12-15"` |
| 안드로이드 알림 채널 id | `weather_alert` |
| 우선순위 | `high` |

- 앱은 시작할 때 id가 `weather_alert`인 `NotificationChannel`을 만들어 두어야 합니다. Android 13 이상은 `POST_NOTIFICATIONS` 권한도 필요합니다.
- 앱이 **백그라운드**면 시스템이 알림을 자동으로 표시하고, **화면에 떠 있으면** `onMessageReceived`로 전달되므로 앱이 직접 표시해야 합니다.
- `data`는 알림을 눌렀을 때 그 지역과 날짜의 날씨를 여는 데 씁니다. `GET /api/v1/forecasts?regionId={regionId}&date={forecastDate}`에 그대로 넣으면 됩니다.
  - 값은 모두 **문자열**입니다. (FCM `data`는 문자열만 담을 수 있음)
  - 여러 지역을 묶은 알림은 **제목에 나오는 첫 번째 지역**의 값입니다.
  - 백그라운드에서 온 알림을 누르면 시작 액티비티 `Intent`의 extras에, 화면에 떠 있을 때는 `RemoteMessage.getData()`에 들어 있습니다.
  - 며칠 지난 알림을 누르면 그 날짜의 예보가 없어 404 `FORECAST_NOT_AVAILABLE`일 수 있으니 오늘 날씨를 보여 주는 등으로 처리하세요.
- 한 대라도 전달을 접수하면 발송 이력은 성공입니다. 실패하면 `failReason`에 사용자에게 보여 줄 수 있는 이유가 들어갑니다.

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
| 400 | CHANNEL_NOT_SUPPORTED | 선택할 수 없는 채널 (지금은 해당 없음) |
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
