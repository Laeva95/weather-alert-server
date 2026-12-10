package com.example.weatheralert.notification.web;

import com.example.weatheralert.global.security.MemberUserDetails;
import com.example.weatheralert.notification.service.NotificationHistoryService;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;

/** 알림 발송 이력 화면 (로그인 필요) */
@Controller
@RequiredArgsConstructor
public class NotificationWebController {

	private final NotificationHistoryService historyService;

	/** page는 화면에 1부터 보여주고, 내부에서는 0부터 */
	@GetMapping("/notifications")
	public String histories(@AuthenticationPrincipal MemberUserDetails loginMember,
		@RequestParam(defaultValue = "1") int page, Model model) {
		model.addAttribute("histories", historyService.findMyHistories(loginMember.getId(), page - 1));
		return "notification/list";
	}
}
