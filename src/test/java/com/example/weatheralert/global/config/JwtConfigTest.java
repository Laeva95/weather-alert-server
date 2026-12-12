package com.example.weatheralert.global.config;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.example.weatheralert.global.security.JwtProperties;
import java.time.Duration;
import java.util.Base64;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** JWT_SECRET 검사: 서버가 잘못된 키로 조용히 시작하지 않게 */
class JwtConfigTest {

	private final JwtConfig config = new JwtConfig();

	private static JwtProperties properties(String secret, boolean requireSecret) {
		return new JwtProperties(secret, requireSecret, "weather-alert", Duration.ofMinutes(30), Duration.ofDays(14));
	}

	@Test
	@DisplayName("local: JWT_SECRET이 없으면 임시 키로 시작한다")
	void 없으면_임시키() {
		assertThat(config.jwtSecretKey(properties("", false)).getEncoded()).hasSize(32);
	}

	@Test
	@DisplayName("prod(require-secret): JWT_SECRET이 없으면 원인을 알려 주며 시작을 멈춘다")
	void prod는_필수() {
		assertThatThrownBy(() -> config.jwtSecretKey(properties("", true)))
			.isInstanceOf(IllegalStateException.class)
			.hasMessageContaining("JWT_SECRET 환경변수가 없습니다");
	}

	@Test
	@DisplayName("32바이트보다 짧거나 Base64가 아니면 거절한다")
	void 잘못된_키() {
		String shortKey = Base64.getEncoder().encodeToString(new byte[16]);
		assertThatThrownBy(() -> config.jwtSecretKey(properties(shortKey, true)))
			.hasMessageContaining("너무 짧습니다");
		assertThatThrownBy(() -> config.jwtSecretKey(properties("not base64!!", true)))
			.hasMessageContaining("Base64");
	}

	@Test
	@DisplayName("올바른 키는 그대로 쓴다")
	void 올바른_키() {
		byte[] key = new byte[48];
		key[0] = 7;
		String secret = Base64.getEncoder().encodeToString(key);
		assertThat(config.jwtSecretKey(properties(secret, true)).getEncoded()).isEqualTo(key);
	}
}
