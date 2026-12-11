package com.example.weatheralert.member.repository;

import com.example.weatheralert.member.entity.RefreshToken;
import java.time.LocalDateTime;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface RefreshTokenRepository extends JpaRepository<RefreshToken, Long> {

	/** 재발급할 때 회원 정보(이메일, 닉네임, 역할)로 새 Access Token을 만들어야 하므로 함께 조회 */
	@Query("select t from RefreshToken t join fetch t.member where t.tokenHash = :tokenHash")
	Optional<RefreshToken> findWithMemberByTokenHash(@Param("tokenHash") String tokenHash);

	@Modifying
	@Query("delete from RefreshToken t where t.tokenHash = :tokenHash")
	int deleteByTokenHash(@Param("tokenHash") String tokenHash);

	/** 로그인할 때 만료된 토큰을 정리 (계속 쌓이지 않게) */
	@Modifying
	@Query("delete from RefreshToken t where t.member.id = :memberId and t.expiresAt <= :now")
	int deleteExpiredByMemberId(@Param("memberId") Long memberId, @Param("now") LocalDateTime now);

	/** 정리 스케줄러: 모든 회원의 만료된 토큰 삭제 */
	@Modifying
	@Query("delete from RefreshToken t where t.expiresAt <= :now")
	int deleteExpired(@Param("now") LocalDateTime now);
}
