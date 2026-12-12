package com.example.weatheralert.forecast.client;

import java.time.Clock;
import java.time.LocalDateTime;
import java.util.concurrent.atomic.AtomicReference;
import org.springframework.stereotype.Component;

/**
 * 기상청 API를 마지막으로 호출했을 때의 결과를 기억한다. (KmaHealthIndicator가 보여 준다)
 *
 * <p>health 확인 때마다 기상청을 직접 호출하지 않는다: Docker 헬스체크가 30초마다 부르면
 * 하루 호출 한도를 헬스체크가 다 써 버리기 때문. 대신 실제 알림/예보 조회의 결과를 기록해 둔다.
 */
@Component
public class KmaApiStatus {

	/** 마지막 성공/실패. 여러 스레드가 동시에 기록하므로 통째로 바꾸는 불변 객체(record)를 쓴다 */
	public record Snapshot(LocalDateTime lastSuccessAt, LocalDateTime lastFailureAt, String lastFailureReason,
		int consecutiveFailures) {

		static final Snapshot EMPTY = new Snapshot(null, null, null, 0);

		/** 마지막 호출이 실패했는가 */
		public boolean failing() {
			return consecutiveFailures > 0;
		}

		public boolean neverCalled() {
			return lastSuccessAt == null && lastFailureAt == null;
		}
	}

	private final Clock clock;
	private final AtomicReference<Snapshot> snapshot = new AtomicReference<>(Snapshot.EMPTY);

	public KmaApiStatus(Clock clock) {
		this.clock = clock;
	}

	public void recordSuccess() {
		LocalDateTime now = LocalDateTime.now(clock);
		snapshot.updateAndGet(s -> new Snapshot(now, s.lastFailureAt(), s.lastFailureReason(), 0));
	}

	public void recordFailure(String reason) {
		LocalDateTime now = LocalDateTime.now(clock);
		snapshot.updateAndGet(s -> new Snapshot(s.lastSuccessAt(), now, reason, s.consecutiveFailures() + 1));
	}

	public Snapshot snapshot() {
		return snapshot.get();
	}
}
