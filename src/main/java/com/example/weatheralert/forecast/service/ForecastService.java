package com.example.weatheralert.forecast.service;

import com.example.weatheralert.forecast.client.BaseDateTime;
import com.example.weatheralert.forecast.client.KmaForecastClient;
import com.example.weatheralert.forecast.client.KmaForecastItem;
import com.example.weatheralert.forecast.dto.DailyForecast;
import com.example.weatheralert.forecast.dto.HourlyForecast;
import com.example.weatheralert.forecast.dto.HourlyForecasts;
import com.example.weatheralert.global.error.BusinessException;
import com.example.weatheralert.global.error.ErrorCode;
import com.example.weatheralert.region.entity.Region;
import com.example.weatheralert.region.service.RegionService;
import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.temporal.ChronoUnit;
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

	private static final int HOURLY_COUNT = 24;

	private final RegionService regionService;
	private final KmaForecastClient kmaForecastClient;
	private final BaseTimeCalculator baseTimeCalculator;
	private final Clock clock;

	/**
	 * 오늘 예보. 단, 23시 발표(23:10부터 조회)에는 오늘 시간이 하나도 없으므로 그때는 내일 예보를 돌려준다.
	 * (어느 날짜인지는 결과의 date로 알 수 있다)
	 */
	public DailyForecast getTodayForecast(Long regionId) {
		LocalDate today = LocalDate.now(clock);
		boolean noHoursLeftToday = baseTimeCalculator.latest().equals(new BaseDateTime(today, LocalTime.of(23, 0)));
		return getDailyForecast(regionId, noHoursLeftToday ? today.plusDays(1) : today);
	}

	/**
	 * 지금부터 24시간의 시간별 예보. 현재 시각의 정시부터 시작한다 (예: 21:30 → 21시).
	 * 새 발표가 막 나온 직후에는 발표에 현재 시가 없어서 다음 시부터 시작한다.
	 */
	public HourlyForecasts getNext24Hours(Long regionId) {
		Region region = regionService.getRegion(regionId);
		BaseDateTime base = baseTimeCalculator.latest();
		List<KmaForecastItem> items = kmaForecastClient.getVillageForecast(region.getNx(), region.getNy(), base);
		LocalDateTime from = LocalDateTime.now(clock).truncatedTo(ChronoUnit.HOURS);
		List<HourlyForecast> hourly = DailyForecastAssembler.hourlyFrom(from, HOURLY_COUNT, items);
		if (hourly.isEmpty()) {
			throw new BusinessException(ErrorCode.FORECAST_NOT_AVAILABLE);
		}
		return new HourlyForecasts(region.getId(), region.getFullName(), base.toLocalDateTime(), hourly);
	}

	public DailyForecast getDailyForecast(Long regionId, LocalDate date) {
		Region region = regionService.getRegion(regionId);
		BaseDateTime base = baseTimeCalculator.latest();
		List<KmaForecastItem> items = kmaForecastClient.getVillageForecast(region.getNx(), region.getNy(), base);
		return DailyForecastAssembler.assemble(region.getId(), region.getFullName(), base, date, items);
	}
}
