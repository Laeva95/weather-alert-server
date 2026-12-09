package com.example.weatheralert.member.dto;

import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.util.Objects;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/**
 * 웹 회원가입 폼. Thymeleaf 폼 바인딩(th:field)을 위해 getter/setter가 있는 클래스로 둔다.
 * (Phase 6의 앱용 API는 별도의 record 요청 DTO를 쓴다)
 */
@Getter
@Setter
@NoArgsConstructor
public class SignupForm {

	@NotBlank(message = "이메일을 입력해 주세요.")
	@Email(message = "이메일 형식이 올바르지 않습니다.")
	@Size(max = 100, message = "이메일은 100자 이하로 입력해 주세요.")
	private String email;

	@NotBlank(message = "비밀번호를 입력해 주세요.")
	@Size(min = 8, max = 64, message = "비밀번호는 8~64자로 입력해 주세요.")
	private String password;

	private String passwordConfirm;

	@NotBlank(message = "닉네임을 입력해 주세요.")
	@Size(min = 2, max = 20, message = "닉네임은 2~20자로 입력해 주세요.")
	private String nickname;

	/** 비밀번호 확인 검증. 오류는 "passwordConfirmed" 필드 오류로 표시된다. */
	@AssertTrue(message = "비밀번호가 일치하지 않습니다.")
	public boolean isPasswordConfirmed() {
		return password == null || password.isEmpty() || Objects.equals(password, passwordConfirm);
	}
}
