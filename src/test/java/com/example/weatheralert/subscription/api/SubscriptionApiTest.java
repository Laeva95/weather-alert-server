package com.example.weatheralert.subscription.api;

import static com.example.weatheralert.support.ApiTestSupport.bearer;
import static com.example.weatheralert.support.ApiTestSupport.json;
import static com.example.weatheralert.support.ApiTestSupport.login;
import static org.hamcrest.Matchers.startsWith;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.example.weatheralert.member.service.MemberService;
import com.example.weatheralert.notification.dto.AlertCondition;
import com.example.weatheralert.notification.dto.DueTarget;
import com.example.weatheralert.notification.service.NotificationHistoryService;
import com.example.weatheralert.subscription.dto.SubscriptionCommand;
import com.example.weatheralert.subscription.entity.NotificationChannel;
import com.example.weatheralert.subscription.service.SubscriptionService;
import com.jayway.jsonpath.JsonPath;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

/** 알림 구독 API와 발송 이력 API: 웹과 같은 Service, 같은 규칙 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
class SubscriptionApiTest {

	private static final String RAIN_07 = """
		{"regionId": 1, "notifyTime": "07:00", "rainProbabilityThreshold": 60, "channel": "LOG"}""";

	@Autowired
	private MockMvc mockMvc;

	@Autowired
	private MemberService memberService;

	@Autowired
	private SubscriptionService subscriptionService;

	@Autowired
	private NotificationHistoryService historyService;

	private Long myId;
	private Long otherId;
	private String token;

	@BeforeEach
	void setUp() throws Exception {
		myId = memberService.signup("me@example.com", "password123", "나");
		otherId = memberService.signup("other@example.com", "password123", "남");
		token = login(mockMvc, "me@example.com", "password123").accessToken();
	}

	@Test
	@DisplayName("등록(201, Location) → 목록 → 수정 → 끄기 → 삭제(204) → 조회 404")
	void CRUD() throws Exception {
		String created = mockMvc.perform(bearer(json(post("/api/v1/subscriptions"), RAIN_07), token))
			.andExpect(status().isCreated())
			.andExpect(header().string("Location", startsWith("/api/v1/subscriptions/")))
			.andExpect(jsonPath("$.regionName").value("서울특별시 종로구"))
			.andExpect(jsonPath("$.notifyTime").value(startsWith("07:00")))
			.andExpect(jsonPath("$.enabled").value(true))
			.andReturn().getResponse().getContentAsString();
		int id = JsonPath.read(created, "$.id");

		mockMvc.perform(bearer(get("/api/v1/subscriptions"), token))
			.andExpect(jsonPath("$.length()").value(1))
			.andExpect(jsonPath("$[0].id").value(id));

		mockMvc.perform(bearer(json(put("/api/v1/subscriptions/" + id), """
				{"regionId": 3, "notifyTime": "21:30", "minTempBelow": 0, "channel": "LOG"}"""), token))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.regionName").value("부산광역시 중구"))
			.andExpect(jsonPath("$.rainProbabilityThreshold").doesNotExist())
			.andExpect(jsonPath("$.minTempBelow").value(0));

		mockMvc.perform(bearer(json(patch("/api/v1/subscriptions/" + id + "/enabled"), """
				{"enabled": false}"""), token))
			.andExpect(jsonPath("$.enabled").value(false));
		// 같은 요청을 다시 보내도 결과가 같다 (토글이 아님)
		mockMvc.perform(bearer(json(patch("/api/v1/subscriptions/" + id + "/enabled"), """
				{"enabled": false}"""), token))
			.andExpect(jsonPath("$.enabled").value(false));

		mockMvc.perform(bearer(delete("/api/v1/subscriptions/" + id), token)).andExpect(status().isNoContent());
		mockMvc.perform(bearer(get("/api/v1/subscriptions/" + id), token))
			.andExpect(status().isNotFound())
			.andExpect(jsonPath("$.code").value("SUBSCRIPTION_NOT_FOUND"));
	}

	@Test
	@DisplayName("입력값 오류: 칸별 errors (조건 없음은 anyConditionPresent), 없는 채널 값은 INVALID_INPUT")
	void 검증_오류() throws Exception {
		mockMvc.perform(bearer(json(post("/api/v1/subscriptions"), """
				{"notifyTime": "07:00", "rainProbabilityThreshold": 150, "channel": "LOG"}"""), token))
			.andExpect(status().isBadRequest())
			.andExpect(jsonPath("$.code").value("INVALID_INPUT"))
			.andExpect(jsonPath("$.errors[?(@.field == 'regionId')].message").value("지역을 선택해 주세요."))
			.andExpect(jsonPath("$.errors[?(@.field == 'rainProbabilityThreshold')]").exists());

		mockMvc.perform(bearer(json(post("/api/v1/subscriptions"), """
				{"regionId": 1, "notifyTime": "07:00", "channel": "LOG"}"""), token))
			.andExpect(jsonPath("$.errors[0].field").value("anyConditionPresent"))
			.andExpect(jsonPath("$.errors[0].message").value("알림 조건을 하나 이상 입력해 주세요."));

		mockMvc.perform(bearer(json(post("/api/v1/subscriptions"), """
				{"regionId": 1, "notifyTime": "07:00", "rainProbabilityThreshold": 60, "channel": "SMS"}"""), token))
			.andExpect(status().isBadRequest())
			.andExpect(jsonPath("$.code").value("INVALID_INPUT"));
	}

	@Test
	@DisplayName("웹과 같은 규칙: 중복 409(기존 id 포함), 미인증 EMAIL 403, PUSH 400, 없는 지역 404")
	void 서비스_규칙() throws Exception {
		Long existing = subscriptionService.create(myId, new SubscriptionCommand(1L, LocalTime.of(7, 0), 30, null,
			null, NotificationChannel.LOG));

		mockMvc.perform(bearer(json(post("/api/v1/subscriptions"), RAIN_07), token))
			.andExpect(status().isConflict())
			.andExpect(jsonPath("$.code").value("DUPLICATE_SUBSCRIPTION"))
			.andExpect(jsonPath("$.existingSubscriptionId").value(existing));
		mockMvc.perform(bearer(json(post("/api/v1/subscriptions"), RAIN_07.replace("LOG", "EMAIL")), token))
			.andExpect(status().isForbidden())
			.andExpect(jsonPath("$.code").value("EMAIL_NOT_VERIFIED"));
		mockMvc.perform(bearer(json(post("/api/v1/subscriptions"), RAIN_07.replace("LOG", "PUSH")), token))
			.andExpect(status().isBadRequest())
			.andExpect(jsonPath("$.code").value("CHANNEL_NOT_SUPPORTED"));
		mockMvc.perform(bearer(json(post("/api/v1/subscriptions"), RAIN_07.replace("\"regionId\": 1", "\"regionId\": 999")),
				token))
			.andExpect(status().isNotFound())
			.andExpect(jsonPath("$.code").value("REGION_NOT_FOUND"));
	}

	@Test
	@DisplayName("다른 회원의 알림은 조회/수정/삭제 모두 404 (있는지 여부도 알려 주지 않음)")
	void 다른_회원() throws Exception {
		Long others = subscriptionService.create(otherId, new SubscriptionCommand(1L, LocalTime.of(7, 0), 60, null,
			null, NotificationChannel.LOG));

		mockMvc.perform(bearer(get("/api/v1/subscriptions/" + others), token)).andExpect(status().isNotFound());
		mockMvc.perform(bearer(json(put("/api/v1/subscriptions/" + others), RAIN_07), token))
			.andExpect(status().isNotFound());
		mockMvc.perform(bearer(delete("/api/v1/subscriptions/" + others), token)).andExpect(status().isNotFound());
		mockMvc.perform(bearer(get("/api/v1/subscriptions"), token)).andExpect(jsonPath("$.length()").value(0));
	}

	@Test
	@DisplayName("발송 이력: 페이징 DTO(content, page, size, totalElements, hasNext), 내 것만")
	void 발송_이력() throws Exception {
		for (int i = 0; i < 3; i++) {
			record(myId, LocalDateTime.of(2026, 12, 10, 7, i));
		}
		record(otherId, LocalDateTime.of(2026, 12, 10, 8, 0));

		mockMvc.perform(bearer(get("/api/v1/notifications").param("size", "2"), token))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.content.length()").value(2))
			.andExpect(jsonPath("$.content[0].sentAt").value("2026-12-10T07:02:00"))
			.andExpect(jsonPath("$.page").value(0))
			.andExpect(jsonPath("$.size").value(2))
			.andExpect(jsonPath("$.totalElements").value(3))
			.andExpect(jsonPath("$.hasNext").value(true));
		mockMvc.perform(bearer(get("/api/v1/notifications").param("page", "1").param("size", "2"), token))
			.andExpect(jsonPath("$.content.length()").value(1))
			.andExpect(jsonPath("$.hasNext").value(false));
		// 너무 큰 size는 50으로 제한
		mockMvc.perform(bearer(get("/api/v1/notifications").param("size", "1000"), token))
			.andExpect(jsonPath("$.size").value(50));
	}

	private void record(Long memberId, LocalDateTime sentAt) {
		DueTarget target = new DueTarget(1L, memberId, "x@example.com", "x", true, 1L, "서울특별시 종로구", 60, 127,
			new AlertCondition(60, null, null), NotificationChannel.LOG, LocalTime.of(7, 0), LocalDate.of(2026, 12, 10));
		historyService.record(target, NotificationChannel.LOG, "메시지", true, null, false, sentAt, 1);
	}
}
