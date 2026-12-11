package com.example.weatheralert.subscription.service;

import static org.assertj.core.api.Assertions.assertThat;

import com.example.weatheralert.member.repository.EmailVerificationTokenRepository;
import com.example.weatheralert.member.repository.MemberRepository;
import com.example.weatheralert.member.service.MemberService;
import com.example.weatheralert.subscription.dto.SubscriptionCommand;
import com.example.weatheralert.subscription.entity.NotificationChannel;
import com.example.weatheralert.subscription.repository.SubscriptionRepository;
import com.example.weatheralert.support.ConcurrentRunner;
import com.example.weatheralert.support.ConcurrentRunner.Outcome;
import java.time.LocalTime;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.RepeatedTest;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;

/**
 * 같은 알림을 동시에 등록/수정하는 경우 (버튼 두 번 클릭, 앱 두 번 탭).
 * 요청마다 실제 트랜잭션이 따로 돌아야 하므로 @Transactional 없이 실행하고 끝나고 지운다.
 */
@SpringBootTest
@ActiveProfiles("test")
class SubscriptionConcurrencyTest {

	private static final int THREADS = 8;
	private static final long SEOUL = 1L;
	private static final long BUSAN = 3L;

	@Autowired
	private SubscriptionService subscriptionService;

	@Autowired
	private SubscriptionRepository subscriptionRepository;

	@Autowired
	private MemberService memberService;

	@Autowired
	private MemberRepository memberRepository;

	@Autowired
	private EmailVerificationTokenRepository emailVerificationTokenRepository;

	private Long memberId;

	@BeforeEach
	void setUp() {
		memberId = memberService.signup("sub-race@example.com", "password123", "동시");
	}

	@AfterEach
	void cleanUp() {
		subscriptionRepository.deleteAll();
		emailVerificationTokenRepository.deleteAll();
		memberRepository.deleteAll();
	}

	private static SubscriptionCommand command(long regionId, LocalTime time) {
		return new SubscriptionCommand(regionId, time, null, 0, null, NotificationChannel.LOG);
	}

	@RepeatedTest(3)
	@DisplayName("같은 알림을 동시에 등록해도 하나만 저장되고, 나머지는 409(기존 알림 id 포함)")
	void 동시_등록() throws Exception {
		Outcome outcome = ConcurrentRunner.run(THREADS,
			() -> subscriptionService.create(memberId, command(SEOUL, LocalTime.of(7, 0))));

		assertThat(outcome.successCount()).isEqualTo(1);
		assertThat(subscriptionRepository.count()).isEqualTo(1);
		Long savedId = subscriptionRepository.findAll().getFirst().getId();
		assertThat(outcome.failures()).hasSize(THREADS - 1).allSatisfy(failure -> {
			assertThat(failure).isInstanceOf(DuplicateSubscriptionException.class);
			assertThat(((DuplicateSubscriptionException) failure).getExistingSubscriptionId()).isEqualTo(savedId);
		});
	}

	@RepeatedTest(3)
	@DisplayName("서로 다른 알림 둘을 동시에 같은 지역·시각으로 수정해도 하나만 바뀐다")
	void 동시_수정() throws Exception {
		Long seoul = subscriptionService.create(memberId, command(SEOUL, LocalTime.of(7, 0)));
		Long busan = subscriptionService.create(memberId, command(BUSAN, LocalTime.of(8, 0)));
		SubscriptionCommand sameTarget = command(SEOUL, LocalTime.of(9, 0));

		AtomicInteger next = new AtomicInteger();
		Long[] ids = {seoul, busan};
		Outcome outcome = ConcurrentRunner.run(2, () -> {
			subscriptionService.update(memberId, ids[next.getAndIncrement()], sameTarget);
			return null;
		});

		assertThat(outcome.successCount()).isEqualTo(1);
		assertThat(outcome.failures()).singleElement().isInstanceOf(DuplicateSubscriptionException.class);
		assertThat(subscriptionRepository.findAll())
			.filteredOn(s -> s.getNotifyTime().equals(LocalTime.of(9, 0)))
			.hasSize(1);
	}
}
