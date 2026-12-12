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
import java.util.Map;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

/**
 * 지역 + 날짜 → 하루 예보 요약.
 * 외부 API를 호출하므로 DB 트랜잭션을 걸지 않는다 (느린 외부 호출 동안 커넥션을 잡고 있지 않도록).
 * 캐시는 KmaForecastClient에 걸려 있어 같은 격자 + 발표시각은 API를 다시 부르지 않는다.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class ForecastService {

	private static final int HOURLY_COUNT = 24;

	private final RegionService regionService;
	private final KmaForecastClient kmaForecastClient;
	private final BaseTimeCalculator baseTimeCalculator;
	private final Clock clock;

	/**
	 * 오늘 하루(0~23시) 예보. 단, 23시 발표(23:10부터 조회)에는 오늘 시간이 하나도 없으므로 그때는 내일 예보를 돌려준다.
	 * (어느 날짜인지는 결과의 date로 알 수 있다)
	 */
	public DailyForecast getTodayForecast(Long regionId) {
		LocalDate today = LocalDate.now(clock);
		boolean noHoursLeftToday = baseTimeCalculator.latest().equals(new BaseDateTime(today, LocalTime.of(23, 0)));
		return getFullDayForecast(regionId, noHoursLeftToday ? today.plusDays(1) : today);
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

	/**
	 * 하루 예보를 볼 수 있는 날짜들 (오늘부터, 빠른 순). 화면의 좌우 이동 범위.
	 *
	 * <p>며칠 뒤까지 있는지는 발표 시각마다 달라서(약 3~4일) 받은 데이터로 판단한다. 마지막 날은 0시 하나만 있는 경우가 있어,
	 * 새벽(3시 이전)부터 밤(21시 이후)까지 있는 날만 넣는다. (먼 날짜는 3시간 간격일 수 있다)
	 */
	public List<LocalDate> getAvailableDates(Long regionId) {
		Region region = regionService.getRegion(regionId);
		List<KmaForecastItem> items = kmaForecastClient.getVillageForecast(region.getNx(), region.getNy(),
			baseTimeCalculator.latest());
		LocalDate today = LocalDate.now(clock);
		Map<LocalDate, TreeSet<LocalTime>> timesByDate = items.stream()
			.filter(item -> !item.forecastDate().isBefore(today))
			.collect(Collectors.groupingBy(KmaForecastItem::forecastDate, TreeMap::new,
				Collectors.mapping(KmaForecastItem::forecastTime, Collectors.toCollection(TreeSet::new))));
		return timesByDate.entrySet().stream()
			// 오늘은 지난 시간이 빠져 있는 것이 정상이라 그대로 넣는다
			.filter(entry -> entry.getKey().equals(today) || coversWholeDay(entry.getValue()))
			.map(Map.Entry::getKey)
			.toList();
	}

	private static boolean coversWholeDay(TreeSet<LocalTime> times) {
		return !times.first().isAfter(LocalTime.of(3, 0)) && !times.last().isBefore(LocalTime.of(21, 0));
	}

	/**
	 * 0~23시 하루 전체 기준의 예보 (날씨 카드, 앱 API).
	 *
	 * <p>최신 발표에는 이미 지난 시간과, 저녁이면 TMN/TMX도 없다. 그대로 요약하면 21시에는 "남은 3시간의 최저/최고"가 된다.
	 * 그래서 오늘이면 어제 23시 발표(오늘 0~23시와 TMN/TMX가 모두 있음)를 바탕에 깔고, 최신 발표에 있는 시간은 덮어쓴다.
	 * 지난 시간의 값은 관측값이 아니라 어젯밤에 예보했던 값이다.
	 */
	public DailyForecast getFullDayForecast(Long regionId, LocalDate date) {
		Region region = regionService.getRegion(regionId);
		BaseDateTime base = baseTimeCalculator.latest();
		List<KmaForecastItem> items = kmaForecastClient.getVillageForecast(region.getNx(), region.getNy(), base);

		BaseDateTime lastNight = new BaseDateTime(date.minusDays(1), LocalTime.of(23, 0));
		if (base.toLocalDateTime().isAfter(lastNight.toLocalDateTime()) && date.equals(LocalDate.now(clock))) {
			items = Stream.concat(earlierItems(region, lastNight).stream(), items.stream()).toList(); // 같은 시각은 뒤(최신)가 이긴다
		}
		return DailyForecastAssembler.assembleFullDay(region.getId(), region.getFullName(), base, date, items);
	}

	/** 지난 시간을 채울 발표. 이것만 실패하면 카드를 통째로 못 보여 주는 대신 남은 시간만으로 요약한다 */
	private List<KmaForecastItem> earlierItems(Region region, BaseDateTime lastNight) {
		try {
			return kmaForecastClient.getVillageForecast(region.getNx(), region.getNy(), lastNight);
		} catch (BusinessException e) {
			log.warn("[예보] 어제 23시 발표를 가져오지 못해 남은 시간만으로 요약합니다: {} / {}", region.getFullName(), e.getMessage());
			return List.of();
		}
	}

	/**
	 * 최신 발표만으로 요약한 예보 (알림 조건 판정용). 오늘이면 "앞으로 남은 시간" 기준이 된다.
	 * 이미 지나간 비나 추위로 알림을 보내지 않기 위해 지난 시간은 일부러 넣지 않는다.
	 */
	public DailyForecast getDailyForecast(Long regionId, LocalDate date) {
		Region region = regionService.getRegion(regionId);
		BaseDateTime base = baseTimeCalculator.latest();
		List<KmaForecastItem> items = kmaForecastClient.getVillageForecast(region.getNx(), region.getNy(), base);
		return DailyForecastAssembler.assemble(region.getId(), region.getFullName(), base, date, items);
	}
}
