package com.example.weatheralert.global.security;

import com.example.weatheralert.member.entity.MemberRole;
import org.springframework.core.convert.converter.Converter;
import org.springframework.security.authentication.AbstractAuthenticationToken;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.oauth2.jwt.Jwt;

/**
 * 검증된 JWT → 인증 정보. principal을 웹(세션 로그인)과 같은 MemberUserDetails로 만들어서
 * API 컨트롤러도 {@code @AuthenticationPrincipal MemberUserDetails}로 똑같이 받을 수 있게 한다.
 * DB를 조회하지 않는다 (토큰 안의 값만 사용 → 요청마다 SELECT 없음).
 */
public class JwtMemberAuthenticationConverter implements Converter<Jwt, AbstractAuthenticationToken> {

	@Override
	public AbstractAuthenticationToken convert(Jwt jwt) {
		MemberUserDetails principal = new MemberUserDetails(
			Long.valueOf(jwt.getSubject()),
			jwt.getClaimAsString(JwtTokenProvider.CLAIM_EMAIL),
			"",
			jwt.getClaimAsString(JwtTokenProvider.CLAIM_NICKNAME),
			MemberRole.valueOf(jwt.getClaimAsString(JwtTokenProvider.CLAIM_ROLE)));
		return UsernamePasswordAuthenticationToken.authenticated(principal, jwt, principal.getAuthorities());
	}
}
