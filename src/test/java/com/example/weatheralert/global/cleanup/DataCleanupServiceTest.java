package com.example.weatheralert.global.cleanup;

import static org.assertj.core.api.Assertions.assertThat;

import com.example.weatheralert.global.cleanup.DataCleanupService.CleanupResult;
import com.example.weatheralert.member.entity.EmailVerificationToken;
import com.example.weatheralert.member.entity.Member;
import com.example.weatheralert.member.entity.RefreshToken;
import com.example.weatheralert.member.repository.EmailVerificationTokenRepository;
import com.example.weatheralert.member.repository.MemberRepository;
import com.example.weatheralert.member.repository.RefreshTokenRepository;
import com.example.weatheralert.member.service.MemberService;
import com.example.weatheralert.notification.entity.NotificationHistory;
import com.example.weatheralert.notification.repository.NotificationHistoryRepository;
import com.example.weatheralert.subscription.entity.NotificationChannel;
import com.example.weatheralert.support.MutableClock;
import java.time.LocalDateTime;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Primary;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Transactional;

/** 오래된 데이터 정리: 기준 시각 경계에서 지울 것과 남길 것 */
@SpringBootTest
@ActiveProfiles("test")
@Transactional
@Import(DataCleanupServiceTest.TestClockConfig.class)
class DataCleanupServiceTest {

	private static final LocalDateTime NOW = LocalDateTime.of(2026, 12, 11, 3, 30);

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
	private DataCleanupService cleanupService;

	@Autowired
	private MemberService memberService;

	@Autowired
	private MemberRepository memberRepository;

	@Autowired
	private RefreshTokenRepository refreshTokenRepository;

	@Autowired
	private EmailVerificationTokenRepository verificationTokenRepository;

	@Autowired
	private NotificationHistoryRepository historyRepository;

	private Member member;

	@BeforeEach
	void setUp() {
		clock.set(NOW);
		Long id = memberService.signup("clean@example.com", "password123", "정리");
		member = memberRepository.findById(id).orElseThrow();
	}

	private void refreshTokenExpiringAt(LocalDateTime expiresAt) {
		refreshTokenRepository.save(RefreshToken.issue(member, UUID.randomUUID().toString(),
			expiresAt.minusDays(14), expiresAt));
	}

	private void verificationTokenExpiringAt(LocalDateTime expiresAt) {
		verificationTokenRepository.save(EmailVerificationToken.issue(member, UUID.randomUUID().toString(),
			expiresAt.minusDays(1), expiresAt));
	}

	private void historySentAt(LocalDateTime sentAt) {
		historyRepository.save(NotificationHistory.of(member, 1L, "서울특별시 종로구", sentAt.toLocalDate(),
			NotificationChannel.LOG, "메시지", true, null, false, sentAt, 1));
	}

	@Test
	@DisplayName("만료된 로그인 토큰만 지우고, 아직 유효한 토큰은 남긴다")
	void 로그인_토큰() {
		refreshTokenExpiringAt(NOW.minusDays(1));
		refreshTokenExpiringAt(NOW); // 만료 시각 = 지금 → 만료 (isExpired와 같은 규칙)
		refreshTokenExpiringAt(NOW.plusMinutes(1));

		CleanupResult result = cleanupService.cleanUp();

		assertThat(result.refreshTokens()).isEqualTo(2);
		assertThat(refreshTokenRepository.count()).isEqualTo(1);
	}

	@Test
	@DisplayName("이메일 인증 토큰은 만료 후 7일이 지나야 지운다 (그 전에는 '만료된 링크' 안내용으로 남김)")
	void 인증_토큰() {
		verificationTokenExpiringAt(NOW.minusDays(8));
		verificationTokenExpiringAt(NOW.minusDays(6)); // 만료됐지만 유예 기간 안
		verificationTokenExpiringAt(NOW.plusHours(1)); // 아직 유효

		CleanupResult result = cleanupService.cleanUp();

		assertThat(result.verificationTokens()).isEqualTo(1);
		assertThat(verificationTokenRepository.count()).isEqualTo(2);
	}

	@Test
	@DisplayName("발송 이력은 30일이 지난 것만 지운다")
	void 발송_이력() {
		historySentAt(NOW.minusDays(31));
		historySentAt(NOW.minusDays(30).minusSeconds(1));
		historySentAt(NOW.minusDays(30)); // 딱 30일 전은 남김
		historySentAt(NOW.minusDays(1));

		CleanupResult result = cleanupService.cleanUp();

		assertThat(result.histories()).isEqualTo(2);
		assertThat(historyRepository.count()).isEqualTo(2);
	}
}
