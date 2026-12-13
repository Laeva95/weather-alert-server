package com.example.weatheralert.device.api;

import static com.example.weatheralert.support.ApiTestSupport.bearer;
import static com.example.weatheralert.support.ApiTestSupport.json;
import static com.example.weatheralert.support.ApiTestSupport.login;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.example.weatheralert.device.entity.Device;
import com.example.weatheralert.device.entity.DevicePlatform;
import com.example.weatheralert.device.repository.DeviceRepository;
import com.example.weatheralert.member.service.MemberService;
import com.example.weatheralert.support.MutableClock;
import java.time.LocalDateTime;
import java.time.ZoneId;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

/** 푸시 기기 등록/해제 API */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
class DeviceApiTest {

	private static final String FID = "cH4nG3-m3_FID0123456789";
	// JWT 검증은 실제 시각을 쓰므로 고정 시각이 아니라 실제 시각에서 시작한다
	private static final LocalDateTime START = LocalDateTime.now(ZoneId.of("Asia/Seoul")).withNano(0);

	@TestConfiguration
	static class ClockConfig {

		@Bean
		@Primary
		MutableClock testClock() {
			return new MutableClock(START);
		}
	}

	@Autowired
	private MutableClock clock;

	@Autowired
	private MockMvc mockMvc;

	@Autowired
	private MemberService memberService;

	@Autowired
	private DeviceRepository deviceRepository;

	private Long myId;
	private Long otherId;
	private String myToken;
	private String otherToken;

	@BeforeEach
	void setUp() throws Exception {
		clock.set(START);
		myId = memberService.signup("me@example.com", "password123", "나");
		otherId = memberService.signup("other@example.com", "password123", "남");
		myToken = login(mockMvc, "me@example.com", "password123").accessToken();
		otherToken = login(mockMvc, "other@example.com", "password123").accessToken();
	}

	private void register(String token, String installationId, String platform) throws Exception {
		mockMvc.perform(bearer(json(post("/api/v1/devices"), """
				{"installationId": "%s", "platform": "%s"}""".formatted(installationId, platform)), token))
			.andExpect(status().isNoContent());
	}

	private void unregister(String token, String installationId) throws Exception {
		mockMvc.perform(bearer(delete("/api/v1/devices/" + installationId), token)).andExpect(status().isNoContent());
	}

	@Test
	@DisplayName("등록하면 204, 내 기기로 저장된다")
	void 등록() throws Exception {
		register(myToken, FID, "ANDROID");

		Device device = deviceRepository.findAll().getFirst();
		assertThat(device.getMember().getId()).isEqualTo(myId);
		assertThat(device.getInstallationId()).isEqualTo(FID);
		assertThat(device.getPlatform()).isEqualTo(DevicePlatform.ANDROID);
		assertThat(device.getUpdatedAt()).isEqualTo(START);
	}

	@Test
	@DisplayName("같은 값을 다시 보내면 행이 늘지 않고 updatedAt만 바뀐다")
	void 갱신() throws Exception {
		register(myToken, FID, "ANDROID");
		clock.set(START.plusMinutes(5));
		register(myToken, FID, "ANDROID");

		assertThat(deviceRepository.findAll()).singleElement().satisfies(device -> {
			assertThat(device.getMember().getId()).isEqualTo(myId);
			assertThat(device.getUpdatedAt()).isEqualTo(START.plusMinutes(5));
		});
	}

	@Test
	@DisplayName("다른 회원의 기기를 등록하면 지금 회원으로 옮겨진다 (같은 휴대폰에서 계정 변경)")
	void 회원_이동() throws Exception {
		register(otherToken, FID, "ANDROID");
		register(myToken, FID, "ANDROID");

		assertThat(deviceRepository.findInstallationIdsByMemberId(otherId)).isEmpty();
		assertThat(deviceRepository.findInstallationIdsByMemberId(myId)).containsExactly(FID);
	}

	@Test
	@DisplayName("내 기기 삭제는 204, 이미 없어도 204")
	void 삭제() throws Exception {
		register(myToken, FID, "ANDROID");
		unregister(myToken, FID);
		assertThat(deviceRepository.count()).isZero();
		unregister(myToken, FID);
	}

	@Test
	@DisplayName("다른 회원의 기기는 지워지지 않는다 (응답은 똑같이 204라서 존재 여부도 알 수 없다)")
	void 다른_회원_기기_삭제_불가() throws Exception {
		register(otherToken, FID, "ANDROID");
		unregister(myToken, FID);
		assertThat(deviceRepository.findInstallationIdsByMemberId(otherId)).containsExactly(FID);
	}

	@Test
	@DisplayName("입력값 오류는 400 INVALID_INPUT, 로그인하지 않으면 401")
	void 오류() throws Exception {
		mockMvc.perform(bearer(json(post("/api/v1/devices"), """
				{"installationId": " "}"""), myToken))
			.andExpect(status().isBadRequest())
			.andExpect(jsonPath("$.code").value("INVALID_INPUT"))
			.andExpect(jsonPath("$.errors[?(@.field == 'installationId')]").exists())
			.andExpect(jsonPath("$.errors[?(@.field == 'platform')]").exists());
		mockMvc.perform(bearer(json(post("/api/v1/devices"), """
				{"installationId": "%s", "platform": "ANDROID"}""".formatted("a".repeat(201))), myToken))
			.andExpect(status().isBadRequest());
		mockMvc.perform(bearer(json(post("/api/v1/devices"), """
				{"installationId": "a", "platform": "IOS"}"""), myToken))
			.andExpect(status().isBadRequest());

		mockMvc.perform(json(post("/api/v1/devices"), """
				{"installationId": "a", "platform": "ANDROID"}""")).andExpect(status().isUnauthorized());
		mockMvc.perform(delete("/api/v1/devices/a")).andExpect(status().isUnauthorized());
	}
}
