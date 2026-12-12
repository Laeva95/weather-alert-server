package com.example.weatheralert.forecast.service;

import static com.example.weatheralert.forecast.service.ForecastValueParser.parseInteger;
import static com.example.weatheralert.forecast.service.ForecastValueParser.parseNumber;
import static com.example.weatheralert.forecast.service.ForecastValueParser.parsePrecipitationMm;

import com.example.weatheralert.forecast.client.BaseDateTime;
import com.example.weatheralert.forecast.client.KmaForecastItem;
import com.example.weatheralert.forecast.dto.DailyForecast;
import com.example.weatheralert.forecast.dto.HourlyForecast;
import com.example.weatheralert.forecast.dto.PrecipitationType;
import com.example.weatheralert.forecast.dto.SkyCondition;
import com.example.weatheralert.global.error.BusinessException;
import com.example.weatheralert.global.error.ErrorCode;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.TreeMap;
import java.util.function.Function;
import java.util.stream.Collectors;

/** 기상청 예보 항목 목록 → 특정 날짜의 DailyForecast. 순수 로직이라 단위 테스트로 검증한다. */
final class DailyForecastAssembler {

	private DailyForecastAssembler() {
	}

	static DailyForecast assemble(Long regionId, String regionName, BaseDateTime base,
		LocalDate date, List<KmaForecastItem> items) {

		Map<LocalDateTime, Map<String, String>> byTime = new TreeMap<>(); // 시각 순 정렬
		String tmn = null;
		String tmx = null;
		for (KmaForecastItem item : items) {
			if (!date.equals(item.forecastDate())) {
				continue;
			}
			switch (item.category()) {
				case "TMN" -> tmn = item.value();
				case "TMX" -> tmx = item.value();
				default -> byTime.computeIfAbsent(item.forecastDate().atTime(item.forecastTime()), t -> new HashMap<>())
					.put(item.category(), item.value());
			}
		}
		if (byTime.isEmpty()) {
			throw new BusinessException(ErrorCode.FORECAST_NOT_AVAILABLE,
				"%s의 예보가 아직 없습니다.".formatted(date));
		}

		List<HourlyForecast> hourly = byTime.entrySet().stream()
			.map(entry -> toHourly(entry.getKey(), entry.getValue()))
			.toList();

		return new DailyForecast(
			regionId,
			regionName,
			date,
			base.toLocalDateTime(),
			firstNonNull(parseNumber(tmn), extreme(hourly, HourlyForecast::temperature, Comparator.reverseOrder())),
			firstNonNull(parseNumber(tmx), extreme(hourly, HourlyForecast::temperature, Comparator.naturalOrder())),
			extreme(hourly, HourlyForecast::precipitationProbability, Comparator.naturalOrder()),
			dominantPrecipitationType(hourly),
			dominantSky(hourly),
			hourly);
	}

	/**
	 * 0~23시가 모두 있는 항목으로 만드는 하루 요약.
	 * TMN은 아침 최저, TMX는 낮 최고라서 밤에 더 추워지는 날은 시간별 값이 더 낮을 수 있다 → 둘 중 더 낮은/높은 값을 쓴다.
	 */
	static DailyForecast assembleFullDay(Long regionId, String regionName, BaseDateTime base,
		LocalDate date, List<KmaForecastItem> items) {
		DailyForecast f = assemble(regionId, regionName, base, date, items);
		Double hourlyMin = extreme(f.hourly(), HourlyForecast::temperature, Comparator.reverseOrder());
		Double hourlyMax = extreme(f.hourly(), HourlyForecast::temperature, Comparator.naturalOrder());
		return new DailyForecast(f.regionId(), f.regionName(), f.date(), f.baseDateTime(),
			hourlyMin == null ? f.minTemperature() : Double.valueOf(Math.min(f.minTemperature(), hourlyMin)),
			hourlyMax == null ? f.maxTemperature() : Double.valueOf(Math.max(f.maxTemperature(), hourlyMax)),
			f.maxPrecipitationProbability(), f.precipitationType(), f.sky(), f.hourly());
	}

	/** from 이후(포함)의 시간별 예보를 시각 순으로 최대 hours개. 날짜가 바뀌어도 이어진다 */
	static List<HourlyForecast> hourlyFrom(LocalDateTime from, int hours, List<KmaForecastItem> items) {
		Map<LocalDateTime, Map<String, String>> byTime = new TreeMap<>();
		for (KmaForecastItem item : items) {
			LocalDateTime dateTime = item.forecastDate().atTime(item.forecastTime());
			// TMN/TMX는 하루에 한 번 나오는 값이라 시간별 예보가 아니다
			if (dateTime.isBefore(from) || item.category().equals("TMN") || item.category().equals("TMX")) {
				continue;
			}
			byTime.computeIfAbsent(dateTime, t -> new HashMap<>()).put(item.category(), item.value());
		}
		return byTime.entrySet().stream()
			.limit(hours)
			.map(entry -> toHourly(entry.getKey(), entry.getValue()))
			.toList();
	}

	private static HourlyForecast toHourly(LocalDateTime dateTime, Map<String, String> values) {
		String pcp = values.get("PCP");
		return new HourlyForecast(
			dateTime.toLocalDate(),
			dateTime.toLocalTime(),
			parseNumber(values.get("TMP")),
			parseInteger(values.get("POP")),
			PrecipitationType.fromCode(values.get("PTY")),
			SkyCondition.fromCode(values.get("SKY")),
			pcp,
			parsePrecipitationMm(pcp),
			parseInteger(values.get("REH")),
			parseNumber(values.get("WSD")));
	}

	/** 비교 기준으로 가장 큰 값 (reverseOrder를 넘기면 가장 작은 값) */
	private static <T extends Comparable<T>> T extreme(List<HourlyForecast> hourly,
		Function<HourlyForecast, T> getter, Comparator<T> comparator) {
		return hourly.stream().map(getter).filter(Objects::nonNull).max(comparator).orElse(null);
	}

	private static PrecipitationType dominantPrecipitationType(List<HourlyForecast> hourly) {
		return mostFrequent(hourly.stream()
			.map(HourlyForecast::precipitationType)
			.filter(PrecipitationType::hasPrecipitation)
			.toList())
			.orElse(PrecipitationType.NONE);
	}

	private static SkyCondition dominantSky(List<HourlyForecast> hourly) {
		return mostFrequent(hourly.stream()
			.map(HourlyForecast::sky)
			.filter(sky -> sky != SkyCondition.UNKNOWN)
			.toList())
			.orElse(SkyCondition.UNKNOWN);
	}

	/** 가장 많이 나온 값. 횟수가 같으면 enum 뒤쪽(더 흐림/더 심한 강수) */
	private static <E extends Enum<E>> java.util.Optional<E> mostFrequent(List<E> values) {
		return values.stream()
			.collect(Collectors.groupingBy(Function.identity(), Collectors.counting()))
			.entrySet().stream()
			.max(Map.Entry.<E, Long>comparingByValue().thenComparing(e -> e.getKey().ordinal()))
			.map(Map.Entry::getKey);
	}

	private static <T> T firstNonNull(T first, T second) {
		return first != null ? first : second;
	}
}
