package com.example.weatheralert.forecast.service;

import com.example.weatheralert.forecast.client.BaseDateTime;
import com.example.weatheralert.forecast.client.KmaForecastClient;
import com.example.weatheralert.forecast.client.KmaForecastItem;
import com.example.weatheralert.forecast.dto.DailyForecast;
import com.example.weatheralert.region.entity.Region;
import com.example.weatheralert.region.service.RegionService;
import java.time.Clock;
import java.time.LocalDate;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

/**
 * 지역 + 날짜 → 하루 예보 요약.
 * 외부 API를 호출하므로 DB 트랜잭션을 걸지 않는다 (느린 외부 호출 동안 커넥션을 잡고 있지 않도록).
 * 캐시는 KmaForecastClient에 걸려 있어 같은 격자 + 발표시각은 API를 다시 부르지 않는다.
 */
@Service
@RequiredArgsConstructor
public class ForecastService {

	private final RegionService regionService;
	private final KmaForecastClient kmaForecastClient;
	private final BaseTimeCalculator baseTimeCalculator;
	private final Clock clock;

	public DailyForecast getTodayForecast(Long regionId) {
		return getDailyForecast(regionId, LocalDate.now(clock));
	}

	public DailyForecast getDailyForecast(Long regionId, LocalDate date) {
		Region region = regionService.getRegion(regionId);
		BaseDateTime base = baseTimeCalculator.latest();
		List<KmaForecastItem> items = kmaForecastClient.getVillageForecast(region.getNx(), region.getNy(), base);
		return DailyForecastAssembler.assemble(region.getId(), region.getFullName(), base, date, items);
	}
}
