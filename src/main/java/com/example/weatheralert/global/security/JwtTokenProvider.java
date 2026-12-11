package com.example.weatheralert.global.security;

import com.example.weatheralert.member.entity.MemberRole;
import java.time.Clock;
import java.time.Instant;
import lombok.RequiredArgsConstructor;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.stereotype.Component;

/**
 * Access Token(JWT) 발급.
 * <pre>
 * { "iss": "weather-alert", "sub": "1", "iat": ..., "exp": ...,
 *   "email": "me@example.com", "nickname": "나", "role": "USER" }
 * </pre>
 * JWT 본문은 Base64라 누구나 읽을 수 있다(암호화가 아니라 서명). 비밀번호 같은 민감한 값은 넣지 않는다.
 */
@Component
@RequiredArgsConstructor
public class JwtTokenProvider {

	public static final String CLAIM_EMAIL = "email";
	public static final String CLAIM_NICKNAME = "nickname";
	public static final String CLAIM_ROLE = "role";

	private final JwtEncoder jwtEncoder;
	private final JwtProperties properties;
	private final Clock clock;

	public IssuedToken issueAccessToken(Long memberId, String email, String nickname, MemberRole role) {
		Instant now = clock.instant();
		Instant expiresAt = now.plus(properties.accessTokenValidity());
		JwtClaimsSet claims = JwtClaimsSet.builder()
			.issuer(properties.issuer())
			.subject(String.valueOf(memberId))
			.issuedAt(now)
			.expiresAt(expiresAt)
			.claim(CLAIM_EMAIL, email)
			.claim(CLAIM_NICKNAME, nickname)
			.claim(CLAIM_ROLE, role.name())
			.build();
		Jwt jwt = jwtEncoder.encode(JwtEncoderParameters.from(JwsHeader.with(MacAlgorithm.HS256).build(), claims));
		return new IssuedToken(jwt.getTokenValue(), expiresAt);
	}

	public record IssuedToken(String value, Instant expiresAt) {
	}
}
