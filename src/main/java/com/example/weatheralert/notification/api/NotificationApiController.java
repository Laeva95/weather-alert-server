package com.example.weatheralert.notification.api;

import com.example.weatheralert.global.dto.PageResponse;
import com.example.weatheralert.global.security.MemberUserDetails;
import com.example.weatheralert.notification.dto.NotificationHistoryResponse;
import com.example.weatheralert.notification.service.NotificationHistoryService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "발송 이력")
@RestController
@RequestMapping("/api/v1/notifications")
@RequiredArgsConstructor
public class NotificationApiController {

	private final NotificationHistoryService historyService;

	@Operation(summary = "내 발송 이력", description = "최신순. page는 0부터, size는 1~50 (기본 20)")
	@GetMapping
	public PageResponse<NotificationHistoryResponse> list(
		@Parameter(hidden = true) @AuthenticationPrincipal MemberUserDetails me,
		@RequestParam(defaultValue = "0") int page,
		@RequestParam(defaultValue = "20") int size) {
		return PageResponse.from(historyService.findMyHistories(me.getId(), page, size));
	}
}
