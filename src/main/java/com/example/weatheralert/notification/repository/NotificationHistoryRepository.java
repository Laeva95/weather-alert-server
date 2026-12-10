package com.example.weatheralert.notification.repository;

import com.example.weatheralert.notification.entity.NotificationHistory;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

public interface NotificationHistoryRepository extends JpaRepository<NotificationHistory, Long> {

	/** 내 발송 이력 (정렬은 Pageable로 전달). 화면에 회원 정보가 필요 없어 fetch join 불필요 */
	Page<NotificationHistory> findByMemberId(Long memberId, Pageable pageable);
}
