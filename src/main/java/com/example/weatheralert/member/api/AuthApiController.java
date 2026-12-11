package com.example.weatheralert.member.api;

import com.example.weatheralert.member.dto.LoginRequest;
import com.example.weatheralert.member.dto.MemberResponse;
import com.example.weatheralert.member.dto.RefreshTokenRequest;
import com.example.weatheralert.member.dto.SignupRequest;
import com.example.weatheralert.member.dto.TokenResponse;
import com.example.weatheralert.member.service.AuthService;
import com.example.weatheralert.member.service.MemberService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirements;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.net.URI;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** 앱 회원가입/로그인/토큰 재발급/로그아웃. 모두 Access Token 없이 호출한다. */
@Tag(name = "인증", description = "회원가입, 로그인, 토큰 재발급, 로그아웃 (Access Token 불필요)")
@SecurityRequirements // 이 컨트롤러는 Swagger의 Bearer 인증 표시에서 제외
@RestController
@RequestMapping("/api/v1/auth")
@RequiredArgsConstructor
public class AuthApiController {

	private final MemberService memberService;
	private final AuthService authService;

	@Operation(summary = "회원가입",
		description = "가입하면 인증 메일이 발송된다(메일 미설정 시 서버 콘솔에 링크 출력). 가입 후 /login으로 토큰을 받는다.")
	@PostMapping("/signup")
	public ResponseEntity<MemberResponse> signup(@Valid @RequestBody SignupRequest request) {
		Long memberId = memberService.signup(request.email(), request.password(), request.nickname());
		return ResponseEntity.created(URI.create("/api/v1/members/me")).body(memberService.getMember(memberId));
	}

	@Operation(summary = "로그인", description = "Access Token(30분)과 Refresh Token(14일)을 발급한다.")
	@PostMapping("/login")
	public TokenResponse login(@Valid @RequestBody LoginRequest request) {
		return authService.login(request.email(), request.password());
	}

	@Operation(summary = "토큰 재발급",
		description = "Access Token이 만료되면(401, code=TOKEN_EXPIRED) 호출한다. Refresh Token도 새 값으로 바뀌므로 둘 다 저장한다.")
	@PostMapping("/refresh")
	public TokenResponse refresh(@Valid @RequestBody RefreshTokenRequest request) {
		return authService.refresh(request.refreshToken());
	}

	@Operation(summary = "로그아웃", description = "이 기기의 Refresh Token을 폐기한다. 앱에 저장한 토큰도 지운다.")
	@PostMapping("/logout")
	public ResponseEntity<Void> logout(@Valid @RequestBody RefreshTokenRequest request) {
		authService.logout(request.refreshToken());
		return ResponseEntity.noContent().build();
	}
}
