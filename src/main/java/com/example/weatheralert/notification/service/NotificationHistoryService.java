package com.example.weatheralert.notification.service;

import com.example.weatheralert.member.repository.MemberRepository;
import com.example.weatheralert.notification.dto.DueTarget;
import com.example.weatheralert.notification.dto.NotificationHistoryResponse;
import com.example.weatheralert.notification.entity.NotificationHistory;
import com.example.weatheralert.notification.repository.NotificationHistoryRepository;
import com.example.weatheralert.subscription.entity.NotificationChannel;
import java.time.LocalDateTime;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** 발송 이력 저장과 조회 */
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class NotificationHistoryService {

	public static final int PAGE_SIZE = 20;

	private final NotificationHistoryRepository historyRepository;
	private final MemberRepository memberRepository;

	@Transactional
	public void record(DueTarget target, NotificationChannel usedChannel, String message, boolean success,
		String failReason, boolean test, LocalDateTime sentAt, int bundleSize) {
		historyRepository.save(NotificationHistory.of(memberRepository.getReferenceById(target.memberId()),
			target.subscriptionId(), target.regionName(), target.forecastDate(), usedChannel, message, success,
			failReason, test, sentAt, bundleSize));
	}

	/** 내 발송 이력, 최신순. page는 0부터 */
	public Page<NotificationHistoryResponse> findMyHistories(Long memberId, int page) {
		PageRequest pageable = PageRequest.of(Math.max(page, 0), PAGE_SIZE,
			Sort.by(Sort.Order.desc("sentAt"), Sort.Order.desc("id")));
		return historyRepository.findByMemberId(memberId, pageable).map(NotificationHistoryResponse::from);
	}
}
