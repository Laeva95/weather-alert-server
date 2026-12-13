# 날씨 기반 알림 서비스 (weather-alert) - 서버

지역과 조건(강수확률, 최저기온, 최고기온)을 등록하면, 정한 시각에 기상청 단기예보를 확인해
조건에 하나라도 맞을 때 알려 주는 서비스입니다.
이 저장소는 **서버**입니다. 웹 화면과 안드로이드 앱용 REST API를 함께 제공하고, 알림을 보냅니다.

| 구분 | 주소 |
|---|---|
| 실제 서버 | https://myweather-test.duckdns.org |
| 안드로이드 앱 "날씨 알림" | [weather-alert-android](https://github.com/Laeva95/weather-alert-android) |

> 학습용 프로젝트입니다. 단계별 진행 기록은 [PROMPTS.md](PROMPTS.md), 개발 규칙은 [CLAUDE.md](CLAUDE.md)에 있습니다.

## 주요 기능

| 기능 | 내용 | 코드 |
|---|---|---|
| 로그인 / 회원가입 | 웹은 세션, 앱은 JWT(Access + Refresh Token). 이메일 인증 | `member` |
| 날씨 | 전국 시·군·구 256곳의 날짜별 예보 (웹 메뉴 이름은 "날씨 미리보기") | `region`, `forecast` |
| 내 알림 | 지역, 시각, 조건, 알림 방법을 등록·수정·삭제, 켜기/끄기 | `subscription` |
| 발송 이력 | 보낸 알림의 성공/실패와 이유 (최근 30일) | `notification` |
| 앱 푸시 | 안드로이드 앱에 로그인한 기기로 발송 (웹 브라우저 푸시는 아직 없음) | `device`, `notification` |

API에는 호출 횟수 제한(토큰 버킷)과 공통 오류 형식(ProblemDetail, RFC 9457)을 적용했습니다.

## 알림 규칙

- **조건**: 강수확률 이상 / 최저기온 이하 / 최고기온 이상 중 하나 이상을 정하고, 하나라도 맞으면 보냅니다.
- **예보 날짜**: 알림 시각이 12시 전이면 오늘(남은 시간 기준), 12시부터는 내일 예보로 확인합니다.
- **횟수**: 매분 확인하고, 알림마다 하루 한 번만 처리합니다. 조건에 맞지 않은 날은 보내지 않고 이력도 남지 않습니다.
- **늦은 발송**: 서버가 꺼져 있었거나 예보 조회에 실패하면, 같은 날 2시간 안에서만 늦게라도 보냅니다. 예보를 끝내 가져오지 못하면 실패 이력을 남깁니다.
- **중복과 묶음**: 지역·시각·방법이 모두 같은 알림은 하나만 등록됩니다. 시각과 방법이 같으면 여러 지역을 한 통으로 보냅니다.
- **보관**: 발송 이력은 30일 동안 보관합니다.

| 알림 방법 | 코드 | 동작 |
|---|---|---|
| 앱 푸시 | `PUSH` | 로그인한 모든 기기로 보내고, 한 대라도 성공하면 성공. 기기나 서비스 계정 키가 없으면 실패로 기록 |
| 이메일 | `EMAIL` | 이메일을 인증한 회원만 선택. 서버에 메일 설정이 없으면 로그로 대체 |
| 기록만 남기기 (개발용) | `LOG` | 서버 로그와 발송 이력에만 남김 |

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
├── subscription  # 내 알림(알림 조건) 등록·수정·삭제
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

`main`에 push하면 GitHub Actions가 테스트한 뒤 서버를 업데이트합니다. 문서만 바꾼 push는 배포하지 않습니다.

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
- [안드로이드 앱 README](https://github.com/Laeva95/weather-alert-android#readme): 앱 화면, 실행과 설치 방법
