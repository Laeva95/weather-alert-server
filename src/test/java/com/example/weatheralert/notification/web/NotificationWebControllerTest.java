package com.example.weatheralert.notification.web;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.BDDMockito.given;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.flash;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.example.weatheralert.forecast.dto.DailyForecast;
import com.example.weatheralert.forecast.dto.PrecipitationType;
import com.example.weatheralert.forecast.dto.SkyCondition;
import com.example.weatheralert.forecast.service.ForecastService;
import com.example.weatheralert.global.security.MemberUserDetails;
import com.example.weatheralert.member.entity.MemberRole;
import com.example.weatheralert.member.service.MemberService;
import com.example.weatheralert.notification.dto.DueTarget;
import com.example.weatheralert.notification.dto.AlertCondition;
import com.example.weatheralert.notification.service.NotificationHistoryService;
import com.example.weatheralert.subscription.dto.SubscriptionCommand;
import com.example.weatheralert.subscription.entity.NotificationChannel;
import com.example.weatheralert.subscription.service.SubscriptionService;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.LocalTime;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

/** 발송 이력 화면 + 개발용 테스트 발송 버튼 */
class NotificationWebControllerTest {

	/** 이력 화면 (test 프로파일: 테스트 발송 기능 꺼짐) */
	@Nested
	@SpringBootTest
	@AutoConfigureMockMvc
	@ActiveProfiles("test")
	@Transactional
	class History {

		@Autowired
		private MockMvc mockMvc;

		@Autowired
		private MemberService memberService;

		@Autowired
		private SubscriptionService subscriptionService;

		@Autowired
		private NotificationHistoryService historyService;

		private MemberUserDetails me;
		private Long otherId;

		@BeforeEach
		void setUp() {
			Long myId = memberService.signup("me@example.com", "password123", "나");
			me = new MemberUserDetails(myId, "me@example.com", "unused", "나", MemberRole.USER);
			otherId = memberService.signup("other@example.com", "password123", "남");
		}

		private void record(Long memberId, String region, String message, boolean success, String failReason) {
			DueTarget target = new DueTarget(1L, memberId, "x@example.com", "x", true, 1L, region, 60, 127,
				new AlertCondition(60, null, null), NotificationChannel.LOG, LocalTime.of(7, 0), LocalDate.of(2026, 12, 10));
			historyService.record(target, NotificationChannel.LOG, message, success, failReason, false,
				LocalDateTime.of(2026, 12, 10, 7, 0), 1);
		}

		@Test
		@DisplayName("로그인 필요")
		void 로그인_필요() throws Exception {
			mockMvc.perform(get("/notifications")).andExpect(redirectedUrl("/login"));
		}

		@Test
		@DisplayName("내 이력만 보이고, 실패는 이유와 함께 표시")
		void 내_이력() throws Exception {
			record(me.getId(), "서울특별시 종로구", "[날씨 알림] 우산을 챙기세요.", true, null);
			record(me.getId(), "서울특별시 종로구", "[날씨 알림] 실패한 알림", false, "SMTP 연결 실패");
			record(otherId, "제주특별자치도 제주시", "[날씨 알림] 남의 알림", true, null);

			mockMvc.perform(get("/notifications").with(user(me)))
				.andExpect(status().isOk())
				.andExpect(content().string(containsString("총 2건")))
				.andExpect(content().string(containsString("우산을 챙기세요.")))
				.andExpect(content().string(containsString("실패 이유: SMTP 연결 실패")))
				.andExpect(content().string(not(containsString("남의 알림"))));
		}

		@Test
		@DisplayName("이력이 없으면 안내 문구, 21건 이상이면 페이지 이동")
		void 빈_목록과_페이징() throws Exception {
			mockMvc.perform(get("/notifications").with(user(me)))
				.andExpect(content().string(containsString("아직 보낸 알림이 없습니다.")));

			for (int i = 0; i < 21; i++) {
				record(me.getId(), "서울특별시 종로구", "알림 " + i, true, null);
			}
			mockMvc.perform(get("/notifications").param("page", "2").with(user(me)))
				.andExpect(content().string(containsString("2 / 2")));
		}

		@Test
		@DisplayName("test 프로파일에서는 테스트 발송 버튼과 기능이 없다")
		void 테스트발송_비활성() throws Exception {
			Long id = subscriptionService.create(me.getId(), new SubscriptionCommand(1L, LocalTime.of(7, 0), 60,
				null, null, NotificationChannel.LOG));

			mockMvc.perform(get("/subscriptions").with(user(me)))
				.andExpect(content().string(not(containsString("지금 테스트 발송"))));
			mockMvc.perform(post("/subscriptions/{id}/test-send", id).with(csrf()).with(user(me)))
				.andExpect(status().isNotFound());
		}
	}

	/** notification.test-send-enabled=true (local과 같은 설정) */
	@Nested
	@SpringBootTest(properties = "notification.test-send-enabled=true")
	@AutoConfigureMockMvc
	@ActiveProfiles("test")
	@Transactional
	class TestSend {

		@Autowired
		private MockMvc mockMvc;

		@Autowired
		private MemberService memberService;

		@Autowired
		private SubscriptionService subscriptionService;

		@MockitoBean
		private ForecastService forecastService;

		private MemberUserDetails me;
		private Long subscriptionId;
		private Long othersSubscriptionId;

		@BeforeEach
		void setUp() {
			Long myId = memberService.signup("me@example.com", "password123", "나");
			me = new MemberUserDetails(myId, "me@example.com", "unused", "나", MemberRole.USER);
			Long otherId = memberService.signup("other@example.com", "password123", "남");
			SubscriptionCommand command = new SubscriptionCommand(1L, LocalTime.of(7, 0), 60, null, null,
				NotificationChannel.LOG);
			subscriptionId = subscriptionService.create(myId, command);
			othersSubscriptionId = subscriptionService.create(otherId, command);
			given(forecastService.getDailyForecast(anyLong(), any())).willAnswer(inv -> new DailyForecast(1L,
				"서울특별시 종로구", inv.getArgument(1), LocalDateTime.now(), 0.0, 5.0, 70, PrecipitationType.RAIN,
				SkyCondition.CLOUDY, List.of()));
		}

		@Test
		@DisplayName("버튼이 보이고, 누르면 발송 후 결과 안내 → 이력에 [테스트]로 남는다")
		void 테스트발송() throws Exception {
			mockMvc.perform(get("/subscriptions").with(user(me)))
				.andExpect(content().string(containsString("지금 테스트 발송")));

			mockMvc.perform(post("/subscriptions/{id}/test-send", subscriptionId).with(csrf()).with(user(me)))
				.andExpect(redirectedUrl("/subscriptions"))
				.andExpect(flash().attribute("message", containsString("테스트 발송 완료 (조건 일치")));

			mockMvc.perform(get("/notifications").with(user(me)))
				.andExpect(content().string(containsString("[테스트] [날씨 알림]")));
		}

		@Test
		@DisplayName("다른 회원의 구독은 테스트 발송도 404")
		void 다른_회원() throws Exception {
			mockMvc.perform(post("/subscriptions/{id}/test-send", othersSubscriptionId).with(csrf()).with(user(me)))
				.andExpect(status().isNotFound());
		}
	}
}
