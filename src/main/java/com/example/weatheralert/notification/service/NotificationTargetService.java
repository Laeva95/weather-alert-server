package com.example.weatheralert.notification.service;

import com.example.weatheralert.global.error.BusinessException;
import com.example.weatheralert.global.error.ErrorCode;
import com.example.weatheralert.notification.dto.DueTarget;
import com.example.weatheralert.subscription.repository.SubscriptionRepository;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 발송 대상 조회와 "오늘 처리" 선점. 짧은 DB 작업만 트랜잭션으로 묶는다.
 *
 * <p>NotificationService 안의 메서드에 @Transactional을 붙여 자기 자신을 호출하면 프록시를 거치지 않아
 * 트랜잭션이 적용되지 않는다(self-invocation). 그래서 트랜잭션이 필요한 부분을 별도 빈으로 분리했다.
 */
@Service
@RequiredArgsConstructor
public class NotificationTargetService {

	private final SubscriptionRepository subscriptionRepository;

	@Transactional(readOnly = true)
	public List<DueTarget> findDueTargets(LocalTime from, LocalTime to, LocalDate today) {
		return subscriptionRepository.findDue(from, to, today).stream()
			.map(s -> DueTarget.from(s, today))
			.toList();
	}

	/** 테스트 발송용: 본인 구독 1건 (켜짐/꺼짐, 오늘 처리 여부와 무관) */
	@Transactional(readOnly = true)
	public DueTarget findMyTarget(Long memberId, Long subscriptionId, LocalDate today) {
		return subscriptionRepository.findWithRegionByIdAndMemberId(subscriptionId, memberId)
			.map(s -> DueTarget.from(s, today))
			.orElseThrow(() -> new BusinessException(ErrorCode.SUBSCRIPTION_NOT_FOUND));
	}

	/** 오늘 처리 권리를 얻었으면 true. 이미 처리됐으면(다른 실행이 먼저 가져감) false */
	@Transactional
	public boolean claim(Long subscriptionId, LocalDate today) {
		return subscriptionRepository.claimForDate(subscriptionId, today) == 1;
	}
}
