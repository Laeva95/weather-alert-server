package com.example.weatheralert.member.web;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.matchesPattern;
import static org.hamcrest.Matchers.not;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.flash;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.model;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.example.weatheralert.global.security.MemberUserDetails;
import com.example.weatheralert.member.entity.MemberRole;
import com.example.weatheralert.member.repository.MemberRepository;
import com.example.weatheralert.member.service.MemberService;
import java.time.LocalDateTime;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import com.example.weatheralert.member.repository.EmailVerificationTokenRepository;
import com.example.weatheralert.subscription.repository.SubscriptionRepository;
import org.junit.jupiter.api.AfterEach;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * 이메일 인증 화면: 인증 링크 페이지, 내 정보의 인증 상태/재발송, EMAIL 채널 제한.
 * 인증 서비스는 REQUIRES_NEW(새 트랜잭션)로 동작해서, 테스트를 롤백용 트랜잭션으로 감싸면
 * 아직 커밋되지 않은 회원을 볼 수 없다 → 트랜잭션 없이 실행하고 끝나면 직접 지운다.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class EmailVerificationWebTest {

	@Autowired
	private MockMvc mockMvc;

	@Autowired
	private MemberService memberService;

	@Autowired
	private MemberRepository memberRepository;

	@Autowired
	private EmailVerificationTokenRepository tokenRepository;

	@Autowired
	private SubscriptionRepository subscriptionRepository;

	@Autowired
	private TransactionTemplate tx;

	private Long myId;
	private MemberUserDetails me;

	@BeforeEach
	void setUp() {
		myId = memberService.signup("me@example.com", "password123", "나");
		me = new MemberUserDetails(myId, "me@example.com", "unused", "나", MemberRole.USER);
	}

	@AfterEach
	void cleanUp() {
		subscriptionRepository.deleteAll();
		tokenRepository.deleteAll();
		memberRepository.deleteAll();
	}

	private void verifyMe() {
		tx.executeWithoutResult(status -> memberRepository.findById(myId).orElseThrow().verifyEmail(LocalDateTime.now()));
	}

	@Test
	@DisplayName("인증 링크 페이지는 로그인 없이 열리고, 잘못된 토큰이면 실패 안내")
	void 잘못된_링크() throws Exception {
		mockMvc.perform(get("/verify-email").param("token", "wrong"))
			.andExpect(status().isOk())
			.andExpect(content().string(containsString("인증 실패")))
			.andExpect(content().string(containsString("인증 링크가 올바르지 않거나 이미 사용되었습니다.")));
		mockMvc.perform(get("/verify-email"))
			.andExpect(content().string(containsString("인증 실패")));
	}

	@Test
	@DisplayName("내 정보: 미인증 배지와 재발송 버튼 → 가입 직후(1분 안) 재발송은 제한 안내")
	void 미인증_내정보() throws Exception {
		mockMvc.perform(get("/members/me").with(user(me)))
			.andExpect(content().string(containsString("미인증")))
			.andExpect(content().string(containsString("인증 메일 다시 보내기")));

		mockMvc.perform(post("/members/me/verification-email").with(csrf()).with(user(me)))
			.andExpect(redirectedUrl("/members/me"))
			// 가입하면서 인증 메일을 이미 보냈으므로 1분 안의 재발송은 막힌다 (재발송 성공은 서비스 테스트에서 시각을 옮겨 확인)
			.andExpect(flash().attribute("errorMessage", "인증 메일은 1분에 한 번만 보낼 수 있습니다. 잠시 후 다시 시도해 주세요."));
	}

	@Test
	@DisplayName("인증된 회원: 인증됨 배지, 재발송 버튼 없음, 재발송 요청은 오류 안내")
	void 인증된_내정보() throws Exception {
		verifyMe();

		mockMvc.perform(get("/members/me").with(user(me)))
			.andExpect(content().string(containsString("인증됨")))
			.andExpect(content().string(not(containsString("인증 메일 다시 보내기"))));
		mockMvc.perform(post("/members/me/verification-email").with(csrf()).with(user(me)))
			.andExpect(flash().attribute("errorMessage", "이미 인증된 이메일입니다."));
	}

	@Test
	@DisplayName("알림 등록: 미인증이면 EMAIL이 비활성 + 안내 링크, 우회해서 보내도 채널 오류")
	void EMAIL_채널_제한() throws Exception {
		mockMvc.perform(get("/subscriptions/new").with(user(me)))
			.andExpect(content().string(matchesPattern("(?s).*value=\"EMAIL\"\\s+disabled=\"disabled\".*")))
			.andExpect(content().string(containsString("(이메일 인증 필요)")));

		mockMvc.perform(post("/subscriptions").with(csrf()).with(user(me))
				.param("regionId", "1").param("notifyTime", "07:00")
				.param("rainProbabilityThreshold", "60").param("channel", "EMAIL"))
			.andExpect(status().isOk())
			.andExpect(model().attributeHasFieldErrorCode("subscriptionForm", "channel", "EMAIL_NOT_VERIFIED"));

		verifyMe();
		mockMvc.perform(get("/subscriptions/new").with(user(me)))
			.andExpect(content().string(not(containsString("(이메일 인증 필요)"))));
	}
}
