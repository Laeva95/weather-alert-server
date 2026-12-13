package com.example.weatheralert.subscription.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.hamcrest.Matchers.matchesPattern;
import static org.mockito.BDDMockito.given;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.flash;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.model;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.view;

import com.example.weatheralert.forecast.dto.DailyForecast;
import com.example.weatheralert.forecast.dto.HourlyForecast;
import com.example.weatheralert.forecast.dto.PrecipitationType;
import com.example.weatheralert.forecast.dto.SkyCondition;
import com.example.weatheralert.forecast.service.ForecastService;
import com.example.weatheralert.global.error.BusinessException;
import com.example.weatheralert.global.error.ErrorCode;
import com.example.weatheralert.global.security.MemberUserDetails;
import com.example.weatheralert.member.entity.MemberRole;
import com.example.weatheralert.member.service.MemberService;
import com.example.weatheralert.subscription.dto.SubscriptionCommand;
import com.example.weatheralert.subscription.entity.NotificationChannel;
import com.example.weatheralert.subscription.repository.SubscriptionRepository;
import com.example.weatheralert.subscription.service.SubscriptionService;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.List;
import java.util.LinkedHashMap;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.transaction.annotation.Transactional;

/** 내 알림 화면: 로그인 필요, 등록/수정/토글/삭제, 입력 오류 표시, 다른 회원 구독 접근 차단 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
class SubscriptionWebControllerTest {

	@Autowired
	private MockMvc mockMvc;

	@Autowired
	private MemberService memberService;

	@Autowired
	private SubscriptionService subscriptionService;

	@Autowired
	private SubscriptionRepository subscriptionRepository;

	// 등록 화면의 예보 조각 테스트용 (외부 API를 부르지 않게)
	@MockitoBean
	private ForecastService forecastService;

	private MemberUserDetails me;
	private Long otherId;

	@BeforeEach
	void setUp() {
		Long myId = memberService.signup("me@example.com", "password123", "나");
		me = new MemberUserDetails(myId, "me@example.com", "unused", "나", MemberRole.USER);
		otherId = memberService.signup("other@example.com", "password123", "남");
	}

	private Long createFor(Long memberId, long regionId) {
		return subscriptionService.create(memberId, new SubscriptionCommand(regionId, LocalTime.of(7, 0), 60,
			null, null, NotificationChannel.LOG));
	}

	/**
	 * 정상 입력값이 채워진 폼 POST (CSRF + 로그인 포함). overrides로 일부 값만 바꾼다. 예: "channel", "PUSH"
	 * (MockMvc의 param()은 같은 이름을 다시 넣으면 덮어쓰지 않고 값이 하나 더 추가되므로 Map으로 먼저 합친다)
	 */
	private MockHttpServletRequestBuilder validForm(String url, String... overrides) {
		Map<String, String> params = new LinkedHashMap<>();
		params.put("regionId", "1");
		params.put("notifyTime", "07:30");
		params.put("rainProbabilityThreshold", "60");
		params.put("channel", "LOG");
		for (int i = 0; i < overrides.length; i += 2) {
			params.put(overrides[i], overrides[i + 1]);
		}
		MockHttpServletRequestBuilder request = post(url).with(csrf()).with(user(me));
		params.forEach(request::param);
		return request;
	}

	@Test
	@DisplayName("비로그인으로 내 알림에 접근하면 로그인 화면으로")
	void 로그인_필요() throws Exception {
		mockMvc.perform(get("/subscriptions")).andExpect(redirectedUrl("/login"));
		mockMvc.perform(get("/subscriptions/new")).andExpect(redirectedUrl("/login"));
	}

	@Test
	@DisplayName("목록: 내 구독만 보이고, 없으면 안내 문구")
	void 목록() throws Exception {
		mockMvc.perform(get("/subscriptions").with(user(me)))
			.andExpect(status().isOk())
			.andExpect(content().string(containsString("아직 등록한 알림이 없습니다.")));

		createFor(me.getId(), 1L);
		createFor(otherId, 10L);

		mockMvc.perform(get("/subscriptions").with(user(me)))
			.andExpect(content().string(containsString("서울특별시 종로구")))
			.andExpect(content().string(containsString("강수확률 60% 이상")))
			.andExpect(content().string(not(containsString("제주특별자치도"))));
	}

	@Test
	@DisplayName("등록 화면: PUSH는 선택할 수 있고, 이메일 미인증 회원의 EMAIL은 비활성(disabled)")
	void 등록화면() throws Exception {
		mockMvc.perform(get("/subscriptions/new").with(user(me)))
			.andExpect(status().isOk())
			.andExpect(content().string(containsString("앱 푸시")))
			.andExpect(content().string(matchesPattern("(?s).*value=\"EMAIL\"\\s+disabled=\"disabled\".*")))
			.andExpect(content().string(not(matchesPattern("(?s).*value=\"PUSH\"\\s+disabled=.*"))));
	}

	@Test
	@DisplayName("등록 성공 → 목록으로 리다이렉트 + 안내 문구(flash)")
	void 등록_성공() throws Exception {
		mockMvc.perform(validForm("/subscriptions"))
			.andExpect(redirectedUrl("/subscriptions"))
			.andExpect(flash().attribute("message", "알림을 등록했습니다."));

		assertThat(subscriptionService.findMySubscriptions(me.getId()))
			.singleElement()
			.satisfies(s -> assertThat(s.notifyTime()).isEqualTo(LocalTime.of(7, 30)));
	}

	@Test
	@DisplayName("조건을 하나도 안 넣으면 같은 화면에 오류")
	void 조건_없음() throws Exception {
		mockMvc.perform(validForm("/subscriptions", "rainProbabilityThreshold", ""))
			.andExpect(status().isOk())
			.andExpect(view().name("subscription/form"))
			.andExpect(content().string(containsString("알림 조건을 하나 이상 입력해 주세요.")));
		assertThat(subscriptionRepository.count()).isZero();
	}

	@Test
	@DisplayName("범위 밖 값, 숫자가 아닌 값, 지역 미선택은 칸마다 오류")
	void 입력_검증() throws Exception {
		mockMvc.perform(validForm("/subscriptions",
				"regionId", "", "rainProbabilityThreshold", "150", "minTempBelow", "abc"))
			.andExpect(status().isOk())
			.andExpect(model().attributeHasFieldErrors("subscriptionForm",
				"regionId", "rainProbabilityThreshold", "minTempBelow"))
			.andExpect(content().string(containsString("지역을 선택해 주세요.")))
			.andExpect(content().string(containsString("강수확률은 0~100 사이로 입력해 주세요.")))
			.andExpect(content().string(containsString("숫자로 입력해 주세요.")));
	}

	@Test
	@DisplayName("웹 화면에서도 PUSH 채널로 등록할 수 있다")
	void PUSH_등록() throws Exception {
		mockMvc.perform(validForm("/subscriptions", "channel", "PUSH"))
			.andExpect(redirectedUrl("/subscriptions"));
		assertThat(subscriptionRepository.findAll()).singleElement()
			.satisfies(s -> assertThat(s.getChannel()).isEqualTo(NotificationChannel.PUSH));
	}

	@Test
	@DisplayName("같은 지역·시각·채널을 다시 등록하면 안내 문구와 기존 알림 수정 링크")
	void 중복_등록() throws Exception {
		Long existing = createFor(me.getId(), 1L); // 07:00 LOG

		mockMvc.perform(validForm("/subscriptions", "notifyTime", "07:00"))
			.andExpect(status().isOk())
			.andExpect(model().attributeHasErrors("subscriptionForm"))
			.andExpect(content().string(containsString("같은 지역, 같은 시각, 같은 채널의 알림이 이미 있습니다.")))
			.andExpect(content().string(containsString("/subscriptions/" + existing + "/edit")));
		assertThat(subscriptionRepository.count()).isEqualTo(1);
	}

	@Test
	@DisplayName("수정 화면에는 기존 값이 채워져 있고, 저장하면 반영된다")
	void 수정() throws Exception {
		Long id = createFor(me.getId(), 1L);

		mockMvc.perform(get("/subscriptions/{id}/edit", id).with(user(me)))
			.andExpect(status().isOk())
			.andExpect(content().string(containsString("value=\"07:00\"")))
			.andExpect(content().string(containsString("value=\"60\"")));

		mockMvc.perform(validForm("/subscriptions/" + id, "notifyTime", "21:15"))
			.andExpect(redirectedUrl("/subscriptions"));
		assertThat(subscriptionService.getMySubscription(me.getId(), id).notifyTime()).isEqualTo(LocalTime.of(21, 15));
	}

	@Test
	@DisplayName("토글과 삭제")
	void 토글_삭제() throws Exception {
		Long id = createFor(me.getId(), 1L);

		mockMvc.perform(post("/subscriptions/{id}/toggle", id).with(csrf()).with(user(me)))
			.andExpect(redirectedUrl("/subscriptions"))
			.andExpect(flash().attribute("message", "알림을 껐습니다."));
		assertThat(subscriptionService.getMySubscription(me.getId(), id).enabled()).isFalse();

		mockMvc.perform(post("/subscriptions/{id}/delete", id).with(csrf()).with(user(me)))
			.andExpect(flash().attribute("message", "알림을 삭제했습니다."));
		assertThat(subscriptionRepository.findById(id)).isEmpty();
	}

	@Test
	@DisplayName("다른 회원의 구독: 수정 화면/저장/토글/삭제 모두 404 에러 화면, 데이터는 그대로")
	void 다른_회원_구독_404() throws Exception {
		Long othersId = createFor(otherId, 10L);

		mockMvc.perform(get("/subscriptions/{id}/edit", othersId).with(user(me)))
			.andExpect(status().isNotFound())
			.andExpect(view().name("error"))
			.andExpect(content().string(containsString("알림을 찾을 수 없습니다.")));
		mockMvc.perform(validForm("/subscriptions/" + othersId)).andExpect(status().isNotFound());
		mockMvc.perform(post("/subscriptions/{id}/toggle", othersId).with(csrf()).with(user(me)))
			.andExpect(status().isNotFound());
		mockMvc.perform(post("/subscriptions/{id}/delete", othersId).with(csrf()).with(user(me)))
			.andExpect(status().isNotFound());

		var untouched = subscriptionService.getMySubscription(otherId, othersId);
		assertThat(untouched.enabled()).isTrue();
		assertThat(untouched.notifyTime()).isEqualTo(LocalTime.of(7, 0));
	}

	@Test
	@DisplayName("CSRF 토큰 없이 삭제 요청하면 403")
	void CSRF() throws Exception {
		Long id = createFor(me.getId(), 1L);

		mockMvc.perform(post("/subscriptions/{id}/delete", id).with(user(me)))
			.andExpect(status().isForbidden());
		assertThat(subscriptionRepository.findById(id)).isPresent();
	}

	@Test
	@DisplayName("예보 조각(/forecast/summary): 레이아웃 없이 요약 카드만, 실패하면 안내 문구")
	void 예보_조각() throws Exception {
		given(forecastService.getTodayForecast(1L)).willReturn(new DailyForecast(1L, "서울특별시 종로구",
			LocalDate.of(2026, 12, 9), LocalDateTime.of(2026, 12, 9, 5, 0), -3.0, 6.0, 70,
			PrecipitationType.RAIN, SkyCondition.CLOUDY, List.of(
				new HourlyForecast(LocalTime.of(6, 0), 1.0, 70, PrecipitationType.RAIN, SkyCondition.CLOUDY, "3.0mm", 3.0,
					90, 2.0),
				new HourlyForecast(LocalTime.of(7, 0), 2.0, 70, PrecipitationType.RAIN, SkyCondition.CLOUDY, "5.0mm", 5.0,
					90, 2.0))));
		given(forecastService.getTodayForecast(2L))
			.willThrow(new BusinessException(ErrorCode.WEATHER_API_UNAVAILABLE));

		mockMvc.perform(get("/forecast/summary").param("regionId", "1").with(user(me)))
			.andExpect(status().isOk())
			.andExpect(content().string(containsString("서울특별시 종로구")))
			.andExpect(content().string(containsString("70%")))
			.andExpect(content().string(containsString("하루 강수량")))
			.andExpect(content().string(containsString("약 8mm")))
			.andExpect(content().string(not(containsString("<html"))));

		mockMvc.perform(get("/forecast/summary").param("regionId", "2").with(user(me)))
			.andExpect(content().string(containsString("날씨 정보를 일시적으로 가져올 수 없습니다.")));
	}

	@Test
	@DisplayName("헤더: 로그인하면 '내 알림' 메뉴")
	void 헤더_메뉴() throws Exception {
		mockMvc.perform(get("/").with(user(me)))
			.andExpect(content().string(containsString("href=\"/subscriptions\"")));
		mockMvc.perform(get("/"))
			.andExpect(content().string(not(containsString("href=\"/subscriptions\""))));
	}
}
