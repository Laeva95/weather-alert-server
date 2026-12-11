package com.example.weatheralert.member.repository;

import com.example.weatheralert.member.entity.Member;
import jakarta.persistence.LockModeType;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface MemberRepository extends JpaRepository<Member, Long> {

	boolean existsByEmail(String email);

	Optional<Member> findByEmail(String email);

	/**
	 * 회원 행을 잠그고 조회한다 (SELECT ... FOR UPDATE). 같은 회원에 대한 다른 잠금 요청은 이 트랜잭션이 끝날 때까지 기다린다.
	 * "확인 후 기록" 사이에 다른 요청이 끼어들면 안 되는 곳(인증 메일 재발송 간격 확인)에 쓴다.
	 */
	@Lock(LockModeType.PESSIMISTIC_WRITE)
	@Query("select m from Member m where m.id = :id")
	Optional<Member> findByIdForUpdate(@Param("id") Long id);
}
