package com.example.weatheralert.subscription.repository;

import com.example.weatheralert.subscription.entity.Subscription;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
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
}
