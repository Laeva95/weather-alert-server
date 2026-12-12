package com.example.weatheralert.member.service;

import static org.assertj.core.api.Assertions.assertThat;

import com.example.weatheralert.global.error.BusinessException;
import com.example.weatheralert.global.error.ErrorCode;
import com.example.weatheralert.global.security.TokenHashes;
import com.example.weatheralert.member.entity.EmailVerificationToken;
import com.example.weatheralert.member.entity.Member;
import com.example.weatheralert.member.repository.EmailVerificationTokenRepository;
import com.example.weatheralert.member.repository.MemberRepository;
import com.example.weatheralert.support.ConcurrentRunner;
import com.example.weatheralert.support.ConcurrentRunner.Outcome;
import java.time.Clock;
import java.time.LocalDateTime;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.RepeatedTest;
import org.junit.jupiter.api.RepetitionInfo;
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

	@Autowired
	private Clock clock;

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

	@RepeatedTest(10)
	@DisplayName("인증 링크 클릭과 재발송이 동시에 와도 교착(데드락) 없이 둘 중 하나의 정해진 결과로 끝난다")
	void 링크_클릭과_재발송_동시(RepetitionInfo repetition) throws Exception {
		// 재발송 간격(1분)이 지난, 아직 쓰지 않은 토큰 하나
		String rawToken = TokenHashes.randomToken();
		LocalDateTime now = LocalDateTime.now(clock); // 서비스와 같은 시계(서울). 시스템 시간대를 쓰면 UTC 환경에서 토큰이 이미 만료된다
		Member member = memberRepository.findById(memberId).orElseThrow();
		tokenRepository.save(EmailVerificationToken.issue(member, TokenHashes.sha256(rawToken),
			now.minusMinutes(5), now.plusHours(1)));

		AtomicInteger next = new AtomicInteger();
		Outcome outcome = ConcurrentRunner.run(2, () -> {
			if (next.getAndIncrement() == 0) {
				return emailVerificationService.verify(rawToken);
			}
			// 그냥 두면 거의 항상 재발송이 먼저 잠근다. 0~4ms씩 늦춰서 두 순서가 모두 나오게 한다
			Thread.sleep(repetition.getCurrentRepetition() % 5);
			emailVerificationService.sendVerificationMail(memberId);
			return null;
		});

		// 링크가 먼저면: 인증 성공 + 재발송은 "이미 인증됨"
		// 재발송이 먼저면: 재발송 성공 + 옛 링크는 "유효하지 않음"
		assertThat(outcome.successCount()).isEqualTo(1);
		assertThat(outcome.failures()).singleElement().satisfies(failure -> {
			assertThat(failure).isInstanceOf(BusinessException.class);
			assertThat(((BusinessException) failure).getErrorCode())
				.isIn(ErrorCode.EMAIL_ALREADY_VERIFIED, ErrorCode.INVALID_VERIFICATION_TOKEN);
		});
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
