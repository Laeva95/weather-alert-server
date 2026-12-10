package com.example.weatheralert.member.repository;

import com.example.weatheralert.member.entity.EmailVerificationToken;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface EmailVerificationTokenRepository extends JpaRepository<EmailVerificationToken, Long> {

	/** 링크의 토큰 → 해시로 조회. 회원도 함께 (인증 처리에 필요) */
	@Query("select t from EmailVerificationToken t join fetch t.member where t.tokenHash = :tokenHash")
	Optional<EmailVerificationToken> findWithMemberByTokenHash(@Param("tokenHash") String tokenHash);

	/** 가장 최근에 발급한 토큰 (재발송 간격 제한용) */
	Optional<EmailVerificationToken> findFirstByMemberIdOrderByCreatedAtDesc(Long memberId);

	/** 재발송 시 아직 쓰지 않은 이전 토큰을 모두 무효화(삭제) */
	@Modifying
	@Query("delete from EmailVerificationToken t where t.member.id = :memberId and t.usedAt is null")
	int deleteUnusedByMemberId(@Param("memberId") Long memberId);
}
