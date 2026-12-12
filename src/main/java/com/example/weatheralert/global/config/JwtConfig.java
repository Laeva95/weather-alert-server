package com.example.weatheralert.global.config;

import com.example.weatheralert.global.security.JwtProperties;
import com.nimbusds.jose.jwk.source.ImmutableSecret;
import java.security.SecureRandom;
import java.time.Clock;
import java.time.Duration;
import java.util.Base64;
import javax.crypto.SecretKey;
import javax.crypto.spec.SecretKeySpec;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.oauth2.core.DelegatingOAuth2TokenValidator;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtIssuerValidator;
import org.springframework.security.oauth2.jwt.JwtTimestampValidator;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;
import org.springframework.security.oauth2.jwt.NimbusJwtEncoder;

/**
 * JWT 서명 키와 발급기(JwtEncoder)/검증기(JwtDecoder).
 * 서버 한 대가 발급도 하고 검증도 하므로 대칭 키(HS256) 하나를 쓴다.
 * (인증 서버가 따로 있으면 RS256 같은 비대칭 키로 공개키만 나눠 준다)
 */
@Slf4j
@Configuration
public class JwtConfig {

	private static final int MIN_KEY_BYTES = 32; // HS256은 256비트 이상 키가 필요

	@Bean
	public SecretKey jwtSecretKey(JwtProperties properties) {
		byte[] bytes;
		if (properties.secret() == null || properties.secret().isBlank()) {
			if (properties.requireSecret()) {
				throw new IllegalStateException("JWT_SECRET 환경변수가 없습니다. prod에서는 임시 키를 쓰지 않습니다 (재시작마다 모든 로그인이 풀리므로).");
			}
			bytes = new byte[MIN_KEY_BYTES];
			new SecureRandom().nextBytes(bytes);
			log.warn("[JWT] JWT_SECRET 환경변수가 없어 임시 키를 만들었습니다. 서버를 재시작하면 발급한 토큰이 모두 무효가 됩니다.");
		} else {
			try {
				bytes = Base64.getDecoder().decode(properties.secret().strip());
			} catch (IllegalArgumentException e) {
				throw new IllegalStateException("JWT_SECRET은 Base64 문자열이어야 합니다.", e);
			}
			if (bytes.length < MIN_KEY_BYTES) {
				throw new IllegalStateException(
					"JWT_SECRET이 너무 짧습니다. Base64 디코딩 후 %d바이트 이상이어야 합니다 (현재 %d바이트)."
						.formatted(MIN_KEY_BYTES, bytes.length));
			}
		}
		return new SecretKeySpec(bytes, "HmacSHA256");
	}

	@Bean
	public JwtEncoder jwtEncoder(SecretKey jwtSecretKey) {
		return new NimbusJwtEncoder(new ImmutableSecret<>(jwtSecretKey));
	}

	/**
	 * 서명, 만료 시각, 발급자를 검증한다. 만료 판단도 Clock 빈 기준이라 테스트에서 시각을 옮겨 만료를 재현할 수 있다.
	 * 서버 한 대가 발급/검증하므로 시계 오차 허용(clock skew)은 두지 않는다.
	 */
	@Bean
	public JwtDecoder jwtDecoder(SecretKey jwtSecretKey, JwtProperties properties, Clock clock) {
		NimbusJwtDecoder decoder = NimbusJwtDecoder.withSecretKey(jwtSecretKey)
			.macAlgorithm(MacAlgorithm.HS256)
			.build();
		JwtTimestampValidator timestamp = new JwtTimestampValidator(Duration.ZERO);
		timestamp.setClock(clock);
		decoder.setJwtValidator(new DelegatingOAuth2TokenValidator<>(timestamp,
			new JwtIssuerValidator(properties.issuer())));
		return decoder;
	}
}
