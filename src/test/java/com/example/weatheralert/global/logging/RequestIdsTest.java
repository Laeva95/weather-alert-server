package com.example.weatheralert.global.logging;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.slf4j.MDC;

class RequestIdsTest {

	@Test
	@DisplayName("스케줄러 작업 중에는 접두사가 붙은 ID가 MDC에 있고, 끝나면 지워진다")
	void 작업_ID() {
		String[] seen = new String[1];

		RequestIds.runWith("sch", () -> seen[0] = MDC.get(RequestIds.MDC_KEY));

		assertThat(seen[0]).matches("sch-[0-9a-f]{8}");
		assertThat(MDC.get(RequestIds.MDC_KEY)).isNull();
	}

	@Test
	@DisplayName("작업이 예외로 끝나도 ID는 지워진다 (스레드 재사용 시 남지 않게)")
	void 예외에도_정리() {
		assertThatThrownBy(() -> RequestIds.runWith("sch", () -> {
			throw new IllegalStateException("boom");
		})).isInstanceOf(IllegalStateException.class);

		assertThat(MDC.get(RequestIds.MDC_KEY)).isNull();
	}
}
