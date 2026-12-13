package com.example.weatheralert.device.service;

import static org.assertj.core.api.Assertions.assertThat;

import com.example.weatheralert.device.entity.DevicePlatform;
import com.example.weatheralert.device.repository.DeviceRepository;
import com.example.weatheralert.member.repository.MemberRepository;
import com.example.weatheralert.member.repository.EmailVerificationTokenRepository;
import com.example.weatheralert.member.service.MemberService;
import com.example.weatheralert.support.ConcurrentRunner;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.RepeatedTest;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;

/** 같은 기기를 동시에 등록(로그인 직후 + FCM 콜백)해도 오류 없이 한 대만 저장되는지. 실제 커밋이 필요해 @Transactional을 쓰지 않는다. */
@SpringBootTest
@ActiveProfiles("test")
class DeviceConcurrencyTest {

	@Autowired
	private DeviceService deviceService;

	@Autowired
	private DeviceRepository deviceRepository;

	@Autowired
	private MemberService memberService;

	@Autowired
	private MemberRepository memberRepository;

	@Autowired
	private EmailVerificationTokenRepository tokenRepository;

	private Long memberId;

	@BeforeEach
	void setUp() {
		memberId = memberService.signup("device-race@example.com", "password123", "동시");
	}

	@AfterEach
	void tearDown() {
		deviceRepository.deleteAll();
		tokenRepository.deleteAll();
		memberRepository.deleteAll();
	}

	@RepeatedTest(5)
	@DisplayName("같은 기기를 동시에 8번 등록해도 모두 성공하고 1대만 저장된다")
	void 동시_등록() throws Exception {
		ConcurrentRunner.Outcome outcome = ConcurrentRunner.run(8,
			() -> {
				deviceService.register(memberId, "same-fid", DevicePlatform.ANDROID);
				return null;
			});

		assertThat(outcome.failures()).isEmpty();
		assertThat(outcome.successCount()).isEqualTo(8);
		assertThat(deviceRepository.findInstallationIdsByMemberId(memberId)).containsExactly("same-fid");
	}
}
