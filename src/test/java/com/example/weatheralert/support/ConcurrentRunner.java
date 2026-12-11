package com.example.weatheralert.support;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

/**
 * 동시성 테스트 도우미: 여러 스레드가 "출발 신호"를 기다렸다가 같은 순간에 작업을 실행한다.
 * (curl로 여러 번 보내면 프로세스가 뜨는 시간 차이 때문에 실제로는 거의 순서대로 도착한다)
 */
public final class ConcurrentRunner {

	private ConcurrentRunner() {
	}

	/** 결과: 성공한 수 + 실패한 예외 목록 */
	public record Outcome(int successCount, List<Throwable> failures) {
	}

	public static Outcome run(int threads, Callable<?> task) throws InterruptedException {
		CountDownLatch start = new CountDownLatch(1);
		List<Future<?>> futures = new ArrayList<>();
		try (ExecutorService pool = Executors.newFixedThreadPool(threads)) {
			for (int i = 0; i < threads; i++) {
				futures.add(pool.submit(() -> {
					start.await();
					return task.call();
				}));
			}
			start.countDown();
		}
		int success = 0;
		List<Throwable> failures = new ArrayList<>();
		for (Future<?> future : futures) {
			try {
				future.get();
				success++;
			} catch (ExecutionException e) {
				failures.add(e.getCause());
			}
		}
		return new Outcome(success, failures);
	}
}
