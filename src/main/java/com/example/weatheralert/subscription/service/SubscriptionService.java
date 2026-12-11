package com.example.weatheralert.subscription.service;

import com.example.weatheralert.global.error.BusinessException;
import com.example.weatheralert.global.error.ErrorCode;
import com.example.weatheralert.member.entity.Member;
import com.example.weatheralert.member.repository.MemberRepository;
import com.example.weatheralert.region.entity.Region;
import com.example.weatheralert.region.service.RegionService;
import com.example.weatheralert.subscription.dto.SubscriptionCommand;
import com.example.weatheralert.subscription.dto.SubscriptionResponse;
import com.example.weatheralert.subscription.entity.NotificationChannel;
import com.example.weatheralert.subscription.entity.Subscription;
import com.example.weatheralert.subscription.repository.SubscriptionRepository;
import java.time.Clock;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.temporal.ChronoUnit;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 알림 구독 CRUD. 모든 메서드는 memberId(로그인한 회원)를 받아 "본인 구독"만 다룬다.
 * 다른 회원의 구독 id로 접근하면 존재 여부를 알려주지 않도록 403이 아니라 404(SUBSCRIPTION_NOT_FOUND).
 */
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class SubscriptionService {

	private final SubscriptionRepository subscriptionRepository;
	private final MemberRepository memberRepository;
	private final RegionService regionService;
	private final Clock clock;

	public List<SubscriptionResponse> findMySubscriptions(Long memberId) {
		return subscriptionRepository.findAllWithRegionByMemberId(memberId).stream()
			.map(SubscriptionResponse::from)
			.toList();
	}

	public SubscriptionResponse getMySubscription(Long memberId, Long subscriptionId) {
		return SubscriptionResponse.from(findOwned(memberId, subscriptionId));
	}

	@Transactional
	public Long create(Long memberId, SubscriptionCommand command) {
		// getReferenceById: SELECT 없이 id만 가진 프록시. FK(member_id)만 필요하므로 회원을 조회할 필요가 없다.
		Member member = memberRepository.getReferenceById(memberId);
		checkEmailChannelAllowed(member, command);
		checkDuplicate(memberId, command, null);
		Region region = regionService.getRegion(command.regionId());
		Subscription subscription = Subscription.create(member, region, command.notifyTime(),
			command.rainProbabilityThreshold(), command.minTempBelow(), command.maxTempAbove(),
			command.channel(), LocalDateTime.now(clock));
		return subscriptionRepository.save(subscription).getId();
	}

	@Transactional
	public void update(Long memberId, Long subscriptionId, SubscriptionCommand command) {
		Subscription subscription = findOwned(memberId, subscriptionId);
		checkEmailChannelAllowed(subscription.getMember(), command);
		checkDuplicate(memberId, command, subscriptionId);
		Region region = subscription.getRegion().getId().equals(command.regionId())
			? subscription.getRegion()
			: regionService.getRegion(command.regionId());
		// 변경 감지(dirty checking): 엔티티 값만 바꾸면 트랜잭션 커밋 시 UPDATE가 나간다. save() 불필요.
		subscription.update(region, command.notifyTime(), command.rainProbabilityThreshold(),
			command.minTempBelow(), command.maxTempAbove(), command.channel());
	}

	/** 켜기/끄기 전환. 바뀐 상태(true = 켜짐)를 돌려준다. */
	@Transactional
	public boolean toggle(Long memberId, Long subscriptionId) {
		Subscription subscription = findOwned(memberId, subscriptionId);
		subscription.toggle();
		return subscription.isEnabled();
	}

	/** 켜기/끄기를 원하는 상태로 지정 (API용. 웹 화면은 toggle) */
	@Transactional
	public void changeEnabled(Long memberId, Long subscriptionId, boolean enabled) {
		findOwned(memberId, subscriptionId).changeEnabled(enabled);
	}

	@Transactional
	public void delete(Long memberId, Long subscriptionId) {
		subscriptionRepository.delete(findOwned(memberId, subscriptionId));
	}

	/**
	 * EMAIL 채널은 이메일 인증을 마친 회원만 선택할 수 있다.
	 * (인증하지 않은 주소 = 남의 주소일 수도 있으므로, 원하지 않는 사람에게 매일 메일이 가는 것을 막는다)
	 */
	private static void checkEmailChannelAllowed(Member member, SubscriptionCommand command) {
		if (command.channel() == NotificationChannel.EMAIL && !member.isEmailVerified()) {
			throw new BusinessException(ErrorCode.EMAIL_NOT_VERIFIED);
		}
	}

	/**
	 * 같은 지역·시각·채널의 알림이 이미 있으면 거부한다 (같은 메시지가 두 번 가는 것을 처음부터 막기).
	 * 조건은 한 알림에 여러 개 넣을 수 있으므로 기존 알림에 조건을 추가하면 된다.
	 */
	private void checkDuplicate(Long memberId, SubscriptionCommand command, Long excludeId) {
		if (command.notifyTime() == null || command.regionId() == null) {
			return; // 다른 검증에서 걸린다
		}
		LocalTime notifyTime = command.notifyTime().truncatedTo(ChronoUnit.MINUTES); // 저장 규칙과 같게
		subscriptionRepository.findDuplicateIds(memberId, command.regionId(), notifyTime, command.channel(), excludeId)
			.stream().findFirst()
			.ifPresent(existingId -> {
				throw new DuplicateSubscriptionException(existingId);
			});
	}

	private Subscription findOwned(Long memberId, Long subscriptionId) {
		return subscriptionRepository.findWithRegionByIdAndMemberId(subscriptionId, memberId)
			.orElseThrow(() -> new BusinessException(ErrorCode.SUBSCRIPTION_NOT_FOUND,
				ErrorCode.SUBSCRIPTION_NOT_FOUND.getMessage()));
	}
}
