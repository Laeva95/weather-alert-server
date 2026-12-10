package com.example.weatheralert.member.service;

import com.example.weatheralert.global.error.BusinessException;
import com.example.weatheralert.global.error.ErrorCode;
import com.example.weatheralert.member.dto.MemberResponse;
import com.example.weatheralert.member.entity.Member;
import com.example.weatheralert.member.repository.MemberRepository;
import java.time.Clock;
import java.time.LocalDateTime;
import java.util.Locale;
import lombok.RequiredArgsConstructor;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class MemberService {

	private final MemberRepository memberRepository;
	private final PasswordEncoder passwordEncoder;
	private final Clock clock;
	private final ApplicationEventPublisher eventPublisher;

	/**
	 * 회원가입. 이메일은 소문자로 정규화해서 저장하고, 비밀번호는 BCrypt로 인코딩한다.
	 *
	 * @return 생성된 회원 id
	 * @throws BusinessException DUPLICATE_EMAIL 이미 가입된 이메일
	 */
	@Transactional
	public Long signup(String email, String rawPassword, String nickname) {
		String normalizedEmail = normalizeEmail(email);
		if (memberRepository.existsByEmail(normalizedEmail)) {
			throw new BusinessException(ErrorCode.DUPLICATE_EMAIL);
		}
		Member member = Member.createUser(normalizedEmail, passwordEncoder.encode(rawPassword),
			nickname.strip(), LocalDateTime.now(clock));
		try {
			// 동시에 같은 이메일로 가입하면 existsByEmail을 둘 다 통과할 수 있다 → DB 유니크 제약이 최종 방어선
			Long memberId = memberRepository.saveAndFlush(member).getId();
			// 인증 메일은 이 트랜잭션이 커밋된 뒤에 보낸다 (EmailVerificationService.onSignedUp)
			eventPublisher.publishEvent(new MemberSignedUpEvent(memberId));
			return memberId;
		} catch (DataIntegrityViolationException e) {
			throw new BusinessException(ErrorCode.DUPLICATE_EMAIL);
		}
	}

	public MemberResponse getMember(Long memberId) {
		return memberRepository.findById(memberId)
			.map(MemberResponse::from)
			.orElseThrow(() -> new BusinessException(ErrorCode.MEMBER_NOT_FOUND));
	}

	/** "  User@Example.COM " → "user@example.com" (가입과 로그인에서 같은 규칙을 쓴다) */
	public static String normalizeEmail(String email) {
		return email == null ? null : email.strip().toLowerCase(Locale.ROOT);
	}
}
