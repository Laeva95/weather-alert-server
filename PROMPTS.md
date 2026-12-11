# 단계별 프롬프트 (Claude Code에 순서대로 붙여넣기)

**폴더 구성**
```
C:\dev\weather-alert\
├── server\    ← CLAUDE.md, PROMPTS.md를 여기에 두고 Claude Code 실행 (Phase 0~7)
└── android\   ← Phase 8에서 안드로이드 스튜디오로 생성
```

- 각 단계는 **새 대화로 시작해도 됩니다.** 프로젝트 규칙과 설계는 `CLAUDE.md`에 있어서 Claude Code가 자동으로 읽습니다.
- 한 단계가 끝나면 직접 실행해서 확인한 뒤 다음 단계로 넘어가세요.
- 단계 중간에 이해가 안 되는 부분은 "방금 만든 ○○가 왜 필요한지 설명해줘"처럼 바로 물어보세요.

---

## Phase 0. 프로젝트 생성 및 기본 설정

```
CLAUDE.md를 읽고 Phase 0을 진행해줘.

1. start.spring.io에서 Spring Boot 4.1의 최신 패치 버전을 확인하고 프로젝트를 생성해줘.
   - Gradle(Groovy), Java 21, group: com.example, artifact: weather-alert, package: com.example.weatheralert
   - 의존성: Spring Web MVC, Thymeleaf, Spring Data JPA, H2, Validation, Spring Security, Lombok, DevTools, Actuator
   - 생성된 파일을 현재 폴더에 풀어줘. (CLAUDE.md, PROMPTS.md는 그대로 둔다)
2. Spring Boot 4에서 H2 콘솔이 동작하도록 spring-boot-h2console 의존성을 추가해줘.
3. 외부 라이브러리 버전은 gradle/libs.versions.toml로 관리하도록 정리해줘. (Spring Boot가 관리하는 의존성은 버전 생략)
4. application.yml과 application-local.yml을 만들어줘.
   - 기본 활성 프로파일 local, H2 파일 모드(MODE=MySQL), H2 콘솔은 local에서만
   - JPA SQL 로그 보기 좋게, open-in-view false
   - 시크릿은 ${KMA_SERVICE_KEY} 같은 환경변수 참조로만
5. CLAUDE.md의 패키지 구조대로 빈 패키지를 만들고, global/config에 Clock 빈(Asia/Seoul)을 등록해줘.
6. 임시 SecurityConfig: 지금은 모든 요청 허용 + H2 콘솔 접근 가능하게. (Phase 3에서 교체)
7. 홈 화면("/") Thymeleaf 템플릿을 Bootstrap 5 CDN으로 반응형 레이아웃(헤더/본문/푸터 fragment)으로 만들어줘.
8. .gitignore에 data/, application-local-secret 관련 파일, .idea 개인 설정을 추가하고 git init 후 첫 커밋.
9. ./gradlew test와 bootRun으로 실행되는지 확인하고, 내가 확인할 URL(홈, /h2-console, /actuator/health)을 알려줘.

끝나면 IntelliJ에서 이 프로젝트를 여는 방법과 Run Configuration에 환경변수 넣는 방법도 짧게 알려줘.
```

---

## Phase 1. 지역 데이터와 격자 변환

```
Phase 1을 진행해줘: 지역(Region) 도메인과 위경도→기상청 격자 변환.

1. 기상청 LCC 격자 변환 공식(RE=6371.00877, GRID=5.0, SLAT1=30, SLAT2=60, OLON=126, OLAT=38, XO=43, YO=136)으로
   GridConverter를 만들어줘. 순수 자바 클래스로, 스프링 의존성 없이.
2. GridConverter 단위 테스트: 서울시청(37.5665, 126.9780) → (60, 127) 을 반드시 포함하고, 경계값 테스트도 추가.
3. Region 엔티티와 Repository를 만들고, data.sql로 주요 시군구 10곳(서울 2곳, 부산, 대구, 인천, 광주, 대전, 울산, 수원, 제주)을 넣어줘.
   nx, ny는 GridConverter로 계산한 값을 사용하고, 그 값이 맞는지 테스트로 확인해줘.
4. data.sql이 JPA 테이블 생성 이후에 실행되도록 설정해줘.
5. 지역 목록 조회 Service와 GET /api/v1/regions (인증 불필요) API를 만들어줘. 응답은 record DTO로.
6. 단계 요약에 "왜 위경도가 아니라 격자 좌표를 쓰는지"도 설명해줘.
```

---

## Phase 2. 기상청 API 연동 (외부 API 호출 핵심 단계)

```
Phase 2를 진행해줘: 기상청 단기예보 API 연동. CLAUDE.md의 "기상청 API" 섹션의 함정들을 모두 처리해줘.

1. KmaProperties(@ConfigurationProperties): baseUrl, serviceKey, 타임아웃. 시작 시 serviceKey가 비어 있으면 명확한 경고 로그.
2. RestClient 빈 설정: baseUrl, 연결 3초/읽기 5초 타임아웃, 요청/응답 로깅(서비스키는 마스킹).
3. 발표 기준시각 계산기(BaseTimeCalculator): Clock을 받아서 "지금 조회 가능한 가장 최근 발표 시각"을 계산.
   자정 직후(→ 전날 2300), 발표 직후 10분 이내(→ 이전 발표) 같은 경계 케이스를 테스트로 꼼꼼히.
4. KmaForecastClient 인터페이스 + RestClient 구현체:
   - 응답 DTO는 record로, 필요한 필드만.
   - resultCode != "00", JSON이 아닌(XML) 응답, 5xx, 타임아웃을 각각 구분해서 예외로 변환.
   - 일시적 오류(5xx, 타임아웃)만 Spring Framework 7 내장 @Retryable로 최대 2회 재시도.
5. ForecastService: (regionId, 날짜) → 일일 요약 DailyForecast(최저/최고기온, 최대 강수확률, 강수형태, 하늘상태, 시간대별 목록).
   PCP 같은 문자열 값 파싱 주의. 같은 격자+발표시각은 Caffeine 캐시(@Cacheable, TTL 30분).
6. 테스트: MockRestServiceServer로 정상 응답 / resultCode 오류 / XML 오류 응답 / 5xx 재시도를 검증. 테스트용 JSON 샘플은 src/test/resources에.
7. 화면과 API:
   - GET /api/v1/forecasts?regionId=1 (인증 불필요)
   - 웹: 지역을 고르면 오늘 날씨 요약을 보여주는 "날씨 미리보기" 페이지 (휴대폰 화면에서도 보기 좋게)
8. API 에러 응답 공통 처리: GlobalExceptionHandler(@RestControllerAdvice)에서 ProblemDetail + code 필드로 통일.
   외부 API 장애는 503과 사용자가 이해할 수 있는 메시지로.
9. 실제 키로 한 번 호출해서 동작하는지 확인하는 방법(IntelliJ 환경변수 설정, 확인 URL)을 알려줘.
   키가 아직 없으면 공공데이터포털에서 "기상청_단기예보 조회서비스" 활용신청하는 방법을 알려줘.
```

---

## Phase 3. 회원가입과 웹 로그인

```
Phase 3을 진행해줘: 회원 도메인과 웹 세션 로그인.

1. Member 엔티티/Repository/Service. 비밀번호는 BCrypt, 이메일 중복 검사.
2. SecurityConfig를 CLAUDE.md 7번 구조를 염두에 두고 다시 작성:
   - 지금은 웹용 SecurityFilterChain(폼 로그인, 세션)만 완성하고, /api/** 체인은 자리만 만들어 두기(공개 API만 허용, 나머지 거부).
   - 공개 경로: /, 로그인, 회원가입, 날씨 미리보기, 정적 리소스, /api/v1/regions, /api/v1/forecasts, (local) /h2-console
   - CSRF는 웹 체인에서 켜 두기. Thymeleaf 폼에 토큰이 들어가는지 확인.
3. 회원가입/로그인/로그아웃 화면 (Bootstrap, 반응형). 입력 검증 실패 메시지를 폼에 표시.
4. 헤더에 로그인 상태(닉네임, 로그아웃 버튼) 표시.
5. 테스트: 회원가입 서비스 테스트, 로그인 필요한 페이지 접근 시 로그인 화면으로 리다이렉트되는지 MockMvc 테스트.
6. 요약에 "세션 로그인과 나중에 앱에서 쓸 JWT의 차이"를 짧게 설명해줘.
```

---

## Phase 4. 알림 구독(조건) 관리

```
Phase 4를 진행해줘: 알림 구독(Subscription) CRUD.

1. Subscription 엔티티(CLAUDE.md 4번 참고)와 Repository/Service.
   - 조건은 최소 1개 이상 있어야 함(강수확률/최저기온/최고기온 중). 커스텀 검증 또는 서비스 검증으로.
   - 본인 구독만 조회/수정/삭제 가능 (다른 사람 것 접근 시 403/404).
   - 채널은 LOG, EMAIL만 선택 가능 (PUSH는 비활성).
2. 웹 화면: 내 알림 목록, 등록, 수정, 삭제, 켜기/끄기 토글. 등록 화면에서 지역 선택 시 오늘 예보를 미리 보여주면 좋음.
3. 서비스 계층 테스트 + 권한 테스트.
4. N+1 문제가 생기지 않는지 SQL 로그로 확인하고, 생기면 fetch join 등으로 해결 후 요약에 설명해줘.
```

---

## Phase 5. 스케줄러와 알림 발송

```
Phase 5를 진행해줘: 정해진 시각에 예보를 확인하고 알림 발송.

1. AlertRuleEvaluator: DailyForecast + Subscription 조건 → 알림 여부와 메시지 생성.
   예) "내일 아침 서울 종로구 강수확률 70%, 우산 챙기세요." 순수 로직이라 단위 테스트를 꼼꼼히.
2. NotificationSender 인터페이스와 구현체:
   - LogNotificationSender (local 기본)
   - EmailNotificationSender (spring-boot-starter-mail, 메일 설정이 있을 때만 빈 등록 @ConditionalOnProperty)
   - 채널별로 알맞은 sender를 고르는 NotificationDispatcher
3. NotificationScheduler: 매분 실행(zone Asia/Seoul), notifyTime이 된 활성 구독을 조회.
   - 같은 격자끼리 묶어서 기상청 API 호출을 최소화(캐시와 함께).
   - lastSentDate로 하루 중복 발송 방지. 서버가 잠깐 꺼져 있었던 경우도 고려(지난 시각 중 오늘 아직 안 보낸 것).
   - 한 건 실패가 전체를 멈추지 않게. 결과는 NotificationHistory에 저장.
4. 웹: 알림 발송 이력 페이지, 그리고 개발용 "지금 테스트 발송" 버튼(local 프로파일에서만).
5. 테스트: Clock을 고정해서 스케줄러 대상 선정 로직 테스트, 중복 발송 방지 테스트.
6. 요약에 "서버를 여러 대 띄우면 생기는 중복 실행 문제와 해결책(ShedLock 등)"을 설명만 해줘. 구현은 하지 않음.
```


### Phase 5-2. 이메일 인증 (추가 단계, 완료)

```
Phase 5-2를 진행해줘: 가입한 이메일 인증.

1. Member에 emailVerifiedAt 추가, EmailVerificationToken(원문 대신 SHA-256 해시 저장, 24시간 만료, 1회용).
2. 가입 트랜잭션이 커밋된 뒤 이벤트로 인증 메일 발송( AFTER_COMMIT). 메일 실패해도 가입은 유지.
   - 메일 미설정 시 인증 링크를 콘솔 로그로 출력.
3. 화면: /verify-email?token= (로그인 불필요), 내 정보에 인증 상태와 "인증 메일 다시 보내기"(1분 간격, 이전 링크 무효).
4. EMAIL 채널은 인증된 회원만: 등록/수정 화면 비활성 + 서비스 검증, 스케줄러/테스트 발송도 발송 직전 확인(미인증이면 실패 이력).
5. 테스트: 발급/인증/만료/재사용/재발송 제한/발송 실패, EMAIL 채널 제한.
```

### Phase 5-3. 중복 알림 방지와 묶음 발송 (추가 단계, 완료)

```
Phase 5-3을 진행해줘: 같은 사람에게 알림이 여러 번 가지 않게.

1. 등록/수정 시 같은 회원·지역·시각·채널의 알림이 있으면 거부(꺼 둔 것 포함), "기존 알림 수정하기" 링크 제공.
2. 스케줄러는 판정을 먼저 모두 끝내고, 맞은 알림을 회원 + 채널 + 알림 시각으로 묶어 한 통으로 발송 (지역이 달라도 묶음).
   - 한 건이면 기존 메시지 그대로, 여러 건이면 "OO 외 N곳" 제목에 지역별 본문.
   - 이력은 구독마다 남기고 묶음 건수(bundleSize) 표시. 묶음 발송 실패 시 모두 실패로 기록.
3. 조건 판정(OR)과 테스트 발송(단건)은 그대로.
```
---

## Phase 6. 앱을 위한 REST API와 JWT 인증

```
Phase 6을 진행해줘: 안드로이드 앱이 쓸 /api/v1 REST API와 JWT 인증.

1. /api/** SecurityFilterChain 완성: stateless, CSRF 비활성, JWT 인증 필터.
   - 인증 실패 401, 권한 없음 403을 ProblemDetail 형식으로 응답(AuthenticationEntryPoint, AccessDeniedHandler).
2. JWT: Access Token(30분) + Refresh Token(14일). 시크릿은 환경변수 JWT_SECRET.
   - Refresh Token은 DB에 저장하고, 재발급 시 교체(rotation), 로그아웃 시 삭제.
   - 라이브러리 선택 이유를 설명해줘 (jjwt 또는 spring-security-oauth2-jose 등).
3. API:
   - POST /api/v1/auth/signup, /login, /refresh, /logout
   - GET /api/v1/members/me
   - /api/v1/subscriptions CRUD (웹과 같은 Service 사용)
   - GET /api/v1/notifications (이력, 페이징 DTO로)
4. springdoc-openapi 3.x 추가: Swagger UI에 Bearer 인증 버튼, 각 API 설명과 예시. /swagger-ui.html은 local에서만 공개.
5. 테스트: 토큰 없이 401, 만료 토큰, 재발급, 다른 사용자 리소스 접근 403, 웹 세션 로그인이 여전히 정상 동작하는지.
6. 앱 개발용 API 명세 요약을 docs/api-for-android.md로 만들어줘 (엔드포인트, 요청/응답 예시, 에러 code 목록).
(추가) API 호출 횟수 제한: 토큰 버킷, 인증 API는 IP당 분당 10회, 그 외는 회원(없으면 IP)당 분당 60회, 초과 시 429 + Retry-After.
```

---

## Phase 7. 품질 정리와 배포 준비

```
Phase 7을 진행해줘: 품질 정리와 배포 준비.

1. 테스트 커버리지 점검(JaCoCo), 빠진 핵심 테스트 보강.
2. 로깅 정리: 요청 ID(MDC), 외부 API 호출 소요 시간 로그.
3. Actuator: health, info만 노출. 기상청 API 상태를 보여주는 커스텀 HealthIndicator(선택).
4. prod 프로파일 초안: MySQL 설정, Flyway 도입(현재 스키마를 V1 마이그레이션으로), ddl-auto validate.
   프록시(Nginx 등) 뒤 배포를 위해 server.forward-headers-strategy 설정 (호출 횟수 제한이 실제 사용자 IP를 쓰도록).
5. Dockerfile(멀티 스테이지)과 로컬 MySQL용 docker-compose.yml.
6. README.md: 프로젝트 소개, 실행 방법, 환경변수 목록, 기술 스택, 구조도.
```

---

## Phase 8. 안드로이드 앱 (안드로이드 스튜디오 + Claude Code)

> 서버 프로젝트 옆에 `android/` 폴더를 만들고, 안드로이드 스튜디오에서 새 프로젝트(Empty Views Activity, Java)를 생성한 뒤 진행하세요.
> 그 폴더에서 Claude Code를 실행하면 됩니다.

```
../server/docs/api-for-android.md 와 ../server/CLAUDE.md를 읽고,
이 안드로이드 프로젝트(Java)로 날씨 알림 앱을 만들어줘. 먼저 계획과 화면 목록을 보여주고 단계별로 진행해줘.

- 네트워크: Retrofit + OkHttp, 로컬 서버 주소는 에뮬레이터 기준 http://10.0.2.2:8080 (debug 빌드에서만 http 허용)
- 인증: 로그인 후 Access/Refresh Token을 안전하게 저장, 401이면 자동 재발급 후 재시도(OkHttp Authenticator)
- 화면: 로그인/회원가입, 오늘 날씨, 내 알림 목록/등록/수정, 알림 이력
- 구조: MVVM (ViewModel + LiveData), Repository 패턴
- 에러: 서버의 ProblemDetail code를 사용자 메시지로 변환
- 그다음 단계로 FCM 푸시: 서버에 DeviceToken 엔티티, POST /api/v1/devices, FcmNotificationSender(firebase-admin) 추가,
  구독 채널에 PUSH 활성화. 서버 쪽 변경은 ../server에서 별도로 진행할 수 있게 해야 할 일을 정리해줘.
  (웹 브라우저 푸시도 같은 FCM으로 보낸다. DeviceToken의 platform은 ANDROID/WEB 두 가지로 설계)
```

### Phase 8-2. 웹 푸시 (서버 프로젝트에서 진행)

> 안드로이드 FCM 서버 작업과 같은 Firebase 프로젝트를 사용합니다. 이 프롬프트는 `server` 폴더에서 실행하세요.
> 준비물: Firebase 콘솔에서 **웹 앱 등록**(firebaseConfig), Cloud Messaging 설정의 **웹 푸시 인증서(VAPID 키)**,
> 서버 발송용 **서비스 계정 키(JSON, git 제외)**.

```
Phase 8-2를 진행해줘: 웹 브라우저 푸시 알림 (FCM 웹 푸시).

1. 웹 화면: 내 알림 페이지에 "이 브라우저에서 알림 받기" 버튼.
   - 누르면 브라우저 알림 권한 요청 → 허용 시 FCM 토큰 발급 → 서버에 저장 (웹 세션 + CSRF로 저장, /api를 JS로 부르지 않는다)
   - 이미 등록된 브라우저면 "알림 받는 중" 표시와 해제 버튼
2. 서비스 워커 firebase-messaging-sw.js: 탭을 닫아 둬도 알림 표시, 알림 클릭 시 내 알림 페이지 열기.
3. 서버: DeviceToken(platform=WEB) 저장/삭제, FcmNotificationSender가 회원의 ANDROID/WEB 토큰 모두에 발송.
   - 만료/무효 토큰(UNREGISTERED 등) 응답이 오면 해당 토큰 삭제.
4. Firebase 웹 설정값(firebaseConfig, VAPID 공개키)은 설정 파일/환경변수로 주입. 서비스 계정 키는 절대 커밋하지 않는다.
5. 테스트: 토큰 등록/해제, 다른 회원 토큰 접근 불가, 무효 토큰 삭제, 발송 대상 선정(FCM 클라이언트는 목으로 대체).
6. 요약에 웹 푸시 동작 원리(Push API, Service Worker, VAPID)와 브라우저별 지원 범위
   (아이폰은 사파리 "홈 화면에 추가" 후에만 가능, HTTPS 필요·localhost 예외)를 설명해줘.
```

---

## 막혔을 때 쓰는 프롬프트

```
지금 [에러 메시지 붙여넣기] 에러가 나. 원인을 먼저 설명하고, 고치기 전에 어떻게 고칠지 알려줘.
```

```
Phase N에서 만든 코드를 리뷰해줘. 실무 기준으로 문제될 부분, 더 나은 방법, 내가 공부해야 할 개념을 정리해줘. 코드는 아직 고치지 마.
```

```
지금까지 만든 구조를 다이어그램(Mermaid)으로 docs/architecture.md에 그려줘.
```
