package com.example.weatheralert.notification.push;

import com.google.auth.oauth2.GoogleCredentials;
import com.google.firebase.FirebaseApp;
import com.google.firebase.FirebaseOptions;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * 서비스 계정 키 파일이 있으면 FCM 클라이언트를, 없거나 읽을 수 없으면 UnavailablePushClient를 등록한다.
 * 키를 올리기 전에 배포되거나 키가 잘못돼도 서버(날씨 조회, 이메일 알림 등)는 켜져야 하므로 예외를 던지지 않는다.
 */
@Slf4j
@Configuration
public class PushClientConfig {

	private static final String APP_NAME = "weather-alert";
	private static final int CONNECT_TIMEOUT_MILLIS = 3_000;
	private static final int READ_TIMEOUT_MILLIS = 5_000;

	@Bean
	public PushClient pushClient(FirebaseProperties properties) {
		String path = properties.credentialsPath();
		if (path == null || path.isBlank()) {
			log.info("[푸시] FIREBASE_CREDENTIALS_PATH가 없어 앱 푸시를 보내지 않습니다");
			return new UnavailablePushClient();
		}
		try {
			Path file = Path.of(path.strip());
			if (!Files.isRegularFile(file)) {
				log.warn("[푸시] 서비스 계정 키 파일이 없어 앱 푸시를 보내지 않습니다: {}", file);
				return new UnavailablePushClient();
			}
			return new FirebasePushClient(initialize(file));
		} catch (IOException | RuntimeException e) {
			// 예외 메시지에 키 내용 일부가 섞일 수 있으므로 종류만 남긴다
			log.warn("[푸시] 서비스 계정 키를 읽지 못해 앱 푸시를 보내지 않습니다 ({}). 파일 내용과 읽기 권한을 확인하세요",
				e.getClass().getSimpleName());
			return new UnavailablePushClient();
		}
	}

	private static FirebaseApp initialize(Path file) throws IOException {
		try (InputStream key = Files.newInputStream(file)) {
			FirebaseApp app = FirebaseApp.initializeApp(FirebaseOptions.builder()
				.setCredentials(GoogleCredentials.fromStream(key))
				.setConnectTimeout(CONNECT_TIMEOUT_MILLIS)
				.setReadTimeout(READ_TIMEOUT_MILLIS)
				.build(), APP_NAME);
			log.info("[푸시] FCM 발송 준비 완료");
			return app;
		}
	}
}
