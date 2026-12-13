# weather-alert (날씨 기반 알림 서비스)

지역과 조건(강수확률, 최저/최고기온)을 등록하면, 정해진 시각에 기상청 단기예보를 확인해서
조건에 맞을 때 알림(이메일/앱 푸시/로그)을 보내 주는 서비스입니다.
웹 화면(Thymeleaf)과 안드로이드 앱용 REST API(`/api/v1/**`, JWT)를 같은 서버에서 제공합니다.

> 학습용 프로젝트입니다. 단계별 진행 기록은 [PROMPTS.md](PROMPTS.md), 개발 규칙은 [CLAUDE.md](CLAUDE.md)에 있습니다.

## 주요 기능

- 회원가입/로그인 (웹: 세션, 앱: JWT Access + Refresh Token), 이메일 인증
- 전국 시·군·구 256곳의 예보 조회 (기상청 API, 같은 격자·발표시각은 캐시)
- 알림 구독 CRUD: 알림 시각, 강수확률 이상 / 최저기온 이하 / 최고기온 이상, 채널(LOG/EMAIL/PUSH)
- 매분 스케줄러가 조건을 판정해 발송, 발송 이력 (최근 30일 보관)
- API 호출 횟수 제한(토큰 버킷), ProblemDetail(RFC 9457) 오류 응답, Swagger 문서(local)

## 기술 스택

| 구분 | 사용 |
|---|---|
| 언어 / 프레임워크 | Java 21, Spring Boot 4.1 (Spring Framework 7) |
| 빌드 | Gradle (Groovy DSL) + 버전 카탈로그(`gradle/libs.versions.toml`) |
| 웹 | Spring MVC, Thymeleaf, Bootstrap 5 |
| 보안 | Spring Security (세션 폼 로그인 / OAuth2 Resource Server JWT) |
| DB | local: H2 파일 모드(MySQL 호환) / prod: MySQL 8.4 + Flyway |
| 외부 API | RestClient, `@Retryable`(Spring 7 내장), Caffeine 캐시 |
| 운영 | Actuator(health, info), 요청 ID 로그(MDC), Docker, Caddy(HTTPS) |
| 테스트 | JUnit 5, AssertJ, MockMvc, MockRestServiceServer, JaCoCo |

## 구조

```mermaid
flowchart LR
    Browser[웹 브라우저] -->|세션| Web[web 컨트롤러<br/>Thymeleaf]
    App[안드로이드 앱] -->|JWT| Api["api 컨트롤러<br/>/api/v1/**"]
    Web --> Service[Service]
    Api --> Service
    Service --> DB[(H2 / MySQL)]
    Service --> KMA[기상청 단기예보 API]
    Scheduler[NotificationScheduler<br/>매분] --> Service
    Service --> Sender[NotificationSender<br/>LOG / EMAIL / PUSH]
```

```
com.example.weatheralert
├── global        # config, error, security, ratelimit, cleanup, logging
├── member        # 회원, 이메일 인증, JWT 로그인
├── region        # 지역 + 위경도→격자 변환
├── forecast      # 기상청 클라이언트, 예보 요약
├── subscription  # 알림 구독 CRUD
├── device        # 푸시를 받을 기기 등록/해제
└── notification  # 스케줄러, 조건 판정, 발송, 이력
```

배포 구성 (Oracle Cloud 무료 VM 한 대):

```
인터넷 ──443/80──▶ Caddy (HTTPS 자동 발급) ──▶ app (Spring Boot, prod) ──▶ MySQL
                   └ Docker Compose 내부 네트워크: app, MySQL은 외부에 열리지 않음
```

## 실행 방법

### 1) 개발용 (local 프로파일, H2)

```powershell
.\gradlew.bat bootRun
```

- 웹: http://localhost:8080
- Swagger: http://localhost:8080/swagger-ui.html
- H2 콘솔: http://localhost:8080/h2-console (JDBC URL `jdbc:h2:file:./data/weather-alert`, 사용자 `sa`)
- 데이터는 `./data/`에 저장됩니다 (git 제외).

### 2) 테스트와 커버리지

```powershell
.\gradlew.bat test
```

커버리지 리포트: `build/reports/jacoco/test/html/index.html`

### 3) prod 설정을 내 PC에서 확인 (Docker, MySQL)

```powershell
Copy-Item .env.example .env   # 값 채우기
docker compose up -d --build
```

- http://localhost:8081 (IntelliJ의 8080과 겹치지 않게)
- 종료: `docker compose down` / DB까지 삭제: `docker compose down -v`

### 4) 실제 서버 배포

[docs/deploy-oracle.md](docs/deploy-oracle.md) 참고 (Oracle Cloud Always Free + Docker Compose + Caddy).

## 환경변수

시크릿은 코드나 git에 넣지 않고 환경변수(IntelliJ Run Configuration, 또는 `.env`)로만 주입합니다.

| 이름 | 필수 | 설명 |
|---|---|---|
| `KMA_SERVICE_KEY` | 예보를 쓰려면 | 공공데이터포털 기상청 단기예보 **Decoding** 키 |
| `JWT_SECRET` | prod 필수 | Base64, 32바이트 이상. local에서 없으면 임시 키(재시작 시 로그인 풀림) |
| `MAIL_USERNAME`, `MAIL_PASSWORD` | 선택 | Gmail 주소와 앱 비밀번호. 없으면 메일 대신 로그 출력 |
| `FIREBASE_CREDENTIALS_PATH` | 선택 | Firebase 서비스 계정 키(JSON) **파일 경로**. 없으면 앱 푸시만 실패로 기록 |
| `APP_BASE_URL` | 배포 시 | 인증 메일 링크 주소 (기본 `http://localhost:8080`) |
| `SPRING_PROFILES_ACTIVE` | | `local`(기본) / `prod` (Docker 이미지 기본값 prod) |
| `DB_HOST`, `DB_PORT`, `DB_NAME`, `DB_USERNAME` | prod | 기본 `localhost`, `3306`, `weather_alert`, `weather` |
| `DB_PASSWORD` | prod 필수 | MySQL 비밀번호 |
| `DOMAIN` | 배포 시 | `deploy/.env`: HTTPS 인증서를 받을 도메인 |

JWT_SECRET 만들기 (PowerShell):

```powershell
$b = New-Object byte[] 48; [Security.Cryptography.RandomNumberGenerator]::Create().GetBytes($b); [Convert]::ToBase64String($b)
```

## 운영 확인

- `GET /actuator/health`: 서버 상태 (`UP`). ADMIN으로 로그인하면 DB, 디스크, 기상청 API(`kma`) 세부 항목이 보입니다.
  기상청 호출이 실패 중이면 전체 상태가 `DEGRADED`(HTTP 200)가 됩니다.
- `GET /actuator/info`: 빌드 버전, Java 버전
- 모든 응답에 `X-Request-Id` 헤더가 있고, 로그 각 줄에 같은 ID가 찍힙니다 (스케줄러는 `sch-xxxxxxxx`).

## 문서

- [docs/api-for-android.md](docs/api-for-android.md): 앱 개발용 API 요약 (인증 흐름, 오류 코드, 호출 제한)
- [docs/deploy-oracle.md](docs/deploy-oracle.md): 서버 배포 가이드
