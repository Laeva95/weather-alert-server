package com.example.weatheralert.subscription.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.example.weatheralert.global.error.BusinessException;
import com.example.weatheralert.global.error.ErrorCode;
import com.example.weatheralert.member.repository.MemberRepository;
import com.example.weatheralert.member.service.MemberService;
import com.example.weatheralert.subscription.dto.SubscriptionCommand;
import com.example.weatheralert.subscription.dto.SubscriptionResponse;
import com.example.weatheralert.subscription.entity.NotificationChannel;
import com.example.weatheralert.subscription.entity.Subscription;
import com.example.weatheralert.subscription.repository.SubscriptionRepository;
import jakarta.persistence.EntityManager;
import jakarta.persistence.EntityManagerFactory;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.List;
import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
import org.hibernate.SessionFactory;
import org.hibernate.stat.Statistics;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Transactional;

/** 구독 서비스: 도메인 규칙, 본인 구독만 접근(권한), N+1 쿼리 수 */
@SpringBootTest
@ActiveProfiles("test")
@Transactional
class SubscriptionServiceTest {

	// data.sql 지역 id
	private static final long SEOUL = 1L;
	private static final long BUSAN = 3L;
	private static final long JEJU = 10L;

	@Autowired
	private SubscriptionService subscriptionService;

	@Autowired
	private SubscriptionRepository subscriptionRepository;

	@Autowired
	private MemberService memberService;

	@Autowired
	private MemberRepository memberRepository;

	@Autowired
	private EntityManager em;

	@Autowired
	private EntityManagerFactory emf;

	private Long me;
	private Long other;

	@BeforeEach
	void setUp() {
		me = memberService.signup("me@example.com", "password123", "나");
		other = memberService.signup("other@example.com", "password123", "남");
		// EMAIL 채널을 쓰는 테스트가 있으므로 나는 이메일 인증을 마친 상태로 시작
		memberRepository.findById(me).orElseThrow().verifyEmail(LocalDateTime.now());
	}

	private static SubscriptionCommand command(long regionId, String time, Integer rain, Integer minBelow,
		Integer maxAbove, NotificationChannel channel) {
		return new SubscriptionCommand(regionId, LocalTime.parse(time), rain, minBelow, maxAbove, channel);
	}

	private static SubscriptionCommand rainOnly(long regionId) {
		return command(regionId, "07:00", 60, null, null, NotificationChannel.LOG);
	}

	private static void assertErrorCode(ThrowingCallable call, ErrorCode expected) {
		assertThatThrownBy(call).isInstanceOfSatisfying(BusinessException.class,
			e -> assertThat(e.getErrorCode()).isEqualTo(expected));
	}

	@Nested
	@DisplayName("등록과 도메인 규칙")
	class Create {

		@Test
		@DisplayName("등록하면 켜진 상태로 저장되고 조회할 수 있다")
		void 등록() {
			Long id = subscriptionService.create(me, command(SEOUL, "07:30", 60, 0, null, NotificationChannel.EMAIL));

			SubscriptionResponse s = subscriptionService.getMySubscription(me, id);
			assertThat(s.regionName()).isEqualTo("서울특별시 종로구");
			assertThat(s.notifyTime()).isEqualTo(LocalTime.of(7, 30));
			assertThat(s.rainProbabilityThreshold()).isEqualTo(60);
			assertThat(s.minTempBelow()).isZero();
			assertThat(s.maxTempAbove()).isNull();
			assertThat(s.channel()).isEqualTo(NotificationChannel.EMAIL);
			assertThat(s.enabled()).isTrue();
			assertThat(s.conditionTexts()).containsExactly("강수확률 60% 이상", "최저기온 0℃ 이하");
		}

		@Test
		@DisplayName("알림 시각은 분 단위로 자른다 (스케줄러가 분 단위로 동작)")
		void 시각_분단위() {
			Long id = subscriptionService.create(me, command(SEOUL, "07:30:45", 60, null, null, NotificationChannel.LOG));
			assertThat(subscriptionService.getMySubscription(me, id).notifyTime()).isEqualTo(LocalTime.of(7, 30));
		}

		@Test
		@DisplayName("조건이 하나도 없으면 SUBSCRIPTION_CONDITION_REQUIRED (폼 검증을 우회해도 막힌다)")
		void 조건_없음() {
			assertErrorCode(() -> subscriptionService.create(me,
				command(SEOUL, "07:00", null, null, null, NotificationChannel.LOG)),
				ErrorCode.SUBSCRIPTION_CONDITION_REQUIRED);
			assertThat(subscriptionRepository.count()).isZero();
		}

		@Test
		@DisplayName("PUSH 채널도 선택할 수 있고, 중복 검사는 채널별로 똑같이 적용된다")
		void PUSH_채널() {
			subscriptionService.create(me, command(SEOUL, "07:00", 60, null, null, NotificationChannel.LOG));
			subscriptionService.create(me, command(SEOUL, "07:00", 60, null, null, NotificationChannel.PUSH));

			assertErrorCode(() -> subscriptionService.create(me,
				command(SEOUL, "07:00", 30, null, null, NotificationChannel.PUSH)),
				ErrorCode.DUPLICATE_SUBSCRIPTION);
		}

		@Test
		@DisplayName("이메일 미인증 회원은 EMAIL 채널로 등록/수정할 수 없다 (EMAIL_NOT_VERIFIED)")
		void EMAIL_미인증() {
			assertErrorCode(() -> subscriptionService.create(other,
				command(SEOUL, "07:00", 60, null, null, NotificationChannel.EMAIL)), ErrorCode.EMAIL_NOT_VERIFIED);

			Long id = subscriptionService.create(other, rainOnly(SEOUL));
			assertErrorCode(() -> subscriptionService.update(other, id,
				command(SEOUL, "07:00", 60, null, null, NotificationChannel.EMAIL)), ErrorCode.EMAIL_NOT_VERIFIED);
		}

		@Test
		@DisplayName("없는 지역이면 REGION_NOT_FOUND")
		void 없는_지역() {
			assertErrorCode(() -> subscriptionService.create(me, rainOnly(999L)), ErrorCode.REGION_NOT_FOUND);
		}

		@Test
		@DisplayName("같은 지역·시각·채널은 중복 등록 불가 (꺼 둔 것 포함), 기존 알림 id를 알려 준다")
		void 중복_등록() {
			Long existing = subscriptionService.create(me, rainOnly(SEOUL));
			subscriptionService.toggle(me, existing); // 꺼 둬도 중복

			assertThatThrownBy(() -> subscriptionService.create(me,
				command(SEOUL, "07:00:30", null, 0, null, NotificationChannel.LOG)))
				.isInstanceOfSatisfying(DuplicateSubscriptionException.class, e -> {
					assertThat(e.getErrorCode()).isEqualTo(ErrorCode.DUPLICATE_SUBSCRIPTION);
					assertThat(e.getExistingSubscriptionId()).isEqualTo(existing);
				});

			// 지역, 시각, 채널 중 하나라도 다르면 가능. 다른 회원도 가능
			subscriptionService.create(me, rainOnly(BUSAN));
			subscriptionService.create(me, command(SEOUL, "07:01", 60, null, null, NotificationChannel.LOG));
			subscriptionService.create(me, command(SEOUL, "07:00", 60, null, null, NotificationChannel.EMAIL));
			subscriptionService.create(other, rainOnly(SEOUL));
		}

		@Test
		@DisplayName("수정으로 다른 알림과 겹치게 만들 수 없다. 자기 자신은 그대로 저장 가능")
		void 수정_중복() {
			subscriptionService.create(me, rainOnly(SEOUL));
			Long busan = subscriptionService.create(me, rainOnly(BUSAN));

			subscriptionService.update(me, busan, command(BUSAN, "07:00", 30, null, null, NotificationChannel.LOG));
			assertErrorCode(() -> subscriptionService.update(me, busan, rainOnly(SEOUL)),
				ErrorCode.DUPLICATE_SUBSCRIPTION);
		}
	}

	@Nested
	@DisplayName("수정 / 토글 / 삭제")
	class Modify {

		@Test
		@DisplayName("수정: save() 호출 없이 변경 감지로 반영된다")
		void 수정() {
			Long id = subscriptionService.create(me, rainOnly(SEOUL));

			subscriptionService.update(me, id, command(BUSAN, "21:00", null, null, 30, NotificationChannel.EMAIL));
			em.flush();
			em.clear(); // 1차 캐시를 비우고 DB에서 다시 읽어 확인

			SubscriptionResponse s = subscriptionService.getMySubscription(me, id);
			assertThat(s.regionName()).isEqualTo("부산광역시 중구");
			assertThat(s.notifyTime()).isEqualTo(LocalTime.of(21, 0));
			assertThat(s.rainProbabilityThreshold()).isNull();
			assertThat(s.maxTempAbove()).isEqualTo(30);
			assertThat(s.channel()).isEqualTo(NotificationChannel.EMAIL);
		}

		@Test
		@DisplayName("수정할 때도 조건을 모두 비우면 거부되고 기존 값이 유지된다")
		void 수정_조건없음() {
			Long id = subscriptionService.create(me, rainOnly(SEOUL));

			assertErrorCode(() -> subscriptionService.update(me, id,
				command(SEOUL, "08:00", null, null, null, NotificationChannel.LOG)),
				ErrorCode.SUBSCRIPTION_CONDITION_REQUIRED);
			assertThat(subscriptionService.getMySubscription(me, id).rainProbabilityThreshold()).isEqualTo(60);
		}

		@Test
		@DisplayName("토글: 켜짐 → 꺼짐 → 켜짐")
		void 토글() {
			Long id = subscriptionService.create(me, rainOnly(SEOUL));

			assertThat(subscriptionService.toggle(me, id)).isFalse();
			assertThat(subscriptionService.toggle(me, id)).isTrue();
		}

		@Test
		@DisplayName("삭제")
		void 삭제() {
			Long id = subscriptionService.create(me, rainOnly(SEOUL));

			subscriptionService.delete(me, id);
			assertThat(subscriptionRepository.findById(id)).isEmpty();
		}
	}

	@Nested
	@DisplayName("권한: 다른 회원의 구독")
	class Ownership {

		@Test
		@DisplayName("목록에는 내 구독만, 알림 시각 순으로")
		void 목록_본인만() {
			subscriptionService.create(me, command(BUSAN, "21:00", 60, null, null, NotificationChannel.LOG));
			subscriptionService.create(me, command(SEOUL, "07:00", 60, null, null, NotificationChannel.LOG));
			subscriptionService.create(other, rainOnly(JEJU));

			assertThat(subscriptionService.findMySubscriptions(me))
				.extracting(SubscriptionResponse::regionName)
				.containsExactly("서울특별시 종로구", "부산광역시 중구");
		}

		@Test
		@DisplayName("다른 회원의 구독은 조회/수정/토글/삭제 모두 404(SUBSCRIPTION_NOT_FOUND), 데이터는 그대로")
		void 다른_회원_구독() {
			Long othersId = subscriptionService.create(other, rainOnly(JEJU));

			assertErrorCode(() -> subscriptionService.getMySubscription(me, othersId), ErrorCode.SUBSCRIPTION_NOT_FOUND);
			assertErrorCode(() -> subscriptionService.update(me, othersId, rainOnly(SEOUL)), ErrorCode.SUBSCRIPTION_NOT_FOUND);
			assertErrorCode(() -> subscriptionService.toggle(me, othersId), ErrorCode.SUBSCRIPTION_NOT_FOUND);
			assertErrorCode(() -> subscriptionService.delete(me, othersId), ErrorCode.SUBSCRIPTION_NOT_FOUND);

			SubscriptionResponse untouched = subscriptionService.getMySubscription(other, othersId);
			assertThat(untouched.regionName()).isEqualTo("제주특별자치도 제주시");
			assertThat(untouched.enabled()).isTrue();
		}

		@Test
		@DisplayName("없는 구독 id도 같은 404 (다른 사람 것인지 없는 것인지 구분할 수 없게)")
		void 없는_구독() {
			assertErrorCode(() -> subscriptionService.getMySubscription(me, 999_999L), ErrorCode.SUBSCRIPTION_NOT_FOUND);
		}
	}

	@Nested
	@DisplayName("N+1 쿼리")
	class NPlusOne {

		private Statistics statistics;

		@BeforeEach
		void createThreeSubscriptionsInDifferentRegions() {
			subscriptionService.create(me, rainOnly(SEOUL));
			subscriptionService.create(me, rainOnly(BUSAN));
			subscriptionService.create(me, rainOnly(JEJU));
			em.flush();
			em.clear(); // 영속성 컨텍스트를 비워서 지역을 DB에서 새로 읽게 한다

			statistics = emf.unwrap(SessionFactory.class).getStatistics();
			statistics.setStatisticsEnabled(true);
			statistics.clear();
		}

		@Test
		@DisplayName("내 구독 목록: 지역 이름까지 쿼리 1번 (fetch join)")
		void fetch_join_쿼리_1번() {
			try {
				List<SubscriptionResponse> list = subscriptionService.findMySubscriptions(me);

				assertThat(list).hasSize(3).allSatisfy(s -> assertThat(s.regionName()).isNotBlank());
				assertThat(statistics.getPrepareStatementCount()).isEqualTo(1);
			} finally {
				statistics.setStatisticsEnabled(false);
			}
		}

		@Test
		@DisplayName("비교: fetch join 없이 조회하면 구독 1번 + 지역 N번 (N+1)")
		void fetch_join_없으면_N_플러스_1() {
			try {
				List<Subscription> list = em.createQuery(
						"select s from Subscription s where s.member.id = :memberId", Subscription.class)
					.setParameter("memberId", me)
					.getResultList();
				list.forEach(s -> s.getRegion().getFullName()); // LAZY 프록시 초기화 → 지역마다 SELECT

				assertThat(statistics.getPrepareStatementCount()).isEqualTo(1 + 3);
			} finally {
				statistics.setStatisticsEnabled(false);
			}
		}
	}
}
