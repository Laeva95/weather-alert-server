package com.example.weatheralert.forecast.client;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.client.ExpectedCount.once;
import static org.springframework.test.web.client.ExpectedCount.times;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.queryParam;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withBadRequest;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withServerError;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

import com.example.weatheralert.global.config.KmaClientConfig;
import java.io.IOException;
import java.net.SocketTimeoutException;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;
import org.hamcrest.Matchers;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.cache.CacheManager;
import org.springframework.cache.annotation.EnableCaching;
import org.springframework.cache.concurrent.ConcurrentMapCacheManager;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.io.ClassPathResource;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.resilience.annotation.EnableResilientMethods;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.junit.jupiter.SpringJUnitConfig;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;
import tools.jackson.databind.json.JsonMapper;

/**
 * 기상청 클라이언트 테스트. 실제 서버 대신 MockRestServiceServer가 응답한다.
 * @Retryable, @Cacheable은 스프링 프록시가 있어야 동작하므로 작은 스프링 컨텍스트를 띄운다.
 */
@SpringJUnitConfig(RestKmaForecastClientTest.Config.class)
@TestPropertySource(properties = "kma.retry-delay-millis=10")
class RestKmaForecastClientTest {

	static final String BASE_URL = "https://kma.test/api";
	/** '+', '/', '=' 가 들어간 Decoding 키 (실제 키 형식과 같음) */
	static final String DECODING_KEY = "abc+def/ghi==";

	@Configuration
	@EnableResilientMethods
	@EnableCaching
	static class Config {

		@Bean
		KmaProperties kmaProperties() {
			return new KmaProperties(BASE_URL, DECODING_KEY, Duration.ofSeconds(3), Duration.ofSeconds(5), 1500);
		}

		@Bean
		RestClient.Builder kmaRestClientBuilder(KmaProperties properties) {
			return KmaClientConfig.kmaRestClientBuilder(properties); // 운영과 같은 설정
		}

		@Bean
		MockRestServiceServer mockServer(RestClient.Builder kmaRestClientBuilder) {
			return MockRestServiceServer.bindTo(kmaRestClientBuilder).build();
		}

		@Bean
		RestClient kmaRestClient(RestClient.Builder kmaRestClientBuilder, MockRestServiceServer mockServer) {
			return kmaRestClientBuilder.build(); // mockServer 연결 후에 build
		}

		@Bean
		CacheManager cacheManager() {
			return new ConcurrentMapCacheManager(RestKmaForecastClient.CACHE_NAME);
		}

		@Bean
		KmaApiStatus kmaApiStatus() {
			return new KmaApiStatus(Clock.systemDefaultZone());
		}

		@Bean
		RestKmaForecastClient kmaForecastClient(RestClient kmaRestClient, KmaProperties properties,
			KmaApiStatus kmaApiStatus) {
			return new RestKmaForecastClient(kmaRestClient, properties, JsonMapper.builder().build(), kmaApiStatus);
		}
	}

	private static final BaseDateTime BASE = new BaseDateTime(LocalDate.of(2026, 12, 8), LocalTime.of(5, 0));

	@Autowired
	private KmaForecastClient client;

	@Autowired
	private MockRestServiceServer server;

	@Autowired
	private CacheManager cacheManager;

	@Autowired
	private RestClient kmaRestClient;

	@Autowired
	private KmaApiStatus apiStatus;

	@BeforeEach
	void setUp() {
		server.reset();
		cacheManager.getCache(RestKmaForecastClient.CACHE_NAME).clear();
	}

	@Test
	@DisplayName("정상 응답: 항목을 파싱하고, 서비스키는 정확히 한 번만 인코딩된다")
	void 정상_응답() throws IOException {
		server.expect(once(), requestTo(Matchers.startsWith(
				BASE_URL + "/getVilageFcst?serviceKey=abc%2Bdef%2Fghi%3D%3D&")))
			.andExpect(method(HttpMethod.GET))
			.andExpect(requestTo(Matchers.not(Matchers.containsString("%25")))) // %25 = 이중 인코딩 흔적
			.andExpect(queryParam("dataType", "JSON"))
			.andExpect(queryParam("base_date", "20261208"))
			.andExpect(queryParam("base_time", "0500"))
			.andExpect(queryParam("nx", "60"))
			.andExpect(queryParam("ny", "127"))
			.andRespond(withSuccess(read("kma/vilage-fcst-success.json"), MediaType.APPLICATION_JSON));

		List<KmaForecastItem> items = client.getVillageForecast(60, 127, BASE);

		assertThat(items).hasSize(38);
		assertThat(items).contains(
			new KmaForecastItem("TMN", LocalDate.of(2026, 12, 8), LocalTime.of(6, 0), "-3.0"),
			new KmaForecastItem("PCP", LocalDate.of(2026, 12, 8), LocalTime.of(12, 0), "1mm 미만"));
		server.verify();
	}

	@Test
	@DisplayName("HTTP 200이어도 resultCode가 00이 아니면 예외, 재시도하지 않는다")
	void resultCode_오류() throws IOException {
		server.expect(once(), requestTo(Matchers.startsWith(BASE_URL)))
			.andRespond(withSuccess(read("kma/vilage-fcst-no-data.json"), MediaType.APPLICATION_JSON));

		assertThatThrownBy(() -> client.getVillageForecast(60, 127, BASE))
			.isInstanceOfSatisfying(KmaResultCodeException.class, e -> {
				assertThat(e.getResultCode()).isEqualTo("03");
				assertThat(e.getResultMsg()).isEqualTo("NO_DATA");
			});
		server.verify();
	}

	@Test
	@DisplayName("dataType=JSON인데 XML(인증 오류)이 오면 원인을 담은 예외, 재시도하지 않는다")
	void XML_오류_응답() throws IOException {
		server.expect(once(), requestTo(Matchers.startsWith(BASE_URL)))
			.andRespond(withSuccess(read("kma/auth-error.xml"), MediaType.TEXT_XML));

		assertThatThrownBy(() -> client.getVillageForecast(60, 127, BASE))
			.isInstanceOf(KmaInvalidResponseException.class)
			.hasMessageContaining("SERVICE_KEY_IS_NOT_REGISTERED_ERROR");
		server.verify();
	}

	@Test
	@DisplayName("5xx 후 성공하면 재시도로 결과를 받는다")
	void 서버오류_후_재시도_성공() throws IOException {
		server.expect(once(), requestTo(Matchers.startsWith(BASE_URL))).andRespond(withServerError());
		server.expect(once(), requestTo(Matchers.startsWith(BASE_URL)))
			.andRespond(withSuccess(read("kma/vilage-fcst-success.json"), MediaType.APPLICATION_JSON));

		assertThat(client.getVillageForecast(60, 127, BASE)).isNotEmpty();
		server.verify();
		// 마지막 시도가 성공했으므로 health는 정상 (연속 실패 0)
		assertThat(apiStatus.snapshot().failing()).isFalse();
		assertThat(apiStatus.snapshot().lastFailureAt()).isNotNull();
	}

	@Test
	@DisplayName("5xx가 계속되면 최초 1회 + 재시도 2회 = 총 3회 호출 후 예외")
	void 서버오류_재시도_소진() {
		server.expect(times(3), requestTo(Matchers.startsWith(BASE_URL))).andRespond(withServerError());

		assertThatThrownBy(() -> client.getVillageForecast(60, 127, BASE))
			.isInstanceOfSatisfying(KmaServerException.class, e -> assertThat(e.getStatusCode()).isEqualTo(500));
		server.verify();
		assertThat(apiStatus.snapshot().failing()).isTrue();
		assertThat(apiStatus.snapshot().consecutiveFailures()).isGreaterThanOrEqualTo(3);
	}

	@Test
	@DisplayName("타임아웃은 일시적 오류라 재시도 후 KmaTimeoutException")
	void 타임아웃_재시도() {
		server.expect(times(3), requestTo(Matchers.startsWith(BASE_URL)))
			.andRespond(request -> {
				throw new SocketTimeoutException("Read timed out");
			});

		assertThatThrownBy(() -> client.getVillageForecast(60, 127, BASE))
			.isInstanceOf(KmaTimeoutException.class);
		server.verify();
	}

	@Test
	@DisplayName("잘못된 서비스키: 실제 서버처럼 403 + OpenAPI_ServiceResponse JSON → 원인을 담은 예외, 재시도 안 함")
	void 인증오류_403() throws IOException {
		server.expect(once(), requestTo(Matchers.startsWith(BASE_URL)))
			.andRespond(withStatus(HttpStatus.FORBIDDEN)
				.contentType(MediaType.APPLICATION_JSON)
				.body(read("kma/auth-error-403.json")));

		assertThatThrownBy(() -> client.getVillageForecast(60, 127, BASE))
			.isInstanceOf(KmaInvalidResponseException.class)
			.hasMessageContaining("HTTP 403")
			.hasMessageContaining("SERVICE_KEY_IS_NOT_REGISTERED_ERROR")
			.hasMessageContaining("등록되지 않은 서비스키");
		server.verify();
	}

	@Test
	@DisplayName("200이지만 response.header가 없는 JSON(공통 오류 형식) → 원인을 담은 예외")
	void 공통오류_JSON_200() throws IOException {
		server.expect(once(), requestTo(Matchers.startsWith(BASE_URL)))
			.andRespond(withSuccess(read("kma/auth-error-403.json"), MediaType.APPLICATION_JSON));

		assertThatThrownBy(() -> client.getVillageForecast(60, 127, BASE))
			.isInstanceOf(KmaInvalidResponseException.class)
			.hasMessageContaining("SERVICE_KEY_IS_NOT_REGISTERED_ERROR");
		server.verify();
	}

	@Test
	@DisplayName("4xx는 재시도해도 소용없으므로 1회만 호출")
	void 클라이언트오류_재시도_안함() {
		server.expect(once(), requestTo(Matchers.startsWith(BASE_URL))).andRespond(withBadRequest());

		assertThatThrownBy(() -> client.getVillageForecast(60, 127, BASE))
			.isInstanceOf(KmaInvalidResponseException.class);
		server.verify();
	}

	@Test
	@DisplayName("같은 격자 + 같은 발표시각은 캐시: 두 번 조회해도 API는 1회 호출")
	void 캐시() throws IOException {
		server.expect(once(), queryParam("base_time", "0500"))
			.andRespond(withSuccess(read("kma/vilage-fcst-success.json"), MediaType.APPLICATION_JSON));
		server.expect(once(), queryParam("base_time", "0800"))
			.andRespond(withSuccess(read("kma/vilage-fcst-success.json"), MediaType.APPLICATION_JSON));

		client.getVillageForecast(60, 127, BASE);
		client.getVillageForecast(60, 127, BASE); // 캐시 적중
		client.getVillageForecast(60, 127, new BaseDateTime(BASE.date(), LocalTime.of(8, 0))); // 발표시각이 다르면 새로 호출

		server.verify();
	}

	@Test
	@DisplayName("서비스키가 없으면 호출하지 않고 바로 예외")
	void 서비스키_없음() {
		KmaProperties noKey = new KmaProperties(BASE_URL, " ", Duration.ofSeconds(3), Duration.ofSeconds(5), 1500);
		RestKmaForecastClient noKeyClient = new RestKmaForecastClient(kmaRestClient, noKey, JsonMapper.builder().build(),
			new KmaApiStatus(Clock.systemDefaultZone()));

		assertThatThrownBy(() -> noKeyClient.getVillageForecast(60, 127, BASE))
			.isInstanceOf(KmaNotConfiguredException.class);
		server.verify(); // 요청이 하나도 없어야 함
	}

	@Test
	@DisplayName("로그에는 서비스키가 마스킹된다")
	void 서비스키_마스킹() {
		String masked = KmaLoggingInterceptor.maskServiceKey(
			"https://x/getVilageFcst?serviceKey=abc%2Bdef&pageNo=1&nx=60");

		assertThat(masked).isEqualTo("https://x/getVilageFcst?serviceKey=****&pageNo=1&nx=60");
	}

	private static String read(String path) throws IOException {
		return new ClassPathResource(path).getContentAsString(StandardCharsets.UTF_8);
	}
}
