package com.example.weatheralert.member.service;

import com.example.weatheralert.global.config.ClockConfig;
import com.example.weatheralert.global.error.BusinessException;
import com.example.weatheralert.global.error.ErrorCode;
import com.example.weatheralert.global.security.JwtProperties;
import com.example.weatheralert.global.security.JwtTokenProvider;
import com.example.weatheralert.global.security.JwtTokenProvider.IssuedToken;
import com.example.weatheralert.global.security.TokenHashes;
import com.example.weatheralert.member.dto.TokenResponse;
import com.example.weatheralert.member.entity.Member;
import com.example.weatheralert.member.entity.RefreshToken;
import com.example.weatheralert.member.repository.MemberRepository;
import com.example.weatheralert.member.repository.RefreshTokenRepository;
import java.time.Clock;
import java.time.LocalDateTime;
import lombok.RequiredArgsConstructor;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 앱(API) 로그인: 이메일/비밀번호 확인 → Access Token(JWT) + Refresh Token 발급.
 * <ul>
 *   <li>재발급(refresh): Refresh Token을 확인하고 <b>새 Refresh Token으로 교체</b>(rotation).
 *       예전 값은 지워지므로, 탈취된 토큰을 한 번 쓰면 원래 주인의 다음 재발급이 실패해 알아챌 수 있다.</li>
 *   <li>로그아웃: 그 기기의 Refresh Token을 지운다. Access Token은 서버에 저장하지 않으므로 만료(최대 30분)까지는 유효
 *       → 앱은 로그아웃할 때 갖고 있던 Access Token도 지운다.</li>
 * </ul>
 */
@Service
@RequiredArgsConstructor
@Transactional
public class AuthService {

	private final MemberRepository memberRepository;
	private final RefreshTokenRepository refreshTokenRepository;
	private final PasswordEncoder passwordEncoder;
	private final JwtTokenProvider jwtTokenProvider;
	private final JwtProperties jwtProperties;
	private final Clock clock;

	public TokenResponse login(String email, String rawPassword) {
		// 이메일이 없을 때와 비밀번호가 틀렸을 때 같은 오류: 어떤 이메일이 가입됐는지 알려 주지 않기 위해
		Member member = memberRepository.findByEmail(MemberService.normalizeEmail(email))
			.filter(m -> passwordEncoder.matches(rawPassword, m.getPassword()))
			.orElseThrow(() -> new BusinessException(ErrorCode.INVALID_CREDENTIALS));
		refreshTokenRepository.deleteExpiredByMemberId(member.getId(), LocalDateTime.now(clock));
		return issueTokens(member);
	}

	public TokenResponse refresh(String rawRefreshToken) {
		RefreshToken stored = refreshTokenRepository.findWithMemberByTokenHash(TokenHashes.sha256(rawRefreshToken))
			.orElseThrow(() -> new BusinessException(ErrorCode.INVALID_REFRESH_TOKEN));
		refreshTokenRepository.delete(stored); // 한 번 쓴 Refresh Token은 버린다 (만료됐어도 정리)
		if (stored.isExpired(LocalDateTime.now(clock))) {
			throw new BusinessException(ErrorCode.INVALID_REFRESH_TOKEN);
		}
		return issueTokens(stored.getMember());
	}

	/** 없는 토큰이어도 성공으로 처리한다 (이미 로그아웃된 상태와 같으므로) */
	public void logout(String rawRefreshToken) {
		refreshTokenRepository.deleteByTokenHash(TokenHashes.sha256(rawRefreshToken));
	}

	private TokenResponse issueTokens(Member member) {
		IssuedToken access = jwtTokenProvider.issueAccessToken(member.getId(), member.getEmail(),
			member.getNickname(), member.getRole());

		String rawRefresh = TokenHashes.randomToken();
		LocalDateTime now = LocalDateTime.now(clock);
		LocalDateTime refreshExpiresAt = now.plus(jwtProperties.refreshTokenValidity());
		refreshTokenRepository.save(RefreshToken.issue(member, TokenHashes.sha256(rawRefresh), now, refreshExpiresAt));

		return new TokenResponse("Bearer", access.value(), access.expiresAt(), rawRefresh,
			refreshExpiresAt.atZone(ClockConfig.SEOUL).toInstant());
	}
}
