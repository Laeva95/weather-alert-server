package com.example.weatheralert.notification.push;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.example.weatheralert.notification.sender.NotificationSendException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;

/** 서비스 계정 키가 없거나 잘못돼도 예외 없이 "푸시 불가" 상태로 시작하는지 */
@ExtendWith(OutputCaptureExtension.class)
class PushClientConfigTest {

	private static PushClient create(String path) {
		return new PushClientConfig().pushClient(new FirebaseProperties(path));
	}

	@ParameterizedTest
	@NullSource
	@ValueSource(strings = {"", "  ", "/no/such/firebase-key.json", "bad\u0000path"})
	@DisplayName("경로가 없거나 파일이 없으면 시작은 되고, 보낼 때만 실패한다")
	void 키_없음(String path) {
		PushClient client = create(path);

		assertThat(client).isInstanceOf(UnavailablePushClient.class);
		assertThatThrownBy(() -> client.send(List.of("fid"), "제목", "본문", Map.of()))
			.isInstanceOf(NotificationSendException.class);
	}

	@Test
	@DisplayName("경로가 폴더여도 시작된다 (Docker가 없는 파일 대신 폴더를 만든 경우)")
	void 폴더(@TempDir Path dir) {
		assertThat(create(dir.toString())).isInstanceOf(UnavailablePushClient.class);
	}

	@ParameterizedTest
	@ValueSource(strings = {
		"SECRET-CONTENT",
		"",
		"[]",
		"{\"type\": \"service_account\", \"private_key\": \"SECRET-CONTENT\"}",
		"{\"type\": \"service_account\", \"project_id\": \"p\", \"client_id\": \"1\", \"private_key_id\": \"1\","
			+ " \"client_email\": \"a@example.com\", \"private_key\": \"SECRET-CONTENT\"}"})
	@DisplayName("키 파일이 잘못돼도 시작되고, 파일 내용은 로그에 남지 않는다")
	void 잘못된_키(String content, @TempDir Path dir, CapturedOutput output) throws Exception {
		Path file = Files.writeString(dir.resolve("key.json"), content);

		assertThat(create(file.toString())).isInstanceOf(UnavailablePushClient.class);
		assertThat(output).contains("서비스 계정 키를 읽지 못해").doesNotContain("SECRET-CONTENT");
	}
}
