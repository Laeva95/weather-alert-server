package com.example.weatheralert.forecast.client;

import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.http.HttpStatusCode;
import org.springframework.resilience.annotation.Retryable;
import org.springframework.stereotype.Component;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClient;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.json.JsonMapper;

/**
 * RestClient로 기상청 단기예보 API를 호출하는 구현체.
 *
 * <p>처리하는 함정들
 * <ul>
 *   <li>서비스키 이중 인코딩: Decoding 키를 URI 변수로 넘기고, VALUES_ONLY 인코딩으로 한 번만 인코딩 (KmaClientConfig)</li>
 *   <li>인증 오류는 XML(200) 또는 403 + OpenAPI_ServiceResponse JSON으로 옴 → 원문을 로그로 남기고 원인을 담아 예외</li>
 *   <li>HTTP 200이어도 resultCode != "00"이면 실패</li>
 *   <li>일시적 오류(5xx, 타임아웃)만 최대 2회 재시도</li>
 * </ul>
 */
@Slf4j
@Component
public class RestKmaForecastClient implements KmaForecastClient {

	static final String SUCCESS = "00";
	static final String CACHE_NAME = "kmaForecast";

	private static final String URI_TEMPLATE = "/getVilageFcst"
		+ "?serviceKey={serviceKey}&pageNo={pageNo}&numOfRows={numOfRows}&dataType={dataType}"
		+ "&base_date={baseDate}&base_time={baseTime}&nx={nx}&ny={ny}";

	private static final DateTimeFormatter DATE = DateTimeFormatter.BASIC_ISO_DATE;
	private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("HHmm");
	private static final Pattern XML_REASON =
		Pattern.compile("<(errMsg|returnAuthMsg|resultMsg)>([^<]*)</\\1>");
	private static final Pattern JSON_REASON =
		Pattern.compile("\"(errMsg|returnAuthMsg|resultMsg)\"\\s*:\\s*\"([^\"]*)\"");
	private static final int LOG_BODY_LIMIT = 500;

	private final RestClient restClient;
	private final KmaProperties properties;
	private final JsonMapper jsonMapper;
	private final KmaApiStatus apiStatus;

	public RestKmaForecastClient(@Qualifier("kmaRestClient") RestClient restClient,
		KmaProperties properties, JsonMapper jsonMapper, KmaApiStatus apiStatus) {
		this.apiStatus = apiStatus;
		this.restClient = restClient;
		this.properties = properties;
		this.jsonMapper = jsonMapper;
	}

	@Override
	@Cacheable(cacheNames = CACHE_NAME, key = "#nx + ':' + #ny + ':' + #base.baseDate() + ':' + #base.baseTime()",
		unless = "#result.isEmpty()") // 빈 응답까지 3시간 동안 보관하지 않게
	@Retryable(includes = KmaTransientException.class, maxRetries = 2,
		delayString = "${kma.retry-delay-millis:500}")
	public List<KmaForecastItem> getVillageForecast(int nx, int ny, BaseDateTime base) {
		if (!properties.hasServiceKey()) {
			throw new KmaNotConfiguredException();
		}
		try {
			String body = fetch(nx, ny, base);
			List<KmaForecastItem> items = toItems(validate(parse(body), body));
			apiStatus.recordSuccess();
			return items;
		} catch (KmaApiException e) {
			// 재시도할 때마다 이 메서드가 다시 불리므로, 시도마다 기록된다 (마지막 시도의 결과가 남음)
			apiStatus.recordFailure(e.getMessage());
			throw e;
		}
	}

	private String fetch(int nx, int ny, BaseDateTime base) {
		Map<String, Object> variables = Map.of(
			"serviceKey", properties.serviceKey(),
			"pageNo", 1,
			"numOfRows", properties.numOfRows(),
			"dataType", "JSON",
			"baseDate", base.baseDate(),
			"baseTime", base.baseTime(),
			"nx", nx,
			"ny", ny);
		try {
			byte[] bytes = restClient.get()
				.uri(URI_TEMPLATE, variables)
				.retrieve()
				.onStatus(HttpStatusCode::is5xxServerError, (request, response) -> {
					throw new KmaServerException(response.getStatusCode().value());
				})
				.onStatus(HttpStatusCode::is4xxClientError, (request, response) -> {
					// 실제 서버는 잘못된 서비스키에 403 + {"OpenAPI_ServiceResponse":{...}} 로 응답한다
					String errorBody = new String(response.getBody().readAllBytes(), StandardCharsets.UTF_8);
					log.error("[KMA] 클라이언트 오류 HTTP {}. 원문: {}", response.getStatusCode().value(), abbreviate(errorBody));
					throw new KmaInvalidResponseException("클라이언트 오류 HTTP %d (%s)"
						.formatted(response.getStatusCode().value(), extractErrorReason(errorBody)));
				})
				.body(byte[].class);
			// 응답 헤더에 charset이 없을 수 있어서 직접 UTF-8로 읽는다 ("강수없음" 등 한글 값)
			return bytes == null ? "" : new String(bytes, StandardCharsets.UTF_8);
		} catch (ResourceAccessException e) {
			throw new KmaTimeoutException(e);
		}
	}

	private KmaForecastResponse parse(String body) {
		String trimmed = body.strip();
		if (!trimmed.startsWith("{")) {
			log.error("[KMA] JSON이 아닌 응답을 받았습니다. 원문: {}", abbreviate(trimmed));
			throw new KmaInvalidResponseException("JSON이 아닌 응답 (" + extractErrorReason(trimmed) + ")");
		}
		try {
			return jsonMapper.readValue(trimmed, KmaForecastResponse.class);
		} catch (JacksonException e) {
			log.error("[KMA] JSON 파싱 실패. 원문: {}", abbreviate(trimmed));
			throw new KmaInvalidResponseException("JSON 파싱 실패", e);
		}
	}

	private KmaForecastResponse.Response validate(KmaForecastResponse response, String rawBody) {
		if (response == null || response.response() == null || response.response().header() == null) {
			// 예: 200인데 {"OpenAPI_ServiceResponse":{"cmmMsgHeader":{...}}} 형식의 오류
			log.error("[KMA] 예상과 다른 JSON 구조. 원문: {}", abbreviate(rawBody));
			throw new KmaInvalidResponseException("응답에 response.header가 없습니다 (" + extractErrorReason(rawBody) + ")");
		}
		KmaForecastResponse.Header header = response.response().header();
		if (!SUCCESS.equals(header.resultCode())) {
			throw new KmaResultCodeException(header.resultCode(), header.resultMsg());
		}
		return response.response();
	}

	private List<KmaForecastItem> toItems(KmaForecastResponse.Response response) {
		KmaForecastResponse.Body body = response.body();
		if (body == null || body.items() == null || body.items().item() == null) {
			return List.of();
		}
		if (body.totalCount() > body.numOfRows()) {
			log.warn("[KMA] 예보 항목 {}개 중 {}개만 받았습니다. kma.num-of-rows를 늘리세요.",
				body.totalCount(), body.numOfRows());
		}
		return body.items().item().stream()
			.map(item -> new KmaForecastItem(
				item.category(),
				LocalDate.parse(item.fcstDate(), DATE),
				LocalTime.parse(item.fcstTime(), TIME),
				item.fcstValue()))
			.toList();
	}

	/**
	 * 공공데이터포털 공통 오류(cmmMsgHeader)에서 원인을 뽑는다. XML/JSON 두 형식 모두 지원.
	 * 예) "SERVICE_KEY_IS_NOT_REGISTERED_ERROR / 등록되지 않은 서비스키"
	 */
	static String extractErrorReason(String body) {
		Set<String> reasons = new LinkedHashSet<>();
		for (Pattern pattern : List.of(XML_REASON, JSON_REASON)) {
			Matcher matcher = pattern.matcher(body);
			while (matcher.find()) {
				if (!matcher.group(2).isBlank()) {
					reasons.add(matcher.group(2).strip());
				}
			}
		}
		return reasons.isEmpty() ? "알 수 없는 형식" : String.join(" / ", reasons);
	}

	private static String abbreviate(String text) {
		return text.length() <= LOG_BODY_LIMIT ? text : text.substring(0, LOG_BODY_LIMIT) + "...";
	}
}
