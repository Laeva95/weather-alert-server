package com.example.weatheralert.member.dto;

import java.time.Instant;

/**
 * 로그인/재발급 응답. 앱은 두 토큰을 안전한 저장소(EncryptedSharedPreferences, DataStore 등)에 보관한다.
 *
 * @param tokenType             항상 "Bearer". 요청 헤더: {@code Authorization: Bearer {accessToken}}
 * @param accessToken           API 호출용 JWT (30분)
 * @param accessTokenExpiresAt  만료 시각 (ISO-8601 UTC)
 * @param refreshToken          Access Token 재발급용 (14일, 한 번 쓰면 새 값으로 바뀜)
 * @param refreshTokenExpiresAt 만료 시각 (ISO-8601 UTC)
 */
public record TokenResponse(
	String tokenType,
	String accessToken,
	Instant accessTokenExpiresAt,
	String refreshToken,
	Instant refreshTokenExpiresAt
) {
}
