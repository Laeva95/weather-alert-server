package com.example.weatheralert.notification.sender;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.then;
import static org.mockito.Mockito.never;

import com.example.weatheralert.device.entity.DevicePlatform;
import com.example.weatheralert.device.repository.DeviceRepository;
import com.example.weatheralert.device.service.DeviceService;
import com.example.weatheralert.forecast.dto.DailyForecast;
import com.example.weatheralert.forecast.dto.PrecipitationType;
import com.example.weatheralert.forecast.dto.SkyCondition;
import com.example.weatheralert.forecast.service.ForecastService;
import com.example.weatheralert.member.service.MemberService;
import com.example.weatheralert.notification.dto.NotificationMessage;
import com.example.weatheralert.notification.entity.NotificationHistory;
import com.example.weatheralert.notification.push.PushClient;
import com.example.weatheralert.notification.push.PushClient.PushResult;
import com.example.weatheralert.notification.repository.NotificationHistoryRepository;
import com.example.weatheralert.notification.service.NotificationService;
import com.example.weatheralert.subscription.dto.SubscriptionCommand;
import com.example.weatheralert.subscription.entity.NotificationChannel;
import com.example.weatheralert.subscription.service.SubscriptionService;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.transaction.annotation.Transactional;

/** 앱 푸시 발송 규칙. FCM 대신 PushClient를 가짜로 바꾼다. */
@SpringBootTest
@ActiveProfiles("test")
@Transactional
class FcmNotificationSenderTest {

	@MockitoBean
	private PushClient pushClient;

	@MockitoBean
	private ForecastService forecastService;

	@Autowired
	private NotificationDispatcher dispatcher;

	@Autowired
	private NotificationService notificationService;

	@Autowired
	private SubscriptionService subscriptionService;

	@Autowired
	private NotificationHistoryRepository historyRepository;

	@Autowired
	private DeviceService deviceService;

	@Autowired
	private DeviceRepository deviceRepository;

	@Autowired
	private MemberService memberService;

	private Long me;
	private Long other;

	@BeforeEach
	void setUp() {
		me = memberService.signup("me@example.com", "password123", "나");
		other = memberService.signup("other@example.com", "password123", "남");
	}

	private NotificationMessage message() {
		return new NotificationMessage(me, "me@example.com", "나", "제목", "본문", 1L, LocalDate.of(2026, 12, 15));
	}

	@Test
	@DisplayName("내 모든 기기(ANDROID, WEB)에 보내고, 다른 회원의 기기에는 보내지 않는다")
	void 모든_기기에_발송() {
		deviceService.register(me, "phone", DevicePlatform.ANDROID);
		deviceService.register(me, "browser", DevicePlatform.WEB);
		deviceService.register(other, "others-phone", DevicePlatform.ANDROID);
		Map<String, String> data = Map.of("regionId", "1", "forecastDate", "2026-12-15");
		given(pushClient.send(List.of("phone", "browser"), "제목", "본문", data))
			.willReturn(new PushResult(2, List.of(), List.of()));

		assertThat(dispatcher.dispatch(NotificationChannel.PUSH, message())).isEqualTo(NotificationChannel.PUSH);

		then(pushClient).should().send(List.of("phone", "browser"), "제목", "본문", data);
	}

	@Test
	@DisplayName("한 대라도 성공하면 성공이고, 무효(UNREGISTERED) 기기만 삭제한다")
	void 일부_성공과_무효_기기_삭제() {
		deviceService.register(me, "phone", DevicePlatform.ANDROID);
		deviceService.register(me, "deleted-app", DevicePlatform.ANDROID);
		deviceService.register(me, "busy", DevicePlatform.ANDROID);
		given(pushClient.send(any(), any(), any(), any()))
			.willReturn(new PushResult(1, List.of("deleted-app"), List.of("UNAVAILABLE")));

		dispatcher.dispatch(NotificationChannel.PUSH, message());

		assertThat(deviceRepository.findInstallationIdsByMemberId(me)).containsExactly("phone", "busy");
	}

	@Test
	@DisplayName("모두 무효면 기기를 지우고 실패")
	void 모두_무효() {
		deviceService.register(me, "deleted-app", DevicePlatform.ANDROID);
		given(pushClient.send(any(), any(), any(), any()))
			.willReturn(new PushResult(0, List.of("deleted-app"), List.of()));

		assertThatThrownBy(() -> dispatcher.dispatch(NotificationChannel.PUSH, message()))
			.isInstanceOf(NotificationSendException.class).hasMessageContaining("더 이상 유효하지 않습니다");
		assertThat(deviceRepository.findInstallationIdsByMemberId(me)).isEmpty();
	}

	@Test
	@DisplayName("일시적 오류로 모두 실패하면 실패하되, 기기는 지우지 않는다")
	void 일시적_실패() {
		deviceService.register(me, "phone", DevicePlatform.ANDROID);
		given(pushClient.send(any(), any(), any(), any()))
			.willReturn(new PushResult(0, List.of(), List.of("UNAVAILABLE")));

		assertThatThrownBy(() -> dispatcher.dispatch(NotificationChannel.PUSH, message()))
			.isInstanceOf(NotificationSendException.class).hasMessageContaining("UNAVAILABLE");
		assertThat(deviceRepository.findInstallationIdsByMemberId(me)).containsExactly("phone");
	}

	@Test
	@DisplayName("등록된 기기가 없으면 FCM을 부르지 않고, PUSH 실패와 이유를 이력에 남긴다")
	void 기기_없음_이력() {
		LocalDate today = LocalDate.of(2026, 12, 10);
		given(forecastService.getDailyForecast(any(), any())).willReturn(new DailyForecast(1L, "서울특별시 종로구", today,
			today.atTime(5, 0), -2.0, 6.0, 70, PrecipitationType.RAIN, SkyCondition.CLOUDY, List.of()));
		Long id = subscriptionService.create(me, new SubscriptionCommand(1L, LocalTime.of(7, 0), 60, null, null,
			NotificationChannel.PUSH));

		NotificationService.TestSendResult result = notificationService.sendTest(me, id);

		assertThat(result.success()).isFalse();
		assertThat(historyRepository.findAll()).singleElement().satisfies((NotificationHistory history) -> {
			assertThat(history.getChannel()).isEqualTo(NotificationChannel.PUSH);
			assertThat(history.isSuccess()).isFalse();
			assertThat(history.getFailReason()).isEqualTo("푸시를 받을 기기가 없습니다. 앱에서 로그인하고 알림을 허용해 주세요.");
		});
		then(pushClient).should(never()).send(any(), any(), any(), any());
	}
}
