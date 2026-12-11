package com.example.weatheralert.global.config;

import io.swagger.v3.oas.models.Components;
import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.security.SecurityRequirement;
import io.swagger.v3.oas.models.security.SecurityScheme;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Swagger(OpenAPI) 문서 설정. /swagger-ui.html (local 프로파일에서만 켜짐).
 * 오른쪽 위 Authorize 버튼에 로그인 API로 받은 accessToken을 넣으면 이후 요청에 Bearer 헤더가 붙는다.
 */
@Configuration
public class OpenApiConfig {

	private static final String BEARER = "bearerAuth";

	@Bean
	public OpenAPI weatherAlertOpenApi() {
		return new OpenAPI()
			.info(new Info()
				.title("weather-alert API")
				.version("v1")
				.description("""
					날씨 알림 서비스의 앱(안드로이드)용 API.
					- 인증: POST /api/v1/auth/login → accessToken을 Authorization: Bearer {토큰} 헤더로 전송
					- 오류: ProblemDetail(RFC 9457) + code 필드. 401 code=TOKEN_EXPIRED면 /api/v1/auth/refresh
					- 호출 제한: 인증 API는 IP당 분당 10회, 그 외 분당 60회. 초과 시 429 + Retry-After
					"""))
			.components(new Components().addSecuritySchemes(BEARER, new SecurityScheme()
				.type(SecurityScheme.Type.HTTP)
				.scheme("bearer")
				.bearerFormat("JWT")))
			// 기본은 모든 API에 Bearer 필요. 공개 API는 컨트롤러에 @SecurityRequirements(빈 값)로 제외
			.addSecurityItem(new SecurityRequirement().addList(BEARER));
	}
}
