package com.example.weatheralert.forecast.client;

import java.util.List;

/**
 * 기상청 단기예보 조회 클라이언트.
 * 인터페이스로 두어 테스트에서 쉽게 대체(Mock)할 수 있게 한다.
 */
public interface KmaForecastClient {

	/**
	 * 단기예보(getVilageFcst)를 조회한다.
	 *
	 * @throws KmaApiException 기상청 API 오류 (하위 타입으로 원인 구분)
	 */
	List<KmaForecastItem> getVillageForecast(int nx, int ny, BaseDateTime base);
}
