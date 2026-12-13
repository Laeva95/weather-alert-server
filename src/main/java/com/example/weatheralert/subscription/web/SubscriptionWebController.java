package com.example.weatheralert.subscription.web;

import com.example.weatheralert.global.error.BusinessException;
import com.example.weatheralert.global.security.MemberUserDetails;
import com.example.weatheralert.member.service.MemberService;
import com.example.weatheralert.notification.service.NotificationProperties;
import com.example.weatheralert.region.service.RegionService;
import com.example.weatheralert.subscription.dto.SubscriptionForm;
import com.example.weatheralert.subscription.entity.NotificationChannel;
import com.example.weatheralert.subscription.service.DuplicateSubscriptionException;
import com.example.weatheralert.subscription.service.SubscriptionService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

/**
 * 내 알림(구독) 화면. 모든 경로는 로그인 필요 (SecurityConfig에서 공개 경로가 아님).
 * 수정/삭제/토글은 모두 POST + CSRF 토큰. 처리 후에는 목록으로 리다이렉트(PRG)하고 결과 문구는 flash로 전달.
 */
@Controller
@RequestMapping("/subscriptions")
@RequiredArgsConstructor
public class SubscriptionWebController {

	private static final String FORM_VIEW = "subscription/form";

	private final SubscriptionService subscriptionService;
	private final RegionService regionService;
	private final MemberService memberService;
	private final NotificationProperties notificationProperties;

	@GetMapping
	public String list(@AuthenticationPrincipal MemberUserDetails loginMember, Model model) {
		model.addAttribute("subscriptions", subscriptionService.findMySubscriptions(loginMember.getId()));
		model.addAttribute("testSendEnabled", notificationProperties.testSendEnabled());
		return "subscription/list";
	}

	@GetMapping("/new")
	public String createForm(@AuthenticationPrincipal MemberUserDetails loginMember, Model model) {
		model.addAttribute("subscriptionForm", new SubscriptionForm());
		return formView(loginMember, model, null);
	}

	@PostMapping
	public String create(@AuthenticationPrincipal MemberUserDetails loginMember,
		@Valid @ModelAttribute SubscriptionForm subscriptionForm, BindingResult bindingResult,
		Model model, RedirectAttributes redirectAttributes) {
		if (bindingResult.hasErrors()) {
			return formView(loginMember, model, null);
		}
		try {
			subscriptionService.create(loginMember.getId(), subscriptionForm.toCommand());
		} catch (BusinessException e) {
			rejectToForm(e, bindingResult, model);
			return formView(loginMember, model, null);
		}
		redirectAttributes.addFlashAttribute("message", "알림을 등록했습니다.");
		return "redirect:/subscriptions";
	}

	@GetMapping("/{id}/edit")
	public String editForm(@AuthenticationPrincipal MemberUserDetails loginMember, @PathVariable Long id,
		Model model) {
		// 다른 회원의 구독이면 서비스가 SUBSCRIPTION_NOT_FOUND → WebExceptionHandler가 404 화면
		model.addAttribute("subscriptionForm",
			SubscriptionForm.from(subscriptionService.getMySubscription(loginMember.getId(), id)));
		return formView(loginMember, model, id);
	}

	@PostMapping("/{id}")
	public String update(@AuthenticationPrincipal MemberUserDetails loginMember, @PathVariable Long id,
		@Valid @ModelAttribute SubscriptionForm subscriptionForm, BindingResult bindingResult,
		Model model, RedirectAttributes redirectAttributes) {
		if (bindingResult.hasErrors()) {
			return formView(loginMember, model, id);
		}
		try {
			subscriptionService.update(loginMember.getId(), id, subscriptionForm.toCommand());
		} catch (BusinessException e) {
			rejectToForm(e, bindingResult, model);
			return formView(loginMember, model, id);
		}
		redirectAttributes.addFlashAttribute("message", "알림을 수정했습니다.");
		return "redirect:/subscriptions";
	}

	@PostMapping("/{id}/toggle")
	public String toggle(@AuthenticationPrincipal MemberUserDetails loginMember, @PathVariable Long id,
		RedirectAttributes redirectAttributes) {
		boolean enabled = subscriptionService.toggle(loginMember.getId(), id);
		redirectAttributes.addFlashAttribute("message", enabled ? "알림을 켰습니다." : "알림을 껐습니다.");
		return "redirect:/subscriptions";
	}

	@PostMapping("/{id}/delete")
	public String delete(@AuthenticationPrincipal MemberUserDetails loginMember, @PathVariable Long id,
		RedirectAttributes redirectAttributes) {
		subscriptionService.delete(loginMember.getId(), id);
		redirectAttributes.addFlashAttribute("message", "알림을 삭제했습니다.");
		return "redirect:/subscriptions";
	}

	/** 등록/수정 화면 공통: 지역 목록, 채널 목록. subscriptionId가 null이면 등록 모드 */
	private String formView(MemberUserDetails loginMember, Model model, Long subscriptionId) {
		// 이메일 인증 여부는 세션 값이 아니라 DB에서 (인증 직후에도 바로 반영되도록)
		model.addAttribute("emailVerified", memberService.getMember(loginMember.getId()).emailVerified());
		model.addAttribute("regionsBySido", regionService.findAllBySido());
		model.addAttribute("channels", NotificationChannel.values());
		model.addAttribute("subscriptionId", subscriptionId);
		return FORM_VIEW;
	}

	/** 서비스(도메인) 검증 실패를 해당 입력칸 오류로 표시. 입력칸과 관계없는 오류는 그대로 던진다. */
	private void rejectToForm(BusinessException e, BindingResult bindingResult, Model model) {
		if (e instanceof DuplicateSubscriptionException duplicate) {
			model.addAttribute("duplicateSubscriptionId", duplicate.getExistingSubscriptionId()); // "기존 알림 수정하기" 링크
		}
		String code = e.getErrorCode().name();
		String message = e.getErrorCode().getMessage();
		switch (e.getErrorCode()) {
			case REGION_NOT_FOUND -> bindingResult.rejectValue("regionId", code, message);
			case CHANNEL_NOT_SUPPORTED, EMAIL_NOT_VERIFIED -> bindingResult.rejectValue("channel", code, message);
			case SUBSCRIPTION_CONDITION_REQUIRED, DUPLICATE_SUBSCRIPTION -> bindingResult.reject(code, message);
			default -> throw e;
		}
	}
}
