package com.example.weatheralert.global.ratelimit;

/**
 * 토큰 버킷: 버킷에 토큰이 capacity개까지 차 있고, 요청 1번에 토큰 1개를 쓴다.
 * 토큰은 period 동안 capacity개가 되도록 시간에 비례해서 조금씩 다시 찬다.
 * 비어 있으면 거부하고, 토큰 1개가 다시 찰 때까지 기다릴 시간을 알려 준다.
 *
 * <p>"1분에 60번"을 고정 창(00초에 초기화)으로 세면 59초와 61초에 몰아서 120번이 가능하지만,
 * 토큰 버킷은 계속 조금씩 차므로 그런 몰림이 생기지 않는다.
 */
final class TokenBucket {

	private final int capacity;
	private final double tokensPerMilli;
	private double tokens;
	private long lastRefillMillis;

	TokenBucket(RateLimitProperties.Policy policy, long nowMillis) {
		this.capacity = policy.capacity();
		this.tokensPerMilli = (double) policy.capacity() / policy.period().toMillis();
		this.tokens = policy.capacity();
		this.lastRefillMillis = nowMillis;
	}

	/** 여러 요청이 동시에 같은 버킷을 쓰므로 synchronized */
	synchronized Result tryConsume(long nowMillis) {
		long elapsed = Math.max(0, nowMillis - lastRefillMillis);
		tokens = Math.min(capacity, tokens + elapsed * tokensPerMilli);
		lastRefillMillis = nowMillis;

		if (tokens >= 1) {
			tokens -= 1;
			return new Result(true, capacity, (int) Math.floor(tokens), 0);
		}
		long waitMillis = (long) Math.ceil((1 - tokens) / tokensPerMilli);
		long retryAfterSeconds = Math.max(1, (waitMillis + 999) / 1000);
		return new Result(false, capacity, 0, retryAfterSeconds);
	}

	record Result(boolean allowed, int limit, int remaining, long retryAfterSeconds) {
	}
}
