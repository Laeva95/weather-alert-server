package com.example.weatheralert.notification.push;

import static org.assertj.core.api.Assertions.assertThat;

import com.example.weatheralert.notification.push.PushClient.PushResult;
import com.google.api.client.http.LowLevelHttpRequest;
import com.google.api.client.http.LowLevelHttpResponse;
import com.google.api.client.testing.http.MockHttpTransport;
import com.google.api.client.testing.http.MockLowLevelHttpRequest;
import com.google.api.client.testing.http.MockLowLevelHttpResponse;
import com.google.auth.oauth2.AccessToken;
import com.google.auth.oauth2.GoogleCredentials;
import com.google.firebase.FirebaseApp;
import com.google.firebase.FirebaseOptions;
import com.jayway.jsonpath.JsonPath;
import java.io.IOException;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Date;
import java.util.List;
import java.util.Map;
import java.util.Queue;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.stream.IntStream;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** firebase-admin이 실제로 만드는 HTTP 요청과 오류 해석. 네트워크만 가짜로 바꾼다 (실제 FCM을 부르지 않음). */
class FirebasePushClientTest {

	private static final Map<String, String> DATA = Map.of("regionId", "1", "forecastDate", "2026-12-15");

	private final Queue<String> requests = new ConcurrentLinkedQueue<>();
	private FirebasePushClient client;

	@BeforeEach
	void setUp() {
		MockHttpTransport transport = new MockHttpTransport() {
			@Override
			public LowLevelHttpRequest buildRequest(String method, String url) {
				return new MockLowLevelHttpRequest(url) {
					@Override
					public LowLevelHttpResponse execute() throws IOException {
						String body = getContentAsString();
						requests.add(body);
						return respond(JsonPath.read(body, "$.message.fid"));
					}
				};
			}
		};
		// 네트워크 없이 쓰는 가짜 토큰 (테스트 전용 값)
		AccessToken token = new AccessToken("test-token", Date.from(Instant.now().plus(1, ChronoUnit.HOURS)));
		client = new FirebasePushClient(FirebaseApp.initializeApp(FirebaseOptions.builder()
			.setCredentials(GoogleCredentials.create(token))
			.setProjectId("test-project")
			.setHttpTransport(transport)
			.build(), "push-client-test"));
	}

	@AfterEach
	void tearDown() {
		client.close();
	}

	private static LowLevelHttpResponse respond(String fid) {
		MockLowLevelHttpResponse response = new MockLowLevelHttpResponse().setContentType("application/json");
		if (fid.startsWith("gone")) {
			return response.setStatusCode(404).setContent(error(404, "NOT_FOUND", "UNREGISTERED"));
		}
		if (fid.startsWith("bad")) {
			return response.setStatusCode(400).setContent(error(400, "INVALID_ARGUMENT", "INVALID_ARGUMENT"));
		}
		return response.setStatusCode(200).setContent("{\"name\": \"projects/test-project/messages/1\"}");
	}

	private static String error(int code, String status, String fcmCode) {
		return """
			{"error": {"code": %d, "message": "test error", "status": "%s", "details": [
			  {"@type": "type.googleapis.com/google.firebase.fcm.v1.FcmError", "errorCode": "%s"}]}}"""
			.formatted(code, status, fcmCode);
	}

	@Test
	@DisplayName("요청에 token이 아니라 fid가 들어가고, notification과 data를 함께 보내며, 안드로이드 채널은 weather_alert, 우선순위는 high")
	void 요청_내용() {
		PushResult result = client.send(List.of("phone"), "제목", "본문", DATA);

		assertThat(result).isEqualTo(new PushResult(1, List.of(), List.of()));
		String body = requests.remove();
		assertThat(JsonPath.<String>read(body, "$.message.fid")).isEqualTo("phone");
		assertThat(body).doesNotContain("\"token\"");
		assertThat(JsonPath.<String>read(body, "$.message.notification.title")).isEqualTo("제목");
		assertThat(JsonPath.<String>read(body, "$.message.notification.body")).isEqualTo("본문");
		assertThat(JsonPath.<Map<String, String>>read(body, "$.message.data")).isEqualTo(DATA);
		assertThat(JsonPath.<String>read(body, "$.message.android.priority")).isEqualTo("high");
		assertThat(JsonPath.<String>read(body, "$.message.android.notification.channel_id")).isEqualTo("weather_alert");
	}

	@Test
	@DisplayName("UNREGISTERED만 무효 기기로, 그 외 오류는 오류 코드로 구분한다")
	void 오류_구분() {
		PushResult result = client.send(List.of("phone", "gone-1", "bad-1", "gone-2", "bad-2"), "제목", "본문", DATA);

		assertThat(result).isEqualTo(
			new PushResult(1, List.of("gone-1", "gone-2"), List.of("INVALID_ARGUMENT")));
	}

	@Test
	@DisplayName("500대가 넘으면 나눠 보내고, 무효 기기도 정확히 찾는다")
	void 많은_기기() {
		List<String> ids = IntStream.range(0, 501).mapToObj(i -> i == 500 ? "gone-last" : "phone-" + i).toList();

		PushResult result = client.send(ids, "제목", "본문", DATA);

		assertThat(result).isEqualTo(new PushResult(500, List.of("gone-last"), List.of()));
		assertThat(requests).hasSize(501);
	}
}
