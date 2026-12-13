package com.example.weatheralert.notification.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.doCallRealMethod;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;

import com.example.weatheralert.device.entity.DevicePlatform;
import com.example.weatheralert.device.repository.DeviceRepository;
import com.example.weatheralert.device.service.DeviceService;
import com.example.weatheralert.forecast.dto.DailyForecast;
import com.example.weatheralert.forecast.dto.PrecipitationType;
import com.example.weatheralert.forecast.dto.SkyCondition;
import com.example.weatheralert.forecast.service.ForecastService;
import com.example.weatheralert.global.error.BusinessException;
import com.example.weatheralert.global.error.ErrorCode;
import com.example.weatheralert.member.repository.EmailVerificationTokenRepository;
import com.example.weatheralert.member.repository.MemberRepository;
import com.example.weatheralert.member.service.MemberService;
import com.example.weatheralert.notification.dto.NotificationMessage;
import com.example.weatheralert.notification.entity.NotificationHistory;
import com.example.weatheralert.notification.push.PushClient;
import com.example.weatheralert.notification.repository.NotificationHistoryRepository;
import com.example.weatheralert.notification.sender.LogNotificationSender;
import com.example.weatheralert.notification.service.NotificationService.RunResult;
import com.example.weatheralert.subscription.dto.SubscriptionCommand;
import com.example.weatheralert.subscription.entity.NotificationChannel;
import com.example.weatheralert.subscription.repository.SubscriptionRepository;
import com.example.weatheralert.subscription.service.SubscriptionService;
import com.example.weatheralert.support.MutableClock;
import com.example.weatheralert.region.repository.RegionRepository;
import com.example.weatheralert.subscription.entity.Subscription;
import org.springframework.transaction.support.TransactionTemplate;
import org.mockito.ArgumentCaptor;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Primary;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;

/**
 * 스케줄러 발송 흐름: 대상 선정, 중복 방지, 실패 격리.
 * 시각은 MutableClock으로 고정/변경하고, 기상청 대신 ForecastService를 목으로 바꾼다.
 *
 * <p>실제 서비스처럼 구독마다 따로 커밋되는지 확인하려고 테스트 전체를 @Transactional로 감싸지 않고,
 * 끝난 뒤 데이터를 직접 지운다.
 */
@SpringBootTest
@ActiveProfiles("test")
// 안쪽 static 설정 클래스는 @Nested 테스트에서 자동으로 잡히지 않으므로 명시적으로 Import
@Import(NotificationServiceTest.TestClockConfig.class)
class NotificationServiceTest {

	private static final LocalDate TODAY = LocalDate.of(2026, 12, 10);
	private static final long SEOUL = 1L;
	private static final long BUSAN = 3L;

	@TestConfiguration
	static class TestClockConfig {

		@Bean
		@Primary
		MutableClock testClock() {
			return new MutableClock(TODAY.atTime(7, 0));
		}
	}

	@Autowired
	private MutableClock clock;

	@Autowired
	private NotificationService notificationService;

	@Autowired
	private NotificationTargetService targetService;

	@Autowired
	private SubscriptionService subscriptionService;

	@Autowired
	private SubscriptionRepository subscriptionRepository;

	@Autowired
	private NotificationHistoryRepository historyRepository;

	@Autowired
	private MemberService memberService;

	@Autowired
	private MemberRepository memberRepository;

	@Autowired
	private TransactionTemplate tx;

	@Autowired
	private EmailVerificationTokenRepository tokenRepository;

	@Autowired
	private RegionRepository regionRepository;

	@MockitoBean
	private ForecastService forecastService;

	@Autowired
	private DeviceService deviceService;

	@Autowired
	private DeviceRepository deviceRepository;

	@MockitoBean
	private PushClient pushClient;

	/** 진짜 LogNotificationSender를 감싼 스파이: 평소엔 그대로 동작, 필요할 때만 실패하게 만든다 */
	@MockitoSpyBean
	private LogNotificationSender logSender;

	private Long me;

	@BeforeEach
	void setUp() {
		clock.set(TODAY.atTime(7, 0));
		me = memberService.signup("me@example.com", "password123", "나");
		// 기본 예보: 강수확률 70% (강수확률 60% 조건이면 발송)
		given(forecastService.getDailyForecast(anyLong(), any())).willAnswer(invocation ->
			forecast(invocation.getArgument(1), 70));
	}

	@AfterEach
	void cleanUp() {
		deviceRepository.deleteAll();
		historyRepository.deleteAll();
		subscriptionRepository.deleteAll();
		tokenRepository.deleteAll(); // 가입 이벤트로 발급된 인증 토큰
		memberRepository.deleteAll();
	}

	private static DailyForecast forecast(LocalDate date, int pop) {
		return new DailyForecast(SEOUL, "서울특별시 종로구", date, TODAY.atTime(5, 0), -2.0, 6.0, pop,
			PrecipitationType.RAIN, SkyCondition.CLOUDY, List.of());
	}

	private Long subscribe(Long memberId, long regionId, String time, int rainThreshold, NotificationChannel channel) {
		return subscriptionService.create(memberId, new SubscriptionCommand(regionId, LocalTime.parse(time),
			rainThreshold, null, null, channel));
	}

	private Long subscribe(String time) {
		return subscribe(me, SEOUL, time, 60, NotificationChannel.LOG);
	}

	private void verifyMyEmail() {
		tx.executeWithoutResult(status -> memberRepository.findById(me).orElseThrow().verifyEmail(TODAY.atTime(6, 0)));
	}

	private LocalDate lastSentDate(Long subscriptionId) {
		return subscriptionRepository.findById(subscriptionId).orElseThrow().getLastSentDate();
	}

	@Nested
	@DisplayName("대상 선정")
	class Selection {

		@Test
		@DisplayName("07:00 실행: 시각이 지났고 2시간 안이며 켜진 구독만 발송")
		void 대상() {
			Long due0630 = subscribe("06:30");
			Long due0700 = subscribe("07:00");
			Long notYet = subscribe("07:01");
			Long tooOld = subscribe("04:59");  // 2시간(05:00) 이전
			Long disabled = subscribe(me, BUSAN, "07:00", 60, NotificationChannel.LOG); // 같은 지역·시각은 중복 등록 불가
			subscriptionService.toggle(me, disabled);

			RunResult result = notificationService.sendDueNotifications();

			assertThat(result.total()).isEqualTo(2);
			assertThat(result.sent()).isEqualTo(2);
			assertThat(lastSentDate(due0630)).isEqualTo(TODAY);
			assertThat(lastSentDate(due0700)).isEqualTo(TODAY);
			assertThat(lastSentDate(notYet)).isNull();
			assertThat(lastSentDate(tooOld)).isNull();
			assertThat(lastSentDate(disabled)).isNull();
			assertThat(historyRepository.findAll()).hasSize(2).allMatch(NotificationHistory::isSuccess);
		}

		@Test
		@DisplayName("서버가 꺼져 있다 08:30에 켜져도 07:00 알림은 늦게라도 보낸다 (2시간 안)")
		void 놓친_알림() {
			Long id = subscribe("07:00");
			clock.set(TODAY.atTime(8, 30));

			assertThat(notificationService.sendDueNotifications().sent()).isEqualTo(1);
			assertThat(lastSentDate(id)).isEqualTo(TODAY);
		}

		@Test
		@DisplayName("자정 직후(00:30)에는 전날 23:30 알림을 오늘 몫으로 보내지 않는다")
		void 자정_경계() {
			subscribe("23:30");
			clock.set(TODAY.atTime(0, 30));

			assertThat(notificationService.sendDueNotifications().total()).isZero();
		}

		@Test
		@DisplayName("12시 전 알림은 오늘 예보, 12시 이후 알림은 내일 예보로 판정")
		void 판정_날짜() {
			subscribe("07:00");
			subscribe(me, BUSAN, "21:00", 60, NotificationChannel.LOG);
			clock.set(TODAY.atTime(21, 0));

			notificationService.sendDueNotifications();

			// 07:00 구독은 2시간이 지나 대상 아님 → 21:00 구독만 (내일 날짜로 조회)
			verify(forecastService).getDailyForecast(BUSAN, TODAY.plusDays(1));
			assertThat(historyRepository.findAll()).singleElement()
				.satisfies(h -> assertThat(h.getForecastDate()).isEqualTo(TODAY.plusDays(1)));
		}

		@Test
		@DisplayName("같은 격자 + 같은 날짜는 예보를 한 번만 조회")
		void 격자_묶기() {
			Long other = memberService.signup("other@example.com", "password123", "남");
			subscribe(me, SEOUL, "07:00", 60, NotificationChannel.LOG);
			subscribe(other, SEOUL, "06:50", 60, NotificationChannel.LOG);
			subscribe(me, BUSAN, "07:00", 60, NotificationChannel.LOG);

			RunResult result = notificationService.sendDueNotifications();

			assertThat(result.sent()).isEqualTo(3);
			assertThat(result.forecastCalls()).isEqualTo(2);
			assertThat(result.messages()).isEqualTo(2); // 나의 서울+부산 07:00은 한 통, 다른 회원은 따로
			verify(forecastService, times(1)).getDailyForecast(SEOUL, TODAY);
			verify(forecastService, times(1)).getDailyForecast(BUSAN, TODAY);
		}
	}

	@Nested
	@DisplayName("중복 방지")
	class Duplicate {

		@Test
		@DisplayName("같은 날 다시 실행해도 다시 보내지 않고, 다음 날에는 다시 보낸다")
		void 하루_한번() {
			subscribe("07:00");

			assertThat(notificationService.sendDueNotifications().sent()).isEqualTo(1);
			clock.set(TODAY.atTime(7, 1));
			assertThat(notificationService.sendDueNotifications().total()).isZero();

			clock.set(TODAY.plusDays(1).atTime(7, 0));
			assertThat(notificationService.sendDueNotifications().sent()).isEqualTo(1);
			assertThat(historyRepository.count()).isEqualTo(2);
		}

		@Test
		@DisplayName("조건이 맞지 않으면 보내지 않지만 '오늘 처리 완료'로 기록해 매분 다시 판정하지 않는다")
		void 조건_불일치() {
			Long id = subscribe(me, SEOUL, "07:00", 80, NotificationChannel.LOG); // 예보 70% < 80%

			RunResult result = notificationService.sendDueNotifications();

			assertThat(result.notMatched()).isEqualTo(1);
			assertThat(historyRepository.count()).isZero();
			assertThat(lastSentDate(id)).isEqualTo(TODAY);
			clock.set(TODAY.atTime(7, 1));
			assertThat(notificationService.sendDueNotifications().total()).isZero();
		}

		@Test
		@DisplayName("선점(claim)은 조건부 UPDATE라 같은 날 두 번째는 실패한다")
		void 선점() {
			Long id = subscribe("07:00");

			assertThat(targetService.claim(id, TODAY)).isTrue();
			assertThat(targetService.claim(id, TODAY)).isFalse();
			assertThat(targetService.claim(id, TODAY.plusDays(1))).isTrue();
		}
	}

	@Nested
	@DisplayName("푸시 data: 알림을 눌렀을 때 열 지역과 날짜")
	class PushData {

		@BeforeEach
		void registerDevice() {
			deviceService.register(me, "phone", DevicePlatform.ANDROID);
			given(pushClient.send(any(), any(), any(), any()))
				.willReturn(new PushClient.PushResult(1, List.of(), List.of()));
		}

		private void verifyPush(String titlePart, long regionId, LocalDate date) {
			ArgumentCaptor<String> title = ArgumentCaptor.forClass(String.class);
			verify(pushClient).send(eq(List.of("phone")), title.capture(), any(),
				eq(Map.of("regionId", String.valueOf(regionId), "forecastDate", date.toString())));
			assertThat(title.getValue()).contains(titlePart);
		}

		@Test
		@DisplayName("한 건: 그 알림의 지역과 예보 날짜 (12시 이후 알림은 내일)")
		void 한_건() {
			subscribe(me, BUSAN, "21:00", 60, NotificationChannel.PUSH);
			clock.set(TODAY.atTime(21, 0));

			assertThat(notificationService.sendDueNotifications().sent()).isEqualTo(1);

			verifyPush("부산광역시 중구", BUSAN, TODAY.plusDays(1));
		}

		@Test
		@DisplayName("묶음: 제목에 나오는 첫 번째 지역의 값")
		void 묶음() {
			subscribe(me, BUSAN, "07:00", 60, NotificationChannel.PUSH); // 먼저 등록한 부산이 제목에 나온다
			subscribe(me, SEOUL, "07:00", 60, NotificationChannel.PUSH);

			assertThat(notificationService.sendDueNotifications().messages()).isEqualTo(1);

			verifyPush("부산광역시 중구 외 1곳", BUSAN, TODAY);
		}

		@Test
		@DisplayName("테스트 발송에도 똑같이 들어간다")
		void 테스트_발송() {
			Long id = subscribe(me, BUSAN, "21:00", 60, NotificationChannel.PUSH);

			assertThat(notificationService.sendTest(me, id).success()).isTrue();

			verifyPush("[테스트]", BUSAN, TODAY.plusDays(1));
		}
	}

	@Nested
	@DisplayName("묶음 발송")
	class Bundle {

		private List<NotificationMessage> sentMessages(int expected) {
			ArgumentCaptor<NotificationMessage> captor = ArgumentCaptor.forClass(NotificationMessage.class);
			verify(logSender, times(expected)).send(captor.capture());
			return captor.getAllValues();
		}

		@Test
		@DisplayName("같은 회원·채널·시각이면 지역이 달라도 한 통으로, 이력은 구독마다 (묶음 2건)")
		void 지역_달라도_한통() {
			subscribe(me, SEOUL, "07:00", 60, NotificationChannel.LOG);
			subscribe(me, BUSAN, "07:00", 60, NotificationChannel.LOG);

			RunResult result = notificationService.sendDueNotifications();

			assertThat(result.sent()).isEqualTo(2);
			assertThat(result.messages()).isEqualTo(1);
			NotificationMessage message = sentMessages(1).getFirst();
			assertThat(message.title()).isEqualTo("[날씨 알림] 오늘(12/10 목) 서울특별시 종로구 외 1곳");
			assertThat(message.body())
				.startsWith("오늘(12/10 목) 날씨 알림 2곳입니다.")
				.contains("[서울특별시 종로구]\n• 강수확률 최대 70%", "[부산광역시 중구]\n• 강수확률 최대 70%");
			assertThat(historyRepository.findAll()).hasSize(2).allSatisfy(h -> {
				assertThat(h.isSuccess()).isTrue();
				assertThat(h.isBundled()).isTrue();
				assertThat(h.getMessage()).startsWith("[날씨 알림] 오늘(12/10 목) " + h.getRegionName());
			});
		}

		@Test
		@DisplayName("알림 시각이 다르면 따로 보낸다")
		void 시각_다르면_따로() {
			subscribe(me, SEOUL, "06:50", 60, NotificationChannel.LOG);
			subscribe(me, BUSAN, "07:00", 60, NotificationChannel.LOG);

			assertThat(notificationService.sendDueNotifications().messages()).isEqualTo(2);
			assertThat(sentMessages(2)).noneMatch(m -> m.title().contains("외"));
			assertThat(historyRepository.findAll()).noneMatch(NotificationHistory::isBundled);
		}

		@Test
		@DisplayName("채널이 다르면 따로 보낸다")
		void 채널_다르면_따로() {
			verifyMyEmail();
			subscribe(me, SEOUL, "07:00", 60, NotificationChannel.LOG);
			subscribe(me, BUSAN, "07:00", 60, NotificationChannel.EMAIL); // 메일 미설정 → LOG로 대체 발송

			assertThat(notificationService.sendDueNotifications().messages()).isEqualTo(2);
			sentMessages(2);
		}

		@Test
		@DisplayName("조건이 맞은 것만 묶는다: 하나만 맞으면 평소처럼 단독 메시지")
		void 맞은_것만() {
			subscribe(me, SEOUL, "07:00", 60, NotificationChannel.LOG);
			subscribe(me, BUSAN, "07:00", 80, NotificationChannel.LOG); // 70% < 80% → 불일치

			RunResult result = notificationService.sendDueNotifications();

			assertThat(result.sent()).isEqualTo(1);
			assertThat(result.notMatched()).isEqualTo(1);
			assertThat(sentMessages(1).getFirst().title()).isEqualTo("[날씨 알림] 오늘(12/10 목) 서울특별시 종로구");
		}

		@Test
		@DisplayName("묶음 발송이 실패하면 포함된 알림 모두 실패로 기록")
		void 묶음_실패() {
			subscribe(me, SEOUL, "07:00", 60, NotificationChannel.LOG);
			subscribe(me, BUSAN, "07:00", 60, NotificationChannel.LOG);
			doThrow(new IllegalStateException("SMTP 연결 실패")).when(logSender).send(any(NotificationMessage.class));

			RunResult result = notificationService.sendDueNotifications();

			assertThat(result.failed()).isEqualTo(2);
			assertThat(result.messages()).isZero();
			assertThat(historyRepository.findAll()).hasSize(2).allSatisfy(h -> {
				assertThat(h.isSuccess()).isFalse();
				assertThat(h.getFailReason()).contains("SMTP 연결 실패");
			});
		}
	}

	@Nested
	@DisplayName("실패 격리")
	class Failure {

		@Test
		@DisplayName("한 건 발송이 실패해도 나머지는 발송되고, 실패는 이력에 이유와 함께 남는다")
		void 발송_실패() {
			subscribe("06:50");
			subscribe("07:00");
			// 첫 번째 발송만 실패, 두 번째부터는 진짜 동작
			doThrow(new IllegalStateException("SMTP 연결 실패")).doCallRealMethod()
				.when(logSender).send(any(NotificationMessage.class));

			RunResult result = notificationService.sendDueNotifications();

			assertThat(result.failed()).isEqualTo(1);
			assertThat(result.sent()).isEqualTo(1);
			assertThat(historyRepository.findAll())
				.anySatisfy(h -> {
					assertThat(h.isSuccess()).isFalse();
					assertThat(h.getFailReason()).contains("SMTP 연결 실패");
				})
				.anySatisfy(h -> assertThat(h.isSuccess()).isTrue());
		}

		@Test
		@DisplayName("예보 조회가 실패한 지역은 처리 표시를 하지 않아 다음 실행에서 재시도, 다른 지역은 정상 발송")
		void 예보_실패() {
			Long seoul = subscribe(me, SEOUL, "07:00", 60, NotificationChannel.LOG);
			Long busan = subscribe(me, BUSAN, "07:00", 60, NotificationChannel.LOG);
			given(forecastService.getDailyForecast(eq(SEOUL), any()))
				.willThrow(new BusinessException(ErrorCode.WEATHER_API_UNAVAILABLE));

			RunResult first = notificationService.sendDueNotifications();
			assertThat(first.forecastFailed()).isEqualTo(1);
			assertThat(first.sent()).isEqualTo(1);
			assertThat(lastSentDate(seoul)).isNull();
			assertThat(lastSentDate(busan)).isEqualTo(TODAY);

			// 1분 뒤 기상청 복구 → 서울만 다시 대상
			given(forecastService.getDailyForecast(eq(SEOUL), any())).willReturn(forecast(TODAY, 70));
			clock.set(TODAY.atTime(7, 1));
			RunResult second = notificationService.sendDueNotifications();
			assertThat(second.total()).isEqualTo(1);
			assertThat(second.sent()).isEqualTo(1);
		}

		@Test
		@DisplayName("예보가 늦게 보낼 수 있는 시간(2시간) 내내 실패하면 마지막 실행에서 포기하고 실패 이력을 남긴다")
		void 예보_계속_실패_포기() {
			Long seoul = subscribe("07:00");
			given(forecastService.getDailyForecast(anyLong(), any()))
				.willThrow(new BusinessException(ErrorCode.WEATHER_API_UNAVAILABLE));

			// 08:59: 아직 다음 실행(09:00)에서 다시 시도할 수 있으므로 기록하지 않는다
			// (대상 범위는 양 끝을 포함: 정각 09:00:00 실행의 범위는 07:00:00~09:00:00)
			clock.set(TODAY.atTime(8, 59));
			notificationService.sendDueNotifications();
			assertThat(historyRepository.count()).isZero();
			assertThat(lastSentDate(seoul)).isNull();

			// 09:00: 다음 실행(09:01)부터는 대상에서 빠진다 → 마지막 기회에서 포기
			clock.set(TODAY.atTime(9, 0));
			RunResult last = notificationService.sendDueNotifications();
			assertThat(last.forecastFailed()).isEqualTo(1);
			assertThat(lastSentDate(seoul)).isEqualTo(TODAY);
			assertThat(historyRepository.findAll()).singleElement().satisfies(history -> {
				assertThat(history.getSubscriptionId()).isEqualTo(seoul);
				assertThat(history.isSuccess()).isFalse();
				assertThat(history.getFailReason()).isEqualTo(NotificationService.FORECAST_FAILED_REASON);
			});

			// 09:01: 대상 범위 밖 + 오늘 처리 완료 (이력도 한 번만)
			clock.set(TODAY.atTime(9, 1));
			assertThat(notificationService.sendDueNotifications().total()).isZero();
			assertThat(historyRepository.count()).isEqualTo(1);
		}

		@Test
		@DisplayName("실제 스케줄러처럼 정각보다 조금 늦게 실행되면 08:59 실행이 마지막 기회 (09:00 실행의 범위에서 07:00이 빠지므로)")
		void 예보_계속_실패_포기_밀리초() {
			Long seoul = subscribe("07:00");
			given(forecastService.getDailyForecast(anyLong(), any()))
				.willThrow(new BusinessException(ErrorCode.WEATHER_API_UNAVAILABLE));

			clock.set(TODAY.atTime(8, 59, 0, 5_000_000)); // 08:59:00.005
			notificationService.sendDueNotifications();
			assertThat(lastSentDate(seoul)).isEqualTo(TODAY);
			assertThat(historyRepository.count()).isEqualTo(1);
		}

		@Test
		@DisplayName("자정 직전(23:59) 실행은 오늘 알림의 마지막 기회: 예보 실패면 바로 실패 이력")
		void 자정_직전_포기() {
			Long late = subscribe("23:30");
			given(forecastService.getDailyForecast(anyLong(), any()))
				.willThrow(new BusinessException(ErrorCode.WEATHER_API_UNAVAILABLE));

			clock.set(TODAY.atTime(23, 58));
			notificationService.sendDueNotifications();
			assertThat(historyRepository.count()).isZero();

			clock.set(TODAY.atTime(23, 59));
			notificationService.sendDueNotifications();
			assertThat(lastSentDate(late)).isEqualTo(TODAY);
			assertThat(historyRepository.count()).isEqualTo(1);
		}
	}

	@Test
	@DisplayName("EMAIL 구독인데 메일이 설정되지 않았으면 LOG로 대체 발송하고 이력에는 LOG로 기록")
	void 이메일_미설정_대체() {
		verifyMyEmail();
		subscribe(me, SEOUL, "07:00", 60, NotificationChannel.EMAIL);

		notificationService.sendDueNotifications();

		assertThat(historyRepository.findAll()).singleElement()
			.satisfies(h -> assertThat(h.getChannel()).isEqualTo(NotificationChannel.LOG));
	}

	@Test
	@DisplayName("인증 전에 만들어진 EMAIL 구독은 보내지 않고 '이메일 미인증' 실패로 기록 (기능 추가 전 데이터)")
	void EMAIL_미인증_구독() {
		// 서비스 검증을 거치지 않고 저장 = 인증 기능이 생기기 전에 만들어진 데이터
		tx.executeWithoutResult(status -> subscriptionRepository.save(Subscription.create(
			memberRepository.findById(me).orElseThrow(), regionRepository.findById(SEOUL).orElseThrow(),
			LocalTime.of(7, 0), 60, null, null, NotificationChannel.EMAIL, TODAY.atTime(6, 0))));

		RunResult result = notificationService.sendDueNotifications();

		assertThat(result.failed()).isEqualTo(1);
		assertThat(historyRepository.findAll()).singleElement().satisfies(h -> {
			assertThat(h.isSuccess()).isFalse();
			assertThat(h.getFailReason()).startsWith("이메일 미인증");
		});
	}

	@Test
	@DisplayName("테스트 발송: 조건이 안 맞아도 [테스트]로 보내고, 오늘 처리 기록은 건드리지 않는다")
	void 테스트_발송() {
		Long id = subscribe(me, SEOUL, "21:00", 90, NotificationChannel.LOG); // 70% < 90% → 불일치

		NotificationService.TestSendResult result = notificationService.sendTest(me, id);

		assertThat(result.matched()).isFalse();
		assertThat(result.success()).isTrue();
		assertThat(lastSentDate(id)).isNull();
		assertThat(historyRepository.findAll()).singleElement().satisfies(h -> {
			assertThat(h.isTest()).isTrue();
			assertThat(h.getMessage()).startsWith("[테스트] [날씨 알림] 내일(12/11 금)").contains("조건에 맞지 않아");
		});
	}
}
