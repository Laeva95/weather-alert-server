package com.example.weatheralert.global.logging;

import java.util.UUID;
import java.util.function.Supplier;
import org.slf4j.MDC;

/**
 * 로그 한 줄 한 줄에 "어느 요청(작업)에서 나온 로그인지" 표시하는 ID.
 *
 * <p>MDC(Mapped Diagnostic Context)는 스레드마다 따로 있는 로그용 Map이다.
 * 여기에 requestId를 넣어 두면 로그 패턴의 %X{requestId}가 그 값을 찍는다.
 * (동시에 여러 요청이 와도 스레드가 다르므로 섞이지 않는다)
 */
public final class RequestIds {

	public static final String MDC_KEY = "requestId";
	public static final String HEADER = "X-Request-Id";

	private RequestIds() {
	}

	/** 짧은 무작위 ID (8자리 16진수). 로그에서 눈으로 찾기 쉬운 길이 */
	public static String newId() {
		return UUID.randomUUID().toString().substring(0, 8);
	}

	/** 스케줄러처럼 HTTP 요청이 아닌 작업에 ID를 붙여서 실행한다. 예: sch-1a2b3c4d */
	public static void runWith(String prefix, Runnable task) {
		callWith(prefix, () -> {
			task.run();
			return null;
		});
	}

	public static <T> T callWith(String prefix, Supplier<T> task) {
		MDC.put(MDC_KEY, prefix + "-" + newId());
		try {
			return task.get();
		} finally {
			MDC.remove(MDC_KEY);
		}
	}
}
