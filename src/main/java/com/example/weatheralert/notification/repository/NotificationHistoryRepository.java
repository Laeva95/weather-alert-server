package com.example.weatheralert.notification.repository;

import com.example.weatheralert.notification.entity.NotificationHistory;
import java.time.LocalDateTime;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface NotificationHistoryRepository extends JpaRepository<NotificationHistory, Long> {

	/** 내 발송 이력 (정렬은 Pageable로 전달). 화면에 회원 정보가 필요 없어 fetch join 불필요 */
	Page<NotificationHistory> findByMemberId(Long memberId, Pageable pageable);

	/** 정리 스케줄러: 보관 기간이 지난 이력 삭제 (한 문장으로 지운다. 엔티티를 하나씩 불러와 지우지 않음) */
	@Modifying
	@Query("delete from NotificationHistory h where h.sentAt < :before")
	int deleteSentBefore(@Param("before") LocalDateTime before);
}
