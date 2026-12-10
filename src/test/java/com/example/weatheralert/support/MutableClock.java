package com.example.weatheralert.support;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;

/** 테스트에서 "지금"을 마음대로 바꾸는 Clock. 스케줄러가 시각에 따라 다르게 동작하는지 확인할 때 사용 */
public class MutableClock extends Clock {

	private static final ZoneId SEOUL = ZoneId.of("Asia/Seoul");

	private Instant instant;

	public MutableClock(LocalDateTime initial) {
		set(initial);
	}

	public void set(LocalDateTime dateTime) {
		this.instant = dateTime.atZone(SEOUL).toInstant();
	}

	@Override
	public ZoneId getZone() {
		return SEOUL;
	}

	@Override
	public Clock withZone(ZoneId zone) {
		throw new UnsupportedOperationException();
	}

	@Override
	public Instant instant() {
		return instant;
	}
}
