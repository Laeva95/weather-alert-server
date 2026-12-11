package com.example.weatheralert.member.service;

import static org.assertj.core.api.Assertions.assertThat;

import com.example.weatheralert.global.error.BusinessException;
import com.example.weatheralert.global.error.ErrorCode;
import com.example.weatheralert.member.dto.TokenResponse;
import com.example.weatheralert.member.repository.EmailVerificationTokenRepository;
import com.example.weatheralert.member.repository.MemberRepository;
import com.example.weatheralert.member.repository.RefreshTokenRepository;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.RepeatedTest;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;

/**
 * 같은 Refresh Token으로 동시에 재발급을 요청하는 경우 (앱에서 여러 요청이 한꺼번에 401을 받은 상황).
 * 각 요청이 실제로 별도 트랜잭션에서 돌아야 하므로 이 테스트는 @Transactional을 붙이지 않고 끝나고 지운다.
 */
@SpringBootTest
@ActiveProfiles("test")
class RefreshTokenConcurrencyTest {

	private static final int THREADS = 4;

	@Autowired
	private AuthService authService;

	@Autowired
	private MemberService memberService;

	@Autowired
	private MemberRepository memberRepository;

	@Autowired
	private RefreshTokenRepository refreshTokenRepository;

	@Autowired
	private EmailVerificationTokenRepository emailVerificationTokenRepository;

	@BeforeEach
	void setUp() {
		memberService.signup("race@example.com", "password123", "경쟁");
	}

	@AfterEach
	void cleanUp() {
		refreshTokenRepository.deleteAll();
		emailVerificationTokenRepository.deleteAll(); // 가입 이벤트로 만들어진 인증 토큰
		memberRepository.deleteAll();
	}

	@RepeatedTest(5)
	@DisplayName("동시에 재발급해도 하나만 성공하고, 나머지는 500이 아니라 INVALID_REFRESH_TOKEN")
	void 동시_재발급() throws Exception {
		String refreshToken = authService.login("race@example.com", "password123").refreshToken();

		CountDownLatch start = new CountDownLatch(1);
		List<Future<TokenResponse>> results = new ArrayList<>();
		try (ExecutorService pool = Executors.newFixedThreadPool(THREADS)) {
			for (int i = 0; i < THREADS; i++) {
				results.add(pool.submit(() -> {
					start.await();
					return authService.refresh(refreshToken);
				}));
			}
			start.countDown();
		}

		int success = 0;
		for (Future<TokenResponse> result : results) {
			try {
				result.get();
				success++;
			} catch (java.util.concurrent.ExecutionException e) {
				// 다른 예외(낙관적 락 실패 등 → API에서는 500)가 아니라 정해진 401 오류여야 한다
				assertThat(e.getCause()).isInstanceOf(BusinessException.class);
				assertThat(((BusinessException) e.getCause()).getErrorCode()).isEqualTo(ErrorCode.INVALID_REFRESH_TOKEN);
			}
		}
		assertThat(success).isEqualTo(1);
		// 남은 Refresh Token은 로그인 때 것(사용됨, 삭제)이 아니라 새로 발급된 1개뿐
		assertThat(refreshTokenRepository.count()).isEqualTo(1);
	}
}
