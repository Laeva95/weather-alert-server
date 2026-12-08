package com.example.weatheralert.forecast.client;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import java.util.List;

/**
 * 기상청 JSON 응답 구조 (필요한 필드만).
 * <pre>{"response":{"header":{"resultCode":"00",...},"body":{"items":{"item":[...]},"totalCount":...}}}</pre>
 */
@JsonIgnoreProperties(ignoreUnknown = true)
public record KmaForecastResponse(Response response) {

	@JsonIgnoreProperties(ignoreUnknown = true)
	public record Response(Header header, Body body) {
	}

	@JsonIgnoreProperties(ignoreUnknown = true)
	public record Header(String resultCode, String resultMsg) {
	}

	@JsonIgnoreProperties(ignoreUnknown = true)
	public record Body(Items items, int pageNo, int numOfRows, int totalCount) {
	}

	@JsonIgnoreProperties(ignoreUnknown = true)
	public record Items(List<Item> item) {
	}

	@JsonIgnoreProperties(ignoreUnknown = true)
	public record Item(String baseDate, String baseTime, String category,
		String fcstDate, String fcstTime, String fcstValue, int nx, int ny) {
	}
}
