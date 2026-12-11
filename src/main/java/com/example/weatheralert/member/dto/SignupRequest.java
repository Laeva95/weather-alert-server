package com.example.weatheralert.member.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** 앱 회원가입 요청 (웹 SignupForm과 같은 규칙. 비밀번호 확인은 앱 화면에서 처리) */
public record SignupRequest(
	@NotBlank(message = "이메일을 입력해 주세요.")
	@Email(message = "이메일 형식이 올바르지 않습니다.")
	@Size(max = 100, message = "이메일은 100자 이하로 입력해 주세요.")
	String email,

	@NotBlank(message = "비밀번호를 입력해 주세요.")
	@Size(min = 8, max = 64, message = "비밀번호는 8~64자로 입력해 주세요.")
	String password,

	@NotBlank(message = "닉네임을 입력해 주세요.")
	@Size(min = 2, max = 20, message = "닉네임은 2~20자로 입력해 주세요.")
	String nickname
) {
}
