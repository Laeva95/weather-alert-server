package com.example.weatheralert.subscription.repository;

import com.example.weatheralert.subscription.entity.Subscription;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface SubscriptionRepository extends JpaRepository<Subscription, Long> {

	/**
	 * 내 구독 목록 + 지역을 한 번의 쿼리로 (fetch join).
	 * fetch join이 없으면 목록에서 지역 이름을 꺼낼 때마다 region 조회 쿼리가 추가로 나간다 (N+1).
	 * s.member.id 조건은 member 테이블을 조인하지 않고 subscription.member_id 컬럼만 쓴다.
	 */
	@Query("""
		select s from Subscription s
		join fetch s.region
		where s.member.id = :memberId
		order by s.notifyTime, s.id
		""")
	List<Subscription> findAllWithRegionByMemberId(@Param("memberId") Long memberId);

	/** 본인 구독 1건 (다른 회원의 구독이면 empty → 404) */
	@Query("""
		select s from Subscription s
		join fetch s.region
		where s.id = :id and s.member.id = :memberId
		""")
	Optional<Subscription> findWithRegionByIdAndMemberId(@Param("id") Long id, @Param("memberId") Long memberId);

	/**
	 * 지금 보낼 구독 (스케줄러용): 켜져 있고, 알림 시각이 [from, to] 사이이고, 오늘 아직 처리하지 않은 것.
	 * 지역(격자)과 회원(메일 주소)을 함께 쓰므로 fetch join.
	 */
	@Query("""
		select s from Subscription s
		join fetch s.region
		join fetch s.member
		where s.enabled = true
		  and s.notifyTime between :from and :to
		  and (s.lastSentDate is null or s.lastSentDate < :today)
		order by s.notifyTime, s.id
		""")
	List<Subscription> findDue(@Param("from") LocalTime from, @Param("to") LocalTime to, @Param("today") LocalDate today);

	/**
	 * 오늘 처리할 권리를 "선점"한다. 조건부 UPDATE라서 이미 오늘 처리된 구독이면 0건이 바뀐다.
	 * 확인(SELECT)과 기록(UPDATE)을 한 문장으로 해서, 동시에 두 번 실행돼도 한 번만 1을 돌려준다.
	 */
	@Modifying(clearAutomatically = true)
	@Query("""
		update Subscription s set s.lastSentDate = :today
		where s.id = :id and (s.lastSentDate is null or s.lastSentDate < :today)
		""")
	int claimForDate(@Param("id") Long id, @Param("today") LocalDate today);
}
