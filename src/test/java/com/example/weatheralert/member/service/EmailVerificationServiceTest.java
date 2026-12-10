package com.example.weatheralert.member.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.timeout;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;

import com.example.weatheralert.global.error.BusinessException;
import com.example.weatheralert.global.error.ErrorCode;
import com.example.weatheralert.member.mail.LogVerificationMailSender;
import com.example.weatheralert.member.repository.EmailVerificationTokenRepository;
import com.example.weatheralert.member.repository.MemberRepository;
import com.example.weatheralert.support.MutableClock;
import java.time.Duration;
import java.time.LocalDateTime;
import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Primary;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;

/**
 * 이메일 인증: 가입 후 발송, 인증, 만료, 재사용, 재발송 제한.
 * 가입 "커밋 후" 이벤트를 확인해야 하므로 테스트를 @Transactional로 감싸지 않는다 (감싸면 커밋이 없어 이벤트도 없다).
 */
@SpringBootTest
@ActiveProfiles("test")
@Import(EmailVerificationServiceTest.TestClockConfig.class)
class EmailVerificationServiceTest {

	private static final LocalDateTime NOW = LocalDateTime.of(2026, 12, 10, 9, 0);

	@TestConfiguration
	static class TestClockConfig {

		@Bean
		@Primary
		MutableClock testClock() {
			return new MutableClock(NOW);
		}
	}

	@Autowired
	private MutableClock clock;

	@Autowired
	private MemberService memberService;

	@Autowired
	private EmailVerificationService verificationService;

	@Autowired
	private MemberRepository memberRepository;

	@Autowired
	private EmailVerificationTokenRepository tokenRepository;

	/** 메일 미설정(test) → 콘솔 발송기. 스파이로 보낸 링크를 가로챈다 */
	@MockitoSpyBean
	private LogVerificationMailSender mailSender;

	@BeforeEach
	void setUp() {
		clock.set(NOW);
	}

	@AfterEach
	void cleanUp() {
		tokenRepository.deleteAll();
		memberRepository.deleteAll();
	}

	private Long signup() {
		return memberService.signup("me@example.com", "password123", "나");
	}

	/** 마지막으로 보낸 메일의 링크에서 토큰만 꺼낸다 */
	private String lastSentToken(int expectedSendCount) {
		ArgumentCaptor<String> link = ArgumentCaptor.forClass(String.class);
		verify(mailSender, times(expectedSendCount)).send(eq("me@example.com"), eq("나"), link.capture(), any());
		assertThat(link.getValue()).startsWith("http://localhost:8080/verify-email?token=");
		return link.getValue().substring(link.getValue().indexOf("token=") + "token=".length());
	}

	private boolean verified(Long memberId) {
		return memberRepository.findById(memberId).orElseThrow().isEmailVerified();
	}

	private static void assertErrorCode(ThrowingCallable call, ErrorCode expected) {
		assertThatThrownBy(call).isInstanceOfSatisfying(BusinessException.class,
			e -> assertThat(e.getErrorCode()).isEqualTo(expected));
	}

	@Test
	@DisplayName("가입하면 (커밋 후) 인증 메일이 가고, 링크로 인증하면 인증 완료")
	void 가입_인증() {
		Long id = signup();
		assertThat(verified(id)).isFalse();

		String token = lastSentToken(1);
		assertThat(verificationService.verify(token)).isEqualTo("me@example.com");
		assertThat(verified(id)).isTrue();
	}

	@Test
	@DisplayName("DB에는 원문 토큰이 아니라 SHA-256 해시(64자)만 저장")
	void 해시_저장() {
		signup();
		String token = lastSentToken(1);

		assertThat(tokenRepository.findAll()).singleElement().satisfies(t -> {
			assertThat(t.getTokenHash()).hasSize(64).isNotEqualTo(token);
			assertThat(t.getTokenHash()).isEqualTo(EmailVerificationService.hash(token));
		});
	}

	@Test
	@DisplayName("같은 링크는 한 번만 사용, 없는/빈 토큰은 INVALID_VERIFICATION_TOKEN")
	void 재사용_잘못된_토큰() {
		signup();
		String token = lastSentToken(1);
		verificationService.verify(token);

		assertErrorCode(() -> verificationService.verify(token), ErrorCode.INVALID_VERIFICATION_TOKEN);
		assertErrorCode(() -> verificationService.verify("not-a-token"), ErrorCode.INVALID_VERIFICATION_TOKEN);
		assertErrorCode(() -> verificationService.verify(""), ErrorCode.INVALID_VERIFICATION_TOKEN);
	}

	@Test
	@DisplayName("24시간이 지나면 만료 (VERIFICATION_TOKEN_EXPIRED)")
	void 만료() {
		Long id = signup();
		String token = lastSentToken(1);

		clock.set(NOW.plusHours(24));
		assertErrorCode(() -> verificationService.verify(token), ErrorCode.VERIFICATION_TOKEN_EXPIRED);
		assertThat(verified(id)).isFalse();
	}

	@Test
	@DisplayName("재발송은 1분 뒤부터, 재발송하면 이전 링크는 무효")
	void 재발송() {
		Long id = signup();
		String first = lastSentToken(1);

		assertErrorCode(() -> verificationService.sendVerificationMail(id), ErrorCode.VERIFICATION_EMAIL_TOO_FREQUENT);

		clock.set(NOW.plusMinutes(1));
		verificationService.sendVerificationMail(id);
		String second = lastSentToken(2);

		assertErrorCode(() -> verificationService.verify(first), ErrorCode.INVALID_VERIFICATION_TOKEN);
		verificationService.verify(second);
		assertThat(verified(id)).isTrue();
	}

	@Test
	@DisplayName("이미 인증했으면 재발송 불가 (EMAIL_ALREADY_VERIFIED)")
	void 인증_후_재발송() {
		Long id = signup();
		verificationService.verify(lastSentToken(1));

		clock.set(NOW.plusMinutes(5));
		assertErrorCode(() -> verificationService.sendVerificationMail(id), ErrorCode.EMAIL_ALREADY_VERIFIED);
	}

	@Test
	@DisplayName("메일 발송이 실패해도 가입은 유지되고, 재발송 시에는 VERIFICATION_EMAIL_SEND_FAILED")
	void 발송_실패() {
		doThrow(new IllegalStateException("SMTP 연결 실패")).when(mailSender)
			.send(anyString(), anyString(), anyString(), any(Duration.class));

		Long id = signup(); // 예외가 가입까지 전달되지 않는다
		assertThat(memberRepository.findById(id)).isPresent();

		clock.set(NOW.plusMinutes(1));
		assertErrorCode(() -> verificationService.sendVerificationMail(id), ErrorCode.VERIFICATION_EMAIL_SEND_FAILED);
		verify(mailSender, timeout(1000).times(2)).send(anyString(), anyString(), anyString(), any(Duration.class));
	}
}
