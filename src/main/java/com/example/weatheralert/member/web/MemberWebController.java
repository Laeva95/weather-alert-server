package com.example.weatheralert.member.web;

import com.example.weatheralert.global.error.BusinessException;
import com.example.weatheralert.global.security.MemberUserDetails;
import com.example.weatheralert.member.dto.SignupForm;
import com.example.weatheralert.member.service.EmailVerificationService;
import com.example.weatheralert.member.service.MemberService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

/**
 * 회원가입 / 로그인 화면 / 내 정보 (웹, 세션 로그인).
 * 로그인 POST와 로그아웃 처리는 스프링 시큐리티 필터가 하므로 여기에는 없다.
 */
@Controller
@RequiredArgsConstructor
public class MemberWebController {

	private final MemberService memberService;
	private final EmailVerificationService emailVerificationService;

	@GetMapping("/signup")
	public String signupForm(@AuthenticationPrincipal MemberUserDetails loginMember, Model model) {
		if (loginMember != null) {
			return "redirect:/";
		}
		model.addAttribute("signupForm", new SignupForm());
		return "member/signup";
	}

	@PostMapping("/signup")
	public String signup(@Valid @ModelAttribute SignupForm signupForm, BindingResult bindingResult) {
		if (bindingResult.hasErrors()) {
			return "member/signup"; // 입력값과 오류 메시지를 담은 채로 다시 보여준다
		}
		try {
			memberService.signup(signupForm.getEmail(), signupForm.getPassword(), signupForm.getNickname());
		} catch (BusinessException e) {
			// 서비스의 검증 실패(이메일 중복)를 해당 입력칸의 오류로 표시
			bindingResult.rejectValue("email", e.getErrorCode().name(), e.getDetail());
			return "member/signup";
		}
		// PRG 패턴: POST 후 리다이렉트해서 새로고침 시 중복 가입을 막는다
		return "redirect:/login?signup";
	}

	@GetMapping("/login")
	public String loginForm(@AuthenticationPrincipal MemberUserDetails loginMember) {
		return loginMember != null ? "redirect:/" : "member/login";
	}

	/** 로그인해야 볼 수 있는 페이지 (SecurityConfig에서 공개 경로가 아니므로 인증 필요) */
	@GetMapping("/members/me")
	public String me(@AuthenticationPrincipal MemberUserDetails loginMember, Model model) {
		model.addAttribute("member", memberService.getMember(loginMember.getId()));
		return "member/me";
	}

	/** 인증 메일 다시 보내기 (로그인 필요) */
	@PostMapping("/members/me/verification-email")
	public String resendVerificationMail(@AuthenticationPrincipal MemberUserDetails loginMember,
		RedirectAttributes redirectAttributes) {
		try {
			emailVerificationService.sendVerificationMail(loginMember.getId());
			redirectAttributes.addFlashAttribute("message", "인증 메일을 보냈습니다. 메일함을 확인해 주세요.");
		} catch (BusinessException e) {
			redirectAttributes.addFlashAttribute("errorMessage", e.getDetail());
		}
		return "redirect:/members/me";
	}

	/**
	 * 메일의 인증 링크. 로그인하지 않아도 된다 (메일을 다른 기기에서 열 수도 있으므로).
	 * 토큰 자체가 추측할 수 없는 무작위 값이라 "링크를 가진 사람 = 메일함 주인"으로 본다.
	 */
	@GetMapping("/verify-email")
	public String verifyEmail(@RequestParam(required = false) String token, Model model) {
		try {
			model.addAttribute("verifiedEmail", emailVerificationService.verify(token));
		} catch (BusinessException e) {
			model.addAttribute("errorMessage", e.getDetail());
		}
		return "member/verify-email";
	}
}
