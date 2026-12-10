package com.example.weatheralert.notification.web;

import com.example.weatheralert.global.error.BusinessException;
import com.example.weatheralert.global.error.ErrorCode;
import com.example.weatheralert.global.security.MemberUserDetails;
import com.example.weatheralert.notification.service.NotificationService;
import com.example.weatheralert.notification.service.NotificationService.TestSendResult;
import lombok.RequiredArgsConstructor;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

/**
 * 개발용 "지금 테스트 발송". notification.test-send-enabled=true(local 프로파일)일 때만 빈으로 등록된다.
 * 다른 환경에서는 컨트롤러 자체가 없으므로 요청하면 404.
 */
@Controller
@RequiredArgsConstructor
@ConditionalOnProperty(name = "notification.test-send-enabled", havingValue = "true")
public class NotificationTestSendController {

	private final NotificationService notificationService;

	@PostMapping("/subscriptions/{id}/test-send")
	public String testSend(@AuthenticationPrincipal MemberUserDetails loginMember, @PathVariable Long id,
		RedirectAttributes redirectAttributes) {
		try {
			TestSendResult result = notificationService.sendTest(loginMember.getId(), id);
			String matched = result.matched() ? "조건 일치" : "조건 불일치";
			redirectAttributes.addFlashAttribute("message", result.success()
				? "테스트 발송 완료 (%s, %s로 발송). 발송 이력에서 내용을 확인하세요.".formatted(matched, result.usedChannel().getLabel())
				: "테스트 발송 실패: " + result.failReason());
		} catch (BusinessException e) {
			if (e.getErrorCode() == ErrorCode.SUBSCRIPTION_NOT_FOUND) {
				throw e; // 다른 회원의 구독 → 404 화면
			}
			redirectAttributes.addFlashAttribute("message", "테스트 발송 실패: " + e.getDetail());
		}
		return "redirect:/subscriptions";
	}
}
