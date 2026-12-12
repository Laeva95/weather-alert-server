# syntax=docker/dockerfile:1
# ===== 1단계: 빌드 (JDK + Gradle) =====
# 멀티 스테이지: 빌드 도구(JDK, Gradle 캐시)는 최종 이미지에 넣지 않아 이미지가 작고 안전하다.
# eclipse-temurin 이미지는 amd64/arm64를 모두 지원 → Oracle의 Arm(Ampere) 서버에서도 그대로 빌드된다.
FROM eclipse-temurin:21-jdk AS build
WORKDIR /workspace

# 의존성 다운로드를 소스보다 먼저: 소스만 바뀌면 이 층(layer)은 캐시를 재사용해서 빌드가 빨라진다
COPY gradlew settings.gradle build.gradle ./
COPY gradle gradle
# Windows에서 복사해도 실행되도록 줄바꿈(CRLF)을 고치고 실행 권한을 준다
RUN sed -i 's/\r$//' gradlew && chmod +x gradlew && ./gradlew dependencies --no-daemon -q > /dev/null

COPY src src
# 테스트는 이미지 빌드 전에 PC/CI에서 실행한다 (컨테이너 빌드 시간을 줄이기 위해)
RUN ./gradlew bootJar --no-daemon -x test \
 && java -Djarmode=tools -jar build/libs/*.jar extract --layers --launcher --destination build/extracted

# ===== 2단계: 실행 (JRE만) =====
FROM eclipse-temurin:21-jre
WORKDIR /app

# root가 아닌 사용자로 실행 (컨테이너가 뚫려도 피해를 줄인다)
RUN groupadd --system app && useradd --system --gid app app

# 잘 안 바뀌는 것(라이브러리)부터 복사: 코드만 바꿨을 때 이미지 업데이트가 작아진다
COPY --from=build /workspace/build/extracted/dependencies/ ./
COPY --from=build /workspace/build/extracted/spring-boot-loader/ ./
COPY --from=build /workspace/build/extracted/snapshot-dependencies/ ./
COPY --from=build /workspace/build/extracted/application/ ./

USER app
ENV TZ=Asia/Seoul \
    SPRING_PROFILES_ACTIVE=prod \
    JAVA_TOOL_OPTIONS="-XX:MaxRAMPercentage=75 -XX:+ExitOnOutOfMemoryError"
EXPOSE 8080
ENTRYPOINT ["java", "org.springframework.boot.loader.launch.JarLauncher"]
