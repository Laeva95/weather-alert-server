package com.example.weatheralert.member.api;

import com.example.weatheralert.global.security.MemberUserDetails;
import com.example.weatheralert.member.dto.MemberResponse;
import com.example.weatheralert.member.service.EmailVerificationService;
import com.example.weatheralert.member.service.MemberService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "회원")
@RestController
@RequestMapping("/api/v1/members/me")
@RequiredArgsConstructor
public class MemberApiController {

	private final MemberService memberService;
	private final EmailVerificationService emailVerificationService;

	@Operation(summary = "내 정보", description = "emailVerified가 false면 EMAIL 채널을 쓸 수 없다.")
	@GetMapping
	public MemberResponse me(@Parameter(hidden = true) @AuthenticationPrincipal MemberUserDetails loginMember) {
		return memberService.getMember(loginMember.getId());
	}

	@Operation(summary = "인증 메일 다시 보내기", description = "1분에 한 번. 이전 링크는 무효가 된다.")
	@PostMapping("/verification-email")
	public ResponseEntity<Void> resendVerificationEmail(
		@Parameter(hidden = true) @AuthenticationPrincipal MemberUserDetails loginMember) {
		emailVerificationService.sendVerificationMail(loginMember.getId());
		return ResponseEntity.accepted().build();
	}
}
