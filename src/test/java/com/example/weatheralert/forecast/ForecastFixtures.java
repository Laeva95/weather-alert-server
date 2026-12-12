package com.example.weatheralert.forecast;

import com.example.weatheralert.forecast.client.KmaForecastItem;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.List;

/** 테스트용 예보 데이터. src/test/resources/kma/vilage-fcst-success.json 과 같은 값. */
public final class ForecastFixtures {

	public static final LocalDate DATE = LocalDate.of(2026, 12, 8);

	private ForecastFixtures() {
	}

	/**
	 * 2026-12-08 (05시 발표)
	 * 06시 -2℃ 맑음, 09시 0℃ 구름많음 20%, 12시 4℃ 흐림 비 60% "1mm 미만",
	 * 15시 5℃ 흐림 비 70% "1.0mm", 18시 2℃ 흐림 눈 60%, TMN -3.0, TMX 6.0
	 * + 다음 날 00시 TMP (날짜 필터 확인용)
	 */
	public static List<KmaForecastItem> sampleItems() {
		List<KmaForecastItem> items = new ArrayList<>();
		hour(items, "0600", "-2", "1", "0", "0", "강수없음", "70", "1.5");
		items.add(item("TMN", DATE, "0600", "-3.0"));
		hour(items, "0900", "0", "3", "0", "20", "강수없음", "60", "2.1");
		hour(items, "1200", "4", "4", "1", "60", "1mm 미만", "75", "3.0");
		hour(items, "1500", "5", "4", "1", "70", "1.0mm", "80", "3.4");
		items.add(item("TMX", DATE, "1500", "6.0"));
		hour(items, "1800", "2", "4", "3", "60", "강수없음", "85", "2.8");
		items.add(item("TMP", DATE.plusDays(1), "0000", "-1"));
		return List.copyOf(items);
	}

	/** start부터 1시간 간격으로 count시간. 기온은 0, 1, 2... 순서대로 (몇 번째 시간인지 확인용) */
	public static List<KmaForecastItem> hourlyItems(LocalDateTime start, int count) {
		List<KmaForecastItem> items = new ArrayList<>();
		for (int i = 0; i < count; i++) {
			LocalDateTime at = start.plusHours(i);
			items.add(new KmaForecastItem("TMP", at.toLocalDate(), at.toLocalTime(), String.valueOf(i)));
			items.add(new KmaForecastItem("POP", at.toLocalDate(), at.toLocalTime(), "10"));
		}
		return items;
	}

	public static KmaForecastItem item(String category, LocalDate date, String hhmm, String value) {
		LocalTime time = LocalTime.of(Integer.parseInt(hhmm.substring(0, 2)), Integer.parseInt(hhmm.substring(2)));
		return new KmaForecastItem(category, date, time, value);
	}

	private static void hour(List<KmaForecastItem> items, String hhmm, String tmp, String sky, String pty,
		String pop, String pcp, String reh, String wsd) {
		items.add(item("TMP", DATE, hhmm, tmp));
		items.add(item("SKY", DATE, hhmm, sky));
		items.add(item("PTY", DATE, hhmm, pty));
		items.add(item("POP", DATE, hhmm, pop));
		items.add(item("PCP", DATE, hhmm, pcp));
		items.add(item("REH", DATE, hhmm, reh));
		items.add(item("WSD", DATE, hhmm, wsd));
	}
}
