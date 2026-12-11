package com.example.weatheralert.member.service;

import static org.assertj.core.api.Assertions.assertThat;

import com.example.weatheralert.global.error.BusinessException;
import com.example.weatheralert.global.error.ErrorCode;
import com.example.weatheralert.member.repository.EmailVerificationTokenRepository;
import com.example.weatheralert.member.repository.MemberRepository;
import com.example.weatheralert.support.ConcurrentRunner;
import com.example.weatheralert.support.ConcurrentRunner.Outcome;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.RepeatedTest;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;

/** 인증 메일 재발송을 동시에 여러 번 눌러도 1분에 한 통만 나가는지 (@Transactional 없이 실제 트랜잭션으로) */
@SpringBootTest
@ActiveProfiles("test")
class EmailVerificationConcurrencyTest {

	private static final int THREADS = 8;

	@Autowired
	private EmailVerificationService emailVerificationService;

	@Autowired
	private EmailVerificationTokenRepository tokenRepository;

	@Autowired
	private MemberService memberService;

	@Autowired
	private MemberRepository memberRepository;

	private Long memberId;

	@BeforeEach
	void setUp() {
		memberId = memberService.signup("mail-race@example.com", "password123", "메일");
		tokenRepository.deleteAll(); // 가입 직후 자동 발송분을 지워 "보낸 적 없음" 상태에서 시작
	}

	@AfterEach
	void cleanUp() {
		tokenRepository.deleteAll();
		memberRepository.deleteAll();
	}

	@RepeatedTest(3)
	@DisplayName("동시에 재발송해도 한 통만 보내고, 나머지는 VERIFICATION_EMAIL_TOO_FREQUENT")
	void 동시_재발송() throws Exception {
		Outcome outcome = ConcurrentRunner.run(THREADS, () -> {
			emailVerificationService.sendVerificationMail(memberId);
			return null;
		});

		assertThat(outcome.successCount()).isEqualTo(1);
		assertThat(tokenRepository.count()).isEqualTo(1);
		assertThat(outcome.failures()).hasSize(THREADS - 1).allSatisfy(failure -> {
			assertThat(failure).isInstanceOf(BusinessException.class);
			assertThat(((BusinessException) failure).getErrorCode()).isEqualTo(ErrorCode.VERIFICATION_EMAIL_TOO_FREQUENT);
		});
	}
}
