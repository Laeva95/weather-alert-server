package com.example.weatheralert.subscription.api;

import com.example.weatheralert.global.security.MemberUserDetails;
import com.example.weatheralert.subscription.dto.EnabledRequest;
import com.example.weatheralert.subscription.dto.SubscriptionRequest;
import com.example.weatheralert.subscription.dto.SubscriptionResponse;
import com.example.weatheralert.subscription.service.SubscriptionService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.net.URI;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 내 알림 구독 CRUD. 웹 화면(SubscriptionWebController)과 같은 SubscriptionService를 호출한다.
 * 다른 회원의 알림 id를 넣으면 404(SUBSCRIPTION_NOT_FOUND): 남의 알림이 "있다"는 사실도 알려 주지 않는다.
 */
@Tag(name = "알림 구독")
@RestController
@RequestMapping("/api/v1/subscriptions")
@RequiredArgsConstructor
public class SubscriptionApiController {

	private final SubscriptionService subscriptionService;

	@Operation(summary = "내 알림 목록", description = "알림 시각 순")
	@GetMapping
	public List<SubscriptionResponse> list(@Parameter(hidden = true) @AuthenticationPrincipal MemberUserDetails me) {
		return subscriptionService.findMySubscriptions(me.getId());
	}

	@Operation(summary = "알림 하나 조회")
	@GetMapping("/{id}")
	public SubscriptionResponse get(@Parameter(hidden = true) @AuthenticationPrincipal MemberUserDetails me,
		@PathVariable Long id) {
		return subscriptionService.getMySubscription(me.getId(), id);
	}

	@Operation(summary = "알림 등록",
		description = "조건(강수확률/최저기온/최고기온)은 하나 이상, 하나라도 맞으면 발송. "
			+ "같은 지역·시각·채널이 이미 있으면 409(DUPLICATE_SUBSCRIPTION, existingSubscriptionId 포함). "
			+ "EMAIL은 이메일 인증 회원만(403 EMAIL_NOT_VERIFIED). PUSH는 기기 등록(POST /api/v1/devices)이 필요하다.")
	@PostMapping
	public ResponseEntity<SubscriptionResponse> create(
		@Parameter(hidden = true) @AuthenticationPrincipal MemberUserDetails me,
		@Valid @RequestBody SubscriptionRequest request) {
		Long id = subscriptionService.create(me.getId(), request.toCommand());
		return ResponseEntity.created(URI.create("/api/v1/subscriptions/" + id))
			.body(subscriptionService.getMySubscription(me.getId(), id));
	}

	@Operation(summary = "알림 수정", description = "모든 값을 보낸다 (보내지 않은 조건은 지워짐)")
	@PutMapping("/{id}")
	public SubscriptionResponse update(@Parameter(hidden = true) @AuthenticationPrincipal MemberUserDetails me,
		@PathVariable Long id, @Valid @RequestBody SubscriptionRequest request) {
		subscriptionService.update(me.getId(), id, request.toCommand());
		return subscriptionService.getMySubscription(me.getId(), id);
	}

	@Operation(summary = "알림 켜기/끄기")
	@PatchMapping("/{id}/enabled")
	public SubscriptionResponse changeEnabled(@Parameter(hidden = true) @AuthenticationPrincipal MemberUserDetails me,
		@PathVariable Long id, @Valid @RequestBody EnabledRequest request) {
		subscriptionService.changeEnabled(me.getId(), id, request.enabled());
		return subscriptionService.getMySubscription(me.getId(), id);
	}

	@Operation(summary = "알림 삭제")
	@DeleteMapping("/{id}")
	public ResponseEntity<Void> delete(@Parameter(hidden = true) @AuthenticationPrincipal MemberUserDetails me,
		@PathVariable Long id) {
		subscriptionService.delete(me.getId(), id);
		return ResponseEntity.noContent().build();
	}
}
