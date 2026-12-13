# 날씨 기반 알림 서비스 (weather-alert)

사용자가 지역과 조건(강수확률, 최저/최고기온)을 등록하면, 정해진 시각에 기상청 예보를 조회해서
조건에 맞을 때 알림을 보내는 서비스입니다.
**학습용 프로젝트**이며, 웹(스프링부트)을 먼저 만들고 이후 안드로이드 앱을 같은 서버에 붙일 예정입니다.

---

## 1. 작업 규칙 (Claude Code가 반드시 지킬 것)

- **단계(Phase) 단위로 작업한다.** `PROMPTS.md`의 현재 단계만 진행하고, 다음 단계는 사용자가 요청할 때 시작한다.
- 작업 전에 **무엇을 어떤 파일에 만들지 계획을 먼저 짧게 보여주고**, 그다음 구현한다.
- 코드를 바꾼 뒤에는 `./gradlew test`(Windows는 `gradlew.bat test`)를 실행해서 통과를 확인한다. 실패하면 고치고 나서 끝낸다.
- 단계가 끝나면 **한국어로 3~5줄 요약**: 무엇을 만들었고, 왜 그렇게 설계했는지, 새로 등장한 개념이 무엇인지. (학습 목적)
- 사용자가 직접 확인할 수 있는 방법(실행할 URL, 테스트 방법)을 함께 알려준다.
- **API 키, 비밀번호, JWT 시크릿은 절대 코드나 커밋에 넣지 않는다.** 환경변수 또는 `application-local.yml`(git 제외)로만 주입한다.
- 라이브러리를 추가할 때는 이유를 한 줄로 설명하고, Spring Boot 4.1과 호환되는지 확인한다.
- 의미 있는 단위로 git 커밋한다. 커밋 메시지는 한국어, `feat: ...`, `fix: ...`, `test: ...`, `docs: ...` 형식.
- 모르는 것이 있으면 추측해서 진행하지 말고 사용자에게 묻는다.

---

## 2. 기술 스택

| 구분 | 선택 | 비고 |
|---|---|---|
| 언어 | Java 21 | records, switch 패턴, text block 적극 사용 |
| 프레임워크 | Spring Boot 4.1.x (Spring Framework 7) | 아래 "Spring Boot 4 주의사항" 참고 |
| 빌드 | Gradle (Groovy DSL) + `gradle/libs.versions.toml` | 안드로이드 스튜디오도 같은 버전 카탈로그 방식을 써서 일관성 유지 |
| 웹 화면 | Thymeleaf + Bootstrap 5 (WebJar로 서버가 직접 제공, 외부 CDN 사용 금지) | **반응형 필수**: 휴대폰 브라우저에서도 깨지지 않게 |
| DB | H2 (파일 모드, `MODE=MySQL`) | 나중에 MySQL로 교체 예정이므로 MySQL 호환 모드 사용 |
| ORM | Spring Data JPA | |
| 보안 | Spring Security | 웹: 세션(폼 로그인) / API: JWT (Phase 6) |
| 외부 API 호출 | `RestClient` | `RestTemplate`은 사용하지 않는다 (Boot 4.2부터 deprecated) |
| 재시도 | Spring Framework 7 내장 `@Retryable` + `@EnableResilientMethods` | 별도 spring-retry 라이브러리 추가 금지 |
| 캐시 | Spring Cache + Caffeine | 나중에 Redis로 교체 가능하게 `@Cacheable` 추상화만 사용 |
| 스케줄링 | `@Scheduled` | 시간대는 항상 `Asia/Seoul` |
| 메일 | spring-boot-starter-mail | local에서는 로그 발송기로 대체 |
| API 문서 | springdoc-openapi **3.x** (`springdoc-openapi-starter-webmvc-ui`) | 2.x는 Boot 3 전용이라 Boot 4에서 동작하지 않음 |
| 기타 | Lombok, Validation, Actuator, DevTools | |
| 테스트 | JUnit 5, AssertJ, MockMvc, `MockRestServiceServer` | |

### Spring Boot 4 주의사항 (인터넷 예제 대부분이 3.x 기준이라 자주 틀림)

- 웹 스타터 이름: `spring-boot-starter-web` 대신 **`spring-boot-starter-webmvc`**. 테스트도 모듈별(`spring-boot-starter-webmvc-test` 등)로 나뉜다.
- 자동 설정이 모듈로 쪼개졌다. **H2 콘솔은 `org.springframework.boot:spring-boot-h2console` 의존성이 있어야 동작**한다. (H2 드라이버만으로는 `/h2-console`이 404)
- Jackson 3 사용: `ObjectMapper` 등은 `tools.jackson.databind` 패키지. (`@JsonProperty` 같은 어노테이션은 여전히 `com.fasterxml.jackson.annotation`)
- 테스트에서 `@MockBean` 대신 **`@MockitoBean`** 사용.
- Jakarta EE 11 기준. `javax.*` import는 쓰지 않는다.
- 의존성 이름이나 설정이 헷갈리면 추측하지 말고 start.spring.io 메타데이터나 공식 문서로 확인한다.

---

## 3. 아키텍처 원칙 (앱 확장 대비)

1. **로직은 Service에만 둔다.** Controller는 요청/응답 변환만 한다.
2. **컨트롤러를 두 종류로 나눈다.**
   - `web` 패키지: `@Controller`, Thymeleaf 화면 반환, 세션 로그인. URL은 `/`, `/subscriptions/**` 등.
   - `api` 패키지: `@RestController`, JSON 반환. URL은 **`/api/v1/**`**. 안드로이드 앱이 사용.
   - 둘 다 **같은 Service를 호출**한다. 웹 화면이 `/api`를 JS로 호출하는 구조는 만들지 않는다.
3. **Entity를 컨트롤러 밖으로 내보내지 않는다.** 요청/응답은 record DTO 사용.
4. **API 에러 응답은 `ProblemDetail`(RFC 9457)로 통일**한다. `@RestControllerAdvice`에서 처리. 앱에서 파싱하기 쉽게 `code` 필드를 추가한다.
5. **현재 시각은 `Clock` 빈으로 주입**받는다. (`LocalDateTime.now()` 직접 호출 금지 → 스케줄러/기준시각 테스트 가능)
6. **알림 발송은 인터페이스로 추상화**한다. `NotificationSender` 구현체: `LogNotificationSender`(local 기본), `EmailNotificationSender`, `FcmNotificationSender`(앱 푸시. FCM 호출은 `PushClient` 인터페이스로 분리).
7. 외부 API 클라이언트는 **인터페이스 + 구현체**로 만들어 테스트에서 쉽게 대체할 수 있게 한다.

### 패키지 구조

```
com.example.weatheralert
├── global
│   ├── config        # Security, RestClient, Cache, Scheduling, Clock, OpenAPI 설정
│   ├── error         # ErrorCode, BusinessException, GlobalExceptionHandler(API), 웹용 에러 처리
│   ├── security      # UserDetails, (Phase 6) JWT 필터/프로바이더
│   ├── ratelimit     # (Phase 6) API 호출 횟수 제한 (토큰 버킷)
│   ├── cleanup       # 오래된 데이터 정리 스케줄러 (만료 토큰, 30일 지난 발송 이력)
│   └── logging       # (Phase 7) 요청 ID(MDC, X-Request-Id)
├── member            # 회원 (entity, repository, service, web, api, dto)
├── region            # 지역 + 위경도→격자 변환(GridConverter)
├── forecast          # 기상청 API 클라이언트, 예보 요약(ForecastService)
├── subscription      # 알림 구독(조건) CRUD
├── device            # 푸시를 받을 기기(Firebase Installation ID) 등록/해제
└── notification      # 스케줄러, 조건 판정, NotificationSender, 발송 이력
```

각 도메인 패키지 안은 `entity / repository / service / web / api / dto`로 나눈다.

---

## 4. 도메인 모델 (초안, 구현하면서 다듬어도 됨)

- **Member**: id, email(unique), password(BCrypt), nickname, role(USER/ADMIN), createdAt, emailVerifiedAt(null = 미인증)
- **EmailVerificationToken** (Phase 5-2): id, member, tokenHash(SHA-256, 원문 저장 금지), expiresAt, usedAt, createdAt
  - EMAIL 채널은 이메일 인증을 마친 회원만 선택/발송 가능
- **RefreshToken** (Phase 6): id, member, tokenHash(SHA-256), expiresAt, createdAt. 기기(로그인)마다 1행, 재발급 시 교체, 로그아웃 시 삭제
- **Region**: id, sido, sigungu, latitude, longitude, nx, ny
  - 전국 시·군·구 256곳. 출처는 기상청 격자_위경도(2610) 엑셀이며, 값을 추측해서 만들지 않는다. id 1~10은 처음부터 있던 지역이라 id와 좌표를 바꾸지 않는다.
  - local은 `data.sql`, prod는 Flyway(V2, V4). 지역을 바꾸면 **둘 다** 고친다 (`FlywayMigrationTest`가 비교한다).
  - nx, ny는 엑셀 값을 쓰고, `GridConverter` 계산값과 비교하는 테스트로 검증한다. (검증 기준: 서울시청 37.5665, 126.9780 → nx=60, ny=127)
- **Subscription**: id, member, region, notifyTime(LocalTime), rainProbabilityThreshold(%, nullable), minTempBelow(nullable), maxTempAbove(nullable), channel(LOG/EMAIL/PUSH), enabled, lastSentDate
- **NotificationHistory**: id, subscription, sentAt, channel, message, success, failReason
- **Device** (Phase 8): id, member, installationId(unique, Firebase Installation ID), platform(ANDROID/WEB), updatedAt
  - FCM 등록 토큰 방식은 지원 중단되어 쓰지 않는다. 발송도 `token`이 아니라 `fid`로 한다 (firebase-admin 9.10.0 이상)

---

## 5. 기상청 API (공공데이터포털 "기상청_단기예보 조회서비스")

- 엔드포인트: `https://apis.data.go.kr/1360000/VilageFcstInfoService_2.0/getVilageFcst`
- 파라미터: `serviceKey`, `pageNo`, `numOfRows`, `dataType=JSON`, `base_date`(yyyyMMdd), `base_time`(HHmm), `nx`, `ny`
- **발표 시각**: 02, 05, 08, 11, 14, 17, 20, 23시. 발표 후 약 10분 뒤부터 조회 가능 → 현재 시각 기준으로 "조회 가능한 가장 최근 발표 시각"을 계산하는 로직 필요 (자정 직후면 전날 23시).
- 주요 카테고리: `TMP`(기온), `TMN`(최저), `TMX`(최고), `POP`(강수확률), `PTY`(강수형태), `SKY`(하늘상태), `PCP`(강수량), `REH`(습도), `WSD`(풍속)
- **자주 겪는 함정 (반드시 처리)**
  - 서비스키 이중 인코딩: **Decoding 키를 저장**하고, URI를 만들 때 한 번만 인코딩되게 한다. 실제 호출로 확인.
  - `dataType=JSON`이어도 **인증 실패 등 오류는 XML로 응답**하는 경우가 있다. 응답이 JSON이 아니면 원문을 로그에 남기고 명확한 예외로 변환한다.
  - 정상 HTTP 200이어도 `response.header.resultCode`가 `00`이 아니면 실패다.
  - `PCP` 값은 "강수없음", "1mm 미만" 같은 문자열이다. 숫자로 바로 파싱하지 않는다.
- 같은 격자(nx, ny) + 같은 발표 시각은 결과가 같으므로 **캐시**한다. (캐시 키: nx, ny, baseDate, baseTime)
- 타임아웃: 연결 3초, 읽기 5초. 일시적 오류(5xx, 타임아웃)만 최대 2회 재시도.

---

## 6. 설정 / 프로파일

- 프로파일: `local`(기본, H2) / `test` / 나중에 `prod`(MySQL)
- H2 URL: `jdbc:h2:file:./data/weather-alert;MODE=MySQL` (재시작해도 데이터 유지). `./data/`는 `.gitignore`.
- H2 콘솔(`/h2-console`)은 **local 프로파일에서만** 켠다. Security에서 해당 경로 허용 + frameOptions sameOrigin.
- `ddl-auto`: local은 `update`. MySQL로 옮길 때 Flyway로 전환한다.
- 시크릿은 환경변수로 주입: `KMA_SERVICE_KEY`, `JWT_SECRET`(Phase 6), `MAIL_USERNAME`/`MAIL_PASSWORD`(선택, 없으면 메일 대신 로그 출력), `FIREBASE_CREDENTIALS_PATH`(선택, 서비스 계정 키 **파일 경로**. 없으면 PUSH만 실패로 기록)
- 인증 링크 주소: `APP_BASE_URL`(기본 `http://localhost:8080`, 배포 시 실제 도메인)
  - IntelliJ에서는 Run Configuration의 Environment variables에 설정.
- 서버 시간대: `Asia/Seoul` 고정 (`Clock` 빈, `@Scheduled(zone = "Asia/Seoul")`).

---

## 7. 앱(안드로이드) 확장 계획 — 지금부터 지켜야 할 것

- 앱이 쓸 기능은 모두 `/api/v1/**` REST API로도 제공한다. (Phase 6에서 정리)
- API 인증은 **JWT (Access + Refresh Token)**, 세션을 쓰지 않는다(stateless).
- Security는 `SecurityFilterChain`을 2개로 나눈다: `@Order(1)` `/api/**` → JWT, stateless / `@Order(2)` 나머지 → 세션 폼 로그인.
- API 응답 필드명은 camelCase, 날짜는 ISO-8601 문자열.
- 페이징 응답은 Spring `Page`를 그대로 노출하지 않고 전용 DTO(`content`, `page`, `size`, `totalElements`, `hasNext`)로 감싼다.
- Swagger(`/swagger-ui.html`)에 JWT 인증을 붙여서, 앱 개발할 때 API 명세로 그대로 사용한다.
- 알림 채널 `PUSH`는 FCM으로 보낸다. 서비스 계정 키가 없어도 LOG로 대체하지 않고 실패로 기록한다 (안 온 알림이 성공으로 보이지 않게).
  - PUSH는 **안드로이드 앱 + 웹 브라우저(FCM 웹 푸시)** 둘 다 대상이다. 회원의 ANDROID/WEB 기기 모두에 발송한다. (Phase 8-2)
- 안드로이드 에뮬레이터에서 로컬 서버 주소는 `http://10.0.2.2:8080`.
